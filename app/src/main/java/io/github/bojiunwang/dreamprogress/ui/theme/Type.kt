package io.github.bojiunwang.dreamprogress.ui.theme

import android.content.Context
import android.graphics.Typeface
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.EmojiSupportMatch
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.bojiunwang.dreamprogress.R
import io.github.bojiunwang.dreamprogress.domain.model.CjkFontOption
import io.github.bojiunwang.dreamprogress.domain.model.LatinFontOption
import java.util.concurrent.ConcurrentHashMap

/**
 * 檔案層級：UI / 完整 Material Design 3 Expressive 可自訂雙語複合字體系統
 * 套用模式：M3 Expressive Typography Token System + Android CustomFallbackBuilder 三層字體回退鏈
 * 原生 API：androidx.compose.material3.Typography（含 15 階標準與 15 階 Emphasized 字型槽位）、
 *           android.graphics.Typeface.CustomFallbackBuilder
 *
 * 為什麼這樣設計（Why）：
 * 全數將 Inter、Varela Round、Noto Sans TC、Huninn（粉圓體）與 Noto Color Emoji（COLRv1
 * 彩色表情符號）本地打包進 APK；透過三層 CustomFallbackBuilder 依序解析：
 * 「英數主字體 → 繁體中文回退字體 → 本地 Noto Color Emoji 表情符號回退 → 系統安全回退」，
 * 讓使用者可於設定頁即時切換字體組合，且全 App 與表情符號不受各廠牌系統字體差異影響。
 */
private object BundledCompositeTypefaceLoader : AndroidFont.TypefaceLoader {
    private val baseCache = ConcurrentHashMap<Pair<Int, Int>, Typeface>()

    private fun buildFontFamily(
        res: android.content.res.Resources,
        resId: Int,
        isVariableWeight: Boolean
    ): android.graphics.fonts.FontFamily {
        if (!isVariableWeight) {
            val font = android.graphics.fonts.Font.Builder(res, resId).build()
            return android.graphics.fonts.FontFamily.Builder(font).build()
        }
        val weights = intArrayOf(400, 500, 600, 700, 800)
        val first = android.graphics.fonts.Font.Builder(res, resId)
            .setWeight(weights[0])
            .setFontVariationSettings("'wght' ${weights[0]}")
            .build()
        val builder = android.graphics.fonts.FontFamily.Builder(first)
        for (i in 1 until weights.size) {
            val w = weights[i]
            builder.addFont(
                android.graphics.fonts.Font.Builder(res, resId)
                    .setWeight(w)
                    .setFontVariationSettings("'wght' $w")
                    .build()
            )
        }
        return builder.build()
    }

    private fun getOrCreateBaseTypeface(
        context: Context,
        latinResId: Int,
        cjkResId: Int
    ): Typeface? {
        val key = latinResId to cjkResId
        baseCache[key]?.let { return it }
        return synchronized(this) {
            baseCache[key]?.let { return it }
            runCatching {
                val res = context.resources
                val latinFamily = buildFontFamily(
                    res = res,
                    resId = latinResId,
                    isVariableWeight = false
                )
                val cjkFamily = buildFontFamily(
                    res = res,
                    resId = cjkResId,
                    isVariableWeight = (cjkResId == R.font.noto_sans_tc)
                )

                val builder = Typeface.CustomFallbackBuilder(latinFamily)
                    .addCustomFallback(cjkFamily)

                // 預設強制銜接本地打包之 Noto Color Emoji（COLRv1 彩色表情符號）
                runCatching {
                    val emojiFont = android.graphics.fonts.Font.Builder(res, R.font.noto_color_emoji).build()
                    val emojiFamily = android.graphics.fonts.FontFamily.Builder(emojiFont).build()
                    builder.addCustomFallback(emojiFamily)
                }

                builder.setSystemFallback("sans-serif").build()
            }.getOrNull()?.also { baseCache[key] = it }
        }
    }

    override fun loadBlocking(context: Context, font: AndroidFont): Typeface? {
        val composite = font as? BundledCompositeFont ?: return null
        val base = getOrCreateBaseTypeface(context, composite.latinResId, composite.cjkResId)
            ?: return null
        return Typeface.create(base, font.weight.weight, font.style == FontStyle.Italic)
    }

    override suspend fun awaitLoad(context: Context, font: AndroidFont): Typeface? =
        loadBlocking(context, font)
}

private class BundledCompositeFont(
    val latinResId: Int,
    val cjkResId: Int,
    override val weight: FontWeight,
    override val style: FontStyle = FontStyle.Normal
) : AndroidFont(FontLoadingStrategy.Blocking, BundledCompositeTypefaceLoader) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BundledCompositeFont) return false
        return latinResId == other.latinResId &&
            cjkResId == other.cjkResId &&
            weight == other.weight &&
            style == other.style
    }

    override fun hashCode(): Int {
        var result = latinResId
        result = 31 * result + cjkResId
        result = 31 * result + weight.hashCode()
        result = 31 * result + style.hashCode()
        return result
    }
}

val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold),
    Font(R.font.inter, FontWeight.ExtraBold)
)

val VarelaRoundFontFamily = FontFamily(
    Font(R.font.varela_round, FontWeight.Normal),
    Font(R.font.varela_round, FontWeight.Medium),
    Font(R.font.varela_round, FontWeight.SemiBold),
    Font(R.font.varela_round, FontWeight.Bold),
    Font(R.font.varela_round, FontWeight.ExtraBold)
)

val NotoSansTcFontFamily = FontFamily(
    Font(R.font.noto_sans_tc, FontWeight.Normal),
    Font(R.font.noto_sans_tc, FontWeight.Medium),
    Font(R.font.noto_sans_tc, FontWeight.SemiBold),
    Font(R.font.noto_sans_tc, FontWeight.Bold),
    Font(R.font.noto_sans_tc, FontWeight.ExtraBold)
)

val HuninnFontFamily = FontFamily(
    Font(R.font.huninn, FontWeight.Normal),
    Font(R.font.huninn, FontWeight.Medium),
    Font(R.font.huninn, FontWeight.SemiBold),
    Font(R.font.huninn, FontWeight.Bold),
    Font(R.font.huninn, FontWeight.ExtraBold)
)

private fun buildCompositeFontFamily(
    latinResId: Int,
    cjkResId: Int
): FontFamily = FontFamily(
    BundledCompositeFont(latinResId, cjkResId, FontWeight.Normal),
    BundledCompositeFont(latinResId, cjkResId, FontWeight.Medium),
    BundledCompositeFont(latinResId, cjkResId, FontWeight.SemiBold),
    BundledCompositeFont(latinResId, cjkResId, FontWeight.Bold),
    BundledCompositeFont(latinResId, cjkResId, FontWeight.ExtraBold)
)

val InterNotoFontFamily = buildCompositeFontFamily(R.font.inter, R.font.noto_sans_tc)
val InterHuninnFontFamily = buildCompositeFontFamily(R.font.inter, R.font.huninn)
val VarelaNotoFontFamily = buildCompositeFontFamily(R.font.varela_round, R.font.noto_sans_tc)
val VarelaHuninnFontFamily = buildCompositeFontFamily(R.font.varela_round, R.font.huninn)

fun resolveCompositeFontFamily(
    latinFont: LatinFontOption,
    cjkFont: CjkFontOption
): FontFamily = when (latinFont) {
    LatinFontOption.INTER -> when (cjkFont) {
        CjkFontOption.NOTO_SANS_TC -> InterNotoFontFamily
        CjkFontOption.HUNINN -> InterHuninnFontFamily
    }
    LatinFontOption.VARELA_ROUND -> when (cjkFont) {
        CjkFontOption.NOTO_SANS_TC -> VarelaNotoFontFamily
        CjkFontOption.HUNINN -> VarelaHuninnFontFamily
    }
}

val LocalAppFontFamily = staticCompositionLocalOf { InterNotoFontFamily }

private val BundledEmojiPlatformStyle = PlatformTextStyle(
    emojiSupportMatch = EmojiSupportMatch.None
)

/**
 * 金額與期數專用等寬數字樣式（跟隨使用者自訂之英數／中文＋Noto 彩色表情符號字體鏈，啟用 tnum 對齊）。
 */
@Composable
@ReadOnlyComposable
fun monoNumericStyle(
    fontSizeSp: Float = 16f,
    fontWeight: FontWeight = FontWeight.Bold
): TextStyle = TextStyle(
    fontFamily = LocalAppFontFamily.current,
    fontWeight = fontWeight,
    fontSize = fontSizeSp.sp,
    letterSpacing = if (fontSizeSp >= 20f) (-0.5).sp else 0.sp,
    fontFeatureSettings = "tnum",
    platformStyle = BundledEmojiPlatformStyle
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun buildExpressiveTypography(fontFamily: FontFamily): Typography {
    val displayLargeBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 57.sp,
        lineHeight = 64.sp,
        letterSpacing = (-0.5).sp,
        platformStyle = BundledEmojiPlatformStyle
    )
    val displayMediumBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 45.sp,
        lineHeight = 52.sp,
        letterSpacing = (-0.4).sp,
        platformStyle = BundledEmojiPlatformStyle
    )
    val displaySmallBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.8).sp,
        platformStyle = BundledEmojiPlatformStyle
    )
    val headlineLargeBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.4).sp,
        platformStyle = BundledEmojiPlatformStyle
    )
    val headlineMediumBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp,
        platformStyle = BundledEmojiPlatformStyle
    )
    val headlineSmallBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.25).sp,
        platformStyle = BundledEmojiPlatformStyle
    )
    val titleLargeBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
        platformStyle = BundledEmojiPlatformStyle
    )
    val titleMediumBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        platformStyle = BundledEmojiPlatformStyle
    )
    val titleSmallBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        platformStyle = BundledEmojiPlatformStyle
    )
    val bodyLargeBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        platformStyle = BundledEmojiPlatformStyle
    )
    val bodyMediumBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        platformStyle = BundledEmojiPlatformStyle
    )
    val bodySmallBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        platformStyle = BundledEmojiPlatformStyle
    )
    val labelLargeBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        platformStyle = BundledEmojiPlatformStyle
    )
    val labelMediumBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        platformStyle = BundledEmojiPlatformStyle
    )
    val labelSmallBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontFeatureSettings = "tnum",
        platformStyle = BundledEmojiPlatformStyle
    )

    return Typography(
        displayLarge = displayLargeBase,
        displayMedium = displayMediumBase,
        displaySmall = displaySmallBase,
        headlineLarge = headlineLargeBase,
        headlineMedium = headlineMediumBase,
        headlineSmall = headlineSmallBase,
        titleLarge = titleLargeBase,
        titleMedium = titleMediumBase,
        titleSmall = titleSmallBase,
        bodyLarge = bodyLargeBase,
        bodyMedium = bodyMediumBase,
        bodySmall = bodySmallBase,
        labelLarge = labelLargeBase,
        labelMedium = labelMediumBase,
        labelSmall = labelSmallBase,
        displayLargeEmphasized = displayLargeBase.copy(fontWeight = FontWeight.ExtraBold),
        displayMediumEmphasized = displayMediumBase.copy(fontWeight = FontWeight.ExtraBold),
        displaySmallEmphasized = displaySmallBase.copy(fontWeight = FontWeight.ExtraBold),
        headlineLargeEmphasized = headlineLargeBase.copy(fontWeight = FontWeight.ExtraBold),
        headlineMediumEmphasized = headlineMediumBase.copy(fontWeight = FontWeight.ExtraBold),
        headlineSmallEmphasized = headlineSmallBase.copy(fontWeight = FontWeight.ExtraBold),
        titleLargeEmphasized = titleLargeBase.copy(fontWeight = FontWeight.ExtraBold),
        titleMediumEmphasized = titleMediumBase.copy(fontWeight = FontWeight.ExtraBold),
        titleSmallEmphasized = titleSmallBase.copy(fontWeight = FontWeight.Bold),
        bodyLargeEmphasized = bodyLargeBase.copy(fontWeight = FontWeight.Medium),
        bodyMediumEmphasized = bodyMediumBase.copy(fontWeight = FontWeight.Medium),
        bodySmallEmphasized = bodySmallBase.copy(fontWeight = FontWeight.Medium),
        labelLargeEmphasized = labelLargeBase.copy(fontWeight = FontWeight.ExtraBold),
        labelMediumEmphasized = labelMediumBase.copy(fontWeight = FontWeight.Bold),
        labelSmallEmphasized = labelSmallBase.copy(fontWeight = FontWeight.Bold)
    )
}

private val TypographyCache: Map<FontFamily, Typography> = mapOf(
    InterNotoFontFamily to buildExpressiveTypography(InterNotoFontFamily),
    InterHuninnFontFamily to buildExpressiveTypography(InterHuninnFontFamily),
    VarelaNotoFontFamily to buildExpressiveTypography(VarelaNotoFontFamily),
    VarelaHuninnFontFamily to buildExpressiveTypography(VarelaHuninnFontFamily)
)

val Typography: Typography = TypographyCache.getValue(InterNotoFontFamily)

fun resolveExpressiveTypography(
    latinFont: LatinFontOption,
    cjkFont: CjkFontOption
): Typography {
    val family = resolveCompositeFontFamily(latinFont, cjkFont)
    return TypographyCache[family] ?: buildExpressiveTypography(family)
}
