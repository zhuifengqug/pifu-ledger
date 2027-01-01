package com.pifu.ledger

import com.pifu.ledger.domain.model.Account
import com.pifu.ledger.domain.model.AccountType
import com.pifu.ledger.domain.model.CaptureSource
import com.pifu.ledger.domain.model.CategoryRule
import com.pifu.ledger.domain.model.ReviewStatus
import com.pifu.ledger.domain.model.TransactionType
import com.pifu.ledger.domain.parser.AlipayNotificationParser
import com.pifu.ledger.domain.parser.ParsedBill
import com.pifu.ledger.domain.model.RawCaptureInput
import com.pifu.ledger.domain.rules.RuleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleEngineTest {
    private val engine = RuleEngine()
    private val accounts = listOf(
        Account("acc-wx", "微信零钱", AccountType.WECHAT),
        Account("acc-ali", "支付宝", AccountType.ALIPAY),
        Account("acc-huabei", "花呗", AccountType.CREDIT_CARD),
        Account("acc-yuebao", "余额宝", AccountType.ALIPAY),
        Account("acc-cmb", "招行储蓄卡(1234)", AccountType.DEBIT_CARD, cardLast4 = "1234", bankName = "招商银行")
    )
    private val rules = listOf(
        CategoryRule(
            id = "r-coffee",
            name = "餐饮咖啡",
            matchPattern = "瑞幸|星巴克|美团外卖",
            targetCategoryId = "cat-food",
            priority = 20
        ),
        CategoryRule(
            id = "r-transfer",
            name = "内部划转与还款",
            matchPattern = "花呗还款|余额宝|零钱通",
            typeFilter = TransactionType.TRANSFER,
            targetCategoryId = "cat-transfer",
            priority = 30
        )
    )

    @Test
    fun matchedRuleAutoConfirmsWithHighConfidence() {
        val bill = ParsedBill(
            type = TransactionType.EXPENSE,
            amountCents = 1890L,
            occurredAt = 1000L,
            merchant = "瑞幸咖啡",
            source = CaptureSource.WECHAT_NOTIFICATION,
            parseConfidence = 0.92f
        )
        val res = engine.classify(bill, "向瑞幸咖啡付款18.90元", rules, accounts, "cat-other")
        assertEquals("cat-food", res.categoryId)
        assertEquals("acc-wx", res.accountId)
        assertEquals(ReviewStatus.CONFIRMED, res.reviewStatus)
        assertTrue(res.confidence >= 0.75f)
    }

    @Test
    fun unmatchedGenericMerchantRoutesToPendingReviewQueue() {
        val bill = ParsedBill(
            type = TransactionType.EXPENSE,
            amountCents = 6600L,
            occurredAt = 1000L,
            merchant = "张三便利店",
            source = CaptureSource.BANK_SMS,
            cardLast4 = "1234",
            bankName = "招商银行",
            parseConfidence = 0.90f
        )
        val res = engine.classify(bill, "尾号1234消费66元", rules, accounts, "cat-other")
        assertEquals("acc-cmb", res.accountId)
        assertEquals("cat-other", res.categoryId)
        assertEquals(ReviewStatus.PENDING_REVIEW, res.reviewStatus)
    }

    @Test
    fun alipayRepayingHuabeiResolvesBothSourceAndTargetAccountsAndExcludesStats() {
        val parsed = AlipayNotificationParser().parse(
            RawCaptureInput(
                source = CaptureSource.ALIPAY_NOTIFICATION,
                packageName = AlipayNotificationParser.ALIPAY_PACKAGE,
                title = "支付宝通知",
                content = "花呗还款成功，还款金额500.00元"
            )
        )
        assertNotNull(parsed)
        val res = engine.classify(parsed!!, "花呗还款成功，还款金额500.00元", rules, accounts, "cat-transfer")
        assertEquals(TransactionType.TRANSFER, parsed.type)
        assertEquals("acc-ali", res.accountId)
        assertEquals("acc-huabei", res.targetAccountId)
        assertTrue(res.excludeFromStats)
        assertEquals(ReviewStatus.CONFIRMED, res.reviewStatus)
    }

    @Test
    fun genericWeChatAndAlipayPaymentsRespectCustomDefaultAccounts() {
        val accountsWithLiquid = accounts + listOf(
            Account("acc-lingqiantong", "零钱通", AccountType.WECHAT)
        )
        // Generic WeChat notification omitting payment channel -> uses custom default (零钱通 or bank card!)
        val wxGeneric = ParsedBill(
            type = TransactionType.EXPENSE,
            amountCents = 1890L,
            occurredAt = 1000L,
            merchant = "瑞幸咖啡",
            source = CaptureSource.WECHAT_NOTIFICATION,
            accountHint = null
        )
        val wxRes = engine.classify(
            bill = wxGeneric,
            rawText = "向瑞幸咖啡付款18.90元",
            rules = rules,
            accounts = accountsWithLiquid,
            fallbackCategoryId = "cat-other",
            defaultWeChatAccountId = "acc-lingqiantong"
        )
        assertEquals("acc-lingqiantong", wxRes.accountId)

        // Generic WeChat set to bank card default -> charges bank card!
        val wxCardRes = engine.classify(
            bill = wxGeneric,
            rawText = "向瑞幸咖啡付款18.90元",
            rules = rules,
            accounts = accountsWithLiquid,
            fallbackCategoryId = "cat-other",
            defaultWeChatAccountId = "acc-cmb"
        )
        assertEquals("acc-cmb", wxCardRes.accountId)

        // Explicit 花呗 in Alipay overrides user default 余额宝
        val aliExplicitHuabei = ParsedBill(
            type = TransactionType.EXPENSE,
            amountCents = 4500L,
            occurredAt = 1000L,
            merchant = "花呗消费",
            source = CaptureSource.ALIPAY_NOTIFICATION,
            accountHint = "花呗"
        )
        val aliRes = engine.classify(
            bill = aliExplicitHuabei,
            rawText = "花呗付款45元",
            rules = rules,
            accounts = accountsWithLiquid,
            fallbackCategoryId = "cat-other",
            defaultAlipayAccountId = "acc-yuebao"
        )
        assertEquals("acc-huabei", aliRes.accountId)
    }
}
