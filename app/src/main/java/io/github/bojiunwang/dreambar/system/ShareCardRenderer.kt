package io.github.bojiunwang.dreambar.system

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.compose.ui.graphics.toArgb
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.ui.theme.DarkBackground
import io.github.bojiunwang.dreambar.ui.theme.DarkOnSurface
import io.github.bojiunwang.dreambar.ui.theme.DarkOnSurfaceVariant
import io.github.bojiunwang.dreambar.ui.theme.DarkPrimary
import io.github.bojiunwang.dreambar.ui.theme.DarkPrimaryContainer
import io.github.bojiunwang.dreambar.ui.theme.DarkSurfaceContainerHigh
import io.github.bojiunwang.dreambar.ui.theme.LightBackground
import io.github.bojiunwang.dreambar.ui.theme.LightOnSurface
import io.github.bojiunwang.dreambar.ui.theme.LightOnSurfaceVariant
import io.github.bojiunwang.dreambar.ui.theme.LightPrimary
import io.github.bojiunwang.dreambar.ui.theme.LightPrimaryContainer
import io.github.bojiunwang.dreambar.ui.theme.LightSurfaceContainerLowest
import io.github.bojiunwang.dreambar.ui.theme.StatusAlmostDoneDark
import io.github.bojiunwang.dreambar.ui.theme.StatusAlmostDoneLight
import io.github.bojiunwang.dreambar.ui.theme.StatusPaidOffDark
import io.github.bojiunwang.dreambar.ui.theme.StatusPaidOffLight
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 檔案層級：System / 卡片圖片渲染與系統分享適配層
 * 套用模式：Adapter Pattern（封裝 Canvas Bitmap 繪圖與 FileProvider ShareSheet）
 * 原生 API：android.graphics.Canvas、FileProvider、Intent.ACTION_SEND
 *
 * 為什麼這樣設計（Why）：
 * 以無個資（Zero-PII）高解析度 PNG 分期進度卡片取代網頁版 Notion iframe，
 * 使用者可即時切換深／淺色風格並一鍵透過 Android ShareSheet 分享至 Notion、LINE 或相簿；
 * 同檔案亦封裝 CSV、JSON 與 .ics 檔案的安全分享流程。
 */
object ShareCardRenderer {

    /**
     * 分享卡片的色票封裝：預設直接衍生自官方 MCU `Color.kt`，呼叫端亦可傳入動態取色後的主題色。
     */
    data class CardPalette(
        val gradientStart: Int,
        val gradientEnd: Int,
        val primary: Int,
        val primaryContainer: Int,
        val onSurface: Int,
        val onSurfaceVariant: Int,
        val paidOff: Int,
        val almostDone: Int
    ) {
        companion object {
            fun defaultFor(darkTheme: Boolean): CardPalette = if (darkTheme) {
                CardPalette(
                    gradientStart = DarkBackground.toArgb(),
                    gradientEnd = DarkSurfaceContainerHigh.toArgb(),
                    primary = DarkPrimary.toArgb(),
                    primaryContainer = DarkPrimaryContainer.toArgb(),
                    onSurface = DarkOnSurface.toArgb(),
                    onSurfaceVariant = DarkOnSurfaceVariant.toArgb(),
                    paidOff = StatusPaidOffDark.toArgb(),
                    almostDone = StatusAlmostDoneDark.toArgb()
                )
            } else {
                CardPalette(
                    gradientStart = LightSurfaceContainerLowest.toArgb(),
                    gradientEnd = LightBackground.toArgb(),
                    primary = LightPrimary.toArgb(),
                    primaryContainer = LightPrimaryContainer.toArgb(),
                    onSurface = LightOnSurface.toArgb(),
                    onSurfaceVariant = LightOnSurfaceVariant.toArgb(),
                    paidOff = StatusPaidOffLight.toArgb(),
                    almostDone = StatusAlmostDoneLight.toArgb()
                )
            }
        }
    }

    /**
     * 將單筆分期進度繪製為 1080x640 高解析度無個資卡片 Bitmap。
     */
    fun renderInstallmentCardBitmap(
        item: InstallmentItem,
        bankSetting: BankSetting?,
        darkTheme: Boolean,
        isEnglish: Boolean,
        palette: CardPalette = CardPalette.defaultFor(darkTheme)
    ): Bitmap {
        val width = 1080
        val height = 640
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val numFmt = NumberFormat.getNumberInstance(Locale.US)

        // 1. 漸層背景（完全跟隨 MCU 主題或系統動態取色色票）
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(palette.gradientStart, palette.gradientEnd),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), 48f, 48f, bgPaint)

        // 裝飾性主題光暈
        val accentColor = palette.primary
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(
                if (darkTheme) 38 else 115,
                Color.red(palette.primaryContainer),
                Color.green(palette.primaryContainer),
                Color.blue(palette.primaryContainer)
            )
        }
        canvas.drawCircle(width - 110f, 95f, 180f, glowPaint)

        // 邊框
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.argb(
                if (darkTheme) 80 else 95,
                Color.red(accentColor),
                Color.green(accentColor),
                Color.blue(accentColor)
            )
        }
        canvas.drawRoundRect(RectF(6f, 6f, width - 6f, height - 6f), 44f, 44f, borderPaint)

        val textPrimary = palette.onSurface
        val textSecondary = palette.onSurfaceVariant
        val badgeBg = Color.argb(
            if (darkTheme) 90 else 215,
            Color.red(palette.primaryContainer),
            Color.green(palette.primaryContainer),
            Color.blue(palette.primaryContainer)
        )

        // 2. 頂部銀行與分類標籤
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = badgeBg }
        val chipTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val categoryLabel = InstallmentCategory.displayLabel(item.category, isEnglish)
        val tagText = "${item.bankName}  •  $categoryLabel"
        val tagWidth = chipTextPaint.measureText(tagText) + 52f
        canvas.drawRoundRect(RectF(64f, 56f, 64f + tagWidth, 112f), 28f, 28f, pillPaint)
        canvas.drawText(tagText, 90f, 94f, chipTextPaint)

        // 右上角狀態徽章（與主 App「夢想進度條」語彙統一）
        val statusText = when {
            item.isPaidOff -> if (isEnglish) "UNLOCKED" else "已圓夢"
            item.isAlmostDone -> if (isEnglish) "ALMOST THERE" else "快解鎖了"
            else -> if (isEnglish) "IN PROGRESS" else "集氣中"
        }
        val statusColor = when {
            item.isPaidOff -> palette.paidOff
            item.isAlmostDone -> palette.almostDone
            else -> accentColor
        }
        val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = statusColor
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(statusText, width - 64f, 94f, statusPaint)

        // 3. 項目名稱
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 52f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        // 以實際像素寬度量測截斷（中文每字約 52px，字數截斷會超出畫布）；左右各留 64px 邊距
        val safeTitle = TextUtils.ellipsize(
            item.itemName,
            titlePaint,
            width - 128f,
            TextUtils.TruncateAt.END
        ).toString()
        canvas.drawText(safeTitle, 64f, 194f, titlePaint)

        // 4. 三大等寬數據欄（每期應繳 / 剩餘總額 / 進度期數）
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textSecondary
            textSize = 26f
        }
        val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 44f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val accentMonoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 44f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        val col1X = 64f
        val col2X = 410f
        val col3X = 770f
        val labelY = 268f
        val valueY = 324f

        canvas.drawText(if (isEnglish) "Per Period" else "每期夢想投入", col1X, labelY, labelPaint)
        canvas.drawText("NT$${numFmt.format(item.currentPeriodAmount)}", col1X, valueY, accentMonoPaint)

        canvas.drawText(if (isEnglish) "Left to Unlock" else "待解鎖金額", col2X, labelY, labelPaint)
        canvas.drawText("NT$${numFmt.format(item.remainingAmount)}", col2X, valueY, monoPaint)

        canvas.drawText(if (isEnglish) "Dream Progress" else "圓夢期數", col3X, labelY, labelPaint)
        canvas.drawText("${item.paidPeriods}/${item.totalPeriods}", col3X, valueY, monoPaint)

        // 5. 分期進度格（最多顯示 24 格，超過則按比例等分）
        val blockCount = item.totalPeriods.coerceIn(1, 24)
        val litBlocks = ((item.progressRatio * blockCount) + 0.001f).toInt().coerceIn(0, blockCount)
        val barStartX = 64f
        val barWidth = width - 128f
        val gap = 8f
        val blockW = (barWidth - gap * (blockCount - 1)) / blockCount
        val blockTop = 382f
        val blockBottom = 426f

        val litPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (item.isPaidOff) palette.paidOff else accentColor
        }
        val unlitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(
                if (darkTheme) 48 else 38,
                Color.red(textSecondary),
                Color.green(textSecondary),
                Color.blue(textSecondary)
            )
        }
        for (i in 0 until blockCount) {
            val left = barStartX + i * (blockW + gap)
            canvas.drawRoundRect(
                RectF(left, blockTop, left + blockW, blockBottom),
                10f, 10f,
                if (i < litBlocks) litPaint else unlitPaint
            )
        }

        // 6. 底部資訊（結帳／扣款日與快照日期，Zero-PII）
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textSecondary
            textSize = 26f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val dueDay = bankSetting?.paymentDueDay ?: item.billingDay
        val closingDay = bankSetting?.statementClosingDay ?: item.billingDay
        val pct = (item.progressRatio * 100).toInt()
        val scheduleInfo = if (isEnglish) {
            "Close Day $closingDay  •  Due Day $dueDay  •  $pct% Unlocked"
        } else {
            "結帳 $closingDay 日  •  扣款 $dueDay 日  •  總圓夢進度 $pct%"
        }
        canvas.drawText(scheduleInfo, 64f, 494f, footerPaint)

        val todayStr = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val brandFooter = if (isEnglish) {
            "Dream Bar  •  Snapshot $todayStr"
        } else {
            "夢想進度條 Dream Bar  •  快照日期 $todayStr"
        }
        val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textSecondary
            textSize = 24f
        }
        canvas.drawText(brandFooter, 64f, 578f, smallPaint)

        return bitmap
    }

    /**
     * 將分期卡片 PNG 寫入快取目錄並透過 FileProvider 喚起 Android ShareSheet。
     */
    fun shareCardImage(context: Context, bitmap: Bitmap, filePrefix: String) {
        val dir = File(context.cacheDir, "cards").apply { mkdirs() }
        val safeName = filePrefix.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(32).ifBlank { "card" }
        val file = File(dir, "${safeName}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, null).apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(chooser)
        } catch (_: Throwable) {
        }
    }

    /**
     * 將匯出文字檔案（CSV / JSON / ICS）寫入快取目錄並喚起系統 ShareSheet。
     */
    fun shareTextFile(context: Context, fileName: String, mimeType: String, content: String) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(content, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, null).apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(chooser)
        } catch (_: Throwable) {
        }
    }
}
