package com.pifu.ledger.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pifu.ledger.domain.model.Category
import com.pifu.ledger.domain.model.LedgerTransaction
import com.pifu.ledger.domain.model.TransactionType
import com.pifu.ledger.ui.components.MinimalCard
import com.pifu.ledger.ui.components.MoneyText
import com.pifu.ledger.ui.theme.ExpenseRed
import com.pifu.ledger.ui.theme.IncomeGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewQueueSheet(
    pendingList: List<LedgerTransaction>,
    categories: List<Category>,
    aiConfigured: Boolean,
    onConfirm: (txId: String, categoryId: String?, learnRule: Boolean) -> Unit,
    onIgnore: (txId: String) -> Unit,
    onEdit: (LedgerTransaction) -> Unit,
    onAiClassify: (txId: String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "待确认账单（${pendingList.size}）",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            if (pendingList.isEmpty()) {
                Text(
                    "已全部处理完毕",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(pendingList, key = { it.id }) { tx ->
                        ReviewItemCard(
                            tx = tx,
                            categories = categories.filter { it.type == tx.type },
                            aiConfigured = aiConfigured,
                            onConfirm = { catId, learn -> onConfirm(tx.id, catId, learn) },
                            onIgnore = { onIgnore(tx.id) },
                            onEdit = { onEdit(tx) },
                            onAiClassify = { onAiClassify(tx.id) }
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewItemCard(
    tx: LedgerTransaction,
    categories: List<Category>,
    aiConfigured: Boolean,
    onConfirm: (String?, Boolean) -> Unit,
    onIgnore: () -> Unit,
    onEdit: () -> Unit,
    onAiClassify: () -> Unit
) {
    var selectedCatId by remember(tx.id, tx.categoryId) { mutableStateOf(tx.categoryId ?: categories.firstOrNull()?.id) }

    MinimalCard(contentPadding = 14.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(tx.merchant, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${tx.source.label}${tx.cardLast4?.let { " · 尾号$it" } ?: ""}${if (tx.isRefund) " · 疑似退款" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                MoneyText(
                    cents = tx.amountCents,
                    prefixOverride = if (tx.type == TransactionType.EXPENSE) "-" else "+",
                    style = MaterialTheme.typography.titleLarge,
                    color = if (tx.type == TransactionType.EXPENSE) ExpenseRed else IncomeGreen
                )
            }

            if (tx.note.contains("AI建议")) {
                Text(
                    text = tx.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }

            if (tx.rawSnippet.isNotBlank()) {
                Text(
                    text = tx.rawSnippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                categories.take(8).forEach { cat ->
                    FilterChip(
                        selected = selectedCatId == cat.id,
                        onClick = { selectedCatId = cat.id },
                        label = { Text(cat.name) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onIgnore) { Text("忽略", color = ExpenseRed) }
                if (aiConfigured) {
                    TextButton(onClick = onAiClassify) { Text("AI分类") }
                }
                OutlinedButton(onClick = onEdit) { Text("编辑") }
                Spacer(Modifier.weight(1f))
                Button(onClick = { onConfirm(selectedCatId, true) }) {
                    Text("确认并记住")
                }
            }
        }
    }
}
