package com.rk.editor.core.session

import com.rk.editor.core.io.LocalFileSource
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EditorSessionTest {
    private lateinit var tempFile: java.io.File

    @Before
    fun setUp() {
        tempFile = Files.createTempFile("xed-session", ".txt").toFile()
        tempFile.writeText("hello")
    }

    @After
    fun tearDown() {
        tempFile.delete()
    }

    @Test
    fun opensExistingFileContent() {
        val session = EditorSession(LocalFileSource(tempFile))

        assertEquals("hello", session.document.text)
        assertFalse(session.hasUnsavedChanges)
    }

    @Test
    fun editMarksDirtyAndRecordsHistory() {
        val session = EditorSession(LocalFileSource(tempFile))

        session.edit(5, 5, " world")

        assertEquals("hello world", session.document.text)
        assertTrue(session.hasUnsavedChanges)
        assertTrue(session.history.canUndo)
    }

    @Test
    fun undoAfterEditRestoresOriginalText() {
        val session = EditorSession(LocalFileSource(tempFile))
        session.edit(5, 5, " world")

        session.undo()

        assertEquals("hello", session.document.text)
    }

    @Test
    fun saveWritesContentToDisk() {
        val session = EditorSession(LocalFileSource(tempFile))
        session.edit(5, 5, "!")

        val result = session.save()

        assertEquals(SaveResult.SAVED, result)
        assertEquals("hello!", tempFile.readText())
        assertFalse(session.hasUnsavedChanges)
    }

    @Test
    fun saveWithoutChangesIsNoop() {
        val session = EditorSession(LocalFileSource(tempFile))

        assertEquals(SaveResult.NO_CHANGES, session.save())
    }

    @Test
    fun saveDetectsExternalModification() {
        val session = EditorSession(LocalFileSource(tempFile))
        session.edit(5, 5, "!")
        tempFile.setLastModified(tempFile.lastModified() + 60_000L)

        assertEquals(SaveResult.CONFLICT, session.save())
    }

    @Test
    fun forcedSaveOverwritesExternalModification() {
        val session = EditorSession(LocalFileSource(tempFile))
        session.edit(5, 5, "!")
        tempFile.setLastModified(tempFile.lastModified() + 60_000L)

        assertEquals(SaveResult.SAVED, session.save(force = true))
        assertEquals("hello!", tempFile.readText())
    }

    @Test
    fun missingFileStartsEmpty() {
        val missing = java.io.File(tempFile.parentFile, "xed-missing-${System.nanoTime()}.txt")
        val session = EditorSession(LocalFileSource(missing))

        assertEquals("", session.document.text)
        assertFalse(session.hasUnsavedChanges)
    }
}
