package eu.cleardays.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.cleardays.app.R
import eu.cleardays.app.ui.ClockDialog
import eu.cleardays.app.ui.NotificationsOffHint
import eu.cleardays.app.ui.OffHint
import eu.cleardays.app.ui.Subscreen
import eu.cleardays.app.ui.SwitchRow
import eu.cleardays.app.ui.rememberContactsQuestion
import eu.cleardays.app.ui.theme.clearColors
import eu.cleardays.app.ui.timeText

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    notificationsAllowed: () -> Boolean,
    contactsAllowed: () -> Boolean,
    onBack: () -> Unit,
    onHidden: () -> Unit,
    onAbout: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf(false) }
    var allowed by remember { mutableStateOf(notificationsAllowed()) }
    var mayRead by remember { mutableStateOf(contactsAllowed()) }
    LifecycleResumeEffect(notificationsAllowed, contactsAllowed) {
        allowed = notificationsAllowed()
        mayRead = contactsAllowed()
        onPauseOrDispose {}
    }
    val switchContactsOn = rememberContactsQuestion(contactsAllowed) {
        mayRead = true
        viewModel.setContactBirthdays(true)
    }
    Subscreen(title = stringResource(R.string.settings), onBack = onBack) { padding ->
        val shown = state ?: return@Subscreen
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            if (!allowed) NotificationsOffHint(Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            Row(
                label = stringResource(R.string.reminder_time),
                value = timeText(LocalContext.current, shown.reminderTime),
            ) { picking = true }
            SwitchRow(
                label = stringResource(R.string.birthday_reminders),
                checked = shown.birthdayReminders,
                hint = stringResource(R.string.birthday_reminders_hint),
                onChange = viewModel::setBirthdayReminders,
            )
            SwitchRow(
                label = stringResource(R.string.contact_birthdays),
                checked = shown.contactBirthdays,
                hint = stringResource(R.string.contact_birthdays_hint),
                onChange = { on -> if (on) switchContactsOn() else viewModel.setContactBirthdays(false) },
            )
            if (shown.contactBirthdays) {
                if (!mayRead) {
                    OffHint(R.string.contacts_off, switchContactsOn, Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                }
                if (shown.unreadable > 0) {
                    Text(
                        text = pluralStringResource(R.plurals.unreadable_birthdays, shown.unreadable, shown.unreadable),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = clearColors.body,
                    )
                }
                if (shown.hidden > 0) {
                    Row(stringResource(R.string.hidden_birthdays), shown.hidden.toString(), onHidden)
                }
            }
            Row(label = stringResource(R.string.about), onClick = onAbout)
        }
        if (picking) {
            ClockDialog(
                title = R.string.reminder_time,
                start = shown.reminderTime,
                onConfirm = viewModel::setReminderTime,
                onClose = { picking = false },
            )
        }
    }
}

@Composable
private fun Row(label: String, value: String? = null, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp)
            .wrapContentHeight()
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = clearColors.heading)
        value?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = clearColors.mark) }
    }
}
