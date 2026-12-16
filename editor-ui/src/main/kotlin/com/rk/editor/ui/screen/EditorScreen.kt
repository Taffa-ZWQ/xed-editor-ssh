package com.rk.editor.ui.screen

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.widget.VideoView
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import com.rk.editor.core.io.FileSource
import com.rk.editor.core.io.LocalFileSource
import com.rk.editor.core.session.EditorSession
import com.rk.editor.ui.controller.EditorController
import com.rk.editor.ui.settings.EditorSettings
import com.rk.editor.ui.state.EditorUiState
import com.rk.editor.ui.state.OpenDocument
import com.rk.editor.ui.syntax.Languages
import com.rk.editor.ui.syntax.TextMateSupport
import com.rk.editor.ui.theme.EditorBackdrop
import com.rk.editor.ui.theme.EditorPalette
import com.rk.editor.ui.theme.EditorThemes
import com.rk.editor.ui.theme.SoraColorScheme
import com.rk.editor.ui.util.StorageAccess
import io.github.rosemoe.sora.event.ContentChangeEvent
import io.github.rosemoe.sora.event.SelectionChangeEvent
import io.github.rosemoe.sora.widget.EditorSearcher
import io.github.rosemoe.sora.widget.CodeEditor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

/** Fixed width of the vertical activity bar; it never collapses so the explorer stays one tap away. */
private val ACTIVITY_BAR_WIDTH = 34.dp

/** Horizontal indent applied per tree depth level. */
private val TREE_INDENT = 12.dp

/** Edits are coalesced for this long before being mirrored into the document. */
private const val EDIT_SYNC_MS = 120L

/**
 * VS Code 风格编辑器外壳。
 *
 * 布局为“活动栏 / 资源管理器 / 代码区”。活动栏常驻，侧边栏宽度在设置页调整。
 * 的齿轮进入设置页，右侧显示当前文件的语言与保存状态。
 */
@Composable
public fun EditorScreen(
    controller: EditorController,
    root: FileSource,
    modifier: Modifier = Modifier,
    startWithSidebar: Boolean = true,
    onWorkspaceChange: (String) -> Unit = {},
    onResetWorkspace: () -> Unit = {},
) {
    val state by controller.state.collectAsState()
    val settings = state.settings
    val theme = EditorThemes.resolve(settings.themeId)
    val palette = theme.palette
    val backdrop = theme.backdrop
    val view = LocalView.current

    LaunchedEffect(theme.dark) {
        val activity = view.context.findActivity() ?: return@LaunchedEffect
        WindowCompat.getInsetsController(activity.window, view).apply {
            isAppearanceLightStatusBars = !theme.dark
            isAppearanceLightNavigationBars = !theme.dark
        }
    }

    var expandedDirs by remember { mutableStateOf(emptySet<String>()) }
    var refreshToken by remember { mutableStateOf(0) }
    val rows = remember(root, expandedDirs, refreshToken) { flattenTree(root, expandedDirs) }
    val currentDir = root

    var editor by remember { mutableStateOf<CodeEditor?>(null) }
    var showSidebar by rememberSaveable { mutableStateOf(startWithSidebar) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showTerminal by rememberSaveable { mutableStateOf(false) }
    var reloadToken by remember { mutableStateOf(0) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var replaceVisible by rememberSaveable { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchReplacement by remember { mutableStateOf("") }
    var searchInfo by remember { mutableStateOf("") }
    var searchTick by remember { mutableStateOf(0) }
    var gotoOpen by remember { mutableStateOf(false) }
    var gotoText by remember { mutableStateOf("") }
    var cursorLine by remember { mutableStateOf(1) }
    var cursorColumn by remember { mutableStateOf(1) }
    var pending by remember { mutableStateOf<FileAction?>(null) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Remember what was actually opened so the empty state can offer it back.
    LaunchedEffect(state.activePath) {
        val path = state.activePath ?: return@LaunchedEffect
        if (settings.recentFiles.firstOrNull() == path) return@LaunchedEffect
        controller.setSettings(
            settings.copy(recentFiles = listOf(path) + settings.recentFiles.filter { it != path }),
        )
    }
    LaunchedEffect(searchOpen, searchQuery, searchTick, editor) {
        val target = editor ?: return@LaunchedEffect
        if (!searchOpen) return@LaunchedEffect

        val searcher = target.searcher
        if (searchQuery.isEmpty()) {
            searcher.stopSearch()
            searchInfo = ""
            return@LaunchedEffect
        }

        runCatching {
            searcher.search(searchQuery, EditorSearcher.SearchOptions(false, false))
            val total = searcher.matchedPositionCount
            searchInfo = if (total <= 0) "0/0" else "${searcher.currentMatchedPositionIndex + 1}/$total"
        }
    }

    DisposableEffect(editor, state.activePath) {
        cursorLine = 1
        cursorColumn = 1

        val target = editor
        val receipt =
            if (target == null) {
                null
            } else {
                target.subscribeEvent(SelectionChangeEvent::class.java) { _, _ ->
                    runCatching {
                        cursorLine = target.cursor.leftLine + 1
                        cursorColumn = target.cursor.leftColumn + 1
                    }
                }
            }

        onDispose { receipt?.unsubscribe() }
    }

    var folderPicker by remember { mutableStateOf(false) }

    if (folderPicker) {
        FolderPickerScreen(
            startAt = remember { LocalFileSource(StorageAccess.sharedStorageRoot()) },
            palette = palette,
            onDismiss = { folderPicker = false },
            onPick = { directory ->
                folderPicker = false
                onWorkspaceChange(directory.path)
            },
            modifier = modifier,
        )
        return
    }

    if (showTerminal) {
        TerminalScreen(
            settings = settings,
            onBack = { showTerminal = false },
            onOpenSettings = {
                showTerminal = false
                showSettings = true
            },
            modifier = modifier,
        )
        return
    }

    if (showSettings) {
        SettingsScreen(
            settings = settings,
            workspacePath = root.path,
            onBack = { showSettings = false },
            onChange = { controller.setSettings(it) },
            onResetWorkspace = onResetWorkspace,
            onPickWorkspace = {
                if (StorageAccess.hasAllFilesAccess(view.context)) {
                    folderPicker = true
                } else {
                    StorageAccess.requestAllFilesAccess(view.context)
                }
            },
            modifier = modifier,
        )
        return
    }

    if (gotoOpen) {
        AlertDialog(
            onDismissRequest = { gotoOpen = false },
            title = { Text(text = "跳转到行", color = palette.text, fontSize = 13.sp) },
            text = {
                Column {
                    Text(
                        text = "共 ${editor?.text?.lineCount ?: 0} 行",
                        color = palette.textMuted,
                        fontSize = 11.sp,
                    )

                    Spacer(Modifier.height(6.dp))

                    CompactField(
                        value = gotoText,
                        placeholder = "行号",
                        onValueChange = { gotoText = it.filter { ch -> ch.isDigit() } },
                        palette = palette,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val line = gotoText.toIntOrNull()
                        if (line != null) {
                            editor?.let { target ->
                                val clamped = line.coerceIn(1, maxOf(1, target.text.lineCount))
                                target.setSelection(clamped - 1, 0)
                                target.ensureSelectionVisible()
                            }
                        }
                        gotoOpen = false
                    },
                ) {
                    Text(text = "跳转", color = palette.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { gotoOpen = false }) {
                    Text(text = "取消", color = palette.textMuted)
                }
            },
            containerColor = palette.panel,
        )
    }

    val session = state.activePath?.let { controller.session(it) }
    val activeScope = remember(state.activePath) { state.active?.let { Languages.scopeFor(it.title) } }

    Box(modifier = modifier.fillMaxSize()) {

    Row(
        modifier =
            modifier
                .fillMaxSize()
                .background(palette.background)
                .windowInsetsPadding(WindowInsets.systemBars),
    ) {
        ActivityBar(
            expanded = showSidebar,
            palette = palette,
            onToggle = { showSidebar = !showSidebar },
            onOpenTerminal = { showTerminal = true },
            onOpenSettings = { showSettings = true },
        )

        Box(Modifier.width(1.dp).fillMaxHeight().background(palette.border))

        AnimatedVisibility(
            visible = showSidebar,
            enter = expandHorizontally(),
            exit = shrinkHorizontally(),
        ) {
            Row(Modifier.fillMaxHeight()) {
            Sidebar(
                width = settings.sidebarWidth.dp,
                currentDir = currentDir,
                activePath = state.activePath,
                rows = rows,
                palette = palette,
                onToggleDirectory = { path ->
                    expandedDirs = if (path in expandedDirs) expandedDirs - path else expandedDirs + path
                },
                onOpen = { controller.open(it) },
                onRefresh = { refreshToken++ },
                onNewFile = { pending = FileAction.CreateFile(it) },
                onNewDirectory = { pending = FileAction.CreateDirectory(it) },
                onRename = { pending = FileAction.Rename(it) },
                onDelete = { pending = FileAction.Delete(it) },
                selectedPaths = selectedPaths,
                onEnterSelection = { path -> selectedPaths = setOf(path) },
                onToggleSelection = { path ->
                    selectedPaths = if (path in selectedPaths) selectedPaths - path else selectedPaths + path
                },
                onCancelSelection = { selectedPaths = emptySet() },
                onDeleteSelected = { targets ->
                    if (targets.isNotEmpty()) pending = FileAction.DeleteMany(targets)
                },
                onSelectAll = { selectedPaths = rows.map { it.path }.toSet() },
            )

            Box(Modifier.width(1.dp).fillMaxHeight().background(palette.border))
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            if (state.documents.isNotEmpty()) {
            TabStrip(
                state = state,
                palette = palette,
                onSelect = { controller.select(it) },
                onOpenSearch = { searchOpen = true },
                onClose = { controller.close(it) },
            )

            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
            }
            AnimatedVisibility(
                visible = searchOpen,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                Column {
                    SearchBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        replacement = searchReplacement,
                        onReplacementChange = { searchReplacement = it },
                        info = searchInfo,
                        replaceVisible = replaceVisible,
                        palette = palette,
                        onPrevious = { editor?.searcher?.gotoPrevious() },
                        onNext = { editor?.searcher?.gotoNext() },
                        onReplace = {
                            editor?.searcher?.replaceCurrentMatch(searchReplacement)
                            searchTick++
                        },
                        onReplaceAll = {
                            editor?.searcher?.replaceAll(searchReplacement)
                            searchTick++
                        },
                        onToggleReplace = { replaceVisible = !replaceVisible },
                        onClose = {
                            searchOpen = false
                            editor?.searcher?.stopSearch()
                            searchInfo = ""
                        },
                    )

                    Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
                }
            }


            Box(
                Modifier.weight(1f).pointerInput(settings.autoHideExplorer) {
                    if (!settings.autoHideExplorer) return@pointerInput

                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Press) showSidebar = false
                        }
                    }
                },
            ) {
                ThemeBackdrop(
                    backdrop = backdrop.copy(dim = settings.backdropDim),
                    modifier = Modifier.matchParentSize(),
                )

                if (session == null && backdrop.isActive) {
                    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.45f)))
                }

                if (session == null) {
                    EmptyState(
                        palette = palette,
                        root = currentDir,
                        recentFiles = settings.recentFiles,
                        onOpen = { controller.open(it) },
                        onOpenRecent = { path ->
                            runCatching { LocalFileSource(path) }.getOrNull()?.let { controller.open(it) }
                        },
                    )
                } else {
                    CodeSurface(
                        session = session,
                        scope = activeScope,
                        themeDark = theme.dark,
                        backdropActive = backdrop.isActive,
                        palette = palette,
                        settings = settings,
                        reloadToken = reloadToken,
                        onReady = { editor = it },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))

                if (settings.showKeyBar) {
                    KeyBar(
                        palette = palette,
                        onText = { text -> editor?.commitText(text) },
                        onMove = { delta ->
                            editor?.let { target ->
                                val text = target.text
                                val cursor = target.cursor
                                val line = cursor.leftLine
                                val column = cursor.leftColumn
                                if (delta < 0) {
                                    if (column > 0) {
                                        target.setSelection(line, column - 1)
                                    } else if (line > 0) {
                                        target.setSelection(line - 1, text.getColumnCount(line - 1))
                                    }
                                } else if (column < text.getColumnCount(line)) {
                                    target.setSelection(line, column + 1)
                                } else if (line < text.lineCount - 1) {
                                    target.setSelection(line + 1, 0)
                                }
                            }
                        },
                        onUndo = { editor?.undo() },
                        onRedo = { editor?.redo() },
                    )
                }

            StatusBar(
                state = state,
                rootPath = root.path,
                cursorLabel = { "$cursorLine:$cursorColumn" },
                onGoto = { gotoOpen = true },
                palette = palette,
                onSave = { editor?.getText()?.toString()?.let { controller.saveFromText(it) } },
                onUndo = { editor?.undo() },
                onRedo = { editor?.redo() },
            )
        }
    }

    }

    when (val action = pending) {
        is FileAction.CreateFile ->
            NameDialog(
                title = "新建文件",
                initial = "",
                palette = palette,
                onDismiss = { pending = null },
                onConfirm = { name ->
                    pending = null
                    val created = action.directory.child(name)
                    if (created != null && created.createFile()) {
                        refreshToken++
                        controller.open(created)
                    }
                },
            )

        is FileAction.CreateDirectory ->
            NameDialog(
                title = "新建文件夹",
                initial = "",
                palette = palette,
                onDismiss = { pending = null },
                onConfirm = { name ->
                    pending = null
                    if (action.directory.child(name)?.createDirectory() == true) {
                        refreshToken++
                    }
                },
            )

        is FileAction.Rename ->
            NameDialog(
                title = "重命名",
                initial = action.target.name,
                palette = palette,
                onDismiss = { pending = null },
                onConfirm = { name ->
                    pending = null
                    val wasOpen = controller.session(action.target.path) != null
                    if (action.target.rename(name) != null) {
                        // The tab still points at the old path, so drop it rather than leave a dead entry.
                        if (wasOpen) controller.close(action.target.path)
                        refreshToken++
                    }
                },
            )

        is FileAction.Delete ->
            ConfirmDialog(
                title = "删除",
                message = "确定要删除「${action.target.name}」吗？此操作不可撤销。",
                palette = palette,
                onDismiss = { pending = null },
                onConfirm = {
                    pending = null
                    controller.close(action.target.path)
                    action.target.delete()
                    selectedPaths = selectedPaths - action.target.path
                    refreshToken++
                },
            )

        is FileAction.DeleteMany ->
            ConfirmDialog(
                title = "删除 ${action.targets.size} 项",
                message = "确定要删除选中的 ${action.targets.size} 项吗？文件夹会连同内部文件一起删除，此操作不可撤销。",
                palette = palette,
                onDismiss = { pending = null },
                onConfirm = {
                    pending = null
                    action.targets.forEach { target ->
                        controller.close(target.path)
                        target.delete()
                    }
                    selectedPaths = emptySet()
                    refreshToken++
                },
            )

        null -> Unit
    }
}

/** 常驻在左侧的竖条，只负责开关资源管理器，自己永远不会消失。 */
@Composable
private fun ActivityBar(
    expanded: Boolean,
    palette: EditorPalette,
    onToggle: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = Modifier.width(ACTIVITY_BAR_WIDTH).fillMaxHeight().background(palette.sidebar),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().height(40.dp).clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            if (expanded) {
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .width(2.dp)
                        .height(40.dp)
                        .background(palette.accent),
                )
            }

            Text(text = "\u2630", color = if (expanded) palette.text else palette.textMuted, fontSize = 16.sp)
        }

        Spacer(Modifier.weight(1f))

        Box(
            modifier = Modifier.fillMaxWidth().height(40.dp).clickable(onClick = onOpenTerminal),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = ">_", color = palette.textMuted, fontSize = 12.sp)
        }

        Box(
            modifier = Modifier.fillMaxWidth().height(40.dp).clickable(onClick = onOpenSettings),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = "\u2699", color = palette.textMuted, fontSize = 19.sp)
        }

        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun Sidebar(
    width: Dp,
    currentDir: FileSource,
    activePath: String?,
    rows: List<TreeRow>,
    palette: EditorPalette,
    onToggleDirectory: (String) -> Unit,
    onOpen: (FileSource) -> Unit,
    onRefresh: () -> Unit,
    onNewFile: (FileSource) -> Unit,
    onNewDirectory: (FileSource) -> Unit,
    onRename: (FileSource) -> Unit,
    onDelete: (FileSource) -> Unit,
    selectedPaths: Set<String>,
    onEnterSelection: (String) -> Unit,
    onToggleSelection: (String) -> Unit,
    onCancelSelection: () -> Unit,
    onDeleteSelected: (List<FileSource>) -> Unit,
    onSelectAll: () -> Unit,
) {
    val selecting = selectedPaths.isNotEmpty()
    val selectedRows = rows.filter { it.path in selectedPaths }
    Column(Modifier.width(width).fillMaxHeight().background(palette.sidebar)) {
        if (selecting) {
            SelectionHeader(
                selectedCount = selectedRows.size,
                selectedRows = selectedRows,
                palette = palette,
                onCancel = onCancelSelection,
                onDelete = { onDeleteSelected(selectedRows.map { row -> row.source }) },
                onRename = onRename,
                onNewFileHere = onNewFile,
                onSelectAll = onSelectAll,
            )
        } else {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "资源管理器", color = palette.textMuted, fontSize = 10.sp, modifier = Modifier.weight(1f))

            AddMenuButton(
                palette = palette,
                onNewFile = { onNewFile(currentDir) },
                onNewDirectory = { onNewDirectory(currentDir) },
            )

            Box(
                modifier = Modifier.size(20.dp).clickable(onClick = onRefresh),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "\u21BB", color = palette.textMuted, fontSize = 11.sp)
            }
        }
        }

        LazyColumn(Modifier.fillMaxSize()) {
            items(items = rows, key = { it.path }) { row ->
                FileRow(
                    row = row,
                    active = row.path == activePath,
                    selected = row.path in selectedPaths,
                    selecting = selecting,
                    palette = palette,
                    onToggle = { onToggleDirectory(row.path) },
                    onOpen = onOpen,
                    onRename = onRename,
                    onNewFileHere = onNewFile,
                    onDelete = onDelete,
                    onEnterSelection = { onEnterSelection(row.path) },
                    onToggleSelection = { onToggleSelection(row.path) },
                )
            }
        }
    }
}

/** Compact toolbar that replaces the explorer header while rows are selected. */
@Composable
private fun SelectionHeader(
    selectedCount: Int,
    selectedRows: List<TreeRow>,
    palette: EditorPalette,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onRename: (FileSource) -> Unit,
    onNewFileHere: (FileSource) -> Unit,
    onSelectAll: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val single = selectedRows.singleOrNull()

    Row(
        modifier = Modifier.fillMaxWidth().height(32.dp).padding(start = 6.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(22.dp).clickable(onClick = onCancel),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = "\u2715", color = palette.textMuted, fontSize = 12.sp)
        }

        Text(
            text = "已选 $selectedCount",
            color = palette.accent,
            fontSize = 10.sp,
            modifier = Modifier.weight(1f),
        )

        Box(
            modifier = Modifier.size(22.dp).clickable(onClick = onDelete),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = "\u232B", color = palette.error, fontSize = 12.sp)
        }

        Box {
            Box(
                modifier = Modifier.size(22.dp).clickable { menuOpen = true },
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "\u22EF", color = palette.textMuted, fontSize = 13.sp)
            }

            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(text = "重命名", fontSize = 12.sp) },
                    enabled = single != null,
                    onClick = {
                        menuOpen = false
                        single?.let { row -> onRename(row.source) }
                    },
                )
                DropdownMenuItem(
                    text = { Text(text = "在此新建文件", fontSize = 12.sp) },
                    enabled = single != null && single.isDirectory,
                    onClick = {
                        menuOpen = false
                        single?.let { row -> onNewFileHere(row.source) }
                    },
                )
                DropdownMenuItem(
                    text = { Text(text = "全选", fontSize = 12.sp) },
                    onClick = {
                        menuOpen = false
                        onSelectAll()
                    },
                )
            }
        }
    }
}

/** "+" button in the explorer header; reveals the create actions. */
@Composable
private fun AddMenuButton(
    palette: EditorPalette,
    onNewFile: () -> Unit,
    onNewDirectory: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }

    Box {
        Box(
            modifier = Modifier.size(20.dp).clickable { open = true },
            contentAlignment = Alignment.Center,
        ) {
            Text(text = "+", color = palette.textMuted, fontSize = 14.sp)
        }

        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(text = "新建文件", fontSize = 12.sp) },
                onClick = {
                    open = false
                    onNewFile()
                },
            )
            DropdownMenuItem(
                text = { Text(text = "新建文件夹", fontSize = 12.sp) },
                onClick = {
                    open = false
                    onNewDirectory()
                },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(
    row: TreeRow,
    active: Boolean,
    selected: Boolean,
    selecting: Boolean,
    palette: EditorPalette,
    onToggle: () -> Unit,
    onOpen: (FileSource) -> Unit,
    onRename: (FileSource) -> Unit,
    onNewFileHere: (FileSource) -> Unit,
    onDelete: (FileSource) -> Unit,
    onEnterSelection: () -> Unit,
    onToggleSelection: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Box {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .background(
                        when {
                            selected -> palette.selection
                            active -> palette.tabActive
                            else -> Color.Transparent
                        },
                    )
                    .combinedClickable(
                        onClick = {
                            when {
                                selecting -> onToggleSelection()
                                row.isDirectory -> onToggle()
                                else -> onOpen(row.source)
                            }
                        },
                        onLongClick = { if (selecting) menuOpen = true else onEnterSelection() },
                    )
                    .padding(start = 4.dp + TREE_INDENT * row.depth, end = 8.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selecting) {
                Text(
                    text = if (selected) "\u2713" else "\u25CB",
                    color = if (selected) palette.accent else palette.textMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.width(12.dp),
                )
            } else if (row.isDirectory) {
                Text(
                    text = if (row.expanded) "\u25BE" else "\u25B8",
                    color = palette.textMuted,
                    fontSize = 9.sp,
                    modifier = Modifier.width(12.dp),
                )
            } else {
                Spacer(Modifier.width(12.dp))
                Box(Modifier.size(7.dp).background(fileColor(row.source.name, palette), RoundedCornerShape(1.dp)))
                Spacer(Modifier.width(6.dp))
            }

            Text(
                text = row.source.name,
                color = if (row.isDirectory) palette.textMuted else palette.text,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            if (row.isDirectory) {
                DropdownMenuItem(
                    text = { Text(text = "在此新建文件", fontSize = 12.sp) },
                    onClick = {
                        menuOpen = false
                        onNewFileHere(row.source)
                    },
                )
            }

            DropdownMenuItem(
                text = { Text(text = "重命名", fontSize = 12.sp) },
                onClick = {
                    menuOpen = false
                    onRename(row.source)
                },
            )
            DropdownMenuItem(
                text = { Text(text = "删除", fontSize = 12.sp) },
                onClick = {
                    menuOpen = false
                    onDelete(row.source)
                },
            )
        }
    }
}


@Composable
private fun TabStrip(
    state: EditorUiState,
    palette: EditorPalette,
    onSelect: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onClose: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(34.dp).background(palette.panel),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(6.dp))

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

        Box(
            modifier = Modifier.fillMaxHeight().clickable(onClick = onOpenSearch).padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = "查找",
                tint = palette.textMuted,
                modifier = Modifier.size(15.dp),
            )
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
    Box(Modifier.fillMaxHeight()) {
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
                contentDescription = "关闭",
                tint = palette.textMuted,
                modifier = Modifier.size(13.dp).clickable { onClose(document.path) },
            )
        }

        // VS Code marks the active tab with a thin accent bar on top.
        if (active) {
            Box(Modifier.align(Alignment.TopStart).fillMaxWidth().height(2.dp).background(palette.accent))
        }
    }
}

/** Values that require a Sora relayout, diffed to avoid re-laying out on every recomposition. */
private data class CodeStyleKey(
    val fontSize: Float,
    val lineNumbers: Boolean,
    val wordWrap: Boolean,
    val bold: Boolean,
    val tabSize: Int,
) {
    companion object {
        fun of(settings: EditorSettings): CodeStyleKey =
            CodeStyleKey(
                fontSize = settings.fontSize,
                lineNumbers = settings.showLineNumbers,
                wordWrap = settings.wordWrap,
                bold = settings.boldText,
                tabSize = settings.tabSize,
            )
    }
}

/** Monospace typeface in the requested weight; the default one reads too thin on dark backgrounds. */
private fun codeTypeface(bold: Boolean): Typeface =
    Typeface.create(Typeface.MONOSPACE, if (bold) Typeface.BOLD else Typeface.NORMAL)

@Composable
private fun CodeSurface(
    session: EditorSession,
    scope: String?,
    themeDark: Boolean,
    backdropActive: Boolean,
    palette: EditorPalette,
    settings: EditorSettings,
    reloadToken: Int,
    onReady: (CodeEditor) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val latestOnReady by rememberUpdatedState(onReady)

    key(session.file.path, reloadToken) {
        val scheme = remember { SoraColorScheme(palette) }
        var lastStyle by remember { mutableStateOf(CodeStyleKey.of(settings)) }
        var lastPalette by remember { mutableStateOf<EditorPalette?>(null) }
        var editorRef by remember { mutableStateOf<CodeEditor?>(null) }
        var appliedScope by remember { mutableStateOf<String?>(null) }
        var appliedDark by remember { mutableStateOf<Boolean?>(null) }
        val edits = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 64) }

        AndroidView(
            modifier = modifier,
            onRelease = { view -> view.release() },
            factory = { ctx ->
                CodeEditor(ctx).apply {
                    setColorScheme(scheme)
                    // The scheme only paints itself once it is handed a palette, and the first frame must not be white.
                    scheme.setPalette(palette)
                    scheme.setSurfaceOpacity(if (backdropActive) settings.surfaceOpacity else 1f)
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    setText(session.document.text)
                    setTextSize(settings.fontSize)
                    setTypefaceText(codeTypeface(settings.boldText))
                    setLineNumberEnabled(settings.showLineNumbers)
                    setWordwrap(settings.wordWrap)
                    setTabWidth(settings.tabSize)
                    setEditable(true)
                    // Subscribed after setText, so loading a file does not count as an edit.
                    subscribeEvent(ContentChangeEvent::class.java) { _, _ -> edits.tryEmit(Unit) }
                    editorRef = this
                    latestOnReady(this)
                }
            },
            update = { view ->
                scheme.setSurfaceOpacity(if (backdropActive) settings.surfaceOpacity else 1f)

                if (lastPalette != palette) {
                    scheme.setPalette(palette)
                    lastPalette = palette
                }

                val style = CodeStyleKey.of(settings)
                if (style != lastStyle) {
                    view.setTextSize(settings.fontSize)
                    view.setLineNumberEnabled(settings.showLineNumbers)
                    view.setWordwrap(settings.wordWrap)
                    view.setTabWidth(settings.tabSize)
                    view.setTypefaceText(codeTypeface(settings.boldText))
                    lastStyle = style
                }
            },
        )

        // Mirror edits back into the Document, coalesced so typing does not copy the buffer per keystroke.
        LaunchedEffect(editorRef, session) {
            val editor = editorRef ?: return@LaunchedEffect
            val document = session.document

            edits.collectLatest {
                delay(EDIT_SYNC_MS)
                val live = editor.text.toString()
                if (live != document.text) {
                    document.replace(0, document.length, live)
                }
            }
        }

        LaunchedEffect(editorRef, scope, themeDark) {
            val editor = editorRef ?: return@LaunchedEffect
            val target = scope ?: return@LaunchedEffect
            if (appliedScope == target && appliedDark == themeDark) return@LaunchedEffect

            val prepared =
                withContext(Dispatchers.IO) {
                    if (!TextMateSupport.ensureLoaded(context)) {
                        null
                    } else {
                        TextMateSupport.applyTheme(themeDark)?.let { theme ->
                            TextMateSupport.createLanguage(target)?.let { language -> theme to language }
                        }
                    }
                } ?: return@LaunchedEffect

            // Token colours resolve through the scheme, so hand it the very theme the language was built with.
            scheme.setTextMateTheme(prepared.first)
            editor.setEditorLanguage(prepared.second)
            appliedScope = target
            appliedDark = themeDark
            editor.invalidate()
        }
    }
}

@Composable
private fun EmptyState(
    palette: EditorPalette,
    root: FileSource,
    recentFiles: List<String>,
    onOpen: (FileSource) -> Unit,
    onOpenRecent: (String) -> Unit,
) {
    var files by remember(root) { mutableStateOf<List<FileSource>>(emptyList()) }

    LaunchedEffect(root) {
        files =
            runCatching { root.children().filter { !it.isDirectory() } }
                .getOrDefault(emptyList())
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = "Xed Lite", color = palette.text.copy(alpha = 0.5f), fontSize = 22.sp)
        Spacer(Modifier.height(6.dp))
        Text(text = "从左侧资源管理器选择文件，或点下面任意文件开始编辑", color = palette.textMuted, fontSize = 11.sp)

        if (recentFiles.isNotEmpty()) {
            Spacer(Modifier.height(22.dp))
            Column(Modifier.fillMaxWidth()) {
                Text(text = "最近打开", color = palette.textMuted, fontSize = 10.sp)
                Spacer(Modifier.height(4.dp))

                recentFiles.take(6).forEach { path ->
                    val name = path.substringAfterLast('/')
                    val parent = path.substringBeforeLast('/', "").substringAfterLast('/')

                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable { onOpenRecent(path) }
                                .padding(horizontal = 6.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = name,
                            color = palette.text,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )

                        if (parent.isNotEmpty()) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = parent,
                                color = palette.textMuted,
                                fontSize = 9.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        if (files.isNotEmpty()) {
            Spacer(Modifier.height(22.dp))

            Column(Modifier.fillMaxWidth()) {
                Text(text = "工作区文件", color = palette.textMuted, fontSize = 10.sp)
                Spacer(Modifier.height(4.dp))

                files.take(10).forEach { file ->
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable { onOpen(file) }
                                .padding(horizontal = 6.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = file.name,
                            color = palette.text,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBar(
    state: EditorUiState,
    rootPath: String,
    cursorLabel: () -> String,
    onGoto: () -> Unit,
    palette: EditorPalette,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit,
) {
    // Absolute paths eat the whole bar, so show only the workspace-relative part.
    val displayPath =
        state.activePath?.let { path ->
            path.removePrefix(rootPath.trimEnd('/') + "/").takeIf { it.isNotEmpty() && it != path }
                ?: path.substringAfterLast('/')
        }

    Row(
        modifier = Modifier.fillMaxWidth().height(30.dp).background(palette.accent),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = displayPath ?: "未打开文件",
            color = Color.White,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 8.dp),
        )

        if (state.activePath != null) {
            Text(
                text = cursorLabel(),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.clickable(onClick = onGoto).padding(horizontal = 6.dp),
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusAction(label = "\u21B6", onClick = onUndo)
            StatusAction(label = "\u21B7", onClick = onRedo)
            StatusAction(label = "保存", onClick = onSave)

            if (state.activeIsDirty) {
                Text(text = "\u25CF", color = Color.White, fontSize = 11.sp, modifier = Modifier.padding(end = 2.dp))
            }

        }
    }
}

@Composable
private fun StatusAction(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        color = Color.White,
        fontSize = 11.sp,
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 9.dp, vertical = 4.dp),
    )
}

/** One visible line of the explorer tree, already flattened for [LazyColumn]. */
private data class TreeRow(
    val source: FileSource,
    val depth: Int,
    val isDirectory: Boolean,
    val expanded: Boolean,
) {
    val path: String get() = source.path
}

/**
 * Flattens the directory tree into rows, walking only into directories listed in [expanded].
 *
 * Directories come first and entries are sorted case-insensitively, matching what most file explorers do.
 */
private fun flattenTree(root: FileSource, expanded: Set<String>): List<TreeRow> {
    val rows = mutableListOf<TreeRow>()

    fun walk(directory: FileSource, depth: Int) {
        val children =
            runCatching { directory.children() }
                .getOrDefault(emptyList())
                .map { child -> child to runCatching { child.isDirectory() }.getOrDefault(false) }
                .sortedWith(compareBy({ !it.second }, { it.first.name.lowercase() }))

        children.forEach { (child, isDirectory) ->
            val isExpanded = isDirectory && child.path in expanded
            rows += TreeRow(child, depth, isDirectory, isExpanded)
            if (isExpanded) walk(child, depth + 1)
        }
    }

    walk(root, 0)
    return rows
}
/** Accent colour of the dot shown in front of a file, derived from its extension. */
private fun fileColor(name: String, palette: EditorPalette): Color =
    when (name.substringAfterLast('.', "").lowercase()) {
        "kt",
        "kts",
        "java",
        "rs",
        "c",
        "h",
        "cpp",
        "cc",
        "hpp" -> palette.keyword
        "md",
        "txt" -> palette.accent
        "json",
        "yml",
        "yaml",
        "toml",
        "ini",
        "conf" -> palette.warning
        "html",
        "htm",
        "xml",
        "css" -> palette.number
        "go",
        "py",
        "sh",
        "bash" -> palette.string
        "sql",
        "diff",
        "patch" -> palette.comment
        else -> palette.textMuted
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

/** Explorer operation that needs a dialog before it can run. */
private sealed interface FileAction {
    data class CreateFile(val directory: FileSource) : FileAction

    data class CreateDirectory(val directory: FileSource) : FileAction

    data class Rename(val target: FileSource) : FileAction

    data class Delete(val target: FileSource) : FileAction
    data class DeleteMany(val targets: List<FileSource>) : FileAction
}

/** Asks for a single plain name; used for both creating and renaming. */
@Composable
private fun NameDialog(
    title: String,
    initial: String,
    palette: EditorPalette,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember(title) { mutableStateOf(initial) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title, color = palette.text, fontSize = 14.sp) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                textStyle = TextStyle(color = palette.text, fontSize = 13.sp),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { if (value.isNotBlank()) onConfirm(value.trim()) }) {
                Text(text = "确定", color = palette.accent, fontSize = 13.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消", color = palette.textMuted, fontSize = 13.sp)
            }
        },
        containerColor = palette.panel,
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    palette: EditorPalette,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title, color = palette.text, fontSize = 14.sp) },
        text = { Text(text = message, color = palette.textMuted, fontSize = 12.sp) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(text = "删除", color = palette.error, fontSize = 13.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消", color = palette.textMuted, fontSize = 13.sp)
            }
        },
        containerColor = palette.panel,
    )
}

/** Paints the theme backdrop (picture or looping video) behind the editor shell. */
@Composable
private fun ThemeBackdrop(backdrop: EditorBackdrop, modifier: Modifier = Modifier) {
    if (!backdrop.isActive) return

    Box(modifier) {
        when (backdrop.type) {
            EditorBackdrop.Kind.Image -> {
                val bitmap = remember(backdrop.path) {
                    runCatching { BitmapFactory.decodeFile(backdrop.path) }.getOrNull()
                }
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            EditorBackdrop.Kind.Video -> VideoBackdrop(path = backdrop.path)

            EditorBackdrop.Kind.None -> Unit
        }

        // A scrim keeps syntax colours readable on busy pictures.
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = backdrop.dim)))
    }
}

@Composable
private fun VideoBackdrop(path: String) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            VideoView(context).apply {
                setVideoPath(path)
                setOnPreparedListener { player ->
                    player.isLooping = true
                    player.setVolume(0f, 0f)
                    start()
                }
                setOnErrorListener { _, _, _ -> true }
            }
        },
    )
}

/** Compact find & replace bar shown between the tab strip and the code surface. */
@Composable
private fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    replacement: String,
    onReplacementChange: (String) -> Unit,
    info: String,
    replaceVisible: Boolean,
    palette: EditorPalette,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onReplace: () -> Unit,
    onReplaceAll: () -> Unit,
    onToggleReplace: () -> Unit,
    onClose: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().background(palette.panel)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactField(
                value = query,
                placeholder = "查找",
                onValueChange = onQueryChange,
                palette = palette,
                modifier = Modifier.weight(1f),
            )

            Spacer(Modifier.width(6.dp))

            Text(
                text = info,
                color = palette.textMuted,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.width(38.dp),
            )

            BarAction(label = "\u2191", onClick = onPrevious, palette = palette)
            BarAction(label = "\u2193", onClick = onNext, palette = palette)
            BarAction(
                label = "\u21C4",
                onClick = onToggleReplace,
                palette = palette,
                tint = if (replaceVisible) palette.accent else palette.textMuted,
            )
            BarAction(label = "\u2715", onClick = onClose, palette = palette)
        }

        if (replaceVisible) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompactField(
                    value = replacement,
                    placeholder = "替换为",
                    onValueChange = onReplacementChange,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                )

                Text(
                    text = "替换",
                    color = palette.accent,
                    fontSize = 11.sp,
                    modifier = Modifier.clickable(onClick = onReplace).padding(horizontal = 6.dp, vertical = 4.dp),
                )

                Text(
                    text = "全部",
                    color = palette.accent,
                    fontSize = 11.sp,
                    modifier = Modifier.clickable(onClick = onReplaceAll).padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun CompactField(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    palette: EditorPalette,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .background(palette.background, RoundedCornerShape(3.dp))
                .padding(horizontal = 7.dp, vertical = 6.dp),
    ) {
        if (value.isEmpty()) {
            Text(text = placeholder, color = palette.textMuted, fontSize = 11.sp)
        }

        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = palette.text, fontSize = 11.sp, fontFamily = FontFamily.Monospace),
            cursorBrush = SolidColor(palette.accent),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun BarAction(
    label: String,
    onClick: () -> Unit,
    palette: EditorPalette,
    tint: Color = palette.textMuted,
) {
    Box(
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, color = tint, fontSize = 12.sp)
    }
}

/** Characters offered by the quick key bar, in display order. */
private val KEY_BAR_TEXT_KEYS: List<String> =
    listOf("{", "}", "(", ")", "[", "]", "\"", "'", "/", "\\", "-", "=", ":", ";", "_")

/** Row of one-tap keys shown above the status bar. */
@Composable
private fun KeyBar(
    palette: EditorPalette,
    onText: (String) -> Unit,
    onMove: (Int) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(palette.panel)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 3.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KeyChip(label = "Tab", palette = palette, onClick = { onText("\t") })
        KeyChip(label = "\u2190", palette = palette, onClick = { onMove(-1) })
        KeyChip(label = "\u2192", palette = palette, onClick = { onMove(1) })

        KEY_BAR_TEXT_KEYS.forEach { key ->
            KeyChip(label = key, palette = palette, onClick = { onText(key) })
        }

        KeyChip(label = "\u21B6", palette = palette, onClick = onUndo)
        KeyChip(label = "\u21B7", palette = palette, onClick = onRedo)
    }
}

@Composable
private fun KeyChip(label: String, palette: EditorPalette, onClick: () -> Unit) {
    Box(
        modifier =
            Modifier
                .padding(horizontal = 2.dp)
                .background(palette.background, RoundedCornerShape(3.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 9.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, color = palette.text, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
    }
}
