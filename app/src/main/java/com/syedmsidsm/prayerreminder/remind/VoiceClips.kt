package com.syedmsidsm.prayerreminder.remind

import com.syedmsidsm.prayerreminder.core.Event
import com.syedmsidsm.prayerreminder.core.Kind
import com.syedmsidsm.prayerreminder.core.Prayer

/** Voice choices, global. */
@kotlinx.serialization.Serializable
data class VoiceSettings(
    val enabled: Boolean = true,
    val language: String = "ur",          // ur, ar, en
    val chime: Boolean = true,
    val onSilent: Boolean = false,
    val atAzan: String = "both",          // speech_only, azan_only, both
    val reciter: String = "ali_mala",
    val shortAzan: Boolean = false,
    val dua: Boolean = true
)

/** A sound asset and the pause after it. */
data class Clip(val path: String, val pause: Long = 0)

private val BEFORE_AZAN_CLIPS = setOf(5, 10, 15, 20, 30)
private val BEFORE_JAMAAT_CLIPS = setOf(2, 5, 10, 15)

fun clips(event: Event, voice: VoiceSettings): List<Clip> {
    if (!voice.enabled || event.secondPlace) return emptyList()
    // The test rings the chime through the same path as a real reminder.
    if (event.kind == Kind.TEST) return listOf(Clip("audio/samples/chime.mp3"))
    val name = if (event.isJumuah) "jumuah" else event.prayer?.name?.lowercase() ?: return emptyList()
    val pack = "audio/voice-pack-preview/${voice.language}"
    val chime = listOfNotNull(Clip("audio/samples/chime.mp3", 250).takeIf { voice.chime })
    // A number of minutes with no recording gets the chime only: never speak a wrong number.
    fun spoken(file: String?) = chime + listOfNotNull(file?.let { Clip("$pack/$it.mp3") })

    return when (event.kind) {
        Kind.BEFORE_AZAN -> spoken("before_azan_${name}_${event.minutes}".takeIf { event.minutes in BEFORE_AZAN_CLIPS })
        Kind.BEFORE_JAMAAT -> spoken("before_jamaat_${name}_${event.minutes}".takeIf { event.minutes in BEFORE_JAMAAT_CLIPS })
        Kind.AT_AZAN -> {
            if (event.prayer == Prayer.SUNRISE) return spoken("at_azan_$name")
            val result = mutableListOf<Clip>()
            if (voice.atAzan != "azan_only") result += spoken("at_azan_$name")
            if (voice.atAzan != "speech_only") {
                result += Clip("audio/azan/${voice.reciter}_${if (voice.shortAzan) "short" else "full"}.mp3")
            }
            if (voice.dua) result += Clip("audio/azan/dua_after_azan.mp3")
            result.mapIndexed { i, clip -> if (clip.pause == 0L && i < result.lastIndex) clip.copy(pause = 1_000) else clip }
        }
        else -> emptyList()
    }
}
