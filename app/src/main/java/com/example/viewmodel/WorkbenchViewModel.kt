package com.example.viewmodel

import android.net.Uri
import android.webkit.WebStorage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.DefaultCategories
import com.example.data.model.HtmlToolEntity
import com.example.data.model.PendingImportPreview
import com.example.data.model.ThemeMode
import com.example.data.model.ToolSortOption
import com.example.data.repository.ToolRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.io.OutputStream

const val FILTER_ALL = "__ALL__"
const val FILTER_PINNED = "__PINNED__"

data class WorkbenchUiState(
    val allTools: List<HtmlToolEntity> = emptyList(),
    val filteredTools: List<HtmlToolEntity> = emptyList(),
    val categories: List<String> = DefaultCategories,
    val searchQuery: String = "",
    val selectedFilter: String = FILTER_ALL,
    val sortOption: ToolSortOption = ToolSortOption.RECENT,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val isImporting: Boolean = false,
    val pendingImport: PendingImportPreview? = null
)

sealed interface WorkbenchEvent {
    data class ShowMessage(val message: String) : WorkbenchEvent
    data class OpenRunner(val toolId: String) : WorkbenchEvent
    data class OpenEditor(val toolId: String) : WorkbenchEvent
    data class ShareExportFile(val file: File, val mimeType: String, val title: String) : WorkbenchEvent
    data class RequestSaveDocument(val tool: HtmlToolEntity, val fileName: String, val mimeType: String) : WorkbenchEvent
    data class RequestUpdateFile(val tool: HtmlToolEntity) : WorkbenchEvent
}

class WorkbenchViewModel(
    private val repository: ToolRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedFilter = MutableStateFlow(FILTER_ALL)
    private val isImporting = MutableStateFlow(false)
    private val pendingImport = MutableStateFlow<PendingImportPreview?>(null)

    private val _events = MutableSharedFlow<WorkbenchEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    private val _pendingSaveTool = MutableStateFlow<HtmlToolEntity?>(null)
    val pendingSaveTool: StateFlow<HtmlToolEntity?> = _pendingSaveTool.asStateFlow()

    private val _pendingUpdateTool = MutableStateFlow<HtmlToolEntity?>(null)

    val uiState: StateFlow<WorkbenchUiState> = combine(
        repository.allToolsFlow,
        repository.preferencesFlow,
        searchQuery,
        selectedFilter,
        combine(isImporting, pendingImport) { imp, prev -> imp to prev }
    ) { tools, prefs, query, filter, (importing, preview) ->
        val dynamicCategories = (DefaultCategories + tools.map { it.category })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        val q = query.trim().lowercase()
        val filtered = tools
            .filter { tool ->
                val matchesFilter = when (filter) {
                    FILTER_ALL -> true
                    FILTER_PINNED -> tool.isPinned
                    else -> tool.category.equals(filter, ignoreCase = true) ||
                        tool.tagList.any { it.equals(filter, ignoreCase = true) }
                }
                val matchesQuery = q.isEmpty() ||
                    tool.title.lowercase().contains(q) ||
                    tool.description.lowercase().contains(q) ||
                    tool.category.lowercase().contains(q) ||
                    tool.tags.lowercase().contains(q)
                matchesFilter && matchesQuery
            }
            .let { list ->
                when (prefs.sortOption) {
                    ToolSortOption.RECENT -> list.sortedWith(
                        compareByDescending<HtmlToolEntity> { it.isPinned }
                            .thenByDescending { it.lastOpenedAt }
                            .thenByDescending { it.createdAt }
                    )
                    ToolSortOption.CREATED -> list.sortedWith(
                        compareByDescending<HtmlToolEntity> { it.isPinned }
                            .thenByDescending { it.createdAt }
                    )
                    ToolSortOption.NAME -> list.sortedWith(
                        compareByDescending<HtmlToolEntity> { it.isPinned }
                            .thenBy { it.title.lowercase() }
                    )
                }
            }

        WorkbenchUiState(
            allTools = tools,
            filteredTools = filtered,
            categories = dynamicCategories,
            searchQuery = query,
            selectedFilter = filter,
            sortOption = prefs.sortOption,
            themeMode = prefs.themeMode,
            isImporting = importing,
            pendingImport = preview
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = WorkbenchUiState()
    )

    init {
        viewModelScope.launch {
            runCatching { repository.ensureBuiltInToolsSeeded() }
        }
    }

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onFilterSelect(filter: String) {
        selectedFilter.value = filter
    }

    fun resetFilters() {
        searchQuery.value = ""
        selectedFilter.value = FILTER_ALL
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun cycleThemeMode() {
        val current = uiState.value.themeMode
        val next = when (current) {
            ThemeMode.SYSTEM -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.SYSTEM
        }
        setThemeMode(next)
        emitMessage("主题已切换为：${next.label}")
    }

    fun setSortOption(option: ToolSortOption) {
        viewModelScope.launch { repository.setSortOption(option) }
    }

    fun inspectIncomingUri(uri: Uri) {
        viewModelScope.launch {
            isImporting.value = true
            runCatching { repository.inspectUri(uri) }
                .onSuccess { preview ->
                    pendingImport.value = preview
                }
                .onFailure { err ->
                    emitMessage("读取文件失败：${err.message ?: "请检查文件格式"}")
                }
            isImporting.value = false
        }
    }

    fun inspectIncomingUrl(rawUrl: String) {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            emitMessage("请输入有效的 HTTPS 链接")
            return
        }
        viewModelScope.launch {
            isImporting.value = true
            emitMessage("正在拉取远端文件…")
            runCatching { repository.inspectUrl(trimmed) }
                .onSuccess { preview ->
                    repository.cleanupImportPreview(pendingImport.value)
                    pendingImport.value = preview
                }
                .onFailure { err ->
                    emitMessage("下载失败：${err.message ?: "请检查网络或链接地址"}")
                }
            isImporting.value = false
        }
    }

    fun inspectIncomingRawHtml(rawText: String) {
        if (rawText.isBlank()) return
        repository.cleanupImportPreview(pendingImport.value)
        pendingImport.value = repository.inspectRawHtml(rawText)
    }

    fun dismissPendingImport() {
        repository.cleanupImportPreview(pendingImport.value)
        pendingImport.value = null
    }

    fun confirmImport(
        title: String,
        description: String,
        category: String,
        tags: String,
        accentColorIndex: Int,
        iconKey: String,
        offlineOnly: Boolean,
        openImmediately: Boolean = false
    ) {
        val preview = pendingImport.value ?: return
        viewModelScope.launch {
            isImporting.value = true
            runCatching {
                repository.importToolFromPreview(
                    preview = preview,
                    title = title,
                    description = description,
                    category = category,
                    tags = tags,
                    accentColorIndex = accentColorIndex,
                    iconKey = iconKey,
                    offlineOnly = offlineOnly
                )
            }.onSuccess { entity ->
                pendingImport.value = null
                emitMessage("已导入「${entity.title}」")
                if (openImmediately) {
                    _events.tryEmit(WorkbenchEvent.OpenRunner(entity.id))
                }
            }.onFailure { err ->
                emitMessage("导入失败：${err.message ?: "文件解析出错"}")
            }
            isImporting.value = false
        }
    }

    fun createNewHtmlTool(
        title: String,
        category: String,
        tags: String,
        accentColorIndex: Int,
        iconKey: String,
        pastedHtml: String?,
        openEditorAfter: Boolean
    ) {
        viewModelScope.launch {
            isImporting.value = true
            runCatching {
                repository.createBlankOrPastedTool(
                    title = title,
                    category = category,
                    tags = tags,
                    accentColorIndex = accentColorIndex,
                    iconKey = iconKey,
                    initialHtml = pastedHtml
                )
            }.onSuccess { entity ->
                emitMessage("已创建「${entity.title}」")
                if (openEditorAfter) {
                    _events.tryEmit(WorkbenchEvent.OpenEditor(entity.id))
                } else {
                    _events.tryEmit(WorkbenchEvent.OpenRunner(entity.id))
                }
            }.onFailure { err ->
                emitMessage("创建失败：${err.message ?: "未知错误"}")
            }
            isImporting.value = false
        }
    }

    fun togglePin(tool: HtmlToolEntity) {
        viewModelScope.launch {
            val next = !tool.isPinned
            repository.setPinned(tool.id, next)
            emitMessage(if (next) "已置顶「${tool.title}」" else "已取消置顶")
        }
    }

    fun updateToolMeta(
        tool: HtmlToolEntity,
        title: String,
        description: String,
        category: String,
        tags: String,
        accentColorIndex: Int,
        iconKey: String,
        offlineOnly: Boolean,
        allowCorsProxy: Boolean,
        sourceUrl: String
    ) {
        viewModelScope.launch {
            val effectiveCors = if (offlineOnly) false else allowCorsProxy
            val updated = tool.copy(
                title = title.trim().ifBlank { tool.title },
                description = description.trim(),
                category = category.trim().ifBlank { "效率" },
                tags = tags.trim(),
                accentColorIndex = accentColorIndex,
                iconKey = iconKey,
                offlineOnly = offlineOnly,
                allowCorsProxy = effectiveCors,
                sourceUrl = sourceUrl.trim()
            )
            repository.updateToolMetadata(updated)
            emitMessage("已更新「${updated.title}」")
        }
    }

    fun clearToolIsolatedStorage(tool: HtmlToolEntity) {
        runCatching {
            WebStorage.getInstance().deleteOrigin(tool.virtualOrigin)
            WebStorage.getInstance().deleteOrigin("${tool.virtualOrigin}/")
        }
        emitMessage("已清空「${tool.title}」的独立缓存与 localStorage")
    }

    fun deleteTool(tool: HtmlToolEntity) {
        viewModelScope.launch {
            runCatching {
                WebStorage.getInstance().deleteOrigin(tool.virtualOrigin)
                repository.deleteTool(tool.id)
            }.onSuccess {
                emitMessage("已删除「${tool.title}」")
            }.onFailure { err ->
                emitMessage("删除失败：${err.message}")
            }
        }
    }

    fun shareExport(tool: HtmlToolEntity) {
        viewModelScope.launch {
            runCatching {
                val file = repository.prepareShareExport(tool)
                val (_, mime) = repository.suggestedExportFilename(tool)
                file to mime
            }.onSuccess { (file, mime) ->
                _events.tryEmit(WorkbenchEvent.ShareExportFile(file, mime, tool.title))
            }.onFailure { err ->
                emitMessage("导出失败：${err.message}")
            }
        }
    }

    fun requestSaveExport(tool: HtmlToolEntity) {
        _pendingSaveTool.value = tool
        val (fileName, mime) = repository.suggestedExportFilename(tool)
        _events.tryEmit(WorkbenchEvent.RequestSaveDocument(tool, fileName, mime))
    }

    fun completeSaveExport(outputStream: OutputStream) {
        val tool = _pendingSaveTool.value ?: return
        _pendingSaveTool.value = null
        viewModelScope.launch {
            runCatching {
                outputStream.use { out ->
                    repository.writeExportToStream(tool, out)
                }
            }.onSuccess {
                emitMessage("已导出「${tool.title}」到本地文件")
            }.onFailure { err ->
                emitMessage("保存导出失败：${err.message}")
            }
        }
    }

    fun cancelSaveExport() {
        _pendingSaveTool.value = null
    }

    fun requestUpdateToolFromFile(tool: HtmlToolEntity) {
        _pendingUpdateTool.value = tool
        _events.tryEmit(WorkbenchEvent.RequestUpdateFile(tool))
    }

    fun completeUpdateToolFromUri(uri: Uri) {
        val tool = _pendingUpdateTool.value ?: return
        _pendingUpdateTool.value = null
        viewModelScope.launch {
            isImporting.value = true
            runCatching {
                repository.replaceToolPackageFromUri(tool, uri)
            }.onSuccess { (updated, hasCdn) ->
                val cdnHint = if (hasCdn && updated.offlineOnly) "（检测到外链，若样式异常可关闭纯离线）" else ""
                emitMessage("已更新「${updated.title}」，原有本地缓存已保留$cdnHint")
            }.onFailure { err ->
                emitMessage("更新失败：${err.message ?: "请检查文件格式"}")
            }
            isImporting.value = false
        }
    }

    fun cancelUpdateTool() {
        _pendingUpdateTool.value = null
    }

    fun updateToolFromPastedHtml(tool: HtmlToolEntity, htmlContent: String, openRunnerAfter: Boolean) {
        if (htmlContent.isBlank()) {
            emitMessage("请先粘贴新版 HTML 代码")
            return
        }
        viewModelScope.launch {
            isImporting.value = true
            runCatching {
                repository.replaceToolPackageFromHtml(tool, htmlContent)
            }.onSuccess { (updated, _) ->
                emitMessage("已原地更新「${updated.title}」，原有本地缓存已保留")
                if (openRunnerAfter) {
                    _events.tryEmit(WorkbenchEvent.OpenRunner(updated.id))
                }
            }.onFailure { err ->
                emitMessage("更新失败：${err.message ?: "未知错误"}")
            }
            isImporting.value = false
        }
    }

    fun updateToolFromUrl(tool: HtmlToolEntity, rawUrl: String, openRunnerAfter: Boolean) {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            emitMessage("请先输入更新链接")
            return
        }
        viewModelScope.launch {
            isImporting.value = true
            emitMessage("正在从链接拉取新版「${tool.title}」…")
            runCatching {
                repository.replaceToolPackageFromUrl(tool, trimmed)
            }.onSuccess { (updated, hasCdn) ->
                val cdnHint = if (hasCdn && updated.offlineOnly) "（检测到外链，若样式异常可关闭纯离线）" else ""
                emitMessage("已从链接更新「${updated.title}」，原缓存已保留$cdnHint")
                if (openRunnerAfter) {
                    _events.tryEmit(WorkbenchEvent.OpenRunner(updated.id))
                }
            }.onFailure { err ->
                emitMessage("远端更新失败：${err.message ?: "请检查网络或链接地址"}")
            }
            isImporting.value = false
        }
    }

    private fun emitMessage(msg: String) {
        _events.tryEmit(WorkbenchEvent.ShowMessage(msg))
    }

    class Factory(private val repository: ToolRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WorkbenchViewModel(repository) as T
        }
    }
}
