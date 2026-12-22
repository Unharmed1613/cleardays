package eu.cleardays.app.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import eu.cleardays.app.R
import eu.cleardays.app.core.EventType
import eu.cleardays.app.ui.theme.clearColors

/** The colors an event can have. The keys are stored, so they never change. */
enum class EventColor(val key: String, val light: Color, val dark: Color, @param:StringRes val label: Int) {
    BLUE("blue", Color(0xFF2D628C), Color(0xFF8FB9DC), R.string.color_blue),
    TEAL("teal", Color(0xFF0F766E), Color(0xFF5EC8BC), R.string.color_teal),
    GREEN("green", Color(0xFF2E7D32), Color(0xFF81C784), R.string.color_green),
    OLIVE("olive", Color(0xFF6B6B12), Color(0xFFC5C35A), R.string.color_olive),
    AMBER("amber", Color(0xFF9A5B00), Color(0xFFF2B84B), R.string.color_amber),
    ORANGE("orange", Color(0xFFB8450F), Color(0xFFF79A6B), R.string.color_orange),
    RED("red", Color(0xFFB3261E), Color(0xFFF28B82), R.string.color_red),
    PINK("pink", Color(0xFFAD2A6B), Color(0xFFF092BE), R.string.color_pink),
    PURPLE("purple", Color(0xFF6D3FA8), Color(0xFFC3A1EE), R.string.color_purple),
    GRAY("gray", Color(0xFF55636E), Color(0xFFB0BEC5), R.string.color_gray),
    ;

    /** The shade for the theme that is showing. */
    val shade: Color
        @Composable @ReadOnlyComposable get() = if (clearColors.isDark) dark else light
}

/** The symbols an event can have. The keys are stored, so they never change. */
enum class EventSymbol(val key: String, @param:DrawableRes val icon: Int, @param:StringRes val label: Int) {
    STAR("star", R.drawable.ic_event_star, R.string.symbol_star),
    FAVORITE("favorite", R.drawable.ic_event_favorite, R.string.symbol_favorite),
    CAKE("cake", R.drawable.ic_event_cake, R.string.symbol_cake),
    CELEBRATION("celebration", R.drawable.ic_event_celebration, R.string.symbol_celebration),
    REDEEM("redeem", R.drawable.ic_event_redeem, R.string.symbol_redeem),
    FLIGHT("flight", R.drawable.ic_event_flight, R.string.symbol_flight),
    BEACH_ACCESS("beach_access", R.drawable.ic_event_beach_access, R.string.symbol_beach_access),
    LUGGAGE("luggage", R.drawable.ic_event_luggage, R.string.symbol_luggage),
    DIRECTIONS_CAR("directions_car", R.drawable.ic_event_directions_car, R.string.symbol_directions_car),
    TRAIN("train", R.drawable.ic_event_train, R.string.symbol_train),
    HOME("home", R.drawable.ic_event_home, R.string.symbol_home),
    KEY("key", R.drawable.ic_event_key, R.string.symbol_key),
    WORK("work", R.drawable.ic_event_work, R.string.symbol_work),
    SCHOOL("school", R.drawable.ic_event_school, R.string.symbol_school),
    MENU_BOOK("menu_book", R.drawable.ic_event_menu_book, R.string.symbol_menu_book),
    MUSIC_NOTE("music_note", R.drawable.ic_event_music_note, R.string.symbol_music_note),
    THEATER_COMEDY("theater_comedy", R.drawable.ic_event_theater_comedy, R.string.symbol_theater_comedy),
    SPORTS_SOCCER("sports_soccer", R.drawable.ic_event_sports_soccer, R.string.symbol_sports_soccer),
    FITNESS_CENTER("fitness_center", R.drawable.ic_event_fitness_center, R.string.symbol_fitness_center),
    DIRECTIONS_RUN("directions_run", R.drawable.ic_event_directions_run, R.string.symbol_directions_run),
    SMOKE_FREE("smoke_free", R.drawable.ic_event_smoke_free, R.string.symbol_smoke_free),
    LOCAL_BAR("local_bar", R.drawable.ic_event_local_bar, R.string.symbol_local_bar),
    MEDICAL_SERVICES("medical_services", R.drawable.ic_event_medical_services, R.string.symbol_medical_services),
    CHILD_CARE("child_care", R.drawable.ic_event_child_care, R.string.symbol_child_care),
    PETS("pets", R.drawable.ic_event_pets, R.string.symbol_pets),
    PARK("park", R.drawable.ic_event_park, R.string.symbol_park),
    SUNNY("sunny", R.drawable.ic_event_sunny, R.string.symbol_sunny),
    AC_UNIT("ac_unit", R.drawable.ic_event_ac_unit, R.string.symbol_ac_unit),
    CHURCH("church", R.drawable.ic_event_church, R.string.symbol_church),
    FLAG("flag", R.drawable.ic_event_flag, R.string.symbol_flag),
}

/** A key from a later version of the app gives blue. */
fun eventColor(key: String): EventColor = EventColor.entries.firstOrNull { it.key == key } ?: EventColor.BLUE

/** A key from a later version of the app gives the star. */
fun eventSymbol(key: String): EventSymbol = EventSymbol.entries.firstOrNull { it.key == key } ?: EventSymbol.STAR

/** What a new event looks like until someone chooses. */
fun defaultLook(type: EventType): Pair<EventColor, EventSymbol> = when (type) {
    EventType.COUNTDOWN -> EventColor.BLUE to EventSymbol.FLAG
    EventType.DAYS_SINCE -> EventColor.TEAL to EventSymbol.STAR
    EventType.BIRTHDAY -> EventColor.PINK to EventSymbol.CAKE
    EventType.ANNIVERSARY -> EventColor.RED to EventSymbol.FAVORITE
}
