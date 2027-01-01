package com.pifu.ledger.ai

/**
 * Strips sensitive personal numbers (bank card numbers, phone numbers, ID numbers, balances)
 * before sending any bill snippet or summary to an external AI API.
 */
object PrivacySanitizer {
    private val fullCardPattern = Regex("(?<!\\d)\\d{12,19}(?!\\d)")
    private val phonePattern = Regex("(?<!\\d)1[3-9]\\d{9}(?!\\d)")
    private val idCardPattern = Regex("(?<!\\d)\\d{17}[\\dXx](?!\\d)")
    private val balanceClausePattern = Regex("(?:活期|可用|当前|账户)?余额(?:为)?(?:人民币|RMB|¥|￥)?\\s*[\\d,]+(?:\\.\\d{1,2})?\\s*元?")

    fun sanitizeText(raw: String): String {
        var text = raw.trim()
        text = balanceClausePattern.replace(text, "余额[已脱敏]")
        text = idCardPattern.replace(text, "[证件号已脱敏]")
        text = fullCardPattern.replace(text) { m -> "****${m.value.takeLast(4)}" }
        text = phonePattern.replace(text) { m -> "${m.value.take(3)}****${m.value.takeLast(4)}" }
        return text
    }
}
