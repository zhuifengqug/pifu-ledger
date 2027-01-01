package com.pifu.ledger.data.repository

import com.pifu.ledger.data.local.AccountEntity
import com.pifu.ledger.data.local.CategoryEntity
import com.pifu.ledger.data.local.PifuDatabase
import com.pifu.ledger.data.local.PreferencesStore
import com.pifu.ledger.data.local.RuleEntity
import com.pifu.ledger.data.local.TransactionEntity
import com.pifu.ledger.data.remote.AccountDto
import com.pifu.ledger.data.remote.CategoryDto
import com.pifu.ledger.data.remote.RuleDto
import com.pifu.ledger.data.remote.SyncApiClient
import com.pifu.ledger.data.remote.SyncPushRequest
import com.pifu.ledger.data.remote.TransactionDto

data class SyncResultSummary(
    val success: Boolean,
    val pushedCount: Int = 0,
    val pulledCount: Int = 0,
    val message: String
)

class SyncRepository(
    private val db: PifuDatabase,
    private val prefs: PreferencesStore,
    private val api: SyncApiClient = SyncApiClient()
) {
    suspend fun testConnection(): Result<String> {
        val cfg = prefs.config.value
        if (cfg.serverUrl.isBlank()) return Result.failure(IllegalStateException("请先填写服务器地址"))
        return api.healthCheck(cfg.serverUrl, cfg.apiToken).map {
            "连接正常 (server_seq=${it.serverSeq})"
        }
    }

    suspend fun syncNow(): SyncResultSummary {
        val cfg = prefs.config.value
        if (cfg.serverUrl.isBlank() || cfg.apiToken.isBlank()) {
            return SyncResultSummary(false, message = "未配置同步服务器（纯本地运行）")
        }

        val dirtyAccounts = db.accountDao().getDirty()
        val dirtyCategories = db.categoryDao().getDirty()
        val dirtyRules = db.ruleDao().getDirty()
        val dirtyTx = db.transactionDao().getDirty()

        val pushedTotal = dirtyAccounts.size + dirtyCategories.size + dirtyRules.size + dirtyTx.size
        if (pushedTotal > 0) {
            val pushRes = api.push(
                baseUrl = cfg.serverUrl,
                token = cfg.apiToken,
                payload = SyncPushRequest(
                    deviceId = cfg.deviceId,
                    accounts = dirtyAccounts.map { it.toDto() },
                    categories = dirtyCategories.map { it.toDto() },
                    rules = dirtyRules.map { it.toDto() },
                    transactions = dirtyTx.map { it.toDto() }
                )
            )
            if (pushRes.isFailure) {
                val msg = "上传失败：${pushRes.exceptionOrNull()?.message}"
                prefs.updateSyncMessage(msg)
                return SyncResultSummary(false, message = msg)
            }
            if (dirtyAccounts.isNotEmpty()) db.accountDao().markSynced(dirtyAccounts.map { it.id })
            if (dirtyCategories.isNotEmpty()) db.categoryDao().markSynced(dirtyCategories.map { it.id })
            if (dirtyRules.isNotEmpty()) db.ruleDao().markSynced(dirtyRules.map { it.id })
            if (dirtyTx.isNotEmpty()) db.transactionDao().markSynced(dirtyTx.map { it.id })
        }

        val pullRes = api.pull(cfg.serverUrl, cfg.apiToken, cfg.lastServerSeq)
        if (pullRes.isFailure) {
            val msg = "拉取失败：${pullRes.exceptionOrNull()?.message}"
            prefs.updateSyncMessage(msg)
            return SyncResultSummary(false, pushedCount = pushedTotal, message = msg)
        }

        val delta = pullRes.getOrThrow()
        var pulledCount = 0

        for (dto in delta.accounts) {
            val local = db.accountDao().getById(dto.id)
            if (local == null || dto.updatedAt >= local.updatedAt) {
                db.accountDao().upsert(dto.toEntity(local))
                pulledCount++
            }
        }
        for (dto in delta.categories) {
            val local = db.categoryDao().getById(dto.id)
            if (local == null || dto.updatedAt >= local.updatedAt) {
                db.categoryDao().upsert(dto.toEntity())
                pulledCount++
            }
        }
        for (dto in delta.rules) {
            val local = db.ruleDao().getById(dto.id)
            if (local == null || dto.updatedAt >= local.updatedAt) {
                db.ruleDao().upsert(dto.toEntity())
                pulledCount++
            }
        }
        for (dto in delta.transactions) {
            val local = db.transactionDao().getById(dto.id)
            if (local == null || dto.updatedAt >= local.updatedAt) {
                db.transactionDao().upsert(dto.toEntity())
                pulledCount++
            }
        }

        val msg = "同步成功：上传 $pushedTotal 条，拉取 $pulledCount 条"
        prefs.updateSyncCursor(delta.serverSeq, System.currentTimeMillis(), msg)
        return SyncResultSummary(true, pushedCount = pushedTotal, pulledCount = pulledCount, message = msg)
    }

    private fun AccountEntity.toDto() = AccountDto(
        id, name, type, cardLast4, bankName, initialBalanceCents, updatedAt, deletedAt
    )

    private fun AccountDto.toEntity(existing: AccountEntity?) = AccountEntity(
        id = id,
        name = name,
        type = type,
        cardLast4 = cardLast4,
        bankName = bankName,
        initialBalanceCents = initialBalanceCents,
        creditLimitCents = existing?.creditLimitCents ?: 0L,
        billingDay = existing?.billingDay,
        repaymentDay = existing?.repaymentDay,
        includeInNetWorth = existing?.includeInNetWorth ?: true,
        iconKey = existing?.iconKey ?: "wallet",
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        dirty = false
    )

    private fun CategoryEntity.toDto() = CategoryDto(
        id, name, type, iconKey, colorHex, sortOrder, updatedAt, deletedAt
    )

    private fun CategoryDto.toEntity() = CategoryEntity(
        id, name, type, iconKey, colorHex, sortOrder, updatedAt, deletedAt, dirty = false
    )

    private fun RuleEntity.toDto() = RuleDto(
        id, name, matchPattern, isRegex, sourceFilter, typeFilter, minAmountCents, maxAmountCents,
        targetCategoryId, targetAccountId, markReimbursable, priority, enabled, updatedAt, deletedAt
    )

    private fun RuleDto.toEntity() = RuleEntity(
        id, name, matchPattern, isRegex, sourceFilter, typeFilter, minAmountCents, maxAmountCents,
        targetCategoryId, targetAccountId, markReimbursable, priority, enabled, updatedAt, deletedAt, dirty = false
    )

    private fun TransactionEntity.toDto() = TransactionDto(
        id, type, amountCents, occurredAt, merchant, note, categoryId, accountId, targetAccountId,
        source, externalTxId, cardLast4, bankName, reviewStatus, excludeFromStats, reimbursable,
        isRefund, refundOfTransactionId, confidence, rawEventId, rawSnippet, updatedAt, deletedAt
    )

    private fun TransactionDto.toEntity() = TransactionEntity(
        id, type, amountCents, occurredAt, merchant, note, categoryId, accountId, targetAccountId,
        source, externalTxId, cardLast4, bankName, reviewStatus, excludeFromStats, reimbursable,
        isRefund, refundOfTransactionId, confidence, rawEventId, rawSnippet, updatedAt, deletedAt, dirty = false
    )
}
