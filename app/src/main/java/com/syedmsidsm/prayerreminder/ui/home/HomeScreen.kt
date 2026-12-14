package com.syedmsidsm.prayerreminder.ui.home

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.syedmsidsm.prayerreminder.core.Prayer
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.syedmsidsm.prayerreminder.R
import com.syedmsidsm.prayerreminder.core.NextPhase
import com.syedmsidsm.prayerreminder.core.SkyPhase
import com.syedmsidsm.prayerreminder.core.Source
import com.syedmsidsm.prayerreminder.core.hijriMonthName
import com.syedmsidsm.prayerreminder.ui.theme.Indigo
import com.syedmsidsm.prayerreminder.ui.theme.Mist
import com.syedmsidsm.prayerreminder.ui.theme.Night
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.format.DateTimeFormatter

data class HomeColors(
    val text: Color,
    val secondary: Color,
    val line: Color,
    /** The gradient's colour behind the day row, for hollow dots. */
    val sky: Color,
    val card: Color,
    val chip: Color,
    val onChip: Color
)

fun homeColors(phase: SkyPhase) = HomeColors(
    text = Color(phase.text),
    secondary = Color(phase.secondaryText),
    line = if (phase.lightText) Mist else Indigo,
    sky = Color(phase.gradient[1].second),
    card = if (phase.lightText) Night.copy(alpha = 0.55f) else Color.White,
    chip = if (phase.lightText) Mist else Indigo,
    onChip = if (phase.lightText) Indigo else Mist
)

fun skyBrush(phase: SkyPhase) =
    Brush.verticalGradient(*phase.gradient.map { (at, color) -> at to Color(color) }.toTypedArray())

/** "3:59". Western digits in every language. */
fun shortTime(t: LocalTime) = "${(t.hour % 12).let { if (it == 0) 12 else it }}:${t.minute.toString().padStart(2, '0')}"

@Composable
fun longTime(t: LocalTime) =
    "\u2068${shortTime(t)} ${stringResource(if (t.hour < 12) R.string.am else R.string.pm)}\u2069"

/** Whole minutes, rounded up, so it never says 0 while there is still time. */
@Composable
private fun countdown(from: Instant, to: Instant): String {
    val minutes = (Duration.between(from, to).seconds + 59) / 60
    return if (minutes >= 60) stringResource(R.string.hours_minutes, "${minutes / 60}", "${minutes % 60}")
    else stringResource(R.string.minutes, "$minutes")
}

@Composable
fun HomeScreen(
    state: HomeState, now: Instant, onPlace: () -> Unit, modifier: Modifier = Modifier,
    onMissed: (() -> Unit)? = null
) {
    val colors = homeColors(state.phase)
    val locale = LocalConfiguration.current.locales[0]
    val rowFriday = (state.next?.day ?: state.todaySchedule).isFriday
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Header(state, colors, onPlace)
        if (onMissed != null) Card(colors, Modifier.padding(top = 12.dp).clickable(onClick = onMissed)) {
            Text(
                stringResource(R.string.banner_missed), Modifier.padding(vertical = 8.dp),
                color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(16.dp))
        Text(
            state.today.format(DateTimeFormatter.ofPattern(stringResource(R.string.date_pattern), locale)),
            color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.Bold
        )
        state.todaySchedule.hijri?.let { h ->
            val date = stringResource(R.string.hijri_date, "${h.day}", hijriMonthName(h.month, locale.language), "${h.year}")
            Text(
                if (state.todaySchedule.hijriApproximate) stringResource(R.string.hijri_approximate, date) else date,
                color = colors.secondary, fontSize = 13.sp
            )
        }

        state.banner?.let { banner ->
            Text(
                when (banner) {
                    Banner.ESTIMATED -> stringResource(R.string.banner_estimated)
                    Banner.NO_TIMES -> stringResource(R.string.banner_no_times)
                    Banner.ENDING -> stringResource(R.string.banner_ending, "${state.daysLeft}")
                },
                color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(colors.card).padding(12.dp)
            )
        }

        state.next?.let { next ->
            Spacer(Modifier.height(22.dp))
            Text(
                stringResource(if (next.day.date > state.today) R.string.next_prayer_tomorrow else R.string.next_prayer),
                color = colors.secondary, fontSize = 12.sp, fontWeight = FontWeight.Bold
            )
            Text(prayerName(next.prayer, next.day.isFriday), color = colors.text, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
            Text(longTime(next.azan.toLocalTime()), color = colors.text, fontSize = 50.sp, fontWeight = FontWeight.ExtraBold)
            Text("${stringResource(R.string.jamaat)} ${longTime(next.jamaat.toLocalTime())}", color = colors.secondary, fontSize = 14.sp)
            Text(
                stringResource(
                    if (next.phase == NextPhase.BEFORE_AZAN) R.string.azan_in else R.string.jamaat_in,
                    countdown(now, next.target.toInstant())
                ),
                color = colors.onChip, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 12.dp).clip(CircleShape).background(colors.chip)
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }

        if (state.stops.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            DayRow(state.stops, rowFriday, colors)
        }

        if (state.rows.isNotEmpty()) {
            Card(colors, Modifier.padding(top = 20.dp)) {
                for (row in state.rows) {
                    val weight = if (row.kind == StopKind.NEXT) FontWeight.Bold else FontWeight.Normal
                    val color = if (row.kind == StopKind.PAST) colors.secondary else colors.text
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text(prayerName(row.prayer, rowFriday), Modifier.weight(1f), color = color, fontSize = 14.sp, fontWeight = weight)
                        for (time in listOf(longTime(row.azan), row.jamaat?.let { longTime(it) } ?: "—")) {
                            Text(
                                time, Modifier.widthIn(min = 90.dp).padding(start = 8.dp), color = color, fontSize = 14.sp,
                                fontWeight = weight, textAlign = TextAlign.End, softWrap = false
                            )
                        }
                    }
                }
            }
        }

        state.second?.let { second ->
            val next = second.next
            var open by rememberSaveable { mutableStateOf(false) }
            if (open) SecondDay(second) { open = false }
            Card(colors, Modifier.padding(top = 12.dp).clickable { open = true }) {
                Text(
                    stringResource(
                        R.string.second_place, second.name, prayerName(next.prayer, next.day.isFriday),
                        longTime(next.azan.toLocalTime()), countdown(now, next.target.toInstant())
                    ),
                    Modifier.padding(top = 8.dp), color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold
                )
                Text(
                    stringResource(R.string.second_place_now, second.name, longTime(second.timeNow)),
                    Modifier.padding(bottom = 8.dp), color = colors.secondary, fontSize = 12.sp
                )
            }
        }

        if (state.phoneZoneDiffers) {
            Text(
                stringResource(R.string.place_time_note, state.place.name),
                Modifier.padding(top = 12.dp), color = colors.secondary, fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun Card(colors: HomeColors, modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.card)
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) { content() }
}

@Composable
private fun Header(state: HomeState, colors: HomeColors, onPlace: () -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        // On light skies the whole mark is Indigo, dot included; Dawn is only for dark grounds.
        val tint = if (state.phase.lightText) null else ColorFilter.tint(Indigo)
        Box {
            val size = Modifier.width(48.dp)
            Image(painterResource(R.drawable.saff_letters), stringResource(R.string.app_name), size, colorFilter = tint)
            Image(painterResource(R.drawable.saff_dot), null, size, colorFilter = tint)
        }
        Row(
            Modifier.clip(CircleShape).background(colors.card).clickable(onClick = onPlace)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val official = state.place.source == Source.OFFICIAL
            // Green means today's times come from the current timetable.
            if (official && state.banner != Banner.ESTIMATED && state.banner != Banner.NO_TIMES) {
                Box(Modifier.size(7.dp).background(Color(0xFF2E9E6A), CircleShape))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                if (official) stringResource(R.string.pill_official, state.place.name) else state.place.name,
                color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Bold
            )
        }
    }
}

/** The day of the second place's next prayer, in its own time. */
@Composable
private fun SecondDay(second: SecondPlace, close: () -> Unit) {
    val day = second.next.day
    AlertDialog(
        onDismissRequest = close,
        confirmButton = { TextButton(onClick = close) { Text(stringResource(android.R.string.ok)) } },
        title = { Text(second.name) },
        text = {
            Column {
                Prayer.entries.forEach { prayer ->
                    val azan = day.azan[prayer] ?: return@forEach
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(prayerName(prayer, day.isFriday), Modifier.weight(1f))
                        Text(longTime(azan), softWrap = false)
                        Text(
                            day.jamaat[prayer]?.let { longTime(it) } ?: "—",
                            Modifier.widthIn(min = 80.dp).padding(start = 8.dp), textAlign = TextAlign.End, softWrap = false
                        )
                    }
                }
            }
        }
    )
}

