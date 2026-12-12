package com.rk.xedlite

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.rk.editor.core.io.LocalFileSource
import com.rk.editor.ui.controller.EditorController
import com.rk.editor.ui.screen.EditorScreen
import com.rk.editor.ui.settings.PreferencesSettingsStore
import java.io.File

/**
 * Entry point of the from-scratch editor.
 *
 * Nothing from the legacy `core:main` module is referenced: the app is just this Activity, [EditorScreen], and the
 * `:editor-core` domain model underneath.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val workspace = File(getExternalFilesDir(null), "workspace").apply { mkdirs() }
        seedWorkspace(workspace)

        val controller = EditorController(settingsStore = PreferencesSettingsStore(this))
        val root = LocalFileSource(workspace)

        setContent {
            EditorScreen(controller = controller, root = root)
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
