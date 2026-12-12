package com.rk.ssh

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rk.activities.main.MainActivity
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.utils.toast
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow

/** Global entry points for the SSH dialogs, rendered by the dialog registered in [SshFeature]. */
object SshDialogs {
    private val _showWorkspace = MutableStateFlow(false)

    fun openWorkspace() {
        _showWorkspace.value = true
    }

    fun closeWorkspace() {
        _showWorkspace.value = false
    }

    internal fun workspaceFlow() = _showWorkspace
}

@Composable
fun SshWorkspaceDialogHost() {
    val show by SshDialogs.workspaceFlow().collectAsStateWithLifecycle()
    if (show) {
        SshWorkspaceDialog(onDismiss = { SshDialogs.closeWorkspace() })
    }
}

/** Lets the user pick a saved connection and opens it as a remote project in the drawer. */
@Composable
fun SshWorkspaceDialog(onDismiss: () -> Unit) {
    val connections by SshConnectionStore.connections.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var busy by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }

    fun open(connection: SshConnection) {
        if (busy) return
        busy = true
        scope.launch {
            runCatching { remoteRoot(connection) }
                .onSuccess { root ->
                    busy = false
                    onDismiss()
                    MainActivity.instance?.drawerViewModel?.addFileTreeTab(root, true)
                }
                .onFailure { error ->
                    busy = false
                    toast(
                        strings.ssh_connection_failed.getString() + ": " + (error.message ?: error.javaClass.simpleName)
                    )
                }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, tonalElevation = 6.dp) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Text(
                    text = strings.ssh_workspace.getString(),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                )

                if (busy) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.heightIn(max = 24.dp))
                        Text(text = strings.ssh_connecting.getString())
                    }
                }

                Column(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    if (connections.isEmpty()) {
                        Text(
                            text = strings.ssh_no_connections.getString(),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                        )
                    }

                    connections.forEach { connection ->
                        ListItem(
                            headlineContent = { Text(connection.label) },
                            supportingContent = { Text(connection.target) },
                            modifier =
                                Modifier.clickable(enabled = !busy) { open(connection) }
                                    .fillMaxWidth(),
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    TextButton(
                        onClick = { creating = true },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    ) {
                        Text(text = strings.ssh_new_connection.getString())
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text(text = strings.cancel.getString()) }
                }
            }
        }
    }

    if (creating) {
        SshConnectionEditorDialog(
            initial = null,
            onDismiss = { creating = false },
            onSaved = { connection ->
                creating = false
                open(connection)
            },
        )
    }
}
