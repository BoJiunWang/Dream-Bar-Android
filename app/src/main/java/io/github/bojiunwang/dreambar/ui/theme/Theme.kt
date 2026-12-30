package io.github.bojiunwang.dreambar.ui.theme

import android.animation.ValueAnimator
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.CjkFontOption
import io.github.bojiunwang.dreambar.domain.model.LatinFontOption
import io.github.bojiunwang.dreambar.domain.model.ThemeMode

/**
 * 檔案層級：UI / 官方 Material Design 3 Expressive 主題、動態配色與語意狀態色系統（Theme.kt）
 * 套用模式：Theme Provider Pattern + CompositionLocal Semantic Tokens
 * 原生 API：MaterialExpressiveTheme、MotionScheme.expressive()、
 *           dynamicLightColorScheme()、dynamicDarkColorScheme()
 */
@Immutable
data class SemanticStatusColors(
    val paidOff: Color,
    val paidOffContainer: Color,
    val onPaidOffContainer: Color,
    val almostDone: Color,
    val almostDoneContainer: Color,
    val onAlmostDoneContainer: Color
)

private val LightSemanticStatusColors = SemanticStatusColors(
    paidOff = StatusPaidOffLight,
    paidOffContainer = StatusPaidOffContainerLight,
    onPaidOffContainer = StatusOnPaidOffContainerLight,
    almostDone = StatusAlmostDoneLight,
    almostDoneContainer = StatusAlmostDoneContainerLight,
    onAlmostDoneContainer = StatusOnAlmostDoneContainerLight
)

private val DarkSemanticStatusColors = SemanticStatusColors(
    paidOff = StatusPaidOffDark,
    paidOffContainer = StatusPaidOffContainerDark,
    onPaidOffContainer = StatusOnPaidOffContainerDark,
    almostDone = StatusAlmostDoneDark,
    almostDoneContainer = StatusAlmostDoneContainerDark,
    onAlmostDoneContainer = StatusOnAlmostDoneContainerDark
)

val LocalSemanticStatusColors = staticCompositionLocalOf { LightSemanticStatusColors }
val LocalIsDarkTheme = staticCompositionLocalOf { false }

/**
 * 全域減少動態（Reduced Motion）狀態：偵測系統無障礙／開發者選項是否關閉動畫縮放。
 * 所有 Canvas 無限迴圈、波浪振幅與慶祝編排皆應讀取此權杖，在停用動畫時直接呈現最終靜態狀態。
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

val MaterialTheme.semanticColors: SemanticStatusColors
    @Composable
    @ReadOnlyComposable
    get() = LocalSemanticStatusColors.current

val MaterialTheme.reducedMotion: Boolean
    @Composable
    @ReadOnlyComposable
    get() = LocalReducedMotion.current

/**
 * 觀察系統 `ValueAnimator.areAnimatorsEnabled()`，於畫面回到前景（`ON_RESUME`）時即時同步。
 * 預覽模式（`LocalInspectionMode`）一律回傳 `false`，避免靜態渲染誤關預期動效樣式。
 */
@Composable
fun rememberSystemReducedMotion(): Boolean {
    if (LocalInspectionMode.current) return false
    val lifecycleOwner = LocalLifecycleOwner.current
    var reduced by remember {
        mutableStateOf(!ValueAnimator.areAnimatorsEnabled())
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                reduced = !ValueAnimator.areAnimatorsEnabled()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return reduced
}

/**
 * 動態與深淺色自適應之圖表色票：
 * 前兩色取用目前主題（含系統動態配色）的 primary 與 tertiary，確保深色模式高對比與動態配色和諧連動，
 * 其餘 6 色依深淺色模式自動切換高辨識度補充色票。
 */
@Composable
@ReadOnlyComposable
fun expressiveChartPalette(): List<Color> {
    val supplemental = if (LocalIsDarkTheme.current) ChartSupplementalDark else ChartSupplementalLight
    return listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary
    ) + supplemental
}

internal val LightColors = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    inversePrimary = LightInversePrimary,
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
    surfaceTint = LightPrimary,
    inverseSurface = LightInverseSurface,
    inverseOnSurface = LightInverseOnSurface,
    error = StatusDangerLight,
    onError = StatusOnDangerLight,
    errorContainer = StatusDangerContainerLight,
    onErrorContainer = StatusOnDangerContainerLight,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    scrim = LightScrim,
    surfaceBright = LightSurfaceBright,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceDim = LightSurfaceDim,
    primaryFixed = PrimaryFixed,
    primaryFixedDim = PrimaryFixedDim,
    onPrimaryFixed = OnPrimaryFixed,
    onPrimaryFixedVariant = OnPrimaryFixedVariant,
    secondaryFixed = SecondaryFixed,
    secondaryFixedDim = SecondaryFixedDim,
    onSecondaryFixed = OnSecondaryFixed,
    onSecondaryFixedVariant = OnSecondaryFixedVariant,
    tertiaryFixed = TertiaryFixed,
    tertiaryFixedDim = TertiaryFixedDim,
    onTertiaryFixed = OnTertiaryFixed,
    onTertiaryFixedVariant = OnTertiaryFixedVariant
)

internal val DarkColors = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    inversePrimary = DarkInversePrimary,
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
    surfaceTint = DarkPrimary,
    inverseSurface = DarkInverseSurface,
    inverseOnSurface = DarkInverseOnSurface,
    error = StatusDangerDark,
    onError = StatusOnDangerDark,
    errorContainer = StatusDangerContainerDark,
    onErrorContainer = StatusOnDangerContainerDark,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    scrim = DarkScrim,
    surfaceBright = DarkSurfaceBright,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceDim = DarkSurfaceDim,
    primaryFixed = PrimaryFixed,
    primaryFixedDim = PrimaryFixedDim,
    onPrimaryFixed = OnPrimaryFixed,
    onPrimaryFixedVariant = OnPrimaryFixedVariant,
    secondaryFixed = SecondaryFixed,
    secondaryFixedDim = SecondaryFixedDim,
    onSecondaryFixed = OnSecondaryFixed,
    onSecondaryFixedVariant = OnSecondaryFixedVariant,
    tertiaryFixed = TertiaryFixed,
    tertiaryFixedDim = TertiaryFixedDim,
    onTertiaryFixed = OnTertiaryFixed,
    onTertiaryFixedVariant = OnTertiaryFixedVariant
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun InstallmentLedgerTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    latinFont: LatinFontOption = LatinFontOption.INTER,
    cjkFont: CjkFontOption = CjkFontOption.NOTO_SANS_TC,
    language: AppLanguage = AppLanguage.ZH_TW,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && isDark -> dynamicDarkColorScheme(context)
        dynamicColor -> dynamicLightColorScheme(context)
        isDark -> DarkColors
        else -> LightColors
    }

    val semanticColors = if (isDark) DarkSemanticStatusColors else LightSemanticStatusColors
    val reducedMotion = rememberSystemReducedMotion()
    val activeFontFamily = resolveCompositeFontFamily(latinFont = latinFont, cjkFont = cjkFont)
    val activeTypography = resolveExpressiveTypography(
        latinFont = latinFont,
        cjkFont = cjkFont,
        isCjkLocale = language != AppLanguage.EN
    )

    CompositionLocalProvider(
        LocalSemanticStatusColors provides semanticColors,
        LocalIsDarkTheme provides isDark,
        LocalReducedMotion provides reducedMotion,
        LocalAppFontFamily provides activeFontFamily
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            typography = activeTypography,
            content = content
        )
    }
}
