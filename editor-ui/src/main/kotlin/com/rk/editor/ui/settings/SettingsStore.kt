package com.rk.editor.ui.settings

/**
 * Persistence boundary for [EditorSettings].
 *
 * Implementations are expected to be cheap to call from the main thread; the default [PreferencesSettingsStore] uses
 * SharedPreferences, and tests can use [InMemorySettingsStore].
 */
public interface SettingsStore {
    /** Reads the stored settings, returning defaults when nothing has been saved yet. */
    public fun load(): EditorSettings

    /** Persists [settings], replacing any previous value. */
    public fun save(settings: EditorSettings)
}

/** Non-persistent store, useful for tests and for previewing the UI. */
public class InMemorySettingsStore(initial: EditorSettings = EditorSettings()) : SettingsStore {
    private var current: EditorSettings = initial

    override fun load(): EditorSettings = current

    override fun save(settings: EditorSettings): Unit {
        current = settings
    }
}
