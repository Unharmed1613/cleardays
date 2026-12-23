package eu.cleardays.app.ui.list

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.cleardays.app.R
import eu.cleardays.app.core.Section
import eu.cleardays.app.core.sections
import eu.cleardays.app.ui.MoreMenu
import eu.cleardays.app.ui.SectionHeading
import eu.cleardays.app.ui.locale
import eu.cleardays.app.ui.theme.clearColors
import java.text.Collator

@Composable
fun ListScreen(
    viewModel: ListViewModel,
    onAdd: () -> Unit,
    onOpen: (Long) -> Unit,
    onArchive: () -> Unit,
    onSettings: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val locale = LocalResources.current.locale
    val sections = remember(state, locale) {
        val collator = Collator.getInstance(locale)
        state?.run { sections(events, today) { a, b -> collator.compare(a, b) } }
    }
    Scaffold(
        topBar = { Header(onArchive, onSettings) },
        floatingActionButton = {
            // Without events the page has a button of its own.
            if (!sections.isNullOrEmpty()) {
                FloatingActionButton(
                    onClick = onAdd,
                    containerColor = clearColors.action,
                    contentColor = clearColors.onAction,
                ) { Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add_event)) }
            }
        },
        containerColor = clearColors.page,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        val shown = state
        when {
            shown == null || sections == null -> {}
            sections.isEmpty() -> Nothing(
                text = if (shown.events.isEmpty()) R.string.no_events else R.string.nothing_ahead,
                onAdd = onAdd,
                modifier = Modifier.padding(padding),
            )
            else -> {
                val direction = LocalLayoutDirection.current
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = padding.calculateStartPadding(direction),
                        end = padding.calculateEndPadding(direction),
                        top = padding.calculateTopPadding(),
                        // So that the last row can be scrolled out from under the button.
                        bottom = padding.calculateBottomPadding() + 96.dp,
                    ),
                ) {
                    for ((section, events) in sections) {
                        item(key = section.name) {
                            SectionHeading(stringResource(section.title), Modifier.animateItem())
                        }
                        items(events, key = { it.id }) { event ->
                            EventRow(event, shown.today, { onOpen(event.id) }, Modifier.animateItem())
                        }
                    }
                }
            }
        }
    }
}

@get:StringRes
private val Section.title: Int
    get() = when (this) {
        Section.PINNED -> R.string.pinned
        Section.TODAY -> R.string.today
        Section.THIS_WEEK -> R.string.this_week
        Section.LATER -> R.string.later
        Section.DAYS_SINCE -> R.string.days_since
    }

@Composable
private fun Header(onArchive: () -> Unit, onSettings: () -> Unit) {
    // Opaque, because the list scrolls on behind it.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(clearColors.page)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
            .padding(start = 20.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.app_name),
            modifier = Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
            color = clearColors.heading,
        )
        MoreMenu(
            listOf(
                stringResource(R.string.archive) to onArchive,
                stringResource(R.string.settings) to onSettings,
            ),
        )
    }
}

@Composable
private fun Nothing(@StringRes text: Int, onAdd: () -> Unit, modifier: Modifier) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(text),
            style = MaterialTheme.typography.bodyLarge,
            color = clearColors.body,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onAdd) { Text(stringResource(R.string.add_event)) }
    }
}
