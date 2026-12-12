package com.bernaferrari.wifiweakspot.core.rooms

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.bernaferrari.wifiweakspot.core.database.RoomReadingDaoFake
import com.bernaferrari.wifiweakspot.core.database.entities.toEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class RoomRemovalTest {
    private class MemoryStore : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }

    private fun reading(id: String, timestamp: Long = 1) =
        RoomReading(id, "Kitchen", -75, -78, 100, 5180, "Home", "ap", 4, timestamp)

    @Test fun removingRoomCannotRevealOldCheckAndUndoRestoresHistory() = runTest {
        val fake = RoomReadingDaoFake()
        val repo = RoomCheckRepository(fake.dao)
        val before = reading("before")
        val after = before.copy(id = "after", averageRssi = -60, timestamp = 2)
        val otherHome = before.copy(id = "other-home", bssid = "other-ap")
        val otherRoom = before.copy(id = "other-room", name = "Bedroom")
        repo.saveAll(listOf(before, after, otherHome, otherRoom))
        repo.deleteSpot(after.spotKey)
        assertEquals(setOf(otherHome.id, otherRoom.id), repo.readings.first().map { it.id }.toSet())
        repo.saveAll(listOf(before, after))
        repo.saveAll(listOf(before, after))
        assertEquals(4, repo.readings.first().size)
        assertEquals(listOf(before, after), repo.readings.first().filter { it.spotKey == after.spotKey })
    }

    @Test fun legacyDataStoreMigratesOnceWithoutReplacingExistingRoomRows() = runTest {
        val key = stringPreferencesKey("room_readings_v1")
        val store = MemoryStore()
        val legacyCollision = reading("collision").copy(name = "Legacy kitchen")
        val legacyOnly = reading("legacy-only", timestamp = 3)
        store.edit { it[key] = Json.encodeToString(listOf(legacyCollision, legacyOnly)) }
        val fake = RoomReadingDaoFake()
        val localCollision = legacyCollision.copy(name = "Local kitchen")
        fake.rows.value = listOf(localCollision.toEntity())
        val repo = RoomCheckRepository(fake.dao, store)

        repo.migrateLegacyIfNeeded()
        repo.migrateLegacyIfNeeded()

        val migrated = repo.readings.first()
        assertEquals(2, migrated.size)
        assertEquals("Local kitchen", migrated.single { it.id == "collision" }.name)
        assertEquals(legacyOnly, migrated.single { it.id == "legacy-only" })
        assertNull(store.data.first()[key])
    }

    @Test fun malformedLegacyDataIsRetainedAndLocalRoomsStillWork() = runTest {
        val key = stringPreferencesKey("room_readings_v1")
        val store = MemoryStore()
        store.edit { it[key] = "[{}]" }
        val repo = RoomCheckRepository(RoomReadingDaoFake().dao, store)
        repo.save(reading("local"))
        assertEquals("[{}]", store.data.first()[key])
        assertEquals("local", repo.readings.first().single().id)
    }

    @Test fun comparisonsUseLastTwoChecksPerRoomAndNetworkRegardlessOfInputOrder() {
        val latest = reading("today", 3)
        val prior = reading("yesterday", 2)
        val other = reading("office", 4).copy(ssid = "Office")
        val summary = coverageSummary(listOf(latest, prior, other, reading("oldest", 1)))
        assertEquals(mapOf(latest.id to prior), summary.previousChecks())
    }
}
