package eu.cleardays.app.ui.edit

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.cleardays.app.R
import eu.cleardays.app.core.CountUnit
import eu.cleardays.app.core.DateProblem
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import eu.cleardays.app.core.REMINDER_CHOICES
import eu.cleardays.app.ui.EventColor
import eu.cleardays.app.ui.EventSymbol
import eu.cleardays.app.ui.NotificationsOffHint
import eu.cleardays.app.ui.Question
import eu.cleardays.app.ui.SectionHeading
import eu.cleardays.app.ui.Subscreen
import eu.cleardays.app.ui.SwitchRow
import eu.cleardays.app.ui.birthdayText
import eu.cleardays.app.ui.eventColor
import eu.cleardays.app.ui.eventSymbol
import eu.cleardays.app.ui.reminderChoiceText
import eu.cleardays.app.ui.theme.clearColors
import java.time.LocalDate

/** [onClose] leaves the form, saved or not. */
@Composable
fun EditScreen(viewModel: EditViewModel, onClose: () -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }
    val today by viewModel.day.collectAsStateWithLifecycle()
    BackHandler(enabled = viewModel.hasChanges) { asking = true }
    LaunchedEffect(viewModel.finished) { if (viewModel.finished) onClose() }
    LifecycleResumeEffect(viewModel) {
        viewModel.onResume()
        onPauseOrDispose {}
    }

    Subscreen(
        title = stringResource(if (viewModel.isNew) R.string.new_event else R.string.edit_event),
        onBack = { if (viewModel.hasChanges) asking = true else onClose() },
        actions = {
            TextButton(onClick = viewModel::save, enabled = !viewModel.loading) {
                Text(stringResource(R.string.save))
            }
        },
    ) { padding ->
        if (!viewModel.loading) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(padding)
                    .padding(bottom = 24.dp),
            ) { Fields(viewModel, today) }
        }
    }
    if (asking) {
        Question(
            title = stringResource(R.string.discard_question),
            confirm = stringResource(R.string.discard),
            cancel = stringResource(R.string.keep_editing),
            onConfirm = {
                asking = false
                onClose()
            },
            onCancel = { asking = false },
        )
    }
}

@Composable
private fun Fields(viewModel: EditViewModel, today: LocalDate) {
    val draft = viewModel.draft
    val nameSpot = remember { BringIntoViewRequester() }
    val dateSpot = remember { BringIntoViewRequester() }
    LaunchedEffect(viewModel.pointsOutProblem) {
        if (!viewModel.pointsOutProblem) return@LaunchedEffect
        // The hint takes its room first.
        withFrameNanos {}
        (if (draft.nameMissing) nameSpot else dateSpot).bringIntoView()
        viewModel.onProblemPointedOut()
    }
    val date = draft.date
    if (draft.contact != null && date != null) {
        FromContact(draft.name, date)
    } else {
        OneOf(EventType.entries, draft.type, { it.label }) { viewModel.edit { withType(it) } }
        Column(Modifier.bringIntoViewRequester(nameSpot)) { NameField(viewModel) }
        Column(Modifier.bringIntoViewRequester(dateSpot)) { DateSection(viewModel, today) }
    }
    if (draft.type == EventType.COUNTDOWN) {
        SwitchRow(
            label = stringResource(R.string.carry_on_later),
            checked = draft.carryOn,
            hint = stringResource(R.string.carry_on_later_hint),
        ) { viewModel.edit { copy(carryOn = it) } }
    }
    if (draft.type == EventType.DAYS_SINCE) {
        SwitchRow(
            label = stringResource(R.string.count_first_day),
            checked = draft.countFirstDay,
            hint = stringResource(R.string.count_first_day_hint),
        ) { viewModel.edit { copy(countFirstDay = it) } }
    }
    SectionHeading(stringResource(R.string.unit))
    OneOf(CountUnit.entries, draft.unit, { it.label }) { viewModel.edit { copy(unit = it) } }
    if (draft.type != EventType.DAYS_SINCE) Reminders(viewModel)
    ColorChoice(viewModel)
    SymbolChoice(viewModel)
    OutlinedTextField(
        value = draft.note,
        onValueChange = { viewModel.edit { copy(note = it) } },
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp),
        label = { Text(stringResource(R.string.note)) },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        minLines = 3,
    )
}

/** What only the contact can change. */
@Composable
private fun FromContact(name: String, date: EventDate) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(name, style = MaterialTheme.typography.titleLarge, color = clearColors.heading)
        Text(
            text = birthdayText(LocalResources.current, date),
            modifier = Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = clearColors.heading,
        )
        Text(
            text = stringResource(R.string.from_contacts),
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = clearColors.body,
        )
    }
}

@get:StringRes
private val EventType.label: Int
    get() = when (this) {
        EventType.COUNTDOWN -> R.string.countdown
        EventType.DAYS_SINCE -> R.string.days_since
        EventType.BIRTHDAY -> R.string.birthday
        EventType.ANNIVERSARY -> R.string.anniversary
    }

@get:StringRes
private val CountUnit.label: Int
    get() = when (this) {
        CountUnit.DAYS -> R.string.unit_days
        CountUnit.WEEKS -> R.string.unit_weeks
        CountUnit.MONTHS -> R.string.unit_months
        CountUnit.YEARS -> R.string.unit_years
    }

@Composable
private fun NameField(viewModel: EditViewModel) {
    val focusManager = LocalFocusManager.current
    val missing = viewModel.showsProblems && viewModel.draft.nameMissing
    OutlinedTextField(
        value = viewModel.draft.name,
        onValueChange = { viewModel.edit { copy(name = shortened(it)) } },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        label = { Text(stringResource(R.string.name)) },
        isError = missing,
        supportingText = if (missing) ({ Text(stringResource(R.string.name_missing)) }) else null,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        singleLine = true,
    )
}

@Composable
private fun DateSection(viewModel: EditViewModel, today: LocalDate) {
    val draft = viewModel.draft
    val suggested = draft.suggestedType(today)
    // The suggestion shows at once, everything else only when it keeps the event from being saved.
    val problem = draft.dateProblem(today)?.takeIf { suggested != null || viewModel.showsProblems }
    SectionHeading(stringResource(R.string.date))
    if (draft.type == EventType.BIRTHDAY) {
        BirthdayFields(draft.date, isError = problem != null) { viewModel.edit { copy(date = it) } }
    } else {
        DateRow(draft.date, today) { viewModel.edit { copy(date = it) } }
    }
    if (problem != null) {
        val text = when (problem) {
            DateProblem.MISSING ->
                if (draft.type == EventType.BIRTHDAY) R.string.day_and_month_missing else R.string.date_missing
            DateProblem.IMPOSSIBLE -> R.string.date_impossible
            DateProblem.IS_PAST -> R.string.date_is_past
            DateProblem.IS_FUTURE -> R.string.date_is_future
        }
        Text(
            text = stringResource(text),
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 4.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
            color = clearColors.error,
        )
    }
    if (suggested != null) {
        TextButton(
            onClick = { viewModel.edit { withType(suggested) } },
            modifier = Modifier.padding(horizontal = 8.dp),
        ) {
            val label = if (suggested == EventType.COUNTDOWN) R.string.as_countdown else R.string.as_days_since
            Text(stringResource(label), color = clearColors.mark)
        }
    }
}

@Composable
private fun Reminders(viewModel: EditViewModel) {
    val res = LocalResources.current
    val chosen = viewModel.draft.reminders
    SectionHeading(stringResource(R.string.reminders))
    Choices {
        for (days in REMINDER_CHOICES) {
            FilterChip(
                selected = days in chosen,
                onClick = { viewModel.edit { copy(reminders = if (days in chosen) chosen - days else chosen + days) } },
                label = { Text(reminderChoiceText(res, days)) },
            )
        }
    }
    if (viewModel.notificationsOff && chosen.isNotEmpty()) {
        NotificationsOffHint(Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
    }
}

@Composable
private fun ColorChoice(viewModel: EditViewModel) {
    val chosen = eventColor(viewModel.draft.colorKey)
    SectionHeading(stringResource(R.string.color))
    Choices(Modifier.selectableGroup()) {
        for (color in EventColor.entries) {
            Swatch(stringResource(color.label), color == chosen, { viewModel.edit { copy(colorKey = color.key) } }) {
                Box(Modifier.size(32.dp).background(color.shade, CircleShape))
            }
        }
    }
}

@Composable
private fun SymbolChoice(viewModel: EditViewModel) {
    val chosen = eventSymbol(viewModel.draft.symbolKey)
    val color = eventColor(viewModel.draft.colorKey).shade
    SectionHeading(stringResource(R.string.symbol))
    Choices(Modifier.selectableGroup()) {
        for (symbol in EventSymbol.entries) {
            Swatch(stringResource(symbol.label), symbol == chosen, { viewModel.edit { copy(symbolKey = symbol.key) } }) {
                Icon(
                    painter = painterResource(symbol.icon),
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = if (symbol == chosen) color else clearColors.body,
                )
            }
        }
    }
}

/** One of several to pick from; the picked one has a frame. */
@Composable
private fun Swatch(label: String, selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(shape)
            .background(if (selected) clearColors.raised else Color.Transparent)
            .then(if (selected) Modifier.border(2.dp, clearColors.mark, shape) else Modifier)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun <T> OneOf(choices: List<T>, chosen: T, label: (T) -> Int, onChoose: (T) -> Unit) {
    Choices(Modifier.selectableGroup()) {
        for (choice in choices) {
            FilterChip(
                selected = choice == chosen,
                onClick = { onChoose(choice) },
                label = { Text(stringResource(label(choice))) },
            )
        }
    }
}

@Composable
private fun Choices(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FlowRow(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}
