package com.tailscale.ipn.wear

import android.content.Context
import androidx.wear.tiles.TileService

internal data class DeviceSnapshot(val devices: List<MonitorDevice>, val updated: Long, val error: String? = null)

internal class MonitorRepository(context: Context) {
  private val context = context.applicationContext
  private val prefs = context.getSharedPreferences("monitor_snapshot", 0)
  private val client = MonitorClient(context)
  private var lastJson: String? = null
  private var lastDevices: List<MonitorDevice> = emptyList()

  fun cached(): DeviceSnapshot = runCatching {
    val json = prefs.getString("json", "{\"devices\":[]}")!!
    if (json != lastJson) {
      lastDevices = parseMonitorDevices(json)
      lastJson = json
    }
    DeviceSnapshot(lastDevices, prefs.getLong("updated", 0), prefs.getString("error", null))
  }.getOrDefault(DeviceSnapshot(emptyList(), 0))

  fun refresh(force: Boolean = false): DeviceSnapshot = synchronized(lock) {
    val cached = cached()
    if (!force && System.currentTimeMillis() - prefs.getLong("attempted", 0) < 55_000) return@synchronized cached
    prefs.edit().putLong("attempted", System.currentTimeMillis()).apply()
    try {
      val credential = client.credential() ?: return@synchronized DeviceSnapshot(emptyList(), 0, "Connect your account in Tailmonitor.")
      val json = client.devicesJson(credential)
      val devices = parseMonitorDevices(json)
      lastJson = json
      lastDevices = devices
      val time = System.currentTimeMillis()
      val accepted = synchronized(AccountState.lock) {
        if (client.credential() != credential) false else {
          prefs.edit().putString("json", json).putLong("updated", time).remove("error").commit()
          OfflineAlerts.compare(context, cached, devices)
          runCatching { TileService.getUpdater(context).requestUpdate(DevicesTileService::class.java) }
          true
        }
      }
      if (!accepted) return@synchronized cached()
      DeviceSnapshot(devices, time)
    } catch (failure: Exception) {
      val message = if (failure is IllegalStateException) failure.message ?: "Connection failed."
        else "Can't reach Tailscale. Showing the last saved result."
      prefs.edit().putString("error", message).commit()
      cached.copy(error = message)
    }
  }

  companion object { private val lock = Any() }
}
