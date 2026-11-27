package com.example.viewmodel

import android.webkit.WebStorage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.ConsoleLevel
import com.example.data.model.ConsoleLogEntry
import com.example.data.model.HtmlToolEntity
import com.example.data.model.ToolEditableFile
import com.example.data.repository.ToolRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicLong

data class RunnerUiState(
    val tool: HtmlToolEntity? = null,
    val isLoadingPage: Boolean = true,
    val pageProgress: Int = 0,
    val pageTitle: String = "",
    val isImmersive: Boolean = false,
    val isDesktopMode: Boolean = false,
    val reloadNonce: Int = 0,
    val consoleLogs: List<ConsoleLogEntry> = emptyList(),
    val consoleFilter: ConsoleLevel? = null,
    val errorCount: Int = 0
)

data class EditorUiState(
    val tool: HtmlToolEntity? = null,
    val files: List<ToolEditableFile> = emptyList(),
    val activeFilePath: String = "",
    val content: String = "",
    val savedContent: String = "",
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val undoStack: List<String> = emptyList(),
    val redoStack: List<String> = emptyList(),
    val findQuery: String = "",
    val isFindVisible: Boolean = false,
    val wordWrap: Boolean = true
) {
    val isDirty: Boolean get() = content != savedContent
    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val lineCount: Int get() = if (content.isEmpty()) 1 else content.count { it == '\n' } + 1
    val findMatchCount: Int
        get() {
            val q = findQuery
            if (q.isEmpty()) return 0
            var idx = 0
            var count = 0
            while (true) {
                val found = content.indexOf(q, startIndex = idx, ignoreCase = true)
                if (found < 0) break
                count++
                idx = found + q.length
            }
            return count
        }
}

sealed interface RunnerEditorEvent {
    data class ShowMessage(val message: String) : RunnerEditorEvent
    data class ShareExport(val file: File, val mimeType: String, val title: String) : RunnerEditorEvent
    data class SavedAndRun(val toolId: String) : RunnerEditorEvent
}

class RunnerEditorViewModel(
    val repository: ToolRepository
) : ViewModel() {

    companion object {
        private const val MAX_CONSOLE_LOGS = 300
        private const val MAX_UNDO_STEPS = 40
    }

    private val logIdCounter = AtomicLong(1L)

    private val _runnerState = MutableStateFlow(RunnerUiState())
    val runnerState: StateFlow<RunnerUiState> = _runnerState.asStateFlow()

    private val _editorState = MutableStateFlow(EditorUiState())
    val editorState: StateFlow<EditorUiState> = _editorState.asStateFlow()

    private val _events = MutableSharedFlow<RunnerEditorEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    private var observingToolId: String? = null
    private var observeToolJob: Job? = null

    fun attachRunnerTool(toolId: String) {
        if (observingToolId == toolId && observeToolJob?.isActive == true && _runnerState.value.tool?.id == toolId) {
            return
        }
        observeToolJob?.cancel()
        observingToolId = toolId
        _runnerState.value = RunnerUiState(isLoadingPage = true)

        viewModelScope.launch {
            repository.recordOpen(toolId)
        }
        observeToolJob = viewModelScope.launch {
            repository.observeTool(toolId).collect { tool ->
                if (observingToolId != toolId) return@collect
                _runnerState.update { state ->
                    state.copy(
                        tool = tool,
                        pageTitle = state.pageTitle.ifBlank { tool?.title.orEmpty() }
                    )
                }
            }
        }
    }

    fun detachRunnerTool(toolId: String) {
        if (observingToolId == toolId) {
            observeToolJob?.cancel()
            observeToolJob = null
            observingToolId = null
            _runnerState.value = RunnerUiState(isLoadingPage = true)
        }
    }

    fun triggerReload() {
        _runnerState.update {
            it.copy(
                reloadNonce = it.reloadNonce + 1,
                isLoadingPage = true,
                pageProgress = 10
            )
        }
    }

    fun updatePageProgress(progress: Int) {
        _runnerState.update {
            it.copy(
                pageProgress = progress,
                isLoadingPage = progress < 100
            )
        }
    }

    fun updatePageTitle(title: String) {
        if (title.isNotBlank()) {
            _runnerState.update { it.copy(pageTitle = title) }
        }
    }

    fun toggleImmersive() {
        _runnerState.update { it.copy(isImmersive = !it.isImmersive) }
    }

    fun toggleDesktopMode() {
        _runnerState.update {
            it.copy(
                isDesktopMode = !it.isDesktopMode,
                reloadNonce = it.reloadNonce + 1
            )
        }
    }

    fun toggleOfflineOnly() {
        val tool = _runnerState.value.tool ?: return
        val next = !tool.offlineOnly
        viewModelScope.launch {
            repository.setOfflineOnly(tool.id, next)
            appendConsoleLog(
                ConsoleLevel.INFO,
                if (next) "已开启纯离线隔离模式（拦截外部网络请求）" else "已允许外部 HTTPS 资源加载",
                "PocketBox"
            )
            triggerReload()
            _events.tryEmit(
                RunnerEditorEvent.ShowMessage(
                    if (next) "已切换为纯离线隔离" else "已允许外部 HTTPS 资源"
                )
            )
        }
    }

    fun toggleCorsProxy() {
        val tool = _runnerState.value.tool ?: return
        val next = !tool.allowCorsProxy
        viewModelScope.launch {
            repository.setAllowCorsProxy(tool.id, next)
            appendConsoleLog(
                ConsoleLevel.INFO,
                if (next) "已开启原生跨域代理（仅代理公网 HTTPS，自动屏蔽内网/本机地址）"
                else "已关闭原生跨域代理",
                "PocketBox"
            )
            triggerReload()
            _events.tryEmit(
                RunnerEditorEvent.ShowMessage(
                    if (next) "已开启原生跨域代理并刷新页面" else "已关闭原生跨域代理"
                )
            )
        }
    }

    fun clearCurrentToolStorage() {
        val tool = _runnerState.value.tool ?: return
        runCatching {
            WebStorage.getInstance().deleteOrigin(tool.virtualOrigin)
            WebStorage.getInstance().deleteOrigin("${tool.virtualOrigin}/")
        }
        appendConsoleLog(ConsoleLevel.INFO, "已清空 ${tool.virtualOrigin} 独立存储", "PocketBox")
        triggerReload()
        _events.tryEmit(RunnerEditorEvent.ShowMessage("已清空独立缓存并刷新页面"))
    }

    fun exportCurrentTool() {
        val tool = _runnerState.value.tool ?: return
        viewModelScope.launch {
            runCatching {
                val file = repository.prepareShareExport(tool)
                val (_, mime) = repository.suggestedExportFilename(tool)
                file to mime
            }.onSuccess { (file, mime) ->
                _events.tryEmit(RunnerEditorEvent.ShareExport(file, mime, tool.title))
            }.onFailure { err ->
                _events.tryEmit(RunnerEditorEvent.ShowMessage("导出失败：${err.message}"))
            }
        }
    }

    fun updateCurrentToolFromUri(uri: android.net.Uri) {
        val tool = _runnerState.value.tool ?: return
        viewModelScope.launch {
            runCatching {
                repository.replaceToolPackageFromUri(tool, uri)
            }.onSuccess { (updated, hasCdn) ->
                appendConsoleLog(
                    ConsoleLevel.INFO,
                    "已原地更新工具包（${updated.fileCount} 个文件），本地存储已保留",
                    "PocketBox"
                )
                triggerReload()
                val cdnHint = if (hasCdn && updated.offlineOnly) "（检测到外链资源，若样式异常可关闭纯离线模式）" else ""
                _events.tryEmit(RunnerEditorEvent.ShowMessage("已更新「${updated.title}」并刷新，原缓存已保留$cdnHint"))
            }.onFailure { err ->
                _events.tryEmit(RunnerEditorEvent.ShowMessage("更新失败：${err.message ?: "请检查文件格式"}"))
            }
        }
    }

    fun updateCurrentToolFromUrl(rawUrl: String) {
        val tool = _runnerState.value.tool ?: return
        val targetUrl = rawUrl.trim().ifBlank { tool.sourceUrl.trim() }
        if (targetUrl.isEmpty()) {
            _events.tryEmit(RunnerEditorEvent.ShowMessage("当前工具未绑定更新链接"))
            return
        }
        viewModelScope.launch {
            _events.tryEmit(RunnerEditorEvent.ShowMessage("正在从远端链接拉取更新…"))
            runCatching {
                repository.replaceToolPackageFromUrl(tool, targetUrl)
            }.onSuccess { (updated, hasCdn) ->
                appendConsoleLog(
                    ConsoleLevel.INFO,
                    "已从远端链接原地更新工具包（${updated.fileCount} 个文件），本地存储已保留",
                    "PocketBox"
                )
                triggerReload()
                val cdnHint = if (hasCdn && updated.offlineOnly) "（检测到外链资源，若样式异常可关闭纯离线模式）" else ""
                _events.tryEmit(RunnerEditorEvent.ShowMessage("已从链接更新「${updated.title}」并刷新$cdnHint"))
            }.onFailure { err ->
                appendConsoleLog(ConsoleLevel.ERROR, "远端链接更新失败：${err.message}", "PocketBox")
                _events.tryEmit(RunnerEditorEvent.ShowMessage("远端更新失败：${err.message ?: "请检查网络或链接"}"))
            }
        }
    }

    fun appendConsoleLog(level: ConsoleLevel, message: String, sourceLine: String) {
        val entry = ConsoleLogEntry(
            id = logIdCounter.getAndIncrement(),
            level = level,
            message = message,
            sourceLine = sourceLine
        )
        _runnerState.update { state ->
            val updated = (state.consoleLogs + entry).takeLast(MAX_CONSOLE_LOGS)
            state.copy(
                consoleLogs = updated,
                errorCount = updated.count { it.level == ConsoleLevel.ERROR }
            )
        }
    }

    fun setConsoleFilter(level: ConsoleLevel?) {
        _runnerState.update { it.copy(consoleFilter = level) }
    }

    fun clearConsoleLogs() {
        _runnerState.update { it.copy(consoleLogs = emptyList(), errorCount = 0) }
    }

    // ---- Source Editor State ----

    fun loadEditor(toolId: String) {
        _editorState.value = EditorUiState(isLoading = true)
        viewModelScope.launch {
            runCatching {
                val tool = repository.getTool(toolId)
                    ?: throw IllegalStateException("找不到该小工具")
                val files = repository.listEditableFiles(toolId)
                val initialFile = files.firstOrNull {
                    it.relativePath.equals(tool.entryFile, ignoreCase = true)
                } ?: files.firstOrNull()
                    ?: throw IllegalStateException("未找到可编辑的源码文件")
                val content = repository.readToolFile(toolId, initialFile.relativePath)
                Triple(tool, files, initialFile.relativePath to content)
            }.onSuccess { (tool, files, activePair) ->
                _editorState.value = EditorUiState(
                    tool = tool,
                    files = files,
                    activeFilePath = activePair.first,
                    content = activePair.second,
                    savedContent = activePair.second,
                    isLoading = false
                )
            }.onFailure { err ->
                _editorState.value = EditorUiState(
                    isLoading = false,
                    errorMessage = err.message ?: "加载源码失败"
                )
            }
        }
    }

    fun selectEditorFile(relativePath: String) {
        val tool = _editorState.value.tool ?: return
        if (relativePath == _editorState.value.activeFilePath) return
        viewModelScope.launch {
            _editorState.update { it.copy(isLoading = true) }
            runCatching { repository.readToolFile(tool.id, relativePath) }
                .onSuccess { text ->
                    _editorState.update {
                        it.copy(
                            activeFilePath = relativePath,
                            content = text,
                            savedContent = text,
                            undoStack = emptyList(),
                            redoStack = emptyList(),
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                }
                .onFailure { err ->
                    _editorState.update { it.copy(isLoading = false) }
                    _events.tryEmit(RunnerEditorEvent.ShowMessage("打开文件失败：${err.message}"))
                }
        }
    }

    fun onEditorTextChange(newText: String) {
        _editorState.update { state ->
            if (newText == state.content) return@update state
            val nextUndo = (state.undoStack + state.content).takeLast(MAX_UNDO_STEPS)
            state.copy(
                content = newText,
                undoStack = nextUndo,
                redoStack = emptyList()
            )
        }
    }

    fun undoEdit() {
        _editorState.update { state ->
            if (state.undoStack.isEmpty()) return@update state
            val prev = state.undoStack.last()
            state.copy(
                content = prev,
                undoStack = state.undoStack.dropLast(1),
                redoStack = (state.redoStack + state.content).takeLast(MAX_UNDO_STEPS)
            )
        }
    }

    fun redoEdit() {
        _editorState.update { state ->
            if (state.redoStack.isEmpty()) return@update state
            val next = state.redoStack.last()
            state.copy(
                content = next,
                redoStack = state.redoStack.dropLast(1),
                undoStack = (state.undoStack + state.content).takeLast(MAX_UNDO_STEPS)
            )
        }
    }

    fun toggleFindBar() {
        _editorState.update {
            it.copy(
                isFindVisible = !it.isFindVisible,
                findQuery = if (it.isFindVisible) "" else it.findQuery
            )
        }
    }

    fun onFindQueryChange(query: String) {
        _editorState.update { it.copy(findQuery = query) }
    }

    fun toggleWordWrap() {
        _editorState.update { it.copy(wordWrap = !it.wordWrap) }
    }

    fun saveActiveFile(runAfterSave: Boolean = false) {
        val state = _editorState.value
        val tool = state.tool ?: return
        if (state.activeFilePath.isEmpty()) return
        viewModelScope.launch {
            _editorState.update { it.copy(isSaving = true) }
            runCatching {
                repository.saveToolFile(tool.id, state.activeFilePath, state.content)
                repository.listEditableFiles(tool.id)
            }.onSuccess { updatedFiles ->
                _editorState.update {
                    it.copy(
                        files = updatedFiles,
                        savedContent = state.content,
                        isSaving = false
                    )
                }
                if (observingToolId == tool.id) {
                    triggerReload()
                }
                if (runAfterSave) {
                    _events.tryEmit(RunnerEditorEvent.SavedAndRun(tool.id))
                } else {
                    _events.tryEmit(RunnerEditorEvent.ShowMessage("已保存 ${state.activeFilePath}"))
                }
            }.onFailure { err ->
                _editorState.update { it.copy(isSaving = false) }
                _events.tryEmit(RunnerEditorEvent.ShowMessage("保存失败：${err.message}"))
            }
        }
    }

    class Factory(private val repository: ToolRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RunnerEditorViewModel(repository) as T
        }
    }
}
