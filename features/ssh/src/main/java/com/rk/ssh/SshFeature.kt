package com.rk.ssh

import android.app.Application
import android.content.Intent
import com.rk.activities.settings.SettingsRoutes
import com.rk.activities.terminal.Terminal
import com.rk.components.DialogProvider
import com.rk.components.DialogRegistry
import com.rk.drawer.AddProjectCategory
import com.rk.drawer.AddProjectOption
import com.rk.drawer.AddProjectRegistry
import com.rk.extension.api.DynamicRoute
import com.rk.feature.Feature
import com.rk.feature.FeatureToggle
import com.rk.file.FileObject
import com.rk.filetree.FileAction
import com.rk.filetree.FileActionContext
import com.rk.filetree.FileActionProvider
import com.rk.filetree.FileActionType
import com.rk.icons.Icon
import com.rk.resources.drawables
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.runner.RunnerManager
import com.rk.settings.SettingsCategory
import com.rk.settings.SettingsRegistry

/**
 * Remote workspaces over SSH.
 *
 * Registers the SFTP backed file tree entry, the connection manager settings page and an SSH terminal for every saved
 * connection.
 */
class SshFeature : Feature {

    override val toggle =
        FeatureToggle(
            name = strings.ssh.getString(),
            key = "feature_ssh",
            default = true,
            icon = Icon.ResourceIcon(drawables.server),
        )

    private var settingsCategory: SettingsCategory? = null
    private var addProjectOption: AddProjectOption? = null
    private var dialogProvider: DialogProvider? = null
    private val routes = mutableListOf<DynamicRoute>()

    override fun init(application: Application) {
        SshConnectionStore.load()

        settingsCategory =
            SettingsCategory(
                    label = strings.ssh.getString(),
                    description = strings.ssh_desc.getString(),
                    icon = Icon.ResourceIcon(drawables.server),
                    route = SettingsRoutes.Ssh.route,
                )
                .also { SettingsRegistry.registerCategory(it) }

        addProjectOption =
            AddProjectOption(
                    icon = Icon.ResourceIcon(drawables.server),
                    title = strings.ssh_workspace.getString(),
                    description = strings.ssh_workspace_desc.getString(),
                    category = AddProjectCategory.STORAGE,
                    onClick = { onDismiss ->
                        SshDialogs.openWorkspace()
                        onDismiss()
                    },
                )
                .also { AddProjectRegistry.register(it) }

        routes.add(DynamicRoute(SettingsRoutes.Ssh.route) { _, _ -> SshConnectionsScreen() })
        routes.forEach { SettingsRegistry.registerRoute(it) }

        dialogProvider = DialogProvider { SshWorkspaceDialogHost() }.also { DialogRegistry.register(it) }

        FileActionProvider.registerAction(SshTerminalAction)

        // Run remote files and project build scripts on the SSH host instead of pulling them down.
        RunnerManager.addBuiltInRunner(SshFileRunner, SshProjectRunner)

        // Let the terminal host SSH sessions as ordinary tabs.
        registerSshShellProvider()
    }

    override fun dispose(application: Application) {
        settingsCategory?.let { SettingsRegistry.unregisterCategory(it) }
        addProjectOption?.let { AddProjectRegistry.unregister(it) }
        routes.forEach { SettingsRegistry.unregisterRoute(it) }
        routes.clear()
        dialogProvider?.let { DialogRegistry.unregister(it) }
        FileActionProvider.unregisterAction(SshTerminalAction)
        RunnerManager.removeBuiltInRunner(SshFileRunner, SshProjectRunner)
        unregisterSshShellProvider()
        SshSessionManager.disconnectAll()

        settingsCategory = null
        addProjectOption = null
        dialogProvider = null
    }
}

/** Opens the interactive SSH terminal for a remote folder. */
object SshTerminalAction : FileAction() {
    override val icon = Icon.ResourceIcon(drawables.terminal)
    override val title = strings.ssh_open_terminal.getString()

    override suspend fun execute(context: FileActionContext) {
        val file = context.file as? SshFileObject ?: return

        val intent =
            Intent(context.context, Terminal::class.java)
                .putExtra(Terminal.EXTRA_SSH_CONNECTION, file.connectionId)
                .putExtra(Terminal.EXTRA_SSH_NAME, SshConnectionStore.get(file.connectionId)?.label ?: "SSH")
        if (file.isDirectory()) {
            intent.putExtra(Terminal.EXTRA_SSH_START_PATH, file.path)
        }
        context.context.startActivity(intent)
    }

    override suspend fun isSupported(file: FileObject, root: FileObject?): Boolean {
        return file is SshFileObject
    }

    override val type = FileActionType(file = false, folder = true, rootFolder = true)
}
