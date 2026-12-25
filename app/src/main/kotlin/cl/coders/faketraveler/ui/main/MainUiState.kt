package cl.coders.faketraveler.ui.main

import android.os.Bundle
import androidx.core.os.bundleOf
import cl.coders.faketraveler.data.db.SavedRoute
import cl.coders.faketraveler.engine.geo.GeoPoint

const val WALKING_MPS = 5.0 / 3.6 // 5 km/h

enum class MockMode { FIXED, ROUTE, GPX }

data class SelectedRoute(val route: SavedRoute, val points: List<GeoPoint>)

data class MainUiState(
    val mode: MockMode = MockMode.FIXED,
    val latText: String = "",
    val lonText: String = "",
    val waypoints: List<GeoPoint> = emptyList(),
    /** Null while the field holds no valid speed. */
    val speedMps: Double? = WALKING_MPS,
    val selected: SelectedRoute? = null,
    val badLink: Boolean = false,
    /** What the map should frame next; consumed once. */
    val focus: List<GeoPoint> = emptyList(),
    /** The [request] that was last started, to tell whether the form has moved on since. */
    val started: Any? = null,
) {
    val point: GeoPoint? get() = GeoPoint.orNull(latText.toDoubleOrNull(), lonText.toDoubleOrNull())
    val latInvalid: Boolean get() = invalid(latText, GeoPoint.LAT_RANGE)
    val lonInvalid: Boolean get() = invalid(lonText, GeoPoint.LON_RANGE)

    val track: List<GeoPoint>
        get() = when (mode) {
            MockMode.FIXED -> emptyList()
            MockMode.ROUTE -> waypoints
            MockMode.GPX -> selected?.points.orEmpty()
        }

    /** What pressing start would mock; null while the form is incomplete. */
    val request: Any?
        get() = when (mode) {
            MockMode.FIXED -> point
            MockMode.ROUTE -> (waypoints to speedMps).takeIf { waypoints.size >= 2 && speedMps != null }
            MockMode.GPX -> selected?.route
        }

    private fun invalid(text: String, range: ClosedFloatingPointRange<Double>) =
        text.isNotBlank() && text.toDoubleOrNull()?.let { it in range } != true
}

/** What the user has typed and tapped, for when Android kills the app in the background. */
fun MainUiState.toBundle(): Bundle = bundleOf(
    "mode" to mode.name,
    "lat" to latText,
    "lon" to lonText,
    "waypoints" to waypoints.flatMap { listOf(it.lat, it.lon) }.toDoubleArray(),
    "speed" to (speedMps ?: Double.NaN),
)

fun Bundle.toMainUiState() = MainUiState(
    mode = MockMode.valueOf(getString("mode", MockMode.FIXED.name)),
    latText = getString("lat", ""),
    lonText = getString("lon", ""),
    waypoints = getDoubleArray("waypoints")?.toList().orEmpty().chunked(2) { (lat, lon) -> GeoPoint(lat, lon) },
    speedMps = getDouble("speed").takeUnless { it.isNaN() },
)
