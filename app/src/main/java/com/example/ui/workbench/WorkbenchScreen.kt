package com.example.ui.workbench

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.HtmlToolEntity
import com.example.data.model.ThemeMode
import com.example.data.model.ToolSortOption
import com.example.ui.components.ToolIconBadge
import com.example.ui.components.formatByteSize
import com.example.ui.components.formatRelativeTime
import com.example.viewmodel.FILTER_ALL
import com.example.viewmodel.FILTER_PINNED
import com.example.viewmodel.WorkbenchUiState

@Composable
fun WorkbenchScreen(
    uiState: WorkbenchUiState,
    snackbarHostState: SnackbarHostState,
    onSearchChange: (String) -> Unit,
    onFilterSelect: (String) -> Unit,
    onResetFilters: () -> Unit,
    onCycleTheme: () -> Unit,
    onSortChange: (ToolSortOption) -> Unit,
    onOpenTool: (HtmlToolEntity) -> Unit,
    onEditSource: (HtmlToolEntity) -> Unit,
    onUpdatePackage: (HtmlToolEntity) -> Unit,
    onTogglePin: (HtmlToolEntity) -> Unit,
    onEditMeta: (HtmlToolEntity) -> Unit,
    onShareExport: (HtmlToolEntity) -> Unit,
    onSaveExport: (HtmlToolEntity) -> Unit,
    onClearStorage: (HtmlToolEntity) -> Unit,
    onDeleteTool: (HtmlToolEntity) -> Unit,
    onOpenAddSheet: () -> Unit
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onOpenAddSheet,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.fab_import_tool)
                    )
                },
                text = { Text(stringResource(R.string.fab_import_tool)) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.testTag("import_tool_fab")
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 980.dp)
            ) {
                // Header Bar
                WorkbenchHeader(
                    toolCount = uiState.allTools.size,
                    themeMode = uiState.themeMode,
                    sortOption = uiState.sortOption,
                    sortMenuExpanded = sortMenuExpanded,
                    onSortMenuToggle = { sortMenuExpanded = it },
                    onCycleTheme = onCycleTheme,
                    onSortChange = onSortChange
                )

                AnimatedVisibility(visible = uiState.isImporting) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp)
                            .clip(CircleShape)
                    )
                }

                // Search Bar
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.search_placeholder),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "清除搜索"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("search_input")
                )

                // Horizontal Category & Pinned Filter Chips
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = FILTER_ALL) {
                        WorkbenchFilterChip(
                            label = stringResource(R.string.filter_all),
                            selected = uiState.selectedFilter == FILTER_ALL,
                            onClick = { onFilterSelect(FILTER_ALL) }
                        )
                    }
                    item(key = FILTER_PINNED) {
                        val pinCount = uiState.allTools.count { it.isPinned }
                        WorkbenchFilterChip(
                            label = if (pinCount > 0) "${stringResource(R.string.filter_pinned)} $pinCount"
                            else stringResource(R.string.filter_pinned),
                            selected = uiState.selectedFilter == FILTER_PINNED,
                            onClick = { onFilterSelect(FILTER_PINNED) }
                        )
                    }
                    items(uiState.categories, key = { it }) { category ->
                        WorkbenchFilterChip(
                            label = category,
                            selected = uiState.selectedFilter == category,
                            onClick = { onFilterSelect(category) }
                        )
                    }
                }

                // Bento Card Grid or Empty State
                if (uiState.filteredTools.isEmpty()) {
                    EmptyWorkbenchState(
                        isFiltered = uiState.searchQuery.isNotBlank() || uiState.selectedFilter != FILTER_ALL,
                        onResetFilters = onResetFilters,
                        onAddTool = onOpenAddSheet
                    )
                } else {
                    val pinnedTools = remember(uiState.filteredTools) {
                        uiState.filteredTools.filter { it.isPinned }
                    }
                    val otherTools = remember(uiState.filteredTools) {
                        uiState.filteredTools.filterNot { it.isPinned }
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 164.dp),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = 96.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (pinnedTools.isNotEmpty() && uiState.selectedFilter != FILTER_PINNED) {
                            item(
                                span = { GridItemSpan(maxLineSpan) },
                                key = "header_pinned",
                                contentType = "section_header"
                            ) {
                                SectionHeader(
                                    title = stringResource(R.string.section_pinned),
                                    count = pinnedTools.size
                                )
                            }
                            items(
                                items = pinnedTools,
                                key = { it.id },
                                contentType = { "tool_card" }
                            ) { tool ->
                                ToolBentoCard(
                                    tool = tool,
                                    onClick = { onOpenTool(tool) },
                                    onTogglePin = { onTogglePin(tool) },
                                    onEditSource = { onEditSource(tool) },
                                    onUpdatePackage = { onUpdatePackage(tool) },
                                    onEditMeta = { onEditMeta(tool) },
                                    onShareExport = { onShareExport(tool) },
                                    onSaveExport = { onSaveExport(tool) },
                                    onClearStorage = { onClearStorage(tool) },
                                    onDelete = { onDeleteTool(tool) }
                                )
                            }
                        }

                        val displayRest = if (uiState.selectedFilter == FILTER_PINNED) {
                            uiState.filteredTools
                        } else {
                            otherTools
                        }

                        if (displayRest.isNotEmpty()) {
                            if (pinnedTools.isNotEmpty() && uiState.selectedFilter != FILTER_PINNED) {
                                item(
                                    span = { GridItemSpan(maxLineSpan) },
                                    key = "header_all",
                                    contentType = "section_header"
                                ) {
                                    SectionHeader(
                                        title = stringResource(R.string.section_all_tools),
                                        count = displayRest.size,
                                        modifier = Modifier.padding(top = 6.dp)
                                    )
                                }
                            }
                            items(
                                items = displayRest,
                                key = { it.id },
                                contentType = { "tool_card" }
                            ) { tool ->
                                ToolBentoCard(
                                    tool = tool,
                                    onClick = { onOpenTool(tool) },
                                    onTogglePin = { onTogglePin(tool) },
                                    onEditSource = { onEditSource(tool) },
                                    onUpdatePackage = { onUpdatePackage(tool) },
                                    onEditMeta = { onEditMeta(tool) },
                                    onShareExport = { onShareExport(tool) },
                                    onSaveExport = { onSaveExport(tool) },
                                    onClearStorage = { onClearStorage(tool) },
                                    onDelete = { onDeleteTool(tool) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkbenchHeader(
    toolCount: Int,
    themeMode: ThemeMode,
    sortOption: ToolSortOption,
    sortMenuExpanded: Boolean,
    onSortMenuToggle: (Boolean) -> Unit,
    onCycleTheme: () -> Unit,
    onSortChange: (ToolSortOption) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = stringResource(R.string.tool_count_format, toolCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = stringResource(R.string.app_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onCycleTheme,
                modifier = Modifier.testTag("theme_toggle_button")
            ) {
                val themeIcon = when (themeMode) {
                    ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                    ThemeMode.LIGHT -> Icons.Outlined.LightMode
                    ThemeMode.DARK -> Icons.Outlined.DarkMode
                }
                Icon(
                    imageVector = themeIcon,
                    contentDescription = "切换主题（当前：${themeMode.label}）",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                IconButton(
                    onClick = { onSortMenuToggle(true) },
                    modifier = Modifier.testTag("sort_menu_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sort,
                        contentDescription = "排序方式",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { onSortMenuToggle(false) }
                ) {
                    ToolSortOption.entries.forEach { opt ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = opt.label,
                                    fontWeight = if (opt == sortOption) FontWeight.Bold else FontWeight.Normal,
                                    color = if (opt == sortOption) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                onSortChange(opt)
                                onSortMenuToggle(false)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkbenchFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelLarge) },
        shape = RoundedCornerShape(12.dp),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            containerColor = MaterialTheme.colorScheme.surface,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            selectedBorderColor = MaterialTheme.colorScheme.primary
        )
    )
}

@Composable
private fun SectionHeader(
    title: String,
    count: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "· $count",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        )
    }
}

@Composable
private fun ToolBentoCard(
    tool: HtmlToolEntity,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onEditSource: () -> Unit,
    onUpdatePackage: () -> Unit,
    onEditMeta: () -> Unit,
    onShareExport: () -> Unit,
    onSaveExport: () -> Unit,
    onClearStorage: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("tool_card_${tool.id}"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Row: Badge + Pin/Offline indicators + Overflow menu
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ToolIconBadge(
                    iconKey = tool.iconKey,
                    accentColorIndex = tool.accentColorIndex,
                    size = 44.dp,
                    iconSize = 22.dp
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (tool.isPinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "已置顶",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("tool_menu_${tool.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "工具菜单",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (tool.isPinned) stringResource(R.string.action_unpin)
                                        else stringResource(R.string.action_pin)
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.PushPin,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onTogglePin()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_edit_source)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Code,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onEditSource()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_update_package)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.SystemUpdateAlt,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onUpdatePackage()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_edit_meta)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onEditMeta()
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_export_share)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onShareExport()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_export_save)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onSaveExport()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_clear_storage)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteSweep,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onClearStorage()
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(R.string.action_delete),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                }
                            )
                        }
                    }
                }
            }

            // Title & Description
            Column(
                modifier = Modifier.padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = tool.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tool.description.ifBlank {
                        if (tool.isZipBundle) "多文件网页包（${tool.fileCount} 个文件）"
                        else "本地 HTML 单页工具"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Bottom Meta Strip: Category / Type / Offline indicator / Size
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Text(
                            text = tool.category,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Text(
                            text = if (tool.isZipBundle) "ZIP" else "HTML",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                    if (tool.offlineOnly) {
                        Icon(
                            imageVector = Icons.Outlined.CloudOff,
                            contentDescription = "纯离线隔离",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }

                Text(
                    text = if (tool.lastOpenedAt > 0L) formatRelativeTime(tool.lastOpenedAt)
                    else formatByteSize(tool.fileSizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun EmptyWorkbenchState(
    isFiltered: Boolean,
    onResetFilters: () -> Unit,
    onAddTool: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_workbench_1795664185258),
            contentDescription = stringResource(R.string.empty_tools_title),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(width = 210.dp, height = 156.dp)
                .clip(RoundedCornerShape(22.dp))
        )
        Spacer(Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.empty_tools_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.empty_tools_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(18.dp))
        if (isFiltered) {
            OutlinedButton(onClick = onResetFilters) {
                Text(stringResource(R.string.action_reset_filter))
            }
        } else {
            OutlinedButton(onClick = onAddTool) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.fab_import_tool))
            }
        }
    }
}
