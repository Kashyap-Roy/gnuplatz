package com.gnuplatz.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScriptRepositoryInstrumentedTest {
    private lateinit var database: GnuplatzDatabase
    private lateinit var repository: ScriptRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, GnuplatzDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ScriptRepository(database.scriptDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun createUpdateRenameDeleteAndObserveRoundTrip() = runBlocking {
        val files = listOf(DataFile("points.dat", "0 0\n1 1\n"))
        val id = repository.createScript(
            title = "First script",
            script = "plot sin(x)",
            dataFiles = files,
            now = 1_000L,
        )
        val created = repository.getScript(id)!!
        assertEquals("First script", created.title)
        assertEquals("plot sin(x)", created.script)
        assertEquals(files, created.dataFiles)
        assertEquals(1_000L, created.createdAt)
        assertEquals(1_000L, created.updatedAt)

        assertTrue(
            repository.updateScript(
                id = id,
                title = "Updated title",
                script = "plot cos(x)",
                dataFiles = listOf(DataFile("other.dat", "2 3\n")),
                now = 2_000L,
            ),
        )
        assertTrue(repository.renameScript(id, "Renamed", now = 3_000L))
        val updated = repository.getScript(id)!!
        assertEquals("Renamed", updated.title)
        assertEquals("plot cos(x)", updated.script)
        assertEquals(listOf(DataFile("other.dat", "2 3\n")), updated.dataFiles)
        assertEquals(1_000L, updated.createdAt)
        assertEquals(3_000L, updated.updatedAt)

        val secondId = repository.createScript("Second", "plot x", emptyList(), now = 4_000L)
        assertEquals(
            listOf("Second", "Renamed"),
            repository.observeScripts().first().map { it.title },
        )

        assertTrue(repository.deleteScript(id))
        assertNull(repository.getScript(id))
        assertFalse(repository.deleteScript(id))
        assertFalse(repository.updateScript(id, "Gone", "plot x", emptyList(), now = 5_000L))
        assertFalse(repository.renameScript(id, "Gone", now = 5_000L))
        assertEquals(listOf(secondId), repository.observeScripts().first().map { it.id })
    }
}
