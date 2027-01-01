package com.pifu.ledger.domain.dedup

import com.pifu.ledger.domain.model.CaptureSource
import com.pifu.ledger.domain.model.LedgerTransaction
import com.pifu.ledger.domain.model.TransactionType
import com.pifu.ledger.domain.parser.ParsedBill
import kotlin.math.abs

sealed interface DedupDecision {
    /** Completely new transaction to insert. */
    data object InsertNew : DedupDecision

    /** Exact duplicate (same external tx id or same-channel re-post within short window). */
    data class SkipExact(val existingId: String) : DedupDecision

    /**
     * Cross-channel duplicate (e.g. WeChat notification + Bank SMS for the same payment).
     * Merge richer metadata (merchant from wallet, cardLast4/bankName from bank SMS) into existing row.
     */
    data class MergeIntoExisting(
        val existing: LedgerTransaction,
        val mergedMerchant: String,
        val mergedCardLast4: String?,
        val mergedBankName: String?,
        val mergedNote: String,
        val preferNewAccountHint: Boolean
    ) : DedupDecision
}

/**
 * Three-layer deduplication & cross-channel enrichment engine:
 * - L1: Exact externalTxId match or identical rawHash within 10 minutes
 * - L2: Cross-channel same-amount + same-type within ±5 minutes -> merge metadata instead of double-counting
 * - L3: Refund link helper to match a refund to its original recent expense
 */
class DedupEngine(
    private val crossChannelWindowMs: Long = 5 * 60 * 1000L,
    private val sameChannelDebounceMs: Long = 20 * 1000L
) {
    private val genericWalletMerchants = setOf(
        "微信支付", "微信消费", "微信快捷支付", "财付通",
        "支付宝支付", "支付宝消费", "支付宝快捷支付",
        "银行卡消费", "银行卡入账"
    )

    fun evaluate(
        incoming: ParsedBill,
        rawHashMatchExists: Boolean,
        existingByExternalId: LedgerTransaction?,
        recentCandidates: List<LedgerTransaction>
    ): DedupDecision {
        // L1: Exact external transaction ID
        if (existingByExternalId != null) {
            return DedupDecision.SkipExact(existingByExternalId.id)
        }
        // L1b: Identical raw notification/SMS hash already ingested
        if (rawHashMatchExists) {
            val existingId = recentCandidates.firstOrNull {
                it.amountCents == incoming.amountCents && it.type == incoming.type
            }?.id ?: "raw-hash-dup"
            return DedupDecision.SkipExact(existingId)
        }

        // L2: Check recent transactions with same amount & direction
        val matchingAmount = recentCandidates.filter {
            it.deletedAt == null &&
                it.amountCents == incoming.amountCents &&
                it.type == incoming.type
        }

        // L2a: Same-channel Android notification re-post debounce (within 20s)
        val sameChannelDup = matchingAmount.firstOrNull { existing ->
            existing.source == incoming.source &&
                abs(existing.occurredAt - incoming.occurredAt) <= sameChannelDebounceMs
        }
        if (sameChannelDup != null) {
            return DedupDecision.SkipExact(sameChannelDup.id)
        }

        // L2b: Cross-channel merge (Wallet notification <-> Bank SMS / Bank App) within ±5 min
        val crossChannel = matchingAmount.firstOrNull { existing ->
            isCrossChannelPair(existing.source, incoming.source) &&
                abs(existing.occurredAt - incoming.occurredAt) <= crossChannelWindowMs
        }
        if (crossChannel != null) {
            val incomingMerchantBetter = isMoreSpecificMerchant(incoming.merchant, crossChannel.merchant)
            val mergedMerchant = if (incomingMerchantBetter) incoming.merchant else crossChannel.merchant
            val mergedCardLast4 = crossChannel.cardLast4 ?: incoming.cardLast4
            val mergedBankName = crossChannel.bankName ?: incoming.bankName
            val preferNewAccount = crossChannel.cardLast4 == null && incoming.cardLast4 != null

            val mergedNote = listOf(crossChannel.note, incoming.note, "已自动合并跨渠道重复通知")
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(" · ")

            return DedupDecision.MergeIntoExisting(
                existing = crossChannel,
                mergedMerchant = mergedMerchant,
                mergedCardLast4 = mergedCardLast4,
                mergedBankName = mergedBankName,
                mergedNote = mergedNote,
                preferNewAccountHint = preferNewAccount
            )
        }

        return DedupDecision.InsertNew
    }

    /**
     * L3: Best-effort link a refund event to the most recent matching expense (within 30 days).
     */
    fun findRefundTarget(
        refund: ParsedBill,
        recentExpenses: List<LedgerTransaction>
    ): LedgerTransaction? {
        if (!refund.isRefund) return null
        val activeExpenses = recentExpenses
            .filter { it.deletedAt == null && it.type == TransactionType.EXPENSE && it.amountCents >= refund.amountCents }
            .sortedByDescending { it.occurredAt }

        // Exact amount + merchant match first
        activeExpenses.firstOrNull {
            it.amountCents == refund.amountCents &&
                (it.merchant.contains(refund.merchant, ignoreCase = true) ||
                    refund.merchant.contains(it.merchant, ignoreCase = true))
        }?.let { return it }

        // Fallback: exact same amount within 14 days
        val fourteenDaysMs = 14L * 24 * 60 * 60 * 1000
        return activeExpenses.firstOrNull {
            it.amountCents == refund.amountCents &&
                abs(refund.occurredAt - it.occurredAt) <= fourteenDaysMs
        }
    }

    private fun isCrossChannelPair(a: CaptureSource, b: CaptureSource): Boolean {
        val wallets = setOf(CaptureSource.WECHAT_NOTIFICATION, CaptureSource.ALIPAY_NOTIFICATION)
        val banks = setOf(CaptureSource.BANK_SMS, CaptureSource.BANK_APP_NOTIFICATION)
        return (a in wallets && b in banks) || (a in banks && b in wallets) ||
            (a == CaptureSource.BANK_SMS && b == CaptureSource.BANK_APP_NOTIFICATION) ||
            (a == CaptureSource.BANK_APP_NOTIFICATION && b == CaptureSource.BANK_SMS)
    }

    private fun isMoreSpecificMerchant(candidate: String, existing: String): Boolean {
        val candGeneric = genericWalletMerchants.any { candidate.contains(it) } || candidate.endsWith("消费")
        val existGeneric = genericWalletMerchants.any { existing.contains(it) } || existing.endsWith("消费")
        if (!candGeneric && existGeneric) return true
        if (candGeneric && !existGeneric) return false
        return candidate.length > existing.length
    }
}
