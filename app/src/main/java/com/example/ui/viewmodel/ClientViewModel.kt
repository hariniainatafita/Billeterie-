package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.client.LanScanClient
import com.example.model.ScanMode
import com.example.model.ScanResponse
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
  val connectionStatus: String? = null,
  val connectionHealthy: Boolean? = null,
  val lastResult: ScanResponse? = null,
  val lastScannedCode: String? = null,
)

class ClientViewModel(application: Application) : AndroidViewModel(application) {
  private val scanClient = LanScanClient()

  private val _uiState = MutableStateFlow(ClientUiState())
  val uiState: StateFlow<ClientUiState> = _uiState.asStateFlow()

  private var autoClearJob: Job? = null

  fun updateServerIp(ip: String) {
    _uiState.update { it.copy(serverIp = ip, connectionStatus = null, connectionHealthy = null) }
  }

  fun setScanMode(mode: ScanMode) {
    autoClearJob?.cancel()
    _uiState.update {
      it.copy(mode = mode, lastResult = null, lastScannedCode = null)
    }
  }

  fun testConnection() {
    val ip = _uiState.value.serverIp.trim()
    if (_uiState.value.isTestingConnection) return

    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isTestingConnection = true,
          connectionStatus = "Test en cours…",
          connectionHealthy = null,
        )
      }
      val result = scanClient.ping(ip)
      _uiState.update {
        it.copy(
          isTestingConnection = false,
          connectionStatus = result.message,
          connectionHealthy = result.success,
        )
      }
    }
  }

  fun submitScannedCode(rawCode: String) {
    val code = rawCode.trim()
    if (code.isEmpty()) return

    val current = _uiState.value
    if (current.isSending) return
    // Évite les scans multiples consécutifs du même QR tant que la carte est affichée
    if (current.lastResult != null && current.lastScannedCode == code) return

    viewModelScope.launch {
      _uiState.update { it.copy(isSending = true, lastScannedCode = code) }
      val response = scanClient.sendScan(current.serverIp, code, current.mode)
      _uiState.update {
        it.copy(
          isSending = false,
          lastResult = response,
          lastScannedCode = code,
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
        delay(3500)
        _uiState.update { it.copy(lastResult = null, lastScannedCode = null) }
      }
  }
}
