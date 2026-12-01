package com.tailscale.ipn.wear

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class CredentialStorageTest {
  @Test fun credentialIsEncryptedAndCanBeForgotten() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    check(context.packageName.endsWith(".qa")) { "Use -Pqa so storage tests cannot replace a real login." }
    val client = MonitorClient(context)
    val dummy = "test-only-not-a-real-api-credential"
    try {
      client.saveCredential(dummy)
      assertEquals(dummy, client.credential())
      val stored = context.getSharedPreferences("monitor_credentials", 0).getString("credential", "")!!
      assertFalse(stored.contains(dummy))
      client.forgetCredential()
      assertNull(client.credential())
      try {
        client.saveCredential("tskey-auth-test-only")
        fail("Device auth keys must be rejected")
      } catch (_: IllegalArgumentException) { }
    } finally {
      client.forgetCredential()
    }
  }
}
