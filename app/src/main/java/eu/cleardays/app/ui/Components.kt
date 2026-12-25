package eu.cleardays.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.cleardays.app.R
import eu.cleardays.app.core.Event
import eu.cleardays.app.reminders.NotificationAccess
import eu.cleardays.app.ui.theme.clearColors

/** A screen reached from the list: a title with a way back, on the page's colour. */
@Composable
fun Subscreen(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            // Opaque, because the content scrolls on behind it.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(clearColors.page)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                    )
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack)
                Text(
                    text = title,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                        .heightIn(min = 48.dp)
                        .wrapContentHeight()
                        .semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                    color = clearColors.heading,
                )
                actions()
            }
        },
        containerColor = clearColors.page,
        contentWindowInsets = WindowInsets.safeDrawing,
        content = content,
    )
}

@Composable
fun IconAction(@DrawableRes icon: Int, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(painterResource(icon), contentDescription = label, tint = clearColors.heading)
    }
}

@Composable
fun SectionHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp)
            .semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = clearColors.mark,
    )
}

/** The event's symbol in its colour. Only decoration: the name always stands beside it. */
@Composable
fun EventBadge(event: Event, modifier: Modifier = Modifier, size: Dp = 28.dp) {
    Icon(
        painter = painterResource(eventSymbol(event.symbolKey).icon),
        contentDescription = null,
        modifier = modifier.size(size),
        tint = eventColor(event.colorKey).shade,
    )
}

/** The three dots and what they open: each entry a label and what it does. */
@Composable
fun MoreMenu(entries: List<Pair<String, () -> Unit>>) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconAction(R.drawable.ic_more, stringResource(R.string.more_options)) { open = true }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            for ((label, action) in entries) {
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        open = false
                        action()
                    },
                )
            }
        }
    }
}

/** Says that reminders do not arrive, with the way to change that. */
@Composable
fun NotificationsOffHint(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    OffHint(R.string.notifications_off, { openNotificationSettings(context) }, modifier)
}

/** Says what does not work because something is off, with the way to turn it on. */
@Composable
fun OffHint(@StringRes text: Int, onTurnOn: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = clearColors.soft) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp)) {
            Text(
                text = stringResource(text),
                modifier = Modifier.padding(end = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = clearColors.body,
            )
            Box(Modifier.align(Alignment.End)) {
                TextButton(onClick = onTurnOn) {
                    Text(stringResource(R.string.turn_on), color = clearColors.mark)
                }
            }
        }
    }
}

/** Not every device has the page for notifications; that of the app leads there too. */
fun openNotificationSettings(context: Context) = context.openFirst(NotificationAccess.settingsIntent(context), appSettings(context))

/** The system's page for the app, where permissions can be changed. */
fun openAppSettings(context: Context) = context.openFirst(appSettings(context))

private fun appSettings(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

private fun Context.openFirst(vararg intents: Intent) {
    for (intent in intents) {
        try {
            startActivity(intent)
            return
        } catch (_: ActivityNotFoundException) {
            // The next one, if there is one.
        }
    }
}

/** A line that leads somewhere or does something, with what there is to know about it below. */
@Composable
fun LinkRow(label: String, value: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.5f)
            .heightIn(min = 64.dp)
            .wrapContentHeight()
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = clearColors.heading)
        value?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = clearColors.mark) }
    }
}

/** A line with a switch; all of it can be tapped. */
@Composable
fun SwitchRow(label: String, checked: Boolean, hint: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = clearColors.heading)
            hint?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = clearColors.body) }
        }
        Switch(checked, onCheckedChange = null)
    }
}
