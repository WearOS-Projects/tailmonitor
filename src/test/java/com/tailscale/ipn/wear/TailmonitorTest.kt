package com.tailscale.ipn.wear

import android.content.Context
import android.content.SharedPreferences
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Socket
import java.net.URI
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test
import org.mockito.kotlin.*

class TailmonitorTest {
  @Test fun oauthIsRenewedOnUnauthorizedAndCachedBetweenReads() {
    val context = mock<Context>()
    whenever(context.getSharedPreferences(any(), any())).thenReturn(mock<SharedPreferences>())
    val bodies = mutableListOf<ByteArrayOutputStream>()
    var oauthCalls = 0
    var deviceCalls = 0
    val client = MonitorClient(context) { url ->
      val connection = mock<HttpURLConnection>()
      if (url.endsWith("/oauth/token")) {
        oauthCalls++
        val body = ByteArrayOutputStream(); bodies.add(body)
        whenever(connection.outputStream).thenReturn(body)
        whenever(connection.responseCode).thenReturn(200)
        whenever(connection.inputStream).thenAnswer { """{"access_token":"dummy-$oauthCalls","expires_in":3600}""".byteInputStream() }
      } else {
        deviceCalls++
        whenever(connection.responseCode).thenReturn(if (deviceCalls == 2) 401 else 200)
        whenever(connection.inputStream).thenAnswer { """{"devices":[]}""".byteInputStream() }
      }
      connection
    }
    val credential = oauthCredential("test-client-id", "tskey-client-test-only")
    assertTrue(client.devices(credential).isEmpty())
    assertTrue(client.devices(credential).isEmpty())
    assertTrue(client.devices(credential).isEmpty())
    assertEquals(2, oauthCalls)
    assertEquals(4, deviceCalls)
    assertTrue(bodies.all { it.toString("UTF-8").contains("scope=devices%3Acore%3Aread") })
  }

  @Test fun offlineAlertsOnlyReportObservedOnlineToOfflineTransitions() {
    val old = parseMonitorDevices("""{"devices":[{"id":"a","connectedToControl":true},{"id":"b","connectedToControl":false},{"id":"u"}]}""")
    val new = parseMonitorDevices("""{"devices":[{"id":"a","connectedToControl":false},{"id":"b","connectedToControl":false},{"id":"u","connectedToControl":false},{"id":"new","connectedToControl":false}]}""")
    assertEquals(listOf("a"), offlineTransitions(old, new).map { it.id })
    assertTrue(offlineTransitions(new, new).isEmpty())
  }

  @Test fun pairingRequiresSecretPathOriginAndSessionThenHandsOffOnce() {
    val accepted = CountDownLatch(1)
    var received = ""
    val server = PairingServer(onCredential = { received = it; accepted.countDown() }, address = InetAddress.getLoopbackAddress())
    server.start()
    try {
      val uri = URI(server.url)
      val host = "${uri.host}:${uri.port}"
      fun request(method: String, path: String = uri.path, body: String = "", origin: String? = null): String {
        return Socket(uri.host, uri.port).use { socket ->
          socket.soTimeout = 3000
          val data = "$method $path HTTP/1.1\r\nHost: $host\r\n" +
            (origin?.let { "Origin: $it\r\n" } ?: "") +
            "Content-Type: application/x-www-form-urlencoded\r\nContent-Length: ${body.toByteArray().size}\r\n\r\n$body"
          socket.getOutputStream().write(data.toByteArray())
          socket.getInputStream().bufferedReader().readText()
        }
      }
      assertTrue(request("GET", "/wrong").startsWith("HTTP/1.1 404"))
      assertTrue(request("GET", origin = "http://evil.invalid").startsWith("HTTP/1.1 403"))
      val page = request("GET")
      assertTrue(page.contains("Automatic login"))
      assertTrue(page.contains("Cache-Control: no-store"))
      val token = "tskey-api-test-only-not-real"
      val body = "session=${uri.path.drop(1)}&method=api&token=$token"
      assertTrue(request("POST", body = body, origin = "http://$host").contains("Check your watch"))
      assertTrue(accepted.await(2, TimeUnit.SECONDS))
      assertEquals(token, received)
    } finally { server.close() }
  }

  @Test fun formDecodesOAuthValuesWithoutLosingPlusSigns() {
    assertEquals("a+b=c", parsePairingForm("clientSecret=a%2Bb%3Dc")["clientSecret"])
  }
}
