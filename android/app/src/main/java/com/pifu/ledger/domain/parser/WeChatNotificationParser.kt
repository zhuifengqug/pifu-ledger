package com.pifu.ledger.domain.parser

import com.pifu.ledger.domain.model.CaptureSource
import com.pifu.ledger.domain.model.RawCaptureInput
import com.pifu.ledger.domain.model.TransactionType

/**
 * Parses WeChat Pay notifications (com.tencent.mm) including bi-directional internal transfers
 * (WeChat Balance <-> Lingqiantong / Bank Card) without requiring Accessibility or Root.
 */
class WeChatNotificationParser : BillParser {

    companion object {
        const val WECHAT_PACKAGE = "com.tencent.mm"

        private val amountPatterns = listOf(
            Regex("(?:支付金额|付款金额|扣费金额|消费金额|实付金额|退款金额|收款金额|转账金额|到账金额|转入金额|转出金额|提现金额)[:：\\s]*(?:人民币|¥|￥)?\\s*([\\d,]+(?:\\.\\d{1,2})?)\\s*元?"),
            Regex("(?:已支付|已付款|付款|支付|扣费|消费|收款到账|到账|收款|退还|退款|转入|转出|提现)\\s*(?:人民币|¥|￥)?\\s*([\\d,]+(?:\\.\\d{1,2})?)\\s*元?"),
            Regex("[¥￥]\\s*([\\d,]+(?:\\.\\d{1,2})?)"),
            Regex("([\\d,]+\\.\\d{2})\\s*元")
        )

        private val merchantPatterns = listOf(
            Regex("向[「\\[\"“]?([^」\\]\"”\\s，,。：:]{1,30})[」\\]\"”]?付款"),
            Regex("收款方[:：\\s]*([^\\n，,。]{1,30})"),
            Regex("商户(?:名称)?[:：\\s]*([^\\n，,。]{1,30})"),
            Regex("在[「\\[\"“]?([^」\\]\"”\\s，,。]{1,30})[」\\]\"”]?消费")
        )

        private val txIdPattern = Regex("(?:交易单号|商户单号|订单号)[:：\\s]*([A-Za-z0-9_-]{8,40})")
    }

    override fun supports(input: RawCaptureInput): Boolean {
        return input.source == CaptureSource.WECHAT_NOTIFICATION || input.packageName == WECHAT_PACKAGE
    }

    override fun parse(input: RawCaptureInput): ParsedBill? {
        val full = "${input.title}\n${input.content}".trim()
        if (full.isBlank()) return null

        val isWeChatPayRelated = input.title.contains("微信支付") ||
            input.title.contains("微信收款") ||
            input.title.contains("理财通") ||
            input.content.contains("微信支付") ||
            input.content.contains("支付凭证") ||
            input.content.contains("收款到账") ||
            input.content.contains("扣费凭证") ||
            input.content.contains("零钱通") ||
            input.content.contains("零钱提现") ||
            input.content.contains("退款到账") ||
            input.content.contains("转账退还") ||
            input.content.contains("理财通")

        if (!isWeChatPayRelated || ParserUtils.isNoiseMessage(full)) return null

        val amountCents = ParserUtils.extractAmountCents(full, amountPatterns) ?: return null

        val isRefund = full.contains("退款") || full.contains("退还") || full.contains("退回")
        val isWealthYield = (full.contains("零钱通") || full.contains("理财通")) &&
            (full.contains("收益") || full.contains("分红"))
        val isFundBuy = (full.contains("理财通") || full.contains("基金")) &&
            (full.contains("买入") || full.contains("申购") || full.contains("定投"))
        val isFundRedeem = (full.contains("理财通") || full.contains("基金")) &&
            (full.contains("赎回") || full.contains("卖出") || full.contains("取出"))
        val isLingqiantongIn = full.contains("零钱通转入") || full.contains("转入零钱通")
        val isLingqiantongOut = full.contains("零钱通转出") || full.contains("转出零钱通")
        val isWithdraw = full.contains("零钱提现")
        val isRecharge = full.contains("零钱充值")
        val isCreditRepay = full.contains("信用卡还款")
        val isTransfer = !isWealthYield && (
            isFundBuy || isFundRedeem || isLingqiantongIn || isLingqiantongOut ||
                isWithdraw || isRecharge || isCreditRepay
            )

        val isIncome = !isTransfer && (
            isWealthYield ||
                isRefund ||
                full.contains("收款到账") ||
                full.contains("二维码收款") ||
                full.contains("已收钱") ||
                full.contains("到账通知")
            )

        val type = when {
            isTransfer -> TransactionType.TRANSFER
            isIncome -> TransactionType.INCOME
            else -> TransactionType.EXPENSE
        }

        val cardLast4 = ParserUtils.extractCardLast4(full)
        val (accountHint, targetAccountHint) = when {
            isWealthYield -> (if (full.contains("零钱通")) "零钱通" else "基金账户") to null
            isFundBuy -> (if (cardLast4 != null) "银行卡($cardLast4)" else null) to "基金账户"
            isFundRedeem -> "基金账户" to (if (cardLast4 != null) "银行卡($cardLast4)" else "微信零钱")
            isLingqiantongIn -> (if (cardLast4 != null) "银行卡($cardLast4)" else "微信零钱") to "零钱通"
            isLingqiantongOut -> "零钱通" to (if (cardLast4 != null) "银行卡($cardLast4)" else "微信零钱")
            isWithdraw -> "微信零钱" to (if (cardLast4 != null) "银行卡($cardLast4)" else "银行卡")
            isRecharge -> (if (cardLast4 != null) "银行卡($cardLast4)" else "银行卡") to "微信零钱"
            isCreditRepay -> "微信零钱" to (if (cardLast4 != null) "银行卡($cardLast4)" else "信用卡")
            else -> {
                // Only set explicit accountHint when notification actually names the funding channel;
                // otherwise leave null so RuleEngine applies the user's configured WeChat default account!
                val explicit = when {
                    cardLast4 != null -> "银行卡($cardLast4)"
                    full.contains("零钱通") -> "零钱通"
                    full.contains("零钱") -> "微信零钱"
                    else -> null
                }
                explicit to null
            }
        }

        val merchant = merchantPatterns.firstNotNullOfOrNull { it.find(full)?.groupValues?.getOrNull(1) }
            ?.let { ParserUtils.cleanMerchant(it, "微信消费") }
            ?: when {
                isWealthYield -> if (full.contains("零钱通")) "零钱通收益" else "理财通收益"
                isFundBuy -> "基金/理财通买入"
                isFundRedeem -> "基金/理财通赎回"
                isRefund -> "微信退款"
                isLingqiantongIn -> "转入零钱通"
                isLingqiantongOut -> "零钱通转出"
                isWithdraw -> "微信零钱提现"
                isRecharge -> "微信零钱充值"
                isCreditRepay -> "微信还信用卡"
                isIncome -> "微信收款"
                full.contains("乘车") || full.contains("地铁") || full.contains("公交") -> "微信出行扣费"
                else -> "微信支付"
            }

        return ParsedBill(
            type = type,
            amountCents = amountCents,
            occurredAt = input.receivedAt,
            merchant = merchant,
            source = CaptureSource.WECHAT_NOTIFICATION,
            externalTxId = txIdPattern.find(full)?.groupValues?.getOrNull(1),
            cardLast4 = cardLast4,
            accountHint = accountHint,
            targetAccountHint = targetAccountHint,
            isRefund = isRefund,
            parseConfidence = if (merchant != "微信支付") 0.92f else 0.85f,
            note = if (isRefund) "自动识别微信退款/退还" else ""
        )
    }
}
