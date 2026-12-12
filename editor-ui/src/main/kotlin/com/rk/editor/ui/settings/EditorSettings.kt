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
) {
    /** Returns a copy with [fontSize] clamped into the supported range. */
    public fun normalized(): EditorSettings = copy(fontSize = fontSize.coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE))

    public companion object {
        public const val MIN_FONT_SIZE: Float = 10f
        public const val MAX_FONT_SIZE: Float = 24f
        public const val DEFAULT_FONT_SIZE: Float = 13f

        /** Intermediate stops for a slider spanning [MIN_FONT_SIZE]..[MAX_FONT_SIZE] in whole steps. */
        public const val FONT_SIZE_STEPS: Int = 13
    }
}
