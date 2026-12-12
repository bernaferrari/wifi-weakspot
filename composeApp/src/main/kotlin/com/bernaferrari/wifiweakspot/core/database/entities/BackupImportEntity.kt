package com.bernaferrari.wifiweakspot.core.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** Pre-v8 durable handoff retained so interrupted legacy restores can finish. */
@Entity(tableName = "backup_imports")
data class BackupImportEntity(
    @PrimaryKey val archiveId: String,
    val roomsJson: String,
    @ColumnInfo(defaultValue = "0") val completed: Boolean = false,
    /** Local project IDs in archive order. Null for imports made before v10. */
    val projectIdsJson: String? = null
)
