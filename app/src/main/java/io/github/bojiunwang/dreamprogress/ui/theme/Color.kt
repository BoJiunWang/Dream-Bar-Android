package io.github.bojiunwang.dreamprogress.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 檔案層級：UI / 完整 Material Design 3 Expressive 色彩系統（Seed: #F3F2EC 暖亞麻白）
 * 套用模式：Design Token System（完整角色色、5 階 Tonal Surface Container、Inverse 與 Fixed Accent）
 *
 * 為什麼這樣設計（Why）：
 * 以 #F3F2EC 暖亞麻白為淺色畫布與色相基準，依 Material Design 3 Expressive HCT 色調系統
 * 完整建構淺／深色角色色（橄欖苔主色、暖石輔助色、赤陶點綴色、5 階表面容器與 Fixed Accent），
 * 確保所有 M3 Expressive 元件具備高對比與一致溫潤質感，同時於設定頁提供選用之系統動態配色開關。
 */
val SeedWarmLinen = Color(0xFFF3F2EC)

// ==================== Light Theme Tokens (M3 Expressive #F3F2EC Complete) ====================
val LightPrimary = Color(0xFF525E28)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFD6E79E)
val LightOnPrimaryContainer = Color(0xFF161E00)

val LightSecondary = Color(0xFF5E604A)
val LightOnSecondary = Color(0xFFFFFFFF)
val LightSecondaryContainer = Color(0xFFD8DBC0)
val LightOnSecondaryContainer = Color(0xFF1B1D0C)

val LightTertiary = Color(0xFF8E4A2A)
val LightOnTertiary = Color(0xFFFFFFFF)
val LightTertiaryContainer = Color(0xFFFFDBCC)
val LightOnTertiaryContainer = Color(0xFF351000)

val LightBackground = Color(0xFFF3F2EC)
val LightOnBackground = Color(0xFF1B1C17)
val LightSurface = Color(0xFFF3F2EC)
val LightOnSurface = Color(0xFF1B1C17)
val LightSurfaceVariant = Color(0xFFE4E3D7)
val LightOnSurfaceVariant = Color(0xFF47483E)

// M3 Expressive 5-Tier Surface Container Ladder (Light, anchored on #F3F2EC)
val LightSurfaceDim = Color(0xFFD8D6CC)
val LightSurfaceBright = Color(0xFFFAF9F4)
val LightSurfaceContainerLowest = Color(0xFFFFFFFF)
val LightSurfaceContainerLow = Color(0xFFF6F5F0)
val LightSurfaceContainer = Color(0xFFECEBE3)
val LightSurfaceContainerHigh = Color(0xFFE5E4DB)
val LightSurfaceContainerHighest = Color(0xFFDFDDD3)

val LightOutline = Color(0xFF77786D)
val LightOutlineVariant = Color(0xFFC8C7BA)
val LightInverseSurface = Color(0xFF30312B)
val LightInverseOnSurface = Color(0xFFF3F2EC)
val LightInversePrimary = Color(0xFFBACC85)
val LightScrim = Color(0xFF000000)

// M3 Expressive Fixed Accent Roles (Light & Dark Shared Semantic Tone)
val PrimaryFixed = Color(0xFFD6E79E)
val PrimaryFixedDim = Color(0xFFBACC85)
val OnPrimaryFixed = Color(0xFF161E00)
val OnPrimaryFixedVariant = Color(0xFF3B4812)

val SecondaryFixed = Color(0xFFD8DBC0)
val SecondaryFixedDim = Color(0xFFC7C8AE)
val OnSecondaryFixed = Color(0xFF1B1D0C)
val OnSecondaryFixedVariant = Color(0xFF464834)

val TertiaryFixed = Color(0xFFFFDBCC)
val TertiaryFixedDim = Color(0xFFFFB595)
val OnTertiaryFixed = Color(0xFF351000)
val OnTertiaryFixedVariant = Color(0xFF72361A)

// ==================== Dark Theme Tokens (M3 Expressive #F3F2EC Complete) ====================
val DarkPrimary = Color(0xFFBACC85)
val DarkOnPrimary = Color(0xFF263100)
val DarkPrimaryContainer = Color(0xFF3B4812)
val DarkOnPrimaryContainer = Color(0xFFD6E79E)

val DarkSecondary = Color(0xFFC7C8AE)
val DarkOnSecondary = Color(0xFF30321F)
val DarkSecondaryContainer = Color(0xFF464834)
val DarkOnSecondaryContainer = Color(0xFFE3E4C9)

val DarkTertiary = Color(0xFFFFB595)
val DarkOnTertiary = Color(0xFF542108)
val DarkTertiaryContainer = Color(0xFF72361A)
val DarkOnTertiaryContainer = Color(0xFFFFDBCC)

val DarkBackground = Color(0xFF131410)
val DarkOnBackground = Color(0xFFE5E3DA)
val DarkSurface = Color(0xFF131410)
val DarkOnSurface = Color(0xFFE5E3DA)
val DarkSurfaceVariant = Color(0xFF47483E)
val DarkOnSurfaceVariant = Color(0xFFC8C7BA)

// M3 Expressive 5-Tier Surface Container Ladder (Dark, Warm Charcoal-Olive)
val DarkSurfaceDim = Color(0xFF131410)
val DarkSurfaceBright = Color(0xFF393A33)
val DarkSurfaceContainerLowest = Color(0xFF0E0F0B)
val DarkSurfaceContainerLow = Color(0xFF1B1C17)
val DarkSurfaceContainer = Color(0xFF1F201B)
val DarkSurfaceContainerHigh = Color(0xFF2A2B25)
val DarkSurfaceContainerHighest = Color(0xFF35362F)

val DarkOutline = Color(0xFF919186)
val DarkOutlineVariant = Color(0xFF47483E)
val DarkInverseSurface = Color(0xFFF3F2EC)
val DarkInverseOnSurface = Color(0xFF30312B)
val DarkInversePrimary = Color(0xFF525E28)
val DarkScrim = Color(0xFF000000)

// ==================== Semantic Financial Status Colors (M3 Full Container Pairs) ====================
val StatusPaidOffLight = Color(0xFF1F7A4D)
val StatusPaidOffContainerLight = Color(0xFFC8F0DA)
val StatusOnPaidOffContainerLight = Color(0xFF002112)

val StatusPaidOffDark = Color(0xFF66D99F)
val StatusPaidOffContainerDark = Color(0xFF0F5132)
val StatusOnPaidOffContainerDark = Color(0xFFC8F0DA)

val StatusAlmostDoneLight = Color(0xFFB86B14)
val StatusAlmostDoneContainerLight = Color(0xFFFFE0B8)
val StatusOnAlmostDoneContainerLight = Color(0xFF331900)

val StatusAlmostDoneDark = Color(0xFFF6B75D)
val StatusAlmostDoneContainerDark = Color(0xFF633B00)
val StatusOnAlmostDoneContainerDark = Color(0xFFFFE0B8)

val StatusDangerLight = Color(0xFFBA1A1A)
val StatusOnDangerLight = Color(0xFFFFFFFF)
val StatusDangerContainerLight = Color(0xFFFFDAD6)
val StatusOnDangerContainerLight = Color(0xFF410002)

val StatusDangerDark = Color(0xFFFFB4AB)
val StatusOnDangerDark = Color(0xFF690005)
val StatusDangerContainerDark = Color(0xFF93000A)
val StatusOnDangerContainerDark = Color(0xFFFFDAD6)

val FireworkGold = Color(0xFFFFD54F)

// ==================== Harmonious Interactive Chart Palettes (Light & Dark Tuned) ====================
// 前兩色由 Theme.expressiveChartPalette() 動態注入 primary / tertiary，此處提供後續 6 色高對比補充色票
val ChartSupplementalLight = listOf(
    Color(0xFF3B7A72), // Sage Teal
    Color(0xFFC4842D), // Warm Ochre
    Color(0xFF2E7D5B), // Forest Emerald
    Color(0xFF6C679E), // Muted Slate Violet
    Color(0xFF4E7496), // Coastal Steel
    Color(0xFFA45B77)  // Dusty Berry
)

val ChartSupplementalDark = listOf(
    Color(0xFF7FD1C6), // Luminous Sage Teal
    Color(0xFFF0BC6D), // Luminous Warm Ochre
    Color(0xFF75D6A8), // Luminous Forest Emerald
    Color(0xFFB6B1E8), // Luminous Slate Violet
    Color(0xFF95BCE0), // Luminous Coastal Steel
    Color(0xFFE59BB7)  // Luminous Dusty Berry
)

val ChartPalette = listOf(
    LightPrimary,
    LightTertiary
) + ChartSupplementalLight
