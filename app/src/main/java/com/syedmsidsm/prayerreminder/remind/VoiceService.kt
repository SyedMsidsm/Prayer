package com.syedmsidsm.prayerreminder.remind

import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import com.syedmsidsm.prayerreminder.SaffApp
import com.syedmsidsm.prayerreminder.core.Event
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

private const val ACTION_STOP = "com.syedmsidsm.prayerreminder.STOP"

/** Plays one reminder's sounds; its notification is the reminder itself. Later reminders wait their turn. */
class VoiceService : Service() {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val queue = Mutex()
    private var waiting = 0
    private var shown: Event? = null

    // Pressing a volume key silences the reminder.
    private val volumeKeys = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = finish()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ContextCompat.registerReceiver(
            this, volumeKeys, IntentFilter("android.media.VOLUME_CHANGED_ACTION"), ContextCompat.RECEIVER_EXPORTED
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val event = intent?.event()
        if (event == null) {
            finish()
            return START_NOT_STICKY
        }
        shown?.let(::release)
        shown = event
        startForeground(event.code, Notifications.build(this, event, Notifications.VOICE, playing = true))
        Notifications.clearEarlier(this, event.code)

        val voice = (application as SaffApp).store.state.value.settings.voice
        waiting++
        scope.launch {
            queue.withLock { play(clips(event, voice)) }
            if (--waiting == 0) finish()
        }
        return START_NOT_STICKY
    }

    /** Leaves [event]'s notification on screen without its "playing" line and Stop button. */
    private fun release(event: Event) {
        stopForeground(STOP_FOREGROUND_DETACH)
        Notifications.post(this, event.code, Notifications.build(this, event, Notifications.VOICE))
    }

    private fun finish() {
        scope.coroutineContext.cancelChildren()
        waiting = 0
        shown?.let(::release)
        shown = null
        stopSelf()
    }

    private suspend fun play(clips: List<Clip>) {
        val audio = getSystemService(AudioManager::class.java)
        val usage = if (audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) AudioAttributes.USAGE_MEDIA
        else AudioAttributes.USAGE_ALARM
        val attributes = AudioAttributes.Builder().setUsage(usage).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes).build()
        audio.requestAudioFocus(focus)
        try {
            // A full azan is under five minutes; anything longer is a stuck player.
            withTimeoutOrNull(5 * 60_000L) {
                for (clip in clips) {
                    playFile(clip.path, attributes)
                    delay(clip.pause)
                }
            }
        } finally {
            audio.abandonAudioFocusRequest(focus)
        }
    }

    private suspend fun playFile(path: String, attributes: AudioAttributes) {
        val player = MediaPlayer()
        try {
            player.setAudioAttributes(attributes)
            assets.openFd(path).use { player.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            player.prepare()
            suspendCancellableCoroutine<Unit> { done ->
                player.setOnCompletionListener { done.resume(Unit) }
                player.setOnErrorListener { _, _, _ -> done.resume(Unit); true }
                player.start()
            }
        } catch (e: java.io.IOException) {
            Log.e("VoiceService", "Cannot play $path", e)
        } finally {
            player.release()
        }
    }

    override fun onDestroy() {
        unregisterReceiver(volumeKeys)
        scope.coroutineContext.cancelChildren()
        super.onDestroy()
    }

    companion object {
        /** False when the phone refuses to start it (no exact alarm): the caller posts a normal notification. */
        fun start(context: Context, event: Event): Boolean = runCatching {
            ContextCompat.startForegroundService(context, Intent(context, VoiceService::class.java).putEvent(event))
        }.isSuccess

        fun stop(context: Context) {
            runCatching { context.startService(Intent(context, VoiceService::class.java).setAction(ACTION_STOP)) }
        }

        fun stopIntent(context: Context): PendingIntent = PendingIntent.getService(
            context, 0, Intent(context, VoiceService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
        )
    }
}
