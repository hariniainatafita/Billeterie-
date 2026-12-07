package com.example.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "tickets",
  indices = [Index(value = ["code"], unique = true)],
)
data class TicketEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  @ColumnInfo(name = "code") val code: String,
  @ColumnInfo(name = "payment_date") val paymentDate: String,
  @ColumnInfo(name = "payment_time") val paymentTime: String,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)
