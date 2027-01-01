package com.pifu.ledger.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts WHERE deletedAt IS NULL ORDER BY id ASC")
    fun observeActive(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE deletedAt IS NULL")
    suspend fun getActive(): List<AccountEntity>

    @Query("SELECT * FROM accounts")
    suspend fun getAll(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getById(id: String): AccountEntity?

    @Query("SELECT * FROM accounts WHERE dirty = 1")
    suspend fun getDirty(): List<AccountEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AccountEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<AccountEntity>)

    @Query("UPDATE accounts SET dirty = 0 WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<String>)
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories WHERE deletedAt IS NULL ORDER BY sortOrder ASC, id ASC")
    fun observeActive(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE deletedAt IS NULL ORDER BY sortOrder ASC")
    suspend fun getActive(): List<CategoryEntity>

    @Query("SELECT * FROM categories")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getById(id: String): CategoryEntity?

    @Query("SELECT * FROM categories WHERE dirty = 1")
    suspend fun getDirty(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<CategoryEntity>)

    @Query("UPDATE categories SET dirty = 0 WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<String>)
}

@Dao
interface RuleDao {
    @Query("SELECT * FROM rules WHERE deletedAt IS NULL ORDER BY priority DESC, updatedAt DESC")
    fun observeActive(): Flow<List<RuleEntity>>

    @Query("SELECT * FROM rules WHERE deletedAt IS NULL ORDER BY priority DESC")
    suspend fun getActive(): List<RuleEntity>

    @Query("SELECT * FROM rules")
    suspend fun getAll(): List<RuleEntity>

    @Query("SELECT * FROM rules WHERE id = :id")
    suspend fun getById(id: String): RuleEntity?

    @Query("SELECT * FROM rules WHERE dirty = 1")
    suspend fun getDirty(): List<RuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<RuleEntity>)

    @Query("UPDATE rules SET dirty = 0 WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<String>)
}

@Dao
interface TransactionDao {
    @Query(
        """
        SELECT * FROM transactions
        WHERE deletedAt IS NULL AND reviewStatus = 'CONFIRMED'
        ORDER BY occurredAt DESC
        """
    )
    fun observeConfirmed(): Flow<List<TransactionEntity>>

    @Query(
        """
        SELECT * FROM transactions
        WHERE deletedAt IS NULL AND reviewStatus = 'PENDING_REVIEW'
        ORDER BY occurredAt DESC
        """
    )
    fun observePendingReview(): Flow<List<TransactionEntity>>

    @Query("SELECT COUNT(*) FROM transactions WHERE deletedAt IS NULL AND reviewStatus = 'PENDING_REVIEW'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM transactions")
    suspend fun getAll(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE deletedAt IS NULL AND source = :source AND externalTxId = :externalTxId LIMIT 1")
    suspend fun findByExternalId(source: String, externalTxId: String): TransactionEntity?

    @Query(
        """
        SELECT * FROM transactions
        WHERE deletedAt IS NULL AND occurredAt BETWEEN :fromMs AND :toMs
        ORDER BY occurredAt DESC
        """
    )
    suspend fun getInTimeRange(fromMs: Long, toMs: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE dirty = 1")
    suspend fun getDirty(): List<TransactionEntity>

    @Query("SELECT COUNT(*) FROM transactions WHERE dirty = 1")
    fun observeDirtyCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<TransactionEntity>)

    @Query("UPDATE transactions SET dirty = 0 WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<String>)
}

@Dao
interface RecurringBillDao {
    @Query("SELECT * FROM recurring_bills WHERE deletedAt IS NULL ORDER BY dayOfMonth ASC, updatedAt DESC")
    fun observeActive(): Flow<List<RecurringBillEntity>>

    @Query("SELECT * FROM recurring_bills WHERE deletedAt IS NULL")
    suspend fun getActive(): List<RecurringBillEntity>

    @Query("SELECT * FROM recurring_bills WHERE id = :id")
    suspend fun getById(id: String): RecurringBillEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecurringBillEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<RecurringBillEntity>)
}

@Dao
interface SavingsGoalDao {
    @Query("SELECT * FROM savings_goals WHERE deletedAt IS NULL ORDER BY updatedAt DESC")
    fun observeActive(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals WHERE deletedAt IS NULL")
    suspend fun getActive(): List<SavingsGoalEntity>

    @Query("SELECT * FROM savings_goals WHERE id = :id")
    suspend fun getById(id: String): SavingsGoalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SavingsGoalEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<SavingsGoalEntity>)
}

@Dao
interface FundHoldingDao {
    @Query("SELECT * FROM fund_holdings WHERE deletedAt IS NULL ORDER BY updatedAt DESC")
    fun observeActive(): Flow<List<FundHoldingEntity>>

    @Query("SELECT * FROM fund_holdings WHERE deletedAt IS NULL")
    suspend fun getActive(): List<FundHoldingEntity>

    @Query("SELECT * FROM fund_holdings WHERE id = :id")
    suspend fun getById(id: String): FundHoldingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FundHoldingEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<FundHoldingEntity>)
}

@Dao
interface RawEventDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: RawEventEntity)

    @Query("SELECT COUNT(*) FROM raw_events WHERE rawHash = :rawHash AND receivedAt >= :sinceMs")
    suspend fun countRecentByHash(rawHash: String, sinceMs: Long): Int

    @Query("SELECT * FROM raw_events ORDER BY receivedAt DESC LIMIT 50")
    fun observeRecent(): Flow<List<RawEventEntity>>
}
