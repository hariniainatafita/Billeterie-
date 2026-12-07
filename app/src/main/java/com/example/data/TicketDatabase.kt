package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [TicketEntity::class], version = 1, exportSchema = false)
abstract class TicketDatabase : RoomDatabase() {
  abstract fun ticketDao(): TicketDao

  companion object {
    @Volatile private var instance: TicketDatabase? = null

    fun getInstance(context: Context): TicketDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                TicketDatabase::class.java,
                "billetterie_spectacle.db",
              )
              .build()
              .also { instance = it }
        }
    }
  }
}
