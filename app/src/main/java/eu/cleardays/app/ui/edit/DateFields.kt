package eu.cleardays.app.ui.edit

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import eu.cleardays.app.R
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.toEventDate
import eu.cleardays.app.ui.dateText
import eu.cleardays.app.ui.hasLargeText
import eu.cleardays.app.ui.locale
import eu.cleardays.app.ui.needsTypedInput
import eu.cleardays.app.ui.theme.clearColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Day, month and an optional year to type, in the order of the language. [onChange] gets null while day or month is empty. */
@Composable
fun BirthdayFields(date: EventDate?, isError: Boolean, onChange: (EventDate?) -> Unit) {
    var day by rememberSaveable { mutableStateOf(date?.day?.toString().orEmpty()) }
    var month by rememberSaveable { mutableStateOf(date?.month?.toString().orEmpty()) }
    var year by rememberSaveable { mutableStateOf(date?.year?.toString().orEmpty()) }
    val changed = {
        val typedDay = day.toIntOrNull()
        val typedMonth = month.toIntOrNull()
        onChange(
            if (typedDay == null || typedMonth == null) null
            else EventDate(typedDay, typedMonth, year.toIntOrNull()),
        )
    }
    val order = DateFormat.getBestDateTimePattern(LocalResources.current.locale, "dMy").replace('L', 'M')
    val parts = listOf('d', 'M', 'y').sortedBy { order.indexOf(it) }

    @Composable
    fun Field(part: Char, modifier: Modifier) = when (part) {
        'd' -> NumberField(R.string.day, day, 2, isError, modifier) { day = it; changed() }
        'M' -> NumberField(R.string.month, month, 2, isError, modifier) { month = it; changed() }
        else -> NumberField(R.string.year_optional, year, 4, isError, modifier) { year = it; changed() }
    }

    val room = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
    if (hasLargeText()) {
        Column(room, Arrangement.spacedBy(8.dp)) {
            for (part in parts) Field(part, Modifier.fillMaxWidth())
        }
    } else {
        Row(room, Arrangement.spacedBy(8.dp)) {
            for (part in parts) Field(part, Modifier.weight(if (part == 'y') 3f else 2f))
        }
    }
}

@Composable
private fun NumberField(
    label: Int,
    value: String,
    length: Int,
    isError: Boolean,
    modifier: Modifier,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { typed -> onChange(typed.filter { it.isDigit() }.take(length)) },
        modifier = modifier,
        label = { Text(stringResource(label), maxLines = 1) },
        isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        singleLine = true,
    )
}

/** Shows the date and opens the calendar. */
@Composable
fun DateRow(date: EventDate?, today: LocalDate, onChange: (EventDate) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    // A birthday without its year leaves nothing to show for the other types.
    val shown = date?.toLocalDate()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { picking = true }
            .heightIn(min = 56.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = shown?.let { dateText(LocalResources.current, it, today, alwaysYear = true) }
                ?: stringResource(R.string.choose_date),
            style = MaterialTheme.typography.titleMedium,
            color = clearColors.mark,
        )
    }
    if (picking) {
        CalendarDialog(shown, today, onConfirm = { onChange(it.toEventDate()) }, onClose = { picking = false })
    }
}

private val YEARS = 1900..2200

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarDialog(date: LocalDate?, today: LocalDate, onConfirm: (LocalDate) -> Unit, onClose: () -> Unit) {
    // The picker counts in milliseconds of UTC, whatever the zone of the device.
    fun LocalDate.toMillis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val start = date?.takeIf { it.year in YEARS }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = start?.toMillis(),
        initialDisplayedMonthMillis = (start ?: today).toMillis(),
        yearRange = YEARS,
        initialDisplayMode = if (needsTypedInput()) DisplayMode.Input else DisplayMode.Picker,
    )
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let {
                        onConfirm(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    onClose()
                },
                enabled = state.selectedDateMillis != null,
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    ) { DatePicker(state) }
}

/** Null without a year, or for a day that does not exist. */
private fun EventDate.toLocalDate(): LocalDate? =
    year?.let { runCatching { LocalDate.of(it, month, day) }.getOrNull() }
