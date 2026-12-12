package com.bernaferrari.wifiweakspot.core.database

import androidx.room.*
import com.bernaferrari.wifiweakspot.core.database.dao.WifiWeakspotDao
import com.bernaferrari.wifiweakspot.core.database.entities.*

@Database(
    entities = [
        WifiScanResultEntity::class,
        LanDeviceEntity::class,
        ToolResultEntity::class,
        SpeedTestResultEntity::class,
        SurveyProjectEntity::class,
        SurveyPointEntity::class,
        BackupImportEntity::class,
        RoomReadingEntity::class
    ],
    version = 10,
    autoMigrations = [AutoMigration(from = 8, to = 9)]
)
abstract class WifiWeakspotDatabase : RoomDatabase() {
    abstract fun dao(): WifiWeakspotDao
}
