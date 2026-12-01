package app.pillion.ride.ride

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import app.pillion.console.protocol.ConsoleEvent
import app.pillion.console.protocol.Flavor
import app.pillion.console.protocol.HeroProtocol
import app.pillion.console.protocol.HeroProtocol.CallState
import app.pillion.ride.nav.PillionListener

/**
 * Calls, handlebar buttons, missed calls, SMS count, phone battery and music (protocol/calls.md,
 * notifications.md, music.md). Main thread only.
 */
@SuppressLint("MissingPermission")
class Phone(private val app: Context, private val ride: Ride) {

    private val main = Handler(Looper.getMainLooper())
    private val audio = app.getSystemService(AudioManager::class.java)
    private val telecom = app.getSystemService(TelecomManager::class.java)
    private val telephony = app.getSystemService(TelephonyManager::class.java)

    // ---------------------------------------------------------------- call state

    private var ringing = false
    private var inCall = false
    private var answered = false
    private var callStartedAt = 0L
    private var number: String? = null
    private var missed = 0

    /** Caller name from the dialer's incoming-call notification (PillionListener). */
    var callerFromNotification: String? = null

    private val callTick = object : Runnable {
        override fun run() {
            val rich = ride.flavor.isRich
            when {
                ringing && ride.alerts.callerName -> ride.send(HeroProtocol.incomingCall(caller(), number, ride.flavor), "call")
                inCall && rich -> {
                    val seconds = ((SystemClock.elapsedRealtime() - callStartedAt) / 1000).toInt()
                    ride.send(HeroProtocol.callScreen(caller(), CallState.ACTIVE, seconds, callVolumePercent()), "call")
                }
                else -> return
            }
            main.postDelayed(this, CALL_REPEAT_MS)
        }
    }

    private val callReceiver = receiver { intent ->
        @Suppress("DEPRECATION")
        val incoming = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
        if (!incoming.isNullOrBlank()) number = incoming
        when (intent.getStringExtra(TelephonyManager.EXTRA_STATE)) {
            TelephonyManager.EXTRA_STATE_RINGING -> onRinging()
            TelephonyManager.EXTRA_STATE_OFFHOOK -> onOffHook()
            TelephonyManager.EXTRA_STATE_IDLE -> onIdle()
        }
    }

    private fun onRinging() {
        if (ringing) return
        ringing = true
        answered = false
        restartTick()
    }

    private fun onOffHook() {
        if (ringing) answered = true
        ringing = false
        if (!inCall) callStartedAt = SystemClock.elapsedRealtime()
        inCall = true
        restartTick()
    }

    private fun onIdle() {
        val wasMissed = ringing && !answered
        ringing = false
        inCall = false
        main.removeCallbacks(callTick)
        if (ride.flavor.isRich) ride.send(HeroProtocol.callScreen("", CallState.IDLE), "call")
        if (wasMissed) {
            missed++
            main.postDelayed({ ride.sendMissed(missed) }, MISSED_DELAY_MS)
        }
        number = null
        callerFromNotification = null
    }

    private fun restartTick() {
        main.removeCallbacks(callTick)
        main.post(callTick)
    }

    /** Name from the dialer's notification, else a contact lookup, else the number. */
    private fun caller(): String {
        callerFromNotification?.takeIf { it.isNotBlank() }?.let { return it }
        val n = number ?: return CALL_FALLBACK
        return lookup(n) ?: n
    }

    private fun lookup(number: String): String? {
        if (!granted(Manifest.permission.READ_CONTACTS)) return null
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        return runCatching {
            app.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull()
    }

    fun clearMissed() {
        missed = 0
    }

    // ---------------------------------------------------------------- handlebar

    fun onConsoleEvent(event: ConsoleEvent) {
        when (event) {
            ConsoleEvent.AnswerCall -> if (ringing && ride.alerts.answerFromBike && granted(Manifest.permission.ANSWER_PHONE_CALLS)) {
                @Suppress("DEPRECATION")
                runCatching { telecom.acceptRingingCall() }
            }
            ConsoleEvent.EndCall -> if ((ringing || inCall) && ride.alerts.answerFromBike &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && granted(Manifest.permission.ANSWER_PHONE_CALLS)
            ) {
                @Suppress("DEPRECATION")
                runCatching { telecom.endCall() }
            }
            ConsoleEvent.CallVolumeUp -> adjust(AudioManager.STREAM_VOICE_CALL, AudioManager.ADJUST_RAISE)
            ConsoleEvent.CallVolumeDown -> adjust(AudioManager.STREAM_VOICE_CALL, AudioManager.ADJUST_LOWER)
            ConsoleEvent.MuteToggle -> {
                if (audio.isMusicActive) {
                    adjust(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE)
                } else {
                    audio.isMicrophoneMute = !audio.isMicrophoneMute
                }
                sendMusic()
            }
            ConsoleEvent.PlayPause -> mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            ConsoleEvent.NextTrack -> mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            ConsoleEvent.PrevTrack -> mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            ConsoleEvent.MediaVolumeUp -> { adjust(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE); sendMusic() }
            ConsoleEvent.MediaVolumeDown -> { adjust(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER); sendMusic() }
            ConsoleEvent.Ready, is ConsoleEvent.Unknown -> Unit
        }
    }

    private fun adjust(stream: Int, direction: Int) = runCatching { audio.adjustStreamVolume(stream, direction, 0) }

    private fun mediaKey(code: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun callVolumePercent() = percent(AudioManager.STREAM_VOICE_CALL)
    private fun musicVolumePercent() = percent(AudioManager.STREAM_MUSIC)
    private fun percent(stream: Int): Int {
        val max = audio.getStreamMaxVolume(stream).coerceAtLeast(1)
        return audio.getStreamVolume(stream) * 100 / max
    }

    // ---------------------------------------------------------------- SMS count, battery

    private var smsCount = 0

    /** Unread SMS notifications from the default SMS app (PillionListener). Count only. */
    fun onSmsCount(count: Int) {
        if (count == smsCount) return
        smsCount = count
        if (ride.alerts.smsCount) ride.send(HeroProtocol.smsCount(count))
    }

    private var batteryPercent = -1
    private var batteryKey = -1

    private val batteryReceiver = receiver { intent ->
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        if (level < 0) return@receiver
        batteryPercent = level * 100 / scale
        // Send when what the console shows would change: low/normal, or the 0–4 level.
        val key = if (ride.flavor == Flavor.NAVIGATION) (if (batteryPercent <= 20) 0 else 1) else HeroProtocol.batteryLevel(batteryPercent)
        if (key != batteryKey) {
            batteryKey = key
            sendBattery()
        }
    }

    private fun sendBattery() {
        if (!ride.alerts.battery || batteryPercent < 0) return
        val signal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) runCatching { telephony.signalStrength?.level }.getOrNull() ?: 4 else 4
        ride.send(HeroProtocol.battery(batteryPercent, ride.flavor, signal, null))
    }

    // ---------------------------------------------------------------- music (rich consoles)

    private var controller: MediaController? = null
    private val sessions = app.getSystemService(MediaSessionManager::class.java)
    private val listenerComponent = ComponentName(app, PillionListener::class.java)

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = sendMusic()
        override fun onPlaybackStateChanged(state: PlaybackState?) = sendMusic()
        override fun onSessionDestroyed() {
            controller = null
            sendMusic(ended = true)
        }
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list -> follow(list?.firstOrNull()) }

    private fun follow(next: MediaController?) {
        if (next?.sessionToken == controller?.sessionToken) return
        controller?.unregisterCallback(controllerCallback)
        controller = next
        next?.registerCallback(controllerCallback, main)
        sendMusic()
    }

    private fun startMusic() {
        if (!musicOn()) return
        runCatching {
            sessions.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent, main)
            follow(sessions.getActiveSessions(listenerComponent).firstOrNull())
        } // fails until notification access is granted
    }

    private fun stopMusic() {
        runCatching { sessions.removeOnActiveSessionsChangedListener(sessionsListener) }
        controller?.unregisterCallback(controllerCallback)
        controller = null
    }

    private fun musicOn() = ride.flavor.isRich && ride.alerts.music

    private fun sendMusic(ended: Boolean = false) {
        if (!musicOn()) return
        val c = controller
        val meta = c?.metadata
        val state = c?.playbackState
        val duration = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0
        val progress = if (duration > 0 && state != null) (state.position * 100 / duration).toInt() else null
        ride.send(
            HeroProtocol.music(
                song = meta?.getString(MediaMetadata.METADATA_KEY_TITLE),
                artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM),
                playing = state?.state == PlaybackState.STATE_PLAYING,
                progress = progress,
                volumePercent = musicVolumePercent(),
                sessionEnded = ended,
            ),
            "music",
        )
    }

    // ---------------------------------------------------------------- lifecycle

    fun start() {
        register(app, callReceiver, IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED))
        register(app, batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        startMusic()
    }

    fun stop() {
        runCatching { app.unregisterReceiver(callReceiver) }
        runCatching { app.unregisterReceiver(batteryReceiver) }
        main.removeCallbacks(callTick)
        stopMusic()
    }

    /** The bike just connected: bring the console up to date. */
    fun onConnected() = main.post {
        batteryKey = -1
        sendBattery()
        if (missed > 0) ride.sendMissed(missed)
        if (smsCount > 0 && ride.alerts.smsCount) ride.send(HeroProtocol.smsCount(smsCount))
        stopMusic()
        startMusic()
    }

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(app, permission) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val CALL_REPEAT_MS = 1_000L
        const val MISSED_DELAY_MS = 1_000L
        const val CALL_FALLBACK = "Call"
    }
}
