package com.tailscale.ipn.wear

import android.content.Context
import org.junit.Assert.*
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class MonitorClientTest {
  @Test fun missingServiceSelectsMonitorWithoutPretendingToAuthorizeVpn() {
    val context = mock<Context>()
    whenever(context.getSystemService("vpn_management")).thenReturn(null)
    assertFalse(platformVpnAvailable(context))
    whenever(context.getSystemService("vpn_management")).thenThrow(IllegalStateException("missing service"))
    assertFalse(platformVpnAvailable(context))
  }

  @Test fun existingServicePreservesNativePath() {
    val context = mock<Context>()
    whenever(context.getSystemService("vpn_management")).thenReturn(Any())
    assertTrue(platformVpnAvailable(context))
  }

  @Test fun controlConnectionStatusIsIndependentOfLastSeenAndUnknownIsNotOffline() {
    val result = parseMonitorDevices("""{"devices":[
      {"id":"old","hostname":"old","lastSeen":"2026-11-15T00:00:00Z","connectedToControl":false},
      {"id":"unknown","hostname":"unknown"},
      {"id":"live","hostname":"live","connectedToControl":true,"lastSeen":null,"addresses":["100.64.0.1"]}
    ]}""")
    assertEquals("live", result.first().id)
    assertEquals(true, result.first().online)
    assertEquals("", result.first().lastSeen)
    assertEquals(false, result.first { it.id == "old" }.online)
    assertNull(result.first { it.id == "unknown" }.online)
    assertEquals(listOf("100.64.0.1"), result.first().addresses)
  }

  @Test fun emptyTailnetIsAValidResult() {
    assertTrue(parseMonitorDevices("""{"devices":[]}""").isEmpty())
  }
}
