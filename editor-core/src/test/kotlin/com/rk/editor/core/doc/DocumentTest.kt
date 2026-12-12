package com.rk.editor.core.doc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentTest {
    @Test
    fun startsCleanWithInitialText() {
        val document = Document("hello")
        assertEquals("hello", document.text)
        assertFalse(document.isDirty)
        assertEquals(0L, document.revision)
    }

    @Test
    fun insertProducesChangeAndMarksDirty() {
        val document = Document("hello")

        val change = document.insert(5, " world")

        assertEquals("hello world", document.text)
        assertEquals(5, change.start)
        assertEquals(5, change.end)
        assertEquals(0, change.removedLength)
        assertEquals(6, change.insertedLength)
        assertTrue(document.isDirty)
        assertEquals(1L, document.revision)
    }

    @Test
    fun deleteRemovesRange() {
        val document = Document("hello world")

        val change = document.delete(5, 11)

        assertEquals("hello", document.text)
        assertEquals(" world", change.removed)
    }

    @Test
    fun replaceSwapsRange() {
        val document = Document("hello world")

        document.replace(6, 11, "kotlin")

        assertEquals("hello kotlin", document.text)
    }

    @Test
    fun markSavedClearsDirtyFlag() {
        val document = Document("a")
        document.insert(1, "b")
        assertTrue(document.isDirty)

        document.markSaved()

        assertFalse(document.isDirty)
    }

    @Test
    fun listenersReceiveChanges() {
        val document = Document("")
        val received = mutableListOf<TextChange>()
        document.addListener { received.add(it) }

        document.insert(0, "one")
        document.insert(3, "two")

        assertEquals(2, received.size)
        assertEquals("onetwo", document.text)
    }

    @Test
    fun removedListenerStopsReceiving() {
        val document = Document("")
        var count = 0
        val listener: (TextChange) -> Unit = { count++ }
        document.addListener(listener)

        document.insert(0, "a")
        document.removeListener(listener)
        document.insert(1, "b")

        assertEquals(1, count)
    }
}
