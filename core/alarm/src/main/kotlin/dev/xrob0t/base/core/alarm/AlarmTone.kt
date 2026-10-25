package dev.xrob0t.base.core.alarm

import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.edit
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.xrob0t.base.core.alarm.di.AlarmIoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** The sound a rest alarm makes. */
sealed interface AlarmTone {
    /** The phone's own alarm sound, followed when it changes. */
    data object DeviceAlarm : AlarmTone

    /** A sound the user picked, as the content URI the system picker handed back. */
    data class Picked(val uri: String) : AlarmTone {
        init {
            require(uri.isNotBlank()) { "A picked tone needs a URI." }
        }
    }
}

/** Which [AlarmTone] the user chose, and what it is called. */
interface AlarmTones {
    val tone: StateFlow<AlarmTone>

    fun choose(tone: AlarmTone)

    /** The name of the sound that would actually play; null when the phone will not say. */
    suspend fun titleOf(tone: AlarmTone): String?
}

/**
 * [AlarmTones] in `SharedPreferences`, kept out of the training database for the
 * reason `CalorieTarget` is: a restored backup must not change how this phone rings.
 */
internal class PreferencesAlarmTones @Inject constructor(
    @ApplicationContext private val context: Context,
    @AlarmIoDispatcher private val io: CoroutineDispatcher,
) : AlarmTones {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val _tone = MutableStateFlow(prefs.getString(KEY, null)?.takeIf(String::isNotBlank).toTone())

    override val tone: StateFlow<AlarmTone> = _tone.asStateFlow()

    override fun choose(tone: AlarmTone) {
        prefs.edit {
            when (tone) {
                AlarmTone.DeviceAlarm -> remove(KEY)
                is AlarmTone.Picked -> putString(KEY, tone.uri)
            }
        }
        _tone.value = tone
    }

    /**
     * Read from the media store rather than through `Ringtone.getTitle`, which
     * builds and prepares a player just to answer with a name.
     */
    override suspend fun titleOf(tone: AlarmTone): String? = withContext(io) {
        val uri = when (tone) {
            AlarmTone.DeviceAlarm -> context.actualDefaultUri(RingtoneManager.TYPE_ALARM)
            is AlarmTone.Picked -> tone.uri.toUri()
        }
        uri?.let(::mediaTitle)
    }

    private fun mediaTitle(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.TITLE), null, null, null)
            ?.use { cursor -> cursor.takeIf { it.moveToFirst() }?.getString(0) }
    }.getOrNull()

    private fun String?.toTone(): AlarmTone = this?.let(AlarmTone::Picked) ?: AlarmTone.DeviceAlarm

    private companion object {
        const val FILE = "rest_alarm"
        const val KEY = "tone"
    }
}

/** What the system ringtone picker is handed as the current choice. */
internal fun AlarmTone.toUri(): Uri = when (this) {
    AlarmTone.DeviceAlarm -> Settings.System.DEFAULT_ALARM_ALERT_URI
    is AlarmTone.Picked -> uri.toUri()
}

/** The picker answers "Default" with the settings pointer, which is the phone's own alarm. */
internal fun Uri.toAlarmTone(): AlarmTone =
    if (this == Settings.System.DEFAULT_ALARM_ALERT_URI) AlarmTone.DeviceAlarm else AlarmTone.Picked(toString())

/**
 * The tone the phone actually has for this type, or null when it has none.
 *
 * Deliberately not `RingtoneManager.getDefaultUri`, which answers with a constant
 * `content://settings/...` pointer for every type and so is never null — it cannot
 * say "this phone has no alarm sound", only hand back a URI that then fails to open.
 */
internal fun Context.actualDefaultUri(type: Int): Uri? =
    runCatching { RingtoneManager.getActualDefaultRingtoneUri(this, type) }.getOrNull()
