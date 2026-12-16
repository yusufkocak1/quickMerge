package com.quickmerge.app.ui.pr

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quickmerge.app.data.Comment
import com.quickmerge.app.ui.components.Avatar
import com.quickmerge.app.ui.components.relativeTime

@Composable
fun CommentCard(comment: Comment, showAnchor: Boolean = false, onReply: (Comment) -> Unit, depth: Int = 0) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (depth == 0) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainer
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(comment.author, 28.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(comment.author.displayName, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(relativeTime(comment.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (showAnchor && comment.anchor != null) {
                Spacer(Modifier.size(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Code, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "${comment.anchor.path}:${comment.anchor.line}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.size(8.dp))
            SelectionContainer { Text(comment.text, style = MaterialTheme.typography.bodyMedium) }
            if (comment.replies.isNotEmpty()) {
                Spacer(Modifier.size(8.dp))
                Column(Modifier.padding(start = 12.dp)) {
                    comment.replies.forEach { reply ->
                        CommentCard(reply, onReply = onReply, depth = depth + 1)
                        Spacer(Modifier.size(6.dp))
                    }
                }
            }
            if (depth == 0) {
                TextButton(onClick = { onReply(comment) }, modifier = Modifier.align(Alignment.End)) {
                    Icon(Icons.AutoMirrored.Outlined.Reply, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Yanıtla")
                }
            }
        }
    }
}
