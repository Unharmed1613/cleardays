package eu.cleardays.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import eu.cleardays.app.R
import eu.cleardays.app.Services
import eu.cleardays.app.data.Today
import eu.cleardays.app.ui.archive.ArchiveScreen
import eu.cleardays.app.ui.archive.ArchiveViewModel
import eu.cleardays.app.ui.detail.DetailScreen
import eu.cleardays.app.ui.detail.DetailViewModel
import eu.cleardays.app.ui.list.ListScreen
import eu.cleardays.app.ui.list.ListViewModel
import kotlinx.coroutines.flow.first

private const val LIST = "list"
private const val DETAIL = "detail"
private const val ARCHIVE = "archive"
private const val EDIT = "edit"
private const val ID = "id"

/** The app's screens and the ways between them. [openEventId] is what a tapped notification asks for. */
@Composable
fun AppNavigation(
    openEventId: Long?,
    onEventOpened: () -> Unit,
    services: Services = LocalContext.current.applicationContext as Services,
) {
    val nav = rememberNavController()
    val current by nav.currentBackStackEntryAsState()
    KeepCurrent(services.today)
    LaunchedEffect(openEventId) {
        if (openEventId != null) {
            val exists = services.repository.event(openEventId).first() != null
            // A form may hold unsaved input, so it stays below.
            if (nav.currentDestination?.route?.startsWith(EDIT) != true) nav.popBackStack(LIST, inclusive = false)
            if (exists) nav.navigate("$DETAIL/$openEventId")
            onEventOpened()
        }
    }
    Box(Modifier.fillMaxSize()) {
        NavHost(nav, startDestination = LIST) {
            composable(LIST) { entry ->
                val model = viewModel { ListViewModel(services.repository, services.today) }
                ListScreen(
                    model,
                    onAdd = {},
                    onOpen = { nav.open(entry, "$DETAIL/$it") },
                    onArchive = { nav.open(entry, ARCHIVE) },
                    onSettings = {},
                )
            }
            composable("$DETAIL/{$ID}", listOf(navArgument(ID) { type = NavType.LongType })) { entry ->
                val model = viewModel {
                    DetailViewModel(services.repository, services.today, services.undo, entry.eventId)
                }
                DetailScreen(model, onBack = { nav.close(entry) }, onEdit = {})
            }
            composable(ARCHIVE) { entry ->
                val model = viewModel { ArchiveViewModel(services.repository, services.today) }
                ArchiveScreen(model, onBack = { nav.close(entry) }, onOpen = { nav.open(entry, "$DETAIL/$it") })
            }
        }
        UndoBar(
            undo = services.undo,
            // Above the list's round button.
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(bottom = if (current?.destination?.route == LIST) 80.dp else 0.dp),
        )
    }
}

private val NavBackStackEntry.eventId: Long get() = arguments?.getLong(ID) ?: 0

// Only from the screen on top: a second tap while it is leaving would open or close another one.

private fun NavController.open(from: NavBackStackEntry, route: String) {
    if (from.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) navigate(route)
}

private fun NavController.close(screen: NavBackStackEntry) {
    if (currentBackStackEntry == screen) popBackStack()
}

/** Follows the clock for as long as the app shows. */
@Composable
private fun KeepCurrent(today: Today) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(today, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { today.keepCurrent() }
    }
}

/** Stands above all screens, because the one that deletes an event closes at once. */
@Composable
private fun UndoBar(undo: Undo, modifier: Modifier) {
    val res = LocalResources.current
    val offer by undo.offer.collectAsStateWithLifecycle()
    val host = remember { SnackbarHostState() }
    LaunchedEffect(offer) {
        val shown = offer ?: return@LaunchedEffect
        val text = when (shown.kind) {
            UndoKind.DELETED -> R.string.event_deleted
            UndoKind.CARRIED_ON -> R.string.carried_on
        }
        val answer = host.showSnackbar(
            message = res.getString(text, shown.before.name),
            actionLabel = res.getString(R.string.undo),
            duration = SnackbarDuration.Long,
        )
        if (answer == SnackbarResult.ActionPerformed) undo.undo() else undo.dismiss()
    }
    SnackbarHost(host, modifier)
}
