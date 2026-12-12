package com.rk.editor.core.io

/**
 * Location-agnostic handle to something the editor can open.
 *
 * Implementations are intentionally dumb: they expose text IO plus a little metadata and never leak platform types such
 * as [java.io.File], Android [android.net.Uri] or an SFTP channel. Adding a remote backend therefore requires no change
 * to the document or session layers.
 */
public interface FileSource {
    /** Short display name. */
    public val name: String

    /** Stable, unique locator used as the session registry key. */
    public val path: String

    /** True when the target currently exists. */
    public fun exists(): Boolean

    /** True when the target is a directory. */
    public fun isDirectory(): Boolean

    /** Reads the whole content as UTF-8 text. */
    public fun readText(): String

    /** Overwrites the whole content with UTF-8 [text]. */
    public fun writeText(text: String): Unit

    /** Lists immediate children; empty for non-directories. */
    public fun children(): List<FileSource>

    /** Last modification timestamp in epoch milliseconds. */
    public fun lastModified(): Long

    /** Size in bytes, or `0` when unknown. */
    public fun sizeBytes(): Long
}
