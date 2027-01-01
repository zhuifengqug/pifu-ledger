package com.pifu.ledger.data.local

import android.content.Context
import com.pifu.ledger.BuildConfig
import com.pifu.ledger.ai.AiConfig
import com.pifu.ledger.util.UuidV7
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SyncConfig(
    val serverUrl: String,
    val apiToken: String,
    val deviceId: String,
    val lastServerSeq: Long,
    val lastSyncTimeMs: Long,
    val lastSyncMessage: String,
    val autoRecordEnabled: Boolean,
    val notifyOnAutoRecord: Boolean,
    val monthlyBudgetCents: Long,
    val hideAmounts: Boolean,
    val githubUpdateRepo: String,
    val useChinaMirror: Boolean,
    val customUpdateUrl: String,
    val aiBaseUrl: String,
    val aiApiKey: String,
    val aiModel: String,
    val aiAutoClassifyFallback: Boolean,
    val defaultWeChatAccountId: String,
    val defaultAlipayAccountId: String
) {
    fun toAiConfig(): AiConfig = AiConfig(
        baseUrl = aiBaseUrl,
        apiKey = aiApiKey,
        model = aiModel,
        autoClassifyFallback = aiAutoClassifyFallback
    )
}

class PreferencesStore(context: Context) {
    private val prefs = context.getSharedPreferences("pifu_ledger_prefs", Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(readConfig())
    val config: StateFlow<SyncConfig> = _config.asStateFlow()

    private fun readConfig(): SyncConfig {
        var devId = prefs.getString(KEY_DEVICE_ID, null)
        if (devId.isNullOrBlank()) {
            devId = "oppo-${UuidV7.generate().take(8)}"
            prefs.edit().putString(KEY_DEVICE_ID, devId).apply()
        }
        return SyncConfig(
            serverUrl = prefs.getString(KEY_SERVER_URL, "") ?: "",
            apiToken = prefs.getString(KEY_API_TOKEN, "") ?: "",
            deviceId = devId,
            lastServerSeq = prefs.getLong(KEY_LAST_SEQ, 0L),
            lastSyncTimeMs = prefs.getLong(KEY_LAST_SYNC_TIME, 0L),
            lastSyncMessage = prefs.getString(KEY_LAST_SYNC_MSG, "纯本地运行") ?: "纯本地运行",
            autoRecordEnabled = prefs.getBoolean(KEY_AUTO_RECORD, true),
            notifyOnAutoRecord = prefs.getBoolean(KEY_NOTIFY_AUTO, true),
            monthlyBudgetCents = prefs.getLong(KEY_MONTHLY_BUDGET, 0L),
            hideAmounts = prefs.getBoolean(KEY_HIDE_AMOUNTS, false),
            githubUpdateRepo = prefs.getString(KEY_GITHUB_REPO, BuildConfig.DEFAULT_GITHUB_REPO)
                ?: BuildConfig.DEFAULT_GITHUB_REPO,
            useChinaMirror = prefs.getBoolean(KEY_CHINA_MIRROR, true),
            customUpdateUrl = prefs.getString(KEY_CUSTOM_UPDATE_URL, "") ?: "",
            aiBaseUrl = prefs.getString(KEY_AI_BASE_URL, BuildConfig.DEFAULT_AI_BASE_URL)
                ?: BuildConfig.DEFAULT_AI_BASE_URL,
            aiApiKey = prefs.getString(KEY_AI_API_KEY, "") ?: "",
            aiModel = prefs.getString(KEY_AI_MODEL, BuildConfig.DEFAULT_AI_MODEL)
                ?: BuildConfig.DEFAULT_AI_MODEL,
            aiAutoClassifyFallback = prefs.getBoolean(KEY_AI_AUTO_CLASSIFY, true),
            defaultWeChatAccountId = prefs.getString(KEY_DEFAULT_WECHAT_ACC, "acc-wechat") ?: "acc-wechat",
            defaultAlipayAccountId = prefs.getString(KEY_DEFAULT_ALIPAY_ACC, "acc-alipay") ?: "acc-alipay"
        )
    }

    fun updateServerConfig(serverUrl: String, apiToken: String) {
        prefs.edit()
            .putString(KEY_SERVER_URL, serverUrl.trim().trimEnd('/'))
            .putString(KEY_API_TOKEN, apiToken.trim())
            .apply()
        _config.value = readConfig()
    }

    fun updateSyncCursor(serverSeq: Long, syncTimeMs: Long, message: String) {
        prefs.edit()
            .putLong(KEY_LAST_SEQ, serverSeq)
            .putLong(KEY_LAST_SYNC_TIME, syncTimeMs)
            .putString(KEY_LAST_SYNC_MSG, message)
            .apply()
        _config.value = readConfig()
    }

    fun updateSyncMessage(message: String) {
        prefs.edit().putString(KEY_LAST_SYNC_MSG, message).apply()
        _config.value = readConfig()
    }

    fun updateCapturePrefs(autoRecordEnabled: Boolean, notifyOnAutoRecord: Boolean) {
        prefs.edit()
            .putBoolean(KEY_AUTO_RECORD, autoRecordEnabled)
            .putBoolean(KEY_NOTIFY_AUTO, notifyOnAutoRecord)
            .apply()
        _config.value = readConfig()
    }

    fun updateMonthlyBudget(cents: Long) {
        prefs.edit().putLong(KEY_MONTHLY_BUDGET, cents.coerceAtLeast(0L)).apply()
        _config.value = readConfig()
    }

    fun toggleHideAmounts() {
        val next = !_config.value.hideAmounts
        prefs.edit().putBoolean(KEY_HIDE_AMOUNTS, next).apply()
        _config.value = readConfig()
    }

    fun updateUpdaterConfig(githubRepo: String, useChinaMirror: Boolean, customUrl: String) {
        prefs.edit()
            .putString(KEY_GITHUB_REPO, githubRepo.trim().trim('/'))
            .putBoolean(KEY_CHINA_MIRROR, useChinaMirror)
            .putString(KEY_CUSTOM_UPDATE_URL, customUrl.trim())
            .apply()
        _config.value = readConfig()
    }

    fun updateAiConfig(baseUrl: String, apiKey: String, model: String, autoClassifyFallback: Boolean) {
        prefs.edit()
            .putString(KEY_AI_BASE_URL, baseUrl.trim().trimEnd('/'))
            .putString(KEY_AI_API_KEY, apiKey.trim())
            .putString(KEY_AI_MODEL, model.trim())
            .putBoolean(KEY_AI_AUTO_CLASSIFY, autoClassifyFallback)
            .apply()
        _config.value = readConfig()
    }

    fun updateDefaultPaymentAccounts(wechatAccountId: String, alipayAccountId: String) {
        prefs.edit()
            .putString(KEY_DEFAULT_WECHAT_ACC, wechatAccountId)
            .putString(KEY_DEFAULT_ALIPAY_ACC, alipayAccountId)
            .apply()
        _config.value = readConfig()
    }

    companion object {
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_API_TOKEN = "api_token"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_LAST_SEQ = "last_server_seq"
        private const val KEY_LAST_SYNC_TIME = "last_sync_time_ms"
        private const val KEY_LAST_SYNC_MSG = "last_sync_message"
        private const val KEY_AUTO_RECORD = "auto_record_enabled"
        private const val KEY_NOTIFY_AUTO = "notify_on_auto_record"
        private const val KEY_MONTHLY_BUDGET = "monthly_budget_cents"
        private const val KEY_HIDE_AMOUNTS = "hide_amounts"
        private const val KEY_GITHUB_REPO = "github_update_repo"
        private const val KEY_CHINA_MIRROR = "use_china_mirror"
        private const val KEY_CUSTOM_UPDATE_URL = "custom_update_url"
        private const val KEY_AI_BASE_URL = "ai_base_url"
        private const val KEY_AI_API_KEY = "ai_api_key"
        private const val KEY_AI_MODEL = "ai_model"
        private const val KEY_AI_AUTO_CLASSIFY = "ai_auto_classify_fallback"
        private const val KEY_DEFAULT_WECHAT_ACC = "default_wechat_account_id"
        private const val KEY_DEFAULT_ALIPAY_ACC = "default_alipay_account_id"
    }
}
