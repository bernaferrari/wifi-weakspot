package com.bernaferrari.wifiweakspot.core.database.dao

import androidx.room.*
import com.bernaferrari.wifiweakspot.core.database.entities.*
import kotlinx.coroutines.flow.Flow

@Dao
interface WifiWeakspotDao {
    @Upsert
    suspend fun insertBackupImport(record: BackupImportEntity)

    @Query("SELECT * FROM backup_imports WHERE archiveId = :archiveId")
    suspend fun getBackupImport(archiveId: String): BackupImportEntity?

    @Query("SELECT * FROM backup_imports WHERE completed = 0")
    suspend fun getPendingBackupImports(): List<BackupImportEntity>

    @Query("UPDATE backup_imports SET completed = 1, roomsJson = '[]' WHERE archiveId = :archiveId")
    suspend fun completeBackupImport(archiveId: String)

    // WiFi Scan Results
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWifiScan(result: WifiScanResultEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWifiScans(results: List<WifiScanResultEntity>)

    @Query(
        """
        DELETE FROM wifi_scan_results
        WHERE id NOT IN (
            SELECT id FROM wifi_scan_results ORDER BY timestamp DESC, id DESC LIMIT :keep
        )
        """
    )
    suspend fun trimWifiScans(keep: Int)

    @Query("SELECT * FROM wifi_scan_results ORDER BY timestamp DESC LIMIT 3000")
    fun getRecentWifiScans(): Flow<List<WifiScanResultEntity>>

    @Transaction
    suspend fun saveWifiScans(results: List<WifiScanResultEntity>) {
        insertWifiScans(results)
        trimWifiScans(keep = 3_000)
    }

    // LAN Devices
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLanDevice(device: LanDeviceEntity)

    @Transaction
    suspend fun saveLanDevices(devices: List<LanDeviceEntity>) {
        devices.forEach { insertLanDevice(it) }
        trimUnnamedLanDevices()
    }

    @Query("""
        DELETE FROM lan_devices WHERE rowid IN (
            SELECT rowid FROM lan_devices WHERE customName IS NULL AND isTrusted = 0
            ORDER BY lastSeen DESC, rowid DESC LIMIT -1 OFFSET 1000
        )
    """)
    suspend fun trimUnnamedLanDevices()

    @Query("""
        SELECT NULLIF(COUNT(*), 0) FROM lan_devices
        WHERE networkKey = :networkKey AND lastSeen >= (
            SELECT MAX(lastSeen) - 120000 FROM lan_devices WHERE networkKey = :networkKey
        )
    """)
    fun countLatestLanDevices(networkKey: String): Flow<Int?>

    @Query("SELECT * FROM lan_devices ORDER BY lastSeen DESC")
    fun getAllLanDevices(): Flow<List<LanDeviceEntity>>

    @Query("SELECT * FROM lan_devices WHERE ipAddress = :ip AND networkKey = :networkKey")
    suspend fun getLanDevice(ip: String, networkKey: String): LanDeviceEntity?

    @Query("UPDATE lan_devices SET customName = :name WHERE ipAddress = :ip AND networkKey = :networkKey")
    suspend fun renameLanDevice(ip: String, networkKey: String, name: String?)

    @Query("SELECT * FROM tool_results WHERE target = :host AND networkKey = :networkKey AND toolType = 'PORT_SCAN' AND isSuccess = 1 ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestPortScan(host: String, networkKey: String): ToolResultEntity?

    // Tool Results
    @Transaction
    suspend fun insertToolResult(result: ToolResultEntity) {
        addToolResult(result)
        trimToolHistory()
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addToolResult(result: ToolResultEntity)

    @Query("DELETE FROM tool_results WHERE id IN (SELECT id FROM tool_results ORDER BY timestamp DESC, id DESC LIMIT -1 OFFSET 1000)")
    suspend fun trimToolHistory()

    @Query("SELECT * FROM tool_results ORDER BY timestamp DESC")
    fun getToolHistory(): Flow<List<ToolResultEntity>>

    // Speed Test Results
    @Transaction
    suspend fun insertSpeedTest(result: SpeedTestResultEntity): Long {
        val id = addSpeedTest(result)
        trimSpeedHistory()
        return id
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addSpeedTest(result: SpeedTestResultEntity): Long

    @Query("DELETE FROM speed_test_results WHERE id IN (SELECT id FROM speed_test_results ORDER BY timestamp DESC, id DESC LIMIT -1 OFFSET 1000)")
    suspend fun trimSpeedHistory()

    @Query("SELECT COUNT(*) FROM speed_test_results")
    fun countSpeedTests(): Flow<Int>

    @Query("SELECT * FROM speed_test_results WHERE networkKey = :networkKey AND serverName GLOB 'Router *' ORDER BY timestamp DESC, id DESC LIMIT 1")
    fun getLatestRouterTest(networkKey: String): Flow<SpeedTestResultEntity?>

    @Query("UPDATE speed_test_results SET room = :room WHERE id = :id")
    suspend fun tagSpeedTest(id: Long, room: String?)

    @Query("SELECT * FROM speed_test_results ORDER BY timestamp DESC")
    fun getSpeedTestHistory(): Flow<List<SpeedTestResultEntity>>

    // Clearing history
    @Query("DELETE FROM wifi_scan_results")
    suspend fun deleteWifiScans()

    @Query("DELETE FROM lan_devices")
    suspend fun deleteLanDevices()

    @Query("DELETE FROM tool_results")
    suspend fun deleteToolResults()

    @Query("DELETE FROM speed_test_results")
    suspend fun deleteSpeedTests()

    /** Everything the History screen lists, in one step so a failure leaves nothing half-cleared. Maps and rooms stay. */
    @Transaction
    suspend fun clearHistory() {
        deleteWifiScans()
        deleteLanDevices()
        deleteToolResults()
        deleteSpeedTests()
    }

    // Room readings
    @Query("SELECT * FROM room_readings ORDER BY timestamp ASC")
    fun getAllRoomReadings(): Flow<List<RoomReadingEntity>>

    @Query("SELECT * FROM room_readings ORDER BY timestamp ASC")
    suspend fun snapshotRoomReadings(): List<RoomReadingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoomReading(reading: RoomReadingEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoomReadings(readings: List<RoomReadingEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMissingRoomReadings(readings: List<RoomReadingEntity>)

    @Query("DELETE FROM room_readings WHERE spotKey = :spotKey")
    suspend fun deleteRoomReadingsBySpot(spotKey: String)

    @Query("DELETE FROM room_readings WHERE id = :id")
    suspend fun deleteRoomReading(id: String)

    @Query("DELETE FROM room_readings")
    suspend fun clearRoomReadings()

    // Snapshot queries retain the caller's driver transaction; Flow collection is for observers.
    @Query("SELECT * FROM survey_projects ORDER BY updatedAt DESC")
    suspend fun snapshotSurveyProjects(): List<SurveyProjectEntity>

    @Query("SELECT * FROM survey_points")
    suspend fun snapshotSurveyPoints(): List<SurveyPointEntity>

    // Survey
    @Insert
    suspend fun insertSurveyProject(project: SurveyProjectEntity): Long

    @Query("SELECT * FROM survey_projects ORDER BY updatedAt DESC")
    fun getAllProjects(): Flow<List<SurveyProjectEntity>>

    @Update
    suspend fun updateSurveyProject(project: SurveyProjectEntity)

    @Query("UPDATE survey_projects SET updatedAt = :timestamp WHERE id = :projectId")
    suspend fun markSurveyProjectUsed(projectId: Long, timestamp: Long)

    @Transaction
    suspend fun replaceSurveyTarget(project: SurveyProjectEntity) {
        deletePointsForProject(project.id)
        updateSurveyProject(project)
    }

    @Query("DELETE FROM survey_points WHERE id = :pointId")
    suspend fun deleteSurveyPoint(pointId: Long)

    @Update
    suspend fun updateSurveyPoint(point: SurveyPointEntity)

    @Insert
    suspend fun insertSurveyPoint(point: SurveyPointEntity): Long

    @Query("SELECT * FROM survey_points WHERE projectId = :projectId")
    fun getPointsForProject(projectId: Long): Flow<List<SurveyPointEntity>>

    @Query("SELECT * FROM survey_points")
    fun getAllPoints(): Flow<List<SurveyPointEntity>>

    @Query("DELETE FROM survey_points WHERE projectId = :projectId AND floorId = :floorId")
    suspend fun deleteFloorPoints(projectId: Long, floorId: Int)

    @Query("DELETE FROM survey_points WHERE projectId = :projectId")
    suspend fun deletePointsForProject(projectId: Long)

    @Delete
    suspend fun deleteProject(project: SurveyProjectEntity)
}
