package dev.johnoreilly.galwaybus

internal const val PRIVACY_POLICY_URL = "https://johnoreilly.dev/privacy_galwaybus.html"

/** "1" or "0" once the user has chosen; absent until then, which counts as no. */
internal const val SHARE_CRASHES_PREF_KEY = "share_crash_reports"
internal const val SHARE_USAGE_PREF_KEY = "share_usage"

/**
 * Crash reports and usage statistics. Implemented per platform and handed to [App]; the user is asked
 * only where there is one. Nothing may be sent until they agree, and each can be refused on its own.
 *
 * Never pass anything that says who someone is or where they go: no stops, routes or accounts.
 */
interface Diagnostics {
    fun setCrashReports(enabled: Boolean)

    fun setUsage(enabled: Boolean)

    /** A failure the app survived. */
    fun recordError(error: Throwable)

    fun screenShown(name: String)

    fun signedIn()
}
