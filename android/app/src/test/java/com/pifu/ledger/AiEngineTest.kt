package com.pifu.ledger

import com.pifu.ledger.ai.AiLedgerClient
import com.pifu.ledger.ai.PrivacySanitizer
import com.pifu.ledger.ai.ScreenshotOcrHelper
import com.pifu.ledger.data.local.DefaultSeedData
import com.pifu.ledger.data.local.toDomain
import com.pifu.ledger.domain.model.CaptureSource
import com.pifu.ledger.domain.model.TransactionType
import com.pifu.ledger.domain.parser.ParsedBill
import com.pifu.ledger.domain.rules.RuleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiEngineTest {

    @Test
    fun privacySanitizerMasksCardPhoneIdAndBalance() {
        val raw = "【招商银行】卡号6225880123456789消费28.50元，余额12,345.67元，联系13812345678"
        val safe = PrivacySanitizer.sanitizeText(raw)
        assertFalse(safe.contains("6225880123456789"))
        assertTrue(safe.contains("****6789"))
        assertFalse(safe.contains("12,345.67"))
        assertFalse(safe.contains("13812345678"))
        assertTrue(safe.contains("138****5678"))
        assertTrue(safe.contains("28.50"))
    }

    @Test
    fun resolveChatEndpointHandlesAllFormats() {
        assertEquals("https://api-a6api.asia/v1/chat/completions", AiLedgerClient.resolveChatEndpoint("https://api-a6api.asia"))
        assertEquals("https://api-a6api.asia/v1/chat/completions", AiLedgerClient.resolveChatEndpoint("https://api-a6api.asia/v1/"))
        assertEquals("https://api-a6api.asia/v1/chat/completions", AiLedgerClient.resolveChatEndpoint("https://api-a6api.asia/v1/chat/completions"))
    }

    @Test
    fun extractJsonStripsThinkAndMarkdown() {
        val raw = """
            <think>让我思考一下这是美团外卖...</think>
            ```json
            {"merchant":"美团","category":"餐饮","confidence":0.95}
            ```
        """.trimIndent()
        val json = AiLedgerClient.extractJsonObject(raw)
        assertEquals("""{"merchant":"美团","category":"餐饮","confidence":0.95}""", json)
    }

    @Test
    fun offlineOcrFallbackParsesWeChatPaymentScreenshot() {
        val ocr = """
            支付成功
            霸王茶姬(大学城店)
            实付款 ¥18.00
            原价 ¥20.00
            付款方式 微信零钱
        """.trimIndent()
        val bill = ScreenshotOcrHelper.extractOfflineFallback(ocr)
        assertNotNull(bill)
        assertEquals("EXPENSE", bill!!.type)
        assertEquals("18.00", bill.amountYuan)
        assertEquals("霸王茶姬(大学城店)", bill.merchant)
        assertEquals("微信零钱", bill.accountHint)
    }

    @Test
    fun expandedDefaultRulesCoverEverydayMerchantsLocally() {
        val rules = DefaultSeedData.defaultRules().map { it.toDomain() }
        val accounts = DefaultSeedData.defaultAccounts().map { it.toDomain() }
        val engine = RuleEngine()

        assertTrue(rules.size >= 22)

        val cases = listOf(
            "北京三快在线科技有限公司" to "cat-food",
            "霸王茶姬" to "cat-food",
            "上海寻梦信息技术" to "cat-shopping",
            "哈啰骑行" to "cat-transport",
            "中国移动话费" to "cat-housing",
            "DeepSeek API" to "cat-study",
            "益丰大药房" to "cat-medical"
        )
        for ((merchant, expectedCat) in cases) {
            val res = engine.classify(
                bill = ParsedBill(TransactionType.EXPENSE, 1500L, 1000L, merchant, CaptureSource.WECHAT_NOTIFICATION),
                rawText = merchant,
                rules = rules,
                accounts = accounts,
                fallbackCategoryId = "cat-other-exp"
            )
            assertEquals("Failed for merchant=$merchant", expectedCat, res.categoryId)
        }
    }
}
