package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "catalog_backups")
data class CatalogBackupEntity(
    @PrimaryKey(autoGenerate = true) val backupId: Long = 0L,
    val createdAtMs: Long,
    val reason: String,
    val channelCount: Int,
    val compressedJson: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CatalogBackupEntity) return false
        return backupId == other.backupId &&
            createdAtMs == other.createdAtMs &&
            reason == other.reason &&
            channelCount == other.channelCount
    }

    override fun hashCode(): Int {
        var result = backupId.hashCode()
        result = 31 * result + createdAtMs.hashCode()
        result = 31 * result + reason.hashCode()
        result = 31 * result + channelCount
        return result
    }
}

data class CatalogBackupSummary(
    val backupId: Long,
    val createdAtMs: Long,
    val reason: String,
    val channelCount: Int
)
