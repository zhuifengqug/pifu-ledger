package com.pifu.ledger.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class FundSearchItem(
    val code: String,
    val name: String,
    val fundTypeLabel: String = ""
)

data class FundQuote(
    val code: String,
    val name: String,
    val navDate: String,
    val latestNavScaled: Long,
    val dailyChangePct: Double,
    val isMoneyFund: Boolean,
    val tenThousandProfitYuan: Double = 0.0
)

@Serializable
private data class EastmoneyBatchResp(
    @SerialName("Datas") val datas: List<EastmoneyBatchItem> = emptyList(),
    @SerialName("Success") val success: Boolean = false
)

@Serializable
private data class EastmoneyBatchItem(
    @SerialName("FCODE") val fcode: String = "",
    @SerialName("SHORTNAME") val shortName: String = "",
    @SerialName("PDATE") val pdate: String = "",
    @SerialName("NAV") val nav: String? = null,
    @SerialName("ACCNAV") val accNav: String? = null,
    @SerialName("NAVCHGRT") val navChgRt: String? = null,
    @SerialName("GSZ") val gsz: String? = null,
    @SerialName("GSZZL") val gszzl: String? = null
)

@Serializable
private data class EastmoneySearchResp(
    @SerialName("Datas") val datas: List<EastmoneySearchItem> = emptyList()
)

@Serializable
private data class EastmoneySearchItem(
    @SerialName("CODE") val code: String = "",
    @SerialName("NAME") val name: String = "",
    @SerialName("CATEGORY") val category: Int = 0,
    @SerialName("CATEGORYDESC") val categoryDesc: String = ""
)

/**
 * Free, zero-API-key Chinese mutual fund quote & search client powered by Eastmoney public mobile endpoints.
 * Fetches official NAV, NAV date, daily % change (and 7-day yield + 万份收益 for money-market funds) in one batch call.
 */
class FundQuoteClient {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun searchFunds(keyword: String): Result<List<FundSearchItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val q = keyword.trim()
            if (q.isEmpty()) return@runCatching emptyList()
            val encoded = URLEncoder.encode(q, "UTF-8")
            val url = "https://fundsuggest.eastmoney.com/FundSearch/api/FundSearchAPI.ashx?m=1&key=$encoded"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("基金搜索失败 HTTP ${resp.code}")
                val parsed = json.decodeFromString<EastmoneySearchResp>(body)
                parsed.datas
                    .filter { it.category == 700 && it.code.length == 6 }
                    .take(12)
                    .map { FundSearchItem(it.code, it.name, it.categoryDesc) }
            }
        }
    }

    suspend fun fetchBatchQuotes(codes: List<String>): Result<Map<String, FundQuote>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanCodes = codes.map { it.trim() }.filter { it.matches(Regex("^\\d{6}$")) }.distinct()
            if (cleanCodes.isEmpty()) return@runCatching emptyMap()

            val joined = cleanCodes.joinToString(",")
            val url = "https://fundmobapi.eastmoney.com/FundMNewApi/FundMNFInfo" +
                "?plat=Android&appType=ttjj&product=EFund&Version=1&deviceid=pifu&Fcodes=$joined"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("净值获取失败 HTTP ${resp.code}")
                parseBatchResponseJson(body)
            }
        }
    }

    internal fun parseBatchResponseJson(rawJson: String): Map<String, FundQuote> {
        val parsed = json.decodeFromString<EastmoneyBatchResp>(rawJson)
        val out = LinkedHashMap<String, FundQuote>()
        for (item in parsed.datas) {
            if (item.fcode.isBlank()) continue
            val isMoney = item.shortName.contains("货币") || item.navChgRt == "--"
            if (isMoney) {
                val tenK = item.nav?.toDoubleOrNull() ?: 0.0
                val sevenDayYield = item.accNav?.toDoubleOrNull() ?: 0.0
                out[item.fcode] = FundQuote(
                    code = item.fcode,
                    name = item.shortName,
                    navDate = item.pdate,
                    latestNavScaled = 10000L,
                    dailyChangePct = sevenDayYield,
                    isMoneyFund = true,
                    tenThousandProfitYuan = tenK
                )
            } else {
                val effectiveNav = item.gsz?.toDoubleOrNull() ?: item.nav?.toDoubleOrNull() ?: continue
                val effectivePct = item.gszzl?.toDoubleOrNull() ?: item.navChgRt?.toDoubleOrNull() ?: 0.0
                out[item.fcode] = FundQuote(
                    code = item.fcode,
                    name = item.shortName,
                    navDate = item.pdate,
                    latestNavScaled = kotlin.math.round(effectiveNav * 10000.0).toLong(),
                    dailyChangePct = effectivePct,
                    isMoneyFund = false,
                    tenThousandProfitYuan = 0.0
                )
            }
        }
        return out
    }
}
