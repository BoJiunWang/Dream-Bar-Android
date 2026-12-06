package io.github.bojiunwang.dreamprogress.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreamprogress.domain.model.ThemeMode

/**
 * 檔案層級：UI / Material Design 3 Expressive 主題與彈簧動態系統（Theme.kt）
 * 套用模式：Theme Provider Pattern + MotionScheme Token Provider（CompositionLocal）
 *
 * 為什麼這樣設計（Why）：
 * 1. 完整接入 M3 Expressive 五階 Surface Container 色階（surfaceContainerLowest ~ Highest），
 *    讓每一層卡片、工具列、彈窗與背景自然拉出 tonal 深度。
 * 2. 提供符合 M3 Expressive 規範的物理彈簧動態方案（ExpressiveMotionScheme：區分 Spatial 空間彈簧
 *    與 Effects 無過衝視覺彈簧），在穩定版 Compose BOM 下穩定提供 `MaterialTheme.motionScheme`。
 */
@Immutable
data class ExpressiveMotionScheme(
    val fastSpatialDamping: Float = 0.62f,
    val fastSpatialStiffness: Float = 800f,
    val defaultSpatialDamping: Float = 0.72f,
    val defaultSpatialStiffness: Float = 380f,
    val slowSpatialDamping: Float = 0.80f,
    val slowSpatialStiffness: Float = 200f,
    val fastEffectsStiffness: Float = 3800f,
    val defaultEffectsStiffness: Float = 1600f,
    val slowEffectsStiffness: Float = 800f
) {
    fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> =
        spring(dampingRatio = fastSpatialDamping, stiffness = fastSpatialStiffness)

    fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> =
        spring(dampingRatio = defaultSpatialDamping, stiffness = defaultSpatialStiffness)

    fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> =
        spring(dampingRatio = slowSpatialDamping, stiffness = slowSpatialStiffness)

    fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 1.0f, stiffness = fastEffectsStiffness)

    fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 1.0f, stiffness = defaultEffectsStiffness)
}

val LocalExpressiveMotionScheme = staticCompositionLocalOf { ExpressiveMotionScheme() }

val MaterialTheme.motionScheme: ExpressiveMotionScheme
    @Composable
    @ReadOnlyComposable
    get() = LocalExpressiveMotionScheme.current

private val LightColors = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceDim = LightSurfaceDim,
    surfaceBright = LightSurfaceBright,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = StatusDangerLight,
    errorContainer = StatusDangerContainerLight
)

private val DarkColors = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceDim = DarkSurfaceDim,
    surfaceBright = DarkSurfaceBright,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = StatusDangerDark,
    errorContainer = StatusDangerContainerDark
)

val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun InstallmentLedgerTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    CompositionLocalProvider(
        LocalExpressiveMotionScheme provides ExpressiveMotionScheme()
    ) {
        MaterialTheme(
            colorScheme = if (isDark) DarkColors else LightColors,
            typography = Typography,
            shapes = ExpressiveShapes,
            content = content
        )
    }
}
