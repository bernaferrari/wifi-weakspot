package com.bernaferrari.wifiweakspot.core.rooms

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.bernaferrari.wifiweakspot.core.database.dao.WifiWeakspotDao
import com.bernaferrari.wifiweakspot.core.database.entities.toEntity
import com.bernaferrari.wifiweakspot.core.database.entities.toRoomReading
import com.bernaferrari.wifiweakspot.core.wifi.SignalQuality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A few seconds of connected-link readings taken while standing in one room. */
@Serializable
data class RoomReading(
    val id: String,
    val name: String,
    val averageRssi: Int,
    val minRssi: Int,
    val linkSpeedMbps: Int,
    val frequencyMhz: Int,
    val ssid: String,
    val bssid: String,
    val samples: Int,
    val timestamp: Long,
    /** Median router response while saving, when the router answered. */
    val routerMs: Float? = null,
    /** Legacy sender-rate estimate; retained for decoding old data but never displayed as throughput. */
    val speedMbps: Float? = null
) {
    val quality: SignalQuality get() = SignalQuality.of(averageRssi)
}

/** Builds one reading from link samples; returns null when nothing was measured. */
fun summarizeRoom(
    id: String,
    name: String,
    rssiSamples: List<Int>,
    linkSpeedsMbps: List<Int>,
    frequencyMhz: Int,
    ssid: String,
    bssid: String,
    timestamp: Long,
    routerMs: Float? = null
): RoomReading? {
    if (name.trim().isEmpty()) return null
    val valid = rssiSamples.filter { it in -100..-1 }
    if (valid.isEmpty()) return null
    return RoomReading(
        id = id,
        name = name.trim(),
        averageRssi = kotlin.math.round(valid.average()).toInt(),
        minRssi = valid.min(),
        linkSpeedMbps = linkSpeedsMbps.filter { it > 0 }.takeIf { it.isNotEmpty() }?.let { kotlin.math.round(it.average()).toInt() } ?: 0,
        frequencyMhz = frequencyMhz,
        ssid = ssid,
        bssid = bssid,
        samples = valid.size,
        timestamp = timestamp,
        routerMs = routerMs?.takeIf { it.isFinite() && it >= 0f }
    )
}

/** A stable network scope. Unknown SSIDs fall back to the access point, never a global bucket. */
fun roomNetworkKey(ssid: String, bssid: String): String? {
    val name = ssid.trim().removeSurrounding("\"")
    val unknownNames = setOf("<unknown ssid>", "Your Wi-Fi", "Wi-Fi network", "Connected Wi-Fi")
    if (name.isNotBlank() && unknownNames.none { it.equals(name, ignoreCase = true) }) return "ssid:$name"
    return bssid.lowercase().takeIf { it.isNotBlank() && it != "02:00:00:00:00:00" && it != "00:00:00:00:00:00" }?.let { "ap:$it" }
}

val RoomReading.networkKey: String? get() = roomNetworkKey(ssid, bssid)
val RoomReading.spotKey: String get() = "${(networkKey ?: id).length}:${networkKey ?: id}:${name.lowercase()}"

fun List<RoomReading>.forNetwork(ssid: String, bssid: String): List<RoomReading> {
    val key = roomNetworkKey(ssid, bssid) ?: return emptyList()
    return filter { it.networkKey == key }
}

/** Rechecks append; saving an existing ID is idempotent (including Undo). */
fun List<RoomReading>.upsert(reading: RoomReading): List<RoomReading> =
    filterNot { it.id == reading.id } + reading

class RoomCheckRepository(
    private val dao: WifiWeakspotDao,
    private val legacyDataStore: DataStore<Preferences>? = null
) {
    private val legacyKey = stringPreferencesKey("room_readings_v1")
    private val json = Json { ignoreUnknownKeys = true }
    private val migrationMutex = Mutex()
    private val legacyMigrated = MutableStateFlow(legacyDataStore == null)

    suspend fun migrateLegacyIfNeeded() {
        if (legacyMigrated.value) return
        migrationMutex.withLock {
            if (legacyMigrated.value) return@withLock
            val store = legacyDataStore
            if (store != null) {
                store.data.first()[legacyKey]?.let { encoded ->
                    val legacy = runCatching { json.decodeFromString<List<RoomReading>>(encoded) }.getOrDefault(emptyList())
                    if (legacy.isNotEmpty()) dao.insertMissingRoomReadings(legacy.map { it.toEntity() })
                    store.edit { it.remove(legacyKey) }
                }
            }
            legacyMigrated.value = true
        }
    }

    val readings: Flow<List<RoomReading>> = dao.getAllRoomReadings()
        .map { rows -> rows.map { it.toRoomReading() } }
        .onStart { migrateLegacyIfNeeded() }

    suspend fun save(reading: RoomReading) {
        migrateLegacyIfNeeded()
        dao.upsertRoomReading(reading.toEntity())
    }

    suspend fun saveAll(readings: List<RoomReading>) {
        migrateLegacyIfNeeded()
        dao.upsertRoomReadings(readings.map { it.toEntity() })
    }

    /** Import is additive and retry-safe; a local reading always wins an ID collision. */
    suspend fun importMissing(readings: List<RoomReading>) {
        migrateLegacyIfNeeded()
        dao.insertMissingRoomReadings(readings.map { it.toEntity() })
    }

    /** Remove the room's whole history in one write, so an older check cannot reappear. */
    suspend fun deleteSpot(spotKey: String) {
        migrateLegacyIfNeeded()
        dao.deleteRoomReadingsBySpot(spotKey)
    }

    suspend fun delete(id: String) {
        migrateLegacyIfNeeded()
        dao.deleteRoomReading(id)
    }

    suspend fun clear() {
        migrateLegacyIfNeeded()
        dao.clearRoomReadings()
    }
}
