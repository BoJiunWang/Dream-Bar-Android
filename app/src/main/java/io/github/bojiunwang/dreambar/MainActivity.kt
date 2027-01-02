package io.github.bojiunwang.dreambar

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import android.view.animation.PathInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.firebase.auth.FirebaseAuth
import io.github.bojiunwang.dreambar.core.AuthManager
import io.github.bojiunwang.dreambar.core.CrashReporter
import io.github.bojiunwang.dreambar.core.FirebaseStartupGuard
import io.github.bojiunwang.dreambar.core.LocaleHelper
import io.github.bojiunwang.dreambar.core.ThemeModeHelper
import io.github.bojiunwang.dreambar.core.configureAppCheck
import io.github.bojiunwang.dreambar.data.local.LedgerDatabase
import io.github.bojiunwang.dreambar.data.local.PreferencesRepository
import io.github.bojiunwang.dreambar.data.local.RoomSpriteDailySessionStore
import io.github.bojiunwang.dreambar.data.remote.AppUpdateState
import io.github.bojiunwang.dreambar.data.remote.FirebaseAiModelConfigProvider
import io.github.bojiunwang.dreambar.data.remote.FirestoreLedgerDataSource
import io.github.bojiunwang.dreambar.data.repository.HybridLedgerRepository
import io.github.bojiunwang.dreambar.data.repository.RepositoryCoachLearningStore
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.ExportImportCodec
import io.github.bojiunwang.dreambar.domain.engine.FinancialSummaryCalculator
import io.github.bojiunwang.dreambar.domain.engine.TaiwanInvoiceData
import io.github.bojiunwang.dreambar.domain.model.AccountTransfer
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigSource
import io.github.bojiunwang.dreambar.domain.model.AiModelFetchStatus
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.AppPreferences
import io.github.bojiunwang.dreambar.domain.model.BankReminderGroup
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyQuickEntryMode
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import io.github.bojiunwang.dreambar.domain.model.ProjectedScheduledBill
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillKind
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.ReminderEntryType
import io.github.bojiunwang.dreambar.domain.engine.SpriteScopeAggregationEngine
import io.github.bojiunwang.dreambar.domain.model.SpriteRawLedgerInput
import io.github.bojiunwang.dreambar.domain.model.SpriteRuntimeConfig
import io.github.bojiunwang.dreambar.domain.model.TargetRecordType
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.system.InvoiceQrScanner
import io.github.bojiunwang.dreambar.system.InvoiceScanOutcome
import io.github.bojiunwang.dreambar.system.ReminderNotificationContract
import io.github.bojiunwang.dreambar.system.ReminderScheduler
import io.github.bojiunwang.dreambar.system.ShareCardRenderer
import io.github.bojiunwang.dreambar.ui.components.AppUpdateDialog
import io.github.bojiunwang.dreambar.ui.components.BankReminderChecklistDialog
import io.github.bojiunwang.dreambar.ui.components.BankSettingsDialog
import io.github.bojiunwang.dreambar.ui.components.BookkeepingAccountFormDialog
import io.github.bojiunwang.dreambar.ui.components.CategoryBudgetsDialog
import io.github.bojiunwang.dreambar.ui.components.CharityAdjustAmountDialog
import io.github.bojiunwang.dreambar.ui.components.CharityDonationFormDialog
import io.github.bojiunwang.dreambar.ui.components.CustomExpenseCategoriesDialog
import io.github.bojiunwang.dreambar.ui.components.DailyBudgetDialog
import io.github.bojiunwang.dreambar.ui.components.DailyQuickEntrySheet
import io.github.bojiunwang.dreambar.ui.components.DreamSpriteOverlay
import io.github.bojiunwang.dreambar.ui.components.ExpressiveFab
import io.github.bojiunwang.dreambar.ui.components.ExpressiveFabMenu
import io.github.bojiunwang.dreambar.ui.components.ExpressiveFabMenuAction
import io.github.bojiunwang.dreambar.ui.components.ExpressiveIconButton
import io.github.bojiunwang.dreambar.ui.components.ExpressiveIconButtonStyle
import io.github.bojiunwang.dreambar.ui.components.IncomeManagementSheet
import io.github.bojiunwang.dreambar.ui.components.IncomeSheetTab
import io.github.bojiunwang.dreambar.ui.components.InstallmentFormDialog
import io.github.bojiunwang.dreambar.ui.components.InvoiceScanDialogState
import io.github.bojiunwang.dreambar.ui.components.InvoiceScanIntroDialog
import io.github.bojiunwang.dreambar.ui.components.MortgageDetailDialog
import io.github.bojiunwang.dreambar.ui.components.MortgageFormDialog
import io.github.bojiunwang.dreambar.ui.components.MortgagePrepaymentDialog
import io.github.bojiunwang.dreambar.ui.components.MortgageRateChangeDialog
import io.github.bojiunwang.dreambar.ui.components.MortgageReconcileDialog
import io.github.bojiunwang.dreambar.ui.components.PayoffCelebrationModal
import io.github.bojiunwang.dreambar.ui.components.RecurringExpensesDialog
import io.github.bojiunwang.dreambar.ui.components.ScheduledBillOverrideSheet
import io.github.bojiunwang.dreambar.ui.components.ShareCardDialog
import io.github.bojiunwang.dreambar.ui.components.StatementImportIntroDialog
import io.github.bojiunwang.dreambar.ui.components.StatementImportRulesSheet
import io.github.bojiunwang.dreambar.ui.components.StatementImportSheet
import io.github.bojiunwang.dreambar.ui.components.SubcategoryManagerDialog
import io.github.bojiunwang.dreambar.ui.components.compatFadeThroughTransition
import io.github.bojiunwang.dreambar.ui.screens.CharityScreen
import io.github.bojiunwang.dreambar.ui.screens.DailyExpenseLedgerSection
import io.github.bojiunwang.dreambar.ui.screens.DashboardScreen
import io.github.bojiunwang.dreambar.ui.screens.LedgerScreen
import io.github.bojiunwang.dreambar.ui.screens.MortgageScreen
import io.github.bojiunwang.dreambar.ui.screens.ToolsSettingsScreen
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.viewmodel.DreamSpriteViewModel
import io.github.bojiunwang.dreambar.ui.viewmodel.LedgerViewModel
import io.github.bojiunwang.dreambar.ui.viewmodel.StatementImportViewModel
import io.github.bojiunwang.dreambar.widget.DreamDashboardWidgetUpdater
import io.github.bojiunwang.dreambar.widget.DreamWidgetIntentContract
import io.github.bojiunwang.dreambar.widget.DreamWidgetLaunchAction
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 檔案層級：Presentation / 應用程式主入口（MainActivity - M3 Expressive 版本）
 * 套用模式：Composition Root + Adaptive Material 3 Expressive Navigation Shell
 * 原生 API：Firebase App Check、enableEdgeToEdge()、CredentialManager、LocaleManager、WorkManager
 *
 * 為什麼這樣設計（Why）：
 * 1. 導覽列採用 M3 Expressive surfaceContainer 底色與高對比 primaryContainer 選中膠囊，
 *    頁籤切換採用 ExpressiveMotionScheme 物理彈簧過場。
 * 2. 新增分期 FAB 使用官方 FloatingActionButton，出現／消失走官方 animateFloatingActionButton
 *    （官方單顆 FAB 無按壓形變 API，形變僅屬 ToggleFloatingActionButton，故不模擬）。
 * 3. 頁面標題由官方 MediumFlexibleTopAppBar（exitUntilCollapsed）統一呈現；寬螢幕（≥600dp）用 WideNavigationRail，
 *    手機用 ShortNavigationBar；rail 不自帶 insets，由 Scaffold innerPadding 統一處理，避免雙重 padding。
 * 4. 透過 attachBaseContext 與 LocaleHelper 確保全 App、彈窗與下拉選單語系完全同步。
 */
private enum class AppDestination(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
    val titleRes: Int
) {
    DASHBOARD(R.string.nav_dashboard, Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard", R.string.dashboard_title),
    BOOKKEEPING(
        R.string.nav_bookkeeping,
        Icons.AutoMirrored.Filled.ReceiptLong,
        Icons.AutoMirrored.Outlined.ReceiptLong,
        "nav_bookkeeping",
        R.string.daily_dashboard_card_title
    ),
    LEDGER(
        R.string.nav_ledger,
        Icons.AutoMirrored.Filled.FormatListBulleted,
        Icons.AutoMirrored.Outlined.FormatListBulleted,
        "nav_ledger",
        R.string.ledger_title
    ),
    CHARITY(
        R.string.nav_charity,
        Icons.Filled.VolunteerActivism,
        Icons.Outlined.VolunteerActivism,
        "nav_charity",
        R.string.charity_title
    ),
    MORTGAGE(
        R.string.nav_mortgage,
        Icons.Filled.HomeWork,
        Icons.Outlined.HomeWork,
        "nav_mortgage",
        R.string.mortgage_title
    )
}

class MainActivity : ComponentActivity() {

    @Volatile
    private var isInitialPreferencesReady = false

    private val pendingWidgetActionState = mutableStateOf<Pair<Long, DreamWidgetLaunchAction>?>(null)
    private val pendingReminderGroupState = mutableStateOf<Pair<Long, BankReminderGroup>?>(null)
    private val pendingSharedPdfUriState = mutableStateOf<Pair<Long, Uri>?>(null)
    private var isLaunchIntentConsumed = false

    override fun attachBaseContext(newBase: Context) {
        val savedLanguage = LocaleHelper.getSavedLanguage(newBase)
        super.attachBaseContext(LocaleHelper.wrapContext(newBase, savedLanguage))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 必須在任何 Firebase / Crashlytics / ViewModel / setContent 之前完成 App Check 初始化
        configureAppCheck(this, intent)
        configureMaterialYouSplashScreen()
        CrashReporter.initialize(this)
        // 初始化 Firebase Remote Config，供所有 AI 服務動態讀取主／備援模型與思考等級
        FirebaseAiModelConfigProvider.shared.initialize(this)
        enableEdgeToEdge()

        // 螢幕轉向等組態變更會以相同 Intent 重建 Activity；僅在初次啟動或先前 Intent 尚未消費時才派發一次性動作，
        // 避免轉向時重複觸發 ACTION_SEND PDF 載入而中斷進行中的 AI 帳單解析並退回輸入密碼畫面。
        isLaunchIntentConsumed = savedInstanceState?.getBoolean(STATE_LAUNCH_INTENT_CONSUMED, true) ?: false
        if (shouldCaptureLaunchIntent(intent, isLaunchIntentConsumed)) {
            captureLaunchIntents(intent)
        }

        setContent {
            InstallmentLedgerRoot(
                pendingWidgetAction = pendingWidgetActionState.value,
                onWidgetActionConsumed = {
                    pendingWidgetActionState.value = null
                    markCurrentLaunchIntentConsumedIfIdle()
                },
                pendingReminderGroup = pendingReminderGroupState.value,
                onReminderGroupConsumed = {
                    pendingReminderGroupState.value = null
                    markCurrentLaunchIntentConsumedIfIdle()
                },
                pendingSharedPdfUri = pendingSharedPdfUriState.value,
                onSharedPdfUriConsumed = {
                    pendingSharedPdfUriState.value = null
                    markCurrentLaunchIntentConsumedIfIdle()
                },
                onInitialPreferencesReady = { isInitialPreferencesReady = true }
            )
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_LAUNCH_INTENT_CONSUMED, isLaunchIntentConsumed)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // singleTask 模式下，從桌面圖示重新點開 App 會送入不帶荷載的 ACTION_MAIN：
        // 若沒有待派發動作，直接以新 Intent 取代舊的已消費 Intent（清除殘留的 ACTION_SEND），
        // 且絕不中斷進行中的 PDF 解析或覆寫尚未被畫面消費的待辦動作。
        if (!hasActionableLaunchPayload(intent)) {
            if (isPendingLaunchQueueEmpty()) {
                setIntent(intent)
                isLaunchIntentConsumed = true
            }
            return
        }
        setIntent(intent)
        isLaunchIntentConsumed = false
        if (shouldCaptureLaunchIntent(intent, alreadyConsumed = false)) {
            captureLaunchIntents(intent)
        }
    }

    private fun isPendingLaunchQueueEmpty(): Boolean =
        pendingWidgetActionState.value == null &&
            pendingReminderGroupState.value == null &&
            pendingSharedPdfUriState.value == null

    private fun markCurrentLaunchIntentConsumedIfIdle() {
        if (isPendingLaunchQueueEmpty()) {
            isLaunchIntentConsumed = true
            markLaunchIntentConsumed(intent)
        }
    }

    private fun captureLaunchIntents(intent: Intent?) {
        var capturedAny = false
        DreamWidgetIntentContract.parseAction(intent)?.let { action ->
            pendingWidgetActionState.value = SystemClock.elapsedRealtimeNanos() to action
            capturedAny = true
        }
        ReminderNotificationContract.parseFromIntent(intent)?.let { group ->
            pendingReminderGroupState.value = SystemClock.elapsedRealtimeNanos() to group
            capturedAny = true
        }
        extractSharedPdfUri(intent)?.let { pdfUri ->
            pendingSharedPdfUriState.value = SystemClock.elapsedRealtimeNanos() to pdfUri
            capturedAny = true
        }
        if (!capturedAny) {
            isLaunchIntentConsumed = true
        }
    }

    companion object {
        private const val STATE_LAUNCH_INTENT_CONSUMED = "dream_bar_launch_intent_consumed"
        internal const val EXTRA_LAUNCH_INTENT_CONSUMED = "io.github.bojiunwang.dreambar.EXTRA_LAUNCH_INTENT_CONSUMED"

        /**
         * 判斷此次 Activity 啟動或重建的 [intent] 是否應派發一次性啟動動作（分享 PDF、小工具捷徑、提醒通知）。
         * 排除已消費、由系統歷史列表還原（`FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY`）或組態變更重建時重複派發的 Intent。
         */
        internal fun shouldCaptureLaunchIntent(intent: Intent?, alreadyConsumed: Boolean): Boolean {
            if (intent == null || alreadyConsumed) return false
            if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return false
            if (intent.getBooleanExtra(EXTRA_LAUNCH_INTENT_CONSUMED, false)) return false
            return true
        }

        /**
         * 判斷外部傳入的 [intent] 是否包含實際可派發動作（小工具捷徑、繳款提醒通知或外部 PDF 分享／開啟），
         * 供 `singleTask` 的 `onNewIntent` 區分「新外部請求」與「單純從桌面圖示喚醒既有視窗」。
         */
        internal fun hasActionableLaunchPayload(intent: Intent?): Boolean {
            if (intent == null) return false
            return DreamWidgetIntentContract.parseAction(intent) != null ||
                ReminderNotificationContract.parseFromIntent(intent) != null ||
                extractSharedPdfUri(intent) != null
        }

        internal fun markLaunchIntentConsumed(intent: Intent?) {
            intent?.putExtra(EXTRA_LAUNCH_INTENT_CONSUMED, true)
        }

        /**
         * 解析來自 Gmail、LINE、檔案總管或其他 App 的分享（ACTION_SEND）或開啟（ACTION_VIEW）PDF Intent。
         * 僅接受安全的 `content://` URI（拒絕外部傳入 `file://`），並使用型別安全的 `getParcelableExtra(..., Uri::class.java)` 與 `clipData` 備援。
         */
        internal fun extractSharedPdfUri(intent: Intent?): Uri? {
            if (intent == null) return null
            val action = intent.action ?: return null
            val mime = intent.type?.lowercase()
            return when (action) {
                Intent.ACTION_SEND -> {
                    val uri = intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                        ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                    val isContentScheme = uri?.scheme.equals("content", ignoreCase = true)
                    val looksLikePdf = mime == "application/pdf" ||
                        uri?.toString()?.contains(".pdf", ignoreCase = true) == true
                    if (isContentScheme && looksLikePdf) uri else null
                }
                Intent.ACTION_VIEW -> {
                    val uri = intent.data
                        ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                        ?: return null
                    val isContentScheme = uri.scheme.equals("content", ignoreCase = true)
                    val looksLikePdf = mime == "application/pdf" ||
                        uri.lastPathSegment?.endsWith(".pdf", ignoreCase = true) == true ||
                        uri.toString().contains(".pdf", ignoreCase = true)
                    if (isContentScheme && looksLikePdf) uri else null
                }
                else -> null
            }
        }
    }

    /**
     * Material You 原生 SplashScreen 進場就緒閘門與 M3 Emphasized 離場動畫：
     * 等待 DataStore 首筆偏好設定（深淺色、動態色、字體）載入完成後再淡出啟動畫面（最長 500ms 保護），
     * 避免冷啟動閃爍，並以 Material 3 Emphasized 曲線平滑放大淡出進入主畫面。
     */
    private fun configureMaterialYouSplashScreen() {
        val splashStartMs = SystemClock.elapsedRealtime()
        val contentView = findViewById<View>(android.R.id.content)
        contentView?.viewTreeObserver?.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    val timedOut = SystemClock.elapsedRealtime() - splashStartMs >= 500L
                    return if (isInitialPreferencesReady || timedOut) {
                        contentView.viewTreeObserver.removeOnPreDrawListener(this)
                        true
                    } else {
                        false
                    }
                }
            }
        )

        try {
            splashScreen.setOnExitAnimationListener { splashView ->
                val emphasizedInterpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
                val animators = mutableListOf<Animator>()

                splashView.iconView?.let { iconView ->
                    animators += ObjectAnimator.ofFloat(iconView, View.SCALE_X, 1f, 1.14f).apply {
                        duration = 260L
                        interpolator = emphasizedInterpolator
                    }
                    animators += ObjectAnimator.ofFloat(iconView, View.SCALE_Y, 1f, 1.14f).apply {
                        duration = 260L
                        interpolator = emphasizedInterpolator
                    }
                    animators += ObjectAnimator.ofFloat(iconView, View.ALPHA, 1f, 0f).apply {
                        duration = 220L
                        interpolator = emphasizedInterpolator
                    }
                }

                animators += ObjectAnimator.ofFloat(splashView, View.ALPHA, 1f, 0f).apply {
                    startDelay = 60L
                    duration = 260L
                    interpolator = emphasizedInterpolator
                }

                AnimatorSet().apply {
                    playTogether(animators)
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            splashView.remove()
                        }

                        override fun onAnimationCancel(animation: Animator) {
                            splashView.remove()
                        }
                    })
                    start()
                }
            }
        } catch (_: Throwable) {
            // 退場動畫設定失敗時不阻斷啟動流程
        }
    }
}

@Composable
private fun InstallmentLedgerRoot(
    pendingWidgetAction: Pair<Long, DreamWidgetLaunchAction>? = null,
    onWidgetActionConsumed: () -> Unit = {},
    pendingReminderGroup: Pair<Long, BankReminderGroup>? = null,
    onReminderGroupConsumed: () -> Unit = {},
    pendingSharedPdfUri: Pair<Long, Uri>? = null,
    onSharedPdfUriConsumed: () -> Unit = {},
    onInitialPreferencesReady: () -> Unit = {}
) {
    val baseContext = LocalContext.current
    val appContext = remember(baseContext) { baseContext.applicationContext }
    val scope = rememberCoroutineScope()
    val credentialManager = remember(baseContext) { CredentialManager.create(baseContext) }

    val preferencesRepository = remember(appContext) { PreferencesRepository(appContext) }
    LaunchedEffect(preferencesRepository) {
        preferencesRepository.clearLegacySpriteDailyPool()
    }
    val ledgerDatabase = remember(appContext) { LedgerDatabase.getInstance(appContext) }
    // 自主選擇雲端同步的即時閘門（主帳本與 AI 帳單記憶規則各自預設關閉，由使用者於工具箱決定是否上雲）
    val ledgerCloudSyncEnabledFlag = remember(appContext) { AtomicBoolean(false) }
    val statementRulesCloudSyncEnabledFlag = remember(appContext) { AtomicBoolean(false) }
    val hybridRepository = remember(appContext) {
        val dao = ledgerDatabase.ledgerDao()
        val remote = FirestoreLedgerDataSource.createOrNull(appContext)
        HybridLedgerRepository(
            dao = dao,
            remote = remote,
            isLedgerCloudSyncEnabled = { ledgerCloudSyncEnabledFlag.get() },
            isStatementRulesCloudSyncEnabled = { statementRulesCloudSyncEnabledFlag.get() }
        )
    }

    val initialLanguage = remember(baseContext) { LocaleHelper.getSavedLanguage(baseContext) }
    val preferences by preferencesRepository.preferencesFlow.collectAsStateWithLifecycle(
        initialValue = AppPreferences(language = initialLanguage)
    )

    LaunchedEffect(preferencesRepository) {
        try {
            preferencesRepository.preferencesFlow.first()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // 偏好初始化失敗時仍解除啟動畫面，避免卡在 Splash
        }
        onInitialPreferencesReady()
    }

    // 直接收集 DataStore（不用帶預設值的 state），避免首幀預設 SYSTEM 誤觸發夜間模式切換
    // 每次建立 Activity 都會進來；ThemeModeHelper 以紀錄值比對，相同模式不重複呼叫系統
    // 外觀設定（深淺模式／動態配色／小精靈／語言）異動時亦立即透過應用層級 Scope 同步刷新桌面小工具，不被 Activity 重建取消
    LaunchedEffect(preferencesRepository) {
        preferencesRepository.preferencesFlow
            .map { prefs ->
                WidgetAppearanceKey(
                    themeMode = prefs.themeMode,
                    dynamicColorEnabled = prefs.dynamicColorEnabled,
                    dreamSpriteEnabled = prefs.dreamSpriteEnabled,
                    language = prefs.language
                )
            }
            .distinctUntilChanged()
            .collect { appearance ->
                ThemeModeHelper.applyThemeMode(appContext, appearance.themeMode)
                DreamDashboardWidgetUpdater.launchUpdateAll(appContext)
            }
    }

    val firebaseAuth = remember(appContext) {
        FirebaseStartupGuard.ensureFirebaseInitialized(appContext)
        FirebaseStartupGuard.safeFirebaseAuth()
    }
    var currentUser by remember { mutableStateOf(firebaseAuth?.currentUser) }
    var isSigningIn by remember { mutableStateOf(false) }

    DisposableEffect(firebaseAuth) {
        val auth = firebaseAuth ?: return@DisposableEffect onDispose {}
        val listener = FirebaseAuth.AuthStateListener { updatedAuth ->
            currentUser = updatedAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        AuthManager.attemptAutoSignIn(
            context = baseContext,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = { currentUser = FirebaseStartupGuard.safeFirebaseAuth()?.currentUser },
            onUnauthenticated = { /* 保持訪客本地 SQLite 模式 */ }
        )
    }

    LaunchedEffect(
        preferences.globalReminderEnabled,
        preferences.reminderHour,
        preferences.reminderMinute
    ) {
        ReminderScheduler.syncSchedule(
            context = appContext,
            enabled = preferences.globalReminderEnabled,
            hour = preferences.reminderHour,
            minute = preferences.reminderMinute
        )
    }

    LaunchedEffect(currentUser?.uid) {
        CrashReporter.setUserContext(
            uid = currentUser?.uid,
            isSignedIn = currentUser != null
        )
    }

    LaunchedEffect(preferences.themeMode, preferences.language) {
        CrashReporter.setUiContext(
            themeMode = preferences.themeMode.name,
            languageTag = preferences.language.tag
        )
    }

    InstallmentLedgerTheme(
        themeMode = preferences.themeMode,
        dynamicColor = preferences.dynamicColorEnabled,
        latinFont = preferences.latinFont,
        cjkFont = preferences.cjkFont,
        language = preferences.language
    ) {
        val uid = currentUser?.uid
        key(uid ?: "guest") {
            val ledgerViewModel: LedgerViewModel = viewModel(
                key = "ledger_${uid ?: "guest"}",
                factory = viewModelFactory {
                    initializer {
                        LedgerViewModel(
                            currentUid = uid,
                            repository = hybridRepository,
                            preferencesRepository = preferencesRepository,
                            onCloudSyncPolicyChanged = { ledgerEnabled, rulesEnabled ->
                                ledgerCloudSyncEnabledFlag.set(ledgerEnabled)
                                statementRulesCloudSyncEnabledFlag.set(rulesEnabled)
                            }
                        )
                    }
                }
            )
            val dreamSpriteViewModel: DreamSpriteViewModel = viewModel(
                key = "dream_sprite_${uid ?: "guest"}",
                factory = viewModelFactory {
                    initializer {
                        DreamSpriteViewModel(
                            sessionStore = RoomSpriteDailySessionStore(
                                dao = ledgerDatabase.spriteSessionDao(),
                                ownerScope = uid ?: LedgerDatabase.GUEST_SCOPE
                            ),
                            bibleVerseHistoryStore = preferencesRepository,
                            learningStore = RepositoryCoachLearningStore(
                                repository = hybridRepository,
                                uidProvider = { uid }
                            )
                        )
                    }
                }
            )
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                dreamSpriteViewModel.onResumeCheckDateRollover()
            }
            MainAppScaffold(
                ledgerViewModel = ledgerViewModel,
                dreamSpriteViewModel = dreamSpriteViewModel,
                userEmail = currentUser?.email,
                userName = currentUser?.displayName,
                isSigningIn = isSigningIn,
                pendingWidgetAction = pendingWidgetAction,
                onWidgetActionConsumed = onWidgetActionConsumed,
                pendingReminderGroup = pendingReminderGroup,
                onReminderGroupConsumed = onReminderGroupConsumed,
                pendingSharedPdfUri = pendingSharedPdfUri,
                onSharedPdfUriConsumed = onSharedPdfUriConsumed,
                onGoogleSignInClick = {
                    isSigningIn = true
                    AuthManager.onGoogleSignInClicked(
                        context = baseContext,
                        credentialManager = credentialManager,
                        scope = scope,
                        onAuthSuccess = {
                            isSigningIn = false
                            dreamSpriteViewModel.onAccountSwitching()
                            currentUser = FirebaseStartupGuard.safeFirebaseAuth()?.currentUser
                        },
                        onAuthError = {
                            isSigningIn = false
                        },
                        onAuthCancelled = {
                            isSigningIn = false
                        }
                    )
                },
                onSignOutClick = {
                    AuthManager.signOut(
                        credentialManager = credentialManager,
                        scope = scope,
                        beforeFirebaseSignOut = {
                            dreamSpriteViewModel.onAccountSwitching()
                            ledgerViewModel.stopCloudSyncForSignOut()
                        },
                        onSignOutComplete = {
                            currentUser = null
                        }
                    )
                },
                onLanguageApplied = { lang ->
                    ledgerViewModel.setLanguage(lang)
                    (baseContext as? Activity)?.let { activity ->
                        LocaleHelper.applyLanguageAndRecreate(activity, lang)
                    } ?: LocaleHelper.saveLanguage(appContext, lang)
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MainAppScaffold(
    ledgerViewModel: LedgerViewModel,
    dreamSpriteViewModel: DreamSpriteViewModel,
    userEmail: String?,
    userName: String?,
    isSigningIn: Boolean,
    pendingWidgetAction: Pair<Long, DreamWidgetLaunchAction>?,
    onWidgetActionConsumed: () -> Unit,
    pendingReminderGroup: Pair<Long, BankReminderGroup>?,
    onReminderGroupConsumed: () -> Unit,
    pendingSharedPdfUri: Pair<Long, Uri>?,
    onSharedPdfUriConsumed: () -> Unit,
    onGoogleSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onLanguageApplied: (AppLanguage) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val statementImportViewModel: StatementImportViewModel = viewModel(
        factory = StatementImportViewModel.Factory(context.applicationContext as Application)
    )
    val statementSessionState by statementImportViewModel.sessionState.collectAsStateWithLifecycle()
    // 透過系統 SAF 文件選擇器開啟 PDF，免申請任何 broad storage 權限即可安全讀取
    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            statementImportViewModel.openPdfUri(uri)
        }
    }

    val uiState by ledgerViewModel.uiState.collectAsStateWithLifecycle()
    val preferences by ledgerViewModel.preferences.collectAsStateWithLifecycle()
    val updateState by ledgerViewModel.updateState.collectAsStateWithLifecycle()
    val showUpdateDialog by ledgerViewModel.showUpdateDialog.collectAsStateWithLifecycle()
    val inAppUpdateState by ledgerViewModel.inAppUpdateState.collectAsStateWithLifecycle()
    val aiModelConfigSnapshot by FirebaseAiModelConfigProvider.shared.configSnapshot.collectAsStateWithLifecycle()
    val coachProfile by ledgerViewModel.coachProfile.collectAsStateWithLifecycle()
    val spriteUiState by dreamSpriteViewModel.uiState.collectAsStateWithLifecycle()

    val spriteTodayDate = remember { java.time.LocalDate.now() }
    val spriteRefYm = remember(spriteTodayDate) { java.time.YearMonth.from(spriteTodayDate) }
    val spriteRawInput = remember(
        uiState.installments,
        uiState.dailyExpenses,
        uiState.bankSettings,
        uiState.bookkeepingAccounts,
        uiState.accountTransfers,
        uiState.mortgages,
        uiState.charityDonations,
        uiState.incomeRecords,
        uiState.scheduledBillOverrides,
        uiState.monthlyDailyBudget,
        uiState.incomePortfolio.includeBonusInBurdenRatio
    ) {
        SpriteRawLedgerInput(
            allInstallments = uiState.installments,
            allDailyExpenses = uiState.dailyExpenses,
            bankSettings = uiState.bankSettings,
            bookkeepingAccounts = uiState.bookkeepingAccounts,
            accountTransfers = uiState.accountTransfers,
            mortgages = uiState.mortgages,
            charityDonations = uiState.charityDonations,
            incomeRecords = uiState.incomeRecords,
            scheduledBillOverrides = uiState.scheduledBillOverrides,
            dailyMonthlyBudget = uiState.monthlyDailyBudget ?: 0L,
            includeBonusInBurdenRatio = uiState.incomePortfolio.includeBonusInBurdenRatio
        )
    }
    val spriteRuntimeConfig = remember(
        preferences.language,
        spriteTodayDate,
        preferences.spriteVoiceStyle,
        preferences.customSpriteStyleNote,
        aiModelConfigSnapshot.config.spriteMaxDailyWhispers,
        aiModelConfigSnapshot.config.spriteAiEnabled
    ) {
        SpriteRuntimeConfig(
            language = preferences.language,
            todayDate = spriteTodayDate,
            voiceStyle = preferences.spriteVoiceStyle,
            customStyleNote = preferences.customSpriteStyleNote,
            maxDailyWhispersOverride = aiModelConfigSnapshot.config.spriteMaxDailyWhispers,
            spriteAiEnabled = aiModelConfigSnapshot.config.spriteAiEnabled
        )
    }
    val spriteMinYearMonth = remember(spriteRawInput, spriteRefYm) {
        SpriteScopeAggregationEngine.resolveMinYearMonth(spriteRawInput, spriteRefYm)
    }

    val isEnglish = preferences.language == AppLanguage.EN

    var hasCheckedUpdatesOnLaunch by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(preferences.autoCheckUpdates) {
        if (!hasCheckedUpdatesOnLaunch && preferences.autoCheckUpdates) {
            hasCheckedUpdatesOnLaunch = true
            ledgerViewModel.checkForAppUpdate(silent = true, context = context)
        }
    }

    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.DASHBOARD) }
    var showToolsSettings by rememberSaveable { mutableStateOf(false) }
    var showInstallmentForm by remember { mutableStateOf(false) }
    var editingInstallment by remember { mutableStateOf<InstallmentItem?>(null) }
    var showBankSettings by remember { mutableStateOf(false) }
    var bankSettingsInitialBankName by remember { mutableStateOf<String?>(null) }
    var shareCardItem by remember { mutableStateOf<InstallmentItem?>(null) }
    var showMortgageForm by remember { mutableStateOf(false) }
    var editingMortgage by remember { mutableStateOf<MortgageLoan?>(null) }
    var detailMortgageId by remember { mutableStateOf<String?>(null) }
    var prepayMortgageId by remember { mutableStateOf<String?>(null) }
    var rateMortgageId by remember { mutableStateOf<String?>(null) }
    var reconcileMortgageTarget by remember { mutableStateOf<Pair<String, Int?>?>(null) }
    var showCharityForm by remember { mutableStateOf(false) }
    var editingCharity by remember { mutableStateOf<CharityDonation?>(null) }
    var initialCharityKind by remember { mutableStateOf(CharityDonationKind.RECURRING) }
    var adjustAmountCharity by remember { mutableStateOf<CharityDonation?>(null) }
    var showIncomeSheet by remember { mutableStateOf(false) }
    var initialIncomeSheetTab by remember { mutableStateOf(IncomeSheetTab.RECORDS) }
    var showQuickEntrySheet by remember { mutableStateOf(false) }
    var quickEntryMode by remember { mutableStateOf(DailyQuickEntryMode.EXPENSE) }
    var quickEntryDateIso by remember { mutableStateOf(LocalDate.now().toString()) }
    var editingDailyExpense by remember { mutableStateOf<DailyExpense?>(null) }
    var editingAccountTransfer by remember { mutableStateOf<AccountTransfer?>(null) }
    var editingIncomeRecord by remember { mutableStateOf<IncomeRecord?>(null) }
    var editingFixedIncomeCycle by remember { mutableStateOf<String?>(null) }
    var editingScheduledBill by remember { mutableStateOf<ProjectedScheduledBill?>(null) }
    var scannedInvoiceData by remember { mutableStateOf<TaiwanInvoiceData?>(null) }
    var quickEntryPrefilledTransferToId by remember { mutableStateOf<String?>(null) }
    var quickEntryPrefilledTransferAmount by remember { mutableStateOf<Long?>(null) }
    var quickEntryPrefilledNotes by remember { mutableStateOf<String?>(null) }
    var showAccountFormDialog by remember { mutableStateOf(false) }
    var editingBookkeepingAccount by remember { mutableStateOf<BookkeepingAccount?>(null) }
    var quickAddAccountPrefillType by remember { mutableStateOf<io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType?>(null) }
    var quickAddAccountPrefillBankName by remember { mutableStateOf("") }
    var showCategoryBudgetsDialog by remember { mutableStateOf(false) }
    var showSubcategoryManagerDialog by remember { mutableStateOf(false) }
    var showDailyBudgetDialog by remember { mutableStateOf(false) }
    var showRecurringExpensesDialog by remember { mutableStateOf(false) }
    var showCustomExpenseCategoriesDialog by remember { mutableStateOf(false) }
    var activeReminderChecklist by remember { mutableStateOf<BankReminderGroup?>(null) }
    var highlightedInstallmentId by remember { mutableStateOf<String?>(null) }
    var highlightedMortgageId by remember { mutableStateOf<String?>(null) }
    // 新增築巢計劃或提前還款會觸發慶祝動畫彈窗（獨立 Dialog Window），先暫存 Toast 訊息並待動畫關閉後再顯示
    var pendingPostCelebrationToast by remember { mutableStateOf<String?>(null) }

    val openQuickEntry: (
        mode: DailyQuickEntryMode,
        dateIso: String,
        expense: DailyExpense?,
        transfer: AccountTransfer?,
        invoice: TaiwanInvoiceData?
    ) -> Unit = { mode, dateIso, expense, transfer, invoice ->
        quickEntryMode = mode
        quickEntryDateIso = dateIso
        editingDailyExpense = expense
        editingAccountTransfer = transfer
        editingIncomeRecord = null
        editingFixedIncomeCycle = null
        scannedInvoiceData = invoice
        quickEntryPrefilledTransferToId = null
        quickEntryPrefilledTransferAmount = null
        quickEntryPrefilledNotes = null
        showQuickEntrySheet = true
    }

    var showStatementImportIntroDialog by rememberSaveable { mutableStateOf(false) }
    var showQuickStatementRulesSheet by rememberSaveable { mutableStateOf(false) }

    // 每次點擊 AI 讀帳單入口先顯示功能說明對話框，避免直接彈出系統檔案瀏覽器造成操作困惑
    val launchPdfStatementImport: () -> Unit = {
        if (!FirebaseAiModelConfigProvider.shared.currentConfig().statementParserAiEnabled) {
            scope.launch {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.statement_err_ai_paused)
                )
            }
        } else {
            showStatementImportIntroDialog = true
        }
    }

    var showInvoiceScanIntroDialog by rememberSaveable { mutableStateOf(false) }
    var invoiceScanDialogState by remember { mutableStateOf<InvoiceScanDialogState>(InvoiceScanDialogState.Ready) }
    var activeInvoiceScanCancel by remember { mutableStateOf<(() -> Unit)?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            activeInvoiceScanCancel?.invoke()
            activeInvoiceScanCancel = null
        }
    }

    val dismissInvoiceScanIntroDialog: () -> Unit = {
        activeInvoiceScanCancel?.invoke()
        activeInvoiceScanCancel = null
        invoiceScanDialogState = InvoiceScanDialogState.Ready
        showInvoiceScanIntroDialog = false
    }

    // 與 AI 讀帳單相同：每次點擊掃描發票入口先顯示說明對話框，確認後才準備模組並啟動系統掃碼器
    val launchInvoiceScan: () -> Unit = {
        activeInvoiceScanCancel?.invoke()
        activeInvoiceScanCancel = null
        invoiceScanDialogState = InvoiceScanDialogState.Ready
        showInvoiceScanIntroDialog = true
    }

    val startConfirmedInvoiceScan: () -> Unit = {
        activeInvoiceScanCancel?.invoke()
        activeInvoiceScanCancel = InvoiceQrScanner.prepareAndScanTaiwanInvoiceQr(
            context = context,
            onDownloading = { progressPercent ->
                invoiceScanDialogState = InvoiceScanDialogState.PreparingModule(progressPercent)
                showInvoiceScanIntroDialog = true
            },
            onLaunchingScanner = {
                activeInvoiceScanCancel = null
                invoiceScanDialogState = InvoiceScanDialogState.Ready
                showInvoiceScanIntroDialog = false
            },
            onResult = { outcome ->
                activeInvoiceScanCancel = null
                when (outcome) {
                    is InvoiceScanOutcome.Success -> {
                        showInvoiceScanIntroDialog = false
                        invoiceScanDialogState = InvoiceScanDialogState.Ready
                        openQuickEntry(
                            DailyQuickEntryMode.EXPENSE,
                            outcome.invoice.dateIso,
                            null,
                            null,
                            outcome.invoice
                        )
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(
                                    R.string.quick_entry_invoice_applied,
                                    outcome.invoice.invoiceNumber
                                )
                            )
                        }
                    }
                    InvoiceScanOutcome.RightSideQrOnly -> {
                        showInvoiceScanIntroDialog = false
                        invoiceScanDialogState = InvoiceScanDialogState.Ready
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.quick_entry_invoice_right_qr)
                            )
                        }
                    }
                    InvoiceScanOutcome.InvalidQr -> {
                        showInvoiceScanIntroDialog = false
                        invoiceScanDialogState = InvoiceScanDialogState.Ready
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.quick_entry_invoice_invalid)
                            )
                        }
                    }
                    InvoiceScanOutcome.Cancelled -> {
                        showInvoiceScanIntroDialog = false
                        invoiceScanDialogState = InvoiceScanDialogState.Ready
                    }
                    InvoiceScanOutcome.PlayServicesOutdated -> {
                        invoiceScanDialogState = InvoiceScanDialogState.Error(
                            context.getString(R.string.invoice_scan_err_play_services_old)
                        )
                        showInvoiceScanIntroDialog = true
                    }
                    is InvoiceScanOutcome.ModuleDownloadFailed -> {
                        invoiceScanDialogState = InvoiceScanDialogState.Error(
                            context.getString(R.string.invoice_scan_err_module_download)
                        )
                        showInvoiceScanIntroDialog = true
                    }
                    InvoiceScanOutcome.CameraUnavailable -> {
                        invoiceScanDialogState = InvoiceScanDialogState.Error(
                            context.getString(R.string.invoice_scan_err_camera_unavailable)
                        )
                        showInvoiceScanIntroDialog = true
                    }
                    is InvoiceScanOutcome.Unavailable -> {
                        val detail = outcome.reason
                            ?: outcome.errorCode?.let { "code $it" }
                        val message = if (detail != null) {
                            context.getString(R.string.invoice_scan_err_unavailable_detail_fmt, detail)
                        } else {
                            context.getString(R.string.quick_entry_invoice_unavailable)
                        }
                        invoiceScanDialogState = InvoiceScanDialogState.Error(message)
                        showInvoiceScanIntroDialog = true
                    }
                }
            }
        )
    }

    val handleFocusRecord: (TargetRecordType, String) -> Unit = { recordType, recordId ->
        showToolsSettings = false
        when (recordType) {
            TargetRecordType.INSTALLMENT -> {
                ledgerViewModel.clearLedgerFiltersForFocus()
                currentDestination = AppDestination.LEDGER
                highlightedInstallmentId = recordId
            }
            TargetRecordType.MORTGAGE -> {
                currentDestination = AppDestination.MORTGAGE
                highlightedMortgageId = recordId
            }
            TargetRecordType.DAILY_EXPENSE -> {
                ledgerViewModel.focusDailyExpensesFromAi()
                currentDestination = AppDestination.BOOKKEEPING
            }
            else -> Unit
        }
    }

    val handleResetAiLearning: () -> Unit = {
        ledgerViewModel.resetAiLearning()
        dreamSpriteViewModel.resetAiLearning()
        scope.launch {
            snackbarHostState.showSnackbar(
                context.getString(R.string.sprite_learning_reset_toast)
            )
        }
    }

    val handleDeleteBank: (String, String) -> Unit = { bankId, bankName ->
        ledgerViewModel.deleteBankSetting(bankId)
        scope.launch {
            snackbarHostState.showSnackbar(
                context.getString(R.string.bank_deleted_toast, bankName)
            )
        }
    }

    BackHandler(enabled = showToolsSettings || currentDestination != AppDestination.DASHBOARD) {
        if (showToolsSettings) {
            showToolsSettings = false
        } else {
            currentDestination = AppDestination.DASHBOARD
        }
    }

    LaunchedEffect(uiState.activeCelebration, pendingPostCelebrationToast) {
        val pendingMsg = pendingPostCelebrationToast ?: return@LaunchedEffect
        if (uiState.activeCelebration != null) return@LaunchedEffect
        // 等待慶祝彈窗完成退場或吸收同幀剛入列的慶祝事件，確保 Toast 絕不會被動畫遮擋
        delay(250L)
        pendingPostCelebrationToast = null
        snackbarHostState.showSnackbar(pendingMsg)
    }

    LaunchedEffect(pendingWidgetAction) {
        val action = pendingWidgetAction?.second ?: return@LaunchedEffect
        showToolsSettings = false
        when (action) {
            DreamWidgetLaunchAction.OPEN_DASHBOARD -> {
                currentDestination = AppDestination.DASHBOARD
            }
            DreamWidgetLaunchAction.QUICK_ADD_INSTALLMENT -> {
                currentDestination = AppDestination.DASHBOARD
                editingInstallment = null
                showInstallmentForm = true
            }
            DreamWidgetLaunchAction.OPEN_DAILY_EXPENSES -> {
                currentDestination = AppDestination.BOOKKEEPING
            }
            DreamWidgetLaunchAction.QUICK_ADD_DAILY_EXPENSE -> {
                currentDestination = AppDestination.BOOKKEEPING
                openQuickEntry(
                    DailyQuickEntryMode.EXPENSE,
                    LocalDate.now().toString(),
                    null,
                    null,
                    null
                )
            }
            DreamWidgetLaunchAction.SCAN_TAIWAN_INVOICE -> {
                currentDestination = AppDestination.BOOKKEEPING
                launchInvoiceScan()
            }
            DreamWidgetLaunchAction.QUICK_ADD_TRANSFER -> {
                currentDestination = AppDestination.BOOKKEEPING
                openQuickEntry(
                    DailyQuickEntryMode.TRANSFER,
                    LocalDate.now().toString(),
                    null,
                    null,
                    null
                )
            }
            DreamWidgetLaunchAction.IMPORT_PDF_STATEMENT -> {
                currentDestination = AppDestination.BOOKKEEPING
                launchPdfStatementImport()
            }
        }
        onWidgetActionConsumed()
    }

    LaunchedEffect(pendingReminderGroup) {
        val group = pendingReminderGroup?.second ?: return@LaunchedEffect
        activeReminderChecklist = group
        onReminderGroupConsumed()
    }

    LaunchedEffect(pendingSharedPdfUri) {
        val pdfUri = pendingSharedPdfUri?.second ?: return@LaunchedEffect
        showToolsSettings = false
        showStatementImportIntroDialog = false
        dismissInvoiceScanIntroDialog()
        showQuickStatementRulesSheet = false
        currentDestination = AppDestination.LEDGER
        if (!FirebaseAiModelConfigProvider.shared.currentConfig().statementParserAiEnabled) {
            snackbarHostState.showSnackbar(context.getString(R.string.statement_err_ai_paused))
        } else {
            statementImportViewModel.openPdfUri(pdfUri)
        }
        onSharedPdfUriConsumed()
    }

    // 帳本、銀行設定、房貸、愛心公益、日常記帳（支出／收入／帳戶／轉帳／分類預算）或帳號變動時，防抖靜默刷新兩款桌面小工具
    LaunchedEffect(
        uiState.installments,
        uiState.bankSettings,
        uiState.mortgages,
        uiState.charityDonations,
        uiState.dailyExpenses,
        uiState.incomeRecords,
        uiState.recurringExpenseTemplates,
        uiState.bookkeepingAccounts,
        uiState.accountTransfers,
        preferences.includeDonationsInDashboard,
        preferences.includeDailyExpensesInDashboard,
        preferences.monthlyDailyBudget,
        preferences.categoryBudgets,
        userEmail
    ) {
        delay(250L)
        withContext(Dispatchers.IO) {
            DreamDashboardWidgetUpdater.updateAll(context.applicationContext)
        }
    }

    LaunchedEffect(uiState.syncError) {
        val err = uiState.syncError
        if (err != null) {
            snackbarHostState.showSnackbar(err.asString(context))
            ledgerViewModel.dismissSyncError()
        }
    }

    // 總覽頁展開式快速新增選單狀態：切離總覽或進入工具箱時自動收合，避免返回時殘留展開態
    var dashboardFabMenuExpanded by rememberSaveable { mutableStateOf(false) }

    // exitUntilCollapsed 為官方 Medium/Large Flexible 頂欄之建議行為；切頁或進出工具箱時重置，避免停在頂端卻帶著收合狀態
    val topBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    LaunchedEffect(currentDestination, showToolsSettings) {
        topBarScrollBehavior.state.heightOffset = 0f
        topBarScrollBehavior.state.contentOffset = 0f
        dashboardFabMenuExpanded = false
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp
        val railState = rememberWideNavigationRailState()

        Scaffold(
            modifier = Modifier.nestedScroll(topBarScrollBehavior.nestedScrollConnection),
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                // 官方 Flexible 頂欄：保留 5 個一級主頁籤於底部，工具箱常駐右上角設定圖示（並含新版本小紅點）
                MediumFlexibleTopAppBar(
                    title = {
                        Text(
                            text = stringResource(
                                if (showToolsSettings) R.string.tools_title else currentDestination.titleRes
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        if (showToolsSettings) {
                            ExpressiveIconButton(
                                onClick = { showToolsSettings = false },
                                icon = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.tools_back_cd),
                                style = ExpressiveIconButtonStyle.STANDARD,
                                modifier = Modifier.testTag("tools_back_button")
                            )
                        }
                    },
                    actions = {
                        // 全域唯一 AI 讀帳單入口：支援信用卡帳單與房貸通知單，一鍵自動分流至日常小帳／圓夢分期／愛心公益／築巢房貸
                        if (!showToolsSettings) {
                            ExpressiveIconButton(
                                onClick = launchPdfStatementImport,
                                icon = Icons.Default.AutoAwesome,
                                contentDescription = stringResource(R.string.global_ai_import_pdf_cd),
                                style = ExpressiveIconButtonStyle.TONAL,
                                modifier = Modifier.testTag("global_ai_import_pdf_button")
                            )
                        }
                        if (!showToolsSettings && !useNavRail) {
                            val hasUpdate = updateState is AppUpdateState.UpdateAvailable
                            val settingsCd = if (hasUpdate) {
                                "${stringResource(R.string.nav_tools_cd)} · ${stringResource(R.string.update_dialog_title)}"
                            } else {
                                stringResource(R.string.nav_tools_cd)
                            }
                            BadgedBox(
                                badge = {
                                    if (hasUpdate) {
                                        Badge()
                                    }
                                }
                            ) {
                                ExpressiveIconButton(
                                    onClick = { showToolsSettings = true },
                                    icon = Icons.Outlined.Settings,
                                    contentDescription = settingsCd,
                                    style = ExpressiveIconButtonStyle.STANDARD,
                                    modifier = Modifier.testTag("nav_tools")
                                )
                            }
                        }
                    },
                    scrollBehavior = topBarScrollBehavior
                )
            },
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    // 依循目前深淺色模式與 Material You 動態色彩（secondaryContainer），避免預設反白／黑底在切換主題時突兀
                    Snackbar(
                        snackbarData = data,
                        shape = MaterialTheme.shapes.large,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        actionColor = MaterialTheme.colorScheme.primary,
                        actionContentColor = MaterialTheme.colorScheme.primary,
                        dismissActionContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            },
            bottomBar = {
                if (!useNavRail) {
                    ShortNavigationBar {
                        AppDestination.entries.forEach { dest ->
                            val selected = !showToolsSettings && currentDestination == dest
                            ShortNavigationBarItem(
                                selected = selected,
                                onClick = {
                                    showToolsSettings = false
                                    currentDestination = dest
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = null
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(dest.tag)
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                // 其餘 4 個專責主頁籤維持單鍵 ExpressiveFab；總覽頁因官方 FloatingActionButtonMenu 自帶 16dp 邊距，
                // 改於內容層最上方（收合遮罩之上）以 Alignment.BottomEnd + innerPadding 精準對齊，避免與 Scaffold 槽位重複留白
                val isDashboardTab = currentDestination == AppDestination.DASHBOARD
                val isMortgageTab = currentDestination == AppDestination.MORTGAGE
                val isCharityTab = currentDestination == AppDestination.CHARITY
                val isBookkeepingTab = currentDestination == AppDestination.BOOKKEEPING
                if (!isDashboardTab) {
                    ExpressiveFab(
                        onClick = {
                            when {
                                isMortgageTab -> {
                                    editingMortgage = null
                                    showMortgageForm = true
                                }
                                isCharityTab -> {
                                    editingCharity = null
                                    initialCharityKind = CharityDonationKind.RECURRING
                                    showCharityForm = true
                                }
                                isBookkeepingTab -> {
                                    openQuickEntry(
                                        DailyQuickEntryMode.EXPENSE,
                                        LocalDate.now().toString(),
                                        null,
                                        null,
                                        null
                                    )
                                }
                                else -> {
                                    editingInstallment = null
                                    showInstallmentForm = true
                                }
                            }
                        },
                        icon = Icons.Default.Add,
                        contentDescription = stringResource(
                            when {
                                isMortgageTab -> R.string.mortgage_add
                                isCharityTab -> R.string.charity_add
                                isBookkeepingTab -> R.string.daily_add_fab_cd
                                else -> R.string.ledger_add
                            }
                        ),
                        visible = !showToolsSettings,
                        modifier = Modifier.testTag(
                            when {
                                isMortgageTab -> "fab_add_mortgage"
                                isCharityTab -> "fab_add_charity"
                                isBookkeepingTab -> "fab_add_daily_expense"
                                else -> "fab_add_installment"
                            }
                        )
                    )
                }
            }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                if (useNavRail) {
                    val railExpanded = railState.targetValue == WideNavigationRailValue.Expanded
                    val railStateText = stringResource(
                        if (railState.currentValue == WideNavigationRailValue.Expanded) {
                            R.string.nav_rail_state_expanded
                        } else {
                            R.string.nav_rail_state_collapsed
                        }
                    )
                    // innerPadding 已含頂欄與系統列，rail 不再自帶 insets，避免雙重 padding
                    WideNavigationRail(
                        state = railState,
                        windowInsets = WindowInsets(0, 0, 0, 0),
                        header = {
                            ExpressiveIconButton(
                                onClick = {
                                    scope.launch {
                                        if (railExpanded) railState.collapse() else railState.expand()
                                    }
                                },
                                icon = if (railExpanded) {
                                    Icons.AutoMirrored.Filled.MenuOpen
                                } else {
                                    Icons.Default.Menu
                                },
                                contentDescription = stringResource(
                                    if (railExpanded) R.string.nav_rail_collapse else R.string.nav_rail_expand
                                ),
                                style = ExpressiveIconButtonStyle.STANDARD,
                                modifier = Modifier
                                    .padding(start = 24.dp)
                                    .semantics { stateDescription = railStateText }
                            )
                        }
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = !showToolsSettings && currentDestination == dest
                            WideNavigationRailItem(
                                railExpanded = railExpanded,
                                selected = selected,
                                onClick = {
                                    showToolsSettings = false
                                    currentDestination = dest
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = null
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(dest.tag)
                            )
                        }
                        val railHasUpdate = updateState is AppUpdateState.UpdateAvailable
                        WideNavigationRailItem(
                            railExpanded = railExpanded,
                            selected = showToolsSettings,
                            onClick = { showToolsSettings = true },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (railHasUpdate) {
                                            Badge()
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (showToolsSettings) Icons.Filled.Settings else Icons.Outlined.Settings,
                                        contentDescription = stringResource(R.string.nav_tools)
                                    )
                                }
                            },
                            label = {
                                Text(
                                    text = stringResource(R.string.nav_tools),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag("rail_nav_tools")
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    // 主頁籤與工具箱透過轉接層於 SDK 37.2 使用 M3 1.6 FadeThroughNavigationTransitions，SDK 36.1 自動對等降級
                    AnimatedContent(
                        targetState = showToolsSettings to currentDestination,
                        transitionSpec = { compatFadeThroughTransition() },
                        label = "main_tab_transition"
                    ) { (isToolsOpen, destination) ->
                        if (isToolsOpen) {
                            ToolsSettingsScreen(
                                uiState = uiState,
                                preferences = preferences,
                                userEmail = userEmail,
                                userName = userName,
                                isSigningIn = isSigningIn,
                                onGoogleSignInClick = onGoogleSignInClick,
                                onSignOutClick = onSignOutClick,
                                onMigrateGuestClick = {
                                    ledgerViewModel.migrateGuestData { count ->
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                context.getString(R.string.auth_migrated_toast, count)
                                            )
                                        }
                                    }
                                },
                                onThemeChange = ledgerViewModel::setThemeMode,
                                onDynamicColorToggle = ledgerViewModel::setDynamicColorEnabled,
                                onLatinFontChange = ledgerViewModel::setLatinFont,
                                onCjkFontChange = ledgerViewModel::setCjkFont,
                                onLanguageChange = onLanguageApplied,
                                onGlobalReminderToggle = ledgerViewModel::setGlobalReminderEnabled,
                                onReminderLeadDaysChange = ledgerViewModel::setReminderLeadDays,
                                onReminderTimeChange = ledgerViewModel::setReminderTime,
                                onManageBanksClick = {
                                    bankSettingsInitialBankName = null
                                    showBankSettings = true
                                },
                                onEditBankClick = { bankName ->
                                    bankSettingsInitialBankName = bankName
                                    showBankSettings = true
                                },
                                onDeleteBank = handleDeleteBank,
                                onAddCustomCategory = { catName ->
                                    ledgerViewModel.addCustomCategory(catName)
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            context.getString(R.string.custom_category_added_toast, catName)
                                        )
                                    }
                                },
                                onDeleteCustomCategory = { catName ->
                                    ledgerViewModel.removeCustomCategory(catName)
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            context.getString(R.string.custom_category_deleted_toast, catName)
                                        )
                                    }
                                },
                                updateState = updateState,
                                onAutoCheckUpdatesToggle = ledgerViewModel::setAutoCheckUpdates,
                                onCheckForUpdate = {
                                    ledgerViewModel.checkForAppUpdate(silent = false, context = context)
                                },
                                onOpenUpdateDialog = ledgerViewModel::openUpdateDialog,
                                onPreviewCelebration = ledgerViewModel::previewCelebration,
                                onImportInstallments = { items ->
                                    ledgerViewModel.importInstallments(items) {}
                                },
                                onImportBanks = { banks ->
                                    banks.forEach { bank -> ledgerViewModel.saveBankSetting(bank, isNew = false) }
                                },
                                onImportMortgages = { loans ->
                                    ledgerViewModel.importMortgages(loans) {}
                                },
                                onImportCharityDonations = { donations ->
                                    ledgerViewModel.importCharityDonations(donations) {}
                                },
                                onImportIncomeRecords = { records, customCats ->
                                    ledgerViewModel.importIncomeRecords(records, customCats) {}
                                },
                                onImportDailyExpenses = { expenses, templates, customCats, budget ->
                                    ledgerViewModel.importDailyExpensesAndRecurring(
                                        expenses = expenses,
                                        templates = templates,
                                        customCategories = customCats,
                                        monthlyDailyBudget = budget
                                    ) {}
                                },
                                onImportBookkeepingExtras = { accounts, transfers, catBudgets, customSubs ->
                                    ledgerViewModel.importDailyExpensesAndRecurring(
                                        expenses = emptyList(),
                                        templates = emptyList(),
                                        bookkeepingAccounts = accounts,
                                        accountTransfers = transfers,
                                        categoryBudgets = catBudgets,
                                        customSubcategories = customSubs
                                    ) {}
                                },
                                onImportMonthlyOverrides = { fixedOverrides, billOverrides ->
                                    ledgerViewModel.importMonthlyProjectionOverrides(
                                        fixedIncomeDateOverrides = fixedOverrides,
                                        scheduledBillOverrides = billOverrides
                                    )
                                },
                                onToggleIncludeDonations = ledgerViewModel::setIncludeDonationsInDashboard,
                                onToggleIncludeDailyExpenses = ledgerViewModel::setIncludeDailyExpensesInDashboard,
                                onOpenDailyBudgetDialog = { showDailyBudgetDialog = true },
                                onOpenRecurringExpensesDialog = { showRecurringExpensesDialog = true },
                                onOpenCustomExpenseCategoriesDialog = { showCustomExpenseCategoriesDialog = true },
                                onOpenIncomeSheet = { tab ->
                                    initialIncomeSheetTab = tab
                                    showIncomeSheet = true
                                },
                                onToggleIncludeBonusInBurden = ledgerViewModel::setIncludeBonusInBurdenRatio,
                                onDreamSpriteToggle = ledgerViewModel::setDreamSpriteEnabled,
                                aiModelConfigSnapshot = aiModelConfigSnapshot,
                                onSyncAiModelConfigClick = {
                                    scope.launch {
                                        val result = FirebaseAiModelConfigProvider.shared.refreshNow()
                                        val snap = result.snapshot
                                        val toast = when {
                                            result.errorMessage != null -> context.getString(
                                                R.string.ai_model_config_sync_error_toast,
                                                result.errorMessage
                                            )
                                            snap.source == AiModelConfigSource.UNINITIALIZED -> context.getString(
                                                R.string.ai_model_config_sync_unavailable_toast
                                            )
                                            snap.lastFetchStatus == AiModelFetchStatus.THROTTLED -> context.getString(
                                                R.string.ai_model_config_sync_throttled_toast
                                            )
                                            snap.source == AiModelConfigSource.REMOTE && result.activatedNewConfig ->
                                                context.getString(
                                                    R.string.ai_model_config_sync_updated_toast,
                                                    snap.config.spriteScopedPrimaryTemplateId,
                                                    snap.config.statementPrimaryTemplateId
                                                )
                                            snap.source == AiModelConfigSource.REMOTE -> context.getString(
                                                R.string.ai_model_config_sync_remote_uptodate_toast,
                                                snap.config.spriteScopedPrimaryTemplateId,
                                                snap.config.statementPrimaryTemplateId
                                            )
                                            else -> context.getString(
                                                R.string.ai_model_config_sync_default_toast,
                                                snap.config.spriteScopedPrimaryTemplateId,
                                                snap.config.statementPrimaryTemplateId
                                            )
                                        }
                                        snackbarHostState.showSnackbar(toast)
                                    }
                                },
                                onSpriteVoiceStyleChange = ledgerViewModel::setSpriteVoiceStyle,
                                onSaveCustomSpriteStyleNote = ledgerViewModel::saveCustomSpriteStyleNote,
                                coachProfile = coachProfile,
                                onResetAiLearningClick = handleResetAiLearning,
                                onToggleCloudSync = ledgerViewModel::setCloudSyncEnabled,
                                onToggleStatementRulesCloudSync = ledgerViewModel::setStatementRulesCloudSyncEnabled,
                                onSyncNowToCloud = {
                                    ledgerViewModel.syncNowToCloud { res ->
                                        scope.launch {
                                            val toast = res.fold(
                                                onSuccess = { count ->
                                                    context.getString(R.string.cloud_sync_now_success_toast, count)
                                                },
                                                onFailure = { err ->
                                                    err.localizedMessage
                                                        ?: context.getString(R.string.cloud_sync_now_error_toast)
                                                }
                                            )
                                            snackbarHostState.showSnackbar(toast)
                                        }
                                    }
                                },
                                onDeleteStatementRule = { ruleId ->
                                    ledgerViewModel.deleteStatementImportRule(ruleId)
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            context.getString(R.string.statement_rule_deleted_toast)
                                        )
                                    }
                                },
                                onClearAllStatementRules = {
                                    ledgerViewModel.clearAllStatementImportRules {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                context.getString(R.string.statement_rules_cleared_toast)
                                            )
                                        }
                                    }
                                },
                                onImportStatementRules = { rules ->
                                    ledgerViewModel.importStatementImportRules(rules)
                                },
                                onShowMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                        } else {
                            when (destination) {
                                AppDestination.DASHBOARD -> DashboardScreen(
                                    uiState = uiState,
                                    isEnglish = isEnglish,
                                    onManageBanksClick = { showBankSettings = true },
                                    onDeleteBankSetting = handleDeleteBank,
                                    onDonutDimensionChange = ledgerViewModel::updateDonutDimension,
                                    onTimelineRangeChange = ledgerViewModel::updateTimelineRange,
                                    onBankSummarySortChange = ledgerViewModel::updateBankSummarySortOption,
                                    onToggleIncludeMortgages = ledgerViewModel::setIncludeMortgagesInDashboard,
                                    onToggleIncludeDonations = ledgerViewModel::setIncludeDonationsInDashboard,
                                    onToggleIncludeDailyExpenses = ledgerViewModel::setIncludeDailyExpensesInDashboard,
                                    onOpenCharityTab = { currentDestination = AppDestination.CHARITY },
                                    onOpenDailyExpensesTab = { currentDestination = AppDestination.BOOKKEEPING },
                                    onQuickAddDailyExpense = {
                                        openQuickEntry(
                                            DailyQuickEntryMode.EXPENSE,
                                            LocalDate.now().toString(),
                                            null,
                                            null,
                                            null
                                        )
                                    },
                                    onScanInvoiceClick = launchInvoiceScan,
                                    onOpenIncomeSheet = { tab ->
                                        initialIncomeSheetTab = tab
                                        showIncomeSheet = true
                                    },
                                    onToggleIncludeBonusInBurden = ledgerViewModel::setIncludeBonusInBurdenRatio,
                                    onEditInstallment = { item ->
                                        editingInstallment = item
                                        showInstallmentForm = true
                                    },
                                    onEditDailyExpense = { expense ->
                                        openQuickEntry(
                                            DailyQuickEntryMode.EXPENSE,
                                            expense.expenseDate,
                                            expense,
                                            null,
                                            null
                                        )
                                    },
                                    onOpenMortgageTab = { loanId ->
                                        highlightedMortgageId = loanId
                                        currentDestination = AppDestination.MORTGAGE
                                    }
                                )

                                AppDestination.LEDGER -> LedgerScreen(
                                    uiState = uiState,
                                    isEnglish = isEnglish,
                                    onSearchChange = ledgerViewModel::updateSearchQuery,
                                    onBankFilterChange = ledgerViewModel::updateSelectedBank,
                                    onStatusFilterChange = ledgerViewModel::updateStatusFilter,
                                    onSortChange = ledgerViewModel::updateSortOption,
                                    onAdjustPeriod = ledgerViewModel::adjustRemainingPeriods,
                                    onEditItem = { item ->
                                        editingInstallment = item
                                        showInstallmentForm = true
                                    },
                                    onShareItemCard = { item -> shareCardItem = item },
                                    onDeleteItem = ledgerViewModel::deleteInstallment,
                                    highlightedItemId = highlightedInstallmentId,
                                    onHighlightConsumed = { highlightedInstallmentId = null }
                                )

                                AppDestination.MORTGAGE -> MortgageScreen(
                                    portfolio = uiState.mortgagePortfolio,
                                    onAddMortgageClick = {
                                        editingMortgage = null
                                        showMortgageForm = true
                                    },
                                    onOpenDetail = { summary -> detailMortgageId = summary.loan.id },
                                    onEditLoan = { loan ->
                                        editingMortgage = loan
                                        showMortgageForm = true
                                    },
                                    onDeleteLoan = { loan ->
                                        ledgerViewModel.deleteMortgage(loan.id)
                                        if (detailMortgageId == loan.id) detailMortgageId = null
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                context.getString(R.string.mortgage_deleted_toast, loan.loanName)
                                            )
                                        }
                                    },
                                    onOpenPrepayment = { summary -> prepayMortgageId = summary.loan.id },
                                    onOpenRateChange = { summary -> rateMortgageId = summary.loan.id },
                                    onOpenReconcile = { summary -> reconcileMortgageTarget = summary.loan.id to null },
                                    highlightedLoanId = highlightedMortgageId,
                                    onHighlightConsumed = { highlightedMortgageId = null }
                                )

                                AppDestination.CHARITY -> CharityScreen(
                                    portfolio = uiState.charityPortfolio,
                                    selectedFilter = uiState.charityFilter,
                                    onFilterChange = ledgerViewModel::updateCharityFilter,
                                    selectedSortOption = uiState.charitySortOption,
                                    onSortOptionChange = ledgerViewModel::updateCharitySortOption,
                                    onAddDonation = { kind ->
                                        editingCharity = null
                                        initialCharityKind = kind
                                        showCharityForm = true
                                    },
                                    onEditDonation = { donation ->
                                        editingCharity = donation
                                        initialCharityKind = donation.kind
                                        showCharityForm = true
                                    },
                                    onAdjustAmount = { donation ->
                                        adjustAmountCharity = donation
                                    },
                                    onTogglePause = { donation ->
                                        ledgerViewModel.togglePauseCharityDonation(donation) { isNowPaused ->
                                            scope.launch {
                                                snackbarHostState.showSnackbar(
                                                    context.getString(
                                                        if (isNowPaused) R.string.charity_paused_toast
                                                        else R.string.charity_resumed_toast,
                                                        donation.organizationName
                                                    )
                                                )
                                            }
                                        }
                                    },
                                    onDeleteDonation = { donation ->
                                        ledgerViewModel.deleteCharityDonation(donation.id)
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                context.getString(R.string.charity_deleted_toast, donation.organizationName)
                                            )
                                        }
                                    }
                                )

                                AppDestination.BOOKKEEPING -> DailyExpenseLedgerSection(
                                    uiState = uiState,
                                    isEnglish = isEnglish,
                                    onSelectMonth = ledgerViewModel::setSelectedExpenseMonth,
                                    onViewModeChange = ledgerViewModel::setDailyLedgerViewMode,
                                    onSelectCalendarDate = ledgerViewModel::setSelectedCalendarDateIso,
                                    onSearchChange = ledgerViewModel::updateDailyExpenseSearchQuery,
                                    onCategoryFilterChange = ledgerViewModel::updateDailyExpenseCategoryFilter,
                                    onAccountFilterChange = ledgerViewModel::updateDailyExpenseAccountFilter,
                                    onTagFilterChange = ledgerViewModel::updateDailyExpenseTagFilter,
                                    onClearFilters = ledgerViewModel::clearDailyExpenseFilters,
                                    onDrillDownToList = { cat, acctId, tag ->
                                        ledgerViewModel.drillDownToDailyList(
                                            category = cat,
                                            accountId = acctId,
                                            tag = tag
                                        )
                                    },
                                    onToggleIncludeInDashboard = ledgerViewModel::setIncludeDailyExpensesInDashboard,
                                    onOpenQuickEntryForDate = { dateIso ->
                                        openQuickEntry(
                                            DailyQuickEntryMode.EXPENSE,
                                            dateIso,
                                            null,
                                            null,
                                            null
                                        )
                                    },
                                    onOpenQuickTransfer = {
                                        openQuickEntry(
                                            DailyQuickEntryMode.TRANSFER,
                                            LocalDate.now().toString(),
                                            null,
                                            null,
                                            null
                                        )
                                    },
                                    onPayCardBill = { cardSummary ->
                                        quickEntryMode = DailyQuickEntryMode.TRANSFER
                                        quickEntryDateIso = LocalDate.now().toString()
                                        editingDailyExpense = null
                                        editingAccountTransfer = null
                                        editingIncomeRecord = null
                                        scannedInvoiceData = null
                                        quickEntryPrefilledTransferToId = cardSummary.account.id
                                        quickEntryPrefilledTransferAmount = cardSummary.currentBalance.coerceAtLeast(0L).takeIf { it > 0L }
                                        quickEntryPrefilledNotes = context.getString(
                                            R.string.quick_entry_pay_card_bill_note_fmt,
                                            cardSummary.account.name
                                        )
                                        showQuickEntrySheet = true
                                    },
                                    onScanInvoiceClick = launchInvoiceScan,
                                    onEditExpense = { expense ->
                                        openQuickEntry(
                                            DailyQuickEntryMode.EXPENSE,
                                            expense.expenseDate,
                                            expense,
                                            null,
                                            null
                                        )
                                    },
                                    onDeleteExpenseWithUndo = { expense ->
                                        ledgerViewModel.deleteDailyExpense(expense.id)
                                        val displayTitle = expense.title.ifBlank {
                                            DailyExpenseCategory.displayLabel(expense.category, isEnglish = isEnglish)
                                        }
                                        scope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            val result = snackbarHostState.showSnackbar(
                                                message = context.getString(
                                                    R.string.bookkeeping_deleted_expense_msg,
                                                    displayTitle
                                                ),
                                                actionLabel = context.getString(R.string.bookkeeping_action_undo),
                                                duration = SnackbarDuration.Short
                                            )
                                            if (result == SnackbarResult.ActionPerformed) {
                                                ledgerViewModel.restoreDailyExpense(expense)
                                            }
                                        }
                                    },
                                    onEditTransfer = { transfer ->
                                        openQuickEntry(
                                            DailyQuickEntryMode.TRANSFER,
                                            transfer.transferDate,
                                            null,
                                            transfer,
                                            null
                                        )
                                    },
                                    onDeleteTransferWithUndo = { transfer ->
                                        ledgerViewModel.deleteAccountTransfer(transfer.id)
                                        scope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            val result = snackbarHostState.showSnackbar(
                                                message = context.getString(R.string.bookkeeping_deleted_transfer_msg),
                                                actionLabel = context.getString(R.string.bookkeeping_action_undo),
                                                duration = SnackbarDuration.Short
                                            )
                                            if (result == SnackbarResult.ActionPerformed) {
                                                ledgerViewModel.restoreAccountTransfer(transfer)
                                            }
                                        }
                                    },
                                    onEditIncome = { record ->
                                        quickEntryMode = DailyQuickEntryMode.INCOME
                                        quickEntryDateIso = record.receivedDate
                                        editingDailyExpense = null
                                        editingAccountTransfer = null
                                        editingIncomeRecord = record
                                        editingFixedIncomeCycle = null
                                        scannedInvoiceData = null
                                        quickEntryPrefilledTransferToId = null
                                        quickEntryPrefilledTransferAmount = null
                                        quickEntryPrefilledNotes = null
                                        showQuickEntrySheet = true
                                    },
                                    onEditFixedIncome = { record, cycle ->
                                        quickEntryMode = DailyQuickEntryMode.INCOME
                                        quickEntryDateIso = record.receivedDate
                                        editingDailyExpense = null
                                        editingAccountTransfer = null
                                        editingIncomeRecord = record
                                        editingFixedIncomeCycle = cycle
                                        scannedInvoiceData = null
                                        quickEntryPrefilledTransferToId = null
                                        quickEntryPrefilledTransferAmount = null
                                        quickEntryPrefilledNotes = null
                                        showQuickEntrySheet = true
                                    },
                                    onDeleteIncomeWithUndo = { record ->
                                        ledgerViewModel.deleteIncomeRecord(record.id)
                                        scope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            val result = snackbarHostState.showSnackbar(
                                                message = context.getString(
                                                    R.string.bookkeeping_deleted_income_msg,
                                                    record.title
                                                ),
                                                actionLabel = context.getString(R.string.bookkeeping_action_undo),
                                                duration = SnackbarDuration.Short
                                            )
                                            if (result == SnackbarResult.ActionPerformed) {
                                                ledgerViewModel.restoreIncomeRecord(record)
                                            }
                                        }
                                    },
                                    onEditScheduledBill = { bill ->
                                        editingScheduledBill = bill
                                    },
                                    onOpenAddAccount = {
                                        editingBookkeepingAccount = null
                                        quickAddAccountPrefillType = null
                                        quickAddAccountPrefillBankName = ""
                                        showAccountFormDialog = true
                                    },
                                    onEditAccount = { account ->
                                        editingBookkeepingAccount = account
                                        quickAddAccountPrefillType = null
                                        quickAddAccountPrefillBankName = ""
                                        showAccountFormDialog = true
                                    },
                                    onOpenBudgetDialog = { showDailyBudgetDialog = true },
                                    onOpenCategoryBudgetsDialog = { showCategoryBudgetsDialog = true },
                                    onOpenRecurringDialog = { showRecurringExpensesDialog = true },
                                    onOpenCustomCategoriesDialog = { showCustomExpenseCategoriesDialog = true },
                                    onOpenSubcategoriesDialog = { showSubcategoryManagerDialog = true },
                                    onExportDailyCsv = {
                                        val selectedYm = uiState.filters.selectedExpenseMonth
                                        val targetExpenses = uiState.dailyExpenses
                                            .filter { exp ->
                                                val parsed = DailyExpenseEngine.parseLocalDate(exp.expenseDate)
                                                parsed != null && java.time.YearMonth.from(parsed) == selectedYm
                                            }
                                            .ifEmpty { uiState.dailyExpenses }
                                        val csv = ExportImportCodec.toDailyExpensesCsvUtf8(
                                            expenses = targetExpenses,
                                            isEnglish = isEnglish
                                        )
                                        ShareCardRenderer.shareTextFile(
                                            context = context,
                                            fileName = "daily_expenses_${uiState.filters.selectedExpenseMonth}.csv",
                                            mimeType = "text/csv",
                                            content = csv
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
                }
                // 總覽快速新增選單展開時覆蓋柔和半透明遮罩，使用 M3 Expressive fastEffectsSpec 淡入淡出
                val scrimFadeSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
                AnimatedVisibility(
                    visible = dashboardFabMenuExpanded &&
                        currentDestination == AppDestination.DASHBOARD &&
                        !showToolsSettings,
                    enter = fadeIn(scrimFadeSpec),
                    exit = fadeOut(scrimFadeSpec)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.24f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClickLabel = stringResource(R.string.dashboard_fab_menu_close_cd)
                            ) {
                                dashboardFabMenuExpanded = false
                            }
                            .testTag("dashboard_fab_menu_scrim")
                    )
                }
                // 總覽頁官方 M3 Expressive FAB Menu：置於收合遮罩之上，上為「記一筆小帳」、下為「新增分期」方便單手點選
                if (currentDestination == AppDestination.DASHBOARD) {
                    val dailyExpenseLabel = stringResource(R.string.dashboard_fab_add_daily_expense)
                    val installmentLabel = stringResource(R.string.dashboard_fab_add_installment)
                    ExpressiveFabMenu(
                        expanded = dashboardFabMenuExpanded,
                        onExpandedChange = { dashboardFabMenuExpanded = it },
                        actions = listOf(
                            ExpressiveFabMenuAction(
                                label = dailyExpenseLabel,
                                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                                testTag = "fab_menu_daily_expense",
                                onClick = {
                                    openQuickEntry(
                                        DailyQuickEntryMode.EXPENSE,
                                        LocalDate.now().toString(),
                                        null,
                                        null,
                                        null
                                    )
                                }
                            ),
                            ExpressiveFabMenuAction(
                                label = installmentLabel,
                                icon = Icons.Default.CreditCard,
                                testTag = "fab_menu_installment",
                                onClick = {
                                    editingInstallment = null
                                    showInstallmentForm = true
                                }
                            )
                        ),
                        openContentDescription = stringResource(R.string.dashboard_fab_menu_open_cd),
                        closeContentDescription = stringResource(R.string.dashboard_fab_menu_close_cd),
                        visible = !showToolsSettings,
                        toggleTestTag = "fab_dashboard_menu_toggle",
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(innerPadding)
                    )
                }
            }
        }

        // 圓夢小精靈可拖曳懸浮層與「區間／銀行範圍分析＋多輪追問工作表」
        DreamSpriteOverlay(
            uiState = spriteUiState,
            enabled = preferences.dreamSpriteEnabled,
            referenceYearMonth = spriteRefYm,
            minYearMonth = spriteMinYearMonth,
            availableBanks = uiState.availableBanks,
            onSpriteTapped = {
                dashboardFabMenuExpanded = false
                dreamSpriteViewModel.onSpriteTapped(spriteRawInput, spriteRuntimeConfig)
            },
            onCloseSheet = dreamSpriteViewModel::closeSheet,
            onOpenScopePicker = dreamSpriteViewModel::openScopePicker,
            onCloseScopePicker = dreamSpriteViewModel::closeScopePicker,
            onScopePickerDirtyChange = dreamSpriteViewModel::setScopePickerDirty,
            onApplyScopeAndAnalyze = { nextScope ->
                dreamSpriteViewModel.applyScopeAndAnalyze(nextScope, spriteRawInput, spriteRuntimeConfig)
            },
            onStartAnalysisClick = {
                dreamSpriteViewModel.applyScopeAndAnalyze(
                    spriteUiState.selectedScope,
                    spriteRawInput,
                    spriteRuntimeConfig
                )
            },
            onSelectThread = { threadId ->
                dreamSpriteViewModel.selectThread(threadId, spriteRawInput, spriteTodayDate)
            },
            onSelectVoiceStyle = { style ->
                ledgerViewModel.setSpriteVoiceStyle(style)
                dreamSpriteViewModel.selectVoiceStyle(style)
            },
            onComposerDraftChange = dreamSpriteViewModel::updateComposerDraft,
            onSendFollowUp = { question ->
                dreamSpriteViewModel.sendFollowUp(question, spriteRawInput, spriteRuntimeConfig)
            },
            onFocusRecord = { type, id ->
                dreamSpriteViewModel.closeSheet()
                handleFocusRecord(type, id)
            },
            onGapFillAnswer = { gapPrompt, choiceIdx ->
                when (gapPrompt.gapType) {
                    io.github.bojiunwang.dreambar.domain.model.GapFillType.MORTGAGE_LOCK_IN -> {
                        val (months, rate) = when (choiceIdx) {
                            1 -> 24 to 1.0
                            2 -> 36 to 1.0
                            else -> 0 to 0.0
                        }
                        ledgerViewModel.updateMortgageLockIn(gapPrompt.targetRecordId, months, rate)
                    }

                    io.github.bojiunwang.dreambar.domain.model.GapFillType.INSTALLMENT_ZERO_APR -> {
                        ledgerViewModel.updateInstallmentZeroAprConfirmation(
                            gapPrompt.targetRecordId,
                            choiceIdx == 0
                        )
                    }
                }
                dreamSpriteViewModel.markGapFillAnswered(gapPrompt)
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.sprite_gap_saved_toast)
                    )
                }
            },
            onOpenIncomeSheet = {
                dreamSpriteViewModel.closeSheet()
                initialIncomeSheetTab = IncomeSheetTab.RECORDS
                showIncomeSheet = true
            },
            onOpenWhatIfSandbox = {
                dreamSpriteViewModel.openWhatIfSandbox(spriteRawInput, spriteTodayDate)
            },
            onSelectWhatIfMode = { mode ->
                dreamSpriteViewModel.selectWhatIfMode(mode, spriteRawInput, spriteTodayDate)
            },
            onWhatIfMortgagePrepayChange = { extra, strategy ->
                dreamSpriteViewModel.updateWhatIfMortgagePrepay(extra, strategy, spriteRawInput, spriteTodayDate)
            },
            onWhatIfNewInstallmentChange = { total, periods ->
                dreamSpriteViewModel.updateWhatIfNewInstallment(total, periods, spriteRawInput, spriteTodayDate)
            },
            onWhatIfConfirmAskAi = {
                dreamSpriteViewModel.submitWhatIfToAi(spriteRawInput, spriteRuntimeConfig)
            },
            onCloseWhatIfSandbox = dreamSpriteViewModel::closeWhatIfSandbox
        )
    }

    if (showInstallmentForm) {
        InstallmentFormDialog(
            initialItem = editingInstallment,
            existingBanks = uiState.availableBanks,
            bankSettings = uiState.bankSettings,
            customCategories = uiState.customCategories,
            isEnglish = isEnglish,
            onDismiss = { showInstallmentForm = false },
            onSave = { item, isNew ->
                ledgerViewModel.saveInstallment(item, isNew) {
                    showInstallmentForm = false
                }
            },
            creditCardAccounts = uiState.bookkeepingAccounts.filter {
                it.active && it.type == io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType.CREDIT_CARD
            }
        )
    }

    editingScheduledBill?.let { activeBill ->
        ScheduledBillOverrideSheet(
            bill = activeBill,
            accounts = uiState.bookkeepingAccounts,
            onSaveOverride = { bill, override ->
                ledgerViewModel.saveScheduledBillOverride(bill, override) {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.scheduled_bill_override_saved_toast)
                        )
                    }
                }
            },
            onResetOverride = { bill ->
                ledgerViewModel.resetScheduledBillOverride(bill.overrideKey) {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.scheduled_bill_override_reset_toast)
                        )
                    }
                }
            },
            onOpenSourceEditor = { bill ->
                when (bill.kind) {
                    ScheduledBillKind.MORTGAGE -> {
                        val target = uiState.mortgages.firstOrNull { it.id == bill.sourceId }
                        if (target != null) {
                            editingMortgage = target
                            showMortgageForm = true
                        }
                    }
                    ScheduledBillKind.INSTALLMENT -> {
                        val target = uiState.installments.firstOrNull { it.id == bill.sourceId }
                        if (target != null) {
                            editingInstallment = target
                            showInstallmentForm = true
                        }
                    }
                    ScheduledBillKind.CHARITY -> {
                        val target = uiState.charityDonations.firstOrNull { it.id == bill.sourceId }
                        if (target != null) {
                            editingCharity = target
                            initialCharityKind = target.kind
                            showCharityForm = true
                        }
                    }
                    ScheduledBillKind.CREDIT_CARD_BILL -> {
                        bankSettingsInitialBankName = bill.bankName.ifBlank { bill.sourceId }
                        showBankSettings = true
                    }
                }
            },
            onDismiss = { editingScheduledBill = null }
        )
    }

    if (showBankSettings) {
        BankSettingsDialog(
            bankSettings = uiState.bankSettings,
            existingBanks = uiState.availableBanks,
            unconfiguredBanks = uiState.unconfiguredCycleBanks,
            initialSelectedBankName = bankSettingsInitialBankName,
            accounts = uiState.bookkeepingAccounts,
            isEnglish = isEnglish,
            onQuickAddAccountForBank = { accountType, bankName ->
                editingBookkeepingAccount = null
                quickAddAccountPrefillType = accountType
                quickAddAccountPrefillBankName = bankName
                showAccountFormDialog = true
            },
            onEditAccount = { account ->
                editingBookkeepingAccount = account
                quickAddAccountPrefillType = null
                quickAddAccountPrefillBankName = ""
                showAccountFormDialog = true
            },
            onBindExistingAccountToBank = { account, bankName ->
                val updated = account.copy(
                    linkedBankName = bankName.trim(),
                    updatedAt = System.currentTimeMillis()
                )
                ledgerViewModel.saveBookkeepingAccount(updated, isNew = false) {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.bank_account_bound_toast, account.name, bankName)
                        )
                    }
                }
            },
            onDismiss = {
                showBankSettings = false
                bankSettingsInitialBankName = null
            },
            onSaveBank = ledgerViewModel::saveBankSetting,
            onDeleteBank = ledgerViewModel::deleteBankSetting,
            onSavedFeedback = { bankName ->
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.bank_saved_toast, bankName)
                    )
                }
            },
            onDeletedFeedback = { bankName ->
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.bank_deleted_toast, bankName)
                    )
                }
            }
        )
    }

    val targetShareItem = shareCardItem
    if (targetShareItem != null) {
        val bankSetting = uiState.bankSettings.firstOrNull {
            it.bankName.trim().equals(targetShareItem.bankName.trim(), ignoreCase = true)
        }
        ShareCardDialog(
            item = targetShareItem,
            bankSetting = bankSetting,
            isEnglish = isEnglish,
            onDismiss = { shareCardItem = null }
        )
    }

    val activeCelebration = uiState.activeCelebration
    if (activeCelebration != null) {
        PayoffCelebrationModal(
            event = activeCelebration,
            onDismiss = ledgerViewModel::dismissCelebration
        )
    }

    if (showMortgageForm) {
        MortgageFormDialog(
            initialLoan = editingMortgage,
            existingBanks = uiState.availableBanks,
            onDismiss = { showMortgageForm = false },
            onSave = { loan, isNew ->
                ledgerViewModel.saveMortgage(loan, isNew) {
                    showMortgageForm = false
                    val savedMsg = context.getString(R.string.mortgage_saved_toast, loan.loanName)
                    if (isNew || uiState.activeCelebration != null) {
                        // 新增築巢計劃會觸發慶祝動畫，改於動畫結束後顯示 Toast
                        pendingPostCelebrationToast = savedMsg
                    } else {
                        scope.launch { snackbarHostState.showSnackbar(savedMsg) }
                    }
                }
            }
        )
    }

    val activeDetailSummary = detailMortgageId?.let { targetId ->
        uiState.mortgagePortfolio.loanSummaries.firstOrNull { it.loan.id == targetId }
    }
    if (activeDetailSummary != null) {
        MortgageDetailDialog(
            summary = activeDetailSummary,
            onDismiss = { detailMortgageId = null },
            onEditLoan = {
                editingMortgage = activeDetailSummary.loan
                showMortgageForm = true
            },
            onOpenPrepayment = { prepayMortgageId = activeDetailSummary.loan.id },
            onOpenRateChange = { rateMortgageId = activeDetailSummary.loan.id },
            onOpenReconcile = { period -> reconcileMortgageTarget = activeDetailSummary.loan.id to period },
            onRemovePrepayment = { prepaymentId ->
                ledgerViewModel.removeMortgagePrepayment(activeDetailSummary.loan, prepaymentId)
            },
            onRemoveRateSegment = { segmentId ->
                ledgerViewModel.removeMortgageRateSegment(activeDetailSummary.loan, segmentId)
            }
        )
    }

    val activePrepaySummary = prepayMortgageId?.let { targetId ->
        uiState.mortgagePortfolio.loanSummaries.firstOrNull { it.loan.id == targetId }
    }
    if (activePrepaySummary != null) {
        MortgagePrepaymentDialog(
            summary = activePrepaySummary,
            onDismiss = { prepayMortgageId = null },
            onConfirm = { prepayment ->
                ledgerViewModel.addMortgagePrepayment(activePrepaySummary.loan, prepayment) {
                    prepayMortgageId = null
                    // 提前還款同樣會觸發慶祝動畫，待動畫關閉後再顯示儲存成功 Toast
                    pendingPostCelebrationToast = context.getString(
                        R.string.mortgage_saved_toast,
                        activePrepaySummary.loan.loanName
                    )
                }
            }
        )
    }

    val activeRateSummary = rateMortgageId?.let { targetId ->
        uiState.mortgagePortfolio.loanSummaries.firstOrNull { it.loan.id == targetId }
    }
    if (activeRateSummary != null) {
        MortgageRateChangeDialog(
            loan = activeRateSummary.loan,
            currentPeriod = activeRateSummary.currentPeriodIndex,
            onDismiss = { rateMortgageId = null },
            onAddSegment = { segment ->
                ledgerViewModel.upsertMortgageRateSegment(activeRateSummary.loan, segment) {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.mortgage_saved_toast, activeRateSummary.loan.loanName)
                        )
                    }
                }
            },
            onRemoveSegment = { segmentId ->
                ledgerViewModel.removeMortgageRateSegment(activeRateSummary.loan, segmentId)
            }
        )
    }

    val activeReconcileTarget = reconcileMortgageTarget
    val activeReconcileSummary = activeReconcileTarget?.first?.let { targetId ->
        uiState.mortgagePortfolio.loanSummaries.firstOrNull { it.loan.id == targetId }
    }
    if (activeReconcileTarget != null && activeReconcileSummary != null) {
        MortgageReconcileDialog(
            summary = activeReconcileSummary,
            initialPeriod = activeReconcileTarget.second,
            onDismiss = { reconcileMortgageTarget = null },
            onSave = { bankActualMonthlyPayment, periodOverride, removePeriodOverrideFor ->
                ledgerViewModel.updateMortgageBankReconciliation(
                    loan = activeReconcileSummary.loan,
                    bankActualMonthlyPayment = bankActualMonthlyPayment,
                    periodOverride = periodOverride,
                    removePeriodOverrideFor = removePeriodOverrideFor
                ) {
                    reconcileMortgageTarget = null
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.mortgage_saved_toast, activeReconcileSummary.loan.loanName)
                        )
                    }
                }
            }
        )
    }

    if (showCharityForm) {
        CharityDonationFormDialog(
            initialDonation = editingCharity,
            initialKind = initialCharityKind,
            existingBanks = uiState.availableBanks,
            bankSettings = uiState.bankSettings,
            onDismiss = { showCharityForm = false },
            onSave = { donation, isNew ->
                ledgerViewModel.saveCharityDonation(donation, isNew) {
                    showCharityForm = false
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.charity_saved_toast, donation.organizationName)
                        )
                    }
                }
            }
        )
    }

    val activeAdjustCharity = adjustAmountCharity
    if (activeAdjustCharity != null) {
        val numFmt = remember { java.text.NumberFormat.getNumberInstance(java.util.Locale.US) }
        CharityAdjustAmountDialog(
            donation = activeAdjustCharity,
            onDismiss = { adjustAmountCharity = null },
            onConfirm = { newAmount, effectiveYm, note ->
                ledgerViewModel.adjustCharityDonationAmount(
                    donation = activeAdjustCharity,
                    newAmount = newAmount,
                    effectiveYearMonth = effectiveYm,
                    note = note
                ) {
                    adjustAmountCharity = null
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(
                                R.string.charity_amount_adjusted_toast,
                                effectiveYm.toString(),
                                numFmt.format(newAmount)
                            )
                        )
                    }
                }
            }
        )
    }

    if (showIncomeSheet) {
        IncomeManagementSheet(
            portfolio = uiState.incomePortfolio,
            customIncomeCategories = uiState.customIncomeCategories,
            isEnglish = isEnglish,
            initialTab = initialIncomeSheetTab,
            onDismiss = { showIncomeSheet = false },
            onSaveIncomeRecord = { record, isNew ->
                ledgerViewModel.saveIncomeRecord(record, isNew) {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.income_saved_toast, record.title)
                        )
                    }
                }
            },
            onToggleIncomeActive = ledgerViewModel::toggleIncomeRecordActive,
            onDeleteIncomeRecord = { record ->
                ledgerViewModel.deleteIncomeRecord(record.id)
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.income_deleted_toast, record.title)
                    )
                }
            },
            onToggleIncludeBonusInBurden = ledgerViewModel::setIncludeBonusInBurdenRatio,
            onAddCustomCategory = { catName ->
                ledgerViewModel.addCustomIncomeCategory(catName)
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.income_cat_added_toast, catName)
                    )
                }
            },
            onRenameCustomCategory = { oldName, newName ->
                ledgerViewModel.renameCustomIncomeCategory(oldName, newName)
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.income_cat_renamed_toast, newName)
                    )
                }
            },
            onDeleteCustomCategory = { catName ->
                ledgerViewModel.removeCustomIncomeCategory(catName)
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.income_cat_deleted_toast, catName)
                    )
                }
            }
        )
    }

    if (showQuickEntrySheet) {
        val accountBalances = remember(uiState.dailyExpensePortfolio.accountSummaries) {
            uiState.dailyExpensePortfolio.accountSummaries.associate { it.account.id to it.currentBalance }
        }
        DailyQuickEntrySheet(
            initialMode = quickEntryMode,
            initialDateIso = quickEntryDateIso,
            editingExpense = editingDailyExpense,
            editingTransfer = editingAccountTransfer,
            editingIncome = editingIncomeRecord,
            editingFixedIncomeCycle = editingFixedIncomeCycle,
            defaultFixedIncomeDay = editingIncomeRecord?.takeIf { it.isFixedMonthly }?.let { rec ->
                uiState.incomeRecords.firstOrNull { it.id == rec.id }?.receivedDate?.let { raw ->
                    DailyExpenseEngine.parseLocalDate(raw)?.dayOfMonth
                }
            },
            prefilledInvoice = scannedInvoiceData,
            prefilledTransferToAccountId = quickEntryPrefilledTransferToId,
            prefilledTransferAmount = quickEntryPrefilledTransferAmount,
            prefilledNotes = quickEntryPrefilledNotes,
            accounts = uiState.bookkeepingAccounts,
            accountBalances = accountBalances,
            lastAccountId = preferences.lastDailyAccountId,
            customExpenseCategories = uiState.customExpenseCategories,
            customSubcategories = uiState.customSubcategories,
            customIncomeCategories = uiState.customIncomeCategories,
            quickTemplates = uiState.dailyExpensePortfolio.quickTemplates,
            recentItemSuggestionsByCategory = uiState.dailyExpensePortfolio.recentItemSuggestionsByCategory,
            allUsedTags = uiState.dailyExpensePortfolio.allUsedTags,
            existingBanks = uiState.availableBanks,
            bankSettings = uiState.bankSettings,
            isEnglish = isEnglish,
            onScanInvoiceClick = launchInvoiceScan,
            onAddCustomSubcategory = { categoryKey, sub ->
                ledgerViewModel.addCustomSubcategory(categoryKey, sub)
            },
            onQuickCreateCreditCard = { bankName ->
                val trimmedBank = bankName.trim()
                if (trimmedBank.isNotEmpty()) {
                    val cardName = io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
                        .suggestCardAccountName(trimmedBank, isEnglish)
                    val newCard = BookkeepingAccount(
                        id = "acc_card_${java.util.UUID.randomUUID().toString().replace("-", "").take(10)}",
                        name = cardName,
                        type = io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType.CREDIT_CARD,
                        initialBalance = 0L,
                        linkedBankName = trimmedBank,
                        includeInNetWorth = true,
                        active = true,
                        sortOrder = uiState.bookkeepingAccounts.size
                    )
                    ledgerViewModel.saveBookkeepingAccount(newCard, isNew = true) {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.quick_entry_created_card_toast, cardName)
                            )
                        }
                    }
                }
            },
            onSaveExpense = { expense, isNew, continueAdding ->
                ledgerViewModel.saveDailyExpense(expense, isNew) {
                    if (continueAdding) {
                        editingDailyExpense = null
                        scannedInvoiceData = null
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.quick_entry_saved_next_toast)
                            )
                        }
                    } else {
                        showQuickEntrySheet = false
                        editingDailyExpense = null
                        scannedInvoiceData = null
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.daily_saved_toast, expense.title)
                            )
                        }
                    }
                }
            },
            onSaveIncome = { record, isNew, continueAdding ->
                val fixedCycle = editingFixedIncomeCycle
                val originalFixed = editingIncomeRecord?.takeIf { it.isFixedMonthly && !fixedCycle.isNullOrBlank() }
                    ?.let { ed -> uiState.incomeRecords.firstOrNull { it.id == ed.id } ?: ed }
                if (originalFixed != null && !fixedCycle.isNullOrBlank()) {
                    ledgerViewModel.saveFixedIncomeMonthlyAdjustment(
                        originalRecord = originalFixed,
                        updatedRecord = record,
                        cycleYearMonth = fixedCycle
                    ) {
                        showQuickEntrySheet = false
                        editingIncomeRecord = null
                        editingFixedIncomeCycle = null
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(
                                    R.string.income_fixed_date_saved_toast,
                                    fixedCycle,
                                    record.title,
                                    record.receivedDate
                                )
                            )
                        }
                    }
                } else {
                    ledgerViewModel.saveIncomeRecord(record, isNew = isNew) {
                        if (continueAdding) {
                            editingIncomeRecord = null
                            editingFixedIncomeCycle = null
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    context.getString(R.string.quick_entry_saved_next_toast)
                                )
                            }
                        } else {
                            showQuickEntrySheet = false
                            editingIncomeRecord = null
                            editingFixedIncomeCycle = null
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    context.getString(R.string.income_saved_toast, record.title)
                                )
                            }
                        }
                    }
                }
            },
            onSaveTransfer = { transfer, isNew, continueAdding ->
                ledgerViewModel.saveAccountTransfer(transfer, isNew) {
                    editingAccountTransfer = null
                    quickEntryPrefilledTransferToId = null
                    quickEntryPrefilledTransferAmount = null
                    quickEntryPrefilledNotes = null
                    if (continueAdding) {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.quick_entry_saved_next_toast)
                            )
                        }
                    } else {
                        showQuickEntrySheet = false
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.bookkeeping_transfer_saved_toast)
                            )
                        }
                    }
                }
            },
            onDeleteExpense = { expense ->
                showQuickEntrySheet = false
                editingDailyExpense = null
                ledgerViewModel.deleteDailyExpense(expense.id)
                val displayTitle = expense.title.ifBlank {
                    DailyExpenseCategory.displayLabel(expense.category, isEnglish = isEnglish)
                }
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val result = snackbarHostState.showSnackbar(
                        message = context.getString(R.string.bookkeeping_deleted_expense_msg, displayTitle),
                        actionLabel = context.getString(R.string.bookkeeping_action_undo),
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        ledgerViewModel.restoreDailyExpense(expense)
                    }
                }
            },
            onDeleteTransfer = { transfer ->
                showQuickEntrySheet = false
                editingAccountTransfer = null
                ledgerViewModel.deleteAccountTransfer(transfer.id)
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val result = snackbarHostState.showSnackbar(
                        message = context.getString(R.string.bookkeeping_deleted_transfer_msg),
                        actionLabel = context.getString(R.string.bookkeeping_action_undo),
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        ledgerViewModel.restoreAccountTransfer(transfer)
                    }
                }
            },
            onDeleteIncome = { record ->
                showQuickEntrySheet = false
                editingIncomeRecord = null
                ledgerViewModel.deleteIncomeRecord(record.id)
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val result = snackbarHostState.showSnackbar(
                        message = context.getString(R.string.bookkeeping_deleted_income_msg, record.title),
                        actionLabel = context.getString(R.string.bookkeeping_action_undo),
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        ledgerViewModel.restoreIncomeRecord(record)
                    }
                }
            },
            onDismiss = {
                showQuickEntrySheet = false
                editingDailyExpense = null
                editingAccountTransfer = null
                editingIncomeRecord = null
                scannedInvoiceData = null
                quickEntryPrefilledTransferToId = null
                quickEntryPrefilledTransferAmount = null
                quickEntryPrefilledNotes = null
            }
        )
    }

    if (showAccountFormDialog) {
        BookkeepingAccountFormDialog(
            initialAccount = editingBookkeepingAccount,
            existingBanks = uiState.availableBanks,
            canDelete = uiState.bookkeepingAccounts.size > 1,
            isEnglish = isEnglish,
            initialPrefillType = quickAddAccountPrefillType,
            initialPrefillBankName = quickAddAccountPrefillBankName,
            onDismiss = {
                showAccountFormDialog = false
                editingBookkeepingAccount = null
                quickAddAccountPrefillType = null
                quickAddAccountPrefillBankName = ""
            },
            onSave = { account, isNew ->
                ledgerViewModel.saveBookkeepingAccount(account, isNew) {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.bookkeeping_account_saved_toast, account.name)
                        )
                    }
                }
            },
            onDelete = { accountId ->
                ledgerViewModel.deleteBookkeepingAccount(accountId)
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.bookkeeping_account_deleted_toast)
                    )
                }
            }
        )
    }

    if (showCategoryBudgetsDialog) {
        val allCategories = remember(uiState.customExpenseCategories) {
            DailyExpenseCategory.entries.map { it.name } + uiState.customExpenseCategories
        }
        val spentByCategory = remember(uiState.dailyExpensePortfolio.categoryBreakdown) {
            uiState.dailyExpensePortfolio.categoryBreakdown.associate { it.category to it.totalAmount }
        }
        CategoryBudgetsDialog(
            categories = allCategories,
            currentBudgets = uiState.categoryBudgets,
            spentByCategory = spentByCategory,
            isEnglish = isEnglish,
            onSetCategoryBudget = ledgerViewModel::setCategoryBudget,
            onDismiss = { showCategoryBudgetsDialog = false }
        )
    }

    if (showSubcategoryManagerDialog) {
        val allCategories = remember(uiState.customExpenseCategories) {
            DailyExpenseCategory.entries.map { it.name } + uiState.customExpenseCategories
        }
        SubcategoryManagerDialog(
            categories = allCategories,
            customSubcategories = uiState.customSubcategories,
            isEnglish = isEnglish,
            onAddCustomSubcategory = ledgerViewModel::addCustomSubcategory,
            onRemoveCustomSubcategory = ledgerViewModel::removeCustomSubcategory,
            onDismiss = { showSubcategoryManagerDialog = false }
        )
    }

    if (showDailyBudgetDialog) {
        val numFmt = remember { java.text.NumberFormat.getNumberInstance(java.util.Locale.US) }
        DailyBudgetDialog(
            currentBudget = preferences.monthlyDailyBudget,
            onDismiss = { showDailyBudgetDialog = false },
            onSave = { amount ->
                ledgerViewModel.setMonthlyDailyBudget(amount)
                scope.launch {
                    val msg = if (amount != null && amount > 0L) {
                        context.getString(R.string.daily_budget_saved_toast, numFmt.format(amount))
                    } else {
                        context.getString(R.string.daily_budget_cleared_toast)
                    }
                    snackbarHostState.showSnackbar(msg)
                }
            }
        )
    }

    if (showRecurringExpensesDialog) {
        RecurringExpensesDialog(
            templates = uiState.recurringExpenseTemplates,
            existingBanks = uiState.availableBanks,
            bankSettings = uiState.bankSettings,
            customCategories = uiState.customExpenseCategories,
            isEnglish = isEnglish,
            onDismiss = { showRecurringExpensesDialog = false },
            onSaveTemplate = { template, isNew ->
                ledgerViewModel.saveRecurringExpenseTemplate(template, isNew) { autoLogged ->
                    scope.launch {
                        val msg = if (autoLogged > 0) {
                            context.getString(R.string.daily_recurring_auto_logged_toast, autoLogged)
                        } else {
                            context.getString(R.string.daily_recurring_saved_toast, template.title)
                        }
                        snackbarHostState.showSnackbar(msg)
                    }
                }
            },
            onToggleActive = ledgerViewModel::toggleRecurringExpenseActive,
            onDeleteTemplate = ledgerViewModel::deleteRecurringExpenseTemplate,
            onMaterializeNow = {
                ledgerViewModel.materializeRecurringExpensesForMonth(
                    targetMonth = uiState.filters.selectedExpenseMonth,
                    ignoreDayCutoff = true
                ) { count ->
                    scope.launch {
                        val msg = if (count > 0) {
                            context.getString(R.string.daily_recurring_auto_logged_toast, count)
                        } else {
                            context.getString(R.string.daily_recurring_none_pending_toast)
                        }
                        snackbarHostState.showSnackbar(msg)
                    }
                }
            },
            onAddCustomCategory = { catName ->
                ledgerViewModel.addCustomExpenseCategory(catName)
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.daily_cat_added_toast, catName)
                    )
                }
            }
        )
    }

    if (showCustomExpenseCategoriesDialog) {
        CustomExpenseCategoriesDialog(
            customCategories = uiState.customExpenseCategories,
            onDismiss = { showCustomExpenseCategoriesDialog = false },
            onAddCategory = { catName ->
                ledgerViewModel.addCustomExpenseCategory(catName)
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.daily_cat_added_toast, catName)
                    )
                }
            },
            onRenameCategory = { oldName, newName ->
                ledgerViewModel.renameCustomExpenseCategory(oldName, newName)
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.daily_cat_renamed_toast, newName)
                    )
                }
            },
            onDeleteCategory = { catName ->
                ledgerViewModel.removeCustomExpenseCategory(catName)
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.daily_cat_deleted_toast, catName)
                    )
                }
            }
        )
    }

    val activeChecklistGroup = activeReminderChecklist
    if (activeChecklistGroup != null) {
        BankReminderChecklistDialog(
            group = activeChecklistGroup,
            onDismiss = { activeReminderChecklist = null },
            onSelectEntry = { entry ->
                activeReminderChecklist = null
                showToolsSettings = false
                when (entry.type) {
                    ReminderEntryType.INSTALLMENT -> {
                        if (!activeChecklistGroup.isTestPreview && uiState.installments.any { it.id == entry.id }) {
                            handleFocusRecord(TargetRecordType.INSTALLMENT, entry.id)
                        } else if (uiState.installments.any { it.id == entry.id }) {
                            handleFocusRecord(TargetRecordType.INSTALLMENT, entry.id)
                        } else {
                            currentDestination = AppDestination.LEDGER
                        }
                    }
                    ReminderEntryType.CHARITY_DONATION -> {
                        currentDestination = AppDestination.CHARITY
                    }
                }
            },
            onOpenBankInLedger = { bankName ->
                activeReminderChecklist = null
                showToolsSettings = false
                ledgerViewModel.clearLedgerFiltersForFocus()
                ledgerViewModel.updateSelectedBank(bankName)
                currentDestination = AppDestination.LEDGER
            }
        )
    }

    val availableUpdate = updateState as? AppUpdateState.UpdateAvailable
    if (showUpdateDialog && availableUpdate != null) {
        AppUpdateDialog(
            currentVersion = availableUpdate.currentVersion,
            release = availableUpdate.release,
            downloadState = inAppUpdateState,
            isSameVersionRebuild = availableUpdate.isSameVersionRebuild,
            onStartInAppDownload = {
                ledgerViewModel.startInAppUpdateDownload(context, availableUpdate.release)
            },
            onCancelDownload = ledgerViewModel::cancelInAppUpdateDownload,
            onInstallReadyApk = {
                ledgerViewModel.triggerReadyApkInstall(context)
            },
            onDismiss = ledgerViewModel::dismissUpdateDialog
        )
    }

    if (showStatementImportIntroDialog) {
        StatementImportIntroDialog(
            learnedRuleCount = uiState.statementImportRules.size,
            onSelectPdf = {
                showStatementImportIntroDialog = false
                pdfPickerLauncher.launch(arrayOf("application/pdf"))
            },
            onOpenRulesManager = {
                showStatementImportIntroDialog = false
                showQuickStatementRulesSheet = true
            },
            onDismiss = { showStatementImportIntroDialog = false }
        )
    }

    if (showInvoiceScanIntroDialog) {
        InvoiceScanIntroDialog(
            state = invoiceScanDialogState,
            onStartScan = startConfirmedInvoiceScan,
            onFallbackManualEntry = {
                dismissInvoiceScanIntroDialog()
                if (!showQuickEntrySheet) {
                    openQuickEntry(
                        DailyQuickEntryMode.EXPENSE,
                        LocalDate.now().toString(),
                        null,
                        null,
                        null
                    )
                }
            },
            onDismiss = dismissInvoiceScanIntroDialog
        )
    }

    if (showQuickStatementRulesSheet) {
        StatementImportRulesSheet(
            rules = uiState.statementImportRules,
            isSignedIn = !userEmail.isNullOrBlank(),
            rulesCloudSyncEnabled = preferences.statementRulesCloudSyncEnabled,
            isEnglish = isEnglish,
            onToggleRulesCloudSync = ledgerViewModel::setStatementRulesCloudSyncEnabled,
            onDeleteRule = { ruleId ->
                ledgerViewModel.deleteStatementImportRule(ruleId)
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.statement_rule_deleted_toast)
                    )
                }
            },
            onClearAllRules = {
                ledgerViewModel.clearAllStatementImportRules {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.statement_rules_cleared_toast)
                        )
                    }
                }
            },
            onDismiss = { showQuickStatementRulesSheet = false }
        )
    }

    StatementImportSheet(
        sessionState = statementSessionState,
        existingBanks = uiState.bankSettings,
        existingAccounts = uiState.bookkeepingAccounts,
        existingCharities = uiState.charityDonations,
        existingMortgages = uiState.mortgages,
        customDailyCategories = uiState.customExpenseCategories,
        customSubcategories = uiState.customSubcategories,
        customInstallmentCategories = uiState.customCategories,
        allUsedTags = uiState.dailyExpensePortfolio.allUsedTags,
        isEnglish = isEnglish,
        onPickAnotherPdf = {
            pdfPickerLauncher.launch(arrayOf("application/pdf"))
        },
        onSubmitPassword = statementImportViewModel::submitPassword,
        onTogglePageSelection = statementImportViewModel::togglePageSelection,
        onToggleSelectAllPages = statementImportViewModel::toggleSelectAllPages,
        onAnalyzeSelectedPages = {
            statementImportViewModel.analyzeSelectedPages(
                existingBanks = uiState.bankSettings,
                existingAccounts = uiState.bookkeepingAccounts,
                existingInstallments = uiState.installments,
                existingDailyExpenses = uiState.dailyExpenses,
                customDailyCategories = uiState.customExpenseCategories,
                customInstallmentCategories = uiState.customCategories,
                isEnglish = isEnglish,
                existingCharities = uiState.charityDonations,
                existingMortgages = uiState.mortgages,
                existingRules = uiState.statementImportRules
            )
        },
        onReturnToPageSelection = statementImportViewModel::returnToPageSelection,
        onUpdateBankResolution = { transform ->
            statementImportViewModel.updateBankResolution(
                transform = transform,
                existingAccounts = uiState.bookkeepingAccounts,
                existingInstallments = uiState.installments,
                existingDailyExpenses = uiState.dailyExpenses,
                isEnglish = isEnglish,
                existingCharities = uiState.charityDonations,
                existingMortgages = uiState.mortgages,
                existingRules = uiState.statementImportRules
            )
        },
        onSelectCreditCard = { selectedCard ->
            statementImportViewModel.selectCreditCardAccount(
                selectedCard = selectedCard,
                existingBanks = uiState.bankSettings,
                existingAccounts = uiState.bookkeepingAccounts,
                existingInstallments = uiState.installments,
                existingDailyExpenses = uiState.dailyExpenses,
                isEnglish = isEnglish,
                existingCharities = uiState.charityDonations,
                existingMortgages = uiState.mortgages,
                existingRules = uiState.statementImportRules
            )
        },
        onUpdateBillingCycle = statementImportViewModel::updateBillingCycle,
        onUpdateSettlementStatus = statementImportViewModel::updateSettlementStatus,
        onUpdateReviewItem = statementImportViewModel::updateReviewItem,
        onSwitchItemDestination = { itemId, destination ->
            statementImportViewModel.switchItemDestination(
                itemId = itemId,
                destination = destination,
                existingCharities = uiState.charityDonations,
                existingMortgages = uiState.mortgages
            )
        },
        onForgetItemRule = { itemId ->
            val forgottenRuleId = statementImportViewModel.forgetRuleForItem(itemId)
            if (forgottenRuleId != null) {
                ledgerViewModel.deleteStatementImportRule(forgottenRuleId)
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.statement_rule_forgotten_toast)
                    )
                }
            }
        },
        onConfirmCommit = {
            val request = statementImportViewModel.prepareCommitRequest(
                existingBanks = uiState.bankSettings,
                existingAccounts = uiState.bookkeepingAccounts,
                isEnglish = isEnglish,
                existingCharities = uiState.charityDonations,
                existingMortgages = uiState.mortgages,
                existingRules = uiState.statementImportRules
            )
            if (request != null) {
                ledgerViewModel.commitStatementImport(request) { summary ->
                    statementImportViewModel.dismissSession()
                    DreamDashboardWidgetUpdater.launchUpdateAll(context)
                    scope.launch {
                        val baseMessage = when {
                            !summary.createdAccountName.isNullOrBlank() && summary.createdBankName.isNullOrBlank() ->
                                context.getString(
                                    R.string.statement_commit_success_with_account_toast,
                                    summary.createdAccountName
                                )
                            !summary.createdBankName.isNullOrBlank() ->
                                context.getString(
                                    R.string.statement_commit_success_with_bank_toast,
                                    summary.createdBankName,
                                    summary.totalAddedItems,
                                    summary.totalUpdatedItems
                                )
                            else ->
                                context.getString(
                                    R.string.statement_commit_success_toast,
                                    summary.totalAddedItems,
                                    summary.totalUpdatedItems
                                )
                        }
                        val message = if (summary.learnedRuleCount > 0) {
                            context.getString(
                                R.string.statement_commit_with_learned_suffix_fmt,
                                baseMessage,
                                summary.learnedRuleCount
                            )
                        } else {
                            baseMessage
                        }
                        snackbarHostState.showSnackbar(message)
                    }
                }
            }
        },
        onDismiss = statementImportViewModel::dismissSession
    )
}

/**
 * 封裝會影響桌面小工具外觀的 App 偏好鍵值，用於 `distinctUntilChanged()` 即時觸發零延遲小工具刷新。
 */
private data class WidgetAppearanceKey(
    val themeMode: ThemeMode,
    val dynamicColorEnabled: Boolean,
    val dreamSpriteEnabled: Boolean,
    val language: AppLanguage
)
