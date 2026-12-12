package com.rk.editor.ui.controller

import com.rk.editor.core.io.FileSource
import com.rk.editor.core.session.EditorSession
import com.rk.editor.core.session.SaveResult
import com.rk.editor.core.session.SessionRegistry
import com.rk.editor.ui.settings.EditorSettings
import com.rk.editor.ui.settings.SettingsStore
import com.rk.editor.ui.state.EditorUiState
import com.rk.editor.ui.state.OpenDocument
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Owns [SessionRegistry] and exposes an immutable [EditorUiState] for Compose.
 *
 * The controller is UI-framework agnostic apart from the state container: it can be driven from an Activity, a
 * ViewModel or a test without touching Sora. When a [SettingsStore] is supplied, [updateSettings] persists every change
 * immediately.
 */
public class EditorController(
    private val registry: SessionRegistry = SessionRegistry(),
    private val settingsStore: SettingsStore? = null,
) {
    private val stateFlow: MutableStateFlow<EditorUiState> =
        MutableStateFlow(EditorUiState(settings = settingsStore?.load()?.normalized() ?: EditorSettings()))

    /** Observable editor state. */
    public val state: StateFlow<EditorUiState> = stateFlow.asStateFlow()

    /** Looks up the session backing [path]. */
    public fun session(path: String): EditorSession? = registry.find(path)

    /** The session shown in the code surface, if any. */
    public fun activeSession(): EditorSession? = stateFlow.value.activePath?.let { registry.find(it) }

    /** Text of the active document, or null when nothing is open. */
    public fun activeText(): String? = activeSession()?.document?.text

    /** Opens [file], reusing an existing session when the path is already open. */
    public fun open(file: FileSource): EditorSession {
        val isNew = registry.find(file.path) == null
        val session = registry.open(file)

        if (isNew) {
            val path = file.path
                      session.document.addListener { markDirty(path, session.hasUnsavedChanges) }
        }

        val entry = OpenDocument(path = file.path, title = file.name, dirty = session.hasUnsavedChanges)
        val current = stateFlow.value
        stateFlow.value =
            current.copy(
                documents = current.documents.filterNot { it.path == file.path } + entry,
                activePath = file.path,
            )
        return session
    }

    /** Closes the tab for [path], dropping unsaved edits. */
    public fun close(path: String): Unit {
        registry.close(path)
        val current = stateFlow.value
        val remaining = current.documents.filterNot { it.path == path }
        val nextActive = if (current.activePath == path) remaining.lastOrNull()?.path else current.activePath
        stateFlow.value = current.copy(documents = remaining, activePath = nextActive)
    }

    /** Switches the visible tab to [path]; ignored when the file is not open. */
    public fun select(path: String): Unit {
        if (registry.find(path) == null) return
        stateFlow.value = stateFlow.value.copy(activePath = path)
    }

    /** Updates the dirty flag shown in the tab strip. */
    public fun markDirty(path: String, dirty: Boolean): Unit {
        val current = stateFlow.value
        val index = current.documents.indexOfFirst { it.path == path }
        if (index < 0) return
        if (current.documents[index].dirty == dirty) return

        stateFlow.value =
            current.copy(
                documents =
                    current.documents.toMutableList().also { it[index] = it[index].copy(dirty = dirty) },
            )
    }

    /** Saves the active document. */
    public fun save(force: Boolean = false): SaveResult? {
        val session = activeSession() ?: return null
        val result = session.save(force)
        if (result == SaveResult.SAVED) {
            markDirty(session.file.path, false)
        }
        return result
    }

    /** Persists [text] as the active document content and saves it. */
    public fun saveFromText(text: String, force: Boolean = false): SaveResult? {
        val session = activeSession() ?: return null
        if (session.document.text != text) {
            session.document.replace(0, session.document.length, text)
        }
        return save(force)
    }

    /** Undoes the last edit of the active document. */
    public fun undo(): Boolean {
        val session = activeSession() ?: return false
        val applied = session.undo()
        if (applied) syncDirty(session)
        return applied
    }

    /** Redoes the last undone edit of the active document. */
    public fun redo(): Boolean {
        val session = activeSession() ?: return false
        val applied = session.redo()
        if (applied) syncDirty(session)
        return applied
    }

    /** Reloads the active document from disk, discarding in-memory edits. */
    public fun reload(): Unit {
        val session = activeSession() ?: return
        session.reload()
        syncDirty(session)
    }

    /** Replaces the whole settings object and persists it. */
    public fun setSettings(settings: EditorSettings): Unit {
        val normalized = settings.normalized()
        if (stateFlow.value.settings == normalized) return
        stateFlow.value = stateFlow.value.copy(settings = normalized)
        settingsStore?.save(normalized)
    }

    /** Applies [transform] to the current settings and persists the result. */
    public fun updateSettings(transform: (EditorSettings) -> EditorSettings): Unit {
        setSettings(transform(stateFlow.value.settings))
    }

    /** Switches the active theme by id. */
    public fun setTheme(id: String): Unit = updateSettings { it.copy(themeId = id) }

    /** Shows a transient message in the status bar. */
    public fun setMessage(message: String?): Unit {
        stateFlow.value = stateFlow.value.copy(statusMessage = message)
    }

    private fun syncDirty(session: EditorSession): Unit {
        markDirty(session.file.path, session.hasUnsavedChanges)
    }
}
