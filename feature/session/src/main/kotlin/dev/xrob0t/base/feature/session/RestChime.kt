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
 * The device's own notification tone rather than a bundled asset: it is already
 * a sound the user recognises, already at a volume they chose, and it follows
 * silent mode without this code knowing anything about them.
 *
 * Routed through the **alarm** attributes so it is audible over music — a rest
 * cue you cannot hear under your headphones is not a cue.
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

private class RestChimePlayer(private val context: Context) {
    private var player: MediaPlayer? = null

    /**
     * A missing tone must never take down a workout: the timer is the feature,
     * the sound is the courtesy. Each cue gets a fresh player so a second one
     * arriving mid-playback restarts cleanly rather than being dropped.
     */
    fun play() {
        runCatching {
            val uri = defaultCueUri() ?: return
            release()
            player = MediaPlayer().apply {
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
        }
    }

    fun release() {
        runCatching { player?.release() }
        player = null
    }

    /**
     * Falls through the tone types rather than trusting one: a device with no
     * default notification sound is common, and a silent cue reads as a bug.
     */
    private fun defaultCueUri(): Uri? = CUE_TYPES.firstNotNullOfOrNull(RingtoneManager::getDefaultUri)

    private companion object {
        val CUE_TYPES = listOf(
            RingtoneManager.TYPE_NOTIFICATION,
            RingtoneManager.TYPE_ALARM,
            RingtoneManager.TYPE_RINGTONE,
        )
    }
}
