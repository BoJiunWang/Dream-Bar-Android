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
 *    讓每一層卡片、工具列、彈窗與背景自然拉出 tonal 深度而不必依賴老舊陰影。
 * 2. 內建官方 M3 Expressive 物理彈簧動態方案（ExpressiveMotionScheme：區分 Spatial 空間彈簧
 *    與 Effects 無過衝視覺彈簧），讓所有按鈕變形、切換群組、卡片進場與圖表呈現流暢彈性手感。
 * 3. 提供更高張力的圓角形狀規範（ExpressiveShapes）與三段式淺色／深色／跟隨系統切換。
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
    /** 快速空間彈簧：用於按鈕按壓圓角變形（Shape Morphing）、切換群組與圖示微彈。 */
    fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> =
        spring(dampingRatio = fastSpatialDamping, stiffness = fastSpatialStiffness)

    /** 標準空間彈簧：用於卡片展開、選單切換、箭頭旋轉與進度條推進。 */
    fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> =
        spring(dampingRatio = defaultSpatialDamping, stiffness = defaultSpatialStiffness)

    /** 慢速空間彈簧：用於大面積主視覺過場與頁籤切換。 */
    fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> =
        spring(dampingRatio = slowSpatialDamping, stiffness = slowSpatialStiffness)

    /** 快速視覺效果彈簧（無過衝）：用於色彩與透明度瞬間過渡。 */
    fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 1.0f, stiffness = fastEffectsStiffness)

    /** 標準視覺效果彈簧（無過衝）：用於背景色塊與文字淡入淡出。 */
    fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 1.0f, stiffness = defaultEffectsStiffness)
}

val LocalExpressiveMotionScheme = staticCompositionLocalOf { ExpressiveMotionScheme() }

/**
 * 仿效官方 MaterialExpressiveTheme 擴充存取點，讓任一 Composable 可直接使用
 * `MaterialTheme.motionScheme.fastSpatialSpec()`。
 */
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
