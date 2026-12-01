package com.tailscale.ipn.wear

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Rule
import org.junit.Test

class DashboardRenderingTest {
  @get:Rule val compose = createEmptyComposeRule()

  @Test fun roundDashboardRendersAndHasNoManualRefreshButton() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    check(context.packageName.endsWith(".qa")) { "Use -Pqa to keep the real login untouched." }
    val client = MonitorClient(context)
    client.saveCredential("test-only-not-a-real-api-credential")
    val now = System.currentTimeMillis()
    context.getSharedPreferences("monitor_snapshot", 0).edit()
      .putString("json", """{"devices":[
        {"id":"a","hostname":"office-server","os":"linux","connectedToControl":true},
        {"id":"b","hostname":"my-laptop","os":"windows","connectedToControl":true},
        {"id":"c","hostname":"home-pc","os":"windows","connectedToControl":false}
      ]}""")
      .putLong("updated", now).putLong("attempted", now).commit()
    try {
      ActivityScenario.launch(MonitorActivity::class.java).use {
        compose.onNodeWithText("TAILMONITOR").assertExists()
        compose.onNodeWithText("ONLINE").assertExists()
        compose.onNodeWithText("Refresh").assertDoesNotExist()
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val dir = File(context.getExternalFilesDir(null), "validation").apply { mkdirs() }
        File(dir, "tailmonitor-dashboard.png").outputStream().use { stream -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream) }
      }
    } finally { client.forgetCredential() }
  }
}
