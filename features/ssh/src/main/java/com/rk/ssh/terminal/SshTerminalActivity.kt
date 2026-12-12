package com.rk.ssh.terminal

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.rk.theme.XedTheme

/** Hosts the interactive terminal of a saved SSH connection. */
class SshTerminalActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_CONNECTION_ID = "connection_id"
        const val EXTRA_START_PATH = "start_path"
        const val EXTRA_COMMAND = "command"

        fun intent(
            context: Context,
            connectionId: String,
            startPath: String? = null,
            command: String? = null,
        ): Intent {
            val intent =
                Intent(context, SshTerminalActivity::class.java)
                    .putExtra(EXTRA_CONNECTION_ID, connectionId)
            if (startPath != null) intent.putExtra(EXTRA_START_PATH, startPath)
            if (command != null) intent.putExtra(EXTRA_COMMAND, command)
            return intent
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val connectionId = intent.getStringExtra(EXTRA_CONNECTION_ID)
        if (connectionId.isNullOrBlank()) {
            finish()
            return
        }
        val startPath = intent.getStringExtra(EXTRA_START_PATH)
        val command = intent.getStringExtra(EXTRA_COMMAND)

        enableEdgeToEdge()
        setContent {
            XedTheme {
                SshTerminalScreen(
                    connectionId = connectionId,
                    startPath = startPath,
                    initialCommand = command,
                    onClose = { finish() },
                )
            }
        }
    }
}
