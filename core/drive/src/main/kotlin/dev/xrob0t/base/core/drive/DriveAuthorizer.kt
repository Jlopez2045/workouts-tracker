package dev.xrob0t.base.core.drive

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** The outcome of asking Google for a Drive token. */
sealed interface DriveAccess {
    data class Granted(val token: DriveToken) : DriveAccess

    /**
     * The user has to approve first. The screen launches [pendingIntent] and
     * hands the result back to [DriveAuthorizer.resume].
     *
     * A `PendingIntent` rather than an `IntentSenderRequest`: the latter is an
     * `androidx.activity` type, and nothing in `:core:` should need the Activity
     * result APIs on its classpath just to describe what it wants.
     */
    data class ConsentRequired(val pendingIntent: PendingIntent) : DriveAccess

    data class Failed(val cause: Throwable) : DriveAccess
}

/**
 * Obtains OAuth tokens for the Drive app-data scope.
 *
 * `GoogleSignIn` — the API every tutorial still shows — is deprecated, and the
 * Credential Manager that replaced it issues *identity* tokens, not access
 * tokens for an arbitrary scope. `AuthorizationClient` is the one remaining
 * supported path from an Android app to a Drive token, which is why this
 * interface exists at all rather than the store simply asking for one.
 */
interface DriveAuthorizer {
    /**
     * Silent whenever the grant already stands, which is every time after the
     * first — Play services caches the grant against the device account and
     * mints a fresh access token as the old one expires. Nothing here stores a
     * token between calls, so there is no refresh logic to get wrong.
     */
    suspend fun authorize(): DriveAccess

    /** Reads the token out of whatever the consent activity returned. */
    fun resume(data: Intent?): DriveAccess
}

@Singleton
internal class GoogleDriveAuthorizer @Inject constructor(@ApplicationContext private val context: Context) :
    DriveAuthorizer {
    private val request = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(DRIVE_APPDATA_SCOPE)))
        .build()

    override suspend fun authorize(): DriveAccess = try {
        val result = Identity.getAuthorizationClient(context).authorize(request).await()
        val pendingIntent = result.pendingIntent

        when {
            // hasResolution() with a null pendingIntent would be a Play services
            // bug, but the type permits it, so it becomes a failure rather than
            // a crash.
            result.hasResolution() && pendingIntent != null -> DriveAccess.ConsentRequired(pendingIntent)

            result.hasResolution() -> DriveAccess.Failed(DriveException.NotAuthorized())

            else -> result.toAccess()
        }
    } catch (cancellation: CancellationException) {
        // The screen closed mid-request. Not a failure, and turning it into one
        // is the bug DataGuard was written to stop happening in the data layer.
        throw cancellation
    } catch (failure: Exception) {
        DriveAccess.Failed(failure)
    }

    override fun resume(data: Intent?): DriveAccess = try {
        Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data).toAccess()
    } catch (declined: ApiException) {
        // Backing out of the consent sheet arrives here rather than as a
        // cancelled Activity result. It is a decision, not a fault, so it must
        // not be reported as one.
        DriveAccess.Failed(DriveException.NotAuthorized(declined))
    }

    private fun AuthorizationResult.toAccess(): DriveAccess {
        val token = accessToken
        return if (token.isNullOrBlank()) {
            DriveAccess.Failed(DriveException.NotAuthorized())
        } else {
            DriveAccess.Granted(DriveToken(token))
        }
    }
}

/**
 * `Task` to `suspend`, by hand.
 *
 * `kotlinx-coroutines-play-services` exists and does exactly this, and it is a
 * whole dependency for the ten lines below. Cancellation is wired through so a
 * screen closing mid-consent does not leave the continuation parked forever.
 */
private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { value -> if (continuation.isActive) continuation.resume(value) }
    addOnFailureListener { failure -> if (continuation.isActive) continuation.resumeWithException(failure) }
    addOnCanceledListener { continuation.cancel() }
}

/**
 * The narrowest scope that does the job and — the part that decides whether this
 * feature is shippable at all — a **non-sensitive** one.
 *
 * Google's OAuth review only bites on sensitive and restricted scopes.
 * `drive.appdata` sits below that line, so this needs no app verification, no
 * privacy-policy review and no third-party security assessment. `drive` or
 * `drive.readonly` would have needed all three.
 */
private const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
