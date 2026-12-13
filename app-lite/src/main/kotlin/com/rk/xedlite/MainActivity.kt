package com.rk.xedlite

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import com.rk.editor.core.io.LocalFileSource
import com.rk.editor.ui.controller.EditorController
import com.rk.editor.ui.screen.EditorScreen
import com.rk.editor.ui.settings.PreferencesSettingsStore
import com.rk.editor.ui.theme.EditorThemes
import java.io.File

/**
 * Entry point of the from-scratch editor.
 *
 * The workspace root is state, not a constant: picking a folder in the settings page swaps the root in place, so the
 * explorer refreshes without recreating the Activity.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val settingsStore = PreferencesSettingsStore(this)
        // Restore imported themes before the callback is wired, so loading does not write back to disk.
        val themePrefs = getSharedPreferences("xed-themes", MODE_PRIVATE)
        themePrefs.getStringSet("custom", emptySet())?.forEach { json ->
            runCatching { EditorThemes.loadJson(json) }
        }
        EditorThemes.onCustomThemesChanged = { themes ->
            themePrefs.edit().putStringSet("custom", themes.map { it.toJson() }.toSet()).apply()
        }

        val controller = EditorController(settingsStore = settingsStore)

        val defaultWorkspace = File(getExternalFilesDir(null), "workspace").apply { mkdirs() }
        seedWorkspace(defaultWorkspace)

        // A stored path may point at a folder the user has since deleted or lost access to.
        val stored = settingsStore.load().workspacePath?.takeIf { File(it).isDirectory }
        val rootState = mutableStateOf(LocalFileSource(stored ?: defaultWorkspace.absolutePath))

        setContent {
            val applyWorkspace: (String) -> Unit = { path ->
                settingsStore.save(settingsStore.load().copy(workspacePath = path))
                rootState.value = LocalFileSource(path)
            }

            EditorScreen(
                controller = controller,
                root = rootState.value,
                onWorkspaceChange = applyWorkspace,
                onResetWorkspace = { applyWorkspace(defaultWorkspace.absolutePath) },
            )
        }
    }

    private fun seedWorkspace(workspace: File): Unit {
        if (workspace.listFiles()?.isNotEmpty() == true) return
        File(workspace, "hello.kt").writeText(SAMPLE)
        File(workspace, "notes.md").writeText(NOTES)
        File(workspace, "src").mkdirs()
        File(workspace, "src/main.kt").writeText(SAMPLE)
    }

    private companion object {
        const val SAMPLE: String = "fun main() {\n    println(\"Hello from Xed Lite\")\n}\n"
        const val NOTES: String = "# Notes\n\nEdit me, then hit save.\n"
    }
}
