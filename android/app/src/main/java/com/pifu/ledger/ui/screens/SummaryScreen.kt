package com.pifu.ledger.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pifu.ledger.domain.model.MoneyFormat
import com.pifu.ledger.ui.CategoryBreakdownItem
import com.pifu.ledger.ui.MonthSummaryState
import com.pifu.ledger.ui.components.CategoryIconBadge
import com.pifu.ledger.ui.components.MinimalCard
import com.pifu.ledger.ui.components.MoneyText
import com.pifu.ledger.ui.theme.IncomeGreen
import java.time.YearMonth

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SummaryScreen(
    selectedMonth: YearMonth,
    summary: MonthSummaryState,
    hideAmounts: Boolean,
    aiQaLoading: Boolean,
    aiQaAnswer: String?,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSetMonthlyBudget: (Long) -> Unit,
    onAskAi: (String) -> Unit
) {
    var questionInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "summary-hero") {
            MinimalMonthOverviewCard(
                yearMonth = selectedMonth,
                summary = summary,
                hideAmounts = hideAmounts,
                onPrevMonth = onPrevMonth,
                onNextMonth = onNextMonth,
                onClickBudget = {
                    if (summary.monthlyBudgetCents == 0L) onSetMonthlyBudget(250000L)
                }
            )
        }

        // Feature ④: AI Natural-Language Q&A & Monthly Checkup
        item(key = "ai-qa") {
            MinimalCard(contentPadding = 16.dp) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("AI 问账与月度复盘", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        "给我做一份本月花钱体检和省钱建议",
                        "本月喝咖啡奶茶外卖一共花了多少？",
                        "这个月比上个月多花在哪了？"
                    ).forEach { q ->
                        AssistChip(
                            onClick = {
                                questionInput = q
                                onAskAi(q)
                            },
                            label = { Text(q.take(12) + if (q.length > 12) "…" else "", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = questionInput,
                        onValueChange = { questionInput = it },
                        placeholder = { Text("随便问账单，如：本月饮食占比高吗") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (questionInput.isNotBlank()) onAskAi(questionInput)
                        },
                        enabled = !aiQaLoading && questionInput.isNotBlank()
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "提问",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (aiQaLoading) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                } else if (!aiQaAnswer.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = aiQaAnswer,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        // Category breakdown with minimalist thin-stroke donut
        item(key = "cat-breakdown") {
            MinimalCard(contentPadding = 18.dp) {
                Text("支出结构", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(14.dp))
                if (summary.expenseBreakdown.isEmpty()) {
                    Text(
                        "本月暂无支出统计数据",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        MinimalDonutChart(
                            items = summary.expenseBreakdown,
                            modifier = Modifier.size(116.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            summary.expenseBreakdown.take(4).forEach { item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(item.colorHex))
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        item.categoryName,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        "${(item.ratio * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(18.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        summary.expenseBreakdown.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CategoryIconBadge(item.iconKey, Color(item.colorHex), size = 34.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(item.categoryName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            MoneyText(
                                                cents = item.totalCents,
                                                hideAmounts = hideAmounts,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                            )
                                            Text(
                                                "${String.format("%.0f", item.ratio * 100)}%",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    LinearProgressIndicator(
                                        progress = { item.ratio.coerceIn(0f, 1f) },
                                        color = Color(item.colorHex),
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Daily Spending Bars with average line
        item(key = "daily-trend") {
            MinimalCard(contentPadding = 18.dp) {
                Text("每日支出节奏", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                val maxDay = summary.dailyExpenses.maxOfOrNull { it.second } ?: 0L
                val activeDays = summary.dailyExpenses.count { it.second > 0L }.coerceAtLeast(1)
                val avgCents = summary.grossExpenseCents / activeDays
                if (maxDay <= 0L) {
                    Text(
                        "暂无每日趋势数据",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val barColor = MaterialTheme.colorScheme.primary
                    val guideColor = MaterialTheme.colorScheme.outline
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(112.dp)
                    ) {
                        val count = summary.dailyExpenses.size.coerceAtLeast(1)
                        val slot = size.width / count
                        val barW = (slot * 0.58f).coerceAtLeast(2.5f)
                        val avgRatio = (avgCents.toFloat() / maxDay.toFloat()).coerceIn(0f, 1f)
                        val avgY = size.height * (1f - avgRatio)
                        drawLine(
                            color = guideColor,
                            start = Offset(0f, avgY),
                            end = Offset(size.width, avgY),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                        )
                        summary.dailyExpenses.forEachIndexed { idx, (_, cents) ->
                            if (cents > 0L) {
                                val x = idx * slot + (slot - barW) / 2f
                                val h = (size.height * (cents.toFloat() / maxDay.toFloat())).coerceAtLeast(4f)
                                drawRoundRect(
                                    color = barColor,
                                    topLeft = Offset(x, size.height - h),
                                    size = Size(barW, h),
                                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("1日", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("15日", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${summary.dailyExpenses.size}日", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "消费日均 ${if (hideAmounts) "****" else MoneyFormat.formatYuan(avgCents)}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "单日峰值 ${if (hideAmounts) "****" else MoneyFormat.formatYuan(maxDay)}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 6-Month Comparison
        item(key = "six-month") {
            MinimalCard(contentPadding = 18.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("近 6 个月收支对比", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LegendDot("支出", MaterialTheme.colorScheme.primary)
                        LegendDot("收入", IncomeGreen.copy(alpha = 0.45f))
                    }
                }
                Spacer(Modifier.height(14.dp))
                val maxVal = summary.sixMonthTrend.maxOfOrNull { maxOf(it.expenseCents, it.incomeCents) } ?: 0L
                if (maxVal <= 0L) {
                    Text("记账满 2 个月后即可清晰对比收支变化", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    val expColor = MaterialTheme.colorScheme.primary
                    val incColor = IncomeGreen.copy(alpha = 0.45f)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                    ) {
                        val slot = size.width / summary.sixMonthTrend.size
                        val pairW = slot * 0.56f
                        val barW = pairW * 0.44f
                        summary.sixMonthTrend.forEachIndexed { idx, pt ->
                            val startX = idx * slot + (slot - pairW) / 2f
                            if (pt.expenseCents > 0L) {
                                val h = (size.height * (pt.expenseCents.toFloat() / maxVal.toFloat())).coerceAtLeast(4f)
                                drawRoundRect(
                                    color = expColor,
                                    topLeft = Offset(startX, size.height - h),
                                    size = Size(barW, h),
                                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                                )
                            }
                            if (pt.incomeCents > 0L) {
                                val h = (size.height * (pt.incomeCents.toFloat() / maxVal.toFloat())).coerceAtLeast(4f)
                                drawRoundRect(
                                    color = incColor,
                                    topLeft = Offset(startX + barW + 4.dp.toPx(), size.height - h),
                                    size = Size(barW, h),
                                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        summary.sixMonthTrend.forEach { pt ->
                            Text(pt.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MinimalDonutChart(
    items: List<CategoryBreakdownItem>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = 14.dp.toPx()
        val diameter = size.minDimension - strokeWidth
        val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
        val arcSize = Size(diameter, diameter)
        var startAngle = -90f
        items.forEach { item ->
            val sweep = (item.ratio * 360f).coerceAtLeast(2f)
            drawArc(
                color = Color(item.colorHex),
                startAngle = startAngle,
                sweepAngle = (sweep - 2.5f).coerceAtLeast(0.8f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            startAngle += sweep
        }
    }
}
