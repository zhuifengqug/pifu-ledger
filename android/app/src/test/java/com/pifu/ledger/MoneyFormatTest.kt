package com.pifu.ledger

import com.pifu.ledger.domain.model.MoneyFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyFormatTest {
    @Test
    fun parseVariousChineseMoneyFormats() {
        assertEquals(2850L, MoneyFormat.parseToCents("¥28.50"))
        assertEquals(123456L, MoneyFormat.parseToCents("人民币 1,234.56元"))
        assertEquals(10000L, MoneyFormat.parseToCents("100"))
        assertEquals(90L, MoneyFormat.parseToCents("0.9"))
        assertEquals(-1800L, MoneyFormat.parseToCents("-18.00"))
        assertNull(MoneyFormat.parseToCents(""))
        assertNull(MoneyFormat.parseToCents("abc"))
        assertNull(MoneyFormat.parseToCents("12.345"))
    }

    @Test
    fun formatYuanCorrectly() {
        assertEquals("¥28.50", MoneyFormat.formatYuan(2850L))
        assertEquals("¥1,234.56", MoneyFormat.formatYuan(123456L))
        assertEquals("-¥9.90", MoneyFormat.formatYuan(-990L))
        assertEquals("+¥50.00", MoneyFormat.formatYuan(5000L, signed = true))
    }
}
