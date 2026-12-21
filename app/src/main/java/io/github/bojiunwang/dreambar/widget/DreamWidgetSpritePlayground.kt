package io.github.bojiunwang.dreambar.widget

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.SpriteMood

/**
 * 檔案層級：Widget / 桌面小工具小精靈互動舞台與剩餘空間判斷引擎
 * 套用模式：State Pattern + Pure Domain Policy（純函式空間偵測與動作狀態轉移）
 *
 * 為什麼這樣設計（Why）：
 * 1. 將「小工具在 2×2／4×2／4×4 各尺寸下是否有剩餘空間」抽成純 Kotlin 規則引擎
 *    （`DreamWidgetSpaceCalculator`），讓 Glance 桌面小工具與 `DreamWidgetConfigActivity`
 *    即時預覽共享完全一致的空間判定與填滿邏輯，並可透過單元測試精準驗證每種開關組合。
 * 2. 由於 Android `RemoteViews`（Glance）無法執行無限影格動畫，改採「5 條跑道位置 × 6 種互動小動作」
 *    的狀態機（`DreamWidgetSpriteState`）：使用者每次點擊小精靈舞台或小工具自動刷新時，
 *    小精靈就會真正跑到不同位置並做出揮手、跳躍打氣、揮魔法棒、雲朵打盹或巡邏等可愛動作與互動對話。
 */
enum class DreamWidgetSizeBucket {
    COMPACT_2X2,
    WIDE_4X2,
    EXPANDED_4X4
}

/**
 * 桌面小工具小精靈可執行的 6 種可愛互動小動作。
 */
enum class WidgetSpriteAction(
    @param:StringRes val bubbleRes: Int,
    val previewMood: SpriteMood
) {
    /** 悠閒在跑道上散步並留下星光小腳印 */
    STROLL(R.string.widget_sprite_bubble_stroll, SpriteMood.IDLE),

    /** 開心彈跳舉手為你的圓夢進度打氣 */
    HOP_CHEER(R.string.widget_sprite_bubble_hop_cheer, SpriteMood.HAPPY),

    /** 俏皮歪頭眨眼對你揮揮手 */
    PEEK_WAVE(R.string.widget_sprite_bubble_peek_wave, SpriteMood.HAPPY),

    /** 揮動金色星辰魔法棒灑出好運星塵 */
    MAGIC_WAND(R.string.widget_sprite_bubble_magic_wand, SpriteMood.THINKING),

    /** 窩在蓬鬆小雲朵上打盹充電 */
    NAP_CLOUD(R.string.widget_sprite_bubble_nap_cloud, SpriteMood.GENTLE_CARE),

    /** 舉起童話城堡小旗幟巡邏帳單 */
    CASTLE_PATROL(R.string.widget_sprite_bubble_castle_patrol, SpriteMood.IDLE),

    /** 被直接點到時嚇一跳跳起來（O_O 驚嚇大眼＋驚嘆號＋冷汗） */
    STARTLED(R.string.widget_sprite_bubble_startled, SpriteMood.HAPPY);

    companion object {
        /** 自動巡邏時使用的平和日常動作（避免沒被戳到就自己嚇自己） */
        private val AUTONOMOUS_ACTIONS = listOf(
            STROLL,
            HOP_CHEER,
            PEEK_WAVE,
            MAGIC_WAND,
            NAP_CLOUD,
            CASTLE_PATROL
        )

        fun fromIndex(index: Int): WidgetSpriteAction {
            val all = entries
            return all[((index % all.size) + all.size) % all.size]
        }

        fun autonomousFromIndex(index: Int): WidgetSpriteAction {
            val size = AUTONOMOUS_ACTIONS.size
            return AUTONOMOUS_ACTIONS[((index % size) + size) % size]
        }
    }
}

/**
 * 每張小工具獨立記錄的小精靈舞台位置與互動動作狀態。
 *
 * @property action 目前執行的互動小動作
 * @property laneIndex 舞台橫向跑道索引（0 = 最左 .. 4 = 最右）
 * @property facingRight 面向方向（向右跑時朝右、向左跑時朝左）
 * @property pokeCount 累計互動次數（用來驅動自然不重複的跑位與動作循環）
 */
@Immutable
data class DreamWidgetSpriteState(
    val action: WidgetSpriteAction = WidgetSpriteAction.PEEK_WAVE,
    val laneIndex: Int = 2,
    val facingRight: Boolean = true,
    val pokeCount: Int = 0
) {
    /**
     * 回傳小精靈目前所在的左（0）／中（1）／右（2）點擊區域。
     */
    fun currentZone(): Int = when {
        laneIndex <= 1 -> ZONE_LEFT
        laneIndex == 2 -> ZONE_CENTER
        else -> ZONE_RIGHT
    }

    /**
     * 使用者點擊小精靈舞台（無指定區域）時：
     * 先展現可愛的「被點到嚇一跳」反應，再於下次互動時活潑跑開並切換新動作。
     */
    fun nextAfterPoke(): DreamWidgetSpriteState {
        val nextCount = pokeCount + 1
        // 採用質數步進在 5 條跑道間穿梭，視覺上像小精靈活潑來回跑動且絕不原地踏步
        val step = if (nextCount % 3 == 0) 3 else 2
        val nextLane = (laneIndex + step) % LANE_COUNT
        val nextAction = if (action != WidgetSpriteAction.STARTLED && nextCount % 2 == 1) {
            WidgetSpriteAction.STARTLED
        } else {
            val candidate = WidgetSpriteAction.autonomousFromIndex(action.ordinal + 1 + (nextCount % 2))
            if (candidate == action) WidgetSpriteAction.autonomousFromIndex(action.ordinal + 1) else candidate
        }
        return DreamWidgetSpriteState(
            action = nextAction,
            laneIndex = nextLane,
            facingRight = nextLane >= laneIndex,
            pokeCount = nextCount
        )
    }

    /**
     * 當使用者點擊小精靈舞台（左／中／右）時，無論小精靈原本正在哪一幀散步，
     * 都立即於點擊區域展現可愛的「被點到的驚嚇感」（`STARTLED`）！
     */
    fun nextAfterStartleTap(targetZone: Int?): DreamWidgetSpriteState {
        val nextCount = pokeCount + 1
        val targetLane = when (targetZone?.coerceIn(ZONE_LEFT, ZONE_RIGHT)) {
            ZONE_LEFT -> 1
            ZONE_CENTER -> 2
            ZONE_RIGHT -> 3
            else -> laneIndex
        }
        return DreamWidgetSpriteState(
            action = WidgetSpriteAction.STARTLED,
            laneIndex = targetLane,
            facingRight = !facingRight,
            pokeCount = nextCount
        )
    }

    /**
     * 驚嚇反應結束（約 1.8 秒後）自動平復心情，切回自主巡邏狀態並輪換下一組舞台散步動作。
     */
    fun recoverFromStartle(): DreamWidgetSpriteState {
        val calmAction = WidgetSpriteAction.autonomousFromIndex(pokeCount)
        return copy(
            action = calmAction,
            facingRight = laneIndex <= 2
        )
    }

    /**
     * 依使用者點擊舞台的左／中／右區域（0 = 左、1 = 中、2 = 右）讓小精靈回應：
     * - 直接戳到小精靈所在的區域（Direct Hit）：立即觸發 `STARTLED`（嚇一跳彈起來＋驚嘆號＋冷汗）！
     *   若已經處於驚嚇態再戳一次，則害羞小跳步移開並換可愛表情，讓連續戳戳充滿互動感。
     * - 點在空白區域：小精靈轉身朝向點擊處奔過去並展現新動作，全程留在桌面絕不開啟 App。
     */
    fun nextAfterZoneTap(targetZone: Int): DreamWidgetSpriteState {
        val safeZone = targetZone.coerceIn(ZONE_LEFT, ZONE_RIGHT)
        val nextCount = pokeCount + 1
        val hitSpriteDirectly = safeZone == currentZone()

        // 直接戳到小精靈本尊且目前尚未驚嚇：原地嚇一跳彈起來！
        if (hitSpriteDirectly && action != WidgetSpriteAction.STARTLED) {
            return DreamWidgetSpriteState(
                action = WidgetSpriteAction.STARTLED,
                laneIndex = laneIndex,
                facingRight = !facingRight,
                pokeCount = nextCount
            )
        }

        val nextLane = when (safeZone) {
            ZONE_LEFT -> when (laneIndex) {
                0 -> 1
                1 -> 0
                else -> if (nextCount % 2 == 0) 0 else 1
            }
            ZONE_CENTER -> 2
            else -> when (laneIndex) {
                4 -> 3
                3 -> 4
                else -> if (nextCount % 2 == 0) 4 else 3
            }
        }
        val nextFacing = when {
            nextLane > laneIndex -> true
            nextLane < laneIndex -> false
            else -> !facingRight
        }
        val preferredAction = when (safeZone) {
            ZONE_LEFT -> listOf(
                WidgetSpriteAction.STROLL,
                WidgetSpriteAction.PEEK_WAVE,
                WidgetSpriteAction.NAP_CLOUD,
                WidgetSpriteAction.MAGIC_WAND
            )
            ZONE_CENTER -> listOf(
                WidgetSpriteAction.HOP_CHEER,
                WidgetSpriteAction.MAGIC_WAND,
                WidgetSpriteAction.PEEK_WAVE,
                WidgetSpriteAction.NAP_CLOUD
            )
            else -> listOf(
                WidgetSpriteAction.CASTLE_PATROL,
                WidgetSpriteAction.HOP_CHEER,
                WidgetSpriteAction.STROLL,
                WidgetSpriteAction.PEEK_WAVE
            )
        }
        val candidate = preferredAction[nextCount % preferredAction.size]
        val safeAction = if (candidate == action) {
            preferredAction[(nextCount + 1) % preferredAction.size]
        } else {
            candidate
        }
        return DreamWidgetSpriteState(
            action = safeAction,
            laneIndex = nextLane,
            facingRight = nextFacing,
            pokeCount = nextCount
        )
    }

    /**
     * 小工具自動刷新或帳本異動更新時，讓小精靈自然在舞台上悠閒換個位置與平和日常動作。
     */
    fun nextAutonomousWander(seed: Long): DreamWidgetSpriteState {
        val positiveSeed = (seed and 0x7FFF_FFFFL).toInt()
        var nextLane = positiveSeed % LANE_COUNT
        if (nextLane == laneIndex) {
            nextLane = (laneIndex + 1) % LANE_COUNT
        }
        val nextAction = WidgetSpriteAction.autonomousFromIndex((positiveSeed / 7) + action.ordinal + 1)
        return copy(
            action = nextAction,
            laneIndex = nextLane,
            facingRight = nextLane >= laneIndex
        )
    }

    /**
     * 依目前帳本快照挑選最適合的互動氣泡文字資源：
     * 已全數圓夢時優先慶祝，其餘情況顯示當前動作對應的俏皮台詞。
     */
    @StringRes
    fun resolveBubbleRes(snapshot: DreamWidgetSnapshot): Int = when {
        !snapshot.hasAnyRecord -> R.string.widget_sprite_bubble_empty
        snapshot.isAllPaidOff && pokeCount % 2 == 0 -> R.string.widget_sprite_bubble_all_clear
        else -> action.bubbleRes
    }

    companion object {
        const val LANE_COUNT = 5
        const val ZONE_LEFT = 0
        const val ZONE_CENTER = 1
        const val ZONE_RIGHT = 2
        val DEFAULT = DreamWidgetSpriteState()
    }
}

/**
 * 單一小工具尺寸、實際高度與內容密度的剩餘空間評估引擎：
 * - 結合實際小工具高度（`widgetHeightDp`）與各區塊實測高度，唯有在扣除所有已啟用區塊後，
 *   仍保留足以同時完整顯示「對話氣泡＋小精靈角色＋虛線跑道互動區」的垂直空間時，才顯示小精靈互動舞台；
 * - 若在目前尺寸下僅能壓縮成狹窄對話條（看不到小精靈也無法有效互動）或使用者關閉小精靈，
 *   則自動隱藏小精靈並由既有區塊自然延展填滿，徹底避免多餘裁切條。
 */
object DreamWidgetSpaceCalculator {

    private const val DEFAULT_HEIGHT_COMPACT_2X2_DP = 196f
    private const val DEFAULT_HEIGHT_WIDE_4X2_DP = 196f
    private const val DEFAULT_HEIGHT_EXPANDED_4X4_DP = 360f
    private const val EXPANDED_TALL_BALANCED_THRESHOLD_DP = 270f

    /**
     * 各尺寸下完整顯示小精靈互動舞台（含上方間距、卡片內距、對話氣泡與可點擊的小精靈跑道）
     * 所需的最小垂直高度（dp）。低於此門檻會壓扁跑道只剩文字條，因此直接隱藏。
     */
    fun minSpritePlaygroundHeightDp(sizeBucket: DreamWidgetSizeBucket): Float = when (sizeBucket) {
        // 4dp 上間距 + 8dp 內距 + 16dp 氣泡 + 2dp 間隙 + 34dp 精靈跑道
        DreamWidgetSizeBucket.COMPACT_2X2 -> 64f
        // 6dp 上間距 + 12dp 內距 + 18dp 氣泡 + 2dp 間隙 + 36dp 精靈跑道
        DreamWidgetSizeBucket.WIDE_4X2 -> 74f
        // 8dp 上間距 + 12dp 內距 + 18dp 氣泡 + 2dp 間隙 + 44dp 精靈跑道
        DreamWidgetSizeBucket.EXPANDED_4X4 -> 84f
    }

    /**
     * 預估指定尺寸、實際高度與內容設定下，扣除所有內容卡片後可供小精靈互動舞台使用的剩餘高度（dp）。
     */
    fun estimatedRemainingSpaceForSpriteDp(
        sizeBucket: DreamWidgetSizeBucket,
        config: DreamWidgetDisplayConfig,
        snapshot: DreamWidgetSnapshot,
        widgetHeightDp: Float? = null
    ): Float {
        val effectiveHeightDp = (widgetHeightDp?.takeIf { it > 0f } ?: when (sizeBucket) {
            DreamWidgetSizeBucket.COMPACT_2X2 -> DEFAULT_HEIGHT_COMPACT_2X2_DP
            DreamWidgetSizeBucket.WIDE_4X2 -> DEFAULT_HEIGHT_WIDE_4X2_DP
            DreamWidgetSizeBucket.EXPANDED_4X4 -> DEFAULT_HEIGHT_EXPANDED_4X4_DP
        })

        if (!snapshot.hasAnyRecord) {
            // 空狀態僅有標題列與單一引導卡片，檢查剩餘高度仍須足以容納完整小精靈跑道
            val emptyUsedDp = when (sizeBucket) {
                DreamWidgetSizeBucket.COMPACT_2X2 -> 112f
                DreamWidgetSizeBucket.WIDE_4X2 -> 120f
                DreamWidgetSizeBucket.EXPANDED_4X4 ->
                    if (effectiveHeightDp >= EXPANDED_TALL_BALANCED_THRESHOLD_DP) 130f else 122f
            }
            return effectiveHeightDp - emptyUsedDp
        }

        val showAnyKpi = config.showMonthlyDue || config.showRemainingDebt
        val showMilestone = config.showProgressBar || config.showEstimatedPayoff || config.showNextMonthFreed

        val estimatedUsedDp = when (sizeBucket) {
            DreamWidgetSizeBucket.COMPACT_2X2 -> {
                // 外框上下內距 24dp + 精簡標題列 28dp + 標題下方間距 8dp
                var usedDp = 60f
                if (showAnyKpi) usedDp += 52f
                if (config.showMonthlyDue && config.showRemainingDebt) usedDp += 18f
                if (config.showProgressBar) usedDp += 26f
                if (config.showEstimatedPayoff || config.showNextMonthFreed) usedDp += 16f
                if (!showAnyKpi && config.showBankSummary) {
                    val rows = snapshot.upcomingBanks.take(2).size.coerceAtLeast(1)
                    usedDp += 4f + rows * 28f
                }
                if (config.showDailyExpenses) usedDp += 42f
                usedDp
            }

            DreamWidgetSizeBucket.WIDE_4X2 -> {
                // 外框上下內距 24dp + 寬幅兩行標題列 32dp + 標題下方間距 8dp
                var usedDp = 64f
                if (showAnyKpi) usedDp += 56f
                if (showMilestone) {
                    // 對應 WidgetProgressMilestoneStrip 改為「標題列＋滿寬進度條（必要時第 3 行下月自由預算）」的實測高度
                    val milestoneHeightDp = when {
                        config.showProgressBar && config.showEstimatedPayoff && config.showNextMonthFreed &&
                            (!showAnyKpi || !config.showDailyExpenses) -> 56f
                        config.showProgressBar -> 42f
                        else -> 30f
                    }
                    usedDp += (if (showAnyKpi) 8f else 0f) + milestoneHeightDp
                }
                if (config.showBankSummary && (!showAnyKpi || !showMilestone)) {
                    val limit = if (!showAnyKpi) 3 else 2
                    val rows = snapshot.upcomingBanks.take(limit).size.coerceAtLeast(1)
                    usedDp += 8f + rows * 28f
                }
                if (config.showDailyExpenses) usedDp += 52f
                usedDp
            }

            DreamWidgetSizeBucket.EXPANDED_4X4 -> {
                val isTallBalanced = effectiveHeightDp >= EXPANDED_TALL_BALANCED_THRESHOLD_DP
                val chromeDp = if (isTallBalanced) 74f else 66f
                val sectionGapDp = if (isTallBalanced) 10f else 8f
                var contentDp = 0f
                var sectionCount = 0

                if (showAnyKpi) {
                    contentDp += 60f
                    sectionCount++
                }
                if (showMilestone) {
                    contentDp += if (config.showNextMonthFreed) 76f else 52f
                    sectionCount++
                }
                if (config.showDailyExpenses) {
                    contentDp += 52f
                    sectionCount++
                }
                if (config.showBankSummary) {
                    val limit = expandedBankLimit(
                        showAnyKpi = showAnyKpi,
                        showMilestone = showMilestone,
                        fillWithoutSprite = false
                    )
                    val rows = snapshot.upcomingBanks.take(limit).size
                    contentDp += 22f + if (rows == 0) 20f else rows * 44f
                    sectionCount++
                }
                val gapsDp = (sectionCount - 1).coerceAtLeast(0) * sectionGapDp
                chromeDp + contentDp + gapsDp
            }
        }
        return effectiveHeightDp - estimatedUsedDp
    }

    /**
     * 計算指定尺寸、實際高度、顯示設定與帳本資料下，是否保有足夠空間完整呈現圓夢小精靈互動舞台。
     */
    fun hasExtraSpace(
        sizeBucket: DreamWidgetSizeBucket,
        config: DreamWidgetDisplayConfig,
        snapshot: DreamWidgetSnapshot,
        widgetHeightDp: Float? = null
    ): Boolean = estimatedRemainingSpaceForSpriteDp(
        sizeBucket = sizeBucket,
        config = config,
        snapshot = snapshot,
        widgetHeightDp = widgetHeightDp
    ) >= minSpritePlaygroundHeightDp(sizeBucket)

    /**
     * 判斷是否顯示小精靈互動舞台（必須同時滿足：使用者已啟用小精靈 + 目前尺寸與實際高度保有足夠互動空間）。
     */
    fun shouldShowSpritePlayground(
        sizeBucket: DreamWidgetSizeBucket,
        config: DreamWidgetDisplayConfig,
        snapshot: DreamWidgetSnapshot,
        dreamSpriteEnabled: Boolean,
        widgetHeightDp: Float? = null
    ): Boolean = dreamSpriteEnabled && hasExtraSpace(
        sizeBucket = sizeBucket,
        config = config,
        snapshot = snapshot,
        widgetHeightDp = widgetHeightDp
    )

    /**
     * 計算 4×4 尺寸下近期銀行帳單列上限：
     * 當未開啟小精靈（需把空間填滿）且上方 KPI／進度卡關閉時，自動放寬顯示筆數以充分善用版面。
     */
    fun expandedBankLimit(
        showAnyKpi: Boolean,
        showMilestone: Boolean,
        fillWithoutSprite: Boolean
    ): Int = when {
        !showAnyKpi && !showMilestone -> if (fillWithoutSprite) 6 else 4
        !showAnyKpi || !showMilestone -> if (fillWithoutSprite) 5 else 3
        else -> if (fillWithoutSprite) 4 else 3
    }
}
