package com.pifu.ledger.domain.parser

import com.pifu.ledger.domain.model.CaptureSource
import com.pifu.ledger.domain.model.MoneyFormat
import com.pifu.ledger.domain.model.RawCaptureInput
import com.pifu.ledger.domain.model.TransactionType

data class ParsedBill(
    val type: TransactionType,
    val amountCents: Long,
    val occurredAt: Long,
    val merchant: String,
    val source: CaptureSource,
    val externalTxId: String? = null,
    val cardLast4: String? = null,
    val bankName: String? = null,
    val accountHint: String? = null,
    val targetAccountHint: String? = null,
    val isRefund: Boolean = false,
    val balanceAfterCents: Long? = null,
    val parseConfidence: Float = 0.9f,
    val note: String = ""
)

interface BillParser {
    fun supports(input: RawCaptureInput): Boolean
    fun parse(input: RawCaptureInput): ParsedBill?
}

internal object ParserUtils {
    private val spamKeywords = listOf(
        "验证码", "校验码", "动态码", "动态密码", "确认码", "登录密码", "切勿泄露",
        "取件码", "快递", "已签收", "积分即将过期", "最高可借", "授信额度", "立即申请",
        "还款提醒", "到期还款日", "账单已出", "本期账单", "最低还款", "分期优惠",
        "优惠券", "抽奖", "免费领", "立减券", "点击退订", "回TD", "拒收请回复",
        "余额不足", "交易失败", "扣款失败", "支付失败"
    )

    private val cardLast4Patterns = listOf(
        Regex("尾号(?:为)?(\\d{4})"),
        Regex("账户\\*?(\\d{4})"),
        Regex("卡号\\*?(\\d{4})"),
        Regex("借记卡\\(?(\\d{4})\\)?"),
        Regex("储蓄卡\\(?(\\d{4})\\)?"),
        Regex("信用卡\\(?(\\d{4})\\)?"),
        Regex("尾数(\\d{4})")
    )

    private val balancePattern = Regex("(?:活期|可用|当前|账户)?余额(?:为)?(?:人民币|RMB|¥|￥)?\\s*([\\d,]+(?:\\.\\d{1,2})?)\\s*元?")

    fun isNoiseMessage(text: String): Boolean {
        return spamKeywords.any { text.contains(it, ignoreCase = true) }
    }

    fun extractCardLast4(text: String): String? {
        for (regex in cardLast4Patterns) {
            val match = regex.find(text)
            if (match != null) return match.groupValues[1]
        }
        return null
    }

    fun extractBalanceCents(text: String): Long? {
        val m = balancePattern.find(text) ?: return null
        return MoneyFormat.parseToCents(m.groupValues[1])
    }

    fun extractAmountCents(text: String, patterns: List<Regex>): Long? {
        for (regex in patterns) {
            val match = regex.find(text) ?: continue
            val candidate = match.groupValues.lastOrNull { it.isNotBlank() } ?: continue
            val cents = MoneyFormat.parseToCents(candidate)
            if (cents != null && cents > 0L) return cents
        }
        return null
    }

    fun cleanMerchant(raw: String, fallback: String): String {
        val cleaned = raw
            .replace(Regex("[\\[\\]【】()（）]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return if (cleaned.isBlank() || cleaned.length > 40) fallback else cleaned
    }
}
