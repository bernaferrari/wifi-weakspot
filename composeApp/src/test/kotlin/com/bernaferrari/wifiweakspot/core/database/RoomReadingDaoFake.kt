package com.bernaferrari.wifiweakspot.core.database

import com.bernaferrari.wifiweakspot.core.database.dao.WifiWeakspotDao
import com.bernaferrari.wifiweakspot.core.database.entities.RoomReadingEntity
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Room-reading DAO behavior backed by state, while leaving unrelated DAO methods available for test-specific mocks. */
class RoomReadingDaoFake {
    val rows = MutableStateFlow<List<RoomReadingEntity>>(emptyList())
    var failMissingInserts = false
    val dao: WifiWeakspotDao = mockk()

    init {
        every { dao.getAllRoomReadings() } answers { rows.map { list -> list.sortedBy { it.timestamp } } }
        coEvery { dao.snapshotRoomReadings() } answers { rows.value.sortedBy { it.timestamp } }
        coEvery { dao.upsertRoomReading(any()) } answers {
            val reading = firstArg<RoomReadingEntity>()
            rows.update { current -> current.filterNot { it.id == reading.id } + reading }
        }
        coEvery { dao.upsertRoomReadings(any()) } answers {
            val replacements = firstArg<List<RoomReadingEntity>>().associateBy { it.id }.toMutableMap()
            rows.update { current -> current.map { replacements.remove(it.id) ?: it } + replacements.values }
        }
        coEvery { dao.insertMissingRoomReadings(any()) } answers {
            if (failMissingInserts) throw IOException("Simulated room write failure")
            val inserted = firstArg<List<RoomReadingEntity>>()
            rows.update { current ->
                val existing = current.mapTo(mutableSetOf()) { it.id }
                current + inserted.filter { existing.add(it.id) }
            }
        }
        coEvery { dao.deleteRoomReadingsBySpot(any()) } answers {
            val key = firstArg<String>()
            rows.update { list -> list.filterNot { it.spotKey == key } }
        }
        coEvery { dao.deleteRoomReading(any()) } answers {
            val id = firstArg<String>()
            rows.update { list -> list.filterNot { it.id == id } }
        }
        coEvery { dao.clearRoomReadings() } answers { rows.value = emptyList() }
    }
}
