package com.rk.editor.ui.syntax

/**
 * Maps file names to TextMate scope names.
 *
 * Only grammars bundled in `assets/textmate/languages.json` can be used; unknown extensions fall back to plain text.
 */
public object Languages {
    /** Scope shown for files without a matching grammar. */
    public const val PLAIN_TEXT: String = "text.plain"

    private val scopesByExtension: Map<String, String> =
        mapOf(
            "kt" to "source.kotlin",
            "kts" to "source.kotlin",
            "java" to "source.java",
            "json" to "source.json",
            "jsonc" to "source.json",
            "md" to "text.html.markdown",
            "markdown" to "text.html.markdown",
            "xml" to "text.xml",
            "py" to "source.python",
            "sh" to "source.shell",
            "bash" to "source.shell",
            "zsh" to "source.shell",
        )

    private val displayByScope: Map<String, String> =
        mapOf(
            "source.kotlin" to "Kotlin",
            "source.java" to "Java",
            "source.json" to "JSON",
            "text.html.markdown" to "Markdown",
            "text.xml" to "XML",
            "source.python" to "Python",
            "source.shell" to "Shell",
        )

    /** TextMate scope for [fileName], or null when the editor should stay plain. */
    public fun scopeFor(fileName: String): String? {
        val extension = fileName.substringAfterLast('.', "").lowercase()
        if (extension.isEmpty()) return null
        return scopesByExtension[extension]
    }

    /** Human readable language name used in the status bar. */
    public fun displayName(scope: String?): String {
        if (scope == null) return "纯文本"
        return displayByScope[scope] ?: "纯文本"
    }
}
