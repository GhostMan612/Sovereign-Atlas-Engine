// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.sovereignatlas.atlas.android.services.AtlasTacticalService
import com.sovereignatlas.atlas.goto.GoToState
import com.sovereignatlas.atlas.heading.AndroidHeadingSource
import com.sovereignatlas.atlas.heading.HeadingService
import com.sovereignatlas.atlas.location.AndroidLocationSource
import com.sovereignatlas.atlas.location.LocationService
import com.sovereignatlas.atlas.map.AtlasMapScreen
import com.sovereignatlas.atlas.map.MapBehavior
import com.sovereignatlas.atlas.measure.MeasureState
import com.sovereignatlas.atlas.track.TrackRecorder
import com.sovereignatlas.atlas.ui.theme.AtlasTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.maplibre.android.MapLibre

/**
 * P2 (C1/C6): last-resort splash timeout (MainActivity's splashTimeout
 * runnable). Longer than the map-side 30s style-load watchdog so the map
 * path reports first when it can.
 */
private const val SPLASH_TIMEOUT_MS = 45_000L

final class MainActivity : ComponentActivity() {
    private val appServices get() = (application as AtlasApplication).services

    private val locationSource by lazy { AndroidLocationSource(this) }
    private val locationService by lazy { LocationService(locationSource) }
    private val recorder by lazy { TrackRecorder(locationService) }
    private val goTo by lazy { GoToState() }
    private val measure by lazy { MeasureState() }
    private val behavior by lazy { MapBehavior(locationService) }
    private val headingService by lazy {
        HeadingService(
            AndroidHeadingSource(
                this,
                declinationDeg = {
                    locationService.latestFixOrNull()?.position?.let { position ->
                        GeomagneticField(
                            position.latitude.toFloat(),
                            position.longitude.toFloat(),
                            0f,
                            System.currentTimeMillis(),
                        ).declination.toDouble()
                    } ?: 0.0
                },
            ),
        )
    }

    // No ViewModel in this host: splash hold is a plain activity-owned flag.
    // Flipped once the MapLibre style is loaded (or has definitively failed
    // to load — see the P2 failure path in AtlasMapScreen) or by the splash
    // timeout below, whichever comes first; offline restore is synchronous
    // in onCreate so packs are initialized by then.
    private val mapReady = MutableStateFlow(false)

    // P2 (C1/C6): last-resort splash timeout. The map side releases the
    // splash on first style load, on style-load failure, and on its own 30s
    // watchdog; this backstop (longer than the map watchdog) covers the case
    // where the map composable never starts at all (getMapAsync never
    // fires), so the splash can never hang forever. Firing late is harmless:
    // mapReady is already true.
    private val splashTimeoutHandler = Handler(Looper.getMainLooper())
    private val splashTimeoutRunnable = Runnable { mapReady.value = true }

    private val services by lazy {
        AtlasServices(
            location = locationService,
            recorder = recorder,
            goTo = goTo,
            measure = measure,
            behavior = behavior,
            offline = appServices.offline,
            heading = headingService,
            tiles = appServices.tiles,
            keys = appServices.keys,
            maps = appServices.maps,
            database = appServices.database,
            waypointRepository = appServices.waypointRepository,
            trackRepository = appServices.trackRepository,
            imageDecoder = appServices.imageDecoder,
            scrubState = appServices.scrubState,
            losState = appServices.losState,
            routing = appServices.routing,
            pli = appServices.pliStore,
            messages = appServices.messageStore,
            markers = appServices.markerStore,
            settingsRepository = appServices.settingsRepository,
            locationEngine = appServices.locationEngine,
            multicastListener = appServices.multicastListener,
            atakBroadcaster = appServices.atakBroadcaster,
            mbtilesScanner = appServices.mbtilesScanner,
            historicalAssets = appServices.historicalAssets,
            roadNavigation = appServices.roadNavigation,
            roadRoutingEngine = appServices.roadRoutingEngine,
            voiceGuidance = appServices.voiceGuidance,
            compositor = appServices.compositor,
            historicalIndex = appServices.historicalIndex,
            gisRepository = appServices.gisRepository,
            viewshedState = appServices.viewshedState,
            meshRadioClient = appServices.meshRadioClient,
            meshSupervisor = appServices.meshSupervisor,
        )
    }

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ -> requestBatteryExemptionAndStartService() }

    fun initializeTacticalMesh() {
        getSharedPreferences(
            AtlasTacticalService.PREFS_SERVICE_NAME,
            android.content.Context.MODE_PRIVATE,
        ).edit().putBoolean(AtlasTacticalService.KEY_USER_STOPPED, false).apply()

        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            locationService.requestPermission()
            return
        }
        requestNotificationStep()
    }

    private fun requestNotificationStep() {
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestNotificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            requestBatteryExemptionAndStartService()
        }
    }

    private fun requestBatteryExemptionAndStartService() {
        val power = getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
        if (!power.isIgnoringBatteryOptimizations(packageName)) {
            val intent = android.content.Intent(
                android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            ).apply {
                data = android.net.Uri.parse("package:$packageName")
            }
            startActivity(intent)
        }

        try {
            val serviceIntent = android.content.Intent(
                this,
                AtlasTacticalService::class.java,
            )
            ContextCompat.startForegroundService(this, serviceIntent)
        } catch (error: Exception) {
            android.util.Log.e("MainActivity", "Failed to start tactical service", error)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        splashScreen.setKeepOnScreenCondition { !mapReady.value }
        splashTimeoutHandler.postDelayed(splashTimeoutRunnable, SPLASH_TIMEOUT_MS)
        splashScreen.setOnExitAnimationListener { splashScreenViewProvider ->
            val splashView = splashScreenViewProvider.view
            val reduced = appServices.settingsRepository.reducedMotion.value
            if (reduced) {
                ObjectAnimator.ofFloat(splashView, View.ALPHA, 1f, 0f).apply {
                    duration = 100L
                    addListener(
                        object : AnimatorListenerAdapter() {
                            override fun onAnimationEnd(animation: Animator) {
                                splashScreenViewProvider.remove()
                            }
                        },
                    )
                    start()
                }
            } else {
                val icon = runCatching { splashScreenViewProvider.iconView }.getOrNull()
                val animators = buildList {
                    add(ObjectAnimator.ofFloat(splashView, View.ALPHA, 1f, 0f))
                    if (icon != null) {
                        add(ObjectAnimator.ofFloat(icon, View.SCALE_X, 1f, 1.18f))
                        add(ObjectAnimator.ofFloat(icon, View.SCALE_Y, 1f, 1.18f))
                    }
                }
                AnimatorSet().apply {
                    playTogether(animators)
                    duration = 320L
                    interpolator = AccelerateDecelerateInterpolator()
                    addListener(
                        object : AnimatorListenerAdapter() {
                            override fun onAnimationEnd(animation: Animator) {
                                splashScreenViewProvider.remove()
                            }
                        },
                    )
                    start()
                }
            }
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // enableEdgeToEdge() defaults to light scrims that vanish against a dark
        // map. Keep the status and navigation bars on (and their icons light) so
        // the clock, date, and battery stay readable on the black top band.
        WindowCompat.getInsetsController(window, window.decorView).apply {
            show(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars())
            isAppearanceLightStatusBars = false
        }
        MapLibre.getInstance(this)
        initializeTacticalMesh()
        setContent {
            val darkThemeState = services.settingsRepository.darkTheme.collectAsState()
            AtlasTheme(darkTheme = darkThemeState.value) {
                AtlasMapScreen(
                    services,
                    onFirstStyle = { mapReady.value = true },
                )
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == AndroidLocationSource.REQUEST_CODE) {
            locationSource.onPermissionResult(
                grantResults.any { it == PackageManager.PERMISSION_GRANTED },
            )
            locationService.refreshStatus()
            requestNotificationStep()
        }
    }

    override fun onDestroy() {
        splashTimeoutHandler.removeCallbacks(splashTimeoutRunnable)
        recorder.dispose()
        locationService.dispose()
        headingService.dispose()
        super.onDestroy()
    }
}
