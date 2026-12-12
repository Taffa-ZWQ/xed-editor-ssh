package com.rk.ssh

import android.content.Intent
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rk.activities.main.MainActivity
import com.rk.activities.terminal.Terminal
import com.rk.components.compose.preferences.base.PreferenceLayout
import com.rk.resources.drawables
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.utils.toast
import kotlinx.coroutines.launch

/** Settings page listing every saved SSH connection. */
@Composable
fun SshConnectionsScreen() {
    val connections by SshConnectionStore.connections.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var editing by remember { mutableStateOf<SshConnection?>(null) }
    var creating by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<SshConnection?>(null) }

    PreferenceLayout(
        label = strings.ssh_connections.getString(),
        actions = {
            IconButton(onClick = { creating = true }) {
                Icon(imageVector = Icons.Default.Add, contentDescription = strings.ssh_new_connection.getString())
            }
        },
    ) {
        Text(
            text = strings.ssh_desc.getString(),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        if (connections.isEmpty()) {
            Text(
                text = strings.ssh_no_connections.getString(),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(16.dp),
            )
        }

        connections.forEach { connection ->
            Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                ListItem(
                    headlineContent = { Text(connection.label) },
                    supportingContent = { Text(connection.target) },
                    trailingContent = {
                        Row {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        runCatching { remoteRoot(connection) }
                                            .onSuccess { root ->
                                                MainActivity.instance?.drawerViewModel?.addFileTreeTab(root, true)
                                            }
                                            .onFailure {
                                                toast(
                                                    strings.ssh_connection_failed.getString() +
                                                        ": " +
                                                        (it.message ?: it.javaClass.simpleName)
                                                )
                                            }
                                    }
                                }
                            ) {
                                Icon(
                                    painter = painterResource(drawables.folder),
                                    contentDescription = strings.ssh_workspace.getString(),
                                )
                            }

                            IconButton(
                                onClick = {
                                    context.startActivity(
                                        Intent(context, Terminal::class.java)
                                            .putExtra(Terminal.EXTRA_SSH_CONNECTION, connection.id)
                                            .putExtra(Terminal.EXTRA_SSH_NAME, connection.label.ifBlank { "SSH" })
                                    )
                                }
                            ) {
                                Icon(
                                    painter = painterResource(drawables.terminal),
                                    contentDescription = strings.ssh_terminal.getString(),
                                )
                            }

                            IconButton(onClick = { editing = connection }) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = strings.ssh_edit_connection.getString(),
                                )
                            }

                            IconButton(onClick = { pendingDelete = connection }) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = strings.ssh_delete_connection.getString(),
                                )
                            }
                        }
                    },
                )
            }
        }
    }

    if (creating) {
        SshConnectionEditorDialog(
            initial = null,
            onDismiss = { creating = false },
            onSaved = { creating = false },
        )
    }

    editing?.let { connection ->
        SshConnectionEditorDialog(
            initial = connection,
            onDismiss = { editing = null },
            onSaved = { editing = null },
        )
    }

    pendingDelete?.let { connection ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(strings.ssh_delete_connection.getString()) },
            text = { Text(strings.ssh_delete_connection_confirm.getString()) },
            confirmButton = {
                TextButton(
                    onClick = {
                        SshSessionManager.disconnect(connection.id)
                        SshConnectionStore.delete(connection.id)
                        pendingDelete = null
                        toast(strings.ssh_deleted)
                    }
                ) {
                    Text(strings.delete.getString())
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(strings.cancel.getString()) }
            },
        )
    }
}
