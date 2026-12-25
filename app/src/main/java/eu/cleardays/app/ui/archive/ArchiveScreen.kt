package eu.cleardays.app.ui.archive

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.cleardays.app.R
import eu.cleardays.app.ui.Subscreen
import eu.cleardays.app.ui.archivedText
import eu.cleardays.app.ui.list.EventCard
import eu.cleardays.app.ui.theme.clearColors

@Composable
fun ArchiveScreen(viewModel: ArchiveViewModel, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val res = LocalResources.current
    Subscreen(title = stringResource(R.string.archive), onBack = onBack) { padding ->
        val shown = state ?: return@Subscreen
        if (shown.events.isEmpty()) {
            Text(
                text = stringResource(R.string.archive_empty),
                modifier = Modifier.padding(padding).padding(20.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = clearColors.body,
            )
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                items(shown.events, key = { it.id }) { event ->
                    EventCard(
                        event = event,
                        details = archivedText(res, event, shown.today),
                        onOpen = { onOpen(event.id) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}
