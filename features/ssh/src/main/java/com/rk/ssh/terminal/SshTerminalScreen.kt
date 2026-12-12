package com.rk.ssh.terminal

import android.graphics.Typeface
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.rk.editor.FontCache
import com.rk.resources.strings
import com.rk.settings.Settings
import com.rk.settings.editor.DEFAULT_TERMINAL_FONT_PATH
import com.rk.settings.terminal.DEFAULT_TERMINAL_EXTRA_KEYS
import com.rk.ssh.SshConnectionStore
import com.rk.ssh.SshSessionManager
import com.rk.ssh.SshShell
import com.rk.terminal.TerminalBackEnd
import com.rk.terminal.terminalView
import com.rk.terminal.virtualKeysView
import com.rk.terminal.virtualkeys.VirtualKeysConstants
import com.rk.terminal.virtualkeys.VirtualKeysInfo
import com.rk.terminal.virtualkeys.VirtualKeysListener
import com.rk.terminal.virtualkeys.VirtualKeysView
import com.rk.theme.LocalThemeHolder
import com.rk.theme.ThemeHolder
import com.rk.utils.dpToPx
import com.termux.terminal.TerminalColors
import com.termux.terminal.TerminalSession
import com.termux.terminal.TextStyle
import com.termux.view.TerminalView
import java.lang.ref.WeakReference
import java.util.Properties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A terminal bound to an SSH shell channel.
 *
 * The Termux [TerminalSession] is put into external IO mode: instead of forking a local pty, its input/output streams
 * are the SSH channel, and window size changes are forwarded with a `window-change` request.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SshTerminalScreen(connectionId: String, startPath: String? = null, onClose: () -> Unit) {
    val context = LocalContext.current
    val theme = LocalThemeHolder.current
    val isDarkMode = isSystemInDarkTheme()
    val surfaceColor = MaterialTheme.colorScheme.surface.toArgb()
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface.toArgb()

    val connection = remember(connectionId) { SshConnectionStore.get(connectionId) }
    val title = connection?.label ?: stringResource(strings.ssh_terminal)
    val failureMessage = stringResource(strings.ssh_connection_failed)

    var shell by remember { mutableStateOf<SshShell?>(null) }
    var session by remember { mutableStateOf<TerminalSession?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val latestSession = rememberUpdatedState(session)
    val latestShell = rememberUpdatedState(shell)

    LaunchedEffect(connectionId) {
        if (connection == null) {
            error = failureMessage
            return@LaunchedEffect
        }

        runCatching { withContext(Dispatchers.IO) { SshSessionManager.openShell(connectionId, 100, 30) } }
            .onSuccess { opened -> shell = opened }
            .onFailure { failure -> error = failure.message ?: failure.javaClass.simpleName }
    }

    LaunchedEffect(shell) {
        val opened = shell ?: return@LaunchedEffect
        if (session != null) return@LaunchedEffect

        val client = TerminalBackEnd()
        val terminalSession = TerminalSession("/system/bin/sh", "/", arrayOf<String>(), arrayOf<String>(), 2000, client)
        terminalSession.setExternalStreams(opened.input, opened.output) { columns, rows -> opened.resize(columns, rows) }

        if (!startPath.isNullOrBlank()) {
            val quoted = "'" + startPath.replace("'", "'\\''") + "'"
            terminalSession.write("cd $quoted\n")
        }

        session = terminalSession
    }

    DisposableEffect(Unit) {
        onDispose {
            latestSession.value?.finishIfRunning()
            latestShell.value?.close()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = title) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            Box(modifier = Modifier.weight(1f)) {
                val failure = error
                if (failure != null) {
                    Text(
                        text = failure,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                } else {
                    SshTerminalView(
                        session = session,
                        theme = theme,
                        isDarkMode = isDarkMode,
                        surfaceColor = surfaceColor,
                        onSurfaceColor = onSurfaceColor,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            if (error == null) {
                AndroidView(
                    factory = { ctx ->
                        VirtualKeysView(ctx, null).apply {
                            virtualKeysView = WeakReference(this)
                            buttonTextColor = onSurfaceColor
                            runCatching {
                                reload(
                                    VirtualKeysInfo(
                                        Settings.terminal_extra_keys,
                                        "",
                                        VirtualKeysConstants.CONTROL_CHARS_ALIASES,
                                    )
                                )
                            }
                                .onFailure {
                                    reload(
                                        VirtualKeysInfo(
                                            DEFAULT_TERMINAL_EXTRA_KEYS,
                                            "",
                                            VirtualKeysConstants.CONTROL_CHARS_ALIASES,
                                        )
                                    )
                                }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    update = { view ->
                        val terminal = terminalView.get()?.mTermSession ?: return@AndroidView
                        view.virtualKeysViewClient = VirtualKeysListener(terminal)
                    },
                )
            }
        }
    }
}

@Composable
private fun SshTerminalView(
    session: TerminalSession?,
    theme: ThemeHolder,
    isDarkMode: Boolean,
    surfaceColor: Int,
    onSurfaceColor: Int,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        factory = { ctx ->
            TerminalView(ctx, null).apply {
                terminalView = WeakReference(this)
                setTextSize(dpToPx(Settings.terminal_font_size.toFloat(), ctx))

                val fontPath = Settings.terminal_font_path
                val typeface: Typeface? =
                    if (fontPath.isNotEmpty()) {
                        FontCache.getTypeface(ctx, fontPath, Settings.is_terminal_font_asset)
                            ?: FontCache.getTypeface(ctx, DEFAULT_TERMINAL_FONT_PATH, true)
                    } else {
                        FontCache.getTypeface(ctx, DEFAULT_TERMINAL_FONT_PATH, true)
                    }
                typeface?.let { setTypeface(it) }

                post {
                    keepScreenOn = true
                    isFocusableInTouchMode = true
                    requestFocus()
                }
            }
        },
        modifier = modifier,
        update = { view ->
            view.applySshColors(theme, isDarkMode, surfaceColor, onSurfaceColor)

            val terminalSession = session ?: return@AndroidView
            if (view.mTermSession === terminalSession) return@AndroidView

            val client = TerminalBackEnd()
            terminalSession.updateTerminalSessionClient(client)
            view.setTerminalViewClient(client)
            view.attachSession(terminalSession)
            view.post { view.requestFocus() }
        },
    )
}

private fun TerminalView.applySshColors(
    theme: ThemeHolder,
    isDarkMode: Boolean,
    surfaceColor: Int,
    onSurfaceColor: Int,
) {
    val terminalColors: Properties = if (isDarkMode) theme.darkTerminalColors else theme.lightTerminalColors

    mEmulator?.mColors?.reset()
    TerminalColors.COLOR_SCHEME.updateWith(terminalColors)

    mEmulator?.mColors?.mCurrentColors?.apply {
        set(TextStyle.COLOR_INDEX_FOREGROUND, onSurfaceColor)
        set(TextStyle.COLOR_INDEX_BACKGROUND, surfaceColor)
        set(TextStyle.COLOR_INDEX_CURSOR, onSurfaceColor)
    }

    onScreenUpdated()
    invalidate()
}
