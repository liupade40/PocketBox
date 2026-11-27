package com.example.ui.runner

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SystemUpdateAlt
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.R
import com.example.data.model.ConsoleLevel
import com.example.data.storage.ToolPackageManager
import com.example.runner.CorsProxyClient
import com.example.runner.PocketBoxCorsBridge
import com.example.runner.PocketBoxTtsBridge
import com.example.runner.VirtualOriginInterceptor
import com.example.ui.components.showQuickToast
import com.example.viewmodel.RunnerUiState
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HtmlRunnerScreen(
    expectedToolId: String,
    uiState: RunnerUiState,
    packageManager: ToolPackageManager,
    snackbarHostState: SnackbarHostState,
    onExit: () -> Unit,
    onReload: () -> Unit,
    onOpenEditor: (String) -> Unit,
    onExport: () -> Unit,
    onUpdatePackage: () -> Unit,
    onUpdateFromSourceUrl: () -> Unit,
    onToggleImmersive: () -> Unit,
    onToggleOfflineOnly: () -> Unit,
    onToggleCorsProxy: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onClearStorage: () -> Unit,
    onProgressChange: (Int) -> Unit,
    onTitleChange: (String) -> Unit,
    onAppendLog: (ConsoleLevel, String, String) -> Unit,
    onSelectConsoleFilter: (ConsoleLevel?) -> Unit,
    onClearConsoleLogs: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val coroutineScope = rememberCoroutineScope()

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isToolbarExpanded by remember { mutableStateOf(false) }
    var isConsoleOpen by remember { mutableStateOf(false) }
    var isMoreMenuOpen by remember { mutableStateOf(false) }
    var lastAppliedReload by remember { mutableIntStateOf(-1) }

    val tool = uiState.tool?.takeIf { it.id == expectedToolId }
    val latestOfflineOnly by rememberUpdatedState(tool?.offlineOnly ?: true)
    val latestCorsProxy by rememberUpdatedState(tool?.allowCorsProxy ?: false)
    val latestDesktopMode by rememberUpdatedState(uiState.isDesktopMode)

    // Immersive fullscreen system-bar control with automatic restore on dispose
    DisposableEffect(uiState.isImmersive, view) {
        val window = (context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (uiState.isImmersive) {
            controller?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val ttsBridge = remember(context) {
        PocketBoxTtsBridge(
            context = context,
            webViewProvider = { webViewRef },
            scope = coroutineScope,
            onLog = { level, msg -> onAppendLog(level, msg, "TTS") }
        )
    }

    // Properly tear down TTS engine on exit to prevent memory leaks
    DisposableEffect(Unit) {
        onDispose {
            ttsBridge.shutdown()
        }
    }

    BackHandler {
        when {
            isConsoleOpen -> isConsoleOpen = false
            isMoreMenuOpen -> isMoreMenuOpen = false
            isToolbarExpanded -> isToolbarExpanded = false
            webViewRef?.canGoBack() == true -> webViewRef?.goBack()
            else -> onExit()
        }
    }

    // Trigger reload or viewport changes cleanly
    LaunchedEffect(uiState.reloadNonce, uiState.isDesktopMode, tool?.entryUrl) {
        val wv = webViewRef ?: return@LaunchedEffect
        val targetTool = tool ?: return@LaunchedEffect
        applyViewportSettings(wv.settings, uiState.isDesktopMode)
        if (lastAppliedReload != uiState.reloadNonce) {
            lastAppliedReload = uiState.reloadNonce
            wv.loadUrl(targetTool.entryUrl)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val density = LocalDensity.current
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val pillSizePx = with(density) { 48.dp.toPx() }
        val marginPx = with(density) { 12.dp.toPx() }

        val pillOffsetX = remember { Animatable((maxWidthPx - pillSizePx - marginPx).coerceAtLeast(marginPx)) }
        var pillOffsetY by remember { mutableFloatStateOf((maxHeightPx * 0.72f).coerceAtLeast(marginPx)) }

        LaunchedEffect(maxWidthPx, maxHeightPx) {
            val clampedX = if (pillOffsetX.value < maxWidthPx / 2f) {
                marginPx
            } else {
                (maxWidthPx - pillSizePx - marginPx).coerceAtLeast(marginPx)
            }
            pillOffsetX.snapTo(clampedX)
            pillOffsetY = pillOffsetY.coerceIn(
                with(density) { 72.dp.toPx() },
                (maxHeightPx - with(density) { 120.dp.toPx() }).coerceAtLeast(with(density) { 80.dp.toPx() })
            )
        }

        if (tool == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            val corsProxyClient = remember { CorsProxyClient() }
            val corsBridge = remember(tool.id) {
                PocketBoxCorsBridge(
                    webViewProvider = { webViewRef },
                    scope = coroutineScope,
                    corsProxyClient = corsProxyClient,
                    isCorsProxyActive = { latestCorsProxy && !latestOfflineOnly },
                    onLog = { level, msg -> onAppendLog(level, msg, "CORS") }
                )
            }
            val interceptor = remember(tool.id) {
                VirtualOriginInterceptor(
                    tool = tool,
                    packageManager = packageManager,
                    corsProxyClient = corsProxyClient,
                    isOfflineOnlyProvider = { latestOfflineOnly },
                    isCorsProxyEnabledProvider = { latestCorsProxy && !latestOfflineOnly },
                    onBlockedRequest = { level, msg -> onAppendLog(level, msg, "Sandbox") }
                )
            }

            // Tear down and recreate WebView cleanly whenever tool.id changes or screen disposes
            DisposableEffect(tool.id) {
                onDispose {
                    webViewRef?.apply {
                        removeJavascriptInterface(PocketBoxCorsBridge.JS_INTERFACE_NAME)
                        removeJavascriptInterface(PocketBoxTtsBridge.JS_INTERFACE_NAME)
                        stopLoading()
                        destroy()
                    }
                    webViewRef = null
                }
            }

            // Fullscreen WebView Surface strictly keyed per tool.id
            key(tool.id) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (uiState.isImmersive) Modifier
                        else Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                    ),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        // Strict sandbox hardening — zero file:// or content:// access
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        @Suppress("DEPRECATION")
                        settings.allowFileAccessFromFileURLs = false
                        @Suppress("DEPRECATION")
                        settings.allowUniversalAccessFromFileURLs = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        applyViewportSettings(settings, latestDesktopMode)

                        addJavascriptInterface(corsBridge, PocketBoxCorsBridge.JS_INTERFACE_NAME)
                        addJavascriptInterface(ttsBridge, PocketBoxTtsBridge.JS_INTERFACE_NAME)

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(
                                view: WebView?,
                                url: String?,
                                favicon: android.graphics.Bitmap?
                            ) {
                                super.onPageStarted(view, url, favicon)
                                view?.evaluateJavascript(PocketBoxTtsBridge.SPEECH_POLYFILL_JS, null)
                                if (latestCorsProxy && !latestOfflineOnly) {
                                    view?.evaluateJavascript(PocketBoxCorsBridge.FETCH_SHIM_JS, null)
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                view?.evaluateJavascript(PocketBoxTtsBridge.SPEECH_POLYFILL_JS, null)
                                if (latestCorsProxy && !latestOfflineOnly) {
                                    view?.evaluateJavascript(PocketBoxCorsBridge.FETCH_SHIM_JS, null)
                                }
                            }

                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                if (request == null) return null
                                return interceptor.shouldIntercept(request)
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val uri = request?.url ?: return true
                                if (interceptor.isSameVirtualOrigin(uri)) {
                                    return false
                                }
                                // Block file://, content://, intent://, etc.
                                val scheme = uri.scheme?.lowercase()
                                if (scheme == "https" && !latestOfflineOnly && request.hasGesture()) {
                                    runCatching {
                                        ctx.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                    }
                                    return true
                                }
                                onAppendLog(
                                    ConsoleLevel.WARN,
                                    "已拦截跨源页面跳转：$uri",
                                    "Navigation"
                                )
                                return true
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    onAppendLog(
                                        ConsoleLevel.ERROR,
                                        "页面加载错误：${error?.description ?: "未知错误"}",
                                        request.url?.toString().orEmpty()
                                    )
                                }
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                onProgressChange(newProgress)
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                if (!title.isNullOrBlank()) onTitleChange(title)
                            }

                            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                                if (consoleMessage != null) {
                                    val level = when (consoleMessage.messageLevel()) {
                                        ConsoleMessage.MessageLevel.ERROR -> ConsoleLevel.ERROR
                                        ConsoleMessage.MessageLevel.WARNING -> ConsoleLevel.WARN
                                        ConsoleMessage.MessageLevel.TIP,
                                        ConsoleMessage.MessageLevel.DEBUG -> ConsoleLevel.INFO
                                        else -> ConsoleLevel.LOG
                                    }
                                    val src = consoleMessage.sourceId()
                                        ?.substringAfterLast('/')
                                        .orEmpty()
                                    val loc = if (src.isNotBlank()) "$src:${consoleMessage.lineNumber()}" else ""
                                    onAppendLog(level, consoleMessage.message().orEmpty(), loc)
                                }
                                return true
                            }
                        }

                        lastAppliedReload = uiState.reloadNonce
                        loadUrl(tool.entryUrl)
                        webViewRef = this
                    }
                }
            )
            }

            // Subtle top loading progress line
            if (uiState.isLoadingPage && uiState.pageProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { uiState.pageProgress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .then(if (uiState.isImmersive) Modifier else Modifier.statusBarsPadding())
                        .height(2.5.dp)
                )
            }

            // Expanded Floating Control Bar (docked safely above bottom navigation bar)
            if (isToolbarExpanded) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    shadowElevation = 10.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 14.dp)
                        .testTag("runner_floating_toolbar")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        RunnerBarAction(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            label = stringResource(R.string.runner_back),
                            testTag = "runner_back_button",
                            onClick = onExit
                        )
                        RunnerBarAction(
                            icon = Icons.Rounded.Refresh,
                            label = stringResource(R.string.runner_reload),
                            testTag = "runner_reload_button",
                            onClick = onReload
                        )
                        RunnerBarAction(
                            icon = Icons.Outlined.Terminal,
                            label = stringResource(R.string.runner_console),
                            badgeCount = uiState.errorCount,
                            testTag = "runner_console_button",
                            onClick = { isConsoleOpen = true }
                        )
                        RunnerBarAction(
                            icon = Icons.Outlined.Code,
                            label = stringResource(R.string.runner_source),
                            testTag = "runner_source_button",
                            onClick = { onOpenEditor(tool.id) }
                        )
                        RunnerBarAction(
                            icon = Icons.Outlined.Share,
                            label = stringResource(R.string.runner_export),
                            testTag = "runner_export_button",
                            onClick = onExport
                        )

                        Box {
                            RunnerBarAction(
                                icon = Icons.Rounded.MoreHoriz,
                                label = stringResource(R.string.runner_more),
                                testTag = "runner_more_button",
                                onClick = { isMoreMenuOpen = true }
                            )
                            DropdownMenu(
                                expanded = isMoreMenuOpen,
                                onDismissRequest = { isMoreMenuOpen = false }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(stringResource(R.string.runner_immersive))
                                            Spacer(Modifier.width(12.dp))
                                            Switch(
                                                checked = uiState.isImmersive,
                                                onCheckedChange = { onToggleImmersive() }
                                            )
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (uiState.isImmersive) Icons.Outlined.FullscreenExit
                                            else Icons.Outlined.Fullscreen,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = onToggleImmersive
                                )
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(stringResource(R.string.runner_offline_only))
                                            Spacer(Modifier.width(12.dp))
                                            Switch(
                                                checked = tool.offlineOnly,
                                                onCheckedChange = { onToggleOfflineOnly() }
                                            )
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Outlined.CloudOff, contentDescription = null)
                                    },
                                    onClick = onToggleOfflineOnly
                                )
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(stringResource(R.string.runner_cors_proxy))
                                            Spacer(Modifier.width(12.dp))
                                            Switch(
                                                checked = tool.allowCorsProxy && !tool.offlineOnly,
                                                onCheckedChange = { onToggleCorsProxy() }
                                            )
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Outlined.Language, contentDescription = null)
                                    },
                                    onClick = onToggleCorsProxy
                                )
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(stringResource(R.string.runner_desktop_mode))
                                            Spacer(Modifier.width(12.dp))
                                            Switch(
                                                checked = uiState.isDesktopMode,
                                                onCheckedChange = { onToggleDesktopMode() }
                                            )
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Outlined.DesktopWindows, contentDescription = null)
                                    },
                                    onClick = onToggleDesktopMode
                                )
                                HorizontalDivider()
                                if (tool.sourceUrl.isNotBlank()) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_update_from_url)) },
                                        leadingIcon = {
                                            Icon(Icons.Outlined.CloudDownload, contentDescription = null)
                                        },
                                        onClick = {
                                            isMoreMenuOpen = false
                                            onUpdateFromSourceUrl()
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_update_package)) },
                                    leadingIcon = {
                                        Icon(Icons.Outlined.SystemUpdateAlt, contentDescription = null)
                                    },
                                    onClick = {
                                        isMoreMenuOpen = false
                                        onUpdatePackage()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_clear_storage)) },
                                    leadingIcon = {
                                        Icon(Icons.Outlined.DeleteSweep, contentDescription = null)
                                    },
                                    onClick = {
                                        isMoreMenuOpen = false
                                        onClearStorage()
                                    }
                                )
                            }
                        }

                        IconButton(
                            onClick = { isToolbarExpanded = false },
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("runner_collapse_toolbar_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "收起悬浮条",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            } else {
                // Unobtrusive Draggable Edge-Docking Floating Pill Handle
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = pillOffsetX.value.roundToInt(),
                                y = pillOffsetY.roundToInt()
                            )
                        }
                        .size(48.dp)
                        .pointerInput(maxWidthPx, maxHeightPx) {
                            detectDragGestures(
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val nextX = (pillOffsetX.value + dragAmount.x)
                                        .coerceIn(marginPx, (maxWidthPx - pillSizePx - marginPx).coerceAtLeast(marginPx))
                                    val nextY = (pillOffsetY + dragAmount.y)
                                        .coerceIn(
                                            with(density) { 48.dp.toPx() },
                                            (maxHeightPx - with(density) { 96.dp.toPx() }).coerceAtLeast(with(density) { 64.dp.toPx() })
                                        )
                                    pillOffsetY = nextY
                                    coroutineScope.launch { pillOffsetX.snapTo(nextX) }
                                },
                                onDragEnd = {
                                    val targetX = if (pillOffsetX.value + pillSizePx / 2f < maxWidthPx / 2f) {
                                        marginPx
                                    } else {
                                        (maxWidthPx - pillSizePx - marginPx).coerceAtLeast(marginPx)
                                    }
                                    coroutineScope.launch {
                                        pillOffsetX.animateTo(
                                            targetValue = targetX,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMedium
                                            )
                                        )
                                    }
                                }
                            )
                        }
                        .clip(CircleShape)
                        .clickable { isToolbarExpanded = true }
                        .testTag("runner_floating_pill")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        BadgedBox(
                            badge = {
                                if (uiState.errorCount > 0) {
                                    Badge { Text("${uiState.errorCount}") }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = "展开运行控制栏",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // Console Drawer Bottom Sheet
            if (isConsoleOpen) {
                ConsoleDrawerSheet(
                    logs = uiState.consoleLogs,
                    activeFilter = uiState.consoleFilter,
                    onSelectFilter = onSelectConsoleFilter,
                    onClearLogs = onClearConsoleLogs,
                    onEvalJs = { code ->
                        onAppendLog(ConsoleLevel.INFO, "> $code", "Eval")
                        webViewRef?.evaluateJavascript(code) { result ->
                            onAppendLog(ConsoleLevel.LOG, "← ${result ?: "undefined"}", "Result")
                        }
                    },
                    onCopiedNotice = {
                        snackbarHostState.showQuickToast(coroutineScope, "已复制 Console 日志")
                    },
                    onDismiss = { isConsoleOpen = false }
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 8.dp)
        )
    }
}

@Composable
private fun RunnerBarAction(
    icon: ImageVector,
    label: String,
    testTag: String,
    badgeCount: Int = 0,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        BadgedBox(
            badge = {
                if (badgeCount > 0) {
                    Badge { Text("$badgeCount") }
                }
            }
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun applyViewportSettings(settings: WebSettings, desktopMode: Boolean) {
    settings.useWideViewPort = true
    settings.loadWithOverviewMode = desktopMode
    settings.userAgentString = if (desktopMode) {
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    } else {
        null
    }
}
