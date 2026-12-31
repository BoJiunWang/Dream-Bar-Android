package io.github.bojiunwang.dreambar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import io.github.bojiunwang.dreambar.domain.engine.CharityDonationEngine
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.CharityDonationStatus
import io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.CharitySortOption
import io.github.bojiunwang.dreambar.domain.model.CharityStatusFilter
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.screens.CharityScreen
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * 檔案層級：Test / 愛心公益清單排序下拉選單與重排 Compose UI 回歸測試
 * 套用模式：Robolectric + Jetpack Compose UI Test
 *
 * 為什麼這樣設計（Why）：
 * 1. 驗證愛心公益頁於有資料時顯示 M3 Expressive 排序按鈕，點擊可展開全部 5 種排序選項。
 * 2. 驗證切換「單次金額由高到低」後卡片位置實際跨狀態重排，並顯示目前排序提示文字；切回預設時自動隱藏提示。
 * 3. 驗證無捐款紀錄時排序列自動收合不顯示，維持空狀態版面清爽。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rTW-w412dp-h915dp")
class CharityScreenSortUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun charityScreen_sortMenuReordersCardsGloballyAndUpdatesActiveLabel() {
        val portfolio = CharityDonationEngine.calculatePortfolio(
            donations = listOf(
                CharityDonation(
                    id = "active_small",
                    organizationName = "家扶基金會",
                    kind = CharityDonationKind.RECURRING,
                    frequency = CharityDonationFrequency.MONTHLY,
                    amount = 600L,
                    startDate = "2026-01-10",
                    deductionDay = 15,
                    status = CharityDonationStatus.ACTIVE,
                    paymentMethod = CharityPaymentMethod.CREDIT_CARD
                ),
                CharityDonation(
                    id = "onetime_large",
                    organizationName = "創世基金會",
                    kind = CharityDonationKind.ONE_TIME,
                    frequency = CharityDonationFrequency.ONE_TIME,
                    amount = 8000L,
                    startDate = "2026-04-05",
                    status = CharityDonationStatus.COMPLETED,
                    paymentMethod = CharityPaymentMethod.BANK_TRANSFER
                )
            ),
            selectedYear = 2026,
            referenceDate = LocalDate.of(2026, 4, 10)
        )

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                var sortOption by remember { mutableStateOf(CharitySortOption.DEFAULT) }
                CharityScreen(
                    portfolio = portfolio,
                    selectedFilter = CharityStatusFilter.ALL,
                    onFilterChange = {},
                    selectedSortOption = sortOption,
                    onSortOptionChange = { sortOption = it },
                    onAddDonation = {},
                    onEditDonation = {},
                    onAdjustAmount = {},
                    onTogglePause = {},
                    onDeleteDonation = {}
                )
            }
        }
        composeRule.waitForIdle()

        // 預設排序下：進行中常態（active_small）排在單筆大額（onetime_large）上方，且不顯示非預設提示
        composeRule.onNodeWithTag("charity_sort_button").assertIsDisplayed()
        composeRule.onNodeWithTag("charity_active_sort_label").assertDoesNotExist()
        val defaultActiveTop = composeRule.onNodeWithTag("charity_item_card_active_small").getBoundsInRoot().top
        val defaultOneTimeTop = composeRule.onNodeWithTag("charity_item_card_onetime_large").getBoundsInRoot().top
        assertTrue(
            "預設排序應讓進行中常態排於單筆上方（active=$defaultActiveTop, oneTime=$defaultOneTimeTop）",
            defaultActiveTop < defaultOneTimeTop
        )

        // 展開排序選單並驗證原生 SelectableDropdownMenuItem 無障礙選取狀態
        composeRule.onNodeWithTag("charity_sort_button").performClick()
        composeRule.waitForIdle()
        CharitySortOption.entries.forEach { option ->
            composeRule.onNodeWithTag("charity_sort_option_${option.name.lowercase()}").assertIsDisplayed()
        }
        composeRule.onNodeWithTag("charity_sort_option_default").assertIsSelected()
        composeRule.onNodeWithTag("charity_sort_option_amount_desc").assertIsNotSelected()
        composeRule.onNodeWithTag("charity_sort_option_amount_desc").performClick()
        composeRule.waitForIdle()

        // 切換後單筆大額（NT$8,000）跨狀態排到進行中小額（NT$600）上方，且顯示目前排序標籤
        composeRule.onNodeWithTag("charity_active_sort_label").assertIsDisplayed()
        val sortedActiveTop = composeRule.onNodeWithTag("charity_item_card_active_small").getBoundsInRoot().top
        val sortedOneTimeTop = composeRule.onNodeWithTag("charity_item_card_onetime_large").getBoundsInRoot().top
        assertTrue(
            "依金額高到低應讓 8,000 單筆排於 600 常態上方（oneTime=$sortedOneTimeTop, active=$sortedActiveTop）",
            sortedOneTimeTop < sortedActiveTop
        )

        // 切回預設排序後恢復原順序並隱藏非預設提示
        composeRule.onNodeWithTag("charity_sort_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("charity_sort_option_amount_desc").assertIsSelected()
        composeRule.onNodeWithTag("charity_sort_option_default").assertIsNotSelected()
        composeRule.onNodeWithTag("charity_sort_option_default").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("charity_active_sort_label").assertDoesNotExist()
    }

    @Test
    fun charityScreen_hidesSortButtonWhenPortfolioIsEmpty() {
        val emptyPortfolio = CharityDonationEngine.calculatePortfolio(
            donations = emptyList(),
            selectedYear = 2026,
            referenceDate = LocalDate.of(2026, 4, 10)
        )

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                CharityScreen(
                    portfolio = emptyPortfolio,
                    selectedFilter = CharityStatusFilter.ALL,
                    onFilterChange = {},
                    selectedSortOption = CharitySortOption.DEFAULT,
                    onSortOptionChange = {},
                    onAddDonation = {},
                    onEditDonation = {},
                    onAdjustAmount = {},
                    onTogglePause = {},
                    onDeleteDonation = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("charity_empty_state_card").assertIsDisplayed()
        composeRule.onNodeWithTag("charity_sort_button").assertDoesNotExist()
    }
}
