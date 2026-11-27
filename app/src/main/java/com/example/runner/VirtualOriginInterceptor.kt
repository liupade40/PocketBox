package com.example.runner

import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import com.example.data.model.ConsoleLevel
import com.example.data.model.HtmlToolEntity
import com.example.data.storage.ToolPackageManager
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.net.URLDecoder
import java.util.Locale

/**
 * Intercepts requests to each tool's isolated virtual HTTPS origin (https://t-<id>.tool.local/)
 * and serves assets directly from the tool's private sandbox directory with strict canonical path
 * confinement, accurate MIME types, optional strict offline isolation, and optional SSRF-guarded
 * native CORS proxying for external public HTTPS APIs.
 */
class VirtualOriginInterceptor(
    private val tool: HtmlToolEntity,
    private val packageManager: ToolPackageManager,
    private val corsProxyClient: CorsProxyClient,
    private val isOfflineOnlyProvider: () -> Boolean,
    private val isCorsProxyEnabledProvider: () -> Boolean,
    private val onBlockedRequest: (ConsoleLevel, String) -> Unit
) {

    fun shouldIntercept(request: WebResourceRequest): WebResourceResponse? {
        val uri = request.url ?: return blockedResponse(403, "Invalid URL")
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()

        // 1. Strictly block dangerous local schemes
        if (scheme == "file" || scheme == "content" || scheme == "ftp") {
            onBlockedRequest(ConsoleLevel.WARN, "已拦截不安全的本地协议请求：$uri")
            return blockedResponse(403, "Blocked Scheme")
        }

        // 2. Serve tool-local assets from the tool's dedicated virtual HTTPS origin
        if (scheme == "https" && host == tool.virtualHost.lowercase(Locale.ROOT)) {
            return serveLocalAsset(request, uri)
        }

        // 3. Handle external network requests (e.g., CDN scripts/styles or public APIs)
        if (scheme == "http" || scheme == "https") {
            if (isOfflineOnlyProvider()) {
                onBlockedRequest(
                    ConsoleLevel.WARN,
                    "纯离线模式已拦截外部请求：${uri.host ?: uri}"
                )
                return blockedResponse(403, "Offline Mode Blocked")
            }
            if (scheme == "http") {
                onBlockedRequest(
                    ConsoleLevel.WARN,
                    "已拦截非加密 HTTP 请求：${uri.host ?: uri}"
                )
                return blockedResponse(403, "Cleartext HTTP Blocked")
            }

            // When per-tool native CORS proxy is enabled, transparently proxy public HTTPS
            // preflight OPTIONS and body-less GET/HEAD/DELETE requests with tool-scoped CORS headers.
            if (isCorsProxyEnabledProvider()) {
                return handleCorsProxiedRequest(request, uri)
            }

            // Allow standard HTTPS CDN assets when offlineOnly is off
            return null
        }

        // Allow data: / blob: handled natively by WebView
        if (scheme == "data" || scheme == "blob" || scheme == "about") {
            return null
        }

        return blockedResponse(403, "Unsupported Scheme")
    }

    fun isSameVirtualOrigin(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        val host = uri.host?.lowercase(Locale.ROOT)
        return scheme == "https" && host == tool.virtualHost.lowercase(Locale.ROOT)
    }

    private fun handleCorsProxiedRequest(
        request: WebResourceRequest,
        uri: Uri
    ): WebResourceResponse? {
        val method = request.method?.uppercase(Locale.ROOT) ?: "GET"

        // Handle CORS Preflight OPTIONS immediately after SSRF host validation
        if (method == "OPTIONS") {
            return try {
                corsProxyClient.validatePublicHttpsUrl(uri.toString())
                val requestedHeaders = request.requestHeaders
                    ?.entries
                    ?.firstOrNull { it.key.equals("Access-Control-Request-Headers", ignoreCase = true) }
                    ?.value
                    ?.takeIf { it.isNotBlank() }
                    ?: "Content-Type, Authorization, X-Requested-With, Accept"

                WebResourceResponse(
                    "text/plain",
                    "UTF-8",
                    204,
                    "No Content",
                    mapOf(
                        "Access-Control-Allow-Origin" to tool.virtualOrigin,
                        "Access-Control-Allow-Methods" to "GET, POST, PUT, PATCH, DELETE, HEAD, OPTIONS",
                        "Access-Control-Allow-Headers" to requestedHeaders,
                        "Access-Control-Max-Age" to "600",
                        "Vary" to "Origin"
                    ),
                    ByteArrayInputStream(ByteArray(0))
                )
            } catch (e: Exception) {
                onBlockedRequest(ConsoleLevel.WARN, e.message ?: "已拦截不安全的跨域预检请求")
                blockedResponse(403, "CORS Blocked")
            }
        }

        // Only proxy body-less methods in shouldInterceptRequest (POST/PUT/PATCH with bodies
        // are handled via PocketBoxCorsBridge fetch shim since WebView omits request bodies here)
        if (method !in setOf("GET", "HEAD", "DELETE")) {
            return null
        }

        return try {
            val proxied = corsProxyClient.execute(
                urlString = uri.toString(),
                method = method,
                requestHeaders = request.requestHeaders ?: emptyMap(),
                requestBody = null
            )
            val responseHeaders = linkedMapOf<String, String>().apply {
                putAll(proxied.headers)
                put("Access-Control-Allow-Origin", tool.virtualOrigin)
                put("Access-Control-Expose-Headers", "*")
                put("Vary", "Origin")
            }
            WebResourceResponse(
                proxied.mimeType,
                proxied.charset ?: if (isTextMime(proxied.mimeType)) "UTF-8" else null,
                proxied.statusCode,
                proxied.reasonPhrase,
                responseHeaders,
                ByteArrayInputStream(proxied.body)
            )
        } catch (e: SecurityException) {
            onBlockedRequest(ConsoleLevel.WARN, e.message ?: "跨域代理安全拦截：${uri.host}")
            blockedResponse(403, "Blocked Private Host")
        } catch (e: Exception) {
            onBlockedRequest(ConsoleLevel.ERROR, "跨域代理请求失败：${uri.host} (${e.message})")
            blockedResponse(502, "Proxy Error")
        }
    }

    private fun serveLocalAsset(request: WebResourceRequest, uri: Uri): WebResourceResponse {
        val rawPath = uri.encodedPath.orEmpty().trimStart('/')
        val decodedPath = runCatching {
            URLDecoder.decode(rawPath, "UTF-8")
        }.getOrDefault(rawPath)

        val targetRelPath = if (decodedPath.isEmpty()) tool.entryFile else decodedPath
        var resolvedFile = packageManager.resolveSafeFile(tool.id, targetRelPath)

        // Support directory index fallback (e.g. /sub/ -> /sub/index.html)
        if (resolvedFile != null && resolvedFile.isDirectory) {
            resolvedFile = packageManager.resolveSafeFile(
                tool.id,
                "${targetRelPath.trimEnd('/')}/index.html"
            )
        }

        // SPA History API fallback (React Router / Vue Router / Angular Router):
        // For main-frame HTML navigation routes that don't match a physical file or static asset,
        // fall back cleanly to the tool's entry HTML (typically index.html).
        if ((resolvedFile == null || !resolvedFile.exists() || !resolvedFile.isFile) &&
            shouldFallbackToSpaEntry(request, targetRelPath)
        ) {
            resolvedFile = packageManager.resolveSafeFile(tool.id, tool.entryFile)
        }

        if (resolvedFile == null || !resolvedFile.exists() || !resolvedFile.isFile) {
            onBlockedRequest(ConsoleLevel.WARN, "本地资源未找到：/$targetRelPath")
            return blockedResponse(404, "Not Found")
        }

        val mime = guessMimeType(resolvedFile)
        val encoding = if (isTextMime(mime)) "UTF-8" else null
        val headers = mapOf(
            "X-Content-Type-Options" to "nosniff",
            "Cache-Control" to "no-store",
            "Access-Control-Allow-Origin" to tool.virtualOrigin
        )

        return try {
            val stream = if (mime == "text/html" && resolvedFile.length() <= 5L * 1024L * 1024L) {
                val rawHtml = resolvedFile.readText(Charsets.UTF_8)
                val injectedHtml = injectRuntimeShims(rawHtml)
                ByteArrayInputStream(injectedHtml.toByteArray(Charsets.UTF_8))
            } else {
                FileInputStream(resolvedFile)
            }
            WebResourceResponse(
                mime,
                encoding,
                200,
                "OK",
                headers,
                stream
            )
        } catch (e: Exception) {
            onBlockedRequest(ConsoleLevel.ERROR, "读取本地文件失败：$targetRelPath (${e.message})")
            blockedResponse(500, "Read Error")
        }
    }

    private fun injectRuntimeShims(html: String): String {
        val scripts = buildString {
            append("<script>")
            append(PocketBoxTtsBridge.SPEECH_POLYFILL_JS)
            if (isCorsProxyEnabledProvider() && !isOfflineOnlyProvider()) {
                append("\n")
                append(PocketBoxCorsBridge.FETCH_SHIM_JS)
            }
            append("</script>")
        }
        val headRegex = Regex("<head[^>]*>", RegexOption.IGNORE_CASE)
        val headMatch = headRegex.find(html)
        if (headMatch != null) {
            return html.substring(0, headMatch.range.last + 1) + scripts + html.substring(headMatch.range.last + 1)
        }
        val htmlOrDoctypeRegex = Regex("(<html[^>]*>|<!doctype[^>]*>)", RegexOption.IGNORE_CASE)
        val fallbackMatch = htmlOrDoctypeRegex.find(html)
        return if (fallbackMatch != null) {
            html.substring(0, fallbackMatch.range.last + 1) + scripts + html.substring(fallbackMatch.range.last + 1)
        } else {
            scripts + html
        }
    }

    private fun blockedResponse(statusCode: Int, reason: String): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "UTF-8",
            statusCode,
            reason,
            mapOf("Cache-Control" to "no-store"),
            ByteArrayInputStream(ByteArray(0))
        )
    }

    private fun shouldFallbackToSpaEntry(request: WebResourceRequest, targetRelPath: String): Boolean {
        val method = request.method?.uppercase(Locale.ROOT) ?: "GET"
        if (method != "GET" && method != "HEAD") return false

        val acceptHeader = request.requestHeaders
            ?.entries
            ?.firstOrNull { it.key.equals("Accept", ignoreCase = true) }
            ?.value
            .orEmpty()
        val isHtmlNavigation = request.isForMainFrame || acceptHeader.contains("text/html", ignoreCase = true)
        if (!isHtmlNavigation) return false

        val lastSegment = targetRelPath.substringAfterLast('/')
        val ext = lastSegment.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext.isNotEmpty() && ext in STATIC_ASSET_EXTENSIONS) {
            return false
        }
        return true
    }

    private fun guessMimeType(file: File): String {
        return when (file.extension.lowercase(Locale.ROOT)) {
            "html", "htm" -> "text/html"
            "js", "mjs", "cjs" -> "application/javascript"
            "css" -> "text/css"
            "json", "map" -> "application/json"
            "webmanifest" -> "application/manifest+json"
            "svg" -> "image/svg+xml"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "avif" -> "image/avif"
            "ico" -> "image/x-icon"
            "woff" -> "font/woff"
            "woff2" -> "font/woff2"
            "ttf" -> "font/ttf"
            "otf" -> "font/otf"
            "wasm" -> "application/wasm"
            "xml" -> "application/xml"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "ogg" -> "audio/ogg"
            "mp4" -> "video/mp4"
            "txt", "md", "csv" -> "text/plain"
            else -> "application/octet-stream"
        }
    }

    private fun isTextMime(mime: String): Boolean {
        return mime.startsWith("text/") ||
            mime == "application/javascript" ||
            mime == "application/json" ||
            mime == "application/manifest+json" ||
            mime == "application/xml" ||
            mime == "image/svg+xml"
    }

    companion object {
        private val STATIC_ASSET_EXTENSIONS = setOf(
            "js", "mjs", "cjs", "css", "json", "map", "webmanifest",
            "svg", "png", "jpg", "jpeg", "gif", "webp", "avif", "ico",
            "woff", "woff2", "ttf", "otf", "eot", "wasm", "xml",
            "mp3", "wav", "ogg", "m4a", "mp4", "webm", "txt", "md", "csv", "pdf", "zip"
        )
    }
}
