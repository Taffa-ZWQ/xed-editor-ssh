package com.rk.settings.terminal

import androidx.activity.compose.LocalActivity
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rk.DefaultScope
import com.rk.components.SettingsItem
import com.rk.components.compose.preferences.base.PreferenceGroup
import com.rk.components.compose.preferences.base.PreferenceLayout
import com.rk.exec.TerminalCommand
import com.rk.exec.isTerminalInstalled
import com.rk.exec.launchTerminal
import com.rk.exec.ubuntuProcess
import com.rk.exec.terminate
import com.rk.file.child
import com.rk.file.localBinDir
import com.rk.resources.strings
import com.rk.terminal.setupTerminalFiles
import com.rk.utils.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ManagedPackage(val id: String, val label: Int, val description: Int)

private val managedPackages =
    listOf(
        ManagedPackage("rust", strings.package_manager_rust, strings.package_manager_rust_desc),
        ManagedPackage(
            "rust-android",
            strings.package_manager_rust_android,
            strings.package_manager_rust_android_desc,
        ),
        ManagedPackage("node", strings.package_manager_node, strings.package_manager_node_desc),
        ManagedPackage("python", strings.package_manager_python, strings.package_manager_python_desc),
        ManagedPackage("git", strings.package_manager_git, strings.package_manager_git_desc),
        ManagedPackage(
            "build-tools",
            strings.package_manager_build_tools,
            strings.package_manager_build_tools_desc,
        ),
    )

/** Guard for names typed into the custom package field, so nothing unexpected reaches the shell. */
private val packageNameRegex = Regex("[A-Za-z0-9][A-Za-z0-9+._-]*")

/** Keeps the dialog log bounded on very chatty installs. */
private const val MAX_LOG_CHARS = 200_000

private data class InstallState(
    val id: String,
    val title: String,
    val log: String = "",
    val running: Boolean = true,
    val success: Boolean? = null,
    val cancelled: Boolean = false,
)

/**
 * Installs developer toolchains inside the terminal sandbox.
 *
 * Installs run in-app through `xpkg` and stream their output into a dialog, or can be handed over to the terminal for
 * an interactive session. Rust is installed with rustup, the official Rust installer.
 */
@Composable
fun PackageManagerScreen() {
    val activity = LocalActivity.current as? AppCompatActivity
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var terminalReady by remember { mutableStateOf<Boolean?>(null) }
    var installed by remember { mutableStateOf<Set<String>>(emptySet()) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var installState by remember { mutableStateOf<InstallState?>(null) }
    var runningProcess by remember { mutableStateOf<Process?>(null) }
    var customName by remember { mutableStateOf("") }

    // Refresh after returning from the terminal, where an install may have run.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) refreshKey++
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(refreshKey) {
        val ready = isTerminalInstalled()
        terminalReady = ready
        installed = if (ready) installedPackages() else emptySet()
    }

    fun refreshInstalled() {
        scope.launch {
            installed = if (isTerminalInstalled()) installedPackages() else emptySet()
        }
    }

    fun startInstall(id: String, title: String) {
        if (terminalReady != true) return

        installState = InstallState(id = id, title = title)
        // Survives leaving the settings screen so a long apt/rustup install is not cancelled by navigation.
        DefaultScope.launch {
            var exitCode = -1
            try {
                withContext(Dispatchers.IO) {
                    setupTerminalFiles()

                    val xpkg = localBinDir().child("xpkg").absolutePath
                    // Merge stderr into stdout so the dialog shows apt/rustup errors too. The package name is passed
                    // as a positional argument, never interpolated into the script.
                    val process =
                        ubuntuProcess(
                            command =
                                listOf(
                                    "/bin/bash",
                                    "-c",
                                    "exec 2>&1; exec \"\$1\" install \"\$2\"",
                                    "xpkg",
                                    xpkg,
                                    id,
                                )
                        )
                    runningProcess = process

                    val reader = process.inputStream.bufferedReader()
                    val buffer = StringBuilder()

                    while (true) {
                        val line = reader.readLine() ?: break
                        buffer.append(line).append('\n')
                        if (buffer.length > MAX_LOG_CHARS) {
                            buffer.delete(0, buffer.length - MAX_LOG_CHARS / 2)
                        }
                        val text = buffer.toString()
                        withContext(Dispatchers.Main) {
                            installState = installState?.copy(log = text)
                        }
                    }

                    exitCode = process.waitFor()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    val current = installState ?: return@withContext
                    installState =
                        current.copy(log = current.log + "\n" + (e.message ?: e.toString()))
                }
            }

            runningProcess = null
            val current = installState
            val cancelled = current?.cancelled == true
            installState =
                current?.copy(running = false, success = if (cancelled) null else exitCode == 0)
            refreshInstalled()
            if (!cancelled) {
                toast(
                    if (exitCode == 0) {
                        strings.package_manager_install_done
                    } else {
                        strings.package_manager_install_failed
                    }
                )
            }
        }
    }

    fun installInTerminal(id: String, title: String) {
        runningProcess?.terminate()
        runningProcess = null
        installState = null

        activity?.let {
            launchTerminal(
                activity = it,
                terminalCommand =
                    TerminalCommand(
                        sandbox = true,
                        exe = "/bin/bash",
                        args = arrayOf(localBinDir().child("xpkg").absolutePath, "install", id),
                        id = title,
                        terminatePreviousSession = true,
                    ),
            )
        }
    }

    PreferenceLayout(label = stringResource(strings.package_manager), backArrowVisible = true) {
        Text(
            text = stringResource(strings.package_manager_desc),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        if (terminalReady == false) {
            PreferenceGroup {
                SettingsItem(
                    label = stringResource(strings.package_manager_terminal_required),
                    showSwitch = false,
                    onClick = {
                        activity?.let {
                            launchTerminal(
                                activity = it,
                                terminalCommand =
                                    TerminalCommand(
                                        sandbox = true,
                                        exe = "/bin/bash",
                                        args = arrayOf(),
                                        id = context.getString(strings.package_manager),
                                        terminatePreviousSession = true,
                                    ),
                            )
                        }
                    },
                )
            }
        } else {
            PreferenceGroup(heading = stringResource(strings.package_manager_tools)) {
                managedPackages.forEach { pkg ->
                    val isInstalled = pkg.id in installed

                    SettingsItem(
                        label = stringResource(pkg.label),
                        description =
                            stringResource(pkg.description) +
                                "\n" +
                                stringResource(
                                    if (isInstalled) {
                                        strings.package_manager_installed
                                    } else {
                                        strings.package_manager_not_installed
                                    }
                                ),
                        showSwitch = false,
                        endWidget = {
                            TextButton(
                                onClick = {
                                    startInstall(pkg.id, context.getString(pkg.label))
                                }
                            ) {
                                Text(
                                    text =
                                        stringResource(
                                            if (isInstalled) {
                                                strings.package_manager_reinstall
                                            } else {
                                                strings.package_manager_install
                                            }
                                        )
                                )
                            }
                        },
                    )
                }
            }

            PreferenceGroup(
                heading = stringResource(strings.package_manager_custom),
                description = stringResource(strings.package_manager_custom_desc),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        label = { Text(stringResource(strings.package_manager_custom_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = {
                                val name = customName.trim()
                                if (packageNameRegex.matches(name).not()) {
                                    toast(strings.package_manager_custom_invalid)
                                } else {
                                    customName = name
                                    startInstall(name, name)
                                }
                            }
                        ) {
                            Text(stringResource(strings.package_manager_install))
                        }
                    }
                }
            }
        }

        PreferenceGroup(heading = stringResource(strings.package_manager_cli)) {
            SettingsItem(
                label = "xpkg",
                description = stringResource(strings.package_manager_cli_desc),
                showSwitch = false,
                onClick = {
                    activity?.let {
                        launchTerminal(
                            activity = it,
                            terminalCommand =
                                TerminalCommand(
                                    sandbox = true,
                                    exe = "/bin/bash",
                                    args = arrayOf(),
                                    id = "xpkg",
                                    terminatePreviousSession = false,
                                ),
                        )
                    }
                },
            )
        }
    }

    installState?.let { state ->
        val success = state.success

        AlertDialog(
            onDismissRequest = { if (!state.running) installState = null },
            title = { Text(state.title) },
            text = {
                Column(modifier = Modifier.heightIn(max = 300.dp)) {
                    if (state.running) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else if (success != null) {
                        Text(
                            text =
                                stringResource(
                                    if (success) {
                                        strings.package_manager_install_done
                                    } else {
                                        strings.package_manager_install_failed
                                    }
                                ),
                            color =
                                if (success) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }

                    val scroll = rememberScrollState()
                    LaunchedEffect(state.log.length) { scroll.animateScrollTo(scroll.maxValue) }

                    Text(
                        text = state.log.ifEmpty { stringResource(strings.package_manager_installing) },
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(top = 8.dp).verticalScroll(scroll),
                    )
                }
            },
            confirmButton = {
                if (state.running) {
                    TextButton(
                        onClick = {
                            runningProcess?.terminate()
                            runningProcess = null
                            installState = installState?.copy(running = false, cancelled = true)
                            refreshInstalled()
                        }
                    ) {
                        Text(stringResource(strings.package_manager_cancel))
                    }
                } else {
                    TextButton(onClick = { installState = null }) {
                        Text(stringResource(strings.package_manager_close))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { installInTerminal(state.id, state.title) }) {
                    Text(stringResource(strings.package_manager_install_terminal))
                }
            },
        )
    }
}

/** Reads `xpkg status` from the sandbox, returning the ids that are already installed. */
private suspend fun installedPackages(): Set<String> =
    withContext(Dispatchers.IO) {
        runCatching {
                setupTerminalFiles()

                val xpkg = localBinDir().child("xpkg")
                val process = ubuntuProcess(command = listOf("/bin/bash", xpkg.absolutePath, "status"))
                val output = process.inputStream.bufferedReader().use { it.readText() }
                process.waitFor()

                output
                    .lineSequence()
                    .mapNotNull { line ->
                        val parts = line.trim().split('=')
                        if (parts.size == 2 && parts[1] == "1") parts[0] else null
                    }
                    .toSet()
            }
            .getOrDefault(emptySet())
    }
