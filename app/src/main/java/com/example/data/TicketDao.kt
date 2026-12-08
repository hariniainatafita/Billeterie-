package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface TicketDao {
  // --- Événements ---
  @Query("SELECT * FROM events ORDER BY created_at DESC")
  fun observeAllEvents(): Flow<List<EventEntity>>

  @Query("SELECT * FROM events WHERE is_active = 1 LIMIT 1")
  fun observeActiveEvent(): Flow<EventEntity?>

  @Query("SELECT * FROM events WHERE is_active = 1 LIMIT 1")
  suspend fun getActiveEventOnce(): EventEntity?

  @Query("SELECT * FROM events WHERE login_id = :loginId AND password_hash = :passwordHash LIMIT 1")
  suspend fun findEventByCredentials(loginId: String, passwordHash: String): EventEntity?

  @Query("SELECT * FROM events WHERE name = :name AND login_id = :loginId LIMIT 1")
  suspend fun findEventByNameAndLogin(name: String, loginId: String): EventEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertEvent(event: EventEntity): Long

  @Query("UPDATE events SET is_active = 0")
  suspend fun deactivateAllEvents()

  @Query("UPDATE events SET is_active = 1 WHERE id = :eventId")
  suspend fun activateEvent(eventId: Long)

  @Query("UPDATE events SET password_hash = :passwordHash WHERE id = :eventId")
  suspend fun updateEventPasswordHash(eventId: Long, passwordHash: String)

  @Transaction
  suspend fun setActiveEvent(eventId: Long) {
    deactivateAllEvents()
    activateEvent(eventId)
  }

  @Query("DELETE FROM events WHERE id = :eventId")
  suspend fun deleteEventById(eventId: Long)

  // --- Billets par événement ---
  @Query("SELECT * FROM tickets WHERE event_id = :eventId ORDER BY created_at DESC")
  fun observeTicketsForEvent(eventId: Long): Flow<List<TicketEntity>>

  @Query("SELECT COUNT(*) FROM tickets WHERE event_id = :eventId")
  fun observeTicketCountForEvent(eventId: Long): Flow<Int>

  @Query("SELECT COUNT(*) FROM tickets WHERE event_id = :eventId AND is_used_for_entry = 1")
  fun observeEnteredCountForEvent(eventId: Long): Flow<Int>

  @Query("SELECT * FROM tickets WHERE event_id = :eventId ORDER BY created_at ASC")
  suspend fun getTicketsForEventOnce(eventId: Long): List<TicketEntity>

  @Query("SELECT EXISTS(SELECT 1 FROM tickets WHERE event_id = :eventId AND code = :code)")
  suspend fun existsByCode(eventId: Long, code: String): Boolean

  @Query("SELECT * FROM tickets WHERE event_id = :eventId AND code = :code LIMIT 1")
  suspend fun getByCode(eventId: Long, code: String): TicketEntity?

  @Query(
    "UPDATE tickets SET is_used_for_entry = 1, entry_date = :entryDate, entry_time = :entryTime " +
      "WHERE event_id = :eventId AND code = :code AND is_used_for_entry = 0"
  )
  suspend fun markTicketAsEntered(
    eventId: Long,
    code: String,
    entryDate: String,
    entryTime: String,
  ): Int

  @Query("DELETE FROM tickets WHERE event_id = :eventId")
  suspend fun deleteTicketsForEvent(eventId: Long)

  @Query("DELETE FROM tickets WHERE id = :ticketId")
  suspend fun deleteTicketById(ticketId: Long)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(ticket: TicketEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertTickets(tickets: List<TicketEntity>)
}
