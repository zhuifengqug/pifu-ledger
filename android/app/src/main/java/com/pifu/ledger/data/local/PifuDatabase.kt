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
        FundHoldingEntity::class,
        RawEventEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class PifuDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun ruleDao(): RuleDao
    abstract fun transactionDao(): TransactionDao
    abstract fun recurringBillDao(): RecurringBillDao
    abstract fun savingsGoalDao(): SavingsGoalDao
    abstract fun fundHoldingDao(): FundHoldingDao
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

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS fund_holdings (
                        id TEXT NOT NULL PRIMARY KEY,
                        code TEXT NOT NULL,
                        name TEXT NOT NULL,
                        isMoneyFund INTEGER NOT NULL DEFAULT 0,
                        sharesScaled INTEGER NOT NULL,
                        costCents INTEGER NOT NULL,
                        latestNavScaled INTEGER NOT NULL,
                        latestNavDate TEXT NOT NULL DEFAULT '',
                        dailyChangePct REAL NOT NULL DEFAULT 0.0,
                        tenThousandProfitYuan REAL NOT NULL DEFAULT 0.0,
                        note TEXT NOT NULL DEFAULT '',
                        updatedAt INTEGER NOT NULL,
                        deletedAt INTEGER
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_fund_holdings_code ON fund_holdings(code)")
            }
        }

        fun create(context: Context): PifuDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                PifuDatabase::class.java,
                DB_NAME
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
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
        AccountEntity("acc-fund", "基金账户", AccountType.INVESTMENT.name, iconKey = "trending_up", updatedAt = SEED_TIME),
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
        CategoryEntity("cat-invest-loss", "理财亏损", TransactionType.EXPENSE.name, "trending_down", 0xFFDC2626, 90, SEED_TIME),
        CategoryEntity("cat-other-exp", "其他支出", TransactionType.EXPENSE.name, "category", 0xFF64748B, 99, SEED_TIME),

        CategoryEntity("cat-salary", "工资", TransactionType.INCOME.name, "payments", 0xFF257A57, 1, SEED_TIME),
        CategoryEntity("cat-bonus", "生活费/奖金", TransactionType.INCOME.name, "emoji_events", 0xFF059669, 2, SEED_TIME),
        CategoryEntity("cat-invest-gain", "理财收益", TransactionType.INCOME.name, "trending_up", 0xFF059669, 3, SEED_TIME),
        CategoryEntity("cat-refund", "退款返还", TransactionType.INCOME.name, "replay", 0xFF0891B2, 4, SEED_TIME),
        CategoryEntity("cat-other-inc", "其他收入", TransactionType.INCOME.name, "savings", 0xFF2F7D6D, 99, SEED_TIME),

        CategoryEntity("cat-transfer", "账户互转", TransactionType.TRANSFER.name, "swap_horiz", 0xFF64748B, 1, SEED_TIME),
        CategoryEntity("cat-adjust", "余额校准", TransactionType.ADJUSTMENT.name, "tune", 0xFF64748B, 2, SEED_TIME)
    )

    fun defaultRules(): List<RuleEntity> = listOf(
        // 餐饮：外卖实体名 / 咖啡奶茶 / 快餐连锁 / 食堂零食 / 生鲜水果
        RuleEntity("rule-food", "餐饮外卖平台", "美团|三快在线|饿了么|拉扎斯|京东秒送|达达|蜂鸟|大众点评", targetCategoryId = "cat-food", typeFilter = TransactionType.EXPENSE.name, priority = 25, updatedAt = SEED_TIME),
        RuleEntity("rule-food-drink", "咖啡奶茶饮品", "瑞幸|星巴克|库迪|Manner|喜茶|霸王茶姬|蜜雪冰城|蜜雪|茶百道|古茗|沪上阿姨|一点点|奈雪|书亦|益禾堂|茶颜悦色|爷爷不泡茶|茉莉奶白|柠檬茶|咖啡|奶茶|饮品", targetCategoryId = "cat-food", typeFilter = TransactionType.EXPENSE.name, priority = 25, updatedAt = SEED_TIME),
        RuleEntity("rule-food-chain", "快餐连锁小吃", "麦当劳|肯德基|KFC|汉堡王|塔斯汀|华莱士|必胜客|达美乐|萨莉亚|吉野家|真功夫|老乡鸡|乡村基|大米先生|沙县|兰州拉面|杨国福|张亮麻辣烫|米村拌饭|夸父|正新鸡排|绝味|周黑鸭|紫燕|海底捞|半天妖", targetCategoryId = "cat-food", typeFilter = TransactionType.EXPENSE.name, priority = 24, updatedAt = SEED_TIME),
        RuleEntity("rule-food-canteen", "食堂餐馆与零食", "食堂|饭堂|餐饮中心|校园卡|一卡通|饭卡|早餐|早点|包子|豆浆|面馆|粉店|米粉|螺蛳粉|米线|馄饨|饺子|烧烤|火锅|烤肉|烤鱼|饭店|餐厅|小炒|快餐|麻辣烫|零食很忙|赵一鸣|好想来|良品铺子|三只松鼠|来伊份|面包|烘焙|好利来|鲍师傅|罗森|全家|7-11|711|美宜佳|便利蜂", targetCategoryId = "cat-food", typeFilter = TransactionType.EXPENSE.name, priority = 24, updatedAt = SEED_TIME),
        RuleEntity("rule-food-fresh", "生鲜买菜水果", "盒马|叮咚买菜|朴朴|小象超市|百果园|鲜丰水果|水果|菜市场|生鲜|农贸", targetCategoryId = "cat-food", typeFilter = TransactionType.EXPENSE.name, priority = 22, updatedAt = SEED_TIME),

        // 交通：公交地铁 / 网约车单车 / 火车飞机加油停车
        RuleEntity("rule-transport", "地铁公交出行", "地铁|公交|乘车码|乘车|羊城通|深圳通|上海公共交通|北京一卡通|天府通|杭州通|琴岛通|轨道交通|通卡|BRT", targetCategoryId = "cat-transport", typeFilter = TransactionType.EXPENSE.name, priority = 28, updatedAt = SEED_TIME),
        RuleEntity("rule-transport-ride", "打车与共享单车", "滴滴|花小猪|高德打车|曹操出行|曹操|T3出行|T3|享道|如祺|首汽|哈啰|青桔|美团单车|美团骑行|松果|小遛|共享单车|电动车充电|小绿人|驴充充", targetCategoryId = "cat-transport", typeFilter = TransactionType.EXPENSE.name, priority = 26, updatedAt = SEED_TIME),
        RuleEntity("rule-transport-long", "火车航空加油停车", "铁路12306|12306|中国铁路|携程|去哪儿|飞猪|同程|南方航空|东方航空|中国国航|春秋航空|吉祥航空|中石化|中国石化|中石油|中国石油|壳牌|加油站|特来电|星星充电|高速|ETC|停车|泊车|捷停车|ETCP", targetCategoryId = "cat-transport", typeFilter = TransactionType.EXPENSE.name, priority = 25, updatedAt = SEED_TIME),

        // 购物：电商平台 / 服饰鞋包数码
        RuleEntity("rule-shopping", "电商网购平台", "淘宝|天猫|京东|拼多多|上海寻梦|抖音商城|快手小店|唯品会|小红书|闲鱼|得物|识货|小米有品|网易严选|亚马逊|当当|苏宁", targetCategoryId = "cat-shopping", typeFilter = TransactionType.EXPENSE.name, priority = 18, updatedAt = SEED_TIME),
        RuleEntity("rule-shopping-brand", "服饰数码潮玩", "优衣库|ZARA|无印良品|MUJI|耐克|Nike|阿迪达斯|Adidas|安踏|李宁|迪卡侬|海澜之家|森马|名创优品|泡泡玛特|苹果|Apple|华为|OPPO|一加|小米之家|大疆|联想|罗技", targetCategoryId = "cat-shopping", typeFilter = TransactionType.EXPENSE.name, priority = 21, updatedAt = SEED_TIME),

        // 日用：超市百货 / 快递打印生活服务
        RuleEntity("rule-daily", "商超便利百货", "山姆|沃尔玛|永辉|大润发|物美|华润万家|奥乐齐|Costco|屈臣氏|丝芙兰|超市|便利店|百货|五金|生活馆|杂货", targetCategoryId = "cat-daily", typeFilter = TransactionType.EXPENSE.name, priority = 20, updatedAt = SEED_TIME),
        RuleEntity("rule-daily-service", "快递打印理发洗衣", "顺丰|菜鸟|中通|圆通|韵达|申通|极兔|京东快递|邮政EMS|丰巢|快递|打印|复印|照相|理发|美发|造型|洗衣|干洗|修鞋|配钥匙", targetCategoryId = "cat-daily", typeFilter = TransactionType.EXPENSE.name, priority = 24, updatedAt = SEED_TIME),

        // 居住：房租水电网 / 话费流量
        RuleEntity("rule-housing", "房租物业水电燃气", "房租|租金|自如|链家|贝壳|我爱我家|物业|宿费|住宿费|电费|水费|燃气|供暖|国家电网|南方电网|水务|华润燃气", targetCategoryId = "cat-housing", typeFilter = TransactionType.EXPENSE.name, priority = 28, updatedAt = SEED_TIME),
        RuleEntity("rule-housing-telecom", "话费宽带校园网", "中国移动|中国联通|中国电信|中国广电|话费|手机充值|流量包|宽带|校园网", targetCategoryId = "cat-housing", typeFilter = TransactionType.EXPENSE.name, priority = 28, updatedAt = SEED_TIME),

        // 娱乐：影音会员网盘 / 游戏电影演出
        RuleEntity("rule-ent", "影音会员与网盘", "腾讯视频|爱奇艺|优酷|芒果TV|哔哩哔哩|B站|Bilibili|网易云|QQ音乐|酷狗|酷我|Spotify|Apple Music|百度网盘|夸克网盘|阿里云盘|iCloud|喜马拉雅|微信读书|起点|晋江|知乎盐选", targetCategoryId = "cat-entertainment", typeFilter = TransactionType.EXPENSE.name, priority = 23, updatedAt = SEED_TIME),
        RuleEntity("rule-ent-game", "游戏电影与休闲", "Steam|米哈游|腾讯游戏|网易游戏|王者荣耀|和平精英|原神|崩坏|绝区零|英雄联盟|PlayStation|Nintendo|Xbox|Epic|猫眼|淘票票|万达影城|CGV|电影|大麦|秀动|摩天轮|剧本杀|密室|KTV|台球|网吧|网咖|游乐场|迪士尼|环球影城", targetCategoryId = "cat-entertainment", typeFilter = TransactionType.EXPENSE.name, priority = 25, updatedAt = SEED_TIME),

        // 学习：书店教材考试 / AI 与云工具
        RuleEntity("rule-study-edu", "书籍课程与考试", "书店|新华书店|西西弗|购书|教材|知网|万方|维普|慕课|网易云课堂|腾讯课堂|得到|极客时间|新东方|粉笔|中公|华图|四六级|考研|雅思|托福|驾校|报名费|学费|考试", targetCategoryId = "cat-study", typeFilter = TransactionType.EXPENSE.name, priority = 26, updatedAt = SEED_TIME),
        RuleEntity("rule-study-tech", "AI与开发云服务", "OpenAI|ChatGPT|Claude|Cursor|GitHub|DeepSeek|腾讯云|阿里云|Cloudflare|域名|服务器|VPS|API", targetCategoryId = "cat-study", typeFilter = TransactionType.EXPENSE.name, priority = 26, updatedAt = SEED_TIME),

        // 医疗健康
        RuleEntity("rule-med", "医院药店与体检", "医院|口腔|牙科|眼科|皮肤科|诊所|卫生院|社康|药房|药店|大参林|益丰|老百姓大药房|海王星辰|一心堂|叮当快药|京东健康|阿里健康|美年大健康|体检|疫苗|医保|挂号", targetCategoryId = "cat-medical", typeFilter = TransactionType.EXPENSE.name, priority = 27, updatedAt = SEED_TIME),

        // 人情社交
        RuleEntity("rule-social", "鲜花礼物与人情", "礼金|份子|鲜花|花店|蛋糕|礼物|伴手礼|请客", targetCategoryId = "cat-social", typeFilter = TransactionType.EXPENSE.name, priority = 21, updatedAt = SEED_TIME),

        // 收入：工资 / 生活费奖学金 / 理财收益
        RuleEntity("rule-salary", "工资与实习劳务", "工资|代发|薪资|劳务|兼职|实习|津贴", targetCategoryId = "cat-salary", typeFilter = TransactionType.INCOME.name, priority = 30, updatedAt = SEED_TIME),
        RuleEntity("rule-invest-gain", "余额宝零钱通与基金收益", "余额宝收益|零钱通收益|理财通收益|昨日收益|理财收益|基金分红|万份收益", targetCategoryId = "cat-invest-gain", typeFilter = TransactionType.INCOME.name, priority = 32, updatedAt = SEED_TIME),
        RuleEntity("rule-bonus", "生活费奖学金与收益", "生活费|奖学金|助学金|奖金|分红|利息|结息|收益|返现|补贴", targetCategoryId = "cat-bonus", typeFilter = TransactionType.INCOME.name, priority = 28, updatedAt = SEED_TIME),

        // 内部转账、还款与基金申赎
        RuleEntity("rule-transfer", "内部划转与还款", "零钱通|余额宝|花呗还款|白条还款|信用卡还款|自动还款|提现|充值|本人账户|基金买入|基金申购|基金定投|基金赎回|基金卖出|理财通", targetCategoryId = "cat-transfer", typeFilter = TransactionType.TRANSFER.name, priority = 32, updatedAt = SEED_TIME)
    )
}
