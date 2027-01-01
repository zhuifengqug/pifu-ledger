package com.pifu.ledger.domain.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat

/**
 * Exact integer-cent money helpers. Never use floating-point arithmetic for ledger sums.
 */
object MoneyFormat {
    private val displayFormat = DecimalFormat("#,##0.00")

    fun parseToCents(raw: String): Long? {
        val cleaned = raw
            .trim()
            .replace("人民币", "")
            .replace("RMB", "", ignoreCase = true)
            .replace("CNY", "", ignoreCase = true)
            .replace("¥", "")
            .replace("￥", "")
            .replace("元", "")
            .replace(",", "")
            .replace(" ", "")
            .trim()

        if (cleaned.isEmpty()) return null
        if (!cleaned.matches(Regex("^[+-]?\\d+(\\.\\d{1,2})?$"))) return null

        return try {
            val bd = BigDecimal(cleaned).movePointRight(2)
            bd.setScale(0, RoundingMode.HALF_UP).longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun formatYuan(cents: Long, withSymbol: Boolean = true, signed: Boolean = false): String {
        val absCents = kotlin.math.abs(cents)
        val yuan = BigDecimal(absCents).movePointLeft(2)
        val formatted = displayFormat.format(yuan)
        val sign = when {
            cents < 0 -> "-"
            signed && cents > 0 -> "+"
            else -> ""
        }
        return if (withSymbol) "${sign}¥$formatted" else "${sign}$formatted"
    }

    fun formatPlainDecimal(cents: Long): String {
        return BigDecimal(cents).movePointLeft(2).setScale(2, RoundingMode.HALF_UP).toPlainString()
    }
}
