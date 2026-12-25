package eu.cleardays.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.cleardays.app.R
import eu.cleardays.app.ui.ClockDialog
import eu.cleardays.app.ui.LinkRow
import eu.cleardays.app.ui.NotificationsOffHint
import eu.cleardays.app.ui.Subscreen
import eu.cleardays.app.ui.SwitchRow
import eu.cleardays.app.ui.timeText

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    notificationsAllowed: () -> Boolean,
    onBack: () -> Unit,
    onBackup: () -> Unit,
    onAbout: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf(false) }
    var allowed by remember { mutableStateOf(notificationsAllowed()) }
    LifecycleResumeEffect(notificationsAllowed) {
        allowed = notificationsAllowed()
        onPauseOrDispose {}
    }
    Subscreen(title = stringResource(R.string.settings), onBack = onBack) { padding ->
        val shown = state ?: return@Subscreen
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            if (!allowed) NotificationsOffHint(Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            LinkRow(
                label = stringResource(R.string.reminder_time),
                value = timeText(LocalContext.current, shown.reminderTime),
            ) { picking = true }
            SwitchRow(
                label = stringResource(R.string.birthday_reminders),
                checked = shown.birthdayReminders,
                hint = stringResource(R.string.birthday_reminders_hint),
                onChange = viewModel::setBirthdayReminders,
            )
            LinkRow(stringResource(R.string.backup), stringResource(R.string.backup_hint), onClick = onBackup)
            LinkRow(label = stringResource(R.string.about), onClick = onAbout)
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
