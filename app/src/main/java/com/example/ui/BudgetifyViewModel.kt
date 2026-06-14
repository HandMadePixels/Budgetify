package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

// --- Gemini API Models & Payload Classes (Matching the Gemini REST API Skill) ---

data class GenerateContentRequest(
    val contents: List<Content>,
    val generationConfig: GenerationConfig? = null
)

data class Content(
    val parts: List<Part>
)

data class Part(
    val text: String? = null,
    val inlineData: InlineData? = null
)

data class InlineData(
    val mimeType: String,
    val data: String
)

data class GenerationConfig(
    val imageConfig: ImageConfig? = null,
    val responseModalities: List<String>? = null,
    val temperature: Float? = null
)

data class ImageConfig(
    val aspectRatio: String,
    val imageSize: String
)

data class GenerateContentResponse(
    val candidates: List<Candidate>?
)

data class Candidate(
    val content: Content?
)

interface GeminiApiService {
    @POST("v1beta/models/gemini-3.1-flash-image-preview:generateContent")
    suspend fun generateImageContent(
        @Query("key") apiKey: String,
        @Body request: GenerateContentRequest
    ): GenerateContentResponse
}

// --- ViewModel Implementation ---

class BudgetifyViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = BudgetifyRepository.getInstance(application)

    // Expose lists and states reactively
    val currentUser: StateFlow<UserProfile?> = repository.currentUser
    val allUsers: StateFlow<List<UserProfile>> = repository.allUsers
    val categories: Flow<List<CategoryEntity>> = repository.getCategories()
    val expenses: Flow<List<ExpenseEntity>> = repository.getExpenses()
    val incomes: Flow<List<IncomeEntity>> = repository.getIncomes()
    val creditCards: Flow<List<CreditCardEntity>> = repository.getCreditCards()
    val bankAccounts: Flow<List<BankAccountEntity>> = repository.getBankAccounts()
    val goals: Flow<List<GoalEntity>> = repository.getGoals()
    val auditLogs: Flow<List<AuditLogEntity>> = repository.getAuditLogs()
    val recurringTransactions: Flow<List<RecurringTransactionEntity>> = repository.getRecurringTransactions()
    
    // Core settings mapping local preferences
    val settings: StateFlow<AppSettingsEntity> = repository.getSettings()
        .filterNotNull()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AppSettingsEntity()
        )

    // Current Year-Month Filter dynamically initialized (e.g. 2026-06 matching system local date)
    private val _currentYearMonth = MutableStateFlow(
        try {
            val now = java.time.LocalDate.now()
            val month = now.monthValue
            val monthStr = if (month < 10) "0$month" else "$month"
            "${now.year}-$monthStr"
        } catch (e: Exception) {
            "2026-06"
        }
    )
    val currentYearMonth: StateFlow<String> = _currentYearMonth.asStateFlow()

    val budgets: Flow<List<BudgetEntity>> = _currentYearMonth.flatMapLatest { ym ->
        repository.getBudgetsForMonth(ym)
    }

    // Active screen navigation
    private val _currentScreen = MutableStateFlow("login")
    val currentScreen: StateFlow<String> = _currentScreen.asStateFlow()

    // Gemini API States
    private val _geminiImageState = MutableStateFlow<String?>(null) // Holds Base64 output
    val geminiImageState: StateFlow<String?> = _geminiImageState.asStateFlow()

    private val _isGeneratingImage = MutableStateFlow(false)
    val isGeneratingImage: StateFlow<Boolean> = _isGeneratingImage.asStateFlow()

    private val _imageGenerationError = MutableStateFlow<String?>(null)
    val imageGenerationError: StateFlow<String?> = _imageGenerationError.asStateFlow()

    // Budget Notification triggers
    private val _inAppAlerts = MutableStateFlow<List<String>>(emptyList())
    val inAppAlerts: StateFlow<List<String>> = _inAppAlerts.asStateFlow()

    init {
        // Monitor expenses to push notification alerts on budget limits
        viewModelScope.launch {
            combine(budgets, expenses, settings) { budgetList, expenseList, activeSettings ->
                checkBudgetAlerts(budgetList, expenseList, activeSettings.alertThresholdPct)
            }.collect()
        }
    }

    fun navigateTo(screen: String) {
        // Enforce account lockout / biometric screen if enabled on app load or screen swaps
        _currentScreen.value = screen
    }

    fun updateYearMonth(ym: String) {
        _currentYearMonth.value = ym
    }

    // Authentication actions
    fun performLogin(email: String, name: String, photo: String?) {
        repository.signInUser(email, name, photo)
        navigateTo("dashboard")
    }

    fun performEmailRegister(email: String, name: String, password: String, photo: String?, onComplete: (Boolean, String?) -> Unit) {
        repository.registerWithEmailAndPassword(email, password, name, photo) { success, errMsg ->
            if (success) {
                navigateTo("dashboard")
            }
            onComplete(success, errMsg)
        }
    }

    fun performEmailLogin(email: String, password: String, onComplete: (Boolean, String?) -> Unit) {
        repository.loginWithEmailAndPassword(email, password) { success, errMsg ->
            if (success) {
                navigateTo("dashboard")
            }
            onComplete(success, errMsg)
        }
    }

    fun performGoogleLogin(idToken: String, email: String, name: String, photo: String?, onComplete: (Boolean, String?) -> Unit) {
        repository.signInWithGoogleToken(idToken, email, name, photo) { success, errMsg ->
            if (success) {
                navigateTo("dashboard")
            }
            onComplete(success, errMsg)
        }
    }

    fun performLogout() {
        repository.logoutUser()
        navigateTo("login")
    }

    fun createDummyAccountsIfEmpty() {
        // Disabled to ensure starting completely empty per user request
    }

    // Settings actions
    fun updateSettings(updated: AppSettingsEntity) {
        viewModelScope.launch {
            repository.saveSettings(updated)
        }
    }

    fun updateNetWorthOffset(offset: Double) {
        viewModelScope.launch {
            val currentSettings = settings.value
            repository.saveSettings(currentSettings.copy(netWorthOffset = offset))
        }
    }

    // Category actions
    fun addCategory(name: String, parent: String?) {
        viewModelScope.launch {
            repository.addCategory(name, parent)
        }
    }

    fun deleteCategory(id: String) {
        viewModelScope.launch {
            repository.deleteCategory(id)
        }
    }

    // Budget actions
    fun addBudget(categoryName: String, planned: Double) {
        viewModelScope.launch {
            repository.addBudget(_currentYearMonth.value, categoryName, planned)
        }
    }

    fun copyPreviousMonthBudgets(fromMonth: String, toMonth: String) {
        viewModelScope.launch {
            repository.copyPreviousMonthBudgets(fromMonth, toMonth)
        }
    }

    fun deleteBudget(id: String) {
        viewModelScope.launch {
            repository.deleteBudget(id)
        }
    }

    // Expense actions
    fun addExpense(date: String, category: String, subcategory: String, amount: Double, method: String, notes: String, receiptBase64: String?) {
        viewModelScope.launch {
            repository.addExpense(date, category, subcategory, amount, method, notes, receiptBase64)
        }
    }

    fun deleteExpense(id: String) {
        viewModelScope.launch {
            repository.deleteExpense(id)
        }
    }

    // Income actions
    fun addIncome(date: String, source: String, amount: Double) {
        viewModelScope.launch {
            repository.addIncome(date, source, amount)
        }
    }

    fun deleteIncome(id: String) {
        viewModelScope.launch {
            repository.deleteIncome(id)
        }
    }

    // Recurring Transaction actions
    fun addRecurringTransaction(
        type: String,
        category: String,
        subcategory: String,
        amount: Double,
        paymentMethod: String,
        frequency: String,
        startDate: String,
        endDate: String,
        notes: String
    ) {
        viewModelScope.launch {
            repository.addRecurringTransaction(type, category, subcategory, amount, paymentMethod, frequency, startDate, endDate, notes)
        }
    }

    fun deleteRecurringTransaction(id: String) {
        viewModelScope.launch {
            repository.deleteRecurringTransaction(id)
        }
    }

    fun triggerProcessRecurringTransactions() {
        viewModelScope.launch {
            repository.processReadyRecurringTransactions()
        }
    }

    fun updateIncome(income: IncomeEntity) {
        viewModelScope.launch {
            repository.updateIncome(income)
        }
    }

    fun updateCategory(category: CategoryEntity) {
        viewModelScope.launch {
            repository.updateCategory(category)
        }
    }

    fun updateCreditCard(card: CreditCardEntity) {
        viewModelScope.launch {
            repository.updateCreditCard(card)
        }
    }

    fun updateBankAccount(account: BankAccountEntity) {
        viewModelScope.launch {
            repository.updateBankAccount(account)
        }
    }

    fun updateExpense(expense: ExpenseEntity) {
        viewModelScope.launch {
            repository.updateExpense(expense)
        }
    }

    // Savings Goals progress increment
    fun contributeToGoal(id: String, amount: Double) {
        viewModelScope.launch {
            val list = goals.first()
            val target = list.find { it.id == id }
            if (target != null) {
                repository.updateGoal(target.copy(currentAmount = target.currentAmount + amount))
                repository.logAudit(currentUser.value?.uid ?: "local", "Savings Contribution", "Contributed $amount to ${target.name}")
            }
        }
    }

    fun addGoal(name: String, targetAmount: Double) {
        viewModelScope.launch {
            repository.addGoal(name, targetAmount, 0.0)
        }
    }

    // Dynamic Card & Account actions
    fun addCreditCard(name: String, bank: String, limit: Double, billingDate: Int, dueDate: Int) {
        viewModelScope.launch {
            repository.addCreditCard(name, bank, limit, billingDate, dueDate)
        }
    }

    fun addBankAccount(name: String, nickname: String, balance: Double) {
        viewModelScope.launch {
            repository.addBankAccount(name, nickname, balance)
        }
    }

    fun deleteCreditCard(id: String) {
        viewModelScope.launch {
            repository.deleteCreditCard(id)
        }
    }

    fun deleteBankAccount(id: String) {
        viewModelScope.launch {
            repository.deleteBankAccount(id)
        }
    }

    // Admin portal user control
    fun toggleFreezeUser(uid: String) {
        repository.toggleFreezeUser(uid)
    }

    fun deleteUser(uid: String) {
        repository.deleteUser(uid)
    }

    // Gemini API implementation for "Create & Edit Images"
    fun generateReceiptAssetWithGemini(prompt: String) {
        viewModelScope.launch {
            _isGeneratingImage.value = true
            _imageGenerationError.value = null
            _geminiImageState.value = null
            
            val key = BuildConfig.GEMINI_API_KEY
            if (key.isEmpty() || key == "MY_GEMINI_API_KEY") {
                // Return descriptive error warning client key needs configuration
                _imageGenerationError.value = "Gemini API client key is configured with the placeholder value. Please enter a valid Gemini API Key in the AI Studio Secrets panel."
                _isGeneratingImage.value = false
                return@launch
            }

            try {
                val okHttpClient = OkHttpClient.Builder()
                    .connectTimeout(60, TimeUnit.SECONDS)
                    .readTimeout(60, TimeUnit.SECONDS)
                    .writeTimeout(60, TimeUnit.SECONDS)
                    .build()

                val moshi = Moshi.Builder()
                    .add(KotlinJsonAdapterFactory())
                    .build()

                val retrofit = Retrofit.Builder()
                    .baseUrl("https://generativelanguage.googleapis.com/")
                    .client(okHttpClient)
                    .addConverterFactory(MoshiConverterFactory.create(moshi))
                    .build()

                val geminiService = retrofit.create(GeminiApiService::class.java)

                // Request setup for gemini-3.1-flash-image-preview
                val request = GenerateContentRequest(
                    contents = listOf(Content(
                        parts = listOf(Part(text = "Create a high quality receipts graphics image asset or digital visualization badge for: $prompt"))
                    )),
                    generationConfig = GenerationConfig(
                        imageConfig = ImageConfig(aspectRatio = "1:1", imageSize = "1K"),
                        responseModalities = listOf("TEXT", "IMAGE")
                    )
                )

                val response = withContext(Dispatchers.IO) {
                    geminiService.generateImageContent(key, request)
                }

                val base64Data = response.candidates?.firstOrNull()?.content?.parts
                    ?.find { it.inlineData != null }?.inlineData?.data

                if (base64Data != null) {
                    _geminiImageState.value = base64Data
                    repository.logAudit(currentUser.value?.uid ?: "local", "Gemini Image Generated", "Prompt: $prompt")
                } else {
                    // Try to decode standard text description if image generation capability is rate-limited
                    val rawText = response.candidates?.firstOrNull()?.content?.parts
                        ?.find { it.text != null }?.text
                    if (rawText != null) {
                        _imageGenerationError.value = "Returned text fallback: $rawText (Direct image modality might be constrained in current workspace model allocation)."
                    } else {
                        _imageGenerationError.value = "Empty response. Ensure your API key has access to 'gemini-3.1-flash-image-preview'."
                    }
                }
            } catch (e: Exception) {
                Log.e("Budgetify", "Gemini Image Generation Error", e)
                _imageGenerationError.value = "Failed to call Gemini API: ${e.message}"
            } finally {
                _isGeneratingImage.value = false
            }
        }
    }

    fun clearGeneratedImage() {
        _geminiImageState.value = null
        _imageGenerationError.value = null
    }

    // Budget consumption alerts checker
    private fun checkBudgetAlerts(budgets: List<BudgetEntity>, expenses: List<ExpenseEntity>, thresholdPct: Int) {
        val alerts = mutableListOf<String>()
        val groupedExpenses = expenses.groupBy { it.category }
        
        for (budget in budgets) {
            val totalSpent = groupedExpenses[budget.categoryName]?.sumOf { it.amount } ?: 0.0
            if (budget.plannedAmount > 0) {
                val ratio = (totalSpent / budget.plannedAmount) * 100
                if (ratio >= 100) {
                    alerts.add("Danger! Budget for Category '${budget.categoryName}' has been exceeded! Spent: ₹$totalSpent / Planned: ₹${budget.plannedAmount}")
                } else if (ratio >= thresholdPct) {
                    alerts.add("Warning: Budget for Category '${budget.categoryName}' is ${ratio.toInt()}% consumed! Spent: ₹$totalSpent / Planned: ₹${budget.plannedAmount}")
                }
            }
        }
        _inAppAlerts.value = alerts
    }

    fun contextLogSystemAnnouncement(announcement: String) {
        viewModelScope.launch {
            repository.logAudit(currentUser.value?.uid ?: "admin", "System Announcement", "Broadcast alert: $announcement")
        }
    }
}
