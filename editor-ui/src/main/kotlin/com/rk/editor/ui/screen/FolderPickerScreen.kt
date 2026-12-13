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
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rk.editor.core.io.FileSource
import com.rk.editor.ui.theme.EditorPalette

/**
 * Minimal folder browser used to pick the workspace root.
 *
 * Only directories are listed; the current folder is the one that gets picked, so there is no separate "select" step per
 * entry.
 */
@Composable
public fun FolderPickerScreen(
    startAt: FileSource,
    palette: EditorPalette,
    onDismiss: () -> Unit,
    onPick: (FileSource) -> Unit,
    modifier: Modifier = Modifier,
) {
    var current by remember { mutableStateOf(startAt) }

    val directories =
        remember(current) {
            runCatching { current.children().filter { it.isDirectory() } }.getOrDefault(emptyList())
        }
    val parent = remember(current) { runCatching { current.parent() }.getOrNull() }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(palette.background)
                .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(44.dp).background(palette.panel),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.fillMaxHeight().clickable(onClick = onDismiss).padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "\u2715", color = palette.text, fontSize = 14.sp)
            }

            Text(
                text = "选择工作区文件夹",
                color = palette.text,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )

            Box(
                modifier = Modifier.fillMaxHeight().clickable { onPick(current) }.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "使用此文件夹", color = palette.accent, fontSize = 12.sp)
            }
        }

        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))

        Text(
            text = current.path,
            color = palette.textMuted,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        )

        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))

        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            if (parent != null) {
                item(key = "..") {
                    DirectoryRow(
                        label = "..",
                        isUp = true,
                        palette = palette,
                        onClick = { current = parent },
                    )
                }
            }

            items(items = directories, key = { it.path }) { directory ->
                DirectoryRow(
                    label = directory.name,
                    isUp = false,
                    palette = palette,
                    onClick = { current = directory },
                )
            }
        }
    }
}

@Composable
private fun DirectoryRow(
    label: String,
    isUp: Boolean,
    palette: EditorPalette,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (isUp) "\u2191" else "\u25B8",
            color = palette.textMuted,
            fontSize = 11.sp,
            modifier = Modifier.width(16.dp),
        )

        Spacer(Modifier.width(4.dp))

        Text(
            text = label,
            color = if (isUp) palette.textMuted else palette.text,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
