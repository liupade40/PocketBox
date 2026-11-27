package com.example.runner

import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebView
import com.example.data.model.ConsoleLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Provides transparent cross-origin fetch() support for requests carrying bodies (POST/PUT/PATCH)
 * when the user explicitly enables the per-tool "Allow CORS Proxy" toggle.
 *
 * Security invariants:
 * - Active ONLY while allowCorsProxy == true && offlineOnly == false.
 * - Delegates every outbound request to [CorsProxyClient], enforcing HTTPS-only public hosts
 *   and blocking loopback/private/link-local/metadata IP ranges.
 * - Uses JSONObject serialization when returning results to JavaScript.
 */
class PocketBoxCorsBridge(
    private val webViewProvider: () -> WebView?,
    private val scope: CoroutineScope,
    private val corsProxyClient: CorsProxyClient,
    private val isCorsProxyActive: () -> Boolean,
    private val onLog: (ConsoleLevel, String) -> Unit
) {

    @JavascriptInterface
    fun proxyFetch(
        callId: String,
        url: String,
        method: String,
        headersJson: String?,
        body: String?
    ) {
        if (!isCorsProxyActive()) {
            deliverError(callId, "原生跨域代理未开启或处于纯离线模式")
            return
        }

        scope.launch(Dispatchers.IO) {
            try {
                val headers = linkedMapOf<String, String>()
                if (!headersJson.isNullOrBlank()) {
                    val obj = JSONObject(headersJson)
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        headers[k] = obj.optString(k, "")
                    }
                }
                val bodyBytes = body?.toByteArray(Charsets.UTF_8)
                val response = corsProxyClient.execute(
                    urlString = url,
                    method = method,
                    requestHeaders = headers,
                    requestBody = bodyBytes
                )

                val respHeadersJson = JSONObject()
                response.headers.forEach { (k, v) -> respHeadersJson.put(k, v) }
                val payload = JSONObject().apply {
                    put("ok", true)
                    put("status", response.statusCode)
                    put("statusText", response.reasonPhrase)
                    put("headers", respHeadersJson)
                    put("bodyBase64", Base64.encodeToString(response.body, Base64.NO_WRAP))
                }
                deliverResult(callId, payload)
            } catch (e: Exception) {
                val msg = e.message ?: "跨域代理请求失败"
                onLog(ConsoleLevel.WARN, "跨域代理已拦截或失败：$msg")
                deliverError(callId, msg)
            }
        }
    }

    private fun deliverError(callId: String, message: String) {
        val payload = JSONObject().apply {
            put("ok", false)
            put("error", message)
        }
        scope.launch(Dispatchers.Main) {
            deliverResult(callId, payload)
        }
    }

    private suspend fun deliverResult(callId: String, payload: JSONObject) {
        withContext(Dispatchers.Main) {
            val wv = webViewProvider() ?: return@withContext
            val safeId = JSONObject.quote(callId)
            val safePayload = JSONObject.quote(payload.toString())
            wv.evaluateJavascript(
                "window.__pbCorsResolve && window.__pbCorsResolve($safeId, $safePayload);",
                null
            )
        }
    }

    companion object {
        const val JS_INTERFACE_NAME = "__PocketBoxCors"

        /**
         * Lightweight fetch() shim injected only when the per-tool CORS proxy toggle is ON.
         * Routes cross-origin HTTPS requests with bodies (POST/PUT/PATCH) through the native
         * SSRF-guarded bridge while letting same-origin and simple GET requests flow directly
         * through VirtualOriginInterceptor.
         */
        val FETCH_SHIM_JS = """
            (function() {
              if (window.__pbCorsInstalled || !window.$JS_INTERFACE_NAME) return;
              window.__pbCorsInstalled = true;
              const pending = new Map();
              let seq = 1;
              window.__pbCorsResolve = function(id, rawJson) {
                const entry = pending.get(id);
                if (!entry) return;
                pending.delete(id);
                try {
                  const data = JSON.parse(rawJson);
                  if (!data.ok) {
                    entry.reject(new TypeError(data.error || 'CORS Proxy request failed'));
                    return;
                  }
                  const bin = atob(data.bodyBase64 || '');
                  const bytes = new Uint8Array(bin.length);
                  for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
                  entry.resolve(new Response(bytes, {
                    status: data.status,
                    statusText: data.statusText || '',
                    headers: data.headers || {}
                  }));
                } catch (e) {
                  entry.reject(e);
                }
              };
              const origFetch = window.fetch.bind(window);
              window.fetch = function(input, init) {
                try {
                  const reqUrl = typeof input === 'string' ? input : (input && input.url ? input.url : String(input));
                  const parsed = new URL(reqUrl, window.location.href);
                  const method = ((init && init.method) || (typeof input !== 'string' && input && input.method) || 'GET').toUpperCase();
                  const isCrossOriginHttps = parsed.protocol === 'https:' && parsed.origin !== window.location.origin;
                  const needsBodyBridge = isCrossOriginHttps && (method === 'POST' || method === 'PUT' || method === 'PATCH' || (init && init.body != null));
                  if (!needsBodyBridge) {
                    return origFetch(input, init);
                  }
                  const headersObj = {};
                  const h = (init && init.headers) || (typeof input !== 'string' && input && input.headers);
                  if (h instanceof Headers) {
                    h.forEach((v, k) => { headersObj[k] = v; });
                  } else if (Array.isArray(h)) {
                    h.forEach(([k, v]) => { headersObj[k] = v; });
                  } else if (h && typeof h === 'object') {
                    Object.keys(h).forEach(k => { headersObj[k] = String(h[k]); });
                  }
                  let bodyStr = null;
                  if (init && init.body != null) {
                    if (typeof init.body === 'string') bodyStr = init.body;
                    else if (init.body instanceof URLSearchParams) bodyStr = init.body.toString();
                    else return origFetch(input, init);
                  }
                  const id = 'pb_' + (seq++);
                  return new Promise((resolve, reject) => {
                    pending.set(id, { resolve, reject });
                    window.$JS_INTERFACE_NAME.proxyFetch(id, parsed.toString(), method, JSON.stringify(headersObj), bodyStr);
                  });
                } catch (e) {
                  return origFetch(input, init);
                }
              };
            })();
        """.trimIndent()
    }
}
