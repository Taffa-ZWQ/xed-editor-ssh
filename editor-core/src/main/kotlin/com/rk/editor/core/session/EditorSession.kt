package com.rk.editor.core.session

import com.rk.editor.core.doc.Document
import com.rk.editor.core.doc.DocumentHistory
import com.rk.editor.core.doc.TextChange
import com.rk.editor.core.io.FileSource

/** Outcome of [EditorSession.save]. */
public enum class SaveResult {
    /** Content was written back to the source. */
    SAVED,

    /** Nothing to do: the document had no unsaved changes. */
    NO_CHANGES,

    /** The file changed on disk since it was opened; caller must decide how to resolve it. */
    CONFLICT,
}

/**
 * Binds a [Document] to a [FileSource] and owns its undo history.
 *
 * Sessions are cheap value holders; concurrency and lifecycle belong to the caller (a ViewModel or the session
 * registry).
 */
public class EditorSession(public val file: FileSource) {
    /** Backing document, seeded from [file] or empty when the file does not exist yet. */
    public val document: Document = Document(readInitialText())

    /** Undo/redo history for [document]. */
    public val history: DocumentHistory = DocumentHistory(document)

    private var diskStamp: Long = file.lastModified()

    /** True when [document] has edits that were not persisted. */
    public val hasUnsavedChanges: Boolean get() = document.isDirty

    /** Applies an edit and records it in [history]. */
    public fun edit(start: Int, end: Int, inserted: String): TextChange {
        val change = document.replace(start, end, inserted)
        history.record(change)
        return change
    }

    /** Reverts the most recent edit. */
    public fun undo(): Boolean = history.undo()

    /** Re-applies the most recently undone edit. */
    public fun redo(): Boolean = history.redo()

    /**
     * Persists [document] to [file].
     *
     * @param force when true, an on-disk modification is overwritten instead of reported as [SaveResult.CONFLICT].
     */
    public fun save(force: Boolean = false): SaveResult {
        if (!document.isDirty) return SaveResult.NO_CHANGES
        if (!force && file.exists() && file.lastModified() != diskStamp) return SaveResult.CONFLICT
        file.writeText(document.text)
        document.markSaved()
        diskStamp = file.lastModified()
        return SaveResult.SAVED
    }

    /** Discards in-memory state and re-reads [file] from its source. */
    public fun reload(): Unit {
        document.replace(0, document.length, readInitialText())
        document.markSaved()
        history.clear()
        diskStamp = file.lastModified()
    }

    private fun readInitialText(): String = if (file.exists() && !file.isDirectory()) file.readText() else ""
}
