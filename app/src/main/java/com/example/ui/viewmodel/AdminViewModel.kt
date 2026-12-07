package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.EventEntity
import com.example.data.TicketDatabase
import com.example.data.TicketEntity
import com.example.data.TicketRepository
import com.example.export.XlsxExporter
import com.example.model.ScanLogEntry
import com.example.server.LanHttpServer
import com.example.server.NetworkIpHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AdminUiState(
  val isServerRunning: Boolean = false,
  val isStarting: Boolean = true,
  val localIp: String? = null,
  val port: Int = LanHttpServer.DEFAULT_PORT,
  val events: List<EventEntity> = emptyList(),
  val activeEvent: EventEntity? = null,
  val ticketCount: Int = 0,
  val enteredCount: Int = 0,
  val registeredTickets: List<TicketEntity> = emptyList(),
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
      repository.allEvents.collect { events ->
        _uiState.update { it.copy(events = events) }
      }
    }
    viewModelScope.launch {
      repository.activeEvent.collect { active ->
        _uiState.update { it.copy(activeEvent = active) }
      }
    }
    viewModelScope.launch {
      repository.activeTicketCount.collect { count ->
        _uiState.update { it.copy(ticketCount = count) }
      }
    }
    viewModelScope.launch {
      repository.activeEnteredCount.collect { count ->
        _uiState.update { it.copy(enteredCount = count) }
      }
    }
    viewModelScope.launch {
      repository.activeEventTickets.collect { tickets ->
        _uiState.update { it.copy(registeredTickets = tickets) }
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

  fun createEvent(name: String) {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return
    viewModelScope.launch {
      val created = repository.createAndActivateEvent(trimmed)
      if (created != null) {
        _uiState.update {
          it.copy(
            logs = emptyList(),
            statusBanner = "Événement « ${created.name} » créé et activé",
          )
        }
      }
    }
  }

  fun selectEvent(event: EventEntity) {
    viewModelScope.launch {
      repository.selectActiveEvent(event.id)
      _uiState.update {
        it.copy(
          logs = emptyList(),
          statusBanner = "Événement actif : « ${event.name} »",
        )
      }
    }
  }

  fun deleteEvent(event: EventEntity) {
    viewModelScope.launch {
      repository.deleteEvent(event.id)
      _uiState.update {
        it.copy(statusBanner = "Événement « ${event.name} » supprimé")
      }
    }
  }

  fun clearActiveEventRegistry() {
    val active = _uiState.value.activeEvent ?: return
    viewModelScope.launch {
      repository.clearTicketsForActiveEvent()
      _uiState.update {
        it.copy(
          logs = emptyList(),
          statusBanner = "Registre vidé pour « ${active.name} »",
        )
      }
    }
  }

  fun deleteTicket(ticket: TicketEntity) {
    viewModelScope.launch {
      repository.deleteTicketById(ticket.id)
      _uiState.update { it.copy(statusBanner = "Billet ${ticket.code} supprimé") }
    }
  }

  fun exportExcelToDownloads() {
    if (_uiState.value.isExporting) return
    viewModelScope.launch {
      _uiState.update { it.copy(isExporting = true, statusBanner = null) }
      try {
        val context = getApplication<Application>()
        val (event, tickets) = repository.getActiveEventTicketsOnce()
        if (event == null) {
          _uiState.update {
            it.copy(
              isExporting = false,
              statusBanner = "Créez ou sélectionnez d'abord un événement.",
            )
          }
          return@launch
        }

        val result =
          XlsxExporter.exportTicketsToDownloads(
            context = context,
            eventName = event.name,
            tickets = tickets,
          )
        _uiState.update {
          it.copy(
            isExporting = false,
            statusBanner =
              "Fichier enregistré (${tickets.size} billets) : ${result.savedLocationLabel}",
          )
        }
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
