package com.rk.settings.terminal

import androidx.activity.compose.LocalActivity
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rk.components.SettingsItem
import com.rk.components.compose.preferences.base.PreferenceGroup
import com.rk.components.compose.preferences.base.PreferenceLayout
import com.rk.exec.TerminalCommand
import com.rk.exec.isTerminalInstalled
import com.rk.exec.launchTerminal
import com.rk.exec.ubuntuProcess
import com.rk.file.child
import com.rk.file.localBinDir
import com.rk.resources.strings
import com.rk.terminal.setupTerminalFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class ManagedPackage(val id: String, val label: Int, val description: Int)

private val managedPackages =
    listOf(
        ManagedPackage("rust", strings.package_manager_rust, strings.package_manager_rust_desc),
        ManagedPackage("node", strings.package_manager_node, strings.package_manager_node_desc),
        ManagedPackage("python", strings.package_manager_python, strings.package_manager_python_desc),
        ManagedPackage("git", strings.package_manager_git, strings.package_manager_git_desc),
        ManagedPackage(
            "build-tools",
            strings.package_manager_build_tools,
            strings.package_manager_build_tools_desc,
        ),
    )

/**
 * Installs developer toolchains inside the terminal sandbox.
 *
 * The actual work happens in the terminal so the user sees the apt/rustup output; this screen only reports what is
 * already installed and forwards the install request to the `xpkg` helper script.
 */
@Composable
fun PackageManagerScreen() {
    val activity = LocalActivity.current as? AppCompatActivity
    val context = LocalContext.current

    var terminalReady by remember { mutableStateOf<Boolean?>(null) }
    var installed by remember { mutableStateOf<Set<String>>(emptySet()) }
    var refreshKey by remember { mutableIntStateOf(0) }

    // Refresh after returning from the terminal, where the install actually runs.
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

    fun installPackage(pkg: ManagedPackage) {
        val host = activity ?: return
        launchTerminal(
            activity = host,
            terminalCommand =
                TerminalCommand(
                    sandbox = true,
                    exe = "/bin/bash",
                    args = arrayOf(localBinDir().child("xpkg").absolutePath, "install", pkg.id),
                    id = context.getString(pkg.label),
                    terminatePreviousSession = true,
                ),
        )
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
                            TextButton(onClick = { installPackage(pkg) }) {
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
