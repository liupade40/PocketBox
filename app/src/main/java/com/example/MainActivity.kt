package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.db.PocketBoxDatabase
import com.example.data.model.HtmlToolEntity
import com.example.data.prefs.AppPreferencesRepository
import com.example.data.repository.ToolRepository
import com.example.data.storage.ToolPackageManager
import com.example.ui.components.showQuickToast
import com.example.ui.editor.SourceEditorScreen
import com.example.ui.runner.HtmlRunnerScreen
import com.example.ui.theme.PocketBoxTheme
import com.example.ui.workbench.AddToolBottomSheet
import com.example.ui.workbench.ConfirmActionDialog
import com.example.ui.workbench.CreateBlankToolDialog
import com.example.ui.workbench.EditToolMetaDialog
import com.example.ui.workbench.ImportConfirmDialog
import com.example.ui.workbench.ImportFromUrlDialog
import com.example.ui.workbench.UpdateToolPackageDialog
import com.example.ui.workbench.WorkbenchScreen
import com.example.viewmodel.RunnerEditorEvent
import com.example.viewmodel.RunnerEditorViewModel
import com.example.viewmodel.WorkbenchEvent
import com.example.viewmodel.WorkbenchViewModel
import java.io.File

private const val ROUTE_WORKBENCH = "workbench"
private const val ROUTE_RUNNER = "runner/{toolId}"
private const val ROUTE_EDITOR = "editor/{toolId}?fromRunner={fromRunner}"

class MainActivity : ComponentActivity() {

    private lateinit var repository: ToolRepository
    private val incomingUriState = mutableStateOf<Uri?>(null)
    private val incomingRawHtmlState = mutableStateOf<String?>(null)
    private val incomingUrlState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val db = PocketBoxDatabase.getInstance(applicationContext)
        val packageManager = ToolPackageManager(applicationContext)
        val prefs = AppPreferencesRepository(applicationContext)
        repository = ToolRepository(db.htmlToolDao(), packageManager, prefs)

        extractIncomingIntent(intent)

        setContent {
            val workbenchVm: WorkbenchViewModel = viewModel(
                factory = WorkbenchViewModel.Factory(repository)
            )
            val runnerEditorVm: RunnerEditorViewModel = viewModel(
                factory = RunnerEditorViewModel.Factory(repository)
            )

            val workbenchState by workbenchVm.uiState.collectAsStateWithLifecycle()

            // Forward external VIEW/SEND intents into the Workbench import flow
            val incomingUri = incomingUriState.value
            LaunchedEffect(incomingUri) {
                if (incomingUri != null) {
                    workbenchVm.inspectIncomingUri(incomingUri)
                    incomingUriState.value = null
                }
            }
            val incomingHtml = incomingRawHtmlState.value
            LaunchedEffect(incomingHtml) {
                if (!incomingHtml.isNullOrBlank()) {
                    workbenchVm.inspectIncomingRawHtml(incomingHtml)
                    incomingRawHtmlState.value = null
                }
            }
            val incomingUrl = incomingUrlState.value
            LaunchedEffect(incomingUrl) {
                if (!incomingUrl.isNullOrBlank()) {
                    workbenchVm.inspectIncomingUrl(incomingUrl)
                    incomingUrlState.value = null
                }
            }

            PocketBoxTheme(themeMode = workbenchState.themeMode) {
                PocketBoxApp(
                    repository = repository,
                    workbenchVm = workbenchVm,
                    runnerEditorVm = runnerEditorVm,
                    onShareFile = { file, mime, title -> shareExportFile(file, mime, title) }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingIntent(intent)
    }

    private fun extractIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                intent.data?.let { uri ->
                    incomingUriState.value = uri
                }
            }
            Intent.ACTION_SEND -> {
                val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (streamUri != null) {
                    incomingUriState.value = streamUri
                } else {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
                    if (!sharedText.isNullOrBlank()) {
                        val isSingleHttpsUrl = sharedText.startsWith("https://", ignoreCase = true) &&
                            !sharedText.contains('\n') && !sharedText.contains(' ')
                        if (isSingleHttpsUrl) {
                            incomingUrlState.value = sharedText
                        } else {
                            incomingRawHtmlState.value = sharedText
                        }
                    }
                }
            }
        }
    }

    private fun shareExportFile(file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(
            this,
            "${BuildConfig.APPLICATION_ID}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, "导出或分享「$title」"))
    }
}

@Composable
private fun PocketBoxApp(
    repository: ToolRepository,
    workbenchVm: WorkbenchViewModel,
    runnerEditorVm: RunnerEditorViewModel,
    onShareFile: (File, String, String) -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val workbenchState by workbenchVm.uiState.collectAsStateWithLifecycle()
    val runnerState by runnerEditorVm.runnerState.collectAsStateWithLifecycle()
    val editorState by runnerEditorVm.editorState.collectAsStateWithLifecycle()

    val workbenchSnackbar = remember { SnackbarHostState() }
    val runnerSnackbar = remember { SnackbarHostState() }
    val editorSnackbar = remember { SnackbarHostState() }

    var showAddSheet by remember { mutableStateOf(false) }
    var showImportUrlDialog by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingMetaTool by remember { mutableStateOf<HtmlToolEntity?>(null) }
    var updatingTool by remember { mutableStateOf<HtmlToolEntity?>(null) }
    var deletingTool by remember { mutableStateOf<HtmlToolEntity?>(null) }
    var clearingStorageTool by remember { mutableStateOf<HtmlToolEntity?>(null) }

    // Zero-permission SAF OpenDocument launcher for importing new .html / .htm / .zip
    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            workbenchVm.inspectIncomingUri(uri)
        }
    }

    // Zero-permission SAF OpenDocument launcher for in-place updating an existing tool from Workbench
    val updateWorkbenchToolLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            workbenchVm.completeUpdateToolFromUri(uri)
        } else {
            workbenchVm.cancelUpdateTool()
        }
    }

    // Zero-permission SAF OpenDocument launcher for in-place updating the currently running tool
    val updateRunnerToolLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runnerEditorVm.updateCurrentToolFromUri(uri)
        }
    }

    val htmlAndZipMimeTypes = remember {
        arrayOf(
            "text/html",
            "application/xhtml+xml",
            "application/zip",
            "application/x-zip-compressed",
            "application/octet-stream"
        )
    }

    // Zero-permission SAF CreateDocument launcher for exporting .html / .zip
    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            val out = runCatching { context.contentResolver.openOutputStream(uri) }.getOrNull()
            if (out != null) {
                workbenchVm.completeSaveExport(out)
            } else {
                workbenchVm.cancelSaveExport()
            }
        } else {
            workbenchVm.cancelSaveExport()
        }
    }

    LaunchedEffect(Unit) {
        workbenchVm.events.collect { event ->
            when (event) {
                is WorkbenchEvent.ShowMessage -> workbenchSnackbar.showQuickToast(this, event.message)
                is WorkbenchEvent.OpenRunner -> {
                    navController.navigate("runner/${event.toolId}") {
                        launchSingleTop = true
                    }
                }
                is WorkbenchEvent.OpenEditor -> {
                    navController.navigate("editor/${event.toolId}?fromRunner=false") {
                        launchSingleTop = true
                    }
                }
                is WorkbenchEvent.ShareExportFile -> {
                    onShareFile(event.file, event.mimeType, event.title)
                }
                is WorkbenchEvent.RequestSaveDocument -> {
                    saveDocumentLauncher.launch(event.fileName)
                }
                is WorkbenchEvent.RequestUpdateFile -> {
                    updateWorkbenchToolLauncher.launch(htmlAndZipMimeTypes)
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        runnerEditorVm.events.collect { event ->
            when (event) {
                is RunnerEditorEvent.ShowMessage -> {
                    val route = navController.currentDestination?.route.orEmpty()
                    if (route.startsWith("editor")) {
                        editorSnackbar.showQuickToast(this, event.message)
                    } else {
                        runnerSnackbar.showQuickToast(this, event.message)
                    }
                }
                is RunnerEditorEvent.ShareExport -> {
                    onShareFile(event.file, event.mimeType, event.title)
                }
                is RunnerEditorEvent.SavedAndRun -> {
                    val popped = navController.popBackStack(ROUTE_RUNNER, inclusive = false)
                    if (!popped) {
                        navController.navigate("runner/${event.toolId}") {
                            popUpTo(ROUTE_WORKBENCH) { inclusive = false }
                            launchSingleTop = true
                        }
                    }
                }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = ROUTE_WORKBENCH
    ) {
        composable(ROUTE_WORKBENCH) {
            WorkbenchScreen(
                uiState = workbenchState,
                snackbarHostState = workbenchSnackbar,
                onSearchChange = workbenchVm::onSearchQueryChange,
                onFilterSelect = workbenchVm::onFilterSelect,
                onResetFilters = workbenchVm::resetFilters,
                onCycleTheme = workbenchVm::cycleThemeMode,
                onSortChange = workbenchVm::setSortOption,
                onOpenTool = { tool ->
                    navController.navigate("runner/${tool.id}") {
                        launchSingleTop = true
                    }
                },
                onEditSource = { tool ->
                    navController.navigate("editor/${tool.id}?fromRunner=false") {
                        launchSingleTop = true
                    }
                },
                onUpdatePackage = { updatingTool = it },
                onTogglePin = workbenchVm::togglePin,
                onEditMeta = { editingMetaTool = it },
                onShareExport = workbenchVm::shareExport,
                onSaveExport = workbenchVm::requestSaveExport,
                onClearStorage = { clearingStorageTool = it },
                onDeleteTool = { deletingTool = it },
                onOpenAddSheet = { showAddSheet = true }
            )
        }

        composable(
            route = ROUTE_RUNNER,
            arguments = listOf(navArgument("toolId") { type = NavType.StringType })
        ) { backStackEntry ->
            val toolId = backStackEntry.arguments?.getString("toolId").orEmpty()
            LaunchedEffect(toolId) {
                runnerEditorVm.attachRunnerTool(toolId)
            }
            HtmlRunnerScreen(
                expectedToolId = toolId,
                uiState = runnerState,
                packageManager = repository.packageManager,
                snackbarHostState = runnerSnackbar,
                onExit = {
                    runnerEditorVm.detachRunnerTool(toolId)
                    navController.popBackStack()
                },
                onReload = runnerEditorVm::triggerReload,
                onOpenEditor = { id ->
                    navController.navigate("editor/$id?fromRunner=true") {
                        launchSingleTop = true
                    }
                },
                onExport = runnerEditorVm::exportCurrentTool,
                onUpdatePackage = { updateRunnerToolLauncher.launch(htmlAndZipMimeTypes) },
                onUpdateFromSourceUrl = {
                    val url = runnerState.tool?.sourceUrl.orEmpty()
                    runnerEditorVm.updateCurrentToolFromUrl(url)
                },
                onToggleImmersive = runnerEditorVm::toggleImmersive,
                onToggleOfflineOnly = runnerEditorVm::toggleOfflineOnly,
                onToggleCorsProxy = runnerEditorVm::toggleCorsProxy,
                onToggleDesktopMode = runnerEditorVm::toggleDesktopMode,
                onClearStorage = runnerEditorVm::clearCurrentToolStorage,
                onProgressChange = runnerEditorVm::updatePageProgress,
                onTitleChange = runnerEditorVm::updatePageTitle,
                onAppendLog = runnerEditorVm::appendConsoleLog,
                onSelectConsoleFilter = runnerEditorVm::setConsoleFilter,
                onClearConsoleLogs = runnerEditorVm::clearConsoleLogs
            )
        }

        composable(
            route = ROUTE_EDITOR,
            arguments = listOf(
                navArgument("toolId") { type = NavType.StringType },
                navArgument("fromRunner") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val toolId = backStackEntry.arguments?.getString("toolId").orEmpty()
            LaunchedEffect(toolId) {
                runnerEditorVm.loadEditor(toolId)
            }
            SourceEditorScreen(
                uiState = editorState,
                snackbarHostState = editorSnackbar,
                onNavigateBack = { navController.popBackStack() },
                onSelectFile = runnerEditorVm::selectEditorFile,
                onTextChange = runnerEditorVm::onEditorTextChange,
                onUndo = runnerEditorVm::undoEdit,
                onRedo = runnerEditorVm::redoEdit,
                onToggleFind = runnerEditorVm::toggleFindBar,
                onFindQueryChange = runnerEditorVm::onFindQueryChange,
                onToggleWordWrap = runnerEditorVm::toggleWordWrap,
                onSave = { runnerEditorVm.saveActiveFile(runAfterSave = false) },
                onSaveAndRun = { runnerEditorVm.saveActiveFile(runAfterSave = true) }
            )
        }
    }

    // ---- Modal Sheets & Dialogs ----

    if (showAddSheet) {
        AddToolBottomSheet(
            onDismiss = { showAddSheet = false },
            onPickFileClick = {
                openDocumentLauncher.launch(htmlAndZipMimeTypes)
            },
            onImportUrlClick = { showImportUrlDialog = true },
            onCreateCodeClick = { showCreateDialog = true }
        )
    }

    if (showImportUrlDialog) {
        ImportFromUrlDialog(
            onDismiss = { showImportUrlDialog = false },
            onFetchUrl = { url ->
                workbenchVm.inspectIncomingUrl(url)
            }
        )
    }

    updatingTool?.let { tool ->
        UpdateToolPackageDialog(
            tool = tool,
            onDismiss = { updatingTool = null },
            onPickFileUpdate = {
                workbenchVm.requestUpdateToolFromFile(tool)
            },
            onUrlUpdate = { url, openRunnerAfter ->
                workbenchVm.updateToolFromUrl(tool, url, openRunnerAfter)
            },
            onPasteHtmlUpdate = { htmlContent, openRunnerAfter ->
                workbenchVm.updateToolFromPastedHtml(tool, htmlContent, openRunnerAfter)
            }
        )
    }

    workbenchState.pendingImport?.let { preview ->
        ImportConfirmDialog(
            preview = preview,
            isImporting = workbenchState.isImporting,
            onDismiss = workbenchVm::dismissPendingImport,
            onConfirm = { title, desc, cat, tags, accent, icon, offline, openNow ->
                workbenchVm.confirmImport(
                    title = title,
                    description = desc,
                    category = cat,
                    tags = tags,
                    accentColorIndex = accent,
                    iconKey = icon,
                    offlineOnly = offline,
                    openImmediately = openNow
                )
            }
        )
    }

    if (showCreateDialog) {
        CreateBlankToolDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { title, cat, tags, accent, icon, pastedHtml, openEditor ->
                showCreateDialog = false
                workbenchVm.createNewHtmlTool(
                    title = title,
                    category = cat,
                    tags = tags,
                    accentColorIndex = accent,
                    iconKey = icon,
                    pastedHtml = pastedHtml,
                    openEditorAfter = openEditor
                )
            }
        )
    }

    editingMetaTool?.let { tool ->
        EditToolMetaDialog(
            tool = tool,
            onDismiss = { editingMetaTool = null },
            onSave = { title, desc, cat, tags, accent, icon, offline, corsProxy, sourceUrl ->
                editingMetaTool = null
                workbenchVm.updateToolMeta(
                    tool = tool,
                    title = title,
                    description = desc,
                    category = cat,
                    tags = tags,
                    accentColorIndex = accent,
                    iconKey = icon,
                    offlineOnly = offline,
                    allowCorsProxy = corsProxy,
                    sourceUrl = sourceUrl
                )
            }
        )
    }

    clearingStorageTool?.let { tool ->
        ConfirmActionDialog(
            title = "清除独立缓存",
            body = "确定清空「${tool.title}」的 localStorage 和独立缓存数据吗？其他小工具的数据不会受影响。",
            confirmText = "清空数据",
            isDestructive = false,
            onDismiss = { clearingStorageTool = null },
            onConfirm = {
                clearingStorageTool = null
                workbenchVm.clearToolIsolatedStorage(tool)
            }
        )
    }

    deletingTool?.let { tool ->
        ConfirmActionDialog(
            title = "删除小工具",
            body = "确定从本机彻底删除「${tool.title}」及其全部本地文件与独立数据吗？此操作无法撤销。",
            confirmText = "彻底删除",
            isDestructive = true,
            onDismiss = { deletingTool = null },
            onConfirm = {
                deletingTool = null
                workbenchVm.deleteTool(tool)
            }
        )
    }
}
