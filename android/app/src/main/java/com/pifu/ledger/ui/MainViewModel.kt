package com.pifu.ledger.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pifu.ledger.PifuApplication
import com.pifu.ledger.ai.PrivacySanitizer
import com.pifu.ledger.ai.ScreenshotOcrHelper
import com.pifu.ledger.capture.PifuNotificationListenerService
import com.pifu.ledger.data.local.SyncConfig
import com.pifu.ledger.data.remote.FundQuote
import com.pifu.ledger.data.remote.FundSearchItem
import com.pifu.ledger.domain.model.Account
import com.pifu.ledger.domain.model.AccountType
import com.pifu.ledger.domain.model.CaptureSource
import com.pifu.ledger.domain.model.Category
import com.pifu.ledger.domain.model.CategoryRule
import com.pifu.ledger.domain.model.FundHolding
import com.pifu.ledger.domain.model.LedgerTransaction
import com.pifu.ledger.domain.model.RawCaptureInput
import com.pifu.ledger.domain.model.RecurringBill
import com.pifu.ledger.domain.model.SavingsGoal
import com.pifu.ledger.domain.model.TransactionType
import com.pifu.ledger.domain.parser.AlipayNotificationParser
import com.pifu.ledger.domain.parser.WeChatNotificationParser
import com.pifu.ledger.update.AppUpdater
import com.pifu.ledger.update.ReleaseUpdateInfo
import com.pifu.ledger.util.CapturePermissionStatus
import com.pifu.ledger.util.OppoKeepAliveHelper
import com.pifu.ledger.util.UuidV7
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class CategoryBreakdownItem(
    val categoryId: String,
    val categoryName: String,
    val iconKey: String,
    val colorHex: Long,
    val totalCents: Long,
    val ratio: Float
)

data class AccountBalanceItem(
    val account: Account,
    val balanceCents: Long,
    val txCount: Int
)

data class MonthlyTrendPoint(
    val label: String,
    val expenseCents: Long,
    val incomeCents: Long
)

data class MonthSummaryState(
    val yearMonth: YearMonth = YearMonth.now(),
    val netExpenseCents: Long = 0L,
    val grossExpenseCents: Long = 0L,
    val refundedCents: Long = 0L,
    val incomeCents: Long = 0L,
    val investNetProfitCents: Long = 0L,
    val netBalanceCents: Long = 0L,
    val monthlyBudgetCents: Long = 0L,
    val remainingBudgetCents: Long = 0L,
    val dailyAllowanceCents: Long = 0L,
    val expenseBreakdown: List<CategoryBreakdownItem> = emptyList(),
    val dailyExpenses: List<Pair<Int, Long>> = emptyList(),
    val sixMonthTrend: List<MonthlyTrendPoint> = emptyList()
)

data class WalletSummaryState(
    val totalAssetsCents: Long = 0L,
    val totalLiabilitiesCents: Long = 0L,
    val netWorthCents: Long = 0L,
    val liquidCashCents: Long = 0L,
    val dailyAccounts: List<AccountBalanceItem> = emptyList(),
    val wealthAccounts: List<AccountBalanceItem> = emptyList(),
    val bankAccounts: List<AccountBalanceItem> = emptyList(),
    val creditAccounts: List<AccountBalanceItem> = emptyList(),
    val fundTotalMarketValueCents: Long = 0L,
    val fundTotalCostCents: Long = 0L,
    val fundTotalProfitCents: Long = 0L,
    val fundDailyProfitCents: Long = 0L,
    val allAccountBalances: Map<String, Long> = emptyMap()
)

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data object UpToDate : UpdateUiState
    data class Available(val info: ReleaseUpdateInfo) : UpdateUiState
    data class Downloading(val info: ReleaseUpdateInfo, val progress: Float) : UpdateUiState
    data class ReadyToInstall(val info: ReleaseUpdateInfo, val apkFile: File) : UpdateUiState
    data class Error(val message: String) : UpdateUiState
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as PifuApplication
    private val ledgerRepo = app.container.ledgerRepository
    private val syncRepo = app.container.syncRepository
    private val prefs = app.container.preferencesStore
    private val zone = ZoneId.systemDefault()

    private val _selectedMonth = MutableStateFlow(YearMonth.now())
    val selectedMonth: StateFlow<YearMonth> = _selectedMonth.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _filterType = MutableStateFlow<TransactionType?>(null)
    val filterType: StateFlow<TransactionType?> = _filterType.asStateFlow()

    private val _filterAccountId = MutableStateFlow<String?>(null)
    val filterAccountId: StateFlow<String?> = _filterAccountId.asStateFlow()

    private val _permissionStatus = MutableStateFlow(OppoKeepAliveHelper.inspectStatus(app))
    val permissionStatus: StateFlow<CapturePermissionStatus> = _permissionStatus.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _editingTransaction = MutableStateFlow<LedgerTransaction?>(null)
    val editingTransaction: StateFlow<LedgerTransaction?> = _editingTransaction.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    private val _aiQaLoading = MutableStateFlow(false)
    val aiQaLoading: StateFlow<Boolean> = _aiQaLoading.asStateFlow()

    private val _aiQaAnswer = MutableStateFlow<String?>(null)
    val aiQaAnswer: StateFlow<String?> = _aiQaAnswer.asStateFlow()

    private val _ocrBusy = MutableStateFlow(false)
    val ocrBusy: StateFlow<Boolean> = _ocrBusy.asStateFlow()

    private val _isRefreshingFunds = MutableStateFlow(false)
    val isRefreshingFunds: StateFlow<Boolean> = _isRefreshingFunds.asStateFlow()

    private val _fundSearchResults = MutableStateFlow<List<FundSearchItem>>(emptyList())
    val fundSearchResults: StateFlow<List<FundSearchItem>> = _fundSearchResults.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 10)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    val accounts: StateFlow<List<Account>> = ledgerRepo.accounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val categories: StateFlow<List<Category>> = ledgerRepo.categories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val rules: StateFlow<List<CategoryRule>> = ledgerRepo.rules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recurringBills: StateFlow<List<RecurringBill>> = ledgerRepo.recurringBills
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savingsGoals: StateFlow<List<SavingsGoal>> = ledgerRepo.savingsGoals
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val fundHoldings: StateFlow<List<FundHolding>> = ledgerRepo.fundHoldings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val confirmedTransactions: StateFlow<List<LedgerTransaction>> = ledgerRepo.confirmedTransactions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingReviewTransactions: StateFlow<List<LedgerTransaction>> = ledgerRepo.pendingReviewTransactions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingReviewCount: StateFlow<Int> = ledgerRepo.pendingReviewCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val dirtyCount: StateFlow<Int> = ledgerRepo.dirtyCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val syncConfig: StateFlow<SyncConfig> = prefs.config

    val filteredMonthTransactions: StateFlow<List<LedgerTransaction>> = combine(
        confirmedTransactions,
        selectedMonth,
        searchQuery,
        filterType,
        filterAccountId
    ) { all, ym, q, typeF, accF ->
        val query = q.trim()
        all.filter { tx ->
            val dt = Instant.ofEpochMilli(tx.occurredAt).atZone(zone)
            val inMonth = dt.year == ym.year && dt.monthValue == ym.monthValue
            val matchType = typeF == null || tx.type == typeF
            val matchAcc = accF == null || tx.accountId == accF || tx.targetAccountId == accF
            val matchQuery = query.isEmpty() ||
                tx.merchant.contains(query, ignoreCase = true) ||
                tx.note.contains(query, ignoreCase = true)
            inMonth && matchType && matchAcc && matchQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val monthSummary: StateFlow<MonthSummaryState> = combine(
        confirmedTransactions,
        selectedMonth,
        categories,
        syncConfig
    ) { allTx, ym, cats, cfg ->
        computeMonthSummary(allTx, ym, cats, cfg.monthlyBudgetCents)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MonthSummaryState())

    val walletSummary: StateFlow<WalletSummaryState> = combine(
        confirmedTransactions,
        accounts,
        fundHoldings
    ) { allTx, accs, holdings ->
        computeWalletSummary(allTx, accs, holdings)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), WalletSummaryState())

    init {
        // Silent update check on startup so new GitHub Releases appear automatically without nagging
        checkForUpdate(silent = true)
    }

    fun refreshPermissions() {
        _permissionStatus.value = OppoKeepAliveHelper.inspectStatus(app)
    }

    fun prevMonth() { _selectedMonth.value = _selectedMonth.value.minusMonths(1) }
    fun nextMonth() { _selectedMonth.value = _selectedMonth.value.plusMonths(1) }

    fun setSearchQuery(q: String) { _searchQuery.value = q }
    fun setFilterType(type: TransactionType?) { _filterType.value = type }
    fun setFilterAccountId(accId: String?) { _filterAccountId.value = accId }

    fun toggleHideAmounts() { prefs.toggleHideAmounts() }
    fun setMonthlyBudget(cents: Long) {
        prefs.updateMonthlyBudget(cents)
        _toastMessage.tryEmit(if (cents > 0L) "月度预算已更新" else "已清除月度预算")
    }

    fun openTransactionById(txId: String) {
        viewModelScope.launch { _editingTransaction.value = ledgerRepo.getTransactionById(txId) }
    }

    fun startEditing(tx: LedgerTransaction) { _editingTransaction.value = tx }
    fun clearEditing() { _editingTransaction.value = null }

    fun saveTransaction(tx: LedgerTransaction, learnRule: Boolean) {
        viewModelScope.launch {
            ledgerRepo.saveTransaction(tx, learnRuleForMerchant = learnRule)
            _editingTransaction.value = null
            _toastMessage.tryEmit(if (learnRule) "已保存并记住「${tx.merchant}」规则" else "已保存")
        }
    }

    fun deleteTransaction(txId: String) {
        viewModelScope.launch {
            ledgerRepo.softDeleteTransaction(txId)
            _editingTransaction.value = null
            _toastMessage.tryEmit("已删除账单")
        }
    }

    fun confirmReview(txId: String, categoryId: String?, accountId: String?, learnRule: Boolean) {
        viewModelScope.launch {
            ledgerRepo.confirmReviewTransaction(txId, categoryId, accountId, learnRule)
            _toastMessage.tryEmit(if (learnRule) "已入账并记住分类规则" else "已确认入账")
        }
    }

    fun ignoreReview(txId: String) {
        viewModelScope.launch {
            ledgerRepo.ignoreTransaction(txId)
            _toastMessage.tryEmit("已忽略")
        }
    }

    // --- Wallet Actions ---

    fun saveAccount(account: Account) {
        viewModelScope.launch {
            ledgerRepo.saveAccount(account)
            _toastMessage.tryEmit("账户「${account.name}」已保存")
        }
    }

    fun deleteAccount(accountId: String) {
        viewModelScope.launch {
            ledgerRepo.deleteAccount(accountId)
            _toastMessage.tryEmit("账户已删除")
        }
    }

    fun calibrateAccountBalance(accountId: String, targetActualCents: Long, recordAsProfitLoss: Boolean = false) {
        viewModelScope.launch {
            val current = walletSummary.value.allAccountBalances[accountId] ?: 0L
            val delta = ledgerRepo.updateWealthMarketValue(accountId, current, targetActualCents, recordAsProfitLoss)
            val msg = when {
                delta == 0L -> "余额已一致，无需更新"
                recordAsProfitLoss && delta > 0L -> "已更新市值，记入理财收益 +${com.pifu.ledger.domain.model.MoneyFormat.formatYuan(delta)}"
                recordAsProfitLoss && delta < 0L -> "已更新市值，记入理财亏损 -${com.pifu.ledger.domain.model.MoneyFormat.formatYuan(kotlin.math.abs(delta))}"
                else -> "余额校准完成（不计入收支）"
            }
            _toastMessage.tryEmit(msg)
        }
    }

    // --- Fund Holdings & Live Quotes ---

    fun searchFunds(keyword: String) {
        viewModelScope.launch {
            val res = ledgerRepo.fundQuoteClient.searchFunds(keyword)
            res.fold(
                onSuccess = { list ->
                    _fundSearchResults.value = list
                    if (list.isEmpty()) _toastMessage.tryEmit("未找到匹配基金，可尝试输入 6 位基金代码")
                },
                onFailure = { _toastMessage.tryEmit("搜索失败：${it.message}") }
            )
        }
    }

    fun clearFundSearch() {
        _fundSearchResults.value = emptyList()
    }

    fun fetchSingleFundQuote(code: String, onResult: (FundQuote?) -> Unit) {
        viewModelScope.launch {
            val res = ledgerRepo.fundQuoteClient.fetchBatchQuotes(listOf(code))
            val q = res.getOrNull()?.get(code.trim())
            if (q == null) {
                _toastMessage.tryEmit("未查询到代码 $code 的净值")
            }
            onResult(q)
        }
    }

    fun saveFundHolding(holding: FundHolding) {
        viewModelScope.launch {
            ledgerRepo.saveFundHolding(holding)
            _toastMessage.tryEmit("已保存基金「${holding.name}」")
        }
    }

    fun tradeFundHolding(holdingId: String, amountCents: Long, isBuy: Boolean, cashAccountId: String?) {
        viewModelScope.launch {
            ledgerRepo.tradeFundHolding(holdingId, amountCents, isBuy, cashAccountId)
            _toastMessage.tryEmit(if (isBuy) "已记录加仓" else "已记录减仓/赎回")
        }
    }

    fun deleteFundHolding(holdingId: String) {
        viewModelScope.launch {
            ledgerRepo.deleteFundHolding(holdingId)
            _toastMessage.tryEmit("已移除基金持仓")
        }
    }

    fun refreshAllFunds() {
        viewModelScope.launch {
            _isRefreshingFunds.value = true
            val res = ledgerRepo.refreshAllFundQuotes()
            _isRefreshingFunds.value = false
            _toastMessage.tryEmit(
                res.fold(
                    { cnt -> if (cnt > 0) "已刷新 $cnt 只基金最新净值" else "当前暂无基金持仓" },
                    { "净值刷新失败：${it.message}" }
                )
            )
        }
    }

    fun createTransfer(fromAccountId: String, toAccountId: String, amountCents: Long, note: String) {
        viewModelScope.launch {
            ledgerRepo.createTransfer(fromAccountId, toAccountId, amountCents, note)
            _toastMessage.tryEmit("互转/还款已记录")
        }
    }

    fun updateDefaultPaymentAccounts(wechatAccountId: String, alipayAccountId: String) {
        prefs.updateDefaultPaymentAccounts(wechatAccountId, alipayAccountId)
        _toastMessage.tryEmit("微信/支付宝默认扣款账户已更新")
    }

    // --- Recurring Bills ---

    fun saveRecurringBill(bill: RecurringBill) {
        viewModelScope.launch {
            ledgerRepo.saveRecurringBill(bill)
            _toastMessage.tryEmit("周期账单「${bill.name}」已保存")
        }
    }

    fun deleteRecurringBill(billId: String) {
        viewModelScope.launch {
            ledgerRepo.deleteRecurringBill(billId)
            _toastMessage.tryEmit("已删除周期账单")
        }
    }

    fun recordRecurringBillNow(billId: String) {
        viewModelScope.launch {
            val ym = YearMonth.now().toString()
            ledgerRepo.recordRecurringBillForMonth(billId, ym)
            _toastMessage.tryEmit("已记入本月流水")
        }
    }

    // --- Savings Goals ---

    fun saveSavingsGoal(goal: SavingsGoal) {
        viewModelScope.launch {
            ledgerRepo.saveSavingsGoal(goal)
            _toastMessage.tryEmit("存钱目标「${goal.name}」已保存")
        }
    }

    fun adjustSavingsGoal(goalId: String, deltaCents: Long) {
        viewModelScope.launch {
            ledgerRepo.updateSavingsGoalAmount(goalId, deltaCents)
            _toastMessage.tryEmit(if (deltaCents >= 0) "已存入一笔" else "已取出一笔")
        }
    }

    fun deleteSavingsGoal(goalId: String) {
        viewModelScope.launch {
            ledgerRepo.deleteSavingsGoal(goalId)
            _toastMessage.tryEmit("已删除目标")
        }
    }

    // --- Rules ---

    fun saveRule(name: String, pattern: String, categoryId: String) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            ledgerRepo.saveRule(
                CategoryRule(
                    id = UuidV7.generate(now),
                    name = name.ifBlank { "规则：$pattern" },
                    matchPattern = pattern.trim(),
                    targetCategoryId = categoryId,
                    priority = 40,
                    enabled = true,
                    updatedAt = now
                )
            )
            _toastMessage.tryEmit("规则已添加")
        }
    }

    fun toggleRule(rule: CategoryRule, enabled: Boolean) {
        viewModelScope.launch { ledgerRepo.saveRule(rule.copy(enabled = enabled)) }
    }

    fun deleteRule(ruleId: String) {
        viewModelScope.launch {
            ledgerRepo.deleteRule(ruleId)
            _toastMessage.tryEmit("已删除规则")
        }
    }

    // --- Local Backup / Restore & CSV Bill Import (SAF) ---

    fun exportBackupToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val result = runCatching {
                val jsonText = ledgerRepo.exportLocalBackupJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(jsonText.toByteArray(Charsets.UTF_8))
                    } ?: error("无法写入目标文件")
                }
            }
            _toastMessage.tryEmit(result.fold({ "本地备份已导出" }, { "导出失败：${it.message}" }))
        }
    }

    fun restoreBackupFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val result = runCatching {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("无法读取备份文件")
                }
                ledgerRepo.restoreLocalBackupJson(raw)
            }
            _toastMessage.tryEmit(result.fold({ "恢复成功，共恢复 $it 条交易" }, { "恢复失败：${it.message}" }))
        }
    }

    fun importCsvFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val result = runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("无法读取账单文件")
                }
                ledgerRepo.importCsvBytes(bytes)
            }
            _toastMessage.tryEmit(
                result.fold(
                    { s -> "${s.formatLabel}：导入 ${s.importedCount} 条，合并 ${s.mergedCount} 条，跳过重复 ${s.duplicateCount} 条" },
                    { "导入失败：${it.message}" }
                )
            )
        }
    }

    // --- App In-App Auto-Update ---

    fun updateUpdaterConfig(githubRepo: String, useChinaMirror: Boolean, customUrl: String) {
        prefs.updateUpdaterConfig(githubRepo, useChinaMirror, customUrl)
        _toastMessage.tryEmit("更新源配置已保存")
    }

    fun checkForUpdate(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) _updateState.value = UpdateUiState.Checking
            val cfg = prefs.config.value
            val res = AppUpdater.checkForUpdate(cfg.githubUpdateRepo, cfg.customUpdateUrl)
            res.fold(
                onSuccess = { info ->
                    if (info != null) {
                        _updateState.value = UpdateUiState.Available(info)
                    } else {
                        _updateState.value = if (silent) UpdateUiState.Idle else UpdateUiState.UpToDate
                        if (!silent) _toastMessage.tryEmit("当前已是最新版本")
                    }
                },
                onFailure = { err ->
                    if (!silent) {
                        _updateState.value = UpdateUiState.Error(err.message ?: "检查更新失败")
                        _toastMessage.tryEmit("检查更新失败：${err.message}")
                    }
                }
            )
        }
    }

    fun downloadUpdate() {
        val current = _updateState.value
        val info = when (current) {
            is UpdateUiState.Available -> current.info
            else -> return
        }
        viewModelScope.launch {
            _updateState.value = UpdateUiState.Downloading(info, 0f)
            val res = AppUpdater.downloadApk(
                context = app,
                release = info,
                useChinaMirror = prefs.config.value.useChinaMirror,
                onProgress = { p -> _updateState.value = UpdateUiState.Downloading(info, p) }
            )
            res.fold(
                onSuccess = { file ->
                    _updateState.value = UpdateUiState.ReadyToInstall(info, file)
                    val launched = AppUpdater.launchApkInstaller(app, file)
                    if (!launched) {
                        _toastMessage.tryEmit("请先允许本应用「安装未知应用」，返回后再点立即安装")
                    }
                },
                onFailure = { err ->
                    _updateState.value = UpdateUiState.Available(info)
                    _toastMessage.tryEmit("下载失败：${err.message}")
                }
            )
        }
    }

    fun installDownloadedUpdate() {
        val st = _updateState.value as? UpdateUiState.ReadyToInstall ?: return
        val launched = AppUpdater.launchApkInstaller(app, st.apkFile)
        if (!launched) {
            _toastMessage.tryEmit("请先允许本应用「安装未知应用」，授权后再次点击即可安装")
        }
    }

    fun dismissUpdateBanner() {
        _updateState.value = UpdateUiState.Idle
    }

    // --- AI Features ② ③ ④ ---

    fun updateAiConfig(baseUrl: String, apiKey: String, model: String, autoClassifyFallback: Boolean) {
        prefs.updateAiConfig(baseUrl, apiKey, model, autoClassifyFallback)
        _toastMessage.tryEmit("AI 配置已保存在本地")
    }

    fun testAiConnection() {
        viewModelScope.launch {
            val cfg = prefs.config.value.toAiConfig()
            val res = ledgerRepo.aiClient.testConnection(cfg)
            _toastMessage.tryEmit(res.fold({ it }, { "AI 测试失败：${it.message}" }))
        }
    }

    fun aiClassifyPendingItem(txId: String) {
        viewModelScope.launch {
            _toastMessage.tryEmit("正在调用 AI 识别分类...")
            val res = ledgerRepo.enrichPendingTransactionWithAi(txId)
            _toastMessage.tryEmit(res.fold({ it }, { "AI 识别失败：${it.message}" }))
        }
    }

    fun recognizeScreenshotUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _ocrBusy.value = true
            _toastMessage.tryEmit("正在离线 OCR 识别截图文字...")
            val ocrRes = ScreenshotOcrHelper.recognizeTextFromUri(context, uri)
            val ocrText = ocrRes.getOrElse { err ->
                _ocrBusy.value = false
                _toastMessage.tryEmit("截图文字提取失败：${err.message}")
                return@launch
            }
            if (ocrText.isBlank()) {
                _ocrBusy.value = false
                _toastMessage.tryEmit("未在图片中识别到文字")
                return@launch
            }

            val aiCfg = prefs.config.value.toAiConfig()
            val catNames = categories.value.filter { it.type != TransactionType.ADJUSTMENT }.map { it.name }
            val accNames = accounts.value.map { it.name }

            val extracted = if (aiCfg.isReady) {
                _toastMessage.tryEmit("OCR 完成，正在用 AI 精准提取账单...")
                ledgerRepo.aiClient.extractBillFromOcrText(aiCfg, ocrText, catNames, accNames)
                    .getOrNull()
                    ?: ScreenshotOcrHelper.extractOfflineFallback(ocrText)
            } else {
                ScreenshotOcrHelper.extractOfflineFallback(ocrText)
            }

            _ocrBusy.value = false
            if (extracted == null) {
                _toastMessage.tryEmit("未能从截图中提取到有效金额")
                return@launch
            }

            val draft = ledgerRepo.buildDraftFromScreenshotBill(extracted, ocrText)
            if (draft == null) {
                _toastMessage.tryEmit("截图金额格式无法解析")
                return@launch
            }
            _editingTransaction.value = draft
            _toastMessage.tryEmit(if (aiCfg.isReady) "AI 识图完成，请核对后点保存" else "离线 OCR 完成，请核对后点保存")
        }
    }

    fun askAiAboutLedger(question: String) {
        val q = question.trim()
        if (q.isBlank()) return
        viewModelScope.launch {
            val aiCfg = prefs.config.value.toAiConfig()
            if (!aiCfg.isReady) {
                _aiQaAnswer.value = "请先前往「设置 → AI 智能助手」粘贴你的 API Key，配置后即可随时自然语言查账与月度消费复盘。"
                return@launch
            }
            _aiQaLoading.value = true
            val digest = buildAnonymizedDigest()
            val res = ledgerRepo.aiClient.askLedger(aiCfg, q, digest)
            _aiQaLoading.value = false
            res.fold(
                onSuccess = { _aiQaAnswer.value = it },
                onFailure = {
                    _aiQaAnswer.value = "请求失败：${it.message}"
                }
            )
        }
    }

    private fun buildAnonymizedDigest(): String {
        val s = monthSummary.value
        val catMap = categories.value.associateBy { it.id }
        val ym = selectedMonth.value
        val monthTx = confirmedTransactions.value.filter { tx ->
            val dt = Instant.ofEpochMilli(tx.occurredAt).atZone(zone)
            dt.year == ym.year && dt.monthValue == ym.monthValue && !tx.excludeFromStats
        }
        val dateFmt = java.time.format.DateTimeFormatter.ofPattern("MM-dd")
        return buildString {
            appendLine("统计月份：${ym.year}年${ym.monthValue}月")
            appendLine("净支出：${com.pifu.ledger.domain.model.MoneyFormat.formatYuan(s.netExpenseCents)}，收入：${com.pifu.ledger.domain.model.MoneyFormat.formatYuan(s.incomeCents)}，结余：${com.pifu.ledger.domain.model.MoneyFormat.formatYuan(s.netBalanceCents)}")
            if (s.monthlyBudgetCents > 0L) {
                appendLine("月度预算：${com.pifu.ledger.domain.model.MoneyFormat.formatYuan(s.monthlyBudgetCents)}，剩余：${com.pifu.ledger.domain.model.MoneyFormat.formatYuan(s.remainingBudgetCents)}")
            }
            appendLine("支出分类明细：")
            s.expenseBreakdown.forEach { b ->
                appendLine("- ${b.categoryName}: ${com.pifu.ledger.domain.model.MoneyFormat.formatYuan(b.totalCents)} (${(b.ratio * 100).toInt()}%)")
            }
            appendLine("近6月支出趋势：" + s.sixMonthTrend.joinToString("，") { "${it.label}支${com.pifu.ledger.domain.model.MoneyFormat.formatPlainDecimal(it.expenseCents)}" })
            appendLine("本月脱敏流水（最多60条）：")
            monthTx.take(60).forEach { tx ->
                val day = Instant.ofEpochMilli(tx.occurredAt).atZone(zone).format(dateFmt)
                val catName = catMap[tx.categoryId]?.name ?: tx.type.label
                val safeMerchant = PrivacySanitizer.sanitizeText(tx.merchant).take(20)
                appendLine("$day | ${tx.type.label} | $catName | $safeMerchant | ${com.pifu.ledger.domain.model.MoneyFormat.formatPlainDecimal(tx.amountCents)}")
            }
        }
    }

    // --- Optional Server Sync ---

    fun updateServerConfig(url: String, token: String) {
        prefs.updateServerConfig(url, token)
        _toastMessage.tryEmit("同步配置已保存")
    }

    fun updateCapturePrefs(autoRecord: Boolean, notify: Boolean) {
        prefs.updateCapturePrefs(autoRecord, notify)
    }

    fun testServerConnection() {
        viewModelScope.launch {
            _isSyncing.value = true
            val res = syncRepo.testConnection()
            _isSyncing.value = false
            _toastMessage.tryEmit(res.fold({ it }, { "连接失败：${it.message}" }))
        }
    }

    fun triggerSyncNow() {
        viewModelScope.launch {
            _isSyncing.value = true
            val res = syncRepo.syncNow()
            _isSyncing.value = false
            _toastMessage.tryEmit(res.message)
        }
    }

    // --- Built-in Simulators ---

    fun simulateWeChatPayment() {
        viewModelScope.launch {
            PifuNotificationListenerService.handleCaptureResult(
                app,
                RawCaptureInput(
                    source = CaptureSource.WECHAT_NOTIFICATION,
                    packageName = WeChatNotificationParser.WECHAT_PACKAGE,
                    title = "微信支付",
                    content = "微信支付凭证：向[瑞幸咖啡]付款28.50元",
                    receivedAt = System.currentTimeMillis()
                )
            )
            _toastMessage.tryEmit("已模拟微信付款 ¥28.50")
        }
    }

    fun simulateBankSmsCrossChannelMerge() {
        viewModelScope.launch {
            PifuNotificationListenerService.handleCaptureResult(
                app,
                RawCaptureInput(
                    source = CaptureSource.BANK_SMS,
                    packageName = "sms",
                    sender = "95555",
                    content = "【招商银行】您账户1234于今日在财付通消费人民币28.50元，余额4520.30元。",
                    receivedAt = System.currentTimeMillis()
                )
            )
            _toastMessage.tryEmit("已模拟招行短信 ¥28.50（跨渠道自动去重合并）")
        }
    }

    fun simulateHuabeiRepay() {
        viewModelScope.launch {
            PifuNotificationListenerService.handleCaptureResult(
                app,
                RawCaptureInput(
                    source = CaptureSource.ALIPAY_NOTIFICATION,
                    packageName = AlipayNotificationParser.ALIPAY_PACKAGE,
                    title = "支付宝通知",
                    content = "花呗还款成功，还款金额500.00元",
                    receivedAt = System.currentTimeMillis()
                )
            )
            _toastMessage.tryEmit("已模拟支付宝还花呗 ¥500（自动双向转账，不计支出）")
        }
    }

    fun simulateAlipayPendingReview() {
        viewModelScope.launch {
            PifuNotificationListenerService.handleCaptureResult(
                app,
                RawCaptureInput(
                    source = CaptureSource.ALIPAY_NOTIFICATION,
                    packageName = AlipayNotificationParser.ALIPAY_PACKAGE,
                    title = "支付宝通知",
                    content = "你有一笔68.00元的支出，向巷口五金百货付款成功",
                    receivedAt = System.currentTimeMillis()
                )
            )
            _toastMessage.tryEmit("已模拟未知商户 ¥68.00 → 进入待确认箱")
        }
    }

    private fun computeMonthSummary(
        allTx: List<LedgerTransaction>,
        ym: YearMonth,
        categories: List<Category>,
        monthlyBudgetCents: Long
    ): MonthSummaryState {
        val catMap = categories.associateBy { it.id }
        val monthTx = allTx.filter { tx ->
            val dt = Instant.ofEpochMilli(tx.occurredAt).atZone(zone)
            dt.year == ym.year && dt.monthValue == ym.monthValue
        }

        val investGain = monthTx.filter { it.categoryId == "cat-invest-gain" && !it.excludeFromStats }.sumOf { it.amountCents }
        val investLoss = monthTx.filter { it.categoryId == "cat-invest-loss" && !it.excludeFromStats }.sumOf { it.amountCents }
        val investNet = investGain - investLoss

        // Daily living expenses exclude investment fluctuation losses so food/living budgets stay accurate
        val countableExpenses = monthTx.filter {
            it.type == TransactionType.EXPENSE && !it.excludeFromStats && it.categoryId != "cat-invest-loss"
        }
        val grossExpense = countableExpenses.sumOf { it.amountCents }
        val refunded = monthTx.filter { it.isRefund && !it.excludeFromStats }.sumOf { it.amountCents }
        val netExpense = maxOf(0L, grossExpense - refunded)

        val income = monthTx.filter {
            it.type == TransactionType.INCOME && !it.isRefund && !it.excludeFromStats
        }.sumOf { it.amountCents }

        val remainingBudget = if (monthlyBudgetCents > 0L) monthlyBudgetCents - netExpense else 0L
        val today = LocalDate.now(zone)
        val remainingDays = when {
            ym == YearMonth.from(today) -> (ym.lengthOfMonth() - today.dayOfMonth + 1).coerceAtLeast(1)
            ym.isAfter(YearMonth.from(today)) -> ym.lengthOfMonth()
            else -> 1
        }
        val dailyAllowance = if (monthlyBudgetCents > 0L && remainingBudget > 0L) {
            remainingBudget / remainingDays
        } else 0L

        val byCat = countableExpenses.groupBy { it.categoryId ?: "cat-other-exp" }
            .map { (catId, list) ->
                val sum = list.sumOf { it.amountCents }
                val cat = catMap[catId]
                CategoryBreakdownItem(
                    categoryId = catId,
                    categoryName = cat?.name ?: "未分类",
                    iconKey = cat?.iconKey ?: "category",
                    colorHex = cat?.colorHex ?: 0xFF64748B,
                    totalCents = sum,
                    ratio = if (grossExpense > 0L) sum.toFloat() / grossExpense.toFloat() else 0f
                )
            }
            .sortedByDescending { it.totalCents }

        val daysInMonth = ym.lengthOfMonth()
        val dailyMap = LongArray(daysInMonth + 1)
        for (tx in countableExpenses) {
            val day = Instant.ofEpochMilli(tx.occurredAt).atZone(zone).dayOfMonth
            if (day in 1..daysInMonth) dailyMap[day] += tx.amountCents
        }
        val dailySeries = (1..daysInMonth).map { it to dailyMap[it] }

        // 6-month trend ending at selectedMonth
        val trend = (5 downTo 0).map { offset ->
            val targetYm = ym.minusMonths(offset.toLong())
            val mTx = allTx.filter { tx ->
                val dt = Instant.ofEpochMilli(tx.occurredAt).atZone(zone)
                dt.year == targetYm.year && dt.monthValue == targetYm.monthValue
            }
            val exp = maxOf(
                0L,
                mTx.filter { it.type == TransactionType.EXPENSE && !it.excludeFromStats }.sumOf { it.amountCents } -
                    mTx.filter { it.isRefund && !it.excludeFromStats }.sumOf { it.amountCents }
            )
            val inc = mTx.filter { it.type == TransactionType.INCOME && !it.isRefund && !it.excludeFromStats }
                .sumOf { it.amountCents }
            MonthlyTrendPoint("${targetYm.monthValue}月", exp, inc)
        }

        return MonthSummaryState(
            yearMonth = ym,
            netExpenseCents = netExpense,
            grossExpenseCents = grossExpense,
            refundedCents = refunded,
            incomeCents = income,
            investNetProfitCents = investNet,
            netBalanceCents = income - netExpense - investLoss,
            monthlyBudgetCents = monthlyBudgetCents,
            remainingBudgetCents = remainingBudget,
            dailyAllowanceCents = dailyAllowance,
            expenseBreakdown = byCat,
            dailyExpenses = dailySeries,
            sixMonthTrend = trend
        )
    }

    private fun computeWalletSummary(
        allTx: List<LedgerTransaction>,
        accounts: List<Account>,
        holdings: List<FundHolding>
    ): WalletSummaryState {
        val balanceDelta = mutableMapOf<String, Long>()
        val txCountMap = mutableMapOf<String, Int>()
        for (tx in allTx) {
            val accId = tx.accountId
            when (tx.type) {
                TransactionType.EXPENSE -> if (accId != null) {
                    txCountMap[accId] = (txCountMap[accId] ?: 0) + 1
                    balanceDelta[accId] = (balanceDelta[accId] ?: 0L) - tx.amountCents
                }
                TransactionType.INCOME -> if (accId != null) {
                    txCountMap[accId] = (txCountMap[accId] ?: 0) + 1
                    balanceDelta[accId] = (balanceDelta[accId] ?: 0L) + tx.amountCents
                }
                TransactionType.TRANSFER -> {
                    if (accId != null) {
                        txCountMap[accId] = (txCountMap[accId] ?: 0) + 1
                        balanceDelta[accId] = (balanceDelta[accId] ?: 0L) - tx.amountCents
                    }
                    tx.targetAccountId?.let { target ->
                        balanceDelta[target] = (balanceDelta[target] ?: 0L) + tx.amountCents
                        txCountMap[target] = (txCountMap[target] ?: 0) + 1
                    }
                }
                TransactionType.ADJUSTMENT -> if (accId != null) {
                    txCountMap[accId] = (txCountMap[accId] ?: 0) + 1
                    balanceDelta[accId] = (balanceDelta[accId] ?: 0L) + tx.amountCents
                }
            }
        }

        val items = accounts.map { acc ->
            val bal = acc.initialBalanceCents + (balanceDelta[acc.id] ?: 0L)
            AccountBalanceItem(acc, bal, txCountMap[acc.id] ?: 0)
        }

        val fundMarketValue = holdings.sumOf { it.marketValueCents }
        val fundCost = holdings.sumOf { it.costCents }
        val fundProfit = fundMarketValue - fundCost
        val fundDailyProfit = holdings.sumOf { it.dailyProfitCents }

        var assets = fundMarketValue
        var liabilities = 0L
        for (item in items) {
            if (!item.account.includeInNetWorth) continue
            if (item.balanceCents >= 0L) {
                assets += item.balanceCents
            } else {
                liabilities += kotlin.math.abs(item.balanceCents)
            }
        }

        // Keep 零钱通 & 余额宝 inside dailyAccounts (liquid spendable money!) while preserving yield update actions
        val dailyItems = items.filter {
            it.account.type in setOf(AccountType.WECHAT, AccountType.ALIPAY, AccountType.CASH, AccountType.OTHER)
        }
        val bankItems = items.filter { it.account.type == AccountType.DEBIT_CARD }
        val wealthItems = items.filter { it.account.type == AccountType.INVESTMENT }
        val liquidCash = (dailyItems + bankItems)
            .filter { it.account.includeInNetWorth && it.balanceCents > 0L }
            .sumOf { it.balanceCents }

        return WalletSummaryState(
            totalAssetsCents = assets,
            totalLiabilitiesCents = liabilities,
            netWorthCents = assets - liabilities,
            liquidCashCents = liquidCash,
            dailyAccounts = dailyItems,
            wealthAccounts = wealthItems,
            bankAccounts = bankItems,
            creditAccounts = items.filter { it.account.type == AccountType.CREDIT_CARD },
            fundTotalMarketValueCents = fundMarketValue,
            fundTotalCostCents = fundCost,
            fundTotalProfitCents = fundProfit,
            fundDailyProfitCents = fundDailyProfit,
            allAccountBalances = items.associate { it.account.id to it.balanceCents }
        )
    }
}
