package com.rk.editor.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.json.JSONObject

/**
 * Complete colour set for the editor shell and the code surface.
 *
 * Every field is explicit so that a theme can be described by data alone, which keeps custom themes loadable from JSON
 * without touching Kotlin code.
 */
@Immutable
public data class EditorPalette(
    val background: Color,
    val sidebar: Color,
    val panel: Color,
    val tabActive: Color,
    val tabInactive: Color,
    val border: Color,
    val text: Color,
    val textMuted: Color,
    val accent: Color,
    val currentLine: Color,
    val selection: Color,
    val caret: Color,
    val gutterText: Color,
    val error: Color,
    val warning: Color,
    val keyword: Color,
    val comment: Color,
    val string: Color,
    val number: Color,
)

/**
 * A named editor theme.
 *
 * Themes are plain values: register one with [EditorThemes.register] to make it selectable, or build one from JSON with
 * [EditorTheme.fromJson] to support user supplied themes.
 */
@Immutable
public data class EditorTheme(
    val id: String,
    val displayName: String,
    val dark: Boolean,
    val palette: EditorPalette,
    val backdrop: EditorBackdrop = EditorBackdrop(),
) {
    /** Serialises this theme to the JSON shape accepted by [fromJson]. */
    public fun toJson(): String {
        val colors = JSONObject()
        colors.put("background", palette.background.toHex())
        colors.put("sidebar", palette.sidebar.toHex())
        colors.put("panel", palette.panel.toHex())
        colors.put("tabActive", palette.tabActive.toHex())
        colors.put("tabInactive", palette.tabInactive.toHex())
        colors.put("border", palette.border.toHex())
        colors.put("text", palette.text.toHex())
        colors.put("textMuted", palette.textMuted.toHex())
        colors.put("accent", palette.accent.toHex())
        colors.put("currentLine", palette.currentLine.toHex())
        colors.put("selection", palette.selection.toHex())
        colors.put("caret", palette.caret.toHex())
        colors.put("gutterText", palette.gutterText.toHex())
        colors.put("error", palette.error.toHex())
        colors.put("warning", palette.warning.toHex())
        colors.put("keyword", palette.keyword.toHex())
        colors.put("comment", palette.comment.toHex())
        colors.put("string", palette.string.toHex())
        colors.put("number", palette.number.toHex())

        return JSONObject()
            .put("id", id)
            .put("name", displayName)
            .put("dark", dark)
            .put("colors", colors)
            .put("backdrop", backdropJson())
            .toString(2)
    }

    /** Serialises [backdrop] into the shape accepted by [fromJson]. */
    private fun backdropJson(): JSONObject =
        JSONObject()
            .put(
                "type",
                when (backdrop.type) {
                    EditorBackdrop.Kind.Image -> "image"
                    EditorBackdrop.Kind.Video -> "video"
                    EditorBackdrop.Kind.None -> "none"
                },
            )
            .put("path", backdrop.path)
            .put("dim", backdrop.dim.toDouble())

    public companion object {
        /**
         * Builds a theme from JSON produced by [toJson] or written by hand.
         *
         * Missing colours fall back to the matching value of [VsCodeThemes.Dark] so a partial theme is still usable.
         */
        public fun fromJson(json: String): EditorTheme {
            val root = JSONObject(json)
            val colors = root.optJSONObject("colors") ?: JSONObject()
            val fallback = VsCodeThemes.Dark.palette

            fun pick(key: String, default: Color): Color {
                val raw = colors.optString(key, "")
                return if (raw.isEmpty()) default else parseColor(raw)
            }

            val palette =
                EditorPalette(
                    background = pick("background", fallback.background),
                    sidebar = pick("sidebar", fallback.sidebar),
                    panel = pick("panel", fallback.panel),
                    tabActive = pick("tabActive", fallback.tabActive),
                    tabInactive = pick("tabInactive", fallback.tabInactive),
                    border = pick("border", fallback.border),
                    text = pick("text", fallback.text),
                    textMuted = pick("textMuted", fallback.textMuted),
                    accent = pick("accent", fallback.accent),
                    currentLine = pick("currentLine", fallback.currentLine),
                    selection = pick("selection", fallback.selection),
                    caret = pick("caret", fallback.caret),
                    gutterText = pick("gutterText", fallback.gutterText),
                    error = pick("error", fallback.error),
                    warning = pick("warning", fallback.warning),
                    keyword = pick("keyword", fallback.keyword),
                    comment = pick("comment", fallback.comment),
                    string = pick("string", fallback.string),
                    number = pick("number", fallback.number),
                )

            val backdropObject = root.optJSONObject("backdrop")
            val backdrop =
                EditorBackdrop(
                    type =
                        when (backdropObject?.optString("type")?.lowercase()) {
                            "image" -> EditorBackdrop.Kind.Image
                            "video" -> EditorBackdrop.Kind.Video
                            else -> EditorBackdrop.Kind.None
                        },
                    path = backdropObject?.optString("path").orEmpty(),
                    dim = backdropObject?.optDouble("dim", 0.55)?.toFloat() ?: 0.55f,
                )

            return EditorTheme(
                id = root.optString("id").ifEmpty { "custom-" + Integer.toHexString(json.hashCode()) },
                displayName = root.optString("name").ifEmpty { "Custom theme" },
                dark = root.optBoolean("dark", true),
                palette = palette,
                backdrop = backdrop,
            )
        }
    }
}

/** Parses `#RRGGBB`, `#AARRGGBB` or bare hex into a Compose [Color]. */
internal fun parseColor(raw: String): Color {
    val hex = raw.trim().removePrefix("#")
    val argb =
        when (hex.length) {
            6 -> 0xFF000000L or hex.toLong(16)
            8 -> hex.toLong(16)
            else -> throw IllegalArgumentException("Unsupported colour literal: $raw")
        }
    return Color(argb)
}

/** Formats a [Color] back to `#AARRGGBB`. */
internal fun Color.toHex(): String = "#%08X".format(toArgb())
