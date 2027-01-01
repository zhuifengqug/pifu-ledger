package com.pifu.ledger.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pifu.ledger.domain.model.Account
import com.pifu.ledger.domain.model.Category
import com.pifu.ledger.domain.model.LedgerTransaction
import com.pifu.ledger.domain.model.MoneyFormat
import com.pifu.ledger.domain.model.TransactionType
import com.pifu.ledger.ui.MonthSummaryState
import com.pifu.ledger.ui.UpdateUiState
import com.pifu.ledger.ui.components.CategoryIconBadge
import com.pifu.ledger.ui.components.MinimalCard
import com.pifu.ledger.ui.components.MoneyText
import com.pifu.ledger.ui.components.UpdateBannerCard
import com.pifu.ledger.ui.theme.AmberWarn
import com.pifu.ledger.ui.theme.ExpenseRed
import com.pifu.ledger.ui.theme.IncomeGreen
import com.pifu.ledger.ui.theme.TransferSlate
import com.pifu.ledger.util.CapturePermissionStatus
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun TransactionsScreen(
    selectedMonth: YearMonth,
    summary: MonthSummaryState,
    transactions: List<LedgerTransaction>,
    categories: List<Category>,
    accounts: List<Account>,
    pendingCount: Int,
    hideAmounts: Boolean,
    showSearchBar: Boolean,
    searchQuery: String,
    filterType: TransactionType?,
    filterAccountId: String?,
    permissionStatus: CapturePermissionStatus,
    updateState: UpdateUiState,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onFilterTypeChange: (TransactionType?) -> Unit,
    onFilterAccountChange: (String?) -> Unit,
    onClickTransaction: (LedgerTransaction) -> Unit,
    onOpenReviewQueue: () -> Unit,
    onOpenPermissionsSetup: () -> Unit,
    onSetMonthlyBudget: (Long) -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onDismissUpdate: () -> Unit
) {
    val zone = remember { ZoneId.systemDefault() }
    val catMap = remember(categories) { categories.associateBy { it.id } }
    val accMap = remember(accounts) { accounts.associateBy { it.id } }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val dayFormatter = remember { DateTimeFormatter.ofPattern("MM月dd日 E") }
    var showBudgetDialog by remember { mutableStateOf(false) }

    val groupedByDay = remember(transactions) {
        transactions.groupBy { tx ->
            Instant.ofEpochMilli(tx.occurredAt).atZone(zone).toLocalDate()
        }.entries.sortedByDescending { it.key }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Auto-update banner if a newer GitHub release is available
        if (updateState is UpdateUiState.Available ||
            updateState is UpdateUiState.Downloading ||
            updateState is UpdateUiState.ReadyToInstall
        ) {
            item(key = "update-banner") {
                UpdateBannerCard(
                    state = updateState,
                    onDownload = onDownloadUpdate,
                    onInstall = onInstallUpdate,
                    onDismiss = onDismissUpdate
                )
            }
        }

        // Collapsible Search & Multi-filter bar
        item(key = "search-bar") {
            AnimatedVisibility(visible = showSearchBar || searchQuery.isNotEmpty() || filterType != null || filterAccountId != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("搜索商户或备注") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "清除", modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = filterType == null,
                            onClick = { onFilterTypeChange(null) },
                            label = { Text("全部") }
                        )
                        listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER).forEach { t ->
                            FilterChip(
                                selected = filterType == t,
                                onClick = { onFilterTypeChange(if (filterType == t) null else t) },
                                label = { Text(t.label) }
                            )
                        }
                        accounts.take(6).forEach { acc ->
                            FilterChip(
                                selected = filterAccountId == acc.id,
                                onClick = { onFilterAccountChange(if (filterAccountId == acc.id) null else acc.id) },
                                label = { Text(acc.name) }
                            )
                        }
                    }
                }
            }
        }

        // Minimalist Pure-White Monthly Overview + Budget Card
        item(key = "month-card") {
            MinimalMonthOverviewCard(
                yearMonth = selectedMonth,
                summary = summary,
                hideAmounts = hideAmounts,
                onPrevMonth = onPrevMonth,
                onNextMonth = onNextMonth,
                onClickBudget = { showBudgetDialog = true }
            )
        }

        // Smart Pending Review Banner (only visible when pending items exist)
        if (pendingCount > 0) {
            item(key = "pending-banner") {
                MinimalCard(
                    onClick = onOpenReviewQueue,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentPadding = 14.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Inbox,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "有 $pendingCount 笔自动捕获账单待确认",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                "点此核对分类并一键记住规则",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        // Subtle Permission Prompt (only when not yet granted)
        if (!permissionStatus.allCoreGranted) {
            item(key = "perm-banner") {
                MinimalCard(
                    onClick = onOpenPermissionsSetup,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentPadding = 12.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.NotificationsNone,
                            contentDescription = null,
                            tint = AmberWarn,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "开启通知与短信权限，微信/支付宝/银行卡支付即自动记账",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "去设置",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = AmberWarn
                        )
                    }
                }
            }
        }

        if (groupedByDay.isEmpty()) {
            item(key = "empty") {
                MinimalCard(contentPadding = 28.dp) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (searchQuery.isNotBlank() || filterType != null || filterAccountId != null) {
                                "没有符合筛选条件的账单"
                            } else {
                                "${selectedMonth.monthValue}月暂无账单"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "点右下角 + 快速记一笔，或开启自动记账后支付自动入账",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            groupedByDay.forEach { (date: LocalDate, dayList) ->
                val dayExpense = dayList
                    .filter { it.type == TransactionType.EXPENSE && !it.excludeFromStats }
                    .sumOf { it.amountCents }
                val dayIncome = dayList
                    .filter { it.type == TransactionType.INCOME && !it.isRefund && !it.excludeFromStats }
                    .sumOf { it.amountCents }

                item(key = "day-$date") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = date.format(dayFormatter),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (hideAmounts) "****" else buildString {
                                    if (dayExpense > 0) append("支 ${MoneyFormat.formatYuan(dayExpense)}  ")
                                    if (dayIncome > 0) append("收 ${MoneyFormat.formatYuan(dayIncome)}")
                                }.trim(),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Single crisp card per day with internal hairline dividers (no nested cards!)
                        MinimalCard(contentPadding = 0.dp) {
                            dayList.forEachIndexed { idx, tx ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 64.dp, end = 14.dp),
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                }
                                val cat = catMap[tx.categoryId]
                                val accName = accMap[tx.accountId]?.name ?: "默认账户"
                                val targetAccName = tx.targetAccountId?.let { accMap[it]?.name }
                                val accountLabel = if (tx.type == TransactionType.TRANSFER && targetAccName != null) {
                                    "$accName → $targetAccName"
                                } else accName
                                val timeText = Instant.ofEpochMilli(tx.occurredAt).atZone(zone).format(timeFormatter)

                                TransactionMinimalRow(
                                    tx = tx,
                                    categoryName = cat?.name ?: tx.type.label,
                                    iconKey = cat?.iconKey ?: "category",
                                    categoryColor = Color(cat?.colorHex ?: 0xFF64748B),
                                    accountLabel = accountLabel,
                                    timeText = timeText,
                                    hideAmounts = hideAmounts,
                                    onClick = { onClickTransaction(tx) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBudgetDialog) {
        BudgetEditDialog(
            currentBudgetCents = summary.monthlyBudgetCents,
            onDismiss = { showBudgetDialog = false },
            onConfirm = { cents ->
                onSetMonthlyBudget(cents)
                showBudgetDialog = false
            }
        )
    }
}

@Composable
fun MinimalMonthOverviewCard(
    yearMonth: YearMonth,
    summary: MonthSummaryState,
    hideAmounts: Boolean,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onClickBudget: () -> Unit
) {
    MinimalCard(contentPadding = 18.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrevMonth, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "上月", modifier = Modifier.size(20.dp))
                }
                Text(
                    text = "${yearMonth.year}年${yearMonth.monthValue}月",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                IconButton(onClick = onNextMonth, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "下月", modifier = Modifier.size(20.dp))
                }
            }
            Text(
                text = if (summary.monthlyBudgetCents > 0L) "调整预算" else "设月预算",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onClickBudget)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        Spacer(Modifier.height(10.dp))

        Text(
            text = "本月净支出",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        MoneyText(
            cents = summary.netExpenseCents,
            hideAmounts = hideAmounts,
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            splitDecimals = true
        )
        if ((summary.refundedCents > 0L || summary.investNetProfitCents != 0L) && !hideAmounts) {
            Text(
                text = buildString {
                    if (summary.refundedCents > 0L) append("已抵扣退款 ${MoneyFormat.formatYuan(summary.refundedCents)}  ")
                    if (summary.investNetProfitCents != 0L) {
                        append("本月理财盈亏 ${MoneyFormat.formatYuan(summary.investNetProfitCents, signed = true)}")
                    }
                }.trim(),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Column {
                Text("本月收入", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MoneyText(
                    cents = summary.incomeCents,
                    hideAmounts = hideAmounts,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Column {
                Text("本月结余", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MoneyText(
                    cents = summary.netBalanceCents,
                    hideAmounts = hideAmounts,
                    signed = true,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (summary.netBalanceCents >= 0L) IncomeGreen else ExpenseRed
                )
            }
        }

        // Budget progress & daily remaining allowance
        if (summary.monthlyBudgetCents > 0L) {
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(12.dp))
            val ratio = (summary.netExpenseCents.toFloat() / summary.monthlyBudgetCents.toFloat()).coerceIn(0f, 1f)
            val barColor = when {
                summary.remainingBudgetCents < 0L -> ExpenseRed
                ratio >= 0.8f -> AmberWarn
                else -> MaterialTheme.colorScheme.primary
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (hideAmounts) {
                        "月预算已用 ${(ratio * 100).toInt()}%"
                    } else if (summary.remainingBudgetCents >= 0L) {
                        "预算剩余 ${MoneyFormat.formatYuan(summary.remainingBudgetCents)}"
                    } else {
                        "已超支 ${MoneyFormat.formatYuan(kotlin.math.abs(summary.remainingBudgetCents))}"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Medium,
                    color = barColor
                )
                if (!hideAmounts && summary.remainingBudgetCents > 0L) {
                    Text(
                        text = "日均可花 ${MoneyFormat.formatYuan(summary.dailyAllowanceCents)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { ratio },
                color = barColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
        }
    }
}

@Composable
private fun TransactionMinimalRow(
    tx: LedgerTransaction,
    categoryName: String,
    iconKey: String,
    categoryColor: Color,
    accountLabel: String,
    timeText: String,
    hideAmounts: Boolean,
    onClick: () -> Unit
) {
    val amountColor = when {
        tx.type == TransactionType.TRANSFER || tx.type == TransactionType.ADJUSTMENT -> TransferSlate
        tx.type == TransactionType.INCOME -> IncomeGreen
        else -> MaterialTheme.colorScheme.onSurface
    }
    val prefix = when (tx.type) {
        TransactionType.EXPENSE -> "-"
        TransactionType.INCOME -> "+"
        TransactionType.ADJUSTMENT -> if (tx.amountCents >= 0) "+" else "-"
        TransactionType.TRANSFER -> ""
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CategoryIconBadge(iconKey = iconKey, tintColor = categoryColor, size = 38.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = tx.merchant,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (tx.isRefund) {
                    SubtleTag("退款", Color(0xFF0891B2))
                } else if (tx.type == TransactionType.TRANSFER) {
                    SubtleTag("互转", TransferSlate)
                } else if (tx.type == TransactionType.ADJUSTMENT) {
                    SubtleTag("校准", TransferSlate)
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = "$categoryName · $accountLabel · $timeText",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        MoneyText(
            cents = tx.amountCents,
            hideAmounts = hideAmounts,
            prefixOverride = prefix,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = amountColor
        )
    }
}

@Composable
private fun SubtleTag(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.10f),
        border = BorderStroke(0.5.dp, color.copy(alpha = 0.22f))
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}

@Composable
private fun BudgetEditDialog(
    currentBudgetCents: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    var input by remember {
        mutableStateOf(if (currentBudgetCents > 0L) MoneyFormat.formatPlainDecimal(currentBudgetCents) else "")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("设置月度预算") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "设置后首页会自动计算本月剩余预算与每日可花额度（留空或填 0 可关闭预算）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("每月预算（元）") },
                    prefix = { Text("¥ ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val cents = if (input.isBlank()) 0L else (MoneyFormat.parseToCents(input) ?: 0L)
                onConfirm(cents.coerceAtLeast(0L))
            }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
