package com.rk.editor.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rk.editor.ui.settings.EditorSettings
import com.rk.editor.ui.theme.EditorPalette
import com.rk.editor.ui.theme.EditorTheme
import com.rk.editor.ui.theme.EditorThemes
import kotlin.math.roundToInt

/**
 * Full-screen settings page laid out as grouped cards.
 *
 * The screen is stateless: it renders [settings] and reports every change through [onChange], so the caller decides how
 * (and whether) to persist them.
 */
@Composable
public fun SettingsScreen(
    settings: EditorSettings,
    workspacePath: String?,
    onBack: () -> Unit,
    onChange: (EditorSettings) -> Unit,
    onPickWorkspace: () -> Unit,
    onResetWorkspace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var importOpen by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }

    val theme = EditorThemes.resolve(settings.themeId)
    val palette = theme.palette
    val revision by EditorThemes.revision.collectAsState()
    val themes = remember(revision) { EditorThemes.all() }
    val builtInThemeIds = remember(revision) { EditorThemes.builtIn().map { it.id }.toSet() }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(palette.background)
                .windowInsetsPadding(WindowInsets.systemBars),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.fillMaxHeight().clickable(onClick = onBack).padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "\u2190", color = palette.text, fontSize = 20.sp)
            }

            Text(text = "设置", color = palette.text, fontSize = 17.sp)
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            SettingsCard(palette) {
                ItemRow(
                    icon = "\u25A3",
                    tint = palette.accent,
                    title = "工作区",
                    subtitle = workspacePath ?: "未设置",
                    palette = palette,
                )
                ItemRow(
                    icon = "\u21C4",
                    tint = palette.accent,
                    title = "更换工作区",
                    palette = palette,
                    onClick = onPickWorkspace,
                    trailing = { Chevron(palette) },
                )
                ItemRow(
                    icon = "\u2302",
                    tint = palette.accent,
                    title = "恢复默认工作区",
                    palette = palette,
                    onClick = onResetWorkspace,
                    trailing = { Chevron(palette) },
                )
            }

            SettingsCard(palette) {
                ItemRow(
                    icon = "\u25A9",
                    tint = palette.keyword,
                    title = "配色主题",
                    palette = palette,
                )

                themes.forEach { candidate ->
                    ThemeRow(
                        theme = candidate,
                        selected = candidate.id == settings.themeId,
                        palette = palette,
                        onClick = { onChange(settings.copy(themeId = candidate.id)) },
                        onDelete =
                            if (candidate.id in builtInThemeIds) {
                                null
                            } else {
                                {
                                    runCatching { EditorThemes.unregister(candidate.id) }
                                    if (settings.themeId == candidate.id) {
                                        onChange(settings.copy(themeId = EditorThemes.builtIn().first().id))
                                    }
                                }
                            },
                    )
                }

                ItemRow(
                    icon = "+",
                    tint = palette.keyword,
                    title = "导入主题（粘贴 JSON）",
                    palette = palette,
                    onClick = { importOpen = true },
                    trailing = { Chevron(palette) },
                )

                SliderItem(
                    icon = "\u25D0",
                    tint = palette.keyword,
                    label = "背景遮罩",
                    value = settings.backdropDim,
                    valueRange = 0f..1f,
                    steps = 19,
                    display = { "${(it * 100).roundToInt()}%" },
                    palette = palette,
                    onValueChange = { onChange(settings.copy(backdropDim = it)) },
                )

                SliderItem(
                    icon = "\u25D1",
                    tint = palette.keyword,
                    label = "编辑区不透明度",
                    value = settings.surfaceOpacity,
                    valueRange = 0.15f..1f,
                    steps = 16,
                    display = { "${(it * 100).roundToInt()}%" },
                    palette = palette,
                    onValueChange = { onChange(settings.copy(surfaceOpacity = it)) },
                )
            }

            SettingsCard(palette) {
                SliderItem(
                    icon = "\u2630",
                    tint = palette.string,
                    label = "侧边栏宽度",
                    value = settings.sidebarWidth.toFloat(),
                    valueRange = EditorSettings.MIN_SIDEBAR_WIDTH.toFloat()..EditorSettings.MAX_SIDEBAR_WIDTH.toFloat(),
                    steps = EditorSettings.SIDEBAR_WIDTH_STEPS,
                    display = { "${it.roundToInt()} dp" },
                    palette = palette,
                    onValueChange = { onChange(settings.copy(sidebarWidth = it.roundToInt())) },
                )

                SwitchItem(
                    icon = "\u25EB",
                    tint = palette.string,
                    label = "点击编辑区自动收起侧栏",
                    checked = settings.autoHideExplorer,
                    palette = palette,
                    onCheckedChange = { onChange(settings.copy(autoHideExplorer = it)) },
                )
            }

            SettingsCard(palette) {
                SliderItem(
                    icon = "A",
                    tint = palette.comment,
                    label = "字号",
                    value = settings.fontSize,
                    valueRange = EditorSettings.MIN_FONT_SIZE..EditorSettings.MAX_FONT_SIZE,
                    steps = EditorSettings.FONT_SIZE_STEPS,
                    display = { "${it.roundToInt()} sp" },
                    palette = palette,
                    onValueChange = { onChange(settings.copy(fontSize = it)) },
                )

                SliderItem(
                    icon = "\u21E5",
                    tint = palette.comment,
                    label = "Tab 宽度",
                    value = settings.tabSize.toFloat(),
                    valueRange = EditorSettings.MIN_TAB_SIZE.toFloat()..EditorSettings.MAX_TAB_SIZE.toFloat(),
                    steps = EditorSettings.TAB_SIZE_STEPS,
                    display = { "${it.roundToInt()}" },
                    palette = palette,
                    onValueChange = { onChange(settings.copy(tabSize = it.roundToInt())) },
                )

                SwitchItem(
                    icon = "B",
                    tint = palette.comment,
                    label = "粗体",
                    checked = settings.boldText,
                    palette = palette,
                    onCheckedChange = { onChange(settings.copy(boldText = it)) },
                )

                SwitchItem(
                    icon = "#",
                    tint = palette.comment,
                    label = "显示行号",
                    checked = settings.showLineNumbers,
                    palette = palette,
                    onCheckedChange = { onChange(settings.copy(showLineNumbers = it)) },
                )

                SwitchItem(
                    icon = "\u21B5",
                    tint = palette.comment,
                    label = "自动换行",
                    checked = settings.wordWrap,
                    palette = palette,
                    onCheckedChange = { onChange(settings.copy(wordWrap = it)) },
                )

                SwitchItem(
                    icon = "\u2328",
                    tint = palette.comment,
                    label = "快捷按键条",
                    checked = settings.showKeyBar,
                    palette = palette,
                    onCheckedChange = { onChange(settings.copy(showKeyBar = it)) },
                )
            }

            SettingsCard(palette) {
                ItemRow(
                    icon = "AI",
                    tint = palette.error,
                    title = "AI 功能",
                    subtitle = "还没有可配置的项，后续会加入模型与对话设置",
                    palette = palette,
                )
            }

            SettingsCard(palette) {
                ItemRow(
                    icon = "\u25B8",
                    tint = palette.warning,
                    title = "终端",
                    subtitle = "还没有可配置的项，后续会加入 SSH 与 shell 设置",
                    palette = palette,
                )
            }

            Text(
                text = "Xed Lite \u00B7 设置会自动保存",
                color = palette.textMuted,
                fontSize = 10.sp,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp),
            )
        }
    }

    if (importOpen) {
        AlertDialog(
            onDismissRequest = { importOpen = false },
            title = { Text(text = "导入主题", color = palette.text, fontSize = 15.sp) },
            text = {
                Column {
                    Text(
                        text = "粘贴主题 JSON，字段包含 id / name / dark / colors，可选 backdrop 背景",
                        color = palette.textMuted,
                        fontSize = 10.sp,
                    )

                    Spacer(Modifier.height(8.dp))

                    OutlinedTextField(
                        value = importText,
                        onValueChange = {
                            importText = it
                            importError = null
                        },
                        textStyle = TextStyle(color = palette.text, fontSize = 11.sp, fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth().height(160.dp),
                    )

                    importError?.let { message ->
                        Spacer(Modifier.height(6.dp))
                        Text(text = message, color = palette.error, fontSize = 10.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val imported = runCatching { EditorThemes.loadJson(importText) }.getOrNull()
                        if (imported == null) {
                            importError = "解析失败：检查 JSON 格式和 colors 字段"
                        } else {
                            EditorThemes.register(imported)
                            importText = ""
                            importOpen = false
                        }
                    },
                ) {
                    Text(text = "导入", color = palette.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { importOpen = false }) {
                    Text(text = "取消", color = palette.textMuted)
                }
            },
            containerColor = palette.panel,
        )
    }
}

/** Rounded group container, mirroring the system settings look. */
@Composable
private fun SettingsCard(palette: EditorPalette, content: @Composable () -> Unit) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 5.dp)
                .background(palette.panel, RoundedCornerShape(16.dp))
                .padding(vertical = 4.dp),
    ) {
        content()
    }
}

@Composable
private fun IconBadge(icon: String, tint: Color) {
    Box(
        modifier = Modifier.size(32.dp).background(tint.copy(alpha = 0.20f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = icon, color = tint, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun Chevron(palette: EditorPalette) {
    Text(text = "\u203A", color = palette.textMuted, fontSize = 18.sp)
}

@Composable
private fun ItemRow(
    icon: String,
    tint: Color,
    title: String,
    palette: EditorPalette,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, tint)

        Spacer(Modifier.width(13.dp))

        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.text,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = palette.textMuted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        trailing?.invoke()
    }
}

@Composable
private fun SliderItem(
    icon: String,
    tint: Color,
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    display: (Float) -> String,
    palette: EditorPalette,
    onValueChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon, tint)

            Spacer(Modifier.width(13.dp))

            Text(text = label, color = palette.text, fontSize = 13.sp, modifier = Modifier.weight(1f))

            Text(text = display(value), color = palette.textMuted, fontSize = 11.sp)
        }

        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            colors =
                SliderDefaults.colors(
                    thumbColor = palette.accent,
                    activeTrackColor = palette.accent,
                    inactiveTrackColor = palette.border,
                ),
            modifier = Modifier.padding(start = 2.dp, top = 2.dp),
        )
    }
}

@Composable
private fun SwitchItem(
    icon: String,
    tint: Color,
    label: String,
    checked: Boolean,
    palette: EditorPalette,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, tint)

        Spacer(Modifier.width(13.dp))

        Text(text = label, color = palette.text, fontSize = 13.sp, modifier = Modifier.weight(1f))

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = palette.accent, checkedThumbColor = Color.White),
        )
    }
}

@Composable
private fun ThemeRow(
    theme: EditorTheme,
    selected: Boolean,
    palette: EditorPalette,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 59.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row {
            listOf(theme.palette.background, theme.palette.keyword, theme.palette.string, theme.palette.comment)
                .forEach { swatch -> Box(Modifier.size(14.dp).background(swatch)) }
        }

        Spacer(Modifier.width(12.dp))

        Text(text = theme.displayName, color = palette.text, fontSize = 12.sp, modifier = Modifier.weight(1f))

        if (selected) {
            Text(text = "\u2713", color = palette.accent, fontSize = 14.sp)
        }

        if (onDelete != null) {
            Box(
                modifier = Modifier.clickable(onClick = onDelete).padding(start = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "\u2715", color = palette.textMuted, fontSize = 15.sp)
            }
        }
    }
}
