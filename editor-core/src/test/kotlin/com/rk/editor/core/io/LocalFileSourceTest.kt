package com.rk.editor.core.io

import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LocalFileSourceTest {
    private lateinit var root: java.io.File

    @Before
    fun setUp() {
        root = Files.createTempDirectory("xed-fs").toFile()
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun writesAndReadsUtf8() {
        val source = LocalFileSource(java.io.File(root, "a.txt"))

        source.writeText("h\u00e9llo \u4e16\u754c")

        assertTrue(source.exists())
        assertEquals("h\u00e9llo \u4e16\u754c", source.readText())
    }

    @Test
    fun createsParentDirectories() {
        val nested = LocalFileSource(java.io.File(root, "deep/nested/b.txt"))

        nested.writeText("x")

        assertTrue(nested.exists())
        assertEquals("x", nested.readText())
    }

    @Test
    fun listsChildrenDirectoriesFirst() {
        LocalFileSource(java.io.File(root, "z.txt")).writeText("z")
        java.io.File(root, "a-dir").mkdirs()

        val names = LocalFileSource(root).children().map { it.name }

        assertEquals(listOf("a-dir", "z.txt"), names)
    }

    @Test
    fun reportsDirectoryStateAndEmptyChildren() {
        LocalFileSource(java.io.File(root, "f.txt")).writeText("abc")
        val file = LocalFileSource(java.io.File(root, "f.txt"))
        val dir = LocalFileSource(root)

        assertFalse(file.isDirectory())
        assertTrue(dir.isDirectory())
        assertEquals(3L, file.sizeBytes())
        assertEquals(0L, dir.sizeBytes())
        assertTrue(file.children().isEmpty())
    }

    @Test
    fun createsFilesAndDirectories() {
        val dir = LocalFileSource(root)
        val file = dir.child("new.txt")
        val nested = LocalFileSource(java.io.File(root, "a/b"))

        assertTrue(file != null)
        assertTrue(file!!.createFile())
        assertTrue(file.exists())
        assertFalse(file.createFile())

        assertTrue(nested.createDirectory())
        assertTrue(nested.exists())
        assertTrue(nested.isDirectory())
    }

    @Test
    fun refusesNamesThatEscapeTheDirectory() {
        val dir = LocalFileSource(root)

        assertTrue(dir.child("../evil") == null)
        assertTrue(dir.child("") == null)
        assertTrue(dir.child("..") == null)
        assertTrue(dir.child("a/b") == null)
    }

    @Test
    fun renamesIntoTheSameDirectory() {
        val original = LocalFileSource(java.io.File(root, "old.txt"))
        original.writeText("payload")

        val renamed = original.rename("new.txt")

        assertTrue(renamed != null)
        assertEquals("new.txt", renamed!!.name)
        assertTrue(renamed.exists())
        assertFalse(original.exists())
        assertEquals("payload", renamed.readText())
    }

    @Test
    fun renameFailsWhenTargetExistsOrNameIsInvalid() {
        LocalFileSource(java.io.File(root, "a.txt")).writeText("a")
        LocalFileSource(java.io.File(root, "b.txt")).writeText("b")
        val a = LocalFileSource(java.io.File(root, "a.txt"))

        assertTrue(a.rename("b.txt") == null)
        assertTrue(a.rename("../escape.txt") == null)
        assertEquals("a", a.readText())
    }

    @Test
    fun deletesDirectoriesRecursively() {
        val nested = LocalFileSource(java.io.File(root, "dir/sub"))
        nested.createDirectory()
        LocalFileSource(java.io.File(root, "dir/sub/leaf.txt")).writeText("x")

        val dir = LocalFileSource(java.io.File(root, "dir"))

        assertTrue(dir.delete())
        assertFalse(dir.exists())
    }
}
