package com.pifu.ledger.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.pifu.ledger.domain.model.AccountType
import com.pifu.ledger.domain.model.TransactionType

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        RuleEntity::class,
        TransactionEntity::class,
        RecurringBillEntity::class,
        SavingsGoalEntity::class,
        RawEventEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class PifuDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun ruleDao(): RuleDao
    abstract fun transactionDao(): TransactionDao
    abstract fun recurringBillDao(): RecurringBillDao
    abstract fun savingsGoalDao(): SavingsGoalDao
    abstract fun rawEventDao(): RawEventDao

    companion object {
        private const val DB_NAME = "pifu_ledger.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN creditLimitCents INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE accounts ADD COLUMN billingDay INTEGER")
                db.execSQL("ALTER TABLE accounts ADD COLUMN repaymentDay INTEGER")
                db.execSQL("ALTER TABLE accounts ADD COLUMN includeInNetWorth INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE accounts ADD COLUMN iconKey TEXT NOT NULL DEFAULT 'wallet'")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS recurring_bills (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        type TEXT NOT NULL,
                        amountCents INTEGER NOT NULL,
                        dayOfMonth INTEGER NOT NULL,
                        categoryId TEXT,
                        accountId TEXT,
                        note TEXT NOT NULL,
                        lastRecordedMonth TEXT,
                        enabled INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        deletedAt INTEGER
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS savings_goals (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        targetAmountCents INTEGER NOT NULL,
                        currentAmountCents INTEGER NOT NULL,
                        deadlineDate TEXT,
                        iconKey TEXT NOT NULL,
                        note TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        deletedAt INTEGER
                    )
                    """.trimIndent()
                )
            }
        }

        fun create(context: Context): PifuDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                PifuDatabase::class.java,
                DB_NAME
            )
                .addMigrations(MIGRATION_1_2)
                .build()
        }
    }
}

object DefaultSeedData {
    private const val SEED_TIME = 1735689600000L

    fun defaultAccounts(): List<AccountEntity> = listOf(
        AccountEntity("acc-wechat", "微信零钱", AccountType.WECHAT.name, iconKey = "wechat", updatedAt = SEED_TIME),
        AccountEntity("acc-lingqiantong", "零钱通", AccountType.WECHAT.name, iconKey = "savings", updatedAt = SEED_TIME),
        AccountEntity("acc-alipay", "支付宝", AccountType.ALIPAY.name, iconKey = "alipay", updatedAt = SEED_TIME),
        AccountEntity("acc-yuebao", "余额宝", AccountType.ALIPAY.name, iconKey = "savings", updatedAt = SEED_TIME),
        AccountEntity(
            id = "acc-huabei",
            name = "花呗",
            type = AccountType.CREDIT_CARD.name,
            creditLimitCents = 0L,
            billingDay = 1,
            repaymentDay = 9,
            iconKey = "credit_card",
            updatedAt = SEED_TIME
        ),
        AccountEntity("acc-bank-default", "储蓄卡", AccountType.DEBIT_CARD.name, iconKey = "bank", updatedAt = SEED_TIME),
        AccountEntity("acc-cash", "现金", AccountType.CASH.name, iconKey = "cash", updatedAt = SEED_TIME)
    )

    fun defaultCategories(): List<CategoryEntity> = listOf(
        CategoryEntity("cat-food", "餐饮", TransactionType.EXPENSE.name, "restaurant", 0xFFD97706, 1, SEED_TIME),
        CategoryEntity("cat-transport", "交通", TransactionType.EXPENSE.name, "directions_subway", 0xFF2563EB, 2, SEED_TIME),
        CategoryEntity("cat-shopping", "购物", TransactionType.EXPENSE.name, "shopping_bag", 0xFFDB2777, 3, SEED_TIME),
        CategoryEntity("cat-daily", "日用", TransactionType.EXPENSE.name, "home", 0xFF2F7D6D, 4, SEED_TIME),
        CategoryEntity("cat-housing", "居住", TransactionType.EXPENSE.name, "apartment", 0xFF6D28D9, 5, SEED_TIME),
        CategoryEntity("cat-entertainment", "娱乐", TransactionType.EXPENSE.name, "sports_esports", 0xFF7C3AED, 6, SEED_TIME),
        CategoryEntity("cat-medical", "医疗", TransactionType.EXPENSE.name, "medical_services", 0xFFDC2626, 7, SEED_TIME),
        CategoryEntity("cat-study", "学习", TransactionType.EXPENSE.name, "menu_book", 0xFF0284C7, 8, SEED_TIME),
        CategoryEntity("cat-social", "人情", TransactionType.EXPENSE.name, "card_giftcard", 0xFFEA580C, 9, SEED_TIME),
        CategoryEntity("cat-other-exp", "其他支出", TransactionType.EXPENSE.name, "category", 0xFF64748B, 99, SEED_TIME),

        CategoryEntity("cat-salary", "工资", TransactionType.INCOME.name, "payments", 0xFF257A57, 1, SEED_TIME),
        CategoryEntity("cat-bonus", "生活费/奖金", TransactionType.INCOME.name, "emoji_events", 0xFF059669, 2, SEED_TIME),
        CategoryEntity("cat-refund", "退款返还", TransactionType.INCOME.name, "replay", 0xFF0891B2, 3, SEED_TIME),
        CategoryEntity("cat-other-inc", "其他收入", TransactionType.INCOME.name, "savings", 0xFF2F7D6D, 99, SEED_TIME),

        CategoryEntity("cat-transfer", "账户互转", TransactionType.TRANSFER.name, "swap_horiz", 0xFF64748B, 1, SEED_TIME),
        CategoryEntity("cat-adjust", "余额校准", TransactionType.ADJUSTMENT.name, "tune", 0xFF64748B, 2, SEED_TIME)
    )

    fun defaultRules(): List<RuleEntity> = listOf(
        RuleEntity("rule-food", "餐饮外卖", "美团|饿了么|瑞幸|星巴克|麦当劳|肯德基|喜茶|霸王茶姬|蜜雪|餐饮|饭店|面馆|奶茶|咖啡|食堂|火锅|烧烤|早餐", targetCategoryId = "cat-food", typeFilter = TransactionType.EXPENSE.name, priority = 20, updatedAt = SEED_TIME),
        RuleEntity("rule-transport", "交通出行", "地铁|公交|滴滴|高德打车|曹操|T3|铁路12306|中国铁路|加油|石化|石油|高速|ETC|单车|哈啰|青桔|乘车", targetCategoryId = "cat-transport", typeFilter = TransactionType.EXPENSE.name, priority = 20, updatedAt = SEED_TIME),
        RuleEntity("rule-shopping", "网购消费", "淘宝|天猫|京东|拼多多|抖音商城|唯品会|小红书|小米有品|得物|苹果", targetCategoryId = "cat-shopping", typeFilter = TransactionType.EXPENSE.name, priority = 15, updatedAt = SEED_TIME),
        RuleEntity("rule-daily", "超市日用", "盒马|山姆|沃尔玛|永辉|全家|7-11|罗森|便利店|超市|屈臣氏|名创优品|顺丰|菜鸟|快递", targetCategoryId = "cat-daily", typeFilter = TransactionType.EXPENSE.name, priority = 15, updatedAt = SEED_TIME),
        RuleEntity("rule-housing", "房租水电通信", "房租|物业|电费|水费|燃气|国家电网|中国移动|中国联通|中国电信|宽带|话费", targetCategoryId = "cat-housing", typeFilter = TransactionType.EXPENSE.name, priority = 25, updatedAt = SEED_TIME),
        RuleEntity("rule-ent", "影音娱乐", "腾讯视频|爱奇艺|哔哩哔哩|B站|网易云|QQ音乐|Steam|电影|猫眼|淘票票|大麦|游戏", targetCategoryId = "cat-entertainment", typeFilter = TransactionType.EXPENSE.name, priority = 15, updatedAt = SEED_TIME),
        RuleEntity("rule-med", "医疗健康", "医院|药房|药店|体检|医保|诊所|口腔", targetCategoryId = "cat-medical", typeFilter = TransactionType.EXPENSE.name, priority = 20, updatedAt = SEED_TIME),
        RuleEntity("rule-salary", "工资收入", "工资|代发|薪资", targetCategoryId = "cat-salary", typeFilter = TransactionType.INCOME.name, priority = 30, updatedAt = SEED_TIME),
        RuleEntity("rule-transfer", "内部划转与还款", "零钱通|余额宝|花呗还款|信用卡还款|提现", targetCategoryId = "cat-transfer", typeFilter = TransactionType.TRANSFER.name, priority = 30, updatedAt = SEED_TIME)
    )
}
