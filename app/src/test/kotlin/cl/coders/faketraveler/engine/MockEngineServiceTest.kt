package cl.coders.faketraveler.engine

import android.content.Context
import android.content.Intent
import android.location.LocationManager.GPS_PROVIDER
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import cl.coders.faketraveler.FakeTravelerApp
import cl.coders.faketraveler.data.MockStateStore
import cl.coders.faketraveler.data.PersistedMockState
import cl.coders.faketraveler.data.SettingsStore
import cl.coders.faketraveler.engine.geo.GeoPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The real service, engine, stores and provider manager; only LocationManager is faked. */
@RunWith(RobolectricTestRunner::class)
@Config(application = FakeTravelerApp::class, shadows = [FakeLocationManager::class])
class MockEngineServiceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val mockState = MockStateStore(context)
    private val android = FakeLocationManager.get()
    private val controller = Robolectric.buildService(MockEngineService::class.java)
    private val service get() = controller.get()
    private var startId = 0

    @Before
    fun setUp() {
        runBlocking {
            mockState.clear()
            SettingsStore(context).run {
                setTickIntervalMs(200L)
                setJitterSigmaMeters(0.0)
            }
        }
        controller.create()
    }

    private fun send(intent: Intent?) = service.onStartCommand(intent, 0, ++startId)

    private fun fixed(lat: Double): Intent {
        MockEngineService.startFixed(context, GeoPoint(lat, 0.0))
        return shadowOf(context as FakeTravelerApp).nextStartedService
    }

    private fun mockedLat() = android.providers[GPS_PROVIDER]?.latitude
    private fun saved() = runBlocking { mockState.state.first() }

    /** The stores answer from their own threads, back onto a main looper that only the test turns. */
    private fun await(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000L
        while (!condition()) {
            check(System.currentTimeMillis() < deadline) { "timed out: $what" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5L)
        }
    }

    @Test
    fun `goes to the foreground at once and mocks until told to stop`() {
        send(fixed(1.0))
        assertEquals(MockNotification.ID, shadowOf(service).lastForegroundNotificationId)
        await("mocking") { mockedLat() == 1.0 }
        assertEquals(PersistedMockState.Fixed(GeoPoint(1.0, 0.0)), saved())

        send(MockEngineService.stopIntent(context))
        await("stopped") { shadowOf(service).isStoppedBySelf }
        assertNull(saved())
        controller.destroy()
        assertTrue("the real providers must be back", android.providers.isEmpty())
        assertEquals(EngineState.Idle, service.engine.state.value)
    }

    @Test
    fun `a new target replaces the old one without stopping`() {
        send(fixed(1.0))
        await("first") { mockedLat() == 1.0 }
        send(fixed(2.0))
        await("second") { mockedLat() == 2.0 }
        assertFalse(shadowOf(service).isStoppedBySelf)
        assertEquals("the real location got through", 3, android.added.size)
    }

    @Test
    fun `rapid commands end in the state the last one asked for`() {
        send(fixed(1.0))
        send(MockEngineService.stopIntent(context))
        send(fixed(3.0))
        await("last start") { mockedLat() == 3.0 }
        assertEquals(PersistedMockState.Fixed(GeoPoint(3.0, 0.0)), saved())

        send(fixed(4.0))
        send(MockEngineService.stopIntent(context))
        await("last stop") { shadowOf(service).isStoppedBySelf }
        assertNull(saved())
    }

    @Test
    fun `a sticky restart resumes the saved mock, and stops if there is none`() {
        runBlocking { mockState.save(PersistedMockState.Fixed(GeoPoint(7.0, 0.0))) }
        send(null)
        await("resumed") { mockedLat() == 7.0 }

        runBlocking { mockState.clear() }
        send(null)
        await("nothing to resume") { shadowOf(service).isStoppedBySelf }
    }

    @Test
    fun `being refused stops the service and forgets the mock`() {
        android.refuse = GPS_PROVIDER
        send(fixed(1.0))
        await("stopped") { shadowOf(service).isStoppedBySelf }
        controller.destroy()
        assertEquals(EngineState.Failed(MockFailure.MOCK_APP_NOT_SELECTED), service.engine.state.value)
        assertNull(saved())
    }
}
