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

    override fun child(name: String): FileSource? {
        if (!file.isDirectory || !isPlainName(name)) return null
        return LocalFileSource(File(file, name))
    }

    override fun createFile(): Boolean = runCatching { file.createNewFile() }.getOrDefault(false)

    override fun createDirectory(): Boolean = runCatching { file.mkdirs() }.getOrDefault(false)

    override fun rename(newName: String): FileSource? {
        if (!isPlainName(newName)) return null
        val parent = file.parentFile ?: return null
        val target = File(parent, newName)
        if (target.exists()) return null
        return if (file.renameTo(target)) LocalFileSource(target) else null
    }

    override fun parent(): FileSource? = file.parentFile?.let { LocalFileSource(it) }

    override fun delete(): Boolean = runCatching { file.deleteRecursively() }.getOrDefault(false)

    /** Rejects path traversal and separators so a rename or create cannot escape its directory. */
    private fun isPlainName(candidate: String): Boolean {
        val trimmed = candidate.trim()
        return trimmed.isNotEmpty() &&
            trimmed != "." &&
            trimmed != ".." &&
            !trimmed.contains('/') &&
            !trimmed.contains('\\') &&
            !trimmed.contains('\u0000')
    }
}
