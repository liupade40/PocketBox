package com.example.runner

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.webkit.JavascriptInterface
import android.webkit.WebView
import com.example.data.model.ConsoleLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Bridges Android's native on-device TextToSpeech engine to WebView so HTML tools using
 * standard `window.speechSynthesis` / `SpeechSynthesisUtterance` work offline on Android
 * (where System WebView does not ship a built-in Web Speech Synthesis implementation).
 */
class PocketBoxTtsBridge(
    context: Context,
    private val webViewProvider: () -> WebView?,
    private val scope: CoroutineScope,
    private val onLog: (ConsoleLevel, String) -> Unit
) {

    private data class PendingSpeech(
        val utteranceId: String,
        val text: String,
        val lang: String,
        val rate: Float,
        val pitch: Float
    )

    private val ttsLock = Any()

    @Volatile
    private var isReady = false

    @Volatile
    private var isShutDown = false

    private val pendingQueue = ArrayList<PendingSpeech>()
    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            val queuedToDrain: List<PendingSpeech>
            val failed: Boolean
            synchronized(ttsLock) {
                if (isShutDown) return@TextToSpeech
                if (status == TextToSpeech.SUCCESS) {
                    isReady = true
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            if (!utteranceId.isNullOrEmpty()) emitJsEvent(utteranceId, "start")
                        }

                        override fun onDone(utteranceId: String?) {
                            if (!utteranceId.isNullOrEmpty()) emitJsEvent(utteranceId, "end")
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            if (!utteranceId.isNullOrEmpty()) emitJsEvent(utteranceId, "error")
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            if (!utteranceId.isNullOrEmpty()) emitJsEvent(utteranceId, "error")
                        }
                    })
                    queuedToDrain = pendingQueue.toList()
                    pendingQueue.clear()
                    failed = false
                } else {
                    queuedToDrain = pendingQueue.toList()
                    pendingQueue.clear()
                    failed = true
                }
            }

            if (failed) {
                onLog(ConsoleLevel.WARN, "系统语音引擎初始化失败（请检查手机系统 TTS 设置）")
                queuedToDrain.forEach { emitJsEvent(it.utteranceId, "error") }
            } else {
                queuedToDrain.forEach { item -> speakInternal(item) }
                notifyVoicesChanged()
            }
        }
    }

    @JavascriptInterface
    fun speak(
        utteranceId: String,
        text: String,
        lang: String?,
        rate: Float,
        pitch: Float
    ) {
        if (isShutDown) return
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            emitJsEvent(utteranceId, "end")
            return
        }
        val item = PendingSpeech(
            utteranceId = utteranceId,
            text = cleanText,
            lang = lang?.trim().orEmpty().ifBlank { "en-US" },
            rate = rate.takeIf { it.isFinite() && it > 0f }?.coerceIn(0.25f, 3.0f) ?: 1.0f,
            pitch = pitch.takeIf { it.isFinite() && it > 0f }?.coerceIn(0.5f, 2.0f) ?: 1.0f
        )
        val shouldSpeakNow = synchronized(ttsLock) {
            if (isShutDown) return
            if (!isReady) {
                pendingQueue.add(item)
                false
            } else {
                true
            }
        }
        if (shouldSpeakNow) {
            speakInternal(item)
        }
    }

    @JavascriptInterface
    fun cancel() {
        synchronized(ttsLock) {
            pendingQueue.clear()
            runCatching { tts?.stop() }
        }
    }

    @JavascriptInterface
    fun getVoicesJson(): String {
        val arr = JSONArray()
        synchronized(ttsLock) {
            val engine = tts
            if (engine != null && isReady) {
                runCatching {
                    val defaultTag = Locale.getDefault().toLanguageTag()
                    val preferredPrefixes = listOf("en-us", "en-gb", "zh-cn", "zh-tw", "zh-hk", "ja-jp", "ko-kr")
                    val voices = engine.voices.orEmpty()
                        .sortedWith(
                            compareBy<android.speech.tts.Voice>(
                                { it.isNetworkConnectionRequired },
                                { v ->
                                    val tag = v.locale?.toLanguageTag()?.lowercase(Locale.ROOT).orEmpty()
                                    val idx = preferredPrefixes.indexOf(tag)
                                    if (idx >= 0) idx else 100
                                },
                                { v -> v.locale?.toLanguageTag().orEmpty() }
                            )
                        )
                    val seenLangs = HashSet<String>()
                    voices.forEach { v ->
                        val tag = v.locale?.toLanguageTag().orEmpty()
                        if (tag.isNotBlank() && arr.length() < 60 && seenLangs.add(tag.lowercase(Locale.ROOT))) {
                            arr.put(
                                JSONObject().apply {
                                    put("name", v.name)
                                    put("lang", tag)
                                    put("localService", !v.isNetworkConnectionRequired)
                                    put("default", tag.equals(defaultTag, ignoreCase = true))
                                }
                            )
                        }
                    }
                }
            }
        }
        if (arr.length() == 0) {
            // Provide standard fallback descriptors so pickVoice('en') / pickVoice('zh') succeeds
            listOf("en-US" to "Android English (US)", "zh-CN" to "Android 中文").forEach { (tag, name) ->
                arr.put(
                    JSONObject().apply {
                        put("name", name)
                        put("lang", tag)
                        put("localService", true)
                        put("default", false)
                    }
                )
            }
        }
        return arr.toString()
    }

    fun shutdown() {
        synchronized(ttsLock) {
            isShutDown = true
            isReady = false
            pendingQueue.clear()
            runCatching {
                tts?.stop()
                tts?.shutdown()
            }
            tts = null
        }
    }

    private fun speakInternal(item: PendingSpeech) {
        val failed = synchronized(ttsLock) {
            val engine = tts ?: return
            if (isShutDown) return
            runCatching {
                val targetLocale = resolveLocale(item.lang)
                val avail = engine.isLanguageAvailable(targetLocale)
                if (avail >= TextToSpeech.LANG_AVAILABLE) {
                    engine.language = targetLocale
                } else {
                    val fallback = if (item.lang.lowercase(Locale.ROOT).startsWith("zh")) {
                        Locale.SIMPLIFIED_CHINESE
                    } else {
                        Locale.US
                    }
                    engine.language = fallback
                }
                engine.setSpeechRate(item.rate)
                engine.setPitch(item.pitch)
                val params = Bundle()
                engine.speak(item.text, TextToSpeech.QUEUE_ADD, params, item.utteranceId) != TextToSpeech.SUCCESS
            }.getOrDefault(true)
        }
        if (failed) {
            emitJsEvent(item.utteranceId, "error")
        }
    }

    private fun resolveLocale(langTag: String): Locale {
        val normalized = langTag.replace('_', '-').trim()
        val parsed = Locale.forLanguageTag(normalized)
        return if (parsed.language.isNullOrBlank()) Locale.US else parsed
    }

    private fun emitJsEvent(utteranceId: String, eventType: String) {
        if (isShutDown) return
        scope.launch(Dispatchers.Main) {
            val wv = webViewProvider() ?: return@launch
            val safeId = JSONObject.quote(utteranceId)
            val safeType = JSONObject.quote(eventType)
            wv.evaluateJavascript(
                "window.__pbTtsEvent && window.__pbTtsEvent($safeId, $safeType);",
                null
            )
        }
    }

    private fun notifyVoicesChanged() {
        if (isShutDown) return
        scope.launch(Dispatchers.Main) {
            val wv = webViewProvider() ?: return@launch
            wv.evaluateJavascript(
                "window.__pbTtsVoicesChanged && window.__pbTtsVoicesChanged();",
                null
            )
        }
    }

    companion object {
        const val JS_INTERFACE_NAME = "__PocketBoxTts"

        /**
         * Single-line standards-compatible polyfill for window.speechSynthesis and
         * SpeechSynthesisUtterance backed by Android native TextToSpeech.
         * Only activates when the WebView lacks native speechSynthesis support.
         */
        val SPEECH_POLYFILL_JS: String = """
(function(){if((window.speechSynthesis&&typeof window.speechSynthesis.speak==='function')||!window.$JS_INTERFACE_NAME)return;var map=new Map(),seq=1,speaking=false,vcListeners=[];function Utterance(t){this.text=t==null?'':String(t);this.lang='en-US';this.rate=1;this.pitch=1;this.volume=1;this.voice=null;this.onstart=null;this.onend=null;this.onerror=null;this._l={};}Utterance.prototype.addEventListener=function(t,fn){(this._l[t]=this._l[t]||[]).push(fn);};Utterance.prototype.removeEventListener=function(t,fn){if(!this._l[t])return;this._l[t]=this._l[t].filter(function(x){return x!==fn;});};function fire(u,type){var ev={type:type,utterance:u};try{if(typeof u['on'+type]==='function')u['on'+type](ev);}catch(e){}if(u._l&&u._l[type]){u._l[type].forEach(function(fn){try{fn(ev);}catch(e){}});}}window.__pbTtsEvent=function(id,type){var u=map.get(id);if(!u)return;if(type==='start'){speaking=true;fire(u,'start');}else{map.delete(id);speaking=map.size>0;fire(u,type==='end'?'end':'error');}};window.__pbTtsVoicesChanged=function(){var ev={type:'voiceschanged'};try{if(window.speechSynthesis&&typeof window.speechSynthesis.onvoiceschanged==='function')window.speechSynthesis.onvoiceschanged(ev);}catch(e){}vcListeners.forEach(function(fn){try{fn(ev);}catch(e){}});};window.SpeechSynthesisUtterance=Utterance;window.speechSynthesis={get speaking(){return speaking;},get pending(){return map.size>0;},get paused(){return false;},onvoiceschanged:null,addEventListener:function(t,fn){if(t==='voiceschanged'&&typeof fn==='function')vcListeners.push(fn);},removeEventListener:function(t,fn){if(t==='voiceschanged')vcListeners=vcListeners.filter(function(x){return x!==fn;});},getVoices:function(){try{return JSON.parse(window.$JS_INTERFACE_NAME.getVoicesJson()||'[]');}catch(e){return [];}},speak:function(u){if(!u)return;var id='tts_'+(seq++);map.set(id,u);var lang=(u.voice&&u.voice.lang)||u.lang||'en-US';var rate=Number(u.rate)||1;var pitch=Number(u.pitch)||1;window.$JS_INTERFACE_NAME.speak(id,String(u.text||''),String(lang),rate,pitch);},cancel:function(){map.clear();speaking=false;window.$JS_INTERFACE_NAME.cancel();},pause:function(){},resume:function(){}};})();
        """.trim().replace("\n", "")
    }
}
