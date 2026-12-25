@file:Suppress("DEPRECATION") // Criteria: the only constants the pre-31 overload accepts

package cl.coders.faketraveler.engine

import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import cl.coders.faketraveler.engine.geo.MockFix

/**
 * Owns test-provider lifecycle on GPS + NETWORK (+ FUSED on API >= 31).
 * addTestProvider is SDK-branched: ProviderProperties.Builder on >= 31,
 * the legacy 10-arg overload on 26-30 (v2 SPEC V1 lesson, carried over).
 */
class TestProviderManager(private val lm: LocationManager) : ProviderSink {

    private val targets: List<String> = buildList {
        add(LocationManager.GPS_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
        if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
    }
    private var installed = false

    /**
     * All-or-nothing: if any provider is refused (this is not the selected mock app), the ones
     * already added are rolled back and the exception reaches the caller.
     */
    override fun install() {
        if (installed) return
        runCatching {
            for (name in targets) {
                // A killed process leaves its test provider behind, and adding it again throws.
                runCatching { lm.removeTestProvider(name) }
                addProvider(name)
                lm.setTestProviderEnabled(name, true)
            }
        }.onFailure {
            uninstall()
            throw it
        }
        installed = true
    }

    override fun push(fix: MockFix) {
        for (name in targets) lm.setTestProviderLocation(name, fix.toLocation(name))
    }

    /** Every target, installed by this process or not: that is how leftovers of a dead one go. */
    override fun uninstall() {
        for (name in targets) runCatching { lm.removeTestProvider(name) }
        installed = false
    }

    private fun addProvider(name: String) {
        if (Build.VERSION.SDK_INT >= 31) {
            lm.addTestProvider(
                name,
                ProviderProperties.Builder()
                    .setPowerUsage(ProviderProperties.POWER_USAGE_LOW)
                    .setAccuracy(ProviderProperties.ACCURACY_FINE)
                    .build(),
            )
        } else {
            // Legacy 10-arg overload for API 26-30. Criteria int constants equal the renamed
            // ProviderProperties constants (same values); @IntDef annotation was updated in API 31,
            // so suppress WrongConstant to keep the Criteria import on the legacy path.
            @Suppress("WrongConstant")
            lm.addTestProvider(
                name,
                name == LocationManager.NETWORK_PROVIDER,
                name == LocationManager.GPS_PROVIDER,
                name == LocationManager.NETWORK_PROVIDER,
                false,
                true,
                true,
                true,
                Criteria.POWER_LOW,
                Criteria.ACCURACY_FINE,
            )
        }
    }
}

private fun MockFix.toLocation(provider: String): Location =
    Location(provider).apply {
        latitude = point.lat
        longitude = point.lon
        altitude = altitudeMeters
        accuracy = accuracyMeters
        bearing = bearingDeg
        speed = speedMps
        time = timeMillis
        elapsedRealtimeNanos = this@toLocation.elapsedRealtimeNanos
        verticalAccuracyMeters = accuracyMeters * 1.5f
        speedAccuracyMetersPerSecond = 0.5f
        bearingAccuracyDegrees = 5.0f
    }
