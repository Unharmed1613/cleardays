package eu.cleardays.app.widget

import android.content.res.Resources
import eu.cleardays.app.R
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.isArchived
import eu.cleardays.app.core.nextDate
import eu.cleardays.app.core.spanOn
import eu.cleardays.app.ui.EventColor
import eu.cleardays.app.ui.EventSymbol
import eu.cleardays.app.ui.eventColor
import eu.cleardays.app.ui.eventDateText
import eu.cleardays.app.ui.eventSymbol
import eu.cleardays.app.ui.archivedText
import eu.cleardays.app.ui.joinParts
import eu.cleardays.app.ui.numberAndUnit
import eu.cleardays.app.ui.spanParts
import eu.cleardays.app.ui.spanText
import eu.cleardays.app.ui.yearsText
import java.time.LocalDate

/** What a widget says. Texts with nothing to say are empty. */
data class WidgetContent(
    val name: String,
    /** The largest part of the count, or that it is today; empty for what is in the archive. */
    val number: String,
    val unit: String,
    /** What remains beside [number] and [unit]. */
    val rest: String,
    /** The whole count in one line, for the small widget. */
    val count: String,
    val date: String,
    val color: EventColor,
    val symbol: EventSymbol,
    /** One sentence for TalkBack. */
    val description: String,
)

/** Null without an event: the widget then asks to choose one. */
fun widgetContent(res: Resources, event: Event?, today: LocalDate): WidgetContent? {
    if (event == null) return null
    val archived = event.isArchived(today)
    val span = event.spanOn(today)
    val parts = if (archived) emptyList() else spanParts(res, span)
    val (number, unit) = when {
        archived -> "" to ""
        parts.isEmpty() -> res.getString(R.string.today) to ""
        else -> numberAndUnit(parts.first())
    }
    val count = if (archived) "" else spanText(res, span)
    val date =
        if (archived) archivedText(res, event, today)
        else listOfNotNull(
            eventDateText(res, event, today),
            event.nextDate(today)?.let { yearsText(res, event, it) },
        ).joinToString(" · ")
    return WidgetContent(
        name = event.name,
        number = number,
        unit = unit,
        rest = joinParts(res, parts.drop(1)),
        count = count,
        date = date,
        color = eventColor(event.colorKey),
        symbol = eventSymbol(event.symbolKey),
        description = listOf(event.name, count, date).filter { it.isNotEmpty() }.joinToString(", "),
    )
}
