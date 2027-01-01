package com.pifu.ledger.domain.model

enum class TransactionType(val label: String) {
    EXPENSE("支出"),
    INCOME("收入"),
    TRANSFER("转账"),
    ADJUSTMENT("余额校准")
}

enum class ReviewStatus(val label: String) {
    CONFIRMED("已入账"),
    PENDING_REVIEW("待确认"),
    IGNORED("已忽略")
}

enum class CaptureSource(val label: String) {
    WECHAT_NOTIFICATION("微信通知"),
    ALIPAY_NOTIFICATION("支付宝通知"),
    BANK_SMS("银行短信"),
    BANK_APP_NOTIFICATION("银行App"),
    MANUAL("手动记账"),
    IMPORT("账单导入")
}

enum class AccountType(val label: String, val isLiability: Boolean = false) {
    WECHAT("微信"),
    ALIPAY("支付宝"),
    DEBIT_CARD("储蓄卡"),
    CREDIT_CARD("信用账户", isLiability = true),
    CASH("现金"),
    OTHER("其他")
}

data class Account(
    val id: String,
    val name: String,
    val type: AccountType,
    val cardLast4: String? = null,
    val bankName: String? = null,
    val initialBalanceCents: Long = 0L,
    val creditLimitCents: Long = 0L,
    val billingDay: Int? = null,
    val repaymentDay: Int? = null,
    val includeInNetWorth: Boolean = true,
    val iconKey: String = "wallet",
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null
)

data class Category(
    val id: String,
    val name: String,
    val type: TransactionType,
    val iconKey: String,
    val colorHex: Long,
    val sortOrder: Int = 0,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null
)

data class CategoryRule(
    val id: String,
    val name: String,
    val matchPattern: String,
    val isRegex: Boolean = false,
    val sourceFilter: CaptureSource? = null,
    val typeFilter: TransactionType? = null,
    val minAmountCents: Long? = null,
    val maxAmountCents: Long? = null,
    val targetCategoryId: String,
    val targetAccountId: String? = null,
    val priority: Int = 10,
    val enabled: Boolean = true,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null
)

data class LedgerTransaction(
    val id: String,
    val type: TransactionType,
    val amountCents: Long,
    val occurredAt: Long,
    val merchant: String,
    val note: String = "",
    val categoryId: String?,
    val accountId: String?,
    val targetAccountId: String? = null,
    val source: CaptureSource,
    val externalTxId: String? = null,
    val cardLast4: String? = null,
    val bankName: String? = null,
    val reviewStatus: ReviewStatus = ReviewStatus.CONFIRMED,
    val excludeFromStats: Boolean = false,
    val isRefund: Boolean = false,
    val refundOfTransactionId: String? = null,
    val confidence: Float = 1.0f,
    val rawEventId: String? = null,
    val rawSnippet: String = "",
    val updatedAt: Long,
    val deletedAt: Long? = null
)

data class RecurringBill(
    val id: String,
    val name: String,
    val type: TransactionType = TransactionType.EXPENSE,
    val amountCents: Long,
    val dayOfMonth: Int,
    val categoryId: String?,
    val accountId: String?,
    val note: String = "",
    val lastRecordedMonth: String? = null,
    val enabled: Boolean = true,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null
)

data class SavingsGoal(
    val id: String,
    val name: String,
    val targetAmountCents: Long,
    val currentAmountCents: Long = 0L,
    val deadlineDate: String? = null,
    val iconKey: String = "savings",
    val note: String = "",
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null
)

data class RawCaptureInput(
    val source: CaptureSource,
    val packageName: String,
    val sender: String = "",
    val title: String = "",
    val content: String,
    val receivedAt: Long = System.currentTimeMillis()
)
