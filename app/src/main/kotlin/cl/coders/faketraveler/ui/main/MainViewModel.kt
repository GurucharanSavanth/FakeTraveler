package cl.coders.faketraveler.ui.main

import android.content.Context
import android.os.Bundle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.coders.faketraveler.R
import cl.coders.faketraveler.data.MockStateStore
import cl.coders.faketraveler.data.PersistedMockState
import cl.coders.faketraveler.data.db.Bookmark
import cl.coders.faketraveler.data.db.BookmarkDao
import cl.coders.faketraveler.data.db.RouteDao
import cl.coders.faketraveler.data.db.RoutePoint
import cl.coders.faketraveler.data.db.SavedRoute
import cl.coders.faketraveler.engine.EngineState
import cl.coders.faketraveler.engine.MockEngine
import cl.coders.faketraveler.engine.MockEngineService
import cl.coders.faketraveler.engine.geo.CoordinateParser
import cl.coders.faketraveler.engine.geo.GeoPoint
import cl.coders.faketraveler.engine.geo.format
import cl.coders.faketraveler.ui.plain
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.RoundingMode
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val engine: MockEngine,
    private val mockState: MockStateStore,
    private val routes: RouteDao,
    private val bookmarks: BookmarkDao,
    savedState: SavedStateHandle,
) : ViewModel() {

    private val _state = MutableStateFlow(savedState.get<Bundle>(FORM)?.toMainUiState() ?: MainUiState())
    val state: StateFlow<MainUiState> = _state.asStateFlow()
    val engineState: StateFlow<EngineState> = engine.state

    /** True from the arrival of a link until the map is back in front to show it. */
    private val _linkOpened = MutableStateFlow(false)
    val linkOpened: StateFlow<Boolean> = _linkOpened.asStateFlow()

    /** The last tapped-out route that was started, so that starting it again saves no copy. */
    private var savedTap: Pair<Any, Long>? = null

    init {
        savedState.setSavedStateProvider(FORM) { _state.value.toBundle() }
        viewModelScope.launch {
            val saved = mockState.state.first()
            recoverMock(resumable = saved != null && !mockState.isFromEarlierBoot())
            val last = mockState.lastPoint.first() ?: return@launch
            if (_state.value != MainUiState()) return@launch
            showPoint(last)
            _state.update { it.copy(started = (saved as? PersistedMockState.Fixed)?.point) }
        }
    }

    /**
     * A force stop kills the process without any cleanup, and Android then stays on the last
     * mocked position. Carry on with that mock so it can be stopped, or clear it away.
     */
    private fun recoverMock(resumable: Boolean) {
        when {
            engine.state.value !is EngineState.Idle -> Unit
            resumable -> MockEngineService.resume(context)
            else -> engine.shutdown()
        }
    }

    fun onLatChange(text: String) = onCoordinateText(_state.value.latText, text) { copy(latText = it) }

    fun onLonChange(text: String) = onCoordinateText(_state.value.lonText, text) { copy(lonText = it) }

    /** Pasting a whole "lat, lng", geo: URI or Maps URL into either field fills both. */
    private fun onCoordinateText(old: String, new: String, set: MainUiState.(String) -> MainUiState) {
        // Only a paste brings in several characters at once. Without this check, typing "48,8" on
        // a comma-decimal keyboard would read as latitude 48, longitude 8.
        val inserted = new.length - old.commonPrefixWith(new).length - old.commonSuffixWith(new).length
        val pasted = if (inserted > 1) CoordinateParser.parse(new) else null
        if (pasted != null) showPoint(pasted) else _state.update { it.set(new.replace(',', '.')).copy(badLink = false) }
    }

    fun onMapTap(point: GeoPoint) = _state.update {
        if (it.mode == MockMode.ROUTE) it.copy(waypoints = it.waypoints + point) else it
    }

    fun onMapLongPress(point: GeoPoint) = _state.update {
        if (it.mode == MockMode.ROUTE) it.copy(waypoints = it.waypoints + point) else it.withPoint(point)
    }

    fun setMode(mode: MockMode) = _state.update { it.copy(mode = mode) }
    fun setSpeed(mps: Double?) = _state.update { it.copy(speedMps = mps) }
    fun undoWaypoint() = _state.update { it.copy(waypoints = it.waypoints.dropLast(1)) }
    fun clearWaypoints() = _state.update { it.copy(waypoints = emptyList()) }
    fun focusOn(points: List<GeoPoint>) = _state.update { it.copy(focus = points) }
    fun onFocused() = _state.update { it.copy(focus = emptyList()) }

    fun openLink(uri: String) {
        CoordinateParser.parse(uri)?.let(::showPoint) ?: _state.update { it.copy(badLink = true) }
        _linkOpened.value = true
    }

    fun onLinkShown() {
        _linkOpened.value = false
    }

    fun select(bookmark: Bookmark) = showPoint(GeoPoint(bookmark.lat, bookmark.lon))

    fun select(route: SavedRoute) {
        viewModelScope.launch {
            val points = routes.pointsFor(route.id).map { GeoPoint(it.lat, it.lon) }
            _state.update {
                it.copy(mode = MockMode.GPX, selected = SelectedRoute(route, points), focus = points, badLink = false)
            }
        }
    }

    fun saveBookmark(name: String) {
        val point = _state.value.point ?: return
        viewModelScope.launch {
            bookmarks.insert(
                Bookmark(
                    name = name.trim().ifEmpty { point.format() },
                    lat = point.lat,
                    lon = point.lon,
                    createdAtMillis = System.currentTimeMillis(),
                ),
            )
        }
    }

    /** Also used while already mocking: the engine then moves over without dropping the mock. */
    fun start() {
        val form = _state.value
        val request = form.request ?: return
        // Typed coordinates may be anywhere, so bring the map along.
        _state.update { it.copy(started = request, focus = it.track.ifEmpty { listOfNotNull(it.point) }) }
        viewModelScope.launch {
            when (form.mode) {
                MockMode.FIXED -> MockEngineService.startFixed(context, request as GeoPoint)
                MockMode.ROUTE -> MockEngineService.startRoute(context, tappedRouteId(form, request))
                MockMode.GPX -> MockEngineService.startRoute(context, (request as SavedRoute).id)
            }
        }
    }

    fun stop() {
        context.startService(MockEngineService.stopIntent(context))
    }

    fun togglePause() {
        viewModelScope.launch { engine.togglePause() }
    }

    /** The engine plays saved routes only, which is also what lets a tapped one survive a reboot. */
    private suspend fun tappedRouteId(form: MainUiState, request: Any): Long {
        savedTap?.let { (saved, id) -> if (saved == request && routes.routeById(id) != null) return id }
        return saveTapped(form).also { savedTap = request to it }
    }

    private suspend fun saveTapped(form: MainUiState): Long {
        val now = System.currentTimeMillis()
        val stamp = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(now))
        return routes.insertRouteWithPoints(
            SavedRoute(
                name = context.getString(R.string.tapped_route_name, stamp),
                speedMps = form.speedMps ?: WALKING_MPS,
                createdAtMillis = now,
            ),
            form.waypoints.mapIndexed { i, p ->
                RoutePoint(
                    routeId = 0,
                    seq = i,
                    lat = p.lat,
                    lon = p.lon,
                    ele = null
                )
            },
        )
    }

    private fun showPoint(point: GeoPoint) =
        _state.update { it.withPoint(point).copy(mode = MockMode.FIXED, focus = listOf(point)) }

    private fun MainUiState.withPoint(point: GeoPoint) =
        copy(latText = point.lat.shown(), lonText = point.lon.shown(), badLink = false)

    /** Six decimals is about 11 cm; a map tap carries fifteen meaningless ones. */
    private fun Double.shown(): String = toBigDecimal().setScale(6, RoundingMode.HALF_EVEN).toDouble().plain()

    private companion object {
        const val FORM = "form"
    }
}
