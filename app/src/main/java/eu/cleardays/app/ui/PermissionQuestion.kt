package eu.cleardays.app.ui

import android.Manifest
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** Faster than anyone can answer a dialog: Android has refused without showing one. */
private const val NO_DIALOG_MILLIS = 400

/** Asks for [permission], or calls [openSettings] where Android no longer shows a dialog. */
@Composable
fun rememberPermissionQuestion(
    permission: String,
    isAllowed: () -> Boolean,
    openSettings: () -> Unit,
    onAnswered: () -> Unit,
): () -> Unit {
    val activity = LocalActivity.current
    var askedAt by remember { mutableLongStateOf(0) }
    val question = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        val withoutDialog = SystemClock.elapsedRealtime() - askedAt < NO_DIALOG_MILLIS
        val mayExplain = activity?.shouldShowRequestPermissionRationale(permission) == true
        if (!isAllowed() && withoutDialog && !mayExplain) openSettings()
        onAnswered()
    }
    return {
        askedAt = SystemClock.elapsedRealtime()
        question.launch(permission)
    }
}

/** The question for notifications. Before Android 13 there is no permission, only the switch in the settings. */
@Composable
fun rememberNotificationQuestion(isAllowed: () -> Boolean, onAnswered: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val openSettings = { openNotificationSettings(context) }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return openSettings
    return rememberPermissionQuestion(Manifest.permission.POST_NOTIFICATIONS, isAllowed, openSettings, onAnswered)
}

/** Calls [onAllowed] at once when the contacts may be read already, otherwise after a yes. */
@Composable
fun rememberContactsQuestion(isAllowed: () -> Boolean, onAllowed: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val ask = rememberPermissionQuestion(
        Manifest.permission.READ_CONTACTS,
        isAllowed,
        openSettings = { openAppSettings(context) },
        onAnswered = { if (isAllowed()) onAllowed() },
    )
    return { if (isAllowed()) onAllowed() else ask() }
}
