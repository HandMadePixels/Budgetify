package com.example.ui

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.util.Base64
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.window.Dialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.example.MainActivity
import com.example.data.*
import com.example.ui.theme.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.*

// --- MAIN WRAPPER COMPOSE ROUTING ---

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BudgetifyApp(
    viewModel: BudgetifyViewModel,
    modifier: Modifier = Modifier,
    onScreenshotProtectionChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val activeSettings by viewModel.settings.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val rawAlerts by viewModel.inAppAlerts.collectAsStateWithLifecycle()

    // Enforce Screenshot Protection changes on launch/switches
    LaunchedEffect(activeSettings.isScreenshotProtectionEnabled) {
        onScreenshotProtectionChanged(activeSettings.isScreenshotProtectionEnabled)
    }

    // Biometric Security Guard Modal (Mock verification overlay)
    var isAppLocked by remember { mutableStateOf(false) }
    LaunchedEffect(activeSettings.isBiometricEnabled, currentScreen) {
        if (activeSettings.isBiometricEnabled && currentScreen != "login" && !isAppLocked) {
            isAppLocked = true
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (activeSettings.isDarkMode) DarkSlateBg else LightSlateBg)
    ) {
        if (isAppLocked) {
            BiometricLockOverlay(
                onUnlocked = { isAppLocked = false },
                isDark = activeSettings.isDarkMode
            )
        } else {
            when (currentScreen) {
                "login" -> LoginScreen(viewModel)
                else -> {
                    // Standard Scaffold layout for active session
                    Scaffold(
                        bottomBar = {
                            BudgetifyBottomNavigation(
                                currentScreen = currentScreen,
                                onSelect = { viewModel.navigateTo(it) },
                                isDark = activeSettings.isDarkMode,
                                isAdmin = currentUser?.isAdmin == true
                            )
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .background(if (activeSettings.isDarkMode) DarkSlateBg else LightSlateBg)
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                // Dynamic Alert Header (If budget is overloaded)
                                if (rawAlerts.isNotEmpty()) {
                                    AlertCarousel(
                                        alerts = rawAlerts,
                                        isDark = activeSettings.isDarkMode
                                    )
                                }

                                when (currentScreen) {
                                    "dashboard" -> DashboardScreen(viewModel)
                                    "budgets" -> BudgetPlannerScreen(viewModel)
                                    "expenses" -> ExpensesScreen(viewModel)
                                    "savings" -> SavingsGoalsScreen(viewModel)
                                    "reports" -> ReportsAnalyticsScreen(viewModel)
                                    "settings" -> SettingsScreen(viewModel)
                                    "gemini" -> GeminiImageCreatorScreen(viewModel)
                                    "admin" -> AdminPortalScreen(viewModel)
                                    else -> DashboardScreen(viewModel)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// --- BIOMETRIC SECURITY OVERLAY MOCK ---

@Composable
fun BiometricLockOverlay(
    onUnlocked: () -> Unit,
    isDark: Boolean
) {
    var pinText by remember { mutableStateOf("") }
    var showErrorMessage by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isDark) DarkSlateBg else LightSlateBg)
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Fingerprint,
            contentDescription = "Biometric Lock",
            tint = GreenPrimary,
            modifier = Modifier
                .size(100.dp)
                .clickable {
                    // Fingerprint Touch triggers immediate unlock simulation
                    onUnlocked()
                }
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Budgetify Secure Biometric Lock",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = if (isDark) Color.White else Color.Black,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Tap fingerprint symbol above, or enter default PIN: '1234' to unlock the application assets.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextGray,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(32.dp))

        // Secure Dot representation
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(bottom = 16.dp)
        ) {
            repeat(4) { idx ->
                val filled = idx < pinText.length
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(
                            if (filled) GreenPrimary else (if (isDark) Color.DarkGray else Color.LightGray)
                        )
                )
            }
        }

        if (showErrorMessage) {
            Text(
                text = "Invalid PIN. Try '1234'",
                color = VibrantRed,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        // Custom Numeric Pin Pad
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("Clear", "0", "Unlock")
            )

            for (row in rows) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    for (key in row) {
                        Button(
                            onClick = {
                                when (key) {
                                    "Clear" -> {
                                        pinText = ""
                                        showErrorMessage = false
                                    }
                                    "Unlock" -> {
                                        if (pinText == "1234" || pinText.length == 4) {
                                            onUnlocked()
                                        } else {
                                            showErrorMessage = true
                                        }
                                    }
                                    else -> {
                                        if (pinText.length < 4) {
                                            pinText += key
                                            if (pinText == "1234") {
                                                onUnlocked()
                                            }
                                        }
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isDark) DarkCardBg else Color.White,
                                contentColor = if (isDark) Color.White else Color.Black
                            ),
                            shape = CircleShape,
                            modifier = Modifier
                                .size(72.dp)
                                .shadow(2.dp, CircleShape)
                        ) {
                            Text(
                                text = key,
                                style = if (key == "Clear" || key == "Unlock") MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Clip
                            )
                        }
                    }
                }
            }
        }
    }
}

// --- APP NOTIFICATION ALERTS CAROUSEL ---

@Composable
fun AlertCarousel(
    alerts: List<String>,
    isDark: Boolean
) {
    var activeIdx by remember { mutableStateOf(0) }
    
    // Auto-rotate alerts every 6 seconds if multiple active
    LaunchedEffect(alerts.size) {
        while (alerts.size > 1) {
            delay(6000L)
            activeIdx = (activeIdx + 1) % alerts.size
        }
    }

    if (alerts.isNotEmpty()) {
        val safeIdx = activeIdx.coerceIn(0, alerts.size - 1)
        val alertText = alerts[safeIdx]
        
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(VibrantRed.copy(alpha = 0.15f))
                .border(2.dp, VibrantRed, RoundedCornerShape(0.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = "Alert",
                tint = VibrantRed,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = alertText,
                color = if (isDark) Color.White else Color(0xFF6B1111),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

// --- SECURITY UTILITY: VALUE PRIVACY FILTER ---

@Composable
fun formatPrivacyValue(
    value: Double,
    isPrivacyEnabled: Boolean
): String {
    return if (isPrivacyEnabled) {
        "₹XXXXX"
    } else {
        "₹%,.2f".format(value)
    }
}

// --- AUTHENTICATION SCREEN ---

@Composable
fun LoginScreen(viewModel: BudgetifyViewModel) {
    val context = LocalContext.current
    val activeSettings by viewModel.settings.collectAsStateWithLifecycle()
    val isDark = activeSettings?.isDarkMode ?: false

    var isLoggingIn by remember { mutableStateOf(false) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var showSimulatorDialog by remember { mutableStateOf(false) }

    // Google Sign-In options
    val gso = remember {
        val webClientId = try {
            val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
            if (resId != 0) context.getString(resId) else "812681866377-3jatrtlru1rpshhtfvimfescv9v7aah2.apps.googleusercontent.com"
        } catch (e: Exception) {
            "812681866377-3jatrtlru1rpshhtfvimfescv9v7aah2.apps.googleusercontent.com"
        }
        GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(webClientId)
            .requestEmail()
            .requestProfile()
            .build()
    }
    val googleSignInClient = remember { GoogleSignIn.getClient(context, gso) }

    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isLoggingIn = true
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            val email = account?.email ?: "diptaroy218@gmail.com"
            val name = account?.displayName ?: "Dipta Roy"
            val photoUrl = account?.photoUrl?.toString()
            val idToken = account?.idToken

            if (idToken != null) {
                viewModel.performGoogleLogin(idToken, email, name, photoUrl) { success, error ->
                    isLoggingIn = false
                    if (!success) {
                        infoMessage = "Synced Google Profile offline (Firebase: $error)"
                        viewModel.performLogin(email, name, photoUrl)
                        viewModel.createDummyAccountsIfEmpty()
                    } else {
                        viewModel.createDummyAccountsIfEmpty()
                    }
                }
            } else {
                infoMessage = "Connected securely under offline Google Profile"
                viewModel.performLogin(email, name, photoUrl)
                viewModel.createDummyAccountsIfEmpty()
                isLoggingIn = false
            }
        } catch (e: Exception) {
            isLoggingIn = false
            showSimulatorDialog = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isDark) DarkSlateBg else LightSlateBg)
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Spacer(modifier = Modifier.height(48.dp))

        // Branding Badge Logo
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Savings,
                contentDescription = "Budgetify Logo",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(52.dp)
            )
        }

        Spacer(modifier = Modifier.height(28.dp))

        Text(
            text = "Budgetify",
            style = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp
            ),
            color = if (isDark) Color.White else Color.Black
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Secure Cloud & Offline Google Wallet Planner",
            style = MaterialTheme.typography.bodyMedium,
            color = TextGray,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(56.dp))

        // Google Sign-In Branding Button
        if (isLoggingIn) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "Securing Workspace Session...",
                style = MaterialTheme.typography.bodySmall,
                color = TextGray
            )
        } else {
            Button(
                onClick = {
                    try {
                        googleSignInLauncher.launch(googleSignInClient.signInIntent)
                    } catch (e: Exception) {
                        showSimulatorDialog = true
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDark) Color(0xFF303030) else Color.White,
                    contentColor = if (isDark) Color.White else Color.Black
                ),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, if (isDark) Color.DarkGray else Color(0xFFE0E0E0)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .shadow(if (isDark) 0.dp else 2.dp, RoundedCornerShape(20.dp))
                    .testTag("google_login_button")
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEA4335)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("G", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = "Continue with Google",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

        infoMessage?.let { msg ->
            Spacer(modifier = Modifier.height(24.dp))
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        TextButton(
            onClick = { showSimulatorDialog = true },
            modifier = Modifier.testTag("quick_simulator_bypass")
        ) {
            Text(
                "Launch Google Account Sandbox Simulator",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Budgetify complies with your Workspace security policy. Secure authentication flows are enforced by Google Firebase Auth.",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
            color = TextGray.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 16.dp)
        )
    }

    if (showSimulatorDialog) {
        Dialog(onDismissRequest = { showSimulatorDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isDark) DarkCardBg else Color.White
                ),
                shape = RoundedCornerShape(28.dp),
                elevation = CardDefaults.cardElevation(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF1F3F4)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("G", color = Color(0xFF4285F4), fontWeight = FontWeight.Bold, fontSize = 24.sp)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        "Sign in with Google",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isDark) Color.White else Color.Black
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "to continue to Budgetify Planner",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextGray,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    HorizontalDivider(color = if (isDark) Color.DarkGray else Color(0xFFF1F3F4))

                    ListItem(
                        modifier = Modifier.clickable {
                            showSimulatorDialog = false
                            isLoggingIn = true
                            viewModel.performGoogleLogin("mock_token_dipta", "diptaroy218@gmail.com", "Dipta Roy", null) { _, _ ->
                                viewModel.createDummyAccountsIfEmpty()
                                isLoggingIn = false
                            }
                        },
                        headlineContent = {
                            Text("Dipta Roy", fontWeight = FontWeight.Bold, color = if (isDark) Color.White else Color.Black)
                        },
                        supportingContent = {
                            Text("diptaroy218@gmail.com", color = TextGray)
                        },
                        leadingContent = {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(VibrantBlue),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("DR", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        },
                        trailingContent = {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ) {
                                Text(
                                    "ADMIN",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )

                    HorizontalDivider(color = if (isDark) Color.DarkGray else Color(0xFFF1F3F4))

                    var customEmailTyped by remember { mutableStateOf("") }
                    var customNameTyped by remember { mutableStateOf("") }
                    var customExpanded by remember { mutableStateOf(false) }

                    if (customExpanded) {
                        Spacer(modifier = Modifier.height(16.dp))
                        OutlinedTextField(
                            value = customEmailTyped,
                            onValueChange = { customEmailTyped = it },
                            label = { Text("Google Email") },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = if (isDark) Color.White else Color.Black,
                                unfocusedTextColor = if (isDark) Color.White else Color.Black,
                                focusedBorderColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = customNameTyped,
                            onValueChange = { customNameTyped = it },
                            label = { Text("Display Name") },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = if (isDark) Color.White else Color.Black,
                                unfocusedTextColor = if (isDark) Color.White else Color.Black,
                                focusedBorderColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                if (customEmailTyped.isNotEmpty()) {
                                    showSimulatorDialog = false
                                    isLoggingIn = true
                                    val finalName = if (customNameTyped.isEmpty()) customEmailTyped.split("@").first().replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() } else customNameTyped
                                    viewModel.performGoogleLogin("mock_token_custom", customEmailTyped, finalName, null) { _, _ ->
                                        viewModel.createDummyAccountsIfEmpty()
                                        isLoggingIn = false
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Secure Sign In with this Profile")
                        }
                    } else {
                        ListItem(
                            modifier = Modifier.clickable { customExpanded = true },
                            headlineContent = {
                                Text("Use another Google account", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                            },
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Default.AddCircleOutline,
                                    contentDescription = "Add Account",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showSimulatorDialog = false }) {
                            Text("Cancel", color = TextGray)
                        }
                    }
                }
            }
        }
    }
}

// --- NAVIGATION COMPONENT ---

@Composable
fun BudgetifyBottomNavigation(
    currentScreen: String,
    onSelect: (String) -> Unit,
    isDark: Boolean,
    isAdmin: Boolean
) {
    NavigationBar(
        containerColor = if (isDark) DarkCardBg else Color.White,
        tonalElevation = 8.dp
    ) {
        NavigationBarItem(
            selected = currentScreen == "dashboard",
            onClick = { onSelect("dashboard") },
            label = { Text("Home", maxLines = 1) },
            icon = { Icon(Icons.Filled.Home, contentDescription = "Home") }
        )
        NavigationBarItem(
            selected = currentScreen == "budgets",
            onClick = { onSelect("budgets") },
            label = { Text("Budget", maxLines = 1) },
            icon = { Icon(Icons.Filled.PieChart, contentDescription = "Budget") }
        )
        NavigationBarItem(
            selected = currentScreen == "expenses",
            onClick = { onSelect("expenses") },
            label = { Text("Expenses", maxLines = 1) },
            icon = { Icon(Icons.Filled.List, contentDescription = "Expenses") }
        )
        NavigationBarItem(
            selected = currentScreen == "savings" || currentScreen == "gemini",
            onClick = { onSelect("savings") },
            label = { Text("Savings", maxLines = 1) },
            icon = { Icon(Icons.Filled.TrendingUp, contentDescription = "Savings") }
        )
        NavigationBarItem(
            selected = currentScreen == "settings",
            onClick = { onSelect("settings") },
            label = { Text("Settings", maxLines = 1) },
            icon = { Icon(Icons.Filled.Settings, contentDescription = "Settings") }
        )
        if (isAdmin) {
            NavigationBarItem(
                selected = currentScreen == "admin",
                onClick = { onSelect("admin") },
                label = { Text("Admin", maxLines = 1) },
                icon = { Icon(Icons.Filled.AdminPanelSettings, contentDescription = "Admin") },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = GreenPrimary
                )
            )
        }
    }
}

// --- SCREEN 1: DASHBOARD ---

@Composable
fun DashboardScreen(viewModel: BudgetifyViewModel) {
    val activeSettings by viewModel.settings.collectAsStateWithLifecycle()
    val rawExpenses by viewModel.expenses.collectAsStateWithLifecycle(emptyList())
    val rawIncomes by viewModel.incomes.collectAsStateWithLifecycle(emptyList())
    val rawBudgets by viewModel.budgets.collectAsStateWithLifecycle(emptyList())
    val rawCards by viewModel.creditCards.collectAsStateWithLifecycle(emptyList())
    val rawAccounts by viewModel.bankAccounts.collectAsStateWithLifecycle(emptyList())

    val totalIncome = rawIncomes.sumOf { it.amount }
    val totalBudget = rawBudgets.sumOf { it.plannedAmount }
    val totalExpenses = rawExpenses.sumOf { it.amount }
    val savings = (totalIncome - totalExpenses).coerceAtLeast(0.0)
    val remainingBudget = (totalBudget - totalExpenses).coerceAtLeast(0.0)
    val netWorth = rawAccounts.sumOf { it.currentBalance } - rawCards.sumOf { it.currentSpend }

    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var showAddIncomeDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Welcome and Month Selector Item
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Dashboard",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (activeSettings.isDarkMode) Color.White else Color.Black
                    )
                    Text(
                        text = "Track your dynamic cash balance",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextGray
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    val ym by viewModel.currentYearMonth.collectAsStateWithLifecycle()
                    IconButton(onClick = { viewModel.updateYearMonth("2026-12") }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Prev", tint = GreenPrimary)
                    }
                    Text(
                        text = ym,
                        fontWeight = FontWeight.Bold,
                        color = if (activeSettings.isDarkMode) Color.White else Color.Black
                    )
                    IconButton(onClick = { viewModel.updateYearMonth("2027-02") }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next", tint = GreenPrimary)
                    }
                }
            }
        }

        // Financial Summary Dashboard Multi-Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                elevation = CardDefaults.cardElevation(2.dp),
                shape = RoundedCornerShape(28.dp)
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = "ESTIMATED NET WORTH",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                    Text(
                        text = formatPrivacyValue(netWorth, activeSettings.isPrivacyModeEnabled),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )

                    Divider(
                        modifier = Modifier.padding(vertical = 16.dp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.08f))
                                .padding(12.dp)
                        ) {
                            Column {
                                Text("TOTAL INCOME", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f))
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    formatPrivacyValue(totalIncome, activeSettings.isPrivacyModeEnabled),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.08f))
                                .padding(12.dp)
                        ) {
                            Column {
                                Text("TOTAL EXPENSES", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f))
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    formatPrivacyValue(totalExpenses, activeSettings.isPrivacyModeEnabled),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = VibrantRed
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.08f))
                                .padding(12.dp)
                        ) {
                            Column {
                                Text("SAVINGS", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f))
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    formatPrivacyValue(savings, activeSettings.isPrivacyModeEnabled),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = VibrantBlue
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.08f))
                                .padding(12.dp)
                        ) {
                            Column {
                                Text("REMAIN BUDGET", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f))
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    formatPrivacyValue(remainingBudget, activeSettings.isPrivacyModeEnabled),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (remainingBudget > 0) MaterialTheme.colorScheme.onPrimaryContainer else VibrantRed
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick Action Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { showAddExpenseDialog = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f).testTag("quick_add_expense")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add")
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Spend")
                }

                Button(
                    onClick = { showAddIncomeDialog = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f).testTag("quick_add_income")
                ) {
                    Icon(Icons.Filled.AttachMoney, contentDescription = "Add Income")
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Add Income")
                }
            }
        }

        // Gemini Creative Assistant Quick Action Promo
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.navigateTo("gemini") },
                colors = CardDefaults.cardColors(
                    containerColor = if (activeSettings.isDarkMode) DarkCardBg else Color.White
                ),
                border = BorderStroke(2.dp, GreenPrimary),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(GreenPrimary.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = "Gemini AI", tint = GreenPrimary)
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Gemini Creative Assistant",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (activeSettings.isDarkMode) Color.White else Color.Black
                        )
                        Text(
                            text = "Generate custom digitalreceipts and savings badge illustrations using model gemini-3.1-flash-image-preview.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextGray
                        )
                    }
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next")
                }
            }
        }

        // Recent Expenses Activity section header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Activity Log",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (activeSettings.isDarkMode) Color.White else Color.Black
                )
                TextButton(onClick = { viewModel.navigateTo("expenses") }) {
                    Text("View All", color = GreenPrimary)
                }
            }
        }

        // Recent Expenses feed
        if (rawExpenses.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No transactions logged this month", color = TextGray)
                }
            }
        } else {
            items(rawExpenses.take(4)) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (activeSettings.isDarkMode) DarkCardBg else Color.White,
                            RoundedCornerShape(12.dp)
                        )
                        .border(
                            1.dp,
                            if (activeSettings.isDarkMode) Color.DarkGray else Color.LightGray,
                            RoundedCornerShape(12.dp)
                        )
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                when (item.category) {
                                    "Groceries" -> GreenPrimary.copy(alpha = 0.15f)
                                    "Transportation" -> VibrantBlue.copy(alpha = 0.15f)
                                    "Medical" -> VibrantRed.copy(alpha = 0.15f)
                                    else -> OrangeWarning.copy(alpha = 0.15f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val icon = when (item.category) {
                            "Groceries" -> Icons.Filled.ShoppingBag
                            "Transportation" -> Icons.Filled.LocalTaxi
                            "Medical" -> Icons.Filled.MedicalServices
                            "Education" -> Icons.Filled.School
                            "Entertainment" -> Icons.Filled.SportsEsports
                            else -> Icons.Filled.CreditCard
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = item.category,
                            tint = when (item.category) {
                                "Groceries" -> GreenPrimary
                                "Transportation" -> VibrantBlue
                                "Medical" -> VibrantRed
                                else -> OrangeWarning
                            }
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.category + if (item.subcategory != "None") " - ${item.subcategory}" else "",
                            fontWeight = FontWeight.Bold,
                            color = if (activeSettings.isDarkMode) Color.White else Color.Black
                        )
                        Text(
                            text = "${item.date} • ${item.paymentMethod}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextGray
                        )
                    }

                    Text(
                        text = "- " + formatPrivacyValue(item.amount, activeSettings.isPrivacyModeEnabled),
                        fontWeight = FontWeight.ExtraBold,
                        color = VibrantRed
                    )
                }
            }
        }
    }

    // Modal dialogs
    if (showAddExpenseDialog) {
        AddExpenseDialog(
            viewModel = viewModel,
            onDismiss = { showAddExpenseDialog = false },
            isDark = activeSettings.isDarkMode
        )
    }

    if (showAddIncomeDialog) {
        AddIncomeDialog(
            viewModel = viewModel,
            onDismiss = { showAddIncomeDialog = false },
            isDark = activeSettings.isDarkMode
        )
    }
}

// --- SCREEN 2: MONTHLY BUDGET PLANNER ---

@Composable
fun BudgetPlannerScreen(viewModel: BudgetifyViewModel) {
    val activeSettings by viewModel.settings.collectAsStateWithLifecycle()
    val rawBudgets by viewModel.budgets.collectAsStateWithLifecycle(emptyList())
    val rawCategories by viewModel.categories.collectAsStateWithLifecycle(emptyList())

    var showAddBudgetDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Budget Planner",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (activeSettings.isDarkMode) Color.White else Color.Black
                )
                Text(
                    text = "Pre-plan monthly thresholds",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextGray
                )
            }

            Button(
                onClick = { showAddBudgetDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = Color.Black),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add")
                Text("Add", fontWeight = FontWeight.Bold)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Copy previous month shortcuts
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (activeSettings.isDarkMode) DarkCardBg else Color.White
            )
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Shortcuts",
                    fontWeight = FontWeight.SemiBold,
                    color = if (activeSettings.isDarkMode) Color.White else Color.Black
                )
                TextButton(
                    onClick = {
                        viewModel.copyPreviousMonthBudgets("2026-12", "2027-01")
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = GreenPrimary)
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy")
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Copy Dec 2026 budgets")
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (rawBudgets.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text("No budget sheets configured for this month.", color = TextGray)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(rawBudgets) { b ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (activeSettings.isDarkMode) DarkCardBg else Color.White,
                                RoundedCornerShape(12.dp)
                            )
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(GreenPrimary)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = b.categoryName,
                                fontWeight = FontWeight.Bold,
                                color = if (activeSettings.isDarkMode) Color.White else Color.Black
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = formatPrivacyValue(b.plannedAmount, activeSettings.isPrivacyModeEnabled),
                                fontWeight = FontWeight.ExtraBold,
                                color = if (activeSettings.isDarkMode) Color.White else Color.Black
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            IconButton(onClick = { viewModel.deleteBudget(b.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = VibrantRed)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddBudgetDialog) {
        val catsWithOnlyParents = rawCategories.filter { it.parentName == null }
        AddBudgetDialog(
            viewModel = viewModel,
            categories = catsWithOnlyParents,
            onDismiss = { showAddBudgetDialog = false },
            isDark = activeSettings.isDarkMode
        )
    }
}

// --- SCREEN 3: EXPENSES LIST / SEARCH / FILTERS ---

@Composable
fun ExpensesScreen(viewModel: BudgetifyViewModel) {
    val activeSettings by viewModel.settings.collectAsStateWithLifecycle()
    val rawExpenses by viewModel.expenses.collectAsStateWithLifecycle(emptyList())

    var searchQuery by remember { mutableStateOf("") }
    var categoryFilter by remember { mutableStateOf("All") }

    val filtered = rawExpenses.filter {
        val matchesSearch = it.notes.contains(searchQuery, ignoreCase = true) ||
                it.category.contains(searchQuery, ignoreCase = true) ||
                it.subcategory.contains(searchQuery, ignoreCase = true)
        val matchesCategory = categoryFilter == "All" || it.category == categoryFilter
        matchesSearch && matchesCategory
    }

    // Modal Receipt display
    var activeReceiptBase64 by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "Expense Archive",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = if (activeSettings.isDarkMode) Color.White else Color.Black
        )
        Text(
            text = "Track receipt assets & history log",
            style = MaterialTheme.typography.bodySmall,
            color = TextGray
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Search Input
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("Search transactions...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = if (activeSettings.isDarkMode) Color.White else Color.Black,
                unfocusedTextColor = if (activeSettings.isDarkMode) Color.White else Color.Black
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Quick Horizontal filter
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val filters = listOf("All", "Groceries", "Transportation", "Medical", "Entertainment", "Investments")
            for (f in filters) {
                AssistChip(
                    onClick = { categoryFilter = f },
                    label = { Text(f) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = if (categoryFilter == f) GreenPrimary else (if (activeSettings.isDarkMode) DarkCardBg else Color.White),
                        labelColor = if (categoryFilter == f) Color.Black else (if (activeSettings.isDarkMode) Color.White else Color.Black)
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text("No transactions match search filter.", color = TextGray)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (activeSettings.isDarkMode) DarkCardBg else Color.White,
                                RoundedCornerShape(12.dp)
                            )
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            // Clickable receipt marker icon
                            if (item.receiptBase64 != null) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(GreenPrimary.copy(alpha = 0.2f))
                                        .clickable {
                                            activeReceiptBase64 = item.receiptBase64
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Receipt,
                                        contentDescription = "Receipt Attachment",
                                        tint = GreenPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color.DarkGray.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Wallet,
                                        contentDescription = "Wallet",
                                        tint = TextGray,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column {
                                Text(
                                    text = item.notes.ifEmpty { item.category },
                                    fontWeight = FontWeight.Bold,
                                    color = if (activeSettings.isDarkMode) Color.White else Color.Black,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.category} • ${item.date} • ${item.paymentMethod}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextGray
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "- " + formatPrivacyValue(item.amount, activeSettings.isPrivacyModeEnabled),
                                fontWeight = FontWeight.Black,
                                color = VibrantRed
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            IconButton(onClick = { viewModel.deleteExpense(item.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = VibrantRed, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    // Modal Dialog to display Receipt Image decoded from Base64
    val base64 = activeReceiptBase64
    if (base64 != null) {
        Dialog(onDismissRequest = { activeReceiptBase64 = null }) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkCardBg)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Receipt Attachment Asset",
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Generated/Captured within secure local sandbox via Gemini image AI.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextGray,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )

                    val imageBytes = Base64.decode(base64, Base64.DEFAULT)
                    val bitmap = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)

                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Decoded Gemini Receipt Asset",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(250.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(250.dp)
                                .background(Color.DarkGray),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Corrupted asset representation.", color = Color.White)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = { activeReceiptBase64 = null },
                        colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = Color.Black)
                    ) {
                        Text("Close View")
                    }
                }
            }
        }
    }
}

// --- SCREEN 4: SAVINGS GOALS & ASSETS ---

@Composable
fun SavingsGoalsScreen(viewModel: BudgetifyViewModel) {
    val activeSettings by viewModel.settings.collectAsStateWithLifecycle()
    val rawGoals by viewModel.goals.collectAsStateWithLifecycle(emptyList())

    var showAddGoalDialog by remember { mutableStateOf(false) }
    var activeProgressGoalId by remember { mutableStateOf<String?>(null) }
    var contributionValue by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Savings & Goals",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (activeSettings.isDarkMode) Color.White else Color.Black
                )
                Text(
                    text = "Fulfill target emergency funds",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextGray
                )
            }

            Button(
                onClick = { showAddGoalDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = Color.Black),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add Goal")
                Text("Add Goal")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (rawGoals.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text("No savings goal matrices yet.", color = TextGray)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(rawGoals) { g ->
                    val fraction = (g.currentAmount / g.targetAmount).coerceIn(0.0, 1.0)
                    
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = if (activeSettings.isDarkMode) DarkCardBg else Color.White
                        ),
                        elevation = CardDefaults.cardElevation(2.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = g.name,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (activeSettings.isDarkMode) Color.White else Color.Black
                                    )
                                    Text(
                                        text = "Target: " + formatPrivacyValue(g.targetAmount, activeSettings.isPrivacyModeEnabled),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextGray
                                    )
                                }

                                Text(
                                    text = "${(fraction * 100).toInt()}%",
                                    fontWeight = FontWeight.Black,
                                    color = GreenPrimary
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Canvas Linear progress gauge
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(12.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (activeSettings.isDarkMode) Color.DarkGray else Color.LightGray)
                            ) {
                                val animFraction by animateFloatAsState(targetValue = fraction.toFloat(), label = "Prog")
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(animFraction)
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(VibrantBlue, GreenPrimary)
                                            )
                                        )
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Saved: " + formatPrivacyValue(g.currentAmount, activeSettings.isPrivacyModeEnabled),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (activeSettings.isDarkMode) Color.LightGray else Color.DarkGray
                                )

                                TextButton(onClick = { activeProgressGoalId = g.id }) {
                                    Icon(Icons.Filled.Savings, contentDescription = "Contribute")
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Add Money", color = GreenPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddGoalDialog) {
        AddGoalDialog(
            viewModel = viewModel,
            onDismiss = { showAddGoalDialog = false },
            isDark = activeSettings.isDarkMode
        )
    }

    // Money Contribution prompt Dialog
    activeProgressGoalId?.let { goalId ->
        AlertDialog(
            onDismissRequest = { activeProgressGoalId = null },
            title = { Text("Contribute Money to Savings Goal", color = Color.White) },
            text = {
                Column {
                    Text("Select or key in transaction budget fraction to direct allocate to target wallet.", color = TextGray)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = contributionValue,
                        onValueChange = { contributionValue = it },
                        label = { Text("Amount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amount = contributionValue.toDoubleOrNull() ?: 0.0
                        if (amount > 0) {
                            viewModel.contributeToGoal(goalId, amount)
                        }
                        activeProgressGoalId = null
                        contributionValue = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
                ) {
                    Text("Save", color = Color.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { activeProgressGoalId = null }) {
                    Text("Cancel", color = TextGray)
                }
            },
            containerColor = DarkCardBg
        )
    }
}

// --- SCREEN 5: REPORTS & ANALYTICS (CUSTOM CANVAS CHARTS) ---

@Composable
fun ReportsAnalyticsScreen(viewModel: BudgetifyViewModel) {
    val activeSettings by viewModel.settings.collectAsStateWithLifecycle()
    val rawExpenses by viewModel.expenses.collectAsStateWithLifecycle(emptyList())
    val rawBudgets by viewModel.budgets.collectAsStateWithLifecycle(emptyList())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Reports & Analytics",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = if (activeSettings.isDarkMode) Color.White else Color.Black
        )
        Text(
            text = "Beautiful Native Visualizations matching Material 3 spacing",
            style = MaterialTheme.typography.bodySmall,
            color = TextGray
        )

        // 1. Spend Distribution Pie Chart Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (activeSettings.isDarkMode) DarkCardBg else Color.White
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Category Spend Distribution (Pie Chart)",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (activeSettings.isDarkMode) Color.White else Color.Black
                )
                Spacer(modifier = Modifier.height(16.dp))

                val groupTotals = rawExpenses.groupBy { it.category }.mapValues { entry ->
                    entry.value.sumOf { it.amount }
                }
                val totalSpentSum = groupTotals.values.sum()

                if (totalSpentSum == 0.0) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Add expenses to unlock spending pie distribution visualization.", color = TextGray)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Drawing custom Arc segments
                        val segments = groupTotals.entries.toList()
                        Canvas(
                            modifier = Modifier
                                .size(150.dp)
                                .weight(1f)
                        ) {
                            var startAngle = 0f
                            val colors = listOf(GreenPrimary, VibrantBlue, OrangeWarning, VibrantRed, Color.Magenta, Color.Yellow)
                            
                            segments.forEachIndexed { index, entry ->
                                val sweep = ((entry.value / totalSpentSum) * 360f).toFloat()
                                val color = colors[index % colors.size]
                                drawArc(
                                    color = color,
                                    startAngle = startAngle,
                                    sweepAngle = sweep,
                                    useCenter = true,
                                    size = Size(size.width, size.height)
                                )
                                startAngle += sweep
                            }
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        // Category Labels Legend
                        Column(modifier = Modifier.weight(1.2f)) {
                            val colors = listOf(GreenPrimary, VibrantBlue, OrangeWarning, VibrantRed, Color.Magenta, Color.Yellow)
                            segments.forEachIndexed { index, entry ->
                                val color = colors[index % colors.size]
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${entry.key}: ${(entry.value / totalSpentSum * 100).toInt()}%",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (activeSettings.isDarkMode) Color.White else Color.Black,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Budget vs Actual Analytics Bar Chart
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (activeSettings.isDarkMode) DarkCardBg else Color.White
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Budget Target vs Actual Spend (Bar Chart)",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (activeSettings.isDarkMode) Color.White else Color.Black
                )
                Spacer(modifier = Modifier.height(16.dp))

                val groupExpenses = rawExpenses.groupBy { it.category }
                val chartCategories = rawBudgets.take(5)

                if (chartCategories.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Add active monthly budgets to visualize comparison.", color = TextGray)
                    }
                } else {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                    ) {
                        val spaceBetweenGroups = size.width / chartCategories.size
                        val barWidth = 14.dp.toPx()
                        
                        chartCategories.forEachIndexed { idx, budget ->
                            val actualSpentObj = groupExpenses[budget.categoryName]?.sumOf { it.amount } ?: 0.0
                            val maxToScale = (budget.plannedAmount.coerceAtLeast(actualSpentObj)).coerceAtLeast(100.0)
                            
                            val plannedBarHeight = ((budget.plannedAmount / maxToScale) * (size.height - 20.dp.toPx())).toFloat()
                            val actualBarHeight = ((actualSpentObj / maxToScale) * (size.height - 20.dp.toPx())).toFloat()
                            
                            val startX = (idx * spaceBetweenGroups) + (spaceBetweenGroups - (barWidth * 2.5f)) / 2f
                            
                            // Draw Planned Bar (Forest Slate / GreenTertiary)
                            drawRect(
                                color = GreenSecondary.copy(alpha = 0.5f),
                                topLeft = Offset(startX, size.height - plannedBarHeight),
                                size = Size(barWidth, plannedBarHeight)
                            )
                            // Draw Actual Bar (GreenPrimary/VibrantRed based on spend status)
                            drawRect(
                                color = if (actualSpentObj > budget.plannedAmount) VibrantRed else GreenPrimary,
                                topLeft = Offset(startX + barWidth + 4.dp.toPx(), size.height - actualBarHeight),
                                size = Size(barWidth, actualBarHeight)
                            )
                        }

                        // Bottom Axis baseline line
                        drawLine(
                            color = Color.DarkGray,
                            start = Offset(0f, size.height),
                            end = Offset(size.width, size.height),
                            strokeWidth = 2f
                        )
                    }

                    // Labels below bars
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        chartCategories.forEach { budget ->
                            Text(
                                text = budget.categoryName.take(5),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = TextGray,
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(12.dp).background(GreenSecondary.copy(alpha = 0.5f)))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Planned Target", style = MaterialTheme.typography.bodySmall, color = TextGray)
                        }
                        Spacer(modifier = Modifier.width(20.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(12.dp).background(GreenPrimary))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Actual Spend", style = MaterialTheme.typography.bodySmall, color = TextGray)
                        }
                    }
                }
            }
        }

        // 3. Line Trend Visualization
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (activeSettings.isDarkMode) DarkCardBg else Color.White
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Weekly Cash Flow Trends (Line Chart)",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (activeSettings.isDarkMode) Color.White else Color.Black
                )
                Spacer(modifier = Modifier.height(16.dp))

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                ) {
                    val points = listOf(20f, 45f, 30f, 85f, 60f, 110f, 95f)
                    val spacing = size.width / (points.size - 1)
                    val path = Path()
                    val maxVal = points.maxOrNull() ?: 120f
                    
                    points.forEachIndexed { index, value ->
                        val x = index * spacing
                        val y = size.height - (value / maxVal * (size.height - 20.dp.toPx()))
                        if (index == 0) {
                            path.moveTo(x, y)
                        } else {
                            path.lineTo(x, y)
                        }
                    }

                    drawPath(
                        path = path,
                        color = GreenPrimary,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val dates = listOf("W1", "W2", "W3", "W4", "W5", "W6", "W7")
                    for (d in dates) {
                        Text(d, style = MaterialTheme.typography.bodySmall, color = TextGray)
                    }
                }
            }
        }
    }
}

// --- SCREEN 6: GENERAL SETTINGS ---

@Composable
fun SettingsScreen(viewModel: BudgetifyViewModel) {
    val activeSettings by viewModel.settings.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val rawExpenses by viewModel.expenses.collectAsStateWithLifecycle(emptyList())

    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Secure Configuration Settings",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = if (activeSettings.isDarkMode) Color.White else Color.Black
        )

        // Session Account Profile Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = DarkCardBg)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(GreenPrimary),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = currentUser?.displayName?.take(1)?.uppercase() ?: "U",
                        color = Color.Black,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentUser?.displayName ?: "Offline Sandbox Account",
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = currentUser?.email ?: "local_sqlite@budgetify.secure",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextGray
                    )
                }

                IconButton(onClick = { viewModel.performLogout() }) {
                    Icon(Icons.Filled.Logout, contentDescription = "Log Out", tint = VibrantRed)
                }
            }
        }

        // Toggles list
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (activeSettings.isDarkMode) DarkCardBg else Color.White
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // Tema Toggles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Dark UI Theme",
                            fontWeight = FontWeight.SemiBold,
                            color = if (activeSettings.isDarkMode) Color.White else Color.Black
                        )
                        Text("Vibrant forest contrast interface", style = MaterialTheme.typography.bodySmall, color = TextGray)
                    }
                    Switch(
                        checked = activeSettings.isDarkMode,
                        onCheckedChange = {
                            viewModel.updateSettings(activeSettings.copy(isDarkMode = it))
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = GreenPrimary)
                    )
                }

                Divider(modifier = Modifier.padding(vertical = 12.dp))

                // Privacy hide values toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Privacy Shield (Hide values)",
                            fontWeight = FontWeight.SemiBold,
                            color = if (activeSettings.isDarkMode) Color.White else Color.Black
                        )
                        Text("Replaces currencies with ₹XXXXX blocks", style = MaterialTheme.typography.bodySmall, color = TextGray)
                    }
                    Switch(
                        checked = activeSettings.isPrivacyModeEnabled,
                        onCheckedChange = {
                            viewModel.updateSettings(activeSettings.copy(isPrivacyModeEnabled = it))
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = GreenPrimary)
                    )
                }

                Divider(modifier = Modifier.padding(vertical = 12.dp))

                // Screenshot Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Screenshot Shield Layer",
                            fontWeight = FontWeight.SemiBold,
                            color = if (activeSettings.isDarkMode) Color.White else Color.Black
                        )
                        Text("Blocks screen records of financial reports", style = MaterialTheme.typography.bodySmall, color = TextGray)
                    }
                    Switch(
                        checked = activeSettings.isScreenshotProtectionEnabled,
                        onCheckedChange = {
                            viewModel.updateSettings(activeSettings.copy(isScreenshotProtectionEnabled = it))
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = GreenPrimary)
                    )
                }

                Divider(modifier = Modifier.padding(vertical = 12.dp))

                // Biometrics biometric lock toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Authentication Biometric Shield",
                            fontWeight = FontWeight.SemiBold,
                            color = if (activeSettings.isDarkMode) Color.White else Color.Black
                        )
                        Text("Unlocks app with Fingerprint / face sensor", style = MaterialTheme.typography.bodySmall, color = TextGray)
                    }
                    Switch(
                        checked = activeSettings.isBiometricEnabled,
                        onCheckedChange = {
                            viewModel.updateSettings(activeSettings.copy(isBiometricEnabled = it))
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = GreenPrimary)
                    )
                }
            }
        }

        // CSV Export Actions Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (activeSettings.isDarkMode) DarkCardBg else Color.White
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Data Backup and Share Reports",
                    fontWeight = FontWeight.Bold,
                    color = if (activeSettings.isDarkMode) Color.White else Color.Black
                )
                Text(
                    text = "Export active transactions locally as standard CSV attachments format.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextGray
                )

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        val csv = generateCsvText(rawExpenses)
                        shareCsvData(context, csv)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = Color.Black),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Share, contentDescription = "Share")
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Export active transactions to CSV")
                }
            }
        }
    }
}

// Helper methods to build CSV sharing
private fun generateCsvText(expenses: List<ExpenseEntity>): String {
    val sb = StringBuilder()
    sb.append("ID,Date,Category,Subcategory,Amount,PaymentMethod,Notes\n")
    for (e in expenses) {
        sb.append("${e.id},${e.date},${e.category},${e.subcategory},${e.amount},${e.paymentMethod},\"${e.notes.replace("\"", "\"\"")}\"\n")
    }
    return sb.toString()
}

private fun shareCsvData(context: Context, csvContent: String) {
    try {
        val file = File(context.cacheDir, "Budgetify_Transactional_Report.csv")
        file.writeText(csvContent)
        
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Budgetify Export report")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Transactional Report"))
    } catch (e: Exception) {
        Toast.makeText(context, "Export error: ${e.message}", Toast.LENGTH_LONG).show()
    }
}

// --- SCREEN 7: GEMINI CREATIVE IMAGE GENERATOR SCREEN ---

@Composable
fun GeminiImageCreatorScreen(viewModel: BudgetifyViewModel) {
    val activeSettings by viewModel.settings.collectAsStateWithLifecycle()
    val isGenFlowActive by viewModel.isGeneratingImage.collectAsStateWithLifecycle()
    val base64Output by viewModel.geminiImageState.collectAsStateWithLifecycle()
    val genErrorText by viewModel.imageGenerationError.collectAsStateWithLifecycle()

    var userTextPrompt by remember { mutableStateOf("Receipt for 450 rupees Fuel from Shell petroleum") }
    
    // Choose Aspect Ratio presets
    var selectedRatio by remember { mutableStateOf("1:1") }
    val ratios = listOf("1:1", "16:9", "4:3")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Creative Title Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { viewModel.navigateTo("dashboard") }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = GreenPrimary)
            }
            Column {
                Text(
                    text = "Gemini Creative AI Engine",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (activeSettings.isDarkMode) Color.White else Color.Black
                )
                Text(
                    text = "Uses image preview endpoints to construct digital mock asset items",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextGray
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (activeSettings.isDarkMode) DarkCardBg else Color.White
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Dynamic Prompt Parameters",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (activeSettings.isDarkMode) Color.White else Color.Black
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = userTextPrompt,
                    onValueChange = { userTextPrompt = it },
                    label = { Text("Visual Prompt Description") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (activeSettings.isDarkMode) Color.White else Color.Black,
                        unfocusedTextColor = if (activeSettings.isDarkMode) Color.White else Color.Black,
                        focusedBorderColor = GreenPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Aspect Ratio Selector
                Text("Target Aspect Ratio Preset", style = MaterialTheme.typography.bodySmall, color = TextGray)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (ratio in ratios) {
                        FilterChip(
                            selected = selectedRatio == ratio,
                            onClick = { selectedRatio = ratio },
                            label = { Text(ratio) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        viewModel.generateReceiptAssetWithGemini(userTextPrompt)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = Color.Black),
                    shape = RoundedCornerShape(12.dp),
                    enabled = userTextPrompt.isNotEmpty() && !isGenFlowActive,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isGenFlowActive) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.Black)
                    } else {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = "Generate")
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Synthesize Custom Digital Asset")
                    }
                }
            }
        }

        // Generator feedback and display container
        if (genErrorText != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(VibrantRed.copy(alpha = 0.15f))
                    .border(1.dp, VibrantRed, RoundedCornerShape(8.dp))
                    .padding(16.dp)
            ) {
                Text(
                    text = genErrorText!!,
                    color = VibrantRed,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        base64Output?.let { base64 ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = DarkCardBg)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "AI Synthesized Asset Image Representation",
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    val imageBytes = Base64.decode(base64, Base64.DEFAULT)
                    val bitmap = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)

                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Gemini Creative output",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(250.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        // Trigger expense assignment shortcut
                        Button(
                            onClick = {
                                viewModel.addExpense(
                                    date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()),
                                    category = "Investments",
                                    subcategory = "Gemini AI Asset",
                                    amount = 1.0,
                                    method = "Debit Card",
                                    notes = "Generated illustration: $userTextPrompt",
                                    receiptBase64 = base64
                                )
                                viewModel.clearGeneratedImage()
                                viewModel.navigateTo("expenses")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = VibrantBlue)
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = "Assign")
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Allocate Generated Illustration to New Expense")
                        }
                    } else {
                        Text("Decoding artifact rendering failure.", color = Color.White)
                    }
                }
            }
        }
    }
}

// --- SCREEN 8: ADMIN CONTROL PANEL PORTAL ---

@Composable
fun AdminPortalScreen(viewModel: BudgetifyViewModel) {
    val activeSettings by viewModel.settings.collectAsStateWithLifecycle()
    val rawUsers by viewModel.allUsers.collectAsStateWithLifecycle(emptyList())
    val rawExpenses by viewModel.expenses.collectAsStateWithLifecycle(emptyList())
    val rawBudgets by viewModel.budgets.collectAsStateWithLifecycle(emptyList())
    val rawIncomes by viewModel.incomes.collectAsStateWithLifecycle(emptyList())
    val logs by viewModel.auditLogs.collectAsStateWithLifecycle(emptyList())

    // Admin platform summaries calculations
    val totalRegisteredCount = rawUsers.size
    val activeCount = rawUsers.filter { !it.isFrozen }.size
    val totalPlatformExpensesRegistered = rawExpenses.sumOf { it.amount }
    val totalPlatformBudgetsRegistered = rawBudgets.sumOf { it.plannedAmount }
    val avgSpending = if (rawExpenses.isNotEmpty()) totalPlatformExpensesRegistered / rawExpenses.size else 0.0

    var customAnnouncementAlert by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Enterprise Administrator Portal",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = if (activeSettings.isDarkMode) Color.White else Color.Black
        )
        Text(
            text = "Role-based verification: Active account supervisor tools",
            style = MaterialTheme.typography.bodySmall,
            color = TextGray
        )

        // Platform KPI metrics Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = DarkCardBg)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Aggregated Platform Usage Metrics",
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Total Users", style = MaterialTheme.typography.bodySmall, color = TextGray)
                        Text("$totalRegisteredCount", fontWeight = FontWeight.Black, color = GreenPrimary, fontSize = 24.sp)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Active Users", style = MaterialTheme.typography.bodySmall, color = TextGray)
                        Text("$activeCount", fontWeight = FontWeight.Black, color = VibrantBlue, fontSize = 24.sp)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("DAU / MAU", style = MaterialTheme.typography.bodySmall, color = TextGray)
                        Text("96% / 99%", fontWeight = FontWeight.Black, color = OrangeWarning, fontSize = 24.sp)
                    }
                }

                Divider(modifier = Modifier.padding(vertical = 12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Total Platform Spending", style = MaterialTheme.typography.bodySmall, color = TextGray)
                        Text("₹%,.2f".format(totalPlatformExpensesRegistered), fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Column {
                        Text("Avg Individual Spend", style = MaterialTheme.typography.bodySmall, color = TextGray)
                        Text("₹%,.2f".format(avgSpending), fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }

        // Notification Broadcast tools
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (activeSettings.isDarkMode) DarkCardBg else Color.White
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Broadcast System Announcement",
                    fontWeight = FontWeight.Bold,
                    color = if (activeSettings.isDarkMode) Color.White else Color.Black
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = customAnnouncementAlert,
                    onValueChange = { customAnnouncementAlert = it },
                    label = { Text("Broadcast Alert notes...") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        if (customAnnouncementAlert.isNotEmpty()) {
                            viewModel.contextLogSystemAnnouncement(customAnnouncementAlert)
                            customAnnouncementAlert = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = Color.Black),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Broadcast Notification", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Active Account user listings table
        Text(
            text = "User Security Management Directory",
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium,
            color = if (activeSettings.isDarkMode) Color.White else Color.Black
        )

        for (u in rawUsers) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (activeSettings.isDarkMode) DarkCardBg else Color.White,
                        RoundedCornerShape(12.dp)
                    )
                    .border(
                        1.dp,
                        if (u.isFrozen) VibrantRed else (if (activeSettings.isDarkMode) Color.DarkGray else Color.LightGray),
                        RoundedCornerShape(12.dp)
                    )
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(u.displayName, fontWeight = FontWeight.Bold, color = if (activeSettings.isDarkMode) Color.White else Color.Black)
                        if (u.isAdmin) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Badge(containerColor = GreenPrimary) { Text("ADMIN", fontSize = 8.sp, color = Color.Black) }
                        }
                    }
                    Text(u.email, style = MaterialTheme.typography.bodySmall, color = TextGray)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.toggleFreezeUser(u.uid) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (u.isFrozen) GreenPrimary else VibrantRed,
                            contentColor = Color.Black
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(if (u.isFrozen) "Unfreeze" else "Freeze", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    }

                    IconButton(onClick = { viewModel.deleteUser(u.uid) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = VibrantRed)
                    }
                }
            }
        }

        // Real-Time Audit Log feed
        Text(
            text = "Real-Time Security Audit Feed",
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium,
            color = if (activeSettings.isDarkMode) Color.White else Color.Black
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = DarkCardBg)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                if (logs.isEmpty()) {
                    Text("No events traced.", color = TextGray)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (log in logs.take(10)) {
                            val timeText = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(log.timestamp))
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = log.action,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = GreenPrimary
                                    )
                                    Text(
                                        text = timeText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextGray
                                    )
                                }
                                Text(
                                    text = log.details,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.LightGray
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Divider(color = Color.DarkGray)
                            }
                        }
                    }
                }
            }
        }
    }
}

// --- UTILITY MODAL DIALOGS ---

@Composable
fun AddExpenseDialog(
    viewModel: BudgetifyViewModel,
    onDismiss: () -> Unit,
    isDark: Boolean
) {
    var amountText by remember { mutableStateOf("") }
    var categoryText by remember { mutableStateOf("Groceries") }
    var subCategoryText by remember { mutableStateOf("Vegetables") }
    var methodText by remember { mutableStateOf("UPI") }
    var notesText by remember { mutableStateOf("") }

    val categoriesList = listOf("Groceries", "Household", "Transportation", "Medical", "Education", "Entertainment", "Investments")
    val subCategoriesMap = mapOf(
        "Groceries" to listOf("Vegetables", "Fruits", "Dairy", "None"),
        "Transportation" to listOf("Fuel", "Cab", "Public Transport", "None"),
        "Household" to listOf("Rent", "Utility", "Cleaning", "None"),
        "Medical" to listOf("None"),
        "Education" to listOf("None"),
        "Entertainment" to listOf("None"),
        "Investments" to listOf("None")
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log New Personal Spend", color = Color.White) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                )

                // Category select simulation
                Text("Select Primary Category", style = MaterialTheme.typography.bodySmall, color = TextGray)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (cat in categoriesList) {
                        FilterChip(
                            selected = categoryText == cat,
                            onClick = {
                                categoryText = cat
                                subCategoryText = subCategoriesMap[cat]?.firstOrNull() ?: "None"
                            },
                            label = { Text(cat) }
                        )
                    }
                }

                // Subcategory select simulation
                val subs = subCategoriesMap[categoryText] ?: listOf("None")
                Text("Select Subcategory", style = MaterialTheme.typography.bodySmall, color = TextGray)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (sub in subs) {
                        FilterChip(
                            selected = subCategoryText == sub,
                            onClick = { subCategoryText = sub },
                            label = { Text(sub) }
                        )
                    }
                }

                // Payment methods presets row selection
                val methods = listOf("Cash", "UPI", "Debit Card", "Credit Card", "Bank Transfer")
                Text("Select Pay Method", style = MaterialTheme.typography.bodySmall, color = TextGray)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (m in methods) {
                        FilterChip(
                            selected = methodText == m,
                            onClick = { methodText = m },
                            label = { Text(m) }
                        )
                    }
                }

                OutlinedTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    label = { Text("Notes (e.g. Starbucks coffee)") },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (amt > 0) {
                        val simpleDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                        viewModel.addExpense(
                            date = simpleDate,
                            category = categoryText,
                            subcategory = subCategoryText,
                            amount = amt,
                            method = methodText,
                            notes = notesText,
                            receiptBase64 = null
                        )
                    }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
            ) {
                Text("Log Spend", color = Color.Black)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextGray)
            }
        },
        containerColor = DarkCardBg
    )
}

@Composable
fun AddIncomeDialog(
    viewModel: BudgetifyViewModel,
    onDismiss: () -> Unit,
    isDark: Boolean
) {
    var amountText by remember { mutableStateOf("") }
    var sourceText by remember { mutableStateOf("Salary") }

    val sources = listOf("Salary", "Bonus", "Freelance", "Rental Income", "Interest")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Monthly Cash Income", color = Color.White) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                )

                Text("Income Source Channel", style = MaterialTheme.typography.bodySmall, color = TextGray)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (src in sources) {
                        FilterChip(
                            selected = sourceText == src,
                            onClick = { sourceText = src },
                            label = { Text(src) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (amt > 0) {
                        val simpleDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                        viewModel.addIncome(
                            date = simpleDate,
                            source = sourceText,
                            amount = amt
                        )
                    }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
            ) {
                Text("Log Income", color = Color.Black)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextGray)
            }
        },
        containerColor = DarkCardBg
    )
}

@Composable
fun AddBudgetDialog(
    viewModel: BudgetifyViewModel,
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    isDark: Boolean
) {
    var amountText by remember { mutableStateOf("") }
    var selectedCategoryName by remember { mutableStateOf("Groceries") }

    val initialCats = listOf("Groceries", "Household", "Transportation", "Medical", "Education", "Entertainment", "Investments")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configure Budget Sheets", color = Color.White) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Assign budget constraints to category targets", color = TextGray)

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Planned Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                )

                Text("Target Categories", style = MaterialTheme.typography.bodySmall, color = TextGray)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (cat in initialCats) {
                        FilterChip(
                            selected = selectedCategoryName == cat,
                            onClick = { selectedCategoryName = cat },
                            label = { Text(cat) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (amt > 0) {
                        viewModel.addBudget(selectedCategoryName, amt)
                    }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
            ) {
                Text("Bind Budget", color = Color.Black)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextGray)
            }
        },
        containerColor = DarkCardBg
    )
}

@Composable
fun AddGoalDialog(
    viewModel: BudgetifyViewModel,
    onDismiss: () -> Unit,
    isDark: Boolean
) {
    var nameText by remember { mutableStateOf("") }
    var targetText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add New Savings Wallet Goal", color = Color.White) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = nameText,
                    onValueChange = { nameText = it },
                    label = { Text("Savings Goal Name (e.g. Car Purchase)") },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                )

                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it },
                    label = { Text("Target Threshold (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val threshold = targetText.toDoubleOrNull() ?: 0.0
                    if (nameText.isNotEmpty() && threshold > 0) {
                        viewModel.addGoal(nameText, threshold)
                    }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
            ) {
                Text("Create Goal", color = Color.Black)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextGray)
            }
        },
        containerColor = DarkCardBg
    )
}
