package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.InsertChart
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.swatchAt
import java.util.Locale

data class ToolIconOption(
    val key: String,
    val label: String,
    val icon: ImageVector
)

val ToolIconOptions = listOf(
    ToolIconOption("code", "代码", Icons.Rounded.Code),
    ToolIconOption("timer", "计时", Icons.Rounded.Timer),
    ToolIconOption("calc", "计算", Icons.Rounded.Calculate),
    ToolIconOption("brush", "画板", Icons.Rounded.Brush),
    ToolIconOption("bolt", "效率", Icons.Rounded.Bolt),
    ToolIconOption("spark", "灵感", Icons.Rounded.AutoAwesome),
    ToolIconOption("layers", "模块", Icons.Rounded.Layers),
    ToolIconOption("chart", "图表", Icons.Rounded.InsertChart),
    ToolIconOption("wrench", "工具", Icons.Rounded.Build),
    ToolIconOption("doc", "文档", Icons.Rounded.Description),
    ToolIconOption("globe", "网页", Icons.Rounded.Public),
    ToolIconOption("plugin", "插件", Icons.Rounded.Extension)
)

fun resolveToolIcon(iconKey: String): ImageVector =
    ToolIconOptions.firstOrNull { it.key == iconKey }?.icon ?: Icons.Rounded.Code

@Composable
fun ToolIconBadge(
    iconKey: String,
    accentColorIndex: Int,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val swatch = swatchAt(accentColorIndex)
    val bg = if (isDark) swatch.darkContainer else swatch.lightContainer
    val fg = if (isDark) swatch.darkContent else swatch.lightContent

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(13.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = resolveToolIcon(iconKey),
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(iconSize)
        )
    }
}

fun formatByteSize(bytes: Long): String {
    if (bytes < 1024L) return "${bytes}B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1fKB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.2fMB", mb)
}

fun formatRelativeTime(timestampMillis: Long): String {
    if (timestampMillis <= 0L) return "尚未运行"
    val diff = (System.currentTimeMillis() - timestampMillis).coerceAtLeast(0L)
    val minutes = diff / 60_000L
    val hours = minutes / 60L
    val days = hours / 24L
    return when {
        minutes < 1L -> "刚刚"
        minutes < 60L -> "${minutes}分钟前"
        hours < 24L -> "${hours}小时前"
        days < 30L -> "${days}天前"
        else -> "${days / 30}个月前"
    }
}
