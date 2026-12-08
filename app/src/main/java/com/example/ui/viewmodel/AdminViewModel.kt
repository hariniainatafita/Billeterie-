package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.client.LanAdminSyncClient
import com.example.client.TakeoverFetchResult
import com.example.data.EventEntity
import com.example.data.TicketDatabase
import com.example.data.TicketEntity
import com.example.data.TicketRepository
import com.example.export.XlsxExporter
import com.example.model.ScanLogEntry
import com.example.server.DiscoveredAdmin
import com.example.server.LanDiscovery
import com.example.server.LanDiscoveryResponder
import com.example.server.LanHttpServer
import com.example.server.NetworkIpHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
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
  val isSyncingTakeover: Boolean = false,
  val isDiscoveringAdmins: Boolean = false,
  val discoveredAdmins: List<DiscoveredAdmin> = emptyList(),
  val isAutoSyncActive: Boolean = false,
  val syncSourceIp: String? = null,
  val takeoverError: String? = null,
  val errorMessage: String? = null,
  val statusBanner: String? = null,
)

class AdminViewModel(application: Application) : AndroidViewModel(application) {
  private val repository: TicketRepository
  private val httpServer: LanHttpServer
  private val discoveryResponder: LanDiscoveryResponder
  private val syncClient = LanAdminSyncClient()

  private val _uiState = MutableStateFlow(AdminUiState())
  val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

  private var autoSyncJob: Job? = null
  private var syncCredentials: Triple<String, String, String>? = null

  init {
    val db = TicketDatabase.getInstance(application)
    repository = TicketRepository(db.ticketDao())
    httpServer = LanHttpServer(repository)
    discoveryResponder = LanDiscoveryResponder(repository)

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
        withContext(Dispatchers.IO) {
          httpServer.start()
          discoveryResponder.start()
        }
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

  fun discoverSourceAdmins(onFirstFound: (String) -> Unit = {}) {
    if (_uiState.value.isDiscoveringAdmins) return
    viewModelScope.launch {
      _uiState.update { it.copy(isDiscoveringAdmins = true, takeoverError = null) }
      val myIp = withContext(Dispatchers.IO) { NetworkIpHelper.getLocalIpv4Address() }
      val found =
        LanDiscovery.discoverAdmins(timeoutMs = 1400).filter { it.ip != myIp }
      _uiState.update {
        it.copy(
          isDiscoveringAdmins = false,
          discoveredAdmins = found,
          takeoverError =
            if (found.isEmpty()) "Aucun autre serveur Admin détecté sur ce Wi-Fi." else null,
        )
      }
      found.firstOrNull()?.let { onFirstFound(it.ip) }
    }
  }

  fun createEvent(name: String, loginId: String, password: String) {
    val cleanName = name.trim()
    val cleanLogin = loginId.trim()
    val cleanPass = password.trim()
    if (cleanName.isEmpty() || cleanLogin.isEmpty() || cleanPass.isEmpty()) return

    stopAutoSync()
    viewModelScope.launch {
      val created = repository.createAndActivateEvent(cleanName, cleanLogin, cleanPass)
      if (created != null) {
        _uiState.update {
          it.copy(
            logs = emptyList(),
            takeoverError = null,
            syncSourceIp = null,
            statusBanner = "Événement « ${created.name} » créé (ID : ${created.loginId})",
          )
        }
      }
    }
  }

  fun takeoverFromRemoteAdmin(
    sourceAdminIp: String,
    loginId: String,
    password: String,
    enableAutoSync: Boolean = true,
    onSuccess: () -> Unit = {},
  ) {
    if (_uiState.value.isSyncingTakeover) return
    val cleanIp = sourceAdminIp.trim()
    val cleanLogin = loginId.trim()
    val cleanPass = password.trim()

    if (cleanLogin.isEmpty() || cleanPass.isEmpty()) {
      _uiState.update { it.copy(takeoverError = "Saisissez l'identifiant et le mot de passe.") }
      return
    }

    viewModelScope.launch {
      _uiState.update { it.copy(isSyncingTakeover = true, takeoverError = null) }

      if (cleanIp.isEmpty()) {
        val localEvent = repository.authenticateLocalEvent(cleanLogin, cleanPass)
        if (localEvent != null) {
          stopAutoSync()
          _uiState.update {
            it.copy(
              isSyncingTakeover = false,
              logs = emptyList(),
              syncSourceIp = null,
              statusBanner = "Reprise locale réussie : « ${localEvent.name} »",
            )
          }
          onSuccess()
        } else {
          _uiState.update {
            it.copy(
              isSyncingTakeover = false,
              takeoverError =
                "Événement introuvable sur ce téléphone. Saisissez l'IP de l'Admin source.",
            )
          }
        }
        return@launch
      }

      when (val result = syncClient.fetchTakeoverSnapshot(cleanIp, cleanLogin, cleanPass)) {
        is TakeoverFetchResult.Success -> {
          val payload = result.payload
          val imported =
            repository.importTakenOverSnapshot(
              name = payload.eventName,
              loginId = payload.loginId,
              passwordHash = payload.passwordHash,
              createdAt = payload.createdAt,
              tickets = payload.tickets,
            )
          syncCredentials = Triple(cleanIp, cleanLogin, cleanPass)
          _uiState.update {
            it.copy(
              isSyncingTakeover = false,
              logs = emptyList(),
              takeoverError = null,
              syncSourceIp = cleanIp,
              statusBanner =
                "Relève prête : « ${imported.name} » (${payload.tickets.size} billets importés)",
            )
          }
          if (enableAutoSync) {
            startAutoSyncLoop()
          }
          onSuccess()
        }
        is TakeoverFetchResult.Error -> {
          val localFallback = repository.authenticateLocalEvent(cleanLogin, cleanPass)
          if (localFallback != null) {
            stopAutoSync()
            _uiState.update {
              it.copy(
                isSyncingTakeover = false,
                logs = emptyList(),
                takeoverError = null,
                syncSourceIp = null,
                statusBanner =
                  "Admin source hors-ligne — reprise depuis la copie locale « ${localFallback.name} »",
              )
            }
            onSuccess()
          } else {
            _uiState.update {
              it.copy(
                isSyncingTakeover = false,
                takeoverError = result.message,
              )
            }
          }
        }
      }
    }
  }

  fun toggleAutoSync() {
    if (_uiState.value.isAutoSyncActive) {
      stopAutoSync()
    } else if (syncCredentials != null) {
      startAutoSyncLoop()
    }
  }

  private fun startAutoSyncLoop() {
    val creds = syncCredentials ?: return
    autoSyncJob?.cancel()
    _uiState.update { it.copy(isAutoSyncActive = true) }

    autoSyncJob =
      viewModelScope.launch {
        while (isActive) {
          delay(5000)
          val (ip, loginId, password) = creds
          when (val res = syncClient.fetchTakeoverSnapshot(ip, loginId, password)) {
            is TakeoverFetchResult.Success -> {
              val p = res.payload
              repository.importTakenOverSnapshot(
                name = p.eventName,
                loginId = p.loginId,
                passwordHash = p.passwordHash,
                createdAt = p.createdAt,
                tickets = p.tickets,
              )
            }
            is TakeoverFetchResult.Error -> {
              _uiState.update {
                it.copy(
                  isAutoSyncActive = false,
                  statusBanner =
                    "Admin source éteint ($ip) — ce téléphone reste actif en autonomie !",
                )
              }
              break
            }
          }
        }
      }
  }

  private fun stopAutoSync() {
    autoSyncJob?.cancel()
    autoSyncJob = null
    _uiState.update { it.copy(isAutoSyncActive = false) }
  }

  fun clearTakeoverError() {
    _uiState.update { it.copy(takeoverError = null) }
  }

  fun selectEvent(event: EventEntity) {
    stopAutoSync()
    viewModelScope.launch {
      repository.selectActiveEvent(event.id)
      _uiState.update {
        it.copy(
          logs = emptyList(),
          syncSourceIp = null,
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
    stopAutoSync()
    discoveryResponder.release()
    httpServer.release()
  }
}
