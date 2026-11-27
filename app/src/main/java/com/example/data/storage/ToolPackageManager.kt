package com.example.data.storage

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.HtmlToolEntity
import com.example.data.model.PendingImportPreview
import com.example.data.model.ToolEditableFile
import com.example.runner.CorsProxyClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class PackagedToolStats(
    val toolId: String,
    val entryFile: String,
    val isZipBundle: Boolean,
    val fileSizeBytes: Long,
    val fileCount: Int,
    val detectedTitle: String?,
    val detectedExternalCdn: Boolean
)

class ToolPackageManager(private val context: Context) {

    companion object {
        private const val TOOLS_ROOT_NAME = "tools"
        private const val EXPORTS_CACHE_NAME = "exports"
        private const val URL_IMPORTS_CACHE_NAME = "url_imports"
        private const val MAX_ZIP_ENTRIES = 500
        private const val MAX_UNPACKED_BYTES = 50L * 1024L * 1024L // 50 MB
        private const val MAX_SINGLE_HTML_BYTES = 15L * 1024L * 1024L // 15 MB
        private const val MAX_REMOTE_DOWNLOAD_BYTES = 30L * 1024L * 1024L // 30 MB
        private const val MAX_EDITABLE_FILE_BYTES = 2L * 1024L * 1024L // 2 MB
        private const val MAX_REMOTE_REDIRECTS = 5
        private const val REMOTE_CONNECT_TIMEOUT_MS = 15_000
        private const val REMOTE_READ_TIMEOUT_MS = 30_000

        private val EDITABLE_EXTENSIONS = setOf(
            "html", "htm", "css", "js", "mjs", "cjs", "json", "svg", "txt", "md", "xml"
        )

        private val TITLE_REGEX = Regex(
            pattern = "<title[^>]*>(.*?)</title>",
            options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )

        private val EXTERNAL_CDN_REGEX = Regex(
            pattern = """(?:src|href)\s*=\s*["']https?://""",
            options = setOf(RegexOption.IGNORE_CASE)
        )

        private val GITHUB_BLOB_REGEX = Regex(
            pattern = """^https://github\.com/([^/]+)/([^/]+)/blob/(.+)$""",
            options = setOf(RegexOption.IGNORE_CASE)
        )
    }

    private val urlValidator = CorsProxyClient()

    private val toolsRootDir: File
        get() = File(context.filesDir, TOOLS_ROOT_NAME).apply { if (!exists()) mkdirs() }

    private val exportsCacheDir: File
        get() = File(context.cacheDir, EXPORTS_CACHE_NAME).apply { if (!exists()) mkdirs() }

    private val urlImportsCacheDir: File
        get() = File(context.cacheDir, URL_IMPORTS_CACHE_NAME).apply { if (!exists()) mkdirs() }

    fun getToolDir(toolId: String): File {
        val safeId = sanitizeToolId(toolId)
        val dir = File(toolsRootDir, safeId)
        val canonicalRoot = toolsRootDir.canonicalFile
        val canonicalDir = dir.canonicalFile
        require(
            canonicalDir == canonicalRoot ||
                canonicalDir.path.startsWith(canonicalRoot.path + File.separator)
        ) {
            "Invalid tool directory boundary"
        }
        return canonicalDir
    }

    /**
     * Resolves a relative file path inside a tool's private directory with strict canonical
     * path confinement to prevent path traversal attacks.
     */
    fun resolveSafeFile(toolId: String, relativePath: String): File? {
        val toolRoot = getToolDir(toolId).canonicalFile
        val cleaned = relativePath
            .substringBefore('?')
            .substringBefore('#')
            .trimStart('/')
        if (cleaned.isEmpty() || cleaned.contains('\u0000')) return null
        val candidate = File(toolRoot, cleaned).canonicalFile
        if (!candidate.path.startsWith(toolRoot.path + File.separator)) {
            return null
        }
        return candidate
    }

    fun newToolId(): String =
        UUID.randomUUID().toString().replace("-", "").take(12).lowercase(Locale.ROOT)

    suspend fun inspectUriForImport(uri: Uri): PendingImportPreview = withContext(Dispatchers.IO) {
        val displayName = resolveDisplayName(uri)
        val mimeType = context.contentResolver.getType(uri).orEmpty().lowercase(Locale.ROOT)
        val isZip = displayName.lowercase(Locale.ROOT).endsWith(".zip") ||
            mimeType.contains("zip")

        if (isZip) {
            val baseName = displayName.removeSuffix(".zip").removeSuffix(".ZIP").ifBlank { "网页工具包" }
            val inspection = peekZipMetadata(uri)
            PendingImportPreview(
                sourceUri = uri,
                suggestedTitle = inspection.first?.take(40) ?: baseName,
                isZip = true,
                detectedExternalCdn = inspection.second,
                sourceDisplayName = displayName
            )
        } else {
            val htmlPreview = readLimitedUtf8(uri, 256 * 1024)
            val parsedTitle = extractHtmlTitle(htmlPreview)
            val fallbackName = displayName
                .removeSuffix(".html").removeSuffix(".HTML")
                .removeSuffix(".htm").removeSuffix(".HTM")
                .ifBlank { "HTML 小工具" }
            PendingImportPreview(
                sourceUri = uri,
                suggestedTitle = parsedTitle?.take(40) ?: fallbackName,
                isZip = false,
                detectedExternalCdn = EXTERNAL_CDN_REGEX.containsMatchIn(htmlPreview),
                sourceDisplayName = displayName
            )
        }
    }

    fun inspectRawHtmlForImport(rawHtml: String): PendingImportPreview {
        val title = extractHtmlTitle(rawHtml)?.take(40) ?: "粘贴的 HTML 工具"
        return PendingImportPreview(
            sourceUri = null,
            rawHtmlText = rawHtml,
            suggestedTitle = title,
            isZip = false,
            detectedExternalCdn = EXTERNAL_CDN_REGEX.containsMatchIn(rawHtml),
            sourceDisplayName = "文本分享"
        )
    }

    /**
     * Downloads a remote public HTTPS .html or .zip package to a temporary cache file
     * (enforcing SSRF protections and size limits) and returns an import preview.
     */
    suspend fun inspectUrlForImport(rawUrl: String): PendingImportPreview = withContext(Dispatchers.IO) {
        val normalizedUrl = normalizeRemoteUrl(rawUrl)
        val downloaded = downloadRemoteFile(normalizedUrl)
        try {
            val isZip = isZipFile(downloaded.file, downloaded.fileName, downloaded.contentType)
            if (isZip) {
                val baseName = downloaded.fileName
                    .removeSuffix(".zip").removeSuffix(".ZIP")
                    .ifBlank { "远端网页工具包" }
                val inspection = peekZipMetadataFromFile(downloaded.file)
                PendingImportPreview(
                    sourceUri = null,
                    downloadedTempFile = downloaded.file,
                    sourceUrl = normalizedUrl,
                    suggestedTitle = inspection.first?.take(40) ?: baseName,
                    isZip = true,
                    detectedExternalCdn = inspection.second,
                    sourceDisplayName = downloaded.fileName.ifBlank { normalizedUrl }
                )
            } else {
                val htmlPreview = FileInputStream(downloaded.file).use {
                    readStreamUpTo(it, 256 * 1024).toString(Charsets.UTF_8)
                }
                val parsedTitle = extractHtmlTitle(htmlPreview)
                val fallbackName = downloaded.fileName
                    .removeSuffix(".html").removeSuffix(".HTML")
                    .removeSuffix(".htm").removeSuffix(".HTM")
                    .ifBlank { Uri.parse(normalizedUrl).host ?: "远端 HTML 小工具" }
                PendingImportPreview(
                    sourceUri = null,
                    downloadedTempFile = downloaded.file,
                    sourceUrl = normalizedUrl,
                    suggestedTitle = parsedTitle?.take(40) ?: fallbackName,
                    isZip = false,
                    detectedExternalCdn = EXTERNAL_CDN_REGEX.containsMatchIn(htmlPreview),
                    sourceDisplayName = downloaded.fileName.ifBlank { normalizedUrl }
                )
            }
        } catch (e: Exception) {
            downloaded.file.delete()
            throw e
        }
    }

    fun cleanupTempFile(file: File?) {
        runCatching {
            if (file != null && file.exists()) {
                val canonicalCache = urlImportsCacheDir.canonicalPath
                if (file.canonicalPath.startsWith(canonicalCache + File.separator)) {
                    file.delete()
                }
            }
        }
    }

    suspend fun installSingleHtml(
        htmlContent: String,
        toolId: String = newToolId()
    ): PackagedToolStats = withContext(Dispatchers.IO) {
        val bytes = htmlContent.toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_SINGLE_HTML_BYTES) { "HTML 文件过大（超过 15MB 限制）" }

        val targetDir = getToolDir(toolId)
        if (targetDir.exists()) targetDir.deleteRecursively()
        targetDir.mkdirs()

        val indexFile = File(targetDir, "index.html")
        indexFile.writeBytes(bytes)

        PackagedToolStats(
            toolId = toolId,
            entryFile = "index.html",
            isZipBundle = false,
            fileSizeBytes = bytes.size.toLong(),
            fileCount = 1,
            detectedTitle = extractHtmlTitle(htmlContent),
            detectedExternalCdn = EXTERNAL_CDN_REGEX.containsMatchIn(htmlContent)
        )
    }

    suspend fun installFromUri(
        uri: Uri,
        isZipHint: Boolean,
        toolId: String = newToolId()
    ): PackagedToolStats = withContext(Dispatchers.IO) {
        if (isZipHint) {
            installZipFromUri(uri, toolId)
        } else {
            val content = readLimitedUtf8(uri, MAX_SINGLE_HTML_BYTES.toInt())
            installSingleHtml(content, toolId)
        }
    }

    /**
     * Atomically replaces an existing tool's files inside tools/<toolId>/ via a staging directory.
     * Preserves the exact toolId (and therefore its isolated WebView localStorage/IndexedDB origin).
     * If parsing or extraction fails, the original tool directory remains completely untouched.
     */
    suspend fun replaceFromUri(
        toolId: String,
        uri: Uri
    ): PackagedToolStats = withContext(Dispatchers.IO) {
        val displayName = resolveDisplayName(uri)
        val mimeType = context.contentResolver.getType(uri).orEmpty().lowercase(Locale.ROOT)
        val isZip = displayName.lowercase(Locale.ROOT).endsWith(".zip") || mimeType.contains("zip")

        val stagingId = "${sanitizeToolId(toolId)}_stg_${UUID.randomUUID().toString().take(6)}"
        val stagingDir = getToolDir(stagingId)
        try {
            val stagedStats = if (isZip) {
                installZipFromUri(uri, stagingId)
            } else {
                val content = readLimitedUtf8(uri, MAX_SINGLE_HTML_BYTES.toInt())
                installSingleHtml(content, stagingId)
            }
            swapStagingIntoTarget(stagingDir, getToolDir(toolId))
            stagedStats.copy(toolId = sanitizeToolId(toolId))
        } catch (e: Exception) {
            if (stagingDir.exists()) stagingDir.deleteRecursively()
            throw e
        }
    }

    suspend fun installFromLocalFile(
        file: File,
        isZipHint: Boolean,
        toolId: String = newToolId()
    ): PackagedToolStats = withContext(Dispatchers.IO) {
        try {
            if (isZipHint || hasZipMagicBytes(file)) {
                FileInputStream(file).use { fis ->
                    installZipFromStream(fis, toolId)
                }
            } else {
                require(file.length() <= MAX_SINGLE_HTML_BYTES) { "HTML 文件过大（超过 15MB 限制）" }
                val content = file.readText(Charsets.UTF_8)
                installSingleHtml(content, toolId)
            }
        } finally {
            cleanupTempFile(file)
        }
    }

    suspend fun replaceFromUrl(
        toolId: String,
        rawUrl: String
    ): Pair<PackagedToolStats, String> = withContext(Dispatchers.IO) {
        val normalizedUrl = normalizeRemoteUrl(rawUrl)
        val downloaded = downloadRemoteFile(normalizedUrl)
        val stagingId = "${sanitizeToolId(toolId)}_stg_${UUID.randomUUID().toString().take(6)}"
        val stagingDir = getToolDir(stagingId)
        try {
            val isZip = isZipFile(downloaded.file, downloaded.fileName, downloaded.contentType)
            val stagedStats = if (isZip) {
                FileInputStream(downloaded.file).use { fis ->
                    installZipFromStream(fis, stagingId)
                }
            } else {
                require(downloaded.file.length() <= MAX_SINGLE_HTML_BYTES) { "HTML 文件过大（超过 15MB 限制）" }
                val content = downloaded.file.readText(Charsets.UTF_8)
                installSingleHtml(content, stagingId)
            }
            swapStagingIntoTarget(stagingDir, getToolDir(toolId))
            stagedStats.copy(toolId = sanitizeToolId(toolId)) to normalizedUrl
        } catch (e: Exception) {
            if (stagingDir.exists()) stagingDir.deleteRecursively()
            throw e
        } finally {
            cleanupTempFile(downloaded.file)
        }
    }

    suspend fun replaceWithSingleHtml(
        toolId: String,
        htmlContent: String
    ): PackagedToolStats = withContext(Dispatchers.IO) {
        val stagingId = "${sanitizeToolId(toolId)}_stg_${UUID.randomUUID().toString().take(6)}"
        val stagingDir = getToolDir(stagingId)
        try {
            val stagedStats = installSingleHtml(htmlContent, stagingId)
            swapStagingIntoTarget(stagingDir, getToolDir(toolId))
            stagedStats.copy(toolId = sanitizeToolId(toolId))
        } catch (e: Exception) {
            if (stagingDir.exists()) stagingDir.deleteRecursively()
            throw e
        }
    }

    private fun swapStagingIntoTarget(stagingDir: File, targetDir: File) {
        val backupDir = File(toolsRootDir, "${targetDir.name}_bak_${UUID.randomUUID().toString().take(6)}")
        val hadTarget = targetDir.exists()
        if (hadTarget) {
            if (!targetDir.renameTo(backupDir)) {
                targetDir.copyRecursively(backupDir, overwrite = true)
                targetDir.deleteRecursively()
            }
        }
        try {
            if (!stagingDir.renameTo(targetDir)) {
                stagingDir.copyRecursively(targetDir, overwrite = true)
                stagingDir.deleteRecursively()
            }
            if (backupDir.exists()) backupDir.deleteRecursively()
        } catch (e: Exception) {
            if (targetDir.exists()) targetDir.deleteRecursively()
            if (backupDir.exists()) {
                if (!backupDir.renameTo(targetDir)) {
                    backupDir.copyRecursively(targetDir, overwrite = true)
                    backupDir.deleteRecursively()
                }
            }
            throw e
        }
    }

    private fun installZipFromUri(uri: Uri, toolId: String): PackagedToolStats {
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("无法读取所选压缩包文件")
        return inputStream.use { raw ->
            installZipFromStream(raw, toolId)
        }
    }

    private fun installZipFromStream(rawStream: InputStream, toolId: String): PackagedToolStats {
        val targetDir = getToolDir(toolId)
        if (targetDir.exists()) targetDir.deleteRecursively()
        targetDir.mkdirs()

        var entryCount = 0
        var totalBytes = 0L

        try {
            ZipInputStream(BufferedInputStream(rawStream)).use { zis ->
                    val buffer = ByteArray(8192)
                    var entry: ZipEntry? = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name.replace('\\', '/').trimStart('/')
                        // Skip macOS metadata folders and empty entries
                        if (name.isEmpty() || name.startsWith("__MACOSX/") || name.endsWith("/.DS_Store")) {
                            zis.closeEntry()
                            entry = zis.nextEntry
                            continue
                        }

                        entryCount++
                        if (entryCount > MAX_ZIP_ENTRIES) {
                            throw IllegalArgumentException("压缩包文件数量超过上限（最多 $MAX_ZIP_ENTRIES 个文件）")
                        }

                        val destFile = File(targetDir, name).canonicalFile
                        // Zip-Slip canonical boundary check
                        if (!destFile.path.startsWith(targetDir.canonicalPath + File.separator)) {
                            throw SecurityException("压缩包包含不安全的路径：$name")
                        }

                        if (entry.isDirectory) {
                            destFile.mkdirs()
                        } else {
                            destFile.parentFile?.mkdirs()
                            FileOutputStream(destFile).use { fos ->
                                var read = zis.read(buffer)
                                while (read != -1) {
                                    totalBytes += read
                                    if (totalBytes > MAX_UNPACKED_BYTES) {
                                        throw IllegalArgumentException("压缩包解压体积超过 50MB 安全限制")
                                    }
                                    fos.write(buffer, 0, read)
                                    read = zis.read(buffer)
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
            }

            // If ZIP had a single top-level wrapper folder (e.g., my-tool/index.html), unwrap cleanly
            unwrapSingleRootDirectoryIfNeeded(targetDir)

            val allFiles = targetDir.walkTopDown().filter { it.isFile }.toList()
            if (allFiles.isEmpty()) {
                throw IllegalArgumentException("压缩包内未找到可用文件")
            }

            val entryFile = detectEntryHtml(targetDir, allFiles)
                ?: throw IllegalArgumentException("压缩包内未找到 .html 入口文件")

            val entryContent = runCatching {
                File(targetDir, entryFile).readText(Charsets.UTF_8).take(256 * 1024)
            }.getOrDefault("")

            val exactBytes = allFiles.sumOf { it.length() }
            return PackagedToolStats(
                toolId = toolId,
                entryFile = entryFile,
                isZipBundle = allFiles.size > 1,
                fileSizeBytes = exactBytes,
                fileCount = allFiles.size,
                detectedTitle = extractHtmlTitle(entryContent),
                detectedExternalCdn = EXTERNAL_CDN_REGEX.containsMatchIn(entryContent)
            )
        } catch (e: Exception) {
            targetDir.deleteRecursively()
            throw e
        }
    }

    suspend fun listEditableFiles(toolId: String): List<ToolEditableFile> = withContext(Dispatchers.IO) {
        val root = getToolDir(toolId)
        if (!root.exists()) return@withContext emptyList()
        val rootPath = root.canonicalPath
        root.walkTopDown()
            .filter { it.isFile }
            .filter { file ->
                val ext = file.extension.lowercase(Locale.ROOT)
                ext in EDITABLE_EXTENSIONS && file.length() <= MAX_EDITABLE_FILE_BYTES
            }
            .map { file ->
                val rel = file.canonicalPath
                    .removePrefix(rootPath)
                    .trimStart(File.separatorChar)
                    .replace(File.separatorChar, '/')
                ToolEditableFile(relativePath = rel, sizeBytes = file.length())
            }
            .sortedWith(
                compareBy<ToolEditableFile>(
                    { !it.relativePath.equals("index.html", ignoreCase = true) },
                    { !it.relativePath.endsWith(".html", ignoreCase = true) },
                    { it.relativePath.lowercase(Locale.ROOT) }
                )
            )
            .toList()
    }

    suspend fun readToolFile(toolId: String, relativePath: String): String = withContext(Dispatchers.IO) {
        val file = resolveSafeFile(toolId, relativePath)
            ?: throw SecurityException("非法文件路径")
        require(file.exists() && file.isFile) { "文件不存在：$relativePath" }
        require(file.length() <= MAX_EDITABLE_FILE_BYTES) { "文件过大，暂不支持直接编辑" }
        file.readText(Charsets.UTF_8)
    }

    suspend fun writeToolFile(toolId: String, relativePath: String, content: String): Pair<Long, Int> =
        withContext(Dispatchers.IO) {
            val file = resolveSafeFile(toolId, relativePath)
                ?: throw SecurityException("非法文件路径")
            val bytes = content.toByteArray(Charsets.UTF_8)
            require(bytes.size <= MAX_SINGLE_HTML_BYTES) { "内容超出单文件大小限制" }
            file.parentFile?.mkdirs()
            file.writeBytes(bytes)
            computeDirectoryStats(toolId)
        }

    suspend fun deleteToolFiles(toolId: String) = withContext(Dispatchers.IO) {
        val dir = getToolDir(toolId)
        if (dir.exists()) {
            dir.deleteRecursively()
        }
    }

    /**
     * Prepares an exportable file (.html for single-file tools, .zip for multi-file tools)
     * in cacheDir/exports/ for sharing via FileProvider.
     */
    suspend fun prepareExportFileForShare(tool: HtmlToolEntity): File = withContext(Dispatchers.IO) {
        val safeBase = sanitizeFilename(tool.title)
        val dir = getToolDir(tool.id)
        val allFiles = dir.walkTopDown().filter { it.isFile }.toList()
        val exportAsZip = tool.isZipBundle || allFiles.size > 1

        val outFile = File(
            exportsCacheDir,
            if (exportAsZip) "$safeBase.zip" else "$safeBase.html"
        )
        FileOutputStream(outFile).use { fos ->
            writeExportToStream(tool, fos)
        }
        outFile
    }

    /**
     * Streams the tool's .html or repackaged .zip directly into a SAF OutputStream.
     */
    suspend fun writeExportToStream(tool: HtmlToolEntity, outputStream: OutputStream) =
        withContext(Dispatchers.IO) {
            val dir = getToolDir(tool.id)
            val allFiles = dir.walkTopDown().filter { it.isFile }.toList()
            val exportAsZip = tool.isZipBundle || allFiles.size > 1

            if (!exportAsZip) {
                val entry = resolveSafeFile(tool.id, tool.entryFile)
                    ?: allFiles.firstOrNull()
                    ?: throw IllegalStateException("未找到可导出的 HTML 文件")
                FileInputStream(entry).use { fis -> fis.copyTo(outputStream) }
            } else {
                val rootPath = dir.canonicalPath
                ZipOutputStream(outputStream).use { zos ->
                    allFiles.forEach { file ->
                        val rel = file.canonicalPath
                            .removePrefix(rootPath)
                            .trimStart(File.separatorChar)
                            .replace(File.separatorChar, '/')
                        zos.putNextEntry(ZipEntry(rel))
                        FileInputStream(file).use { fis -> fis.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
            }
        }

    fun suggestedExportFilename(tool: HtmlToolEntity): Pair<String, String> {
        val safeBase = sanitizeFilename(tool.title)
        return if (tool.isZipBundle || tool.fileCount > 1) {
            "$safeBase.zip" to "application/zip"
        } else {
            "$safeBase.html" to "text/html"
        }
    }

    private fun computeDirectoryStats(toolId: String): Pair<Long, Int> {
        val root = getToolDir(toolId)
        val files = root.walkTopDown().filter { it.isFile }.toList()
        return files.sumOf { it.length() } to files.size
    }

    private fun unwrapSingleRootDirectoryIfNeeded(targetDir: File) {
        val children = targetDir.listFiles()?.filter { !it.name.startsWith(".") }.orEmpty()
        if (children.size == 1 && children.first().isDirectory) {
            val wrapper = children.first()
            val innerChildren = wrapper.listFiles().orEmpty()
            val hasHtmlInside = wrapper.walkTopDown().any {
                it.isFile && (it.extension.equals("html", true) || it.extension.equals("htm", true))
            }
            if (hasHtmlInside && innerChildren.isNotEmpty()) {
                innerChildren.forEach { child ->
                    val dest = File(targetDir, child.name)
                    if (!child.renameTo(dest)) {
                        child.copyRecursively(dest, overwrite = true)
                        child.deleteRecursively()
                    }
                }
                wrapper.deleteRecursively()
            }
        }
    }

    private fun detectEntryHtml(root: File, files: List<File>): String? {
        val rootPath = root.canonicalPath
        val relPaths = files.map {
            it.canonicalPath.removePrefix(rootPath).trimStart(File.separatorChar)
                .replace(File.separatorChar, '/')
        }
        relPaths.firstOrNull { it.equals("index.html", ignoreCase = true) }?.let { return it }
        relPaths.firstOrNull { it.equals("index.htm", ignoreCase = true) }?.let { return it }
        relPaths.filter { it.endsWith("/index.html", ignoreCase = true) }
            .minByOrNull { it.count { c -> c == '/' } }?.let { return it }
        return relPaths
            .filter { it.endsWith(".html", true) || it.endsWith(".htm", true) }
            .minByOrNull { it.count { c -> c == '/' } }
    }

    private data class RemoteDownloadResult(
        val file: File,
        val fileName: String,
        val contentType: String
    )

    private fun normalizeRemoteUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        require(trimmed.isNotEmpty()) { "请输入下载地址" }
        val withScheme = if (!trimmed.contains("://")) "https://$trimmed" else trimmed
        val uri = Uri.parse(withScheme)
        require(uri.scheme.equals("https", ignoreCase = true)) {
            "仅支持安全的 HTTPS 链接"
        }
        val githubMatch = GITHUB_BLOB_REGEX.matchEntire(withScheme)
        return if (githubMatch != null) {
            val owner = githubMatch.groupValues[1]
            val repo = githubMatch.groupValues[2]
            val rest = githubMatch.groupValues[3]
            "https://raw.githubusercontent.com/$owner/$repo/$rest"
        } else {
            withScheme
        }
    }

    private fun downloadRemoteFile(initialUrl: String): RemoteDownloadResult {
        var currentUrl = initialUrl
        for (hop in 0..MAX_REMOTE_REDIRECTS) {
            urlValidator.validatePublicHttpsUrl(currentUrl)
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = REMOTE_CONNECT_TIMEOUT_MS
                readTimeout = REMOTE_READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", "text/html,application/zip,application/octet-stream,*/*")
                setRequestProperty("User-Agent", "PocketBox-Android/1.0")
            }
            try {
                val status = conn.responseCode
                if (status in listOf(301, 302, 303, 307, 308)) {
                    val loc = conn.getHeaderField("Location")
                        ?: throw IllegalStateException("下载链接重定向缺少目标地址")
                    if (hop == MAX_REMOTE_REDIRECTS) {
                        throw IllegalStateException("重定向次数过多")
                    }
                    val resolved = URL(URL(currentUrl), loc).toString()
                    urlValidator.validatePublicHttpsUrl(resolved)
                    currentUrl = resolved
                    continue
                }
                if (status !in 200..299) {
                    throw IllegalStateException("远端服务器返回错误状态（HTTP $status）")
                }

                val contentType = conn.contentType.orEmpty().lowercase(Locale.ROOT)
                val fileName = parseFilenameFromHeaderOrUrl(
                    conn.getHeaderField("Content-Disposition"),
                    currentUrl
                )
                val tempFile = File(urlImportsCacheDir, "dl_${UUID.randomUUID().toString().take(10)}.tmp")
                var total = 0L
                try {
                    conn.inputStream.use { input ->
                        FileOutputStream(tempFile).use { fos ->
                            val buf = ByteArray(8192)
                            while (true) {
                                val n = input.read(buf)
                                if (n <= 0) break
                                total += n
                                if (total > MAX_REMOTE_DOWNLOAD_BYTES) {
                                    throw IllegalArgumentException("远端文件超过 30MB 安全限制")
                                }
                                fos.write(buf, 0, n)
                            }
                        }
                    }
                } catch (e: Exception) {
                    tempFile.delete()
                    throw e
                }
                if (total == 0L) {
                    tempFile.delete()
                    throw IllegalArgumentException("下载到的文件内容为空")
                }
                return RemoteDownloadResult(
                    file = tempFile,
                    fileName = fileName,
                    contentType = contentType
                )
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("下载未能完成")
    }

    private fun parseFilenameFromHeaderOrUrl(contentDisposition: String?, url: String): String {
        if (!contentDisposition.isNullOrBlank()) {
            val utf8Match = Regex("""filename\*\s*=\s*UTF-8''([^;\s]+)""", RegexOption.IGNORE_CASE)
                .find(contentDisposition)
            if (utf8Match != null) {
                val decoded = runCatching { URLDecoder.decode(utf8Match.groupValues[1], "UTF-8") }.getOrNull()
                if (!decoded.isNullOrBlank()) return decoded.substringAfterLast('/')
            }
            val plainMatch = Regex("""filename\s*=\s*"?([^";\r\n]+)"?""", RegexOption.IGNORE_CASE)
                .find(contentDisposition)
            if (plainMatch != null) {
                val name = plainMatch.groupValues[1].trim()
                if (name.isNotBlank()) return name.substringAfterLast('/')
            }
        }
        val segment = Uri.parse(url).lastPathSegment?.substringAfterLast('/').orEmpty()
        return segment.substringBefore('?').substringBefore('#').ifBlank { "tool.html" }
    }

    private fun hasZipMagicBytes(file: File): Boolean {
        if (!file.exists() || file.length() < 4) return false
        return runCatching {
            FileInputStream(file).use { fis ->
                val sig = ByteArray(4)
                fis.read(sig) == 4 &&
                    sig[0] == 0x50.toByte() &&
                    sig[1] == 0x4B.toByte() &&
                    (sig[2] == 0x03.toByte() || sig[2] == 0x05.toByte() || sig[2] == 0x07.toByte())
            }
        }.getOrDefault(false)
    }

    private fun isZipFile(file: File, fileName: String, contentType: String): Boolean {
        if (hasZipMagicBytes(file)) return true
        if (fileName.lowercase(Locale.ROOT).endsWith(".zip")) return true
        return contentType.contains("zip")
    }

    private fun peekZipMetadata(uri: Uri): Pair<String?, Boolean> {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { raw ->
                peekZipMetadataFromStream(raw)
            } ?: (null to false)
        }.getOrDefault(null to false)
    }

    private fun peekZipMetadataFromFile(file: File): Pair<String?, Boolean> {
        return runCatching {
            FileInputStream(file).use { raw ->
                peekZipMetadataFromStream(raw)
            }
        }.getOrDefault(null to false)
    }

    private fun peekZipMetadataFromStream(raw: InputStream): Pair<String?, Boolean> {
        var title: String? = null
        var hasCdn = false
        ZipInputStream(BufferedInputStream(raw)).use { zis ->
            var count = 0
            var entry = zis.nextEntry
            while (entry != null && count < 80) {
                count++
                val lower = entry.name.lowercase(Locale.ROOT)
                if (!entry.isDirectory && !lower.startsWith("__macosx/") &&
                    (lower.endsWith("index.html") || lower.endsWith(".html"))
                ) {
                    val bytes = readStreamUpTo(zis, 128 * 1024)
                    val text = bytes.toString(Charsets.UTF_8)
                    title = extractHtmlTitle(text) ?: title
                    if (EXTERNAL_CDN_REGEX.containsMatchIn(text)) hasCdn = true
                    if (lower.endsWith("index.html")) break
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return title to hasCdn
    }

    private fun readLimitedUtf8(uri: Uri, maxBytes: Int): String {
        val raw = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("无法打开所选文件")
        return raw.use { readStreamUpTo(it, maxBytes).toString(Charsets.UTF_8) }
    }

    private fun readStreamUpTo(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            val allowed = minOf(n, maxBytes - total)
            if (allowed > 0) {
                baos.write(buf, 0, allowed)
                total += allowed
            }
            if (total >= maxBytes) break
        }
        return baos.toByteArray()
    }

    private fun resolveDisplayName(uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val name = cursor.getString(idx)
                            if (!name.isNullOrBlank()) return name
                        }
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "tool.html"
    }

    private fun extractHtmlTitle(html: String): String? {
        val match = TITLE_REGEX.find(html) ?: return null
        return match.groupValues[1]
            .replace(Regex("\\s+"), " ")
            .trim()
            .takeIf { it.isNotEmpty() }
    }

    private fun sanitizeToolId(id: String): String =
        id.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_-]"), "").ifBlank { "tool" }

    private fun sanitizeFilename(name: String): String =
        name.trim()
            .replace(Regex("""[\\/:*?"<>|\s]+"""), "_")
            .trim('_')
            .take(48)
            .ifBlank { "pocketbox_tool" }
}
