package com.pifu.ledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pifu.ledger.data.remote.FundQuote
import com.pifu.ledger.data.remote.FundSearchItem
import com.pifu.ledger.domain.model.Account
import com.pifu.ledger.domain.model.AccountType
import com.pifu.ledger.domain.model.Category
import com.pifu.ledger.domain.model.FundHolding
import com.pifu.ledger.domain.model.LedgerTransaction
import com.pifu.ledger.domain.model.MoneyFormat
import com.pifu.ledger.domain.model.RecurringBill
import com.pifu.ledger.domain.model.SavingsGoal
import com.pifu.ledger.domain.model.TransactionType
import com.pifu.ledger.ui.AccountBalanceItem
import com.pifu.ledger.ui.WalletSummaryState
import com.pifu.ledger.ui.components.AccountIconBadge
import com.pifu.ledger.ui.components.MinimalCard
import com.pifu.ledger.ui.components.MoneyText
import com.pifu.ledger.ui.components.SectionHeader
import com.pifu.ledger.ui.theme.AmberWarn
import com.pifu.ledger.ui.theme.ExpenseRed
import com.pifu.ledger.ui.theme.IncomeGreen
import com.pifu.ledger.util.UuidV7
import java.time.YearMonth

@Composable
fun WalletScreen(
    walletSummary: WalletSummaryState,
    accounts: List<Account>,
    categories: List<Category>,
    allTransactions: List<LedgerTransaction>,
    recurringBills: List<RecurringBill>,
    savingsGoals: List<SavingsGoal>,
    fundHoldings: List<FundHolding>,
    fundSearchResults: List<FundSearchItem>,
    isRefreshingFunds: Boolean,
    defaultWeChatAccountId: String,
    defaultAlipayAccountId: String,
    hideAmounts: Boolean,
    onSaveAccount: (Account) -> Unit,
    onDeleteAccount: (String) -> Unit,
    onCalibrateBalance: (String, Long, Boolean) -> Unit,
    onCreateTransfer: (String, String, Long, String) -> Unit,
    onUpdateDefaultPaymentAccounts: (String, String) -> Unit,
    onSaveRecurringBill: (RecurringBill) -> Unit,
    onDeleteRecurringBill: (String) -> Unit,
    onRecordRecurringNow: (String) -> Unit,
    onSaveSavingsGoal: (SavingsGoal) -> Unit,
    onAdjustSavingsGoal: (String, Long) -> Unit,
    onDeleteSavingsGoal: (String) -> Unit,
    onSearchFunds: (String) -> Unit,
    onClearFundSearch: () -> Unit,
    onFetchFundQuote: (String, (FundQuote?) -> Unit) -> Unit,
    onSaveFundHolding: (FundHolding) -> Unit,
    onTradeFundHolding: (String, Long, Boolean, String?) -> Unit,
    onDeleteFundHolding: (String) -> Unit,
    onRefreshAllFunds: () -> Unit
) {
    // 0: 账户, 1: 基金, 2: 订阅, 3: 攒钱
    var segment by remember { mutableIntStateOf(0) }
    var selectedAccountDetail by remember { mutableStateOf<AccountBalanceItem?>(null) }
    var editingAccount by remember { mutableStateOf<Account?>(null) }
    var showCreateAccount by remember { mutableStateOf(false) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var transferPresetToId by remember { mutableStateOf<String?>(null) }
    var calibratingAccount by remember { mutableStateOf<Pair<AccountBalanceItem, Boolean>?>(null) } // item to defaultRecordAsPnl
    var showDefaultPayDialog by remember { mutableStateOf(false) }

    var showAddFund by remember { mutableStateOf(false) }
    var selectedFundDetail by remember { mutableStateOf<FundHolding?>(null) }
    var tradingFund by remember { mutableStateOf<Pair<FundHolding, Boolean>?>(null) } // holding to isBuy

    var showAddRecurring by remember { mutableStateOf(false) }
    var showAddGoal by remember { mutableStateOf(false) }
    var adjustingGoal by remember { mutableStateOf<Pair<SavingsGoal, Boolean>?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Minimalist 4-segment switcher inside Wallet
        item(key = "wallet-segment") {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("账户", "基金", "订阅", "攒钱").forEachIndexed { idx, label ->
                        val active = segment == idx
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { segment = idx }
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        when (segment) {
            0 -> {
                // Net Worth Hero Card
                item(key = "net-worth") {
                    MinimalCard(contentPadding = 18.dp) {
                        Text("净资产", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(2.dp))
                        MoneyText(
                            cents = walletSummary.netWorthCents,
                            hideAmounts = hideAmounts,
                            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            splitDecimals = true
                        )
                        if (!hideAmounts) {
                            val subInfo = buildString {
                                append("随时可花活钱 ${MoneyFormat.formatYuan(walletSummary.liquidCashCents)}")
                                if (walletSummary.fundTotalMarketValueCents > 0L) {
                                    append(" · 基金市值 ${MoneyFormat.formatYuan(walletSummary.fundTotalMarketValueCents)}")
                                }
                            }
                            Text(
                                text = subInfo,
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(28.dp)
                        ) {
                            Column {
                                Text("总资产", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                MoneyText(
                                    cents = walletSummary.totalAssetsCents,
                                    hideAmounts = hideAmounts,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = IncomeGreen
                                )
                            }
                            Column {
                                Text("总负债（花呗/信用卡）", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                MoneyText(
                                    cents = walletSummary.totalLiabilitiesCents,
                                    hideAmounts = hideAmounts,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (walletSummary.totalLiabilitiesCents > 0) ExpenseRed else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    transferPresetToId = accounts.firstOrNull { it.name.contains("花呗") }?.id
                                    showTransferDialog = true
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("互转 / 还花呗")
                            }
                            OutlinedButton(
                                onClick = { showCreateAccount = true },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("添加账户")
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(8.dp))
                        val wxDefaultName = accounts.firstOrNull { it.id == defaultWeChatAccountId }?.name ?: "微信零钱"
                        val aliDefaultName = accounts.firstOrNull { it.id == defaultAlipayAccountId }?.name ?: "支付宝"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showDefaultPayDialog = true }
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "默认扣款：微信→$wxDefaultName · 支付宝→$aliDefaultName",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "修改",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Daily Liquid Wallets (including 零钱通 & 余额宝 — immediately spendable AND yield-bearing!)
                if (walletSummary.dailyAccounts.isNotEmpty()) {
                    val yieldAccIds = setOf("acc-yuebao", "acc-lingqiantong")
                    item(key = "group-daily") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SectionHeader("日常活期钱包（随时可花）")
                            AccountGroupCard(
                                items = walletSummary.dailyAccounts,
                                hideAmounts = hideAmounts,
                                onClickItem = { selectedAccountDetail = it },
                                onQuickAction = { item ->
                                    calibratingAccount = item to (item.account.id in yieldAccIds)
                                },
                                quickActionLabelProvider = { item ->
                                    if (item.account.id in yieldAccIds) "记收益/校准" else "校准"
                                }
                            )
                        }
                    }
                }

                // Bank Debit Cards
                if (walletSummary.bankAccounts.isNotEmpty()) {
                    item(key = "group-bank") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SectionHeader("储蓄卡（微信/支付宝可直接绑定扣款）")
                            AccountGroupCard(
                                items = walletSummary.bankAccounts,
                                hideAmounts = hideAmounts,
                                onClickItem = { selectedAccountDetail = it },
                                onQuickAction = { calibratingAccount = it to false },
                                quickActionLabelProvider = { "校准" }
                            )
                        }
                    }
                }

                // Investment Accounts (Fund / Other investments)
                if (walletSummary.wealthAccounts.isNotEmpty()) {
                    item(key = "group-wealth") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SectionHeader(
                                title = "中长期理财账户",
                                actionLabel = "看基金持仓 →",
                                onAction = { segment = 1 }
                            )
                            AccountGroupCard(
                                items = walletSummary.wealthAccounts,
                                hideAmounts = hideAmounts,
                                onClickItem = { selectedAccountDetail = it },
                                onQuickAction = { calibratingAccount = it to true },
                                quickActionLabelProvider = { "更新市值" }
                            )
                        }
                    }
                }

                // Credit Accounts
                if (walletSummary.creditAccounts.isNotEmpty()) {
                    item(key = "group-credit") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SectionHeader("信用账户（花呗 / 信用卡）")
                            AccountGroupCard(
                                items = walletSummary.creditAccounts,
                                hideAmounts = hideAmounts,
                                onClickItem = { selectedAccountDetail = it },
                                onQuickAction = { item ->
                                    transferPresetToId = item.account.id
                                    showTransferDialog = true
                                },
                                quickActionLabelProvider = { "去还款" }
                            )
                        }
                    }
                }
            }

            1 -> {
                // Fund Portfolio Segment (Scheme 2)
                val totalReturnPct = if (walletSummary.fundTotalCostCents > 0L) {
                    walletSummary.fundTotalProfitCents.toDouble() / walletSummary.fundTotalCostCents.toDouble() * 100.0
                } else 0.0

                item(key = "fund-summary") {
                    MinimalCard(contentPadding = 18.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column {
                                Text("基金持仓总市值", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(2.dp))
                                MoneyText(
                                    cents = walletSummary.fundTotalMarketValueCents,
                                    hideAmounts = hideAmounts,
                                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                                    splitDecimals = true
                                )
                            }
                            OutlinedButton(
                                onClick = onRefreshAllFunds,
                                enabled = !isRefreshingFunds && fundHoldings.isNotEmpty(),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isRefreshingFunds) "刷新中" else "刷净值", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        if (isRefreshingFunds) {
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(24.dp)
                        ) {
                            Column {
                                Text("最近交易日盈亏", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                MoneyText(
                                    cents = walletSummary.fundDailyProfitCents,
                                    hideAmounts = hideAmounts,
                                    signed = true,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = chinaPnlColor(walletSummary.fundDailyProfitCents)
                                )
                            }
                            Column {
                                Text("累计持有收益", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MoneyText(
                                        cents = walletSummary.fundTotalProfitCents,
                                        hideAmounts = hideAmounts,
                                        signed = true,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = chinaPnlColor(walletSummary.fundTotalProfitCents)
                                    )
                                    if (walletSummary.fundTotalCostCents > 0L) {
                                        Text(
                                            text = "${if (totalReturnPct >= 0) "+" else ""}${String.format("%.2f", totalReturnPct)}%",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = chinaPnlColor(walletSummary.fundTotalProfitCents)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = {
                                onClearFundSearch()
                                showAddFund = true
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("添加基金 / 货币基金（支持代码或名称搜索）")
                        }
                    }
                }

                if (fundHoldings.isEmpty()) {
                    item(key = "fund-empty") {
                        MinimalCard(contentPadding = 24.dp) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("暂无基金持仓", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                                Text(
                                    "支持输入 6 位代码（如 005827、000198）或名称搜索，直接照抄支付宝里的「持有金额 + 持有收益」即可自动算份额与每日盈亏。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    item(key = "fund-list") {
                        MinimalCard(contentPadding = 0.dp) {
                            fundHoldings.forEachIndexed { idx, h ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedFundDetail = h }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = h.name,
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant
                                            ) {
                                                Text(
                                                    text = h.code,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(3.dp))
                                        val meta = if (h.isMoneyFund) {
                                            "7日年化 ${String.format("%.2f", h.dailyChangePct)}% · 万份收益 ¥${String.format("%.4f", h.tenThousandProfitYuan)}"
                                        } else {
                                            "净值 ${String.format("%.4f", h.latestNav)} (${h.latestNavDate.ifBlank { "待刷新" }}) · 日涨跌 ${if (h.dailyChangePct >= 0) "+" else ""}${String.format("%.2f", h.dailyChangePct)}%"
                                        }
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(horizontalAlignment = Alignment.End) {
                                        MoneyText(
                                            cents = h.marketValueCents,
                                            hideAmounts = hideAmounts,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                        val subPnl = if (h.isMoneyFund) h.dailyProfitCents else h.totalProfitCents
                                        val subLabel = if (h.isMoneyFund) "日估 " else "持有 "
                                        Text(
                                            text = if (hideAmounts) "${subLabel}****" else "$subLabel${MoneyFormat.formatYuan(subPnl, signed = true)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = chinaPnlColor(subPnl)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                // Recurring Bills Segment
                val currentYm = YearMonth.now().toString()
                val monthlyFixedExpense = recurringBills
                    .filter { it.enabled && it.type == TransactionType.EXPENSE }
                    .sumOf { it.amountCents }
                val monthlyFixedIncome = recurringBills
                    .filter { it.enabled && it.type == TransactionType.INCOME }
                    .sumOf { it.amountCents }

                item(key = "recurring-summary") {
                    MinimalCard(contentPadding = 18.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("每月固定支出", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                MoneyText(
                                    cents = monthlyFixedExpense,
                                    hideAmounts = hideAmounts,
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    splitDecimals = true
                                )
                                if (monthlyFixedIncome > 0L) {
                                    Text(
                                        "每月固定收入 ${if (hideAmounts) "****" else MoneyFormat.formatYuan(monthlyFixedIncome)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = IncomeGreen
                                    )
                                }
                            }
                            Button(onClick = { showAddRecurring = true }, shape = RoundedCornerShape(12.dp)) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("新增")
                            }
                        }
                    }
                }

                if (recurringBills.isEmpty()) {
                    item(key = "recurring-empty") {
                        MinimalCard(contentPadding = 24.dp) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("还没有添加周期账单或订阅", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                                Text(
                                    "把话费、视频会员、网盘、房租或固定生活费记在这里，一眼看清每月固定开销",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    item(key = "recurring-list") {
                        MinimalCard(contentPadding = 0.dp) {
                            recurringBills.forEachIndexed { idx, bill ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                }
                                val recordedThisMonth = bill.lastRecordedMonth == currentYm
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(bill.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                        Text(
                                            "每月 ${bill.dayOfMonth} 日 · ${bill.type.label}${if (bill.note.isNotBlank()) " · ${bill.note}" else ""}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        MoneyText(
                                            cents = bill.amountCents,
                                            hideAmounts = hideAmounts,
                                            prefixOverride = if (bill.type == TransactionType.EXPENSE) "-" else "+",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (bill.type == TransactionType.INCOME) IncomeGreen else MaterialTheme.colorScheme.onSurface
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (recordedThisMonth) {
                                                Text("本月已记", style = MaterialTheme.typography.labelSmall, color = IncomeGreen)
                                            } else {
                                                TextButton(
                                                    onClick = { onRecordRecurringNow(bill.id) },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                                ) { Text("记入本月", style = MaterialTheme.typography.labelMedium) }
                                            }
                                            IconButton(onClick = { onDeleteRecurringBill(bill.id) }, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            3 -> {
                // Savings Goals Segment
                val totalSaved = savingsGoals.sumOf { it.currentAmountCents }
                val totalTarget = savingsGoals.sumOf { it.targetAmountCents }
                item(key = "goals-summary") {
                    MinimalCard(contentPadding = 18.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("已攒下总额", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                MoneyText(
                                    cents = totalSaved,
                                    hideAmounts = hideAmounts,
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                    splitDecimals = true
                                )
                                if (totalTarget > 0L) {
                                    Text(
                                        "总目标 ${if (hideAmounts) "****" else MoneyFormat.formatYuan(totalTarget)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Button(onClick = { showAddGoal = true }, shape = RoundedCornerShape(12.dp)) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("新目标")
                            }
                        }
                    }
                }

                if (savingsGoals.isEmpty()) {
                    item(key = "goals-empty") {
                        MinimalCard(contentPadding = 24.dp) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("设一个存钱小目标吧", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                                Text(
                                    "例如「换新设备 ¥5000」「假期旅行 ¥2000」「应急备用金 ¥3000」",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    savingsGoals.forEach { goal ->
                        item(key = "goal-${goal.id}") {
                            val ratio = if (goal.targetAmountCents > 0L) {
                                (goal.currentAmountCents.toFloat() / goal.targetAmountCents.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            MinimalCard(contentPadding = 16.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(goal.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                        if (!goal.deadlineDate.isNullOrBlank()) {
                                            Text("目标日期：${goal.deadlineDate}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Text(
                                        "${(ratio * 100).toInt()}%",
                                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        if (hideAmounts) "**** / ****" else "${MoneyFormat.formatYuan(goal.currentAmountCents)} / ${MoneyFormat.formatYuan(goal.targetAmountCents)}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(onClick = { adjustingGoal = goal to false }) { Text("取出") }
                                        TextButton(onClick = { adjustingGoal = goal to true }) { Text("+ 存入") }
                                        IconButton(onClick = { onDeleteSavingsGoal(goal.id) }, modifier = Modifier.size(34.dp)) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // --- Dialogs & Sheets ---

    selectedAccountDetail?.let { item ->
        val freshBal = walletSummary.allAccountBalances[item.account.id] ?: item.balanceCents
        val isWealth = item.account.type == AccountType.INVESTMENT || item.account.id in setOf("acc-yuebao", "acc-lingqiantong")
        val accTx = remember(allTransactions, item.account.id) {
            allTransactions.filter { it.accountId == item.account.id || it.targetAccountId == item.account.id }.take(20)
        }
        AccountDetailSheet(
            account = item.account,
            balanceCents = freshBal,
            isWealthAccount = isWealth,
            recentTransactions = accTx,
            hideAmounts = hideAmounts,
            onDismiss = { selectedAccountDetail = null },
            onCalibrate = {
                calibratingAccount = item.copy(balanceCents = freshBal) to isWealth
                selectedAccountDetail = null
            },
            onTransfer = {
                transferPresetToId = if (item.account.type == AccountType.CREDIT_CARD) item.account.id else null
                showTransferDialog = true
                selectedAccountDetail = null
            },
            onEdit = {
                editingAccount = item.account
                selectedAccountDetail = null
            }
        )
    }

    if (showCreateAccount || editingAccount != null) {
        AccountEditDialog(
            initial = editingAccount,
            onDismiss = {
                showCreateAccount = false
                editingAccount = null
            },
            onSave = { acc ->
                onSaveAccount(acc)
                showCreateAccount = false
                editingAccount = null
            },
            onDelete = editingAccount?.let { acc ->
                {
                    onDeleteAccount(acc.id)
                    editingAccount = null
                }
            }
        )
    }

    calibratingAccount?.let { (item, defaultPnl) ->
        BalanceCalibrateDialog(
            account = item.account,
            currentCents = item.balanceCents,
            defaultRecordAsProfitLoss = defaultPnl,
            onDismiss = { calibratingAccount = null },
            onConfirm = { targetCents, recordAsPnl ->
                onCalibrateBalance(item.account.id, targetCents, recordAsPnl)
                calibratingAccount = null
            }
        )
    }

    if (showDefaultPayDialog) {
        DefaultPaymentAccountDialog(
            accounts = accounts.filter { it.type != AccountType.INVESTMENT },
            currentWeChatId = defaultWeChatAccountId,
            currentAlipayId = defaultAlipayAccountId,
            onDismiss = { showDefaultPayDialog = false },
            onSave = { wx, ali ->
                onUpdateDefaultPaymentAccounts(wx, ali)
                showDefaultPayDialog = false
            }
        )
    }

    if (showTransferDialog) {
        TransferDialog(
            accounts = accounts,
            presetToAccountId = transferPresetToId,
            onDismiss = { showTransferDialog = false },
            onConfirm = { fromId, toId, cents, note ->
                onCreateTransfer(fromId, toId, cents, note)
                showTransferDialog = false
            }
        )
    }

    if (showAddFund) {
        AddFundHoldingDialog(
            searchResults = fundSearchResults,
            onSearch = onSearchFunds,
            onFetchQuote = onFetchFundQuote,
            onDismiss = { showAddFund = false },
            onSave = { h ->
                onSaveFundHolding(h)
                showAddFund = false
            }
        )
    }

    selectedFundDetail?.let { h ->
        FundDetailSheet(
            holding = h,
            hideAmounts = hideAmounts,
            onDismiss = { selectedFundDetail = null },
            onBuy = {
                tradingFund = h to true
                selectedFundDetail = null
            },
            onRedeem = {
                tradingFund = h to false
                selectedFundDetail = null
            },
            onDelete = {
                onDeleteFundHolding(h.id)
                selectedFundDetail = null
            }
        )
    }

    tradingFund?.let { (h, isBuy) ->
        TradeFundDialog(
            holding = h,
            isBuy = isBuy,
            cashAccounts = accounts.filter { it.type != AccountType.CREDIT_CARD },
            onDismiss = { tradingFund = null },
            onConfirm = { amtCents, accId ->
                onTradeFundHolding(h.id, amtCents, isBuy, accId)
                tradingFund = null
            }
        )
    }

    if (showAddRecurring) {
        AddRecurringBillDialog(
            categories = categories,
            accounts = accounts,
            onDismiss = { showAddRecurring = false },
            onSave = { bill ->
                onSaveRecurringBill(bill)
                showAddRecurring = false
            }
        )
    }

    if (showAddGoal) {
        AddSavingsGoalDialog(
            onDismiss = { showAddGoal = false },
            onSave = { goal ->
                onSaveSavingsGoal(goal)
                showAddGoal = false
            }
        )
    }

    adjustingGoal?.let { (goal, isDeposit) ->
        AdjustSavingsGoalDialog(
            goal = goal,
            isDeposit = isDeposit,
            onDismiss = { adjustingGoal = null },
            onConfirm = { delta ->
                onAdjustSavingsGoal(goal.id, delta)
                adjustingGoal = null
            }
        )
    }
}

/** Chinese fund market convention: positive gain = muted red, negative loss = muted green. */
@Composable
private fun chinaPnlColor(cents: Long): Color = when {
    cents > 0L -> ExpenseRed
    cents < 0L -> IncomeGreen
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun AccountGroupCard(
    items: List<AccountBalanceItem>,
    hideAmounts: Boolean,
    onClickItem: (AccountBalanceItem) -> Unit,
    onQuickAction: (AccountBalanceItem) -> Unit,
    quickActionLabelProvider: (AccountBalanceItem) -> String
) {
    MinimalCard(contentPadding = 0.dp) {
        items.forEachIndexed { idx, item ->
            if (idx > 0) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = 66.dp, end = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
            val acc = item.account
            val isCredit = acc.type == AccountType.CREDIT_CARD
            val usedDebtCents = if (isCredit && item.balanceCents < 0L) kotlin.math.abs(item.balanceCents) else 0L

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onClickItem(item) }
                    .padding(horizontal = 14.dp, vertical = 13.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AccountIconBadge(acc.iconKey, acc.type, size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(acc.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        val subtitle = buildString {
                            if (acc.cardLast4 != null) append("尾号 ${acc.cardLast4}")
                            if (isCredit && acc.repaymentDay != null) {
                                if (isNotEmpty()) append(" · ")
                                append("每月${acc.repaymentDay}日还款")
                            }
                            if (isEmpty()) append("${item.txCount} 笔流水")
                        }
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        MoneyText(
                            cents = item.balanceCents,
                            hideAmounts = hideAmounts,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (item.balanceCents < 0L) ExpenseRed else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = quickActionLabelProvider(item),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onQuickAction(item) }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }

                if (isCredit && acc.creditLimitCents > 0L) {
                    Spacer(Modifier.height(8.dp))
                    val ratio = (usedDebtCents.toFloat() / acc.creditLimitCents.toFloat()).coerceIn(0f, 1f)
                    val available = (acc.creditLimitCents - usedDebtCents).coerceAtLeast(0L)
                    LinearProgressIndicator(
                        progress = { ratio },
                        color = if (ratio > 0.8f) ExpenseRed else AmberWarn,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 52.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 52.dp, top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "可用额度 ${if (hideAmounts) "****" else MoneyFormat.formatYuan(available)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "总额度 ${if (hideAmounts) "****" else MoneyFormat.formatYuan(acc.creditLimitCents)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FundDetailSheet(
    holding: FundHolding,
    hideAmounts: Boolean,
    onDismiss: () -> Unit,
    onBuy: () -> Unit,
    onRedeem: () -> Unit,
    onDelete: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(holding.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "${holding.code} · ${if (holding.isMoneyFund) "货币基金" else "最新净值 ${String.format("%.4f", holding.latestNav)} (${holding.latestNavDate})"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onDelete) { Text("移除", color = ExpenseRed) }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("当前市值", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MoneyText(
                        cents = holding.marketValueCents,
                        hideAmounts = hideAmounts,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        splitDecimals = true
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("持有收益", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MoneyText(
                        cents = holding.totalProfitCents,
                        hideAmounts = hideAmounts,
                        signed = true,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = chinaPnlColor(holding.totalProfitCents)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "持有份额：${String.format("%.2f", holding.shares)} 份",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    if (holding.isMoneyFund) "7日年化：${String.format("%.2f", holding.dailyChangePct)}%"
                    else "持仓成本：${String.format("%.4f", holding.costNav)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onRedeem, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Text("减仓 / 赎回")
                }
                Button(onClick = onBuy, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Text("加仓 / 定投")
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun AddFundHoldingDialog(
    searchResults: List<FundSearchItem>,
    onSearch: (String) -> Unit,
    onFetchQuote: (String, (FundQuote?) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (FundHolding) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedQuote by remember { mutableStateOf<FundQuote?>(null) }
    var loadingQuote by remember { mutableStateOf(false) }
    var byAmountMode by remember { mutableStateOf(true) } // Default: super easy "持有金额 + 持有收益" mode
    var amountInput by remember { mutableStateOf("") }
    var profitInput by remember { mutableStateOf("0") }
    var sharesInput by remember { mutableStateOf("") }
    var costNavInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加基金持仓") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("基金代码或名称") },
                        placeholder = { Text("如 005827 / 沪深300 / 余额宝") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        val trimmed = query.trim()
                        if (trimmed.matches(Regex("^\\d{6}$"))) {
                            loadingQuote = true
                            onFetchQuote(trimmed) { q ->
                                loadingQuote = false
                                if (q != null) {
                                    selectedQuote = q
                                    costNavInput = if (q.isMoneyFund) "1.0000" else String.format("%.4f", q.latestNavScaled / 10000.0)
                                }
                            }
                        } else {
                            onSearch(trimmed)
                        }
                    }) {
                        Icon(Icons.Rounded.Search, contentDescription = "查询")
                    }
                }

                if (loadingQuote) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(3.dp))
                }

                if (selectedQuote == null && searchResults.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        searchResults.take(5).forEach { item ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        query = item.code
                                        loadingQuote = true
                                        onFetchQuote(item.code) { q ->
                                            loadingQuote = false
                                            if (q != null) {
                                                selectedQuote = q
                                                costNavInput = if (q.isMoneyFund) "1.0000" else String.format("%.4f", q.latestNavScaled / 10000.0)
                                            }
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(item.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text(item.code, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                selectedQuote?.let { q ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("${q.name} (${q.code})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            val info = if (q.isMoneyFund) {
                                "货币基金 · 7日年化 ${String.format("%.2f", q.dailyChangePct)}% · 万份收益 ¥${String.format("%.4f", q.tenThousandProfitYuan)}"
                            } else {
                                "最新净值 ${String.format("%.4f", q.latestNavScaled / 10000.0)} (${q.navDate}) · 日涨跌 ${if (q.dailyChangePct >= 0) "+" else ""}${String.format("%.2f", q.dailyChangePct)}%"
                            }
                            Text(info, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = byAmountMode,
                            onClick = { byAmountMode = true },
                            label = { Text("按金额录入（推荐）") }
                        )
                        FilterChip(
                            selected = !byAmountMode,
                            onClick = { byAmountMode = false },
                            label = { Text("按份额录入") }
                        )
                    }

                    if (byAmountMode) {
                        OutlinedTextField(
                            value = amountInput,
                            onValueChange = { amountInput = it },
                            label = { Text("当前持有金额（元）") },
                            prefix = { Text("¥ ") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                        if (!q.isMoneyFund) {
                            OutlinedTextField(
                                value = profitInput,
                                onValueChange = { profitInput = it },
                                label = { Text("持有收益（元，亏损填负数）") },
                                prefix = { Text("¥ ") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                            )
                        }
                    } else {
                        OutlinedTextField(
                            value = sharesInput,
                            onValueChange = { sharesInput = it },
                            label = { Text("持有份额") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                        if (!q.isMoneyFund) {
                            OutlinedTextField(
                                value = costNavInput,
                                onValueChange = { costNavInput = it },
                                label = { Text("持仓成本单价") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedQuote != null,
                onClick = {
                    val q = selectedQuote ?: return@Button
                    val now = System.currentTimeMillis()
                    val holding = if (byAmountMode) {
                        val amt = MoneyFormat.parseToCents(amountInput) ?: return@Button
                        if (amt <= 0L) return@Button
                        val pnl = if (q.isMoneyFund) 0L else (MoneyFormat.parseToCents(profitInput) ?: 0L)
                        FundHolding.fromAmountAndProfit(
                            id = UuidV7.generate(now),
                            code = q.code,
                            name = q.name,
                            isMoneyFund = q.isMoneyFund,
                            currentAmountCents = amt,
                            totalProfitCents = pnl,
                            latestNavScaled = q.latestNavScaled,
                            latestNavDate = q.navDate,
                            dailyChangePct = q.dailyChangePct,
                            tenThousandProfitYuan = q.tenThousandProfitYuan,
                            updatedAt = now
                        )
                    } else {
                        val sh = sharesInput.toDoubleOrNull() ?: return@Button
                        if (sh <= 0.0) return@Button
                        val costNav = if (q.isMoneyFund) 1.0 else (costNavInput.toDoubleOrNull() ?: (q.latestNavScaled / 10000.0))
                        val exactCostCents = kotlin.math.round(sh * costNav * 100.0).toLong().coerceAtLeast(0L)
                        FundHolding(
                            id = UuidV7.generate(now),
                            code = q.code,
                            name = q.name,
                            isMoneyFund = q.isMoneyFund,
                            sharesScaled = FundHolding.scale4(sh),
                            costCents = exactCostCents,
                            latestNavScaled = q.latestNavScaled,
                            latestNavDate = q.navDate,
                            dailyChangePct = q.dailyChangePct,
                            tenThousandProfitYuan = q.tenThousandProfitYuan,
                            updatedAt = now
                        )
                    }
                    onSave(holding)
                }
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TradeFundDialog(
    holding: FundHolding,
    isBuy: Boolean,
    cashAccounts: List<Account>,
    onDismiss: () -> Unit,
    onConfirm: (Long, String?) -> Unit
) {
    var amount by remember { mutableStateOf("") }
    var linkCash by remember { mutableStateOf(true) }
    var selectedAccId by remember {
        mutableStateOf(
            cashAccounts.firstOrNull { it.id == "acc-alipay" }?.id ?: cashAccounts.firstOrNull()?.id
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isBuy) "加仓「${holding.name}」" else "减仓/赎回「${holding.name}」") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text(if (isBuy) "买入金额（元）" else "赎回金额（元）") },
                    prefix = { Text("¥ ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isBuy) "同步扣减资金账户余额" else "同步退回资金账户余额",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Switch(checked = linkCash, onCheckedChange = { linkCash = it })
                }
                if (linkCash) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        cashAccounts.take(6).forEach { acc ->
                            FilterChip(
                                selected = selectedAccId == acc.id,
                                onClick = { selectedAccId = acc.id },
                                label = { Text(acc.name) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val cents = MoneyFormat.parseToCents(amount)
                if (cents != null && cents > 0L) {
                    onConfirm(cents, if (linkCash) selectedAccId else null)
                }
            }) { Text("确认") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountDetailSheet(
    account: Account,
    balanceCents: Long,
    isWealthAccount: Boolean,
    recentTransactions: List<LedgerTransaction>,
    hideAmounts: Boolean,
    onDismiss: () -> Unit,
    onCalibrate: () -> Unit,
    onTransfer: () -> Unit,
    onEdit: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AccountIconBadge(account.iconKey, account.type, size = 44.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(account.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(account.type.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = onEdit) { Text("编辑") }
            }

            Column {
                Text(
                    if (account.type == AccountType.CREDIT_CARD) "当前账面余额（负数为待还）" else "当前账面余额",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                MoneyText(
                    cents = balanceCents,
                    hideAmounts = hideAmounts,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (balanceCents < 0) ExpenseRed else MaterialTheme.colorScheme.onSurface,
                    splitDecimals = true
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onCalibrate, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isWealthAccount) "更新市值/记收益" else "一键余额校准")
                }
                Button(onClick = onTransfer, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (account.type == AccountType.CREDIT_CARD) "还款" else "互转")
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
            Text("近期流水（${recentTransactions.size}）", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (recentTransactions.isEmpty()) {
                Text("该账户暂无流水", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                recentTransactions.take(8).forEach { tx ->
                    val isIncomingTransfer = tx.type == TransactionType.TRANSFER && tx.targetAccountId == account.id
                    val sign = when {
                        isIncomingTransfer || tx.type == TransactionType.INCOME -> "+"
                        tx.type == TransactionType.ADJUSTMENT -> if (tx.amountCents >= 0) "+" else "-"
                        else -> "-"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(tx.merchant, style = MaterialTheme.typography.bodyMedium)
                        MoneyText(
                            cents = tx.amountCents,
                            hideAmounts = hideAmounts,
                            prefixOverride = sign,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = if (sign == "+") IncomeGreen else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountEditDialog(
    initial: Account?,
    onDismiss: () -> Unit,
    onSave: (Account) -> Unit,
    onDelete: (() -> Unit)?
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var type by remember { mutableStateOf(initial?.type ?: AccountType.DEBIT_CARD) }
    var bankName by remember { mutableStateOf(initial?.bankName ?: "") }
    var cardLast4 by remember { mutableStateOf(initial?.cardLast4 ?: "") }
    var initBalance by remember {
        mutableStateOf(if (initial != null && initial.initialBalanceCents != 0L) MoneyFormat.formatPlainDecimal(initial.initialBalanceCents) else "")
    }
    var creditLimit by remember {
        mutableStateOf(if (initial != null && initial.creditLimitCents > 0L) MoneyFormat.formatPlainDecimal(initial.creditLimitCents) else "")
    }
    var repayDay by remember { mutableStateOf(initial?.repaymentDay?.toString() ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "新增账户" else "编辑账户") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("账户名称") },
                    placeholder = { Text("如：招行储蓄卡 / 股票证券") },
                    singleLine = true
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        AccountType.WECHAT, AccountType.ALIPAY, AccountType.INVESTMENT,
                        AccountType.DEBIT_CARD, AccountType.CREDIT_CARD, AccountType.CASH
                    ).forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) })
                    }
                }
                if (type == AccountType.DEBIT_CARD || type == AccountType.CREDIT_CARD) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = bankName,
                            onValueChange = { bankName = it },
                            label = { Text("银行名") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = cardLast4,
                            onValueChange = { cardLast4 = it.filter(Char::isDigit).take(4) },
                            label = { Text("尾号4位") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedTextField(
                    value = initBalance,
                    onValueChange = { initBalance = it },
                    label = { Text("初始余额（元，负债填负数）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                if (type == AccountType.CREDIT_CARD) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = creditLimit,
                            onValueChange = { creditLimit = it },
                            label = { Text("信用额度（元）") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1.2f)
                        )
                        OutlinedTextField(
                            value = repayDay,
                            onValueChange = { repayDay = it.filter(Char::isDigit).take(2) },
                            label = { Text("还款日") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isBlank()) return@Button
                val now = System.currentTimeMillis()
                val icon = when (type) {
                    AccountType.WECHAT -> "wechat"
                    AccountType.ALIPAY -> "alipay"
                    AccountType.INVESTMENT -> "trending_up"
                    AccountType.DEBIT_CARD -> "bank"
                    AccountType.CREDIT_CARD -> "credit_card"
                    AccountType.CASH -> "cash"
                    AccountType.OTHER -> "wallet"
                }
                val acc = (initial ?: Account(
                    id = UuidV7.generate(now),
                    name = name.trim(),
                    type = type,
                    iconKey = icon,
                    updatedAt = now
                )).copy(
                    name = name.trim(),
                    type = type,
                    bankName = bankName.trim().ifBlank { null },
                    cardLast4 = cardLast4.takeIf { it.length == 4 },
                    initialBalanceCents = MoneyFormat.parseToCents(initBalance) ?: 0L,
                    creditLimitCents = MoneyFormat.parseToCents(creditLimit)?.coerceAtLeast(0L) ?: 0L,
                    repaymentDay = repayDay.toIntOrNull()?.coerceIn(1, 31),
                    iconKey = icon,
                    updatedAt = now
                )
                onSave(acc)
            }) { Text("保存") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("删除", color = ExpenseRed) }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DefaultPaymentAccountDialog(
    accounts: List<Account>,
    currentWeChatId: String,
    currentAlipayId: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var wxId by remember { mutableStateOf(currentWeChatId) }
    var aliId by remember { mutableStateOf(currentAlipayId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("微信 / 支付宝默认扣款账户") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "当微信/支付宝小额通知未写明渠道、且银行未发短信时，自动从你选定的默认账户扣款（收到银行短信时仍会自动改扣对应尾号银行卡）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("微信默认扣款账户", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    accounts.forEach { acc ->
                        FilterChip(selected = wxId == acc.id, onClick = { wxId = acc.id }, label = { Text(acc.name) })
                    }
                }
                Text("支付宝默认扣款账户", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    accounts.forEach { acc ->
                        FilterChip(selected = aliId == acc.id, onClick = { aliId = acc.id }, label = { Text(acc.name) })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(wxId, aliId) }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun BalanceCalibrateDialog(
    account: Account,
    currentCents: Long,
    defaultRecordAsProfitLoss: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Long, Boolean) -> Unit
) {
    var actualInput by remember { mutableStateOf(MoneyFormat.formatPlainDecimal(currentCents)) }
    var recordAsPnl by remember { mutableStateOf(defaultRecordAsProfitLoss) }
    val targetCents = MoneyFormat.parseToCents(actualInput)
    val previewDelta = if (targetCents != null) targetCents - currentCents else 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (defaultRecordAsProfitLoss) "更新「${account.name}」当前市值" else "校准「${account.name}」余额") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = actualInput,
                    onValueChange = { actualInput = it },
                    label = { Text("当前实际金额（元）") },
                    prefix = { Text("¥ ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                if (account.type != AccountType.CREDIT_CARD) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("将差额记为理财收益 / 亏损", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            val tip = if (previewDelta != 0L && recordAsPnl) {
                                if (previewDelta > 0L) "将自动记入「理财收益」+${MoneyFormat.formatYuan(previewDelta)}"
                                else "将自动记入「理财亏损」-${MoneyFormat.formatYuan(kotlin.math.abs(previewDelta))}"
                            } else "关闭则仅校准余额，不计入收益统计"
                            Text(tip, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = recordAsPnl, onCheckedChange = { recordAsPnl = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val cents = MoneyFormat.parseToCents(actualInput) ?: return@Button
                onConfirm(cents, recordAsPnl && account.type != AccountType.CREDIT_CARD)
            }) { Text("确认更新") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransferDialog(
    accounts: List<Account>,
    presetToAccountId: String?,
    onDismiss: () -> Unit,
    onConfirm: (String, String, Long, String) -> Unit
) {
    var fromId by remember {
        mutableStateOf(
            accounts.firstOrNull { it.id == "acc-alipay" && it.id != presetToAccountId }?.id
                ?: accounts.firstOrNull { it.id != presetToAccountId }?.id
                ?: ""
        )
    }
    var toId by remember {
        mutableStateOf(
            presetToAccountId
                ?: accounts.firstOrNull { it.id != fromId }?.id
                ?: ""
        )
    }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("账户互转 / 还款") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "例如：支付宝 → 花呗（还款），或支付宝 → 余额宝/基金，双边余额联动且不重复算支出。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("转出账户", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    accounts.forEach { acc ->
                        FilterChip(selected = fromId == acc.id, onClick = { fromId = acc.id }, label = { Text(acc.name) })
                    }
                }
                Text("转入 / 还款目标账户", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    accounts.forEach { acc ->
                        FilterChip(selected = toId == acc.id, onClick = { toId = acc.id }, label = { Text(acc.name) })
                    }
                }
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("金额（元）") },
                    prefix = { Text("¥ ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（可选）") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val cents = MoneyFormat.parseToCents(amount)
                if (cents != null && cents > 0L && fromId.isNotBlank() && toId.isNotBlank() && fromId != toId) {
                    onConfirm(fromId, toId, cents, note.trim())
                }
            }) { Text("确认记录") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddRecurringBillDialog(
    categories: List<Category>,
    accounts: List<Account>,
    onDismiss: () -> Unit,
    onSave: (RecurringBill) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(TransactionType.EXPENSE) }
    var amount by remember { mutableStateOf("") }
    var day by remember { mutableStateOf("1") }
    var selectedCatId by remember { mutableStateOf(categories.firstOrNull { it.type == TransactionType.EXPENSE }?.id) }
    var selectedAccId by remember { mutableStateOf(accounts.firstOrNull()?.id) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新增周期账单 / 订阅") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(TransactionType.EXPENSE, TransactionType.INCOME).forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) })
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名称") },
                    placeholder = { Text("如：手机话费 / 网易云会员 / 生活费") },
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("金额（元）") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1.3f)
                    )
                    OutlinedTextField(
                        value = day,
                        onValueChange = { day = it.filter(Char::isDigit).take(2) },
                        label = { Text("每月几号") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.7f)
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.filter { it.type == type }.take(6).forEach { c ->
                        FilterChip(selected = selectedCatId == c.id, onClick = { selectedCatId = c.id }, label = { Text(c.name) })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val cents = MoneyFormat.parseToCents(amount)
                val d = (day.toIntOrNull() ?: 1).coerceIn(1, 31)
                if (name.isNotBlank() && cents != null && cents > 0L) {
                    onSave(
                        RecurringBill(
                            id = UuidV7.generate(),
                            name = name.trim(),
                            type = type,
                            amountCents = cents,
                            dayOfMonth = d,
                            categoryId = selectedCatId,
                            accountId = selectedAccId
                        )
                    )
                }
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun AddSavingsGoalDialog(
    onDismiss: () -> Unit,
    onSave: (SavingsGoal) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    var current by remember { mutableStateOf("0") }
    var deadline by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建存钱小目标") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("目标名称") },
                    placeholder = { Text("如：换电脑 / 旅游基金 / 备用金") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = target,
                    onValueChange = { target = it },
                    label = { Text("目标金额（元）") },
                    prefix = { Text("¥ ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(
                    value = current,
                    onValueChange = { current = it },
                    label = { Text("已存入（元，可选）") },
                    prefix = { Text("¥ ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(
                    value = deadline,
                    onValueChange = { deadline = it },
                    label = { Text("目标日期（可选，如 2027-07-01）") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val targetCents = MoneyFormat.parseToCents(target)
                val currCents = MoneyFormat.parseToCents(current) ?: 0L
                if (name.isNotBlank() && targetCents != null && targetCents > 0L) {
                    onSave(
                        SavingsGoal(
                            id = UuidV7.generate(),
                            name = name.trim(),
                            targetAmountCents = targetCents,
                            currentAmountCents = currCents.coerceAtLeast(0L),
                            deadlineDate = deadline.trim().ifBlank { null }
                        )
                    )
                }
            }) { Text("创建") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun AdjustSavingsGoalDialog(
    goal: SavingsGoal,
    isDeposit: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    var input by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isDeposit) "往「${goal.name}」存一笔" else "从「${goal.name}」取出一笔") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("金额（元）") },
                prefix = { Text("¥ ") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
        },
        confirmButton = {
            Button(onClick = {
                val cents = MoneyFormat.parseToCents(input)
                if (cents != null && cents > 0L) {
                    onConfirm(if (isDeposit) cents else -cents)
                }
            }) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
