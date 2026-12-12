package com.rk.editor.core.doc

import java.util.UUID

/** Stable identity for a single [Document] instance. */
public data class DocumentId(public val value: String) {
    public companion object {
        /** Creates a random identifier. */
        public fun random(): DocumentId = DocumentId(UUID.randomUUID().toString())
    }
}
