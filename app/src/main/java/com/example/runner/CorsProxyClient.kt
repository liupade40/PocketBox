package com.example.runner

import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URL
import java.util.Locale

data class CorsProxyResponse(
    val statusCode: Int,
    val reasonPhrase: String,
    val mimeType: String,
    val charset: String?,
    val headers: Map<String, String>,
    val body: ByteArray,
    val finalUrl: String = ""
)

/**
 * SSRF-hardened native HTTPS proxy for local HTML micro-tools when the user explicitly enables
 * the per-tool "Allow CORS Proxy" toggle.
 *
 * Security invariants:
 * - Only allows HTTPS requests to public Internet hosts.
 * - Resolves DNS and blocks loopback, link-local (including cloud metadata 169.254.169.254),
 *   private RFC1918, CGNAT (100.64.0.0/10), IPv6 ULA, and multicast addresses.
 * - Manually validates every redirect target (max 3 hops) against the same SSRF rules.
 * - Never forwards browser cookies; caps response size at 10 MB.
 */
class CorsProxyClient {

    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 20_000
        private const val MAX_REDIRECTS = 3
        private const val MAX_RESPONSE_BYTES = 10 * 1024 * 1024 // 10 MB

        private val FORBIDDEN_REQUEST_HEADERS = setOf(
            "host",
            "origin",
            "referer",
            "cookie",
            "connection",
            "content-length",
            "transfer-encoding",
            "sec-fetch-site",
            "sec-fetch-mode",
            "sec-fetch-dest",
            "sec-ch-ua",
            "sec-ch-ua-mobile",
            "sec-ch-ua-platform"
        )

        private val FORBIDDEN_RESPONSE_HEADERS = setOf(
            "access-control-allow-origin",
            "access-control-allow-credentials",
            "access-control-allow-methods",
            "access-control-allow-headers",
            "access-control-expose-headers",
            "set-cookie",
            "set-cookie2",
            "transfer-encoding",
            "content-encoding"
        )
    }

    fun execute(
        urlString: String,
        method: String,
        requestHeaders: Map<String, String> = emptyMap(),
        requestBody: ByteArray? = null
    ): CorsProxyResponse {
        val cleanMethod = method.uppercase(Locale.ROOT).takeIf {
            it in setOf("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE")
        } ?: throw SecurityException("不支持的 HTTP 方法：$method")

        var currentUrl = urlString
        var currentMethod = cleanMethod
        var currentBody = requestBody

        for (hop in 0..MAX_REDIRECTS) {
            validatePublicHttpsUrl(currentUrl)

            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = currentMethod
                setRequestProperty("Accept-Encoding", "identity")
                requestHeaders.forEach { (key, value) ->
                    val lower = key.lowercase(Locale.ROOT)
                    if (lower !in FORBIDDEN_REQUEST_HEADERS &&
                        !value.contains('\r') && !value.contains('\n')
                    ) {
                        setRequestProperty(key, value)
                    }
                }
            }

            try {
                if (currentBody != null && currentMethod in setOf("POST", "PUT", "PATCH", "DELETE")) {
                    connection.doOutput = true
                    connection.outputStream.use { os -> os.write(currentBody) }
                }

                val status = connection.responseCode
                val reason = connection.responseMessage?.takeIf { it.isNotBlank() } ?: "OK"

                if (status in listOf(301, 302, 303, 307, 308)) {
                    val location = connection.getHeaderField("Location")
                        ?: throw IllegalStateException("重定向缺少目标地址")
                    if (hop == MAX_REDIRECTS) {
                        throw IllegalStateException("重定向次数超过安全上限")
                    }
                    val resolved = URL(URL(currentUrl), location).toString()
                    validatePublicHttpsUrl(resolved)
                    currentUrl = resolved
                    if (status == 303 || ((status == 301 || status == 302) && currentMethod == "POST")) {
                        currentMethod = "GET"
                        currentBody = null
                    }
                    continue
                }

                val stream: InputStream? = if (status in 200..399) {
                    runCatching { connection.inputStream }.getOrNull()
                } else {
                    runCatching { connection.errorStream }.getOrNull()
                }

                val bodyBytes = if (currentMethod == "HEAD" || stream == null) {
                    ByteArray(0)
                } else {
                    readBounded(stream, MAX_RESPONSE_BYTES)
                }

                val rawContentType = connection.contentType ?: "application/octet-stream"
                val mimeType = rawContentType.substringBefore(';').trim()
                    .ifBlank { "application/octet-stream" }
                val charset = rawContentType.substringAfter("charset=", "")
                    .substringBefore(';')
                    .trim()
                    .takeIf { it.isNotEmpty() }

                val safeHeaders = linkedMapOf<String, String>()
                connection.headerFields.forEach { (k, values) ->
                    if (!k.isNullOrBlank() && !values.isNullOrEmpty()) {
                        val lower = k.lowercase(Locale.ROOT)
                        if (lower !in FORBIDDEN_RESPONSE_HEADERS) {
                            safeHeaders[k] = values.joinToString(", ")
                        }
                    }
                }

                return CorsProxyResponse(
                    statusCode = status,
                    reasonPhrase = reason,
                    mimeType = mimeType,
                    charset = charset,
                    headers = safeHeaders,
                    body = bodyBytes,
                    finalUrl = currentUrl
                )
            } finally {
                connection.disconnect()
            }
        }

        throw IllegalStateException("请求未能完成")
    }

    fun validatePublicHttpsUrl(urlString: String) {
        val uri = Uri.parse(urlString)
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "https") {
            throw SecurityException("跨域代理仅允许 HTTPS 公网请求")
        }
        val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.')
            ?: throw SecurityException("无效的目标域名")
        if (host.isEmpty() ||
            host == "localhost" ||
            host.endsWith(".local") ||
            host.endsWith(".internal") ||
            host.endsWith(".localhost")
        ) {
            throw SecurityException("已拦截对本机或内网域名的请求：$host")
        }

        val addresses = try {
            InetAddress.getAllByName(host)
        } catch (e: Exception) {
            throw IllegalStateException("域名解析失败：$host")
        }
        if (addresses.isEmpty()) {
            throw IllegalStateException("域名未解析到有效地址：$host")
        }

        addresses.forEach { addr ->
            if (isDisallowedAddress(addr)) {
                throw SecurityException("已拦截对内网/保留 IP 地址的访问：$host")
            }
        }
    }

    private fun isDisallowedAddress(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress ||
            addr.isLoopbackAddress ||
            addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress ||
            addr.isMulticastAddress
        ) {
            return true
        }
        val bytes = addr.address
        if (addr is Inet4Address && bytes.size == 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            // 0.0.0.0/8, 10.0.0.0/8, 127.0.0.0/8
            if (b0 == 0 || b0 == 10 || b0 == 127) return true
            // 100.64.0.0/10 (Carrier-Grade NAT)
            if (b0 == 100 && b1 in 64..127) return true
            // 169.254.0.0/16 (Link-local / Cloud metadata)
            if (b0 == 169 && b1 == 254) return true
            // 172.16.0.0/12
            if (b0 == 172 && b1 in 16..31) return true
            // 192.168.0.0/16
            if (b0 == 192 && b1 == 168) return true
            // 198.18.0.0/15 (Benchmarking)
            if (b0 == 198 && (b1 == 18 || b1 == 19)) return true
            // 224.0.0.0/4 & 240.0.0.0/4 (Multicast / Reserved)
            if (b0 >= 224) return true
        } else if (addr is Inet6Address && bytes.size == 16) {
            val b0 = bytes[0].toInt() and 0xFF
            // fc00::/7 Unique Local Address
            if ((b0 and 0xFE) == 0xFC) return true
            // IPv4-mapped IPv6 ::ffff:a.b.c.d
            val isV4Mapped = (0..9).all { bytes[it] == 0.toByte() } &&
                bytes[10] == 0xFF.toByte() && bytes[11] == 0xFF.toByte()
            if (isV4Mapped) {
                val mappedV4 = InetAddress.getByAddress(bytes.copyOfRange(12, 16))
                if (isDisallowedAddress(mappedV4)) return true
            }
        }
        return false
    }

    private fun readBounded(input: InputStream, maxBytes: Int): ByteArray {
        input.use { stream ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val n = stream.read(buf)
                if (n <= 0) break
                total += n
                if (total > maxBytes) {
                    throw IllegalStateException("响应体积超过 10MB 安全限制")
                }
                out.write(buf, 0, n)
            }
            return out.toByteArray()
        }
    }
}
