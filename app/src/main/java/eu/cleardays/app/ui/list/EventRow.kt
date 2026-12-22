package eu.cleardays.app.ui.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.nextDate
import eu.cleardays.app.core.spanOn
import eu.cleardays.app.ui.EventBadge
import eu.cleardays.app.ui.eventDateText
import eu.cleardays.app.ui.spanText
import eu.cleardays.app.ui.theme.clearColors
import eu.cleardays.app.ui.yearsText
import java.time.LocalDate

/** One event that is not archived: symbol, name, number and date. TalkBack reads it as one sentence. */
@Composable
fun EventRow(event: Event, today: LocalDate, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val res = LocalResources.current
    val details = listOfNotNull(
        eventDateText(res, event, today),
        event.nextDate(today)?.let { yearsText(res, event, it) },
    ).joinToString(" · ")
    EventCard(event, details, onOpen, modifier, number = spanText(res, event.spanOn(today)))
}

/** The frame of a row; the archive shows it without a [number]. */
@Composable
fun EventCard(
    event: Event,
    details: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    number: String? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp),
        shape = RoundedCornerShape(12.dp),
        color = clearColors.raised,
    ) {
        Row(
            modifier = Modifier
                .clickable(role = Role.Button, onClick = onOpen)
                .heightIn(min = 64.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EventBadge(event)
            NameAndNumber(Modifier.weight(1f)) {
                Column {
                    Text(event.name, style = MaterialTheme.typography.bodyLarge, color = clearColors.heading)
                    Text(
                        text = details,
                        modifier = Modifier.padding(top = 2.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = clearColors.body,
                    )
                }
                if (number != null) {
                    Text(number, style = MaterialTheme.typography.titleMedium, color = clearColors.heading)
                }
            }
        }
    }
}

/** The number stands at the end of the row, or below the name when it would take too much of the width. */
@Composable
private fun NameAndNumber(modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val width = constraints.maxWidth
        val gap = 12.dp.roundToPx()
        val number = measurables.getOrNull(1)?.measure(Constraints(maxWidth = width))
        val beside = number != null && number.width <= width * 0.45f
        val nameWidth = if (number != null && beside) width - number.width - gap else width
        val name = measurables[0].measure(Constraints(minWidth = nameWidth, maxWidth = nameWidth))
        val below = 4.dp.roundToPx()
        val height = when {
            number == null -> name.height
            beside -> maxOf(name.height, number.height)
            else -> name.height + below + number.height
        }
        layout(width, height) {
            name.placeRelative(0, if (beside) (height - name.height) / 2 else 0)
            if (beside) number.placeRelative(width - number.width, (height - number.height) / 2)
            else number?.placeRelative(0, name.height + below)
        }
    }
}
