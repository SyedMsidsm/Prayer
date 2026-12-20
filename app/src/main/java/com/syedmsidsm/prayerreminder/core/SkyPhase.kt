package com.syedmsidsm.prayerreminder.core

import java.time.Instant

private const val INK = 0xFF161B33
private const val INK_SOFT = 0xFF454C6B
private const val MIST = 0xFFF4F5F9

/** The widgets' highlight: a Dawn pill with Ink text, which reads on every sky (Dawn text does not). */
const val HIGHLIGHT_FILL = 0xFFF2A65A
const val HIGHLIGHT_TEXT = INK

/** The five skies. They change at the timetable's prayer times; "before dawn" starts at midnight. */
enum class SkyPhase(val gradient: List<Pair<Float, Long>>, val lightText: Boolean) {
    BEFORE_DAWN(listOf(0f to 0xFF151C45, 0.62f to 0xFF2B2F66, 1f to 0xFF6B4B78), true),
    MORNING(listOf(0f to 0xFFCFE0F5, 0.6f to 0xFFE6EEF8, 1f to 0xFFF4F5F9), false),
    AFTERNOON(listOf(0f to 0xFFF6E6CF, 0.55f to 0xFFF8EEDF, 1f to 0xFFF4F5F9), false),
    // Bottom stop darkened from the mockup's B65E5A so light text keeps 4.5:1.
    SUNSET(listOf(0f to 0xFF2A2457, 0.55f to 0xFF5A3A6E, 1f to 0xFFA5524F), true),
    NIGHT(listOf(0f to 0xFF0B1026, 0.7f to 0xFF121833, 1f to 0xFF1A2147), true);

    val text: Long get() = if (lightText) MIST else INK

    /** Smaller text. On the dark skies it stays full strength; size and weight carry the difference. */
    val secondaryText: Long get() = if (lightText) MIST else INK_SOFT
}

fun skyPhase(now: Instant, today: DaySchedule): SkyPhase {
    val starts = listOf(
        Prayer.SUNRISE to SkyPhase.MORNING,
        Prayer.DHUHR to SkyPhase.AFTERNOON,
        Prayer.ASR to SkyPhase.SUNSET,
        Prayer.MAGHRIB to SkyPhase.NIGHT
    )
    // Without times for today the sky stays on the calm night colours.
    if (today.azan.isEmpty()) return SkyPhase.NIGHT
    return starts.lastOrNull { (prayer, _) -> today.at(prayer)?.toInstant()?.let { it <= now } == true }
        ?.second ?: SkyPhase.BEFORE_DAWN
}
