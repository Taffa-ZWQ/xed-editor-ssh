package com.rk.editor.ui.theme

import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme
import org.eclipse.tm4e.core.internal.theme.Theme

/**
 * Bridges an [EditorPalette] onto Sora's [EditorColorScheme].
 *
 * Sora's TextMate analyzer encodes token colours as `fontStyleId + 255` instead of using palette slots, so any id at or
 * above [TOKEN_COLOR_OFFSET] has to be resolved against the active TextMate theme. Falling back to [TEXT_NORMAL] (rather
 * than the default transparent 0) is what keeps plain text visible when no TextMate theme is loaded yet.
 */
internal class SoraColorScheme(palette: EditorPalette) : EditorColorScheme() {
    private var paletteRef: EditorPalette? = palette
    private var textMateTheme: Theme? = null
    private var surfaceAlpha: Float = 1f

    /** Re-paints this scheme with [palette]. */
    fun setPalette(palette: EditorPalette): Unit {
        paletteRef = palette
        paint(palette)
    }

    /** Points token colour resolution at [theme]; pass null to fall back to the body colour. */
    fun setTextMateTheme(theme: Theme?): Unit {
        textMateTheme = theme
    }

    /**
     * Opacity of the code surface. Below 1 the theme backdrop shows through; 1 keeps it fully opaque.
     *
     * Exposed instead of a boolean so the settings page can offer a continuous slider.
     */
    fun setSurfaceOpacity(alpha: Float): Unit {
        val clamped = alpha.coerceIn(0.15f, 1f)
        if (surfaceAlpha == clamped) return
        surfaceAlpha = clamped
        paletteRef?.let { paint(it) }
    }

    override fun applyDefault() {
        super.applyDefault()
        paletteRef?.let { paint(it) }
    }

    override fun getColor(type: Int): Int {
        if (type >= TOKEN_COLOR_OFFSET) {
            val resolved = textMateTheme?.let { theme -> parseTokenColor(theme, type - TOKEN_COLOR_OFFSET) }
            return resolved ?: super.getColor(TEXT_NORMAL)
        }
        return super.getColor(type)
    }

    private fun paint(palette: EditorPalette): Unit {
        val surface = palette.background.copy(alpha = surfaceAlpha)
        val gutter = if (surfaceAlpha < 1f) surface else palette.sidebar

        set(EditorColorScheme.WHOLE_BACKGROUND, surface)
        set(EditorColorScheme.TEXT_NORMAL, palette.text)
        set(EditorColorScheme.LINE_NUMBER_BACKGROUND, gutter)
        set(EditorColorScheme.LINE_NUMBER, palette.gutterText)
        set(EditorColorScheme.LINE_NUMBER_CURRENT, palette.text)
        set(EditorColorScheme.LINE_DIVIDER, palette.border)
        set(EditorColorScheme.CURRENT_LINE, palette.currentLine)
        set(EditorColorScheme.SELECTION_INSERT, palette.caret)
        set(EditorColorScheme.SELECTION_HANDLE, palette.accent)
        set(EditorColorScheme.SELECTED_TEXT_BACKGROUND, palette.selection)
        set(EditorColorScheme.KEYWORD, palette.keyword)
        set(EditorColorScheme.COMMENT, palette.comment)
        set(EditorColorScheme.OPERATOR, palette.text)
        set(EditorColorScheme.MATCHED_TEXT_BACKGROUND, palette.selection)
    }

    private fun set(type: Int, color: Color): Unit {
        setColor(type, color.toArgb())
    }

    private fun parseTokenColor(theme: Theme, fontStyleId: Int): Int? {
        val raw = runCatching { theme.getColor(fontStyleId) }.getOrNull()
        if (raw.isNullOrBlank() || raw == "@default") return null
        return runCatching { AndroidColor.parseColor(raw) }.getOrNull()
    }

    private companion object {
        /** Sora encodes every TextMate token colour id as `fontStyleId + this offset`. */
        const val TOKEN_COLOR_OFFSET: Int = 255
    }
}
