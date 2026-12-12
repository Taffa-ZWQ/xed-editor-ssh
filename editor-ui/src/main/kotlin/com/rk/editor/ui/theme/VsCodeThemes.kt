package com.rk.editor.ui.theme

import androidx.compose.ui.graphics.Color

/** VS Code inspired palettes shipped with the editor. */
public object VsCodeThemes {
    /** VS Code "Dark+" (the default). */
    public val Dark: EditorTheme =
        EditorTheme(
            id = "vscode-dark",
            displayName = "VS Code Dark+",
            dark = true,
            palette =
                EditorPalette(
                    background = Color(0xFF1E1E1E),
                    sidebar = Color(0xFF252526),
                    panel = Color(0xFF2D2D30),
                    tabActive = Color(0xFF1E1E1E),
                    tabInactive = Color(0xFF2D2D2D),
                    border = Color(0xFF3C3C3C),
                    text = Color(0xFFD4D4D4),
                    textMuted = Color(0xFF858585),
                    accent = Color(0xFF007ACC),
                    currentLine = Color(0xFF2A2D2E),
                    selection = Color(0xFF264F78),
                    caret = Color(0xFFAEAFAD),
                    gutterText = Color(0xFF858585),
                    error = Color(0xFFF14C4C),
                    warning = Color(0xFFCCA700),
                    keyword = Color(0xFF569CD6),
                    comment = Color(0xFF6A9955),
                    string = Color(0xFFCE9178),
                    number = Color(0xFFB5CEA8),
                ),
        )

    /** VS Code "Light+". */
    public val Light: EditorTheme =
        EditorTheme(
            id = "vscode-light",
            displayName = "VS Code Light+",
            dark = false,
            palette =
                EditorPalette(
                    background = Color(0xFFFFFFFF),
                    sidebar = Color(0xFFF3F3F3),
                    panel = Color(0xFFF8F8F8),
                    tabActive = Color(0xFFFFFFFF),
                    tabInactive = Color(0xFFECECEC),
                    border = Color(0xFFE5E5E5),
                    text = Color(0xFF333333),
                    textMuted = Color(0xFF6E7681),
                    accent = Color(0xFF0066BF),
                    currentLine = Color(0xFFF5F5F5),
                    selection = Color(0xFFADD6FF),
                    caret = Color(0xFF000000),
                    gutterText = Color(0xFF237893),
                    error = Color(0xFFE51400),
                    warning = Color(0xFFBF8803),
                    keyword = Color(0xFF0000FF),
                    comment = Color(0xFF008000),
                    string = Color(0xFFA31515),
                    number = Color(0xFF098658),
                ),
        )
}
