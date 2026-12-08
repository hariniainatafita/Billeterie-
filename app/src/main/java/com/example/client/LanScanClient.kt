package com.example.client

import com.example.model.ScanMode
import com.example.model.ScanResponse
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

class LanScanClient {
  private val client =
    OkHttpClient.Builder()
      .connectTimeout(3, TimeUnit.SECONDS)
      .readTimeout(4, TimeUnit.SECONDS)
      .writeTimeout(3, TimeUnit.SECONDS)
      .build()

  private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

  suspend fun ping(ip: String, port: Int = 8080): ScanResponse =
    withContext(Dispatchers.IO) {
      val cleanIp = ip.trim()
      if (cleanIp.isEmpty()) {
        return@withContext ScanResponse(false, "Veuillez saisir l'IP du serveur Admin.")
      }

      val request = Request.Builder().url("http://$cleanIp:$port/ping").get().build()
      executeRequest(request, cleanIp, port)
    }

  suspend fun sendScan(
    ip: String,
    code: String,
    mode: ScanMode,
    expectedEventId: Long? = null,
    expectedEventName: String? = null,
    port: Int = 8080,
  ): ScanResponse =
    withContext(Dispatchers.IO) {
      val cleanIp = ip.trim()
      if (cleanIp.isEmpty()) {
        return@withContext ScanResponse(false, "Veuillez saisir l'IP du serveur Admin.")
      }

      val payloadObj = JSONObject().put("code", code.trim()).put("mode", mode.apiValue)
      if (expectedEventId != null) {
        payloadObj.put("expectedEventId", expectedEventId)
      }
      if (!expectedEventName.isNullOrBlank()) {
        payloadObj.put("expectedEventName", expectedEventName)
      }

      val request =
        Request.Builder()
          .url("http://$cleanIp:$port/scan")
          .post(payloadObj.toString().toRequestBody(jsonMediaType))
          .build()

      executeRequest(request, cleanIp, port)
    }

  private fun executeRequest(request: Request, ip: String, port: Int): ScanResponse {
    return try {
      client.newCall(request).execute().use { response ->
        val bodyStr = response.body?.string().orEmpty()
        if (response.code == 200 || response.code == 400) {
          val json = JSONObject(bodyStr)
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
          ScanResponse(
            success = json.optBoolean("success", false),
            message = json.optString("message", "Réponse invalide"),
            eventId = eventId,
            eventName = eventName,
          )
        } else {
          ScanResponse(
            success = false,
            message = "Erreur serveur (HTTP ${response.code})",
          )
        }
      }
    } catch (_: SocketTimeoutException) {
      ScanResponse(
        success = false,
        message = "Serveur injoignable (délai d'attente dépassé)",
        isNetworkUnreachable = true,
      )
    } catch (_: ConnectException) {
      ScanResponse(
        success = false,
        message = "Serveur injoignable sur $ip:$port. Vérifiez l'IP et le Wi-Fi.",
        isNetworkUnreachable = true,
      )
    } catch (_: UnknownHostException) {
      ScanResponse(
        success = false,
        message = "Adresse IP invalide : $ip",
        isNetworkUnreachable = true,
      )
    } catch (e: IOException) {
      ScanResponse(
        success = false,
        message = "Erreur réseau : ${e.localizedMessage ?: "Connexion impossible"}",
        isNetworkUnreachable = true,
      )
    } catch (e: Exception) {
      ScanResponse(false, "Erreur de communication : ${e.localizedMessage ?: "Inconnue"}")
    }
  }
}
