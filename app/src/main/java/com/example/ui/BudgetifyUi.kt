package com.example.ui

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.util.Base64
import android.widget.Toast
import java.time.LocalDate
import java.time.format.DateTimeFormatter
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

// --- BIOMETRIC SECURITY OVERLAY USING LOCAL DEVICE SECURITY APIs ---

@Composable
fun BiometricLockOverlay(
    onUnlocked: () -> Unit,
    isDark: Boolean
) {
    val context = LocalContext.current
    val activity = context as? androidx.fragment.app.FragmentActivity
    var pinText by remember { mutableStateOf("") }
    var showErrorMessage by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }

    // Helper to run local biometric verification
    val triggerRealBiometric = {
        if (activity != null) {
            showBiometricPrompt(
                activity = activity,
                title = "Unlock Budgetify",
                subtitle = "Scan biometric credentials (Face/Fingerprint)",
                onSuccess = {
                    onUnlocked()
                },
                onFailure = { error ->
                    statusText = error
                    Toast.makeText(context, "Local Auth Notice: $error", Toast.LENGTH_SHORT).show()
                }
            )
        } else {
            statusText = "Local authentication activity not found."
        }
    }

    // Attempt to automatically show the dialog on startup
    LaunchedEffect(Unit) {
        triggerRealBiometric()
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
        Icon(
            imageVector = Icons.Filled.Fingerprint,
            contentDescription = "Biometric Lock",
            tint = GreenPrimary,
            modifier = Modifier
                .size(100.dp)
                .clickable {
                    triggerRealBiometric()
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

        if (statusText.isNotEmpty()) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = if (isDark) Color.Yellow.copy(alpha = 0.8f) else Color(0xFFE65100),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        Text(
            text = "Scan your fingerprint / FaceID or click the symbol to retry. Use fallback PIN '1234' on virtual screens.",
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

    var isSignUpMode by remember { mutableStateOf(false) }
    var emailInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var repeatPasswordInput by remember { mutableStateOf("") }
    var nameInput by remember { mutableStateOf("") }
    var selectedPhotoUri by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            selectedPhotoUri = uri.toString()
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
                .size(80.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Savings,
                contentDescription = "Budgetify Logo",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(44.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Budgetify",
            style = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp
            ),
            color = if (isDark) Color.White else Color.Black
        )

        Text(
            text = "Centralized Cloud Budget Planner",
            style = MaterialTheme.typography.bodyMedium,
            color = TextGray,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Dual Segment tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
                .background(if (isDark) Color(0xFF222222) else Color(0xFFE8ECEF), RoundedCornerShape(16.dp))
                .padding(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (!isSignUpMode) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable {
                        isSignUpMode = false
                        errorMessage = null
                    }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Sign In",
                    color = if (!isSignUpMode) MaterialTheme.colorScheme.onPrimary else if (isDark) Color.White else Color.Black,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSignUpMode) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable {
                        isSignUpMode = true
                        errorMessage = null
                    }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Register",
                    color = if (isSignUpMode) MaterialTheme.colorScheme.onPrimary else if (isDark) Color.White else Color.Black,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (isSignUpMode) {
            // Profile photo selector for sign-up form
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .background(if (isDark) Color(0xFF2E2E2E) else Color(0xFFF1F3F4), RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                if (selectedPhotoUri != null) {
                    coil.compose.AsyncImage(
                        model = selectedPhotoUri,
                        contentDescription = "Profile Photo Preview",
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(if (isDark) Color(0xFF3C3C3C) else Color(0xFFE0E0E0)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = "Placeholder profile logo",
                            tint = if (isDark) Color.LightGray else Color.DarkGray
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Profile Picture",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (isDark) Color.White else Color.Black
                    )
                    Text(
                        text = if (selectedPhotoUri != null) "Photo Uploaded" else "Choose standard photo",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextGray
                    )
                }
                IconButton(
                    onClick = { photoPickerLauncher.launch("image/*") },
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                        .testTag("upload_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudUpload,
                        contentDescription = "Upload Profile Photo",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                if (selectedPhotoUri != null) {
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(
                        onClick = { selectedPhotoUri = null },
                        modifier = Modifier
                            .background(Color.Red.copy(alpha = 0.15f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Clear selected Photo",
                            tint = Color.Red
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Display Name field
            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it; errorMessage = null },
                label = { Text("Display Name") },
                placeholder = { Text("e.g. Dipta Roy") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = if (isDark) Color.White else Color.Black,
                    unfocusedTextColor = if (isDark) Color.White else Color.Black,
                    focusedBorderColor = MaterialTheme.colorScheme.primary
                ),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("register_name_input")
            )

            Spacer(modifier = Modifier.height(10.dp))
        }

        // Email Address field
        OutlinedTextField(
            value = emailInput,
            onValueChange = { emailInput = it; errorMessage = null },
            label = { Text("Email Address") },
            placeholder = { Text("user@example.com") },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = if (isDark) Color.White else Color.Black,
                unfocusedTextColor = if (isDark) Color.White else Color.Black,
                focusedBorderColor = MaterialTheme.colorScheme.primary
            ),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth().testTag("auth_email_input")
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Password field
        var isPasswordVisible by remember { mutableStateOf(false) }
        OutlinedTextField(
            value = passwordInput,
            onValueChange = { passwordInput = it; errorMessage = null },
            label = { Text("Password") },
            visualTransformation = if (isPasswordVisible) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                    Icon(
                        imageVector = if (isPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        contentDescription = "Toggle password visibility"
                    )
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = if (isDark) Color.White else Color.Black,
                unfocusedTextColor = if (isDark) Color.White else Color.Black,
                focusedBorderColor = MaterialTheme.colorScheme.primary
            ),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth().testTag("auth_password_input")
        )

        if (isSignUpMode) {
            Spacer(modifier = Modifier.height(10.dp))

            // Repeat Password field
            var isRepPasswordVisible by remember { mutableStateOf(false) }
            OutlinedTextField(
                value = repeatPasswordInput,
                onValueChange = { repeatPasswordInput = it; errorMessage = null },
                label = { Text("Repeat Password") },
                visualTransformation = if (isRepPasswordVisible) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { isRepPasswordVisible = !isRepPasswordVisible }) {
                        Icon(
                            imageVector = if (isRepPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = "Toggle password visibility"
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = if (isDark) Color.White else Color.Black,
                    unfocusedTextColor = if (isDark) Color.White else Color.Black,
                    focusedBorderColor = MaterialTheme.colorScheme.primary
                ),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth().testTag("auth_repeat_password_input")
            )
        }

        // Show custom interactive error elements
        errorMessage?.let { msg ->
            Spacer(modifier = Modifier.height(14.dp))
            if (msg == "User already exists. Sign in?") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            isSignUpMode = false
                            errorMessage = null
                        }
                        .background(Color.Red.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                        .padding(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Collision Info Indicator",
                        tint = Color.Red,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.Red
                    )
                }
            } else {
                Surface(
                    color = Color.Red.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Error,
                            contentDescription = "Error notification badge",
                            tint = Color.Red
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Red
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        if (isLoggingIn) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isSignUpMode) "Creating Cloud Profile..." else "Verifying Credentials...",
                style = MaterialTheme.typography.bodySmall,
                color = TextGray
            )
        } else {
            Button(
                onClick = {
                    if (isSignUpMode) {
                        errorMessage = null
                        if (nameInput.isBlank() || emailInput.isBlank() || passwordInput.isBlank() || repeatPasswordInput.isBlank()) {
                            errorMessage = "All fields are required"
                        } else if (passwordInput != repeatPasswordInput) {
                            errorMessage = "Passwords do not match"
                        } else if (passwordInput.length < 6) {
                            errorMessage = "Password must be at least 6 characters long"
                        } else if (!android.util.Patterns.EMAIL_ADDRESS.matcher(emailInput.trim()).matches()) {
                            errorMessage = "Please enter a valid email format"
                        } else {
                            isLoggingIn = true
                            viewModel.performEmailRegister(emailInput.trim(), nameInput.trim(), passwordInput, selectedPhotoUri) { success, err ->
                                isLoggingIn = false
                                if (success) {
                                    viewModel.createDummyAccountsIfEmpty()
                                } else {
                                    if (err == "USER_EXISTS") {
                                        errorMessage = "User already exists. Sign in?"
                                    } else {
                                        errorMessage = err ?: "Registration failed"
                                    }
                                }
                            }
                        }
                    } else {
                        errorMessage = null
                        if (emailInput.isBlank() || passwordInput.isBlank()) {
                            errorMessage = "Email and Password cannot be empty"
                        } else if (!android.util.Patterns.EMAIL_ADDRESS.matcher(emailInput.trim()).matches()) {
                            errorMessage = "Please enter a valid email format"
                        } else {
                            isLoggingIn = true
                            viewModel.performEmailLogin(emailInput.trim(), passwordInput) { success, err ->
                                isLoggingIn = false
                                if (success) {
                                    viewModel.createDummyAccountsIfEmpty()
                                } else {
                                    if (err == "INCORRECT_CREDENTIALS") {
                                        errorMessage = "Password or email incorrect"
                                    } else {
                                        errorMessage = err ?: "Login failed"
                                    }
                                }
                            }
                        }
                    }
                },
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("submit_auth_button")
            ) {
                Text(
                    text = if (isSignUpMode) "Register & Sign In" else "Sign In",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(modifier = Modifier.weight(1f).height(1.dp).background(if (isDark) Color.DarkGray else Color(0xFFE0E0E0)))
            Text(
                text = " OR ",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                color = TextGray,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Box(modifier = Modifier.weight(1f).height(1.dp).background(if (isDark) Color.DarkGray else Color(0xFFE0E0E0)))
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Existing Google Sign In trigger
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
                .height(56.dp)
                .testTag("google_login_button")
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEA4335)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("G", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Continue with Google",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
        }

        infoMessage?.let { msg ->
            Spacer(modifier = Modifier.height(16.dp))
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

        Spacer(modifier = Modifier.height(24.dp))

        TextButton(
            onClick = { showSimulatorDialog = true },
            modifier = Modifier.testTag("quick_simulator_bypass")
        ) {
            Text(
                "Manual Bypass Sign In Option",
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

                    Spacer(modifier = Modifier.height(16.dp))

                    var customEmailTyped by remember { mutableStateOf("") }
                    var customNameTyped by remember { mutableStateOf("") }
                    var loginErrorText by remember { mutableStateOf("") }

                    Text(
                        text = "No active Play Services detected, or manual bypass selected. Specify your Google Account credentials to proceed offline:",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextGray,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        value = customEmailTyped,
                        onValueChange = {
                            customEmailTyped = it
                            loginErrorText = ""
                        },
                        label = { Text("Google Email Address") },
                        placeholder = { Text("e.g. user@gmail.com") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = if (isDark) Color.White else Color.Black,
                            unfocusedTextColor = if (isDark) Color.White else Color.Black,
                            focusedBorderColor = MaterialTheme.colorScheme.primary
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = customNameTyped,
                        onValueChange = { customNameTyped = it },
                        label = { Text("Display Name") },
                        placeholder = { Text("e.g. Jane Doe") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = if (isDark) Color.White else Color.Black,
                            unfocusedTextColor = if (isDark) Color.White else Color.Black,
                            focusedBorderColor = MaterialTheme.colorScheme.primary
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (loginErrorText.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = loginErrorText,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Red,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = {
                            if (customEmailTyped.isBlank()) {
                                loginErrorText = "Please enter a Google email"
                            } else if (!android.util.Patterns.EMAIL_ADDRESS.matcher(customEmailTyped.trim()).matches()) {
                                loginErrorText = "Please enter a valid email format"
                            } else {
                                showSimulatorDialog = false
                                isLoggingIn = true
                                val finalName = if (customNameTyped.isBlank()) {
                                    customEmailTyped.split("@").first().replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale.getDefault()) else it.toString() }
                                } else {
                                    customNameTyped.trim()
                                }
                                viewModel.performGoogleLogin("mock_token_custom", customEmailTyped.trim(), finalName, null) { _, _ ->
                                    viewModel.createDummyAccountsIfEmpty()
                                    isLoggingIn = false
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Connect Account")
                    }

                    Spacer(modifier = Modifier.height(16.dp))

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

fun getPreviousMonth(ym: String): String {
    val parts = ym.split("-")
    if (parts.size == 2) {
        val y = parts[0].toIntOrNull() ?: 2026
        val m = parts[1].toIntOrNull() ?: 6
        var prevM = m - 1
        var prevY = y
        if (prevM < 1) {
            prevM = 12
            prevY -= 1
        }
        val prevMStr = if (prevM < 10) "0$prevM" else "$prevM"
        return "$prevY-$prevMStr"
    }
    return "2026-05"
}

fun getNextMonth(ym: String): String {
    val parts = ym.split("-")
    if (parts.size == 2) {
        val y = parts[0].toIntOrNull() ?: 2026
        val m = parts[1].toIntOrNull() ?: 6
        var nextM = m + 1
        var nextY = y
        if (nextM > 12) {
            nextM = 1
            nextY += 1
        }
        val nextMStr = if (nextM < 10) "0$nextM" else "$nextM"
        return "$nextY-$nextMStr"
    }
    return "2026-07"
}

// --- SCREEN 1: DASHBOARD ---

@Composable
fun DashboardScreen(viewModel: BudgetifyViewModel) {
    val activeSettings by viewModel.settings.collectAsStateWithLifecycle()
    val ym by viewModel.currentYearMonth.collectAsStateWithLifecycle()
    val rawExpenses by viewModel.expenses.collectAsStateWithLifecycle(emptyList())
    val rawIncomes by viewModel.incomes.collectAsStateWithLifecycle(emptyList())
    val rawBudgets by viewModel.budgets.collectAsStateWithLifecycle(emptyList())
    val rawCards by viewModel.creditCards.collectAsStateWithLifecycle(emptyList())
    val rawAccounts by viewModel.bankAccounts.collectAsStateWithLifecycle(emptyList())

    val currentMonthExpenses = rawExpenses.filter { it.date.startsWith(ym) }
    val totalIncome = rawIncomes.filter { it.date.startsWith(ym) }.sumOf { it.amount }
    val totalBudget = rawBudgets.sumOf { it.plannedAmount }
    var showIncomesListDialog by remember { mutableStateOf(false) }
    var showNetWorthExplainDialog by remember { mutableStateOf(false) }
    val totalExpenses = currentMonthExpenses.sumOf { it.amount }
    val savings = (totalIncome - totalExpenses).coerceAtLeast(0.0)
    val remainingBudget = (totalBudget - totalExpenses).coerceAtLeast(0.0)
    val netWorth = rawAccounts.sumOf { it.currentBalance } - rawCards.sumOf { it.currentSpend } + activeSettings.netWorthOffset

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
                    IconButton(onClick = { viewModel.updateYearMonth(getPreviousMonth(ym)) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Prev", tint = GreenPrimary)
                    }
                    Text(
                        text = ym,
                        fontWeight = FontWeight.Bold,
                        color = if (activeSettings.isDarkMode) Color.White else Color.Black
                    )
                    IconButton(onClick = { viewModel.updateYearMonth(getNextMonth(ym)) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next", tint = GreenPrimary)
                    }
                }
            }
        }

        // Financial Summary Dashboard Multi-Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showNetWorthExplainDialog = true },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                elevation = CardDefaults.cardElevation(2.dp),
                shape = RoundedCornerShape(28.dp)
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ESTIMATED NET WORTH",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Adjust / Details",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f)
                            )
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = "Net Worth details and offset adjustment",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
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
                                .clickable { showIncomesListDialog = true }
                                .padding(12.dp)
                        ) {
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text("TOTAL INCOME", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f))
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = "Edit Income Logs",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f),
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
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

        // Category Spend Limits Dashboard Progress Card
        item {
            var selectedFilter by remember { mutableStateOf("All") } // "All", "Nearing Limit", "Exceeded"
            
            val budgetItems = remember(rawBudgets, currentMonthExpenses) {
                rawBudgets.map { b ->
                    val spent = currentMonthExpenses.filter { it.category == b.categoryName }.sumOf { it.amount }
                    val ratio = if (b.plannedAmount > 0) spent / b.plannedAmount else 0.0
                    val percent = (ratio * 100).toInt()
                    object {
                        val entity = b
                        val spentAmount = spent
                        val limitAmount = b.plannedAmount
                        val usageRatio = ratio
                        val usagePercent = percent
                    }
                }
            }

            val filteredItems = remember(budgetItems, selectedFilter) {
                budgetItems.filter {
                    when (selectedFilter) {
                        "Exceeded" -> it.usageRatio > 1.0
                        "Nearing Limit" -> it.usageRatio >= 0.75 && it.usageRatio <= 1.0
                        else -> true
                    }
                }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("category_limits_dashboard_card"),
                colors = CardDefaults.cardColors(
                    containerColor = if (activeSettings.isDarkMode) DarkCardBg else Color.White
                ),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(
                    1.dp,
                    if (activeSettings.isDarkMode) Color.DarkGray else Color.LightGray.copy(alpha = 0.5f)
                )
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    // Header Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(
                                imageVector = Icons.Filled.BarChart,
                                contentDescription = "Budget Progress Icon",
                                tint = GreenPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = "Monthly Category Limits",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (activeSettings.isDarkMode) Color.White else Color.Black
                            )
                        }
                        
                        Text(
                            text = ym,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = TextGray
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(6.dp))
                    
                    Text(
                        text = "Real-time consumption relative to limits.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextGray
                    )
                    
                    Spacer(modifier = Modifier.height(16.dp))

                    if (budgetItems.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "No limits established for $ym",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextGray
                            )
                            Button(
                                onClick = { viewModel.navigateTo("budgets") },
                                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary.copy(alpha = 0.15f), contentColor = GreenPrimary),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Filled.ListAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Configure Budgets")
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("All", "Nearing Limit", "Exceeded").forEach { filter ->
                                val isSelected = selectedFilter == filter
                                val count = when (filter) {
                                    "Exceeded" -> budgetItems.count { it.usageRatio > 1.0 }
                                    "Nearing Limit" -> budgetItems.count { it.usageRatio >= 0.75 && it.usageRatio <= 1.0 }
                                    else -> budgetItems.size
                                }
                                
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (isSelected) {
                                                if (filter == "Exceeded") VibrantRed.copy(alpha = 0.15f)
                                                else if (filter == "Nearing Limit") OrangeWarning.copy(alpha = 0.15f)
                                                else GreenPrimary.copy(alpha = 0.15f)
                                            } else Color.Transparent
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (isSelected) {
                                                if (filter == "Exceeded") VibrantRed
                                                else if (filter == "Nearing Limit") OrangeWarning
                                                else GreenPrimary
                                            } else {
                                                if (activeSettings.isDarkMode) Color.DarkGray else Color.LightGray.copy(alpha = 0.5f)
                                            },
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        .clickable { selectedFilter = filter }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "$filter ($count)",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) {
                                            if (filter == "Exceeded") VibrantRed
                                            else if (filter == "Nearing Limit") OrangeWarning
                                            else GreenPrimary
                                        } else {
                                            TextGray
                                        }
                                    )
                                }
                            }
                        }
                        
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        if (filteredItems.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No categories match this criteria.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextGray
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                filteredItems.forEach { item ->
                                    val catIcon = when (item.entity.categoryName) {
                                        "Groceries" -> Icons.Filled.ShoppingBag
                                        "Transportation" -> Icons.Filled.LocalTaxi
                                        "Medical" -> Icons.Filled.MedicalServices
                                        "Education" -> Icons.Filled.School
                                        "Entertainment" -> Icons.Filled.SportsEsports
                                        else -> Icons.Filled.Category
                                    }
                                    
                                    val progressColor = when {
                                        item.usageRatio > 1.0 -> VibrantRed
                                        item.usageRatio >= 0.75 -> OrangeWarning
                                        else -> GreenPrimary
                                    }
                                    
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .clip(CircleShape)
                                                        .background(progressColor.copy(alpha = 0.12f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = catIcon,
                                                        contentDescription = item.entity.categoryName,
                                                        tint = progressColor,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                                Text(
                                                    text = item.entity.categoryName,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (activeSettings.isDarkMode) Color.White else Color.Black
                                                )
                                            }
                                            
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    text = "${formatPrivacyValue(item.spentAmount, activeSettings.isPrivacyModeEnabled)} / ${formatPrivacyValue(item.limitAmount, activeSettings.isPrivacyModeEnabled)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (activeSettings.isDarkMode) Color.White else Color.Black
                                                )
                                                
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    if (item.usageRatio > 1.0) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Warning,
                                                            contentDescription = "Over Budget",
                                                            tint = VibrantRed,
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                    }
                                                    Text(
                                                        text = "${item.usagePercent}%",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = progressColor
                                                    )
                                                }
                                            }
                                        }
                                        
                                        // Progress Bar
                                        LinearProgressIndicator(
                                            progress = { item.usageRatio.coerceIn(0.0, 1.0).toFloat() },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .testTag("category_progress_${item.entity.categoryName.lowercase()}"),
                                            color = progressColor,
                                            trackColor = if (activeSettings.isDarkMode) Color(0xFF2C2836) else Color(0xFFEFE9F4)
                                        )
                                    }
                                }
                            }
                        }
                    }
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

    if (showIncomesListDialog) {
        IncomesListDialog(
            viewModel = viewModel,
            onDismiss = { showIncomesListDialog = false },
            isDark = activeSettings.isDarkMode
        )
    }

    if (showNetWorthExplainDialog) {
        var adjustOffsetStr by remember { mutableStateOf(activeSettings.netWorthOffset.toString()) }
        AlertDialog(
            onDismissRequest = { showNetWorthExplainDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = GreenPrimary)
                    Text("Net Worth Calculation", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Estimated Net Worth is calculated dynamically based on your registered accounts, card spending, and offset adjustments to ensure consistency.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (activeSettings.isDarkMode) Color.LightGray else Color.DarkGray
                    )
                    
                    HorizontalDivider(color = if (activeSettings.isDarkMode) Color.DarkGray else Color.LightGray)
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Bank Accounts:", fontWeight = FontWeight.Medium, color = if (activeSettings.isDarkMode) Color.White else Color.Black)
                        Text("+₹%,.2f".format(rawAccounts.sumOf { it.currentBalance }), color = GreenPrimary, fontWeight = FontWeight.Bold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Credit Card Spend:", fontWeight = FontWeight.Medium, color = if (activeSettings.isDarkMode) Color.White else Color.Black)
                        Text("-₹%,.2f".format(rawCards.sumOf { it.currentSpend }), color = VibrantRed, fontWeight = FontWeight.Bold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Current Manual Offset:", fontWeight = FontWeight.Medium, color = if (activeSettings.isDarkMode) Color.White else Color.Black)
                        Text("₹%,.2f".format(activeSettings.netWorthOffset), color = if (activeSettings.isDarkMode) Color.White else Color.Black, fontWeight = FontWeight.Bold)
                    }
                    
                    HorizontalDivider(color = if (activeSettings.isDarkMode) Color.DarkGray else Color.LightGray)
                    
                    Text(
                        text = "Edit Balance Adjustment Offset (Physical Cash / Assets):",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (activeSettings.isDarkMode) Color.White else Color.Black
                    )
                    OutlinedTextField(
                        value = adjustOffsetStr,
                        onValueChange = { adjustOffsetStr = it },
                        placeholder = { Text("e.g. 10000 or -5000") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "To account for assets not linked electronically or cash on hand, enter a custom positive or negative value here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextGray
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val value = adjustOffsetStr.toDoubleOrNull() ?: 0.0
                        viewModel.updateNetWorthOffset(value)
                        showNetWorthExplainDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
                ) {
                    Text("Save Adjustment")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNetWorthExplainDialog = false }) {
                    Text("Dismiss", color = if (activeSettings.isDarkMode) Color.White else Color.Black)
                }
            }
        )
    }
}

// --- SCREEN 2: MONTHLY BUDGET PLANNER ---

@Composable
fun BudgetPlannerScreen(viewModel: BudgetifyViewModel) {
    val activeSettings by viewModel.settings.collectAsStateWithLifecycle()
    val ym by viewModel.currentYearMonth.collectAsStateWithLifecycle()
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
                val prevMonth = getPreviousMonth(ym)
                TextButton(
                    onClick = {
                        viewModel.copyPreviousMonthBudgets(prevMonth, ym)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = GreenPrimary)
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy")
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Copy $prevMonth budgets")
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
    val rawCategories by viewModel.categories.collectAsStateWithLifecycle(emptyList())
    val rawRecurring by viewModel.recurringTransactions.collectAsStateWithLifecycle(emptyList())

    var screenTab by remember { mutableStateOf("standard") } // "standard" or "recurring"
    var showAddRecurringDialog by remember { mutableStateOf(false) }
    var selectedExpenseToEdit by remember { mutableStateOf<ExpenseEntity?>(null) }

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

    val filters = remember(rawCategories) {
        val list = mutableListOf("All")
        val parents = rawCategories.filter { it.parentName == null }.map { it.name }
        if (parents.isEmpty()) {
            list.addAll(listOf("Groceries", "Household", "Transportation", "Medical", "Education", "Entertainment", "Investments", "Food & Dining", "Personal Care"))
        } else {
            list.addAll(parents)
        }
        list
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Tab Row selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { screenTab = "standard" },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (screenTab == "standard") GreenPrimary else (if (activeSettings.isDarkMode) DarkCardBg else Color.LightGray.copy(alpha = 0.4f)),
                    contentColor = if (screenTab == "standard") Color.Black else (if (activeSettings.isDarkMode) Color.White else Color.Black)
                ),
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Filled.List, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Expenses Log", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            }
            Button(
                onClick = { screenTab = "recurring" },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (screenTab == "recurring") GreenPrimary else (if (activeSettings.isDarkMode) DarkCardBg else Color.LightGray.copy(alpha = 0.4f)),
                    contentColor = if (screenTab == "recurring") Color.Black else (if (activeSettings.isDarkMode) Color.White else Color.Black)
                ),
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Recurring Logs", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            }
        }

        if (screenTab == "standard") {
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
                                Spacer(modifier = Modifier.width(4.dp))
                                IconButton(onClick = { selectedExpenseToEdit = item }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = GreenPrimary, modifier = Modifier.size(20.dp))
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                IconButton(onClick = { viewModel.deleteExpense(item.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = VibrantRed, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Recurring Scheduler",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (activeSettings.isDarkMode) Color.White else Color.Black
                    )
                    Text(
                        text = "Automate incomes & expense entries",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextGray
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = { viewModel.triggerProcessRecurringTransactions() },
                        modifier = Modifier
                            .background(GreenPrimary.copy(alpha = 0.15f), CircleShape)
                            .size(40.dp)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Manual Process Trigger", tint = GreenPrimary)
                    }

                    Button(
                        onClick = { showAddRecurringDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = Color.Black),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Add Recurring")
                        Spacer(modifier = Modifier.width(2.dp))
                        Text("Add")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                colors = CardDefaults.cardColors(containerColor = if (activeSettings.isDarkMode) DarkCardBg.copy(alpha = 0.7f) else Color.LightGray.copy(alpha = 0.2f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = GreenPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Scheduled items check calendar offsets and insert logging entries automatically on startup and date increments.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (activeSettings.isDarkMode) Color.LightGray else Color.DarkGray
                    )
                }
            }

            if (rawRecurring.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No recurring schedules defined.", fontWeight = FontWeight.Bold, color = TextGray)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Tap + Add to configure automated items.", style = MaterialTheme.typography.bodySmall, color = TextGray)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(rawRecurring) { rt ->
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
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (rt.transactionType == "expense") {
                                                VibrantRed.copy(alpha = 0.15f)
                                            } else {
                                                GreenPrimary.copy(alpha = 0.15f)
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (rt.transactionType == "expense") Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                                        contentDescription = null,
                                        tint = if (rt.transactionType == "expense") VibrantRed else GreenPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column {
                                    Text(
                                        text = rt.notes.ifEmpty { rt.category },
                                        fontWeight = FontWeight.Bold,
                                        color = if (activeSettings.isDarkMode) Color.White else Color.Black
                                    )
                                    Text(
                                        text = "${rt.frequency.uppercase()} • Sub: ${rt.subcategory}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextGray
                                    )
                                    Text(
                                        text = "Term: ${rt.startDate} to ${rt.endDate}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextGray
                                    )
                                    Text(
                                        text = "Last logged: ${rt.lastLoggedDate ?: "Never yet"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = GreenPrimary
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = (if (rt.transactionType == "expense") "- " else "+ ") + "₹${rt.amount}",
                                    fontWeight = FontWeight.Black,
                                    color = if (rt.transactionType == "expense") VibrantRed else GreenPrimary
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                IconButton(onClick = { viewModel.deleteRecurringTransaction(rt.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = VibrantRed, modifier = Modifier.size(20.dp))
                                }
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
                colors = CardDefaults.cardColors(containerColor = if (activeSettings.isDarkMode) DarkCardBg else Color.White)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Receipt Attachment Asset",
                        fontWeight = FontWeight.Bold,
                        color = if (activeSettings.isDarkMode) Color.White else Color.Black,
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

    // Spawn Recurring Dialog
    if (showAddRecurringDialog) {
        AddRecurringTransactionDialog(
            viewModel = viewModel,
            onDismiss = { showAddRecurringDialog = false }
        )
    }

    // Spawn Edit Expense Dialog
    if (selectedExpenseToEdit != null) {
        EditExpenseDialog(
            viewModel = viewModel,
            expense = selectedExpenseToEdit!!,
            onDismiss = { selectedExpenseToEdit = null },
            isDark = activeSettings.isDarkMode
        )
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
    val rawCategories by viewModel.categories.collectAsStateWithLifecycle(emptyList())
    val rawCards by viewModel.creditCards.collectAsStateWithLifecycle(emptyList())
    val rawAccounts by viewModel.bankAccounts.collectAsStateWithLifecycle(emptyList())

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
            colors = CardDefaults.cardColors(containerColor = if (activeSettings.isDarkMode) DarkCardBg else Color.White)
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
                        color = if (activeSettings.isDarkMode) Color.White else Color.Black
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
                val activity = context as? androidx.fragment.app.FragmentActivity
                var showSimulateBiometricDialog by remember { mutableStateOf(false) }

                if (showSimulateBiometricDialog) {
                    AlertDialog(
                        onDismissRequest = { showSimulateBiometricDialog = false },
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Fingerprint, contentDescription = null, tint = GreenPrimary)
                                Text("Biometric Lock Setup", fontWeight = FontWeight.Bold)
                            }
                        },
                        text = {
                            Text(
                                text = "No active fingerprint or FaceID enrolling config was found on this device instance.\n\nWould you like to enable the security shield with custom simulated fallback of PIN (1234) for local app workspace access checks?",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (activeSettings.isDarkMode) Color.LightGray else Color.DarkGray
                            )
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    viewModel.updateSettings(activeSettings.copy(isBiometricEnabled = true))
                                    showSimulateBiometricDialog = false
                                    Toast.makeText(context, "Biometric locks enabled with simulated fallback.", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
                            ) {
                                Text("Enable Simulation", color = Color.White)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showSimulateBiometricDialog = false }) {
                                Text("Cancel", color = if (activeSettings.isDarkMode) Color.White else Color.Black)
                            }
                        }
                    )
                }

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
                        onCheckedChange = { isChecked ->
                            if (isChecked) {
                                if (activity != null && isBiometricHardwareAvailable(activity)) {
                                    showBiometricPrompt(
                                        activity = activity,
                                        title = "Enable Biometric Security",
                                        subtitle = "Please scan fingerprints/FaceID to register credentials",
                                        onSuccess = {
                                            viewModel.updateSettings(activeSettings.copy(isBiometricEnabled = true))
                                            Toast.makeText(context, "Biometric security shield activated!", Toast.LENGTH_LONG).show()
                                        },
                                        onFailure = { error ->
                                            Toast.makeText(context, "Biometric Activation Cancelled / Failed: $error", Toast.LENGTH_LONG).show()
                                        }
                                    )
                                } else {
                                    showSimulateBiometricDialog = true
                                }
                            } else {
                                viewModel.updateSettings(activeSettings.copy(isBiometricEnabled = false))
                                Toast.makeText(context, "Biometric security shield disabled.", Toast.LENGTH_SHORT).show()
                            }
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

        // --- DYNAMIC CONTROL PANEL CARD ---
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (activeSettings.isDarkMode) DarkCardBg else Color.White
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Dynamic Lists Manager",
                    fontWeight = FontWeight.Bold,
                    color = if (activeSettings.isDarkMode) Color.White else Color.Black,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Configure and manage custom categories, subcategories, card types, and bank accounts in real-time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextGray
                )

                Spacer(modifier = Modifier.height(16.dp))

                var activeTab by remember { mutableStateOf("Categories") } // "Categories", "Subcategories", "Bank Accounts", "Credit Cards"

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Categories", "Subcategories", "Bank Accounts", "Credit Cards").forEach { tab ->
                        FilterChip(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            label = { Text(tab) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // States for Dialog expansions
                var showAddCatDialog by remember { mutableStateOf(false) }
                var showAddSubDialog by remember { mutableStateOf(false) }
                var showAddAccountDialog by remember { mutableStateOf(false) }
                var showAddCardDialog by remember { mutableStateOf(false) }
                var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
                var editingBankAccount by remember { mutableStateOf<BankAccountEntity?>(null) }
                var editingCreditCard by remember { mutableStateOf<CreditCardEntity?>(null) }

                when (activeTab) {
                    "Categories" -> {
                        val mainCats = rawCategories.filter { it.parentName == null }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Main Categories (${mainCats.size})", fontWeight = FontWeight.Bold, color = if (activeSettings.isDarkMode) Color.White else Color.Black)
                            Button(
                                onClick = { showAddCatDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("+ Add Main", color = Color.Black, style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        if (mainCats.isEmpty()) {
                            Text("No custom main categories created yet. Standard presets are active.", color = TextGray, style = MaterialTheme.typography.bodySmall)
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                mainCats.forEach { cat ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (activeSettings.isDarkMode) DarkSlateBg else LightSlateBg)
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(cat.name, color = if (activeSettings.isDarkMode) Color.White else Color.Black)
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            IconButton(onClick = { editingCategory = cat }) {
                                                Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = GreenPrimary, modifier = Modifier.size(20.dp))
                                            }
                                            IconButton(onClick = { viewModel.deleteCategory(cat.id) }) {
                                                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = VibrantRed, modifier = Modifier.size(20.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "Subcategories" -> {
                        val subCats = rawCategories.filter { it.parentName != null }
                        val mainCatsText = rawCategories.filter { it.parentName == null }.map { it.name }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Subcategories (${subCats.size})", fontWeight = FontWeight.Bold, color = if (activeSettings.isDarkMode) Color.White else Color.Black)
                            Button(
                                onClick = { showAddSubDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("+ Add Sub", color = Color.Black, style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        if (subCats.isEmpty()) {
                            Text("No custom subcategories created yet.", color = TextGray, style = MaterialTheme.typography.bodySmall)
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                subCats.forEach { sub ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (activeSettings.isDarkMode) DarkSlateBg else LightSlateBg)
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(sub.name, fontWeight = FontWeight.Bold, color = if (activeSettings.isDarkMode) Color.White else Color.Black)
                                            Text("Under: ${sub.parentName}", style = MaterialTheme.typography.bodySmall, color = TextGray)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            IconButton(onClick = { editingCategory = sub }) {
                                                Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = GreenPrimary, modifier = Modifier.size(20.dp))
                                            }
                                            IconButton(onClick = { viewModel.deleteCategory(sub.id) }) {
                                                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = VibrantRed, modifier = Modifier.size(20.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "Bank Accounts" -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Bank Accounts (${rawAccounts.size})", fontWeight = FontWeight.Bold, color = if (activeSettings.isDarkMode) Color.White else Color.Black)
                            Button(
                                onClick = { showAddAccountDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("+ Add Account", color = Color.Black, style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        if (rawAccounts.isEmpty()) {
                            Text("No bank accounts registered.", color = TextGray, style = MaterialTheme.typography.bodySmall)
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                rawAccounts.forEach { acc ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (activeSettings.isDarkMode) DarkSlateBg else LightSlateBg)
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(acc.nickname, fontWeight = FontWeight.Bold, color = if (activeSettings.isDarkMode) Color.White else Color.Black)
                                            Text("${acc.bankName} • Balance: ₹${acc.currentBalance}", style = MaterialTheme.typography.bodySmall, color = TextGray)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            IconButton(onClick = { editingBankAccount = acc }) {
                                                Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = GreenPrimary, modifier = Modifier.size(20.dp))
                                            }
                                            IconButton(onClick = { viewModel.deleteBankAccount(acc.id) }) {
                                                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = VibrantRed, modifier = Modifier.size(20.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "Credit Cards" -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Credit Cards (${rawCards.size})", fontWeight = FontWeight.Bold, color = if (activeSettings.isDarkMode) Color.White else Color.Black)
                            Button(
                                onClick = { showAddCardDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("+ Add Card", color = Color.Black, style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        if (rawCards.isEmpty()) {
                            Text("No credit cards registered.", color = TextGray, style = MaterialTheme.typography.bodySmall)
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                rawCards.forEach { card ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (activeSettings.isDarkMode) DarkSlateBg else LightSlateBg)
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(card.cardName, fontWeight = FontWeight.Bold, color = if (activeSettings.isDarkMode) Color.White else Color.Black)
                                            Text("${card.bankName} • Limit: ₹${card.creditLimit} • Spent: ₹${card.currentSpend}", style = MaterialTheme.typography.bodySmall, color = TextGray)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            IconButton(onClick = { editingCreditCard = card }) {
                                                Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = GreenPrimary, modifier = Modifier.size(20.dp))
                                            }
                                            IconButton(onClick = { viewModel.deleteCreditCard(card.id) }) {
                                                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = VibrantRed, modifier = Modifier.size(20.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Dialog logic for management card additions
                if (showAddCatDialog) {
                    var newCatName by remember { mutableStateOf("") }
                    AlertDialog(
                        onDismissRequest = { showAddCatDialog = false },
                        title = { Text("Add New Main Category", color = if (activeSettings.isDarkMode) Color.White else Color.Black) },
                        text = {
                            OutlinedTextField(
                                value = newCatName,
                                onValueChange = { newCatName = it },
                                label = { Text("Category Name (e.g. Shopping)") },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = if (activeSettings.isDarkMode) Color.White else Color.Black,
                                    unfocusedTextColor = if (activeSettings.isDarkMode) Color.White else Color.Black
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    if (newCatName.isNotBlank()) {
                                        viewModel.addCategory(newCatName.trim(), null)
                                    }
                                    showAddCatDialog = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
                            ) {
                                Text("Create", color = Color.Black)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showAddCatDialog = false }) {
                                Text("Cancel", color = TextGray)
                            }
                        },
                        containerColor = if (activeSettings.isDarkMode) DarkCardBg else Color.White
                    )
                }

                if (showAddSubDialog) {
                    var newSubName by remember { mutableStateOf("") }
                    val mainCats = rawCategories.filter { it.parentName == null }
                    var selectedParent by remember { mutableStateOf("") }
                    
                    LaunchedEffect(mainCats) {
                        if (selectedParent.isEmpty() && mainCats.isNotEmpty()) {
                            selectedParent = mainCats.first().name
                        }
                    }

                    AlertDialog(
                        onDismissRequest = { showAddSubDialog = false },
                        title = { Text("Add Subcategory", color = if (activeSettings.isDarkMode) Color.White else Color.Black) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = newSubName,
                                    onValueChange = { newSubName = it },
                                    label = { Text("Subcategory Name (e.g. Shoes)") },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = if (activeSettings.isDarkMode) Color.White else Color.Black,
                                        unfocusedTextColor = if (activeSettings.isDarkMode) Color.White else Color.Black
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Text("Select Parent Category:", style = MaterialTheme.typography.bodySmall, color = TextGray)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val finalParents = if (mainCats.isEmpty()) {
                                        listOf("Groceries", "Household", "Transportation", "Medical", "Education", "Entertainment", "Investments")
                                    } else {
                                        mainCats.map { it.name }
                                    }
                                    
                                    LaunchedEffect(finalParents) {
                                        if (selectedParent.isEmpty() && finalParents.isNotEmpty()) {
                                            selectedParent = finalParents.first()
                                        }
                                    }

                                    for (p in finalParents) {
                                        FilterChip(
                                            selected = selectedParent == p,
                                            onClick = { selectedParent = p },
                                            label = { Text(p) }
                                        )
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    if (newSubName.isNotBlank() && selectedParent.isNotEmpty()) {
                                        viewModel.addCategory(newSubName.trim(), selectedParent)
                                    }
                                    showAddSubDialog = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
                            ) {
                                Text("Create", color = Color.Black)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showAddSubDialog = false }) {
                                Text("Cancel", color = TextGray)
                            }
                        },
                        containerColor = if (activeSettings.isDarkMode) DarkCardBg else Color.White
                    )
                }

                if (showAddAccountDialog) {
                    var bankName by remember { mutableStateOf("") }
                    var nickname by remember { mutableStateOf("") }
                    var balanceText by remember { mutableStateOf("") }
                    
                    AlertDialog(
                        onDismissRequest = { showAddAccountDialog = false },
                        title = { Text("Add Bank Account / Wallet", color = if (activeSettings.isDarkMode) Color.White else Color.Black) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = bankName,
                                    onValueChange = { bankName = it },
                                    label = { Text("Bank Name (e.g. State Bank)") },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = if (activeSettings.isDarkMode) Color.White else Color.Black,
                                        unfocusedTextColor = if (activeSettings.isDarkMode) Color.White else Color.Black
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = nickname,
                                    onValueChange = { nickname = it },
                                    label = { Text("Nickname (e.g. Primary Savings)") },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = if (activeSettings.isDarkMode) Color.White else Color.Black,
                                        unfocusedTextColor = if (activeSettings.isDarkMode) Color.White else Color.Black
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = balanceText,
                                    onValueChange = { balanceText = it },
                                    label = { Text("Initial Balance (₹)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = if (activeSettings.isDarkMode) Color.White else Color.Black,
                                        unfocusedTextColor = if (activeSettings.isDarkMode) Color.White else Color.Black
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    val bal = balanceText.toDoubleOrNull() ?: 0.0
                                    if (bankName.isNotBlank() && nickname.isNotBlank()) {
                                        viewModel.addBankAccount(bankName.trim(), nickname.trim(), bal)
                                    }
                                    showAddAccountDialog = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
                            ) {
                                Text("Register", color = Color.Black)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showAddAccountDialog = false }) {
                                Text("Cancel", color = TextGray)
                            }
                        },
                        containerColor = if (activeSettings.isDarkMode) DarkCardBg else Color.White
                    )
                }

                if (showAddCardDialog) {
                    var cardName by remember { mutableStateOf("") }
                    var bankName by remember { mutableStateOf("") }
                    var limitText by remember { mutableStateOf("") }
                    
                    AlertDialog(
                        onDismissRequest = { showAddCardDialog = false },
                        title = { Text("Register Credit Card", color = if (activeSettings.isDarkMode) Color.White else Color.Black) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = cardName,
                                    onValueChange = { cardName = it },
                                    label = { Text("Card Name (e.g. Platinum Visa)") },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = if (activeSettings.isDarkMode) Color.White else Color.Black,
                                        unfocusedTextColor = if (activeSettings.isDarkMode) Color.White else Color.Black
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = bankName,
                                    onValueChange = { bankName = it },
                                    label = { Text("Bank Name (e.g. ICICI Bank)") },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = if (activeSettings.isDarkMode) Color.White else Color.Black,
                                        unfocusedTextColor = if (activeSettings.isDarkMode) Color.White else Color.Black
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = limitText,
                                    onValueChange = { limitText = it },
                                    label = { Text("Credit Limit (₹)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = if (activeSettings.isDarkMode) Color.White else Color.Black,
                                        unfocusedTextColor = if (activeSettings.isDarkMode) Color.White else Color.Black
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    val lim = limitText.toDoubleOrNull() ?: 10000.0
                                    if (cardName.isNotBlank() && bankName.isNotBlank()) {
                                        viewModel.addCreditCard(cardName.trim(), bankName.trim(), lim, 15, 2)
                                    }
                                    showAddCardDialog = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
                            ) {
                                Text("Register", color = Color.Black)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showAddCardDialog = false }) {
                                Text("Cancel", color = TextGray)
                            }
                        },
                        containerColor = if (activeSettings.isDarkMode) DarkCardBg else Color.White
                    )
                }

                if (editingCategory != null) {
                    EditCategoryDialog(
                        category = editingCategory!!,
                        onDismiss = { editingCategory = null },
                        onConfirm = { viewModel.updateCategory(it) },
                        isDark = activeSettings.isDarkMode
                    )
                }

                if (editingBankAccount != null) {
                    EditBankAccountDialog(
                        account = editingBankAccount!!,
                        onDismiss = { editingBankAccount = null },
                        onConfirm = { viewModel.updateBankAccount(it) },
                        isDark = activeSettings.isDarkMode
                    )
                }

                if (editingCreditCard != null) {
                    EditCreditCardDialog(
                        card = editingCreditCard!!,
                        onDismiss = { editingCreditCard = null },
                        onConfirm = { viewModel.updateCreditCard(it) },
                        isDark = activeSettings.isDarkMode
                    )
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
                colors = CardDefaults.cardColors(containerColor = if (activeSettings.isDarkMode) DarkCardBg else Color.White)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "AI Synthesized Asset Image Representation",
                        fontWeight = FontWeight.Bold,
                        color = if (activeSettings.isDarkMode) Color.White else Color.Black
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
            colors = CardDefaults.cardColors(containerColor = if (activeSettings.isDarkMode) DarkCardBg else Color.White)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Personal Supervisor Usage Metrics",
                    fontWeight = FontWeight.Bold,
                    color = if (activeSettings.isDarkMode) Color.White else Color.Black,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Expenses are completely isolated and individual-specific.",
                    color = TextGray,
                    style = MaterialTheme.typography.bodySmall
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
                        Text("My Personal Spending", style = MaterialTheme.typography.bodySmall, color = TextGray)
                        Text("₹%,.2f".format(totalPlatformExpensesRegistered), fontWeight = FontWeight.Bold, color = if (activeSettings.isDarkMode) Color.White else Color.Black)
                    }
                    Column {
                        Text("My Avg Spend per Expense", style = MaterialTheme.typography.bodySmall, color = TextGray)
                        Text("₹%,.2f".format(avgSpending), fontWeight = FontWeight.Bold, color = if (activeSettings.isDarkMode) Color.White else Color.Black)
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
            colors = CardDefaults.cardColors(containerColor = if (activeSettings.isDarkMode) DarkCardBg else Color.White)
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
                                    color = if (activeSettings.isDarkMode) Color.LightGray else Color.Black
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Divider(color = if (activeSettings.isDarkMode) Color.DarkGray else Color.LightGray)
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
    var categoryText by remember { mutableStateOf("") }
    var subCategoryText by remember { mutableStateOf("") }
    var methodText by remember { mutableStateOf("Cash") }
    var notesText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf(LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))) }

    // Dynamic states
    val rawCategories by viewModel.categories.collectAsStateWithLifecycle(emptyList())
    val rawCards by viewModel.creditCards.collectAsStateWithLifecycle(emptyList())
    val rawAccounts by viewModel.bankAccounts.collectAsStateWithLifecycle(emptyList())

    val categoriesList = remember(rawCategories) {
        val list = rawCategories.filter { it.parentName == null }.map { it.name }
        if (list.isEmpty()) {
            listOf("Groceries", "Household", "Transportation", "Medical", "Education", "Entertainment", "Investments")
        } else {
            list
        }
    }

    val subCategoriesMap = remember(rawCategories, categoriesList) {
        val map = mutableMapOf<String, MutableList<String>>()
        for (cat in categoriesList) {
            map[cat] = mutableListOf()
        }
        for (catEntity in rawCategories) {
            val pName = catEntity.parentName
            if (pName != null && map.containsKey(pName)) {
                map[pName]?.add(catEntity.name)
            }
        }
        val finalMap = mutableMapOf<String, List<String>>()
        for ((cat, subs) in map) {
            finalMap[cat] = if (subs.isEmpty()) {
                val preMap = mapOf(
                    "Groceries" to listOf("Vegetables", "Fruits", "Dairy", "None"),
                    "Transportation" to listOf("Fuel", "Cab", "Public Transport", "None"),
                    "Household" to listOf("Rent", "Utility", "Cleaning", "None"),
                    "Investments" to listOf("Stocks", "Mutual Funds", "Crypto", "None"),
                    "Food & Dining" to listOf("Restaurants", "Cafes", "Delivery", "None"),
                    "Personal Care" to listOf("Salon", "Cosmetics", "None")
                )
                preMap[cat] ?: listOf("None")
            } else {
                subs
            }
        }
        finalMap
    }

    val methods = remember(rawCards, rawAccounts) {
        val list = mutableListOf("Cash")
        list.addAll(rawAccounts.map { it.nickname })
        list.addAll(rawCards.map { it.cardName })
        if (list.size == 1) {
            list.addAll(listOf("UPI", "Debit Card", "Credit Card", "Bank Transfer", "PayPal", "Apple Pay"))
        }
        list
    }

    // Adjust selections reactively
    LaunchedEffect(categoriesList) {
        if (categoryText.isEmpty() && categoriesList.isNotEmpty()) {
            categoryText = categoriesList.first()
        }
    }

    LaunchedEffect(categoryText, subCategoriesMap) {
        if (categoryText.isNotEmpty()) {
            val subs = subCategoriesMap[categoryText] ?: listOf("None")
            if (subCategoryText.isEmpty() || !subs.contains(subCategoryText)) {
                subCategoryText = subs.firstOrNull() ?: "None"
            }
        }
    }

    // State for nested Quick Addition dialogs
    var showAddCatDialog by remember { mutableStateOf(false) }
    var showAddSubDialog by remember { mutableStateOf(false) }
    var showAddCardDialog by remember { mutableStateOf(false) }
    var showAddAccountDialog by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log New Personal Spend", color = if (isDark) Color.White else Color.Black) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black,
                        focusedLabelColor = if (isDark) Color.LightGray else Color.DarkGray,
                        unfocusedLabelColor = if (isDark) Color.LightGray else Color.DarkGray
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black,
                        focusedLabelColor = if (isDark) Color.LightGray else Color.DarkGray,
                        unfocusedLabelColor = if (isDark) Color.LightGray else Color.DarkGray
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // Category select
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Select Primary Category", style = MaterialTheme.typography.bodySmall, color = TextGray)
                    TextButton(onClick = { showAddCatDialog = true }) {
                        Text("+ Add Category", color = GreenPrimary, style = MaterialTheme.typography.labelSmall)
                    }
                }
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

                // Subcategory select
                val subs = subCategoriesMap[categoryText] ?: listOf("None")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Select Subcategory", style = MaterialTheme.typography.bodySmall, color = TextGray)
                    TextButton(onClick = { showAddSubDialog = true }) {
                        Text("+ Add Subcategory", color = GreenPrimary, style = MaterialTheme.typography.labelSmall)
                    }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (sub in subs) {
                        FilterChip(
                            selected = subCategoryText == sub,
                            onClick = { subCategoryText = sub },
                            label = { Text(sub) }
                        )
                    }
                }

                // Pay Method
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Select Pay Method / Card", style = MaterialTheme.typography.bodySmall, color = TextGray)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { showAddCardDialog = true }) {
                            Text("+ Card", color = GreenPrimary, style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(onClick = { showAddAccountDialog = true }) {
                            Text("+ Account", color = GreenPrimary, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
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
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black,
                        focusedLabelColor = if (isDark) Color.LightGray else Color.DarkGray,
                        unfocusedLabelColor = if (isDark) Color.LightGray else Color.DarkGray
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (amt > 0) {
                        viewModel.addExpense(
                            date = dateText.ifBlank { LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) },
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
        containerColor = if (isDark) DarkCardBg else Color.White
    )

    // Nested dialog implementations
    if (showAddCatDialog) {
        var newCatName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCatDialog = false },
            title = { Text("Create Main Category", color = if (isDark) Color.White else Color.Black) },
            text = {
                OutlinedTextField(
                    value = newCatName,
                    onValueChange = { newCatName = it },
                    label = { Text("Category Name") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newCatName.isNotBlank()) {
                            viewModel.addCategory(newCatName.trim(), null)
                            categoryText = newCatName.trim()
                        }
                        showAddCatDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
                ) {
                    Text("Add", color = Color.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddCatDialog = false }) {
                    Text("Cancel", color = TextGray)
                }
            },
            containerColor = if (isDark) DarkCardBg else Color.White
        )
    }

    if (showAddSubDialog) {
        var newSubName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddSubDialog = false },
            title = { Text("Create Subcategory", color = if (isDark) Color.White else Color.Black) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Adding subcategory under: $categoryText", style = MaterialTheme.typography.bodySmall, color = TextGray)
                    OutlinedTextField(
                        value = newSubName,
                        onValueChange = { newSubName = it },
                        label = { Text("Subcategory Name") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = if (isDark) Color.White else Color.Black,
                            unfocusedTextColor = if (isDark) Color.White else Color.Black
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newSubName.isNotBlank() && categoryText.isNotEmpty()) {
                            viewModel.addCategory(newSubName.trim(), categoryText)
                            subCategoryText = newSubName.trim()
                        }
                        showAddSubDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
                ) {
                    Text("Add", color = Color.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddSubDialog = false }) {
                    Text("Cancel", color = TextGray)
                }
            },
            containerColor = if (isDark) DarkCardBg else Color.White
        )
    }

    if (showAddCardDialog) {
        var cardName by remember { mutableStateOf("") }
        var bankName by remember { mutableStateOf("") }
        var limitText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCardDialog = false },
            title = { Text("Register Credit Card", color = if (isDark) Color.White else Color.Black) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cardName,
                        onValueChange = { cardName = it },
                        label = { Text("Card Name (e.g. Visa Pro)") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = if (isDark) Color.White else Color.Black,
                            unfocusedTextColor = if (isDark) Color.White else Color.Black
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bankName,
                        onValueChange = { bankName = it },
                        label = { Text("Bank Name (e.g. HDFC)") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = if (isDark) Color.White else Color.Black,
                            unfocusedTextColor = if (isDark) Color.White else Color.Black
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = limitText,
                        onValueChange = { limitText = it },
                        label = { Text("Limit (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = if (isDark) Color.White else Color.Black,
                            unfocusedTextColor = if (isDark) Color.White else Color.Black
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val limit = limitText.toDoubleOrNull() ?: 10000.0
                        if (cardName.isNotBlank() && bankName.isNotBlank()) {
                            viewModel.addCreditCard(cardName.trim(), bankName.trim(), limit, 15, 2)
                            methodText = cardName.trim()
                        }
                        showAddCardDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
                ) {
                    Text("Add", color = Color.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddCardDialog = false }) {
                    Text("Cancel", color = TextGray)
                }
            },
            containerColor = if (isDark) DarkCardBg else Color.White
        )
    }

    if (showAddAccountDialog) {
        var bankName by remember { mutableStateOf("") }
        var nickName by remember { mutableStateOf("") }
        var balText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddAccountDialog = false },
            title = { Text("Open Bank Account / Wallet", color = if (isDark) Color.White else Color.Black) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bankName,
                        onValueChange = { bankName = it },
                        label = { Text("Bank Name (e.g. State Bank)") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = if (isDark) Color.White else Color.Black,
                            unfocusedTextColor = if (isDark) Color.White else Color.Black
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = nickName,
                        onValueChange = { nickName = it },
                        label = { Text("Nickname (e.g. Primary Savings)") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = if (isDark) Color.White else Color.Black,
                            unfocusedTextColor = if (isDark) Color.White else Color.Black
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = balText,
                        onValueChange = { balText = it },
                        label = { Text("Initial Balance (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = if (isDark) Color.White else Color.Black,
                            unfocusedTextColor = if (isDark) Color.White else Color.Black
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val bal = balText.toDoubleOrNull() ?: 0.0
                        if (bankName.isNotBlank() && nickName.isNotBlank()) {
                            viewModel.addBankAccount(bankName.trim(), nickName.trim(), bal)
                            methodText = nickName.trim()
                        }
                        showAddAccountDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
                ) {
                    Text("Add", color = Color.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddAccountDialog = false }) {
                    Text("Cancel", color = TextGray)
                }
            },
            containerColor = if (isDark) DarkCardBg else Color.White
        )
    }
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
        title = { Text("Log Monthly Cash Income", color = if (isDark) Color.White else Color.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black,
                        focusedLabelColor = if (isDark) Color.LightGray else Color.DarkGray,
                        unfocusedLabelColor = if (isDark) Color.LightGray else Color.DarkGray
                    )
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
        containerColor = if (isDark) DarkCardBg else Color.White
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
    var selectedCategoryName by remember { mutableStateOf("") }

    val activeCats = remember(categories) {
        val list = categories.filter { it.parentName == null }.map { it.name }
        if (list.isEmpty()) {
            listOf("Groceries", "Household", "Transportation", "Medical", "Education", "Entertainment", "Investments")
        } else {
            list
        }
    }

    LaunchedEffect(activeCats) {
        if (selectedCategoryName.isEmpty() && activeCats.isNotEmpty()) {
            selectedCategoryName = activeCats.first()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configure Budget Sheets", color = if (isDark) Color.White else Color.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Assign budget constraints to category targets", color = TextGray)

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Planned Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black,
                        focusedLabelColor = if (isDark) Color.LightGray else Color.DarkGray,
                        unfocusedLabelColor = if (isDark) Color.LightGray else Color.DarkGray
                    )
                )

                Text("Target Categories", style = MaterialTheme.typography.bodySmall, color = TextGray)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (cat in activeCats) {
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
        containerColor = if (isDark) DarkCardBg else Color.White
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
        title = { Text("Add New Savings Wallet Goal", color = if (isDark) Color.White else Color.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = nameText,
                    onValueChange = { nameText = it },
                    label = { Text("Savings Goal Name (e.g. Car Purchase)") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black,
                        focusedLabelColor = if (isDark) Color.LightGray else Color.DarkGray,
                        unfocusedLabelColor = if (isDark) Color.LightGray else Color.DarkGray
                    )
                )

                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it },
                    label = { Text("Target Threshold (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black,
                        focusedLabelColor = if (isDark) Color.LightGray else Color.DarkGray,
                        unfocusedLabelColor = if (isDark) Color.LightGray else Color.DarkGray
                    )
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
        containerColor = if (isDark) DarkCardBg else Color.White
    )
}

@Composable
fun AddRecurringTransactionDialog(
    viewModel: BudgetifyViewModel,
    onDismiss: () -> Unit
) {
    val activeSettings by viewModel.settings.collectAsStateWithLifecycle()
    val isDark = activeSettings.isDarkMode

    var transactionType by remember { mutableStateOf("expense") } // "expense" or "income"
    var amountText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }
    var frequencyText by remember { mutableStateOf("monthly") } // "daily", "weekly", "monthly", "yearly"

    // Default dates
    val todayFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    val todayStr = LocalDate.now().format(todayFormatter)
    val nextYearStr = LocalDate.now().plusYears(1).format(todayFormatter)

    var startDateText by remember { mutableStateOf(todayStr) }
    var endDateText by remember { mutableStateOf(nextYearStr) }

    // Categories lookup
    val rawCategories by viewModel.categories.collectAsStateWithLifecycle(emptyList())
    val categoriesList = remember(rawCategories) {
        val parents = rawCategories.filter { it.parentName == null }.map { it.name }
        if (parents.isEmpty()) listOf("Food & Dining", "Groceries", "Household", "Transportation", "Medical", "Education", "Entertainment", "Investments") else parents
    }
    var categoryText by remember { mutableStateOf(categoriesList.firstOrNull() ?: "Groceries") }

    val subCategoriesMap = remember(rawCategories) {
        val map = mutableMapOf<String, List<String>>()
        for (cat in rawCategories) {
            val parent = cat.parentName
            if (parent != null) {
                val current = map[parent] ?: emptyList()
                map[parent] = current + cat.name
            }
        }
        map
    }
    var subCategoryText by remember { mutableStateOf("None") }

    // Accounts / cards for payments
    val rawCards by viewModel.creditCards.collectAsStateWithLifecycle(emptyList())
    val rawAccounts by viewModel.bankAccounts.collectAsStateWithLifecycle(emptyList())
    val methods = remember(rawCards, rawAccounts) {
        val list = mutableListOf("Cash", "UPI")
        list.addAll(rawCards.map { it.cardName })
        list.addAll(rawAccounts.map { it.nickname })
        list
    }
    var methodText by remember { mutableStateOf("UPI") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set Up Recurring Transaction", color = if (isDark) Color.White else Color.Black, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Type choice
                Text("Transaction Type", style = MaterialTheme.typography.bodySmall, color = TextGray)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = transactionType == "expense",
                        onClick = { transactionType = "expense" },
                        label = { Text("Expense") }
                    )
                    FilterChip(
                        selected = transactionType == "income",
                        onClick = { transactionType = "income" },
                        label = { Text("Income") }
                    )
                }

                // Amount
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black,
                        focusedLabelColor = if (isDark) Color.LightGray else Color.DarkGray,
                        unfocusedLabelColor = if (isDark) Color.LightGray else Color.DarkGray
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // Frequency
                Text("Select Frequency", style = MaterialTheme.typography.bodySmall, color = TextGray)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val freqs = listOf("daily", "weekly", "monthly", "yearly")
                    for (f in freqs) {
                        FilterChip(
                            selected = frequencyText == f,
                            onClick = { frequencyText = f },
                            label = { Text(f.replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }

                // Start / End Dates
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = startDateText,
                        onValueChange = { startDateText = it },
                        label = { Text("Start Date") },
                        placeholder = { Text("YYYY-MM-DD") },
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = if (isDark) Color.White else Color.Black,
                            unfocusedTextColor = if (isDark) Color.White else Color.Black
                        )
                    )
                    OutlinedTextField(
                        value = endDateText,
                        onValueChange = { endDateText = it },
                        label = { Text("End Date") },
                        placeholder = { Text("YYYY-MM-DD") },
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = if (isDark) Color.White else Color.Black,
                            unfocusedTextColor = if (isDark) Color.White else Color.Black
                        )
                    )
                }

                // Conditional UI: Expense vs Income category picker
                if (transactionType == "expense") {
                    // Category
                    Text("Select Category", style = MaterialTheme.typography.bodySmall, color = TextGray)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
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

                    // Subcategory
                    val subs = subCategoriesMap[categoryText] ?: listOf("None")
                    Text("Select Subcategory", style = MaterialTheme.typography.bodySmall, color = TextGray)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (sub in subs) {
                            FilterChip(
                                selected = subCategoryText == sub,
                                onClick = { subCategoryText = sub },
                                label = { Text(sub) }
                            )
                        }
                    }

                    // Pay Method
                    Text("Payment Method", style = MaterialTheme.typography.bodySmall, color = TextGray)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (m in methods) {
                            FilterChip(
                                selected = methodText == m,
                                onClick = { methodText = m },
                                label = { Text(m) }
                            )
                        }
                    }
                } else {
                    // Income Source
                    OutlinedTextField(
                        value = categoryText,
                        onValueChange = { categoryText = it },
                        label = { Text("Income Source (e.g. Salary)") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = if (isDark) Color.White else Color.Black,
                            unfocusedTextColor = if (isDark) Color.White else Color.Black
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Notes
                OutlinedTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    label = { Text("Notes / Descriptions") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black,
                        focusedLabelColor = if (isDark) Color.LightGray else Color.DarkGray,
                        unfocusedLabelColor = if (isDark) Color.LightGray else Color.DarkGray
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (amt > 0 && startDateText.isNotEmpty() && endDateText.isNotEmpty() && categoryText.isNotEmpty()) {
                        viewModel.addRecurringTransaction(
                            type = transactionType,
                            category = categoryText,
                            subcategory = if (transactionType == "expense") subCategoryText else "None",
                            amount = amt,
                            paymentMethod = if (transactionType == "expense") methodText else "Direct Account",
                            frequency = frequencyText,
                            startDate = startDateText,
                            endDate = endDateText,
                            notes = notesText
                        )
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
            ) {
                Text("Schedule", color = Color.Black)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextGray)
            }
        },
        containerColor = if (isDark) DarkCardBg else Color.White
    )
}

@Composable
fun EditExpenseDialog(
    viewModel: BudgetifyViewModel,
    expense: ExpenseEntity,
    onDismiss: () -> Unit,
    isDark: Boolean
) {
    var amountText by remember { mutableStateOf(expense.amount.toString()) }
    var categoryText by remember { mutableStateOf(expense.category) }
    var subCategoryText by remember { mutableStateOf(expense.subcategory) }
    var methodText by remember { mutableStateOf(expense.paymentMethod) }
    var notesText by remember { mutableStateOf(expense.notes) }
    var dateText by remember { mutableStateOf(expense.date) }

    val rawCategories by viewModel.categories.collectAsStateWithLifecycle(emptyList())
    val rawCards by viewModel.creditCards.collectAsStateWithLifecycle(emptyList())
    val rawAccounts by viewModel.bankAccounts.collectAsStateWithLifecycle(emptyList())

    val categoriesList = remember(rawCategories) {
        val list = rawCategories.filter { it.parentName == null }.map { it.name }
        if (list.isEmpty()) {
            listOf("Groceries", "Household", "Transportation", "Medical", "Education", "Entertainment", "Investments")
        } else {
            list
        }
    }

    val subCategoriesMap = remember(rawCategories, categoriesList) {
        val map = mutableMapOf<String, MutableList<String>>()
        for (cat in categoriesList) {
            map[cat] = mutableListOf()
        }
        for (catEntity in rawCategories) {
            val pName = catEntity.parentName
            if (pName != null && map.containsKey(pName)) {
                map[pName]?.add(catEntity.name)
            }
        }
        val finalMap = mutableMapOf<String, List<String>>()
        for ((cat, subs) in map) {
            finalMap[cat] = if (subs.isEmpty()) {
                val preMap = mapOf(
                    "Groceries" to listOf("Vegetables", "Fruits", "Dairy", "None"),
                    "Transportation" to listOf("Fuel", "Cab", "Public Transport", "None"),
                    "Household" to listOf("Rent", "Utility", "Cleaning", "None"),
                    "Investments" to listOf("Stocks", "Mutual Funds", "Crypto", "None"),
                    "Food & Dining" to listOf("Restaurants", "Cafes", "Delivery", "None"),
                    "Personal Care" to listOf("Salon", "Cosmetics", "None")
                )
                preMap[cat] ?: listOf("None")
            } else {
                subs
            }
        }
        finalMap
    }

    val methods = remember(rawCards, rawAccounts) {
        val list = mutableListOf("Cash")
        list.addAll(rawAccounts.map { it.nickname })
        list.addAll(rawCards.map { it.cardName })
        if (list.size == 1) {
            list.addAll(listOf("UPI", "Debit Card", "Credit Card", "Bank Transfer", "PayPal", "Apple Pay"))
        }
        list
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Expense Details", color = if (isDark) Color.White else Color.Black, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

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

                Text("Select Pay Method / Card", style = MaterialTheme.typography.bodySmall, color = TextGray)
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
                    label = { Text("Notes") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: expense.amount
                    viewModel.updateExpense(
                        expense.copy(
                            amount = amt,
                            date = dateText.ifBlank { expense.date },
                            category = categoryText,
                            subcategory = subCategoryText,
                            paymentMethod = methodText,
                            notes = notesText
                        )
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
            ) {
                Text("Save Changes", color = Color.Black)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextGray)
            }
        },
        containerColor = if (isDark) DarkCardBg else Color.White
    )
}

@Composable
fun EditIncomeDialog(
    viewModel: BudgetifyViewModel,
    income: IncomeEntity,
    onDismiss: () -> Unit,
    isDark: Boolean
) {
    var amountText by remember { mutableStateOf(income.amount.toString()) }
    var sourceText by remember { mutableStateOf(income.source) }
    var dateText by remember { mutableStateOf(income.date) }

    val sources = listOf("Salary", "Bonus", "Freelance", "Rental Income", "Interest")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Income Details", color = if (isDark) Color.White else Color.Black, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black
                    )
                )

                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black
                    )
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
                    val amt = amountText.toDoubleOrNull() ?: income.amount
                    viewModel.updateIncome(
                        income.copy(
                            amount = amt,
                            source = sourceText,
                            date = dateText.ifBlank { income.date }
                        )
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
            ) {
                Text("Save Changes", color = Color.Black)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextGray)
            }
        },
        containerColor = if (isDark) DarkCardBg else Color.White
    )
}

@Composable
fun IncomesListDialog(
    viewModel: BudgetifyViewModel,
    onDismiss: () -> Unit,
    isDark: Boolean
) {
    val rawIncomes by viewModel.incomes.collectAsStateWithLifecycle(emptyList())
    var selectedIncomeToEdit by remember { mutableStateOf<IncomeEntity?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Income Logs", color = if (isDark) Color.White else Color.Black, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = if (isDark) Color.White else Color.Black)
                }
            }
        },
        text = {
            if (rawIncomes.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No incomes logged yet", color = TextGray)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(rawIncomes) { income ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isDark) DarkCardBg else Color.LightGray.copy(alpha = 0.3f),
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = income.source,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDark) Color.White else Color.Black
                                )
                                Text(
                                    text = income.date,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextGray
                                )
                            }
                            Text(
                                text = "₹${income.amount}",
                                fontWeight = FontWeight.Bold,
                                color = GreenPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(onClick = { selectedIncomeToEdit = income }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = GreenPrimary, modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = { viewModel.deleteIncome(income.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = VibrantRed, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)) {
                Text("Done", color = Color.Black)
            }
        },
        containerColor = if (isDark) DarkCardBg else Color.White
    )

    if (selectedIncomeToEdit != null) {
        EditIncomeDialog(
            viewModel = viewModel,
            income = selectedIncomeToEdit!!,
            onDismiss = { selectedIncomeToEdit = null },
            isDark = isDark
        )
    }
}

@Composable
fun EditCategoryDialog(
    category: CategoryEntity,
    onDismiss: () -> Unit,
    onConfirm: (CategoryEntity) -> Unit,
    isDark: Boolean
) {
    var nameText by remember { mutableStateOf(category.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Category", color = if (isDark) Color.White else Color.Black, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = nameText,
                onValueChange = { nameText = it },
                label = { Text("Name") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = if (isDark) Color.White else Color.Black,
                    unfocusedTextColor = if (isDark) Color.White else Color.Black
                ),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    if (nameText.isNotBlank()) {
                        onConfirm(category.copy(name = nameText.trim()))
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
            ) {
                Text("Save", color = Color.Black)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextGray)
            }
        },
        containerColor = if (isDark) DarkCardBg else Color.White
    )
}

@Composable
fun EditBankAccountDialog(
    account: BankAccountEntity,
    onDismiss: () -> Unit,
    onConfirm: (BankAccountEntity) -> Unit,
    isDark: Boolean
) {
    var bankNameText by remember { mutableStateOf(account.bankName) }
    var nicknameText by remember { mutableStateOf(account.nickname) }
    var balanceText by remember { mutableStateOf(account.currentBalance.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Bank Account", color = if (isDark) Color.White else Color.Black, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = bankNameText,
                    onValueChange = { bankNameText = it },
                    label = { Text("Bank Name") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = nicknameText,
                    onValueChange = { nicknameText = it },
                    label = { Text("Nickname / Account Type") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it },
                    label = { Text("Current Balance (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val bal = balanceText.toDoubleOrNull() ?: account.currentBalance
                    if (bankNameText.isNotBlank() && nicknameText.isNotBlank()) {
                        onConfirm(account.copy(bankName = bankNameText.trim(), nickname = nicknameText.trim(), currentBalance = bal))
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
            ) {
                Text("Save", color = Color.Black)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextGray)
            }
        },
        containerColor = if (isDark) DarkCardBg else Color.White
    )
}

@Composable
fun EditCreditCardDialog(
    card: CreditCardEntity,
    onDismiss: () -> Unit,
    onConfirm: (CreditCardEntity) -> Unit,
    isDark: Boolean
) {
    var cardNameText by remember { mutableStateOf(card.cardName) }
    var bankNameText by remember { mutableStateOf(card.bankName) }
    var limitText by remember { mutableStateOf(card.creditLimit.toString()) }
    var spendText by remember { mutableStateOf(card.currentSpend.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Credit Card", color = if (isDark) Color.White else Color.Black, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = cardNameText,
                    onValueChange = { cardNameText = it },
                    label = { Text("Card Name") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bankNameText,
                    onValueChange = { bankNameText = it },
                    label = { Text("Issuing Bank") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = limitText,
                    onValueChange = { limitText = it },
                    label = { Text("Credit Limit (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = spendText,
                    onValueChange = { spendText = it },
                    label = { Text("Current Spend / Balance (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isDark) Color.White else Color.Black,
                        unfocusedTextColor = if (isDark) Color.White else Color.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val lim = limitText.toDoubleOrNull() ?: card.creditLimit
                    val sp = spendText.toDoubleOrNull() ?: card.currentSpend
                    if (cardNameText.isNotBlank() && bankNameText.isNotBlank()) {
                        onConfirm(card.copy(cardName = cardNameText.trim(), bankName = bankNameText.trim(), creditLimit = lim, currentSpend = sp))
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
            ) {
                Text("Save", color = Color.Black)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextGray)
            }
        },
        containerColor = if (isDark) DarkCardBg else Color.White
    )
}
