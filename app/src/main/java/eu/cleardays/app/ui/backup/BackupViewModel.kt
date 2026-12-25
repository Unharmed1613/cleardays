package eu.cleardays.app.ui.backup

import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.cleardays.app.R
import eu.cleardays.app.backup.BackupContent
import eu.cleardays.app.backup.BackupFileException
import eu.cleardays.app.backup.Backups
import eu.cleardays.app.backup.CloudBackup
import eu.cleardays.app.backup.CloudCopy
import eu.cleardays.app.backup.CloudException
import eu.cleardays.app.backup.CloudProblem
import eu.cleardays.app.backup.CloudService
import eu.cleardays.app.backup.CloudState
import eu.cleardays.app.backup.FileProblem
import eu.cleardays.app.backup.ImportMode
import eu.cleardays.app.backup.readLimited
import eu.cleardays.app.data.Settings
import eu.cleardays.app.ui.Undo
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class BackupState(val googleBackup: Boolean, val cloud: CloudState, val offered: List<CloudService>)

/** Something outside the app that the screen has to open. */
sealed interface Opening {
    data class Page(val url: String) : Opening
    data class Window(val intent: PendingIntent) : Opening
}

/** [scope] outlives the screen: the user is in the browser or elsewhere while the cloud answers. */
class BackupViewModel(
    private val backups: Backups,
    private val cloud: CloudBackup,
    private val settings: Settings,
    private val undo: Undo,
    private val files: ContentResolver,
    private val scope: CoroutineScope,
) : ViewModel() {
    /** Null until all is read. */
    val state: StateFlow<BackupState?> =
        combine(settings.googleBackup, cloud.state) { google, state -> BackupState(google, state, cloud.offered) }
            .flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Shown once, in passing. */
    var message by mutableStateOf<Int?>(null)
        private set

    /** What was read from a file or the cloud, until the user has decided. */
    var incoming by mutableStateOf<BackupContent?>(null)
        private set

    /** The backups to choose from; null while the choice is closed. */
    var copies by mutableStateOf<List<CloudCopy>?>(null)
        private set

    var opening by mutableStateOf<Opening?>(null)
        private set

    fun fileName(today: LocalDate) = "cleardays-$today.zip"

    fun setGoogleBackup(on: Boolean) {
        scope.launch { settings.setGoogleBackup(on) }
    }

    fun export(to: Uri) {
        viewModelScope.launch {
            val bytes = backups.write()
            val saved = touching {
                // "wt" also cuts off what a longer file had there.
                (files.openOutputStream(to, "wt") ?: throw IOException()).use { it.write(bytes) }
            }
            message = if (saved != null) R.string.file_saved else R.string.file_not_saved
        }
    }

    fun open(from: Uri) {
        viewModelScope.launch {
            // Empty for a file that is too large, and an empty file is no backup either.
            val bytes = touching {
                (files.openInputStream(from) ?: throw IOException()).use { it.readLimited() ?: ByteArray(0) }
            }
            if (bytes == null) message = R.string.file_not_read else take(bytes)
        }
    }

    /** Null when it fails. Other apps can stand behind an address, with failures of their own. */
    private suspend fun <T : Any> touching(file: () -> T): T? = withContext(Dispatchers.IO) {
        try {
            file()
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }

    fun noFileDialog() {
        message = R.string.no_file_app
    }

    private suspend fun take(bytes: ByteArray) {
        try {
            incoming = backups.read(bytes)
        } catch (e: BackupFileException) {
            message = if (e.problem == FileProblem.TOO_NEW) R.string.backup_too_new else R.string.not_a_backup
        }
    }

    fun import(mode: ImportMode) {
        val content = incoming ?: return
        incoming = null
        viewModelScope.launch {
            // Undo would bring back an event as it was before the import.
            undo.dismiss()
            backups.import(content, mode)
            message = R.string.imported
        }
    }

    fun cancelImport() {
        incoming = null
    }

    fun connect(service: CloudService) {
        scope.launch {
            opening = if (service == CloudService.GOOGLE_DRIVE) cloud.beginGoogle()?.let(Opening::Window)
            else cloud.begin(service)?.let(Opening::Page)
        }
    }

    fun opened() {
        opening = null
    }

    fun couldNotOpen() {
        opening = null
        cloud.couldNotAsk()
    }

    fun googleAnswered(data: Intent?) {
        scope.launch { opening = cloud.finishGoogle(data)?.let(Opening::Window) }
    }

    fun disconnect() {
        scope.launch { cloud.disconnect() }
    }

    fun backUpNow() {
        scope.launch { cloud.backUpNow() }
    }

    fun chooseCopy() = asking { copies = cloud.copies() }

    fun closeCopies() {
        copies = null
    }

    fun restore(copy: CloudCopy) {
        copies = null
        asking { take(cloud.download(copy)) }
    }

    private fun asking(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CloudException) {
                message = problemText(e.problem)
            }
        }
    }

    fun messageShown() {
        message = null
    }
}

@StringRes
fun problemText(problem: CloudProblem): Int = when (problem) {
    CloudProblem.UNAVAILABLE -> R.string.cloud_unavailable
    CloudProblem.SIGNED_OUT -> R.string.cloud_signed_out
    CloudProblem.FULL -> R.string.cloud_full
}
