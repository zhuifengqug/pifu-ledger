package com.pifu.ledger

import com.pifu.ledger.domain.model.CaptureSource
import com.pifu.ledger.domain.model.RawCaptureInput
import com.pifu.ledger.domain.model.TransactionType
import com.pifu.ledger.domain.parser.AlipayNotificationParser
import com.pifu.ledger.domain.parser.CompositeBillParser
import com.pifu.ledger.domain.parser.WeChatNotificationParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BillParserTest {
    private val parser = CompositeBillParser()

    @Test
    fun parseWeChatPaymentWithMerchant() {
        val bill = parser.parse(
            RawCaptureInput(
                source = CaptureSource.WECHAT_NOTIFICATION,
                packageName = WeChatNotificationParser.WECHAT_PACKAGE,
                title = "微信支付",
                content = "微信支付凭证：向[瑞幸咖啡]付款18.90元",
                receivedAt = 1767240000000L
            )
        )
        assertNotNull(bill)
        assertEquals(TransactionType.EXPENSE, bill!!.type)
        assertEquals(1890L, bill.amountCents)
        assertEquals("瑞幸咖啡", bill.merchant)
        assertFalse(bill.isRefund)
    }

    @Test
    fun parseWeChatRefundAsRefundNotPlainIncome() {
        val bill = parser.parse(
            RawCaptureInput(
                source = CaptureSource.WECHAT_NOTIFICATION,
                packageName = WeChatNotificationParser.WECHAT_PACKAGE,
                title = "微信支付",
                content = "微信支付：退款到账通知 退款金额¥25.00，已退回零钱",
                receivedAt = 1767240000000L
            )
        )
        assertNotNull(bill)
        assertEquals(TransactionType.INCOME, bill!!.type)
        assertEquals(2500L, bill.amountCents)
        assertTrue(bill.isRefund)
    }

    @Test
    fun parseWeChatLingqiantongAsNeutralTransfer() {
        val bill = parser.parse(
            RawCaptureInput(
                source = CaptureSource.WECHAT_NOTIFICATION,
                packageName = WeChatNotificationParser.WECHAT_PACKAGE,
                title = "微信支付",
                content = "零钱通转入成功，转入金额¥500.00",
                receivedAt = 1767240000000L
            )
        )
        assertNotNull(bill)
        assertEquals(TransactionType.TRANSFER, bill!!.type)
        assertEquals(50000L, bill.amountCents)
    }

    @Test
    fun ignoreOrdinaryWeChatChatMessages() {
        val bill = parser.parse(
            RawCaptureInput(
                source = CaptureSource.WECHAT_NOTIFICATION,
                packageName = WeChatNotificationParser.WECHAT_PACKAGE,
                title = "张三",
                content = "中午吃饭AA每人35.00元发你了",
                receivedAt = 1767240000000L
            )
        )
        assertNull(bill)
    }

    @Test
    fun parseAlipayExpenseAndHuabeiRepayment() {
        val expense = parser.parse(
            RawCaptureInput(
                source = CaptureSource.ALIPAY_NOTIFICATION,
                packageName = AlipayNotificationParser.ALIPAY_PACKAGE,
                title = "支付宝通知",
                content = "你有一笔32.50元的支出，向美团外卖付款成功",
                receivedAt = 1767240000000L
            )
        )
        assertNotNull(expense)
        assertEquals(TransactionType.EXPENSE, expense!!.type)
        assertEquals(3250L, expense.amountCents)
        assertEquals("美团外卖", expense.merchant)

        val repay = parser.parse(
            RawCaptureInput(
                source = CaptureSource.ALIPAY_NOTIFICATION,
                packageName = AlipayNotificationParser.ALIPAY_PACKAGE,
                title = "支付宝",
                content = "花呗还款成功，还款金额1,200.00元",
                receivedAt = 1767240000000L
            )
        )
        assertNotNull(repay)
        assertEquals(TransactionType.TRANSFER, repay!!.type)
        assertEquals(120000L, repay.amountCents)
    }

    @Test
    fun parseBankSmsMajorChineseBanks() {
        val cmb = parser.parse(
            RawCaptureInput(
                source = CaptureSource.BANK_SMS,
                packageName = "sms",
                sender = "95555",
                content = "【招商银行】您账户1234于01月01日12:30在财付通消费人民币28.50元，余额1234.56元。"
            )
        )
        assertNotNull(cmb)
        assertEquals(TransactionType.EXPENSE, cmb!!.type)
        assertEquals(2850L, cmb.amountCents)
        assertEquals("1234", cmb.cardLast4)
        assertEquals("招商银行", cmb.bankName)
        assertEquals(123456L, cmb.balanceAfterCents)

        val icbcSalary = parser.parse(
            RawCaptureInput(
                source = CaptureSource.BANK_SMS,
                packageName = "sms",
                sender = "95588",
                content = "【工商银行】您尾号4321储蓄卡1日09:00工资入账8,500.00元，活期余额15,200.00元。"
            )
        )
        assertNotNull(icbcSalary)
        assertEquals(TransactionType.INCOME, icbcSalary!!.type)
        assertEquals(850000L, icbcSalary.amountCents)
        assertEquals("4321", icbcSalary.cardLast4)
        assertEquals("工资入账", icbcSalary.merchant)

        val ccb = parser.parse(
            RawCaptureInput(
                source = CaptureSource.BANK_SMS,
                packageName = "sms",
                sender = "95533",
                content = "【建设银行】您尾号5678的储蓄卡账户1月1日18时15分快捷支付支出(美团)42.00元，活期余额980.20元。"
            )
        )
        assertNotNull(ccb)
        assertEquals(TransactionType.EXPENSE, ccb!!.type)
        assertEquals(4200L, ccb.amountCents)
        assertEquals("美团", ccb.merchant)
        assertEquals("5678", ccb.cardLast4)
    }

    @Test
    fun ignoreBankOtpAndMarketingSms() {
        val otp = parser.parse(
            RawCaptureInput(
                source = CaptureSource.BANK_SMS,
                packageName = "sms",
                sender = "95555",
                content = "【招商银行】验证码882910，您尾号1234卡正在支付28.50元，切勿泄露给他人。"
            )
        )
        assertNull(otp)

        val billNotice = parser.parse(
            RawCaptureInput(
                source = CaptureSource.BANK_SMS,
                packageName = "sms",
                sender = "95555",
                content = "【招商银行】您的信用卡本期账单已出，人民币3,450.00元，到期还款日20日。"
            )
        )
        assertNull(billNotice)
    }
}
