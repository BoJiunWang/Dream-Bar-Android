package com.example.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 檔案層級：UI / 主題色彩系統（Seed: #85CED1 柔和青藍）
 * 套用模式：Design Token System
 *
 * 為什麼這樣設計（Why）：
 * 以規格指定的 #85CED1（Mist Cyan 柔和青藍）為 Material 3 色系種子，
 * 建構高對比淺色與深色語意色盤、狀態指示色（翡翠綠／暖琥珀／珊瑚紅）與互動圖表色票，
 * 禁止在各 Composable 硬編碼色碼。
 */
val SeedMistCyan = Color(0xFF85CED1)

// Light Theme Tokens
val LightPrimary = Color(0xFF0E686D)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFC5F0F2)
val LightOnPrimaryContainer = Color(0xFF002022)

val LightSecondary = Color(0xFF3E6366)
val LightOnSecondary = Color(0xFFFFFFFF)
val LightSecondaryContainer = Color(0xFFDAEAEB)
val LightOnSecondaryContainer = Color(0xFF0C2629)

val LightTertiary = Color(0xFF4B5D7E)
val LightOnTertiary = Color(0xFFFFFFFF)
val LightTertiaryContainer = Color(0xFFD8E4FF)
val LightOnTertiaryContainer = Color(0xFF0E1D38)

val LightBackground = Color(0xFFF4F9F9)
val LightOnBackground = Color(0xFF0E2224)
val LightSurface = Color(0xFFFFFFFF)
val LightOnSurface = Color(0xFF0E2224)
val LightSurfaceVariant = Color(0xFFE5F0F1)
val LightOnSurfaceVariant = Color(0xFF3F5659)
val LightOutline = Color(0xFF70878A)
val LightOutlineVariant = Color(0xFFC4D7D9)

// Dark Theme Tokens
val DarkPrimary = Color(0xFF85CED1)
val DarkOnPrimary = Color(0xFF00373A)
val DarkPrimaryContainer = Color(0xFF0A4F54)
val DarkOnPrimaryContainer = Color(0xFFC5F0F2)

val DarkSecondary = Color(0xFFB0CCCE)
val DarkOnSecondary = Color(0xFF1B3537)
val DarkSecondaryContainer = Color(0xFF28474A)
val DarkOnSecondaryContainer = Color(0xFFCCE8EA)

val DarkTertiary = Color(0xFFB3C7EC)
val DarkOnTertiary = Color(0xFF1D2F4D)
val DarkTertiaryContainer = Color(0xFF344665)
val DarkOnTertiaryContainer = Color(0xFFD8E4FF)

val DarkBackground = Color(0xFF0B1416)
val DarkOnBackground = Color(0xFFE2EFF0)
val DarkSurface = Color(0xFF111D20)
val DarkOnSurface = Color(0xFFE2EFF0)
val DarkSurfaceVariant = Color(0xFF1B2B2E)
val DarkOnSurfaceVariant = Color(0xFF9EB5B8)
val DarkOutline = Color(0xFF6B8487)
val DarkOutlineVariant = Color(0xFF2B3F42)

// Semantic Financial Status Colors
val StatusPaidOffLight = Color(0xFF1B8A5A)
val StatusPaidOffDark = Color(0xFF56D39A)
val StatusAlmostDoneLight = Color(0xFFC67A1A)
val StatusAlmostDoneDark = Color(0xFFF3B45A)
val StatusDangerLight = Color(0xFFBA1A1A)
val StatusDangerDark = Color(0xFFFFB4AB)

// Harmonious Interactive Chart Palette (Donut + Milestones)
val ChartPalette = listOf(
    Color(0xFF0E686D), // Deep Teal
    Color(0xFF58B6BA), // Mist Cyan Accent
    Color(0xFF3B82A6), // Ocean Slate
    Color(0xFFE09F3E), // Warm Amber
    Color(0xFF5FA876), // Sage Mint
    Color(0xFF7D6B9E), // Muted Indigo
    Color(0xFFD96B52), // Terracotta Coral
    Color(0xFF6A8D92)  // Cool Pewter
)
