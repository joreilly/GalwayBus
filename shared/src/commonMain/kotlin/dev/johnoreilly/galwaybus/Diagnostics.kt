package dev.johnoreilly.galwaybus

internal const val PRIVACY_POLICY_URL = "https://johnoreilly.dev/privacy_galwaybus.html"

/** "1" or "0" once the user has chosen; absent until then, which counts as no. */
internal const val SHARE_USAGE_PREF_KEY = "share_usage"

/**
 * Crash reports and usage statistics. Implemented per platform and handed to [App]. Crash reports are
 * always on; usage statistics may not be sent until the user agrees, and they are asked only where
 * there is an implementation.
 *
 * Never pass anything that says who someone is or where they go: no stops, routes or accounts.
 */
interface Diagnostics {
    fun setUsage(enabled: Boolean)

    /** A failure the app survived. */
    fun recordError(error: Throwable)

    fun screenShown(name: String)

    fun signedIn()
}
