package com.syedmsidsm.prayerreminder.data

import com.syedmsidsm.prayerreminder.core.ReminderSettings
import com.syedmsidsm.prayerreminder.remind.VoiceSettings
import kotlinx.serialization.Serializable
import com.syedmsidsm.prayerreminder.sync.Updates

/** Everything that follows the person, whichever place is Main. Jamaat rules belong to each place. */
@Serializable
data class Settings(
    val reminders: ReminderSettings = ReminderSettings(),
    val voice: VoiceSettings = VoiceSettings(),
    val onboarded: Boolean = false,
    /** The person says they did their phone maker's battery step; Android cannot be asked. */
    val oemDone: Boolean = false,
    val updates: Updates = Updates()
)
