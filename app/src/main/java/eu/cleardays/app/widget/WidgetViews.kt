package eu.cleardays.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import eu.cleardays.app.R
import eu.cleardays.app.openEventIntent
import eu.cleardays.app.ui.theme.ClearColors
import eu.cleardays.app.ui.theme.DarkColors
import eu.cleardays.app.ui.theme.LightColors

/** From this height in dp on, the large layout fits. */
private const val LARGE_HEIGHT = 110

/** From Android 12 on, the launcher picks the layout that fits; before, the heights in [options] decide. */
fun widgetViews(
    context: Context, widgetId: Int, content: WidgetContent?, eventId: Long?, options: Bundle,
): RemoteViews {
    fun view(large: Boolean) = widgetView(context, widgetId, content, eventId, large)
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        RemoteViews(mapOf(SizeF(110f, 48f) to view(large = false), SizeF(110f, LARGE_HEIGHT.toFloat()) to view(large = true)))
    } else {
        viewsBeforeAndroid12(options, ::view)
    }
}

/** On a phone, launchers report the height in landscape as the least and the one in portrait as the greatest. */
internal fun viewsBeforeAndroid12(options: Bundle, view: (large: Boolean) -> RemoteViews): RemoteViews {
    fun viewFor(height: String) = view(isLarge(options.getInt(height)))
    return RemoteViews(
        viewFor(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT), // landscape
        viewFor(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT), // portrait
    )
}

/** Launchers that say nothing about the size get the layout for the size the widget starts with. */
internal fun isLarge(height: Int): Boolean = height == 0 || height >= LARGE_HEIGHT

/** One of the two layouts. */
internal fun widgetView(
    context: Context, widgetId: Int, content: WidgetContent?, eventId: Long?, large: Boolean,
): RemoteViews {
    val views = RemoteViews(context.packageName, if (large) R.layout.widget_large else R.layout.widget_small)
    val paint = Paint(context, views)
    paint.image(android.R.id.background) { raised }
    if (content == null) {
        val ask = context.getString(R.string.choose_event)
        views.setContentDescription(R.id.widget_root, ask)
        if (large) views.showLarge(paint, name = ask) else views.showSmall(paint, name = "", count = ask)
        // The launcher may still have the views of an event that was deleted.
        views.setViewVisibility(if (large) R.id.widget_symbol else R.id.widget_strip, View.GONE)
    } else {
        views.setContentDescription(R.id.widget_root, content.description)
        val (light, dark) = content.color.light to content.color.dark
        if (large) {
            views.showLarge(paint, content.name, content.number, content.unit, content.rest, content.date)
            views.setViewVisibility(R.id.widget_symbol, View.VISIBLE)
            views.setImageViewResource(R.id.widget_symbol, content.symbol.icon)
            paint.image(R.id.widget_symbol, light, dark)
        } else {
            views.showSmall(paint, content.name, content.count.ifEmpty { content.date })
            views.setViewVisibility(R.id.widget_strip, View.VISIBLE)
            paint.image(R.id.widget_strip, light, dark)
        }
    }
    val open =
        if (content != null && eventId != null) openEventIntent(context, eventId)
        else chooseEventIntent(context, widgetId)
    views.setOnClickPendingIntent(R.id.widget_root, open)
    return views
}

private fun RemoteViews.showLarge(
    paint: Paint, name: String, number: String = "", unit: String = "", rest: String = "", date: String = "",
) {
    text(R.id.widget_number, number, paint) { heading }
    text(R.id.widget_unit, unit, paint) { heading }
    text(R.id.widget_rest, rest, paint) { body }
    text(R.id.widget_name, name, paint) { heading }
    text(R.id.widget_date, date, paint) { body }
}

private fun RemoteViews.showSmall(paint: Paint, name: String, count: String) {
    text(R.id.widget_name, name, paint) { heading }
    text(R.id.widget_count, count, paint) { heading }
}

/** An empty text leaves its room to the others. */
private fun RemoteViews.text(id: Int, text: String, paint: Paint, color: ClearColors.() -> Color) {
    setTextViewText(id, text)
    setViewVisibility(id, if (text.isEmpty()) View.GONE else View.VISIBLE)
    paint.text(id, color)
}

/**
 * Colors for light and dark. From Android 12 on, the launcher switches between them; before, all of them are those
 * of the moment, so that text and ground always go together.
 */
private class Paint(context: Context, private val views: RemoteViews) {
    private val isDark =
        context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    fun text(id: Int, color: ClearColors.() -> Color) = set(id, "setTextColor", LightColors.color(), DarkColors.color())

    fun image(id: Int, color: ClearColors.() -> Color) = image(id, LightColors.color(), DarkColors.color())

    fun image(id: Int, light: Color, dark: Color) = set(id, "setColorFilter", light, dark)

    private fun set(id: Int, method: String, light: Color, dark: Color) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) views.setColorInt(id, method, light.toArgb(), dark.toArgb())
        else views.setInt(id, method, (if (isDark) dark else light).toArgb())
    }
}
