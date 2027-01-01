package com.pifu.ledger

import com.pifu.ledger.domain.dedup.DedupDecision
import com.pifu.ledger.domain.dedup.DedupEngine
import com.pifu.ledger.domain.model.CaptureSource
import com.pifu.ledger.domain.model.LedgerTransaction
import com.pifu.ledger.domain.model.TransactionType
import com.pifu.ledger.domain.parser.ParsedBill
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DedupEngineTest {
    private val engine = DedupEngine()

    @Test
    fun mergeWeChatNotificationAndBankSmsWithin5Minutes() {
        val baseTime = 1767240000000L
        val existingWeChat = LedgerTransaction(
            id = "tx-1",
            type = TransactionType.EXPENSE,
            amountCents = 2850L,
            occurredAt = baseTime,
            merchant = "瑞幸咖啡",
            categoryId = "cat-food",
            accountId = "acc-wechat",
            source = CaptureSource.WECHAT_NOTIFICATION,
            updatedAt = baseTime
        )

        val incomingBankSms = ParsedBill(
            type = TransactionType.EXPENSE,
            amountCents = 2850L,
            occurredAt = baseTime + 15_000L,
            merchant = "财付通",
            source = CaptureSource.BANK_SMS,
            cardLast4 = "1234",
            bankName = "招商银行",
            accountHint = "招商银行储蓄卡(1234)"
        )

        val decision = engine.evaluate(
            incoming = incomingBankSms,
            rawHashMatchExists = false,
            existingByExternalId = null,
            recentCandidates = listOf(existingWeChat)
        )

        assertTrue(decision is DedupDecision.MergeIntoExisting)
        val merged = decision as DedupDecision.MergeIntoExisting
        assertEquals("tx-1", merged.existing.id)
        // Keeps richer merchant from WeChat, enriches cardLast4/bankName from bank SMS!
        assertEquals("瑞幸咖啡", merged.mergedMerchant)
        assertEquals("1234", merged.mergedCardLast4)
        assertEquals("招商银行", merged.mergedBankName)
        assertTrue(merged.preferNewAccountHint)
    }

    @Test
    fun doNotMergeSameAmountTransactionsOver5MinutesApart() {
        val baseTime = 1767240000000L
        val existing = LedgerTransaction(
            id = "tx-1",
            type = TransactionType.EXPENSE,
            amountCents = 200L,
            occurredAt = baseTime,
            merchant = "地铁出行",
            categoryId = "cat-transport",
            accountId = "acc-wechat",
            source = CaptureSource.WECHAT_NOTIFICATION,
            updatedAt = baseTime
        )

        val incomingLater = ParsedBill(
            type = TransactionType.EXPENSE,
            amountCents = 200L,
            occurredAt = baseTime + 10 * 60 * 1000L,
            merchant = "地铁出行",
            source = CaptureSource.WECHAT_NOTIFICATION
        )

        val decision = engine.evaluate(incomingLater, false, null, listOf(existing))
        assertTrue(decision is DedupDecision.InsertNew)
    }

    @Test
    fun findMatchingRefundTarget() {
        val baseTime = 1767240000000L
        val original = LedgerTransaction(
            id = "tx-orig",
            type = TransactionType.EXPENSE,
            amountCents = 2990L,
            occurredAt = baseTime - 3600_000L,
            merchant = "淘宝店铺",
            categoryId = "cat-shop",
            accountId = "acc-alipay",
            source = CaptureSource.ALIPAY_NOTIFICATION,
            updatedAt = baseTime - 3600_000L
        )
        val refund = ParsedBill(
            type = TransactionType.INCOME,
            amountCents = 2990L,
            occurredAt = baseTime,
            merchant = "支付宝退款",
            source = CaptureSource.ALIPAY_NOTIFICATION,
            isRefund = true
        )
        val target = engine.findRefundTarget(refund, listOf(original))
        assertEquals("tx-orig", target?.id)
    }
}
