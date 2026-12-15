package io.github.bojiunwang.dreambar.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import io.github.bojiunwang.dreambar.R

/**
 * 檔案層級：Widget / 童話城堡風圓夢小精靈桌面小工具 Canvas 渲染器
 * 套用模式：Procedural Vector-to-Bitmap Renderer + Material You Dynamic Color Adaptation
 * 原生 API：android.graphics.Bitmap、android.graphics.Canvas、ContextCompat.getColor
 *
 * 為什麼這樣設計（Why）：
 * 1. Jetpack Glance 桌面小工具運行於系統桌面的 `RemoteViews`，不支援 Compose `Canvas` 即時繪製；
 *    此渲染器將與主 App `DreamSpriteMascot` 一致的「軟萌棉花糖身形 + 透光仙子翼 + 童話城堡小冠與旗幟 +
 *    星光大眼腮紅」繪製成輕量級高解析度透明 Bitmap（約 100–200KB，遠低於 Binder 1MB 上限）。
 * 2. 依 `DreamWidgetSpriteState` 的跑道位置（0..4）、面向方向與 6 種互動小動作（散步腳印、跳躍打氣愛心、
 *    歪頭揮手眨眼、金色星辰魔法棒、蓬鬆雲朵打盹 zZ、城堡小旗巡邏）動態呈現生動舞台，並同步讀取系統動態色。
 */
object DreamWidgetSpriteRenderer {

    private data class Palette(
        val primary: Int,
        val primaryContainer: Int,
        val tertiary: Int,
        val bodyTop: Int,
        val bodyBottom: Int,
        val bodyOutline: Int,
        val wingUpper: Int,
        val wingLower: Int,
        val castleWall: Int,
        val capeColor: Int,
        val flagColor: Int,
        val eyeInk: Int,
        val blush: Int,
        val sparkleGold: Int,
        val trackColor: Int
    )

    private fun resolvePalette(
        context: Context,
        themeSpec: DreamWidgetThemeSpec = DreamWidgetThemeSpec.SYSTEM_DEFAULT
    ): Palette {
        val primary = if (themeSpec.useCustomColors) {
            themeSpec.activePrimary
        } else {
            safeColor(context, R.color.splash_icon_primary, 0xFF141D2B.toInt())
        }
        val primaryContainer = if (themeSpec.useCustomColors) {
            themeSpec.activePrimaryContainer
        } else {
            safeColor(context, R.color.splash_icon_background, 0xFFC9DBF2.toInt())
        }
        val tertiary = if (themeSpec.useCustomColors) {
            themeSpec.activeTertiary
        } else {
            safeColor(context, R.color.splash_icon_accent, 0xFF186475.toInt())
        }
        return Palette(
            primary = primary,
            primaryContainer = primaryContainer,
            tertiary = tertiary,
            bodyTop = blendColor(0xFFFFFDF8.toInt(), primaryContainer, 0.20f),
            bodyBottom = blendColor(0xFFFFF1E6.toInt(), primaryContainer, 0.42f),
            bodyOutline = withAlpha(blendColor(primary, 0xFF6B4E5E.toInt(), 0.45f), 130),
            wingUpper = blendColor(primaryContainer, 0xFFFFFFFF.toInt(), 0.45f),
            wingLower = blendColor(primaryContainer, 0xFFFFF0F6.toInt(), 0.50f),
            castleWall = blendColor(primaryContainer, 0xFFFFF4E6.toInt(), 0.35f),
            capeColor = blendColor(primary, tertiary, 0.28f),
            flagColor = blendColor(0xFFFF7D97.toInt(), tertiary, 0.35f),
            eyeInk = 0xFF3A2838.toInt(),
            blush = 0xFFFF8FA3.toInt(),
            sparkleGold = 0xFFFFD54F.toInt(),
            trackColor = withAlpha(primary, 52)
        )
    }

    /**
     * 依小工具尺寸分級決定正方形小精靈貼圖解析度：
     * 搭配 `SizeMode.Single`（僅傳送當前 1 個尺寸）與重複影格 Bitmap 參考去重（單張小工具最多 7 張獨立 Bitmap），
     * 可將 4×4 大尺寸解析度從 84px 提升至 160px（約 700KB，遠低於 Binder 1MB 上限），像素量提升 3.6 倍、徹底消除模糊！
     */
    internal fun spriteResolutionPx(sizeBucket: DreamWidgetSizeBucket): Int = when (sizeBucket) {
        DreamWidgetSizeBucket.COMPACT_2X2 -> 112
        DreamWidgetSizeBucket.WIDE_4X2 -> 128
        DreamWidgetSizeBucket.EXPANDED_4X4 -> 160
    }

    /**
     * 建構統一互動舞台 RemoteViews（頂部氣泡＋底部共享虛線跑道＋8 幀原生 `ViewFlipper` 散步＋3 區預綁定驚嚇層）：
     * - 平時由系統桌面每 900ms 自動輪播 8 幀往返散步，零背景耗電。
     * - 預先將高解析驚嚇 Bitmap 綁定至 `widget_sprite_startled_left/center/right`（共用同一份 Bitmap 參考不佔額外 Binder 體積），
     *   讓使用者點擊或 1.5 秒恢復時可透過 `partiallyUpdateAppWidget` 就地切換可見度與台詞，達成 0 Bitmap 傳輸與 0 閃爍！
     */
    internal fun buildWalkingRemoteViews(
        context: Context,
        state: DreamWidgetSpriteState,
        sizeBucket: DreamWidgetSizeBucket,
        bubbleText: String? = null,
        themeSpec: DreamWidgetThemeSpec = DreamWidgetThemeSpec.SYSTEM_DEFAULT
    ): RemoteViews {
        val spritePx = spriteResolutionPx(sizeBucket)
        val altCycle = state.pokeCount % 2 == 1
        val palette = resolvePalette(context, themeSpec)

        // 重複動作共用同一份 Bitmap 實例（Android RemoteViews.BitmapCache 會依物件參考自動去重），
        // 整組 8 幀散步 + 3 區驚嚇最多僅佔 7 張獨立 Bitmap，兼顧 160px 銳利畫質與 Binder 1MB 安全邊界
        val strollRight = renderSingleSpriteBitmap(
            palette = palette,
            action = WidgetSpriteAction.STROLL,
            facingRight = true,
            stepLiftRatio = 0.05f,
            sizePx = spritePx
        )
        val centerRight = renderSingleSpriteBitmap(
            palette = palette,
            action = if (altCycle) WidgetSpriteAction.HOP_CHEER else WidgetSpriteAction.PEEK_WAVE,
            facingRight = true,
            stepLiftRatio = 0.10f,
            sizePx = spritePx
        )
        val rightMid = if (altCycle) {
            strollRight
        } else {
            renderSingleSpriteBitmap(
                palette = palette,
                action = WidgetSpriteAction.MAGIC_WAND,
                facingRight = true,
                stepLiftRatio = 0.05f,
                sizePx = spritePx
            )
        }
        val patrolRight = renderSingleSpriteBitmap(
            palette = palette,
            action = WidgetSpriteAction.CASTLE_PATROL,
            facingRight = true,
            stepLiftRatio = 0.04f,
            sizePx = spritePx
        )
        val strollLeft = renderSingleSpriteBitmap(
            palette = palette,
            action = WidgetSpriteAction.STROLL,
            facingRight = false,
            stepLiftRatio = 0.05f,
            sizePx = spritePx
        )
        val centerLeft = renderSingleSpriteBitmap(
            palette = palette,
            action = if (altCycle) WidgetSpriteAction.MAGIC_WAND else WidgetSpriteAction.HOP_CHEER,
            facingRight = false,
            stepLiftRatio = 0.10f,
            sizePx = spritePx
        )
        val startledSprite = renderSingleSpriteBitmap(
            palette = palette,
            action = WidgetSpriteAction.STARTLED,
            facingRight = true,
            stepLiftRatio = 0f,
            sizePx = spritePx
        )

        val views = RemoteViews(context.packageName, R.layout.widget_sprite_walk_flipper)
        val resolvedBubble = bubbleText ?: context.getString(state.action.bubbleRes)
        val isCompact = sizeBucket == DreamWidgetSizeBucket.COMPACT_2X2
        views.setTextViewText(R.id.widget_sprite_bubble_text, resolvedBubble)
        views.setTextViewTextSize(
            R.id.widget_sprite_bubble_text,
            TypedValue.COMPLEX_UNIT_SP,
            if (isCompact) 10f else 11f
        )
        views.setViewVisibility(
            R.id.widget_sprite_tap_hint,
            if (isCompact) View.GONE else View.VISIBLE
        )
        // 開啟「跟隨 App 主題」時，透過 API 31+ setColorInt 同步套用氣泡文字與星光跑道的深淺對比色
        if (themeSpec.useCustomColors) {
            views.setColorInt(
                R.id.widget_sprite_bubble_text,
                "setTextColor",
                themeSpec.spriteTextLight,
                themeSpec.spriteTextDark
            )
            views.setColorInt(
                R.id.widget_sprite_tap_hint,
                "setTextColor",
                themeSpec.spriteTextLight,
                themeSpec.spriteTextDark
            )
            views.setColorInt(
                R.id.widget_sprite_track_bg,
                "setColorFilter",
                themeSpec.spriteTrackLight,
                themeSpec.spriteTrackDark
            )
        }

        views.setImageViewBitmap(R.id.widget_sprite_frame_0, strollRight)
        views.setImageViewBitmap(R.id.widget_sprite_frame_1, strollRight)
        views.setImageViewBitmap(R.id.widget_sprite_frame_2, centerRight)
        views.setImageViewBitmap(R.id.widget_sprite_frame_3, rightMid)
        views.setImageViewBitmap(R.id.widget_sprite_frame_4, patrolRight)
        views.setImageViewBitmap(R.id.widget_sprite_frame_5, strollLeft)
        views.setImageViewBitmap(R.id.widget_sprite_frame_6, centerLeft)
        views.setImageViewBitmap(R.id.widget_sprite_frame_7, strollLeft)

        // 三區驚嚇槽位預先綁定與散步同尺寸的高解析驚嚇圖，確保點擊切換比例完全一致
        views.setImageViewBitmap(R.id.widget_sprite_startled_left, startledSprite)
        views.setImageViewBitmap(R.id.widget_sprite_startled_center, startledSprite)
        views.setImageViewBitmap(R.id.widget_sprite_startled_right, startledSprite)

        val isStartled = state.action == WidgetSpriteAction.STARTLED
        val activeZone = state.currentZone()
        views.setViewVisibility(
            R.id.widget_sprite_flipper,
            if (isStartled) View.INVISIBLE else View.VISIBLE
        )
        views.setViewVisibility(
            R.id.widget_sprite_startled_layer,
            if (isStartled) View.VISIBLE else View.INVISIBLE
        )
        views.setViewVisibility(
            R.id.widget_sprite_startled_left,
            if (isStartled && activeZone == DreamWidgetSpriteState.ZONE_LEFT) View.VISIBLE else View.INVISIBLE
        )
        views.setViewVisibility(
            R.id.widget_sprite_startled_center,
            if (isStartled && activeZone == DreamWidgetSpriteState.ZONE_CENTER) View.VISIBLE else View.INVISIBLE
        )
        views.setViewVisibility(
            R.id.widget_sprite_startled_right,
            if (isStartled && activeZone == DreamWidgetSpriteState.ZONE_RIGHT) View.VISIBLE else View.INVISIBLE
        )
        return views
    }

    /**
     * 建構「點擊驚嚇」局部更新 RemoteViews（零 Bitmap、僅更新氣泡文字與舞台可見度）：
     * 搭配 `AppWidgetManager.partiallyUpdateAppWidget()` 就地反應，絕不重建整張小工具、其他卡片 0 閃爍。
     */
    fun buildStartlePartialRemoteViews(
        context: Context,
        targetZone: Int?,
        startledBubbleText: String
    ): RemoteViews {
        val safeZone = (targetZone ?: DreamWidgetSpriteState.ZONE_CENTER)
            .coerceIn(DreamWidgetSpriteState.ZONE_LEFT, DreamWidgetSpriteState.ZONE_RIGHT)
        return RemoteViews(context.packageName, R.layout.widget_sprite_walk_flipper).apply {
            setTextViewText(R.id.widget_sprite_bubble_text, startledBubbleText)
            setViewVisibility(R.id.widget_sprite_flipper, View.INVISIBLE)
            setViewVisibility(R.id.widget_sprite_startled_layer, View.VISIBLE)
            setViewVisibility(
                R.id.widget_sprite_startled_left,
                if (safeZone == DreamWidgetSpriteState.ZONE_LEFT) View.VISIBLE else View.INVISIBLE
            )
            setViewVisibility(
                R.id.widget_sprite_startled_center,
                if (safeZone == DreamWidgetSpriteState.ZONE_CENTER) View.VISIBLE else View.INVISIBLE
            )
            setViewVisibility(
                R.id.widget_sprite_startled_right,
                if (safeZone == DreamWidgetSpriteState.ZONE_RIGHT) View.VISIBLE else View.INVISIBLE
            )
        }
    }

    /**
     * 建構「1.5 秒後自動恢復散步」局部更新 RemoteViews（零 Bitmap、就地切回 ViewFlipper 並更新日常台詞）。
     */
    fun buildRecoverPartialRemoteViews(
        context: Context,
        calmBubbleText: String
    ): RemoteViews {
        return RemoteViews(context.packageName, R.layout.widget_sprite_walk_flipper).apply {
            setTextViewText(R.id.widget_sprite_bubble_text, calmBubbleText)
            setViewVisibility(R.id.widget_sprite_startled_layer, View.INVISIBLE)
            setViewVisibility(R.id.widget_sprite_startled_left, View.INVISIBLE)
            setViewVisibility(R.id.widget_sprite_startled_center, View.INVISIBLE)
            setViewVisibility(R.id.widget_sprite_startled_right, View.INVISIBLE)
            setViewVisibility(R.id.widget_sprite_flipper, View.VISIBLE)
        }
    }

    /**
     * 繪製高解析正方形單隻小精靈（含腳底柔和陰影、驚嚇／散步動作與小道具），
     * 供統一舞台中的 8 幀自主散步與 3 區驚嚇特寫共用，確保所有動作視覺比例完全一致。
     */
    internal fun renderSingleSpriteBitmap(
        context: Context,
        action: WidgetSpriteAction,
        facingRight: Boolean,
        stepLiftRatio: Float = 0f,
        sizePx: Int = 128
    ): Bitmap = renderSingleSpriteBitmap(
        palette = resolvePalette(context),
        action = action,
        facingRight = facingRight,
        stepLiftRatio = stepLiftRatio,
        sizePx = sizePx
    )

    private fun renderSingleSpriteBitmap(
        palette: Palette,
        action: WidgetSpriteAction,
        facingRight: Boolean,
        stepLiftRatio: Float,
        sizePx: Int
    ): Bitmap {
        val safeSize = sizePx.coerceIn(48, 200)
        val bitmap = Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val unit = safeSize * 0.74f
        val groundY = safeSize * 0.91f
        val cx = safeSize * 0.50f
        val extraHop = when (action) {
            WidgetSpriteAction.STARTLED -> unit * 0.10f
            WidgetSpriteAction.HOP_CHEER -> unit * 0.09f
            WidgetSpriteAction.MAGIC_WAND -> unit * 0.04f
            else -> 0f
        }
        val cy = groundY - unit * 0.36f - unit * stepLiftRatio - extraHop

        // 地面柔和倒影（貼齊底部虛線跑道，驚嚇或跳起時影子縮小淡化呈現自然離地彈跳感）
        val shadowScale = when {
            action == WidgetSpriteAction.STARTLED -> 0.56f
            action == WidgetSpriteAction.HOP_CHEER -> 0.72f
            else -> (1f - stepLiftRatio * 2.2f).coerceIn(0.64f, 1f)
        }
        val shadowAlpha = when {
            action == WidgetSpriteAction.STARTLED -> 24
            stepLiftRatio > 0.07f -> 28
            else -> 42
        }
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(palette.primary, shadowAlpha)
        }
        canvas.drawOval(
            RectF(
                cx - unit * 0.24f * shadowScale,
                groundY - unit * 0.045f,
                cx + unit * 0.24f * shadowScale,
                groundY + unit * 0.045f
            ),
            shadowPaint
        )

        canvas.save()
        val tiltDeg = when (action) {
            WidgetSpriteAction.STARTLED -> if (facingRight) -8f else 8f
            WidgetSpriteAction.PEEK_WAVE -> if (facingRight) 8f else -8f
            WidgetSpriteAction.STROLL -> if (facingRight) (4f + stepLiftRatio * 40f) else -(4f + stepLiftRatio * 40f)
            WidgetSpriteAction.CASTLE_PATROL -> if (facingRight) 5f else -5f
            WidgetSpriteAction.HOP_CHEER -> if (facingRight) -5f else 5f
            else -> 0f
        }
        canvas.rotate(tiltDeg, cx, cy)
        if (action == WidgetSpriteAction.STARTLED) {
            canvas.scale(0.96f, 1.05f, cx, cy)
        }
        if (!facingRight) {
            canvas.scale(-1f, 1f, cx, cy)
        }
        drawFairytaleSprite(canvas, cx, cy, unit, action, palette)
        canvas.restore()

        val tempState = DreamWidgetSpriteState(
            action = action,
            laneIndex = 2,
            facingRight = facingRight
        )
        drawActionProps(canvas, cx, cy, unit * 0.78f, tempState, palette)
        return bitmap
    }

    /**
     * 繪製整條小精靈互動舞台場景 Bitmap（含星光跑道、足跡、環境星塵、小精靈本體與動作小道具）。
     */
    fun renderPlaygroundBitmap(
        context: Context,
        state: DreamWidgetSpriteState,
        sizeBucket: DreamWidgetSizeBucket
    ): Bitmap {
        val widthPx = when (sizeBucket) {
            DreamWidgetSizeBucket.COMPACT_2X2 -> 280
            DreamWidgetSizeBucket.WIDE_4X2 -> 520
            DreamWidgetSizeBucket.EXPANDED_4X4 -> 520
        }
        val heightPx = when (sizeBucket) {
            DreamWidgetSizeBucket.COMPACT_2X2 -> 108
            DreamWidgetSizeBucket.WIDE_4X2 -> 104
            DreamWidgetSizeBucket.EXPANDED_4X4 -> 136
        }

        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val palette = resolvePalette(context)

        val unit = (heightPx * 0.84f).coerceAtMost(widthPx * 0.42f)
        val groundY = heightPx * 0.85f

        // 1. 柔和星光虛線跑道（讓小精靈在上面「跑來跑去」有舞台感）
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.trackColor
            style = Paint.Style.STROKE
            strokeWidth = (heightPx * 0.025f).coerceAtLeast(2.2f)
            strokeCap = Paint.Cap.ROUND
            pathEffect = DashPathEffect(floatArrayOf(10f, 12f), 0f)
        }
        val trackMargin = widthPx * 0.08f
        canvas.drawLine(trackMargin, groundY, widthPx - trackMargin, groundY, trackPaint)

        // 2. 計算小精靈在 5 條跑道（0..4）上的橫向座標
        val minX = widthPx * 0.17f
        val maxX = widthPx * 0.83f
        val fraction = state.laneIndex.coerceIn(0, DreamWidgetSpriteState.LANE_COUNT - 1) /
            (DreamWidgetSpriteState.LANE_COUNT - 1).toFloat()
        val spriteX = minX + (maxX - minX) * fraction
        val hopOffsetY = when (state.action) {
            WidgetSpriteAction.STARTLED -> -unit * 0.21f
            WidgetSpriteAction.HOP_CHEER -> -unit * 0.14f
            WidgetSpriteAction.MAGIC_WAND -> -unit * 0.06f
            WidgetSpriteAction.NAP_CLOUD -> -unit * 0.04f
            else -> 0f
        }
        val spriteY = groundY - unit * 0.36f + hopOffsetY

        // 3. 跑道上散落的小星星與小精靈跑過留下的可愛星光足跡
        drawAmbientTrackStars(canvas, widthPx, heightPx, spriteX, palette)
        if (state.action == WidgetSpriteAction.STROLL || state.action == WidgetSpriteAction.CASTLE_PATROL) {
            drawSparkleFootprints(canvas, spriteX, groundY, state.facingRight, unit, palette)
        }

        // 4. 動作專屬背景／底座道具（雲朵小憩底座或地面柔和倒影）
        if (state.action == WidgetSpriteAction.NAP_CLOUD) {
            drawFluffyCloud(canvas, spriteX, groundY - unit * 0.04f, unit * 0.56f, palette)
        } else {
            val shadowScale = when (state.action) {
                WidgetSpriteAction.STARTLED -> 0.54f
                WidgetSpriteAction.HOP_CHEER -> 0.72f
                else -> 1f
            }
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(
                    palette.primary,
                    when (state.action) {
                        WidgetSpriteAction.STARTLED -> 22
                        WidgetSpriteAction.HOP_CHEER -> 28
                        else -> 42
                    }
                )
            }
            canvas.drawOval(
                RectF(
                    spriteX - unit * 0.24f * shadowScale,
                    groundY - unit * 0.045f,
                    spriteX + unit * 0.24f * shadowScale,
                    groundY + unit * 0.045f
                ),
                shadowPaint
            )
        }

        // 5. 繪製童話城堡風圓夢小精靈本體（依跑動方向微傾斜並水平翻轉；驚嚇時往後微傾＋微拉伸彈起）
        canvas.save()
        val tiltDeg = when (state.action) {
            WidgetSpriteAction.STARTLED -> if (state.facingRight) -10f else 10f
            WidgetSpriteAction.PEEK_WAVE -> if (state.facingRight) 9f else -9f
            WidgetSpriteAction.STROLL -> if (state.facingRight) 6f else -6f
            WidgetSpriteAction.CASTLE_PATROL -> if (state.facingRight) 4f else -4f
            WidgetSpriteAction.HOP_CHEER -> if (state.facingRight) -5f else 5f
            else -> 0f
        }
        canvas.rotate(tiltDeg, spriteX, spriteY)
        if (state.action == WidgetSpriteAction.STARTLED) {
            canvas.scale(0.95f, 1.07f, spriteX, spriteY)
        }
        if (!state.facingRight) {
            canvas.scale(-1f, 1f, spriteX, spriteY)
        }
        drawFairytaleSprite(canvas, spriteX, spriteY, unit, state.action, palette)
        canvas.restore()

        // 6. 動作專屬前景小特效（愛心、魔法星塵弧、zZ 氣泡）
        drawActionProps(canvas, spriteX, spriteY, unit, state, palette)

        return bitmap
    }

    private fun drawFairytaleSprite(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        unit: Float,
        action: WidgetSpriteAction,
        palette: Palette
    ) {
        // 0. 柔和魔法光暈
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, unit * 0.50f,
                intArrayOf(withAlpha(palette.wingUpper, 125), withAlpha(palette.primary, 20), Color.TRANSPARENT),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, unit * 0.50f, haloPaint)

        // 1. 雙瓣透光蝴蝶仙子翼（驚嚇時雙翅猛然張開）
        val wingSpread = when (action) {
            WidgetSpriteAction.STARTLED -> 26f
            WidgetSpriteAction.HOP_CHEER -> 16f
            WidgetSpriteAction.MAGIC_WAND -> 12f
            WidgetSpriteAction.NAP_CLOUD -> -6f
            else -> 6f
        }
        drawWings(canvas, cx, cy + unit * 0.02f, unit, wingSpread, palette)

        // 2. 軟萌棉花糖小精靈身形
        val topY = cy - unit * 0.25f
        val bottomY = cy + unit * 0.28f
        val halfW = unit * 0.28f
        val bodyPath = Path().apply {
            moveTo(cx, topY)
            cubicTo(cx + halfW * 0.88f, topY, cx + halfW * 1.06f, cy - unit * 0.04f, cx + halfW * 0.94f, cy + unit * 0.14f)
            cubicTo(cx + halfW * 0.84f, bottomY, cx + halfW * 0.36f, bottomY + unit * 0.02f, cx, bottomY)
            cubicTo(cx - halfW * 0.36f, bottomY + unit * 0.02f, cx - halfW * 0.84f, bottomY, cx - halfW * 0.94f, cy + unit * 0.14f)
            cubicTo(cx - halfW * 1.06f, cy - unit * 0.04f, cx - halfW * 0.88f, topY, cx, topY)
            close()
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(cx, topY, cx, bottomY, palette.bodyTop, palette.bodyBottom, Shader.TileMode.CLAMP)
        }
        canvas.drawPath(bodyPath, bodyPaint)

        // 3. 童話城堡披風 + 金色領扣
        val capePath = Path().apply {
            val collarY = cy + unit * 0.13f
            moveTo(cx - unit * 0.22f, collarY)
            quadTo(cx, collarY + unit * 0.05f, cx + unit * 0.22f, collarY)
            cubicTo(cx + unit * 0.26f, bottomY - unit * 0.02f, cx + unit * 0.16f, bottomY + unit * 0.02f, cx + unit * 0.08f, bottomY - unit * 0.01f)
            quadTo(cx, bottomY + unit * 0.04f, cx - unit * 0.08f, bottomY - unit * 0.01f)
            cubicTo(cx - unit * 0.16f, bottomY + unit * 0.02f, cx - unit * 0.26f, bottomY - unit * 0.02f, cx - unit * 0.22f, collarY)
            close()
        }
        val capePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.capeColor }
        canvas.drawPath(capePath, capePaint)

        val gemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.sparkleGold }
        val gemPath = Path().apply {
            val gy = cy + unit * 0.16f
            val r = unit * 0.042f
            moveTo(cx, gy - r)
            lineTo(cx + r * 0.78f, gy)
            lineTo(cx, gy + r)
            lineTo(cx - r * 0.78f, gy)
            close()
        }
        canvas.drawPath(gemPath, gemPaint)

        // 柔和繪本外框描邊
        val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.bodyOutline
            style = Paint.Style.STROKE
            strokeWidth = (unit * 0.022f).coerceAtLeast(1.5f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(bodyPath, outlinePaint)

        // 4. 頭頂迷你童話城堡尖塔小冠與迎風飄揚旗幟（驚嚇時城堡小冠會彈飛半公分超可愛！）
        drawCastleCrown(
            canvas = canvas,
            cx = cx,
            baseY = cy - unit * (if (action == WidgetSpriteAction.STARTLED) 0.295f else 0.24f),
            unit = unit,
            palette = palette,
            extraTiltDeg = if (action == WidgetSpriteAction.STARTLED) -12f else 0f
        )

        // 5. 表情（依動作變化：驚嚇 O_O 大眼 / 水汪汪星光大眼 / 開心彎彎眼 / 俏皮眨眼 / 甜甜閉眼）
        drawFace(canvas, cx, cy, unit, action, palette)

        // 6. 動作小手（嚇一跳舉雙手、舉手歡呼、歪頭揮手、持魔法棒或舉小旗）
        drawActionHands(canvas, cx, cy, unit, action, palette)
    }

    private fun drawWings(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        unit: Float,
        flapDeg: Float,
        palette: Palette
    ) {
        val upperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(palette.wingUpper, 215) }
        val lowerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(palette.wingLower, 190) }
        val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(palette.primary, 95)
            style = Paint.Style.STROKE
            strokeWidth = (unit * 0.016f).coerceAtLeast(1.2f)
        }
        for (dir in intArrayOf(-1, 1)) {
            canvas.save()
            val pivotX = cx + dir * unit * 0.22f
            val pivotY = cy - unit * 0.02f
            canvas.rotate(dir * (-12f - flapDeg), pivotX, pivotY)
            val upper = Path().apply {
                moveTo(pivotX, pivotY)
                cubicTo(
                    pivotX + dir * unit * 0.16f, pivotY - unit * 0.26f,
                    pivotX + dir * unit * 0.36f, pivotY - unit * 0.14f,
                    pivotX + dir * unit * 0.25f, pivotY + unit * 0.04f
                )
                quadTo(pivotX + dir * unit * 0.10f, pivotY + unit * 0.07f, pivotX, pivotY)
                close()
            }
            val lower = Path().apply {
                moveTo(pivotX, pivotY + unit * 0.02f)
                cubicTo(
                    pivotX + dir * unit * 0.24f, pivotY + unit * 0.04f,
                    pivotX + dir * unit * 0.24f, pivotY + unit * 0.21f,
                    pivotX + dir * unit * 0.08f, pivotY + unit * 0.18f
                )
                quadTo(pivotX + dir * unit * 0.02f, pivotY + unit * 0.12f, pivotX, pivotY + unit * 0.02f)
                close()
            }
            canvas.drawPath(upper, upperPaint)
            canvas.drawPath(upper, edgePaint)
            canvas.drawPath(lower, lowerPaint)
            canvas.drawPath(lower, edgePaint)
            canvas.restore()
        }
    }

    private fun drawCastleCrown(
        canvas: Canvas,
        cx: Float,
        baseY: Float,
        unit: Float,
        palette: Palette,
        extraTiltDeg: Float = 0f
    ) {
        canvas.save()
        canvas.rotate(-10f + extraTiltDeg, cx, baseY)
        val wallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.castleWall }
        val roofPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.primary }
        val flagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.flagColor }
        val polePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.sparkleGold
            strokeWidth = (unit * 0.022f).coerceAtLeast(1.5f)
            strokeCap = Paint.Cap.ROUND
        }

        val w = unit * 0.20f
        val h = unit * 0.11f
        canvas.drawRoundRect(
            RectF(cx - w / 2f, baseY - h, cx + w / 2f, baseY + unit * 0.02f),
            unit * 0.03f, unit * 0.03f, wallPaint
        )
        val roof = Path().apply {
            moveTo(cx, baseY - h - unit * 0.13f)
            lineTo(cx + w * 0.65f, baseY - h + unit * 0.01f)
            lineTo(cx - w * 0.65f, baseY - h + unit * 0.01f)
            close()
        }
        canvas.drawPath(roof, roofPaint)

        // 迎風小旗幟
        val poleTop = baseY - h - unit * 0.22f
        canvas.drawLine(cx, baseY - h - unit * 0.12f, cx, poleTop, polePaint)
        val flag = Path().apply {
            moveTo(cx, poleTop)
            quadTo(cx + unit * 0.07f, poleTop - unit * 0.02f, cx + unit * 0.13f, poleTop + unit * 0.03f)
            lineTo(cx, poleTop + unit * 0.075f)
            close()
        }
        canvas.drawPath(flag, flagPaint)
        canvas.restore()
    }

    private fun drawFace(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        unit: Float,
        action: WidgetSpriteAction,
        palette: Palette
    ) {
        val eyeY = cy - unit * 0.03f
        val eyeDx = unit * 0.105f
        val eyeR = unit * 0.056f
        val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.eyeInk
            style = Paint.Style.FILL
        }
        val strokeInk = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.eyeInk
            style = Paint.Style.STROKE
            strokeWidth = (unit * 0.026f).coerceAtLeast(1.8f)
            strokeCap = Paint.Cap.ROUND
        }
        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

        // 粉嫩腮紅
        val blushPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(palette.blush, 130) }
        canvas.drawOval(
            RectF(cx - eyeDx - unit * 0.075f, eyeY + unit * 0.055f, cx - eyeDx + unit * 0.025f, eyeY + unit * 0.11f),
            blushPaint
        )
        canvas.drawOval(
            RectF(cx + eyeDx - unit * 0.025f, eyeY + unit * 0.055f, cx + eyeDx + unit * 0.075f, eyeY + unit * 0.11f),
            blushPaint
        )

        fun drawStarryEye(ex: Float) {
            canvas.drawCircle(ex, eyeY, eyeR, inkPaint)
            canvas.drawCircle(ex - eyeR * 0.28f, eyeY - eyeR * 0.30f, eyeR * 0.34f, whitePaint)
            canvas.drawCircle(ex + eyeR * 0.28f, eyeY + eyeR * 0.24f, eyeR * 0.16f, whitePaint)
        }

        fun drawHappyArcEye(ex: Float) {
            val arc = Path().apply {
                moveTo(ex - eyeR * 0.9f, eyeY + eyeR * 0.25f)
                quadTo(ex, eyeY - eyeR * 0.85f, ex + eyeR * 0.9f, eyeY + eyeR * 0.25f)
            }
            canvas.drawPath(arc, strokeInk)
        }

        fun drawSleepingEye(ex: Float) {
            val arc = Path().apply {
                moveTo(ex - eyeR * 0.85f, eyeY)
                quadTo(ex, eyeY + eyeR * 0.65f, ex + eyeR * 0.85f, eyeY)
            }
            canvas.drawPath(arc, strokeInk)
        }

        fun drawStartledEye(ex: Float, isLeft: Boolean) {
            // 經典卡通驚嚇睜大白眼圈 + 縮小驚訝瞳孔 + 挑起小眉毛
            val bigR = eyeR * 1.18f
            canvas.drawCircle(ex, eyeY - unit * 0.008f, bigR, whitePaint)
            canvas.drawCircle(ex, eyeY - unit * 0.008f, bigR, strokeInk)
            canvas.drawCircle(ex, eyeY - unit * 0.008f, eyeR * 0.42f, inkPaint)
            canvas.drawCircle(ex - eyeR * 0.14f, eyeY - eyeR * 0.24f, eyeR * 0.16f, whitePaint)
            // 驚訝微翹小眉毛
            val browY = eyeY - bigR - unit * 0.025f
            val dir = if (isLeft) -1f else 1f
            canvas.drawLine(
                ex - dir * eyeR * 0.65f,
                browY + unit * 0.015f,
                ex + dir * eyeR * 0.55f,
                browY - unit * 0.015f,
                strokeInk
            )
        }

        when (action) {
            WidgetSpriteAction.STARTLED -> {
                drawStartledEye(cx - eyeDx, isLeft = true)
                drawStartledEye(cx + eyeDx, isLeft = false)
            }
            WidgetSpriteAction.HOP_CHEER -> {
                drawHappyArcEye(cx - eyeDx)
                drawHappyArcEye(cx + eyeDx)
            }
            WidgetSpriteAction.PEEK_WAVE -> {
                drawStarryEye(cx - eyeDx)
                drawHappyArcEye(cx + eyeDx)
            }
            WidgetSpriteAction.NAP_CLOUD -> {
                drawSleepingEye(cx - eyeDx)
                drawSleepingEye(cx + eyeDx)
            }
            else -> {
                drawStarryEye(cx - eyeDx)
                drawStarryEye(cx + eyeDx)
            }
        }

        // 可愛小嘴巴（驚嚇小 O 嘴 / 睡著小圓嘴 / 貓咪微笑）
        val mouthY = eyeY + unit * 0.082f
        when (action) {
            WidgetSpriteAction.STARTLED -> {
                val fillBlush = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(palette.blush, 180) }
                val mouthRect = RectF(
                    cx - unit * 0.032f,
                    mouthY - unit * 0.018f,
                    cx + unit * 0.032f,
                    mouthY + unit * 0.056f
                )
                canvas.drawOval(mouthRect, fillBlush)
                canvas.drawOval(mouthRect, strokeInk)
            }
            WidgetSpriteAction.NAP_CLOUD -> {
                canvas.drawCircle(cx, mouthY + unit * 0.01f, unit * 0.022f, strokeInk)
            }
            else -> {
                val mouth = Path().apply {
                    moveTo(cx - unit * 0.045f, mouthY)
                    quadTo(cx, mouthY + unit * 0.055f, cx + unit * 0.045f, mouthY)
                }
                canvas.drawPath(mouth, strokeInk)
            }
        }
    }

    private fun drawActionHands(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        unit: Float,
        action: WidgetSpriteAction,
        palette: Palette
    ) {
        val pawPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.bodyTop }
        val pawStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.bodyOutline
            style = Paint.Style.STROKE
            strokeWidth = (unit * 0.02f).coerceAtLeast(1.4f)
        }
        val pawR = unit * 0.062f

        when (action) {
            WidgetSpriteAction.STARTLED -> {
                // 嚇到雙手往外高舉揮舞
                for (dir in intArrayOf(-1, 1)) {
                    val px = cx + dir * unit * 0.34f
                    val py = cy - unit * 0.13f
                    canvas.drawCircle(px, py, pawR * 1.05f, pawPaint)
                    canvas.drawCircle(px, py, pawR * 1.05f, pawStroke)
                }
            }
            WidgetSpriteAction.HOP_CHEER -> {
                // 雙手高舉歡呼
                for (dir in intArrayOf(-1, 1)) {
                    val px = cx + dir * unit * 0.30f
                    val py = cy - unit * 0.08f
                    canvas.drawCircle(px, py, pawR, pawPaint)
                    canvas.drawCircle(px, py, pawR, pawStroke)
                }
            }
            WidgetSpriteAction.PEEK_WAVE -> {
                // 右手俏皮高舉揮揮手
                val px = cx + unit * 0.31f
                val py = cy - unit * 0.06f
                canvas.drawCircle(px, py, pawR, pawPaint)
                canvas.drawCircle(px, py, pawR, pawStroke)
                val waveLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.sparkleGold
                    style = Paint.Style.STROKE
                    strokeWidth = (unit * 0.022f).coerceAtLeast(1.5f)
                    strokeCap = Paint.Cap.ROUND
                }
                canvas.drawArc(
                    RectF(px + unit * 0.03f, py - unit * 0.10f, px + unit * 0.14f, py + unit * 0.02f),
                    -65f, 95f, false, waveLine
                )
            }
            WidgetSpriteAction.MAGIC_WAND -> {
                // 右手舉起金色星辰魔法棒
                val px = cx + unit * 0.28f
                val py = cy + unit * 0.04f
                val wandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.sparkleGold
                    strokeWidth = (unit * 0.028f).coerceAtLeast(2f)
                    strokeCap = Paint.Cap.ROUND
                }
                val tipX = px + unit * 0.16f
                val tipY = py - unit * 0.20f
                canvas.drawLine(px, py, tipX, tipY, wandPaint)
                drawFourPointStar(canvas, tipX, tipY, unit * 0.085f, palette.sparkleGold)
                canvas.drawCircle(px, py, pawR * 0.9f, pawPaint)
                canvas.drawCircle(px, py, pawR * 0.9f, pawStroke)
            }
            WidgetSpriteAction.CASTLE_PATROL -> {
                // 右手高舉巡邏小旗
                val px = cx + unit * 0.27f
                val py = cy + unit * 0.03f
                val polePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.primary
                    strokeWidth = (unit * 0.024f).coerceAtLeast(1.8f)
                    strokeCap = Paint.Cap.ROUND
                }
                val topY = py - unit * 0.28f
                canvas.drawLine(px + unit * 0.04f, py + unit * 0.06f, px + unit * 0.04f, topY, polePaint)
                val flag = Path().apply {
                    moveTo(px + unit * 0.04f, topY)
                    lineTo(px + unit * 0.21f, topY + unit * 0.055f)
                    lineTo(px + unit * 0.04f, topY + unit * 0.11f)
                    close()
                }
                val flagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.flagColor }
                canvas.drawPath(flag, flagPaint)
                canvas.drawCircle(px, py, pawR * 0.9f, pawPaint)
                canvas.drawCircle(px, py, pawR * 0.9f, pawStroke)
            }
            else -> Unit
        }
    }

    private fun drawActionProps(
        canvas: Canvas,
        spriteX: Float,
        spriteY: Float,
        unit: Float,
        state: DreamWidgetSpriteState,
        palette: Palette
    ) {
        val dir = if (state.facingRight) 1f else -1f
        when (state.action) {
            WidgetSpriteAction.STARTLED -> {
                // 驚嚇卡通特效：頭側亮眼驚嘆號「!」＋放射驚嚇線＋一滴飛出來的藍色小冷汗 💧
                val shockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.flagColor
                    style = Paint.Style.STROKE
                    strokeWidth = (unit * 0.032f).coerceAtLeast(2.2f)
                    strokeCap = Paint.Cap.ROUND
                }
                val exX = spriteX + dir * unit * 0.44f
                val exTopY = spriteY - unit * 0.34f
                // 驚嘆號「!」
                canvas.drawLine(exX, exTopY, exX, exTopY + unit * 0.14f, shockPaint)
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.flagColor }
                canvas.drawCircle(exX, exTopY + unit * 0.20f, (unit * 0.025f).coerceAtLeast(2f), dotPaint)

                // 三條放射狀驚嚇感嘆線
                val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.sparkleGold
                    style = Paint.Style.STROKE
                    strokeWidth = (unit * 0.026f).coerceAtLeast(1.8f)
                    strokeCap = Paint.Cap.ROUND
                }
                val bx = spriteX - dir * unit * 0.38f
                val by = spriteY - unit * 0.28f
                canvas.drawLine(bx, by, bx - dir * unit * 0.09f, by - unit * 0.07f, tickPaint)
                canvas.drawLine(bx - dir * unit * 0.02f, by + unit * 0.08f, bx - dir * unit * 0.12f, by + unit * 0.06f, tickPaint)
                canvas.drawLine(bx + dir * unit * 0.06f, by - unit * 0.06f, bx + dir * unit * 0.04f, by - unit * 0.16f, tickPaint)

                // 飛出來的可愛藍色小冷汗滴
                val dropX = spriteX + dir * unit * 0.34f
                val dropY = spriteY - unit * 0.04f
                val dropR = unit * 0.048f
                val dropPath = Path().apply {
                    moveTo(dropX, dropY - dropR * 1.5f)
                    quadTo(dropX + dropR * 1.1f, dropY + dropR * 0.2f, dropX, dropY + dropR)
                    quadTo(dropX - dropR * 1.1f, dropY + dropR * 0.2f, dropX, dropY - dropR * 1.5f)
                    close()
                }
                val sweatPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF5CC6F2.toInt() }
                canvas.drawPath(dropPath, sweatPaint)
            }
            WidgetSpriteAction.HOP_CHEER -> {
                drawMiniHeart(canvas, spriteX + dir * unit * 0.42f, spriteY - unit * 0.24f, unit * 0.08f, palette.blush)
                drawFourPointStar(canvas, spriteX - dir * unit * 0.40f, spriteY - unit * 0.18f, unit * 0.065f, palette.sparkleGold)
            }
            WidgetSpriteAction.MAGIC_WAND -> {
                // 灑出的星塵魔法弧
                drawFourPointStar(canvas, spriteX + dir * unit * 0.56f, spriteY - unit * 0.24f, unit * 0.065f, palette.sparkleGold)
                drawFourPointStar(canvas, spriteX + dir * unit * 0.68f, spriteY - unit * 0.10f, unit * 0.048f, palette.blush)
                drawFourPointStar(canvas, spriteX + dir * unit * 0.50f, spriteY - unit * 0.36f, unit * 0.045f, palette.wingUpper)
            }
            WidgetSpriteAction.NAP_CLOUD -> {
                val zPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(palette.primary, 185)
                    textSize = unit * 0.16f
                    isFakeBoldText = true
                }
                canvas.drawText("z", spriteX + dir * unit * 0.30f, spriteY - unit * 0.16f, zPaint)
                zPaint.textSize = unit * 0.22f
                canvas.drawText("Z", spriteX + dir * unit * 0.42f, spriteY - unit * 0.28f, zPaint)
            }
            else -> {
                drawFourPointStar(canvas, spriteX + dir * unit * 0.42f, spriteY - unit * 0.22f, unit * 0.055f, palette.sparkleGold)
            }
        }
    }

    private fun drawFluffyCloud(canvas: Canvas, cx: Float, cy: Float, width: Float, palette: Palette) {
        val cloudPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(blendColor(Color.WHITE, palette.primaryContainer, 0.28f), 230)
        }
        val r = width * 0.24f
        canvas.drawCircle(cx - width * 0.26f, cy, r * 0.85f, cloudPaint)
        canvas.drawCircle(cx, cy - r * 0.25f, r * 1.05f, cloudPaint)
        canvas.drawCircle(cx + width * 0.26f, cy, r * 0.85f, cloudPaint)
        canvas.drawRoundRect(
            RectF(cx - width * 0.38f, cy - r * 0.15f, cx + width * 0.38f, cy + r * 0.65f),
            r * 0.5f, r * 0.5f, cloudPaint
        )
    }

    private fun drawSparkleFootprints(
        canvas: Canvas,
        spriteX: Float,
        groundY: Float,
        facingRight: Boolean,
        unit: Float,
        palette: Palette
    ) {
        val trailDir = if (facingRight) -1f else 1f
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 1..3) {
            val px = spriteX + trailDir * (unit * 0.32f + i * unit * 0.17f)
            val py = groundY + if (i % 2 == 0) -3f else 3f
            dotPaint.color = withAlpha(palette.sparkleGold, (190 - i * 42).coerceAtLeast(45))
            canvas.drawCircle(px, py, (unit * 0.038f * (1f - i * 0.15f)).coerceAtLeast(2.2f), dotPaint)
        }
    }

    private fun drawAmbientTrackStars(
        canvas: Canvas,
        widthPx: Int,
        heightPx: Int,
        spriteX: Float,
        palette: Palette
    ) {
        val positions = arrayOf(
            widthPx * 0.10f to heightPx * 0.24f,
            widthPx * 0.34f to heightPx * 0.18f,
            widthPx * 0.66f to heightPx * 0.20f,
            widthPx * 0.90f to heightPx * 0.26f
        )
        val starColor = withAlpha(palette.sparkleGold, 150)
        for ((sx, sy) in positions) {
            if (kotlin.math.abs(sx - spriteX) > heightPx * 0.45f) {
                drawFourPointStar(canvas, sx, sy, heightPx * 0.055f, starColor)
            }
        }
    }

    private fun drawFourPointStar(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val inner = r * 0.28f
        val path = Path().apply {
            moveTo(cx, cy - r)
            quadTo(cx + inner, cy - inner, cx + r, cy)
            quadTo(cx + inner, cy + inner, cx, cy + r)
            quadTo(cx - inner, cy + inner, cx - r, cy)
            quadTo(cx - inner, cy - inner, cx, cy - r)
            close()
        }
        canvas.drawPath(path, paint)
    }

    private fun drawMiniHeart(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val path = Path().apply {
            moveTo(cx, cy + r * 0.85f)
            cubicTo(cx - r * 1.25f, cy + r * 0.10f, cx - r * 0.95f, cy - r * 0.95f, cx, cy - r * 0.25f)
            cubicTo(cx + r * 0.95f, cy - r * 0.95f, cx + r * 1.25f, cy + r * 0.10f, cx, cy + r * 0.85f)
            close()
        }
        canvas.drawPath(path, paint)
    }

    private fun safeColor(context: Context, resId: Int, fallback: Int): Int = try {
        ContextCompat.getColor(context, resId)
    } catch (_: Throwable) {
        fallback
    }

    private fun blendColor(a: Int, b: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val r = (Color.red(a) * inv + Color.red(b) * ratio).toInt().coerceIn(0, 255)
        val g = (Color.green(a) * inv + Color.green(b) * ratio).toInt().coerceIn(0, 255)
        val bl = (Color.blue(a) * inv + Color.blue(b) * ratio).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, bl)
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}
