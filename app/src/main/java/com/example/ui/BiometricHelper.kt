package com.example.ui

import androidx.biometric.BiometricPrompt
import androidx.biometric.BiometricManager
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

fun getBiometricStatus(activity: FragmentActivity): Int {
    val biometricManager = BiometricManager.from(activity)
    return biometricManager.canAuthenticate(
        BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    )
}

fun isBiometricHardwareAvailable(activity: FragmentActivity): Boolean {
    val status = getBiometricStatus(activity)
    return status != BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE && status != BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE
}

fun showBiometricPrompt(
    activity: FragmentActivity,
    title: String = "Secure Lock",
    subtitle: String = "Scan your fingerprint or FaceID to authenticate",
    onSuccess: () -> Unit,
    onFailure: (String) -> Unit
) {
    val executor = ContextCompat.getMainExecutor(activity)
    val biometricManager = BiometricManager.from(activity)
    
    val canAuthenticate = biometricManager.canAuthenticate(
        BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    )
    
    if (canAuthenticate != BiometricManager.BIOMETRIC_SUCCESS) {
        val errorMsg = when (canAuthenticate) {
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> "No biometric hardware detected on this device."
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> "Biometric hardware is currently unavailable."
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> "No biometrics are enrolled. Please configure them in system settings."
            else -> "Biometric security status is unavailable/unknown."
        }
        onFailure(errorMsg)
        return
    }

    val biometricPrompt = BiometricPrompt(activity, executor, object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            super.onAuthenticationError(errorCode, errString)
            onFailure(errString.toString())
        }

        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            super.onAuthenticationSucceeded(result)
            onSuccess()
        }

        override fun onAuthenticationFailed() {
            super.onAuthenticationFailed()
            onFailure("Authentication failed. Please check credentials.")
        }
    })

    val promptInfo = BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setSubtitle(subtitle)
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        .build()

    try {
        biometricPrompt.authenticate(promptInfo)
    } catch (e: Exception) {
        onFailure("Failed to initiate biometrics: ${e.message}")
    }
}
