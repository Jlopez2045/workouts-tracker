package dev.xrob0t.base.feature.session

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * The sound a rest makes when it reaches its planned length.
 *
 * One of the device's own tones rather than a bundled asset: it is already a
 * sound the user recognises, and it costs the APK nothing.
 *
 * Routed through the **alarm** attributes so it is audible over music — a rest
 * cue you cannot hear under your headphones is not a cue. That also means it
 * plays at the alarm volume and, like any alarm, is not silenced by the ringer
 * switch; a rest that ends silently because the phone is on vibrate would be
 * the bug, not the courtesy.
 *
 * Played through [MediaPlayer] rather than `RingtoneManager.getRingtone`. A
 * `Ringtone` has to be held for the whole of its playback or it stops when the
 * collector runs, and the attributes it is given after construction are ignored
 * on recent platforms — so the cue either fell silent or came out on the
 * notification stream, inaudible under headphones. The player here is owned by
 * the composition and released with it.
 */
@Composable
internal fun rememberRestChime(): () -> Unit {
    val context = LocalContext.current
    val player = remember(context) { RestChimePlayer(context) }

    DisposableEffect(player) {
        onDispose(player::release)
    }

    return player::play
}

internal class RestChimePlayer(private val context: Context) {
    private var player: MediaPlayer? = null

    /** Whether a cue is audible right now. */
    val isSounding: Boolean get() = runCatching { player?.isPlaying }.getOrNull() == true

    /**
     * A missing tone must never take down a workout: the timer is the feature,
     * the sound is the courtesy. Each cue gets a fresh player so a second one
     * arriving mid-playback restarts cleanly rather than being dropped.
     */
    fun play() {
        release()
        player = CUE_TYPES.firstNotNullOfOrNull(::playing)
    }

    fun release() {
        runCatching { player?.release() }
        player = null
    }

    /**
     * Starts one tone type, or gives back null so the next is tried.
     *
     * Falling through on *playback* failure and not merely on a missing setting
     * is the point: a tone can be set to a file that has since been deleted, and
     * only opening it says so.
     */
    private fun playing(type: Int): MediaPlayer? {
        val uri = actualCueUri(type) ?: return null
        val candidate = MediaPlayer()

        return runCatching {
            candidate.apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                setDataSource(context, uri)
                setOnCompletionListener(MediaPlayer::release)
                setOnErrorListener { failed, _, _ ->
                    failed.release()
                    true
                }
                prepare()
                start()
            }
        }.getOrElse {
            runCatching { candidate.release() }
            null
        }
    }

    /**
     * The tone the device actually has for this type, or null when it has none.
     *
     * Deliberately not `RingtoneManager.getDefaultUri`, which answers with a
     * constant `content://settings/...` pointer for every type and so is never
     * null — it cannot say "this device has no notification sound", it can only
     * hand back a URI that then fails to open. Silencing notifications is an
     * ordinary thing to do, and it used to silence the rest timer for good.
     */
    private fun actualCueUri(type: Int): Uri? =
        runCatching { RingtoneManager.getActualDefaultRingtoneUri(context, type) }.getOrNull()

    private companion object {
        /** Notification first because it is the tone a cue should sound like; the rest are safety nets. */
        val CUE_TYPES = listOf(
            RingtoneManager.TYPE_NOTIFICATION,
            RingtoneManager.TYPE_ALARM,
            RingtoneManager.TYPE_RINGTONE,
        )
    }
}
