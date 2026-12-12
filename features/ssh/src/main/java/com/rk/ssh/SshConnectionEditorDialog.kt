package com.rk.ssh

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.rk.resources.getString
import com.rk.resources.strings
import java.util.UUID

/** Create or edit a saved connection. */
@Composable
fun SshConnectionEditorDialog(
    initial: SshConnection?,
    onDismiss: () -> Unit,
    onSaved: (SshConnection) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var host by remember { mutableStateOf(initial?.host ?: "") }
    var port by remember { mutableStateOf((initial?.port ?: 22).toString()) }
    var username by remember { mutableStateOf(initial?.username ?: "") }
    var authType by remember { mutableStateOf(initial?.authType ?: SshAuthType.PASSWORD) }
    var password by remember { mutableStateOf(initial?.password ?: "") }
    var privateKey by remember { mutableStateOf(initial?.privateKey ?: "") }
    var passphrase by remember { mutableStateOf(initial?.passphrase ?: "") }
    var remotePath by remember { mutableStateOf(initial?.remotePath ?: "/") }
    var error by remember { mutableStateOf<String?>(null) }

    fun save() {
        val portValue = port.trim().toIntOrNull()

        val validationError =
            when {
                name.isBlank() -> strings.ssh_name_required
                host.isBlank() -> strings.ssh_host_required
                portValue == null || portValue !in 1..65535 -> strings.ssh_invalid_port
                username.isBlank() -> strings.ssh_username_required
                authType == SshAuthType.PASSWORD && password.isEmpty() -> strings.ssh_password_required
                authType == SshAuthType.PRIVATE_KEY && privateKey.isBlank() -> strings.ssh_key_required
                else -> null
            }

        if (validationError != null) {
            error = validationError.getString()
            return
        }

        val connection =
            SshConnection(
                id = initial?.id ?: UUID.randomUUID().toString(),
                name = name.trim(),
                host = host.trim(),
                port = portValue ?: 22,
                username = username.trim(),
                authType = authType,
                password = password,
                privateKey = privateKey,
                passphrase = passphrase,
                remotePath = normalizeRemotePath(remotePath),
            )

        SshConnectionStore.save(connection)
        // Credentials or host may have changed, so drop any cached session for this connection.
        SshSessionManager.disconnect(connection.id)
        onSaved(connection)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, tonalElevation = 6.dp) {
            Column(
                modifier = Modifier.padding(24.dp).heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text =
                        (if (initial == null) strings.ssh_new_connection else strings.ssh_edit_connection).getString(),
                    style = MaterialTheme.typography.titleLarge,
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.ssh_name.getString()) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text(strings.ssh_host.getString()) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = port,
                    onValueChange = { port = it.filter { char -> char.isDigit() } },
                    label = { Text(strings.ssh_port.getString()) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(strings.ssh_username.getString()) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(text = strings.ssh_auth.getString(), style = MaterialTheme.typography.labelLarge)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = authType == SshAuthType.PASSWORD,
                        onClick = { authType = SshAuthType.PASSWORD },
                        label = { Text(strings.ssh_auth_password.getString()) },
                    )
                    FilterChip(
                        selected = authType == SshAuthType.PRIVATE_KEY,
                        onClick = { authType = SshAuthType.PRIVATE_KEY },
                        label = { Text(strings.ssh_auth_key.getString()) },
                    )
                }

                if (authType == SshAuthType.PASSWORD) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(strings.ssh_password.getString()) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    OutlinedTextField(
                        value = privateKey,
                        onValueChange = { privateKey = it },
                        label = { Text(strings.ssh_private_key.getString()) },
                        placeholder = { Text(strings.ssh_private_key_hint.getString()) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text(strings.ssh_passphrase_optional.getString()) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                OutlinedTextField(
                    value = remotePath,
                    onValueChange = { remotePath = it },
                    label = { Text(strings.ssh_remote_path.getString()) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                error?.let { message ->
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(strings.cancel.getString()) }
                    TextButton(onClick = { save() }) { Text(strings.save.getString()) }
                }
            }
        }
    }
}
