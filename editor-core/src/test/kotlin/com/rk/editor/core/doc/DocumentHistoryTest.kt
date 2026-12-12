package com.rk.editor.core.doc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentHistoryTest {
    @Test
    fun undoRestoresPreviousText() {
        val document = Document("hello")
        val history = DocumentHistory(document)
        history.record(document.insert(5, " world"))
        assertEquals("hello world", document.text)

        assertTrue(history.undo())

        assertEquals("hello", document.text)
        assertFalse(history.canUndo)
        assertTrue(history.canRedo)
    }

    @Test
    fun redoReappliesChange() {
        val document = Document("hello")
        val history = DocumentHistory(document)
        history.record(document.insert(5, " world"))
        history.undo()

        assertTrue(history.redo())

        assertEquals("hello world", document.text)
        assertTrue(history.canUndo)
        assertFalse(history.canRedo)
    }

    @Test
    fun undoDeleteRestoresText() {
        val document = Document("hello world")
        val history = DocumentHistory(document)
        history.record(document.delete(5, 11))
        assertEquals("hello", document.text)

        history.undo()

        assertEquals("hello world", document.text)
    }

    @Test
    fun newEditClearsRedoStack() {
        val document = Document("")
        val history = DocumentHistory(document)
        history.record(document.insert(0, "a"))
        history.undo()
        assertTrue(history.canRedo)

        history.record(document.insert(0, "b"))

        assertFalse(history.canRedo)
        assertEquals("b", document.text)
    }

    @Test
    fun respectsLimit() {
        val document = Document("")
        val history = DocumentHistory(document, limit = 2)
        history.record(document.insert(0, "a"))
        history.record(document.insert(1, "b"))
        history.record(document.insert(2, "c"))

        assertEquals(2, history.undoDepth)
    }

    @Test
    fun emptyChangeIsIgnored() {
        val document = Document("abc")
        val history = DocumentHistory(document)

        history.record(TextChange.insert(2, ""))

        assertFalse(history.canUndo)
    }
}
