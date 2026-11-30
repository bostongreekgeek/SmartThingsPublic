package com.keepgoing.app.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.keepgoing.app.data.NoteWithDetails
import com.keepgoing.app.data.RepeatMode
import com.keepgoing.app.ui.common.Format
import com.keepgoing.app.ui.theme.NoteColor
import com.keepgoing.app.ui.theme.containerColor
import java.io.File

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun NoteCard(
    nd: NoteWithDetails,
    selected: Boolean,
    moveCheckedToBottom: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val n = nd.note
    val color = NoteColor.of(n.color)
    val container by animateColorAsState(color.containerColor(), label = "card-color")
    val haptics = LocalHapticFeedback.current
    val borderColor = when {
        selected -> MaterialTheme.colorScheme.primary
        color == NoteColor.Default -> MaterialTheme.colorScheme.outlineVariant
        else -> Color.Transparent
    }
    val shape = RoundedCornerShape(14.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            ),
        shape = shape,
        color = container,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
    ) {
        Box {
            Column {
                if (nd.images.isNotEmpty()) CardImages(nd)
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    if (n.title.isNotBlank()) {
                        Text(
                            n.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val hasBody = if (n.isChecklist) nd.items.isNotEmpty() else n.content.isNotBlank()
                    if (n.title.isNotBlank() && hasBody) Spacer(Modifier.height(6.dp))
                    if (n.isChecklist) {
                        ChecklistPreview(nd, moveCheckedToBottom)
                    } else if (n.content.isNotBlank()) {
                        Text(
                            n.content,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = if (n.title.isBlank() && n.content.length < 60) 4 else 10,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.87f),
                        )
                    }
                    if (n.title.isBlank() && !hasBody && nd.images.isEmpty()) {
                        Text(
                            "Empty note",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val chip = Format.reminderChip(n)
                    if (chip != null || nd.labels.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (chip != null) {
                                MiniChip(
                                    text = chip,
                                    icon = {
                                        Icon(
                                            when {
                                                n.hasPlaceReminder -> Icons.Outlined.LocationOn
                                                n.repeat != RepeatMode.None -> Icons.Outlined.Repeat
                                                else -> Icons.Outlined.Alarm
                                            },
                                            null, Modifier.size(14.dp),
                                        )
                                    },
                                    struck = n.reminderFired,
                                )
                            }
                            nd.labels.take(3).forEach { MiniChip(it.name) }
                            if (nd.labels.size > 3) MiniChip("+${nd.labels.size - 3}")
                        }
                    }
                }
            }
            if (selected) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .then(Modifier),
                )
            }
        }
    }
}

@Composable
private fun CardImages(nd: NoteWithDetails) {
    val imgs = nd.images.sortedBy { it.createdAt }
    if (imgs.size == 1) {
        AsyncImage(
            model = File(imgs[0].path),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp, max = 260.dp),
        )
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            imgs.take(3).forEach { img ->
                AsyncImage(
                    model = File(img.path),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.weight(1f).aspectRatio(1f),
                )
            }
        }
    }
}

@Composable
private fun ChecklistPreview(nd: NoteWithDetails, moveCheckedToBottom: Boolean) {
    val items = nd.sortedItems.filter { it.text.isNotBlank() }
    val shown = if (moveCheckedToBottom) items.filter { !it.checked } else items
    val checkedCount = items.count { it.checked }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        shown.take(8).forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (item.checked) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    item.text,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (item.checked) TextDecoration.LineThrough else null,
                    color = if (item.checked) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        val more = shown.size - 8
        if (more > 0) {
            Text(
                "…  $more more",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 24.dp, top = 2.dp),
            )
        }
        if (moveCheckedToBottom && checkedCount > 0) {
            Text(
                if (checkedCount == 1) "+ 1 checked item" else "+ $checkedCount checked items",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 24.dp, top = 2.dp),
            )
        }
    }
}

@Composable
fun MiniChip(text: String, icon: (@Composable () -> Unit)? = null, struck: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f),
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            icon?.invoke()
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textDecoration = if (struck) TextDecoration.LineThrough else null,
            )
        }
    }
}
