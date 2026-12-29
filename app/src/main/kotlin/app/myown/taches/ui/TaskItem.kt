package app.myown.taches.ui

import app.myown.core.android.util.tr
import app.myown.taches.R
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Notes
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.SubdirectoryArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.myown.core.android.ui.ColorDot
import app.myown.core.android.ui.parseColor
import app.myown.core.android.util.Dates
import app.myown.core.ical.TaskTiming
import app.myown.taches.data.TaskList
import app.myown.taches.data.TaskRow
import java.time.LocalDate
import java.time.LocalTime

/** Couleur de l'anneau de la case selon la priorité iCalendar (1 = haute … 9 = basse). */
@Composable
fun priorityColor(p: Int): Color = when (p) {
    in 1..4 -> MaterialTheme.colorScheme.error
    5 -> Color(0xFFE8A33D)
    in 6..9 -> MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.outline
}

@Composable
fun CheckCircle(checked: Boolean, color: Color, label: String, onClick: () -> Unit) {
    val bg by animateColorAsState(if (checked) color else Color.Transparent, label = "check")
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClick)
            .semantics { contentDescription = label; role = Role.Checkbox; stateDescription = if (checked) tr(R.string.done) else tr(R.string.to_do) },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(bg).border(2.dp, color, CircleShape), contentAlignment = Alignment.Center) {
            if (checked) Icon(Icons.Filled.Check, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.surface)
        }
    }
}

@Composable
private fun Meta(icon: ImageVector, text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(14.dp), tint = color)
        Spacer(Modifier.width(3.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
    }
}

private fun timeOf(min: Int?) = min?.let { " " + Dates.time(LocalTime.of(it / 60, it % 60)) } ?: ""

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskItem(
    row: TaskRow,
    list: TaskList?,
    showList: Boolean,
    depth: Int,
    subtaskCount: Pair<Int, Int>?,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    onTag: (String) -> Unit = {},
) {
    val today = LocalDate.now()
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
        when (v) {
            SwipeToDismissBoxValue.StartToEnd -> { onToggle(); false }
            // La ligne part avec la tâche ; « rejeté » la garderait cachée après « Annuler ».
            SwipeToDismissBoxValue.EndToStart -> { onDelete(); false }
            else -> false
        }
    }, positionalThreshold = { it * 0.35f })
    val writable = list?.writable != false
    val title = row.summary.ifEmpty { tr(R.string.untitled) }
    // Les gestes de glissement n'existent pas avec un lecteur d'écran : les mêmes actions passent par son menu.
    val actions = (if (!writable) emptyList() else listOf(
        CustomAccessibilityAction(tr(if (row.completed) R.string.reopen else R.string.complete)) { onToggle(); true },
        CustomAccessibilityAction(tr(R.string.delete)) { onDelete(); true },
    )) + row.tags.map { tag -> CustomAccessibilityAction(tr(R.string.show_tag_x, tag)) { onTag(tag); true } }
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = writable,
        enableDismissFromEndToStart = writable,
        backgroundContent = {
            val dir = state.dismissDirection
            val (bg, icon, align) = when (dir) {
                SwipeToDismissBoxValue.StartToEnd -> Triple(MaterialTheme.colorScheme.primaryContainer, Icons.Outlined.Done, Alignment.CenterStart)
                SwipeToDismissBoxValue.EndToStart -> Triple(MaterialTheme.colorScheme.errorContainer, Icons.Outlined.Delete, Alignment.CenterEnd)
                else -> Triple(Color.Transparent, null, Alignment.Center)
            }
            Box(Modifier.fillMaxSize().background(bg).padding(horizontal = 24.dp), contentAlignment = align) {
                icon?.let { Icon(it, null) }
            }
        },
    ) {
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).clickable(onClick = onOpen).semantics { customActions = actions }
                .padding(start = (4 + depth * 28).dp, end = 16.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (depth > 0) Icon(Icons.Outlined.SubdirectoryArrowRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.outline)
            CheckCircle(row.completed, priorityColor(row.priority), title, onClick = { if (writable) onToggle() })
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (row.completed) TextDecoration.LineThrough else null,
                    color = if (row.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                val muted = MaterialTheme.colorScheme.onSurfaceVariant
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (showList && list != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ColorDot(parseColor(list.color, MaterialTheme.colorScheme.primary), 8.dp)
                            Spacer(Modifier.width(4.dp))
                            Text(list.name, style = MaterialTheme.typography.labelMedium, color = muted, maxLines = 1)
                        }
                    }
                    if (!row.completed) when (row.timing) {
                        TaskTiming.DATE -> {
                            val d = LocalDate.ofEpochDay(row.startDay!!)
                            val late = d.isBefore(today)
                            Meta(Icons.Outlined.Event, Dates.relativeDay(d, today) + timeOf(row.startMinute), if (late) MaterialTheme.colorScheme.error else muted)
                        }
                        TaskTiming.DEADLINE, TaskTiming.RANGE -> {
                            val d = LocalDate.ofEpochDay(row.dueDay!!)
                            val days = d.toEpochDay() - today.toEpochDay()
                            val color = when {
                                days < 0 -> MaterialTheme.colorScheme.error
                                days <= 1 -> MaterialTheme.colorScheme.error
                                days <= 3 -> MaterialTheme.colorScheme.tertiary
                                else -> muted
                            }
                            val prefix = if (row.timing == TaskTiming.RANGE && row.startDay!! > today.toEpochDay()) "du ${Dates.short(LocalDate.ofEpochDay(row.startDay))} " else ""
                            Meta(Icons.Outlined.Flag, tr(R.string.xdue_xx_x, prefix, Dates.short(d, today), timeOf(row.dueMinute), Dates.countdown(d, today)), color)
                        }
                        TaskTiming.NONE -> {}
                    }
                    if (row.recurring) Icon(Icons.Outlined.Repeat, tr(R.string.recurring), Modifier.size(14.dp), tint = muted)
                    if (row.hasAlarm && !row.completed) Icon(Icons.Outlined.Alarm, tr(R.string.reminder), Modifier.size(14.dp), tint = muted)
                    if (!row.description.isNullOrBlank()) Icon(Icons.Outlined.Notes, tr(R.string.notes), Modifier.size(14.dp), tint = muted)
                    subtaskCount?.let { (done, total) -> Text("$done/$total", style = MaterialTheme.typography.labelMedium, color = muted) }
                    row.tags.forEach { tag ->
                        Text(
                            tag, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.secondaryContainer)
                                .clickable(onClickLabel = tr(R.string.show_tag_x, tag)) { onTag(tag) }.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
    }
}

fun Modifier.a11y(desc: String) = semantics { contentDescription = desc }
