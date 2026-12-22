package dev.johnoreilly.galwaybus

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Bus alerts on Android, followed by [BusAlertService]. */
object AndroidBusAlerts : BusAlerts {
    @SuppressLint("StaticFieldLeak") // the application context
    lateinit var appContext: Context

    /** Shows the notification permission dialog; set by the activity. */
    var permissionRequester: (suspend () -> Boolean)? = null

    private val _current = MutableStateFlow<BusAlert?>(null)
    override val current = _current.asStateFlow()

    override suspend fun start(alert: BusAlert): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionRequester?.invoke()
        }
        if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) return false
        _current.value = alert
        return try {
            ContextCompat.startForegroundService(appContext, BusAlertService.intent(appContext, alert))
            true
        } catch (e: IllegalStateException) {
            // The system refused, e.g. the app left the screen while the permission dialog was up.
            Log.w(TAG, "Couldn't start following the bus", e)
            _current.value = null
            false
        }
    }

    // The service sees this and stops itself. Stopping it from here could land between its start
    // being asked for and it going to the foreground, which the system punishes with a crash.
    override fun stop() {
        _current.value = null
    }

    /** Takes up [alert] again after the system killed and restarted the app. */
    internal fun resume(alert: BusAlert) {
        _current.compareAndSet(null, alert)
    }

    internal fun finished(alert: BusAlert) {
        _current.compareAndSet(alert, null)
    }

    internal const val TAG = "BusAlerts"
}

/**
 * Follows one bus with the app closed or the phone locked: a running countdown, then a sounding
 * notification when it's as close as was asked for. Ends by itself when the bus has been.
 */
class BusAlertService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val repository by lazy { GalwayBusRepository() }
    private val notifications by lazy { NotificationManagerCompat.from(this) }
    private var following: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) AndroidBusAlerts.stop()
        // Redelivered: the process was killed (an update to Google Play services does that to every
        // app using it, even one in the foreground) and this is a new one that knows nothing yet.
        if (flags and START_FLAG_REDELIVERY != 0) {
            applySavedLanguage(this)
            intent?.getStringExtra(EXTRA_ALERT)?.let(BusAlert::decode)?.let(AndroidBusAlerts::resume)
        }
        val alert = AndroidBusAlerts.current.value
        // Always goes to the foreground, even with nothing to follow: the system requires it of a
        // service started this way. The wording is filled in as soon as following starts.
        createChannels("Bus countdown", "Bus alerts")
        ServiceCompat.startForeground(
            this, COUNTDOWN_ID,
            countdown(BusAlertText(alert?.departure?.timetable_id.orEmpty(), alert?.stopName.orEmpty(), ""), null, 0),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        )
        if (following == null) following = scope.launch {
            val (countdownName, alertsName) = busAlertChannelNames()
            createChannels(countdownName, alertsName)
            AndroidBusAlerts.current.collectLatest { current ->
                if (current != null) {
                    follow(current)
                    AndroidBusAlerts.finished(current)
                } else {
                    ServiceCompat.stopForeground(this@BusAlertService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
        return START_REDELIVER_INTENT
    }

    private suspend fun follow(alert: BusAlert) {
        keepAwake()
        // Still showing after a restart means it has already sounded for this alert.
        val alerted = notifications.activeNotifications.any {
            it.id == ALERT_ID && it.notification.extras.getString(EXTRA_SOUNDED) == alert.soundedKey
        }
        if (!alerted) notifications.cancel(ALERT_ID)
        val startMs = System.currentTimeMillis()
        val totalMinutes = BusAlertState(alert, updatedMs = startMs).minutesAway(startMs)?.coerceAtLeast(1) ?: 1
        val stopLabel = stopNotifyingLabel()
        var state = BusAlertState(alert, updatedMs = startMs, alerted = alerted)
        var polledMs = 0L
        var shown: BusAlertText? = null
        while (true) {
            // Less often while it's far off: nobody is leaving for it yet.
            val pollEvery = if ((state.minutesAway(System.currentTimeMillis()) ?: 0) > 15) 60_000L else 30_000L
            if (System.currentTimeMillis() - polledMs >= pollEvery) {
                val times = departures(alert.stopRef)
                polledMs = System.currentTimeMillis()
                state = state.after(times, polledMs)
            }
            val nowMs = System.currentTimeMillis()
            if (state.hasLeft(nowMs)) return
            if (state.isLost(nowMs)) {
                sound(state.lostText(), alert)
                return
            }
            val text = state.countdownText(nowMs)
            if (text != shown) {
                val gone = totalMinutes - (state.minutesAway(nowMs) ?: totalMinutes)
                show(COUNTDOWN_ID, countdown(text, stopLabel, gone.coerceIn(0, totalMinutes), totalMinutes))
                shown = text
            }
            if (state.shouldAlert(nowMs)) {
                sound(state.alertText(nowMs), alert)
                state = state.copy(alerted = true)
            }
            delay(TICK_MS)
        }
    }

    private suspend fun departures(stopRef: String) = try {
        withContext(Dispatchers.IO) { repository.getStopDeparturesWithLive(stopRef).times }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(AndroidBusAlerts.TAG, "Departures fetch failed: ${e.message}")
        null
    }

    /** Without this the phone sleeps between updates and the alert comes late. Bounded, in case. */
    @SuppressLint("WakelockTimeout")
    private fun keepAwake() {
        val lock = wakeLock ?: getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "galwaybus:alert")
            .apply { setReferenceCounted(false) }
            .also { wakeLock = it }
        lock.acquire(MAX_AWAKE_MS)
    }

    private fun createChannels(countdownName: String, alertsName: String) {
        notifications.createNotificationChannelsCompat(listOf(
            // Makes no sound, but isn't a "silent" (low importance) channel: the lock screen leaves
            // those out, and it's where a countdown is most use.
            NotificationChannelCompat.Builder(COUNTDOWN_CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(countdownName).setSound(null, null).setVibrationEnabled(false).setShowBadge(false).build(),
            NotificationChannelCompat.Builder(ALERT_CHANNEL, NotificationManagerCompat.IMPORTANCE_HIGH)
                .setName(alertsName).setVibrationEnabled(true).build()
        ))
    }

    /** On Android 16+ this is a Live Update: on the lock screen, and a chip in the status bar. */
    private fun countdown(text: BusAlertText, stopLabel: String?, progress: Int, total: Int = 1): Notification =
        base(COUNTDOWN_CHANNEL, text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setRequestPromotedOngoing(true)
            .setShortCriticalText(text.short.ifEmpty { null })
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setStyle(
                NotificationCompat.ProgressStyle()
                    .addProgressSegment(NotificationCompat.ProgressStyle.Segment(total))
                    .setProgress(progress)
            )
            // From Android 14 this can be swiped away, which means the same as Stop.
            .setDeleteIntent(stopIntent())
            .apply { if (stopLabel != null) addAction(0, stopLabel, stopIntent()) }
            .build()

    // With the lead time: after the 5 minute alert you can still set a 2 minute one for the same bus.
    private val BusAlert.soundedKey get() = "${departure.tripId}/$leadMinutes"

    private fun sound(text: BusAlertText, alert: BusAlert) = show(
        ALERT_ID,
        base(ALERT_CHANNEL, text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .addExtras(Bundle().apply { putString(EXTRA_SOUNDED, alert.soundedKey) })
            .setTimeoutAfter(ALERT_SHOWN_MS)
            .build()
    )

    private fun base(channel: String, text: BusAlertText) = NotificationCompat.Builder(this, channel)
        .setSmallIcon(R.drawable.ic_notification_bus)
        .setContentTitle(text.title)
        .setContentText(text.body)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setContentIntent(
            PendingIntent.getActivity(this, 0, OpenBusAlertIntent.create(this), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        )

    private fun stopIntent() = PendingIntent.getService(
        this, 0, Intent(this, BusAlertService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
    )

    @SuppressLint("MissingPermission") // checked before starting; if revoked since, this does nothing
    private fun show(id: Int, notification: Notification) = notifications.notify(id, notification)

    // Android 15+ limits how long this type of service may run in a day. Not stopping is a crash.
    override fun onTimeout(startId: Int, fgsType: Int) {
        AndroidBusAlerts.stop()
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    companion object {
        fun intent(context: Context, alert: BusAlert): Intent =
            Intent(context, BusAlertService::class.java).putExtra(EXTRA_ALERT, alert.encode())

        private const val EXTRA_ALERT = "alert"
        private const val EXTRA_SOUNDED = "dev.johnoreilly.galwaybus.sounded"
        private const val ACTION_STOP = "dev.johnoreilly.galwaybus.action.STOP_BUS_ALERT"
        private const val COUNTDOWN_CHANNEL = "bus_countdown"
        private const val ALERT_CHANNEL = "bus_alerts"
        private const val COUNTDOWN_ID = 1
        private const val ALERT_ID = 2
        private const val TICK_MS = 10_000L
        private const val MAX_AWAKE_MS = 2 * 60 * 60_000L
        private const val ALERT_SHOWN_MS = 10 * 60_000L
    }
}

/** Opens the bus being followed, from its notification. */
object OpenBusAlertIntent {
    private const val ACTION = "dev.johnoreilly.galwaybus.action.OPEN_BUS_ALERT"

    fun create(context: Context): Intent = Intent(context, MainActivity::class.java)
        .setAction(ACTION)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    fun matches(intent: Intent?): Boolean = intent?.action == ACTION
}
