package com.pifu.ledger.domain.parser

import com.pifu.ledger.domain.model.RawCaptureInput

class CompositeBillParser(
    private val parsers: List<BillParser> = listOf(
        WeChatNotificationParser(),
        AlipayNotificationParser(),
        BankSmsParser()
    )
) {
    fun parse(input: RawCaptureInput): ParsedBill? {
        for (parser in parsers) {
            if (parser.supports(input)) {
                val parsed = parser.parse(input)
                if (parsed != null) return parsed
            }
        }
        return null
    }
}
