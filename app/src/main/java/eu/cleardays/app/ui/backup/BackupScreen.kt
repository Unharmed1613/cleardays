package eu.cleardays.app.ui.backup

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.cleardays.app.R
import eu.cleardays.app.backup.CloudConnection
import eu.cleardays.app.backup.CloudCopy
import eu.cleardays.app.backup.CloudService
import eu.cleardays.app.backup.ImportMode
import eu.cleardays.app.ui.LinkRow
import eu.cleardays.app.ui.Question
import eu.cleardays.app.ui.SectionHeading
import eu.cleardays.app.ui.Subscreen
import eu.cleardays.app.ui.SwitchRow
import eu.cleardays.app.ui.theme.clearColors
import java.time.Instant
import java.time.LocalDate

/** Everything that keeps the events safe: a cloud of the user's choice, a file, Google's backup. */
@Composable
fun BackupScreen(viewModel: BackupViewModel, today: LocalDate, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val save = rememberLauncherForActivityResult(CreateDocument("application/zip")) { uri -> uri?.let(viewModel::export) }
    val open = rememberLauncherForActivityResult(OpenDocument()) { uri -> uri?.let(viewModel::open) }
    OpenOutside(viewModel)
    ShowMessage(viewModel)

    Subscreen(title = stringResource(R.string.backup), onBack = onBack) { padding ->
        val shown = state ?: return@Subscreen
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            val connection = shown.cloud.connection
            val idle = !shown.cloud.busy
            if (connection != null || shown.offered.isNotEmpty()) {
                SectionHeading(stringResource(R.string.cloud))
                if (!idle) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp))
                if (connection == null) Choice(shown.offered, shown.cloud.connectFailed, idle, viewModel::connect)
                else Connected(connection, idle, viewModel)
            }
            SectionHeading(stringResource(R.string.file))
            LinkRow(stringResource(R.string.save_file), stringResource(R.string.save_file_hint)) {
                save.open(viewModel.fileName(today), viewModel::noFileDialog)
            }
            LinkRow(stringResource(R.string.read_file), stringResource(R.string.read_file_hint)) {
                // Any type, as some apps do not know ZIP files by theirs.
                open.open(arrayOf("*/*"), viewModel::noFileDialog)
            }
            SectionHeading(stringResource(R.string.google_backup_heading))
            SwitchRow(
                label = stringResource(R.string.google_backup),
                checked = shown.googleBackup,
                hint = stringResource(R.string.google_backup_hint),
                onChange = viewModel::setGoogleBackup,
            )
        }
    }
    viewModel.copies?.let { CopyChoice(it, viewModel::restore, viewModel::closeCopies) }
    viewModel.incoming?.let { ImportQuestion(it.events.size, viewModel::import, viewModel::cancelImport) }
}

@Composable
private fun Choice(offered: List<CloudService>, failed: Boolean, enabled: Boolean, onConnect: (CloudService) -> Unit) {
    Note(stringResource(R.string.cloud_hint))
    if (failed) Note(stringResource(R.string.connect_failed), clearColors.error)
    for (service in offered) LinkRow(service.label, stringResource(R.string.connect), enabled) { onConnect(service) }
}

@Composable
private fun Connected(connection: CloudConnection, enabled: Boolean, viewModel: BackupViewModel) {
    val context = LocalContext.current
    var disconnecting by rememberSaveable { mutableStateOf(false) }
    Note(listOf(connection.service.label, connection.account).filter { it.isNotEmpty() }.joinToString(" · "), clearColors.heading)
    Note(
        connection.lastBackup?.let { stringResource(R.string.last_backup, momentText(context, it)) }
            ?: stringResource(R.string.no_backup_yet),
    )
    connection.problem?.let { Note(stringResource(problemText(it)), clearColors.error) }
    LinkRow(stringResource(R.string.back_up_now), stringResource(R.string.back_up_now_hint), enabled, viewModel::backUpNow)
    LinkRow(stringResource(R.string.restore), stringResource(R.string.restore_hint), enabled, viewModel::chooseCopy)
    LinkRow(stringResource(R.string.disconnect), enabled = enabled) { disconnecting = true }
    if (disconnecting) {
        Question(
            title = stringResource(R.string.disconnect_question, connection.service.label),
            text = stringResource(R.string.disconnect_text),
            confirm = stringResource(R.string.disconnect),
            onConfirm = {
                disconnecting = false
                viewModel.disconnect()
            },
            onCancel = { disconnecting = false },
        )
    }
}

@Composable
private fun CopyChoice(copies: List<CloudCopy>, onChoose: (CloudCopy) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(if (copies.isEmpty()) R.string.no_copies else R.string.choose_copy)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                for (copy in copies) {
                    LinkRow(
                        label = momentText(context, copy.writtenAt),
                        value = stringResource(if (copy.fromThisPhone) R.string.this_phone else R.string.other_phone),
                    ) { onChoose(copy) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Replacing takes a second question, as nothing brings back what it deletes. */
@Composable
private fun ImportQuestion(count: Int, onImport: (ImportMode) -> Unit, onCancel: () -> Unit) {
    var replacing by rememberSaveable { mutableStateOf(false) }
    if (replacing) {
        Question(
            title = stringResource(R.string.replace_question),
            text = stringResource(R.string.replace_text),
            confirm = stringResource(R.string.replace_all),
            onConfirm = { onImport(ImportMode.REPLACE) },
            onCancel = { replacing = false },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(pluralStringResource(R.plurals.import_question, count, count)) },
        text = { Text(stringResource(R.string.import_text)) },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = { onImport(ImportMode.ADD) }) { Text(stringResource(R.string.add_events)) }
                TextButton(onClick = { replacing = true }) { Text(stringResource(R.string.replace_all), color = clearColors.error) }
                TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

@Composable
private fun Note(text: String, color: Color = clearColors.body) {
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = color,
    )
}

@Composable
private fun OpenOutside(viewModel: BackupViewModel) {
    val context = LocalContext.current
    val window = rememberLauncherForActivityResult(StartIntentSenderForResult()) {
        if (it.resultCode == Activity.RESULT_OK) viewModel.googleAnswered(it.data)
    }
    val opening = viewModel.opening
    LaunchedEffect(opening) {
        try {
            when (opening) {
                is Opening.Page -> context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(opening.url)))
                is Opening.Window -> window.launch(IntentSenderRequest.Builder(opening.intent.intentSender).build())
                null -> return@LaunchedEffect
            }
            viewModel.opened()
        } catch (_: ActivityNotFoundException) {
            viewModel.couldNotOpen()
        }
    }
}

@Composable
private fun ShowMessage(viewModel: BackupViewModel) {
    val context = LocalContext.current
    val message = viewModel.message ?: return
    val text = stringResource(message)
    LaunchedEffect(message) {
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        viewModel.messageShown()
    }
}

private fun <T> ActivityResultLauncher<T>.open(input: T, otherwise: () -> Unit) = try {
    launch(input)
} catch (_: ActivityNotFoundException) {
    otherwise()
}

/** Date and time as the device writes them. */
private fun momentText(context: Context, moment: Instant): String = DateUtils.formatDateTime(
    context, moment.toEpochMilli(), DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME,
)
