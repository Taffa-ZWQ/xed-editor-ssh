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
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.draw.scale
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
 * Full-screen settings page.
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
    var tab by remember { mutableStateOf(SettingsTab.Editor) }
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
            modifier = Modifier.fillMaxWidth().height(34.dp).background(palette.panel),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.fillMaxHeight().clickable(onClick = onBack).padding(horizontal = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "\u2190", color = palette.text, fontSize = 19.sp)
            }

            Text(text = "设置", color = palette.text, fontSize = 12.sp)
        }

        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))

        CategoryTabs(current = tab, palette = palette, onSelect = { tab = it })
        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            when (tab) {
                SettingsTab.Editor -> {
            SectionHeader(text = "工作区", palette = palette)

            Text(
                text = workspacePath ?: "未设置",
                color = palette.textMuted,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            )

            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .clickable(onClick = onPickWorkspace)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "更换工作区", color = palette.accent, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(text = "\u203A", color = palette.textMuted, fontSize = 17.sp)
            }

            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .clickable(onClick = onResetWorkspace)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "恢复默认工作区", color = palette.accent, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(text = "\u203A", color = palette.textMuted, fontSize = 17.sp)
            }

            SectionHeader(text = "外观", palette = palette)

            Text(
                text = "配色主题",
                color = palette.text,
                fontSize = 11.sp,
                modifier = Modifier.padding(start = 14.dp, bottom = 4.dp),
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

            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .clickable { importOpen = true }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "导入主题（粘贴 JSON）",
                    color = palette.accent,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(text = "\u203A", color = palette.textMuted, fontSize = 17.sp)
            }

            SliderRow(
                label = "背景遮罩",
                value = settings.backdropDim,
                valueRange = 0f..1f,
                steps = 19,
                display = { "${(it * 100).roundToInt()}%" },
                palette = palette,
                onValueChange = { onChange(settings.copy(backdropDim = it)) },
            )

            SliderRow(
                label = "编辑区不透明度",
                value = settings.surfaceOpacity,
                valueRange = 0.15f..1f,
                steps = 16,
                display = { "${(it * 100).roundToInt()}%" },
                palette = palette,
                onValueChange = { onChange(settings.copy(surfaceOpacity = it)) },
            )

            SectionHeader(text = "资源管理器", palette = palette)

            SliderRow(
                label = "侧边栏宽度",
                value = settings.sidebarWidth.toFloat(),
                valueRange = EditorSettings.MIN_SIDEBAR_WIDTH.toFloat()..EditorSettings.MAX_SIDEBAR_WIDTH.toFloat(),
                steps = EditorSettings.SIDEBAR_WIDTH_STEPS,
                display = { "${it.roundToInt()} dp" },
                palette = palette,
                onValueChange = { onChange(settings.copy(sidebarWidth = it.roundToInt())) },
            )

            SwitchRow(
                label = "点击编辑区自动收起侧栏",
                checked = settings.autoHideExplorer,
                palette = palette,
                onCheckedChange = { onChange(settings.copy(autoHideExplorer = it)) },
            )

            SectionHeader(text = "编辑器", palette = palette)

            SliderRow(
                label = "字号",
                value = settings.fontSize,
                valueRange = EditorSettings.MIN_FONT_SIZE..EditorSettings.MAX_FONT_SIZE,
                steps = EditorSettings.FONT_SIZE_STEPS,
                display = { "${it.roundToInt()} sp" },
                palette = palette,
                onValueChange = { onChange(settings.copy(fontSize = it)) },
            )

            SliderRow(
                label = "Tab 宽度",
                value = settings.tabSize.toFloat(),
                valueRange = EditorSettings.MIN_TAB_SIZE.toFloat()..EditorSettings.MAX_TAB_SIZE.toFloat(),
                steps = EditorSettings.TAB_SIZE_STEPS,
                display = { "${it.roundToInt()}" },
                palette = palette,
                onValueChange = { onChange(settings.copy(tabSize = it.roundToInt())) },
            )

            SwitchRow(
                label = "粗体",
                checked = settings.boldText,
                palette = palette,
                onCheckedChange = { onChange(settings.copy(boldText = it)) },
            )

            SwitchRow(
                label = "显示行号",
                checked = settings.showLineNumbers,
                palette = palette,
                onCheckedChange = { onChange(settings.copy(showLineNumbers = it)) },
            )


            SwitchRow(
                label = "自动换行",
                checked = settings.wordWrap,
                palette = palette,
                onCheckedChange = { onChange(settings.copy(wordWrap = it)) },
            )

            SwitchRow(
                label = "快捷按键条",
                checked = settings.showKeyBar,
                palette = palette,
                onCheckedChange = { onChange(settings.copy(showKeyBar = it)) },
            )

            Spacer(Modifier.height(16.dp))

            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))

            Text(
                text = "Xed Lite \u00B7 设置会自动保存",
                color = palette.textMuted,
                fontSize = 9.sp,
                modifier = Modifier.padding(14.dp),
            )
                }

                SettingsTab.Ai ->
                    CategoryPlaceholder(
                        title = "AI 功能",
                        hint = "还没有可配置的项，后续会加入模型与对话设置",
                        palette = palette,
                    )

                SettingsTab.Terminal ->
                    CategoryPlaceholder(
                        title = "终端",
                        hint = "还没有可配置的项，后续会加入 SSH 与 shell 设置",
                        palette = palette,
                    )
            }
        }
    }
    if (importOpen) {
        AlertDialog(
            onDismissRequest = { importOpen = false },
            title = { Text(text = "导入主题", color = palette.text, fontSize = 14.sp) },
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
                            importError = "JSON 无效，请检查格式"
                        } else {
                            onChange(settings.copy(themeId = imported.id))
                            importOpen = false
                            importText = ""
                        }
                    }
                ) {
                    Text(text = "导入", color = palette.accent, fontSize = 13.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { importOpen = false }) {
                    Text(text = "取消", color = palette.textMuted, fontSize = 13.sp)
                }
            },
            containerColor = palette.panel,
        )
    }
}

@Composable
private fun SectionHeader(text: String, palette: EditorPalette) {
    Text(
        text = text,
        color = palette.textMuted,
        fontSize = 9.sp,
        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, top = 16.dp, bottom = 6.dp),
    )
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
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row {
            listOf(theme.palette.background, theme.palette.keyword, theme.palette.string, theme.palette.comment)
                .forEach { swatch -> Box(Modifier.size(16.dp).background(swatch)) }
        }

        Spacer(Modifier.width(12.dp))

        Text(text = theme.displayName, color = palette.text, fontSize = 12.sp, modifier = Modifier.weight(1f))

        if (selected) {
            Text(text = "\u2713", color = palette.accent, fontSize = 15.sp)
        }

        if (onDelete != null) {
            Box(
                modifier = Modifier.clickable(onClick = onDelete).padding(start = 12.dp, end = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "\u2715", color = palette.textMuted, fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    display: (Float) -> String,
    palette: EditorPalette,
    onValueChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = label, color = palette.text, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(text = display(value), color = palette.textMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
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
        )
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    palette: EditorPalette,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, color = palette.text, fontSize = 12.sp, modifier = Modifier.weight(1f))

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.scale(0.75f),
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = palette.panel,
                    checkedTrackColor = palette.accent,
                    uncheckedThumbColor = palette.textMuted,
                    uncheckedTrackColor = palette.panel,
                ),
        )
    }
}

/** Top-level grouping of the settings page. */
private enum class SettingsTab(val label: String) {
    Editor("编辑器"),
    Ai("AI"),
    Terminal("终端"),
}

@Composable
private fun CategoryTabs(current: SettingsTab, palette: EditorPalette, onSelect: (SettingsTab) -> Unit) {
    Row(Modifier.fillMaxWidth().height(42.dp).background(palette.panel)) {
        SettingsTab.values().forEach { tab ->
            val selected = tab == current

            Box(
                modifier = Modifier.fillMaxHeight().clickable { onSelect(tab) }.padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = tab.label,
                        color = if (selected) palette.accent else palette.textMuted,
                        fontSize = 13.sp,
                    )

                    Spacer(Modifier.height(3.dp))

                    Box(
                        Modifier
                            .width(20.dp)
                            .height(2.dp)
                            .background(if (selected) palette.accent else Color.Transparent),
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryPlaceholder(title: String, hint: String, palette: EditorPalette) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 90.dp, start = 30.dp, end = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = title, color = palette.textMuted, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        Text(text = hint, color = palette.textMuted.copy(alpha = 0.75f), fontSize = 11.sp)
    }
}
