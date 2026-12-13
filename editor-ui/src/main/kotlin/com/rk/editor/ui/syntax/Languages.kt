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
            // JVM
            "kt" to "source.kotlin",
            "kts" to "source.kotlin",
            "java" to "source.java",
            // Data / markup
            "json" to "source.json",
            "jsonc" to "source.json",
            "md" to "text.html.markdown",
            "markdown" to "text.html.markdown",
            "xml" to "text.xml",
            "html" to "text.html.basic",
            "htm" to "text.html.basic",
            "css" to "source.css",
            "yml" to "source.yaml",
            "yaml" to "source.yaml",
            "toml" to "source.toml",
            "ini" to "source.ini",
            "conf" to "source.ini",
            "cfg" to "source.ini",
            "properties" to "source.ini",
            "diff" to "source.diff",
            "patch" to "source.diff",
            // Systems
            "rs" to "source.rust",
            "c" to "source.c",
            "h" to "source.c",
            "cpp" to "source.cpp",
            "cc" to "source.cpp",
            "cxx" to "source.cpp",
            "hpp" to "source.cpp",
            "go" to "source.go",
            // Scripts / query
            "py" to "source.python",
            "sh" to "source.shell",
            "bash" to "source.shell",
            "zsh" to "source.shell",
            "sql" to "source.sql",
        )

    private val displayByScope: Map<String, String> =
        mapOf(
            "source.kotlin" to "Kotlin",
            "source.java" to "Java",
            "source.json" to "JSON",
            "text.html.markdown" to "Markdown",
            "text.xml" to "XML",
            "text.html.basic" to "HTML",
            "source.css" to "CSS",
            "source.yaml" to "YAML",
            "source.toml" to "TOML",
            "source.ini" to "INI",
            "source.diff" to "Diff",
            "source.rust" to "Rust",
            "source.c" to "C",
            "source.cpp" to "C++",
            "source.go" to "Go",
            "source.python" to "Python",
            "source.shell" to "Shell",
            "source.sql" to "SQL",
        )

    /** TextMate scope for [fileName], or null when the editor should stay plain. */
    public fun scopeFor(fileName: String): String? = scopeForExtension(fileName.substringAfterLast('.', ""))

    /** TextMate scope for a bare [extension] (without the dot). */
    public fun scopeForExtension(extension: String): String? {
        val key = extension.lowercase()
        if (key.isEmpty()) return null
        return scopesByExtension[key]
    }

    /** Human readable language name used in the status bar. */
    public fun displayName(scope: String?): String {
        if (scope == null) return "纯文本"
        return displayByScope[scope] ?: "纯文本"
    }
}
