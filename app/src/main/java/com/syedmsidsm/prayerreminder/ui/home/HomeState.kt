package com.syedmsidsm.prayerreminder.ui.home

import com.syedmsidsm.prayerreminder.core.DaySchedule
import com.syedmsidsm.prayerreminder.core.HijriDate
import com.syedmsidsm.prayerreminder.core.NextPrayer
import com.syedmsidsm.prayerreminder.core.Place
import com.syedmsidsm.prayerreminder.core.Prayer
import com.syedmsidsm.prayerreminder.core.SkyPhase
import com.syedmsidsm.prayerreminder.core.nextPrayer
import com.syedmsidsm.prayerreminder.core.resolve
import com.syedmsidsm.prayerreminder.core.skyPhase
import com.syedmsidsm.prayerreminder.core.ScheduleSource
import com.syedmsidsm.prayerreminder.data.Stored
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private const val ENDING_SOON_DAYS = 3L

enum class StopKind { PAST, NEXT, FUTURE }
enum class Banner { NO_TIMES, ESTIMATED, ENDING }

data class Stop(val prayer: Prayer, val azan: LocalTime, val jamaat: LocalTime?, val kind: StopKind)
data class SecondPlace(val name: String, val next: NextPrayer, val timeNow: LocalTime)

data class HomeState(
    val place: Place,
    val today: LocalDate,
    val todaySchedule: DaySchedule,
    val next: NextPrayer?,
    /** The five prayers of the next prayer's day. */
    val stops: List<Stop>,
    /** The whole day with sunrise; what has passed is only drawn quieter. */
    val rows: List<Stop>,
    val second: SecondPlace?,
    val banner: Banner?,
    val daysLeft: Long,
    val phoneZoneDiffers: Boolean,
    val phase: SkyPhase,
    /** The Islamic date as of now: it moves on at Maghrib, ahead of the Western date until midnight. */
    val hijri: HijriDate?,
    val hijriApproximate: Boolean,
    val hijriAhead: Boolean
)

/** Yesterday, today and tomorrow in the place's own calendar. */
private fun days(now: Instant, place: Place, stored: Stored): List<DaySchedule> {
    val today = now.atZone(ZoneId.of(place.zone)).toLocalDate()
    val tables = stored.tables(place.id)
    return (-1L..1L).map { resolve(today.plusDays(it), place, tables) }
}

fun homeState(now: Instant, stored: Stored, phoneZone: ZoneId): HomeState? {
    val place = stored.main ?: return null
    val days = days(now, place, stored)
    val today = days[1]
    val next = nextPrayer(now, days)
    val shown = next?.day ?: today

    val all = Prayer.entries.mapNotNull { prayer ->
        val azan = shown.azan[prayer] ?: return@mapNotNull null
        val kind = when {
            next == null -> StopKind.FUTURE
            // Sunrise is never "next", so only the clock says whether it has passed.
            prayer == Prayer.SUNRISE && shown.at(prayer)!!.toInstant() > now -> StopKind.FUTURE
            prayer == next.prayer -> StopKind.NEXT
            prayer < next.prayer -> StopKind.PAST
            else -> StopKind.FUTURE
        }
        Stop(prayer, azan, shown.jamaat[prayer], kind)
    }

    val lastDate = stored.tables(place.id).flatMap { it.days }.maxOfOrNull { it.date }?.let(LocalDate::parse)
    val daysLeft = lastDate?.let { ChronoUnit.DAYS.between(today.date, it) } ?: 0
    val banner = when {
        today.source == ScheduleSource.NONE -> Banner.NO_TIMES
        today.source.isEstimated -> Banner.ESTIMATED
        daysLeft <= ENDING_SOON_DAYS -> Banner.ENDING
        else -> null
    }

    val second = stored.second?.let { other ->
        nextPrayer(now, days(now, other, stored))?.let {
            SecondPlace(other.name, it, now.atZone(ZoneId.of(other.zone)).toLocalTime().truncatedTo(ChronoUnit.MINUTES))
        }
    }

    val hijriAhead = today.at(Prayer.MAGHRIB)?.toInstant()?.let { it <= now } == true
    val islamic = if (hijriAhead) days[2] else today

    return HomeState(
        place = place, today = today.date, todaySchedule = today, next = next,
        stops = all.filter { it.prayer != Prayer.SUNRISE },
        rows = all,
        second = second, banner = banner, daysLeft = daysLeft,
        phoneZoneDiffers = ZoneId.of(place.zone).rules.getOffset(now) != phoneZone.rules.getOffset(now),
        phase = skyPhase(now, today),
        hijri = islamic.hijri, hijriApproximate = islamic.hijriApproximate, hijriAhead = hijriAhead
    )
}
