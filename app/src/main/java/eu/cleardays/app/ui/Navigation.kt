package eu.cleardays.app.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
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
import eu.cleardays.app.info.InfoScreen
import eu.cleardays.app.info.ThisApp
import eu.cleardays.app.ui.archive.ArchiveScreen
import eu.cleardays.app.ui.archive.ArchiveViewModel
import eu.cleardays.app.ui.backup.BackupScreen
import eu.cleardays.app.ui.backup.BackupViewModel
import eu.cleardays.app.ui.detail.DetailScreen
import eu.cleardays.app.ui.detail.DetailViewModel
import eu.cleardays.app.ui.edit.EditScreen
import eu.cleardays.app.ui.edit.EditViewModel
import eu.cleardays.app.ui.list.ListScreen
import eu.cleardays.app.ui.list.ListViewModel
import eu.cleardays.app.ui.settings.HiddenBirthdaysScreen
import eu.cleardays.app.ui.settings.HiddenBirthdaysViewModel
import eu.cleardays.app.ui.settings.SettingsScreen
import eu.cleardays.app.ui.settings.SettingsViewModel
import eu.cleardays.app.ui.welcome.WelcomeScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val LIST = "list"
private const val DETAIL = "detail"
private const val ARCHIVE = "archive"
private const val SETTINGS = "settings"
private const val BACKUP = "backup"
private const val INFO = "info"
private const val HIDDEN = "hidden"
private const val WELCOME = "welcome"
private const val EDIT = "edit"
private const val ID = "id"
private const val FORM = "$EDIT?$ID={$ID}"

private const val FADE_MILLIS = 200

/** The app's screens and the ways between them. [openEventId] is what a tapped notification asks for. */
@Composable
fun AppNavigation(
    openEventId: Long?,
    onEventOpened: () -> Unit,
    services: Services = LocalContext.current.applicationContext as Services,
) {
    // Nothing until it is known where to begin; only the page's color shows for that moment.
    val welcomeDone by services.settings.welcomeDone.collectAsStateWithLifecycle(null)
    val start = rememberSaveable(welcomeDone != null) { if (welcomeDone == false) WELCOME else LIST }
    if (welcomeDone == null) return

    val scope = rememberCoroutineScope()
    val nav = rememberNavController()
    val current by nav.currentBackStackEntryAsState()
    KeepCurrent(services.today)
    LaunchedEffect(openEventId) {
        if (openEventId != null) {
            val exists = services.repository.event(openEventId).first() != null
            // A form may hold unsaved input, so it stays below.
            if (nav.currentDestination?.route != FORM && !nav.popBackStack(FORM, inclusive = false)) {
                nav.popBackStack(LIST, inclusive = false)
            }
            if (exists) nav.navigate("$DETAIL/$openEventId")
            onEventOpened()
        }
    }
    Box(Modifier.fillMaxSize()) {
        // Short, because a screen takes no taps before it has fully come in.
        NavHost(
            nav,
            startDestination = start,
            enterTransition = { fadeIn(tween(FADE_MILLIS)) },
            exitTransition = { fadeOut(tween(FADE_MILLIS)) },
        ) {
            composable(LIST) { entry ->
                val model = viewModel { ListViewModel(services.repository, services.today) }
                ListScreen(
                    model,
                    onAdd = { nav.open(entry, EDIT) },
                    onOpen = { nav.open(entry, "$DETAIL/$it") },
                    onArchive = { nav.open(entry, ARCHIVE) },
                    onBackup = { nav.open(entry, BACKUP) },
                    onSettings = { nav.open(entry, SETTINGS) },
                    onInfo = { nav.open(entry, INFO) },
                )
            }
            composable("$DETAIL/{$ID}", listOf(navArgument(ID) { type = NavType.LongType })) { entry ->
                val model = viewModel {
                    DetailViewModel(services.repository, services.today, services.undo, entry.eventId)
                }
                DetailScreen(model, onBack = { nav.close(entry) }, onEdit = { nav.open(entry, "$EDIT?$ID=${entry.eventId}") })
            }
            composable(
                FORM,
                listOf(navArgument(ID) { type = NavType.LongType; defaultValue = 0L }),
            ) { entry ->
                val model = viewModel {
                    EditViewModel(services.repository, services.today, createSavedStateHandle(), entry.eventId) {
                        services.notificationsAllowed
                    }
                }
                // Undo would write the event back as it was before the changes made here.
                LaunchedEffect(Unit) {
                    if (services.undo.offer.value?.before?.id == entry.eventId) services.undo.dismiss()
                }
                EditScreen(model, onClose = { nav.close(entry) })
            }
            composable(ARCHIVE) { entry ->
                val model = viewModel { ArchiveViewModel(services.repository, services.today) }
                ArchiveScreen(model, onBack = { nav.close(entry) }, onOpen = { nav.open(entry, "$DETAIL/$it") })
            }
            composable(SETTINGS) { entry ->
                val model = viewModel { services.settingsViewModel() }
                SettingsScreen(
                    model,
                    notificationsAllowed = { services.notificationsAllowed },
                    contactsAllowed = { services.contactsAllowed },
                    onBack = { nav.close(entry) },
                    onHidden = { nav.open(entry, HIDDEN) },
                )
            }
            composable(BACKUP) { entry ->
                val files = LocalContext.current.contentResolver
                val model = viewModel {
                    BackupViewModel(services.backups, services.cloud, services.settings, services.undo, files, services.scope)
                }
                val today by services.today.day.collectAsStateWithLifecycle()
                BackupScreen(model, today, onBack = { nav.close(entry) })
            }
            composable(INFO) { entry -> InfoScreen(ThisApp, onBack = { nav.close(entry) }) }
            composable(HIDDEN) { entry ->
                val model = viewModel { HiddenBirthdaysViewModel(services.repository, services.contacts) }
                HiddenBirthdaysScreen(model, onBack = { nav.close(entry) })
            }
            composable(WELCOME) {
                WelcomeScreen(
                    viewModel { services.settingsViewModel() },
                    notificationsAllowed = { services.notificationsAllowed },
                    contactsAllowed = { services.contactsAllowed },
                    onDone = {
                        scope.launch {
                            services.settings.setWelcomeDone()
                            nav.navigate(LIST) {
                                popUpTo(WELCOME) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    },
                )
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

private fun Services.settingsViewModel() = SettingsViewModel(settings, reminders, contacts, repository)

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
            UndoKind.HIDDEN -> R.string.event_hidden
            UndoKind.KEPT -> R.string.birthday_kept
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
