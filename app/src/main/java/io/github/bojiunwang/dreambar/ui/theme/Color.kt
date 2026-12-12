package io.github.bojiunwang.dreambar.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 檔案層級：UI / 完整 Material Design 3 Expressive 色彩系統（Seed: #EFF2F6 純粹霜白・高對比層級）
 * 套用模式：Design Token System（完整角色色、5 階 Tonal Surface Container、Inverse 與 Fixed Accent）
 *
 * 為什麼這樣設計（Why）：
 * 以「純粹霜白（Pure Frost White）」為視覺基調，徹底消除黃綠／橄欖偏色，同時針對所有 M3 元件
 * 拉開清晰可辨的色階對比：
 * 1. 淺色模式以清透霜白畫布（#EFF2F6）托出純雪白主卡片（surfaceContainerLow = #FFFFFF），
 *    卡片內次級面板（#E6EBF2）與進度條底軌（#CFD7E3）逐階分明；
 * 2. 主／副／點綴容器（冰霜藍 #C9DBF2、霜銀藍 #D4DFEE、冰川青 #C0E8F2）與中性灰階容器拉開明確色差，
 *    讓 Hero 卡片、FAB、Tonal 按鈕、底部導覽選中膠囊、Switch 與圖示徽章皆具備高辨識度；
 * 3. 深色模式同步建構深邃寒霜夜（#0D1117）與清亮純粹霜白主色（#DCEBFF），所有文字與元件均達 WCAG AA／AAA。
 */
val SeedPureFrost = Color(0xFFEFF2F6)

// ==================== Light Theme Tokens (M3 Expressive 純粹霜白・高對比) ====================
val LightPrimary = Color(0xFF141D2B)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFC9DBF2)
val LightOnPrimaryContainer = Color(0xFF0A1726)

val LightSecondary = Color(0xFF37495E)
val LightOnSecondary = Color(0xFFFFFFFF)
val LightSecondaryContainer = Color(0xFFD4DFEE)
val LightOnSecondaryContainer = Color(0xFF0F1F30)

val LightTertiary = Color(0xFF186475)
val LightOnTertiary = Color(0xFFFFFFFF)
val LightTertiaryContainer = Color(0xFFC0E8F2)
val LightOnTertiaryContainer = Color(0xFF052831)

val LightBackground = Color(0xFFEFF2F6)
val LightOnBackground = Color(0xFF11161F)
val LightSurface = Color(0xFFEFF2F6)
val LightOnSurface = Color(0xFF11161F)
val LightSurfaceVariant = Color(0xFFDFE5EE)
val LightOnSurfaceVariant = Color(0xFF434C5B)

// M3 Expressive 5-Tier Surface Container Ladder (Light: 霜白畫布 #EFF2F6 襯托純白卡片 #FFFFFF)
val LightSurfaceDim = Color(0xFFD2D9E4)
val LightSurfaceBright = Color(0xFFFFFFFF)
val LightSurfaceContainerLowest = Color(0xFFFFFFFF)
val LightSurfaceContainerLow = Color(0xFFFFFFFF)
val LightSurfaceContainer = Color(0xFFE6EBF2)
val LightSurfaceContainerHigh = Color(0xFFDCE2EC)
val LightSurfaceContainerHighest = Color(0xFFCFD7E3)

val LightOutline = Color(0xFF5B6575)
val LightOutlineVariant = Color(0xFFB5BFCE)
val LightInverseSurface = Color(0xFF1D232E)
val LightInverseOnSurface = Color(0xFFF3F6FA)
val LightInversePrimary = Color(0xFFC9DBF2)
val LightScrim = Color(0xFF000000)

// M3 Expressive Fixed Accent Roles (Light & Dark Shared Semantic Tone)
val PrimaryFixed = Color(0xFFC9DBF2)
val PrimaryFixedDim = Color(0xFFA9C3E6)
val OnPrimaryFixed = Color(0xFF0A1726)
val OnPrimaryFixedVariant = Color(0xFF243952)

val SecondaryFixed = Color(0xFFD4DFEE)
val SecondaryFixedDim = Color(0xFFB7C7DD)
val OnSecondaryFixed = Color(0xFF0F1F30)
val OnSecondaryFixedVariant = Color(0xFF2D3E52)

val TertiaryFixed = Color(0xFFC0E8F2)
val TertiaryFixedDim = Color(0xFF9AD5E4)
val OnTertiaryFixed = Color(0xFF052831)
val OnTertiaryFixedVariant = Color(0xFF104F5E)

// ==================== Dark Theme Tokens (M3 Expressive 深邃霜白・高對比) ====================
val DarkPrimary = Color(0xFFDCEBFF)
val DarkOnPrimary = Color(0xFF09182B)
val DarkPrimaryContainer = Color(0xFF1F3B5C)
val DarkOnPrimaryContainer = Color(0xFFE8F3FF)

val DarkSecondary = Color(0xFFB9CCE3)
val DarkOnSecondary = Color(0xFF112236)
val DarkSecondaryContainer = Color(0xFF2B3E56)
val DarkOnSecondaryContainer = Color(0xFFE4EFFC)

val DarkTertiary = Color(0xFF8ADCEB)
val DarkOnTertiary = Color(0xFF042A33)
val DarkTertiaryContainer = Color(0xFF134C59)
val DarkOnTertiaryContainer = Color(0xFFC8F3FC)

val DarkBackground = Color(0xFF0D1117)
val DarkOnBackground = Color(0xFFF2F5FA)
val DarkSurface = Color(0xFF0D1117)
val DarkOnSurface = Color(0xFFF2F5FA)
val DarkSurfaceVariant = Color(0xFF343E4D)
val DarkOnSurfaceVariant = Color(0xFFC3CBD9)

// M3 Expressive 5-Tier Surface Container Ladder (Dark: 深邃寒霜夜逐階提亮)
val DarkSurfaceDim = Color(0xFF0D1117)
val DarkSurfaceBright = Color(0xFF364152)
val DarkSurfaceContainerLowest = Color(0xFF080B0F)
val DarkSurfaceContainerLow = Color(0xFF161C24)
val DarkSurfaceContainer = Color(0xFF1E2530)
val DarkSurfaceContainerHigh = Color(0xFF262F3D)
val DarkSurfaceContainerHighest = Color(0xFF303B4C)

val DarkOutline = Color(0xFF8894A8)
val DarkOutlineVariant = Color(0xFF445063)
val DarkInverseSurface = Color(0xFFF2F5FA)
val DarkInverseOnSurface = Color(0xFF1D232E)
val DarkInversePrimary = Color(0xFF141D2B)
val DarkScrim = Color(0xFF000000)

// ==================== Semantic Financial Status Colors (M3 Full Container Pairs) ====================
val StatusPaidOffLight = Color(0xFF1F7A4D)
val StatusPaidOffContainerLight = Color(0xFFC8F0DA)
val StatusOnPaidOffContainerLight = Color(0xFF002112)

val StatusPaidOffDark = Color(0xFF66D99F)
val StatusPaidOffContainerDark = Color(0xFF0F5132)
val StatusOnPaidOffContainerDark = Color(0xFFC8F0DA)

val StatusAlmostDoneLight = Color(0xFF8F5200)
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
