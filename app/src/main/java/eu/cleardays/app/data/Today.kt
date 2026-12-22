package eu.cleardays.app.data

import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The current day for all screens. */
class Today(private val clock: () -> ZonedDateTime) {
    private val current = MutableStateFlow(clock().toLocalDate())
    val day: StateFlow<LocalDate> = current.asStateFlow()

    fun refresh() {
        current.value = clock().toLocalDate()
    }

    /** For as long as a screen shows: the new day begins at midnight, or when the clock is set. */
    suspend fun keepCurrent() {
        while (true) {
            refresh()
            val now = clock()
            val midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
            delay(Duration.between(now, midnight).toMillis().coerceIn(1, 60_000))
        }
    }
}
