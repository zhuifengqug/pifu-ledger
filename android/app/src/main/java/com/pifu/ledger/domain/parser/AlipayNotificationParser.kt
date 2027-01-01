package com.pifu.ledger.domain.parser

import com.pifu.ledger.domain.model.CaptureSource
import com.pifu.ledger.domain.model.RawCaptureInput
import com.pifu.ledger.domain.model.TransactionType

/**
 * Parses Alipay notifications (com.eg.android.AlipayGphone), automatically pairing bi-directional
 * transfers such as Alipay -> Huabei repayment and Alipay <-> Yu'ebao.
 */
class AlipayNotificationParser : BillParser {

    companion object {
        const val ALIPAY_PACKAGE = "com.eg.android.AlipayGphone"

        private val amountPatterns = listOf(
            Regex("(?:你有一笔|有一笔|付款|支付|消费|收款|到账|退款|退回|转入|转出|还款|提现|扣款|收益|买入|申购|赎回|卖出|定投)\\s*(?:人民币|¥|￥)?\\s*([\\d,]+(?:\\.\\d{1,2})?)\\s*元?"),
            Regex("(?:金额|实付|支付金额|退款金额|还款金额|昨日收益|收益金额)[:：\\s]*(?:人民币|¥|￥)?\\s*([\\d,]+(?:\\.\\d{1,2})?)\\s*元?"),
            Regex("[¥￥]\\s*([\\d,]+(?:\\.\\d{1,2})?)"),
            Regex("([\\d,]+(?:\\.\\d{1,2})?)\\s*元(?:的)?(?:支出|付款|消费|收款|入账|退款|转入|转出|还款|收益|买入|赎回)")
        )

        private val merchantPatterns = listOf(
            Regex("向[「\\[\"“]?([^」\\]\"”\\s，,。：:]{1,30})[」\\]\"”]?付款"),
            Regex("在[「\\[\"“]?([^」\\]\"”\\s，,。：:]{1,30})[」\\]\"”]?(?:消费|付款|支付)"),
            Regex("来自[「\\[\"“]?([^」\\]\"”\\s，,。：:]{1,30})[」\\]\"”]?(?:的退款|转账|收款)"),
            Regex("商户[:：\\s]*([^\\n，,。]{1,30})")
        )

        private val txIdPattern = Regex("(?:订单号|交易号)[:：\\s]*([A-Za-z0-9_-]{8,40})")
    }

    override fun supports(input: RawCaptureInput): Boolean {
        return input.source == CaptureSource.ALIPAY_NOTIFICATION || input.packageName == ALIPAY_PACKAGE
    }

    override fun parse(input: RawCaptureInput): ParsedBill? {
        val full = "${input.title}\n${input.content}".trim()
        if (full.isBlank() || ParserUtils.isNoiseMessage(full)) return null

        val financialCue = listOf(
            "支出", "付款", "支付", "消费", "扣款", "花呗", "收款", "到账",
            "退款", "退回", "余额宝", "提现", "还款", "转账", "收益", "基金", "定投"
        ).any { full.contains(it) }
        if (!financialCue) return null

        val amountCents = ParserUtils.extractAmountCents(full, amountPatterns) ?: return null

        val isRefund = full.contains("退款") || full.contains("退回") || full.contains("退还")
        val isYuebaoYield = (full.contains("余额宝") || full.contains("基金") || full.contains("理财")) &&
            (full.contains("昨日收益") || full.contains("收益到账") || full.contains("分红"))
        val isFundBuy = (full.contains("基金") || full.contains("定投")) &&
            (full.contains("买入") || full.contains("申购") || full.contains("定投") || full.contains("扣款"))
        val isFundRedeem = full.contains("基金") && (full.contains("赎回") || full.contains("卖出"))
        val isHuabeiRepay = full.contains("花呗还款") || (full.contains("花呗") && full.contains("还款"))
        val isYuebaoIn = full.contains("余额宝转入") || full.contains("转入余额宝")
        val isYuebaoOut = full.contains("余额宝转出") || full.contains("转出到银行卡") || full.contains("余额宝提现")
        val isWithdraw = full.contains("提现到")
        val isCreditRepay = full.contains("信用卡还款")
        val isTransfer = !isYuebaoYield && (
            isFundBuy || isFundRedeem || isHuabeiRepay || isYuebaoIn ||
                isYuebaoOut || isWithdraw || isCreditRepay
            )

        val isIncome = !isTransfer && (
            isYuebaoYield ||
                isRefund ||
                full.contains("收款") ||
                full.contains("收到一笔转账") ||
                full.contains("收到转账") ||
                full.contains("入账") ||
                full.contains("到账")
            )

        val type = when {
            isTransfer -> TransactionType.TRANSFER
            isIncome -> TransactionType.INCOME
            else -> TransactionType.EXPENSE
        }

        val cardLast4 = ParserUtils.extractCardLast4(full)
        val (accountHint, targetAccountHint) = when {
            isYuebaoYield -> (if (full.contains("余额宝")) "余额宝" else "基金账户") to null
            isFundBuy -> {
                val from = when {
                    cardLast4 != null -> "银行卡($cardLast4)"
                    full.contains("余额宝") -> "余额宝"
                    else -> "支付宝"
                }
                from to "基金账户"
            }
            isFundRedeem -> "基金账户" to (if (cardLast4 != null) "银行卡($cardLast4)" else "支付宝")
            // Alipay / Bank Card -> Huabei repayment reduces Alipay balance AND reduces Huabei debt!
            isHuabeiRepay -> {
                val from = when {
                    cardLast4 != null -> "银行卡($cardLast4)"
                    full.contains("余额宝") -> "余额宝"
                    else -> "支付宝"
                }
                from to "花呗"
            }
            isYuebaoIn -> (if (cardLast4 != null) "银行卡($cardLast4)" else "支付宝") to "余额宝"
            isYuebaoOut -> "余额宝" to (if (cardLast4 != null) "银行卡($cardLast4)" else "支付宝")
            isWithdraw -> "支付宝" to (if (cardLast4 != null) "银行卡($cardLast4)" else "银行卡")
            isCreditRepay -> "支付宝" to (if (cardLast4 != null) "银行卡($cardLast4)" else "信用卡")
            else -> {
                // Only set explicit accountHint when notification actually names the funding channel;
                // otherwise leave null so RuleEngine applies the user's configured Alipay default account!
                val src = when {
                    cardLast4 != null -> "银行卡($cardLast4)"
                    full.contains("花呗") -> "花呗"
                    full.contains("余额宝") -> "余额宝"
                    full.contains("支付宝余额") || full.contains("账户余额") -> "支付宝"
                    else -> null
                }
                src to null
            }
        }

        val merchant = merchantPatterns.firstNotNullOfOrNull { it.find(full)?.groupValues?.getOrNull(1) }
            ?.let { ParserUtils.cleanMerchant(it, "支付宝消费") }
            ?: when {
                isYuebaoYield -> if (full.contains("余额宝")) "余额宝收益" else "基金分红/收益"
                isFundBuy -> "基金买入/定投"
                isFundRedeem -> "基金赎回到账"
                isRefund -> "支付宝退款"
                isHuabeiRepay -> "花呗还款"
                isYuebaoIn -> "转入余额宝"
                isYuebaoOut -> "余额宝转出"
                isWithdraw -> "支付宝提现"
                isCreditRepay -> "支付宝还信用卡"
                isIncome -> "支付宝收款"
                full.contains("花呗") -> "花呗消费"
                else -> "支付宝支付"
            }

        return ParsedBill(
            type = type,
            amountCents = amountCents,
            occurredAt = input.receivedAt,
            merchant = merchant,
            source = CaptureSource.ALIPAY_NOTIFICATION,
            externalTxId = txIdPattern.find(full)?.groupValues?.getOrNull(1),
            cardLast4 = cardLast4,
            accountHint = accountHint,
            targetAccountHint = targetAccountHint,
            isRefund = isRefund,
            parseConfidence = if (merchant != "支付宝支付") 0.92f else 0.85f,
            note = if (isRefund) "自动识别支付宝退款" else ""
        )
    }
}
