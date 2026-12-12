package com.rk.ssh

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import com.jcraft.jsch.ChannelSftp
import com.rk.file.FileObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.Charset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Normalizes a remote path to an absolute POSIX path without trailing slashes. */
internal fun normalizeRemotePath(path: String): String {
    val trimmed = path.trim()
    if (trimmed.isEmpty()) return "/"

    val absolute = if (trimmed.startsWith("/")) trimmed else "/$trimmed"
    val collapsed = absolute.replace(Regex("/+"), "/")
    return if (collapsed.length > 1) collapsed.trimEnd('/') else collapsed
}

/**
 * A [FileObject] backed by an SFTP connection.
 *
 * Only the connection id and the remote path are serialized: the drawer persists tabs (and therefore file objects) as
 * plain Java serialization, while the live JSch session is looked up through [SshSessionManager] on demand.
 *
 * Directory flags and sizes are cached from the listing that produced this object because the file tree queries
 * [isDirectory] synchronously.
 */
class SshFileObject(
    val connectionId: String,
    path: String = "/",
    private var name: String = "",
    private var directory: Boolean = false,
    private var size: Long = 0L,
    private var modified: Long = 0L,
    private var link: Boolean = false,
) : FileObject {

    var path: String = path
        private set

    init {
        this.path = normalizeRemotePath(path)
    }

    override val isRemote: Boolean
        get() = true

    private fun childPath(child: String): String = if (path == "/") "/$child" else "$path/$child"

    override suspend fun listFiles(): List<FileObject> =
        withContext(Dispatchers.IO) {
            runCatching {
                    SshSessionManager.withSftp(connectionId) { sftp ->
                        val entries: List<Any?> = sftp.ls(path).toList()
                        val children = ArrayList<FileObject>(entries.size)

                        for (raw in entries) {
                            val entry = raw as? ChannelSftp.LsEntry ?: continue
                            val childName = entry.filename
                            if (childName == "." || childName == "..") continue

                            val attrs = entry.attrs
                            children.add(
                                SshFileObject(
                                    connectionId = connectionId,
                                    path = childPath(childName),
                                    name = childName,
                                    directory = attrs.isDir,
                                    size = attrs.size,
                                    modified = attrs.mTime.toLong() * 1000L,
                                    link = attrs.isLink,
                                )
                            )
                        }

                        children
                    }
                }
                .getOrDefault(emptyList())
        }

    override fun isDirectory(): Boolean = directory

    override fun isFile(): Boolean = !directory

    override fun getName(): String =
        name.ifEmpty { path.substringAfterLast('/').ifEmpty { path } }

    override fun getExtension(): String {
        val fileName = getName()
        val dot = fileName.lastIndexOf('.')
        return if (dot <= 0 || dot == fileName.length - 1) "" else fileName.substring(dot + 1)
    }

    override suspend fun getParentFile(): FileObject? {
        if (path == "/") return null

        val parentPath = path.substringBeforeLast('/', "").ifEmpty { "/" }
        val parentName = if (parentPath == "/") "/" else parentPath.substringAfterLast('/')
        return SshFileObject(connectionId = connectionId, path = parentPath, name = parentName, directory = true)
    }

    override suspend fun exists(): Boolean =
        withContext(Dispatchers.IO) {
            runCatching { SshSessionManager.withSftp(connectionId) { it.stat(path) } }.isSuccess
        }

    override suspend fun createNewFile(): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                    SshSessionManager.withSftp(connectionId) { sftp ->
                        sftp.put(ByteArrayInputStream(ByteArray(0)), path).close()
                    }
                }
                .isSuccess
        }

    override suspend fun getCanonicalPath(): String = path

    override suspend fun mkdir(): Boolean =
        withContext(Dispatchers.IO) {
            runCatching { SshSessionManager.withSftp(connectionId) { it.mkdir(path) } }.isSuccess
        }

    override suspend fun mkdirs(): Boolean =
        withContext(Dispatchers.IO) {
            val segments = path.split('/').filter { it.isNotEmpty() }
            var current = ""
            var created = false

            for (segment in segments) {
                current = "$current/$segment"
                val target = current
                created =
                    runCatching {
                            SshSessionManager.withSftp(connectionId) { sftp ->
                                runCatching { sftp.stat(target) }.isSuccess || runCatching { sftp.mkdir(target) }.isSuccess
                            }
                        }
                        .getOrDefault(false)
                if (!created) return@withContext false
            }

            created || segments.isNotEmpty()
        }

    override suspend fun writeText(text: String) {
        writeText(text, Charsets.UTF_8)
    }

    override suspend fun getInputStream(): InputStream =
        withContext(Dispatchers.IO) { BufferedInputStream(SshSessionManager.openInputStream(connectionId, path)) }

    override suspend fun <R> useInputStream(block: suspend (InputStream) -> R): R =
        withContext(Dispatchers.IO) { getInputStream().use { stream -> block(stream) } }

    override suspend fun getOutputStream(append: Boolean): OutputStream =
        withContext(Dispatchers.IO) {
            BufferedOutputStream(SshSessionManager.openOutputStream(connectionId, path, append))
        }

    override fun getAbsolutePath(): String = "ssh://$connectionId$path"

    override suspend fun length(): Long =
        withContext(Dispatchers.IO) {
            runCatching {
                    SshSessionManager.withSftp(connectionId) { sftp ->
                        val attrs = sftp.stat(path)
                        attrs.size
                    }
                }
                .getOrElse { size }
        }

    override suspend fun delete(): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                    SshSessionManager.withSftp(connectionId) { sftp ->
                        if (directory) {
                            deleteRecursively(sftp, path)
                        } else {
                            sftp.rm(path)
                        }
                    }
                }
                .isSuccess
        }

    private fun deleteRecursively(sftp: ChannelSftp, target: String) {
        val entries: List<Any?> = sftp.ls(target).toList()
        for (raw in entries) {
            val entry = raw as? ChannelSftp.LsEntry ?: continue
            val childName = entry.filename
            if (childName == "." || childName == "..") continue

            val childPath = if (target == "/") "/$childName" else "$target/$childName"
            if (entry.attrs.isDir) {
                deleteRecursively(sftp, childPath)
            } else {
                sftp.rm(childPath)
            }
        }
        sftp.rmdir(target)
    }

    override suspend fun toUri(): Uri = Uri.parse(getAbsolutePath())

    override suspend fun getMimeType(context: Context): String? {
        val extension = getExtension()
        if (extension.isEmpty()) return null

        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.lowercase())
    }

    override suspend fun renameTo(string: String): Boolean =
        withContext(Dispatchers.IO) {
            if (string.isBlank()) return@withContext false

            val parentPath = path.substringBeforeLast('/', "")
            val newPath = if (parentPath.isEmpty()) "/$string" else "$parentPath/$string"

            val renamed =
                runCatching { SshSessionManager.withSftp(connectionId) { it.rename(path, newPath) } }.isSuccess

            if (renamed) {
                path = normalizeRemotePath(newPath)
                name = string
            }
            renamed
        }

    override suspend fun hasChild(name: String): Boolean =
        withContext(Dispatchers.IO) {
            val target = childPath(name)
            runCatching { SshSessionManager.withSftp(connectionId) { it.stat(target) } }.isSuccess
        }

    override suspend fun createChild(createFile: Boolean, name: String): FileObject? =
        withContext(Dispatchers.IO) {
            if (name.isBlank()) throw IllegalArgumentException("Name cannot be blank")

            val childName = name.trim()
            val targetPath = childPath(childName)

            val created =
                runCatching {
                        SshSessionManager.withSftp(connectionId) { sftp ->
                            if (createFile) {
                                sftp.put(ByteArrayInputStream(ByteArray(0)), targetPath).close()
                            } else {
                                sftp.mkdir(targetPath)
                            }
                        }
                    }
                    .isSuccess

            if (created) {
                SshFileObject(
                    connectionId = connectionId,
                    path = targetPath,
                    name = childName,
                    directory = !createFile,
                )
            } else {
                null
            }
        }

    override fun canWrite(): Boolean = true

    override fun canRead(): Boolean = true

    override fun canExecute(): Boolean = true

    override suspend fun lastModified(): Long? =
        withContext(Dispatchers.IO) {
            runCatching {
                    SshSessionManager.withSftp(connectionId) { sftp ->
                        sftp.stat(path).mTime.toLong() * 1000L
                    }
                }
                .getOrElse { modified }
                .takeIf { it > 0L }
        }

    override suspend fun getChild(name: String): FileObject? =
        withContext(Dispatchers.IO) {
            val target = childPath(name)
            runCatching {
                    SshSessionManager.withSftp(connectionId) { sftp ->
                        val attrs = sftp.stat(target)
                        SshFileObject(
                            connectionId = connectionId,
                            path = target,
                            name = name,
                            directory = attrs.isDir,
                            size = attrs.size,
                            modified = attrs.mTime.toLong() * 1000L,
                            link = attrs.isLink,
                        )
                    }
                }
                .getOrNull()
        }

    override suspend fun readText(): String = readText(Charsets.UTF_8)

    override suspend fun readText(charset: Charset): String =
        withContext(Dispatchers.IO) { useInputStream { it.readBytes().toString(charset) } }

    override suspend fun writeText(content: String, charset: Charset): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                    SshSessionManager.withSftp(connectionId) { sftp ->
                        sftp.put(ByteArrayInputStream(content.toByteArray(charset)), path).close()
                    }
                }
                .isSuccess
        }

    override fun isSymlink(): Boolean = link

    override fun toString(): String = getAbsolutePath()

    override fun equals(other: Any?): Boolean {
        if (other !is SshFileObject) return false
        return other.connectionId == connectionId && other.path == path
    }

    override fun hashCode(): Int = 31 * connectionId.hashCode() + path.hashCode()
}
