package com.example.data

import android.database.sqlite.SQLiteConstraintException
import com.example.model.ScanMode
import com.example.model.ScanResponse
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class TicketRepository(private val ticketDao: TicketDao) {
  private val writeMutex = Mutex()
  private val dateFormatter = SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE)
  private val timeFormatter = SimpleDateFormat("HH:mm:ss", Locale.FRANCE)

  val allTickets: Flow<List<TicketEntity>> = ticketDao.observeAllTickets()
  val ticketCount: Flow<Int> = ticketDao.observeTicketCount()

  suspend fun getAllTicketsOnce(): List<TicketEntity> = ticketDao.getAllTicketsOnce()

  suspend fun processScan(code: String, mode: ScanMode): ScanResponse {
    val cleanCode = code.trim()
    if (cleanCode.isEmpty()) {
      return ScanResponse(success = false, message = "Code billet vide")
    }

    return writeMutex.withLock {
      when (mode) {
        ScanMode.CAISSE -> {
          if (ticketDao.existsByCode(cleanCode)) {
            ScanResponse(success = false, message = "Billet déjà enregistré (doublon)")
          } else {
            val now = System.currentTimeMillis()
            val date = Date(now)
            val entity =
              TicketEntity(
                code = cleanCode,
                paymentDate = dateFormatter.format(date),
                paymentTime = timeFormatter.format(date),
                createdAt = now,
              )
            try {
              ticketDao.insert(entity)
              ScanResponse(success = true, message = "Billet payé et enregistré")
            } catch (_: SQLiteConstraintException) {
              ScanResponse(success = false, message = "Billet déjà enregistré (doublon)")
            }
          }
        }
        ScanMode.ENTREE -> {
          if (ticketDao.existsByCode(cleanCode)) {
            ScanResponse(success = true, message = "Billet VALIDE (Payé)")
          } else {
            ScanResponse(success = false, message = "Billet INVALIDE ou NON PAYÉ")
          }
        }
      }
    }
  }
}
