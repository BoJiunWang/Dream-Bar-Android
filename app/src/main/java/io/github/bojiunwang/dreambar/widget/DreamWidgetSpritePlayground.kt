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
 * 單一小工具尺寸與內容密度的剩餘空間評估引擎：
 * - 若有剩餘空間且使用者在 App 開啟了「圓夢小精靈」，顯示互動小精靈舞台；
 * - 若未開啟小精靈，呼叫端即可依 `shouldExpandContentToFillSpace` 將既有區塊撐滿整個卡片，不留死角空白。
 */
object DreamWidgetSpaceCalculator {

    /**
     * 計算指定尺寸、顯示設定與帳本資料下，是否保有足夠空間給圓夢小精靈互動舞台。
     */
    fun hasExtraSpace(
        sizeBucket: DreamWidgetSizeBucket,
        config: DreamWidgetDisplayConfig,
        snapshot: DreamWidgetSnapshot
    ): Boolean {
        if (!snapshot.hasAnyRecord) return true
        val showAnyKpi = config.showMonthlyDue || config.showRemainingDebt
        val showMilestone = config.showProgressBar || config.showEstimatedPayoff || config.showNextMonthFreed

        return when (sizeBucket) {
            DreamWidgetSizeBucket.COMPACT_2X2 -> {
                var estimatedDp = 0
                if (showAnyKpi) estimatedDp += 48
                if (config.showMonthlyDue && config.showRemainingDebt) estimatedDp += 18
                if (config.showProgressBar) estimatedDp += 18
                if (config.showEstimatedPayoff || config.showNextMonthFreed) estimatedDp += 16
                if (config.showDailyExpenses) estimatedDp += 28
                if (!showAnyKpi && config.showBankSummary) {
                    val rows = snapshot.upcomingBanks.take(2).size.coerceAtLeast(1)
                    estimatedDp += rows * 28
                }
                estimatedDp <= 78
            }

            DreamWidgetSizeBucket.WIDE_4X2 -> {
                var estimatedDp = 0
                if (showAnyKpi) estimatedDp += 52
                if (showMilestone) estimatedDp += 32
                if (config.showDailyExpenses) estimatedDp += 32
                if (config.showBankSummary && (!showAnyKpi || !showMilestone)) {
                    val limit = if (!showAnyKpi) 3 else 2
                    val rows = snapshot.upcomingBanks.take(limit).size.coerceAtLeast(1)
                    estimatedDp += rows * 26
                }
                estimatedDp <= 68
            }

            DreamWidgetSizeBucket.EXPANDED_4X4 -> {
                var estimatedDp = 0
                if (showAnyKpi) estimatedDp += 60
                if (showMilestone) {
                    estimatedDp += if (config.showNextMonthFreed) 72 else 52
                }
                if (config.showDailyExpenses) estimatedDp += 38
                if (config.showBankSummary) {
                    val limit = expandedBankLimit(
                        showAnyKpi = showAnyKpi,
                        showMilestone = showMilestone,
                        fillWithoutSprite = false
                    )
                    val rows = snapshot.upcomingBanks.take(limit).size
                    estimatedDp += 22 + if (rows == 0) 20 else rows * 44
                }
                estimatedDp <= 182
            }
        }
    }

    /**
     * 判斷是否顯示小精靈互動舞台（必須同時滿足：使用者已啟用小精靈 + 該尺寸目前有剩餘空間）。
     */
    fun shouldShowSpritePlayground(
        sizeBucket: DreamWidgetSizeBucket,
        config: DreamWidgetDisplayConfig,
        snapshot: DreamWidgetSnapshot,
        dreamSpriteEnabled: Boolean
    ): Boolean = dreamSpriteEnabled && hasExtraSpace(sizeBucket, config, snapshot)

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
