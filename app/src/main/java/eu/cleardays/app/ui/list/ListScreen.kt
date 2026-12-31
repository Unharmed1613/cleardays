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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.cleardays.app.R
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.Section
import eu.cleardays.app.core.isDistantBirthday
import eu.cleardays.app.core.sections
import eu.cleardays.app.ui.MoreMenu
import eu.cleardays.app.ui.SectionHeading
import eu.cleardays.app.ui.locale
import eu.cleardays.app.ui.theme.clearColors
import java.text.Collator
import java.time.LocalDate

@Composable
fun ListScreen(
    viewModel: ListViewModel,
    onAdd: () -> Unit,
    onOpen: (Long) -> Unit,
    onArchive: () -> Unit,
    onBackup: () -> Unit,
    onSettings: () -> Unit,
    onInfo: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sections = state?.let { sectionsOf(it) }
    Scaffold(
        topBar = { Header(onArchive, onBackup, onSettings, onInfo) },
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
            sections.isEmpty() -> NoEvents(shown, onAdd, Modifier.padding(padding))
            // So that the last row can be scrolled out from under the button.
            else -> EventSections(sections, shown.today, padding, onOpen, spaceBelow = 96.dp)
        }
    }
}

/** What the list shows of [state], names ordered as the language does. */
@Composable
fun sectionsOf(state: ListState): List<Pair<Section, List<Event>>> {
    val locale = LocalResources.current.locale
    return remember(state, locale) {
        val collator = Collator.getInstance(locale)
        sections(state.events, state.today) { a, b -> collator.compare(a, b) }
    }
}

/** The events below their headings. Distant birthdays from the contacts wait behind one row until it is tapped. */
@Composable
fun EventSections(
    sections: List<Pair<Section, List<Event>>>,
    today: LocalDate,
    padding: PaddingValues,
    onOpen: (Long) -> Unit,
    spaceBelow: Dp = 16.dp,
) {
    val direction = LocalLayoutDirection.current
    var showsAll by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = padding.calculateStartPadding(direction),
            end = padding.calculateEndPadding(direction),
            top = padding.calculateTopPadding(),
            bottom = padding.calculateBottomPadding() + spaceBelow,
        ),
    ) {
        for ((section, all) in sections) {
            val events = if (showsAll) all else all.filterNot { it.isDistantBirthday(today) }
            item(key = section.name) {
                SectionHeading(stringResource(section.title), Modifier.animateItem())
            }
            items(events, key = { it.id }) { event ->
                EventRow(event, today, { onOpen(event.id) }, Modifier.animateItem())
            }
            val more = all.size - events.size
            if (more > 0) {
                item(key = "more") { MoreBirthdays(more, { showsAll = true }, Modifier.animateItem()) }
            }
        }
    }
}

@Composable
private fun MoreBirthdays(count: Int, onShow: () -> Unit, modifier: Modifier) {
    TextButton(onClick = onShow, modifier = modifier.padding(horizontal = 12.dp).heightIn(min = 48.dp)) {
        Text(pluralStringResource(R.plurals.more_birthdays, count, count), color = clearColors.mark)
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
private fun Header(onArchive: () -> Unit, onBackup: () -> Unit, onSettings: () -> Unit, onInfo: () -> Unit) {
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
                stringResource(R.string.backup) to onBackup,
                stringResource(R.string.settings) to onSettings,
                stringResource(R.string.info_page_title) to onInfo,
            ),
        )
    }
}

/** Instead of an empty list: none are stored, or all are in the archive. */
@Composable
fun NoEvents(state: ListState, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(if (state.events.isEmpty()) R.string.no_events else R.string.nothing_ahead),
            style = MaterialTheme.typography.bodyLarge,
            color = clearColors.body,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onAdd) { Text(stringResource(R.string.add_event)) }
    }
}
