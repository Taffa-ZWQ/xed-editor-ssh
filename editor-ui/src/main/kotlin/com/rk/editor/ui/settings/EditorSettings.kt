package com.rk.editor.ui.settings

import androidx.compose.runtime.Immutable
import com.rk.editor.ui.theme.EditorThemes

/**
 * User-tunable editor preferences.
 *
 * Settings are plain data: they can be persisted by any [SettingsStore], diffed cheaply by Compose, and passed around
 * without a Context.
 */
@Immutable
public data class EditorSettings(
    val themeId: String = EditorThemes.DEFAULT_ID,
    val fontSize: Float = DEFAULT_FONT_SIZE,
    val showLineNumbers: Boolean = true,
    val wordWrap: Boolean = false,
    val sidebarWidth: Int = DEFAULT_SIDEBAR_WIDTH,
    val boldText: Boolean = true,
    val workspacePath: String? = null,
    val backdropDim: Float = DEFAULT_BACKDROP_DIM,
    val surfaceOpacity: Float = DEFAULT_SURFACE_OPACITY,
    /** Collapse the explorer once the user starts editing; the activity bar brings it back. */
    val autoHideExplorer: Boolean = true,
    val tabSize: Int = DEFAULT_TAB_SIZE,
    val showKeyBar: Boolean = true,
    /** SSH target of the built-in terminal. Empty host means "not configured yet". */
    val sshHost: String = "",
    val sshPort: Int = DEFAULT_SSH_PORT,
    val sshUser: String = "root",
    val sshPassword: String = "",
    /** Absolute paths of recently opened files, most recent first. */
    val recentFiles: List<String> = emptyList(),
) {
    /** Returns a copy with every numeric field clamped into its supported range. */
    public fun normalized(): EditorSettings =
        copy(
            fontSize = fontSize.coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE),
            sidebarWidth = sidebarWidth.coerceIn(MIN_SIDEBAR_WIDTH, MAX_SIDEBAR_WIDTH),
            backdropDim = backdropDim.coerceIn(0f, 1f),
            surfaceOpacity = surfaceOpacity.coerceIn(0.15f, 1f),
            tabSize = tabSize.coerceIn(MIN_TAB_SIZE, MAX_TAB_SIZE),
            sshPort = sshPort.coerceIn(1, 65535),
            recentFiles = recentFiles.distinct().take(MAX_RECENT_FILES),
        )

    public companion object {
        public const val MIN_FONT_SIZE: Float = 10f
        public const val MAX_FONT_SIZE: Float = 24f
        public const val DEFAULT_FONT_SIZE: Float = 13f

        /** Intermediate stops for a slider spanning [MIN_FONT_SIZE]..[MAX_FONT_SIZE] in whole steps. */
        public const val FONT_SIZE_STEPS: Int = 13

        public const val MIN_SIDEBAR_WIDTH: Int = 96
        public const val MAX_SIDEBAR_WIDTH: Int = 300
        public const val DEFAULT_SIDEBAR_WIDTH: Int = 150

        /** The explorer width slider moves in 4dp steps. */
        public const val SIDEBAR_WIDTH_STEPS: Int = 50

        public const val DEFAULT_BACKDROP_DIM: Float = 0.20f
        public const val DEFAULT_SURFACE_OPACITY: Float = 0.55f

        public const val MIN_TAB_SIZE: Int = 2
        public const val MAX_TAB_SIZE: Int = 8
        public const val DEFAULT_TAB_SIZE: Int = 4
        public const val TAB_SIZE_STEPS: Int = 5
        public const val DEFAULT_SSH_PORT: Int = 22
        public const val MAX_RECENT_FILES: Int = 12
    }
}
