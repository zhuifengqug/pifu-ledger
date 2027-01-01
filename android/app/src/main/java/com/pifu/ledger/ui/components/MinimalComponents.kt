package com.pifu.ledger.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsSubway
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalAtm
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pifu.ledger.domain.model.AccountType
import com.pifu.ledger.domain.model.MoneyFormat
import com.pifu.ledger.ui.UpdateUiState
import com.pifu.ledger.ui.theme.SagePrimary

/**
 * Pure-white minimalist surface card with a single hairline border and zero redundant drop shadow.
 */
@Composable
fun MinimalCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp, start = 2.dp, end = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
    }
}

/**
 * Tabular-numeral money display with optional Yuan / decimal visual hierarchy and privacy masking.
 */
@Composable
fun MoneyText(
    cents: Long,
    hideAmounts: Boolean = false,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
    signed: Boolean = false,
    prefixOverride: String? = null,
    splitDecimals: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (hideAmounts) {
        Text(
            text = "¥ ****",
            style = style.copy(fontFeatureSettings = "tnum"),
            color = color,
            modifier = modifier
        )
        return
    }

    val raw = if (prefixOverride != null) {
        "$prefixOverride${MoneyFormat.formatYuan(kotlin.math.abs(cents))}"
    } else {
        MoneyFormat.formatYuan(cents, signed = signed)
    }

    if (!splitDecimals || !raw.contains('.')) {
        Text(
            text = raw,
            style = style.copy(fontFeatureSettings = "tnum"),
            color = color,
            modifier = modifier
        )
    } else {
        val dot = raw.lastIndexOf('.')
        val major = raw.substring(0, dot)
        val minor = raw.substring(dot)
        val minorSize = (style.fontSize.value * 0.66f).coerceAtLeast(12f).sp
        val annotated = buildAnnotatedString {
            append(major)
            withStyle(SpanStyle(fontSize = minorSize, fontWeight = FontWeight.Medium, color = color.copy(alpha = 0.78f))) {
                append(minor)
            }
        }
        Text(
            text = annotated,
            style = style.copy(fontFeatureSettings = "tnum"),
            color = color,
            modifier = modifier
        )
    }
}

@Composable
fun CategoryIconBadge(
    iconKey: String,
    tintColor: Color,
    size: Dp = 38.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(tintColor.copy(alpha = 0.11f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = categoryVectorFor(iconKey),
            contentDescription = null,
            tint = tintColor,
            modifier = Modifier.size(size * 0.52f)
        )
    }
}

@Composable
fun AccountIconBadge(
    iconKey: String,
    accountType: AccountType,
    size: Dp = 40.dp
) {
    val tint = when (accountType) {
        AccountType.WECHAT -> Color(0xFF258A52)
        AccountType.ALIPAY -> Color(0xFF2563EB)
        AccountType.CREDIT_CARD -> Color(0xFFC97A16)
        AccountType.INVESTMENT -> Color(0xFF0F766E)
        AccountType.DEBIT_CARD -> SagePrimary
        AccountType.CASH -> Color(0xFF475569)
        AccountType.OTHER -> Color(0xFF64748B)
    }
    val vector = when (iconKey) {
        "wechat" -> Icons.Rounded.ChatBubbleOutline
        "alipay" -> Icons.Rounded.AccountBalanceWallet
        "savings" -> Icons.Rounded.Savings
        "credit_card" -> Icons.Rounded.CreditCard
        "bank" -> Icons.Rounded.AccountBalance
        "trending_up" -> Icons.AutoMirrored.Rounded.TrendingUp
        "cash" -> Icons.Rounded.LocalAtm
        else -> when (accountType) {
            AccountType.CREDIT_CARD -> Icons.Rounded.CreditCard
            AccountType.INVESTMENT -> Icons.AutoMirrored.Rounded.TrendingUp
            AccountType.DEBIT_CARD -> Icons.Rounded.AccountBalance
            AccountType.CASH -> Icons.Rounded.LocalAtm
            else -> Icons.Rounded.AccountBalanceWallet
        }
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(tint.copy(alpha = 0.10f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = vector,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size * 0.52f)
        )
    }
}

fun categoryVectorFor(iconKey: String): ImageVector = when (iconKey) {
    "restaurant" -> Icons.Rounded.Restaurant
    "directions_subway" -> Icons.Rounded.DirectionsSubway
    "shopping_bag" -> Icons.Rounded.ShoppingBag
    "home" -> Icons.Rounded.Home
    "apartment" -> Icons.Rounded.Apartment
    "sports_esports" -> Icons.Rounded.SportsEsports
    "medical_services" -> Icons.Rounded.MedicalServices
    "menu_book" -> Icons.AutoMirrored.Rounded.MenuBook
    "card_giftcard" -> Icons.Rounded.CardGiftcard
    "payments" -> Icons.Rounded.Payments
    "emoji_events" -> Icons.Rounded.EmojiEvents
    "replay" -> Icons.Rounded.Replay
    "savings" -> Icons.Rounded.Savings
    "swap_horiz" -> Icons.Rounded.SwapHoriz
    "tune" -> Icons.Rounded.Tune
    "trending_up" -> Icons.AutoMirrored.Rounded.TrendingUp
    "trending_down" -> Icons.AutoMirrored.Rounded.TrendingDown
    else -> Icons.Rounded.Category
}

@Composable
fun UpdateBannerCard(
    state: UpdateUiState,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onDismiss: () -> Unit
) {
    when (state) {
        is UpdateUiState.Available -> {
            MinimalCard(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentPadding = 14.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "发现新版本 v${state.info.versionName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            state.info.releaseNotes.lines().firstOrNull().orEmpty().take(48),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                    TextButton(onClick = onDismiss) { Text("稍后") }
                    Button(onClick = onDownload) { Text("更新") }
                }
            }
        }

        is UpdateUiState.Downloading -> {
            MinimalCard(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentPadding = 14.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "正在下载 v${state.info.versionName}...",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            "${(state.progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    LinearProgressIndicator(
                        progress = { state.progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }
        }

        is UpdateUiState.ReadyToInstall -> {
            MinimalCard(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentPadding = 14.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "v${state.info.versionName} 已下载完成",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            "点击一键覆盖安装，本地账单不会丢失",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                    Button(onClick = onInstall) { Text("立即安装") }
                }
            }
        }

        else -> Unit
    }
}
