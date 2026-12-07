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

  suspend fun createAndActivateEvent(name: String): EventEntity? {
    val cleanName = name.trim()
    if (cleanName.isEmpty()) return null
    return writeMutex.withLock {
      ticketDao.deactivateAllEvents()
      val entity =
        EventEntity(
          name = cleanName,
          createdAt = System.currentTimeMillis(),
          isActive = true,
        )
      val id = ticketDao.insertEvent(entity)
      entity.copy(id = id)
    }
  }

  suspend fun selectActiveEvent(eventId: Long) {
    writeMutex.withLock { ticketDao.setActiveEvent(eventId) }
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

      if (expectedEventId != null && expectedEventId != active.id) {
        return@withLock ScanResponse(
          success = false,
          message =
            "Mauvais événement ! Ce serveur est sur « ${active.name} »",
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
