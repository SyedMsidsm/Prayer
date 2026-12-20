package com.syedmsidsm.prayerreminder.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.os.SystemClock
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import com.syedmsidsm.prayerreminder.R
import com.syedmsidsm.prayerreminder.SaffApp
import com.syedmsidsm.prayerreminder.core.HIGHLIGHT_TEXT
import com.syedmsidsm.prayerreminder.core.NextPhase
import com.syedmsidsm.prayerreminder.core.hijriMonthName
import com.syedmsidsm.prayerreminder.core.SkyPhase
import com.syedmsidsm.prayerreminder.ui.MainActivity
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
import java.time.format.DateTimeFormatter

/** All three widgets show the same state as Home; only the layout differs. */
abstract class SaffWidget(val layout: Int) : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = updateWidgets(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        updateWidgets(context)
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
    for ((widget, ids) in widgets) for (id in ids) {
        val height = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        manager.updateAppWidget(id, views(context, widget.layout, state, now, height >= tallFrom(widget.layout)))
    }
}

/** Some launchers give much taller cells than others; from this height (dp) the larger layout fits. */
private fun tallFrom(layout: Int) = if (layout == R.layout.widget_slim) 95 else 200

private val TALL = mapOf(
    R.layout.widget_small to R.layout.widget_small_tall, R.layout.widget_wide to R.layout.widget_wide_tall,
    R.layout.widget_slim to R.layout.widget_slim_tall
)

private val SKIES = mapOf(
    SkyPhase.BEFORE_DAWN to R.drawable.sky_before_dawn, SkyPhase.MORNING to R.drawable.sky_morning,
    SkyPhase.AFTERNOON to R.drawable.sky_afternoon, SkyPhase.SUNSET to R.drawable.sky_sunset,
    SkyPhase.NIGHT to R.drawable.sky_night
)

private val NAMES = listOf(R.id.n0, R.id.n1, R.id.n2, R.id.n3, R.id.n4)
private val TIMES = listOf(R.id.t0, R.id.t1, R.id.t2, R.id.t3, R.id.t4)
private val JAMAATS = listOf(R.id.j0, R.id.j1, R.id.j2, R.id.j3, R.id.j4)

private fun views(base: Context, layout: Int, state: HomeState?, now: Instant, tall: Boolean): RemoteViews {
    // The app's own language, not the home screen's.
    val context = ContextCompat.getContextForLanguage(base)
    val views = RemoteViews(context.packageName, if (tall) TALL.getValue(layout) else layout)
    views.setOnClickPendingIntent(
        R.id.root,
        PendingIntent.getActivity(base, 0, Intent(base, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    )
    val rtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
    views.setInt(R.id.root, "setLayoutDirection", if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR)

    // Arabic script sets taller lines; without this the small widget loses its row of dots.
    if (rtl && layout == R.layout.widget_small) {
        views.setTextViewTextSize(R.id.date, TypedValue.COMPLEX_UNIT_SP, 10f)
        for (id in listOf(R.id.azan, R.id.jamaat)) {
            views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, if (tall) 24f else 15f)
        }
    }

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
    /** A time line or cell; the one that comes next is drawn as the Dawn pill. */
    fun time(id: Int, value: CharSequence, next: Boolean, color: Int = text) {
        set(id, value, if (next) HIGHLIGHT_TEXT.toInt() else color)
        views.setInt(id, "setBackgroundResource", if (next) R.drawable.widget_highlight else 0)
    }

    // The slim widget has room for "10 Rajab"; the others show both dates in full.
    val locale = context.resources.configuration.locales[0]
    val hijri = state?.hijri?.let { h ->
        val month = hijriMonthName(h.month, locale.language)
        val date = if (layout == R.layout.widget_slim) "${h.day} $month"
        else context.getString(R.string.hijri_date, "${h.day}", month, "${h.year}")
        val approximate = if (state.hijriApproximate) "≈ " else ""
        "\u2068$approximate$date\u2069" + if (state.hijriAhead) " ☾" else ""
    }
    val western = state?.today?.format(DateTimeFormatter.ofPattern("EEE d MMM", locale))
    set(
        R.id.date,
        if (layout == R.layout.widget_slim) hijri.orEmpty()
        else listOfNotNull(western?.let { "\u2068$it\u2069" }, hijri).joinToString(if (tall && layout == R.layout.widget_small) "\n" else " · "),
        soft
    )

    // Each layout has only some of these ids; RemoteViews ignores the others.
    val next = state?.next
    if (next == null) {
        set(R.id.name, context.getString(R.string.widget_no_times), text)
        (listOf(R.id.azan, R.id.jamaat, R.id.dots, R.id.second, R.id.h_azan, R.id.h_jamaat) + NAMES + TIMES + JAMAATS)
            .forEach { time(it, "", false) }
        listOf(R.id.sep1, R.id.sep2).forEach { set(it, "", text) }
        views.setViewVisibility(R.id.countdown, View.GONE)
        return views
    }

    val beforeAzan = next.phase == NextPhase.BEFORE_AZAN
    // "est." when the timetable has run out and these times are guesses.
    val estimated = if (next.day.source.isEstimated) " · ${context.getString(R.string.widget_est)}" else ""
    set(R.id.name, name(next.prayer, next.day.isFriday) + estimated, text)
    set(R.id.sep1, "·", soft)
    set(R.id.sep2, "·", soft)
    // The tall small widget puts the word above a large time.
    fun line(label: Int, at: LocalTime): CharSequence {
        val word = context.getString(label)
        if (!(tall && layout == R.layout.widget_small)) return "$word ${shortTime(at)}"
        return SpannableStringBuilder("$word\n${shortTime(at)}").apply {
            setSpan(RelativeSizeSpan(0.55f), 0, word.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
    time(R.id.azan, line(R.string.azan, next.azan.toLocalTime()), beforeAzan)
    time(R.id.jamaat, line(R.string.jamaat, next.jamaat.toLocalTime()), !beforeAzan)
    set(R.id.h_azan, context.getString(R.string.azan), soft)
    set(R.id.h_jamaat, context.getString(R.string.jamaat), soft)

    val left = Duration.between(now, next.target.toInstant()).toMillis()
    val format = if (beforeAzan) R.string.widget_azan_in else R.string.widget_jamaat_in
    views.setViewVisibility(R.id.countdown, View.VISIBLE)
    views.setChronometerCountDown(R.id.countdown, true)
    views.setChronometer(R.id.countdown, SystemClock.elapsedRealtime() + left, context.getString(format), true)
    views.setTextColor(R.id.countdown, text)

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
        set(NAMES[i], styled(name(stop.prayer, next.day.isFriday), false, colour), colour)
        time(TIMES[i], shortTime(stop.azan), highlight && beforeAzan, colour)
        time(JAMAATS[i], stop.jamaat?.let(::shortTime).orEmpty(), highlight && !beforeAzan, colour)
    }
    views.setTextViewText(R.id.dots, dots)

    val second = state.second
    set(
        R.id.second,
        second?.let { "${it.name} · ${name(it.next.prayer, it.next.day.isFriday)} ${long(it.next.azan.toLocalTime())}" +
                if (it.next.day.source.isEstimated) " · ${context.getString(R.string.widget_est)}" else ""
        }.orEmpty(),
        soft
    )
    return views
}
