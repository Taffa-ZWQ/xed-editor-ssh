package com.rk.editor.core.doc

/**
 * A single mutation applied to a [Document].
 *
 * Offsets are UTF-16 code unit indices into the document text, matching [String] semantics.
 */
public sealed interface TextChange {
    /** Offset where the change begins. */
    public val start: Int

    /** Offset where the change ended in the pre-change document. */
    public val end: Int

    /** Text that was removed by this change. */
    public val removed: String

    /** Text that was inserted by this change. */
    public val inserted: String

    /** Number of characters added by this change. */
    public val insertedLength: Int get() = inserted.length

    /** Number of characters removed by this change. */
    public val removedLength: Int get() = removed.length

    /** True when this change does not modify the document. */
    public val isEmpty: Boolean get() = removedLength == 0 && insertedLength == 0

    /** Replaces the `[start, end)` range with [inserted]. */
    public data class Replace(
        override val start: Int,
        override val end: Int,
        override val removed: String,
        override val inserted: String,
    ) : TextChange

    public companion object {
        /** Creates a pure insertion of [text] at [offset]. */
        public fun insert(offset: Int, text: String): TextChange = Replace(offset, offset, "", text)

        /** Creates a pure deletion of `[start, end)` holding the [removed] text. */
        public fun delete(start: Int, end: Int, removed: String): TextChange = Replace(start, end, removed, "")
    }
}
