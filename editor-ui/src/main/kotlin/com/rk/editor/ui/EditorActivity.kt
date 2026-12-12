package com.rk.editor.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.rk.editor.core.io.LocalFileSource
import com.rk.editor.ui.controller.EditorController
import com.rk.editor.ui.screen.EditorScreen
import java.io.File

/**
 * Standalone entry point for the rebuilt editor.
 *
 * It runs beside the legacy MainActivity so the new shell can be exercised on-device without touching existing
 * behaviour. Everything it needs is a directory to browse: today the app private workspace, later any [FileSource]
 * backend.
 */
public class EditorActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val workspace = File(getExternalFilesDir(null), "workspace").apply { mkdirs() }
        seedWorkspace(workspace)

        val controller = EditorController()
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
