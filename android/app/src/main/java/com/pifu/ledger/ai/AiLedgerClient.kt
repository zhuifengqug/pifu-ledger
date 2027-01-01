package com.pifu.ledger.ai

import com.pifu.ledger.domain.model.MoneyFormat
import com.pifu.ledger.domain.model.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

data class AiConfig(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val autoClassifyFallback: Boolean
) {
    val isReady: Boolean get() = baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()
}

@Serializable
data class AiClassifySuggestion(
    val merchant: String = "",
    val category: String = "",
    @SerialName("suggested_keyword") val suggestedKeyword: String = "",
    val confidence: Float = 0.8f,
    val reason: String = ""
)

@Serializable
data class AiExtractedBill(
    val type: String = "EXPENSE",
    @SerialName("amount_yuan") val amountYuan: String = "",
    val merchant: String = "",
    val category: String = "",
    @SerialName("account_hint") val accountHint: String = "",
    val note: String = "",
    val confidence: Float = 0.85f
) {
    fun toTransactionType(): TransactionType = when (type.uppercase().trim()) {
        "INCOME" -> TransactionType.INCOME
        "TRANSFER" -> TransactionType.TRANSFER
        else -> TransactionType.EXPENSE
    }

    fun toAmountCents(): Long? = MoneyFormat.parseToCents(amountYuan)
}

@Serializable
private data class ChatMessage(
    val role: String,
    val content: String
)

@Serializable
private data class ChatRequest(
    val model: String,
    val messages: List<ChatMessage>,
    val temperature: Double = 0.2,
    @SerialName("max_tokens") val maxTokens: Int = 1500
)

@Serializable
private data class ChatResponseMessage(
    val content: String? = null,
    @SerialName("reasoning_content") val reasoningContent: String? = null
)

@Serializable
private data class ChatChoice(
    val message: ChatResponseMessage? = null
)

@Serializable
private data class ChatResponse(
    val choices: List<ChatChoice> = emptyList()
)

/**
 * OpenAI-compatible AI client tuned for thinking/flash models (such as deepseek-v4.1-flash-1214).
 * Handles URL normalization, reasoning_content headroom, markdown fence stripping, and strict privacy sanitization.
 */
class AiLedgerClient {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(75, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun testConnection(config: AiConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val reply = chat(
                config = config,
                systemPrompt = "你是一个简短的连通性测试助手，只回复「连接正常」四个字。",
                userPrompt = "ping",
                temperature = 0.0,
                maxTokens = 400
            )
            "AI 接口测通（${config.model}）：${reply.take(24)}"
        }
    }

    /**
     * Feature ②: Fallback merchant name cleaning & category classification when local rules miss.
     */
    suspend fun classifyFallback(
        config: AiConfig,
        merchant: String,
        amountCents: Long,
        type: TransactionType,
        rawSnippet: String,
        categoryNames: List<String>
    ): Result<AiClassifySuggestion> = withContext(Dispatchers.IO) {
        runCatching {
            val safeSnippet = PrivacySanitizer.sanitizeText(rawSnippet).take(220)
            val system = """
                你是个人记账分类专家。根据脱敏后的消费商户名和原文：
                1. 把模糊/主体公司名清洗为易读商户名（如"北京三快在线科技"->"美团"，"上海寻梦信息"->"拼多多"，若原本已清晰则保留）。
                2. 从候选分类中选择最贴切的一个，不能编造候选之外的分类名。
                3. 提炼一个简短且泛化良好的关键词（2-6字）作为后续本地规则建议。
                只返回严格合法的 JSON 对象，不要 markdown 代码块，不要解释文字。
                JSON格式：{"merchant":"清洗后商户名","category":"候选分类之一","suggested_keyword":"关键词","confidence":0.9,"reason":"10字以内理由"}
            """.trimIndent()
            val user = """
                类型：${type.label}
                金额：${MoneyFormat.formatYuan(amountCents)}
                原商户：$merchant
                脱敏原文：$safeSnippet
                候选分类：${categoryNames.joinToString("、")}
            """.trimIndent()

            val rawReply = chat(config, system, user, temperature = 0.1, maxTokens = 1400)
            val cleanJson = extractJsonObject(rawReply)
            json.decodeFromString<AiClassifySuggestion>(cleanJson)
        }
    }

    /**
     * Feature ③: Extract structured bill fields from on-device ML Kit OCR text of a payment screenshot or receipt.
     */
    suspend fun extractBillFromOcrText(
        config: AiConfig,
        ocrText: String,
        categoryNames: List<String>,
        accountNames: List<String>
    ): Result<AiExtractedBill> = withContext(Dispatchers.IO) {
        runCatching {
            val safeOcr = PrivacySanitizer.sanitizeText(ocrText).take(1400)
            val system = """
                你是支付截图与小票识别记账专家。你会收到手机离线 OCR 提取出的截图文字，可能包含微信支付成功页、支付宝账单页、外卖订单或超市小票。
                提取规则：
                1. amount_yuan 必须是最终「实付/实际交易金额」（纯数字字符串如 "28.50"），忽略原价、划线价、优惠券立减金额和账户余额。
                2. type 只能是 "EXPENSE"（支出）、"INCOME"（收入/收款/退款）或 "TRANSFER"（还花呗/转入零钱通/余额宝/提现）。
                3. category 必须从候选分类中选择最合适的一个。
                4. account_hint 尽量从候选账户中匹配（如 微信零钱 / 支付宝 / 花呗 / 储蓄卡）。
                只返回严格合法的 JSON 对象，不要 markdown 代码块。
                JSON格式：{"type":"EXPENSE","amount_yuan":"28.50","merchant":"商户名","category":"餐饮","account_hint":"微信零钱","note":"商品简要","confidence":0.92}
            """.trimIndent()
            val user = """
                候选分类：${categoryNames.joinToString("、")}
                候选账户：${accountNames.joinToString("、")}
                OCR 文本：
                $safeOcr
            """.trimIndent()

            val rawReply = chat(config, system, user, temperature = 0.1, maxTokens = 1600)
            val cleanJson = extractJsonObject(rawReply)
            json.decodeFromString<AiExtractedBill>(cleanJson)
        }
    }

    /**
     * Feature ④: Natural-language ledger Q&A & monthly spending checkup on anonymized digest.
     */
    suspend fun askLedger(
        config: AiConfig,
        question: String,
        anonymizedDigest: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val system = """
                你是「蚍蜉记账」的私人财务小助手。回答要求：
                - 简洁、直白、有洞察，用自然中文分点说明，控制在 250 字以内。
                - 严格依据用户提供的脱敏账单数据计算，绝不编造不存在的交易或金额。
                - 给出具体数字和 1-2 条温和、可落地的省钱或消费优化建议。
            """.trimIndent()
            val user = """
                用户问题：$question

                脱敏账单摘要：
                $anonymizedDigest
            """.trimIndent()
            chat(config, system, user, temperature = 0.3, maxTokens = 2200)
        }
    }

    private fun chat(
        config: AiConfig,
        systemPrompt: String,
        userPrompt: String,
        temperature: Double,
        maxTokens: Int
    ): String {
        if (!config.isReady) throw IllegalStateException("请先在「设置 → AI 助手」填写 API Key")
        val endpoint = resolveChatEndpoint(config.baseUrl)
        val bodyStr = json.encodeToString(
            ChatRequest(
                model = config.model,
                messages = listOf(
                    ChatMessage("system", systemPrompt),
                    ChatMessage("user", userPrompt)
                ),
                temperature = temperature,
                maxTokens = maxTokens
            )
        )
        val req = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer ${config.apiKey.trim()}")
            .header("Content-Type", "application/json")
            .header("User-Agent", "PifuLedger/0.3.0")
            .post(bodyStr.toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("HTTP ${resp.code}: ${raw.take(200)}")
            }
            val parsed = json.decodeFromString<ChatResponse>(raw)
            val content = parsed.choices.firstOrNull()?.message?.content.orEmpty().trim()
            if (content.isBlank()) throw IOException("AI 返回内容为空（模型思考长度超限或网关异常）")
            return stripThinkBlocks(content)
        }
    }

    companion object {
        internal fun resolveChatEndpoint(baseUrl: String): String {
            val clean = baseUrl.trim().trimEnd('/')
            return when {
                clean.endsWith("/chat/completions") -> clean
                clean.endsWith("/v1") -> "$clean/chat/completions"
                else -> "$clean/v1/chat/completions"
            }
        }

        internal fun stripThinkBlocks(text: String): String {
            return text.replace(Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE), "").trim()
        }

        internal fun extractJsonObject(text: String): String {
            val cleaned = stripThinkBlocks(text)
                .replace(Regex("```json\\s*", RegexOption.IGNORE_CASE), "")
                .replace("```", "")
                .trim()
            val start = cleaned.indexOf('{')
            val end = cleaned.lastIndexOf('}')
            if (start >= 0 && end > start) {
                return cleaned.substring(start, end + 1)
            }
            return cleaned
        }
    }
}
