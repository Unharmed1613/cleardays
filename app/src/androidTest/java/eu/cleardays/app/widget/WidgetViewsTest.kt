package eu.cleardays.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.os.Bundle
import android.os.LocaleList
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleardays.app.R
import eu.cleardays.app.core.CountUnit
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import eu.cleardays.app.ui.EventColor
import eu.cleardays.app.ui.theme.DarkColors
import eu.cleardays.app.ui.theme.LightColors
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The widget as real views. The day is Tuesday, 22 December 2026. */
@RunWith(AndroidJUnit4::class)
class WidgetViewsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val today = LocalDate.of(2026, 12, 22)

    private val mama = Event(
        id = 3, type = EventType.BIRTHDAY, name = "Mama", date = EventDate(13, 2, 1967),
        colorKey = "pink", symbolKey = "cake",
    )

    /** 3 years, 11 months and 30 days ahead: the longest count there is. */
    private val longCount = Event(
        id = 4, type = EventType.COUNTDOWN, name = "Donaudampfschiff ".repeat(12).take(200),
        date = EventDate(21, 12, 2030), unit = CountUnit.YEARS, colorKey = "blue", symbolKey = "flag",
    )

    private fun context(night: Boolean = false, fontScale: Float = 1f): Context {
        val config = Configuration(instrumentation.targetContext.resources.configuration)
        config.setLocales(LocaleList(Locale.GERMANY))
        config.fontScale = fontScale
        config.uiMode = config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv() or
            if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        return instrumentation.targetContext.createConfigurationContext(config)
    }

    private fun draw(event: Event?, large: Boolean, width: Int, height: Int, context: Context = context()): View {
        lateinit var view: View
        instrumentation.runOnMainSync {
            val content = widgetContent(context.resources, event, today)
            view = widgetView(context, 1, content, event?.id, large).apply(context, FrameLayout(context))
            // On the home screen it comes from the window, which is missing here.
            view.layoutDirection = context.resources.configuration.layoutDirection
            val density = context.resources.displayMetrics.density
            val (w, h) = listOf(width, height).map { (it * density).roundToInt() }
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, w, h)
        }
        return view
    }

    private fun View.text(id: Int): TextView = findViewById(id)

    /** The texts that show, by their view. */
    private fun View.shown(vararg ids: Int): List<String?> =
        ids.map { id -> text(id).takeIf { it.visibility == View.VISIBLE }?.text?.toString() }

    private fun TextView.isCut(): Boolean =
        layout.height > height - paddingTop - paddingBottom || (0 until layout.lineCount).any { layout.getEllipsisCount(it) > 0 }

    @Test
    fun theLargeOneShowsEverything() {
        val view = draw(mama, large = true, 180, 180)
        assertEquals(
            listOf("53", "Tage", null, "Mama"),
            view.shown(R.id.widget_number, R.id.widget_unit, R.id.widget_rest, R.id.widget_name),
        )
        val date = view.text(R.id.widget_date).text
        assertTrue("$date", "2027" in date && "wird 60" in date)
        assertTrue(view.text(R.id.widget_number).textSize > 2 * view.text(R.id.widget_name).textSize)
    }

    @Test
    fun theSmallOneShowsNameAndCount() {
        val view = draw(mama, large = false, 110, 48)
        assertEquals(listOf("Mama", "53 Tage"), view.shown(R.id.widget_name, R.id.widget_count))
    }

    @Test
    fun longNameKeepsTheNumber() {
        val view = draw(longCount, large = false, 110, 48, context(fontScale = 2f))

        val count = view.text(R.id.widget_count)
        assertEquals("3 Jahre, 11 Monate, 30 Tage", count.text.toString())
        assertFalse("count", count.isCut())
        val name = view.text(R.id.widget_name)
        assertEquals(1, name.lineCount)
        assertTrue(name.layout.getEllipsisCount(0) > 0)
        assertTrue("name", name.layout.height <= name.height)
    }

    @Test
    fun nothingIsCutInTheSmallestLargeOne() {
        val view = draw(longCount, large = true, 110, 110, context(fontScale = 2f))

        for (id in listOf(R.id.widget_number, R.id.widget_unit, R.id.widget_rest)) {
            assertFalse("${view.text(id).text}", view.text(id).isCut())
        }
        for (id in listOf(R.id.widget_name, R.id.widget_date)) {
            assertTrue("${view.text(id).text}", view.text(id).run { layout.height <= height })
        }
    }

    @Test
    fun anExpiredCountdownSaysSoInBothSizes() {
        val gone = mama.copy(type = EventType.COUNTDOWN, date = EventDate(21, 12, 2026))
        val large = draw(gone, large = true, 180, 180)
        assertEquals(listOf(null, null, null), large.shown(R.id.widget_number, R.id.widget_unit, R.id.widget_rest))
        assertTrue("Abgelaufen am" in large.text(R.id.widget_date).text)

        val small = draw(gone, large = false, 110, 48)
        assertTrue("Abgelaufen am" in small.text(R.id.widget_count).text)
    }

    @Test
    fun colorsFollowTheTheme() {
        for ((night, colors, shade) in listOf(
            Triple(false, LightColors, EventColor.PINK.light), Triple(true, DarkColors, EventColor.PINK.dark),
        )) {
            val large = draw(mama, large = true, 180, 180, context(night))
            assertEquals(colors.heading.toArgb(), large.text(R.id.widget_number).currentTextColor)
            assertEquals(colors.heading.toArgb(), large.text(R.id.widget_name).currentTextColor)
            assertEquals(colors.body.toArgb(), large.text(R.id.widget_date).currentTextColor)
            assertEquals(tint(shade.toArgb()), large.findViewById<ImageView>(R.id.widget_symbol).colorFilter)
            assertEquals(tint(colors.raised.toArgb()), large.findViewById<ImageView>(android.R.id.background).colorFilter)

            val small = draw(mama, large = false, 110, 48, context(night))
            assertEquals(tint(shade.toArgb()), small.findViewById<ImageView>(R.id.widget_strip).colorFilter)
            assertEquals(colors.heading.toArgb(), small.text(R.id.widget_count).currentTextColor)
        }
    }

    private fun tint(color: Int) = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_ATOP)

    @Test
    fun isReadOutAsOneSentence() {
        for (large in listOf(true, false)) {
            val view = draw(mama, large, 180, 180)
            assertEquals(widgetContent(context().resources, mama, today)!!.description, view.contentDescription)
        }
    }

    @Test
    fun withoutAnEventItAsksToChooseOne() {
        for (large in listOf(true, false)) {
            val view = draw(null, large, 110, 110)
            assertEquals("Ereignis auswählen", view.contentDescription)
            val texts = listOf(
                R.id.widget_number, R.id.widget_unit, R.id.widget_rest, R.id.widget_count, R.id.widget_name, R.id.widget_date,
            ).mapNotNull { view.findViewById<TextView>(it) }.filter { it.visibility == View.VISIBLE }.map { it.text.toString() }
            assertEquals(listOf("Ereignis auswählen"), texts)
        }
    }

    /** The launcher keeps the views and only applies what is new. */
    @Test
    fun nothingStaysOfADeletedEvent() {
        for ((large, mark) in listOf(true to R.id.widget_symbol, false to R.id.widget_strip)) {
            val view = draw(mama, large, 110, 110)
            assertEquals(View.VISIBLE, view.findViewById<View>(mark).visibility)
            instrumentation.runOnMainSync { widgetView(context(), 1, null, null, large).reapply(context(), view) }
            assertEquals(View.GONE, view.findViewById<View>(mark).visibility)
        }
    }

    @Test
    fun theSymbolStaysAtTheEndWithoutANumber() {
        val gone = mama.copy(type = EventType.COUNTDOWN, date = EventDate(21, 12, 2026))
        val places = listOf(mama, gone).map { draw(it, large = true, 180, 180).findViewById<View>(R.id.widget_symbol).right }
        assertEquals(places[0], places[1])
    }

    /** What launchers report on a phone: the least height is that in landscape, the greatest that in portrait. */
    @Test
    fun beforeAndroid12EachOrientationHasItsHeight() {
        fun layouts(options: Bundle) = listOf(Configuration.ORIENTATION_LANDSCAPE, Configuration.ORIENTATION_PORTRAIT).map {
            val config = Configuration(context().resources.configuration).apply { orientation = it }
            val turned = instrumentation.targetContext.createConfigurationContext(config)
            val views = viewsBeforeAndroid12(options) { large ->
                widgetView(turned, 1, widgetContent(turned.resources, mama, today), mama.id, large)
            }
            lateinit var view: View
            instrumentation.runOnMainSync { view = views.apply(turned, FrameLayout(turned)) }
            if (view.findViewById<View>(R.id.widget_symbol) != null) "large" else "small"
        }
        fun heights(least: Int, greatest: Int) = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, least)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, greatest)
        }
        assertEquals(listOf("small", "large"), layouts(heights(100, 190)))
        assertEquals(listOf("small", "small"), layouts(heights(48, 90)))
        assertEquals(listOf("large", "large"), layouts(heights(120, 190)))
        assertEquals(listOf("large", "large"), layouts(Bundle()))
    }

    /** What stands there after a restart, until the app has drawn the widget. */
    @Test
    fun theEmptyLayoutsFollowTheTheme() {
        for ((night, colors) in listOf(false to LightColors, true to DarkColors)) {
            for (layout in listOf(R.layout.widget_large, R.layout.widget_small)) {
                val bitmap = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
                instrumentation.runOnMainSync {
                    val view = LayoutInflater.from(context(night)).inflate(layout, null)
                    val exactly = View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY)
                    view.measure(exactly, exactly)
                    view.layout(0, 0, 200, 200)
                    view.draw(Canvas(bitmap))
                }
                assertEquals(colors.raised.toArgb(), bitmap.getPixel(100, 100))
            }
        }
    }

    @Test
    fun isMirroredFromRightToLeft() {
        val config = Configuration(context().resources.configuration).apply { setLocales(LocaleList(Locale.forLanguageTag("ar"))) }
        val arabic = instrumentation.targetContext.createConfigurationContext(config)

        val large = draw(mama, large = true, 180, 180, arabic)
        assertTrue(large.findViewById<View>(R.id.widget_symbol).right <= large.text(R.id.widget_number).left)
        val small = draw(mama, large = false, 110, 48, arabic)
        assertTrue(small.findViewById<View>(R.id.widget_strip).left > small.width / 2)
    }

    /** Before Android 12, where the launcher cannot choose. */
    @Test
    fun theHeightDecides() {
        assertEquals(listOf(false, false, true, true), listOf(48, 109, 110, 200).map { isLarge(it) })
        assertTrue(isLarge(0))
    }
}
