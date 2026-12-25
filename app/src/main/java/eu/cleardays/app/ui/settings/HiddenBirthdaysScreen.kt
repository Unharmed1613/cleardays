package eu.cleardays.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.cleardays.app.R
import eu.cleardays.app.core.Event
import eu.cleardays.app.ui.Subscreen
import eu.cleardays.app.ui.birthdayText
import eu.cleardays.app.ui.theme.clearColors

/** Birthdays from contacts that were hidden, each with the way back. Closes when none is left. */
@Composable
fun HiddenBirthdaysScreen(viewModel: HiddenBirthdaysViewModel, onBack: () -> Unit) {
    val hidden by viewModel.hidden.collectAsStateWithLifecycle()
    LaunchedEffect(hidden) { if (hidden?.isEmpty() == true) onBack() }
    Subscreen(title = stringResource(R.string.hidden_birthdays), onBack = onBack) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            items(hidden.orEmpty().sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }), key = { it.id }) {
                HiddenRow(it, onShow = { viewModel.show(it.id) }, Modifier.animateItem())
            }
        }
    }
}

@Composable
private fun HiddenRow(event: Event, onShow: () -> Unit, modifier: Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(event.name, style = MaterialTheme.typography.bodyLarge, color = clearColors.heading)
            Text(
                text = birthdayText(LocalResources.current, event.date),
                style = MaterialTheme.typography.bodyMedium,
                color = clearColors.body,
            )
        }
        TextButton(onClick = onShow) { Text(stringResource(R.string.show), color = clearColors.mark) }
    }
}
