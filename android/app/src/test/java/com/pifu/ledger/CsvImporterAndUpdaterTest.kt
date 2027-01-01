package com.pifu.ledger

import com.pifu.ledger.domain.model.TransactionType
import com.pifu.ledger.domain.parser.BillCsvImporter
import com.pifu.ledger.ui.screens.evaluateExpressionToCents
import com.pifu.ledger.update.AppUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class CsvImporterAndUpdaterTest {

    @Test
    fun parseWeChatUtf8CsvBill() {
        val csv = """
            微信支付账单明细
            微信昵称：[测试]
            ----------------------微信支付账单明细列表--------------------
            交易时间,交易类型,交易对方,商品,收/支,金额(元),支付方式,当前状态,交易单号,商户单号,备注
            2027-01-01 12:10:00,商户消费,瑞幸咖啡,生椰拿铁,支出,¥18.90,零钱,支付成功,4200001111,M1,/
            2027-01-01 14:20:00,转入零钱通,零钱通,/,/,¥500.00,零钱,支付成功,4200002222,M2,/
            2027-01-01 15:00:00,商户消费,退款商户,商品退款,收入,¥18.90,零钱,已全额退款,4200003333,M3,/
        """.trimIndent()

        val result = BillCsvImporter.parseCsvBytes(csv.toByteArray(Charsets.UTF_8))
        assertEquals("微信账单 CSV", result.detectedFormat)
        assertEquals(3, result.bills.size)
        assertEquals(TransactionType.EXPENSE, result.bills[0].type)
        assertEquals(1890L, result.bills[0].amountCents)
        assertEquals("瑞幸咖啡", result.bills[0].merchant)
        assertEquals("4200001111", result.bills[0].externalTxId)

        assertEquals(TransactionType.TRANSFER, result.bills[1].type)
        assertEquals("零钱通", result.bills[1].targetAccountHint)

        assertTrue(result.bills[2].isRefund)
    }

    @Test
    fun parseAlipayGbkCsvBillAndSkipClosedRows() {
        val csv = """
            支付宝交易明细列表
            交易时间,交易分类,交易对方,对方账号,商品说明,收/支,金额,收/付款方式,交易状态,交易订单号
            2027-01-01 18:30:00,餐饮美食,美团外卖,mt@ali,晚饭,支出,32.50,花呗,交易成功,20270101001
            2027-01-01 19:00:00,信用借还,花呗,hb@ali,花呗还款,不计收支,500.00,支付宝余额,还款成功,20270101002
            2027-01-01 19:10:00,购物,取消订单,x@ali,未付款,支出,99.00,支付宝,交易关闭,20270101003
        """.trimIndent()

        val gbkBytes = csv.toByteArray(Charset.forName("GB18030"))
        val result = BillCsvImporter.parseCsvBytes(gbkBytes)
        assertEquals("支付宝账单 CSV", result.detectedFormat)
        assertEquals(2, result.bills.size)
        assertEquals(1, result.skippedRows)
        assertEquals("花呗", result.bills[0].accountHint)
        assertEquals(TransactionType.TRANSFER, result.bills[1].type)
        assertEquals("花呗", result.bills[1].targetAccountHint)
    }

    @Test
    fun semanticVersionComparisonWorks() {
        assertTrue(AppUpdater.isNewerVersion("0.2.1", "0.2.0"))
        assertTrue(AppUpdater.isNewerVersion("v0.3.0", "0.2.9"))
        assertTrue(AppUpdater.isNewerVersion("1.0.0", "0.9.9"))
        assertFalse(AppUpdater.isNewerVersion("0.2.0", "0.2.0"))
        assertFalse(AppUpdater.isNewerVersion("0.1.9", "0.2.0"))
    }

    @Test
    fun calculatorKeypadExpressionEvaluation() {
        assertEquals(4050L, evaluateExpressionToCents("28.5+12"))
        assertEquals(8150L, evaluateExpressionToCents("100-18.5"))
        assertEquals(1890L, evaluateExpressionToCents("18.90"))
    }
}
