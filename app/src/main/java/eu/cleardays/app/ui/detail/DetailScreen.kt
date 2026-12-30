package eu.cleardays.app.ui.detail

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.ContactsContract.Contacts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.cleardays.app.R
import eu.cleardays.app.core.ContactLink
import eu.cleardays.app.core.ContactState
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.EventType
import eu.cleardays.app.core.Span
import eu.cleardays.app.core.isArchived
import eu.cleardays.app.core.isLost
import eu.cleardays.app.core.nextDate
import eu.cleardays.app.core.spanOn
import eu.cleardays.app.ui.EventBadge
import eu.cleardays.app.ui.MoreMenu
import eu.cleardays.app.ui.Subscreen
import eu.cleardays.app.ui.archivedText
import eu.cleardays.app.ui.eventDateText
import eu.cleardays.app.ui.joinParts
import eu.cleardays.app.ui.numberAndUnit
import eu.cleardays.app.ui.reminderChoiceText
import eu.cleardays.app.ui.spanParts
import eu.cleardays.app.ui.theme.clearColors
import eu.cleardays.app.ui.yearsText
import java.time.LocalDate

@Composable
fun DetailScreen(viewModel: DetailViewModel, onBack: () -> Unit, onEdit: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state) { if (state == DetailState.Gone) onBack() }

    val shown = state as? DetailState.Shown
    Subscreen(
        title = "",
        onBack = onBack,
        actions = {
            if (shown != null) {
                TextButton(onClick = onEdit) { Text(stringResource(R.string.edit)) }
                val context = LocalContext.current
                val pinned = shown.event.pinned
                val contact = shown.event.contact?.takeIf { it.state == ContactState.FOLLOWING }
                MoreMenu(
                    listOfNotNull(
                        // The archive has no sections to stand above.
                        (stringResource(if (pinned) R.string.unpin else R.string.pin) to { viewModel.setPinned(!pinned) })
                            .takeUnless { shown.event.isArchived(shown.today) },
                        contact?.let { stringResource(R.string.open_contact) to { openContact(context, it) } },
                        if (contact != null) stringResource(R.string.hide) to viewModel::hide
                        else stringResource(R.string.delete) to viewModel::delete,
                    ),
                )
            }
        },
    ) { padding ->
        if (shown != null) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(padding)
                    .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp),
            ) {
                Summary(shown.event, shown.today, viewModel::carryOn, viewModel::keep)
                if (shown.event.note.isNotBlank()) Fact(R.string.note, shown.event.note)
                Reminders(shown.event, shown.today)
            }
        }
    }
}

private fun openContact(context: Context, contact: ContactLink) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Contacts.getLookupUri(contact.id, contact.key)))
    } catch (_: ActivityNotFoundException) {
        // Without an app for contacts there is nothing to open.
    }
}

@Composable
private fun Summary(event: Event, today: LocalDate, onCarryOn: () -> Unit, onKeep: () -> Unit) {
    val res = LocalResources.current
    val archived = event.isArchived(today)
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EventBadge(event, size = 56.dp)
        if (!archived) Count(event.spanOn(today))
        Text(
            text = event.name,
            modifier = Modifier.padding(top = 24.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            color = clearColors.heading,
            textAlign = TextAlign.Center,
        )
        val date =
            if (archived) archivedText(res, event, today)
            else listOfNotNull(
                eventDateText(res, event, today),
                event.nextDate(today)?.let { yearsText(res, event, it) },
            ).joinToString(" · ")
        Text(
            text = date,
            modifier = Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = clearColors.body,
            textAlign = TextAlign.Center,
        )
        if (archived) {
            FilledTonalButton(
                onClick = if (event.isLost) onKeep else onCarryOn,
                modifier = Modifier.padding(top = 24.dp),
            ) {
                Text(stringResource(if (event.isLost) R.string.keep_birthday else R.string.carry_on))
            }
        }
    }
}

/** The largest part as big as the width allows, the remainder below. Read out in one go. */
@Composable
private fun Count(span: Span) {
    val res = LocalResources.current
    val parts = spanParts(res, span)
    val (number, unit) = if (parts.isEmpty()) stringResource(R.string.today) to "" else numberAndUnit(parts.first())
    Column(
        modifier = Modifier.padding(top = 16.dp).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = number,
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.SemiBold,
            color = clearColors.heading,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = 88.sp),
        )
        if (unit.isNotEmpty()) {
            Text(unit, style = MaterialTheme.typography.titleLarge, color = clearColors.heading)
        }
        if (parts.size > 1) {
            Text(
                text = joinParts(LocalResources.current, parts.drop(1)),
                style = MaterialTheme.typography.titleMedium,
                color = clearColors.body,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Only for what can still remind: neither days since nor the archive have a next date. */
@Composable
private fun Reminders(event: Event, today: LocalDate) {
    if (event.type == EventType.DAYS_SINCE || event.isArchived(today) || event.reminders.isEmpty()) return
    val res = LocalResources.current
    Fact(R.string.reminders, event.reminders.sorted().joinToString("\n") { reminderChoiceText(res, it) })
}

@Composable
private fun Fact(label: Int, value: String) {
    Column(Modifier.fillMaxWidth().padding(top = 28.dp).semantics(mergeDescendants = true) {}) {
        Text(stringResource(label), style = MaterialTheme.typography.titleSmall, color = clearColors.mark)
        Text(
            text = value,
            modifier = Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = clearColors.heading,
        )
    }
}
