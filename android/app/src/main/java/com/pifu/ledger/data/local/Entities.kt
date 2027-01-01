package com.pifu.ledger.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.pifu.ledger.domain.model.Account
import com.pifu.ledger.domain.model.AccountType
import com.pifu.ledger.domain.model.CaptureSource
import com.pifu.ledger.domain.model.Category
import com.pifu.ledger.domain.model.CategoryRule
import com.pifu.ledger.domain.model.FundHolding
import com.pifu.ledger.domain.model.LedgerTransaction
import com.pifu.ledger.domain.model.RecurringBill
import com.pifu.ledger.domain.model.ReviewStatus
import com.pifu.ledger.domain.model.SavingsGoal
import com.pifu.ledger.domain.model.TransactionType

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,
    val cardLast4: String? = null,
    val bankName: String? = null,
    val initialBalanceCents: Long = 0L,
    val creditLimitCents: Long = 0L,
    val billingDay: Int? = null,
    val repaymentDay: Int? = null,
    val includeInNetWorth: Boolean = true,
    val iconKey: String = "wallet",
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val dirty: Boolean = true
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,
    val iconKey: String,
    val colorHex: Long,
    val sortOrder: Int = 0,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val dirty: Boolean = true
)

@Entity(tableName = "rules")
data class RuleEntity(
    @PrimaryKey val id: String,
    val name: String,
    val matchPattern: String,
    val isRegex: Boolean = false,
    val sourceFilter: String? = null,
    val typeFilter: String? = null,
    val minAmountCents: Long? = null,
    val maxAmountCents: Long? = null,
    val targetCategoryId: String,
    val targetAccountId: String? = null,
    val markReimbursable: Boolean = false,
    val priority: Int = 10,
    val enabled: Boolean = true,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val dirty: Boolean = true
)

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["occurredAt"]),
        Index(value = ["reviewStatus"]),
        Index(value = ["source", "externalTxId"]),
        Index(value = ["dirty"])
    ]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val type: String,
    val amountCents: Long,
    val occurredAt: Long,
    val merchant: String,
    val note: String = "",
    val categoryId: String? = null,
    val accountId: String? = null,
    val targetAccountId: String? = null,
    val source: String,
    val externalTxId: String? = null,
    val cardLast4: String? = null,
    val bankName: String? = null,
    val reviewStatus: String,
    val excludeFromStats: Boolean = false,
    val reimbursable: Boolean = false,
    val isRefund: Boolean = false,
    val refundOfTransactionId: String? = null,
    val confidence: Float = 1.0f,
    val rawEventId: String? = null,
    val rawSnippet: String = "",
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val dirty: Boolean = true
)

@Entity(tableName = "recurring_bills")
data class RecurringBillEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,
    val amountCents: Long,
    val dayOfMonth: Int,
    val categoryId: String? = null,
    val accountId: String? = null,
    val note: String = "",
    val lastRecordedMonth: String? = null,
    val enabled: Boolean = true,
    val updatedAt: Long,
    val deletedAt: Long? = null
)

@Entity(tableName = "savings_goals")
data class SavingsGoalEntity(
    @PrimaryKey val id: String,
    val name: String,
    val targetAmountCents: Long,
    val currentAmountCents: Long = 0L,
    val deadlineDate: String? = null,
    val iconKey: String = "savings",
    val note: String = "",
    val updatedAt: Long,
    val deletedAt: Long? = null
)

@Entity(
    tableName = "fund_holdings",
    indices = [Index(value = ["code"])]
)
data class FundHoldingEntity(
    @PrimaryKey val id: String,
    val code: String,
    val name: String,
    val isMoneyFund: Boolean = false,
    val sharesScaled: Long,
    val costCents: Long,
    val latestNavScaled: Long,
    val latestNavDate: String = "",
    val dailyChangePct: Double = 0.0,
    val tenThousandProfitYuan: Double = 0.0,
    val note: String = "",
    val updatedAt: Long,
    val deletedAt: Long? = null
)

@Entity(
    tableName = "raw_events",
    indices = [Index(value = ["rawHash", "receivedAt"])]
)
data class RawEventEntity(
    @PrimaryKey val id: String,
    val source: String,
    val packageName: String,
    val sender: String,
    val title: String,
    val content: String,
    val rawHash: String,
    val receivedAt: Long,
    val parseOutcome: String,
    val linkedTransactionId: String? = null
)

fun AccountEntity.toDomain() = Account(
    id = id,
    name = name,
    type = runCatching { AccountType.valueOf(type) }.getOrDefault(AccountType.OTHER),
    cardLast4 = cardLast4,
    bankName = bankName,
    initialBalanceCents = initialBalanceCents,
    creditLimitCents = creditLimitCents,
    billingDay = billingDay,
    repaymentDay = repaymentDay,
    includeInNetWorth = includeInNetWorth,
    iconKey = iconKey,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)

fun Account.toEntity(dirty: Boolean = true) = AccountEntity(
    id = id,
    name = name,
    type = type.name,
    cardLast4 = cardLast4,
    bankName = bankName,
    initialBalanceCents = initialBalanceCents,
    creditLimitCents = creditLimitCents,
    billingDay = billingDay,
    repaymentDay = repaymentDay,
    includeInNetWorth = includeInNetWorth,
    iconKey = iconKey,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    dirty = dirty
)

fun CategoryEntity.toDomain() = Category(
    id = id,
    name = name,
    type = runCatching { TransactionType.valueOf(type) }.getOrDefault(TransactionType.EXPENSE),
    iconKey = iconKey,
    colorHex = colorHex,
    sortOrder = sortOrder,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)

fun Category.toEntity(dirty: Boolean = true) = CategoryEntity(
    id = id,
    name = name,
    type = type.name,
    iconKey = iconKey,
    colorHex = colorHex,
    sortOrder = sortOrder,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    dirty = dirty
)

fun RuleEntity.toDomain() = CategoryRule(
    id = id,
    name = name,
    matchPattern = matchPattern,
    isRegex = isRegex,
    sourceFilter = sourceFilter?.let { runCatching { CaptureSource.valueOf(it) }.getOrNull() },
    typeFilter = typeFilter?.let { runCatching { TransactionType.valueOf(it) }.getOrNull() },
    minAmountCents = minAmountCents,
    maxAmountCents = maxAmountCents,
    targetCategoryId = targetCategoryId,
    targetAccountId = targetAccountId,
    priority = priority,
    enabled = enabled,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)

fun CategoryRule.toEntity(dirty: Boolean = true) = RuleEntity(
    id = id,
    name = name,
    matchPattern = matchPattern,
    isRegex = isRegex,
    sourceFilter = sourceFilter?.name,
    typeFilter = typeFilter?.name,
    minAmountCents = minAmountCents,
    maxAmountCents = maxAmountCents,
    targetCategoryId = targetCategoryId,
    targetAccountId = targetAccountId,
    markReimbursable = false,
    priority = priority,
    enabled = enabled,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    dirty = dirty
)

fun TransactionEntity.toDomain() = LedgerTransaction(
    id = id,
    type = runCatching { TransactionType.valueOf(type) }.getOrDefault(TransactionType.EXPENSE),
    amountCents = amountCents,
    occurredAt = occurredAt,
    merchant = merchant,
    note = note,
    categoryId = categoryId,
    accountId = accountId,
    targetAccountId = targetAccountId,
    source = runCatching { CaptureSource.valueOf(source) }.getOrDefault(CaptureSource.MANUAL),
    externalTxId = externalTxId,
    cardLast4 = cardLast4,
    bankName = bankName,
    reviewStatus = runCatching { ReviewStatus.valueOf(reviewStatus) }.getOrDefault(ReviewStatus.CONFIRMED),
    excludeFromStats = excludeFromStats,
    isRefund = isRefund,
    refundOfTransactionId = refundOfTransactionId,
    confidence = confidence,
    rawEventId = rawEventId,
    rawSnippet = rawSnippet,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)

fun LedgerTransaction.toEntity(dirty: Boolean = true) = TransactionEntity(
    id = id,
    type = type.name,
    amountCents = amountCents,
    occurredAt = occurredAt,
    merchant = merchant,
    note = note,
    categoryId = categoryId,
    accountId = accountId,
    targetAccountId = targetAccountId,
    source = source.name,
    externalTxId = externalTxId,
    cardLast4 = cardLast4,
    bankName = bankName,
    reviewStatus = reviewStatus.name,
    excludeFromStats = excludeFromStats,
    reimbursable = false,
    isRefund = isRefund,
    refundOfTransactionId = refundOfTransactionId,
    confidence = confidence,
    rawEventId = rawEventId,
    rawSnippet = rawSnippet,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    dirty = dirty
)

fun RecurringBillEntity.toDomain() = RecurringBill(
    id = id,
    name = name,
    type = runCatching { TransactionType.valueOf(type) }.getOrDefault(TransactionType.EXPENSE),
    amountCents = amountCents,
    dayOfMonth = dayOfMonth,
    categoryId = categoryId,
    accountId = accountId,
    note = note,
    lastRecordedMonth = lastRecordedMonth,
    enabled = enabled,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)

fun RecurringBill.toEntity() = RecurringBillEntity(
    id = id,
    name = name,
    type = type.name,
    amountCents = amountCents,
    dayOfMonth = dayOfMonth,
    categoryId = categoryId,
    accountId = accountId,
    note = note,
    lastRecordedMonth = lastRecordedMonth,
    enabled = enabled,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)

fun SavingsGoalEntity.toDomain() = SavingsGoal(
    id = id,
    name = name,
    targetAmountCents = targetAmountCents,
    currentAmountCents = currentAmountCents,
    deadlineDate = deadlineDate,
    iconKey = iconKey,
    note = note,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)

fun SavingsGoal.toEntity() = SavingsGoalEntity(
    id = id,
    name = name,
    targetAmountCents = targetAmountCents,
    currentAmountCents = currentAmountCents,
    deadlineDate = deadlineDate,
    iconKey = iconKey,
    note = note,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)

fun FundHoldingEntity.toDomain() = FundHolding(
    id = id,
    code = code,
    name = name,
    isMoneyFund = isMoneyFund,
    sharesScaled = sharesScaled,
    costCents = costCents,
    latestNavScaled = latestNavScaled,
    latestNavDate = latestNavDate,
    dailyChangePct = dailyChangePct,
    tenThousandProfitYuan = tenThousandProfitYuan,
    note = note,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)

fun FundHolding.toEntity() = FundHoldingEntity(
    id = id,
    code = code,
    name = name,
    isMoneyFund = isMoneyFund,
    sharesScaled = sharesScaled,
    costCents = costCents,
    latestNavScaled = latestNavScaled,
    latestNavDate = latestNavDate,
    dailyChangePct = dailyChangePct,
    tenThousandProfitYuan = tenThousandProfitYuan,
    note = note,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)
