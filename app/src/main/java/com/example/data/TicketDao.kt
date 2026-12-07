package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TicketDao {
  @Query("SELECT * FROM tickets ORDER BY created_at DESC")
  fun observeAllTickets(): Flow<List<TicketEntity>>

  @Query("SELECT COUNT(*) FROM tickets")
  fun observeTicketCount(): Flow<Int>

  @Query("SELECT * FROM tickets ORDER BY created_at ASC")
  suspend fun getAllTicketsOnce(): List<TicketEntity>

  @Query("SELECT EXISTS(SELECT 1 FROM tickets WHERE code = :code)")
  suspend fun existsByCode(code: String): Boolean

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(ticket: TicketEntity): Long
}
