package cl.coders.faketraveler.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import cl.coders.faketraveler.engine.geo.GeoPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StoresTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `settings round-trip and clamp to their range`() = runTest {
        val store = SettingsStore(context)
        store.setTickIntervalMs(250L)
        store.setJitterSigmaMeters(7.5)
        assertEquals(250L, store.settings.first().tickIntervalMs)
        assertEquals(7.5, store.settings.first().jitterSigmaMeters, 1e-12)

        store.setTickIntervalMs(1L) // would busy-loop the engine
        assertEquals(200L, store.settings.first().tickIntervalMs)
    }

    @Test
    fun `mock state round-trips both modes, and clearing keeps only the last point`() = runTest {
        val store = MockStateStore(context)
        val fixed = PersistedMockState.Fixed(GeoPoint(1.5, 2.5))
        store.save(fixed)
        assertEquals(fixed, store.state.first())

        val route = PersistedMockState.Route(routeId = 9L, startedAtNanos = 123L, pausedAtNanos = 456L)
        store.save(route)
        assertEquals(route, store.state.first())
        // Un-pausing must not leave the old pause mark behind.
        store.save(route.copy(pausedAtNanos = null))
        assertEquals(route.copy(pausedAtNanos = null), store.state.first())

        store.clear()
        assertNull(store.state.first())
        assertEquals(GeoPoint(1.5, 2.5), store.lastPoint.first())
    }
}
