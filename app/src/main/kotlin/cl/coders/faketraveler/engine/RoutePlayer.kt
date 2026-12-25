package cl.coders.faketraveler.engine

import cl.coders.faketraveler.engine.geo.GeoMath
import cl.coders.faketraveler.engine.geo.GeoPoint
import cl.coders.faketraveler.engine.geo.TrackPoint

/**
 * Clock-free geodesic route playback: callers pass elapsed time and get the exact WGS84 position.
 * One lap is start to end, or start to end and back when [reverse] is set; [loop] repeats laps.
 */
class RoutePlayer(
    private val track: List<TrackPoint>,
    private val speedMps: Double,
    private val loop: Boolean,
    reverse: Boolean,
) {
    init {
        require(track.size >= 2) { "route needs at least 2 points" }
        require(speedMps > 0.0) { "speed must be positive" }
    }

    data class Position(
        val point: GeoPoint,
        val ele: Double?,
        val bearingDeg: Double,
        val finished: Boolean,
    )

    /** Distance from the start to each vertex. */
    private val cumulative = DoubleArray(track.size).also { acc ->
        for (i in 1 until track.size) {
            acc[i] = acc[i - 1] + GeoMath.inverse(track[i - 1].point, track[i].point).distanceMeters
        }
    }
    private val total = cumulative.last()
    private val lap = if (reverse) 2 * total else total

    fun positionAt(elapsedMs: Long): Position {
        val travelled = speedMps * elapsedMs / 1000.0
        val finished = !loop && travelled >= lap
        val along = when {
            lap == 0.0 -> 0.0 // every point identical; x % 0.0 would be NaN
            finished -> lap
            else -> travelled % lap
        }
        val outbound = along <= total
        return locate(if (outbound) along else lap - along, outbound, finished)
    }

    private fun locate(distance: Double, outbound: Boolean, finished: Boolean): Position {
        val seg = segmentFor(distance)
        val (from, to) = track[seg] to track[seg + 1]
        val length = cumulative[seg + 1] - cumulative[seg]
        val into = distance - cumulative[seg]
        val azimuth = GeoMath.inverse(from.point, to.point).initialBearingDeg
        val point = if (into <= 0.0) from.point else GeoMath.direct(from.point, azimuth, into)
        // The azimuth drifts along a geodesic. Looking back at the start gives it at any later
        // point, the far vertex included.
        val heading = if (into <= 0.0) azimuth else GeoMath.inverse(point, from.point).initialBearingDeg + 180.0
        return Position(
            point = point,
            ele = elevation(from.ele, to.ele, if (length > 0.0) into / length else 0.0),
            bearingDeg = (if (outbound) heading else heading + 180.0) % 360.0,
            finished = finished,
        )
    }

    private fun elevation(from: Double?, to: Double?, fraction: Double): Double? =
        if (from == null || to == null) from ?: to else from + (to - from) * fraction

    /** Index of the segment containing [distance]; always leaves room for its end vertex. */
    private fun segmentFor(distance: Double): Int {
        val i = cumulative.binarySearch(distance)
        return (if (i >= 0) i else -i - 2).coerceIn(0, cumulative.size - 2)
    }
}
