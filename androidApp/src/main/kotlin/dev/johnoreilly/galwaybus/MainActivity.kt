package dev.johnoreilly.galwaybus

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.tooling.preview.Preview
import dev.johnoreilly.galwaybus.account.FirebaseAccounts
import dev.johnoreilly.galwaybus.agent.AskGalwayBusAction
import dev.johnoreilly.galwaybus.agent.GalwayBusAgentViewModel
import dev.johnoreilly.galwaybus.diagnostics.FirebaseDiagnostics
import dev.johnoreilly.galwaybus.location.LocationController
import dev.johnoreilly.galwaybus.scan.CameraController
import kotlinx.coroutines.CompletableDeferred

class MainActivity : ComponentActivity() {

    private val agentViewModel: GalwayBusAgentViewModel by viewModels()

    // A stop an assistant asked to open (the openStop AppFunction's intent), until the app shows it.
    private var stopToOpen by mutableStateOf<String?>(null)

    // Set when opened from a followed bus's notification, until the app shows that bus.
    private var openBusAlert by mutableStateOf(false)

    // Bridges the one-shot permission dialog (an Activity concern) to the shared LocationProvider's
    // suspend request. Only one request is ever in flight at a time.
    private var pendingPermission: CompletableDeferred<Boolean>? = null
    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            pendingPermission?.complete(result.values.any { it })
            pendingPermission = null
        }

    // Same bridge for the CAMERA permission requested by the shared stop scanner.
    private var pendingCameraPermission: CompletableDeferred<Boolean>? = null
    private val cameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            pendingCameraPermission?.complete(granted)
            pendingCameraPermission = null
        }

    // And for the notification permission, asked for when a bus alert is first set.
    private var pendingNotificationPermission: CompletableDeferred<Boolean>? = null
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            pendingNotificationPermission?.complete(granted)
            pendingNotificationPermission = null
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The top bar is dark in both themes, so the clock and battery are always light. By default they
        // follow the system theme, which made them black on maroon.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        GalwayBusPrefs.appContext = applicationContext

        LocationController.appContext = applicationContext
        LocationController.permissionRequester = {
            val deferred = CompletableDeferred<Boolean>()
            pendingPermission = deferred
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
            deferred.await()
        }

        CameraController.permissionRequester = {
            val deferred = CompletableDeferred<Boolean>()
            pendingCameraPermission = deferred
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            deferred.await()
        }

        AndroidBusAlerts.appContext = applicationContext
        AndroidBusAlerts.permissionRequester = {
            val deferred = CompletableDeferred<Boolean>()
            pendingNotificationPermission = deferred
            if (Build.VERSION.SDK_INT >= 33) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            else deferred.complete(true)
            deferred.await()
        }

        // Only a fresh launch: after rotation the stop's sheet is already showing, or was closed.
        if (savedInstanceState == null) {
            stopToOpen = OpenStopIntent.stopRef(intent)
            openBusAlert = OpenBusAlertIntent.matches(intent)
        }

        val accounts = FirebaseAccounts.get(this)
        val diagnostics = FirebaseDiagnostics.get(this)
        setContent {
            App(
                extraActions = { AskGalwayBusAction(agentViewModel) },
                stopToOpen = stopToOpen,
                onStopOpened = { stopToOpen = null },
                busAlerts = AndroidBusAlerts,
                openBusAlert = openBusAlert,
                onBusAlertOpened = { openBusAlert = false },
                accounts = accounts,
                diagnostics = diagnostics,
            )
        }
    }

    // The app was already running: the openStop intent is single-top, so it arrives here.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        OpenStopIntent.stopRef(intent)?.let { stopToOpen = it }
        if (OpenBusAlertIntent.matches(intent)) openBusAlert = true
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
