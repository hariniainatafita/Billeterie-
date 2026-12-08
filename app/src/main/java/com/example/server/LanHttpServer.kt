package com.example.server

import com.example.data.TicketRepository
import com.example.model.ScanLogEntry
import com.example.model.ScanMode
import java.io.BufferedInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class LanHttpServer(
  private val repository: TicketRepository,
  val port: Int = DEFAULT_PORT,
) {
  companion object {
    const val DEFAULT_PORT = 8080
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var serverSocket: ServerSocket? = null
  private var acceptJob: Job? = null
  private val logIdGen = AtomicLong(1L)
  private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.FRANCE)

  private val _scanLogs = MutableSharedFlow<ScanLogEntry>(extraBufferCapacity = 64)
  val scanLogs: SharedFlow<ScanLogEntry> = _scanLogs.asSharedFlow()

  @Volatile var isRunning: Boolean = false
    private set

  fun start() {
    if (isRunning) return
    val socket =
      ServerSocket().apply {
        reuseAddress = true
        bind(InetSocketAddress(InetAddress.getByName("0.0.0.0"), port))
      }
    serverSocket = socket
    isRunning = true

    acceptJob =
      scope.launch {
        while (isActive && !socket.isClosed) {
          try {
            val client = socket.accept()
            launch { handleClient(client) }
          } catch (_: IOException) {
            break
          }
        }
      }
  }

  fun stop() {
    isRunning = false
    acceptJob?.cancel()
    acceptJob = null
    try {
      serverSocket?.close()
    } catch (_: IOException) {}
    serverSocket = null
  }

  fun release() {
    stop()
    scope.cancel()
  }

  private suspend fun handleClient(client: Socket) {
    client.use { socket ->
      socket.soTimeout = 6000
      val input = BufferedInputStream(socket.getInputStream())
      val request = readHttpRequest(input) ?: return

      when {
        request.method == "OPTIONS" -> {
          writeHttpResponse(socket, 204, "No Content", "")
        }
        request.method == "GET" && request.path == "/ping" -> {
          handlePingRequest(socket)
        }
        request.method == "POST" && request.path == "/scan" -> {
          handleScanRequest(socket, request.body)
        }
        request.method == "POST" && request.path == "/admin/takeover" -> {
          handleAdminTakeoverRequest(socket, request.body)
        }
        else -> {
          val json =
            JSONObject()
              .put("success", false)
              .put("message", "Route introuvable")
              .toString()
          writeHttpResponse(socket, 404, "Not Found", json)
        }
      }
    }
  }

  private suspend fun handlePingRequest(socket: Socket) {
    val activeEvent = repository.getActiveEventOnce()
    val json = JSONObject()
    if (activeEvent != null) {
      json
        .put("success", true)
        .put("message", "Connecté • Événement : ${activeEvent.name}")
        .put("eventId", activeEvent.id)
        .put("eventName", activeEvent.name)
    } else {
      json
        .put("success", false)
        .put("message", "Serveur en ligne, mais aucun événement actif créé")
        .put("eventId", JSONObject.NULL)
        .put("eventName", JSONObject.NULL)
    }
    writeHttpResponse(socket, 200, "OK", json.toString())
  }

  private suspend fun handleScanRequest(socket: Socket, rawBody: String) {
    try {
      val json = JSONObject(rawBody)
      val code = json.optString("code", "").trim()
      val modeStr = json.optString("mode", "").trim().uppercase(Locale.ROOT)
      val expectedEventId =
        if (json.has("expectedEventId") && !json.isNull("expectedEventId")) {
          json.optLong("expectedEventId", -1L).takeIf { it > 0L }
        } else {
          null
        }
      val expectedEventName =
        if (json.has("expectedEventName") && !json.isNull("expectedEventName")) {
          json.optString("expectedEventName", "").takeIf { it.isNotBlank() }
        } else {
          null
        }

      val mode =
        when (modeStr) {
          "CAISSE" -> ScanMode.CAISSE
          "VERIF_PAIEMENT" -> ScanMode.VERIF_PAIEMENT
          "ENTREE" -> ScanMode.ENTREE
          else -> null
        }

      if (code.isEmpty()) {
        val err =
          JSONObject().put("success", false).put("message", "Code billet vide").toString()
        writeHttpResponse(socket, 400, "Bad Request", err)
        return
      }

      if (mode == null) {
        val err =
          JSONObject()
            .put("success", false)
            .put("message", "Mode inconnu : $modeStr")
            .toString()
        writeHttpResponse(socket, 400, "Bad Request", err)
        return
      }

      val result = repository.processScan(code, mode, expectedEventId, expectedEventName)
      _scanLogs.tryEmit(
        ScanLogEntry(
          id = logIdGen.getAndIncrement(),
          code = code,
          mode = mode.apiValue,
          eventName = result.eventName ?: "Aucun",
          success = result.success,
          message = result.message,
          formattedTime = timeFormat.format(Date()),
        )
      )

      val body =
        JSONObject()
          .put("success", result.success)
          .put("message", result.message)
          .put("eventId", result.eventId ?: JSONObject.NULL)
          .put("eventName", result.eventName ?: JSONObject.NULL)
          .toString()
      writeHttpResponse(socket, 200, "OK", body)
    } catch (e: Exception) {
      val err =
        JSONObject()
          .put("success", false)
          .put("message", "Requête JSON invalide : ${e.message ?: "Erreur"}")
          .toString()
      writeHttpResponse(socket, 400, "Bad Request", err)
    }
  }

  private suspend fun handleAdminTakeoverRequest(socket: Socket, rawBody: String) {
    try {
      val json = JSONObject(rawBody)
      val loginId = json.optString("loginId", "").trim()
      val password = json.optString("password", "").trim()

      if (loginId.isEmpty() || password.isEmpty()) {
        val err =
          JSONObject()
            .put("success", false)
            .put("message", "Identifiant et mot de passe requis")
            .toString()
        writeHttpResponse(socket, 400, "Bad Request", err)
        return
      }

      val snapshot = repository.authenticateForTakeoverSnapshot(loginId, password)
      if (snapshot == null) {
        val err =
          JSONObject()
            .put("success", false)
            .put("message", "Identifiant ou mot de passe incorrect")
            .toString()
        writeHttpResponse(socket, 401, "Unauthorized", err)
        return
      }

      val eventJson =
        JSONObject()
          .put("name", snapshot.event.name)
          .put("loginId", snapshot.event.loginId)
          .put("passwordHash", snapshot.event.passwordHash)
          .put("createdAt", snapshot.event.createdAt)

      val ticketsArray = JSONArray()
      for (t in snapshot.tickets) {
        ticketsArray.put(
          JSONObject()
            .put("code", t.code)
            .put("paymentDate", t.paymentDate)
            .put("paymentTime", t.paymentTime)
            .put("createdAt", t.createdAt)
            .put("isUsedForEntry", t.isUsedForEntry)
            .put("entryDate", t.entryDate ?: JSONObject.NULL)
            .put("entryTime", t.entryTime ?: JSONObject.NULL)
        )
      }

      val responseJson =
        JSONObject()
          .put("success", true)
          .put("message", "Relève Admin synchronisée (${snapshot.tickets.size} billets)")
          .put("event", eventJson)
          .put("tickets", ticketsArray)
          .toString()

      writeHttpResponse(socket, 200, "OK", responseJson)
    } catch (e: Exception) {
      val err =
        JSONObject()
          .put("success", false)
          .put("message", "Erreur de synchronisation : ${e.message ?: "Inconnue"}")
          .toString()
      writeHttpResponse(socket, 400, "Bad Request", err)
    }
  }

  private data class HttpRequestData(
    val method: String,
    val path: String,
    val body: String,
  )

  private fun readHttpRequest(input: BufferedInputStream): HttpRequestData? {
    val headerBuffer = StringBuilder()
    var matchedEnd = false

    while (true) {
      val b = input.read()
      if (b == -1) break
      headerBuffer.append(b.toChar())
      if (
        headerBuffer.length >= 4 &&
          headerBuffer.substring(headerBuffer.length - 4) == "\r\n\r\n"
      ) {
        matchedEnd = true
        break
      }
      if (headerBuffer.length > 16384) return null
    }
    if (!matchedEnd && headerBuffer.isEmpty()) return null

    val lines = headerBuffer.toString().split("\r\n")
    val requestLine = lines.firstOrNull()?.split(" ") ?: return null
    if (requestLine.size < 2) return null

    val method = requestLine[0].uppercase(Locale.ROOT)
    val rawPath = requestLine[1].substringBefore("?")

    var contentLength = 0
    for (i in 1 until lines.size) {
      val line = lines[i]
      val colon = line.indexOf(':')
      if (colon > 0) {
        val name = line.substring(0, colon).trim().lowercase(Locale.ROOT)
        if (name == "content-length") {
          contentLength = line.substring(colon + 1).trim().toIntOrNull() ?: 0
        }
      }
    }

    val bodyBytes =
      if (contentLength in 1..65536) {
        val buf = ByteArray(contentLength)
        var readTotal = 0
        while (readTotal < contentLength) {
          val n = input.read(buf, readTotal, contentLength - readTotal)
          if (n == -1) break
          readTotal += n
        }
        String(buf, 0, readTotal, StandardCharsets.UTF_8)
      } else {
        ""
      }

    return HttpRequestData(method = method, path = rawPath, body = bodyBytes)
  }

  private fun writeHttpResponse(
    socket: Socket,
    statusCode: Int,
    reason: String,
    jsonBody: String,
  ) {
    val bodyBytes = jsonBody.toByteArray(StandardCharsets.UTF_8)
    val headers =
      buildString {
        append("HTTP/1.1 $statusCode $reason\r\n")
        append("Content-Type: application/json; charset=utf-8\r\n")
        append("Content-Length: ${bodyBytes.size}\r\n")
        append("Access-Control-Allow-Origin: *\r\n")
        append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
        append("Access-Control-Allow-Headers: Content-Type\r\n")
        append("Connection: close\r\n\r\n")
      }.toByteArray(StandardCharsets.US_ASCII)

    val out = socket.getOutputStream()
    out.write(headers)
    if (bodyBytes.isNotEmpty()) {
      out.write(bodyBytes)
    }
    out.flush()
  }
}
