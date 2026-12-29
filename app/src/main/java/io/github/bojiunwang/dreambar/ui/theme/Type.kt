package io.github.bojiunwang.dreambar.ui.theme

import android.content.Context
import android.graphics.Typeface
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.EmojiSupportMatch
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bojiunwang.dreambar.BuildConfig
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.CjkFontOption
import io.github.bojiunwang.dreambar.domain.model.LatinFontOption
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 檔案層級：UI / 完整 Material Design 3 Expressive 可自訂雙語複合字體系統
 * 套用模式：M3 Expressive Typography Token System + Android CustomFallbackBuilder 三層字體回退鏈
 *           + Adapter/Cache Pattern（BundledFontFileCache）
 * 原生 API：androidx.compose.material3.Typography（含 15 階標準與 15 階 Emphasized 字型槽位）、
 *           android.graphics.fonts.Font.Builder(File)、
 *           android.graphics.fonts.FontFamily.Builder.buildVariableFamily()（API 35+）、
 *           android.graphics.Typeface.CustomFallbackBuilder
 *
 * 為什麼這樣設計（Why）：
 * 全數將 Inter、Varela Round、Quicksand、Noto Sans TC、Huninn（粉圓體）、Iansui（芫荽體）與
 * Noto Color Emoji（COLRv1 彩色表情符號）本地打包進 APK；透過三層 CustomFallbackBuilder 依序解析：
 * 「英數主字體 → 繁體中文回退字體 → 本地 Noto Color Emoji 表情符號回退 → 系統安全回退」，
 * 讓使用者可於設定頁即時切換字體組合，且全 App 與表情符號不受各廠牌系統字體差異影響。
 *
 * 防 OOM 設計（修復 Crashlytics Issue 747269676765722d747970652d6f6f6d）：
 * APK 內 `res/font` 下的 TTF 檔採 Deflate 壓縮儲存，直接呼叫 `Font.Builder(Resources, resId)` 時，
 * AOSP 無法對壓縮項目執行 `mmap`，會退回 `ByteBuffer.allocateDirect()`；在 ART 上這會在 Java Heap
 * 配置不可移動 `byte[]` 並被 native `minikin::Font` 長期釘住。本檔透過三層防護將字體 Java Heap
 * 壓低至近乎 0：
 * 1. `BundledFontFileCache`：首次需要時以 64 KB 串流緩衝把壓縮 `.ttf` 原子寫入 `cacheDir/fonts_mmap`，
 *    改由 `Font.Builder(File)` 走 OS `FileChannel.map(READ_ONLY)`，不佔用 Java Heap 且不膨脹 APK。
 * 2. `fontFamilyCache`：每個字體資源檔全行程只建立一次 `android.graphics.fonts.FontFamily`，
 *    跨所有 9 組英數×中文複合字體共享同一個 native `FontFamily`（含單一份 Noto Color Emoji）。
 * 3. 可變字型優先使用 API 35 `buildVariableFamily()`（單一 `Font` 實例即可動態插值並自動夾限字重）；
 *    若環境回傳 `null`（如 LayoutLib 預覽／Robolectric），則退回 `Font.Builder(baseFont)` 走 `nClone`
 *    共用同一底層 buffer，不再重複讀取字型檔。
 *
 * 字重限制（M3 Expressive 的 Emphasized 需要真實字重差才看得出來）：
 * - 可變字型（wght 軸）：Inter（inter_variable.ttf，100–900）、Quicksand（quicksand.ttf，300–700）、
 *   Noto Sans TC（noto_sans_tc.ttf，100–900）。
 * - 單一字重字型：Varela Round、粉圓體（Huninn）、芫荽體（Iansui）以靜態 Regular（400）
 *   打包進資源。選含單一字重字型的組合時，Emphasized 的 Medium 一律提升為 SemiBold（600），
 *   讓系統對靜態字型合成粗體（是否合成依 minikin 規則推論，未實機驗證），強調層級才不會完全消失。
 */
internal object BundledFontFileCache {
    private const val CACHE_DIR_NAME = "fonts_mmap"
    private const val STREAM_BUFFER_SIZE = 64 * 1024
    private val cleanupDone = AtomicBoolean(false)

    private fun resolveVersionDirName(context: Context): String {
        val lastUpdateTime = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        }.getOrDefault(0L)
        return "v${BuildConfig.VERSION_CODE}_$lastUpdateTime"
    }

    private fun cleanupOldVersionsOnce(rootDir: File, currentVersionDirName: String) {
        if (!cleanupDone.compareAndSet(false, true)) return
        rootDir.listFiles()?.forEach { child ->
            if (child.name != currentVersionDirName) {
                child.deleteRecursively()
            }
        }
    }

    /**
     * 若字體資源在 APK 內為壓縮狀態，串流落盤至 `cacheDir/fonts_mmap/<version>/<name>.ttf` 供 `mmap` 使用；
     * 若資源本身未壓縮（`openRawResourceFd` 可開）或快取寫入失敗，回傳 `null` 交由呼叫端走資源載入。
     *
     * 選擇 `cacheDir` 而非 `filesDir`，是因為 AndroidManifest 開啟了 `allowBackup="true"`，
     * 落於快取目錄可避免大型字型檔被納入雲端備份，也允許系統在低空間時安全管理。
     */
    fun getOrExtractFontFile(context: Context, resId: Int): File? = runCatching {
        val isUncompressedInApk = runCatching {
            context.resources.openRawResourceFd(resId)?.use { true } ?: false
        }.getOrDefault(false)
        if (isUncompressedInApk) return null

        val rootDir = File(context.cacheDir, CACHE_DIR_NAME)
        val versionDirName = resolveVersionDirName(context)
        cleanupOldVersionsOnce(rootDir, versionDirName)

        val versionDir = File(rootDir, versionDirName)
        if (!versionDir.exists() && !versionDir.mkdirs() && !versionDir.exists()) {
            return null
        }

        val entryName = runCatching {
            context.resources.getResourceEntryName(resId)
        }.getOrElse { "font_$resId" }
        val targetFile = File(versionDir, "$entryName.ttf")
        if (targetFile.isFile && targetFile.length() > 0L) {
            return targetFile
        }

        synchronized(this) {
            if (targetFile.isFile && targetFile.length() > 0L) {
                return targetFile
            }
            val tmpFile = File(versionDir, "$entryName.${System.nanoTime()}.tmp")
            var succeeded = false
            try {
                context.resources.openRawResource(resId).use { input ->
                    tmpFile.outputStream().use { output ->
                        val buffer = ByteArray(STREAM_BUFFER_SIZE)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                        }
                    }
                }
                if (tmpFile.length() > 0L && tmpFile.renameTo(targetFile)) {
                    succeeded = true
                    return targetFile
                }
                // 併發情況下目標檔可能已寫入完成
                if (targetFile.isFile && targetFile.length() > 0L) {
                    return targetFile
                }
                return null
            } finally {
                if (!succeeded && tmpFile.exists()) {
                    tmpFile.delete()
                }
            }
        }
    }.getOrNull()

    internal fun resetForTest() {
        cleanupDone.set(false)
    }
}

internal object BundledCompositeTypefaceLoader : AndroidFont.TypefaceLoader {
    private val fontFamilyCache = ConcurrentHashMap<Int, android.graphics.fonts.FontFamily>()
    private val baseCache = ConcurrentHashMap<Pair<Int, Int>, Typeface>()

    private fun buildBaseFont(context: Context, resId: Int): android.graphics.fonts.Font {
        BundledFontFileCache.getOrExtractFontFile(context, resId)?.let { file ->
            val mappedFont = runCatching {
                android.graphics.fonts.Font.Builder(file).build()
            }.getOrNull()
            if (mappedFont != null) return mappedFont
        }
        return android.graphics.fonts.Font.Builder(context.resources, resId).build()
    }

    private fun buildFontFamily(
        context: Context,
        resId: Int,
        isVariableWeight: Boolean,
        maxWeight: Int = 800
    ): android.graphics.fonts.FontFamily {
        val baseFont = buildBaseFont(context, resId)
        if (!isVariableWeight) {
            return android.graphics.fonts.FontFamily.Builder(baseFont).build()
        }
        // API 35+ 原生可變字型家族：單一 Font 即可依請求字重動態插值並自動夾限至字型支援範圍
        val variableFamily = runCatching {
            android.graphics.fonts.FontFamily.Builder(baseFont).buildVariableFamily()
        }.getOrNull()
        if (variableFamily != null) {
            return variableFamily
        }
        // 退回方案（LayoutLib 預覽／Robolectric）：使用 Font.Builder(baseFont) 走 nClone 共用底層 buffer
        val weights = if (maxWeight >= 800) {
            intArrayOf(400, 500, 600, 700, 800)
        } else {
            intArrayOf(400, 500, 600, 700)
        }
        val firstWeight = weights[0].coerceAtMost(maxWeight)
        val first = android.graphics.fonts.Font.Builder(baseFont)
            .setWeight(firstWeight)
            .setFontVariationSettings("'wght' $firstWeight")
            .build()
        val builder = android.graphics.fonts.FontFamily.Builder(first)
        for (i in 1 until weights.size) {
            val w = weights[i].coerceAtMost(maxWeight)
            builder.addFont(
                android.graphics.fonts.Font.Builder(baseFont)
                    .setWeight(w)
                    .setFontVariationSettings("'wght' $w")
                    .build()
            )
        }
        return builder.build()
    }

    private fun getOrCreateFontFamily(
        context: Context,
        resId: Int,
        isVariableWeight: Boolean,
        maxWeight: Int = 800
    ): android.graphics.fonts.FontFamily {
        fontFamilyCache[resId]?.let { return it }
        return synchronized(this) {
            fontFamilyCache[resId]?.let { return it }
            buildFontFamily(
                context = context,
                resId = resId,
                isVariableWeight = isVariableWeight,
                maxWeight = maxWeight
            ).also { fontFamilyCache[resId] = it }
        }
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
                val latinIsVariable = latinResId == R.font.inter_variable || latinResId == R.font.quicksand
                val latinMaxWeight = if (latinResId == R.font.quicksand) 700 else 800
                val latinFamily = getOrCreateFontFamily(
                    context = context,
                    resId = latinResId,
                    isVariableWeight = latinIsVariable,
                    maxWeight = latinMaxWeight
                )
                val cjkFamily = getOrCreateFontFamily(
                    context = context,
                    resId = cjkResId,
                    isVariableWeight = (cjkResId == R.font.noto_sans_tc)
                )

                val builder = Typeface.CustomFallbackBuilder(latinFamily)
                    .addCustomFallback(cjkFamily)

                // 預設強制銜接本地打包之 Noto Color Emoji（全行程共享單一份 FontFamily）
                runCatching {
                    val emojiFamily = getOrCreateFontFamily(
                        context = context,
                        resId = R.font.noto_color_emoji,
                        isVariableWeight = false
                    )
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

    internal fun cachedFontFamilyCountForTest(): Int = fontFamilyCache.size
}

private class BundledCompositeFont(
    val latinResId: Int,
    val cjkResId: Int,
    override val weight: FontWeight,
    override val style: FontStyle = FontStyle.Normal
) : AndroidFont(FontLoadingStrategy.Blocking, BundledCompositeTypefaceLoader, FontVariation.Settings()) {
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
    Font(R.font.inter_variable, FontWeight.Normal),
    Font(R.font.inter_variable, FontWeight.Medium),
    Font(R.font.inter_variable, FontWeight.SemiBold),
    Font(R.font.inter_variable, FontWeight.Bold),
    Font(R.font.inter_variable, FontWeight.ExtraBold)
)

val VarelaRoundFontFamily = FontFamily(
    Font(R.font.varela_round, FontWeight.Normal),
    Font(R.font.varela_round, FontWeight.Medium),
    Font(R.font.varela_round, FontWeight.SemiBold),
    Font(R.font.varela_round, FontWeight.Bold),
    Font(R.font.varela_round, FontWeight.ExtraBold)
)

val QuicksandFontFamily = FontFamily(
    Font(R.font.quicksand, FontWeight.Normal),
    Font(R.font.quicksand, FontWeight.Medium),
    Font(R.font.quicksand, FontWeight.SemiBold),
    Font(R.font.quicksand, FontWeight.Bold),
    Font(R.font.quicksand, FontWeight.ExtraBold)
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

val IansuiFontFamily = FontFamily(
    Font(R.font.iansui, FontWeight.Normal),
    Font(R.font.iansui, FontWeight.Medium),
    Font(R.font.iansui, FontWeight.SemiBold),
    Font(R.font.iansui, FontWeight.Bold),
    Font(R.font.iansui, FontWeight.ExtraBold)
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

val InterNotoFontFamily = buildCompositeFontFamily(R.font.inter_variable, R.font.noto_sans_tc)
val InterHuninnFontFamily = buildCompositeFontFamily(R.font.inter_variable, R.font.huninn)
val InterIansuiFontFamily = buildCompositeFontFamily(R.font.inter_variable, R.font.iansui)
val VarelaNotoFontFamily = buildCompositeFontFamily(R.font.varela_round, R.font.noto_sans_tc)
val VarelaHuninnFontFamily = buildCompositeFontFamily(R.font.varela_round, R.font.huninn)
val VarelaIansuiFontFamily = buildCompositeFontFamily(R.font.varela_round, R.font.iansui)
val QuicksandNotoFontFamily = buildCompositeFontFamily(R.font.quicksand, R.font.noto_sans_tc)
val QuicksandHuninnFontFamily = buildCompositeFontFamily(R.font.quicksand, R.font.huninn)
val QuicksandIansuiFontFamily = buildCompositeFontFamily(R.font.quicksand, R.font.iansui)

fun resolveCompositeFontFamily(
    latinFont: LatinFontOption,
    cjkFont: CjkFontOption
): FontFamily = when (latinFont) {
    LatinFontOption.INTER -> when (cjkFont) {
        CjkFontOption.NOTO_SANS_TC -> InterNotoFontFamily
        CjkFontOption.HUNINN -> InterHuninnFontFamily
        CjkFontOption.IANSUI -> InterIansuiFontFamily
    }
    LatinFontOption.VARELA_ROUND -> when (cjkFont) {
        CjkFontOption.NOTO_SANS_TC -> VarelaNotoFontFamily
        CjkFontOption.HUNINN -> VarelaHuninnFontFamily
        CjkFontOption.IANSUI -> VarelaIansuiFontFamily
    }
    LatinFontOption.QUICKSAND -> when (cjkFont) {
        CjkFontOption.NOTO_SANS_TC -> QuicksandNotoFontFamily
        CjkFontOption.HUNINN -> QuicksandHuninnFontFamily
        CjkFontOption.IANSUI -> QuicksandIansuiFontFamily
    }
}

val LocalAppFontFamily = staticCompositionLocalOf { InterNotoFontFamily }

private val BundledEmojiPlatformStyle = PlatformTextStyle(
    emojiSupportMatch = EmojiSupportMatch.None
)

/**
 * 在任一 M3 typography role 上啟用等寬數字（tnum），字級、字重、行高、字距全沿用該 role，
 * 避免另立一套平行字級；字型家族已由 Typography 帶入（含使用者選的英數／中文組合與表情符號鏈）。
 */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun buildExpressiveTypography(
    fontFamily: FontFamily,
    emphasizedMedium: FontWeight = FontWeight.Medium,
    isCjkLocale: Boolean = false
): Typography {
    // 中文字填滿 em 方框：負字距會讓字擠在一起，中文語系一律 0；拉丁語系保留原本的緊字距
    fun tracking(value: Double) = if (isCjkLocale) 0.sp else value.sp
    val displayLargeBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 57.sp,
        lineHeight = 64.sp,
        letterSpacing = tracking(-0.5),
        platformStyle = BundledEmojiPlatformStyle
    )
    val displayMediumBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 45.sp,
        lineHeight = 52.sp,
        letterSpacing = tracking(-0.4),
        platformStyle = BundledEmojiPlatformStyle
    )
    val displaySmallBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = tracking(-0.8),
        platformStyle = BundledEmojiPlatformStyle
    )
    val headlineLargeBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = tracking(-0.4),
        platformStyle = BundledEmojiPlatformStyle
    )
    val headlineMediumBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = tracking(-0.5),
        platformStyle = BundledEmojiPlatformStyle
    )
    val headlineSmallBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = tracking(-0.25),
        platformStyle = BundledEmojiPlatformStyle
    )
    val titleLargeBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = tracking(-0.2),
        platformStyle = BundledEmojiPlatformStyle
    )
    val titleMediumBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        platformStyle = BundledEmojiPlatformStyle
    )
    val titleSmallBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        platformStyle = BundledEmojiPlatformStyle
    )
    val bodyLargeBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        platformStyle = BundledEmojiPlatformStyle
    )
    val bodyMediumBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = (if (isCjkLocale) 21 else 20).sp,
        platformStyle = BundledEmojiPlatformStyle
    )
    val bodySmallBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = (if (isCjkLocale) 18 else 16).sp,
        platformStyle = BundledEmojiPlatformStyle
    )
    val labelLargeBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        platformStyle = BundledEmojiPlatformStyle
    )
    val labelMediumBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        platformStyle = BundledEmojiPlatformStyle
    )
    val labelSmallBase = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = (if (isCjkLocale) 17 else 16).sp,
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
        displayLargeEmphasized = displayLargeBase.copy(fontWeight = emphasizedMedium),
        displayMediumEmphasized = displayMediumBase.copy(fontWeight = emphasizedMedium),
        displaySmallEmphasized = displaySmallBase.copy(fontWeight = emphasizedMedium),
        headlineLargeEmphasized = headlineLargeBase.copy(fontWeight = emphasizedMedium),
        headlineMediumEmphasized = headlineMediumBase.copy(fontWeight = emphasizedMedium),
        headlineSmallEmphasized = headlineSmallBase.copy(fontWeight = emphasizedMedium),
        titleLargeEmphasized = titleLargeBase.copy(fontWeight = emphasizedMedium),
        titleMediumEmphasized = titleMediumBase.copy(fontWeight = FontWeight.Bold),
        titleSmallEmphasized = titleSmallBase.copy(fontWeight = FontWeight.Bold),
        bodyLargeEmphasized = bodyLargeBase.copy(fontWeight = emphasizedMedium),
        bodyMediumEmphasized = bodyMediumBase.copy(fontWeight = emphasizedMedium),
        bodySmallEmphasized = bodySmallBase.copy(fontWeight = emphasizedMedium),
        labelLargeEmphasized = labelLargeBase.copy(fontWeight = FontWeight.Bold),
        labelMediumEmphasized = labelMediumBase.copy(fontWeight = FontWeight.Bold),
        labelSmallEmphasized = labelSmallBase.copy(fontWeight = FontWeight.Bold)
    )
}

private val TypographyCache = HashMap<Pair<FontFamily, Boolean>, Typography>()

private fun emphasizedMediumFor(family: FontFamily): FontWeight =
    if (family === InterNotoFontFamily || family === QuicksandNotoFontFamily) {
        FontWeight.Medium
    } else {
        FontWeight.SemiBold
    }

val Typography: Typography = resolveExpressiveTypography(
    LatinFontOption.INTER,
    CjkFontOption.NOTO_SANS_TC,
    isCjkLocale = true
)

fun resolveExpressiveTypography(
    latinFont: LatinFontOption,
    cjkFont: CjkFontOption,
    isCjkLocale: Boolean
): Typography {
    val family = resolveCompositeFontFamily(latinFont, cjkFont)
    return synchronized(TypographyCache) {
        TypographyCache.getOrPut(family to isCjkLocale) {
            buildExpressiveTypography(family, emphasizedMediumFor(family), isCjkLocale)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Preview(name = "Font Matrix ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 412)
@Composable
private fun FontCompositeMatrixPreview() {
    val combos = listOf(
        "Quicksand + Noto Sans TC" to (LatinFontOption.QUICKSAND to CjkFontOption.NOTO_SANS_TC),
        "Quicksand + Huninn" to (LatinFontOption.QUICKSAND to CjkFontOption.HUNINN),
        "Quicksand + Iansui" to (LatinFontOption.QUICKSAND to CjkFontOption.IANSUI),
        "Varela Round + Noto Sans TC" to (LatinFontOption.VARELA_ROUND to CjkFontOption.NOTO_SANS_TC),
        "Varela Round + Huninn" to (LatinFontOption.VARELA_ROUND to CjkFontOption.HUNINN),
        "Inter + Iansui" to (LatinFontOption.INTER to CjkFontOption.IANSUI)
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        combos.forEach { (label, pair) ->
            val typo = resolveExpressiveTypography(pair.first, pair.second, isCjkLocale = true)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = label, style = Typography.labelSmall)
                Text(
                    text = "夢想進度條 Dream Bar NT\$12,800 AaGgQqRr ✨🎉🏠",
                    style = typo.titleSmall
                )
                Text(
                    text = "夢想進度條 Dream Bar NT\$12,800 AaGgQqRr",
                    style = typo.titleLargeEmphasized
                )
            }
        }
    }
}
