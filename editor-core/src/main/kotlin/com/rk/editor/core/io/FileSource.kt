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

    /**
     * Resolves the entry named [name] inside this directory.
     *
     * The entry is returned whether or not it exists yet, which is what lets callers create it afterwards. Returns null
     * when this source is not a directory or the name is not a plain file name.
     */
    public fun child(name: String): FileSource?

    /** Creates this entry as an empty file. Returns false when it already exists or failed. */
    public fun createFile(): Boolean

    /** Creates this entry as a directory (including missing parents). */
    public fun createDirectory(): Boolean

    /**
     * Renames this entry, keeping it in the same directory.
     *
     * Returns the relocated source, or null when the name is invalid or another entry already uses it.
     */
    public fun rename(newName: String): FileSource?

    /** Parent directory, or null at the filesystem root. */
    public fun parent(): FileSource?

    /** Deletes this entry, recursively for directories. */
    public fun delete(): Boolean
}
