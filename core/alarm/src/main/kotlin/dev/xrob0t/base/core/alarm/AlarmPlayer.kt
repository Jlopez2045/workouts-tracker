package dev.xrob0t.base.core.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.content.getSystemService
import androidx.core.net.toUri

/**
 * The sound and the buzz of a rest alarm, both on a loop until [stop].
 *
 * Routed through the **alarm** attributes, so it plays at the alarm volume, over
 * music and headphones, and through the ringer switch: a rest alarm that stays
 * silent because the phone is on vibrate — which is most phones in a gym — would
 * be the bug, not the courtesy.
 *
 * Takes transient audio focus, as the phone's own alarm clock does: music pauses
 * while it rings and comes back on Stop, rather than playing over it in the
 * headphones of someone who most needs to hear it.
 *
 * [MediaPlayer] rather than `Ringtone`: a `Ringtone` ignores attributes set after
 * it is built on recent platforms, so it came out on the notification stream, and
 * it cannot fall through to another tone when the chosen one will not open.
 */
internal class AlarmPlayer(private val context: Context) {
    private var player: MediaPlayer? = null
    private val vibrator: Vibrator? = context.getSystemService()
    private val audio: AudioManager? = context.getSystemService()

    /** Whether the sound is audible right now. */
    val isSounding: Boolean get() = runCatching { player?.isPlaying }.getOrNull() == true

    /**
     * A tone that will not play must never leave a rest silent: each candidate is
     * tried in turn, and the buzz starts whatever the sound does.
     */
    fun start(tone: AlarmTone) {
        stop()
        audio?.requestAudioFocus(ALARM_FOCUS)
        player = candidates(tone).firstNotNullOfOrNull(::looping)
        vibrator?.vibrateAsAlarm(VibrationEffect.createWaveform(BUZZ, BUZZ_REPEAT_FROM))
    }

    fun stop() {
        runCatching { player?.release() }
        player = null
        vibrator?.cancel()
        audio?.abandonAudioFocusRequest(ALARM_FOCUS)
    }

    /** The chosen tone first, then the phone's own tones as safety nets. */
    private fun candidates(tone: AlarmTone): Sequence<Uri> =
        sequenceOf((tone as? AlarmTone.Picked)?.uri?.toUri()).filterNotNull() +
            FALLBACK_TYPES.asSequence().mapNotNull(context::actualDefaultUri)

    /**
     * Starts one tone on a loop, or gives back null so the next is tried.
     *
     * Falling through on *playback* failure and not merely on a missing setting is
     * the point: a tone can name a file that has since been deleted, or one this app
     * may not read, and only opening it says so.
     */
    private fun looping(uri: Uri): MediaPlayer? {
        val candidate = MediaPlayer()

        return runCatching {
            candidate.apply {
                setAudioAttributes(ALARM_AUDIO)
                setDataSource(context, uri)
                isLooping = true
                prepare()
                start()
            }
        }.getOrElse {
            runCatching { candidate.release() }
            null
        }
    }

    private fun Vibrator.vibrateAsAlarm(effect: VibrationEffect) = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION") // The only form below API 33 that marks the buzz as an alarm.
            vibrate(effect, ALARM_AUDIO)
        }
    }

    private companion object {
        val ALARM_AUDIO: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val ALARM_FOCUS: AudioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(ALARM_AUDIO)
            .build()

        /** Alarm first because it is the sound an alarm should make; the rest only stand in for it. */
        val FALLBACK_TYPES = listOf(
            RingtoneManager.TYPE_ALARM,
            RingtoneManager.TYPE_RINGTONE,
            RingtoneManager.TYPE_NOTIFICATION,
        )

        /** Off, on, off in milliseconds: a pulse that reads as an alarm and not as a call. */
        val BUZZ = longArrayOf(0L, 800L, 400L)
        const val BUZZ_REPEAT_FROM = 0
    }
}
