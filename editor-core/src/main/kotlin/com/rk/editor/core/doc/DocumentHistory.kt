package com.rk.editor.core.doc

/**
 * Linear undo/redo stack bound to a single [Document].
 *
 * Each entry stores the [TextChange] that produced it, which is enough to replay it forwards or backwards: undo
 * replaces the inserted slice with the removed text and redo does the opposite.
 */
public class DocumentHistory(
    private val document: Document,
    private val limit: Int = DEFAULT_LIMIT,
) {
    private val undoStack: ArrayDeque<TextChange> = ArrayDeque()
    private val redoStack: ArrayDeque<TextChange> = ArrayDeque()

    init {
        require(limit > 0) { "limit must be positive but was $limit" }
    }

    /** True when [undo] can be applied. */
    public val canUndo: Boolean get() = undoStack.isNotEmpty()

    /** True when [redo] can be applied. */
    public val canRedo: Boolean get() = redoStack.isNotEmpty()

    /** Number of changes currently held for undoing. */
    public val undoDepth: Int get() = undoStack.size

    /** Records [change] as the latest undoable step. */
    public fun record(change: TextChange): Unit {
        if (change.isEmpty) return
        undoStack.addLast(change)
        while (undoStack.size > limit) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    /** Reverts the most recent change. Returns false when there is nothing to undo. */
    public fun undo(): Boolean {
        val change = undoStack.removeLastOrNull() ?: return false
        document.replace(change.start, change.start + change.insertedLength, change.removed)
        redoStack.addLast(change)
        return true
    }

    /** Re-applies the most recently undone change. Returns false when there is nothing to redo. */
    public fun redo(): Boolean {
        val change = redoStack.removeLastOrNull() ?: return false
        document.replace(change.start, change.end, change.inserted)
        undoStack.addLast(change)
        return true
    }

    /** Drops every recorded step. */
    public fun clear(): Unit {
        undoStack.clear()
        redoStack.clear()
    }

    public companion object {
        /** Default maximum number of undoable steps. */
        public const val DEFAULT_LIMIT: Int = 200
    }
}
