package io.github.bojiunwang.dreambar.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.CharityDonationEngine
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationComputedItem
import io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.CharityDonationStatus
import io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.CharityPortfolioSummary
import io.github.bojiunwang.dreambar.domain.model.CharitySortOption
import io.github.bojiunwang.dreambar.domain.model.CharityStatusFilter
import io.github.bojiunwang.dreambar.ui.components.ExpressiveBadge
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButton
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButtonSize
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButtonVariant
import io.github.bojiunwang.dreambar.ui.components.ExpressiveCard
import io.github.bojiunwang.dreambar.ui.components.ExpressiveFilterSortBar
import io.github.bojiunwang.dreambar.ui.components.ExpressiveHeroBadge
import io.github.bojiunwang.dreambar.ui.components.ExpressiveHeroCard
import io.github.bojiunwang.dreambar.ui.components.ExpressiveInlineDeleteAction
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSurfacePanel
import io.github.bojiunwang.dreambar.ui.components.charityPaymentMethodLabel
import io.github.bojiunwang.dreambar.ui.components.charityScheduleFrequencyDisplay
import io.github.bojiunwang.dreambar.ui.components.expressiveHeroSubPanelColor
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 檔案層級：UI / 愛心公益獨立分頁畫面（CharityScreen - M3 Expressive 版本）
 * 套用模式：Stateless Composite Screen（State Hoisting + Pure Frost White M3 Expressive Tokens）
 *
 * 為什麼這樣設計（Why）：
 * 1. 將愛心公益與負債分期完全區隔，以冰藍（tertiaryContainer）與溫潤卡片層次呈現「累積行善總額」、
 *    「連續行善月數徽章」、「本月扣款與進行中筆數」與「各公益單位卡片」。
 * 2. 篩選與排序操作列複用共用單列元件 `ExpressiveFilterSortBar`（左側 `ExpressiveConnectedButtonGroup`、右側固定
 *    `ExpressiveSortIconButton` 與官方 `SelectableDropdownMenuItem`），搭配 `LazyColumn` `Modifier.animateItem()` 物理重排；
 *    排序規則委派給 `CharityDonationEngine.sortPortfolioItems` 純函式，與夢想清單維持完全一致的視覺與操作手感。
 * 3. 所有互動元件皆使用官方 M3 Expressive 元件與 `Modifier.testTag(...)`，確保無障礙最小 48dp 觸控面積與雙語零硬編碼。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CharityScreen(
    portfolio: CharityPortfolioSummary,
    selectedFilter: CharityStatusFilter,
    onFilterChange: (CharityStatusFilter) -> Unit,
    selectedSortOption: CharitySortOption = CharitySortOption.DEFAULT,
    onSortOptionChange: (CharitySortOption) -> Unit = {},
    onAddDonation: (CharityDonationKind) -> Unit,
    onEditDonation: (CharityDonation) -> Unit,
    onAdjustAmount: (CharityDonation) -> Unit,
    onTogglePause: (CharityDonation) -> Unit,
    onDeleteDonation: (CharityDonation) -> Unit,
    modifier: Modifier = Modifier
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }

    // 先依狀態晶片篩選，再交由領域引擎執行純函式穩定排序
    val displayedItems = remember(portfolio.items, selectedFilter, selectedSortOption) {
        val filtered = when (selectedFilter) {
            CharityStatusFilter.ALL -> portfolio.items
            CharityStatusFilter.ACTIVE_RECURRING -> portfolio.items.filter {
                it.donation.kind == CharityDonationKind.RECURRING && it.donation.status == CharityDonationStatus.ACTIVE
            }
            CharityStatusFilter.PAUSED_RECURRING -> portfolio.items.filter {
                it.donation.kind == CharityDonationKind.RECURRING && it.donation.status == CharityDonationStatus.PAUSED
            }
            CharityStatusFilter.ONE_TIME -> portfolio.items.filter {
                it.donation.kind == CharityDonationKind.ONE_TIME
            }
        }
        CharityDonationEngine.sortPortfolioItems(filtered, selectedSortOption)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. M3 Expressive 愛心主視覺卡（累積總額 + 連續月數 + 本月扣款與進行中筆數）
            item(key = "charity_hero") {
                CharityHeroCard(
                    portfolio = portfolio,
                    numFmt = numFmt
                )
            }

            // 2. 共用單列「狀態篩選＋排序」操作列（節省垂直空間，與夢想清單完全統一樣式）
            item(key = "charity_filters") {
                ExpressiveFilterSortBar(
                    filterItems = CharityStatusFilter.entries,
                    selectedFilter = selectedFilter,
                    onFilterSelected = onFilterChange,
                    filterLabelProvider = { filter ->
                        val labelRes = when (filter) {
                            CharityStatusFilter.ALL -> R.string.charity_filter_all
                            CharityStatusFilter.ACTIVE_RECURRING -> R.string.charity_filter_active
                            CharityStatusFilter.PAUSED_RECURRING -> R.string.charity_filter_paused
                            CharityStatusFilter.ONE_TIME -> R.string.charity_filter_one_time
                        }
                        stringResource(labelRes)
                    },
                    sortOptions = CharitySortOption.entries,
                    selectedSortOption = selectedSortOption,
                    onSortOptionSelected = onSortOptionChange,
                    sortOptionLabelProvider = { stringResource(charitySortOptionLabelRes(it)) },
                    showSortButton = portfolio.items.isNotEmpty(),
                    isActiveSort = selectedSortOption != CharitySortOption.DEFAULT,
                    filterTagProvider = { "charity_filter_${it.name.lowercase()}" },
                    sortButtonTestTag = "charity_sort_button",
                    sortOptionTagProvider = { "charity_sort_option_${it.name.lowercase()}" },
                    activeSortLabelTestTag = "charity_active_sort_label"
                )
            }

            // 3. 空狀態或捐款卡片清單
            if (portfolio.items.isEmpty()) {
                item(key = "charity_empty") {
                    CharityEmptyStateCard(
                        onAddRecurring = { onAddDonation(CharityDonationKind.RECURRING) },
                        onAddOneTime = { onAddDonation(CharityDonationKind.ONE_TIME) }
                    )
                }
            } else if (displayedItems.isEmpty()) {
                item(key = "charity_filter_empty") {
                    ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Text(
                            text = stringResource(R.string.charity_filter_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                }
            } else {
                items(items = displayedItems, key = { it.donation.id }) { computed ->
                    CharityDonationItemCard(
                        computed = computed,
                        numFmt = numFmt,
                        isConfirmingDelete = pendingDeleteId == computed.donation.id,
                        onRequestDelete = { pendingDeleteId = computed.donation.id },
                        onCancelDelete = { pendingDeleteId = null },
                        onConfirmDelete = {
                            pendingDeleteId = null
                            onDeleteDonation(computed.donation)
                        },
                        onEditClick = { onEditDonation(computed.donation) },
                        onAdjustAmountClick = { onAdjustAmount(computed.donation) },
                        onTogglePauseClick = { onTogglePause(computed.donation) },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }
}

/**
 * 將領域層 [CharitySortOption] 映射至多語系字串資源。
 * 為什麼保留在 UI 層：避免純 Kotlin Domain Model 直接依賴 Android `R.string`，維持架構分層潔淨。
 */
@StringRes
private fun charitySortOptionLabelRes(option: CharitySortOption): Int = when (option) {
    CharitySortOption.DEFAULT -> R.string.charity_sort_default
    CharitySortOption.NEXT_DEDUCTION_ASC -> R.string.charity_sort_next_deduction
    CharitySortOption.AMOUNT_DESC -> R.string.charity_sort_amount_desc
    CharitySortOption.CUMULATIVE_DESC -> R.string.charity_sort_cumulative_desc
    CharitySortOption.START_DATE_DESC -> R.string.charity_sort_start_date_desc
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CharityHeroCard(
    portfolio: CharityPortfolioSummary,
    numFmt: NumberFormat
) {
    ExpressiveHeroCard(
        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        glowPrimaryColor = MaterialTheme.colorScheme.tertiary,
        glowSecondaryColor = MaterialTheme.colorScheme.primary,
        modifier = Modifier.testTag("charity_hero_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.VolunteerActivism,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.charity_hero_lifetime_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            ExpressiveHeroBadge(
                text = if (portfolio.currentStreakMonths > 0) {
                    stringResource(R.string.charity_hero_streak_badge, portfolio.currentStreakMonths)
                } else {
                    stringResource(R.string.charity_hero_streak_zero)
                },
                leadingIcon = if (portfolio.currentStreakMonths > 0) {
                    Icons.Default.LocalFireDepartment
                } else {
                    Icons.Default.Favorite
                },
                contentColor = MaterialTheme.colorScheme.onSurface,
                leadingIconTint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.testTag("charity_streak_badge")
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "NT$${numFmt.format(portfolio.lifetimeTotalAmount)}",
            style = MaterialTheme.typography.headlineMediumEmphasized.tabular(),
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.testTag("charity_lifetime_total")
        )

        if (portfolio.longestStreakMonths > 0) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.charity_hero_longest_streak, portfolio.longestStreakMonths),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.78f)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ExpressiveSurfacePanel(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                containerColor = expressiveHeroSubPanelColor(),
                shape = MaterialTheme.shapes.large,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = stringResource(R.string.charity_hero_this_month),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "NT$${numFmt.format(portfolio.currentMonthRecurringDueTotal)}",
                    style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (portfolio.monthlyEquivalentRecurringTotal > 0L) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(
                            R.string.charity_hero_monthly_eq,
                            "NT$${numFmt.format(portfolio.monthlyEquivalentRecurringTotal)}"
                        ),
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            ExpressiveSurfacePanel(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                containerColor = expressiveHeroSubPanelColor(),
                shape = MaterialTheme.shapes.large,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = stringResource(R.string.charity_hero_active_count),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.charity_hero_active_unit, portfolio.activeRecurringCount),
                    style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                // 改用精簡副標並允許自然換行，避免左右 KPI 子卡底端出現省略號截斷
                Text(
                    text = stringResource(R.string.charity_hero_active_caption),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
private fun CharityEmptyStateCard(
    onAddRecurring: () -> Unit,
    onAddOneTime: () -> Unit
) {
    ExpressiveCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentPadding = PaddingValues(20.dp),
        modifier = Modifier.testTag("charity_empty_state_card")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 24.dp)
                            .size(64.dp)
                            .clip(MaterialTheme.shapes.large)
                            .background(expressiveHeroSubPanelColor()),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.VolunteerActivism,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(14.dp)
                    ) {
                        ExpressiveHeroBadge(
                            text = stringResource(R.string.charity_empty_stage_badge),
                            contentColor = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.charity_empty_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.charity_empty_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExpressiveButton(
                    onClick = onAddRecurring,
                    variant = ExpressiveButtonVariant.FILLED,
                    hasStartIcon = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("charity_empty_add_recurring_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.charity_empty_add_recurring),
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                ExpressiveButton(
                    onClick = onAddOneTime,
                    variant = ExpressiveButtonVariant.TONAL,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("charity_empty_add_one_time_btn")
                ) {
                    Text(
                        text = stringResource(R.string.charity_empty_add_one_time),
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CharityDonationItemCard(
    computed: CharityDonationComputedItem,
    numFmt: NumberFormat,
    isConfirmingDelete: Boolean,
    onRequestDelete: () -> Unit,
    onCancelDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onEditClick: () -> Unit,
    onAdjustAmountClick: () -> Unit,
    onTogglePauseClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val donation = computed.donation
    val isRecurring = donation.isRecurring
    val isPaused = donation.status == CharityDonationStatus.PAUSED
    val dateFmt = remember { DateTimeFormatter.ISO_LOCAL_DATE }

    val statusText = when {
        !isRecurring -> stringResource(R.string.charity_status_completed)
        isPaused -> stringResource(R.string.charity_status_paused)
        else -> stringResource(R.string.charity_status_active)
    }
    val statusContainer = when {
        !isRecurring -> MaterialTheme.colorScheme.secondaryContainer
        isPaused -> MaterialTheme.colorScheme.surfaceContainerHighest
        else -> MaterialTheme.semanticColors.paidOffContainer
    }
    val statusContent = when {
        !isRecurring -> MaterialTheme.colorScheme.onSecondaryContainer
        isPaused -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.semanticColors.onPaidOffContainer
    }

    val channelText = buildString {
        append(charityPaymentMethodLabel(donation.paymentMethod))
        if (donation.bankName.isNotBlank()) {
            append(" · ")
            append(donation.bankName)
        }
    }

    ExpressiveCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.testTag("charity_item_card_${donation.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.tertiaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.VolunteerActivism,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = donation.organizationName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    ExpressiveBadge(
                        text = statusText,
                        containerColor = statusContainer,
                        contentColor = statusContent,
                        textStyle = MaterialTheme.typography.labelSmall,
                        horizontalPadding = 8.dp,
                        verticalPadding = 3.dp
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isRecurring) {
                        stringResource(
                            R.string.charity_card_deduction_schedule,
                            charityScheduleFrequencyDisplay(donation),
                            donation.deductionDay
                        )
                    } else {
                        stringResource(R.string.charity_card_one_time_date, donation.startDate)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = channelText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "NT$${numFmt.format(donation.amount)}",
                    style = MaterialTheme.typography.titleLargeEmphasized.tabular(),
                    color = if (isPaused) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
                if (isRecurring && !isPaused && computed.nextDeductionDate != null) {
                    val days = java.time.temporal.ChronoUnit.DAYS.between(
                        LocalDate.now(),
                        computed.nextDeductionDate
                    )
                    val countdownText = when (days) {
                        0L -> stringResource(R.string.charity_card_next_today)
                        in 1L..31L -> stringResource(R.string.charity_card_next_in_days, days.toInt())
                        else -> stringResource(
                            R.string.charity_card_next_date,
                            computed.nextDeductionDate.format(dateFmt)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    ExpressiveBadge(
                        text = countdownText,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        textStyle = MaterialTheme.typography.labelSmall,
                        horizontalPadding = 8.dp,
                        verticalPadding = 2.dp
                    )
                } else if (isPaused && !donation.pausedSince.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.charity_card_paused_since, donation.pausedSince),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        ExpressiveSurfacePanel(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.medium,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(
                        R.string.charity_card_lifetime_org,
                        "NT$${numFmt.format(computed.cumulativeAmount)}",
                        computed.completedCount
                    ),
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (donation.amountHistory.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.charity_card_history_count, donation.amountHistory.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (donation.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = donation.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isRecurring) {
                    ExpressiveButton(
                        onClick = onAdjustAmountClick,
                        variant = ExpressiveButtonVariant.TONAL,
                        size = ExpressiveButtonSize.EXTRA_SMALL,
                        hasStartIcon = true,
                        modifier = Modifier.testTag("charity_adjust_btn_${donation.id}")
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.charity_action_adjust_amount))
                    }
                    ExpressiveButton(
                        onClick = onTogglePauseClick,
                        variant = ExpressiveButtonVariant.OUTLINED,
                        size = ExpressiveButtonSize.EXTRA_SMALL,
                        hasStartIcon = true,
                        modifier = Modifier.testTag("charity_pause_btn_${donation.id}")
                    ) {
                        Icon(
                            imageVector = if (isPaused) {
                                Icons.Default.PlayCircleOutline
                            } else {
                                Icons.Default.PauseCircleOutline
                            },
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            stringResource(
                                if (isPaused) R.string.charity_action_resume else R.string.charity_action_pause
                            )
                        )
                    }
                }
                ExpressiveButton(
                    onClick = onEditClick,
                    variant = ExpressiveButtonVariant.TEXT,
                    size = ExpressiveButtonSize.EXTRA_SMALL,
                    hasStartIcon = true,
                    modifier = Modifier.testTag("charity_edit_btn_${donation.id}")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.charity_action_edit))
                }
            }

            Spacer(modifier = Modifier.width(8.dp))
            ExpressiveInlineDeleteAction(
                isConfirming = isConfirmingDelete,
                onRequestDelete = onRequestDelete,
                onCancelDelete = onCancelDelete,
                onConfirmDelete = onConfirmDelete,
                deleteButtonTag = "charity_delete_btn_${donation.id}",
                confirmButtonTag = "charity_confirm_delete_btn_${donation.id}"
            )
        }
    }
}

private fun sampleCharityPortfolio(): CharityPortfolioSummary {
    val today = LocalDate.of(2026, 6, 15)
    val donations = listOf(
        CharityDonation(
            id = "chr_sample_1",
            organizationName = "家扶基金會",
            kind = CharityDonationKind.RECURRING,
            amount = 1000L,
            frequency = CharityDonationFrequency.MONTHLY,
            deductionDay = 18,
            startDate = "2025-07-18",
            status = CharityDonationStatus.ACTIVE,
            paymentMethod = CharityPaymentMethod.CREDIT_CARD,
            bankName = "玉山銀行",
            notes = "國內兒童認養計畫"
        ),
        CharityDonation(
            id = "chr_sample_2",
            organizationName = "創世基金會",
            kind = CharityDonationKind.ONE_TIME,
            amount = 3000L,
            startDate = "2026-03-10",
            status = CharityDonationStatus.COMPLETED,
            paymentMethod = CharityPaymentMethod.BANK_TRANSFER,
            bankName = "國泰世華"
        )
    )
    return CharityDonationEngine.calculatePortfolio(
        donations = donations,
        referenceDate = today,
        selectedYear = 2026
    )
}

@Preview(showBackground = true, locale = "zh-rTW")
@Composable
private fun CharityScreenPreviewZh() {
    InstallmentLedgerTheme(language = AppLanguage.ZH_TW) {
        CharityScreen(
            portfolio = sampleCharityPortfolio(),
            selectedFilter = CharityStatusFilter.ALL,
            onFilterChange = {},
            selectedSortOption = CharitySortOption.CUMULATIVE_DESC,
            onSortOptionChange = {},
            onAddDonation = {},
            onEditDonation = {},
            onAdjustAmount = {},
            onTogglePause = {},
            onDeleteDonation = {}
        )
    }
}

@Preview(showBackground = true, locale = "en")
@Composable
private fun CharityScreenPreviewEn() {
    InstallmentLedgerTheme(language = AppLanguage.EN) {
        CharityScreen(
            portfolio = sampleCharityPortfolio(),
            selectedFilter = CharityStatusFilter.ALL,
            onFilterChange = {},
            selectedSortOption = CharitySortOption.CUMULATIVE_DESC,
            onSortOptionChange = {},
            onAddDonation = {},
            onEditDonation = {},
            onAdjustAmount = {},
            onTogglePause = {},
            onDeleteDonation = {}
        )
    }
}
