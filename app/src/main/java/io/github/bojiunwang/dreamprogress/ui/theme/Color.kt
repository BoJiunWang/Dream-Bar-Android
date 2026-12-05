package io.github.bojiunwang.dreamprogress.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 檔案層級：UI / Material Design 3 Expressive 色彩系統（Seed: #85CED1 柔和青藍）
 * 套用模式：Design Token System（5 階 Tonal Surface Container 系統）
 *
 * 為什麼這樣設計（Why）：
 * Google 官方 Material Design 3 Expressive 摒棄厚重陰影，改採高辨識度色彩對比與
 * 五階表面容器色階（surfaceContainerLowest → surfaceContainerHighest）營造立體層級。
 * 本檔以規格指定的 #85CED1（Mist Cyan 柔和青藍）為種子色，搭配活潑溫暖的珊瑚橘第三色
 * （Tertiary）與語意狀態色，讓淺色與深色模式皆具備鮮明而和諧的 Expressive 視覺表現。
 */
val SeedMistCyan = Color(0xFF85CED1)

// ==================== Light Theme Tokens (M3 Expressive) ====================
val LightPrimary = Color(0xFF00696F)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFF9DF0F4)
val LightOnPrimaryContainer = Color(0xFF002022)

val LightSecondary = Color(0xFF396568)
val LightOnSecondary = Color(0xFFFFFFFF)
val LightSecondaryContainer = Color(0xFFB8E4E7)
val LightOnSecondaryContainer = Color(0xFF042022)

val LightTertiary = Color(0xFF98472D)
val LightOnTertiary = Color(0xFFFFFFFF)
val LightTertiaryContainer = Color(0xFFFFDBD0)
val LightOnTertiaryContainer = Color(0xFF3A0B00)

val LightBackground = Color(0xFFF4FAFA)
val LightOnBackground = Color(0xFF0E1F20)
val LightSurface = Color(0xFFF4FAFA)
val LightOnSurface = Color(0xFF0E1F20)
val LightSurfaceVariant = Color(0xFFDCE8E9)
val LightOnSurfaceVariant = Color(0xFF3D5254)

// M3 Expressive 5-Tier Surface Container Ladder (Light)
val LightSurfaceDim = Color(0xFFD3E0E1)
val LightSurfaceBright = Color(0xFFF8FCFC)
val LightSurfaceContainerLowest = Color(0xFFFFFFFF)
val LightSurfaceContainerLow = Color(0xFFEEF7F7)
val LightSurfaceContainer = Color(0xFFE5F1F2)
val LightSurfaceContainerHigh = Color(0xFFDBE9EA)
val LightSurfaceContainerHighest = Color(0xFFCFE0E2)

val LightOutline = Color(0xFF6A8082)
val LightOutlineVariant = Color(0xFFBBD0D2)

// ==================== Dark Theme Tokens (M3 Expressive) ====================
val DarkPrimary = Color(0xFF85CED1)
val DarkOnPrimary = Color(0xFF00373A)
val DarkPrimaryContainer = Color(0xFF004F54)
val DarkOnPrimaryContainer = Color(0xFFA8F2F6)

val DarkSecondary = Color(0xFFB0CCCE)
val DarkOnSecondary = Color(0xFF1A3537)
val DarkSecondaryContainer = Color(0xFF28494C)
val DarkOnSecondaryContainer = Color(0xFFCCE8EA)

val DarkTertiary = Color(0xFFFFB59D)
val DarkOnTertiary = Color(0xFF5A1C07)
val DarkTertiaryContainer = Color(0xFF79311A)
val DarkOnTertiaryContainer = Color(0xFFFFDBD0)

val DarkBackground = Color(0xFF0A1415)
val DarkOnBackground = Color(0xFFE0EFEF)
val DarkSurface = Color(0xFF0A1415)
val DarkOnSurface = Color(0xFFE0EFEF)
val DarkSurfaceVariant = Color(0xFF213335)
val DarkOnSurfaceVariant = Color(0xFF9FB6B8)

// M3 Expressive 5-Tier Surface Container Ladder (Dark)
val DarkSurfaceDim = Color(0xFF081011)
val DarkSurfaceBright = Color(0xFF27393C)
val DarkSurfaceContainerLowest = Color(0xFF050C0D)
val DarkSurfaceContainerLow = Color(0xFF101C1E)
val DarkSurfaceContainer = Color(0xFF152427)
val DarkSurfaceContainerHigh = Color(0xFF1E2F32)
val DarkSurfaceContainerHighest = Color(0xFF283B3F)

val DarkOutline = Color(0xFF6C8588)
val DarkOutlineVariant = Color(0xFF2E4346)

// ==================== Semantic Financial Status Colors ====================
val StatusPaidOffLight = Color(0xFF138655)
val StatusPaidOffDark = Color(0xFF57DA9E)
val StatusAlmostDoneLight = Color(0xFFC4730E)
val StatusAlmostDoneDark = Color(0xFFF6B75D)
val StatusDangerLight = Color(0xFFBA1A1A)
val StatusDangerDark = Color(0xFFFFB4AB)
val StatusDangerContainerLight = Color(0xFFFFDAD6)
val StatusDangerContainerDark = Color(0xFF93000A)

// ==================== Harmonious Interactive Chart Palette ====================
val ChartPalette = listOf(
    Color(0xFF00696F), // Expressive Deep Teal
    Color(0xFF52B8BC), // Mist Cyan Vivid
    Color(0xFFE07A5F), // Warm Terracotta
    Color(0xFFE09F3E), // Golden Amber
    Color(0xFF2D9C6C), // Emerald Mint
    Color(0xFF6B73B8), // Soft Indigo
    Color(0xFF3A82A8), // Coastal Blue
    Color(0xFF8C6BB1)  // Muted Plum
)
