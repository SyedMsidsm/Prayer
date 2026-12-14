package com.syedmsidsm.prayerreminder.remind

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.syedmsidsm.prayerreminder.R
import com.syedmsidsm.prayerreminder.SaffApp
import com.syedmsidsm.prayerreminder.core.Event
import com.syedmsidsm.prayerreminder.core.Kind
import com.syedmsidsm.prayerreminder.core.Prayer
import com.syedmsidsm.prayerreminder.ui.MainActivity
import com.syedmsidsm.prayerreminder.ui.home.prayerNameRes
import com.syedmsidsm.prayerreminder.ui.home.shortTime
import java.time.Instant
import java.time.LocalTime

private const val NO_SOUND_AFTER = 300L  // seconds late
private const val DROP_AFTER = 3_600L

object Notifications {
    const val VOICE = "reminders_voice"  // silent: the app plays the chime and voice itself
    private const val SOUND = "reminders_sound"
    private const val SECOND = "second_place"
    private const val GENERAL = "general"

    fun deliver(context: Context, event: Event) {
        val late = Instant.now().epochSecond - event.fireAt
        if (late > DROP_AFTER) return
        val voice = (context.applicationContext as SaffApp).store.state.value.settings.voice
        val audio = context.getSystemService(AudioManager::class.java)
        val inCall = audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION
        val wantsVoice = late <= NO_SOUND_AFTER && clips(event, voice).isNotEmpty()
        val audible = !inCall && (audio.ringerMode == AudioManager.RINGER_MODE_NORMAL || voice.onSilent)

        if (wantsVoice && audible && VoiceService.start(context, event)) return
        val channel = when {
            event.kind == Kind.ENDING -> GENERAL
            event.secondPlace -> SECOND
            late > NO_SOUND_AFTER || (wantsVoice && inCall) -> VOICE
            else -> SOUND
        }
        post(context, event.code, build(context, event, channel))
    }

    fun post(context: Context, id: Int, notification: Notification) {
        createChannels(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        clearEarlier(context, id)
        // Without the notification permission this is silently ignored by the system.
        manager.notify(id, notification)
    }

    /** At azan the "10 minutes to" reminders go; "jamaat soon" replaces "it's time for azan". */
    fun clearEarlier(context: Context, id: Int) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.activeNotifications.filter { it.id / 10_000 == id / 10_000 && it.id != id }
            .forEach { manager.cancel(it.id) }
    }

    fun cancel(context: Context, id: Int) = context.getSystemService(NotificationManager::class.java).cancel(id)

    fun build(base: Context, event: Event, channel: String, playing: Boolean = false): Notification {
        // Before Android 13 only activities get the app's language by themselves.
        val context = ContextCompat.getContextForLanguage(base)
        createChannels(context)
        fun time(text: String?): String {
            val t = text?.let(LocalTime::parse) ?: return ""
            return "${shortTime(t)} ${context.getString(if (t.hour < 12) R.string.am else R.string.pm)}"
        }
        fun name(prayer: Prayer?, jumuah: Boolean) = prayer?.let { context.getString(prayerNameRes(it, jumuah)) }.orEmpty()

        val prayer = name(event.prayer, event.isJumuah)
        val minutes = context.resources.getQuantityString(R.plurals.minutes_long, event.minutes, event.minutes)
        val both = context.getString(R.string.notif_azan_jamaat, time(event.azan), time(event.jamaat))
        val (title, text) = when {
            event.kind == Kind.TEST ->
                context.getString(R.string.test_title) to context.getString(R.string.test_text)
            event.kind == Kind.ENDING -> {
                val days = if (event.daysLeft == 0) context.getString(R.string.today_word)
                else context.resources.getQuantityString(R.plurals.in_days, event.daysLeft, event.daysLeft)
                context.getString(R.string.notif_ending_title, event.placeName, days) to
                    context.getString(R.string.notif_ending_text, event.placeName)
            }
            event.secondPlace -> context.getString(R.string.notif_second_title, event.placeName, prayer) to
                context.getString(R.string.notif_second_text, time(event.azan), event.placeName)
            event.kind == Kind.BEFORE_AZAN -> context.getString(R.string.notif_before_azan, prayer, minutes) to both
            event.kind == Kind.BEFORE_JAMAAT -> context.getString(R.string.notif_before_jamaat, prayer, minutes) to both
            event.prayer == Prayer.SUNRISE -> "$prayer · ${time(event.azan)}" to context.getString(R.string.notif_sunrise)
            else -> context.getString(R.string.notif_at_azan, prayer) to
                if (event.jamaat == null) time(event.azan) else context.getString(R.string.notif_jamaat_at, time(event.jamaat))
        }
        val lines = mutableListOf(text)
        if (event.estimated) lines[0] = "$text ${context.getString(R.string.estimated_suffix)}"
        event.also?.let {
            lines += context.getString(
                R.string.notif_also,
                context.getString(R.string.notif_second_title, it.placeName, name(it.prayer, it.isJumuah)),
                context.getString(R.string.notif_second_text, time(it.azan), it.placeName)
            )
        }

        val atAzan = event.kind == Kind.AT_AZAN && !event.secondPlace && event.prayer != Prayer.SUNRISE
        if (playing) lines += context.getString(if (atAzan) R.string.notif_azan_playing else R.string.notif_speaking)

        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_saff)
            .setColor(context.getColor(if (atAzan) R.color.saff_night else R.color.saff_indigo))
            .setColorized(atAzan)
            .setSubText(event.placeName)
            .setContentTitle(title)
            .setContentText(lines.first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setContentIntent(
                PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            )
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        // "In 10 minutes" must not still be on screen after those minutes are over.
        if (event.kind == Kind.BEFORE_AZAN || event.kind == Kind.BEFORE_JAMAAT) {
            builder.setTimeoutAfter(((event.fireAt + event.minutes * 60L) * 1000 - System.currentTimeMillis()).coerceAtLeast(60_000))
        }
        if (playing) builder.addAction(
            0, context.getString(if (atAzan) R.string.stop_azan else R.string.stop_voice), VoiceService.stopIntent(context)
        )
        if (event.kind == Kind.BEFORE_AZAN || event.kind == Kind.BEFORE_JAMAAT) {
            val mute = Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_MUTE).putEvent(event)
            builder.addAction(
                0, context.getString(R.string.mute_today, prayer),
                PendingIntent.getBroadcast(context, event.code, mute, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            )
        }
        return builder.build()
    }

    private fun createChannels(context: Context) {
        fun channel(id: String, name: Int, importance: Int = NotificationManager.IMPORTANCE_HIGH) =
            NotificationChannel(id, context.getString(name), importance).apply { enableVibration(true) }
        val event = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                channel(VOICE, R.string.channel_voice).apply { setSound(null, null) },
                channel(SOUND, R.string.channel_sound).apply {
                    setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), event)
                },
                channel(SECOND, R.string.channel_second).apply {
                    setSound(Uri.parse("android.resource://${context.packageName}/raw/chime"), event)
                },
                channel(GENERAL, R.string.channel_general, NotificationManager.IMPORTANCE_DEFAULT)
            )
        )
    }
}
