package com.example.ui.workbench

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.IconButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DefaultCategories
import com.example.data.model.HtmlToolEntity
import com.example.data.model.PendingImportPreview
import com.example.ui.components.ToolIconOptions
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.ToolAccentSwatches

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToolBottomSheet(
    onDismiss: () -> Unit,
    onPickFileClick: () -> Unit,
    onImportUrlClick: () -> Unit,
    onCreateCodeClick: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.sheet_add_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            ImportOptionTile(
                icon = Icons.Outlined.FolderOpen,
                title = stringResource(R.string.sheet_import_file_title),
                subtitle = stringResource(R.string.sheet_import_file_desc),
                emphasized = true,
                modifier = Modifier.testTag("sheet_import_file_button"),
                onClick = {
                    onDismiss()
                    onPickFileClick()
                }
            )

            ImportOptionTile(
                icon = Icons.Outlined.CloudDownload,
                title = stringResource(R.string.sheet_import_url_title),
                subtitle = stringResource(R.string.sheet_import_url_desc),
                emphasized = false,
                modifier = Modifier.testTag("sheet_import_url_button"),
                onClick = {
                    onDismiss()
                    onImportUrlClick()
                }
            )

            ImportOptionTile(
                icon = Icons.Rounded.Code,
                title = stringResource(R.string.sheet_create_code_title),
                subtitle = stringResource(R.string.sheet_create_code_desc),
                emphasized = false,
                modifier = Modifier.testTag("sheet_create_code_button"),
                onClick = {
                    onDismiss()
                    onCreateCodeClick()
                }
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(20.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = stringResource(R.string.sheet_share_tip_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.sheet_share_tip_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportOptionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    emphasized: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val containerColor = if (emphasized) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val borderColor = if (emphasized) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (emphasized) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surface
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (emphasized) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun ImportFromUrlDialog(
    onDismiss: () -> Unit,
    onFetchUrl: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var urlInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.sheet_import_url_title),
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "自动下载到本地离线沙盒，并记住来源地址以便一键更新",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("HTTPS 下载链接") },
                    placeholder = { Text("https://.../tool.html 或 dist.zip") },
                    singleLine = true,
                    trailingIcon = {
                        if (urlInput.isNotEmpty()) {
                            IconButton(onClick = { urlInput = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "清空链接")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_url_input")
                )

                OutlinedButton(
                    onClick = {
                        val clip = clipboard.getText()?.text?.trim().orEmpty()
                        if (clip.isNotBlank()) {
                            urlInput = clip
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paste_clipboard_url_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentPaste,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("粘贴剪贴板中的链接")
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(16.dp)
                        )
                        Text(
                            text = "支持 .html 单文件或 .zip 压缩包（含 React/Vue/Angular dist 包），粘贴 GitHub 文件链接会自动转为 Raw 直链；仅允许公网 HTTPS 地址（上限 30MB）。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = urlInput.trim().isNotEmpty(),
                onClick = {
                    val target = urlInput.trim()
                    onDismiss()
                    onFetchUrl(target)
                },
                modifier = Modifier.testTag("confirm_import_url_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudDownload,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("下载并导入")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun ImportConfirmDialog(
    preview: PendingImportPreview,
    isImporting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        description: String,
        category: String,
        tags: String,
        accentIndex: Int,
        iconKey: String,
        offlineOnly: Boolean,
        openImmediately: Boolean
    ) -> Unit
) {
    var title by remember(preview) { mutableStateOf(preview.suggestedTitle) }
    var description by remember(preview) { mutableStateOf("") }
    var category by remember(preview) { mutableStateOf(preview.suggestedCategory) }
    var tags by remember(preview) { mutableStateOf(if (preview.isZip) "ZIP,本地工具" else "HTML") }
    var accentIndex by remember(preview) { mutableIntStateOf(if (preview.isZip) 5 else 0) }
    var iconKey by remember(preview) { mutableStateOf(if (preview.isZip) "layers" else "code") }
    var offlineOnly by remember(preview) { mutableStateOf(!preview.detectedExternalCdn) }

    AlertDialog(
        onDismissRequest = { if (!isImporting) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (preview.isZip) "导入 ZIP 工具包" else "导入 HTML 小工具",
                    style = MaterialTheme.typography.titleLarge
                )
                if (preview.sourceDisplayName.isNotBlank()) {
                    Text(
                        text = preview.sourceDisplayName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("工具名称") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_title_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("一句话备注（选填）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                CategorySelectorRow(
                    selected = category,
                    onSelect = { category = it }
                )

                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("标签（逗号分隔）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                AccentAndIconPicker(
                    selectedColorIndex = accentIndex,
                    onSelectColor = { accentIndex = it },
                    selectedIconKey = iconKey,
                    onSelectIcon = { iconKey = it }
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CloudOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text("纯离线隔离模式", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = if (offlineOnly) "拦截所有外部网络请求" else "允许加载外部 HTTPS CDN 资源",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = offlineOnly,
                                onCheckedChange = { offlineOnly = it }
                            )
                        }

                        if (preview.detectedExternalCdn) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "检测到该文件引用了外部 HTTPS 资源（如 CDN 样式/脚本），已默认允许联网加载，运行中可随时切换。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    enabled = !isImporting,
                    onClick = {
                        onConfirm(title, description, category, tags, accentIndex, iconKey, offlineOnly, false)
                    },
                    modifier = Modifier.testTag("confirm_import_only_button")
                ) {
                    Text("仅收纳")
                }
                Button(
                    enabled = !isImporting && title.isNotBlank(),
                    onClick = {
                        onConfirm(title, description, category, tags, accentIndex, iconKey, offlineOnly, true)
                    },
                    modifier = Modifier.testTag("confirm_import_run_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("导入并运行")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isImporting, onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun CreateBlankToolDialog(
    onDismiss: () -> Unit,
    onCreate: (
        title: String,
        category: String,
        tags: String,
        accentIndex: Int,
        iconKey: String,
        pastedHtml: String?,
        openEditorAfter: Boolean
    ) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("效率") }
    var tags by remember { mutableStateOf("自建") }
    var accentIndex by remember { mutableIntStateOf(0) }
    var iconKey by remember { mutableStateOf("code") }
    var pastedHtml by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text("新建 HTML 小工具", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("工具名称") },
                    placeholder = { Text("例如：单位换算器、会议计时") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_title_input")
                )

                CategorySelectorRow(
                    selected = category,
                    onSelect = { category = it }
                )

                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("标签（逗号分隔）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = {
                        val clip = clipboard.getText()?.text.orEmpty()
                        if (clip.isNotBlank()) {
                            pastedHtml = clip
                            if (title.isBlank()) {
                                val titleMatch = Regex("<title[^>]*>(.*?)</title>", RegexOption.IGNORE_CASE)
                                    .find(clip)?.groupValues?.get(1)?.trim()
                                if (!titleMatch.isNullOrBlank()) title = titleMatch.take(36)
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paste_clipboard_html_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentPaste,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (pastedHtml.isBlank()) "从剪贴板粘贴 HTML 代码（选填）"
                        else "已粘贴 ${pastedHtml.length} 字符，点此重新粘贴"
                    )
                }

                if (pastedHtml.isNotBlank()) {
                    OutlinedTextField(
                        value = pastedHtml,
                        onValueChange = { pastedHtml = it },
                        label = { Text("HTML 代码预览") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                AccentAndIconPicker(
                    selectedColorIndex = accentIndex,
                    onSelectColor = { accentIndex = it },
                    selectedIconKey = iconKey,
                    onSelectIcon = { iconKey = it }
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = {
                        onCreate(
                            title.ifBlank { "新建小工具" },
                            category,
                            tags,
                            accentIndex,
                            iconKey,
                            pastedHtml.takeIf { it.isNotBlank() },
                            true
                        )
                    },
                    modifier = Modifier.testTag("create_and_edit_button")
                ) {
                    Text("去编辑代码")
                }
                Button(
                    onClick = {
                        onCreate(
                            title.ifBlank { "新建小工具" },
                            category,
                            tags,
                            accentIndex,
                            iconKey,
                            pastedHtml.takeIf { it.isNotBlank() },
                            false
                        )
                    },
                    modifier = Modifier.testTag("create_and_run_button")
                ) {
                    Text("创建并运行")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun UpdateToolPackageDialog(
    tool: HtmlToolEntity,
    onDismiss: () -> Unit,
    onPickFileUpdate: () -> Unit,
    onUrlUpdate: (url: String, openRunnerAfter: Boolean) -> Unit,
    onPasteHtmlUpdate: (htmlContent: String, openRunnerAfter: Boolean) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var pastedHtml by remember(tool.id) { mutableStateOf("") }
    var remoteUrl by remember(tool.id) { mutableStateOf(tool.sourceUrl) }
    var showUrlInput by remember(tool.id) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "更新「${tool.title}」",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "原地替换源码包，保留 localStorage / IndexedDB 缓存与标签设置",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (tool.sourceUrl.isNotBlank()) {
                    ImportOptionTile(
                        icon = Icons.Outlined.CloudDownload,
                        title = "一键从原链接拉取更新",
                        subtitle = tool.sourceUrl,
                        emphasized = true,
                        modifier = Modifier.testTag("update_from_saved_url_button"),
                        onClick = {
                            onDismiss()
                            onUrlUpdate(tool.sourceUrl, true)
                        }
                    )
                }

                ImportOptionTile(
                    icon = Icons.Outlined.FolderOpen,
                    title = "选择新版 .html 或 .zip 覆盖更新",
                    subtitle = "自动校验并原子替换文件，失败不损坏旧版本",
                    emphasized = tool.sourceUrl.isBlank(),
                    modifier = Modifier.testTag("update_pick_file_button"),
                    onClick = {
                        onDismiss()
                        onPickFileUpdate()
                    }
                )

                OutlinedButton(
                    onClick = { showUrlInput = !showUrlInput },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("update_toggle_url_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Link,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (tool.sourceUrl.isNotBlank()) "使用其他 URL 链接拉取更新"
                        else "从 URL 链接拉取新版（并记住更新地址）"
                    )
                }

                if (showUrlInput) {
                    OutlinedTextField(
                        value = remoteUrl,
                        onValueChange = { remoteUrl = it },
                        label = { Text("新版 .html / .zip 下载链接") },
                        placeholder = { Text("https://...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_url_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val clip = clipboard.getText()?.text?.trim().orEmpty()
                                if (clip.isNotBlank()) remoteUrl = clip
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("粘贴链接")
                        }
                        Button(
                            enabled = remoteUrl.trim().isNotEmpty(),
                            onClick = {
                                val target = remoteUrl.trim()
                                onDismiss()
                                onUrlUpdate(target, true)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("update_url_confirm_button")
                        ) {
                            Text("拉取并运行")
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        val clip = clipboard.getText()?.text.orEmpty()
                        if (clip.isNotBlank()) {
                            pastedHtml = clip
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("update_paste_clipboard_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentPaste,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (pastedHtml.isBlank()) "从剪贴板粘贴新版 HTML 代码"
                        else "已粘贴 ${pastedHtml.length} 字符，点此重新粘贴"
                    )
                }

                if (pastedHtml.isNotBlank()) {
                    OutlinedTextField(
                        value = pastedHtml,
                        onValueChange = { pastedHtml = it },
                        label = { Text("新版 HTML 预览") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            if (pastedHtml.isNotBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onPasteHtmlUpdate(pastedHtml, false)
                        }
                    ) {
                        Text("仅更新")
                    }
                    Button(
                        onClick = {
                            onDismiss()
                            onPasteHtmlUpdate(pastedHtml, true)
                        },
                        modifier = Modifier.testTag("update_paste_confirm_run_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("更新并运行")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun EditToolMetaDialog(
    tool: HtmlToolEntity,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        description: String,
        category: String,
        tags: String,
        accentIndex: Int,
        iconKey: String,
        offlineOnly: Boolean,
        allowCorsProxy: Boolean,
        sourceUrl: String
    ) -> Unit
) {
    var title by remember(tool.id) { mutableStateOf(tool.title) }
    var description by remember(tool.id) { mutableStateOf(tool.description) }
    var category by remember(tool.id) { mutableStateOf(tool.category) }
    var tags by remember(tool.id) { mutableStateOf(tool.tags) }
    var accentIndex by remember(tool.id) { mutableIntStateOf(tool.accentColorIndex) }
    var iconKey by remember(tool.id) { mutableStateOf(tool.iconKey) }
    var offlineOnly by remember(tool.id) { mutableStateOf(tool.offlineOnly) }
    var allowCorsProxy by remember(tool.id) { mutableStateOf(tool.allowCorsProxy) }
    var sourceUrl by remember(tool.id) { mutableStateOf(tool.sourceUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(stringResource(R.string.action_edit_meta), style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("工具名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("备注说明") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                CategorySelectorRow(
                    selected = category,
                    onSelect = { category = it }
                )
                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("标签（逗号分隔）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sourceUrl,
                    onValueChange = { sourceUrl = it },
                    label = { Text("更新来源链接（选填）") },
                    placeholder = { Text("https://.../tool.html 或 dist.zip") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                AccentAndIconPicker(
                    selectedColorIndex = accentIndex,
                    onSelectColor = { accentIndex = it },
                    selectedIconKey = iconKey,
                    onSelectIcon = { iconKey = it }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("纯离线隔离模式", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "虚拟域：${tool.virtualHost}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = offlineOnly,
                        onCheckedChange = { checked ->
                            offlineOnly = checked
                            if (checked) allowCorsProxy = false
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("原生跨域代理（CORS）", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "允许代发公网 HTTPS 接口并消除跨域，自动拦截内网地址",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = allowCorsProxy,
                        onCheckedChange = { checked ->
                            allowCorsProxy = checked
                            if (checked) offlineOnly = false
                        },
                        modifier = Modifier.testTag("meta_cors_proxy_switch")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    onSave(
                        title,
                        description,
                        category,
                        tags,
                        accentIndex,
                        iconKey,
                        offlineOnly,
                        allowCorsProxy,
                        sourceUrl
                    )
                },
                modifier = Modifier.testTag("save_meta_button")
            ) {
                Text("保存更改")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun ConfirmActionDialog(
    title: String,
    body: String,
    confirmText: String,
    isDestructive: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = if (isDestructive) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategorySelectorRow(
    selected: String,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "分类",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            DefaultCategories.forEach { cat ->
                FilterChip(
                    selected = selected == cat,
                    onClick = { onSelect(cat) },
                    label = { Text(cat) }
                )
            }
        }
    }
}

@Composable
private fun AccentAndIconPicker(
    selectedColorIndex: Int,
    onSelectColor: (Int) -> Unit,
    selectedIconKey: String,
    onSelectIcon: (String) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "徽章配色",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ToolAccentSwatches.forEachIndexed { idx, swatch ->
                val bg = if (isDark) swatch.darkContainer else swatch.lightContainer
                val fg = if (isDark) swatch.darkContent else swatch.lightContent
                val isSelected = idx == selectedColorIndex
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(bg)
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) fg else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape
                        )
                        .clickable { onSelectColor(idx) },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = swatch.name,
                            tint = fg,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        Text(
            text = "图标样式",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ToolIconOptions.forEach { opt ->
                val isSelected = opt.key == selectedIconKey
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectIcon(opt.key) }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = opt.icon,
                            contentDescription = opt.label,
                            tint = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
