package eu.cleardays.app.ui

import android.content.Context
import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eu.cleardays.app.R
import eu.cleardays.app.ui.theme.clearColors
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** The time as the device writes it, with 12 or 24 hours. */
fun timeText(context: Context, time: LocalTime): String {
    val locale = context.resources.locale
    val skeleton = if (DateFormat.is24HourFormat(context)) "Hm" else "hm"
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(time)
}

/** A clock face or calendar fits neither into a low window, such as a phone held sideways, nor large text. */
@Composable
fun needsTypedInput(): Boolean {
    val density = LocalDensity.current
    val height = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    return height < 560.dp || hasLargeText()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClockDialog(@StringRes title: Int, start: LocalTime, onConfirm: (LocalTime) -> Unit, onClose: () -> Unit) {
    val state = rememberTimePickerState(
        initialHour = start.hour,
        initialMinute = start.minute,
        is24Hour = DateFormat.is24HourFormat(LocalContext.current),
    )
    val typed = needsTypedInput()
    TimePickerDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(title), Modifier.padding(bottom = 16.dp)) },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(LocalTime.of(state.hour, state.minute))
                    onClose()
                },
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    ) {
        // Wide enough for the buttons below the narrow fields of typed input.
        Column(Modifier.widthIn(min = 280.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (typed) TimeInput(state) else TimePicker(state)
        }
    }
}

/** Asks before something is lost. */
@Composable
fun Question(
    title: String,
    confirm: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    text: String? = null,
    cancel: String = stringResource(R.string.cancel),
    confirmColor: Color = clearColors.error,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = text?.let { { Text(it) } },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = confirmColor) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(cancel) } },
    )
}

/** With text this large, things that usually stand side by side go below each other. */
@Composable
fun hasLargeText(): Boolean = LocalDensity.current.fontScale > 1.3f
