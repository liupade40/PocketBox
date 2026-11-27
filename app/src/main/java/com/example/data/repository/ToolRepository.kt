package com.example.data.repository

import android.net.Uri
import com.example.data.db.HtmlToolDao
import com.example.data.model.HtmlToolEntity
import com.example.data.model.PendingImportPreview
import com.example.data.model.ThemeMode
import com.example.data.model.ToolEditableFile
import com.example.data.model.ToolSortOption
import com.example.data.prefs.AppPreferences
import com.example.data.prefs.AppPreferencesRepository
import com.example.data.storage.BuiltInToolsCatalog
import com.example.data.storage.ToolPackageManager
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.io.OutputStream

class ToolRepository(
    private val dao: HtmlToolDao,
    val packageManager: ToolPackageManager,
    private val prefs: AppPreferencesRepository
) {

    val allToolsFlow: Flow<List<HtmlToolEntity>> = dao.observeAllTools()
    val preferencesFlow: Flow<AppPreferences> = prefs.preferencesFlow

    fun observeTool(toolId: String): Flow<HtmlToolEntity?> = dao.observeToolById(toolId)

    suspend fun getTool(toolId: String): HtmlToolEntity? = dao.getToolById(toolId)

    suspend fun ensureBuiltInToolsSeeded() {
        if (prefs.isBuiltInSeeded() && dao.getToolCount() > 0) return
        val existingCount = dao.getToolCount()
        if (existingCount == 0) {
            val now = System.currentTimeMillis()
            val entities = BuiltInToolsCatalog.tools.mapIndexed { idx, spec ->
                val stats = packageManager.installSingleHtml(
                    htmlContent = spec.htmlContent,
                    toolId = spec.id
                )
                HtmlToolEntity(
                    id = spec.id,
                    title = spec.title,
                    description = spec.description,
                    category = spec.category,
                    tags = spec.tags,
                    accentColorIndex = spec.accentColorIndex,
                    iconKey = spec.iconKey,
                    entryFile = stats.entryFile,
                    isZipBundle = false,
                    isPinned = spec.isPinned,
                    offlineOnly = true,
                    fileSizeBytes = stats.fileSizeBytes,
                    fileCount = stats.fileCount,
                    createdAt = now - (idx * 1000L),
                    lastOpenedAt = if (spec.isPinned) now - (idx * 500L) else 0L,
                    openCount = 0
                )
            }
            dao.insertTools(entities)
        }
        prefs.markBuiltInSeeded()
    }

    suspend fun inspectUri(uri: Uri): PendingImportPreview = packageManager.inspectUriForImport(uri)

    suspend fun inspectUrl(rawUrl: String): PendingImportPreview =
        packageManager.inspectUrlForImport(rawUrl)

    fun inspectRawHtml(rawHtml: String): PendingImportPreview =
        packageManager.inspectRawHtmlForImport(rawHtml)

    fun cleanupImportPreview(preview: PendingImportPreview?) {
        packageManager.cleanupTempFile(preview?.downloadedTempFile)
    }

    suspend fun importToolFromPreview(
        preview: PendingImportPreview,
        title: String,
        description: String,
        category: String,
        tags: String,
        accentColorIndex: Int,
        iconKey: String,
        offlineOnly: Boolean
    ): HtmlToolEntity {
        val toolId = packageManager.newToolId()
        val stats = when {
            preview.downloadedTempFile != null -> packageManager.installFromLocalFile(
                file = preview.downloadedTempFile,
                isZipHint = preview.isZip,
                toolId = toolId
            )
            preview.sourceUri != null -> packageManager.installFromUri(
                uri = preview.sourceUri,
                isZipHint = preview.isZip,
                toolId = toolId
            )
            preview.rawHtmlText != null -> packageManager.installSingleHtml(
                htmlContent = preview.rawHtmlText,
                toolId = toolId
            )
            else -> throw IllegalArgumentException("没有可导入的内容")
        }

        val entity = HtmlToolEntity(
            id = stats.toolId,
            title = title.trim().ifBlank { preview.suggestedTitle },
            description = description.trim(),
            category = category.trim().ifBlank { "效率" },
            tags = tags.trim(),
            accentColorIndex = accentColorIndex,
            iconKey = iconKey,
            entryFile = stats.entryFile,
            isZipBundle = stats.isZipBundle,
            isPinned = false,
            offlineOnly = offlineOnly,
            sourceUrl = preview.sourceUrl,
            fileSizeBytes = stats.fileSizeBytes,
            fileCount = stats.fileCount,
            createdAt = System.currentTimeMillis(),
            lastOpenedAt = System.currentTimeMillis(),
            openCount = 0
        )
        dao.insertTool(entity)
        return entity
    }

    suspend fun createBlankOrPastedTool(
        title: String,
        category: String,
        tags: String,
        accentColorIndex: Int,
        iconKey: String,
        initialHtml: String?
    ): HtmlToolEntity {
        val cleanTitle = title.trim().ifBlank { "新建小工具" }
        val html = initialHtml?.takeIf { it.isNotBlank() }
            ?: BuiltInToolsCatalog.blankStarterHtml(cleanTitle)
        val stats = packageManager.installSingleHtml(htmlContent = html)
        val entity = HtmlToolEntity(
            id = stats.toolId,
            title = cleanTitle,
            description = if (initialHtml.isNullOrBlank()) "本地新建 HTML 小工具" else "粘贴代码创建的 HTML 小工具",
            category = category.trim().ifBlank { "效率" },
            tags = tags.trim(),
            accentColorIndex = accentColorIndex,
            iconKey = iconKey,
            entryFile = stats.entryFile,
            isZipBundle = false,
            isPinned = false,
            offlineOnly = false,
            fileSizeBytes = stats.fileSizeBytes,
            fileCount = stats.fileCount,
            createdAt = System.currentTimeMillis(),
            lastOpenedAt = System.currentTimeMillis(),
            openCount = 0
        )
        dao.insertTool(entity)
        return entity
    }

    suspend fun updateToolMetadata(tool: HtmlToolEntity) = dao.updateTool(tool)

    suspend fun replaceToolPackageFromUri(
        tool: HtmlToolEntity,
        uri: Uri
    ): Pair<HtmlToolEntity, Boolean> {
        val stats = packageManager.replaceFromUri(tool.id, uri)
        val updated = tool.copy(
            entryFile = stats.entryFile,
            isZipBundle = stats.isZipBundle,
            fileSizeBytes = stats.fileSizeBytes,
            fileCount = stats.fileCount
        )
        dao.updateTool(updated)
        return updated to stats.detectedExternalCdn
    }

    suspend fun replaceToolPackageFromHtml(
        tool: HtmlToolEntity,
        htmlContent: String
    ): Pair<HtmlToolEntity, Boolean> {
        val stats = packageManager.replaceWithSingleHtml(tool.id, htmlContent)
        val updated = tool.copy(
            entryFile = stats.entryFile,
            isZipBundle = stats.isZipBundle,
            fileSizeBytes = stats.fileSizeBytes,
            fileCount = stats.fileCount
        )
        dao.updateTool(updated)
        return updated to stats.detectedExternalCdn
    }

    suspend fun replaceToolPackageFromUrl(
        tool: HtmlToolEntity,
        rawUrl: String
    ): Pair<HtmlToolEntity, Boolean> {
        val (stats, normalizedUrl) = packageManager.replaceFromUrl(tool.id, rawUrl)
        val updated = tool.copy(
            entryFile = stats.entryFile,
            isZipBundle = stats.isZipBundle,
            sourceUrl = normalizedUrl,
            fileSizeBytes = stats.fileSizeBytes,
            fileCount = stats.fileCount
        )
        dao.updateTool(updated)
        return updated to stats.detectedExternalCdn
    }

    suspend fun setPinned(toolId: String, pinned: Boolean) = dao.setPinned(toolId, pinned)

    suspend fun setOfflineOnly(toolId: String, offlineOnly: Boolean) {
        dao.setOfflineOnly(toolId, offlineOnly)
        if (offlineOnly) {
            dao.setAllowCorsProxy(toolId, false)
        }
    }

    suspend fun setAllowCorsProxy(toolId: String, allowCorsProxy: Boolean) {
        dao.setAllowCorsProxy(toolId, allowCorsProxy)
    }

    suspend fun recordOpen(toolId: String) = dao.recordToolOpen(toolId, System.currentTimeMillis())

    suspend fun deleteTool(toolId: String) {
        dao.deleteToolById(toolId)
        packageManager.deleteToolFiles(toolId)
    }

    suspend fun listEditableFiles(toolId: String): List<ToolEditableFile> =
        packageManager.listEditableFiles(toolId)

    suspend fun readToolFile(toolId: String, relativePath: String): String =
        packageManager.readToolFile(toolId, relativePath)

    suspend fun saveToolFile(toolId: String, relativePath: String, content: String) {
        val (sizeBytes, fileCount) = packageManager.writeToolFile(toolId, relativePath, content)
        dao.updateStorageStats(toolId, sizeBytes, fileCount)
    }

    suspend fun prepareShareExport(tool: HtmlToolEntity): File =
        packageManager.prepareExportFileForShare(tool)

    suspend fun writeExportToStream(tool: HtmlToolEntity, outputStream: OutputStream) =
        packageManager.writeExportToStream(tool, outputStream)

    fun suggestedExportFilename(tool: HtmlToolEntity): Pair<String, String> =
        packageManager.suggestedExportFilename(tool)

    suspend fun setThemeMode(mode: ThemeMode) = prefs.setThemeMode(mode)
    suspend fun setSortOption(option: ToolSortOption) = prefs.setSortOption(option)
    suspend fun setDefaultImmersive(immersive: Boolean) = prefs.setDefaultImmersive(immersive)
}
