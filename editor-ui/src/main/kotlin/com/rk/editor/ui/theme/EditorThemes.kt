package com.rk.editor.ui.theme

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Theme registry.
 *
 * Built-in themes are always present; additional themes can be registered at runtime through [register] or loaded from
 * JSON with [loadJson]. [revision] bumps on every change so Compose UI can observe it.
 */
public object EditorThemes {
    /** Id of the theme used when nothing else is selected. */
    public const val DEFAULT_ID: String = "vscode-dark"

    private val builtInThemes: List<EditorTheme> = listOf(VsCodeThemes.Dark, VsCodeThemes.Light)
    private val customThemes: CopyOnWriteArrayList<EditorTheme> = CopyOnWriteArrayList()

    private val revisionFlow: MutableStateFlow<Int> = MutableStateFlow(0)

    /** Increments whenever the theme list changes. */
    public val revision: StateFlow<Int> = revisionFlow.asStateFlow()

    /**
     * Invoked whenever the custom theme list changes, so a host can persist it.
     *
     * Fires on register, unregister and [loadJson]; the host is expected to serialise [custom] with
     * [EditorTheme.toJson].
     */
    public var onCustomThemesChanged: ((List<EditorTheme>) -> Unit)? = null

    /** Themes that ship with the editor. */
    public fun builtIn(): List<EditorTheme> = builtInThemes

    /** Themes registered at runtime. */
    public fun custom(): List<EditorTheme> = customThemes.toList()

    /** Built-in and custom themes, in that order. */
    public fun all(): List<EditorTheme> = builtInThemes + customThemes

    /** Finds a theme by id, or null when unknown. */
    public fun byId(id: String): EditorTheme? = all().firstOrNull { it.id == id }

    /** Finds a theme by id, falling back to [VsCodeThemes.Dark]. */
    public fun resolve(id: String?): EditorTheme = id?.let { byId(it) } ?: VsCodeThemes.Dark

    private fun notifyCustomThemesChanged(): Unit {
        onCustomThemesChanged?.invoke(custom())
    }

    /** Adds or replaces a custom theme. */
    public fun register(theme: EditorTheme): Unit {
        customThemes.removeAll { it.id == theme.id }
        customThemes.add(theme)
        revisionFlow.value++
        notifyCustomThemesChanged()
    }

    /** Removes a custom theme; built-in themes cannot be unregistered. */
    public fun unregister(id: String): Boolean {
        val removed = customThemes.removeAll { it.id == id }
        if (removed) {
            revisionFlow.value++
            notifyCustomThemesChanged()
        }
        return removed
    }

    /** Parses [json] with [EditorTheme.fromJson], registers the result and returns it. */
    public fun loadJson(json: String): EditorTheme {
        val theme = EditorTheme.fromJson(json)
        register(theme)
        return theme
    }
}
