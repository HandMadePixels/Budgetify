package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.example.ui.BudgetifyApp
import com.example.ui.BudgetifyViewModel
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    
    // Construct the central view model tracking financial models
    val viewModel = ViewModelProvider(this)[BudgetifyViewModel::class.java]

    setContent {
      MyApplicationTheme {
        BudgetifyApp(
          viewModel = viewModel,
          onScreenshotProtectionChanged = { enabled ->
            setScreenshotProtection(enabled)
          }
        )
      }
    }
  }

  // Adjust Secure window permissions flag to disable screenshoots and records where requested
  private fun setScreenshotProtection(enabled: Boolean) {
    if (enabled) {
      window.setFlags(
        WindowManager.LayoutParams.FLAG_SECURE,
        WindowManager.LayoutParams.FLAG_SECURE
      )
    } else {
      window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
  }
}
