package com.gnuplatz.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ScriptDao {
    @Query("SELECT * FROM scripts ORDER BY updatedAt DESC, id DESC")
    fun observeAll(): Flow<List<ScriptEntity>>

    @Query("SELECT * FROM scripts WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ScriptEntity?

    @Insert
    suspend fun insert(script: ScriptEntity): Long

    @Query(
        "UPDATE scripts SET title = :title, script = :script, dataFilesJson = :dataFilesJson, " +
            "updatedAt = :updatedAt WHERE id = :id",
    )
    suspend fun updateContent(
        id: Long,
        title: String,
        script: String,
        dataFilesJson: String,
        updatedAt: Long,
    ): Int

    @Query("UPDATE scripts SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun rename(id: Long, title: String, updatedAt: Long): Int

    @Query("DELETE FROM scripts WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}
