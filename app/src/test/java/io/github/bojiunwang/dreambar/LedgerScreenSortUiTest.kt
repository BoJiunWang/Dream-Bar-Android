package io.github.bojiunwang.dreambar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.LedgerSortOption
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.screens.LedgerScreen
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.viewmodel.LedgerFilterState
import io.github.bojiunwang.dreambar.ui.viewmodel.LedgerUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 檔案層級：Test / 夢想清單共用單列篩選與排序操作列 Compose UI 回歸測試
 * 套用模式：Robolectric + Jetpack Compose UI Test
 *
 * 為什麼這樣設計（Why）：
 * 1. 驗證 `LedgerScreen` 套用共用 `ExpressiveFilterSortBar` 後，右側固定排序圖示鈕於有資料時正常顯示、
 *    點擊可展開全部 5 個選項並正確暴露原生 `SelectableDropdownMenuItem` 的 `selected` 無障礙語意。
 * 2. 驗證非預設排序時下方顯示 `ledger_active_sort_label`，切回預設（`REMAINING_ASC`）時自動收合隱藏。
 * 3. 驗證無分期項目時排序圖示鈕自動水平收合不顯示，維持空狀態版面清爽。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rTW-w412dp-h915dp")
class LedgerScreenSortUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun ledgerScreen_sharedFilterSortBarTogglesSelectionAndActiveLabel() {
        val sampleItems = listOf(
            InstallmentItem(
                id = "inst_1",
                itemName = "MacBook Pro",
                bankName = "玉山銀行",
                totalAmount = 60000L,
                totalPeriods = 12,
                remainingPeriods = 3,
                amountPerPeriod = 5000L,
                billingDay = 15,
                purchaseDate = "2026-01-10",
                category = "ELECTRONICS"
            ),
            InstallmentItem(
                id = "inst_2",
                itemName = "日本旅遊",
                bankName = "國泰世華",
                totalAmount = 24000L,
                totalPeriods = 6,
                remainingPeriods = 4,
                amountPerPeriod = 4000L,
                billingDay = 20,
                purchaseDate = "2026-03-01",
                category = "TRAVEL"
            )
        )

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                var sortOption by remember { mutableStateOf(LedgerSortOption.REMAINING_ASC) }
                LedgerScreen(
                    uiState = LedgerUiState(
                        installments = sampleItems,
                        filteredInstallments = sampleItems,
                        filters = LedgerFilterState(sortOption = sortOption)
                    ),
                    isEnglish = false,
                    onSearchChange = {},
                    onBankFilterChange = {},
                    onStatusFilterChange = {},
                    onSortChange = { sortOption = it },
                    onAdjustPeriod = { _, _ -> },
                    onEditItem = {},
                    onShareItemCard = {},
                    onDeleteItem = {}
                )
            }
        }
        composeRule.waitForIdle()

        // 預設排序（REMAINING_ASC）不顯示非預設排序提示
        composeRule.onNodeWithTag("ledger_sort_button").assertIsDisplayed()
        composeRule.onNodeWithTag("ledger_active_sort_label").assertDoesNotExist()

        // 展開排序選單並驗證原生 SelectableDropdownMenuItem 無障礙選取狀態
        composeRule.onNodeWithTag("ledger_sort_button").performClick()
        composeRule.waitForIdle()
        LedgerSortOption.entries.forEach { option ->
            composeRule.onNodeWithTag("ledger_sort_option_${option.name.lowercase()}").assertIsDisplayed()
        }
        composeRule.onNodeWithTag("ledger_sort_option_remaining_asc").assertIsSelected()
        composeRule.onNodeWithTag("ledger_sort_option_monthly_desc").assertIsNotSelected()

        // 切換為每期投入高到低後顯示目前排序提示，再次展開時確認選取狀態已更新
        composeRule.onNodeWithTag("ledger_sort_option_monthly_desc").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ledger_active_sort_label").assertIsDisplayed()

        composeRule.onNodeWithTag("ledger_sort_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ledger_sort_option_monthly_desc").assertIsSelected()
        composeRule.onNodeWithTag("ledger_sort_option_remaining_asc").assertIsNotSelected()

        // 切回預設排序後隱藏提示列
        composeRule.onNodeWithTag("ledger_sort_option_remaining_asc").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ledger_active_sort_label").assertDoesNotExist()
    }

    @Test
    fun ledgerScreen_hidesSortButtonWhenListIsEmpty() {
        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                LedgerScreen(
                    uiState = LedgerUiState(
                        installments = emptyList(),
                        filteredInstallments = emptyList()
                    ),
                    isEnglish = false,
                    onSearchChange = {},
                    onBankFilterChange = {},
                    onStatusFilterChange = {},
                    onSortChange = {},
                    onAdjustPeriod = { _, _ -> },
                    onEditItem = {},
                    onShareItemCard = {},
                    onDeleteItem = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ledger_sort_button").assertDoesNotExist()
    }
}
