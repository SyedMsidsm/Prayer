package com.syedmsidsm.prayerreminder.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.syedmsidsm.prayerreminder.R
import com.syedmsidsm.prayerreminder.core.Prayer
import com.syedmsidsm.prayerreminder.ui.theme.Dawn

// Where the line sits inside the 46 dp dot area above each name.
private val LINE_Y = 36.dp

/** The day as a row: five stops on one line, the next one lifted with the Dawn dot. Mirrors itself in RTL. */
@Composable
fun DayRow(stops: List<Stop>, friday: Boolean, colors: HomeColors) {
    Row(
        Modifier.fillMaxWidth().drawBehind {
            val inset = size.width / (2 * stops.size)
            drawLine(
                colors.line, Offset(inset, LINE_Y.toPx()), Offset(size.width - inset, LINE_Y.toPx()),
                strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round
            )
        }
    ) {
        for (stop in stops) {
            val next = stop.kind == StopKind.NEXT
            val weight = if (next) FontWeight.Bold else FontWeight.Normal
            val color = if (next) colors.text else colors.secondary
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.height(46.dp).width(24.dp), contentAlignment = Alignment.TopCenter) {
                    if (next) {
                        Box(Modifier.padding(top = 20.dp).size(3.dp, 16.dp).background(colors.line))
                        Box(Modifier.padding(top = 4.dp).size(18.dp).background(Dawn, CircleShape))
                    } else {
                        val dot = Modifier.padding(top = LINE_Y - 7.dp).size(14.dp)
                        // Opaque fills, so the line never shows through a dot.
                        if (stop.kind == StopKind.PAST) Box(dot.background(colors.line.copy(alpha = 0.6f).compositeOver(colors.sky), CircleShape))
                        else Box(dot.background(colors.sky, CircleShape).border(3.dp, colors.line, CircleShape))
                    }
                }
                Text(prayerName(stop.prayer, friday), color = color, fontSize = 12.sp, fontWeight = weight, textAlign = TextAlign.Center)
                Text(shortTime(stop.azan), color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun prayerName(prayer: Prayer, friday: Boolean): String = stringResource(prayerNameRes(prayer, friday))

fun prayerNameRes(prayer: Prayer, friday: Boolean): Int =
    if (friday && prayer == Prayer.DHUHR) R.string.prayer_jumuah else when (prayer) {
        Prayer.FAJR -> R.string.prayer_fajr
        Prayer.SUNRISE -> R.string.prayer_sunrise
        Prayer.DHUHR -> R.string.prayer_dhuhr
        Prayer.ASR -> R.string.prayer_asr
        Prayer.MAGHRIB -> R.string.prayer_maghrib
        Prayer.ISHA -> R.string.prayer_isha
    }
