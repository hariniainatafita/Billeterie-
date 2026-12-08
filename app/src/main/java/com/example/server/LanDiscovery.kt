package com.example.server

import android.util.Log
import com.example.data.TicketRepository
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class DiscoveredAdmin(
  val ip: String,
  val port: Int,
  val eventId: Long?,
  val eventName: String?,
  val loginId: String?,
)

object LanDiscovery {
  const val DISCOVERY_PORT = 8081
  private const val PROBE_MESSAGE = "BILLET_LAN_DISCOVER"

  suspend fun discoverAdmins(timeoutMs: Int = 1500): List<DiscoveredAdmin> =
    withContext(Dispatchers.IO) {
      val found = LinkedHashMap<String, DiscoveredAdmin>()
      var socket: DatagramSocket? = null
      try {
        socket =
          DatagramSocket().apply {
            broadcast = true
            soTimeout = 400
          }

        val probeBytes = PROBE_MESSAGE.toByteArray(StandardCharsets.UTF_8)
        val targets = collectBroadcastAddresses()

        for (target in targets) {
          try {
            val packet =
              DatagramPacket(probeBytes, probeBytes.size, target, DISCOVERY_PORT)
            socket.send(packet)
          } catch (_: Exception) {}
        }

        val deadline = System.currentTimeMillis() + timeoutMs
        val buffer = ByteArray(2048)
        while (System.currentTimeMillis() < deadline) {
          try {
            val responsePacket = DatagramPacket(buffer, buffer.size)
            socket.receive(responsePacket)
            val raw =
              String(responsePacket.data, 0, responsePacket.length, StandardCharsets.UTF_8)
            val json = JSONObject(raw)
            if (json.optString("service") == "BilletLAN") {
              val reportedIp =
                json.optString("ip", "").ifBlank {
                  responsePacket.address?.hostAddress.orEmpty()
                }
              if (reportedIp.isNotBlank()) {
                val eventId =
                  if (json.has("eventId") && !json.isNull("eventId")) {
                    json.optLong("eventId", -1L).takeIf { it > 0L }
                  } else {
                    null
                  }
                val eventName =
                  if (json.has("eventName") && !json.isNull("eventName")) {
                    json.optString("eventName", "").takeIf { it.isNotBlank() }
                  } else {
                    null
                  }
                val loginId =
                  if (json.has("loginId") && !json.isNull("loginId")) {
                    json.optString("loginId", "").takeIf { it.isNotBlank() }
                  } else {
                    null
                  }
                found[reportedIp] =
                  DiscoveredAdmin(
                    ip = reportedIp,
                    port = json.optInt("port", LanHttpServer.DEFAULT_PORT),
                    eventId = eventId,
                    eventName = eventName,
                    loginId = loginId,
                  )
              }
            }
          } catch (_: SocketTimeoutException) {
            // Continue jusqu'à l'échéance
          } catch (_: Exception) {}
        }
      } catch (e: Exception) {
        Log.w("LanDiscovery", "Discovery error: ${e.message}")
      } finally {
        try {
          socket?.close()
        } catch (_: Exception) {}
      }
      found.values.toList()
    }

  private fun collectBroadcastAddresses(): List<InetAddress> {
    val result = LinkedHashSet<InetAddress>()
    try {
      val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
      for (iface in interfaces) {
        if (!iface.isUp || iface.isLoopback) continue
        for (ifaceAddr in iface.interfaceAddresses) {
          ifaceAddr.broadcast?.let { result.add(it) }
        }
      }
    } catch (_: Exception) {}
    try {
      result.add(InetAddress.getByName("255.255.255.255"))
    } catch (_: Exception) {}
    return result.toList()
  }
}

class LanDiscoveryResponder(
  private val repository: TicketRepository,
  private val httpPort: Int = LanHttpServer.DEFAULT_PORT,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var socket: DatagramSocket? = null
  private var listenJob: Job? = null

  fun start() {
    if (listenJob?.isActive == true) return
    listenJob =
      scope.launch {
        try {
          val sock =
            DatagramSocket(null).apply {
              reuseAddress = true
              broadcast = true
              bind(InetSocketAddress(LanDiscovery.DISCOVERY_PORT))
            }
          socket = sock
          val buffer = ByteArray(1024)
          while (isActive && !sock.isClosed) {
            try {
              val packet = DatagramPacket(buffer, buffer.size)
              sock.receive(packet)
              val msg = String(packet.data, 0, packet.length, StandardCharsets.UTF_8).trim()
              if (msg == "BILLET_LAN_DISCOVER") {
                val activeEvent = repository.getActiveEventOnce() ?: continue
                val localIp = NetworkIpHelper.getLocalIpv4Address().orEmpty()
                val replyJson =
                  JSONObject()
                    .put("service", "BilletLAN")
                    .put("ip", localIp)
                    .put("port", httpPort)
                    .put("eventId", activeEvent.id)
                    .put("eventName", activeEvent.name)
                    .put("loginId", activeEvent.loginId)
                    .toString()
                val replyBytes = replyJson.toByteArray(StandardCharsets.UTF_8)
                val replyPacket =
                  DatagramPacket(
                    replyBytes,
                    replyBytes.size,
                    packet.address,
                    packet.port,
                  )
                sock.send(replyPacket)
              }
            } catch (_: Exception) {
              if (sock.isClosed) break
            }
          }
        } catch (_: Exception) {
          // Port UDP occupé ou indisponible
        }
      }
  }

  fun stop() {
    listenJob?.cancel()
    listenJob = null
    try {
      socket?.close()
    } catch (_: Exception) {}
    socket = null
  }

  fun release() {
    stop()
    scope.cancel()
  }
}
