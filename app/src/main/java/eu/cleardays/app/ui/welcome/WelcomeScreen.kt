package eu.cleardays.app.ui.welcome

import android.Manifest
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import eu.cleardays.app.R
import eu.cleardays.app.ui.hasLargeText
import eu.cleardays.app.ui.openNotificationSettings
import eu.cleardays.app.ui.theme.clearColors

/** Faster than anyone can answer a dialog: Android has refused without showing one. */
private const val NO_DIALOG_MILLIS = 400

/** The first page after installation: every right the app asks for in one list, each with its purpose. */
@Composable
fun WelcomeScreen(notificationsAllowed: () -> Boolean, onDone: () -> Unit) {
    var allowed by remember { mutableStateOf(notificationsAllowed()) }
    LifecycleResumeEffect(notificationsAllowed) {
        allowed = notificationsAllowed()
        onPauseOrDispose {}
    }
    val ask = rememberNotificationQuestion(notificationsAllowed, onAnswered = { allowed = notificationsAllowed() })

    Surface(Modifier.fillMaxSize(), color = clearColors.page) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, top = 48.dp, bottom = 24.dp),
            ) {
                Text(
                    text = stringResource(R.string.welcome_title),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                    color = clearColors.heading,
                )
                Text(
                    text = stringResource(R.string.welcome_text),
                    modifier = Modifier.padding(top = 12.dp, bottom = 32.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = clearColors.body,
                )
                PermissionRow(R.string.notifications, R.string.notifications_why, allowed, ask)
            }
            Button(
                onClick = onDone,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp).heightIn(min = 52.dp),
            ) { Text(stringResource(if (allowed) R.string.done else R.string.skip)) }
        }
    }
}

@Composable
private fun PermissionRow(title: Int, purpose: Int, allowed: Boolean, onAllow: () -> Unit) {
    val large = hasLargeText()

    @Composable
    fun Answer() {
        if (allowed) {
            Icon(
                painter = painterResource(R.drawable.ic_granted),
                contentDescription = stringResource(R.string.allowed),
                modifier = Modifier.padding(horizontal = if (large) 0.dp else 12.dp).size(28.dp),
                tint = clearColors.mark,
            )
        } else {
            FilledTonalButton(onClick = onAllow) { Text(stringResource(R.string.allow)) }
        }
    }

    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = clearColors.raised) {
        Row(
            modifier = Modifier.padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = clearColors.heading)
                Text(
                    text = stringResource(purpose),
                    modifier = Modifier.padding(top = 4.dp, bottom = if (large) 12.dp else 0.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = clearColors.body,
                )
                if (large) Answer()
            }
            if (!large) Answer()
        }
    }
}

/** Asks for the permission, or opens Android's settings where a dialog no longer comes. */
@Composable
private fun rememberNotificationQuestion(isAllowed: () -> Boolean, onAnswered: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var askedAt by remember { mutableLongStateOf(0) }

    fun mayExplain() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == true

    val question = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        val withoutDialog = SystemClock.elapsedRealtime() - askedAt < NO_DIALOG_MILLIS
        if (!isAllowed() && withoutDialog && !mayExplain()) openNotificationSettings(context)
        onAnswered()
    }
    return {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            askedAt = SystemClock.elapsedRealtime()
            question.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            // There is no permission before Android 13, only the switch in the settings.
            openNotificationSettings(context)
        }
    }
}
