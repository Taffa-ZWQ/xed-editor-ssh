package com.rk.ssh

import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.UserInfo
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Properties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Owns the live JSch sessions for every saved connection.
 *
 * A single [Session] is shared per connection; SFTP metadata operations are serialized through one channel because
 * [ChannelSftp] is not thread safe. File contents are streamed over dedicated channels that are closed together with
 * the stream, so long running transfers never block the file tree.
 */
object SshSessionManager {

    private const val CONNECT_TIMEOUT_MS = 20_000

    private val sessions = mutableMapOf<String, Session>()
    private val sftpChannels = mutableMapOf<String, ChannelSftp>()

    /** Serializes all metadata operations performed on the shared SFTP channel. */
    private val sftpLock = Mutex()

    fun connectionOrThrow(connectionId: String): SshConnection =
        SshConnectionStore.get(connectionId) ?: throw IOException("Unknown SSH connection")

    @Synchronized
    fun sessionFor(connectionId: String): Session {
        val connection = connectionOrThrow(connectionId)

        sessions[connectionId]?.let { session ->
            if (session.isConnected) return session
            runCatching { session.disconnect() }
            sessions.remove(connectionId)
        }

        val jsch = JSch()
        if (connection.authType == SshAuthType.PRIVATE_KEY) {
            val passphrase = connection.passphrase.takeIf { it.isNotEmpty() }?.toByteArray()
            jsch.addIdentity("xed-key", connection.privateKey.toByteArray(), null, passphrase)
        }

        val session = jsch.getSession(connection.username, connection.host, connection.port)
        if (connection.authType == SshAuthType.PASSWORD) {
            session.setPassword(connection.password)
        }

        session.setUserInfo(PasswordUserInfo(connection))
        session.setConfig(
            Properties().apply {
                put("StrictHostKeyChecking", "no")
                put(
                    "PreferredAuthentications",
                    when (connection.authType) {
                        SshAuthType.PASSWORD -> "password,keyboard-interactive,publickey"
                        SshAuthType.PRIVATE_KEY -> "publickey,keyboard-interactive,password"
                    },
                )
            }
        )
        session.serverAliveInterval = 30_000
        session.connect(CONNECT_TIMEOUT_MS)

        sessions[connectionId] = session
        return session
    }

    @Synchronized
    private fun sharedSftp(connectionId: String): ChannelSftp {
        sftpChannels[connectionId]?.let { channel ->
            if (channel.isConnected) return channel
            sftpChannels.remove(connectionId)
        }

        val channel = sessionFor(connectionId).openChannel("sftp") as ChannelSftp
        channel.connect(CONNECT_TIMEOUT_MS)
        sftpChannels[connectionId] = channel
        return channel
    }

    /** Runs a blocking SFTP operation on the shared channel. Must be called from an IO dispatcher. */
    suspend fun <T> withSftp(connectionId: String, block: (ChannelSftp) -> T): T =
        sftpLock.withLock { block(sharedSftp(connectionId)) }

    /** Runs a blocking SFTP operation; the caller is responsible for being on a background thread. */
    fun <T> withSftpBlocking(connectionId: String, block: (ChannelSftp) -> T): T = block(sharedSftp(connectionId))

    fun openInputStream(connectionId: String, path: String): InputStream {
        val channel = sessionFor(connectionId).openChannel("sftp") as ChannelSftp
        channel.connect(CONNECT_TIMEOUT_MS)
        return try {
            OwnedInputStream(channel.get(path), channel)
        } catch (e: Exception) {
            runCatching { channel.disconnect() }
            throw e
        }
    }

    fun openOutputStream(connectionId: String, path: String, append: Boolean): OutputStream {
        val channel = sessionFor(connectionId).openChannel("sftp") as ChannelSftp
        channel.connect(CONNECT_TIMEOUT_MS)
        return try {
            val mode = if (append) ChannelSftp.APPEND else ChannelSftp.OVERWRITE
            OwnedOutputStream(channel.put(path, mode), channel)
        } catch (e: Exception) {
            runCatching { channel.disconnect() }
            throw e
        }
    }

    /**
     * Opens an interactive shell channel for [connectionId].
     *
     * The pty is requested with the initial [columns]/[rows] so the remote shell starts with a sane size; later resizes
     * are forwarded through [SshShell.resize].
     */
    fun openShell(connectionId: String, columns: Int, rows: Int): SshShell {
        val channel = sessionFor(connectionId).openChannel("shell") as ChannelShell
        val widthPixels = columns * 8
        val heightPixels = rows * 16
        channel.setPtyType("xterm-256color", columns, rows, widthPixels, heightPixels)
        runCatching { channel.setEnv("TERM", "xterm-256color") }
        channel.connect(CONNECT_TIMEOUT_MS)

        return SshShell(channel, channel.inputStream, channel.outputStream)
    }

    /** Releases the connection; the next operation reconnects lazily. */
    @Synchronized
    fun disconnect(connectionId: String) {
        sftpChannels.remove(connectionId)?.let { runCatching { it.disconnect() } }
        sessions.remove(connectionId)?.let { runCatching { it.disconnect() } }
    }

    @Synchronized
    fun disconnectAll() {
        sftpChannels.keys.toList().forEach { disconnect(it) }
        sessions.keys.toList().forEach { disconnect(it) }
    }

    private class PasswordUserInfo(private val connection: SshConnection) : UserInfo {
        override fun getPassphrase(): String = connection.passphrase

        override fun getPassword(): String = connection.password

        override fun promptPassword(message: String?): Boolean = connection.password.isNotEmpty()

        override fun promptPassphrase(message: String?): Boolean = connection.passphrase.isNotEmpty()

        override fun promptYesNo(message: String?): Boolean = true

        override fun showMessage(message: String?) {}
    }

    private class OwnedInputStream(
        stream: InputStream,
        private val channel: ChannelSftp,
    ) : java.io.FilterInputStream(stream) {
        override fun close() {
            try {
                super.close()
            } finally {
                runCatching { channel.disconnect() }
            }
        }
    }

    private class OwnedOutputStream(
        stream: OutputStream,
        private val channel: ChannelSftp,
    ) : java.io.FilterOutputStream(stream) {
        override fun close() {
            try {
                super.close()
            } finally {
                runCatching { channel.disconnect() }
            }
        }
    }
}

/** A connected shell channel plus its IO streams. */
class SshShell(
    private val channel: ChannelShell,
    val input: InputStream,
    val output: OutputStream,
) {
    fun resize(columns: Int, rows: Int) {
        runCatching { channel.setPtySize(columns, rows, columns * 8, rows * 16) }
    }

    fun close() {
        runCatching { channel.disconnect() }
        runCatching { input.close() }
        runCatching { output.close() }
    }
}

/** Convenience helper that exposes the configured (or login) directory of a connection as a file tree root. */
suspend fun remoteRoot(connection: SshConnection, path: String = connection.remotePath): SshFileObject =
    withContext(Dispatchers.IO) {
        val requested = normalizeRemotePath(path)

        val resolved =
            SshSessionManager.withSftp(connection.id) { sftp ->
                val direct = runCatching { sftp.stat(requested) }.getOrNull()
                if (direct != null) {
                    requested to direct
                } else {
                    val home = sftp.home
                    home to sftp.stat(home)
                }
            }

        SshFileObject(
            connectionId = connection.id,
            path = resolved.first,
            name = connection.label,
            directory = resolved.second.isDir,
            size = resolved.second.size,
            modified = resolved.second.mTime.toLong() * 1000L,
            link = resolved.second.isLink,
        )
    }
