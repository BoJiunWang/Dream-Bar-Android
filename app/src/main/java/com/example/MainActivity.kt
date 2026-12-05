package com.example

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.AuthManager
import com.example.core.configureAppCheck
import com.example.data.local.LedgerDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.remote.FirestoreLedgerDataSource
import com.example.data.repository.HybridLedgerRepository
import com.example.domain.model.AppLanguage
import com.example.domain.model.InstallmentItem
import com.example.system.ReminderScheduler
import com.example.ui.components.BankSettingsDialog
import com.example.ui.components.InstallmentFormDialog
import com.example.ui.components.PayoffCelebrationModal
import com.example.ui.components.ShareCardDialog
import com.example.ui.screens.AiAnalyzerScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.LedgerScreen
import com.example.ui.screens.ToolsSettingsScreen
import com.example.ui.theme.InstallmentLedgerTheme
import com.example.ui.viewmodel.AiAnalyzerViewModel
import com.example.ui.viewmodel.LedgerViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 檔案層級：Presentation / 應用程式主入口（MainActivity）
 * 套用模式：Composition Root + Adaptive Navigation Shell
 * 原生 API：Firebase App Check、enableEdgeToEdge()、CredentialManager、LocaleManager、WorkManager
 *
 * 為什麼這樣設計（Why）：
 * 1. onCreate() 最前端第一行即執行 configureAppCheck(this, intent)，確保 Debug Token 在任何 UI
 *    或 Firebase 呼叫前同步寫入，杜絕 AI Logic HTTP 403 錯誤。
 * 2. 透過 key(uid) 隔離不同 Google 帳號的 LedgerViewModel 與 Firestore 監聽器，切換帳號零洩漏。
 * 3. 採用 BoxWithConstraints 自適應導覽（手機底部 NavigationBar / 平板左側 NavigationRail），
 *    並透過 CompositionLocalProvider 即時切換繁體中文／英文語系資源。
 */
private enum class AppDestination(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    DASHBOARD(R.string.nav_dashboard, Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    LEDGER(R.string.nav_ledger, Icons.Filled.FormatListBulleted, Icons.Outlined.FormatListBulleted, "nav_ledger"),
    AI_ANALYZER(R.string.nav_ai, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_ai"),
    TOOLS(R.string.nav_tools, Icons.Filled.Tune, Icons.Outlined.Tune, "nav_tools")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: 必須於 setContent、ViewModel 或任何 Firebase 呼叫前配置 App Check
        configureAppCheck(this, intent)

        // STEP 2: 啟用強制 Edge-to-Edge 全螢幕邊距適配
        enableEdgeToEdge()

        setContent {
            InstallmentLedgerRoot()
        }
    }
}

@Composable
private fun InstallmentLedgerRoot() {
    val baseContext = LocalContext.current
    val appContext = remember(baseContext) { baseContext.applicationContext }
    val scope = rememberCoroutineScope()
    val credentialManager = remember(baseContext) { CredentialManager.create(baseContext) }

    // 單例 Repository 依賴組裝（Constructor Injection）
    val preferencesRepository = remember(appContext) { PreferencesRepository(appContext) }
    val hybridRepository = remember(appContext) {
        val dao = LedgerDatabase.getInstance(appContext).ledgerDao()
        val remote = FirestoreLedgerDataSource(appContext)
        HybridLedgerRepository(dao = dao, remote = remote)
    }

    val preferences by preferencesRepository.preferencesFlow.collectAsStateWithLifecycle(
        initialValue = com.example.domain.model.AppPreferences()
    )

    // 監聽 Firebase Auth 狀態，並於啟動時嘗試靜默 Google 登入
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

    // 同步每日 09:00 WorkManager 繳款提醒排程
    LaunchedEffect(preferences.globalReminderEnabled) {
        ReminderScheduler.syncSchedule(appContext, preferences.globalReminderEnabled)
    }

    // 即時套用 App 內雙語語系（同時同步系統 Per-App LocaleManager）
    val localizedContext = remember(baseContext, preferences.language) {
        createLocalizedContext(baseContext, preferences.language)
    }
    val localizedConfig = remember(localizedContext) { localizedContext.resources.configuration }

    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedConfig
    ) {
        InstallmentLedgerTheme(themeMode = preferences.themeMode) {
            val uid = currentUser?.uid
            // 依 UID 隔離 ViewModel 與 Firestore 監聽生命週期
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
                val aiViewModel: AiAnalyzerViewModel = viewModel(
                    key = "ai_${uid ?: "guest"}"
                )

                MainAppScaffold(
                    ledgerViewModel = ledgerViewModel,
                    aiViewModel = aiViewModel,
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
                        applySystemPerAppLocale(baseContext, lang)
                    }
                )
            }
        }
    }
}

@Composable
private fun MainAppScaffold(
    ledgerViewModel: LedgerViewModel,
    aiViewModel: AiAnalyzerViewModel,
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

    val uiState by ledgerViewModel.uiState.collectAsStateWithLifecycle()
    val preferences by ledgerViewModel.preferences.collectAsStateWithLifecycle()
    val aiState by aiViewModel.uiState.collectAsStateWithLifecycle()

    val isEnglish = preferences.language == AppLanguage.EN

    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.DASHBOARD) }
    var showInstallmentForm by remember { mutableStateOf(false) }
    var editingInstallment by remember { mutableStateOf<InstallmentItem?>(null) }
    var showBankSettings by remember { mutableStateOf(false) }
    var shareCardItem by remember { mutableStateOf<InstallmentItem?>(null) }

    // 子分頁按下系統返回鍵時回到總覽頁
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
                    NavigationBar {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.tag)
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (currentDestination == AppDestination.LEDGER || currentDestination == AppDestination.DASHBOARD) {
                    FloatingActionButton(
                        onClick = {
                            editingInstallment = null
                            showInstallmentForm = true
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_add_installment")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.ledger_add)
                        )
                    }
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
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.tag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentDestination) {
                        AppDestination.DASHBOARD -> DashboardScreen(
                            uiState = uiState,
                            isSignedIn = isSignedIn,
                            isEnglish = isEnglish,
                            onAddClick = {
                                editingInstallment = null
                                showInstallmentForm = true
                            },
                            onManageBanksClick = { showBankSettings = true },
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

                        AppDestination.AI_ANALYZER -> AiAnalyzerScreen(
                            uiState = aiState,
                            viewModel = aiViewModel,
                            isEnglish = isEnglish,
                            onImportInstallments = { items ->
                                ledgerViewModel.importInstallments(items) { importedCount ->
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            context.getString(R.string.ai_imported_toast, importedCount)
                                        )
                                    }
                                    currentDestination = AppDestination.LEDGER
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
                            onLanguageChange = onLanguageApplied,
                            onGlobalReminderToggle = ledgerViewModel::setGlobalReminderEnabled,
                            onManageBanksClick = { showBankSettings = true },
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

    // 新增 / 編輯分期彈窗
    if (showInstallmentForm) {
        InstallmentFormDialog(
            initialItem = editingInstallment,
            existingBanks = uiState.availableBanks,
            onDismiss = { showInstallmentForm = false },
            onSave = { item, isNew ->
                ledgerViewModel.saveInstallment(item, isNew) {
                    showInstallmentForm = false
                }
            }
        )
    }

    // 銀行結帳／扣款日管理彈窗
    if (showBankSettings) {
        BankSettingsDialog(
            bankSettings = uiState.bankSettings,
            onDismiss = { showBankSettings = false },
            onSaveBank = ledgerViewModel::saveBankSetting,
            onDeleteBank = ledgerViewModel::deleteBankSetting
        )
    }

    // Zero-PII 可分享進度卡片預覽彈窗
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

    // 3 模式慶祝彈窗（新增分期 / 單期完成 / 全數繳清 5 群彩色煙火）
    val activeCelebration = uiState.activeCelebration
    if (activeCelebration != null) {
        PayoffCelebrationModal(
            event = activeCelebration,
            onDismiss = ledgerViewModel::dismissCelebration
        )
    }
}

private fun createLocalizedContext(base: Context, language: AppLanguage): Context {
    val locale = when (language) {
        AppLanguage.ZH_TW -> Locale.TRADITIONAL_CHINESE
        AppLanguage.EN -> Locale.ENGLISH
    }
    val config = Configuration(base.resources.configuration).apply {
        setLocale(locale)
    }
    return base.createConfigurationContext(config)
}

private fun applySystemPerAppLocale(context: Context, language: AppLanguage) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        try {
            val lm = context.getSystemService(LocaleManager::class.java)
            lm?.applicationLocales = LocaleList.forLanguageTags(language.tag)
        } catch (_: Exception) {
            // 安全忽略不支援環境
        }
    }
}
