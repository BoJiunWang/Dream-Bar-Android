package io.github.bojiunwang.dreamprogress

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import android.view.animation.PathInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import io.github.bojiunwang.dreamprogress.core.AuthManager
import io.github.bojiunwang.dreamprogress.core.CrashReporter
import io.github.bojiunwang.dreamprogress.core.LocaleHelper
import io.github.bojiunwang.dreamprogress.core.configureAppCheck
import io.github.bojiunwang.dreamprogress.data.local.LedgerDatabase
import io.github.bojiunwang.dreamprogress.data.local.PreferencesRepository
import io.github.bojiunwang.dreamprogress.data.remote.AppUpdateState
import io.github.bojiunwang.dreamprogress.data.remote.FirestoreLedgerDataSource
import io.github.bojiunwang.dreamprogress.data.repository.HybridLedgerRepository
import io.github.bojiunwang.dreamprogress.domain.model.AppLanguage
import io.github.bojiunwang.dreamprogress.domain.model.AppPreferences
import io.github.bojiunwang.dreamprogress.domain.model.InstallmentItem
import io.github.bojiunwang.dreamprogress.system.ReminderScheduler
import io.github.bojiunwang.dreamprogress.ui.components.AppUpdateDialog
import io.github.bojiunwang.dreamprogress.ui.components.BankSettingsDialog
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveFab
import io.github.bojiunwang.dreamprogress.ui.components.InstallmentFormDialog
import io.github.bojiunwang.dreamprogress.ui.components.PayoffCelebrationModal
import io.github.bojiunwang.dreamprogress.ui.components.ShareCardDialog
import io.github.bojiunwang.dreamprogress.ui.screens.DashboardScreen
import io.github.bojiunwang.dreamprogress.ui.screens.LedgerScreen
import io.github.bojiunwang.dreamprogress.ui.screens.ToolsSettingsScreen
import io.github.bojiunwang.dreamprogress.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreamprogress.ui.viewmodel.LedgerViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 檔案層級：Presentation / 應用程式主入口（MainActivity - M3 Expressive 版本）
 * 套用模式：Composition Root + Adaptive Material 3 Expressive Navigation Shell
 * 原生 API：Firebase App Check、enableEdgeToEdge()、CredentialManager、LocaleManager、WorkManager
 *
 * 為什麼這樣設計（Why）：
 * 1. 導覽列採用 M3 Expressive surfaceContainer 底色與高對比 primaryContainer 選中膠囊，
 *    頁籤切換採用 ExpressiveMotionScheme 物理彈簧過場。
 * 2. 新增分期 FAB 採用 M3 Expressive Shape Morphing（靜止 20.dp Squircle，按壓彈簧變形為 28.dp 圓角並微縮放）。
 * 3. 透過 attachBaseContext 與 LocaleHelper 確保全 App、彈窗與下拉選單語系完全同步。
 */
private enum class AppDestination(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    DASHBOARD(R.string.nav_dashboard, Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    LEDGER(
        R.string.nav_ledger,
        Icons.AutoMirrored.Filled.FormatListBulleted,
        Icons.AutoMirrored.Outlined.FormatListBulleted,
        "nav_ledger"
    ),
    TOOLS(R.string.nav_tools, Icons.Filled.Tune, Icons.Outlined.Tune, "nav_tools")
}

class MainActivity : ComponentActivity() {

    @Volatile
    private var isInitialPreferencesReady = false

    override fun attachBaseContext(newBase: Context) {
        val savedLanguage = LocaleHelper.getSavedLanguage(newBase)
        super.attachBaseContext(LocaleHelper.wrapContext(newBase, savedLanguage))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        configureMaterialYouSplashScreen()
        CrashReporter.initialize()
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            InstallmentLedgerRoot(
                onInitialPreferencesReady = { isInitialPreferencesReady = true }
            )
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

        runCatching {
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
        }
    }
}

@Composable
private fun InstallmentLedgerRoot(
    onInitialPreferencesReady: () -> Unit = {}
) {
    val baseContext = LocalContext.current
    val appContext = remember(baseContext) { baseContext.applicationContext }
    val scope = rememberCoroutineScope()
    val credentialManager = remember(baseContext) { CredentialManager.create(baseContext) }

    val preferencesRepository = remember(appContext) { PreferencesRepository(appContext) }
    val hybridRepository = remember(appContext) {
        val dao = LedgerDatabase.getInstance(appContext).ledgerDao()
        val remote = FirestoreLedgerDataSource(appContext)
        HybridLedgerRepository(dao = dao, remote = remote)
    }

    val initialLanguage = remember(baseContext) { LocaleHelper.getSavedLanguage(baseContext) }
    val preferences by preferencesRepository.preferencesFlow.collectAsStateWithLifecycle(
        initialValue = AppPreferences(language = initialLanguage)
    )

    LaunchedEffect(preferencesRepository) {
        runCatching { preferencesRepository.preferencesFlow.first() }
        onInitialPreferencesReady()
    }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var isSigningIn by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        AuthManager.attemptAutoSignIn(
            context = baseContext,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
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
        cjkFont = preferences.cjkFont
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
            MainAppScaffold(
                ledgerViewModel = ledgerViewModel,
                userEmail = currentUser?.email,
                userName = currentUser?.displayName,
                isSignedIn = currentUser != null,
                isSigningIn = isSigningIn,
                onGoogleSignInClick = {
                    isSigningIn = true
                    AuthManager.onGoogleSignInClicked(
                        context = baseContext,
                        credentialManager = credentialManager,
                        scope = scope,
                        onAuthSuccess = {
                            isSigningIn = false
                            currentUser = Firebase.auth.currentUser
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
    userEmail: String?,
    userName: String?,
    isSignedIn: Boolean,
    isSigningIn: Boolean,
    onGoogleSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onLanguageApplied: (AppLanguage) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val motion = MaterialTheme.motionScheme

    val uiState by ledgerViewModel.uiState.collectAsStateWithLifecycle()
    val preferences by ledgerViewModel.preferences.collectAsStateWithLifecycle()
    val updateState by ledgerViewModel.updateState.collectAsStateWithLifecycle()
    val showUpdateDialog by ledgerViewModel.showUpdateDialog.collectAsStateWithLifecycle()
    val inAppUpdateState by ledgerViewModel.inAppUpdateState.collectAsStateWithLifecycle()

    val isEnglish = preferences.language == AppLanguage.EN

    var hasCheckedUpdatesOnLaunch by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(preferences.autoCheckUpdates) {
        if (!hasCheckedUpdatesOnLaunch && preferences.autoCheckUpdates) {
            hasCheckedUpdatesOnLaunch = true
            ledgerViewModel.checkForAppUpdate(silent = true)
        }
    }

    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.DASHBOARD) }
    var showInstallmentForm by remember { mutableStateOf(false) }
    var editingInstallment by remember { mutableStateOf<InstallmentItem?>(null) }
    var showBankSettings by remember { mutableStateOf(false) }
    var shareCardItem by remember { mutableStateOf<InstallmentItem?>(null) }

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

    LaunchedEffect(uiState.syncError) {
        val err = uiState.syncError
        if (!err.isNullOrBlank()) {
            snackbarHostState.showSnackbar(err)
            ledgerViewModel.dismissSyncError()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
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
                if (currentDestination == AppDestination.LEDGER || currentDestination == AppDestination.DASHBOARD) {
                    ExpressiveFab(
                        onClick = {
                            editingInstallment = null
                            showInstallmentForm = true
                        },
                        icon = Icons.Default.Add,
                        contentDescription = stringResource(R.string.ledger_add),
                        modifier = Modifier.testTag("fab_add_installment")
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationRailItem(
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
                    AnimatedContent(
                        targetState = currentDestination,
                        transitionSpec = {
                            (fadeIn(motion.defaultEffectsSpec()) + slideInVertically(motion.defaultSpatialSpec()) { it / 24 }) togetherWith
                                fadeOut(motion.fastEffectsSpec())
                        },
                        label = "main_tab_transition"
                    ) { destination ->
                        when (destination) {
                            AppDestination.DASHBOARD -> DashboardScreen(
                                uiState = uiState,
                                isSignedIn = isSignedIn,
                                isEnglish = isEnglish,
                                onAddClick = {
                                    editingInstallment = null
                                    showInstallmentForm = true
                                },
                                onManageBanksClick = { showBankSettings = true },
                                onDeleteBankSetting = handleDeleteBank,
                                onSignInClick = onGoogleSignInClick,
                                onMigrateGuestClick = {
                                    ledgerViewModel.migrateGuestData { count ->
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                context.getString(R.string.auth_migrated_toast, count)
                                            )
                                        }
                                    }
                                },
                                onDonutDimensionChange = ledgerViewModel::updateDonutDimension,
                                onTimelineRangeChange = ledgerViewModel::updateTimelineRange
                            )

                            AppDestination.LEDGER -> LedgerScreen(
                                uiState = uiState,
                                isEnglish = isEnglish,
                                onSearchChange = ledgerViewModel::updateSearchQuery,
                                onBankFilterChange = ledgerViewModel::updateSelectedBank,
                                onStatusFilterChange = ledgerViewModel::updateStatusFilter,
                                onSortChange = ledgerViewModel::updateSortOption,
                                onAdvanceAllClick = {
                                    ledgerViewModel.advanceAllActiveByOnePeriod { count ->
                                        if (count > 0) {
                                            scope.launch {
                                                val result = snackbarHostState.showSnackbar(
                                                    message = context.getString(R.string.ledger_advanced_msg, count),
                                                    actionLabel = context.getString(R.string.ledger_undo),
                                                    duration = SnackbarDuration.Long
                                                )
                                                if (result == SnackbarResult.ActionPerformed) {
                                                    ledgerViewModel.undoAdvanceAll()
                                                }
                                            }
                                        }
                                    }
                                },
                                onManageBanksClick = { showBankSettings = true },
                                onAdjustPeriod = ledgerViewModel::adjustRemainingPeriods,
                                onEditItem = { item ->
                                    editingInstallment = item
                                    showInstallmentForm = true
                                },
                                onShareItemCard = { item -> shareCardItem = item },
                                onDeleteItem = ledgerViewModel::deleteInstallment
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
                                onShowMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                        }
                    }
                }
            }
        }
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
            it.bankName.trim() == targetShareItem.bankName.trim()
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
}
