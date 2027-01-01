package com.pifu.ledger.domain.parser

import com.pifu.ledger.domain.model.CaptureSource
import com.pifu.ledger.domain.model.RawCaptureInput
import com.pifu.ledger.domain.model.TransactionType

/**
 * Parses Chinese bank transaction SMS & bank app push notifications (CMB, CCB, ICBC, ABC, BOC,
 * BOCOM, PSBC, CITIC, CIB, SPDB, CGB, PingAn, CMBC, CEB, UnionPay, etc.).
 */
class BankSmsParser : BillParser {

    companion object {
        val BANK_APP_PACKAGES = setOf(
            "com.unionpay",                // 云闪付
            "cmb.pb",                      // 招商银行
            "com.cmbchina.ccd.pluto.cmbActivity", // 掌上生活
            "com.icbc",                    // 工商银行
            "com.chinamworld.main",        // 建设银行
            "com.android.bankabc",         // 农业银行
            "com.chinamworld.bocmbci",     // 中国银行
            "com.bankcomm.Bankcomm",       // 交通银行
            "com.yitong.mbank.psbc",       // 邮储银行
            "com.ecitic.bank.mobile",      // 中信银行
            "com.cib.cibmb",               // 兴业银行
            "cn.com.spdb.mobilebank.per",  // 浦发银行
            "com.cgbchina.xpt",            // 广发银行
            "com.pingan.paces.ccms"        // 平安口袋银行
        )

        private val knownBanks = listOf(
            "招商银行", "建设银行", "工商银行", "中国工商银行", "农业银行", "中国农业银行",
            "中国银行", "交通银行", "邮储银行", "邮政储蓄银行", "中信银行", "兴业银行",
            "浦发银行", "广发银行", "平安银行", "民生银行", "光大银行", "华夏银行",
            "北京银行", "上海银行", "江苏银行", "宁波银行", "云闪付"
        )

        private val bankTagPattern = Regex("【([^】]{2,16})】")

        private val amountPatterns = listOf(
            // e.g. 消费人民币28.50元 / 支出(财付通)35.60元 / 存入人民币8000.00元 / 交易人民币-18.00
            Regex("(?:消费|支出|扣款|扣费|支取|付款|刷卡|转出|代付|快捷支付|网上支付|入账|存入|转入|收款|代发|工资|退款|退货|退回|银联入账|交易)(?:\\([^)]{1,20}\\))?(?:金额)?(?:为)?(?:人民币|RMB|CNY|¥|￥)?\\s*[+-]?([\\d,]+(?:\\.\\d{1,2})?)\\s*元?"),
            Regex("(?:人民币|RMB|CNY)[\\s:：]*[+-]?([\\d,]+(?:\\.\\d{1,2})?)\\s*元?"),
            Regex("[¥￥]\\s*([\\d,]+(?:\\.\\d{1,2})?)"),
            Regex("([\\d,]+\\.\\d{2})\\s*元")
        )

        private val merchantPatterns = listOf(
            Regex("(?:支出|消费|支付|入账)\\(([^)]{1,24})\\)"),
            Regex("在([^\\s，,。]{1,24}?)(?:消费|刷卡|支付|交易)"),
            Regex("商户[:：\\s]*([^\\s，,。]{1,24})"),
            Regex("附言[:：\\s]*([^\\s，,。]{1,24})")
        )

        private val expenseKeywords = listOf(
            "消费", "支出", "扣款", "扣费", "支取", "付款", "刷卡", "快捷支付", "网上支付",
            "扫码支付", "财付通", "支付宝", "美团", "银联消费", "取款", "代扣", "交易人民币-"
        )

        private val incomeKeywords = listOf(
            "收入", "入账", "存入", "工资", "代发", "收款", "转入", "退款", "退货", "退回", "结息", "分红", "交易人民币+"
        )

        private val transferKeywords = listOf(
            "本人账户", "信用卡还款", "自动还款", "归还信用卡", "预约还款", "内部转账", "跨行本人"
        )
    }

    override fun supports(input: RawCaptureInput): Boolean {
        return input.source == CaptureSource.BANK_SMS ||
            input.source == CaptureSource.BANK_APP_NOTIFICATION ||
            input.packageName in BANK_APP_PACKAGES
    }

    override fun parse(input: RawCaptureInput): ParsedBill? {
        val full = "${input.title}\n${input.content}".trim()
        if (full.isBlank() || ParserUtils.isNoiseMessage(full)) return null

        val bankName = detectBankName(full, input.sender)
        val hasBankCue = bankName != null ||
            full.contains("尾号") ||
            full.contains("借记卡") ||
            full.contains("储蓄卡") ||
            full.contains("信用卡") ||
            input.packageName in BANK_APP_PACKAGES

        if (!hasBankCue) return null

        // Strip balance clause before primary amount extraction so we never confuse balance with transaction amount
        val textWithoutBalance = full.replace(
            Regex("(?:活期|可用|当前|账户)?余额(?:为)?(?:人民币|RMB|¥|￥)?\\s*[\\d,]+(?:\\.\\d{1,2})?\\s*元?"),
            ""
        )

        val amountCents = ParserUtils.extractAmountCents(textWithoutBalance, amountPatterns) ?: return null
        val balanceCents = ParserUtils.extractBalanceCents(full)
        val cardLast4 = ParserUtils.extractCardLast4(full)

        val isRefund = full.contains("退款") || full.contains("退货") || full.contains("退回")
        val isTransfer = transferKeywords.any { full.contains(it) }
        val isExpense = expenseKeywords.any { textWithoutBalance.contains(it) }
        val isIncome = incomeKeywords.any { textWithoutBalance.contains(it) }

        if (!isTransfer && !isExpense && !isIncome) return null

        val type = when {
            isTransfer -> TransactionType.TRANSFER
            isRefund -> TransactionType.INCOME
            // Notice: "工资入账" or "存入" wins over generic mentions; "支出" wins over "余额"
            isIncome && !isExpense -> TransactionType.INCOME
            isExpense -> TransactionType.EXPENSE
            else -> TransactionType.INCOME
        }

        val extractedMerchant = merchantPatterns.firstNotNullOfOrNull {
            it.find(textWithoutBalance)?.groupValues?.getOrNull(1)
        }?.let { ParserUtils.cleanMerchant(it, "") }.orEmpty()

        val merchant = when {
            extractedMerchant.isNotBlank() -> extractedMerchant
            full.contains("工资") || full.contains("代发") -> "工资入账"
            full.contains("财付通") || full.contains("微信") -> "微信快捷支付"
            full.contains("支付宝") -> "支付宝快捷支付"
            isRefund -> "${bankName ?: "银行卡"}退款"
            isTransfer -> "${bankName ?: "银行卡"}还款/互转"
            type == TransactionType.INCOME -> "${bankName ?: "银行卡"}入账"
            else -> "${bankName ?: "银行卡"}消费"
        }

        val isCredit = full.contains("信用卡") || full.contains("贷记卡")
        val normalizedBank = bankName?.removePrefix("中国") ?: "银行卡"
        val accountHint = buildString {
            append(normalizedBank)
            append(if (isCredit) "信用卡" else "储蓄卡")
            if (cardLast4 != null) append("($cardLast4)")
        }

        val source = if (input.packageName in BANK_APP_PACKAGES) {
            CaptureSource.BANK_APP_NOTIFICATION
        } else {
            CaptureSource.BANK_SMS
        }

        return ParsedBill(
            type = type,
            amountCents = amountCents,
            occurredAt = input.receivedAt,
            merchant = merchant,
            source = source,
            cardLast4 = cardLast4,
            bankName = normalizedBank,
            accountHint = accountHint,
            isRefund = isRefund,
            balanceAfterCents = balanceCents,
            parseConfidence = if (cardLast4 != null) 0.90f else 0.78f,
            note = balanceCents?.let { "交易后余额 ¥${com.pifu.ledger.domain.model.MoneyFormat.formatPlainDecimal(it)}" } ?: ""
        )
    }

    private fun detectBankName(fullText: String, sender: String): String? {
        val tag = bankTagPattern.find(fullText)?.groupValues?.getOrNull(1)
        if (tag != null) {
            knownBanks.firstOrNull { tag.contains(it) }?.let { return it }
            if (tag.contains("银行")) return tag
        }
        knownBanks.firstOrNull { fullText.contains(it) }?.let { return it }
        return when {
            sender.startsWith("95555") -> "招商银行"
            sender.startsWith("95533") -> "建设银行"
            sender.startsWith("95588") -> "工商银行"
            sender.startsWith("95599") -> "农业银行"
            sender.startsWith("95566") -> "中国银行"
            sender.startsWith("95559") -> "交通银行"
            sender.startsWith("95580") -> "邮储银行"
            sender.startsWith("95558") -> "中信银行"
            sender.startsWith("95561") -> "兴业银行"
            sender.startsWith("95528") -> "浦发银行"
            sender.startsWith("95508") -> "广发银行"
            sender.startsWith("95511") -> "平安银行"
            else -> null
        }
    }
}
