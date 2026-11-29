package dev.johnoreilly.galwaybus

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * The intent that opens a stop's departures in [MainActivity], handed to assistants by the
 * openStop AppFunction as a PendingIntent.
 */
object OpenStopIntent {
    private const val ACTION = "dev.johnoreilly.galwaybus.action.OPEN_STOP"
    private const val EXTRA_STOP_REF = "stopRef"

    /**
     * Explicit, so whoever holds the PendingIntent can't redirect it. The stop is in the data as
     * well as the extra: PendingIntents that differ only in extras are the same one, and
     * FLAG_UPDATE_CURRENT would point every stop handed out earlier at the latest.
     */
    fun create(context: Context, stopRef: String): Intent =
        Intent(context, MainActivity::class.java)
            .setAction(ACTION)
            .setData(Uri.fromParts("galwaybus-stop", stopRef, null))
            .putExtra(EXTRA_STOP_REF, stopRef)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    /** The stop [intent] asks to open, or null if it's any other launch. */
    fun stopRef(intent: Intent?): String? =
        intent?.takeIf { it.action == ACTION }?.getStringExtra(EXTRA_STOP_REF)?.takeIf { it.isNotBlank() }
}
