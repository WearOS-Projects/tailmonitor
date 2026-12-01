package com.tailscale.ipn.wear.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.compose.foundation.lazy.items
import com.tailscale.ipn.wear.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.*

@Composable internal fun MonitorApp() {
  val context = LocalContext.current
  val client = remember { MonitorClient(context.applicationContext) }
  val repository = remember { MonitorRepository(context) }
  val initial = remember { runCatching { client.credential() } }
  var credential by remember { mutableStateOf(initial.getOrNull()) }
  var snapshot by remember { mutableStateOf(repository.cached()) }
  var input by remember { mutableStateOf("") }
  var selectedId by remember { mutableStateOf<String?>(null) }
  var settings by remember { mutableStateOf(false) }
  var addingAccount by remember { mutableStateOf(false) }
  var manual by remember { mutableStateOf(false) }
  var confirmForget by remember { mutableStateOf(false) }
  var onlineOnly by remember { mutableStateOf(false) }
  var busy by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf(if (initial.isFailure) "Saved login could not be read. Please reconnect." else null) }
  var pairing by remember { mutableStateOf<PairingServer?>(null) }
  var pending by remember { mutableStateOf<String?>(null) }
  var candidateDevices by remember { mutableStateOf<List<MonitorDevice>?>(null) }
  var candidateError by remember { mutableStateOf<String?>(null) }
  var alerts by remember { mutableStateOf(OfflineAlerts.enabled(context)) }
  val scope = rememberCoroutineScope()
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  val handler = remember { Handler(Looper.getMainLooper()) }
  val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    alerts = granted
    OfflineAlerts.setEnabled(context, granted)
    if (!granted) error = "Notifications are disabled. You can allow them in watch settings."
  }
  fun stopPairing() { pairing?.close(); pairing = null }
  fun startPairing() {
    error = null
    try {
      lateinit var server: PairingServer
      server = PairingServer(onCredential = { value -> handler.post {
        pending = value; candidateDevices = null; candidateError = null; stopPairing()
      } }, onClosed = { handler.post { if (pairing === server) pairing = null } })
      pairing = server; server.start()
    } catch (failure: Exception) { error = failure.message ?: "Connect your watch to Wi-Fi and try again." }
  }
  val sensitive = credential == null || addingAccount || pairing != null || pending != null
  DisposableEffect(sensitive) {
    val window = (context as? Activity)?.window
    if (sensitive) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    else window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    onDispose { }
  }
  DisposableEffect(pairing) {
    val window = (context as? Activity)?.window
    if (pairing != null) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
  }
  DisposableEffect(lifecycle) {
    val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) stopPairing() }
    lifecycle.addObserver(observer)
    onDispose { lifecycle.removeObserver(observer); stopPairing() }
  }
  LaunchedEffect(credential, lifecycle) {
    if (credential == null) return@LaunchedEffect
    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
      while (true) {
        val started = System.currentTimeMillis()
        busy = true
        try { snapshot = withContext(Dispatchers.IO) { repository.refresh() } }
        finally { busy = false }
        delay((60_000 - (System.currentTimeMillis() - started)).coerceAtLeast(1000))
      }
    }
  }
  LaunchedEffect(pending) {
    val candidate = pending ?: return@LaunchedEffect
    candidateDevices = null; candidateError = null
    try { candidateDevices = withContext(Dispatchers.IO) { client.devices(candidate) } }
    catch (cancelled: CancellationException) { throw cancelled }
    catch (failure: Exception) {
      candidateError = if (failure is IllegalStateException) failure.message else "Can't verify this account. Check your connection and login details."
    }
  }
  BackHandler(enabled = settings || selectedId != null || addingAccount || pairing != null || pending != null) {
    when {
      pending != null -> { pending = null; candidateDevices = null }
      pairing != null -> stopPairing()
      selectedId != null -> selectedId = null
      addingAccount -> { addingAccount = false; manual = false; input = "" }
      else -> { settings = false; confirmForget = false }
    }
  }

  if (pending != null) {
    TailwareListScreen("CONNECT ACCOUNT") {
      item { TailwareInfo("One last step", "Confirm this connection on your watch.") }
      if (candidateDevices == null && candidateError == null) item { TailwareInfo("Checking login", "Contacting Tailscale…") }
      candidateError?.let { item { TailwareInfo("Couldn't connect", it, valueColor = TailwarePalette.Warning) } }
      candidateDevices?.let { devices ->
        item { StatusHero(devices.count { it.online == true }, devices.size, "${devices.size} devices found", true) }
        item { TailwareChip("Connect this account", accent = true, onClick = {
          try {
            client.saveCredential(pending!!); credential = client.credential(); snapshot = repository.cached()
            pending = null; candidateDevices = null; addingAccount = false; settings = false; manual = false; error = null
          } catch (_: Exception) { candidateError = "Couldn't save this login securely. Please try again." }
        }) }
      }
      item { TailwareChip("Cancel", onClick = { pending = null; candidateDevices = null }) }
    }
    return
  }

  if (credential == null || addingAccount) {
    TailwareListScreen("TAILMONITOR") {
      item { StatusHero(0, 0, "Your tailnet. On your wrist.", false) }
      error?.let { item { TailwareInfo("Attention", it, valueColor = TailwarePalette.Warning) } }
      val server = pairing
      if (server != null) {
        item { TailwareInfo("Open on another device", server.url, mono = true) }
        item { TailwareInfo("Ready to pair", "Use the same trusted Wi-Fi. Keep this screen open. This link expires in 5 minutes.") }
        item { TailwareChip("Stop pairing", onClick = { stopPairing() }) }
      } else {
        item { TailwareChip("Connect from phone", secondary = "Or use a computer on the same Wi-Fi", accent = true, onClick = { startPairing() }) }
        item { TailwareInfo("Stay connected", "Choose OAuth in the browser for automatic login renewal. API access tokens are also supported.") }
        item { TailwareChip(if (manual) "Hide watch keyboard" else "Enter API key on watch", onClick = { manual = !manual }) }
      }
      if (manual && server == null) {
        item {
          OutlinedTextField(value = input, onValueChange = { input = it }, modifier = Modifier.fillMaxWidth(),
            label = { androidx.compose.material3.Text("API access token") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = TailwarePalette.Ice, unfocusedTextColor = TailwarePalette.Ice,
              focusedBorderColor = TailwarePalette.Signal, unfocusedBorderColor = TailwarePalette.Muted))
        }
        item { TailwareChip("Check and connect", enabled = input.isNotBlank(), accent = true, onClick = {
          if (!input.trim().startsWith("tskey-api-")) error = "Use an API access token, not a device auth key."
          else { pending = input.trim(); input = "" }
        }) }
      }
      if (credential != null) item { TailwareChip("Keep current account", onClick = { stopPairing(); addingAccount = false; input = ""; manual = false }) }
    }
    return
  }

  if (settings) {
    TailwareListScreen("PREFERENCES") {
      item { TailwareInfo("Connected with", client.loginMethod()) }
      item { TailwareChip("Change login", secondary = "Set up auto-renewing OAuth", accent = true, onClick = { addingAccount = true; error = null }) }
      item { TailwareChip(if (alerts) "Offline alerts · On" else "Offline alerts · Off", onClick = {
        if (!alerts && Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
          notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else { alerts = !alerts; OfflineAlerts.setEnabled(context, alerts) }
      }) }
      item { TailwareInfo("Alert timing", "Checks every minute while open. Background checks run about every 15 minutes and may be delayed by battery saving.") }
      item { TailwareInfo("Device tile", "Add Available devices from your watch's tile picker. Tap the tile to open Tailmonitor.") }
      item { TailwareInfo("Automatic updates", "Every minute while open. The tile requests minute updates; Wear OS controls the timing. Status comes from Tailscale, not a ping test.") }
      error?.let { item { TailwareInfo("Attention", it, valueColor = TailwarePalette.Warning) } }
      if (confirmForget) {
        item { TailwareInfo("Disconnect?", "This removes the saved login and device cache from this watch.") }
        item { TailwareChip("Yes, disconnect", danger = true, onClick = {
          scope.launch {
            try {
              withContext(Dispatchers.IO) { client.forgetCredential() }
              OfflineAlerts.setEnabled(context, false); alerts = false
              credential = null; snapshot = repository.cached(); settings = false; confirmForget = false; selectedId = null
            } catch (_: Exception) { error = "Couldn't remove the saved login. Please try again." }
          }
        }) }
        item { TailwareChip("Keep connected", onClick = { confirmForget = false }) }
      } else item { TailwareChip("Disconnect account", danger = true, onClick = { confirmForget = true }) }
      item { TailwareChip("Back to devices", onClick = { settings = false; confirmForget = false }) }
    }
    return
  }

  val selected = snapshot.devices.firstOrNull { it.id == selectedId }
  if (selected != null) {
    TailwareListScreen("DEVICE DETAILS") {
      item { DeviceCard(selected, onClick = { selectedId = null }) }
      if (snapshot.error != null || System.currentTimeMillis() - snapshot.updated > 120_000) item { TailwareInfo("Saved result", "This status may be out of date.", valueColor = TailwarePalette.Warning) }
      item { TailwareInfo("DNS name", selected.name) }
      items(selected.addresses) { TailwareInfo("Tailscale address", it, mono = true) }
      item { TailwareInfo("Operating system", selected.os) }
      if (selected.lastSeen.isNotBlank()) item { TailwareInfo("Last seen", displayTime(selected.lastSeen)) }
      item { TailwareInfo("Approved", if (selected.authorized) "Yes" else "No") }
      if (selected.version.isNotBlank()) item { TailwareInfo("Client version", selected.version) }
      if (selected.keyExpiryDisabled) item { TailwareInfo("Device key expiry", "Disabled") }
      else if (selected.expires.isNotBlank()) item { TailwareInfo("Device key expiry", displayTime(selected.expires)) }
      if (selected.tags.isNotEmpty()) item { TailwareInfo("Tags", selected.tags.joinToString("\n")) }
      item { TailwareChip("Back to devices", onClick = { selectedId = null }) }
    }
    return
  }

  TailwareListScreen("TAILMONITOR") {
    item { StatusHero(snapshot.devices.count { it.online == true }, snapshot.devices.size,
      if (busy) "Checking your tailnet…" else "Live device status", snapshot.updated > 0) }
    item { androidx.wear.compose.material.Text(
      if (snapshot.updated == 0L) "Waiting for first sync" else "Checked ${DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(snapshot.updated))} · Auto / 1 min",
      fontSize = 10.sp, color = TailwarePalette.Muted) }
    snapshot.error?.let { message -> item { TailwareInfo("Connection paused", message, valueColor = TailwarePalette.Warning) } }
    item { TailwareChip(if (onlineOnly) "Online devices" else "All devices", secondary = "Tap to switch", onClick = { onlineOnly = !onlineOnly }) }
    val visible = snapshot.devices.filter { !onlineOnly || it.online == true }
    if (visible.isEmpty() && !busy) item { TailwareInfo("Nothing here yet", if (onlineOnly) "No devices reported online." else "Your devices will appear after the first sync.") }
    items(visible, key = { it.id }) { device -> DeviceCard(device, onClick = { selectedId = device.id }) }
    item { TailwareChip("Preferences", onClick = { settings = true; error = null }) }
  }
}

internal fun statusLabel(online: Boolean?): String = when (online) { true -> "Online"; false -> "Offline"; null -> "Unknown" }
private fun displayTime(value: String): String = runCatching {
  DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault()).format(Instant.parse(value))
}.getOrDefault(value)
