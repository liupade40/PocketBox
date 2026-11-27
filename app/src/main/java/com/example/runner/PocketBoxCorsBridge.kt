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
 * Provides transparent cross-origin fetch() and XMLHttpRequest (Axios / Angular HttpClient / jQuery)
 * support when the user explicitly enables the per-tool "Allow CORS Proxy" toggle.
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
        proxyRequest(callId, url, method, headersJson, body, false)
    }

    @JavascriptInterface
    fun proxyRequest(
        callId: String,
        url: String,
        method: String,
        headersJson: String?,
        body: String?,
        isBodyBase64: Boolean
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
                val bodyBytes = when {
                    body == null -> null
                    isBodyBase64 -> Base64.decode(body, Base64.DEFAULT)
                    else -> body.toByteArray(Charsets.UTF_8)
                }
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
                    put("finalUrl", response.finalUrl.ifBlank { url })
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
         * Lightweight fetch() and XMLHttpRequest shim injected only when the per-tool CORS proxy
         * toggle is ON. Routes cross-origin public HTTPS requests (including Axios / Angular
         * HttpClient XHR calls and fetch calls carrying bodies) through the native SSRF-guarded
         * bridge while keeping same-origin requests completely native.
         */
        val FETCH_SHIM_JS = """
            (function() {
              if (window.__pbCorsInstalled || !window.$JS_INTERFACE_NAME) return;
              window.__pbCorsInstalled = true;
              const pending = new Map();
              let seq = 1;

              function base64ToBytes(b64) {
                const bin = atob(b64 || '');
                const bytes = new Uint8Array(bin.length);
                for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
                return bytes;
              }

              function bytesToBase64(bytes) {
                let bin = '';
                const chunk = 8192;
                for (let i = 0; i < bytes.length; i += chunk) {
                  bin += String.fromCharCode.apply(null, bytes.subarray(i, i + chunk));
                }
                return btoa(bin);
              }

              function normalizeBody(rawBody) {
                if (rawBody == null) return Promise.resolve({ body: null, isBase64: false, contentType: null });
                if (typeof rawBody === 'string') return Promise.resolve({ body: rawBody, isBase64: false, contentType: null });
                if (rawBody instanceof URLSearchParams) {
                  return Promise.resolve({
                    body: rawBody.toString(),
                    isBase64: false,
                    contentType: 'application/x-www-form-urlencoded;charset=UTF-8'
                  });
                }
                if (rawBody instanceof ArrayBuffer) {
                  return Promise.resolve({ body: bytesToBase64(new Uint8Array(rawBody)), isBase64: true, contentType: null });
                }
                if (ArrayBuffer.isView(rawBody)) {
                  const u8 = new Uint8Array(rawBody.buffer, rawBody.byteOffset, rawBody.byteLength);
                  return Promise.resolve({ body: bytesToBase64(u8), isBase64: true, contentType: null });
                }
                if (typeof Blob !== 'undefined' && rawBody instanceof Blob) {
                  return rawBody.arrayBuffer().then(function(buf) {
                    return {
                      body: bytesToBase64(new Uint8Array(buf)),
                      isBase64: true,
                      contentType: rawBody.type || null
                    };
                  });
                }
                return Promise.resolve(null);
              }

              function hasHeader(headersObj, name) {
                const target = name.toLowerCase();
                return Object.keys(headersObj).some(function(k) { return k.toLowerCase() === target; });
              }

              function dispatchNative(url, method, headersObj, bodyStr, isBase64) {
                const id = 'pb_' + (seq++);
                return new Promise(function(resolve, reject) {
                  pending.set(id, { resolve: resolve, reject: reject });
                  window.$JS_INTERFACE_NAME.proxyRequest(
                    id,
                    url,
                    method,
                    JSON.stringify(headersObj || {}),
                    bodyStr,
                    !!isBase64
                  );
                });
              }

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
                  entry.resolve(data);
                } catch (e) {
                  entry.reject(e);
                }
              };

              // 1. Bridge cross-origin HTTPS fetch() requests carrying bodies (POST/PUT/PATCH/etc.)
              const origFetch = window.fetch.bind(window);
              window.fetch = function(input, init) {
                try {
                  const isReqObj = typeof Request !== 'undefined' && input instanceof Request;
                  const reqUrl = typeof input === 'string' ? input : (input && input.url ? input.url : String(input));
                  const parsed = new URL(reqUrl, window.location.href);
                  const method = ((init && init.method) || (isReqObj && input.method) || 'GET').toUpperCase();
                  const isCrossOriginHttps = parsed.protocol === 'https:' && parsed.origin !== window.location.origin;
                  const hasExplicitBody = !!(init && init.body != null);
                  const needsBridge = isCrossOriginHttps && (
                    method === 'POST' || method === 'PUT' || method === 'PATCH' || hasExplicitBody
                  );
                  if (!needsBridge) {
                    return origFetch(input, init);
                  }
                  const headersObj = {};
                  const h = (init && init.headers) || (isReqObj && input.headers);
                  if (h instanceof Headers) {
                    h.forEach(function(v, k) { headersObj[k] = v; });
                  } else if (Array.isArray(h)) {
                    h.forEach(function(pair) { headersObj[pair[0]] = pair[1]; });
                  } else if (h && typeof h === 'object') {
                    Object.keys(h).forEach(function(k) { headersObj[k] = String(h[k]); });
                  }

                  const bodyPromise = hasExplicitBody
                    ? normalizeBody(init.body)
                    : (isReqObj && method !== 'GET' && method !== 'HEAD'
                        ? input.clone().arrayBuffer().then(function(buf) {
                            return buf.byteLength > 0
                              ? { body: bytesToBase64(new Uint8Array(buf)), isBase64: true, contentType: null }
                              : { body: null, isBase64: false, contentType: null };
                          })
                        : Promise.resolve({ body: null, isBase64: false, contentType: null }));

                  return bodyPromise.then(function(norm) {
                    if (!norm) return origFetch(input, init);
                    if (norm.contentType && !hasHeader(headersObj, 'content-type')) {
                      headersObj['Content-Type'] = norm.contentType;
                    }
                    return dispatchNative(parsed.toString(), method, headersObj, norm.body, norm.isBase64)
                      .then(function(data) {
                        const bytes = base64ToBytes(data.bodyBase64);
                        const noBodyStatus = data.status === 204 || data.status === 205 || data.status === 304;
                        return new Response(noBodyStatus ? null : bytes, {
                          status: data.status,
                          statusText: data.statusText || '',
                          headers: data.headers || {}
                        });
                      });
                  });
                } catch (e) {
                  return origFetch(input, init);
                }
              };

              // 2. Bridge cross-origin HTTPS XMLHttpRequest (Axios / Angular HttpClient / jQuery)
              const XHRProto = window.XMLHttpRequest && window.XMLHttpRequest.prototype;
              if (XHRProto) {
                const origOpen = XHRProto.open;
                const origSend = XHRProto.send;
                const origSetHeader = XHRProto.setRequestHeader;
                const origAbort = XHRProto.abort;
                const origGetHeader = XHRProto.getResponseHeader;
                const origGetAllHeaders = XHRProto.getAllResponseHeaders;

                function defineXhrProp(xhr, prop, value) {
                  Object.defineProperty(xhr, prop, {
                    configurable: true,
                    enumerable: true,
                    get: function() { return value; }
                  });
                }

                function clearXhrOverrides(xhr) {
                  ['readyState', 'status', 'statusText', 'responseURL', 'response', 'responseText', 'responseXML']
                    .forEach(function(p) {
                      if (Object.prototype.hasOwnProperty.call(xhr, p)) {
                        try { delete xhr[p]; } catch (e) {}
                      }
                    });
                }

                XHRProto.open = function(method, url, async) {
                  clearXhrOverrides(this);
                  this._pbUseBridge = false;
                  this._pbHeaders = {};
                  this._pbRespHeaders = null;
                  this._pbAborted = false;
                  this._pbTimer = null;
                  try {
                    const isAsync = async !== false;
                    const parsed = new URL(String(url), window.location.href);
                    const isCrossOriginHttps = parsed.protocol === 'https:' && parsed.origin !== window.location.origin;
                    if (isAsync && isCrossOriginHttps) {
                      this._pbUseBridge = true;
                      this._pbMethod = String(method || 'GET').toUpperCase();
                      this._pbUrl = parsed.toString();
                      defineXhrProp(this, 'readyState', 1);
                      defineXhrProp(this, 'status', 0);
                      defineXhrProp(this, 'statusText', '');
                      defineXhrProp(this, 'responseURL', '');
                      defineXhrProp(this, 'response', '');
                      defineXhrProp(this, 'responseText', '');
                      defineXhrProp(this, 'responseXML', null);
                      this.dispatchEvent(new Event('readystatechange'));
                      return;
                    }
                  } catch (e) {}
                  return origOpen.apply(this, arguments);
                };

                XHRProto.setRequestHeader = function(name, value) {
                  if (this._pbUseBridge) {
                    const existing = this._pbHeaders[name];
                    this._pbHeaders[name] = existing ? (existing + ', ' + String(value)) : String(value);
                    return;
                  }
                  return origSetHeader.apply(this, arguments);
                };

                XHRProto.getResponseHeader = function(name) {
                  if (this._pbUseBridge) {
                    if (!this._pbRespHeaders || !name) return null;
                    const target = String(name).toLowerCase();
                    const keys = Object.keys(this._pbRespHeaders);
                    for (let i = 0; i < keys.length; i++) {
                      if (keys[i].toLowerCase() === target) return this._pbRespHeaders[keys[i]];
                    }
                    return null;
                  }
                  return origGetHeader.apply(this, arguments);
                };

                XHRProto.getAllResponseHeaders = function() {
                  if (this._pbUseBridge) {
                    if (!this._pbRespHeaders) return '';
                    return Object.keys(this._pbRespHeaders).map(function(k) {
                      return k.toLowerCase() + ': ' + this._pbRespHeaders[k];
                    }, this).join('\r\n') + (Object.keys(this._pbRespHeaders).length ? '\r\n' : '');
                  }
                  return origGetAllHeaders.apply(this, arguments);
                };

                XHRProto.abort = function() {
                  if (this._pbUseBridge) {
                    this._pbAborted = true;
                    if (this._pbTimer) { clearTimeout(this._pbTimer); this._pbTimer = null; }
                    defineXhrProp(this, 'readyState', 0);
                    defineXhrProp(this, 'status', 0);
                    defineXhrProp(this, 'statusText', '');
                    this.dispatchEvent(new ProgressEvent('abort'));
                    this.dispatchEvent(new ProgressEvent('loadend'));
                    return;
                  }
                  return origAbort.apply(this, arguments);
                };

                XHRProto.send = function(body) {
                  if (!this._pbUseBridge) {
                    return origSend.apply(this, arguments);
                  }
                  const xhr = this;
                  const headersObj = Object.assign({}, xhr._pbHeaders);
                  if (xhr.timeout && xhr.timeout > 0) {
                    xhr._pbTimer = setTimeout(function() {
                      if (xhr._pbAborted) return;
                      xhr._pbAborted = true;
                      defineXhrProp(xhr, 'readyState', 4);
                      defineXhrProp(xhr, 'status', 0);
                      defineXhrProp(xhr, 'statusText', '');
                      xhr.dispatchEvent(new Event('readystatechange'));
                      xhr.dispatchEvent(new ProgressEvent('timeout'));
                      xhr.dispatchEvent(new ProgressEvent('loadend'));
                    }, xhr.timeout);
                  }
                  xhr.dispatchEvent(new ProgressEvent('loadstart'));

                  normalizeBody(body).then(function(norm) {
                    if (xhr._pbAborted) return;
                    if (!norm) {
                      throw new TypeError('Unsupported XHR body type for CORS proxy');
                    }
                    if (norm.contentType && !hasHeader(headersObj, 'content-type')) {
                      headersObj['Content-Type'] = norm.contentType;
                    }
                    return dispatchNative(xhr._pbUrl, xhr._pbMethod, headersObj, norm.body, norm.isBase64);
                  }).then(function(data) {
                    if (!data || xhr._pbAborted) return;
                    if (xhr._pbTimer) { clearTimeout(xhr._pbTimer); xhr._pbTimer = null; }
                    const bytes = base64ToBytes(data.bodyBase64);
                    const respHeaders = data.headers || {};
                    xhr._pbRespHeaders = respHeaders;
                    const ct = xhr.getResponseHeader('content-type') || 'application/octet-stream';
                    const textVal = new TextDecoder('utf-8').decode(bytes);
                    const rType = (xhr.responseType || '').toLowerCase();
                    let respVal = textVal;
                    if (rType === 'json') {
                      try { respVal = textVal ? JSON.parse(textVal) : null; } catch (e) { respVal = null; }
                    } else if (rType === 'arraybuffer') {
                      respVal = bytes.buffer;
                    } else if (rType === 'blob') {
                      respVal = new Blob([bytes], { type: ct });
                    }

                    defineXhrProp(xhr, 'status', data.status);
                    defineXhrProp(xhr, 'statusText', data.statusText || '');
                    defineXhrProp(xhr, 'responseURL', data.finalUrl || xhr._pbUrl);
                    defineXhrProp(xhr, 'response', respVal);
                    if (rType === '' || rType === 'text') {
                      defineXhrProp(xhr, 'responseText', textVal);
                    }
                    defineXhrProp(xhr, 'readyState', 2);
                    xhr.dispatchEvent(new Event('readystatechange'));
                    defineXhrProp(xhr, 'readyState', 3);
                    xhr.dispatchEvent(new Event('readystatechange'));
                    defineXhrProp(xhr, 'readyState', 4);
                    xhr.dispatchEvent(new Event('readystatechange'));
                    xhr.dispatchEvent(new ProgressEvent('load', { lengthComputable: true, loaded: bytes.length, total: bytes.length }));
                    xhr.dispatchEvent(new ProgressEvent('loadend', { lengthComputable: true, loaded: bytes.length, total: bytes.length }));
                  }).catch(function() {
                    if (xhr._pbAborted) return;
                    if (xhr._pbTimer) { clearTimeout(xhr._pbTimer); xhr._pbTimer = null; }
                    defineXhrProp(xhr, 'readyState', 4);
                    defineXhrProp(xhr, 'status', 0);
                    defineXhrProp(xhr, 'statusText', '');
                    xhr.dispatchEvent(new Event('readystatechange'));
                    xhr.dispatchEvent(new ProgressEvent('error'));
                    xhr.dispatchEvent(new ProgressEvent('loadend'));
                  });
                };
              }
            })();
        """.trimIndent()
    }
}
