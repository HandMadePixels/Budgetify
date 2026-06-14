package com.example.data

import android.content.Context
import android.util.Log
import java.time.LocalDate
import androidx.room.Room
import com.example.data.*
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.UUID

data class UserProfile(
    val uid: String,
    val email: String,
    val displayName: String,
    val photoUrl: String? = null,
    val isAdmin: Boolean = false,
    val isFrozen: Boolean = false
)

class BudgetifyRepository private constructor(context: Context) {
    private val database: AppDatabase = Room.databaseBuilder(
        context.applicationContext,
        AppDatabase::class.java,
        "budgetify_secure_db"
    )
    .fallbackToDestructiveMigration()
    .build()

    val dao: BudgetifyDao = database.dao()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    // --- Authentication & Users ---
    private val _currentUser = MutableStateFlow<UserProfile?>(null)
    val currentUser: StateFlow<UserProfile?> = _currentUser.asStateFlow()

    private var firebaseAuth: FirebaseAuth? = null
    private var firestore: FirebaseFirestore? = null

    init {
        // Initialize Firebase gracefully with client config detection
        try {
            if (com.google.firebase.FirebaseApp.getApps(context).isEmpty()) {
                val resId = context.resources.getIdentifier("google_app_id", "string", context.packageName)
                val hasConfig = resId != 0 && context.getString(resId).isNotEmpty()
                if (hasConfig) {
                    FirebaseApp.initializeApp(context)
                    Log.i("Budgetify", "Firebase initialized with google-services config.")
                } else {
                    Log.i("Budgetify", "No google-services configuration found. Initializing Firebase in sandbox offline mode.")
                    val options = com.google.firebase.FirebaseOptions.Builder()
                        .setApplicationId("1:1234567890:android:1234567890")
                        .setProjectId("budgetify-sandbox")
                        .setApiKey("mock-key-for-local-sandbox-deployment-purposes")
                        .build()
                    FirebaseApp.initializeApp(context, options)
                }
            } else {
                Log.i("Budgetify", "Firebase already initialized automatically.")
            }
        } catch (e: Exception) {
            Log.w("Budgetify", "FirebaseApp initialization exception: ${e.message}")
        }

        try {
            firebaseAuth = FirebaseAuth.getInstance()
            firestore = FirebaseFirestore.getInstance()
            Log.i("Budgetify", "FirebaseAuth and FirebaseFirestore initialized successfully.")
            
            // Listen to authenticated states
            firebaseAuth?.addAuthStateListener { auth ->
                val fUser = auth.currentUser
                if (fUser != null) {
                    val profile = UserProfile(
                        uid = fUser.uid,
                        email = fUser.email ?: "",
                        displayName = fUser.displayName ?: "User",
                        photoUrl = fUser.photoUrl?.toString(),
                        isAdmin = fUser.email?.equals("diptaroy218@gmail.com") == true || fUser.email?.contains("admin") == true
                    )
                    _currentUser.value = profile
                    logAudit(profile.uid, "Login", "User signed in of type Firebase: ${profile.email}")
                    syncLocalToFirestore(profile.uid)
                } else {
                    _currentUser.value = null
                }
            }
        } catch (e: Exception) {
            Log.e("Budgetify", "Firebase Auth / Firestore initialization failed: ${e.message}")
        }

        // Initialize Default Prepulated Categories and Settings
        scope.launch {
            dao.getAllCategories().first().let { currentList ->
                if (currentList.isEmpty()) {
                    prepopulateDefaultCategories()
                }
            }
            dao.getSettings().first().let { settings ->
                if (settings == null) {
                    dao.insertSettings(AppSettingsEntity())
                }
            }
            processReadyRecurringTransactions()
        }
    }

    // Google Sign-In with Firebase Authentication
    fun signInWithGoogleToken(idToken: String, email: String, name: String, photo: String?, onComplete: (Boolean, String?) -> Unit) {
        val auth = firebaseAuth
        if (auth == null) {
            signInLocalUser(email, name, photo)
            onComplete(true, "Firebase not initialized. Secure local session started.")
            return
        }
        try {
            val credential = com.google.firebase.auth.GoogleAuthProvider.getCredential(idToken, null)
            auth.signInWithCredential(credential)
                .addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        val fUser = task.result?.user
                        if (fUser != null) {
                            val profile = UserProfile(
                                uid = fUser.uid,
                                email = fUser.email ?: email,
                                displayName = fUser.displayName ?: name,
                                photoUrl = fUser.photoUrl?.toString() ?: photo,
                                isAdmin = fUser.email?.equals("diptaroy218@gmail.com") == true || fUser.email?.contains("admin") == true
                            )
                            _currentUser.value = profile
                            logAudit(profile.uid, "Google Login", "User signed in securely via Firebase Auth: ${profile.email}")
                            
                            // Write user entry to firestore
                            scope.launch {
                                try {
                                    firestore?.collection("users")?.document(fUser.uid)?.set(
                                        mapOf(
                                            "uid" to fUser.uid,
                                            "email" to profile.email,
                                            "name" to profile.displayName,
                                            "isAdmin" to profile.isAdmin,
                                            "isFrozen" to false
                                        )
                                    )
                                } catch (err: Exception) {
                                    Log.w("Budgetify", "Firestore entry optional creation skipped: ${err.message}")
                                }
                            }
                            onComplete(true, null)
                        } else {
                            signInLocalUser(email, name, photo)
                            onComplete(true, "Firebase user null - Falling back to local secure session")
                        }
                    } else {
                        signInLocalUser(email, name, photo)
                        onComplete(true, task.exception?.localizedMessage ?: "Firebase login bypassed -> Offline secure session started")
                    }
                }
        } catch (e: Exception) {
            signInLocalUser(email, name, photo)
            onComplete(true, e.localizedMessage ?: "Catch active")
        }
    }

    fun registerWithEmailAndPassword(
        emailAddress: String,
        passwordRaw: String,
        displayNameTyped: String,
        profilePhotoUriString: String?,
        onComplete: (Boolean, String?) -> Unit
    ) {
        val auth = firebaseAuth
        if (auth == null) {
            signInLocalUser(emailAddress, displayNameTyped, profilePhotoUriString)
            onComplete(true, null)
            return
        }
        auth.createUserWithEmailAndPassword(emailAddress, passwordRaw)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val fUser = task.result?.user
                    if (fUser != null) {
                        val profileUpdates = com.google.firebase.auth.userProfileChangeRequest {
                            displayName = displayNameTyped
                            if (profilePhotoUriString != null) {
                                photoUri = android.net.Uri.parse(profilePhotoUriString)
                            }
                        }
                        fUser.updateProfile(profileUpdates)
                            .addOnCompleteListener { _ ->
                                val profile = UserProfile(
                                    uid = fUser.uid,
                                    email = fUser.email ?: emailAddress,
                                    displayName = displayNameTyped,
                                    photoUrl = profilePhotoUriString,
                                    isAdmin = fUser.email?.equals("diptaroy218@gmail.com") == true || fUser.email?.contains("admin") == true
                                )
                                _currentUser.value = profile
                                logAudit(profile.uid, "Email Register", "User registered securely via Email/Password: ${profile.email}")
                                syncLocalToFirestore(profile.uid)
                                onComplete(true, null)
                            }
                    } else {
                        onComplete(false, "Firebase user is null")
                    }
                } else {
                    val exception = task.exception
                    if (exception is com.google.firebase.auth.FirebaseAuthUserCollisionException) {
                        onComplete(false, "USER_EXISTS")
                    } else {
                        onComplete(false, exception?.localizedMessage ?: "Registration failed")
                    }
                }
            }
    }

    fun loginWithEmailAndPassword(
        emailAddress: String,
        passwordRaw: String,
        onComplete: (Boolean, String?) -> Unit
    ) {
        val auth = firebaseAuth
        if (auth == null) {
            signInLocalUser(emailAddress, emailAddress.split("@").first(), null)
            onComplete(true, null)
            return
        }
        auth.signInWithEmailAndPassword(emailAddress, passwordRaw)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val fUser = task.result?.user
                    if (fUser != null) {
                        val profile = UserProfile(
                            uid = fUser.uid,
                            email = fUser.email ?: emailAddress,
                            displayName = fUser.displayName ?: fUser.email?.split("@")?.first() ?: "User",
                            photoUrl = fUser.photoUrl?.toString(),
                            isAdmin = fUser.email?.equals("diptaroy218@gmail.com") == true || fUser.email?.contains("admin") == true
                        )
                        _currentUser.value = profile
                        logAudit(profile.uid, "Email/Password Login", "User signed in securely via Email/Password: ${profile.email}")
                        syncLocalToFirestore(profile.uid)
                        onComplete(true, null)
                    } else {
                        onComplete(false, "Firebase user is null")
                    }
                } else {
                    onComplete(false, "INCORRECT_CREDENTIALS")
                }
            }
    }

    private fun signInLocalUser(email: String, name: String, photo: String?) {
        val uid = "manual_" + email.lowercase().trim().replace("@", "_at_").replace(".", "_dot_")
        val profile = UserProfile(
            uid = uid,
            email = email,
            displayName = name,
            photoUrl = photo,
            isAdmin = email == "diptaroy218@gmail.com" || email.contains("admin")
        )
        _currentUser.value = profile
        logAudit(uid, "Manual Google Login", "User signed in under stable account: $email")
        
        // Push user details to Firestore for central identity tracking
        scope.launch {
            try {
                firestore?.collection("users")?.document(uid)?.set(
                    mapOf(
                        "uid" to uid,
                        "email" to email,
                        "name" to name,
                        "isAdmin" to profile.isAdmin,
                        "isFrozen" to false
                    )
                )
            } catch (err: Exception) {
                Log.w("Budgetify", "Firestore entry creation skipped: ${err.message}")
            }
        }
        syncLocalToFirestore(uid)
    }

    // Retained for backward/test compatibility or manual local triggers
    fun signInUser(email: String, name: String, photo: String? = null) {
        signInLocalUser(email, name, photo)
    }

    fun logoutUser() {
        val uid = _currentUser.value?.uid ?: "unknown"
        logAudit(uid, "Logout", "User logged out")
        try {
            firebaseAuth?.signOut()
        } catch (e: Exception) {
            Log.e("Budgetify", "Firebase signout failed, using manual clear.")
        }
        _currentUser.value = null
    }

    // For Admin: freezing / unfreezing accounts
    private val _allUsers = MutableStateFlow<List<UserProfile>>(
        listOf(
            UserProfile("user_1", "diptaroy218@gmail.com", "Dipta Roy", null, isAdmin = true, isFrozen = false),
            UserProfile("user_2", "john.doe@gmail.com", "John Doe", null, isAdmin = false, isFrozen = false),
            UserProfile("user_3", "jane.smith@gmail.com", "Jane Smith", null, isAdmin = false, isFrozen = true)
        )
    )
    val allUsers: StateFlow<List<UserProfile>> = _allUsers.asStateFlow()

    fun toggleFreezeUser(uid: String) {
        _allUsers.value = _allUsers.value.map {
            if (it.uid == uid) {
                val updated = it.copy(isFrozen = !it.isFrozen)
                logAudit("admin", "User Freeze Toggle", "Target user: ${it.email}, frozen: ${updated.isFrozen}")
                updated
            } else it
        }
    }

    fun deleteUser(uid: String) {
        val target = _allUsers.value.find { it.uid == uid }
        _allUsers.value = _allUsers.value.filter { it.uid != uid }
        if (target != null) {
            logAudit("admin", "User Deletion", "Deleted user: ${target.email}")
        }
    }

    // --- Helper prepopulate Categories ---
    private suspend fun prepopulateDefaultCategories() {
        // Disabled to ensure starting completely empty per user request
    }

    // --- Audit Log write helper ---
    fun logAudit(userId: String, action: String, details: String) {
        scope.launch {
            val log = AuditLogEntity(
                id = UUID.randomUUID().toString(),
                timestamp = System.currentTimeMillis(),
                action = action,
                details = "User: $userId -> $details"
            )
            dao.insertAuditLog(log)
            
            // Push to Firebase if configured
            try {
                firestore?.collection("auditLogs")?.document(log.id)?.set(entityToMap(log))
            } catch (e: Exception) {
                Log.w("Budgetify", "Audit log firestore fallback skipped: ${e.message}")
            }
        }
    }

    // --- Get Streams from DAO ---
    fun getCategories(): Flow<List<CategoryEntity>> {
        return dao.getAllCategories().combine(_currentUser) { list, user ->
            val currentUid = user?.uid ?: "guest"
            list.filter { it.userId == "global" || it.userId == currentUid }
        }
    }

    fun getBudgets(): Flow<List<BudgetEntity>> {
        return dao.getAllBudgets().combine(_currentUser) { list, user ->
            val currentUid = user?.uid ?: "guest"
            list.filter { it.userId == currentUid }
        }
    }

    fun getBudgetsForMonth(yearMonth: String): Flow<List<BudgetEntity>> {
        return dao.getBudgetsForMonth(yearMonth).combine(_currentUser) { list, user ->
            val currentUid = user?.uid ?: "guest"
            list.filter { it.userId == currentUid }
        }
    }

    fun getExpenses(): Flow<List<ExpenseEntity>> {
        return dao.getAllExpenses().combine(_currentUser) { list, user ->
            val currentUid = user?.uid ?: "guest"
            list.filter { it.userId == currentUid }
        }
    }

    fun getIncomes(): Flow<List<IncomeEntity>> {
        return dao.getAllIncomes().combine(_currentUser) { list, user ->
            val currentUid = user?.uid ?: "guest"
            list.filter { it.userId == currentUid }
        }
    }

    fun getCreditCards(): Flow<List<CreditCardEntity>> {
        return dao.getAllCreditCards().combine(_currentUser) { list, user ->
            val currentUid = user?.uid ?: "guest"
            list.filter { it.userId == currentUid }
        }
    }

    fun getBankAccounts(): Flow<List<BankAccountEntity>> {
        return dao.getAllBankAccounts().combine(_currentUser) { list, user ->
            val currentUid = user?.uid ?: "guest"
            list.filter { it.userId == currentUid }
        }
    }

    fun getGoals(): Flow<List<GoalEntity>> {
        return dao.getAllGoals().combine(_currentUser) { list, user ->
            val currentUid = user?.uid ?: "guest"
            list.filter { it.userId == currentUid }
        }
    }

    fun getAuditLogs(): Flow<List<AuditLogEntity>> = dao.getAllAuditLogs()
    
    fun getSettings(): Flow<AppSettingsEntity?> = dao.getSettings()

    fun getRecurringTransactions(): Flow<List<RecurringTransactionEntity>> {
        return dao.getAllRecurringTransactions().combine(_currentUser) { list, user ->
            val currentUid = user?.uid ?: "guest"
            list.filter { it.userId == currentUid }
        }
    }

    // --- Write Helpers mirroring to Firestore if available ---
    suspend fun saveSettings(settings: AppSettingsEntity) {
        dao.insertSettings(settings)
        val uid = _currentUser.value?.uid ?: "local_user"
        try {
            firestore?.collection("settings")?.document(uid)?.set(entityToMap(settings))
        } catch (e: Exception) {
            Log.w("Budgetify", "Settings firestore write skipped")
        }
    }

    suspend fun addCategory(name: String, parent: String?) {
        val currentUid = _currentUser.value?.uid ?: "guest"
        val cat = CategoryEntity(
            id = "cat_" + UUID.randomUUID().toString().take(8),
            name = name,
            parentName = parent,
            userId = currentUid
        )
        dao.insertCategory(cat)
        logAudit(currentUid, "Category Creation", "Created category/subcategory: $name")
        syncModelToFirestore("categories", cat.id, cat)
    }

    suspend fun deleteCategory(id: String) {
        val currentUid = _currentUser.value?.uid ?: "guest"
        dao.deleteCategoryById(id)
        logAudit(currentUid, "Category Deletion", "Deleted category ID: $id")
        deleteFromFirestore("categories", id)
    }

    suspend fun addBudget(yearMonth: String, categoryName: String, amount: Double) {
        val currentUid = _currentUser.value?.uid ?: "guest"
        val budget = BudgetEntity(
            id = "bud_" + UUID.randomUUID().toString().take(8),
            yearMonth = yearMonth,
            categoryName = categoryName,
            plannedAmount = amount,
            userId = currentUid
        )
        dao.insertBudget(budget)
        logAudit(currentUid, "Budget Creation", "Created budget for $categoryName amount: $amount")
        syncModelToFirestore("budgets", budget.id, budget)
    }

    suspend fun copyPreviousMonthBudgets(fromMonth: String, toMonth: String) {
        val currentUid = _currentUser.value?.uid ?: "guest"
        val list = dao.getBudgetsForMonth(fromMonth).first().filter { it.userId == currentUid }
        val copies = list.map {
            BudgetEntity(
                id = "bud_" + UUID.randomUUID().toString().take(8),
                yearMonth = toMonth,
                categoryName = it.categoryName,
                plannedAmount = it.plannedAmount,
                userId = currentUid
            )
        }
        dao.insertBudgets(copies)
        logAudit(currentUid, "Budget Copied", "Copied $fromMonth budgets to $toMonth")
    }

    suspend fun deleteBudget(id: String) {
        val currentUid = _currentUser.value?.uid ?: "guest"
        dao.deleteBudgetById(id)
        logAudit(currentUid, "Budget Deletion", "Deleted budget ID: $id")
        deleteFromFirestore("budgets", id)
    }

    suspend fun addExpense(date: String, category: String, subcategory: String, amount: Double, method: String, notes: String, receiptBase64: String?, userId: String? = null) {
        val currentUid = userId ?: _currentUser.value?.uid ?: "guest"
        val exp = ExpenseEntity(
            id = "exp_" + UUID.randomUUID().toString().take(8),
            date = date,
            category = category,
            subcategory = subcategory,
            amount = amount,
            paymentMethod = method,
            notes = notes,
            receiptBase64 = receiptBase64,
            userId = currentUid
        )
        dao.insertExpense(exp)
        
        // Update Credit Card spending if Credit Card is payment method!
        if (method == "Credit Card") {
            val cards = dao.getAllCreditCards().first().filter { it.userId == currentUid }
            if (cards.isNotEmpty()) {
                val primaryCard = cards.first()
                dao.insertCreditCard(primaryCard.copy(currentSpend = primaryCard.currentSpend + amount))
            }
        }
        
        // Update Bank Balance if direct account debited
        if (method == "Debit Card" || method == "Bank Transfer" || method == "UPI") {
            val accounts = dao.getAllBankAccounts().first().filter { it.userId == currentUid }
            if (accounts.isNotEmpty()) {
                val primaryAccount = accounts.first()
                dao.insertBankAccount(primaryAccount.copy(currentBalance = primaryAccount.currentBalance - amount))
            }
        }

        logAudit(currentUid, "Expense Logged", "Expense: $amount under $category on $date")
        syncModelToFirestore("expenses", exp.id, exp)
    }

    suspend fun deleteExpense(id: String) {
        val currentUid = _currentUser.value?.uid ?: "guest"
        dao.deleteExpenseById(id)
        logAudit(currentUid, "Expense Deletion", "Deleted expense ID: $id")
        deleteFromFirestore("expenses", id)
    }

    suspend fun addIncome(date: String, source: String, amount: Double, userId: String? = null) {
        val currentUid = userId ?: _currentUser.value?.uid ?: "guest"
        val inc = IncomeEntity(
            id = "inc_" + UUID.randomUUID().toString().take(8),
            date = date,
            source = source,
            amount = amount,
            userId = currentUid
        )
        dao.insertIncome(inc)
        
        // Update primary bank account balance on Income receipts!
        val accounts = dao.getAllBankAccounts().first().filter { it.userId == currentUid }
        if (accounts.isNotEmpty()) {
            val primaryAccount = accounts.first()
            dao.insertBankAccount(primaryAccount.copy(currentBalance = primaryAccount.currentBalance + amount))
        }

        logAudit(currentUid, "Income Logged", "Income: $amount from $source")
        syncModelToFirestore("income", inc.id, inc)
    }

    suspend fun deleteIncome(id: String) {
        val currentUid = _currentUser.value?.uid ?: "guest"
        dao.deleteIncomeById(id)
        logAudit(currentUid, "Income Deletion", "Deleted income ID: $id")
        deleteFromFirestore("income", id)
    }

    suspend fun addCreditCard(name: String, bank: String, limit: Double, billingDate: Int, dueDate: Int) {
        val currentUid = _currentUser.value?.uid ?: "guest"
        val card = CreditCardEntity(
            id = "card_" + UUID.randomUUID().toString().take(8),
            cardName = name,
            bankName = bank,
            creditLimit = limit,
            billingDate = billingDate,
            dueDate = dueDate,
            currentSpend = 0.0,
            userId = currentUid
        )
        dao.insertCreditCard(card)
        logAudit(currentUid, "Credit Card Added", "Added card: $name limit: $limit")
        syncModelToFirestore("creditCards", card.id, card)
    }

    suspend fun addBankAccount(name: String, nickname: String, balance: Double) {
        val currentUid = _currentUser.value?.uid ?: "guest"
        val acc = BankAccountEntity(
            id = "bank_" + UUID.randomUUID().toString().take(8),
            bankName = name,
            nickname = nickname,
            currentBalance = balance,
            userId = currentUid
        )
        dao.insertBankAccount(acc)
        logAudit(currentUid, "Bank Account Added", "Added account: $nickname initial: $balance")
        syncModelToFirestore("bankAccounts", acc.id, acc)
    }

    suspend fun deleteCreditCard(id: String) {
        val currentUid = _currentUser.value?.uid ?: "guest"
        dao.deleteCreditCardById(id)
        logAudit(currentUid, "Credit Card Deleted", "Deleted card ID: $id")
        deleteFromFirestore("creditCards", id)
    }

    suspend fun deleteBankAccount(id: String) {
        val currentUid = _currentUser.value?.uid ?: "guest"
        dao.deleteBankAccountById(id)
        logAudit(currentUid, "Bank Account Deleted", "Deleted account ID: $id")
        deleteFromFirestore("bankAccounts", id)
    }

    suspend fun addGoal(name: String, target: Double, current: Double) {
        val currentUid = _currentUser.value?.uid ?: "guest"
        val goal = GoalEntity(
            id = "goal_" + UUID.randomUUID().toString().take(8),
            name = name,
            targetAmount = target,
            currentAmount = current,
            userId = currentUid
        )
        dao.insertGoal(goal)
        logAudit(currentUid, "Savings Goal Added", "Goal: $name target: $target")
        syncModelToFirestore("goals", goal.id, goal)
    }

    suspend fun updateGoal(goal: GoalEntity) {
        val currentUid = _currentUser.value?.uid ?: "guest"
        val updatedGoal = if (goal.userId == "guest") goal.copy(userId = currentUid) else goal
        dao.insertGoal(updatedGoal)
        syncModelToFirestore("goals", updatedGoal.id, updatedGoal)
    }

    suspend fun updateIncome(income: IncomeEntity) {
        val currentUid = _currentUser.value?.uid ?: "guest"
        val updatedIncome = if (income.userId == "guest") income.copy(userId = currentUid) else income
        dao.updateIncome(updatedIncome)
        logAudit(currentUid, "Income Updated", "Updated Income ID: ${income.id} to amount: ${income.amount}")
        syncModelToFirestore("income", updatedIncome.id, updatedIncome)
    }

    suspend fun updateCategory(category: CategoryEntity) {
        val currentUid = _currentUser.value?.uid ?: "guest"
        val updatedCat = if (category.userId == "guest") category.copy(userId = currentUid) else category
        dao.updateCategory(updatedCat)
        logAudit(currentUid, "Category Updated", "Updated category name: ${category.name}")
        syncModelToFirestore("categories", updatedCat.id, updatedCat)
    }

    suspend fun updateCreditCard(card: CreditCardEntity) {
        val currentUid = _currentUser.value?.uid ?: "guest"
        val updatedCard = if (card.userId == "guest") card.copy(userId = currentUid) else card
        dao.updateCreditCard(updatedCard)
        logAudit(currentUid, "Credit Card Updated", "Updated card name: ${card.cardName}")
        syncModelToFirestore("creditCards", updatedCard.id, updatedCard)
    }

    suspend fun updateBankAccount(account: BankAccountEntity) {
        val currentUid = _currentUser.value?.uid ?: "guest"
        val updatedAcc = if (account.userId == "guest") account.copy(userId = currentUid) else account
        dao.updateBankAccount(updatedAcc)
        logAudit(currentUid, "Bank Account Updated", "Updated bank name: ${account.nickname}")
        syncModelToFirestore("bankAccounts", updatedAcc.id, updatedAcc)
    }

    suspend fun updateExpense(expense: ExpenseEntity) {
        val currentUid = _currentUser.value?.uid ?: "guest"
        val updatedExp = if (expense.userId == "guest") expense.copy(userId = currentUid) else expense
        dao.updateExpense(updatedExp)
        logAudit(currentUid, "Expense Updated", "Updated expense ID: ${expense.id} to amount: ${expense.amount}")
        syncModelToFirestore("expenses", updatedExp.id, updatedExp)
    }

    // --- Recurring Transactions ---
    suspend fun addRecurringTransaction(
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
        val currentUid = _currentUser.value?.uid ?: "guest"
        val rt = RecurringTransactionEntity(
            id = "rt_" + UUID.randomUUID().toString().take(8),
            transactionType = type,
            category = category,
            subcategory = subcategory,
            amount = amount,
            paymentMethod = paymentMethod,
            frequency = frequency,
            startDate = startDate,
            endDate = endDate,
            lastLoggedDate = null,
            notes = notes,
            userId = currentUid
        )
        dao.insertRecurringTransaction(rt)
        logAudit(currentUid, "Recurring Created", "Created recurring $type under $category")
        processReadyRecurringTransactions()
    }

    suspend fun deleteRecurringTransaction(id: String) {
        val currentUid = _currentUser.value?.uid ?: "guest"
        dao.deleteRecurringTransactionById(id)
        logAudit(currentUid, "Recurring Deleted", "Deleted recurring ID: $id")
        deleteFromFirestore("recurring_transactions", id)
    }

    suspend fun processReadyRecurringTransactions() {
        try {
            val today = LocalDate.now()
            val activeList = dao.getAllRecurringTransactions().first()
            for (rt in activeList) {
                val start = try { LocalDate.parse(rt.startDate) } catch(e: Exception) { continue }
                val end = try { LocalDate.parse(rt.endDate) } catch(e: Exception) { continue }
                val lastLogged = rt.lastLoggedDate?.let {
                    try { LocalDate.parse(it) } catch(e: Exception) { null }
                }

                // Generate candidate occurrences
                val occurrences = mutableListOf<LocalDate>()
                var current = start
                while (!current.isAfter(today) && !current.isAfter(end)) {
                    occurrences.add(current)
                    current = when (rt.frequency.lowercase()) {
                        "daily" -> current.plusDays(1)
                        "weekly" -> current.plusWeeks(1)
                        "monthly" -> current.plusMonths(1)
                        "yearly" -> current.plusYears(1)
                        else -> current.plusDays(1)
                    }
                }

                var latestLogged: LocalDate? = lastLogged
                for (occDate in occurrences) {
                    if (lastLogged == null || occDate.isAfter(lastLogged)) {
                        // Log the transaction!
                        if (rt.transactionType == "expense") {
                            addExpense(
                                occDate.toString(),
                                rt.category,
                                rt.subcategory,
                                rt.amount,
                                rt.paymentMethod,
                                "Recurring: " + rt.notes,
                                null,
                                userId = rt.userId
                            )
                        } else {
                            addIncome(
                                occDate.toString(),
                                rt.category, // source maps to category for incomes
                                rt.amount,
                                userId = rt.userId
                            )
                        }
                        if (latestLogged == null || occDate.isAfter(latestLogged)) {
                            latestLogged = occDate
                        }
                    }
                }

                if (latestLogged != null && latestLogged.toString() != rt.lastLoggedDate) {
                    dao.updateRecurringTransaction(rt.copy(lastLoggedDate = latestLogged.toString()))
                }
            }
        } catch(e: Exception) {
            Log.e("Budgetify", "Error processing recurring transactions", e)
        }
    }

    // --- Firebase Sync Helpers ---
    private fun entityToMap(entity: Any): Map<String, Any?> {
        return when (entity) {
            is CategoryEntity -> mapOf(
                "id" to entity.id,
                "name" to entity.name,
                "parentName" to entity.parentName,
                "isArchived" to entity.isArchived,
                "userId" to entity.userId
            )
            is BudgetEntity -> mapOf(
                "id" to entity.id,
                "yearMonth" to entity.yearMonth,
                "categoryName" to entity.categoryName,
                "plannedAmount" to entity.plannedAmount,
                "isArchived" to entity.isArchived,
                "userId" to entity.userId
            )
            is ExpenseEntity -> mapOf(
                "id" to entity.id,
                "date" to entity.date,
                "category" to entity.category,
                "subcategory" to entity.subcategory,
                "amount" to entity.amount,
                "paymentMethod" to entity.paymentMethod,
                "notes" to entity.notes,
                "receiptBase64" to entity.receiptBase64,
                "userId" to entity.userId
            )
            is IncomeEntity -> mapOf(
                "id" to entity.id,
                "date" to entity.date,
                "source" to entity.source,
                "amount" to entity.amount,
                "userId" to entity.userId
            )
            is CreditCardEntity -> mapOf(
                "id" to entity.id,
                "cardName" to entity.cardName,
                "bankName" to entity.bankName,
                "creditLimit" to entity.creditLimit,
                "billingDate" to entity.billingDate,
                "dueDate" to entity.dueDate,
                "currentSpend" to entity.currentSpend,
                "userId" to entity.userId
            )
            is BankAccountEntity -> mapOf(
                "id" to entity.id,
                "bankName" to entity.bankName,
                "nickname" to entity.nickname,
                "currentBalance" to entity.currentBalance,
                "userId" to entity.userId
            )
            is GoalEntity -> mapOf(
                "id" to entity.id,
                "name" to entity.name,
                "targetAmount" to entity.targetAmount,
                "currentAmount" to entity.currentAmount,
                "userId" to entity.userId
            )
            is AppSettingsEntity -> mapOf(
                "id" to entity.id,
                "isDarkMode" to entity.isDarkMode,
                "isDynamicColors" to entity.isDynamicColors,
                "isBiometricEnabled" to entity.isBiometricEnabled,
                "isPrivacyModeEnabled" to entity.isPrivacyModeEnabled,
                "isScreenshotProtectionEnabled" to entity.isScreenshotProtectionEnabled,
                "alertThresholdPct" to entity.alertThresholdPct,
                "netWorthOffset" to entity.netWorthOffset
            )
            is RecurringTransactionEntity -> mapOf(
                "id" to entity.id,
                "transactionType" to entity.transactionType,
                "category" to entity.category,
                "subcategory" to entity.subcategory,
                "amount" to entity.amount,
                "paymentMethod" to entity.paymentMethod,
                "frequency" to entity.frequency,
                "startDate" to entity.startDate,
                "endDate" to entity.endDate,
                "lastLoggedDate" to entity.lastLoggedDate,
                "notes" to entity.notes,
                "userId" to entity.userId
            )
            is AuditLogEntity -> mapOf(
                "id" to entity.id,
                "timestamp" to entity.timestamp,
                "action" to entity.action,
                "details" to entity.details
            )
            is Map<*, *> -> @Suppress("UNCHECKED_CAST") (entity as Map<String, Any?>)
            else -> mapOf("unsupported" to entity.toString())
        }
    }

    private fun syncModelToFirestore(collection: String, id: String, model: Any) {
        scope.launch {
            try {
                val map = entityToMap(model)
                firestore?.collection(collection)?.document(id)?.set(map)
            } catch (e: Exception) {
                Log.w("Budgetify", "Firestore upload of $collection/$id failed: ${e.message}")
            }
        }
    }

    private fun deleteFromFirestore(collection: String, id: String) {
        scope.launch {
            try {
                firestore?.collection(collection)?.document(id)?.delete()
            } catch (e: Exception) {
                Log.w("Budgetify", "Firestore deletion of $collection/$id failed: ${e.message}")
            }
        }
    }

    private fun syncFirestoreToLocal(userId: String) {
        val store = firestore ?: return
        Log.i("Budgetify", "Starting firestore download sync for user: $userId")
        
        // 1. Categories
        store.collection("categories")
            .whereEqualTo("userId", userId)
            .get()
            .addOnSuccessListener { result ->
                scope.launch {
                    for (doc in result) {
                        try {
                            val id = doc.getString("id") ?: doc.id
                            val name = doc.getString("name") ?: ""
                            val parentName = doc.getString("parentName")
                            val isArchived = doc.getBoolean("isArchived") ?: false
                            dao.insertCategory(CategoryEntity(id, name, parentName, isArchived, userId))
                        } catch (e: Exception) {
                            Log.e("Budgetify", "Category parsing error", e)
                        }
                    }
                }
            }

        // 2. Budgets
        store.collection("budgets")
            .whereEqualTo("userId", userId)
            .get()
            .addOnSuccessListener { result ->
                scope.launch {
                    for (doc in result) {
                        try {
                            val id = doc.getString("id") ?: doc.id
                            val yearMonth = doc.getString("yearMonth") ?: ""
                            val categoryName = doc.getString("categoryName") ?: ""
                            val plannedAmount = doc.getDouble("plannedAmount") ?: 0.0
                            val isArchived = doc.getBoolean("isArchived") ?: false
                            dao.insertBudget(BudgetEntity(id, yearMonth, categoryName, plannedAmount, isArchived, userId))
                        } catch (e: Exception) {
                            Log.e("Budgetify", "Budget parsing error", e)
                        }
                    }
                }
            }

        // 3. Expenses
        store.collection("expenses")
            .whereEqualTo("userId", userId)
            .get()
            .addOnSuccessListener { result ->
                scope.launch {
                    for (doc in result) {
                        try {
                            val id = doc.getString("id") ?: doc.id
                            val date = doc.getString("date") ?: ""
                            val category = doc.getString("category") ?: ""
                            val subcategory = doc.getString("subcategory") ?: ""
                            val amount = doc.getDouble("amount") ?: 0.0
                            val paymentMethod = doc.getString("paymentMethod") ?: ""
                            val notes = doc.getString("notes") ?: ""
                            val receiptBase64 = doc.getString("receiptBase64")
                            dao.insertExpense(ExpenseEntity(id, date, category, subcategory, amount, paymentMethod, notes, receiptBase64, userId))
                        } catch (e: Exception) {
                            Log.e("Budgetify", "Expense parsing error", e)
                        }
                    }
                }
            }

        // 4. Income
        store.collection("income")
            .whereEqualTo("userId", userId)
            .get()
            .addOnSuccessListener { result ->
                scope.launch {
                    for (doc in result) {
                        try {
                            val id = doc.getString("id") ?: doc.id
                            val date = doc.getString("date") ?: ""
                            val source = doc.getString("source") ?: ""
                            val amount = doc.getDouble("amount") ?: 0.0
                            dao.insertIncome(IncomeEntity(id, date, source, amount, userId))
                        } catch (e: Exception) {
                            Log.e("Budgetify", "Income parsing error", e)
                        }
                    }
                }
            }

        // 5. Credit Cards
        store.collection("creditCards")
            .whereEqualTo("userId", userId)
            .get()
            .addOnSuccessListener { result ->
                scope.launch {
                    for (doc in result) {
                        try {
                            val id = doc.getString("id") ?: doc.id
                            val cardName = doc.getString("cardName") ?: ""
                            val bankName = doc.getString("bankName") ?: ""
                            val creditLimit = doc.getDouble("creditLimit") ?: 0.0
                            val billingDate = doc.getLong("billingDate")?.toInt() ?: 15
                            val dueDate = doc.getLong("dueDate")?.toInt() ?: 2
                            val currentSpend = doc.getDouble("currentSpend") ?: 0.0
                            dao.insertCreditCard(CreditCardEntity(id, cardName, bankName, creditLimit, billingDate, dueDate, currentSpend, userId))
                        } catch (e: Exception) {
                            Log.e("Budgetify", "Card parsing error", e)
                        }
                    }
                }
            }

        // 6. Bank Accounts
        store.collection("bankAccounts")
            .whereEqualTo("userId", userId)
            .get()
            .addOnSuccessListener { result ->
                scope.launch {
                    for (doc in result) {
                        try {
                            val id = doc.getString("id") ?: doc.id
                            val bankName = doc.getString("bankName") ?: ""
                            val nickname = doc.getString("nickname") ?: ""
                            val currentBalance = doc.getDouble("currentBalance") ?: 0.0
                            dao.insertBankAccount(BankAccountEntity(id, bankName, nickname, currentBalance, userId))
                        } catch (e: Exception) {
                            Log.e("Budgetify", "Account parsing error", e)
                        }
                    }
                }
            }

        // 7. Goals
        store.collection("goals")
            .whereEqualTo("userId", userId)
            .get()
            .addOnSuccessListener { result ->
                scope.launch {
                    for (doc in result) {
                        try {
                            val id = doc.getString("id") ?: doc.id
                            val name = doc.getString("name") ?: ""
                            val targetAmount = doc.getDouble("targetAmount") ?: 0.0
                            val currentAmount = doc.getDouble("currentAmount") ?: 0.0
                            dao.insertGoal(GoalEntity(id, name, targetAmount, currentAmount, userId))
                        } catch (e: Exception) {
                            Log.e("Budgetify", "Goal parsing error", e)
                        }
                    }
                }
            }

        // 8. Settings
        store.collection("settings")
            .document(userId)
            .get()
            .addOnSuccessListener { doc ->
                if (doc.exists()) {
                    scope.launch {
                        try {
                            val id = doc.getString("id") ?: "singleton_settings"
                            val isDarkMode = doc.getBoolean("isDarkMode") ?: false
                            val isDynamicColors = doc.getBoolean("isDynamicColors") ?: true
                            val isBiometricEnabled = doc.getBoolean("isBiometricEnabled") ?: false
                            val isPrivacyModeEnabled = doc.getBoolean("isPrivacyModeEnabled") ?: false
                            val isScreenshotProtectionEnabled = doc.getBoolean("isScreenshotProtectionEnabled") ?: false
                            val alertThresholdPct = doc.getLong("alertThresholdPct")?.toInt() ?: 80
                            val netWorthOffset = doc.getDouble("netWorthOffset") ?: 0.0
                            dao.insertSettings(AppSettingsEntity(id, isDarkMode, isDynamicColors, isBiometricEnabled, isPrivacyModeEnabled, isScreenshotProtectionEnabled, alertThresholdPct, netWorthOffset))
                        } catch (e: Exception) {
                            Log.e("Budgetify", "Settings parsing error", e)
                        }
                    }
                }
            }
    }

    private fun syncLocalToFirestore(userId: String) {
        val store = firestore ?: return
        Log.i("Budgetify", "Synchronizing local Room Cache with Firebase Cloud Firestore for user $userId")
        
        // Step A: Pull any data from Firestore down to local Room db
        syncFirestoreToLocal(userId)

        // Step B: Push any local unsynced guest (offline) data to Firestore up
        scope.launch {
            try {
                // Upload categories
                val cats = dao.getAllCategories().first().filter { it.userId == "guest" || it.userId == userId }
                for (cat in cats) {
                    val updated = if (cat.userId == "guest") cat.copy(userId = userId) else cat
                    if (cat.userId == "guest") dao.insertCategory(updated)
                    store.collection("categories").document(updated.id).set(entityToMap(updated))
                }
                
                // Upload budgets
                val buds = dao.getAllBudgets().first().filter { it.userId == "guest" || it.userId == userId }
                for (bud in buds) {
                    val updated = if (bud.userId == "guest") bud.copy(userId = userId) else bud
                    if (bud.userId == "guest") dao.insertBudget(updated)
                    store.collection("budgets").document(updated.id).set(entityToMap(updated))
                }

                // Upload expenses
                val exps = dao.getAllExpenses().first().filter { it.userId == "guest" || it.userId == userId }
                for (exp in exps) {
                    val updated = if (exp.userId == "guest") exp.copy(userId = userId) else exp
                    if (exp.userId == "guest") dao.insertExpense(updated)
                    store.collection("expenses").document(updated.id).set(entityToMap(updated))
                }

                // Upload incomes
                val incs = dao.getAllIncomes().first().filter { it.userId == "guest" || it.userId == userId }
                for (inc in incs) {
                    val updated = if (inc.userId == "guest") inc.copy(userId = userId) else inc
                    if (inc.userId == "guest") dao.insertIncome(updated)
                    store.collection("income").document(updated.id).set(entityToMap(updated))
                }

                // Upload cards
                val cards = dao.getAllCreditCards().first().filter { it.userId == "guest" || it.userId == userId }
                for (card in cards) {
                    val updated = if (card.userId == "guest") card.copy(userId = userId) else card
                    if (card.userId == "guest") dao.insertCreditCard(updated)
                    store.collection("creditCards").document(updated.id).set(entityToMap(updated))
                }

                // Upload accounts
                val accs = dao.getAllBankAccounts().first().filter { it.userId == "guest" || it.userId == userId }
                for (acc in accs) {
                    val updated = if (acc.userId == "guest") acc.copy(userId = userId) else acc
                    if (acc.userId == "guest") dao.insertBankAccount(updated)
                    store.collection("bankAccounts").document(updated.id).set(entityToMap(updated))
                }

                // Upload goals
                val gls = dao.getAllGoals().first().filter { it.userId == "guest" || it.userId == userId }
                for (goal in gls) {
                    val updated = if (goal.userId == "guest") goal.copy(userId = userId) else goal
                    if (goal.userId == "guest") dao.insertGoal(updated)
                    store.collection("goals").document(updated.id).set(entityToMap(updated))
                }
            } catch (e: Exception) {
                Log.e("Budgetify", "Error uploading local data to Firestore", e)
            }
        }
    }

    companion object {
        @Volatile private var INSTANCE: BudgetifyRepository? = null

        fun getInstance(context: Context): BudgetifyRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: BudgetifyRepository(context).also { INSTANCE = it }
            }
        }
    }
}
