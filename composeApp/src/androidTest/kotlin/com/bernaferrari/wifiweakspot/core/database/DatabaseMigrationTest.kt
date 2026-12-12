package com.bernaferrari.wifiweakspot.core.database

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bernaferrari.wifiweakspot.core.database.entities.RoomReadingEntity
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import com.bernaferrari.wifiweakspot.core.rooms.spotKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {
    @Test fun migrateFrom7PreservesSurveyDataAndSeparatesRoomHistories() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = File(context.cacheDir, "migration-${UUID.randomUUID()}.db")
        val helper = MigrationTestHelper(
            instrumentation,
            file,
            BundledSQLiteDriver(),
            WifiWeakspotDatabase::class
        )

        val created = helper.createDatabase(7)
        created.execSQL("INSERT INTO survey_projects (name, createdAt, updatedAt) VALUES ('Migrated map', 100, 200)")
        created.execSQL("INSERT INTO survey_points (projectId, x, y, rssi, floorId, timestamp) VALUES (1, 0.25, 0.75, -67, 1, 300)")
        created.close()

        val migrated = helper.runMigrationsAndValidate(8, listOf(MIGRATION_7_8))
        migrated.prepare("SELECT name FROM survey_projects").use { statement ->
            assertTrue(statement.step())
            assertEquals("Migrated map", statement.getText(0))
        }
        migrated.prepare("SELECT rssi, label FROM survey_points").use { statement ->
            assertTrue(statement.step())
            assertEquals(-67, statement.getInt(0))
            assertTrue(statement.isNull(1))
        }
        migrated.execSQL("""INSERT INTO room_readings
            (id,name,averageRssi,minRssi,linkSpeedMbps,frequencyMhz,ssid,bssid,samples,timestamp,spotKey)
            VALUES ('a','Café',-70,-75,100,5180,'Home','AP-A',4,300,'old'),
                   ('b','Café',-60,-65,100,5180,'Home','AP-B',4,301,'old')""")
        migrated.close()

        val database = Room.databaseBuilder<WifiWeakspotDatabase>(context, file.absolutePath)
            .setDriver(BundledSQLiteDriver())
            .addMigrations(MIGRATION_7_8, MIGRATION_9_10)
            .build()
        try {
            val migratedRooms = database.dao().snapshotRoomReadings()
            assertEquals(2, migratedRooms.size)
            val rooms = com.bernaferrari.wifiweakspot.core.rooms.RoomCheckRepository(database.dao())
            val saved = rooms.readings.first()
            rooms.deleteSpot(saved.first().spotKey)
            assertEquals("b", database.dao().snapshotRoomReadings().single().id)
            rooms.clear()
            val reading = RoomReadingEntity(
                id = "room-1", name = "Kitchen", averageRssi = -60, minRssi = -65,
                linkSpeedMbps = 300, frequencyMhz = 5180, ssid = "Home",
                bssid = "aa:bb:cc:dd:ee:ff", samples = 4, timestamp = 400,
                routerMs = 4f, speedMbps = null, spotKey = "spot"
            )
            database.dao().upsertRoomReading(reading)
            assertEquals(listOf(reading), database.dao().snapshotRoomReadings())
            assertEquals("Migrated map", database.dao().snapshotSurveyProjects().single().name)
            assertEquals(-67, database.dao().snapshotSurveyPoints().single().rssi)
        } finally {
            database.close()
            file.delete()
        }
    }
}
