package com.tailscale.ipn.wear

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.*
import java.util.concurrent.TimeUnit

internal object OfflineAlerts {
  fun enabled(context: Context) = context.getSharedPreferences("monitor_options", 0).getBoolean("alerts", false)
  fun setEnabled(context: Context, enabled: Boolean) {
    context.getSharedPreferences("monitor_options", 0).edit().putBoolean("alerts", enabled).apply()
    val work = WorkManager.getInstance(context)
    if (enabled) {
      val request = PeriodicWorkRequestBuilder<MonitorWorker>(15, TimeUnit.MINUTES)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
      work.enqueueUniquePeriodicWork("tailmonitor-alerts", ExistingPeriodicWorkPolicy.KEEP, request)
    } else work.cancelUniqueWork("tailmonitor-alerts")
  }
  fun compare(context: Context, old: DeviceSnapshot, devices: List<MonitorDevice>) {
    if (!enabled(context) || old.updated == 0L) return
    if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
    val manager = context.getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(NotificationChannel("offline", "Device offline", NotificationManager.IMPORTANCE_DEFAULT))
    val offline = offlineTransitions(old.devices, devices)
    for (device in offline) {
      val intent = PendingIntent.getActivity(context, 0, Intent(context, MonitorActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
      manager.notify(device.id.hashCode(), NotificationCompat.Builder(context, "offline")
        .setSmallIcon(com.tailscale.ipn.wear.R.drawable.ic_notification)
        .setContentTitle("${device.hostname.ifBlank { device.name }} went offline")
        .setContentText("Reported by Tailscale. Tap to view your devices.")
        .setContentIntent(intent).setAutoCancel(true).build())
    }
  }
}

internal fun offlineTransitions(before: List<MonitorDevice>, after: List<MonitorDevice>): List<MonitorDevice> {
  val previous = before.associateBy { it.id }
  return after.filter { it.online == false && previous[it.id]?.online == true }
}

class MonitorWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
  override suspend fun doWork(): Result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    if (!OfflineAlerts.enabled(applicationContext)) return@withContext Result.success()
    val result = MonitorRepository(applicationContext).refresh()
    if (result.error == null) Result.success() else Result.retry()
  }
}
