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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.Modifier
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
import io.github.bojiunwang.dreambar.data.remote.AppUpdateState
import io.github.bojiunwang.dreambar.data.remote.FirebaseAiModelConfigProvider
import io.github.bojiunwang.dreambar.data.remote.FirestoreLedgerDataSource
import io.github.bojiunwang.dreambar.data.remote.SpritePromptSyncState
import io.github.bojiunwang.dreambar.data.repository.HybridLedgerRepository
import io.github.bojiunwang.dreambar.data.repository.RepositoryCoachLearningStore
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.ExportImportCodec
import io.github.bojiunwang.dreambar.domain.engine.FinancialSummaryCalculator
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigSource
import io.github.bojiunwang.dreambar.domain.model.AiModelFetchStatus
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.AppPreferences
import io.github.bojiunwang.dreambar.domain.model.BankReminderGroup
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.LedgerSubTab
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.ReminderEntryType
import io.github.bojiunwang.dreambar.domain.model.SpriteLedgerSnapshot
import io.github.bojiunwang.dreambar.domain.model.SpritePromptConfig
import io.github.bojiunwang.dreambar.domain.model.TargetRecordType
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.system.ReminderNotificationContract
import io.github.bojiunwang.dreambar.system.ReminderScheduler
import io.github.bojiunwang.dreambar.system.ShareCardRenderer
import io.github.bojiunwang.dreambar.ui.components.AppUpdateDialog
import io.github.bojiunwang.dreambar.ui.components.BankReminderChecklistDialog
import io.github.bojiunwang.dreambar.ui.components.BankSettingsDialog
import io.github.bojiunwang.dreambar.ui.components.CharityAdjustAmountDialog
import io.github.bojiunwang.dreambar.ui.components.CharityDonationFormDialog
import io.github.bojiunwang.dreambar.ui.components.CustomExpenseCategoriesDialog
import io.github.bojiunwang.dreambar.ui.components.DailyBudgetDialog
import io.github.bojiunwang.dreambar.ui.components.DailyExpenseFormDialog
import io.github.bojiunwang.dreambar.ui.components.DreamSpriteOverlay
import io.github.bojiunwang.dreambar.ui.components.ExpressiveFab
import io.github.bojiunwang.dreambar.ui.components.ExpressiveIconButton
import io.github.bojiunwang.dreambar.ui.components.ExpressiveIconButtonStyle
import io.github.bojiunwang.dreambar.ui.components.IncomeManagementSheet
import io.github.bojiunwang.dreambar.ui.components.IncomeSheetTab
import io.github.bojiunwang.dreambar.ui.components.InstallmentFormDialog
import io.github.bojiunwang.dreambar.ui.components.MortgageDetailDialog
import io.github.bojiunwang.dreambar.ui.components.MortgageFormDialog
import io.github.bojiunwang.dreambar.ui.components.MortgagePrepaymentDialog
import io.github.bojiunwang.dreambar.ui.components.MortgageRateChangeDialog
import io.github.bojiunwang.dreambar.ui.components.MortgageReconcileDialog
import io.github.bojiunwang.dreambar.ui.components.PayoffCelebrationModal
import io.github.bojiunwang.dreambar.ui.components.RecurringExpensesDialog
import io.github.bojiunwang.dreambar.ui.components.ShareCardDialog
import io.github.bojiunwang.dreambar.ui.components.StatementImportSheet
import io.github.bojiunwang.dreambar.ui.components.compatFadeThroughTransition
import io.github.bojiunwang.dreambar.ui.screens.CharityScreen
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
    LEDGER(
        R.string.nav_ledger,
        Icons.AutoMirrored.Filled.FormatListBulleted,
        Icons.AutoMirrored.Outlined.FormatListBulleted,
        "nav_ledger",
        R.string.ledger_title
    ),
    MORTGAGE(
        R.string.nav_mortgage,
        Icons.Filled.HomeWork,
        Icons.Outlined.HomeWork,
        "nav_mortgage",
        R.string.mortgage_title
    ),
    CHARITY(
        R.string.nav_charity,
        Icons.Filled.VolunteerActivism,
        Icons.Outlined.VolunteerActivism,
        "nav_charity",
        R.string.charity_title
    ),
    TOOLS(R.string.nav_tools, Icons.Filled.Tune, Icons.Outlined.Tune, "nav_tools", R.string.tools_title)
}

class MainActivity : ComponentActivity() {

    @Volatile
    private var isInitialPreferencesReady = false

    private val pendingWidgetActionState = mutableStateOf<Pair<Long, DreamWidgetLaunchAction>?>(null)
    private val pendingReminderGroupState = mutableStateOf<Pair<Long, BankReminderGroup>?>(null)
    private val pendingSharedPdfUriState = mutableStateOf<Pair<Long, Uri>?>(null)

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
        captureLaunchIntents(intent)

        setContent {
            InstallmentLedgerRoot(
                pendingWidgetAction = pendingWidgetActionState.value,
                onWidgetActionConsumed = { pendingWidgetActionState.value = null },
                pendingReminderGroup = pendingReminderGroupState.value,
                onReminderGroupConsumed = { pendingReminderGroupState.value = null },
                pendingSharedPdfUri = pendingSharedPdfUriState.value,
                onSharedPdfUriConsumed = { pendingSharedPdfUriState.value = null },
                onInitialPreferencesReady = { isInitialPreferencesReady = true }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureLaunchIntents(intent)
    }

    private fun captureLaunchIntents(intent: Intent?) {
        DreamWidgetIntentContract.parseAction(intent)?.let { action ->
            pendingWidgetActionState.value = SystemClock.elapsedRealtimeNanos() to action
        }
        ReminderNotificationContract.parseFromIntent(intent)?.let { group ->
            pendingReminderGroupState.value = SystemClock.elapsedRealtimeNanos() to group
        }
        extractSharedPdfUri(intent)?.let { pdfUri ->
            pendingSharedPdfUriState.value = SystemClock.elapsedRealtimeNanos() to pdfUri
        }
    }

    /**
     * 解析來自 Gmail、LINE、檔案總管或其他 App 的分享（ACTION_SEND）或開啟（ACTION_VIEW）PDF Intent。
     * 僅接受安全的 `content://` URI（拒絕外部傳入 `file://`），並使用型別安全的 `getParcelableExtra(..., Uri::class.java)` 與 `clipData` 備援。
     */
    private fun extractSharedPdfUri(intent: Intent?): Uri? {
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
                val uri = intent.data ?: return null
                val isContentScheme = uri.scheme.equals("content", ignoreCase = true)
                val looksLikePdf = mime == "application/pdf" ||
                    uri.lastPathSegment?.endsWith(".pdf", ignoreCase = true) == true
                if (isContentScheme && looksLikePdf) uri else null
            }
            else -> null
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
    val hybridRepository = remember(appContext) {
        val dao = LedgerDatabase.getInstance(appContext).ledgerDao()
        val remote = FirestoreLedgerDataSource.createOrNull(appContext)
        HybridLedgerRepository(dao = dao, remote = remote)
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

    LaunchedEffect(preferences.globalReminderEnabled) {
        ReminderScheduler.syncSchedule(appContext, preferences.globalReminderEnabled)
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
                            preferencesRepository = preferencesRepository
                        )
                    }
                }
            )
            val dreamSpriteViewModel: DreamSpriteViewModel = viewModel(
                key = "dream_sprite_${uid ?: "guest"}",
                factory = viewModelFactory {
                    initializer {
                        DreamSpriteViewModel(
                            poolStore = preferencesRepository,
                            bibleVerseHistoryStore = preferencesRepository,
                            learningStore = RepositoryCoachLearningStore(
                                repository = hybridRepository,
                                uidProvider = { uid }
                            )
                        )
                    }
                }
            )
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
    val spritePromptSyncState by ledgerViewModel.spritePromptSyncState.collectAsStateWithLifecycle()
    val aiModelConfigSnapshot by FirebaseAiModelConfigProvider.shared.configSnapshot.collectAsStateWithLifecycle()
    val coachProfile by ledgerViewModel.coachProfile.collectAsStateWithLifecycle()
    val spriteUiState by dreamSpriteViewModel.uiState.collectAsStateWithLifecycle()

    // 直接讀取打包進 APK assets 的 prompts/dream_sprite_prompt.json 作為出廠預設，與 GitHub 熱更新共用單一真相源
    val bundledPromptConfig = remember(context) {
        runCatching {
            context.assets.open("dream_sprite_prompt.json")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
                .let { SpritePromptConfig.fromJsonString(it, fallbackAssetName = "bundled-dream_sprite_prompt.json") }
        }.getOrNull()
    }
    val activePromptConfig = remember(preferences.spritePromptConfigJson, bundledPromptConfig) {
        preferences.spritePromptConfigJson?.let { SpritePromptConfig.fromJsonString(it) }
            ?: bundledPromptConfig
    }

    // 獨立計算純分期摘要，並帶入銀行設定、築巢房貸、愛心公益、日常小帳、多元收入摘要、自訂語氣風格、學習畫像與遠端 Prompt
    val spriteSnapshot = remember(
        uiState.installments,
        uiState.bankSettings,
        uiState.mortgagePortfolio,
        uiState.charityPortfolio,
        uiState.currentMonthDailyExpensePortfolio,
        uiState.incomePortfolio,
        preferences.monthlyIncomeBudget,
        preferences.language,
        activePromptConfig,
        preferences.spriteVoiceStyle,
        preferences.customSpriteStyleNote,
        coachProfile
    ) {
        val installmentOnlySummary = FinancialSummaryCalculator.calculateSummary(
            items = uiState.installments,
            bankSettings = uiState.bankSettings,
            includeMortgages = false
        )
        val effectiveIncome = if (uiState.incomePortfolio.hasAnyIncome) {
            uiState.incomePortfolio.effectiveMonthlyIncome.takeIf { it > 0L }
        } else {
            preferences.monthlyIncomeBudget
        }
        SpriteLedgerSnapshot(
            installmentMonthlyDue = installmentOnlySummary.monthlyDueTotal,
            installmentRemainingDebt = installmentOnlySummary.remainingDebtTotal,
            installmentActiveCount = installmentOnlySummary.activeCount,
            installmentPaidOffCount = installmentOnlySummary.paidOffCount,
            installmentOverallProgress = installmentOnlySummary.overallProgress,
            installmentNextMonthFreed = installmentOnlySummary.nextMonthFreedAmount,
            installmentEstimatedPayoffMonth = installmentOnlySummary.estimatedPayoffMonth,
            activeInstallments = uiState.installments.filter { !it.isPaidOff },
            bankSettings = uiState.bankSettings,
            mortgagePortfolio = uiState.mortgagePortfolio,
            charityPortfolio = uiState.charityPortfolio,
            dailyExpensePortfolio = uiState.currentMonthDailyExpensePortfolio,
            incomePortfolio = uiState.incomePortfolio,
            monthlyIncomeBudget = effectiveIncome,
            language = preferences.language,
            promptConfig = activePromptConfig,
            voiceStyle = preferences.spriteVoiceStyle,
            customStyleNote = preferences.customSpriteStyleNote,
            coachProfile = coachProfile
        )
    }

    val isEnglish = preferences.language == AppLanguage.EN

    var hasCheckedUpdatesOnLaunch by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(preferences.autoCheckUpdates) {
        if (!hasCheckedUpdatesOnLaunch && preferences.autoCheckUpdates) {
            hasCheckedUpdatesOnLaunch = true
            ledgerViewModel.checkForAppUpdate(silent = true)
        }
    }

    var hasSyncedSpritePromptOnLaunch by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(preferences.autoUpdateSpritePrompt) {
        if (!hasSyncedSpritePromptOnLaunch && preferences.autoUpdateSpritePrompt) {
            hasSyncedSpritePromptOnLaunch = true
            ledgerViewModel.syncSpritePrompt(silent = true)
        }
    }

    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.DASHBOARD) }
    var showInstallmentForm by remember { mutableStateOf(false) }
    var editingInstallment by remember { mutableStateOf<InstallmentItem?>(null) }
    var showBankSettings by remember { mutableStateOf(false) }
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
    var showDailyExpenseForm by remember { mutableStateOf(false) }
    var editingDailyExpense by remember { mutableStateOf<DailyExpense?>(null) }
    var showDailyBudgetDialog by remember { mutableStateOf(false) }
    var showRecurringExpensesDialog by remember { mutableStateOf(false) }
    var showCustomExpenseCategoriesDialog by remember { mutableStateOf(false) }
    var activeReminderChecklist by remember { mutableStateOf<BankReminderGroup?>(null) }
    var highlightedInstallmentId by remember { mutableStateOf<String?>(null) }
    var highlightedMortgageId by remember { mutableStateOf<String?>(null) }
    // 新增築巢計劃或提前還款會觸發慶祝動畫彈窗（獨立 Dialog Window），先暫存 Toast 訊息並待動畫關閉後再顯示
    var pendingPostCelebrationToast by remember { mutableStateOf<String?>(null) }

    val handleFocusRecord: (TargetRecordType, String) -> Unit = { recordType, recordId ->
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
            else -> Unit
        }
    }

    val handleResetAiLearning: () -> Unit = {
        ledgerViewModel.resetAiLearning()
        dreamSpriteViewModel.resetAiLearning {
            scope.launch {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.sprite_learning_reset_toast)
                )
            }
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

    BackHandler(enabled = currentDestination != AppDestination.DASHBOARD) {
        currentDestination = AppDestination.DASHBOARD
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
                ledgerViewModel.setLedgerSubTab(LedgerSubTab.DAILY_EXPENSES)
                currentDestination = AppDestination.LEDGER
            }
            DreamWidgetLaunchAction.QUICK_ADD_DAILY_EXPENSE -> {
                ledgerViewModel.setLedgerSubTab(LedgerSubTab.DAILY_EXPENSES)
                currentDestination = AppDestination.LEDGER
                editingDailyExpense = null
                showDailyExpenseForm = true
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
        currentDestination = AppDestination.LEDGER
        statementImportViewModel.openPdfUri(pdfUri)
        onSharedPdfUriConsumed()
    }

    // 帳本、銀行設定、房貸、愛心公益、日常小帳或帳號變動時，防抖靜默刷新所有桌面小工具，確保與夢想儀表板即時一致
    LaunchedEffect(
        uiState.installments,
        uiState.bankSettings,
        uiState.mortgages,
        uiState.charityDonations,
        uiState.dailyExpenses,
        preferences.includeDonationsInDashboard,
        preferences.includeDailyExpensesInDashboard,
        preferences.monthlyDailyBudget,
        userEmail
    ) {
        delay(250L)
        withContext(Dispatchers.IO) {
            DreamDashboardWidgetUpdater.updateAll(context.applicationContext)
        }
    }

    LaunchedEffect(uiState.syncError) {
        val err = uiState.syncError
        if (!err.isNullOrBlank()) {
            snackbarHostState.showSnackbar(err)
            ledgerViewModel.dismissSyncError()
        }
    }

    // exitUntilCollapsed 為官方 Medium/Large Flexible 頂欄之建議行為；切頁時重置，避免新頁停在頂端卻帶著收合狀態
    val topBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    LaunchedEffect(currentDestination) {
        topBarScrollBehavior.state.heightOffset = 0f
        topBarScrollBehavior.state.contentOffset = 0f
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp
        val railState = rememberWideNavigationRailState()

        Scaffold(
            modifier = Modifier.nestedScroll(topBarScrollBehavior.nestedScrollConnection),
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                // 官方 Flexible 頂欄：頁面標題統一由此呈現（各頁 LazyColumn 不再自畫標題）
                MediumFlexibleTopAppBar(
                    title = {
                        Text(
                            text = stringResource(currentDestination.titleRes),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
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
                            val selected = currentDestination == dest
                            ShortNavigationBarItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = {
                                    Text(text = stringResource(dest.labelRes))
                                },
                                modifier = Modifier.testTag(dest.tag)
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                // FAB 常駐於組合，切到 Tools 時由官方 animateFloatingActionButton 播放收合動畫
                val isMortgageTab = currentDestination == AppDestination.MORTGAGE
                val isCharityTab = currentDestination == AppDestination.CHARITY
                val isDailyLedgerMode = currentDestination == AppDestination.LEDGER &&
                    uiState.filters.ledgerSubTab == LedgerSubTab.DAILY_EXPENSES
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
                            isDailyLedgerMode -> {
                                editingDailyExpense = null
                                showDailyExpenseForm = true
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
                            isDailyLedgerMode -> R.string.daily_add_fab_cd
                            else -> R.string.ledger_add
                        }
                    ),
                    visible = currentDestination == AppDestination.LEDGER ||
                        currentDestination == AppDestination.DASHBOARD ||
                        isMortgageTab ||
                        isCharityTab,
                    modifier = Modifier.testTag(
                        when {
                            isMortgageTab -> "fab_add_mortgage"
                            isCharityTab -> "fab_add_charity"
                            isDailyLedgerMode -> "fab_add_daily_expense"
                            else -> "fab_add_installment"
                        }
                    )
                )
            }
        ) { innerPadding ->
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
                            val selected = currentDestination == dest
                            WideNavigationRailItem(
                                railExpanded = railExpanded,
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = {
                                    Text(text = stringResource(dest.labelRes))
                                },
                                modifier = Modifier.testTag(dest.tag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    // 主頁籤屬非階層平級切換，透過轉接層於 SDK 37.2 使用 M3 1.6 FadeThroughNavigationTransitions，SDK 36.1 自動對等降級
                    AnimatedContent(
                        targetState = currentDestination,
                        transitionSpec = { compatFadeThroughTransition() },
                        label = "main_tab_transition"
                    ) { destination ->
                        when (destination) {
                            AppDestination.DASHBOARD -> DashboardScreen(
                                uiState = uiState,
                                isEnglish = isEnglish,
                                onManageBanksClick = { showBankSettings = true },
                                onDeleteBankSetting = handleDeleteBank,
                                onDonutDimensionChange = ledgerViewModel::updateDonutDimension,
                                onTimelineRangeChange = ledgerViewModel::updateTimelineRange,
                                onToggleIncludeMortgages = ledgerViewModel::setIncludeMortgagesInDashboard,
                                onToggleIncludeDonations = ledgerViewModel::setIncludeDonationsInDashboard,
                                onToggleIncludeDailyExpenses = ledgerViewModel::setIncludeDailyExpensesInDashboard,
                                onOpenCharityTab = { currentDestination = AppDestination.CHARITY },
                                onOpenDailyExpensesTab = {
                                    ledgerViewModel.setLedgerSubTab(LedgerSubTab.DAILY_EXPENSES)
                                    currentDestination = AppDestination.LEDGER
                                },
                                onQuickAddDailyExpense = {
                                    editingDailyExpense = null
                                    showDailyExpenseForm = true
                                },
                                onOpenIncomeSheet = { tab ->
                                    initialIncomeSheetTab = tab
                                    showIncomeSheet = true
                                },
                                onToggleIncludeBonusInBurden = ledgerViewModel::setIncludeBonusInBurdenRatio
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
                                onSubTabChange = ledgerViewModel::setLedgerSubTab,
                                onSelectExpenseMonth = ledgerViewModel::setSelectedExpenseMonth,
                                onDailySearchChange = ledgerViewModel::updateDailyExpenseSearchQuery,
                                onDailyCategoryFilterChange = ledgerViewModel::updateDailyExpenseCategoryFilter,
                                onDailyPaymentFilterChange = ledgerViewModel::updateDailyExpensePaymentFilter,
                                onToggleIncludeDailyInDashboard = ledgerViewModel::setIncludeDailyExpensesInDashboard,
                                onOpenAddDailyExpense = {
                                    editingDailyExpense = null
                                    showDailyExpenseForm = true
                                },
                                onEditDailyExpense = { expense ->
                                    editingDailyExpense = expense
                                    showDailyExpenseForm = true
                                },
                                onDeleteDailyExpense = { expenseId ->
                                    ledgerViewModel.deleteDailyExpense(expenseId)
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            context.getString(R.string.daily_deleted_toast)
                                        )
                                    }
                                },
                                onOpenDailyBudgetDialog = { showDailyBudgetDialog = true },
                                onOpenRecurringExpensesDialog = { showRecurringExpensesDialog = true },
                                onOpenCustomExpenseCategoriesDialog = { showCustomExpenseCategoriesDialog = true },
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
                                },
                                onImportPdfStatement = {
                                    pdfPickerLauncher.launch(arrayOf("application/pdf"))
                                },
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

                            AppDestination.TOOLS -> ToolsSettingsScreen(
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
                                onManageBanksClick = { showBankSettings = true },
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
                                    ledgerViewModel.checkForAppUpdate(silent = false)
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
                                onMonthlyIncomeBudgetSave = ledgerViewModel::setMonthlyIncomeBudget,
                                spritePromptSyncState = spritePromptSyncState,
                                onAutoUpdateSpritePromptToggle = ledgerViewModel::setAutoUpdateSpritePrompt,
                                onSyncSpritePromptClick = {
                                    ledgerViewModel.syncSpritePrompt(silent = false) { syncResult ->
                                        val toast = when (syncResult) {
                                            is SpritePromptSyncState.Updated -> context.getString(
                                                R.string.sprite_prompt_updated_toast,
                                                syncResult.config.version
                                            )
                                            is SpritePromptSyncState.UpToDate -> context.getString(
                                                R.string.sprite_prompt_uptodate_toast,
                                                syncResult.version
                                            )
                                            is SpritePromptSyncState.Error -> context.getString(
                                                R.string.sprite_prompt_error_toast,
                                                syncResult.detail
                                            )
                                            else -> null
                                        }
                                        if (toast != null) {
                                            scope.launch { snackbarHostState.showSnackbar(toast) }
                                        }
                                    }
                                },
                                onResetSpritePromptClick = {
                                    ledgerViewModel.resetSpritePromptToDefault()
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            context.getString(R.string.sprite_prompt_reset_toast)
                                        )
                                    }
                                },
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
                                                    snap.config.primaryModel,
                                                    snap.config.primaryThinkingLevel.name
                                                )
                                            snap.source == AiModelConfigSource.REMOTE -> context.getString(
                                                R.string.ai_model_config_sync_remote_uptodate_toast,
                                                snap.config.primaryModel,
                                                snap.config.primaryThinkingLevel.name
                                            )
                                            else -> context.getString(
                                                R.string.ai_model_config_sync_default_toast,
                                                snap.config.primaryModel,
                                                snap.config.primaryThinkingLevel.name
                                            )
                                        }
                                        snackbarHostState.showSnackbar(toast)
                                    }
                                },
                                onSpriteVoiceStyleChange = ledgerViewModel::setSpriteVoiceStyle,
                                onSaveCustomSpriteStyleNote = ledgerViewModel::saveCustomSpriteStyleNote,
                                coachProfile = coachProfile,
                                onResetAiLearningClick = handleResetAiLearning,
                                onShowMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                        }
                    }
                }
            }
        }

        // 圓夢小精靈 2.0 可拖曳懸浮層與「結構化互動財務陪跑面板」
        DreamSpriteOverlay(
            uiState = spriteUiState,
            snapshot = spriteSnapshot,
            enabled = preferences.dreamSpriteEnabled,
            onSpriteTapped = { dreamSpriteViewModel.onSpriteTapped(spriteSnapshot) },
            onCloseBubble = dreamSpriteViewModel::closeBubble,
            onSelectLens = dreamSpriteViewModel::selectLens,
            onAnalyzeClick = { dreamSpriteViewModel.analyzeSelectedLens(spriteSnapshot) },
            onPreviousWhisper = { dreamSpriteViewModel.showPreviousWhisper(spriteSnapshot) },
            onNextCachedWhisper = { dreamSpriteViewModel.showNextCachedWhisper(spriteSnapshot) },
            onRetryInsight = { dreamSpriteViewModel.retryCurrentInsight(spriteSnapshot) },
            onSaveMonthlyBudget = { budget ->
                ledgerViewModel.setMonthlyIncomeBudget(budget)
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.sprite_settings_budget_saved)
                    )
                }
            },
            onOpenIncomeSheet = {
                initialIncomeSheetTab = IncomeSheetTab.RECORDS
                showIncomeSheet = true
            },
            onSelectVoiceStyle = { style ->
                ledgerViewModel.setSpriteVoiceStyle(style)
                dreamSpriteViewModel.selectVoiceStyle(style, spriteSnapshot)
            },
            onFollowUpChipClick = { chip ->
                dreamSpriteViewModel.onFollowUpChipClicked(
                    chip = chip,
                    snapshot = spriteSnapshot,
                    onFocusRecord = handleFocusRecord
                )
            },
            onFocusRecord = { type, id ->
                dreamSpriteViewModel.closeBubble()
                handleFocusRecord(type, id)
            },
            onMicroDecisionSelect = { decision, isOptionA ->
                dreamSpriteViewModel.onMicroDecisionSelected(decision, isOptionA)
            },
            onGapFillAnswer = { gapPrompt, choiceIdx ->
                dreamSpriteViewModel.onGapFillAnswered(
                    gapPrompt = gapPrompt,
                    choiceIndex = choiceIdx,
                    onPersistMortgageLockIn = ledgerViewModel::updateMortgageLockIn,
                    onPersistInstallmentZeroApr = ledgerViewModel::updateInstallmentZeroAprConfirmation
                )
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.sprite_gap_saved_toast)
                    )
                }
            },
            onWhatIfMortgagePrepayChange = { extra, strategy ->
                dreamSpriteViewModel.updateWhatIfMortgagePrepay(extra, strategy, spriteSnapshot)
            },
            onWhatIfNewInstallmentChange = { total, periods ->
                dreamSpriteViewModel.updateWhatIfNewInstallment(total, periods, spriteSnapshot)
            },
            onWhatIfConfirmAskAi = {
                dreamSpriteViewModel.confirmWhatIfForAi(spriteSnapshot)
            },
            onCloseWhatIfSandbox = dreamSpriteViewModel::closeWhatIfSandbox,
            onResetAiLearning = handleResetAiLearning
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
            }
        )
    }

    if (showBankSettings) {
        BankSettingsDialog(
            bankSettings = uiState.bankSettings,
            existingBanks = uiState.availableBanks,
            onDismiss = { showBankSettings = false },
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

    if (showDailyExpenseForm) {
        DailyExpenseFormDialog(
            initialExpense = editingDailyExpense,
            existingBanks = uiState.availableBanks,
            bankSettings = uiState.bankSettings,
            customCategories = uiState.customExpenseCategories,
            isEnglish = isEnglish,
            onDismiss = { showDailyExpenseForm = false },
            onAddCustomCategory = { catName ->
                ledgerViewModel.addCustomExpenseCategory(catName)
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.daily_cat_added_toast, catName)
                    )
                }
            },
            onSave = { expense, isNew ->
                ledgerViewModel.saveDailyExpense(expense, isNew) {
                    showDailyExpenseForm = false
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.daily_saved_toast, expense.title)
                        )
                    }
                }
            }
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

    StatementImportSheet(
        sessionState = statementSessionState,
        existingBanks = uiState.bankSettings,
        customDailyCategories = uiState.customExpenseCategories,
        customInstallmentCategories = uiState.customCategories,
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
                existingInstallments = uiState.installments,
                existingDailyExpenses = uiState.dailyExpenses,
                customDailyCategories = uiState.customExpenseCategories,
                customInstallmentCategories = uiState.customCategories,
                isEnglish = isEnglish
            )
        },
        onReturnToPageSelection = statementImportViewModel::returnToPageSelection,
        onUpdateBankResolution = { transform ->
            statementImportViewModel.updateBankResolution(
                transform = transform,
                existingInstallments = uiState.installments,
                existingDailyExpenses = uiState.dailyExpenses
            )
        },
        onUpdateReviewItem = statementImportViewModel::updateReviewItem,
        onSwitchItemDestination = statementImportViewModel::switchItemDestination,
        onConfirmCommit = {
            val request = statementImportViewModel.prepareCommitRequest(uiState.bankSettings)
            if (request != null) {
                ledgerViewModel.commitStatementImport(request) { summary ->
                    statementImportViewModel.dismissSession()
                    DreamDashboardWidgetUpdater.launchUpdateAll(context)
                    scope.launch {
                        val message = if (!summary.createdBankName.isNullOrBlank()) {
                            context.getString(
                                R.string.statement_commit_success_with_bank_toast,
                                summary.createdBankName,
                                summary.totalAddedItems,
                                summary.totalUpdatedItems
                            )
                        } else {
                            context.getString(
                                R.string.statement_commit_success_toast,
                                summary.totalAddedItems,
                                summary.totalUpdatedItems
                            )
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
