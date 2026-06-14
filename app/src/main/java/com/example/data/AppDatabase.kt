package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

// --- 1. Entities ---

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val parentName: String?, // Null if parent category, parent-name string if subcategory
    val isArchived: Boolean = false,
    val userId: String = "guest"
)

@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey val id: String,
    val yearMonth: String, // e.g. "2027-01"
    val categoryName: String,
    val plannedAmount: Double,
    val isArchived: Boolean = false,
    val userId: String = "guest"
)

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val date: String, // "YYYY-MM-DD"
    val category: String,
    val subcategory: String,
    val amount: Double,
    val paymentMethod: String, // Cash, UPI, Debit Card, Credit Card, Bank Transfer
    val notes: String,
    val receiptBase64: String? = null, // For attachments (including Gemini AI assets!)
    val userId: String = "guest"
)

@Entity(tableName = "incomes")
data class IncomeEntity(
    @PrimaryKey val id: String,
    val date: String,
    val source: String, // Salary, Bonus, Freelance, Rental Income, Interest
    val amount: Double,
    val userId: String = "guest"
)

@Entity(tableName = "credit_cards")
data class CreditCardEntity(
    @PrimaryKey val id: String,
    val cardName: String,
    val bankName: String,
    val creditLimit: Double,
    val billingDate: Int, // 1 to 31
    val dueDate: Int,     // 1 to 31
    val currentSpend: Double = 0.0,
    val userId: String = "guest"
)

@Entity(tableName = "bank_accounts")
data class BankAccountEntity(
    @PrimaryKey val id: String,
    val bankName: String,
    val nickname: String,
    val currentBalance: Double,
    val userId: String = "guest"
)

@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey val id: String,
    val name: String,
    val targetAmount: Double,
    val currentAmount: Double,
    val userId: String = "guest"
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val timestamp: Long,
    val action: String, // Login, Logout, Budget Creation, Expense Deletion, User Freeze, User Deletion
    val details: String
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: String = "singleton_settings",
    val isDarkMode: Boolean = false,
    val isDynamicColors: Boolean = true,
    val isBiometricEnabled: Boolean = false,
    val isPrivacyModeEnabled: Boolean = false,
    val isScreenshotProtectionEnabled: Boolean = false,
    val alertThresholdPct: Int = 80, // Budget Alerts at 80% or 90%
    val netWorthOffset: Double = 0.0
)

@Entity(tableName = "recurring_transactions")
data class RecurringTransactionEntity(
    @PrimaryKey val id: String,
    val transactionType: String, // "income" or "expense"
    val category: String,        // primary category for expense, source for income
    val subcategory: String,     // subcategory for expense, (e.g. "None")
    val amount: Double,
    val paymentMethod: String,   // or account name
    val frequency: String,       // "daily", "weekly", "monthly", "yearly"
    val startDate: String,       // "YYYY-MM-DD"
    val endDate: String,         // "YYYY-MM-DD"
    val lastLoggedDate: String?, // "YYYY-MM-DD", null if never logged
    val notes: String = "",
    val userId: String = "guest"
)

// --- 2. DAO (Data Access Object) ---

@Dao
interface BudgetifyDao {
    // Categories
    @Query("SELECT * FROM categories ORDER BY name ASC")
    fun getAllCategories(): Flow<List<CategoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(category: CategoryEntity)

    @Update
    suspend fun updateCategory(category: CategoryEntity)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteCategoryById(id: String)

    // Budgets
    @Query("SELECT * FROM budgets WHERE yearMonth = :yearMonth")
    fun getBudgetsForMonth(yearMonth: String): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets")
    fun getAllBudgets(): Flow<List<BudgetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBudget(budget: BudgetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBudgets(budgets: List<BudgetEntity>)

    @Update
    suspend fun updateBudget(budget: BudgetEntity)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun deleteBudgetById(id: String)

    // Expenses
    @Query("SELECT * FROM expenses ORDER BY date DESC, id DESC")
    fun getAllExpenses(): Flow<List<ExpenseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity)

    @Update
    suspend fun updateExpense(expense: ExpenseEntity)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpenseById(id: String)

    // Incomes
    @Query("SELECT * FROM incomes ORDER BY date DESC")
    fun getAllIncomes(): Flow<List<IncomeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIncome(income: IncomeEntity)

    @Update
    suspend fun updateIncome(income: IncomeEntity)

    @Query("DELETE FROM incomes WHERE id = :id")
    suspend fun deleteIncomeById(id: String)

    // Credit Cards
    @Query("SELECT * FROM credit_cards ORDER BY cardName ASC")
    fun getAllCreditCards(): Flow<List<CreditCardEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCreditCard(card: CreditCardEntity)

    @Update
    suspend fun updateCreditCard(card: CreditCardEntity)

    @Query("DELETE FROM credit_cards WHERE id = :id")
    suspend fun deleteCreditCardById(id: String)

    // Bank Accounts
    @Query("SELECT * FROM bank_accounts ORDER BY nickname ASC")
    fun getAllBankAccounts(): Flow<List<BankAccountEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBankAccount(account: BankAccountEntity)

    @Update
    suspend fun updateBankAccount(account: BankAccountEntity)

    @Query("DELETE FROM bank_accounts WHERE id = :id")
    suspend fun deleteBankAccountById(id: String)

    // Goals
    @Query("SELECT * FROM goals ORDER BY name ASC")
    fun getAllGoals(): Flow<List<GoalEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoal(goal: GoalEntity)

    @Update
    suspend fun updateGoal(goal: GoalEntity)

    @Query("DELETE FROM goals WHERE id = :id")
    suspend fun deleteGoalById(id: String)

    // Audit Logs
    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC")
    fun getAllAuditLogs(): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: AuditLogEntity)

    // Settings
    @Query("SELECT * FROM app_settings WHERE id = 'singleton_settings'")
    fun getSettings(): Flow<AppSettingsEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSettings(settings: AppSettingsEntity)

    // Recurring Transactions
    @Query("SELECT * FROM recurring_transactions ORDER BY startDate DESC")
    fun getAllRecurringTransactions(): Flow<List<RecurringTransactionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecurringTransaction(recurring: RecurringTransactionEntity)

    @Update
    suspend fun updateRecurringTransaction(recurring: RecurringTransactionEntity)

    @Query("DELETE FROM recurring_transactions WHERE id = :id")
    suspend fun deleteRecurringTransactionById(id: String)
}

// --- 3. AppDatabase ---

@Database(
    entities = [
        CategoryEntity::class,
        BudgetEntity::class,
        ExpenseEntity::class,
        IncomeEntity::class,
        CreditCardEntity::class,
        BankAccountEntity::class,
        GoalEntity::class,
        AuditLogEntity::class,
        AppSettingsEntity::class,
        RecurringTransactionEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): BudgetifyDao
}
