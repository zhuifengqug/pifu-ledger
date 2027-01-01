package com.pifu.ledger.data.repository

import com.pifu.ledger.ai.AiExtractedBill
import com.pifu.ledger.ai.AiLedgerClient
import com.pifu.ledger.data.local.AccountEntity
import com.pifu.ledger.data.local.CategoryEntity
import com.pifu.ledger.data.local.DefaultSeedData
import com.pifu.ledger.data.local.FundHoldingEntity
import com.pifu.ledger.data.local.PifuDatabase
import com.pifu.ledger.data.local.PreferencesStore
import com.pifu.ledger.data.local.RawEventEntity
import com.pifu.ledger.data.local.RecurringBillEntity
import com.pifu.ledger.data.local.RuleEntity
import com.pifu.ledger.data.local.SavingsGoalEntity
import com.pifu.ledger.data.local.TransactionEntity
import com.pifu.ledger.data.local.toDomain
import com.pifu.ledger.data.local.toEntity
import com.pifu.ledger.data.remote.FundQuoteClient
import com.pifu.ledger.domain.dedup.DedupDecision
import com.pifu.ledger.domain.dedup.DedupEngine
import com.pifu.ledger.domain.model.Account
import com.pifu.ledger.domain.model.AccountType
import com.pifu.ledger.domain.model.CaptureSource
import com.pifu.ledger.domain.model.Category
import com.pifu.ledger.domain.model.CategoryRule
import com.pifu.ledger.domain.model.FundHolding
import com.pifu.ledger.domain.model.LedgerTransaction
import com.pifu.ledger.domain.model.RawCaptureInput
import com.pifu.ledger.domain.model.RecurringBill
import com.pifu.ledger.domain.model.ReviewStatus
import com.pifu.ledger.domain.model.SavingsGoal
import com.pifu.ledger.domain.model.TransactionType
import com.pifu.ledger.domain.parser.BillCsvImporter
import com.pifu.ledger.domain.parser.CompositeBillParser
import com.pifu.ledger.domain.parser.ParsedBill
import com.pifu.ledger.domain.rules.RuleEngine
import com.pifu.ledger.util.UuidV7
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest

sealed interface IngestOutcome {
    data object IgnoredNonFinancial : IngestOutcome
    data class SkippedDuplicate(val existingTransactionId: String) : IngestOutcome
    data class MergedCrossChannel(val transaction: LedgerTransaction) : IngestOutcome
    data class Recorded(val transaction: LedgerTransaction, val categoryName: String) : IngestOutcome
}

data class CsvImportSummary(
    val formatLabel: String,
    val importedCount: Int,
    val mergedCount: Int,
    val duplicateCount: Int,
    val skippedRows: Int
)

@Serializable
data class LocalBackupSnapshot(
    val schemaVersion: Int = 3,
    val exportedAt: Long,
    val monthlyBudgetCents: Long = 0L,
    val accounts: List<BackupAccount> = emptyList(),
    val categories: List<BackupCategory> = emptyList(),
    val rules: List<BackupRule> = emptyList(),
    val transactions: List<BackupTransaction> = emptyList(),
    val recurringBills: List<BackupRecurringBill> = emptyList(),
    val savingsGoals: List<BackupSavingsGoal> = emptyList(),
    val fundHoldings: List<BackupFundHolding> = emptyList()
)

@Serializable
data class BackupFundHolding(
    val id: String,
    val code: String,
    val name: String,
    val isMoneyFund: Boolean = false,
    val sharesScaled: Long,
    val costCents: Long,
    val latestNavScaled: Long,
    val latestNavDate: String = "",
    val dailyChangePct: Double = 0.0,
    val tenThousandProfitYuan: Double = 0.0,
    val note: String = "",
    val updatedAt: Long,
    val deletedAt: Long? = null
)

@Serializable
data class BackupAccount(
    val id: String,
    val name: String,
    val type: String,
    val cardLast4: String? = null,
    val bankName: String? = null,
    val initialBalanceCents: Long = 0L,
    val creditLimitCents: Long = 0L,
    val billingDay: Int? = null,
    val repaymentDay: Int? = null,
    val includeInNetWorth: Boolean = true,
    val iconKey: String = "wallet",
    val updatedAt: Long,
    val deletedAt: Long? = null
)

@Serializable
data class BackupCategory(
    val id: String,
    val name: String,
    val type: String,
    val iconKey: String,
    val colorHex: Long,
    val sortOrder: Int = 0,
    val updatedAt: Long,
    val deletedAt: Long? = null
)

@Serializable
data class BackupRule(
    val id: String,
    val name: String,
    val matchPattern: String,
    val isRegex: Boolean = false,
    val sourceFilter: String? = null,
    val typeFilter: String? = null,
    val minAmountCents: Long? = null,
    val maxAmountCents: Long? = null,
    val targetCategoryId: String,
    val targetAccountId: String? = null,
    val priority: Int = 10,
    val enabled: Boolean = true,
    val updatedAt: Long,
    val deletedAt: Long? = null
)

@Serializable
data class BackupTransaction(
    val id: String,
    val type: String,
    val amountCents: Long,
    val occurredAt: Long,
    val merchant: String,
    val note: String = "",
    val categoryId: String? = null,
    val accountId: String? = null,
    val targetAccountId: String? = null,
    val source: String,
    val externalTxId: String? = null,
    val cardLast4: String? = null,
    val bankName: String? = null,
    val reviewStatus: String,
    val excludeFromStats: Boolean = false,
    val isRefund: Boolean = false,
    val refundOfTransactionId: String? = null,
    val confidence: Float = 1.0f,
    val rawSnippet: String = "",
    val updatedAt: Long,
    val deletedAt: Long? = null
)

@Serializable
data class BackupRecurringBill(
    val id: String,
    val name: String,
    val type: String,
    val amountCents: Long,
    val dayOfMonth: Int,
    val categoryId: String? = null,
    val accountId: String? = null,
    val note: String = "",
    val lastRecordedMonth: String? = null,
    val enabled: Boolean = true,
    val updatedAt: Long,
    val deletedAt: Long? = null
)

@Serializable
data class BackupSavingsGoal(
    val id: String,
    val name: String,
    val targetAmountCents: Long,
    val currentAmountCents: Long = 0L,
    val deadlineDate: String? = null,
    val iconKey: String = "savings",
    val note: String = "",
    val updatedAt: Long,
    val deletedAt: Long? = null
)

class LedgerRepository(
    private val db: PifuDatabase,
    private val prefs: PreferencesStore,
    private val parser: CompositeBillParser = CompositeBillParser(),
    private val dedupEngine: DedupEngine = DedupEngine(),
    private val ruleEngine: RuleEngine = RuleEngine(),
    val aiClient: AiLedgerClient = AiLedgerClient(),
    val fundQuoteClient: FundQuoteClient = FundQuoteClient(),
    private val onLocalMutation: () -> Unit = {}
) {
    private val aiScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val backupJson = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    val confirmedTransactions: Flow<List<LedgerTransaction>> =
        db.transactionDao().observeConfirmed().map { list -> list.map { it.toDomain() } }

    val pendingReviewTransactions: Flow<List<LedgerTransaction>> =
        db.transactionDao().observePendingReview().map { list -> list.map { it.toDomain() } }

    val pendingReviewCount: Flow<Int> = db.transactionDao().observePendingCount()
    val dirtyCount: Flow<Int> = db.transactionDao().observeDirtyCount()
    val accounts: Flow<List<Account>> = db.accountDao().observeActive().map { it.map { e -> e.toDomain() } }
    val categories: Flow<List<Category>> = db.categoryDao().observeActive().map { it.map { e -> e.toDomain() } }
    val rules: Flow<List<CategoryRule>> = db.ruleDao().observeActive().map { it.map { e -> e.toDomain() } }
    val recurringBills: Flow<List<RecurringBill>> = db.recurringBillDao().observeActive().map { it.map { e -> e.toDomain() } }
    val savingsGoals: Flow<List<SavingsGoal>> = db.savingsGoalDao().observeActive().map { it.map { e -> e.toDomain() } }
    val fundHoldings: Flow<List<FundHolding>> = db.fundHoldingDao().observeActive().map { it.map { e -> e.toDomain() } }

    suspend fun ensureSeeded() {
        val allAccIds = db.accountDao().getAll().map { it.id }.toSet()
        val missingAccs = DefaultSeedData.defaultAccounts().filter { it.id !in allAccIds }
        if (missingAccs.isNotEmpty()) {
            db.accountDao().upsertAll(missingAccs)
        }
        val allCatIds = db.categoryDao().getAll().map { it.id }.toSet()
        val missingCats = DefaultSeedData.defaultCategories().filter { it.id !in allCatIds }
        if (missingCats.isNotEmpty()) {
            db.categoryDao().upsertAll(missingCats)
        }
        val allExistingRuleIds = db.ruleDao().getAll().map { it.id }.toSet()
        val missingRules = DefaultSeedData.defaultRules().filter { it.id !in allExistingRuleIds }
        if (missingRules.isNotEmpty()) {
            db.ruleDao().upsertAll(missingRules)
        }
    }

    suspend fun ingestRawCapture(input: RawCaptureInput): IngestOutcome {
        ensureSeeded()
        val parsed = parser.parse(input) ?: return IngestOutcome.IgnoredNonFinancial
        return ingestParsedBill(
            parsed = parsed,
            rawSource = input.source,
            rawPackage = input.packageName,
            rawSender = input.sender,
            rawTitle = input.title,
            rawContent = input.content,
            receivedAt = input.receivedAt,
            autoConfirmImport = false
        )
    }

    suspend fun importCsvBytes(rawBytes: ByteArray): CsvImportSummary {
        ensureSeeded()
        val parsed = BillCsvImporter.parseCsvBytes(rawBytes)
        var imported = 0
        var merged = 0
        var duplicates = 0
        for (bill in parsed.bills) {
            val outcome = ingestParsedBill(
                parsed = bill,
                rawSource = CaptureSource.IMPORT,
                rawPackage = "csv_import",
                rawSender = parsed.detectedFormat,
                rawTitle = bill.merchant,
                rawContent = "${bill.merchant} ${bill.note} ${bill.amountCents}",
                receivedAt = bill.occurredAt,
                autoConfirmImport = true
            )
            when (outcome) {
                is IngestOutcome.Recorded -> imported++
                is IngestOutcome.MergedCrossChannel -> merged++
                is IngestOutcome.SkippedDuplicate -> duplicates++
                IngestOutcome.IgnoredNonFinancial -> Unit
            }
        }
        return CsvImportSummary(
            formatLabel = parsed.detectedFormat,
            importedCount = imported,
            mergedCount = merged,
            duplicateCount = duplicates,
            skippedRows = parsed.skippedRows
        )
    }

    private suspend fun ingestParsedBill(
        parsed: ParsedBill,
        rawSource: CaptureSource,
        rawPackage: String,
        rawSender: String,
        rawTitle: String,
        rawContent: String,
        receivedAt: Long,
        autoConfirmImport: Boolean
    ): IngestOutcome {
        val rawHash = sha256("${rawSource.name}|$rawPackage|$rawTitle|$rawContent|$receivedAt")
        val rawEventId = UuidV7.generate(receivedAt)
        val rawHashSeen = !autoConfirmImport &&
            db.rawEventDao().countRecentByHash(rawHash, receivedAt - 10 * 60 * 1000L) > 0

        val existingByExt = parsed.externalTxId?.let { extId ->
            db.transactionDao().findByExternalId(parsed.source.name, extId)?.toDomain()
        }
        val windowStart = parsed.occurredAt - 10 * 60 * 1000L
        val windowEnd = parsed.occurredAt + 10 * 60 * 1000L
        val recentCandidates = db.transactionDao().getInTimeRange(windowStart, windowEnd).map { it.toDomain() }

        when (val decision = dedupEngine.evaluate(parsed, rawHashSeen, existingByExt, recentCandidates)) {
            is DedupDecision.SkipExact -> {
                db.rawEventDao().insert(
                    RawEventEntity(
                        id = rawEventId,
                        source = rawSource.name,
                        packageName = rawPackage,
                        sender = rawSender,
                        title = rawTitle,
                        content = rawContent,
                        rawHash = rawHash,
                        receivedAt = receivedAt,
                        parseOutcome = "SKIP_EXACT",
                        linkedTransactionId = decision.existingId
                    )
                )
                return IngestOutcome.SkippedDuplicate(decision.existingId)
            }

            is DedupDecision.MergeIntoExisting -> {
                val now = System.currentTimeMillis()
                val accounts = ensureBankCardAccountIfNeeded(parsed, db.accountDao().getActive().map { it.toDomain() })
                val upgradedAccountId = if (decision.preferNewAccountHint) {
                    ruleEngine.resolveAccountId(parsed, accounts) ?: decision.existing.accountId
                } else {
                    decision.existing.accountId
                }
                val updated = decision.existing.copy(
                    merchant = decision.mergedMerchant,
                    cardLast4 = decision.mergedCardLast4,
                    bankName = decision.mergedBankName,
                    accountId = upgradedAccountId,
                    note = decision.mergedNote,
                    updatedAt = now
                )
                db.transactionDao().upsert(updated.toEntity(dirty = true))
                db.rawEventDao().insert(
                    RawEventEntity(
                        id = rawEventId,
                        source = rawSource.name,
                        packageName = rawPackage,
                        sender = rawSender,
                        title = rawTitle,
                        content = rawContent,
                        rawHash = rawHash,
                        receivedAt = receivedAt,
                        parseOutcome = "MERGED_CROSS_CHANNEL",
                        linkedTransactionId = updated.id
                    )
                )
                onLocalMutation()
                return IngestOutcome.MergedCrossChannel(updated)
            }

            DedupDecision.InsertNew -> {
                val accounts = ensureBankCardAccountIfNeeded(parsed, db.accountDao().getActive().map { it.toDomain() })
                val activeRules = db.ruleDao().getActive().map { it.toDomain() }
                val activeCategories = db.categoryDao().getActive().map { it.toDomain() }
                val fallbackCategoryId = when {
                    parsed.isRefund -> "cat-refund"
                    parsed.type == TransactionType.TRANSFER -> "cat-transfer"
                    parsed.type == TransactionType.INCOME -> "cat-other-inc"
                    else -> "cat-other-exp"
                }.takeIf { id -> activeCategories.any { it.id == id } } ?: activeCategories.firstOrNull()?.id

                val cfgNow = prefs.config.value
                val classification = ruleEngine.classify(
                    bill = parsed,
                    rawText = "$rawTitle $rawContent",
                    rules = activeRules,
                    accounts = accounts,
                    fallbackCategoryId = fallbackCategoryId,
                    autoRecordEnabled = autoConfirmImport || cfgNow.autoRecordEnabled,
                    defaultWeChatAccountId = cfgNow.defaultWeChatAccountId,
                    defaultAlipayAccountId = cfgNow.defaultAlipayAccountId
                )

                val refundTargetId = if (parsed.isRefund) {
                    val thirtyDaysAgo = parsed.occurredAt - 30L * 24 * 60 * 60 * 1000
                    val recent30d = db.transactionDao().getInTimeRange(thirtyDaysAgo, parsed.occurredAt).map { it.toDomain() }
                    dedupEngine.findRefundTarget(parsed, recent30d)?.id
                } else null

                val now = System.currentTimeMillis()
                val reviewStatus = if (autoConfirmImport) ReviewStatus.CONFIRMED else classification.reviewStatus
                val tx = LedgerTransaction(
                    id = UuidV7.generate(parsed.occurredAt),
                    type = parsed.type,
                    amountCents = parsed.amountCents,
                    occurredAt = parsed.occurredAt,
                    merchant = parsed.merchant,
                    note = parsed.note,
                    categoryId = classification.categoryId,
                    accountId = classification.accountId,
                    targetAccountId = classification.targetAccountId,
                    source = parsed.source,
                    externalTxId = parsed.externalTxId,
                    cardLast4 = parsed.cardLast4,
                    bankName = parsed.bankName,
                    reviewStatus = reviewStatus,
                    excludeFromStats = classification.excludeFromStats,
                    isRefund = parsed.isRefund,
                    refundOfTransactionId = refundTargetId,
                    confidence = classification.confidence,
                    rawEventId = rawEventId,
                    rawSnippet = "$rawTitle $rawContent".trim().take(240),
                    updatedAt = now
                )
                db.transactionDao().upsert(tx.toEntity(dirty = true))
                db.rawEventDao().insert(
                    RawEventEntity(
                        id = rawEventId,
                        source = rawSource.name,
                        packageName = rawPackage,
                        sender = rawSender,
                        title = rawTitle,
                        content = rawContent,
                        rawHash = rawHash,
                        receivedAt = receivedAt,
                        parseOutcome = if (tx.reviewStatus == ReviewStatus.CONFIRMED) "AUTO_CONFIRMED" else "PENDING_REVIEW",
                        linkedTransactionId = tx.id
                    )
                )
                onLocalMutation()
                if (tx.reviewStatus == ReviewStatus.PENDING_REVIEW && !autoConfirmImport) {
                    val aiCfg = prefs.config.value.toAiConfig()
                    if (aiCfg.isReady && aiCfg.autoClassifyFallback) {
                        aiScope.launch { enrichPendingTransactionWithAi(tx.id) }
                    }
                }
                val catName = activeCategories.firstOrNull { it.id == tx.categoryId }?.name ?: "未分类"
                return IngestOutcome.Recorded(tx, catName)
            }
        }
    }

    /**
     * Feature ②: Async background AI enrichment for pending-review transactions that missed local rules.
     * Runs independently in IO scope so background switches never lose the transaction.
     */
    suspend fun enrichPendingTransactionWithAi(txId: String): Result<String> {
        val aiCfg = prefs.config.value.toAiConfig()
        if (!aiCfg.isReady) return Result.failure(IllegalStateException("未配置 AI Key"))
        val entity = db.transactionDao().getById(txId)
            ?: return Result.failure(IllegalStateException("账单不存在"))
        val tx = entity.toDomain()
        val sameTypeCats = db.categoryDao().getActive().map { it.toDomain() }.filter { it.type == tx.type }
        if (sameTypeCats.isEmpty()) return Result.failure(IllegalStateException("无可用分类"))

        val aiRes = aiClient.classifyFallback(
            config = aiCfg,
            merchant = tx.merchant,
            amountCents = tx.amountCents,
            type = tx.type,
            rawSnippet = tx.rawSnippet.ifBlank { tx.merchant },
            categoryNames = sameTypeCats.map { it.name }
        )
        return aiRes.map { suggestion ->
            val matchedCat = sameTypeCats.firstOrNull {
                it.name.equals(suggestion.category.trim(), ignoreCase = true) ||
                    suggestion.category.contains(it.name)
            }
            val cleanedMerchant = suggestion.merchant.trim().takeIf { it.length in 2..32 } ?: tx.merchant
            val aiHint = buildString {
                append("AI建议：")
                append(matchedCat?.name ?: suggestion.category)
                if (suggestion.reason.isNotBlank()) append("（${suggestion.reason}）")
                if (suggestion.suggestedKeyword.isNotBlank()) append(" · 建议规则词：${suggestion.suggestedKeyword}")
            }
            val mergedNote = listOf(tx.note, aiHint).filter { it.isNotBlank() }.distinct().joinToString(" | ")
            val updated = tx.copy(
                merchant = cleanedMerchant,
                categoryId = matchedCat?.id ?: tx.categoryId,
                note = mergedNote,
                confidence = maxOf(tx.confidence, suggestion.confidence.coerceIn(0.5f, 0.99f)),
                updatedAt = System.currentTimeMillis()
            )
            db.transactionDao().upsert(updated.toEntity(dirty = true))
            onLocalMutation()
            aiHint
        }
    }

    /**
     * Converts an OCR/AI extracted screenshot bill into a pre-filled LedgerTransaction draft
     * with matched local category & account IDs ready for one-tap user confirmation.
     */
    suspend fun buildDraftFromScreenshotBill(extracted: AiExtractedBill, rawOcrText: String): LedgerTransaction? {
        ensureSeeded()
        val amountCents = extracted.toAmountCents() ?: return null
        if (amountCents <= 0L) return null
        val type = extracted.toTransactionType()
        val cats = db.categoryDao().getActive().map { it.toDomain() }
        val accs = db.accountDao().getActive().map { it.toDomain() }

        val matchedCat = cats.firstOrNull {
            it.type == type && (it.name.equals(extracted.category.trim(), ignoreCase = true) ||
                (extracted.category.isNotBlank() && extracted.category.contains(it.name)))
        } ?: cats.firstOrNull { it.type == type }

        val parsedHint = ParsedBill(
            type = type,
            amountCents = amountCents,
            occurredAt = System.currentTimeMillis(),
            merchant = extracted.merchant.ifBlank { "截图消费" },
            source = CaptureSource.IMPORT,
            accountHint = extracted.accountHint.ifBlank { null }
        )
        val matchedAccountId = ruleEngine.resolveAccountId(parsedHint, accs)
        val now = System.currentTimeMillis()
        return LedgerTransaction(
            id = UuidV7.generate(now),
            type = type,
            amountCents = amountCents,
            occurredAt = now,
            merchant = extracted.merchant.trim().ifBlank { "截图消费" },
            note = extracted.note.trim().ifBlank { "截图识账" },
            categoryId = matchedCat?.id,
            accountId = matchedAccountId,
            source = CaptureSource.IMPORT,
            reviewStatus = ReviewStatus.CONFIRMED,
            excludeFromStats = type == TransactionType.TRANSFER,
            confidence = extracted.confidence,
            rawSnippet = rawOcrText.take(240),
            updatedAt = now
        )
    }

    private suspend fun ensureBankCardAccountIfNeeded(parsed: ParsedBill, existing: List<Account>): List<Account> {
        val last4 = parsed.cardLast4 ?: return existing
        if (existing.any { it.cardLast4 == last4 }) return existing
        val now = System.currentTimeMillis()
        val label = parsed.accountHint ?: "${parsed.bankName ?: "银行卡"}($last4)"
        val accType = if (label.contains("信用")) AccountType.CREDIT_CARD else AccountType.DEBIT_CARD
        val newEntity = AccountEntity(
            id = "acc-card-$last4",
            name = label,
            type = accType.name,
            cardLast4 = last4,
            bankName = parsed.bankName,
            initialBalanceCents = 0L,
            iconKey = if (accType == AccountType.CREDIT_CARD) "credit_card" else "bank",
            updatedAt = now,
            dirty = true
        )
        db.accountDao().upsert(newEntity)
        return existing + newEntity.toDomain()
    }

    suspend fun saveTransaction(tx: LedgerTransaction, learnRuleForMerchant: Boolean = false) {
        val now = System.currentTimeMillis()
        val updated = tx.copy(updatedAt = now)
        db.transactionDao().upsert(updated.toEntity(dirty = true))

        if (learnRuleForMerchant && updated.merchant.length >= 2 && updated.categoryId != null) {
            val existingRules = db.ruleDao().getActive()
            val duplicateRule = existingRules.any {
                it.matchPattern.equals(updated.merchant, ignoreCase = true) && it.targetCategoryId == updated.categoryId
            }
            if (!duplicateRule) {
                db.ruleDao().upsert(
                    RuleEntity(
                        id = UuidV7.generate(now),
                        name = "自动学习：${updated.merchant}",
                        matchPattern = updated.merchant,
                        isRegex = false,
                        typeFilter = updated.type.name,
                        targetCategoryId = updated.categoryId,
                        targetAccountId = updated.accountId,
                        priority = 50,
                        enabled = true,
                        updatedAt = now,
                        dirty = true
                    )
                )
            }
        }
        onLocalMutation()
    }

    /**
     * One-tap wallet balance calibration: records an ADJUSTMENT transaction so the account matches
     * the real-world balance immediately without affecting monthly expense/income charts.
     */
    suspend fun calibrateAccountBalance(accountId: String, currentComputedCents: Long, targetActualCents: Long) {
        updateWealthMarketValue(accountId, currentComputedCents, targetActualCents, recordAsProfitLoss = false)
    }

    /**
     * Updates a wallet/wealth account (e.g. Yu'ebao, Lingqiantong, Investment) to its real-world
     * market value. When recordAsProfitLoss is true, the delta is booked as 理财收益 or 理财亏损
     * so monthly investment P&L is tracked accurately without manual daily entries.
     */
    suspend fun updateWealthMarketValue(
        accountId: String,
        currentComputedCents: Long,
        targetActualCents: Long,
        recordAsProfitLoss: Boolean
    ): Long {
        val delta = targetActualCents - currentComputedCents
        if (delta == 0L) return 0L
        val now = System.currentTimeMillis()
        val accName = db.accountDao().getById(accountId)?.name ?: "账户"
        val tx = if (recordAsProfitLoss) {
            if (delta > 0L) {
                LedgerTransaction(
                    id = UuidV7.generate(now),
                    type = TransactionType.INCOME,
                    amountCents = delta,
                    occurredAt = now,
                    merchant = "$accName 收益",
                    note = "市值更新至 ¥${com.pifu.ledger.domain.model.MoneyFormat.formatPlainDecimal(targetActualCents)}",
                    categoryId = "cat-invest-gain",
                    accountId = accountId,
                    source = CaptureSource.MANUAL,
                    reviewStatus = ReviewStatus.CONFIRMED,
                    excludeFromStats = false,
                    updatedAt = now
                )
            } else {
                LedgerTransaction(
                    id = UuidV7.generate(now),
                    type = TransactionType.EXPENSE,
                    amountCents = kotlin.math.abs(delta),
                    occurredAt = now,
                    merchant = "$accName 浮动亏损",
                    note = "市值更新至 ¥${com.pifu.ledger.domain.model.MoneyFormat.formatPlainDecimal(targetActualCents)}",
                    categoryId = "cat-invest-loss",
                    accountId = accountId,
                    source = CaptureSource.MANUAL,
                    reviewStatus = ReviewStatus.CONFIRMED,
                    excludeFromStats = false,
                    updatedAt = now
                )
            }
        } else {
            LedgerTransaction(
                id = UuidV7.generate(now),
                type = TransactionType.ADJUSTMENT,
                amountCents = delta,
                occurredAt = now,
                merchant = "余额校准 · $accName",
                note = "校准后余额 ¥${com.pifu.ledger.domain.model.MoneyFormat.formatPlainDecimal(targetActualCents)}",
                categoryId = "cat-adjust",
                accountId = accountId,
                source = CaptureSource.MANUAL,
                reviewStatus = ReviewStatus.CONFIRMED,
                excludeFromStats = true,
                updatedAt = now
            )
        }
        db.transactionDao().upsert(tx.toEntity(dirty = true))
        onLocalMutation()
        return delta
    }

    // --- Fund Holdings & Live NAV Refresh ---

    suspend fun saveFundHolding(holding: FundHolding) {
        val now = System.currentTimeMillis()
        db.fundHoldingDao().upsert(holding.copy(updatedAt = now).toEntity())
    }

    suspend fun deleteFundHolding(holdingId: String) {
        val entity = db.fundHoldingDao().getById(holdingId) ?: return
        val now = System.currentTimeMillis()
        db.fundHoldingDao().upsert(entity.copy(deletedAt = now, updatedAt = now))
    }

    /**
     * Adjusts a fund holding's shares by buy/redeem amount (at latest NAV) and optionally
     * books a corresponding cash transfer so bank/Alipay wallet balance stays accurate.
     */
    suspend fun tradeFundHolding(
        holdingId: String,
        amountCents: Long,
        isBuy: Boolean,
        cashAccountId: String?
    ) {
        if (amountCents <= 0L) return
        val holding = db.fundHoldingDao().getById(holdingId)?.toDomain() ?: return
        val nav = if (holding.isMoneyFund || holding.latestNavScaled <= 0L) 10000L else holding.latestNavScaled
        val deltaSharesScaled = java.math.BigDecimal(amountCents)
            .multiply(java.math.BigDecimal(1_000_000L))
            .divide(java.math.BigDecimal(nav), 0, java.math.RoundingMode.HALF_UP)
            .longValueExact()

        val oldCostCents = holding.costCents
        val newSharesScaled = if (isBuy) {
            holding.sharesScaled + deltaSharesScaled
        } else {
            (holding.sharesScaled - deltaSharesScaled).coerceAtLeast(0L)
        }

        val newCostCents = if (isBuy) {
            oldCostCents + amountCents
        } else if (holding.sharesScaled > 0L) {
            (oldCostCents.toDouble() * (newSharesScaled.toDouble() / holding.sharesScaled.toDouble())).toLong().coerceAtLeast(0L)
        } else 0L

        val now = System.currentTimeMillis()
        db.fundHoldingDao().upsert(
            holding.copy(
                sharesScaled = newSharesScaled,
                costCents = newCostCents,
                updatedAt = now
            ).toEntity()
        )

        if (!cashAccountId.isNullOrBlank()) {
            // Adjust the cash wallet via an excluded transfer against the fund virtual ledger
            val cashName = db.accountDao().getById(cashAccountId)?.name ?: "资金账户"
            val tx = if (isBuy) {
                LedgerTransaction(
                    id = UuidV7.generate(now),
                    type = TransactionType.TRANSFER,
                    amountCents = amountCents,
                    occurredAt = now,
                    merchant = "加仓 ${holding.name}",
                    note = "从 $cashName 买入基金(${holding.code})",
                    categoryId = "cat-transfer",
                    accountId = cashAccountId,
                    targetAccountId = null, // Fund value is tracked live in fund_holdings to prevent double-counting
                    source = CaptureSource.MANUAL,
                    reviewStatus = ReviewStatus.CONFIRMED,
                    excludeFromStats = true,
                    updatedAt = now
                )
            } else {
                LedgerTransaction(
                    id = UuidV7.generate(now),
                    type = TransactionType.TRANSFER,
                    amountCents = amountCents,
                    occurredAt = now,
                    merchant = "赎回 ${holding.name}",
                    note = "基金(${holding.code})赎回至 $cashName",
                    categoryId = "cat-transfer",
                    accountId = null,
                    targetAccountId = cashAccountId,
                    source = CaptureSource.MANUAL,
                    reviewStatus = ReviewStatus.CONFIRMED,
                    excludeFromStats = true,
                    updatedAt = now
                )
            }
            db.transactionDao().upsert(tx.toEntity(dirty = true))
            onLocalMutation()
        }
    }

    suspend fun refreshAllFundQuotes(): Result<Int> {
        val holdings = db.fundHoldingDao().getActive().map { it.toDomain() }
        if (holdings.isEmpty()) return Result.success(0)
        val res = fundQuoteClient.fetchBatchQuotes(holdings.map { it.code })
        return res.map { quotes ->
            val now = System.currentTimeMillis()
            var updated = 0
            for (h in holdings) {
                val q = quotes[h.code] ?: continue
                db.fundHoldingDao().upsert(
                    h.copy(
                        name = q.name.ifBlank { h.name },
                        isMoneyFund = q.isMoneyFund,
                        latestNavScaled = q.latestNavScaled,
                        latestNavDate = q.navDate,
                        dailyChangePct = q.dailyChangePct,
                        tenThousandProfitYuan = q.tenThousandProfitYuan,
                        updatedAt = now
                    ).toEntity()
                )
                updated++
            }
            updated
        }
    }

    /**
     * Bi-directional transfer or debt repayment (e.g. Alipay -> Huabei, Debit Card -> Credit Card).
     */
    suspend fun createTransfer(
        fromAccountId: String,
        toAccountId: String,
        amountCents: Long,
        note: String = ""
    ) {
        if (fromAccountId == toAccountId || amountCents <= 0L) return
        val now = System.currentTimeMillis()
        val fromName = db.accountDao().getById(fromAccountId)?.name ?: "转出账户"
        val toName = db.accountDao().getById(toAccountId)?.name ?: "转入账户"
        val isRepay = toName.contains("花呗") || toName.contains("信用")
        val title = if (isRepay) "$fromName 还 $toName" else "$fromName → $toName"
        val tx = LedgerTransaction(
            id = UuidV7.generate(now),
            type = TransactionType.TRANSFER,
            amountCents = amountCents,
            occurredAt = now,
            merchant = title,
            note = note,
            categoryId = "cat-transfer",
            accountId = fromAccountId,
            targetAccountId = toAccountId,
            source = CaptureSource.MANUAL,
            reviewStatus = ReviewStatus.CONFIRMED,
            excludeFromStats = true,
            updatedAt = now
        )
        db.transactionDao().upsert(tx.toEntity(dirty = true))
        onLocalMutation()
    }

    suspend fun confirmReviewTransaction(
        txId: String,
        categoryId: String? = null,
        accountId: String? = null,
        learnRule: Boolean = false
    ) {
        val entity = db.transactionDao().getById(txId) ?: return
        val domain = entity.toDomain().copy(
            categoryId = categoryId ?: entity.categoryId,
            accountId = accountId ?: entity.accountId,
            reviewStatus = ReviewStatus.CONFIRMED,
            confidence = 1.0f
        )
        saveTransaction(domain, learnRuleForMerchant = learnRule)
    }

    suspend fun ignoreTransaction(txId: String) {
        val entity = db.transactionDao().getById(txId) ?: return
        val now = System.currentTimeMillis()
        db.transactionDao().upsert(
            entity.copy(
                reviewStatus = ReviewStatus.IGNORED.name,
                deletedAt = now,
                updatedAt = now,
                dirty = true
            )
        )
        onLocalMutation()
    }

    suspend fun softDeleteTransaction(txId: String) {
        val entity = db.transactionDao().getById(txId) ?: return
        val now = System.currentTimeMillis()
        db.transactionDao().upsert(entity.copy(deletedAt = now, updatedAt = now, dirty = true))
        onLocalMutation()
    }

    suspend fun getTransactionById(txId: String): LedgerTransaction? =
        db.transactionDao().getById(txId)?.toDomain()

    suspend fun saveRule(rule: CategoryRule) {
        val now = System.currentTimeMillis()
        db.ruleDao().upsert(rule.copy(updatedAt = now).toEntity(dirty = true))
        onLocalMutation()
    }

    suspend fun deleteRule(ruleId: String) {
        val entity = db.ruleDao().getById(ruleId) ?: return
        val now = System.currentTimeMillis()
        db.ruleDao().upsert(entity.copy(deletedAt = now, updatedAt = now, dirty = true))
        onLocalMutation()
    }

    suspend fun saveAccount(account: Account) {
        val now = System.currentTimeMillis()
        db.accountDao().upsert(account.copy(updatedAt = now).toEntity(dirty = true))
        onLocalMutation()
    }

    suspend fun deleteAccount(accountId: String) {
        val entity = db.accountDao().getById(accountId) ?: return
        val now = System.currentTimeMillis()
        db.accountDao().upsert(entity.copy(deletedAt = now, updatedAt = now, dirty = true))
        onLocalMutation()
    }

    // --- Recurring Bills / Subscriptions ---

    suspend fun saveRecurringBill(bill: RecurringBill) {
        val now = System.currentTimeMillis()
        db.recurringBillDao().upsert(bill.copy(updatedAt = now).toEntity())
    }

    suspend fun deleteRecurringBill(billId: String) {
        val entity = db.recurringBillDao().getById(billId) ?: return
        val now = System.currentTimeMillis()
        db.recurringBillDao().upsert(entity.copy(deletedAt = now, updatedAt = now))
    }

    suspend fun recordRecurringBillForMonth(billId: String, yearMonthStr: String) {
        val bill = db.recurringBillDao().getById(billId)?.toDomain() ?: return
        val now = System.currentTimeMillis()
        val tx = LedgerTransaction(
            id = UuidV7.generate(now),
            type = bill.type,
            amountCents = bill.amountCents,
            occurredAt = now,
            merchant = bill.name,
            note = listOf("周期账单($yearMonthStr)", bill.note).filter { it.isNotBlank() }.joinToString(" · "),
            categoryId = bill.categoryId,
            accountId = bill.accountId,
            source = CaptureSource.MANUAL,
            reviewStatus = ReviewStatus.CONFIRMED,
            updatedAt = now
        )
        db.transactionDao().upsert(tx.toEntity(dirty = true))
        db.recurringBillDao().upsert(bill.copy(lastRecordedMonth = yearMonthStr, updatedAt = now).toEntity())
        onLocalMutation()
    }

    // --- Savings Goals ---

    suspend fun saveSavingsGoal(goal: SavingsGoal) {
        val now = System.currentTimeMillis()
        db.savingsGoalDao().upsert(goal.copy(updatedAt = now).toEntity())
    }

    suspend fun updateSavingsGoalAmount(goalId: String, deltaCents: Long) {
        val goal = db.savingsGoalDao().getById(goalId)?.toDomain() ?: return
        val now = System.currentTimeMillis()
        val next = (goal.currentAmountCents + deltaCents).coerceAtLeast(0L)
        db.savingsGoalDao().upsert(goal.copy(currentAmountCents = next, updatedAt = now).toEntity())
    }

    suspend fun deleteSavingsGoal(goalId: String) {
        val entity = db.savingsGoalDao().getById(goalId) ?: return
        val now = System.currentTimeMillis()
        db.savingsGoalDao().upsert(entity.copy(deletedAt = now, updatedAt = now))
    }

    // --- Local Backup & Restore (SAF JSON) ---

    suspend fun exportLocalBackupJson(): String {
        val snapshot = LocalBackupSnapshot(
            exportedAt = System.currentTimeMillis(),
            monthlyBudgetCents = prefs.config.value.monthlyBudgetCents,
            accounts = db.accountDao().getAll().map {
                BackupAccount(
                    it.id, it.name, it.type, it.cardLast4, it.bankName, it.initialBalanceCents,
                    it.creditLimitCents, it.billingDay, it.repaymentDay, it.includeInNetWorth,
                    it.iconKey, it.updatedAt, it.deletedAt
                )
            },
            categories = db.categoryDao().getAll().map {
                BackupCategory(it.id, it.name, it.type, it.iconKey, it.colorHex, it.sortOrder, it.updatedAt, it.deletedAt)
            },
            rules = db.ruleDao().getAll().map {
                BackupRule(
                    it.id, it.name, it.matchPattern, it.isRegex, it.sourceFilter, it.typeFilter,
                    it.minAmountCents, it.maxAmountCents, it.targetCategoryId, it.targetAccountId,
                    it.priority, it.enabled, it.updatedAt, it.deletedAt
                )
            },
            transactions = db.transactionDao().getAll().map {
                BackupTransaction(
                    it.id, it.type, it.amountCents, it.occurredAt, it.merchant, it.note,
                    it.categoryId, it.accountId, it.targetAccountId, it.source, it.externalTxId,
                    it.cardLast4, it.bankName, it.reviewStatus, it.excludeFromStats, it.isRefund,
                    it.refundOfTransactionId, it.confidence, it.rawSnippet, it.updatedAt, it.deletedAt
                )
            },
            recurringBills = db.recurringBillDao().getActive().map {
                BackupRecurringBill(
                    it.id, it.name, it.type, it.amountCents, it.dayOfMonth, it.categoryId,
                    it.accountId, it.note, it.lastRecordedMonth, it.enabled, it.updatedAt, it.deletedAt
                )
            },
            savingsGoals = db.savingsGoalDao().getActive().map {
                BackupSavingsGoal(
                    it.id, it.name, it.targetAmountCents, it.currentAmountCents,
                    it.deadlineDate, it.iconKey, it.note, it.updatedAt, it.deletedAt
                )
            },
            fundHoldings = db.fundHoldingDao().getActive().map {
                BackupFundHolding(
                    it.id, it.code, it.name, it.isMoneyFund, it.sharesScaled, it.costCents,
                    it.latestNavScaled, it.latestNavDate, it.dailyChangePct, it.tenThousandProfitYuan,
                    it.note, it.updatedAt, it.deletedAt
                )
            }
        )
        return backupJson.encodeToString(snapshot)
    }

    suspend fun restoreLocalBackupJson(rawJson: String): Int {
        val snap = backupJson.decodeFromString<LocalBackupSnapshot>(rawJson)
        if (snap.monthlyBudgetCents > 0L) {
            prefs.updateMonthlyBudget(snap.monthlyBudgetCents)
        }
        if (snap.accounts.isNotEmpty()) {
            db.accountDao().upsertAll(snap.accounts.map {
                AccountEntity(
                    it.id, it.name, it.type, it.cardLast4, it.bankName, it.initialBalanceCents,
                    it.creditLimitCents, it.billingDay, it.repaymentDay, it.includeInNetWorth,
                    it.iconKey, it.updatedAt, it.deletedAt, dirty = true
                )
            })
        }
        if (snap.categories.isNotEmpty()) {
            db.categoryDao().upsertAll(snap.categories.map {
                CategoryEntity(it.id, it.name, it.type, it.iconKey, it.colorHex, it.sortOrder, it.updatedAt, it.deletedAt, dirty = true)
            })
        }
        if (snap.rules.isNotEmpty()) {
            db.ruleDao().upsertAll(snap.rules.map {
                RuleEntity(
                    it.id, it.name, it.matchPattern, it.isRegex, it.sourceFilter, it.typeFilter,
                    it.minAmountCents, it.maxAmountCents, it.targetCategoryId, it.targetAccountId,
                    false, it.priority, it.enabled, it.updatedAt, it.deletedAt, dirty = true
                )
            })
        }
        if (snap.transactions.isNotEmpty()) {
            db.transactionDao().upsertAll(snap.transactions.map {
                TransactionEntity(
                    it.id, it.type, it.amountCents, it.occurredAt, it.merchant, it.note,
                    it.categoryId, it.accountId, it.targetAccountId, it.source, it.externalTxId,
                    it.cardLast4, it.bankName, it.reviewStatus, it.excludeFromStats, false,
                    it.isRefund, it.refundOfTransactionId, it.confidence, null, it.rawSnippet,
                    it.updatedAt, it.deletedAt, dirty = true
                )
            })
        }
        if (snap.recurringBills.isNotEmpty()) {
            db.recurringBillDao().upsertAll(snap.recurringBills.map {
                RecurringBillEntity(
                    it.id, it.name, it.type, it.amountCents, it.dayOfMonth, it.categoryId,
                    it.accountId, it.note, it.lastRecordedMonth, it.enabled, it.updatedAt, it.deletedAt
                )
            })
        }
        if (snap.savingsGoals.isNotEmpty()) {
            db.savingsGoalDao().upsertAll(snap.savingsGoals.map {
                SavingsGoalEntity(
                    it.id, it.name, it.targetAmountCents, it.currentAmountCents,
                    it.deadlineDate, it.iconKey, it.note, it.updatedAt, it.deletedAt
                )
            })
        }
        if (snap.fundHoldings.isNotEmpty()) {
            db.fundHoldingDao().upsertAll(snap.fundHoldings.map {
                FundHoldingEntity(
                    it.id, it.code, it.name, it.isMoneyFund, it.sharesScaled, it.costCents,
                    it.latestNavScaled, it.latestNavDate, it.dailyChangePct, it.tenThousandProfitYuan,
                    it.note, it.updatedAt, it.deletedAt
                )
            })
        }
        onLocalMutation()
        return snap.transactions.size
    }

    private fun sha256(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
