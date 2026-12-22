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
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import eu.cleardays.app.R
import eu.cleardays.app.Services
import eu.cleardays.app.data.Today
import eu.cleardays.app.ui.list.ListScreen
import eu.cleardays.app.ui.list.ListViewModel

private const val LIST = "list"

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
    Box(Modifier.fillMaxSize()) {
        NavHost(nav, startDestination = LIST) {
            composable(LIST) {
                val model = viewModel { ListViewModel(services.repository, services.today) }
                ListScreen(model, onAdd = {}, onOpen = {}, onArchive = {}, onSettings = {})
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
