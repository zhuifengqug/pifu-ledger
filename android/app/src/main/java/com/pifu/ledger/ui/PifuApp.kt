package com.pifu.ledger.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pifu.ledger.ui.screens.AddEditTransactionSheet
import com.pifu.ledger.ui.screens.ReviewQueueSheet
import com.pifu.ledger.ui.screens.SettingsScreen
import com.pifu.ledger.ui.screens.SummaryScreen
import com.pifu.ledger.ui.screens.TransactionsScreen
import com.pifu.ledger.ui.screens.WalletScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PifuApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    val selectedMonth by viewModel.selectedMonth.collectAsStateWithLifecycle()
    val filteredTransactions by viewModel.filteredMonthTransactions.collectAsStateWithLifecycle()
    val allConfirmed by viewModel.confirmedTransactions.collectAsStateWithLifecycle()
    val pendingTransactions by viewModel.pendingReviewTransactions.collectAsStateWithLifecycle()
    val pendingCount by viewModel.pendingReviewCount.collectAsStateWithLifecycle()
    val summary by viewModel.monthSummary.collectAsStateWithLifecycle()
    val walletSummary by viewModel.walletSummary.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    val recurringBills by viewModel.recurringBills.collectAsStateWithLifecycle()
    val savingsGoals by viewModel.savingsGoals.collectAsStateWithLifecycle()
    val fundHoldings by viewModel.fundHoldings.collectAsStateWithLifecycle()
    val fundSearchResults by viewModel.fundSearchResults.collectAsStateWithLifecycle()
    val isRefreshingFunds by viewModel.isRefreshingFunds.collectAsStateWithLifecycle()
    val permissionStatus by viewModel.permissionStatus.collectAsStateWithLifecycle()
    val syncConfig by viewModel.syncConfig.collectAsStateWithLifecycle()
    val dirtyCount by viewModel.dirtyCount.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val aiQaLoading by viewModel.aiQaLoading.collectAsStateWithLifecycle()
    val aiQaAnswer by viewModel.aiQaAnswer.collectAsStateWithLifecycle()
    val ocrBusy by viewModel.ocrBusy.collectAsStateWithLifecycle()
    val editingTransaction by viewModel.editingTransaction.collectAsStateWithLifecycle()

    val quickScreenshotPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> if (uri != null) viewModel.recognizeScreenshotUri(context, uri) }
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val filterType by viewModel.filterType.collectAsStateWithLifecycle()
    val filterAccountId by viewModel.filterAccountId.collectAsStateWithLifecycle()

    var currentTab by remember { mutableIntStateOf(0) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var showReviewSheet by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val tabTitles = listOf("蚍蜉记账", "钱包", "汇总", "设置")

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = tabTitles[currentTab],
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background
                ),
                actions = {
                    if (currentTab == 0) {
                        IconButton(
                            onClick = { quickScreenshotPicker.launch("image/*") },
                            enabled = !ocrBusy
                        ) {
                            Icon(
                                Icons.Rounded.ImageSearch,
                                contentDescription = "截图识账",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { showSearchBar = !showSearchBar }) {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = "搜索",
                                tint = if (showSearchBar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (currentTab in 0..2) {
                        IconButton(onClick = { viewModel.toggleHideAmounts() }) {
                            Icon(
                                imageVector = if (syncConfig.hideAmounts) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "隐藏金额",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (currentTab == 0 || currentTab == 2) {
                FloatingActionButton(
                    onClick = { showCreateSheet = true },
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "记一笔")
                }
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    val navColors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    NavigationBarItem(
                        selected = currentTab == 0,
                        onClick = { currentTab = 0 },
                        icon = { Icon(Icons.AutoMirrored.Rounded.ListAlt, contentDescription = null) },
                        label = { Text("流水") },
                        colors = navColors
                    )
                    NavigationBarItem(
                        selected = currentTab == 1,
                        onClick = { currentTab = 1 },
                        icon = { Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null) },
                        label = { Text("钱包") },
                        colors = navColors
                    )
                    NavigationBarItem(
                        selected = currentTab == 2,
                        onClick = { currentTab = 2 },
                        icon = { Icon(Icons.Rounded.BarChart, contentDescription = null) },
                        label = { Text("汇总") },
                        colors = navColors
                    )
                    NavigationBarItem(
                        selected = currentTab == 3,
                        onClick = {
                            viewModel.refreshPermissions()
                            currentTab = 3
                        },
                        icon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                        label = { Text("设置") },
                        colors = navColors
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (currentTab) {
                0 -> TransactionsScreen(
                    selectedMonth = selectedMonth,
                    summary = summary,
                    transactions = filteredTransactions,
                    categories = categories,
                    accounts = accounts,
                    pendingCount = pendingCount,
                    hideAmounts = syncConfig.hideAmounts,
                    showSearchBar = showSearchBar,
                    searchQuery = searchQuery,
                    filterType = filterType,
                    filterAccountId = filterAccountId,
                    permissionStatus = permissionStatus,
                    updateState = updateState,
                    onPrevMonth = { viewModel.prevMonth() },
                    onNextMonth = { viewModel.nextMonth() },
                    onSearchQueryChange = { viewModel.setSearchQuery(it) },
                    onFilterTypeChange = { viewModel.setFilterType(it) },
                    onFilterAccountChange = { viewModel.setFilterAccountId(it) },
                    onClickTransaction = { viewModel.startEditing(it) },
                    onOpenReviewQueue = { showReviewSheet = true },
                    onOpenPermissionsSetup = {
                        viewModel.refreshPermissions()
                        currentTab = 3
                    },
                    onSetMonthlyBudget = { viewModel.setMonthlyBudget(it) },
                    onDownloadUpdate = { viewModel.downloadUpdate() },
                    onInstallUpdate = { viewModel.installDownloadedUpdate() },
                    onDismissUpdate = { viewModel.dismissUpdateBanner() }
                )

                1 -> WalletScreen(
                    walletSummary = walletSummary,
                    accounts = accounts,
                    categories = categories,
                    allTransactions = allConfirmed,
                    recurringBills = recurringBills,
                    savingsGoals = savingsGoals,
                    fundHoldings = fundHoldings,
                    fundSearchResults = fundSearchResults,
                    isRefreshingFunds = isRefreshingFunds,
                    defaultWeChatAccountId = syncConfig.defaultWeChatAccountId,
                    defaultAlipayAccountId = syncConfig.defaultAlipayAccountId,
                    hideAmounts = syncConfig.hideAmounts,
                    onSaveAccount = { viewModel.saveAccount(it) },
                    onDeleteAccount = { viewModel.deleteAccount(it) },
                    onCalibrateBalance = { id, cents, asPnl -> viewModel.calibrateAccountBalance(id, cents, asPnl) },
                    onCreateTransfer = { f, t, c, n -> viewModel.createTransfer(f, t, c, n) },
                    onUpdateDefaultPaymentAccounts = { wx, ali -> viewModel.updateDefaultPaymentAccounts(wx, ali) },
                    onSaveRecurringBill = { viewModel.saveRecurringBill(it) },
                    onDeleteRecurringBill = { viewModel.deleteRecurringBill(it) },
                    onRecordRecurringNow = { viewModel.recordRecurringBillNow(it) },
                    onSaveSavingsGoal = { viewModel.saveSavingsGoal(it) },
                    onAdjustSavingsGoal = { id, delta -> viewModel.adjustSavingsGoal(id, delta) },
                    onDeleteSavingsGoal = { viewModel.deleteSavingsGoal(it) },
                    onSearchFunds = { viewModel.searchFunds(it) },
                    onClearFundSearch = { viewModel.clearFundSearch() },
                    onFetchFundQuote = { code, cb -> viewModel.fetchSingleFundQuote(code, cb) },
                    onSaveFundHolding = { viewModel.saveFundHolding(it) },
                    onTradeFundHolding = { id, amt, buy, acc -> viewModel.tradeFundHolding(id, amt, buy, acc) },
                    onDeleteFundHolding = { viewModel.deleteFundHolding(it) },
                    onRefreshAllFunds = { viewModel.refreshAllFunds() }
                )

                2 -> SummaryScreen(
                    selectedMonth = selectedMonth,
                    summary = summary,
                    hideAmounts = syncConfig.hideAmounts,
                    aiQaLoading = aiQaLoading,
                    aiQaAnswer = aiQaAnswer,
                    onPrevMonth = { viewModel.prevMonth() },
                    onNextMonth = { viewModel.nextMonth() },
                    onSetMonthlyBudget = { viewModel.setMonthlyBudget(it) },
                    onAskAi = { viewModel.askAiAboutLedger(it) }
                )

                3 -> SettingsScreen(
                    permissionStatus = permissionStatus,
                    syncConfig = syncConfig,
                    dirtyCount = dirtyCount,
                    isSyncing = isSyncing,
                    updateState = updateState,
                    rules = rules,
                    categories = categories,
                    onRefreshPermissions = { viewModel.refreshPermissions() },
                    onCheckUpdate = { viewModel.checkForUpdate(silent = false) },
                    onDownloadUpdate = { viewModel.downloadUpdate() },
                    onInstallUpdate = { viewModel.installDownloadedUpdate() },
                    onSaveUpdaterConfig = { r, m, u -> viewModel.updateUpdaterConfig(r, m, u) },
                    onExportBackup = { uri -> viewModel.exportBackupToUri(context, uri) },
                    onRestoreBackup = { uri -> viewModel.restoreBackupFromUri(context, uri) },
                    onImportCsv = { uri -> viewModel.importCsvFromUri(context, uri) },
                    onPickScreenshotOcr = { uri -> viewModel.recognizeScreenshotUri(context, uri) },
                    onSaveAiConfig = { url, key, model, auto -> viewModel.updateAiConfig(url, key, model, auto) },
                    onTestAiConnection = { viewModel.testAiConnection() },
                    onSaveServerConfig = { u, t -> viewModel.updateServerConfig(u, t) },
                    onTestConnection = { viewModel.testServerConnection() },
                    onSyncNow = { viewModel.triggerSyncNow() },
                    onUpdateCapturePrefs = { auto, notify -> viewModel.updateCapturePrefs(auto, notify) },
                    onAddRule = { n, p, c -> viewModel.saveRule(n, p, c) },
                    onToggleRule = { r, e -> viewModel.toggleRule(r, e) },
                    onDeleteRule = { viewModel.deleteRule(it) },
                    onSimulateWeChat = { viewModel.simulateWeChatPayment() },
                    onSimulateBankMerge = { viewModel.simulateBankSmsCrossChannelMerge() },
                    onSimulateHuabeiRepay = { viewModel.simulateHuabeiRepay() },
                    onSimulateAlipayReview = { viewModel.simulateAlipayPendingReview() }
                )
            }
        }
    }

    if (showReviewSheet) {
        ReviewQueueSheet(
            pendingList = pendingTransactions,
            categories = categories,
            aiConfigured = syncConfig.toAiConfig().isReady,
            onConfirm = { txId, catId, learn -> viewModel.confirmReview(txId, catId, null, learn) },
            onIgnore = { viewModel.ignoreReview(it) },
            onEdit = {
                showReviewSheet = false
                viewModel.startEditing(it)
            },
            onAiClassify = { viewModel.aiClassifyPendingItem(it) },
            onDismiss = { showReviewSheet = false }
        )
    }

    if (showCreateSheet) {
        AddEditTransactionSheet(
            initial = null,
            categories = categories,
            accounts = accounts,
            onDismiss = { showCreateSheet = false },
            onSave = { tx, learn ->
                viewModel.saveTransaction(tx, learn)
                showCreateSheet = false
            }
        )
    }

    editingTransaction?.let { tx ->
        AddEditTransactionSheet(
            initial = tx,
            categories = categories,
            accounts = accounts,
            onDismiss = { viewModel.clearEditing() },
            onSave = { updated, learn -> viewModel.saveTransaction(updated, learn) },
            onDelete = { viewModel.deleteTransaction(it) }
        )
    }
}
