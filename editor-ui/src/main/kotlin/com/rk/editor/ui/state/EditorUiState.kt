package com.rk.editor.ui.state

import androidx.compose.runtime.Immutable
import com.rk.editor.ui.settings.EditorSettings

/** One entry in the tab strip. */
@Immutable
public data class OpenDocument(
    val path: String,
    val title: String,
    val dirty: Boolean,
    val editable: Boolean = true,
)

/** Immutable snapshot of everything the editor shell needs to render. */
@Immutable
public data class EditorUiState(
    val documents: List<OpenDocument> = emptyList(),
    val activePath: String? = null,
    val settings: EditorSettings = EditorSettings(),
    val statusMessage: String? = null,
) {
    /** The document currently shown in the code surface, if any. */
    public val active: OpenDocument? get() = documents.firstOrNull { it.path == activePath }

    /** True when the active document has unsaved edits. */
    public val activeIsDirty: Boolean get() = active?.dirty == true

    /** Id of the theme currently in use. */
    public val themeId: String get() = settings.themeId
}
