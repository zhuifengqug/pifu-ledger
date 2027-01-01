package com.pifu.ledger.domain.parser

import com.pifu.ledger.domain.model.CaptureSource
import com.pifu.ledger.domain.model.MoneyFormat
import com.pifu.ledger.domain.model.TransactionType
import java.nio.charset.Charset
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class CsvImportParseResult(
    val detectedFormat: String,
    val bills: List<ParsedBill>,
    val skippedRows: Int
)

/**
 * Pure Kotlin parser for official WeChat Pay & Alipay CSV export files.
 * Auto-detects UTF-8 vs GBK/GB18030 encoding and locates the real header row dynamically
 * so format preamble changes never break imports.
 */
object BillCsvImporter {
    private val dateFormatters = listOf(
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-M-d H:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy/M/d H:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
        DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm")
    )

    fun decodeBytes(raw: ByteArray): String {
        val utf8 = raw.toString(Charsets.UTF_8).removePrefix("\uFEFF")
        // If UTF-8 decoding produces replacement chars or lacks Chinese header hints, try GB18030/GBK
        if (!utf8.contains('\uFFFD') && (utf8.contains("交易时间") || utf8.contains("金额"))) {
            return utf8
        }
        return runCatching {
            String(raw, Charset.forName("GB18030")).removePrefix("\uFEFF")
        }.getOrElse { utf8 }
    }

    fun parseCsvBytes(raw: ByteArray, zone: ZoneId = ZoneId.systemDefault()): CsvImportParseResult {
        val text = decodeBytes(raw)
        val lines = text.lineSequence().map { it.trimEnd('\r') }.toList()
        val headerIndex = lines.indexOfFirst { line ->
            line.contains("交易时间") && (line.contains("金额") || line.contains("收/支"))
        }
        if (headerIndex < 0) {
            return CsvImportParseResult("未知格式", emptyList(), lines.size)
        }

        val headers = splitCsvLine(lines[headerIndex]).map { it.trim() }
        val isWeChat = lines.take(headerIndex + 1).any { it.contains("微信支付") } ||
            headers.any { it.contains("金额(元)") }
        val isAlipay = lines.take(headerIndex + 1).any { it.contains("支付宝") } ||
            headers.any { it.contains("商品说明") || it.contains("收/付款方式") }

        val formatLabel = when {
            isWeChat -> "微信账单 CSV"
            isAlipay -> "支付宝账单 CSV"
            else -> "通用 CSV"
        }

        fun colIdx(vararg names: String): Int =
            headers.indexOfFirst { h -> names.any { h.contains(it, ignoreCase = true) } }

        val idxTime = colIdx("交易时间")
        val idxDirection = colIdx("收/支", "收支")
        val idxCounterparty = colIdx("交易对方")
        val idxGoods = colIdx("商品说明", "商品")
        val idxAmount = colIdx("金额")
        val idxPayMethod = colIdx("支付方式", "收/付款方式")
        val idxStatus = colIdx("当前状态", "交易状态")
        val idxTxId = colIdx("交易单号", "交易订单号")
        val idxTypeText = colIdx("交易类型", "交易分类")

        val bills = mutableListOf<ParsedBill>()
        var skipped = 0

        for (i in (headerIndex + 1) until lines.size) {
            val line = lines[i].trim()
            if (line.isBlank() || line.startsWith("---")) continue
            val cols = splitCsvLine(line)
            if (idxTime !in cols.indices || idxAmount !in cols.indices) {
                skipped++
                continue
            }

            val status = cols.getOrNull(idxStatus)?.trim().orEmpty()
            if (status.contains("关闭") || status.contains("失败") || status.contains("已撤销")) {
                skipped++
                continue
            }

            val occurredAt = parseTimeMs(cols[idxTime].trim(), zone)
            val amountCents = MoneyFormat.parseToCents(cols[idxAmount].trim())
            if (occurredAt == null || amountCents == null || amountCents <= 0L) {
                skipped++
                continue
            }

            val direction = cols.getOrNull(idxDirection)?.trim().orEmpty()
            val counterparty = cols.getOrNull(idxCounterparty)?.trim().orEmpty()
            val goods = cols.getOrNull(idxGoods)?.trim().orEmpty()
            val payMethod = cols.getOrNull(idxPayMethod)?.trim().orEmpty()
            val typeText = cols.getOrNull(idxTypeText)?.trim().orEmpty()
            val txId = cols.getOrNull(idxTxId)?.trim()?.takeIf { it.isNotBlank() && it != "/" }

            val combined = "$typeText $counterparty $goods $status $payMethod"
            val isRefund = status.contains("退款") || typeText.contains("退款") || goods.contains("退款")
            val isHuabeiRepay = combined.contains("花呗还款") || combined.contains("还款-花呗")
            val isNeutral = direction == "/" || direction.contains("不计收支") || direction.contains("其他") ||
                isHuabeiRepay || combined.contains("零钱通") || combined.contains("余额宝") ||
                combined.contains("提现") || combined.contains("信用卡还款")

            val type = when {
                isRefund -> TransactionType.INCOME
                isNeutral -> TransactionType.TRANSFER
                direction.contains("收入") -> TransactionType.INCOME
                direction.contains("支出") -> TransactionType.EXPENSE
                else -> TransactionType.EXPENSE
            }

            val merchant = when {
                counterparty.isNotBlank() && counterparty != "/" -> counterparty
                goods.isNotBlank() && goods != "/" -> goods
                else -> typeText.ifBlank { formatLabel }
            }.take(36)

            val cardLast4 = ParserUtils.extractCardLast4(payMethod)
            val accountHint = when {
                cardLast4 != null -> "银行卡($cardLast4)"
                payMethod.contains("花呗") -> "花呗"
                payMethod.contains("余额宝") -> "余额宝"
                payMethod.contains("零钱通") -> "零钱通"
                payMethod.contains("零钱") -> "微信零钱"
                isWeChat -> "微信零钱"
                isAlipay -> "支付宝"
                else -> payMethod.ifBlank { null }
            }

            val targetAccountHint = when {
                isHuabeiRepay -> "花呗"
                combined.contains("转入零钱通") -> "零钱通"
                combined.contains("转入余额宝") -> "余额宝"
                else -> null
            }

            bills += ParsedBill(
                type = type,
                amountCents = amountCents,
                occurredAt = occurredAt,
                merchant = merchant,
                source = CaptureSource.IMPORT,
                externalTxId = txId,
                cardLast4 = cardLast4,
                accountHint = accountHint,
                targetAccountHint = targetAccountHint,
                isRefund = isRefund,
                parseConfidence = 0.90f,
                note = listOf(goods.takeIf { it.isNotBlank() && it != "/" && it != merchant }, formatLabel)
                    .filterNotNull()
                    .joinToString(" · ")
            )
        }

        return CsvImportParseResult(formatLabel, bills, skipped)
    }

    private fun parseTimeMs(raw: String, zone: ZoneId): Long? {
        for (fmt in dateFormatters) {
            val parsed = runCatching {
                LocalDateTime.parse(raw, fmt).atZone(zone).toInstant().toEpochMilli()
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    internal fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == ',' && !inQuotes -> {
                    result += sb.toString()
                    sb.clear()
                }
                else -> sb.append(c)
            }
            i++
        }
        result += sb.toString()
        return result
    }
}
