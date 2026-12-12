package com.rk.editor.ui.screen

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import com.rk.editor.core.io.FileSource
import com.rk.editor.core.session.EditorSession
import com.rk.editor.ui.controller.EditorController
import com.rk.editor.ui.settings.EditorSettings
import com.rk.editor.ui.state.EditorUiState
import com.rk.editor.ui.state.OpenDocument
import com.rk.editor.ui.theme.EditorPalette
import com.rk.editor.ui.theme.EditorThemes
import com.rk.editor.ui.theme.SoraColorScheme
import io.github.rosemoe.sora.widget.CodeEditor

private const val SIDEBAR_DEFAULT_DP = 150f
private const val SIDEBAR_MIN_DP = 96f
private const val SIDEBAR_MAX_DP = 300f

/** Touch target of the drag handle; the visible line stays 1dp wide. */
private val HANDLE_WIDTH = 6.dp

/**
 * VS Code style editor shell.
 *
 * The explorer can be collapsed with the menu button in the tab strip and resized by dragging the divider. The gear in
 * the status bar opens [SettingsScreen].
 */
@Composable
public fun EditorScreen(
    controller: EditorController,
    root: FileSource,
    modifier: Modifier = Modifier,
    startWithSidebar: Boolean = true,
) {
    val state by controller.state.collectAsState()
    val settings = state.settings
    val theme = EditorThemes.resolve(settings.themeId)
    val palette = theme.palette
    val view = LocalView.current
    val density = LocalDensity.current

    LaunchedEffect(theme.dark) {
        val activity = view.context.findActivity() ?: return@LaunchedEffect
        WindowCompat.getInsetsController(activity.window, view).apply {
            isAppearanceLightStatusBars = !theme.dark
            isAppearanceLightNavigationBars = !theme.dark
        }
    }

    var dirStack by remember { mutableStateOf(listOf(root)) }
    val currentDir = dirStack.last()
    val entries = remember(currentDir) { runCatching { currentDir.children() }.getOrDefault(emptyList()) }

    var editor by remember { mutableStateOf<CodeEditor?>(null) }
    var showSidebar by rememberSaveable { mutableStateOf(startWithSidebar) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var sidebarWidthDp by rememberSaveable { mutableStateOf(SIDEBAR_DEFAULT_DP) }

    val resizeState = rememberDraggableState { delta ->
        val deltaDp = with(density) { delta.toDp().value }
        sidebarWidthDp = (sidebarWidthDp + deltaDp).coerceIn(SIDEBAR_MIN_DP, SIDEBAR_MAX_DP)
    }

    if (showSettings) {
        SettingsScreen(
            settings = settings,
            onBack = { showSettings = false },
            onChange = { controller.setSettings(it) },
            modifier = modifier,
        )
    } else {
        Row(
            modifier =
                modifier
                    .fillMaxSize()
                    .background(palette.background)
                    .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            if (showSidebar) {
                Sidebar(
                    width = sidebarWidthDp.dp,
                    canGoUp = dirStack.size > 1,
                    entries = entries,
                    palette = palette,
                    onUp = { dirStack = dirStack.dropLast(1) },
                    onNavigate = { dirStack = dirStack + it },
                    onOpen = { controller.open(it) },
                )

                Box(
                    modifier =
                        Modifier.fillMaxHeight()
                            .width(HANDLE_WIDTH)
                            .draggable(orientation = Orientation.Horizontal, state = resizeState),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.fillMaxHeight().width(1.dp).background(palette.border))
                }
            } else {
                Box(Modifier.width(1.dp).fillMaxHeight().background(palette.border))
            }

            Column(Modifier.weight(1f).fillMaxHeight()) {
                TabStrip(
                    state = state,
                    palette = palette,
                    onToggleSidebar = { showSidebar = !showSidebar },
                    onSelect = { controller.select(it) },
                    onClose = { controller.close(it) },
                )

                Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))

                val session = state.activePath?.let { controller.session(it) }
                Box(Modifier.weight(1f)) {
                    if (session == null) {
                        EmptyState(palette)
                    } else {
                        CodeSurface(
                            session = session,
                            palette = palette,
                            settings = settings,
                            onReady = { editor = it },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))

                StatusBar(
                    state = state,
                    palette = palette,
                    onSave = { editor?.getText()?.toString()?.let { controller.saveFromText(it) } },
                    onReload = { controller.reload() },
                    onOpenSettings = { showSettings = true },
                )
            }
        }
    }
}

@Composable
private fun Sidebar(
    width: Dp,
    canGoUp: Boolean,
    entries: List<FileSource>,
    palette: EditorPalette,
    onUp: () -> Unit,
    onNavigate: (FileSource) -> Unit,
    onOpen: (FileSource) -> Unit,
) {
    Column(Modifier.width(width).fillMaxHeight().background(palette.sidebar)) {
        Text(
            text = "EXPLORER",
            color = palette.textMuted,
            fontSize = 9.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        )

        LazyColumn(Modifier.fillMaxSize()) {
            if (canGoUp) {
                item { SidebarRow(label = "..", isDirectory = true, palette = palette, onClick = onUp) }
            }

            items(entries) { entry ->
                SidebarRow(
                    label = entry.name,
                    isDirectory = entry.isDirectory(),
                    palette = palette,
                    onClick = { if (entry.isDirectory()) onNavigate(entry) else onOpen(entry) },
                )
            }
        }
    }
}

@Composable
private fun SidebarRow(
    label: String,
    isDirectory: Boolean,
    palette: EditorPalette,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (isDirectory) "\u25B8" else "",
            color = palette.textMuted,
            fontSize = 9.sp,
            modifier = Modifier.width(14.dp),
        )

        Text(
            text = label,
            color = if (isDirectory) palette.textMuted else palette.text,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TabStrip(
    state: EditorUiState,
    palette: EditorPalette,
    onToggleSidebar: () -> Unit,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(34.dp).background(palette.panel),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.fillMaxHeight().clickable(onClick = onToggleSidebar).padding(horizontal = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = "\u2630", color = palette.textMuted, fontSize = 13.sp)
        }

        Row(
            modifier = Modifier.weight(1f).fillMaxHeight().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            state.documents.forEach { document ->
                TabItem(
                    document = document,
                    active = document.path == state.activePath,
                    palette = palette,
                    onSelect = onSelect,
                    onClose = onClose,
                )
            }
        }
    }
}

@Composable
private fun TabItem(
    document: OpenDocument,
    active: Boolean,
    palette: EditorPalette,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
) {
    Row(
        modifier =
            Modifier.fillMaxHeight()
                .background(if (active) palette.tabActive else palette.tabInactive)
                .clickable { onSelect(document.path) }
                .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = document.title,
            color = if (active) palette.text else palette.textMuted,
            fontSize = 11.sp,
            maxLines = 1,
        )

        if (document.dirty) {
            Spacer(Modifier.width(5.dp))
            Box(Modifier.size(5.dp).background(palette.warning, CircleShape))
        }

        Spacer(Modifier.width(7.dp))

        Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = "Close",
            tint = palette.textMuted,
            modifier = Modifier.size(13.dp).clickable { onClose(document.path) },
        )
    }
}

/** Values that require a Sora relayout, diffed to avoid re-laying out on every recomposition. */
private data class CodeStyleKey(val fontSize: Float, val lineNumbers: Boolean, val wordWrap: Boolean) {
    companion object {
        fun of(settings: EditorSettings): CodeStyleKey =
            CodeStyleKey(settings.fontSize, settings.showLineNumbers, settings.wordWrap)
    }
}

@Composable
private fun CodeSurface(
    session: EditorSession,
    palette: EditorPalette,
    settings: EditorSettings,
    onReady: (CodeEditor) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestOnReady by rememberUpdatedState(onReady)

    key(session.file.path) {
        val scheme = remember { SoraColorScheme(palette) }
        var lastStyle by remember { mutableStateOf(CodeStyleKey.of(settings)) }

        AndroidView(
            modifier = modifier,
            onRelease = { view -> view.release() },
            factory = { context ->
                CodeEditor(context).apply {
                    setColorScheme(scheme)
                    setText(session.document.text)
                    setTextSize(settings.fontSize)
                    setLineNumberEnabled(settings.showLineNumbers)
                    setWordwrap(settings.wordWrap)
                    setEditable(true)
                    latestOnReady(this)
                }
            },
            update = { view ->
                scheme.setPalette(palette)

                val style = CodeStyleKey.of(settings)
                if (style != lastStyle) {
                    view.setTextSize(settings.fontSize)
                    view.setLineNumberEnabled(settings.showLineNumbers)
                    view.setWordwrap(settings.wordWrap)
                    lastStyle = style
                }
            },
        )
    }
}

@Composable
private fun EmptyState(palette: EditorPalette) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text = "\u2630  Tap the menu to browse files", color = palette.textMuted, fontSize = 11.sp)
    }
}

@Composable
private fun StatusBar(
    state: EditorUiState,
    palette: EditorPalette,
    onSave: () -> Unit,
    onReload: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(24.dp).background(palette.accent),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = state.activePath ?: "No file open",
            color = Color.White,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 8.dp),
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusAction(label = "save", onClick = onSave)
            StatusAction(label = "reload", onClick = onReload)
            if (state.activeIsDirty) {
                Text(text = "\u25CF", color = Color.White, fontSize = 9.sp, modifier = Modifier.padding(end = 6.dp))
            }
            StatusAction(label = "\u2699", onClick = onOpenSettings)
        }
    }
}

@Composable
private fun StatusAction(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        color = Color.White,
        fontSize = 9.sp,
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 7.dp),
    )
}

/** Walks the context chain until the hosting [Activity] is found. */
private fun Context.findActivity(): Activity? {
    var context: Context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}
