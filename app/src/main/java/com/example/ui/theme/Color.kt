package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Light Mode — Warm Alabaster Modern Minimalist Workbench
val LightBackground = Color(0xFFF7F7F5)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFEFEFE9)
val LightSurfaceContainerLow = Color(0xFFFCFCFA)
val LightSurfaceContainer = Color(0xFFF3F3EE)
val LightSurfaceContainerHigh = Color(0xFFEAEAE3)
val LightOnBackground = Color(0xFF141518)
val LightOnSurface = Color(0xFF141518)
val LightOnSurfaceVariant = Color(0xFF5D6270)
val LightOutline = Color(0xFFD6D6CE)
val LightOutlineVariant = Color(0xFFE5E5DF)
val LightPrimary = Color(0xFF2D5BFF)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFE9EEFF)
val LightOnPrimaryContainer = Color(0xFF0E298C)
val LightSecondary = Color(0xFF4B5568)
val LightOnSecondary = Color(0xFFFFFFFF)
val LightSecondaryContainer = Color(0xFFE6E9F0)
val LightOnSecondaryContainer = Color(0xFF1E2430)
val LightTertiary = Color(0xFF0D9488)
val LightOnTertiary = Color(0xFFFFFFFF)
val LightError = Color(0xFFDC2626)
val LightOnError = Color(0xFFFFFFFF)
val LightErrorContainer = Color(0xFFFEE2E2)
val LightOnErrorContainer = Color(0xFF7F1D1D)

// Dark Mode — Deep Obsidian Minimalist Workbench
val DarkBackground = Color(0xFF0F1115)
val DarkSurface = Color(0xFF181B21)
val DarkSurfaceVariant = Color(0xFF222630)
val DarkSurfaceContainerLow = Color(0xFF14171C)
val DarkSurfaceContainer = Color(0xFF1C2028)
val DarkSurfaceContainerHigh = Color(0xFF252A35)
val DarkOnBackground = Color(0xFFF3F4F6)
val DarkOnSurface = Color(0xFFF3F4F6)
val DarkOnSurfaceVariant = Color(0xFF9BA3B4)
val DarkOutline = Color(0xFF394050)
val DarkOutlineVariant = Color(0xFF2B303D)
val DarkPrimary = Color(0xFF6B8AFF)
val DarkOnPrimary = Color(0xFF0A1845)
val DarkPrimaryContainer = Color(0xFF1E2D5F)
val DarkOnPrimaryContainer = Color(0xFFDCE4FF)
val DarkSecondary = Color(0xFFB4BCD0)
val DarkOnSecondary = Color(0xFF1F2533)
val DarkSecondaryContainer = Color(0xFF2A303E)
val DarkOnSecondaryContainer = Color(0xFFE1E6F2)
val DarkTertiary = Color(0xFF2DD4BF)
val DarkOnTertiary = Color(0xFF042F2E)
val DarkError = Color(0xFFF87171)
val DarkOnError = Color(0xFF450A0A)
val DarkErrorContainer = Color(0xFF5C1919)
val DarkOnErrorContainer = Color(0xFFFECACA)

// Semantic Console & Status Colors
val ConsoleLogColor = Color(0xFF64748B)
val ConsoleInfoColor = Color(0xFF2563EB)
val ConsoleWarnColor = Color(0xFFD97706)
val ConsoleErrorColor = Color(0xFFDC2626)
val StatusSuccessColor = Color(0xFF129A63)

data class ToolAccentSwatch(
    val name: String,
    val lightContainer: Color,
    val lightContent: Color,
    val darkContainer: Color,
    val darkContent: Color
)

// 8 Disciplined Low-Saturation Swatches for Tool Cards
val ToolAccentSwatches = listOf(
    ToolAccentSwatch(
        name = "钴蓝",
        lightContainer = Color(0xFFE8EEFF),
        lightContent = Color(0xFF244EE0),
        darkContainer = Color(0xFF1C2A54),
        darkContent = Color(0xFF8AA5FF)
    ),
    ToolAccentSwatch(
        name = "翡翠",
        lightContainer = Color(0xFFE4F7EF),
        lightContent = Color(0xFF0F7F53),
        darkContainer = Color(0xFF14382B),
        darkContent = Color(0xFF5EEAD4)
    ),
    ToolAccentSwatch(
        name = "琥珀",
        lightContainer = Color(0xFFFEF3DC),
        lightContent = Color(0xFFB45309),
        darkContainer = Color(0xFF3F2B11),
        darkContent = Color(0xFFFBBF24)
    ),
    ToolAccentSwatch(
        name = "珊瑚",
        lightContainer = Color(0xFFFEEAE6),
        lightContent = Color(0xFFC83E2B),
        darkContainer = Color(0xFF441F1C),
        darkContent = Color(0xFFFCA5A5)
    ),
    ToolAccentSwatch(
        name = "青碧",
        lightContainer = Color(0xFFE2F5F8),
        lightContent = Color(0xFF0E7490),
        darkContainer = Color(0xFF143540),
        darkContent = Color(0xFF67E8F9)
    ),
    ToolAccentSwatch(
        name = "紫罗兰",
        lightContainer = Color(0xFFF1ECFE),
        lightContent = Color(0xFF6D28D9),
        darkContainer = Color(0xFF2E1E54),
        darkContent = Color(0xFFC4B5FD)
    ),
    ToolAccentSwatch(
        name = "赤陶",
        lightContainer = Color(0xFFFBECE4),
        lightContent = Color(0xFF9A3412),
        darkContainer = Color(0xFF3E2216),
        darkContent = Color(0xFFFDBA74)
    ),
    ToolAccentSwatch(
        name = "石墨",
        lightContainer = Color(0xFFECEEF2),
        lightContent = Color(0xFF374151),
        darkContainer = Color(0xFF282E3A),
        darkContent = Color(0xFFD1D5DB)
    )
)

fun swatchAt(index: Int): ToolAccentSwatch =
    ToolAccentSwatches[index.coerceIn(0, ToolAccentSwatches.lastIndex)]
