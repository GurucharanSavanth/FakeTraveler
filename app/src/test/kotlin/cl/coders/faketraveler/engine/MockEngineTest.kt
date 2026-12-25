package cl.coders.faketraveler.engine

import android.content.Context
import android.provider.Settings
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import cl.coders.faketraveler.data.MockStateStore
import cl.coders.faketraveler.data.PersistedMockState
import cl.coders.faketraveler.data.SettingsStore
import cl.coders.faketraveler.data.db.AppDatabase
import cl.coders.faketraveler.data.db.RoutePoint
import cl.coders.faketraveler.data.db.SavedRoute
import cl.coders.faketraveler.engine.geo.GeoPoint
import cl.coders.faketraveler.engine.geo.MockFix
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Real stores and database, so real time: the tick is 200 ms and the route clock is [nowNanos],
 * which only the test moves.
 */
@RunWith(RobolectricTestRunner::class)
class MockEngineTest {
    private class FakeSink : ProviderSink {
        val pushed = mutableListOf<MockFix>()
        var installed = false
        var installs = 0
        var rejectInstall = false
        var pushFailures = 0

        override fun install() {
            if (rejectInstall) throw SecurityException("not the mock app")
            if (!installed) installs++
            installed = true
        }

        override fun push(fix: MockFix) {
            if (pushFailures > 0) {
                pushFailures--
                throw SecurityException("revoked")
            }
            pushed += fix
        }

        override fun uninstall() {
            installed = false
        }
    }

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val sink = FakeSink()
    private val mockState = MockStateStore(context)
    private lateinit var db: AppDatabase
    private lateinit var engine: MockEngine
    private var nowNanos = 1_000_000_000L

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val settings = SettingsStore(context).apply {
            setTickIntervalMs(200L) // DataStore outlives a test, so set everything relied on
            setJitterSigmaMeters(0.0)
        }
        mockState.clear()
        engine = MockEngine(sink, settings, mockState, db.routeDao(), { nowNanos }, { 42L })
    }

    @After
    fun tearDown() = db.close()

    private suspend fun awaitFix(matching: (MockFix) -> Boolean = { true }) = withTimeout(5_000L) {
        (engine.state.first { s -> (s as? EngineState.Running)?.fix?.let(matching) == true } as EngineState.Running)
    }

    private fun reboot() {
        val boots = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, boots + 1)
    }

    /** About 55.7 km of equator at 1 km/s. */
    private suspend fun saveRoute(loop: Boolean = false) = db.routeDao().insertRouteWithPoints(
        SavedRoute(name = "r", speedMps = 1_000.0, loop = loop),
        listOf(0.0, 0.5).mapIndexed { i, lon -> RoutePoint(routeId = 0, seq = i, lat = 0.0, lon = lon, ele = null) },
    )

    @Test
    fun `fixed mode pushes exact fixes with both clocks and persists`() = runBlocking {
        val point = GeoPoint(48.0, 2.0)
        val job = launch { engine.runFixed(point) }
        val fix = awaitFix().fix!!
        assertEquals(point, fix.point)
        assertEquals(nowNanos, fix.elapsedRealtimeNanos)
        assertEquals(42L, fix.timeMillis)
        assertEquals(PersistedMockState.Fixed(point), mockState.state.first())
        job.cancel()
        engine.shutdown()
        assertFalse("the real providers must come back", sink.installed)
        assertEquals(EngineState.Idle, engine.state.value)
    }

    @Test
    fun `not being the mock app is reported and nothing is persisted`() = runBlocking {
        sink.rejectInstall = true
        engine.runFixed(GeoPoint(1.0, 1.0)) // returns, rather than mocking
        assertEquals(EngineState.Failed(MockFailure.MOCK_APP_NOT_SELECTED), engine.state.value)
        assertNull(mockState.state.first())
        engine.shutdown()
        assertTrue("the failure must outlive the service", engine.state.value is EngineState.Failed)
    }

    @Test
    fun `one rejected push is recovered by reinstalling, two stop the mock`() = runBlocking {
        sink.pushFailures = 1
        val job = launch { engine.runFixed(GeoPoint(1.0, 1.0)) }
        awaitFix()
        assertEquals(2, sink.installs)
        sink.pushFailures = 2
        withTimeout(5_000L) { job.join() }
        assertEquals(EngineState.Failed(MockFailure.PROVIDER_REJECTED), engine.state.value)
        assertNull("a failed mock must not come back by itself", mockState.state.first())
    }

    @Test
    fun `moving to another point never drops the providers`() = runBlocking {
        val first = launch { engine.runFixed(GeoPoint(1.0, 1.0)) }
        awaitFix()
        first.cancel()
        val second = launch { engine.runFixed(GeoPoint(2.0, 2.0)) }
        awaitFix { it.point.lat == 2.0 }
        assertEquals("a reinstall would leak the real location", 1, sink.installs)
        second.cancel()
    }

    @Test
    fun `a one-way route delivers its last point, returns and is forgotten`() = runBlocking {
        val id = saveRoute()
        val job = launch { engine.runRoute(id) }
        awaitFix()
        nowNanos += 100_000_000_000L // 100 km on: past the end
        withTimeout(5_000L) { job.join() }
        assertEquals(0.5, sink.pushed.last().point.lon, 1e-9)
        assertEquals(0f, sink.pushed.last().speedMps)
        assertNull(mockState.state.first())
    }

    @Test
    fun `pausing holds position and resuming continues from there`() = runBlocking {
        val id = saveRoute(loop = true)
        val job = launch { engine.runRoute(id) }
        awaitFix()
        nowNanos += 10_000_000_000L
        val before = awaitFix { it.point.lon > 0.08 }.fix!!.point
        engine.togglePause()
        nowNanos += 20_000_000_000L
        val held = awaitFix { it.speedMps == 0f && it.elapsedRealtimeNanos == nowNanos }
        assertTrue(held.paused)
        assertEquals(before, held.fix!!.point)

        // Killed while paused: resumes paused, in the same place.
        job.cancel()
        engine.shutdown()
        val resumed = launch { engine.resume() }
        val afterKill = awaitFix()
        assertTrue(afterKill.paused)
        assertEquals(before, afterKill.fix!!.point)

        engine.togglePause()
        nowNanos += 1_000_000_000L
        val moved = awaitFix { it.speedMps > 0f && it.elapsedRealtimeNanos == nowNanos }
        assertFalse(moved.paused)
        assertEquals(before.lon + 0.009, moved.fix!!.point.lon, 0.001) // one second further, not 21
        resumed.cancel()
    }

    @Test
    fun `resume keeps the place on a route after a kill but restarts it after a reboot`() = runBlocking {
        val id = saveRoute(loop = true)
        mockState.save(PersistedMockState.Route(id, startedAtNanos = 0L))
        nowNanos = 20_000_000_000L
        val killed = launch { engine.resume() }
        assertEquals(0.18, awaitFix().fix!!.point.lon, 0.01)
        killed.cancel()
        engine.shutdown()

        reboot()
        val rebooted = launch { engine.resume() }
        assertEquals(0.0, awaitFix().fix!!.point.lon, 1e-9)
        rebooted.cancel()
    }

    @Test
    fun `a deleted route fails visibly instead of hanging`() = runBlocking {
        engine.runRoute(routeId = 404L)
        assertEquals(EngineState.Failed(MockFailure.ROUTE_UNAVAILABLE), engine.state.value)
    }

    @Test
    fun `nothing to resume returns at once`() = runBlocking {
        engine.resume()
        assertEquals(EngineState.Idle, engine.state.value)
    }
}
