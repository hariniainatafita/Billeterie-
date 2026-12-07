package com.example.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "tickets",
  indices = [Index(value = ["event_id", "code"], unique = true)],
)
data class TicketEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  @ColumnInfo(name = "event_id") val eventId: Long,
  @ColumnInfo(name = "code") val code: String,
  @ColumnInfo(name = "payment_date") val paymentDate: String,
  @ColumnInfo(name = "payment_time") val paymentTime: String,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "is_used_for_entry") val isUsedForEntry: Boolean = false,
  @ColumnInfo(name = "entry_date") val entryDate: String? = null,
  @ColumnInfo(name = "entry_time") val entryTime: String? = null,
)
