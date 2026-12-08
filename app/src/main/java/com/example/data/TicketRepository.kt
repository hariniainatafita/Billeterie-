package com.example.data

import android.database.sqlite.SQLiteConstraintException
import com.example.model.ScanMode
import com.example.model.ScanResponse
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class EventSnapshot(
  val event: EventEntity,
  val tickets: List<TicketEntity>,
)

@OptIn(ExperimentalCoroutinesApi::class)
class TicketRepository(private val ticketDao: TicketDao) {
  private val writeMutex = Mutex()
  private val dateFormatter = SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE)
  private val timeFormatter = SimpleDateFormat("HH:mm:ss", Locale.FRANCE)

  val allEvents: Flow<List<EventEntity>> = ticketDao.observeAllEvents()
  val activeEvent: Flow<EventEntity?> = ticketDao.observeActiveEvent()

  val activeEventTickets: Flow<List<TicketEntity>> =
    activeEvent.flatMapLatest { event ->
      if (event == null) flowOf(emptyList()) else ticketDao.observeTicketsForEvent(event.id)
    }

  val activeTicketCount: Flow<Int> =
    activeEvent.flatMapLatest { event ->
      if (event == null) flowOf(0) else ticketDao.observeTicketCountForEvent(event.id)
    }

  val activeEnteredCount: Flow<Int> =
    activeEvent.flatMapLatest { event ->
      if (event == null) flowOf(0) else ticketDao.observeEnteredCountForEvent(event.id)
    }

  suspend fun getActiveEventOnce(): EventEntity? = ticketDao.getActiveEventOnce()

  suspend fun createAndActivateEvent(
    name: String,
    loginId: String,
    rawPassword: String,
  ): EventEntity? {
    val cleanName = name.trim()
    val cleanLogin = loginId.trim()
    val cleanPassword = rawPassword.trim()
    if (cleanName.isEmpty() || cleanLogin.isEmpty() || cleanPassword.isEmpty()) return null

    return writeMutex.withLock {
      ticketDao.deactivateAllEvents()
      val entity =
        EventEntity(
          name = cleanName,
          createdAt = System.currentTimeMillis(),
          isActive = true,
          loginId = cleanLogin,
          passwordHash = PasswordHasher.sha256(cleanPassword),
        )
      val id = ticketDao.insertEvent(entity)
      entity.copy(id = id)
    }
  }

  suspend fun selectActiveEvent(eventId: Long) {
    writeMutex.withLock { ticketDao.setActiveEvent(eventId) }
  }

  suspend fun authenticateLocalEvent(loginId: String, rawPassword: String): EventEntity? {
    val cleanLogin = loginId.trim()
    val cleanPassword = rawPassword.trim()
    if (cleanLogin.isEmpty() || cleanPassword.isEmpty()) return null

    return writeMutex.withLock {
      val hash = PasswordHasher.sha256(cleanPassword)
      val found = ticketDao.findEventByCredentials(cleanLogin, hash) ?: return@withLock null
      ticketDao.setActiveEvent(found.id)
      found.copy(isActive = true)
    }
  }

  suspend fun authenticateForTakeoverSnapshot(
    loginId: String,
    rawPassword: String,
  ): EventSnapshot? {
    val cleanLogin = loginId.trim()
    val cleanPassword = rawPassword.trim()
    if (cleanLogin.isEmpty() || cleanPassword.isEmpty()) return null

    return writeMutex.withLock {
      val hash = PasswordHasher.sha256(cleanPassword)
      val event = ticketDao.findEventByCredentials(cleanLogin, hash) ?: return@withLock null
      val tickets = ticketDao.getTicketsForEventOnce(event.id)
      EventSnapshot(event = event, tickets = tickets)
    }
  }

  suspend fun importTakenOverSnapshot(
    name: String,
    loginId: String,
    passwordHash: String,
    createdAt: Long,
    tickets: List<TicketEntity>,
  ): EventEntity =
    writeMutex.withLock {
      ticketDao.deactivateAllEvents()
      val existing = ticketDao.findEventByNameAndLogin(name, loginId)
      val eventId =
        if (existing != null) {
          ticketDao.updateEventPasswordHash(existing.id, passwordHash)
          ticketDao.activateEvent(existing.id)
          ticketDao.deleteTicketsForEvent(existing.id)
          existing.id
        } else {
          ticketDao.insertEvent(
            EventEntity(
              name = name,
              createdAt = createdAt,
              isActive = true,
              loginId = loginId,
              passwordHash = passwordHash,
            )
          )
        }

      if (tickets.isNotEmpty()) {
        val remapped = tickets.map { it.copy(id = 0, eventId = eventId) }
        ticketDao.upsertTickets(remapped)
      }

      EventEntity(
        id = eventId,
        name = name,
        createdAt = createdAt,
        isActive = true,
        loginId = loginId,
        passwordHash = passwordHash,
      )
    }

  suspend fun clearTicketsForActiveEvent() {
    writeMutex.withLock {
      val event = ticketDao.getActiveEventOnce() ?: return@withLock
      ticketDao.deleteTicketsForEvent(event.id)
    }
  }

  suspend fun deleteTicketById(ticketId: Long) {
    writeMutex.withLock { ticketDao.deleteTicketById(ticketId) }
  }

  suspend fun deleteEvent(eventId: Long) {
    writeMutex.withLock {
      ticketDao.deleteTicketsForEvent(eventId)
      ticketDao.deleteEventById(eventId)
    }
  }

  suspend fun getActiveEventTicketsOnce(): Pair<EventEntity?, List<TicketEntity>> {
    val event = ticketDao.getActiveEventOnce() ?: return null to emptyList()
    return event to ticketDao.getTicketsForEventOnce(event.id)
  }

  suspend fun processScan(
    code: String,
    mode: ScanMode,
    expectedEventId: Long? = null,
    expectedEventName: String? = null,
  ): ScanResponse {
    val cleanCode = code.trim()
    if (cleanCode.isEmpty()) {
      return ScanResponse(success = false, message = "Code billet vide")
    }

    return writeMutex.withLock {
      val active = ticketDao.getActiveEventOnce()
      if (active == null) {
        return@withLock ScanResponse(
          success = false,
          message = "Aucun événement actif créé sur le serveur Admin",
        )
      }

      val cleanExpectedName = expectedEventName?.trim()?.takeIf { it.isNotEmpty() }
      val nameMatches = cleanExpectedName != null && active.name.equals(cleanExpectedName, ignoreCase = true)
      val idMismatch = cleanExpectedName == null && expectedEventId != null && expectedEventId != active.id

      if ((cleanExpectedName != null && !nameMatches) || idMismatch) {
        return@withLock ScanResponse(
          success = false,
          message = "Mauvais événement ! Ce serveur est sur « ${active.name} »",
          eventId = active.id,
          eventName = active.name,
        )
      }

      val now = System.currentTimeMillis()
      val date = Date(now)
      val formattedDate = dateFormatter.format(date)
      val formattedTime = timeFormatter.format(date)

      when (mode) {
        ScanMode.CAISSE -> {
          if (ticketDao.existsByCode(active.id, cleanCode)) {
            ScanResponse(
              success = false,
              message = "Billet déjà enregistré (doublon)",
              eventId = active.id,
              eventName = active.name,
            )
          } else {
            val entity =
              TicketEntity(
                eventId = active.id,
                code = cleanCode,
                paymentDate = formattedDate,
                paymentTime = formattedTime,
                createdAt = now,
                isUsedForEntry = false,
              )
            try {
              ticketDao.insert(entity)
              ScanResponse(
                success = true,
                message = "Billet payé et enregistré",
                eventId = active.id,
                eventName = active.name,
              )
            } catch (_: SQLiteConstraintException) {
              ScanResponse(
                success = false,
                message = "Billet déjà enregistré (doublon)",
                eventId = active.id,
                eventName = active.name,
              )
            }
          }
        }
        ScanMode.VERIF_PAIEMENT -> {
          val ticket = ticketDao.getByCode(active.id, cleanCode)
          if (ticket == null) {
            ScanResponse(
              success = false,
              message = "Billet NON PAYÉ ou introuvable",
              eventId = active.id,
              eventName = active.name,
            )
          } else {
            val entryInfo =
              if (ticket.isUsedForEntry) {
                " • Déjà entré à ${ticket.entryTime ?: "-"}"
              } else {
                " • Non encore entré"
              }
            ScanResponse(
              success = true,
              message = "Billet PAYÉ le ${ticket.paymentDate} à ${ticket.paymentTime}$entryInfo",
              eventId = active.id,
              eventName = active.name,
            )
          }
        }
        ScanMode.ENTREE -> {
          val ticket = ticketDao.getByCode(active.id, cleanCode)
          when {
            ticket == null -> {
              ScanResponse(
                success = false,
                message = "Billet INVALIDE ou NON PAYÉ",
                eventId = active.id,
                eventName = active.name,
              )
            }
            ticket.isUsedForEntry -> {
              val usedAt = ticket.entryTime?.let { " à $it" }.orEmpty()
              ScanResponse(
                success = false,
                message = "Billet DÉJÀ SCANNÉ à l'entrée$usedAt (doublon refusé)",
                eventId = active.id,
                eventName = active.name,
              )
            }
            else -> {
              val updatedRows =
                ticketDao.markTicketAsEntered(
                  eventId = active.id,
                  code = cleanCode,
                  entryDate = formattedDate,
                  entryTime = formattedTime,
                )
              if (updatedRows > 0) {
                ScanResponse(
                  success = true,
                  message = "Billet VALIDE (Payé) — Entrée autorisée",
                  eventId = active.id,
                  eventName = active.name,
                )
              } else {
                ScanResponse(
                  success = false,
                  message = "Billet DÉJÀ SCANNÉ à l'entrée (doublon refusé)",
                  eventId = active.id,
                  eventName = active.name,
                )
              }
            }
          }
        }
      }
    }
  }
}
