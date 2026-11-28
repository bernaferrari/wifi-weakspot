package com.bernaferrari.wifiweakspot.core.database.entities

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.bernaferrari.wifiweakspot.core.rooms.RoomReading
import com.bernaferrari.wifiweakspot.core.rooms.spotKey

@Entity(tableName = "room_readings")
data class RoomReadingEntity(
    @PrimaryKey val id: String,
    val name: String,
    val averageRssi: Int,
    val minRssi: Int,
    val linkSpeedMbps: Int,
    val frequencyMhz: Int,
    val ssid: String,
    val bssid: String,
    val samples: Int,
    val timestamp: Long,
    val routerMs: Float? = null,
    val speedMbps: Float? = null,
    val spotKey: String
)

fun RoomReadingEntity.toRoomReading() = RoomReading(
    id = id,
    name = name,
    averageRssi = averageRssi,
    minRssi = minRssi,
    linkSpeedMbps = linkSpeedMbps,
    frequencyMhz = frequencyMhz,
    ssid = ssid,
    bssid = bssid,
    samples = samples,
    timestamp = timestamp,
    routerMs = routerMs,
    speedMbps = speedMbps
)

fun RoomReading.toEntity() = RoomReadingEntity(
    id = id,
    name = name,
    averageRssi = averageRssi,
    minRssi = minRssi,
    linkSpeedMbps = linkSpeedMbps,
    frequencyMhz = frequencyMhz,
    ssid = ssid,
    bssid = bssid,
    samples = samples,
    timestamp = timestamp,
    routerMs = routerMs,
    speedMbps = speedMbps,
    spotKey = spotKey
)
