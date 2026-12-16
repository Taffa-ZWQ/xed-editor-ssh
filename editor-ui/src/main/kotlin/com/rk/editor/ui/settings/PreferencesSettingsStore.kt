package com.rk.editor.ui.settings

import android.content.Context
import com.rk.editor.ui.theme.EditorThemes

/**
 * [SettingsStore] backed by SharedPreferences.
 *
 * Every read is defensive: a missing or malformed value falls back to the corresponding default instead of throwing, so
 * a corrupted preference file cannot brick the editor.
 */
public class PreferencesSettingsStore(
    context: Context,
    fileName: String = "xed-settings",
) : SettingsStore {
    private val prefs = context.applicationContext.getSharedPreferences(fileName, Context.MODE_PRIVATE)

    override fun load(): EditorSettings {
        val defaults = EditorSettings()
        return EditorSettings(
                themeId = prefs.getString(KEY_THEME, defaults.themeId) ?: defaults.themeId,
                fontSize = prefs.getFloat(KEY_FONT_SIZE, defaults.fontSize),
                showLineNumbers = prefs.getBoolean(KEY_LINE_NUMBERS, defaults.showLineNumbers),
                wordWrap = prefs.getBoolean(KEY_WORD_WRAP, defaults.wordWrap),
                sidebarWidth = prefs.getInt(KEY_SIDEBAR_WIDTH, defaults.sidebarWidth),
                boldText = prefs.getBoolean(KEY_BOLD_TEXT, defaults.boldText),
                workspacePath = prefs.getString(KEY_WORKSPACE, defaults.workspacePath),
                backdropDim = prefs.getFloat(KEY_BACKDROP_DIM, defaults.backdropDim),
                surfaceOpacity = prefs.getFloat(KEY_SURFACE_OPACITY, defaults.surfaceOpacity),
                autoHideExplorer = prefs.getBoolean(KEY_AUTO_HIDE, defaults.autoHideExplorer),
                tabSize = prefs.getInt(KEY_TAB_SIZE, defaults.tabSize),
                showKeyBar = prefs.getBoolean(KEY_KEY_BAR, defaults.showKeyBar),
                sshHost = prefs.getString(KEY_SSH_HOST, defaults.sshHost) ?: defaults.sshHost,
                sshPort = prefs.getInt(KEY_SSH_PORT, defaults.sshPort),
                sshUser = prefs.getString(KEY_SSH_USER, defaults.sshUser) ?: defaults.sshUser,
                sshPassword = prefs.getString(KEY_SSH_PASSWORD, defaults.sshPassword) ?: defaults.sshPassword,
                recentFiles =
                    prefs.getString(KEY_RECENT, null)?.split("\n")?.filter { it.isNotBlank() }
                        ?: defaults.recentFiles,
            )
            .normalized()
    }

    override fun save(settings: EditorSettings): Unit {
        val normalized = settings.normalized()
        prefs
            .edit()
            .putString(KEY_THEME, normalized.themeId.ifEmpty { EditorThemes.DEFAULT_ID })
            .putFloat(KEY_FONT_SIZE, normalized.fontSize)
            .putBoolean(KEY_LINE_NUMBERS, normalized.showLineNumbers)
            .putBoolean(KEY_WORD_WRAP, normalized.wordWrap)
            .putInt(KEY_SIDEBAR_WIDTH, normalized.sidebarWidth)
            .putBoolean(KEY_BOLD_TEXT, normalized.boldText)
            .putString(KEY_WORKSPACE, normalized.workspacePath)
            .putFloat(KEY_BACKDROP_DIM, normalized.backdropDim)
            .putFloat(KEY_SURFACE_OPACITY, normalized.surfaceOpacity)
            .putBoolean(KEY_AUTO_HIDE, normalized.autoHideExplorer)
            .putInt(KEY_TAB_SIZE, normalized.tabSize)
            .putBoolean(KEY_KEY_BAR, normalized.showKeyBar)
            .putString(KEY_SSH_HOST, normalized.sshHost)
            .putInt(KEY_SSH_PORT, normalized.sshPort)
            .putString(KEY_SSH_USER, normalized.sshUser)
            .putString(KEY_SSH_PASSWORD, normalized.sshPassword)
            .putString(KEY_RECENT, normalized.recentFiles.joinToString("\n"))
            .apply()
    }

    private companion object {
        const val KEY_THEME: String = "theme"
        const val KEY_FONT_SIZE: String = "fontSize"
        const val KEY_LINE_NUMBERS: String = "showLineNumbers"
        const val KEY_WORD_WRAP: String = "wordWrap"
        const val KEY_SIDEBAR_WIDTH: String = "sidebarWidth"
        const val KEY_BOLD_TEXT: String = "boldText"
        const val KEY_WORKSPACE: String = "workspacePath"
        const val KEY_BACKDROP_DIM: String = "backdropDim"
        const val KEY_SURFACE_OPACITY: String = "surfaceOpacity"
        const val KEY_AUTO_HIDE: String = "autoHideExplorer"
        const val KEY_TAB_SIZE: String = "tabSize"
        const val KEY_KEY_BAR: String = "showKeyBar"
        const val KEY_SSH_HOST: String = "sshHost"
        const val KEY_SSH_PORT: String = "sshPort"
        const val KEY_SSH_USER: String = "sshUser"
        const val KEY_SSH_PASSWORD: String = "sshPassword"
        const val KEY_RECENT: String = "recentFiles"
    }
}
