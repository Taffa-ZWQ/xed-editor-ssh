package com.rk.remote

import java.io.InputStream
import java.io.OutputStream

/**
 * A shell that runs outside the app process, for example an SSH channel.
 *
 * [input] carries data coming from the remote side and [output] receives what the user types, matching the order
 * expected by `TerminalSession.setExternalStreams`.
 */
interface RemoteShell {
    val input: InputStream
    val output: OutputStream

    fun resize(columns: Int, rows: Int)

    fun close()
}

/**
 * Registered by the SSH feature so the terminal can host remote sessions without depending on it.
 *
 * Returns `null` when the connection could not be opened.
 */
object RemoteShellRegistry {
    var open: ((connectionId: String) -> RemoteShell?)? = null
}
