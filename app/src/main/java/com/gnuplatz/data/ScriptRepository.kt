package com.gnuplatz.data

import kotlinx.coroutines.flow.Flow

/** Local script library backed by Room. */
class ScriptRepository(private val dao: ScriptDao) {
    fun observeScripts(): Flow<List<ScriptEntity>> = dao.observeAll()

    suspend fun getScript(id: Long): ScriptEntity? = dao.getById(id)

    suspend fun createScript(
        title: String,
        script: String,
        dataFiles: List<DataFile>,
        now: Long = System.currentTimeMillis(),
    ): Long {
        return dao.insert(
            ScriptEntity(
                title = title,
                script = script,
                dataFilesJson = DataFilesCodec.encode(dataFiles),
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    /**
     * Updates an existing script. Returns false when the script no longer
     * exists (for example after it was deleted from the Library tab).
     */
    suspend fun updateScript(
        id: Long,
        title: String,
        script: String,
        dataFiles: List<DataFile>,
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        return dao.updateContent(
            id = id,
            title = title,
            script = script,
            dataFilesJson = DataFilesCodec.encode(dataFiles),
            updatedAt = now,
        ) > 0
    }

    suspend fun renameScript(id: Long, title: String, now: Long = System.currentTimeMillis()): Boolean {
        return dao.rename(id, title, now) > 0
    }

    suspend fun deleteScript(id: Long): Boolean = dao.deleteById(id) > 0
}
