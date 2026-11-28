package com.bernaferrari.wifiweakspot.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

internal val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `room_readings` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `averageRssi` INTEGER NOT NULL, `minRssi` INTEGER NOT NULL, `linkSpeedMbps` INTEGER NOT NULL, `frequencyMhz` INTEGER NOT NULL, `ssid` TEXT NOT NULL, `bssid` TEXT NOT NULL, `samples` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, `routerMs` REAL, `speedMbps` REAL, `spotKey` TEXT NOT NULL, PRIMARY KEY(`id`))"
        )
    }
}

fun getDatabaseBuilder(context: Context): RoomDatabase.Builder<WifiWeakspotDatabase> {
    val dbFile = context.getDatabasePath("wifiweakspot.db")
    return Room.databaseBuilder<WifiWeakspotDatabase>(
        context = context,
        name = dbFile.absolutePath
    )
        .addMigrations(MIGRATION_7_8)
        .fallbackToDestructiveMigrationFrom(dropAllTables = true, 1, 2, 3, 4, 5, 6)
}
