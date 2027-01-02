package io.github.bojiunwang.dreambar.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 檔案層級：UI / 官方 Material Color Utilities（MCU）「金白水清」色彩系統
 * 套用模式：Design Token System（TonalPalette / Hct 精算＋手動鎖定 Tertiary＋5 階單調 Surface Ladder）
 *
 * 為什麼這樣設計（Why）：
 * 1. **避開 `SchemeExpressive` 色相漂移**：原生 `SchemeExpressive` 會自動旋轉輔助色至綠（木）或紫紅（火）；
 *    本色盤改以官方 `@material/material-color-utilities@0.3.0` 之 `TonalPalette` + `Hct` 計算（忠實／TonalSpot 思維），
 *    並手動鎖定 `Tertiary` 與圖表色票於「金、水、微冷土」安全區，確保全站色調純粹穩定。
 * 2. **Light 補金／Dark 養水**：
 *    - Light Mode：Tone 98–90 冷調白與銀灰 Surface 搭配鈷藍主色 `#1953D6`（對比 6.46:1），頭腦清晰、果斷落地。
 *    - Dark Mode：玄藍暗能 Surface 搭配冰銀藍光點主色 `#B6C8FF`（對比 8.45:1），專注沈靜。
 * 3. **語意色弱化**：成功／已圓夢狀態改採高明度冰藍／銀白水色替代鮮綠，警告紅壓低彩度（C=44）且克制面積。
 */
val SeedBrandBlue = Color(0xFF1953D6)
val SeedPureFrost = SeedBrandBlue

// ==================== Light Theme Tokens (補金：Tone 98–90 冷白銀灰 Surface ＋ #1953D6) ====================
val LightPrimary = Color(0xFF1953D6)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFDFE4FF)
val LightOnPrimaryContainer = Color(0xFF001E5E)

val LightSecondary = Color(0xFF545F71)
val LightOnSecondary = Color(0xFFFFFFFF)
val LightSecondaryContainer = Color(0xFFD8E3F8)
val LightOnSecondaryContainer = Color(0xFF192434)

// 手動鎖定於水金冰川青藍（H=225°, C=30），零綠色、零紫紅偏移
val LightTertiary = Color(0xFF2C6579)
val LightOnTertiary = Color(0xFFFFFFFF)
val LightTertiaryContainer = Color(0xFFC1ECFF)
val LightOnTertiaryContainer = Color(0xFF002833)

val LightBackground = Color(0xFFFAF9FD)
val LightOnBackground = Color(0xFF1A1C1E)
val LightSurface = Color(0xFFFAF9FD)
val LightOnSurface = Color(0xFF1A1C1E)
val LightSurfaceVariant = Color(0xFFDFE2EB)
val LightOnSurfaceVariant = Color(0xFF43474E)

// M3 Expressive 5-Tier Surface Container Ladder (Light: 嚴格單調遞減 T=100 → 98 → 96 → 94 → 92 → 90 → 87)
val LightSurfaceDim = Color(0xFFDAD9DD)
val LightSurfaceBright = Color(0xFFFAF9FD)
val LightSurfaceContainerLowest = Color(0xFFFFFFFF)
val LightSurfaceContainerLow = Color(0xFFF4F3F7)
val LightSurfaceContainer = Color(0xFFEEEDF1)
val LightSurfaceContainerHigh = Color(0xFFE8E8EB)
val LightSurfaceContainerHighest = Color(0xFFE3E2E6)

val LightOutline = Color(0xFF73777F)
val LightOutlineVariant = Color(0xFFC3C6CF)
val LightInverseSurface = Color(0xFF2F3033)
val LightInverseOnSurface = Color(0xFFF1F0F4)
val LightInversePrimary = Color(0xFFB6C8FF)
val LightScrim = Color(0xFF000000)

// M3 Expressive Fixed Accent Roles (Light & Dark Shared Semantic Tone)
val PrimaryFixed = Color(0xFFDFE4FF)
val PrimaryFixedDim = Color(0xFFB6C8FF)
val OnPrimaryFixed = Color(0xFF00174C)
val OnPrimaryFixedVariant = Color(0xFF0039A1)

val SecondaryFixed = Color(0xFFD8E3F8)
val SecondaryFixedDim = Color(0xFFBCC7DB)
val OnSecondaryFixed = Color(0xFF111C2B)
val OnSecondaryFixedVariant = Color(0xFF3D4758)

val TertiaryFixed = Color(0xFFC1ECFF)
val TertiaryFixedDim = Color(0xFF9DD4EB)
val OnTertiaryFixed = Color(0xFF001F29)
val OnTertiaryFixedVariant = Color(0xFF00485C)

// ==================== Dark Theme Tokens (養水：玄藍暗能 Surface ＋ #B6C8FF 冰銀光點) ====================
val DarkPrimary = Color(0xFFB6C8FF)
val DarkOnPrimary = Color(0xFF002571)
val DarkPrimaryContainer = Color(0xFF0039A1)
val DarkOnPrimaryContainer = Color(0xFFDFE4FF)

val DarkSecondary = Color(0xFFBCC7DB)
val DarkOnSecondary = Color(0xFF263141)
val DarkSecondaryContainer = Color(0xFF3D4758)
val DarkOnSecondaryContainer = Color(0xFFD8E3F8)

val DarkTertiary = Color(0xFF9DD4EB)
val DarkOnTertiary = Color(0xFF00313E)
val DarkTertiaryContainer = Color(0xFF00485C)
val DarkOnTertiaryContainer = Color(0xFFC1ECFF)

val DarkBackground = Color(0xFF121316)
val DarkOnBackground = Color(0xFFE3E2E6)
val DarkSurface = Color(0xFF121316)
val DarkOnSurface = Color(0xFFE3E2E6)
val DarkSurfaceVariant = Color(0xFF43474E)
val DarkOnSurfaceVariant = Color(0xFFC3C6CF)

// M3 Expressive 5-Tier Surface Container Ladder (Dark: 嚴格單調遞增 T=4 → 6 → 10 → 12 → 17 → 22 → 24)
val DarkSurfaceDim = Color(0xFF121316)
val DarkSurfaceBright = Color(0xFF38393C)
val DarkSurfaceContainerLowest = Color(0xFF0D0E11)
val DarkSurfaceContainerLow = Color(0xFF1A1C1E)
val DarkSurfaceContainer = Color(0xFF1E2022)
val DarkSurfaceContainerHigh = Color(0xFF292A2D)
val DarkSurfaceContainerHighest = Color(0xFF333538)

val DarkOutline = Color(0xFF8D9199)
val DarkOutlineVariant = Color(0xFF43474E)
val DarkInverseSurface = Color(0xFFE3E2E6)
val DarkInverseOnSurface = Color(0xFF2F3033)
val DarkInversePrimary = Color(0xFF1953D6)
val DarkScrim = Color(0xFF000000)

// ==================== 弱化語意狀態色（金白水清：冰藍替代鮮綠、微冷淡金土、克制低彩度紅） ====================
// Success / PaidOff：高明度冰藍／銀白水色（H=218°, C=34）取代鮮綠色
val StatusPaidOffLight = Color(0xFF076274)
val StatusPaidOffContainerLight = Color(0xFFC0F0FF)
val StatusOnPaidOffContainerLight = Color(0xFF002831)

val StatusPaidOffDark = Color(0xFF96DCF1)
val StatusPaidOffContainerDark = Color(0xFF004451)
val StatusOnPaidOffContainerDark = Color(0xFFC8F2FF)

// AlmostDone：微冷淡金／微冷土（H=82°, C=24）
val StatusAlmostDoneLight = Color(0xFF6D562A)
val StatusAlmostDoneContainerLight = Color(0xFFFFE5BB)
val StatusOnAlmostDoneContainerLight = Color(0xFF312100)

val StatusAlmostDoneDark = Color(0xFFE8C891)
val StatusAlmostDoneContainerDark = Color(0xFF543F15)
val StatusOnAlmostDoneContainerDark = Color(0xFFFFE5BB)

// Error / Danger：壓低彩度之克制警告紅（H=22°, C=44，縮小出現面積）
val StatusDangerLight = Color(0xFF984441)
val StatusOnDangerLight = Color(0xFFFFFFFF)
val StatusDangerContainerLight = Color(0xFFFFE1DF)
val StatusOnDangerContainerLight = Color(0xFF621C1B)

val StatusDangerDark = Color(0xFFFFB3AE)
val StatusOnDangerDark = Color(0xFF5D1717)
val StatusDangerContainerDark = Color(0xFF742927)
val StatusOnDangerContainerDark = Color(0xFFFFE1DF)

// ==================== Celebration & Mascot Illustration Tokens ====================
val FireworkGold = Color(0xFFFFD54F)
val CelebrationSparkleCream = Color(0xFFFFF8E1)

// ==================== 圖表補充色票（100% 金、水、微冷土安全區，零鮮綠、零紫紅，對比 >= 5.3:1） ====================
// 前兩色由 Theme.expressiveChartPalette() 動態注入 primary / tertiary，此處提供後續 6 色高對比補充色票
val ChartSupplementalLight = listOf(
    Color(0xFF36678D), // Deep Sapphire Slate (水)
    Color(0xFF236C78), // Glacier Cerulean (冰水)
    Color(0xFF626875), // Cool Sterling Silver (金銀)
    Color(0xFF786033), // Muted Cool Champagne-Earth (微冷土金)
    Color(0xFF345464), // Midnight Steel Blue (玄水)
    Color(0xFF7A644E)  // Cool Pewter Sand (微冷銀土)
)

val ChartSupplementalDark = listOf(
    Color(0xFF9AC6ED), // Luminous Sapphire Slate
    Color(0xFF88D2E1), // Luminous Glacier Cerulean
    Color(0xFFB5BCCA), // Luminous Sterling Silver
    Color(0xFFDEBC82), // Luminous Champagne-Earth
    Color(0xFF88B1C7), // Luminous Steel Blue
    Color(0xFFCFB193)  // Luminous Pewter Sand
)
