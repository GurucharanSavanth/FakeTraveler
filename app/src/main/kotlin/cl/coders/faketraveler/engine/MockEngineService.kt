package cl.coders.faketraveler.engine

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import cl.coders.faketraveler.engine.geo.GeoPoint
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Foreground shell that keeps [MockEngine] alive with the app swiped away.
 *
 * Type is specialUse, not location: since Android 14, starting a location-type service at boot
 * throws SecurityException unless the user grants ACCESS_BACKGROUND_LOCATION, so resuming after a
 * reboot would crash. We only publish locations, so no location permission is needed at all.
 */
@AndroidEntryPoint
class MockEngineService : LifecycleService() {

    @Inject lateinit var engine: MockEngine

    private var job: Job? = null

    override fun onCreate() {
        super.onCreate()
        MockNotification.createChannel(this)
        lifecycleScope.launch { keepNotificationFresh() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        // First thing, always: Android kills the app if this misses its ~5 s window.
        ServiceCompat.startForeground(
            this,
            MockNotification.ID,
            MockNotification.build(this, MockNotification.text(this, engine.state.value)),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )
        val previous = job
        job = lifecycleScope.launch {
            previous?.cancelAndJoin() // commands run strictly one after another
            execute(intent)
            // Mocking ended or never began. A newer start command keeps the service alive.
            stopSelf(startId)
        }
        return START_STICKY
    }

    private suspend fun execute(intent: Intent?) {
        when (intent?.action) {
            ACTION_FIXED -> {
                val lat = intent.getDoubleExtra(EXTRA_LAT, Double.NaN)
                GeoPoint.orNull(lat, intent.getDoubleExtra(EXTRA_LON, Double.NaN))?.let { engine.runFixed(it) }
            }
            ACTION_ROUTE -> engine.runRoute(intent.getLongExtra(EXTRA_ROUTE_ID, -1L))
            ACTION_STOP -> engine.forget()
            else -> engine.resume() // our own resume(), or the null intent of a sticky restart
        }
    }

    /** At most one update per second: a 200 ms tick would trip the system's notification limiter. */
    private suspend fun keepNotificationFresh() {
        val manager = getSystemService(NotificationManager::class.java)
        engine.state.filterIsInstance<EngineState.Running>()
            .map { MockNotification.text(this, it) }
            .distinctUntilChanged()
            .conflate()
            .collect { text ->
                manager.notify(MockNotification.ID, MockNotification.build(this, text))
                delay(1_000L)
            }
    }

    /** The saved mock is left alone, so a system kill still resumes. A stop has cleared it. */
    override fun onDestroy() {
        lifecycleScope.cancel() // before the cleanup, or a last tick could undo it
        engine.shutdown()
        getSystemService(NotificationManager::class.java).cancel(MockNotification.ID)
        super.onDestroy()
    }

    companion object {
        private const val ACTION_FIXED = "cl.coders.faketraveler.action.FIXED"
        private const val ACTION_ROUTE = "cl.coders.faketraveler.action.ROUTE"
        private const val ACTION_STOP = "cl.coders.faketraveler.action.STOP"
        private const val EXTRA_LAT = "lat"
        private const val EXTRA_LON = "lon"
        private const val EXTRA_ROUTE_ID = "route_id"

        private fun intent(context: Context, action: String) =
            Intent(context, MockEngineService::class.java).setAction(action)

        fun startFixed(context: Context, point: GeoPoint) = ContextCompat.startForegroundService(
            context,
            intent(context, ACTION_FIXED).putExtra(EXTRA_LAT, point.lat).putExtra(EXTRA_LON, point.lon),
        )

        fun startRoute(context: Context, routeId: Long) = ContextCompat.startForegroundService(
            context,
            intent(context, ACTION_ROUTE).putExtra(EXTRA_ROUTE_ID, routeId),
        )

        fun resume(context: Context) =
            ContextCompat.startForegroundService(context, Intent(context, MockEngineService::class.java))

        fun stopIntent(context: Context) = intent(context, ACTION_STOP)
    }
}
