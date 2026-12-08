package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.client.LanScanClient
import com.example.model.ScanMode
import com.example.model.ScanResponse
import com.example.server.LanDiscovery
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ClientUiState(
  val serverIp: String = "192.168.43.1",
  val mode: ScanMode = ScanMode.CAISSE,
  val isSending: Boolean = false,
  val isTestingConnection: Boolean = false,
  val isDiscovering: Boolean = false,
  val connectionStatus: String? = null,
  val connectionHealthy: Boolean? = null,
  val connectedEventId: Long? = null,
  val connectedEventName: String? = null,
  val mismatchedEventId: Long? = null,
  val mismatchedEventName: String? = null,
  val lastResult: ScanResponse? = null,
  val lastScannedCode: String? = null,
)

class ClientViewModel(application: Application) : AndroidViewModel(application) {
  private val scanClient = LanScanClient()

  private val _uiState = MutableStateFlow(ClientUiState())
  val uiState: StateFlow<ClientUiState> = _uiState.asStateFlow()

  private var autoClearJob: Job? = null

  fun updateServerIp(ip: String) {
    _uiState.update {
      it.copy(
        serverIp = ip,
        connectionStatus = null,
        connectionHealthy = null,
        connectedEventId = null,
        connectedEventName = null,
        mismatchedEventId = null,
        mismatchedEventName = null,
      )
    }
  }

  fun setScanMode(mode: ScanMode) {
    autoClearJob?.cancel()
    _uiState.update {
      it.copy(mode = mode, lastResult = null, lastScannedCode = null)
    }
  }

  fun discoverAdminOnWifi() {
    if (_uiState.value.isDiscovering) return
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isDiscovering = true,
          connectionStatus = "Recherche du serveur Admin sur le Wi-Fi…",
          connectionHealthy = null,
        )
      }
      val expectedName = _uiState.value.connectedEventName
      val admins = LanDiscovery.discoverAdmins(timeoutMs = 1500)
      val matched =
        if (!expectedName.isNullOrBlank()) {
          admins.firstOrNull { it.eventName.equals(expectedName, ignoreCase = true) }
            ?: admins.firstOrNull()
        } else {
          admins.firstOrNull()
        }

      if (matched == null) {
        _uiState.update {
          it.copy(
            isDiscovering = false,
            connectionHealthy = false,
            connectionStatus = "Aucun serveur Admin trouvé sur ce Wi-Fi",
          )
        }
      } else {
        _uiState.update {
          it.copy(
            isDiscovering = false,
            serverIp = matched.ip,
          )
        }
        testConnection()
      }
    }
  }

  fun testConnection() {
    val ip = _uiState.value.serverIp.trim()
    if (_uiState.value.isTestingConnection) return

    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isTestingConnection = true,
          connectionStatus = "Vérification de l'événement…",
          connectionHealthy = null,
        )
      }
      val result = scanClient.ping(ip)
      _uiState.update {
        it.copy(
          isTestingConnection = false,
          connectionStatus = result.message,
          connectionHealthy = result.success,
          connectedEventId = result.eventId,
          connectedEventName = result.eventName,
          mismatchedEventId = null,
          mismatchedEventName = null,
        )
      }
    }
  }

  fun acceptDetectedEventSwitch() {
    val current = _uiState.value
    val newId = current.mismatchedEventId ?: return
    val newName = current.mismatchedEventName ?: return
    _uiState.update {
      it.copy(
        connectedEventId = newId,
        connectedEventName = newName,
        connectionHealthy = true,
        connectionStatus = "Connecté • Événement : $newName",
        mismatchedEventId = null,
        mismatchedEventName = null,
        lastResult = null,
        lastScannedCode = null,
      )
    }
  }

  fun submitScannedCode(rawCode: String) {
    val code = rawCode.trim()
    if (code.isEmpty()) return

    val current = _uiState.value
    if (current.isSending) return
    if (current.lastResult != null && current.lastScannedCode == code) return

    viewModelScope.launch {
      _uiState.update { it.copy(isSending = true, lastScannedCode = code) }

      var activeIp = current.serverIp
      var response =
        scanClient.sendScan(
          ip = activeIp,
          code = code,
          mode = current.mode,
          expectedEventId = current.connectedEventId,
          expectedEventName = current.connectedEventName,
        )

      // Bascule automatique si l'ancien Admin s'est éteint et qu'un Admin de relève est actif sur le Wi-Fi
      var failoverNotice: String? = null
      if (response.isNetworkUnreachable) {
        val admins = LanDiscovery.discoverAdmins(timeoutMs = 1300)
        val expectedName = current.connectedEventName
        val candidate =
          if (!expectedName.isNullOrBlank()) {
            admins.firstOrNull {
              it.ip != activeIp && it.eventName.equals(expectedName, ignoreCase = true)
            }
          } else {
            admins.firstOrNull { it.ip != activeIp }
          }

        if (candidate != null) {
          activeIp = candidate.ip
          response =
            scanClient.sendScan(
              ip = activeIp,
              code = code,
              mode = current.mode,
              expectedEventId = candidate.eventId,
              expectedEventName = candidate.eventName ?: expectedName,
            )
          failoverNotice = "Basculé sur le nouvel Admin ($activeIp)"
        }
      }

      _uiState.update { state ->
        val detectedId = response.eventId
        val detectedName = response.eventName
        val expectedName = state.connectedEventName
        val hasMismatch =
          expectedName != null &&
            detectedName != null &&
            !detectedName.equals(expectedName, ignoreCase = true)

        state.copy(
          isSending = false,
          serverIp = activeIp,
          lastResult = response,
          lastScannedCode = code,
          connectedEventId = if (hasMismatch) state.connectedEventId else (detectedId ?: state.connectedEventId),
          connectedEventName = if (hasMismatch) state.connectedEventName else (detectedName ?: state.connectedEventName),
          connectionHealthy =
            when {
              failoverNotice != null -> true
              state.connectedEventName == null && detectedName != null -> true
              response.isNetworkUnreachable -> false
              else -> state.connectionHealthy
            },
          connectionStatus =
            when {
              failoverNotice != null -> failoverNotice
              state.connectedEventName == null && detectedName != null ->
                "Connecté • Événement : $detectedName"
              else -> state.connectionStatus
            },
          mismatchedEventId = if (hasMismatch) detectedId else null,
          mismatchedEventName = if (hasMismatch) detectedName else null,
        )
      }
      scheduleAutoDismiss()
    }
  }

  fun dismissResult() {
    autoClearJob?.cancel()
    _uiState.update { it.copy(lastResult = null, lastScannedCode = null) }
  }

  private fun scheduleAutoDismiss() {
    autoClearJob?.cancel()
    autoClearJob =
      viewModelScope.launch {
        delay(3800)
        _uiState.update { it.copy(lastResult = null, lastScannedCode = null) }
      }
  }
}
