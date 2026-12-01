package com.tailscale.ipn.wear

import java.io.BufferedInputStream
import java.net.*
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Temporary LAN-only credential handoff. Secret URL, POST only, confirm on watch. */
internal class PairingServer(
    private val onCredential: (String) -> Unit,
    private val onClosed: () -> Unit = {},
    address: InetAddress = wifiAddress(),
) : AutoCloseable {
  private val session = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
  private val server = ServerSocket(0, 4, address).apply { soTimeout = 1000 }
  private val worker = Executors.newSingleThreadExecutor()
  private val expiry = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(5)
  @Volatile private var closed = false
  val url = "http://${address.hostAddress}:${server.localPort}/$session"

  fun start() {
    worker.execute {
      try {
        while (!closed && System.currentTimeMillis() < expiry) {
          try { server.accept().use { handle(it) } } catch (_: SocketTimeoutException) { }
        }
      } catch (_: Exception) { } finally { close(); onClosed() }
    }
  }

  private fun handle(socket: Socket) {
    socket.soTimeout = 4000
    val input = BufferedInputStream(socket.getInputStream())
    fun line(): String {
      val out = StringBuilder()
      while (out.length < 4096) {
        val b = input.read()
        if (b == -1 || b == 10) return out.toString().trimEnd('\r')
        out.append(b.toChar())
      }
      error("Header too long")
    }
    try {
      val request = line().split(' ')
      val headers = mutableMapOf<String, String>()
      var count = 0
      while (true) {
        require(++count <= 40)
        val header = line()
        if (header.isEmpty()) break
        val parts = header.split(':', limit = 2)
        require(parts.size == 2)
        headers[parts[0].lowercase()] = parts[1].trim()
      }
      val host = "${server.inetAddress.hostAddress}:${server.localPort}"
      if (request.size != 3 || request[1] != "/$session" || headers["host"] != host) {
        respond(socket, 404, "Not found"); return
      }
      val origin = headers["origin"]
      if (origin != null && origin != "http://$host") { respond(socket, 403, "Origin rejected"); return }
      when (request[0]) {
        "GET" -> respond(socket, 200, page())
        "POST" -> {
          require(headers["content-type"]?.startsWith("application/x-www-form-urlencoded") == true)
          val size = headers["content-length"]?.toIntOrNull() ?: 0
          require(size in 1..8192)
          val bytes = ByteArray(size)
          var read = 0
          while (read < size) {
            val n = input.read(bytes, read, size - read)
            require(n > 0); read += n
          }
          val form = parsePairingForm(String(bytes, Charsets.UTF_8))
          require(form["session"] == session)
          val credential = if (form["method"] == "oauth") oauthCredential(form["clientId"].orEmpty(), form["clientSecret"].orEmpty())
            else form["token"].orEmpty().trim().also { require(it.startsWith("tskey-api-") && it.length in 20..512) }
          onCredential(credential)
          respond(socket, 200, "<html><meta name='viewport' content='width=device-width'><body style='background:#080d14;color:#dfffee;font:20px system-ui;padding:12%'><h1>Check your watch.</h1><p>Confirm the account on Tailmonitor to finish. You can close this tab.</p></body></html>")
          closed = true
        }
        else -> respond(socket, 405, "Method not allowed")
      }
    } catch (_: Exception) { runCatching { respond(socket, 400, "Unable to accept this request. Check your entries and try again.") } }
  }

  private fun respond(socket: Socket, status: Int, html: String) {
    val bytes = html.toByteArray(Charsets.UTF_8)
    val headers = "HTTP/1.1 $status Response\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\nContent-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'; base-uri 'none'\r\n\r\n"
    socket.getOutputStream().apply { write(headers.toByteArray(Charsets.US_ASCII)); write(bytes); flush() }
  }

  private fun page() = """<!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Connect Tailmonitor</title>
  <style>body{background:#080d14;color:#eaf4f5;font:16px system-ui;margin:0;padding:7vh 20px}main{max-width:480px;margin:auto}small{color:#94a8b4;line-height:1.7}h1{font-size:42px;letter-spacing:-2px}em{color:#71edc8;font-style:normal}form{background:#121e29;border:1px solid #223644;border-radius:24px;padding:24px;margin:24px 0}input{box-sizing:border-box;width:100%;padding:14px;border:1px solid #344a58;background:#080d14;color:white;border-radius:12px;margin:8px 0 20px;font:inherit}button{width:100%;border:0;border-radius:30px;background:#71edc8;color:#08251d;padding:16px;font-weight:700;font-size:16px}summary{cursor:pointer;font-weight:600}a{color:#71edc8}</style>
  <main><small>TAILMONITOR / CONNECT</small><h1>Your tailnet.<br><em>On your wrist.</em></h1><p>Send your login to the watch, then confirm there to save it in encrypted storage.</p><small>This temporary local page uses unencrypted HTTP. Use trusted Wi-Fi. The link expires in five minutes; no credentials are sent to a third-party server.</small>
  <form method="post" action="/$session" autocomplete="off"><input type="hidden" name="session" value="$session"><input type="hidden" name="method" value="oauth"><h2>Automatic login <em>Recommended</em></h2><p>Use your own OAuth client. Tailmonitor renews access tokens automatically.</p><small>Create an OAuth credential with only Devices / Core / Read access in <a href="https://console.tailscale.com/admin/settings/trust-credentials" target="_blank" rel="noreferrer">Tailscale settings</a>. Keep its client secret private.</small><p><label>Client ID<input name="clientId" required maxlength="512" spellcheck="false" autocapitalize="none"></label><label>Client secret<input type="password" name="clientSecret" required maxlength="512" autocomplete="new-password"></label><button>Send to watch</button></form>
  <details><summary>Use an API access token instead</summary><form method="post" action="/$session" autocomplete="off"><input type="hidden" name="session" value="$session"><input type="hidden" name="method" value="api"><p>API tokens expire and need replacing. Device auth keys won't work.</p><label>API access token<input type="password" name="token" required maxlength="512" autocomplete="new-password"></label><button>Send to watch</button></form></details><small>Close the pairing screen on your watch to stop accepting connections.</small></main></html>"""

  override fun close() {
    closed = true
    runCatching { server.close() }
    worker.shutdownNow()
  }

  companion object {
    fun wifiAddress(): InetAddress {
      val networks = NetworkInterface.getNetworkInterfaces().toList()
      return networks.filter { it.isUp && !it.isLoopback && (it.name.startsWith("wlan") || it.name.startsWith("wifi")) }
        .flatMap { it.inetAddresses.toList() }.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
        ?: error("Connect your watch to Wi-Fi first.")
    }
  }
}

internal fun parsePairingForm(body: String): Map<String, String> = body.split('&').associate {
  val p = it.split('=', limit = 2)
  URLDecoder.decode(p[0], "UTF-8") to URLDecoder.decode(p.getOrElse(1) { "" }, "UTF-8")
}
