package com.tailscale.ipn.wear

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class TileTest {
  @Test fun tileBuildsForEmptyAndPopulatedResultsWithMinuteFreshness() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val service = DevicesTileService()
    val populated = DeviceSnapshot(parseMonitorDevices("""{"devices":[{"id":"a","hostname":"server","connectedToControl":true}]}"""), System.currentTimeMillis())
    for (snapshot in listOf(DeviceSnapshot(emptyList(), 0), populated)) {
      val tile = service.buildTile(snapshot, context.packageName)
      assertEquals(60_000L, tile.freshnessIntervalMillis)
      assertNotNull(tile.tileTimeline)
    }
  }
}
