package com.rk.editor.core.io

import java.io.File
import java.nio.charset.StandardCharsets

/** [FileSource] backed by the local filesystem. */
public class LocalFileSource(private val file: File) : FileSource {
    public constructor(path: String) : this(File(path))

    override val name: String get() = file.name

    override val path: String get() = file.absolutePath

    override fun exists(): Boolean = file.exists()

    override fun isDirectory(): Boolean = file.isDirectory

    override fun readText(): String = file.readText(StandardCharsets.UTF_8)

    override fun writeText(text: String): Unit {
        file.parentFile?.mkdirs()
        file.writeText(text, StandardCharsets.UTF_8)
    }

    override fun children(): List<FileSource> {
        if (!file.isDirectory) return emptyList()
        val entries = file.listFiles() ?: return emptyList()
        return entries
            .sortedWith(compareBy({ if (it.isDirectory) 0 else 1 }, { it.name.lowercase() }))
            .map { LocalFileSource(it) }
    }

    override fun lastModified(): Long = file.lastModified()

    override fun sizeBytes(): Long = if (file.isFile) file.length() else 0L
}
