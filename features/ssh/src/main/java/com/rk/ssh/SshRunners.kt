package com.rk.ssh

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.rk.activities.terminal.Terminal
import com.rk.file.FileObject
import com.rk.icons.Icon
import com.rk.remote.RemoteShell
import com.rk.remote.RemoteShellRegistry
import com.rk.resources.drawables
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.runner.FileRunner
import com.rk.runner.ProjectRunner
import com.rk.utils.toast
import com.rk.xed.XedManager

/** Quotes a value for the remote POSIX shell. */
private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

/** Wraps a connected JSch shell so the terminal feature can drive it. */
private class SshRemoteShell(private val shell: SshShell) : RemoteShell {
    override val input = shell.input
    override val output = shell.output

    override fun resize(columns: Int, rows: Int) {
        shell.resize(columns, rows)
    }

    override fun close() {
        shell.close()
    }
}

/** Lets the terminal open SSH sessions without depending on this module. */
fun registerSshShellProvider() {
    RemoteShellRegistry.open = { connectionId ->
        runCatching { SshRemoteShell(SshSessionManager.openShell(connectionId, 100, 30)) }.getOrNull()
    }
}

fun unregisterSshShellProvider() {
    RemoteShellRegistry.open = null
}

/** Opens a terminal tab backed by an SSH session, optionally running [command] there. */
private fun openSshTerminal(
    activity: Activity,
    connectionId: String,
    startPath: String?,
    command: String?,
) {
    val intent =
        Intent(activity, Terminal::class.java).apply {
            putExtra(Terminal.EXTRA_SSH_CONNECTION, connectionId)
            putExtra(Terminal.EXTRA_SSH_NAME, SshConnectionStore.get(connectionId)?.label ?: "SSH")
            if (startPath != null) putExtra(Terminal.EXTRA_SSH_START_PATH, startPath)
            if (command != null) putExtra(Terminal.EXTRA_SSH_COMMAND, command)
        }

    activity.startActivity(intent)
}

/**
 * The command that runs [file] on the SSH host.
 *
 * Files are never copied to the device first: the command is typed into the remote shell, so compilers and runtimes
 * of the server are used.
 */
private fun remoteCommandFor(file: FileObject): String? {
    val name = shellQuote(file.getName())

    return when (file.getName().substringAfterLast('.', "").lowercase()) {
        "py" -> "python3 $name"
        "js", "mjs", "cjs" -> "node $name"
        "sh", "bash" -> "bash $name"
        "rs" -> "rustc $name -o /tmp/xed-run && /tmp/xed-run"
        "c" -> "cc $name -o /tmp/xed-run && /tmp/xed-run"
        "cc", "cpp", "cxx" -> "c++ $name -o /tmp/xed-run && /tmp/xed-run"
        "go" -> "go run $name"
        "rb" -> "ruby $name"
        "php" -> "php $name"
        "pl" -> "perl $name"
        "lua" -> "lua $name"
        else -> null
    }
}

/** Runs a single remote file on the SSH host instead of downloading it to the device. */
object SshFileRunner : FileRunner() {
    override val id = "ssh_file_runner"
    override val label = strings.ssh_run.getString()
    override val description = strings.ssh_run_desc.getString()

    override fun matcher(fileObject: FileObject): Boolean {
        return fileObject.isRemote && remoteCommandFor(fileObject) != null
    }

    override suspend fun run(activity: Activity, fileObject: FileObject) {
        val file = fileObject as? SshFileObject ?: return
        val command = remoteCommandFor(file) ?: return

        openSshTerminal(
            activity = activity,
            connectionId = file.connectionId,
            startPath = (file.getParentFile() as? SshFileObject)?.path,
            command = command,
        )
    }

    override fun getIcon(context: Context): Icon {
        return Icon.ResourceIcon(drawables.run)
    }
}

/** Runs the project's `.xed/runner.sh` on the SSH host, so builds happen server side. */
object SshProjectRunner : ProjectRunner() {
    override val id = "ssh_project_runner"
    override val label = strings.ssh_build.getString()
    override val description = strings.ssh_build_desc.getString()

    // Only cheap checks here: this runs on the UI thread, and probing the script would need SFTP round trips.
    override fun matcher(projectRoot: FileObject): Boolean {
        return projectRoot.isRemote && projectRoot.isDirectory()
    }

    override suspend fun run(activity: Activity, projectRoot: FileObject) {
        val root = projectRoot as? SshFileObject ?: return
        val script = XedManager.getRunScript(root) as? SshFileObject

        if (script == null) {
            toast(strings.ssh_no_run_script)
            return
        }

        val relative = script.path.removePrefix(root.path).trimStart('/')

        openSshTerminal(
            activity = activity,
            connectionId = root.connectionId,
            startPath = root.path,
            command = "bash " + shellQuote("./$relative"),
        )
    }

    override fun getIcon(context: Context): Icon {
        return Icon.ResourceIcon(drawables.run)
    }
}
