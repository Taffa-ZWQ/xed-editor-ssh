package com.rk.editor.ui.theme

import androidx.compose.runtime.Immutable

/**
 * Optional picture or video painted behind the code surface.
 *
 * A backdrop is part of a theme, so importing a theme JSON is enough to bring a wallpaper along with it. The editor
 * background is drawn with partial alpha on top of it, which keeps syntax colours readable.
 */
@Immutable
public data class EditorBackdrop(
    val type: Kind = Kind.None,
    /** Absolute file path of the picture or video; ignored when [type] is [Kind.None]. */
    val path: String = "",
    /** Black scrim on top of the media, 0 = none, 1 = fully black. */
    val dim: Float = 0.55f,
) {
    /** Kind of media used as backdrop. */
    public enum class Kind {
        None,
        Image,
        Video,
    }

    /** True when there is actually something to render. */
    public val isActive: Boolean get() = type != Kind.None && path.isNotEmpty()

    public companion object {
        /** Backdrop used when a theme does not define one. */
        public val DISABLED: EditorBackdrop = EditorBackdrop()
    }
}
