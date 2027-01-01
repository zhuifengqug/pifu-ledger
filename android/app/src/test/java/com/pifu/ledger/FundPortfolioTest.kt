package com.pifu.ledger

import com.pifu.ledger.data.remote.FundQuoteClient
import com.pifu.ledger.domain.model.CaptureSource
import com.pifu.ledger.domain.model.FundHolding
import com.pifu.ledger.domain.model.RawCaptureInput
import com.pifu.ledger.domain.model.TransactionType
import com.pifu.ledger.domain.parser.AlipayNotificationParser
import com.pifu.ledger.domain.parser.WeChatNotificationParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FundPortfolioTest {

    @Test
    fun parseRealEastmoneyBatchJsonForEquityAndMoneyFunds() {
        val sample = """
            {"Datas":[
                {"FCODE":"005827","SHORTNAME":"易方达蓝筹精选混合A","PDATE":"2026-12-31","NAV":"1.3884","ACCNAV":"1.3884","NAVCHGRT":"0.21","GSZ":null,"GSZZL":null},
                {"FCODE":"000198","SHORTNAME":"天弘余额宝货币","PDATE":"2027-01-01","NAV":"0.2330","ACCNAV":"0.7660","NAVCHGRT":"--","GSZ":null,"GSZZL":null}
            ],"ErrCode":0,"Success":true}
        """.trimIndent()

        val map = FundQuoteClient().parseBatchResponseJson(sample)
        val blueChip = map["005827"]
        assertNotNull(blueChip)
        assertFalse(blueChip!!.isMoneyFund)
        assertEquals(13884L, blueChip.latestNavScaled)
        assertEquals(0.21, blueChip.dailyChangePct, 0.001)
        assertEquals("2026-12-31", blueChip.navDate)

        val yuebao = map["000198"]
        assertNotNull(yuebao)
        assertTrue(yuebao!!.isMoneyFund)
        assertEquals(10000L, yuebao.latestNavScaled)
        assertEquals(0.7660, yuebao.dailyChangePct, 0.001) // 7-day annualized yield %
        assertEquals(0.2330, yuebao.tenThousandProfitYuan, 0.0001)
    }

    @Test
    fun fundHoldingFromAmountAndProfitCalculatesAccurateMetrics() {
        // User sees ¥3,200.00 current value and +¥200.00 profit in Alipay when NAV is 1.3884
        val holding = FundHolding.fromAmountAndProfit(
            id = "f-1",
            code = "005827",
            name = "易方达蓝筹精选混合A",
            isMoneyFund = false,
            currentAmountCents = 320000L,
            totalProfitCents = 20000L,
            latestNavScaled = 13884L,
            latestNavDate = "2026-12-31",
            dailyChangePct = 1.0,
            tenThousandProfitYuan = 0.0
        )

        assertTrue(kotlin.math.abs(holding.marketValueCents - 320000L) <= 2L)
        assertTrue(kotlin.math.abs(holding.costCents - 300000L) <= 2L)
        assertTrue(kotlin.math.abs(holding.totalProfitCents - 20000L) <= 3L)
        assertEquals(6.67, holding.totalReturnPct, 0.1)
        // Daily profit at +1%: 3200 - 3200/1.01 ≈ ¥31.68 -> ~3168 cents
        assertTrue(holding.dailyProfitCents in 3160L..3175L)
    }

    @Test
    fun moneyMarketFundCalculatesDailyTenThousandProfit() {
        // Holding ¥10,000 in 天弘余额宝 with 万份收益 0.2330 元 -> daily profit ~23 cents
        val moneyFund = FundHolding.fromAmountAndProfit(
            id = "f-yb",
            code = "000198",
            name = "天弘余额宝货币",
            isMoneyFund = true,
            currentAmountCents = 1000000L,
            totalProfitCents = 0L,
            latestNavScaled = 10000L,
            latestNavDate = "2027-01-01",
            dailyChangePct = 0.766,
            tenThousandProfitYuan = 0.2330
        )
        assertEquals(1000000L, moneyFund.marketValueCents)
        assertEquals(23L, moneyFund.dailyProfitCents)
    }

    @Test
    fun parseYuebaoYieldAndFundPurchaseNotifications() {
        val yieldBill = AlipayNotificationParser().parse(
            RawCaptureInput(
                source = CaptureSource.ALIPAY_NOTIFICATION,
                packageName = AlipayNotificationParser.ALIPAY_PACKAGE,
                title = "余额宝昨日收益",
                content = "你的余额宝昨日收益已到账0.85元"
            )
        )
        assertNotNull(yieldBill)
        assertEquals(TransactionType.INCOME, yieldBill!!.type)
        assertEquals(85L, yieldBill.amountCents)
        assertEquals("余额宝", yieldBill.accountHint)

        val fundBuy = AlipayNotificationParser().parse(
            RawCaptureInput(
                source = CaptureSource.ALIPAY_NOTIFICATION,
                packageName = AlipayNotificationParser.ALIPAY_PACKAGE,
                title = "支付宝通知",
                content = "基金定投扣款成功，买入金额500.00元"
            )
        )
        assertNotNull(fundBuy)
        assertEquals(TransactionType.TRANSFER, fundBuy!!.type)
        assertEquals(50000L, fundBuy.amountCents)
        assertEquals("基金账户", fundBuy.targetAccountHint)

        val wxYield = WeChatNotificationParser().parse(
            RawCaptureInput(
                source = CaptureSource.WECHAT_NOTIFICATION,
                packageName = WeChatNotificationParser.WECHAT_PACKAGE,
                title = "零钱通",
                content = "零钱通昨日收益到账¥0.42"
            )
        )
        assertNotNull(wxYield)
        assertEquals(TransactionType.INCOME, wxYield!!.type)
        assertEquals(42L, wxYield.amountCents)
        assertEquals("零钱通", wxYield.accountHint)
    }
}
