package com.gnuplatz.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A script saved in the on-device library. Local only in Phase 2; account
 * sync will attach remote identifiers in a later phase.
 */
@Entity(tableName = "scripts")
data class ScriptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val script: String,
    val dataFilesJson: String = "[]",
    val createdAt: Long,
    val updatedAt: Long,
) {
    val dataFiles: List<DataFile>
        get() = DataFilesCodec.decode(dataFilesJson)
}
