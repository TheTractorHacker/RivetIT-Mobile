package com.foleyit.itflow.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.foleyit.itflow.data.api.TicketSummary
import com.foleyit.itflow.ui.theme.forPriority
import com.foleyit.itflow.ui.theme.statusColors
import com.foleyit.itflow.ui.util.DueState
import com.foleyit.itflow.ui.util.dueState

private val TileColors = listOf(
    Color(0xFFFCE3B5), Color(0xFFD9E4FB), Color(0xFFD9F0DC), Color(0xFFEADDF7), Color(0xFFF8DCD6), Color(0xFFCDEBEB),
)

/** Initials on a soft tile. A department keeps the same colour everywhere in the app. */
@Composable
fun DepartmentTile(name: String?, size: Dp = 40.dp) {
    val label = name?.takeIf { it.isNotBlank() }
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.34f))
            .background(label?.let { TileColors[Math.floorMod(it.lowercase().hashCode(), TileColors.size)] } ?: Color(0xFFDDE7E4))
            .clearAndSetSemantics {}, // the name is written beside it
        contentAlignment = Alignment.Center,
    ) {
        Text(initials(label), color = Color(0xFF132624), fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.33f).sp)
    }
}

internal fun initials(name: String?): String {
    val words = name.orEmpty().split(' ', '-').filter { w -> w.firstOrNull()?.isLetterOrDigit() == true }
    return when {
        words.isEmpty() -> "–"
        words.size == 1 -> words[0].take(2)
        else -> "${words[0].first()}${words[1].first()}"
    }.uppercase()
}

/** A pill with a dot: the colour is never the only signal, the text says it too. */
@Composable
fun StatusTag(text: String, color: Color, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.red < 0.5f
    Row(
        modifier.clip(CircleShape).background(color.copy(alpha = 0.14f)).padding(horizontal = 9.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(
            text, color = lerp(color, if (dark) Color.White else Color.Black, 0.3f),
            style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1,
        )
    }
}

/** The due or priority pill of a ticket: lateness wins, then today's deadline, then the priority. */
@Composable
fun TicketTag(ticket: TicketSummary, nowMs: Long = System.currentTimeMillis()) {
    val due = if (ticket.resolvedAt.isNullOrBlank()) dueState(ticket.dueAt, nowMs) else null
    when (due) {
        is DueState.Late -> StatusTag(due.label, MaterialTheme.colorScheme.error)
        is DueState.Today -> StatusTag(due.label, MaterialTheme.statusColors.warning)
        else -> ticket.priority?.takeIf { it.isNotBlank() }?.let { StatusTag(it, MaterialTheme.statusColors.forPriority(it)) }
    }
}

/** One ticket in any list: department tile, who and number, subject, assignee. */
@Composable
fun TicketRow(ticket: TicketSummary, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, onClick = onClick) {
        Row(Modifier.padding(14.dp)) {
            DepartmentTile(ticket.client)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        listOfNotNull(ticket.client?.takeIf { it.isNotBlank() }, "#${ticket.number}").joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    TicketTag(ticket)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    ticket.subject, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                ticket.assignedTo?.takeIf { it.isNotBlank() }?.let {
                    Text("Assigned to $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                }
            }
        }
    }
}

/** A white list card: leading tile, title, optional second line and trailing content. */
@Composable
fun EntityRow(
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    Card(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, onClick = onClick) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            leading()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

/** Search boxes and filters sit on the tinted page, so they are filled like the cards. */
@Composable
fun searchFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
)

/**
 * ListItem paints the page colour by default, which covers the white card it sits in.
 * Every list row in the app uses these so the card (or sheet) underneath shows.
 */
@Composable
fun cardListColors(): ListItemColors = ListItemDefaults.colors(containerColor = Color.Transparent)
