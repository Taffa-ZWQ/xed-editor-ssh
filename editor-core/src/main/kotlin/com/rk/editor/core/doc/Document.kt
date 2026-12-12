package com.rk.editor.core.doc

import java.util.concurrent.CopyOnWriteArrayList

/**
 * In-memory text document owned by a single [EditorSession].
 *
 * The class deliberately holds no Android, Compose or SSH types: it is the pure data half of the editor and can be
 * exercised from plain JVM tests. All mutations go through [replace] so that every change produces a [TextChange].
 */
public class Document(
    initialText: String = "",
    public val id: DocumentId = DocumentId.random(),
) {
    private val buffer: StringBuilder = StringBuilder(initialText)
    private val listeners: CopyOnWriteArrayList<(TextChange) -> Unit> = CopyOnWriteArrayList()

    private var version: Long = 0L
    private var savedVersion: Long = 0L

    /** Full document content. */
    public val text: String get() = buffer.toString()

    /** Length in UTF-16 code units. */
    public val length: Int get() = buffer.length

    /** Monotonically increasing revision counter. */
    public val revision: Long get() = version

    /** True when [revision] differs from the revision captured by [markSaved]. */
    public val isDirty: Boolean get() = version != savedVersion

    /**
     * Replaces the `[start, end)` range with [inserted] and notifies listeners.
     *
     * @throws IllegalArgumentException when the range is not a valid slice of the current content.
     */
    public fun replace(start: Int, end: Int, inserted: String): TextChange {
        require(start >= 0) { "start must be >= 0 but was $start" }
        require(end <= buffer.length) { "end must be <= length ${buffer.length} but was $end" }
        require(start <= end) { "start $start must be <= end $end" }

        val removed = buffer.substring(start, end)
        buffer.replace(start, end, inserted)
        version++

        val change = TextChange.Replace(start, end, removed, inserted)
        if (!change.isEmpty) {
            listeners.forEach { it(change) }
        }
        return change
    }

    /** Inserts [text] at [offset]. */
    public fun insert(offset: Int, text: String): TextChange = replace(offset, offset, text)

    /** Deletes `[start, end)`. */
    public fun delete(start: Int, end: Int): TextChange = replace(start, end, "")

    /** Marks the current revision as persisted. */
    public fun markSaved(): Unit {
        savedVersion = version
    }

    /** Registers a listener invoked after every non-empty change. */
    public fun addListener(listener: (TextChange) -> Unit): Unit {
        listeners.add(listener)
    }

    /** Removes a listener previously registered with [addListener]. */
    public fun removeListener(listener: (TextChange) -> Unit): Unit {
        listeners.remove(listener)
    }
}
