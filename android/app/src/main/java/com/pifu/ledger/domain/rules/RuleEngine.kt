package com.pifu.ledger.domain.rules

import com.pifu.ledger.domain.model.Account
import com.pifu.ledger.domain.model.AccountType
import com.pifu.ledger.domain.model.CaptureSource
import com.pifu.ledger.domain.model.CategoryRule
import com.pifu.ledger.domain.model.ReviewStatus
import com.pifu.ledger.domain.model.TransactionType
import com.pifu.ledger.domain.parser.ParsedBill

data class ClassificationResult(
    val categoryId: String?,
    val accountId: String?,
    val targetAccountId: String?,
    val matchedRuleId: String?,
    val excludeFromStats: Boolean,
    val confidence: Float,
    val reviewStatus: ReviewStatus
)

/**
 * Deterministic rule-first classification engine + Plan A review-queue routing.
 * Also resolves bi-directional transfer source & target accounts (e.g. Alipay -> Huabei repayment).
 */
class RuleEngine(
    private val autoConfirmThreshold: Float = 0.75f
) {
    fun classify(
        bill: ParsedBill,
        rawText: String,
        rules: List<CategoryRule>,
        accounts: List<Account>,
        fallbackCategoryId: String?,
        autoRecordEnabled: Boolean = true,
        defaultWeChatAccountId: String? = null,
        defaultAlipayAccountId: String? = null
    ): ClassificationResult {
        val activeRules = rules
            .filter { it.enabled && it.deletedAt == null }
            .sortedByDescending { it.priority }

        val haystack = "${bill.merchant} $rawText"
        val matchedRule = activeRules.firstOrNull { rule -> matches(rule, bill, haystack) }

        val resolvedAccountId = matchedRule?.targetAccountId
            ?: resolveAccountId(bill, accounts, defaultWeChatAccountId, defaultAlipayAccountId)

        val resolvedTargetAccountId = if (bill.type == TransactionType.TRANSFER) {
            resolveAccountByHint(bill.targetAccountHint, null, accounts)
        } else null

        val resolvedCategoryId = matchedRule?.targetCategoryId ?: fallbackCategoryId
        val excludeFromStats = bill.type == TransactionType.TRANSFER

        val confidence = when {
            bill.type == TransactionType.TRANSFER -> maxOf(bill.parseConfidence, 0.88f)
            matchedRule != null -> minOf(1.0f, (bill.parseConfidence + 0.96f) / 2f)
            bill.isRefund -> 0.65f
            else -> minOf(bill.parseConfidence, 0.60f)
        }

        val reviewStatus = if (autoRecordEnabled && confidence >= autoConfirmThreshold && resolvedCategoryId != null) {
            ReviewStatus.CONFIRMED
        } else {
            ReviewStatus.PENDING_REVIEW
        }

        return ClassificationResult(
            categoryId = resolvedCategoryId,
            accountId = resolvedAccountId,
            targetAccountId = resolvedTargetAccountId,
            matchedRuleId = matchedRule?.id,
            excludeFromStats = excludeFromStats,
            confidence = confidence,
            reviewStatus = reviewStatus
        )
    }

    fun resolveAccountId(
        bill: ParsedBill,
        accounts: List<Account>,
        defaultWeChatAccountId: String? = null,
        defaultAlipayAccountId: String? = null
    ): String? {
        val active = accounts.filter { it.deletedAt == null }
        // 1. Explicit bank card last4 from SMS or notification
        if (bill.cardLast4 != null) {
            active.firstOrNull { it.cardLast4 == bill.cardLast4 }?.let { return it.id }
        }
        // 2. Explicit funding channel hint mentioned in notification text (花呗 / 余额宝 / 零钱通 / bank name)
        resolveAccountByHint(bill.accountHint, bill.bankName, active)?.let { return it }

        // 3. User-configured default payment account for WeChat / Alipay (supports 零钱通 / 余额宝 / 花呗 / any bank card!)
        return when (bill.source) {
            CaptureSource.WECHAT_NOTIFICATION ->
                active.firstOrNull { it.id == defaultWeChatAccountId }?.id
                    ?: active.firstOrNull { it.id == "acc-wechat" || it.type == AccountType.WECHAT }?.id
            CaptureSource.ALIPAY_NOTIFICATION ->
                active.firstOrNull { it.id == defaultAlipayAccountId }?.id
                    ?: active.firstOrNull { it.id == "acc-alipay" || it.type == AccountType.ALIPAY }?.id
            CaptureSource.BANK_SMS, CaptureSource.BANK_APP_NOTIFICATION ->
                active.firstOrNull { it.type == AccountType.DEBIT_CARD || it.type == AccountType.CREDIT_CARD }?.id
            else -> active.firstOrNull()?.id
        }
    }

    fun resolveAccountByHint(hint: String?, bankName: String?, accounts: List<Account>): String? {
        val active = accounts.filter { it.deletedAt == null }
        val h = hint.orEmpty()
        if (h.isNotBlank()) {
            // Exact or contains match by specific wallet/card name
            active.firstOrNull { it.name.equals(h, ignoreCase = true) }?.let { return it.id }
            if (h.contains("花呗")) active.firstOrNull { it.name.contains("花呗") }?.let { return it.id }
            if (h.contains("余额宝")) active.firstOrNull { it.name.contains("余额宝") }?.let { return it.id }
            if (h.contains("零钱通")) active.firstOrNull { it.name.contains("零钱通") }?.let { return it.id }
            if (h.contains("基金") || h.contains("理财")) active.firstOrNull { it.id == "acc-fund" || it.type == AccountType.INVESTMENT }?.let { return it.id }
            if (h.contains("微信")) active.firstOrNull { it.id == "acc-wechat" || it.type == AccountType.WECHAT }?.let { return it.id }
            if (h.contains("支付宝")) active.firstOrNull { it.id == "acc-alipay" || it.type == AccountType.ALIPAY }?.let { return it.id }
            val last4Match = Regex("\\((\\d{4})\\)").find(h)?.groupValues?.getOrNull(1)
            if (last4Match != null) {
                active.firstOrNull { it.cardLast4 == last4Match }?.let { return it.id }
            }
            if (h.contains("信用卡")) active.firstOrNull { it.type == AccountType.CREDIT_CARD && !it.name.contains("花呗") }?.let { return it.id }
            if (h.contains("银行卡")) active.firstOrNull { it.type == AccountType.DEBIT_CARD }?.let { return it.id }
        }
        if (!bankName.isNullOrBlank()) {
            active.firstOrNull {
                it.bankName != null && it.bankName.contains(bankName, ignoreCase = true)
            }?.let { return it.id }
        }
        return null
    }

    private fun matches(rule: CategoryRule, bill: ParsedBill, haystack: String): Boolean {
        if (rule.sourceFilter != null && rule.sourceFilter != bill.source) return false
        if (rule.typeFilter != null && rule.typeFilter != bill.type) return false
        if (rule.minAmountCents != null && bill.amountCents < rule.minAmountCents) return false
        if (rule.maxAmountCents != null && bill.amountCents > rule.maxAmountCents) return false
        if (rule.matchPattern.isBlank()) return false

        return if (rule.isRegex) {
            try {
                Regex(rule.matchPattern, RegexOption.IGNORE_CASE).containsMatchIn(haystack)
            } catch (_: Exception) {
                false
            }
        } else {
            rule.matchPattern
                .split("|", ",", "，")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .any { kw -> haystack.contains(kw, ignoreCase = true) }
        }
    }
}
