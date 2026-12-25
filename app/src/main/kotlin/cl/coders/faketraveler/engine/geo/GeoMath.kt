package cl.coders.faketraveler.engine.geo

import net.sf.geographiclib.Geodesic

/** Result of an inverse geodesic computation between two points. */
data class InverseResult(
    val distanceMeters: Double,
    val initialBearingDeg: Double,
)

/**
 * WGS84 geodesics via GeographicLib (Karney's algorithm) — exact to round-off,
 * stable at poles and antipodes. SPEC v3 forbids hand-rolled great-circle math.
 */
object GeoMath {
    private val wgs84: Geodesic = Geodesic.WGS84

    /** Destination point given start, initial bearing (deg, clockwise from north), and distance (m). */
    fun direct(start: GeoPoint, bearingDeg: Double, distanceMeters: Double): GeoPoint {
        val g = wgs84.Direct(start.lat, start.lon, bearingDeg, distanceMeters)
        return GeoPoint(g.lat2, g.lon2) // lon2 is already within [-180, 180]
    }

    /** Distance and departure bearing between two points. */
    fun inverse(a: GeoPoint, b: GeoPoint): InverseResult {
        val g = wgs84.Inverse(a.lat, a.lon, b.lat, b.lon)
        return InverseResult(
            distanceMeters = g.s12,
            initialBearingDeg = normalizeBearing(g.azi1),
        )
    }

    /** GeographicLib azimuths are (-180, 180]; UI/Location bearings are [0, 360). */
    private fun normalizeBearing(azi: Double): Double = (azi + 360.0) % 360.0
}
