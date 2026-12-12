package com.bernaferrari.wifiweakspot.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.bernaferrari.wifiweakspot.core.rooms.roomSpotKey

internal val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `room_readings` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `averageRssi` INTEGER NOT NULL, `minRssi` INTEGER NOT NULL, `linkSpeedMbps` INTEGER NOT NULL, `frequencyMhz` INTEGER NOT NULL, `ssid` TEXT NOT NULL, `bssid` TEXT NOT NULL, `samples` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, `routerMs` REAL, `speedMbps` REAL, `spotKey` TEXT NOT NULL, PRIMARY KEY(`id`))"
        )
    }
}

internal val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE backup_imports ADD COLUMN projectIdsJson TEXT")
        // Use Kotlin's Unicode case folding and length rules, just like new measurements.
        val keys = buildList {
            connection.prepare("SELECT id, ssid, bssid, name FROM room_readings").use { rows ->
                while (rows.step()) {
                    val id = rows.getText(0)
                    add(id to roomSpotKey(
                        id, rows.getText(1), rows.getText(2), rows.getText(3)
                    ))
                }
            }
        }
        connection.prepare("UPDATE room_readings SET spotKey = ? WHERE id = ?").use { update ->
            for ((id, key) in keys) {
                update.bindText(1, key)
                update.bindText(2, id)
                update.step()
                update.reset()
            }
        }
    }
}

fun getDatabaseBuilder(context: Context): RoomDatabase.Builder<WifiWeakspotDatabase> {
    val dbFile = context.getDatabasePath("wifiweakspot.db")
    return Room.databaseBuilder<WifiWeakspotDatabase>(
        context = context,
        name = dbFile.absolutePath
    )
        .addMigrations(MIGRATION_7_8, MIGRATION_9_10)
        .fallbackToDestructiveMigrationFrom(dropAllTables = true, 1, 2, 3, 4, 5, 6)
}
