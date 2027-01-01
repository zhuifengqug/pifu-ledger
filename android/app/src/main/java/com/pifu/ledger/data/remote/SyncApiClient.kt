package com.pifu.ledger.data.remote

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

@Serializable
data class AccountDto(
    val id: String,
    val name: String,
    val type: String,
    @SerialName("card_last4") val cardLast4: String? = null,
    @SerialName("bank_name") val bankName: String? = null,
    @SerialName("initial_balance_cents") val initialBalanceCents: Long = 0L,
    @SerialName("updated_at") val updatedAt: Long,
    @SerialName("deleted_at") val deletedAt: Long? = null
)

@Serializable
data class CategoryDto(
    val id: String,
    val name: String,
    val type: String,
    @SerialName("icon_key") val iconKey: String,
    @SerialName("color_hex") val colorHex: Long,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("updated_at") val updatedAt: Long,
    @SerialName("deleted_at") val deletedAt: Long? = null
)

@Serializable
data class RuleDto(
    val id: String,
    val name: String,
    @SerialName("match_pattern") val matchPattern: String,
    @SerialName("is_regex") val isRegex: Boolean = false,
    @SerialName("source_filter") val sourceFilter: String? = null,
    @SerialName("type_filter") val typeFilter: String? = null,
    @SerialName("min_amount_cents") val minAmountCents: Long? = null,
    @SerialName("max_amount_cents") val maxAmountCents: Long? = null,
    @SerialName("target_category_id") val targetCategoryId: String,
    @SerialName("target_account_id") val targetAccountId: String? = null,
    @SerialName("mark_reimbursable") val markReimbursable: Boolean = false,
    val priority: Int = 10,
    val enabled: Boolean = true,
    @SerialName("updated_at") val updatedAt: Long,
    @SerialName("deleted_at") val deletedAt: Long? = null
)

@Serializable
data class TransactionDto(
    val id: String,
    val type: String,
    @SerialName("amount_cents") val amountCents: Long,
    @SerialName("occurred_at") val occurredAt: Long,
    val merchant: String,
    val note: String = "",
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("account_id") val accountId: String? = null,
    @SerialName("target_account_id") val targetAccountId: String? = null,
    val source: String,
    @SerialName("external_tx_id") val externalTxId: String? = null,
    @SerialName("card_last4") val cardLast4: String? = null,
    @SerialName("bank_name") val bankName: String? = null,
    @SerialName("review_status") val reviewStatus: String,
    @SerialName("exclude_from_stats") val excludeFromStats: Boolean = false,
    val reimbursable: Boolean = false,
    @SerialName("is_refund") val isRefund: Boolean = false,
    @SerialName("refund_of_transaction_id") val refundOfTransactionId: String? = null,
    val confidence: Float = 1.0f,
    @SerialName("raw_event_id") val rawEventId: String? = null,
    @SerialName("raw_snippet") val rawSnippet: String = "",
    @SerialName("updated_at") val updatedAt: Long,
    @SerialName("deleted_at") val deletedAt: Long? = null
)

@Serializable
data class SyncPushRequest(
    @SerialName("device_id") val deviceId: String,
    val accounts: List<AccountDto> = emptyList(),
    val categories: List<CategoryDto> = emptyList(),
    val rules: List<RuleDto> = emptyList(),
    val transactions: List<TransactionDto> = emptyList()
)

@Serializable
data class SyncPushResponse(
    @SerialName("server_seq") val serverSeq: Long,
    @SerialName("server_time") val serverTime: Long,
    val accepted: Map<String, Int> = emptyMap()
)

@Serializable
data class SyncPullResponse(
    @SerialName("server_seq") val serverSeq: Long,
    @SerialName("server_time") val serverTime: Long,
    val accounts: List<AccountDto> = emptyList(),
    val categories: List<CategoryDto> = emptyList(),
    val rules: List<RuleDto> = emptyList(),
    val transactions: List<TransactionDto> = emptyList()
)

@Serializable
data class HealthResponse(
    val status: String,
    val app: String = "",
    @SerialName("server_seq") val serverSeq: Long = 0L
)

class SyncApiClient {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun healthCheck(baseUrl: String, token: String): Result<HealthResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/health")
                .apply {
                    if (token.isNotBlank()) header("Authorization", "Bearer $token")
                }
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}: $body")
                json.decodeFromString<HealthResponse>(body)
            }
        }
    }

    suspend fun push(baseUrl: String, token: String, payload: SyncPushRequest): Result<SyncPushResponse> =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = json.encodeToString(payload)
                val req = Request.Builder()
                    .url("${baseUrl.trimEnd('/')}/api/v1/sync/push")
                    .header("Authorization", "Bearer $token")
                    .post(raw.toRequestBody(jsonMedia))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IOException("Push HTTP ${resp.code}: $body")
                    json.decodeFromString<SyncPushResponse>(body)
                }
            }
        }

    suspend fun pull(baseUrl: String, token: String, sinceSeq: Long): Result<SyncPullResponse> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("${baseUrl.trimEnd('/')}/api/v1/sync/pull?since=$sinceSeq")
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IOException("Pull HTTP ${resp.code}: $body")
                    json.decodeFromString<SyncPullResponse>(body)
                }
            }
        }
}
