package dev.xrob0t.base.core.observability

import io.sentry.Breadcrumb
import io.sentry.Hint

/**
 * The last thing that runs before anything leaves the device.
 *
 * Narrow on purpose. `sendDefaultPii` is on, so the IP, the device name and the
 * installation id are all wanted and this must not quietly undo them — a
 * scrubber that fights the options it ships beside is how a setting ends up
 * meaning nothing.
 *
 * One thing is still cut: **the query string of URLs the user pasted**. An
 * exercise can carry a link to a form demo, the app fetches it to build a
 * preview, and the SDK's HTTP and file breadcrumbs record where it went. A share
 * link's query routinely carries an access token belonging to *someone else*,
 * and forwarding a third party's credential is a security bug rather than a
 * privacy setting. The host and path survive, and they are what a failed fetch
 * is debugged from.
 *
 * Breadcrumbs are the only hook, because they are the only place a URL actually
 * appears. A `beforeSend` twin used to sit here scrubbing `event.request`, and it
 * was dead weight: nothing populates that field without an HTTP integration, and
 * this app's one network call is a bare `HttpURLConnection`. Add it back with
 * OkHttp, not before.
 *
 * Kept as pure functions over the SDK's own types so the policy is unit-testable
 * without starting the SDK or a network.
 */
internal object TelemetryScrubber {
    /** Keys whose values are URLs in the breadcrumbs this app can produce. */
    private val URL_KEYS = setOf("url", "http.url", "path", "file.path")

    /**
     * @return null to drop the breadcrumb entirely — the contract Sentry's
     *   `beforeBreadcrumb` defines. Nothing is dropped today; every breadcrumb
     *   this app produces is worth keeping once its URLs are cut back.
     */
    fun scrubBreadcrumb(crumb: Breadcrumb, @Suppress("UNUSED_PARAMETER") hint: Hint): Breadcrumb {
        URL_KEYS.forEach { key ->
            val value = crumb.getData(key) as? String ?: return@forEach
            crumb.setData(key, redactUrl(value))
        }
        return crumb
    }

    /**
     * Keeps scheme, host and path; drops query and fragment.
     *
     * Deliberately string surgery rather than `URI` parsing: this runs on the
     * event path for every breadcrumb, and a malformed URL must come back
     * unchanged rather than throw inside the SDK's own callback.
     */
    fun redactUrl(url: String): String = url.substringBefore('?').substringBefore('#')
}
