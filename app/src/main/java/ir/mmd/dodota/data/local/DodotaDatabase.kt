package ir.mmd.dodota.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import ir.mmd.dodota.data.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import java.io.File

data class MigrationFailureInfo(
    val fromVersion: Int,
    val toVersion: Int,
    val errorMessage: String,
    val backupPath: String?
)

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        DebtEntity::class,
        DebtPaymentEntity::class,
        InstallmentPlanEntity::class,
        InstallmentEntity::class,
        RecurringTransactionEntity::class,
        ReminderEntity::class,
        BudgetEntity::class,
        FinancialGoalEntity::class,
        AssetEntity::class,
        ChecklistEntity::class,
        ChecklistItemEntity::class,
        ChandRoozRecordEntity::class
    ],
    version = 12,
    exportSchema = true
)
abstract class DodotaDatabase : RoomDatabase() {

    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun debtDao(): DebtDao
    abstract fun installmentDao(): InstallmentDao
    abstract fun recurringDao(): RecurringDao
    abstract fun reminderDao(): ReminderDao
    abstract fun budgetDao(): BudgetDao
    abstract fun goalDao(): GoalDao
    abstract fun assetDao(): AssetDao
    abstract fun checklistDao(): ChecklistDao
    abstract fun chandRoozDao(): ChandRoozDao

    companion object {
        private const val TAG = "DodotaDatabase"
        const val DB_NAME = "dodota_finance.db"
        const val CURRENT_VERSION = 12
        private const val MAX_MIGRATION_BACKUPS = 3

        @Volatile
        private var INSTANCE: DodotaDatabase? = null

        @Volatile
        private var lastBackupPath: String? = null

        private val _migrationErrorState = MutableStateFlow<MigrationFailureInfo?>(null)
        val migrationErrorState: StateFlow<MigrationFailureInfo?> = _migrationErrorState.asStateFlow()

        private fun hasColumn(
            db: SupportSQLiteDatabase,
            tableName: String,
            columnName: String
        ): Boolean {
            db.query("PRAGMA table_info(`$tableName`)").use { cursor ->
                val nameIndex = cursor.getColumnIndex("name")
                if (nameIndex == -1) return false
                while (cursor.moveToNext()) {
                    if (cursor.getString(nameIndex).equals(columnName, ignoreCase = true)) {
                        return true
                    }
                }
            }
            return false
        }

        private fun addColumnIfNotExists(
            db: SupportSQLiteDatabase,
            tableName: String,
            columnName: String,
            columnDefinition: String
        ) {
            if (!hasColumn(db, tableName, columnName)) {
                db.execSQL("ALTER TABLE `$tableName` ADD COLUMN `$columnName` $columnDefinition")
            }
        }

        private fun ensureV2ToV4Schema(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `accounts` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `name` TEXT NOT NULL,
                    `type` TEXT NOT NULL,
                    `balance` INTEGER NOT NULL DEFAULT 0,
                    `bankName` TEXT NOT NULL DEFAULT '',
                    `cardOrAccountDescription` TEXT NOT NULL DEFAULT '',
                    `colorHex` TEXT NOT NULL DEFAULT '#E50914',
                    `iconName` TEXT NOT NULL DEFAULT 'card',
                    `createdAtMillis` INTEGER NOT NULL DEFAULT 0,
                    `isActive` INTEGER NOT NULL DEFAULT 1
                )
                """.trimIndent()
            )
            addColumnIfNotExists(db, "accounts", "bankName", "TEXT NOT NULL DEFAULT ''")
            addColumnIfNotExists(db, "accounts", "cardOrAccountDescription", "TEXT NOT NULL DEFAULT ''")
            addColumnIfNotExists(db, "accounts", "colorHex", "TEXT NOT NULL DEFAULT '#E50914'")
            addColumnIfNotExists(db, "accounts", "iconName", "TEXT NOT NULL DEFAULT 'card'")
            addColumnIfNotExists(db, "accounts", "createdAtMillis", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfNotExists(db, "accounts", "isActive", "INTEGER NOT NULL DEFAULT 1")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `categories` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `name` TEXT NOT NULL,
                    `type` TEXT NOT NULL,
                    `iconName` TEXT NOT NULL,
                    `colorHex` TEXT NOT NULL,
                    `isDefault` INTEGER NOT NULL DEFAULT 0,
                    `parentCategoryId` INTEGER
                )
                """.trimIndent()
            )
            addColumnIfNotExists(db, "categories", "isDefault", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfNotExists(db, "categories", "parentCategoryId", "INTEGER")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `transactions` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `type` TEXT NOT NULL,
                    `amount` INTEGER NOT NULL,
                    `accountId` INTEGER NOT NULL,
                    `targetAccountId` INTEGER,
                    `externalDestinationInfo` TEXT NOT NULL DEFAULT '',
                    `categoryId` INTEGER,
                    `subcategoryId` INTEGER,
                    `dateMillis` INTEGER NOT NULL DEFAULT 0,
                    `timeString` TEXT NOT NULL DEFAULT '',
                    `title` TEXT NOT NULL DEFAULT '',
                    `note` TEXT NOT NULL DEFAULT '',
                    `receiptUri` TEXT,
                    `tags` TEXT NOT NULL DEFAULT '',
                    `isPinned` INTEGER NOT NULL DEFAULT 0,
                    `isRecurring` INTEGER NOT NULL DEFAULT 0,
                    `recurringId` INTEGER,
                    `installmentId` INTEGER,
                    `debtPaymentId` INTEGER,
                    `isDeleted` INTEGER NOT NULL DEFAULT 0,
                    `deletedAtMillis` INTEGER
                )
                """.trimIndent()
            )
            addColumnIfNotExists(db, "transactions", "targetAccountId", "INTEGER")
            addColumnIfNotExists(db, "transactions", "externalDestinationInfo", "TEXT NOT NULL DEFAULT ''")
            addColumnIfNotExists(db, "transactions", "categoryId", "INTEGER")
            addColumnIfNotExists(db, "transactions", "subcategoryId", "INTEGER")
            addColumnIfNotExists(db, "transactions", "timeString", "TEXT NOT NULL DEFAULT ''")
            addColumnIfNotExists(db, "transactions", "title", "TEXT NOT NULL DEFAULT ''")
            addColumnIfNotExists(db, "transactions", "note", "TEXT NOT NULL DEFAULT ''")
            addColumnIfNotExists(db, "transactions", "receiptUri", "TEXT")
            addColumnIfNotExists(db, "transactions", "tags", "TEXT NOT NULL DEFAULT ''")
            addColumnIfNotExists(db, "transactions", "isPinned", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfNotExists(db, "transactions", "isRecurring", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfNotExists(db, "transactions", "recurringId", "INTEGER")
            addColumnIfNotExists(db, "transactions", "installmentId", "INTEGER")
            addColumnIfNotExists(db, "transactions", "debtPaymentId", "INTEGER")
            addColumnIfNotExists(db, "transactions", "isDeleted", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfNotExists(db, "transactions", "deletedAtMillis", "INTEGER")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `debts` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `type` TEXT NOT NULL,
                    `personOrCompanyName` TEXT NOT NULL,
                    `totalAmount` INTEGER NOT NULL,
                    `paidAmount` INTEGER NOT NULL DEFAULT 0,
                    `startDateMillis` INTEGER NOT NULL DEFAULT 0,
                    `dueDateMillis` INTEGER,
                    `notes` TEXT NOT NULL DEFAULT '',
                    `accountId` INTEGER,
                    `status` TEXT NOT NULL DEFAULT 'ACTIVE',
                    `isDeleted` INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            addColumnIfNotExists(db, "debts", "paidAmount", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfNotExists(db, "debts", "startDateMillis", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfNotExists(db, "debts", "dueDateMillis", "INTEGER")
            addColumnIfNotExists(db, "debts", "notes", "TEXT NOT NULL DEFAULT ''")
            addColumnIfNotExists(db, "debts", "accountId", "INTEGER")
            addColumnIfNotExists(db, "debts", "status", "TEXT NOT NULL DEFAULT 'ACTIVE'")
            addColumnIfNotExists(db, "debts", "isDeleted", "INTEGER NOT NULL DEFAULT 0")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `debt_payments` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `debtId` INTEGER NOT NULL,
                    `amount` INTEGER NOT NULL,
                    `dateMillis` INTEGER NOT NULL DEFAULT 0,
                    `accountId` INTEGER,
                    `notes` TEXT NOT NULL DEFAULT ''
                )
                """.trimIndent()
            )
            addColumnIfNotExists(db, "debt_payments", "accountId", "INTEGER")
            addColumnIfNotExists(db, "debt_payments", "notes", "TEXT NOT NULL DEFAULT ''")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `installment_plans` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `creditorOrCompany` TEXT NOT NULL DEFAULT '',
                    `totalAmount` INTEGER NOT NULL,
                    `numberOfInstallments` INTEGER NOT NULL,
                    `installmentAmount` INTEGER NOT NULL,
                    `paidInstallments` INTEGER NOT NULL DEFAULT 0,
                    `startDateMillis` INTEGER NOT NULL DEFAULT 0,
                    `dueDayOfMonth` INTEGER NOT NULL DEFAULT 1,
                    `notes` TEXT NOT NULL DEFAULT '',
                    `autoCreateExpense` INTEGER NOT NULL DEFAULT 1,
                    `accountId` INTEGER,
                    `isCompleted` INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            addColumnIfNotExists(db, "installment_plans", "creditorOrCompany", "TEXT NOT NULL DEFAULT ''")
            addColumnIfNotExists(db, "installment_plans", "paidInstallments", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfNotExists(db, "installment_plans", "startDateMillis", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfNotExists(db, "installment_plans", "dueDayOfMonth", "INTEGER NOT NULL DEFAULT 1")
            addColumnIfNotExists(db, "installment_plans", "notes", "TEXT NOT NULL DEFAULT ''")
            addColumnIfNotExists(db, "installment_plans", "autoCreateExpense", "INTEGER NOT NULL DEFAULT 1")
            addColumnIfNotExists(db, "installment_plans", "accountId", "INTEGER")
            addColumnIfNotExists(db, "installment_plans", "isCompleted", "INTEGER NOT NULL DEFAULT 0")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `installments` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `planId` INTEGER NOT NULL,
                    `installmentIndex` INTEGER NOT NULL,
                    `amount` INTEGER NOT NULL,
                    `dueDateMillis` INTEGER NOT NULL,
                    `paidDateMillis` INTEGER,
                    `isPaid` INTEGER NOT NULL DEFAULT 0,
                    `transactionId` INTEGER
                )
                """.trimIndent()
            )
            addColumnIfNotExists(db, "installments", "paidDateMillis", "INTEGER")
            addColumnIfNotExists(db, "installments", "isPaid", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfNotExists(db, "installments", "transactionId", "INTEGER")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `recurring_transactions` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `type` TEXT NOT NULL,
                    `amount` INTEGER NOT NULL,
                    `categoryId` INTEGER,
                    `accountId` INTEGER NOT NULL,
                    `interval` TEXT NOT NULL,
                    `startDateMillis` INTEGER NOT NULL DEFAULT 0,
                    `nextDueDateMillis` INTEGER NOT NULL DEFAULT 0,
                    `lastProcessedDateMillis` INTEGER,
                    `isActive` INTEGER NOT NULL DEFAULT 1,
                    `note` TEXT NOT NULL DEFAULT ''
                )
                """.trimIndent()
            )
            addColumnIfNotExists(db, "recurring_transactions", "categoryId", "INTEGER")
            addColumnIfNotExists(db, "recurring_transactions", "lastProcessedDateMillis", "INTEGER")
            addColumnIfNotExists(db, "recurring_transactions", "isActive", "INTEGER NOT NULL DEFAULT 1")
            addColumnIfNotExists(db, "recurring_transactions", "note", "TEXT NOT NULL DEFAULT ''")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `reminders` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `description` TEXT NOT NULL DEFAULT '',
                    `targetType` TEXT NOT NULL,
                    `targetId` INTEGER,
                    `dueDateTimeMillis` INTEGER NOT NULL,
                    `reminderOffsetDays` INTEGER NOT NULL DEFAULT 0,
                    `isCompleted` INTEGER NOT NULL DEFAULT 0,
                    `isEnabled` INTEGER NOT NULL DEFAULT 1
                )
                """.trimIndent()
            )
            addColumnIfNotExists(db, "reminders", "description", "TEXT NOT NULL DEFAULT ''")
            addColumnIfNotExists(db, "reminders", "targetId", "INTEGER")
            addColumnIfNotExists(db, "reminders", "reminderOffsetDays", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfNotExists(db, "reminders", "isCompleted", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfNotExists(db, "reminders", "isEnabled", "INTEGER NOT NULL DEFAULT 1")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `budgets` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `categoryId` INTEGER NOT NULL,
                    `monthlyAmount` INTEGER NOT NULL,
                    `monthKey` TEXT NOT NULL,
                    `warningThresholdPercent` INTEGER NOT NULL DEFAULT 80
                )
                """.trimIndent()
            )
            addColumnIfNotExists(db, "budgets", "warningThresholdPercent", "INTEGER NOT NULL DEFAULT 80")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `financial_goals` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `targetAmount` INTEGER NOT NULL,
                    `currentAmount` INTEGER NOT NULL DEFAULT 0,
                    `deadlineMillis` INTEGER,
                    `note` TEXT NOT NULL DEFAULT '',
                    `iconName` TEXT NOT NULL DEFAULT 'savings',
                    `colorHex` TEXT NOT NULL DEFAULT '#10B981',
                    `accountId` INTEGER,
                    `isCompleted` INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            addColumnIfNotExists(db, "financial_goals", "deadlineMillis", "INTEGER")
            addColumnIfNotExists(db, "financial_goals", "note", "TEXT NOT NULL DEFAULT ''")
            addColumnIfNotExists(db, "financial_goals", "iconName", "TEXT NOT NULL DEFAULT 'savings'")
            addColumnIfNotExists(db, "financial_goals", "colorHex", "TEXT NOT NULL DEFAULT '#10B981'")
            addColumnIfNotExists(db, "financial_goals", "accountId", "INTEGER")
            addColumnIfNotExists(db, "financial_goals", "isCompleted", "INTEGER NOT NULL DEFAULT 0")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `assets` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `name` TEXT NOT NULL,
                    `type` TEXT NOT NULL,
                    `estimatedValue` INTEGER NOT NULL,
                    `notes` TEXT NOT NULL DEFAULT '',
                    `lastUpdateMillis` INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            addColumnIfNotExists(db, "assets", "notes", "TEXT NOT NULL DEFAULT ''")
            addColumnIfNotExists(db, "assets", "lastUpdateMillis", "INTEGER NOT NULL DEFAULT 0")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `checklists` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `colorHex` TEXT NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `isPinned` INTEGER NOT NULL,
                    `isArchived` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `checklist_items` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `checklistId` INTEGER NOT NULL,
                    `text` TEXT NOT NULL,
                    `estimatedAmount` INTEGER NOT NULL,
                    `isChecked` INTEGER NOT NULL,
                    `isExpenseConverted` INTEGER NOT NULL,
                    `transactionId` INTEGER,
                    `createdAtMillis` INTEGER NOT NULL,
                    FOREIGN KEY(`checklistId`) REFERENCES `checklists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_checklist_items_checklistId` ON `checklist_items` (`checklistId`)")
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `checklists` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `colorHex` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `isPinned` INTEGER NOT NULL,
                        `isArchived` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `checklist_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `checklistId` INTEGER NOT NULL,
                        `text` TEXT NOT NULL,
                        `estimatedAmount` INTEGER NOT NULL,
                        `isChecked` INTEGER NOT NULL,
                        `isExpenseConverted` INTEGER NOT NULL,
                        `transactionId` INTEGER,
                        `createdAtMillis` INTEGER NOT NULL,
                        FOREIGN KEY(`checklistId`) REFERENCES `checklists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_checklist_items_checklistId` ON `checklist_items` (`checklistId`)")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureV2ToV4Schema(db)
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureV2ToV4Schema(db)
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfNotExists(db, "debts", "isCheck", "INTEGER NOT NULL DEFAULT 0")
                addColumnIfNotExists(db, "debts", "checkNumber", "TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfNotExists(db, "accounts", "cardNumber", "TEXT NOT NULL DEFAULT ''")
                addColumnIfNotExists(db, "accounts", "shebaNumber", "TEXT NOT NULL DEFAULT ''")
                addColumnIfNotExists(db, "accounts", "accountNumber", "TEXT NOT NULL DEFAULT ''")
                addColumnIfNotExists(db, "accounts", "cvv2", "TEXT NOT NULL DEFAULT ''")
                addColumnIfNotExists(db, "accounts", "expiryDate", "TEXT NOT NULL DEFAULT ''")
                addColumnIfNotExists(db, "accounts", "cardHolderName", "TEXT NOT NULL DEFAULT ''")
                addColumnIfNotExists(db, "installment_plans", "totalLoanAmount", "INTEGER NOT NULL DEFAULT 0")
                try {
                    db.execSQL(
                        "INSERT INTO `categories` (`name`, `type`, `iconName`, `colorHex`, `isDefault`, `parentCategoryId`) " +
                            "SELECT 'انتقال به شخص دیگر', 'EXPENSE', 'swap_horiz', '#0EA5E9', 1, NULL " +
                            "WHERE NOT EXISTS (SELECT 1 FROM `categories` WHERE `name` = 'انتقال به شخص دیگر' AND `type` = 'EXPENSE')"
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "Skipped inserting transfer category during migration 5->6", e)
                }
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfNotExists(db, "installment_plans", "totalLoanAmount", "INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `chand_rooz_records` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `isRange` INTEGER NOT NULL,
                        `startDateMillis` INTEGER NOT NULL,
                        `endDateMillis` INTEGER NOT NULL,
                        `daysCount` INTEGER NOT NULL,
                        `location` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `colorHex` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfNotExists(db, "chand_rooz_records", "customCategory", "TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfNotExists(db, "chand_rooz_records", "excludedDays", "TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_isDeleted_dateMillis` ON `transactions` (`isDeleted`, `dateMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_accountId` ON `transactions` (`accountId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_categoryId` ON `transactions` (`categoryId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_payments_debtId` ON `debt_payments` (`debtId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_installments_planId` ON `installments` (`planId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_installments_isPaid_dueDateMillis` ON `installments` (`isPaid`, `dueDateMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reminders_isEnabled_isCompleted_dueDateTimeMillis` ON `reminders` (`isEnabled`, `isCompleted`, `dueDateTimeMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_budgets_monthKey` ON `budgets` (`monthKey`)")
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfNotExists(db, "reminders", "snoozedUntilMillis", "INTEGER")
            }
        }

        private fun readExistingDbVersion(dbFile: File): Int? {
            if (!dbFile.exists() || dbFile.length() == 0L) return null
            return try {
                SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY).use { sqlite ->
                    sqlite.rawQuery("PRAGMA user_version", null).use { cursor ->
                        if (cursor.moveToFirst()) cursor.getInt(0) else null
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to read existing DB user_version before migration", e)
                null
            }
        }

        private fun createPreMigrationBackup(context: Context, dbFile: File, oldVersion: Int): String? {
            return try {
                val backupsRoot = File(context.filesDir, "db_migration_backups")
                if (!backupsRoot.exists()) backupsRoot.mkdirs()

                val snapshotDir = File(backupsRoot, "v${oldVersion}_to_v${CURRENT_VERSION}_${System.currentTimeMillis()}")
                if (!snapshotDir.exists()) snapshotDir.mkdirs()

                listOf("", "-wal", "-shm").forEach { suffix ->
                    val src = File(dbFile.parentFile, dbFile.name + suffix)
                    if (src.exists() && src.isFile) {
                        src.copyTo(File(snapshotDir, src.name), overwrite = true)
                    }
                }

                // Prune older snapshots keeping the most recent MAX_MIGRATION_BACKUPS
                val allSnapshots = backupsRoot.listFiles { f -> f.isDirectory }
                    ?.sortedByDescending { it.lastModified() }
                    ?: emptyList()
                allSnapshots.drop(MAX_MIGRATION_BACKUPS).forEach { oldDir ->
                    oldDir.deleteRecursively()
                }

                snapshotDir.absolutePath
            } catch (e: Exception) {
                Log.e(TAG, "Failed to create pre-migration database snapshot", e)
                null
            }
        }

        fun getDatabase(context: Context): DodotaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE?.let { return@synchronized it }
                val appContext = context.applicationContext
                val dbFile = appContext.getDatabasePath(DB_NAME)
                val oldVersion = readExistingDbVersion(dbFile)

                if (oldVersion != null && oldVersion in 1 until CURRENT_VERSION) {
                    lastBackupPath = createPreMigrationBackup(appContext, dbFile, oldVersion)
                }

                val instance = Room.databaseBuilder(
                    appContext,
                    DodotaDatabase::class.java,
                    DB_NAME
                )
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12
                    )
                    .addCallback(DatabaseCallback())
                    .build()

                // Only verify migration eagerly when upgrading an existing database so migration errors
                // are captured non-destructively before UI collectors start querying.
                if (oldVersion != null && oldVersion != CURRENT_VERSION) {
                    runBlocking(Dispatchers.IO) {
                        try {
                            instance.openHelper.writableDatabase
                            _migrationErrorState.value = null
                        } catch (t: Throwable) {
                            Log.e(TAG, "Database migration from v$oldVersion to v$CURRENT_VERSION failed; preserving user data.", t)
                            _migrationErrorState.value = MigrationFailureInfo(
                                fromVersion = oldVersion,
                                toVersion = CURRENT_VERSION,
                                errorMessage = t.localizedMessage ?: t.javaClass.simpleName,
                                backupPath = lastBackupPath
                            )
                        }
                    }
                }

                INSTANCE = instance
                instance
            }
        }

        private class DatabaseCallback : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                populateDefaultCategoriesDirect(db)
            }

            private fun populateDefaultCategoriesDirect(db: SupportSQLiteDatabase) {
                val defaultCategories = listOf(
                    // Expense categories
                    CategoryEntity(name = "خوراک و رستوران", type = TransactionType.EXPENSE, iconName = "restaurant", colorHex = "#EF4444", isDefault = true),
                    CategoryEntity(name = "مسکن و اجاره", type = TransactionType.EXPENSE, iconName = "home", colorHex = "#F59E0B", isDefault = true),
                    CategoryEntity(name = "حمل‌ونقل و بنزین", type = TransactionType.EXPENSE, iconName = "directions_car", colorHex = "#3B82F6", isDefault = true),
                    CategoryEntity(name = "خرید روزمره", type = TransactionType.EXPENSE, iconName = "shopping_cart", colorHex = "#10B981", isDefault = true),
                    CategoryEntity(name = "درمان و دارو", type = TransactionType.EXPENSE, iconName = "local_hospital", colorHex = "#EC4899", isDefault = true),
                    CategoryEntity(name = "آموزش و کتاب", type = TransactionType.EXPENSE, iconName = "school", colorHex = "#8B5CF6", isDefault = true),
                    CategoryEntity(name = "تفریح و سرگرمی", type = TransactionType.EXPENSE, iconName = "sports_esports", colorHex = "#06B6D4", isDefault = true),
                    CategoryEntity(name = "قبوض خدماتی", type = TransactionType.EXPENSE, iconName = "receipt", colorHex = "#64748B", isDefault = true),
                    CategoryEntity(name = "اینترنت و بسته", type = TransactionType.EXPENSE, iconName = "wifi", colorHex = "#0284C7", isDefault = true),
                    CategoryEntity(name = "تلفن و شارژ", type = TransactionType.EXPENSE, iconName = "phone", colorHex = "#14B8A6", isDefault = true),
                    CategoryEntity(name = "اشتراک‌ها", type = TransactionType.EXPENSE, iconName = "subscriptions", colorHex = "#A855F7", isDefault = true),
                    CategoryEntity(name = "سفر و اقامت", type = TransactionType.EXPENSE, iconName = "flight", colorHex = "#E11D48", isDefault = true),
                    CategoryEntity(name = "پوشاک و زیبایی", type = TransactionType.EXPENSE, iconName = "checkroom", colorHex = "#D946EF", isDefault = true),
                    CategoryEntity(name = "تعمیرات خودرو", type = TransactionType.EXPENSE, iconName = "build", colorHex = "#78716C", isDefault = true),
                    CategoryEntity(name = "انتقال به شخص دیگر", type = TransactionType.EXPENSE, iconName = "swap_horiz", colorHex = "#0EA5E9", isDefault = true),
                    CategoryEntity(name = "سایر هزینه‌ها", type = TransactionType.EXPENSE, iconName = "more_horiz", colorHex = "#94A3B8", isDefault = true),

                    // Income categories
                    CategoryEntity(name = "حقوق ماهانه", type = TransactionType.INCOME, iconName = "payments", colorHex = "#10B981", isDefault = true),
                    CategoryEntity(name = "پاداش و اضافه کار", type = TransactionType.INCOME, iconName = "card_giftcard", colorHex = "#059669", isDefault = true),
                    CategoryEntity(name = "فروش و بیزنس", type = TransactionType.INCOME, iconName = "store", colorHex = "#3B82F6", isDefault = true),
                    CategoryEntity(name = "سود سرمایه‌گذاری", type = TransactionType.INCOME, iconName = "trending_up", colorHex = "#8B5CF6", isDefault = true),
                    CategoryEntity(name = "یارانه و کمک", type = TransactionType.INCOME, iconName = "volunteer_activism", colorHex = "#F59E0B", isDefault = true),
                    CategoryEntity(name = "سایر درآمدها", type = TransactionType.INCOME, iconName = "savings", colorHex = "#0D9488", isDefault = true)
                )

                db.beginTransaction()
                try {
                    for (cat in defaultCategories) {
                        val cv = ContentValues().apply {
                            put("name", cat.name)
                            put("type", cat.type.name)
                            put("iconName", cat.iconName)
                            put("colorHex", cat.colorHex)
                            put("isDefault", if (cat.isDefault) 1 else 0)
                            if (cat.parentCategoryId != null) {
                                put("parentCategoryId", cat.parentCategoryId)
                            } else {
                                putNull("parentCategoryId")
                            }
                        }
                        db.insert("categories", SQLiteDatabase.CONFLICT_REPLACE, cv)
                    }
                    db.setTransactionSuccessful()
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to populate default categories on database creation", e)
                } finally {
                    db.endTransaction()
                }
            }
        }
    }
}
