package dev.johnoreilly.galwaybus.diagnostics

import android.content.Context
import androidx.core.os.bundleOf
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.analytics.FirebaseAnalytics.ConsentStatus
import com.google.firebase.analytics.FirebaseAnalytics.ConsentType
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dev.johnoreilly.galwaybus.Diagnostics

/** Crashlytics and Google Analytics. The manifest has both off, so they wait for the user's choice. */
class FirebaseDiagnostics private constructor(context: Context) : Diagnostics {
    private val crashlytics = FirebaseCrashlytics.getInstance()
    private val analytics = FirebaseAnalytics.getInstance(context)

    override fun setCrashReports(enabled: Boolean) {
        crashlytics.isCrashlyticsCollectionEnabled = enabled
        // Crashes are still written to the device while off, and would be sent if later turned on
        if (!enabled) crashlytics.deleteUnsentReports()
    }

    override fun setUsage(enabled: Boolean) {
        analytics.setConsent(
            mapOf(
                ConsentType.ANALYTICS_STORAGE to if (enabled) ConsentStatus.GRANTED else ConsentStatus.DENIED,
                ConsentType.AD_STORAGE to ConsentStatus.DENIED,
                ConsentType.AD_USER_DATA to ConsentStatus.DENIED,
                ConsentType.AD_PERSONALIZATION to ConsentStatus.DENIED
            )
        )
        analytics.setAnalyticsCollectionEnabled(enabled)
        if (!enabled) analytics.resetAnalyticsData()
    }

    /** Without its message, which for a failed request has the URL, and so the stop looked up. */
    override fun recordError(error: Throwable) =
        crashlytics.recordException(RuntimeException(error.javaClass.name).apply { stackTrace = error.stackTrace })

    override fun screenShown(name: String) =
        analytics.logEvent(FirebaseAnalytics.Event.SCREEN_VIEW, bundleOf(FirebaseAnalytics.Param.SCREEN_NAME to name))

    override fun signedIn() =
        analytics.logEvent(FirebaseAnalytics.Event.LOGIN, bundleOf(FirebaseAnalytics.Param.METHOD to "google"))

    companion object {
        /** Null when the app was built without google-services.json. */
        fun get(context: Context): Diagnostics? =
            if (FirebaseApp.getApps(context).isEmpty()) null else FirebaseDiagnostics(context.applicationContext)
    }
}
