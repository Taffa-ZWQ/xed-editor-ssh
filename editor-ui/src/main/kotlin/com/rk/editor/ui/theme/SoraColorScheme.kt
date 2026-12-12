package com.rk.editor.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme

/**
 * Bridges an [EditorPalette] onto Sora's [EditorColorScheme].
 *
 * The palette is held behind a nullable field so that a super-constructor call to [applyDefault] can never observe a
 * half-built instance.
 */
internal class SoraColorScheme(palette: EditorPalette) : EditorColorScheme() {
    private var paletteRef: EditorPalette? = palette

    /** Re-paints this scheme with [palette]. */
    fun setPalette(palette: EditorPalette): Unit {
        paletteRef = palette
        paint(palette)
    }

    override fun applyDefault() {
        super.applyDefault()
        paletteRef?.let { paint(it) }
    }

    private fun paint(palette: EditorPalette): Unit {
        set(EditorColorScheme.WHOLE_BACKGROUND, palette.background)
        set(EditorColorScheme.TEXT_NORMAL, palette.text)
        set(EditorColorScheme.LINE_NUMBER_BACKGROUND, palette.sidebar)
        set(EditorColorScheme.LINE_NUMBER, palette.gutterText)
        set(EditorColorScheme.LINE_NUMBER_CURRENT, palette.text)
        set(EditorColorScheme.LINE_DIVIDER, palette.border)
        set(EditorColorScheme.CURRENT_LINE, palette.currentLine)
        set(EditorColorScheme.SELECTION_INSERT, palette.selection)
        set(EditorColorScheme.SELECTION_HANDLE, palette.accent)
        set(EditorColorScheme.KEYWORD, palette.keyword)
        set(EditorColorScheme.COMMENT, palette.comment)
        set(EditorColorScheme.OPERATOR, palette.text)
        set(EditorColorScheme.MATCHED_TEXT_BACKGROUND, palette.selection)
    }

    private fun set(type: Int, color: Color): Unit {
        setColor(type, color.toArgb())
    }
}
