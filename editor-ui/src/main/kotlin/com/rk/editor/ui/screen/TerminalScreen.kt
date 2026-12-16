package com.rk.editor.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rk.editor.ui.settings.EditorSettings
import com.rk.editor.ui.terminal.SshTerminal
import com.rk.editor.ui.terminal.TerminalStatus
import com.rk.editor.ui.theme.EditorPalette
import com.rk.editor.ui.theme.EditorThemes

/**
 * Full-screen SSH terminal.
 *
 * The shell is a real remote tty: commands, `vim` and `top` work, but the output is rendered as plain text, so colours and
 * cursor movement are stripped. That keeps the screen small and dependency free.
 */
@Composable
public fun TerminalScreen(
    settings: EditorSettings,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = EditorThemes.resolve(settings.themeId).palette
    val terminal = remember { SshTerminal() }
    val output by terminal.output.collectAsState()
    val status by terminal.status.collectAsState()
    val outputScroll = rememberScrollState()
    var command by remember { mutableStateOf("") }
    var history by remember { mutableStateOf<List<String>>(emptyList()) }
    var historyIndex by remember { mutableStateOf(-1) }

    val configured = settings.sshHost.isNotBlank() && settings.sshUser.isNotBlank()

    DisposableEffect(Unit) {
        onDispose { terminal.disconnect() }
    }

    LaunchedEffect(configured) {
        if (configured && status == TerminalStatus.Idle) {
            terminal.connect(settings.sshHost, settings.sshPort, settings.sshUser, settings.sshPassword)
        }
    }

    // Follow the newest output; the scrollback is plain text, so a jump beats a smooth scroll.
    LaunchedEffect(output) {
        if (outputScroll.maxValue > 0) outputScroll.scrollTo(outputScroll.maxValue)
    }

    val submit: () -> Unit = {
        val line = command
        command = ""
        if (line.isNotBlank()) {
            history = (listOf(line) + history.filter { it != line }).take(50)
            historyIndex = -1
        }
        terminal.send(line + "\r")
    }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(palette.background)
                .windowInsetsPadding(WindowInsets.systemBars),
    ) {
        TerminalHeader(
            palette = palette,
            status = status,
            onBack = onBack,
            onReconnect = {
                terminal.connect(settings.sshHost, settings.sshPort, settings.sshUser, settings.sshPassword)
            },
            onDisconnect = { terminal.disconnect() },
        )

        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))

        if (!configured) {
            NotConfigured(palette = palette, onOpenSettings = onOpenSettings)
        } else {

        SelectionContainer(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(outputScroll).padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    text = output.ifEmpty { statusHint(status) },
                    color = if (output.isEmpty()) palette.textMuted else palette.text,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 16.sp,
                )
            }
        }

        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "\u276F", color = palette.accent, fontSize = 12.sp)

            Spacer(Modifier.width(6.dp))

            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .background(palette.panel, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 7.dp),
            ) {
                BasicTextField(
                    value = command,
                    onValueChange = { command = it.replace("\n", "") },
                    textStyle = TextStyle(color = palette.text, fontSize = 12.sp, fontFamily = FontFamily.Monospace),
                    cursorBrush = SolidColor(palette.accent),
                    singleLine = true,
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            autoCorrect = false,
                            capitalization = KeyboardCapitalization.None,
                            imeAction = ImeAction.Send,
                        ),
                    keyboardActions = KeyboardActions(onSend = { submit() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.width(6.dp))

            Box(
                modifier =
                    Modifier
                        .size(34.dp)
                        .background(palette.accent, RoundedCornerShape(6.dp))
                        .clickable(onClick = submit),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "\u25B6", color = Color.White, fontSize = 11.sp)
            }
        }

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TerminalKey(palette = palette, label = "Tab", onClick = { terminal.send("\t") })
            TerminalKey(palette = palette, label = "^C", onClick = { terminal.send("\u0003") })
            TerminalKey(palette = palette, label = "^D", onClick = { terminal.send("\u0004") })
            TerminalKey(palette = palette, label = "^L", onClick = { terminal.send("\u000C") })
            TerminalKey(palette = palette, label = "\u2191", onClick = {
                if (history.isEmpty()) return@TerminalKey
                historyIndex = (historyIndex + 1).coerceAtMost(history.size - 1)
                command = history[historyIndex]
            })
            TerminalKey(palette = palette, label = "\u2193", onClick = {
                if (historyIndex > 0) {
                    historyIndex -= 1
                    command = history[historyIndex]
                } else {
                    historyIndex = -1
                    command = ""
                }
            })
            TerminalKey(palette = palette, label = "清屏", onClick = { terminal.clear() })
        }
        }
    }
}

@Composable
private fun TerminalHeader(
    palette: EditorPalette,
    status: TerminalStatus,
    onBack: () -> Unit,
    onReconnect: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val live = status == TerminalStatus.Connected || status == TerminalStatus.Connecting

    Row(modifier = Modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier.fillMaxHeight().clickable(onClick = onBack).padding(horizontal = 15.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = "\u2190", color = palette.text, fontSize = 20.sp)
        }

        Text(text = "终端", color = palette.text, fontSize = 16.sp)

        Spacer(Modifier.weight(1f))

        Text(
            text = statusLabel(status),
            color =
                when (status) {
                    TerminalStatus.Connected -> palette.string
                    TerminalStatus.Connecting -> palette.warning
                    is TerminalStatus.Failed -> palette.error
                    else -> palette.textMuted
                },
            fontSize = 10.sp,
        )

        Box(
            modifier = Modifier.size(30.dp).clickable(onClick = if (live) onDisconnect else onReconnect),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (live) "\u25A0" else "\u21BB",
                color = if (live) palette.error else palette.textMuted,
                fontSize = if (live) 9.sp else 14.sp,
            )
        }

        Spacer(Modifier.width(4.dp))
    }
}

@Composable
private fun NotConfigured(palette: EditorPalette, onOpenSettings: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 30.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = ">_", color = palette.textMuted, fontSize = 30.sp, fontFamily = FontFamily.Monospace)
        Spacer(Modifier.height(14.dp))
        Text(text = "还没有配置连接", color = palette.text, fontSize = 14.sp)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "终端通过 SSH 连接 Linux 主机，例如你的 Ubuntu 服务器。",
            color = palette.textMuted,
            fontSize = 11.sp,
        )
        Spacer(Modifier.height(22.dp))

        Box(
            modifier =
                Modifier
                    .background(palette.accent, RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenSettings)
                    .padding(horizontal = 18.dp, vertical = 9.dp),
        ) {
            Text(text = "打开设置", color = Color.White, fontSize = 12.sp)
        }
    }
}

@Composable
private fun TerminalKey(palette: EditorPalette, label: String, onClick: () -> Unit) {
    Box(
        modifier =
            Modifier
                .background(palette.panel, RoundedCornerShape(5.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Text(text = label, color = palette.textMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
    }
}

private fun statusLabel(status: TerminalStatus): String =
    when (status) {
        TerminalStatus.Idle -> "未连接"
        TerminalStatus.Connecting -> "连接中…"
        TerminalStatus.Connected -> "已连接"
        TerminalStatus.Closed -> "已断开"
        is TerminalStatus.Failed -> "失败"
    }

private fun statusHint(status: TerminalStatus): String =
    when (status) {
        TerminalStatus.Idle -> "点右上角连接"
        TerminalStatus.Connecting -> "正在连接…"
        TerminalStatus.Connected -> "已连接，输入命令后回车"
        TerminalStatus.Closed -> "连接已断开，点右上角重新连接"
        is TerminalStatus.Failed -> "连接失败：${status.message}"
    }
