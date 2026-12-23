package eu.cleardays.app.widget

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.cleardays.app.R
import eu.cleardays.app.ui.Subscreen
import eu.cleardays.app.ui.list.EventSections
import eu.cleardays.app.ui.list.ListViewModel
import eu.cleardays.app.ui.list.NoEvents
import eu.cleardays.app.ui.list.sectionsOf

/** The list of events, to choose the one that the widget shows. The first tap counts. */
@Composable
fun WidgetSetupScreen(model: ListViewModel, onChoose: (Long) -> Unit, onAdd: () -> Unit, onCancel: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf(false) }
    Subscreen(title = stringResource(R.string.choose_event), onBack = onCancel) { padding ->
        val shown = state ?: return@Subscreen
        val sections = sectionsOf(shown)
        if (sections.isEmpty()) {
            NoEvents(shown, onAdd, Modifier.padding(padding))
        } else {
            EventSections(
                sections, shown.today, padding,
                onOpen = {
                    if (!chosen) {
                        chosen = true
                        onChoose(it)
                    }
                },
            )
        }
    }
}
