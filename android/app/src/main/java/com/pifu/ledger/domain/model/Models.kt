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
    INVESTMENT("投资理财"),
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

/**
 * Fund holding with 4-decimal scaled integer shares & NAVs (scale = 10_000) to avoid float drift.
 * For money-market funds (货币基金 like 天弘余额宝), unit NAV is fixed at 1.0000 (10_000L),
 * while dailyChangePct holds 7-day annualized yield (%) and tenThousandProfitYuan holds 万份收益.
 */
data class FundHolding(
    val id: String,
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
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null
) {
    val shares: Double get() = sharesScaled / 10000.0
    val costNav: Double
        get() = if (isMoneyFund) 1.0 else if (shares > 0.0) (costCents / 100.0) / shares else 0.0
    val latestNav: Double get() = if (isMoneyFund) 1.0 else latestNavScaled / 10000.0

    val marketValueCents: Long
        get() {
            val effNav = if (isMoneyFund) 10000L else latestNavScaled
            return java.math.BigDecimal(sharesScaled)
                .multiply(java.math.BigDecimal(effNav))
                .divide(java.math.BigDecimal(1_000_000L), 0, java.math.RoundingMode.HALF_UP)
                .longValueExact()
        }

    val totalProfitCents: Long get() = marketValueCents - costCents

    val totalReturnPct: Double
        get() = if (costCents > 0L) (totalProfitCents.toDouble() / costCents.toDouble()) * 100.0 else 0.0

    val dailyProfitCents: Long
        get() = if (isMoneyFund) {
            kotlin.math.round(marketValueCents * tenThousandProfitYuan / 10000.0).toLong()
        } else {
            val denom = 1.0 + dailyChangePct / 100.0
            if (denom <= 0.0) 0L else {
                val prevCents = marketValueCents / denom
                kotlin.math.round(marketValueCents - prevCents).toLong()
            }
        }

    companion object {
        fun scale4(value: Double): Long = kotlin.math.round(value * 10000.0).toLong()

        fun fromAmountAndProfit(
            id: String,
            code: String,
            name: String,
            isMoneyFund: Boolean,
            currentAmountCents: Long,
            totalProfitCents: Long,
            latestNavScaled: Long,
            latestNavDate: String,
            dailyChangePct: Double,
            tenThousandProfitYuan: Double,
            note: String = "",
            updatedAt: Long = System.currentTimeMillis()
        ): FundHolding {
            val effNav = if (isMoneyFund || latestNavScaled <= 0L) 10000L else latestNavScaled
            val sharesScaled = java.math.BigDecimal(currentAmountCents)
                .multiply(java.math.BigDecimal(1_000_000L))
                .divide(java.math.BigDecimal(effNav), 0, java.math.RoundingMode.HALF_UP)
                .longValueExact()
                .coerceAtLeast(1L)
            val exactCostCents = (currentAmountCents - totalProfitCents).coerceAtLeast(0L)
            return FundHolding(
                id = id,
                code = code,
                name = name,
                isMoneyFund = isMoneyFund,
                sharesScaled = sharesScaled,
                costCents = exactCostCents,
                latestNavScaled = effNav,
                latestNavDate = latestNavDate,
                dailyChangePct = dailyChangePct,
                tenThousandProfitYuan = tenThousandProfitYuan,
                note = note,
                updatedAt = updatedAt
            )
        }
    }
}

data class RawCaptureInput(
    val source: CaptureSource,
    val packageName: String,
    val sender: String = "",
    val title: String = "",
    val content: String,
    val receivedAt: Long = System.currentTimeMillis()
)
