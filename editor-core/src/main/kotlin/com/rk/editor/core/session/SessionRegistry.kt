package com.rk.editor.core.session

import com.rk.editor.core.io.FileSource

/**
 * Keeps one [EditorSession] per [FileSource.path] so that reopening a file resumes the same buffer.
 *
 * Not thread safe: callers must confine it to a single dispatcher, or wrap it in their own synchronisation.
 */
public class SessionRegistry {
    private val sessions: LinkedHashMap<String, EditorSession> = LinkedHashMap()

    /** Currently open sessions in open order. */
    public val openSessions: List<EditorSession> get() = sessions.values.toList()

    /** Number of open sessions. */
    public val size: Int get() = sessions.size

    /** Returns the existing session for [file] or opens a new one. */
    public fun open(file: FileSource): EditorSession = sessions.getOrPut(file.path) { EditorSession(file) }

    /** Looks up a session by its [FileSource.path]. */
    public fun find(path: String): EditorSession? = sessions[path]

    /** Drops the session for [path]; in-memory edits are discarded. */
    public fun close(path: String): Boolean = sessions.remove(path) != null

    /** Drops every session. */
    public fun closeAll(): Unit = sessions.clear()
}
