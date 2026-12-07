package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.TicketDatabase
import com.example.data.TicketEntity
import com.example.data.TicketRepository
import com.example.export.XlsxExporter
import com.example.model.ScanLogEntry
import com.example.server.LanHttpServer
import com.example.server.NetworkIpHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AdminUiState(
  val isServerRunning: Boolean = false,
  val isStarting: Boolean = true,
  val localIp: String? = null,
  val port: Int = LanHttpServer.DEFAULT_PORT,
  val ticketCount: Int = 0,
  val recentTickets: List<TicketEntity> = emptyList(),
  val logs: List<ScanLogEntry> = emptyList(),
  val isExporting: Boolean = false,
  val errorMessage: String? = null,
  val statusBanner: String? = null,
)

class AdminViewModel(application: Application) : AndroidViewModel(application) {
  private val repository: TicketRepository
  private val httpServer: LanHttpServer

  private val _uiState = MutableStateFlow(AdminUiState())
  val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

  private val _shareIntentEvent = MutableSharedFlow<Intent>(extraBufferCapacity = 1)
  val shareIntentEvent: SharedFlow<Intent> = _shareIntentEvent.asSharedFlow()

  init {
    val db = TicketDatabase.getInstance(application)
    repository = TicketRepository(db.ticketDao())
    httpServer = LanHttpServer(repository)

    observeDatabase()
    observeServerLogs()
    startServer()
  }

  private fun observeDatabase() {
    viewModelScope.launch {
      repository.ticketCount.collect { count ->
        _uiState.update { it.copy(ticketCount = count) }
      }
    }
    viewModelScope.launch {
      repository.allTickets.collect { tickets ->
        _uiState.update { it.copy(recentTickets = tickets) }
      }
    }
  }

  private fun observeServerLogs() {
    viewModelScope.launch {
      httpServer.scanLogs.collect { entry ->
        _uiState.update { state ->
          val updated = (listOf(entry) + state.logs).take(60)
          state.copy(logs = updated)
        }
      }
    }
  }

  fun startServer() {
    viewModelScope.launch {
      _uiState.update { it.copy(isStarting = true, errorMessage = null) }
      try {
        withContext(Dispatchers.IO) { httpServer.start() }
        val ip = withContext(Dispatchers.IO) { NetworkIpHelper.getLocalIpv4Address() }
        _uiState.update {
          it.copy(
            isStarting = false,
            isServerRunning = httpServer.isRunning,
            localIp = ip,
          )
        }
      } catch (e: Exception) {
        _uiState.update {
          it.copy(
            isStarting = false,
            isServerRunning = false,
            errorMessage = "Impossible de démarrer le serveur : ${e.localizedMessage ?: "Erreur"}",
          )
        }
      }
    }
  }

  fun refreshIp() {
    viewModelScope.launch {
      val ip = withContext(Dispatchers.IO) { NetworkIpHelper.getLocalIpv4Address() }
      _uiState.update { it.copy(localIp = ip) }
    }
  }

  fun exportAndShareExcel() {
    if (_uiState.value.isExporting) return
    viewModelScope.launch {
      _uiState.update { it.copy(isExporting = true, statusBanner = null) }
      try {
        val context = getApplication<Application>()
        val tickets = repository.getAllTicketsOnce()
        val file = XlsxExporter.exportTickets(context, tickets)
        val shareIntent = XlsxExporter.createShareIntent(context, file, tickets.size)
        _uiState.update {
          it.copy(
            isExporting = false,
            statusBanner = "Export réussi : ${file.name} (${tickets.size} billets)",
          )
        }
        _shareIntentEvent.tryEmit(shareIntent)
      } catch (e: Exception) {
        _uiState.update {
          it.copy(
            isExporting = false,
            statusBanner = "Erreur export Excel : ${e.localizedMessage ?: "Inconnue"}",
          )
        }
      }
    }
  }

  fun clearStatusBanner() {
    _uiState.update { it.copy(statusBanner = null) }
  }

  override fun onCleared() {
    super.onCleared()
    httpServer.release()
  }
}
