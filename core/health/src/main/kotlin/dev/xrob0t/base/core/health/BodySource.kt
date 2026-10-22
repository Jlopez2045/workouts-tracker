package dev.xrob0t.base.core.health

import androidx.activity.result.contract.ActivityResultContract
import androidx.health.connect.client.PermissionController
import dev.xrob0t.base.core.model.BodyDay
import dev.xrob0t.base.core.model.DataResult
import java.time.LocalDate
import java.time.ZoneId

/**
 * Body weight, energy intake and sleep, from whatever the user already logs them
 * in.
 *
 * An interface for the reason `DriveBackupStore` is one: Health Connect is the
 * source today, and the screens that draw the context strip should not have to
 * know it, nor need a device to be tested.
 */
interface BodySource {
    /** Whether there is anything to connect to on this device. */
    fun availability(): BodyAvailability

    /** What to ask for — the history permission only where the provider supports it. */
    suspend fun permissionsToRequest(): Set<String>

    /** True once any of the strip's read permissions is granted; [read] leaves out what was refused. */
    suspend fun isConnected(): Boolean

    /**
     * One [BodyDay] per date in `[from, until)` that has anything recorded, oldest
     * first. Days with nothing are absent rather than zero.
     */
    suspend fun read(from: LocalDate, until: LocalDate, zone: ZoneId): DataResult<List<BodyDay>>
}

enum class BodyAvailability {
    AVAILABLE,

    /** Installed, but too old to answer; the Play Store can update it. */
    NEEDS_UPDATE,

    UNAVAILABLE,
}

/**
 * The system's own permission sheet for [BodySource.permissionsToRequest].
 *
 * Lives here so `androidx.health.connect` is still named in exactly one module;
 * a screen launches the contract without knowing whose it is.
 */
fun bodyPermissionContract(): ActivityResultContract<Set<String>, Set<String>> =
    PermissionController.createRequestPermissionResultContract()
