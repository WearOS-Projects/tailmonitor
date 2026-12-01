package com.tailscale.ipn.wear

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import com.tailscale.ipn.wear.ui.MonitorApp

class MonitorActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContent {
      MaterialTheme(colorScheme = darkColorScheme()) {
        androidx.wear.compose.material.MaterialTheme { MonitorApp() }
      }
    }
  }
}
