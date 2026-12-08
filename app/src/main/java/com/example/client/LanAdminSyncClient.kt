package com.example.client

import com.example.data.TicketEntity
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

data class TakeoverSnapshotPayload(
  val eventName: String,
  val loginId: String,
  val passwordHash: String,
  val createdAt: Long,
  val tickets: List<TicketEntity>,
)

sealed class TakeoverFetchResult {
  data class Success(
    val message: String,
    val payload: TakeoverSnapshotPayload,
  ) : TakeoverFetchResult()

  data class Error(val message: String) : TakeoverFetchResult()
}

class LanAdminSyncClient {
  private val client =
    OkHttpClient.Builder()
      .connectTimeout(4, TimeUnit.SECONDS)
      .readTimeout(10, TimeUnit.SECONDS)
      .writeTimeout(4, TimeUnit.SECONDS)
      .build()

  private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

  suspend fun fetchTakeoverSnapshot(
    sourceAdminIp: String,
    loginId: String,
    password: String,
    port: Int = 8080,
  ): TakeoverFetchResult =
    withContext(Dispatchers.IO) {
      val cleanIp = sourceAdminIp.trim()
      if (cleanIp.isEmpty()) {
        return@withContext TakeoverFetchResult.Error("Veuillez saisir l'IP du téléphone Admin source.")
      }

      val body =
        JSONObject()
          .put("loginId", loginId.trim())
          .put("password", password.trim())
          .toString()

      val request =
        Request.Builder()
          .url("http://$cleanIp:$port/admin/takeover")
          .post(body.toRequestBody(jsonMediaType))
          .build()

      try {
        client.newCall(request).execute().use { response ->
          val raw = response.body?.string().orEmpty()
          val json = JSONObject(raw)
          if (response.code == 200 && json.optBoolean("success", false)) {
            val eventObj = json.getJSONObject("event")
            val ticketsArray = json.getJSONArray("tickets")
            val tickets = ArrayList<TicketEntity>(ticketsArray.length())

            for (i in 0 until ticketsArray.length()) {
              val item = ticketsArray.getJSONObject(i)
              val entryDate =
                if (item.has("entryDate") && !item.isNull("entryDate")) {
                  item.optString("entryDate", "").takeIf { it.isNotBlank() }
                } else {
                  null
                }
              val entryTime =
                if (item.has("entryTime") && !item.isNull("entryTime")) {
                  item.optString("entryTime", "").takeIf { it.isNotBlank() }
                } else {
                  null
                }

              tickets.add(
                TicketEntity(
                  eventId = 0L,
                  code = item.getString("code"),
                  paymentDate = item.getString("paymentDate"),
                  paymentTime = item.getString("paymentTime"),
                  createdAt = item.getLong("createdAt"),
                  isUsedForEntry = item.optBoolean("isUsedForEntry", false),
                  entryDate = entryDate,
                  entryTime = entryTime,
                )
              )
            }

            TakeoverFetchResult.Success(
              message = json.optString("message", "Synchronisation réussie"),
              payload =
                TakeoverSnapshotPayload(
                  eventName = eventObj.getString("name"),
                  loginId = eventObj.getString("loginId"),
                  passwordHash = eventObj.getString("passwordHash"),
                  createdAt = eventObj.getLong("createdAt"),
                  tickets = tickets,
                ),
            )
          } else {
            TakeoverFetchResult.Error(
              json.optString("message", "Erreur d'authentification (HTTP ${response.code})")
            )
          }
        }
      } catch (_: SocketTimeoutException) {
        TakeoverFetchResult.Error("Admin source injoignable (délai dépassé)")
      } catch (_: ConnectException) {
        TakeoverFetchResult.Error("Admin source injoignable sur $cleanIp:$port")
      } catch (_: UnknownHostException) {
        TakeoverFetchResult.Error("Adresse IP invalide : $cleanIp")
      } catch (e: IOException) {
        TakeoverFetchResult.Error("Erreur réseau : ${e.localizedMessage ?: "Connexion impossible"}")
      } catch (e: Exception) {
        TakeoverFetchResult.Error("Erreur : ${e.localizedMessage ?: "Inconnue"}")
      }
    }
}
