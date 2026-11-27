package com.example.data.model

import android.net.Uri
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "html_tools")
data class HtmlToolEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String = "",
    val category: String = "效率",
    val tags: String = "",
    val accentColorIndex: Int = 0,
    val iconKey: String = "code",
    val entryFile: String = "index.html",
    val isZipBundle: Boolean = false,
    val isPinned: Boolean = false,
    val offlineOnly: Boolean = false,
    val allowCorsProxy: Boolean = false,
    val sourceUrl: String = "",
    val fileSizeBytes: Long = 0L,
    val fileCount: Int = 1,
    val createdAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = 0L,
    val openCount: Int = 0
) {
    val virtualHost: String
        get() = "t-$id.tool.local"

    val virtualOrigin: String
        get() = "https://$virtualHost"

    val entryUrl: String
        get() = "$virtualOrigin/${entryFile.trimStart('/')}"

    val tagList: List<String>
        get() = tags.split(",", "，", " ")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
}

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色")
}

enum class ToolSortOption(val label: String) {
    RECENT("最近使用"),
    CREATED("最新添加"),
    NAME("按名称")
}

enum class ConsoleLevel(val label: String) {
    LOG("LOG"),
    INFO("INFO"),
    WARN("WARN"),
    ERROR("ERROR")
}

data class ConsoleLogEntry(
    val id: Long,
    val level: ConsoleLevel,
    val message: String,
    val sourceLine: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class ToolEditableFile(
    val relativePath: String,
    val sizeBytes: Long
)

data class PendingImportPreview(
    val sourceUri: Uri?,
    val rawHtmlText: String? = null,
    val downloadedTempFile: java.io.File? = null,
    val sourceUrl: String = "",
    val suggestedTitle: String,
    val suggestedCategory: String = "效率",
    val isZip: Boolean = false,
    val detectedExternalCdn: Boolean = false,
    val sourceDisplayName: String = ""
)

val DefaultCategories = listOf("效率", "开发", "计算", "创意", "生活")
