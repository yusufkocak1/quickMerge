package com.quickmerge.app.ui.pr

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quickmerge.app.data.ChangeKind
import com.quickmerge.app.data.Comment
import com.quickmerge.app.data.DiffLine
import com.quickmerge.app.data.DiffLineType
import com.quickmerge.app.data.FileDiff
import com.quickmerge.app.data.LineSide
import com.quickmerge.app.ui.components.Pill
import com.quickmerge.app.ui.theme.LocalStatusColors
import com.quickmerge.app.ui.theme.MonoStyle

data class LineKey(val path: String, val side: LineSide, val line: Int)

fun inlineCommentIndex(comments: List<Comment>): Map<LineKey, List<Comment>> =
    comments.filter { it.anchor != null }.groupBy { c ->
        val a = c.anchor!!
        LineKey(a.path, a.side, a.line)
    }

private fun commentsFor(index: Map<LineKey, List<Comment>>, path: String, line: DiffLine): List<Comment> {
    val result = mutableListOf<Comment>()
    line.newLine?.let { n -> index[LineKey(path, LineSide.NEW, n)]?.let(result::addAll) }
    if (line.type != DiffLineType.ADDED) line.oldLine?.let { o -> index[LineKey(path, LineSide.OLD, o)]?.let(result::addAll) }
    return result
}

@OptIn(ExperimentalFoundationApi::class)
fun LazyListScope.diffItems(
    files: List<FileDiff>,
    expanded: Set<String>,
    inlineComments: Map<LineKey, List<Comment>>,
    onToggle: (String) -> Unit,
    onLineClick: (FileDiff, DiffLine) -> Unit,
    onReply: (Comment) -> Unit,
) {
    files.forEachIndexed { fileIndex, file ->
        val isOpen = file.path in expanded
        stickyHeader(key = "file-$fileIndex") { FileHeader(file, isOpen) { onToggle(file.path) } }
        if (!isOpen) return@forEachIndexed
        if (file.binary) {
            item(key = "bin-$fileIndex") { Note("İkili (binary) dosya — önizleme yok") }
            return@forEachIndexed
        }
        if (file.hunks.isEmpty()) {
            item(key = "empty-$fileIndex") { Note("İçerik değişikliği yok (yeniden adlandırma veya mod değişikliği)") }
        }
        file.hunks.forEachIndexed { hunkIndex, hunk ->
            item(key = "h-$fileIndex-$hunkIndex") {
                Text(
                    hunk.header,
                    style = MonoStyle,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
            hunk.lines.forEachIndexed { lineIndex, line ->
                item(key = "l-$fileIndex-$hunkIndex-$lineIndex", contentType = "line") {
                    CodeLine(line) { onLineClick(file, line) }
                }
                val comments = commentsFor(inlineComments, file.path, line)
                if (comments.isNotEmpty()) {
                    item(key = "c-$fileIndex-$hunkIndex-$lineIndex") {
                        Column(
                            Modifier.padding(start = 24.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            comments.forEach { CommentCard(it, onReply = onReply) }
                        }
                    }
                }
            }
        }
        item(key = "end-$fileIndex") { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun FileHeader(file: FileDiff, isOpen: Boolean, onClick: () -> Unit) {
    val colors = LocalStatusColors.current
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(
                Modifier.clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Description, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        file.path.substringAfterLast('/'),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val dir = file.path.substringBeforeLast('/', "")
                    if (dir.isNotEmpty() || file.changeKind == ChangeKind.RENAMED) {
                        Text(
                            if (file.changeKind == ChangeKind.RENAMED) "${file.oldPath} →" else dir,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                when (file.changeKind) {
                    ChangeKind.ADDED -> Pill("Yeni", colors.successContainer, colors.success)
                    ChangeKind.DELETED -> Pill("Silindi", colors.dangerContainer, colors.danger)
                    ChangeKind.RENAMED -> Pill("Taşındı", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                    ChangeKind.MODIFIED -> Unit
                }
                Spacer(Modifier.width(8.dp))
                Text("+${file.added}", color = colors.success, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(4.dp))
                Text("−${file.removed}", color = colors.danger, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Icon(if (isOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun CodeLine(line: DiffLine, onClick: () -> Unit) {
    val colors = LocalStatusColors.current
    val (bg, gutter, marker) = when (line.type) {
        DiffLineType.ADDED -> Triple(colors.diffAdded, colors.diffAddedGutter, "+")
        DiffLineType.REMOVED -> Triple(colors.diffRemoved, colors.diffRemovedGutter, "-")
        DiffLineType.CONTEXT -> Triple(Color.Transparent, MaterialTheme.colorScheme.surfaceContainerLow, " ")
    }
    val numberColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    Row(
        Modifier
            .fillMaxWidth()
            .background(bg)
            .clickable(onClick = onClick)
    ) {
        Box(Modifier.background(gutter).padding(horizontal = 4.dp)) {
            Row {
                Text((line.oldLine?.toString() ?: "").padStart(4), style = MonoStyle, color = numberColor)
                Spacer(Modifier.width(4.dp))
                Text((line.newLine?.toString() ?: "").padStart(4), style = MonoStyle, color = numberColor)
            }
        }
        Text(marker, style = MonoStyle, modifier = Modifier.padding(horizontal = 4.dp), color = numberColor)
        Text(line.text.replace("\t", "    "), style = MonoStyle, modifier = Modifier.padding(end = 8.dp))
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(16.dp),
    )
}
