package com.example.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "events")
data class EventEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  @ColumnInfo(name = "name") val name: String,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "is_active") val isActive: Boolean = false,
  @ColumnInfo(name = "login_id") val loginId: String = "",
  @ColumnInfo(name = "password_hash") val passwordHash: String = "",
)
