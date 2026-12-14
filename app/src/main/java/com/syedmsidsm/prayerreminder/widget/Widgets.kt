package com.syedmsidsm.prayerreminder.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.SystemClock
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import com.syedmsidsm.prayerreminder.R
import com.syedmsidsm.prayerreminder.SaffApp
import com.syedmsidsm.prayerreminder.core.NextPhase
import com.syedmsidsm.prayerreminder.core.SkyPhase
import com.syedmsidsm.prayerreminder.ui.MainActivity
import com.syedmsidsm.prayerreminder.ui.home.Banner
import com.syedmsidsm.prayerreminder.ui.home.HomeState
import com.syedmsidsm.prayerreminder.ui.home.StopKind
import com.syedmsidsm.prayerreminder.ui.home.homeState
import com.syedmsidsm.prayerreminder.ui.home.prayerNameRes
import com.syedmsidsm.prayerreminder.ui.home.shortTime
import com.syedmsidsm.prayerreminder.ui.theme.Dawn
import com.syedmsidsm.prayerreminder.ui.theme.DawnText
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** All three widgets show the same state as Home; only the layout differs. */
abstract class SaffWidget(val layout: Int) : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = updateWidgets(context)
}

class SmallWidget : SaffWidget(R.layout.widget_small)
class WideWidget : SaffWidget(R.layout.widget_wide)
class SlimWidget : SaffWidget(R.layout.widget_slim)

fun updateWidgets(context: Context) {
    val manager = AppWidgetManager.getInstance(context)
    val widgets = listOf(SmallWidget(), WideWidget(), SlimWidget()).map {
        it to manager.getAppWidgetIds(ComponentName(context, it.javaClass))
    }.filter { it.second.isNotEmpty() }
    if (widgets.isEmpty()) return

    val store = (context.applicationContext as SaffApp).store
    val now = Instant.now()
    val state = homeState(now, store.state.value, ZoneId.systemDefault())
    for ((widget, ids) in widgets) manager.updateAppWidget(ids, views(context, widget.layout, state, now))
}

private val SKIES = mapOf(
    SkyPhase.BEFORE_DAWN to R.drawable.sky_before_dawn, SkyPhase.MORNING to R.drawable.sky_morning,
    SkyPhase.AFTERNOON to R.drawable.sky_afternoon, SkyPhase.SUNSET to R.drawable.sky_sunset,
    SkyPhase.NIGHT to R.drawable.sky_night
)

private val NAMES = listOf(R.id.n0, R.id.n1, R.id.n2, R.id.n3, R.id.n4)
private val TIMES = listOf(R.id.t0, R.id.t1, R.id.t2, R.id.t3, R.id.t4)

private fun views(base: Context, layout: Int, state: HomeState?, now: Instant): RemoteViews {
    // The app's own language, not the home screen's.
    val context = ContextCompat.getContextForLanguage(base)
    val views = RemoteViews(context.packageName, layout)
    views.setOnClickPendingIntent(
        R.id.root,
        PendingIntent.getActivity(base, 0, Intent(base, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    )
    val rtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
    views.setInt(R.id.root, "setLayoutDirection", if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR)

    val phase = state?.phase ?: SkyPhase.NIGHT
    views.setInt(R.id.root, "setBackgroundResource", SKIES.getValue(phase))
    val text = phase.text.toInt()
    val soft = phase.secondaryText.toInt()
    val accent = (if (phase.lightText) Dawn else DawnText).toArgb()

    fun set(id: Int, value: CharSequence, color: Int) {
        views.setTextViewText(id, value)
        views.setTextColor(id, color)
    }
    fun long(t: LocalTime) = "${shortTime(t)} ${context.getString(if (t.hour < 12) R.string.am else R.string.pm)}"
    fun name(prayer: com.syedmsidsm.prayerreminder.core.Prayer, friday: Boolean) =
        context.getString(prayerNameRes(prayer, friday))

    // Each layout has only some of these ids; RemoteViews ignores the others.
    val next = state?.next
    if (next == null) {
        set(R.id.name, context.getString(R.string.widget_no_times), text)
        (listOf(R.id.azan, R.id.jamaat, R.id.dots, R.id.second) + NAMES + TIMES).forEach { set(it, "", text) }
        views.setViewVisibility(R.id.countdown, View.GONE)
        return views
    }

    set(R.id.name, name(next.prayer, next.day.isFriday), text)
    // "≈" when the timetable has run out and the times are estimates; the app says so in words.
    val mark = if (state.banner == Banner.ESTIMATED) "≈ " else ""
    set(R.id.azan, mark + long(next.azan.toLocalTime()), text)
    set(R.id.jamaat, "${context.getString(R.string.jamaat)} ${long(next.jamaat.toLocalTime())}", soft)

    val left = Duration.between(now, next.target.toInstant()).toMillis()
    val format = if (next.phase == NextPhase.BEFORE_AZAN) R.string.widget_azan_in else R.string.widget_jamaat_in
    views.setViewVisibility(R.id.countdown, View.VISIBLE)
    views.setChronometerCountDown(R.id.countdown, true)
    views.setChronometer(R.id.countdown, SystemClock.elapsedRealtime() + left, context.getString(format), true)
    views.setTextColor(R.id.countdown, accent)

    val dots = SpannableStringBuilder()
    fun styled(value: String, highlight: Boolean, color: Int) = SpannableStringBuilder(value).apply {
        setSpan(ForegroundColorSpan(if (highlight) accent else color), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (highlight) setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    state.stops.forEachIndexed { i, stop ->
        val highlight = stop.kind == StopKind.NEXT
        val colour = if (stop.kind == StopKind.PAST) soft else text
        if (i > 0) dots.append("   ")
        dots.append(styled(if (stop.kind == StopKind.FUTURE) "○" else "●", highlight, colour))
        views.setTextViewText(NAMES[i], styled(name(stop.prayer, next.day.isFriday), highlight, colour))
        views.setTextViewText(TIMES[i], styled(shortTime(stop.azan), highlight, colour))
    }
    views.setTextViewText(R.id.dots, dots)

    val second = state.second
    set(
        R.id.second,
        second?.let { "${it.name} · ${name(it.next.prayer, it.next.day.isFriday)} ${long(it.next.azan.toLocalTime())}" }.orEmpty(),
        soft
    )
    return views
}
