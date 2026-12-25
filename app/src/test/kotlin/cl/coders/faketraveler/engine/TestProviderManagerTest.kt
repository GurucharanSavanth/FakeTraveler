package cl.coders.faketraveler.engine

import android.content.Context
import android.location.LocationManager
import android.location.LocationManager.FUSED_PROVIDER
import android.location.LocationManager.GPS_PROVIDER
import android.location.LocationManager.NETWORK_PROVIDER
import androidx.test.core.app.ApplicationProvider
import cl.coders.faketraveler.engine.geo.GeoPoint
import cl.coders.faketraveler.engine.geo.MockFix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [FakeLocationManager::class])
class TestProviderManagerTest {
    private val lm = ApplicationProvider.getApplicationContext<Context>().getSystemService(LocationManager::class.java)
    private val android = FakeLocationManager.get()
    private val manager = TestProviderManager(lm)

    private val fix = MockFix(
        point = GeoPoint(10.0, 20.0),
        altitudeMeters = 35.0,
        accuracyMeters = 5.0f,
        bearingDeg = 90.0f,
        speedMps = 1.5f,
        timeMillis = 1_700_000_000_000,
        elapsedRealtimeNanos = 123_456_789L,
    )

    @Test
    fun `api 34 mocks gps, network and fused`() {
        manager.install()
        assertEquals(setOf(GPS_PROVIDER, NETWORK_PROVIDER, FUSED_PROVIDER), android.providers.keys)
    }

    @Test
    @Config(sdk = [28])
    fun `api 28 mocks gps and network through the old overload`() {
        manager.install()
        assertEquals(setOf(GPS_PROVIDER, NETWORK_PROVIDER), android.providers.keys)
    }

    @Test
    fun `push reaches every provider with a complete location`() {
        manager.install()
        manager.push(fix)
        for ((provider, location) in android.providers) {
            val loc = checkNotNull(location) { "nothing pushed to $provider" }
            assertEquals(provider, loc.provider)
            assertEquals(10.0, loc.latitude, 0.0)
            assertEquals(20.0, loc.longitude, 0.0)
            assertEquals(35.0, loc.altitude, 0.0)
            assertEquals(5.0f, loc.accuracy)
            assertEquals(90.0f, loc.bearing)
            assertEquals(1.5f, loc.speed)
            assertEquals(1_700_000_000_000, loc.time)
            assertEquals(123_456_789L, loc.elapsedRealtimeNanos)
            assertTrue(loc.hasVerticalAccuracy() && loc.hasSpeedAccuracy() && loc.hasBearingAccuracy())
        }
    }

    @Test
    fun `installing again leaves the live providers alone`() {
        manager.install()
        manager.install()
        assertEquals("a second add means the real location got through", 3, android.added.size)
    }

    @Test
    fun `a refusal part-way leaves nothing behind`() {
        android.refuse = FUSED_PROVIDER
        assertThrows(SecurityException::class.java) { manager.install() }
        assertTrue(android.providers.isEmpty())
    }

    @Test
    fun `providers left by a killed process can be taken over or removed`() {
        manager.install()
        TestProviderManager(lm).install()
        assertEquals(3, android.providers.size)
        TestProviderManager(lm).uninstall()
        assertTrue(android.providers.isEmpty())
    }
}
