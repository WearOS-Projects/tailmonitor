package com.tailscale.ipn.wear

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

/** A separate, read-only API transport; never initializes the VPN/native engine. */
internal class MonitorClient(private val context: Context,
    private val openConnection: (String) -> HttpURLConnection = { URL(it).openConnection() as HttpURLConnection }) {
  private val prefs = context.getSharedPreferences("monitor_credentials", Context.MODE_PRIVATE)
  private val alias = "tailware_monitor_credential_v1"
  private var accessToken: String? = null
  private var accessTokenUntil = 0L
  private var accessTokenFor: String? = null

  private fun key(): SecretKey {
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (store.getKey(alias, null) as? SecretKey)?.let { return it }
    return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
      init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
          .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
          .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
    }.generateKey()
  }

  fun credential(): String? {
    val stored = prefs.getString("credential", null) ?: return null
    val parts = stored.split(":", limit = 2)
    require(parts.size == 2) { "Saved credential cannot be read. Enter it again." }
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)))
    return String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
  }

  fun saveCredential(value: String) = synchronized(AccountState.lock) {
    val trimmed = value.trim()
    require(trimmed.isNotEmpty() && !trimmed.startsWith("tskey-auth-")) {
      "Use an API access token, not a device auth key."
    }
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key())
    val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
    val encrypted = Base64.encodeToString(cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    check(prefs.edit().putString("credential", "$iv:$encrypted").commit()) { "Could not save credential." }
    accessToken = null
    context.getSharedPreferences("monitor_snapshot", 0).edit().clear().commit()
  }

  fun saveOAuth(clientId: String, clientSecret: String) {
    saveCredential(oauthCredential(clientId, clientSecret))
  }

  fun loginMethod(): String = if (credential()?.startsWith("{") == true) "Auto-renewing OAuth" else "API access token"

  fun forgetCredential() = synchronized(AccountState.lock) {
    check(prefs.edit().clear().commit()) { "Could not remove credential." }
    KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
    context.getSharedPreferences("monitor_snapshot", 0).edit().clear().commit()
    accessToken = null
    runCatching { androidx.wear.tiles.TileService.getUpdater(context).requestUpdate(DevicesTileService::class.java) }
  }

  @Synchronized private fun bearer(credential: String, force: Boolean = false): String {
    if (!credential.startsWith("{")) return credential
    if (!force && accessTokenFor == credential && System.currentTimeMillis() < accessTokenUntil) return accessToken!!
    val config = JSONObject(credential)
    fun encode(value: String) = URLEncoder.encode(value, "UTF-8")
    val body = "grant_type=client_credentials&client_id=${encode(config.getString("clientId"))}&client_secret=${encode(config.getString("clientSecret"))}&scope=devices%3Acore%3Aread"
    val c = openConnection("https://api.tailscale.com/api/v2/oauth/token")
    try {
      c.requestMethod = "POST"; c.instanceFollowRedirects = false
      c.connectTimeout = 15000; c.readTimeout = 20000; c.doOutput = true
      c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
      c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
      check(c.responseCode == 200) { "OAuth sign-in failed. Check the client ID, secret and device read permission." }
      val response = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
      val token = response.getString("access_token")
      require(token.isNotBlank()) { "OAuth returned an empty access token." }
      accessToken = token; accessTokenFor = credential
      accessTokenUntil = System.currentTimeMillis() + (response.optLong("expires_in", 3600).coerceAtLeast(120) - 60) * 1000
      return token
    } finally { c.disconnect() }
  }

  fun devices(credential: String): List<MonitorDevice> = parseMonitorDevices(devicesJson(credential))

  fun devicesJson(credential: String, retry: Boolean = true): String {
    val token = bearer(credential)
    val connection = openConnection("https://api.tailscale.com/api/v2/tailnet/-/devices?fields=all")
    try {
      connection.instanceFollowRedirects = false
      connection.requestMethod = "GET"
      connection.connectTimeout = 15000
      connection.readTimeout = 20000
      connection.setRequestProperty("Authorization", "Bearer $token")
      connection.setRequestProperty("Accept", "application/json")
      connection.setRequestProperty("User-Agent", "Tailmonitor/0.2")
      if (connection.responseCode == 401 && retry && credential.startsWith("{")) {
        bearer(credential, force = true)
        return devicesJson(credential, retry = false)
      }
      when (connection.responseCode) {
        200 -> Unit
        401, 403 -> error("Credential rejected or expired. Device-read access is required.")
        429 -> error("Tailscale rate limit reached. Wait before refreshing.")
        else -> error("Tailscale API unavailable (HTTP ${connection.responseCode}).")
      }
      val text = connection.inputStream.bufferedReader().use { it.readText() }
      return text
    } finally {
      connection.disconnect()
    }
  }
}

internal object AccountState { val lock = Any() }

internal fun oauthCredential(clientId: String, clientSecret: String): String {
  require(clientId.trim().isNotEmpty() && clientSecret.trim().startsWith("tskey-client-")) {
    "Enter a Tailscale OAuth client ID and client secret."
  }
  return JSONObject().put("clientId", clientId.trim()).put("clientSecret", clientSecret.trim()).toString()
}

internal data class MonitorDevice(
    val id: String,
    val name: String,
    val hostname: String,
    val os: String,
    val addresses: List<String>,
    val online: Boolean?,
    val lastSeen: String,
    val authorized: Boolean,
    val expires: String,
    val keyExpiryDisabled: Boolean,
    val version: String,
    val tags: List<String>,
)

internal fun parseMonitorDevices(text: String): List<MonitorDevice> {
  val entries = JSONObject(text).getJSONArray("devices")
  return (0 until entries.length()).map { index ->
    val d = entries.getJSONObject(index)
    fun string(field: String): String = if (d.isNull(field)) "" else d.optString(field)
    fun strings(field: String): List<String> = d.optJSONArray(field)?.let { a ->
      (0 until a.length()).map { a.getString(it) }
    } ?: emptyList()
    MonitorDevice(
        id = d.getString("id"),
        name = string("name").ifBlank { string("hostname").ifBlank { "Unnamed device" } },
        hostname = string("hostname"),
        os = string("os").ifBlank { "Unknown" },
        addresses = strings("addresses"),
        online = if (d.has("connectedToControl") && !d.isNull("connectedToControl"))
          d.getBoolean("connectedToControl") else null,
        lastSeen = string("lastSeen"),
        authorized = d.optBoolean("authorized"),
        expires = string("expires"),
        keyExpiryDisabled = d.optBoolean("keyExpiryDisabled"),
        version = string("clientVersion"),
        tags = strings("tags"),
    )
  }.sortedWith(compareByDescending<MonitorDevice> { it.online == true }.thenBy { it.name.lowercase() })
}
