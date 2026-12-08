package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [EventEntity::class, TicketEntity::class], version = 4, exportSchema = false)
abstract class TicketDatabase : RoomDatabase() {
  abstract fun ticketDao(): TicketDao

  companion object {
    @Volatile private var instance: TicketDatabase? = null

    private val MIGRATION_1_2 =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE tickets ADD COLUMN is_used_for_entry INTEGER NOT NULL DEFAULT 0"
          )
          db.execSQL("ALTER TABLE tickets ADD COLUMN entry_date TEXT")
          db.execSQL("ALTER TABLE tickets ADD COLUMN entry_time TEXT")
        }
      }

    private val MIGRATION_2_3 =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS events (
              id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              name TEXT NOT NULL,
              created_at INTEGER NOT NULL,
              is_active INTEGER NOT NULL DEFAULT 0
            )
            """
          )
          val now = System.currentTimeMillis()
          db.execSQL(
            "INSERT INTO events (id, name, created_at, is_active) VALUES (1, 'Événement initial', $now, 1)"
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS tickets_new (
              id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              event_id INTEGER NOT NULL,
              code TEXT NOT NULL,
              payment_date TEXT NOT NULL,
              payment_time TEXT NOT NULL,
              created_at INTEGER NOT NULL,
              is_used_for_entry INTEGER NOT NULL DEFAULT 0,
              entry_date TEXT,
              entry_time TEXT
            )
            """
          )
          db.execSQL(
            """
            INSERT INTO tickets_new (id, event_id, code, payment_date, payment_time, created_at, is_used_for_entry, entry_date, entry_time)
            SELECT id, 1, code, payment_date, payment_time, created_at, is_used_for_entry, entry_date, entry_time FROM tickets
            """
          )
          db.execSQL("DROP TABLE tickets")
          db.execSQL("ALTER TABLE tickets_new RENAME TO tickets")
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_tickets_event_id_code ON tickets (event_id, code)"
          )
        }
      }

    private val MIGRATION_3_4 =
      object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE events ADD COLUMN login_id TEXT NOT NULL DEFAULT ''")
          db.execSQL("ALTER TABLE events ADD COLUMN password_hash TEXT NOT NULL DEFAULT ''")
        }
      }

    fun getInstance(context: Context): TicketDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                TicketDatabase::class.java,
                "billetterie_spectacle.db",
              )
              .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
              .build()
              .also { instance = it }
        }
    }
  }
}
