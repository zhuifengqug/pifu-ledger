package com.pifu.ledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.pifu.ledger.domain.model.Account
import com.pifu.ledger.domain.model.CaptureSource
import com.pifu.ledger.domain.model.Category
import com.pifu.ledger.domain.model.LedgerTransaction
import com.pifu.ledger.domain.model.MoneyFormat
import com.pifu.ledger.domain.model.ReviewStatus
import com.pifu.ledger.domain.model.TransactionType
import com.pifu.ledger.ui.components.CategoryIconBadge
import com.pifu.ledger.ui.theme.ExpenseRed
import com.pifu.ledger.ui.theme.IncomeGreen
import com.pifu.ledger.util.UuidV7
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Clean minimalist transaction sheet with built-in calculator keypad (supports 28.5+12 evaluation)
 * and native bi-directional Transfer support (e.g. Alipay -> Huabei repayment).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditTransactionSheet(
    initial: LedgerTransaction?,
    categories: List<Category>,
    accounts: List<Account>,
    onDismiss: () -> Unit,
    onSave: (LedgerTransaction, Boolean) -> Unit,
    onDelete: ((String) -> Unit)? = null
) {
    val isEdit = initial != null
    var txType by remember { mutableStateOf(initial?.type?.takeIf { it != TransactionType.ADJUSTMENT } ?: TransactionType.EXPENSE) }
    var expr by remember {
        mutableStateOf(if (initial != null) MoneyFormat.formatPlainDecimal(kotlin.math.abs(initial.amountCents)) else "")
    }
    var merchant by remember { mutableStateOf(initial?.merchant ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var selectedCategoryId by remember { mutableStateOf(initial?.categoryId) }
    var selectedAccountId by remember { mutableStateOf(initial?.accountId ?: accounts.firstOrNull()?.id) }
    var targetAccountId by remember {
        mutableStateOf(
            initial?.targetAccountId
                ?: accounts.firstOrNull { it.id != selectedAccountId && it.name.contains("花呗") }?.id
                ?: accounts.firstOrNull { it.id != selectedAccountId }?.id
        )
    }
    var isRefund by remember { mutableStateOf(initial?.isRefund ?: false) }
    var learnRule by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val filteredCategories = remember(categories, txType) {
        categories.filter { it.type == txType }
    }
    if (selectedCategoryId == null || filteredCategories.none { it.id == selectedCategoryId }) {
        selectedCategoryId = filteredCategories.firstOrNull()?.id
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top segmented type bar + delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER).forEach { t ->
                        val active = txType == t
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clickable {
                                txType = t
                                errorMsg = null
                            }
                        ) {
                            Text(
                                text = t.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
                if (isEdit && onDelete != null) {
                    TextButton(onClick = { onDelete(initial!!.id) }) {
                        Text("删除", color = ExpenseRed)
                    }
                }
            }

            // Crisp Amount Display
            val amountColor = when (txType) {
                TransactionType.EXPENSE -> ExpenseRed
                TransactionType.INCOME -> IncomeGreen
                else -> MaterialTheme.colorScheme.onSurface
            }
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (expr.isBlank()) "¥ 0.00" else "¥ $expr",
                        style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = amountColor
                    )
                    val evalPreview = if (expr.contains('+') || expr.contains('-')) evaluateExpressionToCents(expr) else null
                    if (evalPreview != null && evalPreview > 0L) {
                        Text(
                            text = "= ${MoneyFormat.formatYuan(evalPreview)}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (errorMsg != null) {
                    Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = ExpenseRed)
                }
            }

            // Category picker (for Expense / Income) OR Transfer From -> To picker
            if (txType == TransactionType.TRANSFER) {
                Text("转出账户 → 转入账户（如：支付宝 → 花呗）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("从哪里转出", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            accounts.forEach { acc ->
                                FilterChip(
                                    selected = selectedAccountId == acc.id,
                                    onClick = { selectedAccountId = acc.id },
                                    label = { Text(acc.name, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("转入/还到哪", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            accounts.forEach { acc ->
                                FilterChip(
                                    selected = targetAccountId == acc.id,
                                    onClick = { targetAccountId = acc.id },
                                    label = { Text(acc.name, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filteredCategories.forEach { cat ->
                        val selected = selectedCategoryId == cat.id
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier.clickable { selectedCategoryId = cat.id }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CategoryIconBadge(cat.iconKey, Color(cat.colorHex), size = 24.dp)
                                Text(
                                    cat.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }

                // Account chips
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    accounts.forEach { acc ->
                        FilterChip(
                            selected = selectedAccountId == acc.id,
                            onClick = { selectedAccountId = acc.id },
                            label = { Text(acc.name) }
                        )
                    }
                }
            }

            // Merchant & Note compact inputs
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it },
                    placeholder = { Text(if (txType == TransactionType.TRANSFER) "说明（如：还花呗）" else "商户/说明") },
                    singleLine = true,
                    modifier = Modifier.weight(1.2f)
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = { Text("备注") },
                    singleLine = true,
                    modifier = Modifier.weight(0.8f)
                )
            }

            if (txType == TransactionType.INCOME) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("标记为退款（抵扣净支出，不虚增收入）", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = isRefund, onCheckedChange = { isRefund = it })
                }
            }

            if (txType != TransactionType.TRANSFER && merchant.trim().length >= 2) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("记住「${merchant.trim()}」自动归入此分类", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = learnRule, onCheckedChange = { learnRule = it })
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            // Built-in minimalist calculator keypad
            CalculatorKeypad(
                hasOperator = expr.contains('+') || expr.drop(1).contains('-'),
                onKey = { key ->
                    errorMsg = null
                    when (key) {
                        "BACK" -> if (expr.isNotEmpty()) expr = expr.dropLast(1)
                        "=" -> {
                            val cents = evaluateExpressionToCents(expr)
                            if (cents != null && cents > 0L) expr = MoneyFormat.formatPlainDecimal(cents)
                        }
                        "+", "-" -> {
                            if (expr.isNotEmpty() && expr.last() != '+' && expr.last() != '-') {
                                expr += key
                            }
                        }
                        "." -> {
                            val lastSegment = expr.split('+', '-').lastOrNull().orEmpty()
                            if (!lastSegment.contains('.')) {
                                expr += if (lastSegment.isEmpty()) "0." else "."
                            }
                        }
                        else -> {
                            val lastSegment = expr.split('+', '-').lastOrNull().orEmpty()
                            val decIdx = lastSegment.indexOf('.')
                            if (decIdx < 0 || lastSegment.length - decIdx <= 2) {
                                expr += key
                            }
                        }
                    }
                },
                onSubmit = {
                    val cents = evaluateExpressionToCents(expr)
                    if (cents == null || cents <= 0L) {
                        errorMsg = "请输入大于 0 的有效金额"
                        return@CalculatorKeypad
                    }
                    if (txType == TransactionType.TRANSFER && selectedAccountId == targetAccountId) {
                        errorMsg = "转出与转入账户不能相同"
                        return@CalculatorKeypad
                    }
                    val now = System.currentTimeMillis()
                    val fromName = accounts.firstOrNull { it.id == selectedAccountId }?.name.orEmpty()
                    val toName = accounts.firstOrNull { it.id == targetAccountId }?.name.orEmpty()
                    val defaultTitle = if (txType == TransactionType.TRANSFER && fromName.isNotBlank() && toName.isNotBlank()) {
                        "$fromName → $toName"
                    } else txType.label
                    val tx = (initial ?: LedgerTransaction(
                        id = UuidV7.generate(now),
                        type = txType,
                        amountCents = cents,
                        occurredAt = now,
                        merchant = merchant.trim().ifBlank { defaultTitle },
                        categoryId = selectedCategoryId,
                        accountId = selectedAccountId,
                        targetAccountId = if (txType == TransactionType.TRANSFER) targetAccountId else null,
                        source = CaptureSource.MANUAL,
                        reviewStatus = ReviewStatus.CONFIRMED,
                        updatedAt = now
                    )).copy(
                        type = txType,
                        amountCents = cents,
                        merchant = merchant.trim().ifBlank { defaultTitle },
                        note = note.trim(),
                        categoryId = if (txType == TransactionType.TRANSFER) "cat-transfer" else selectedCategoryId,
                        accountId = selectedAccountId,
                        targetAccountId = if (txType == TransactionType.TRANSFER) targetAccountId else null,
                        reviewStatus = ReviewStatus.CONFIRMED,
                        isRefund = isRefund && txType == TransactionType.INCOME,
                        excludeFromStats = txType == TransactionType.TRANSFER,
                        updatedAt = now
                    )
                    onSave(tx, learnRule)
                }
            )

            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun CalculatorKeypad(
    hasOperator: Boolean,
    onKey: (String) -> Unit,
    onSubmit: () -> Unit
) {
    val rows = listOf(
        listOf("7", "8", "9", "BACK"),
        listOf("4", "5", "6", "+"),
        listOf("1", "2", "3", "-"),
        listOf(".", "0", if (hasOperator) "=" else "SAVE", "SAVE")
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEachIndexed { rowIdx, row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (rowIdx == 3 && !hasOperator) {
                    KeypadButton(".", Modifier.weight(1f)) { onKey(".") }
                    KeypadButton("0", Modifier.weight(1f)) { onKey("0") }
                    KeypadButton("保存", Modifier.weight(2f), primary = true) { onSubmit() }
                } else {
                    row.forEach { key ->
                        when (key) {
                            "BACK" -> Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onKey("BACK") }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "退格", modifier = Modifier.size(20.dp))
                                }
                            }
                            "SAVE" -> KeypadButton("保存", Modifier.weight(1f), primary = true) { onSubmit() }
                            else -> KeypadButton(key, Modifier.weight(1f)) { onKey(key) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeypadButton(
    label: String,
    modifier: Modifier,
    primary: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
                color = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

internal fun evaluateExpressionToCents(expression: String): Long? {
    val clean = expression.trim()
    if (clean.isEmpty()) return null
    val tokens = Regex("[+-]?\\d+(?:\\.\\d{1,2})?").findAll(clean).map { it.value }.toList()
    if (tokens.isEmpty() || tokens.joinToString("") != clean) return null
    return try {
        var total = BigDecimal.ZERO
        for (t in tokens) {
            total = total.add(BigDecimal(t))
        }
        total.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact()
    } catch (_: Exception) {
        null
    }
}
