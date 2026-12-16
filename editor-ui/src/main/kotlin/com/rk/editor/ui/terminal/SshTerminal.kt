package com.rk.editor.ui.terminal

import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import java.io.InputStream
import java.io.InputStreamReader
import java.util.Properties
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Connection lifecycle of the built-in terminal. */
public sealed interface TerminalStatus {
    public data object Idle : TerminalStatus

    public data object Connecting : TerminalStatus

    public data object Connected : TerminalStatus

    public data object Closed : TerminalStatus

    public data class Failed(val message: String) : TerminalStatus
}

/**
 * Minimal SSH shell driven by JSch.
 *
 * Output is exposed as a [StateFlow] of already rendered text: escape sequences are stripped here so the UI can stay a
 * plain text field. Reads happen on a daemon thread, writes are fire-and-forget.
 */
public class SshTerminal {
    private val outputState = MutableStateFlow("")
    private val statusState = MutableStateFlow<TerminalStatus>(TerminalStatus.Idle)

    /** Everything the host has printed, newest text appended at the end. */
    public val output: StateFlow<String> = outputState.asStateFlow()

    public val status: StateFlow<TerminalStatus> = statusState.asStateFlow()

    private var session: Session? = null
    private var shell: ChannelShell? = null

    /** Opens a shell on [host]; replaces any existing connection. */
    public fun connect(host: String, port: Int, user: String, password: String) {
        disconnect()
        outputState.value = ""
        statusState.value = TerminalStatus.Connecting

        Thread {
                try {
                    val jsch = JSch()
                    val created = jsch.getSession(user, host, port)
                    if (password.isNotEmpty()) created.setPassword(password)
                    // Trust-on-first-use: a portable editor cannot ship known_hosts.
                    created.setConfig(Properties().apply { put("StrictHostKeyChecking", "no") })
                    created.timeout = CONNECT_TIMEOUT_MS
                    created.connect()

                    val channel = created.openChannel("shell") as ChannelShell
                    channel.setPtyType("xterm-256color", COLUMNS, ROWS, 0, 0)
                    val incoming = channel.inputStream
                    channel.connect()

                    session = created
                    shell = channel
                    statusState.value = TerminalStatus.Connected
                    pump(incoming)
                } catch (error: Exception) {
                    val message = error.message?.takeIf { it.isNotBlank() } ?: "无法连接"
                    statusState.value = TerminalStatus.Failed(message)
                    cleanup()
                }
            }
            .apply { isDaemon = true }
            .start()
    }

    /** Sends raw characters (a command plus `\r`, or a control code). */
    public fun send(text: String) {
        val stream = runCatching { shell?.outputStream }.getOrNull() ?: return
        runCatching {
            stream.write(text.toByteArray(Charsets.UTF_8))
            stream.flush()
        }
    }

    /** Wipes the visible scrollback without touching the connection. */
    public fun clear() {
        outputState.value = ""
    }

    /** Closes the channel and session, ignoring errors on an already dead link. */
    public fun disconnect() {
        runCatching { shell?.disconnect() }
        cleanup()
    }

    private fun cleanup() {
        runCatching { session?.disconnect() }
        shell = null
        session = null
    }

    private fun pump(stream: InputStream) {
        val decoder = InputStreamReader(stream, Charsets.UTF_8)
        val buffer = CharArray(4096)
        try {
            while (true) {
                val read = decoder.read(buffer)
                if (read < 0) break
                if (read > 0) append(String(buffer, 0, read))
            }
        } catch (_: Exception) {
            // Stream closed by disconnect() or by the remote side.
        } finally {
            if (statusState.value == TerminalStatus.Connected) statusState.value = TerminalStatus.Closed
        }
    }

    private fun append(chunk: String) {
        val cleaned = ANSI.replace(chunk, "")
        val next = outputState.value + cleaned
        outputState.value = if (next.length > MAX_CHARS) next.takeLast(MAX_CHARS) else next
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS: Int = 15000
        const val COLUMNS: Int = 110
        const val ROWS: Int = 40
        const val MAX_CHARS: Int = 40000

        /** CSI / OSC sequences plus bare carriage returns, which the plain text view cannot honour. */
        val ANSI: Regex = Regex("\u001B\\[[0-9;?]*[ -/]*[@-~]|\u001B\\][^\u0007]*\u0007|\u001B[()][A-Za-z0-9]|\r")
    }
}
