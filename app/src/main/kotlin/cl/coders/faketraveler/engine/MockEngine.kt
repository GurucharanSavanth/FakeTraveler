package cl.coders.faketraveler.engine

import cl.coders.faketraveler.data.MockStateStore
import cl.coders.faketraveler.data.PersistedMockState
import cl.coders.faketraveler.data.Settings
import cl.coders.faketraveler.data.SettingsStore
import cl.coders.faketraveler.data.db.RouteDao
import cl.coders.faketraveler.engine.geo.FixJitter
import cl.coders.faketraveler.engine.geo.GeoPoint
import cl.coders.faketraveler.engine.geo.MockFix
import cl.coders.faketraveler.engine.geo.TrackPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * The mocking loop, free of service plumbing. Each run* call suspends for as long as it mocks and
 * returns when the route ends or mocking fails; cancelling the caller stops it at once, so there is
 * no separate ticker to leak. Main-thread confined. The owner calls [shutdown] when it is done.
 */
class MockEngine(
    private val sink: ProviderSink,
    private val settingsStore: SettingsStore,
    private val mockState: MockStateStore,
    private val routeDao: RouteDao,
    private val elapsedNanos: () -> Long,
    private val wallMillis: () -> Long,
) {
    private class Sample(
        val point: GeoPoint,
        val ele: Double? = null,
        val bearingDeg: Double = 0.0,
        val speedMps: Double = 0.0,
        val finished: Boolean = false,
    )

    private val jitter = FixJitter()
    private val _state = MutableStateFlow<EngineState>(EngineState.Idle)
    val state: StateFlow<EngineState> = _state.asStateFlow()

    /** Non-null only while a route plays; owns the clock origin and the pause mark. */
    private var playback: PersistedMockState.Route? = null

    suspend fun runFixed(point: GeoPoint) {
        playback = null
        if (!install()) return forget()
        mockState.save(PersistedMockState.Fixed(point))
        loop(EngineState.Running()) { Sample(point) }
    }

    suspend fun runRoute(routeId: Long) = runRoute(PersistedMockState.Route(routeId, elapsedNanos()))

    private suspend fun runRoute(origin: PersistedMockState.Route) {
        playback = null
        val route = routeDao.routeById(origin.routeId)
        val track = routeDao.pointsFor(origin.routeId).map { TrackPoint(GeoPoint(it.lat, it.lon), it.ele) }
        if (route == null || track.size < 2) {
            fail(MockFailure.ROUTE_UNAVAILABLE)
            return forget()
        }
        // Measuring a long track takes a while, and this runs on the main thread.
        val player = withContext(Dispatchers.Default) {
            RoutePlayer(track, route.speedMps, route.loop, route.reverse)
        }
        if (!install()) return forget()
        playback = origin
        mockState.save(origin)
        loop(EngineState.Running(track = track.map { it.point }, paused = origin.pausedAtNanos != null)) { now ->
            val clock = playback ?: origin
            val at = player.positionAt(((clock.pausedAtNanos ?: now) - clock.startedAtNanos) / 1_000_000L)
            val moving = clock.pausedAtNanos == null && !at.finished
            Sample(at.point, at.ele, at.bearingDeg, if (moving) route.speedMps else 0.0, at.finished)
        }
    }

    /**
     * Picks up whatever was being mocked when the process died. A route keeps its place, unless
     * the phone rebooted: elapsedRealtime started over, so the saved origin means nothing.
     * ponytail: a route edited while playing resumes at the new speed from the old origin, so it
     * jumps; store the speed with the origin if anyone notices.
     */
    suspend fun resume() {
        val rebooted = mockState.isFromEarlierBoot()
        when (val saved = mockState.state.first()) {
            null -> Unit
            is PersistedMockState.Fixed -> runFixed(saved.point)
            is PersistedMockState.Route -> if (rebooted) runRoute(saved.routeId) else runRoute(saved)
        }
    }

    suspend fun togglePause() {
        val clock = playback ?: return
        val now = elapsedNanos()
        val next = when (val pausedAt = clock.pausedAtNanos) {
            null -> clock.copy(pausedAtNanos = now)
            else -> clock.copy(startedAtNanos = clock.startedAtNanos + (now - pausedAt), pausedAtNanos = null)
        }
        playback = next
        _state.update { if (it is EngineState.Running) it.copy(paused = next.pausedAtNanos != null) else it }
        mockState.save(next)
    }

    /** Stopped, arrived or failed: from here on nothing may resume it. */
    suspend fun forget() {
        playback = null
        mockState.clear()
    }

    /** Hands the real providers back. A failure stays visible until the next run. */
    fun shutdown() {
        playback = null
        sink.uninstall()
        _state.update { it as? EngineState.Failed ?: EngineState.Idle }
    }

    /** Returns, with the mock forgotten, when the route ends or Android refuses the fixes. */
    private suspend fun loop(initial: EngineState.Running, sample: (nowNanos: Long) -> Sample) {
        _state.value = initial
        var arrived = false
        while (!arrived) {
            val settings = settingsStore.settings.first() // re-read so edits apply while mocking
            val now = elapsedNanos()
            val s = sample(now)
            val fix = s.toFix(settings, now)
            if (!push(fix)) break
            _state.update { (it as? EngineState.Running ?: initial).copy(fix = fix) }
            arrived = s.finished
            if (!arrived) delay(settings.tickIntervalMs)
        }
        forget()
    }

    private fun Sample.toFix(settings: Settings, now: Long) = MockFix(
        point = jitter.apply(point, settings.jitterSigmaMeters),
        altitudeMeters = ele ?: settings.altitudeMeters,
        accuracyMeters = jitter.coherentAccuracy(settings.baseAccuracyMeters, settings.jitterSigmaMeters),
        bearingDeg = bearingDeg.toFloat(),
        speedMps = speedMps.toFloat(),
        timeMillis = wallMillis(),
        elapsedRealtimeNanos = now,
    )

    private fun install(): Boolean =
        accepted { sink.install() } || fail(MockFailure.MOCK_APP_NOT_SELECTED)

    /** One reinstall if the provider was pulled from under us, then fail-stop. */
    private fun push(fix: MockFix): Boolean =
        accepted { sink.push(fix) } ||
            accepted {
                sink.uninstall()
                sink.install()
                sink.push(fix)
            } ||
            fail(MockFailure.PROVIDER_REJECTED)

    private fun fail(failure: MockFailure): Boolean {
        _state.value = EngineState.Failed(failure)
        return false
    }

    /** SecurityException: not the mock app. IllegalArgumentException: the test provider is gone. */
    private inline fun accepted(call: () -> Unit): Boolean = try {
        call()
        true
    } catch (_: SecurityException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }
}
