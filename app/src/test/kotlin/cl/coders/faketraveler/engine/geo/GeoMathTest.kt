package cl.coders.faketraveler.engine.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoMathTest {

    @Test
    fun `one degree of longitude on the equator is exactly a pi over 180 meters`() {
        val r = GeoMath.inverse(GeoPoint(0.0, 0.0), GeoPoint(0.0, 1.0))
        // WGS84 a = 6378137 m -> 1 degree equatorial arc = 111319.4907932736 m
        assertEquals(111319.4907932736, r.distanceMeters, 1e-3)
        assertEquals(90.0, r.initialBearingDeg, 1e-9)
    }

    @Test
    fun `quarter meridian equator to pole is the canonical WGS84 value`() {
        val r = GeoMath.inverse(GeoPoint(0.0, 0.0), GeoPoint(90.0, 0.0))
        assertEquals(10001965.729, r.distanceMeters, 0.5)
        assertEquals(0.0, r.initialBearingDeg, 1e-9)
    }

    @Test
    fun `direct then inverse round-trips distance and azimuth`() {
        val start = GeoPoint(48.858370, 2.294480)
        for (azi in listOf(0.0, 37.5, 90.0, 180.0, 273.2)) {
            for (dist in listOf(1.0, 250.0, 5_000.0, 2_000_000.0)) {
                val end = GeoMath.direct(start, azi, dist)
                val back = GeoMath.inverse(start, end)
                assertEquals("azi=$azi dist=$dist", dist, back.distanceMeters, 1e-6)
                assertEquals("azi=$azi dist=$dist", azi, back.initialBearingDeg, 1e-7)
            }
        }
    }

    @Test
    fun `near-antipodal inverse converges to a finite plausible distance`() {
        val r = GeoMath.inverse(GeoPoint(0.0, 0.0), GeoPoint(0.5, 179.7))
        assertTrue(r.distanceMeters.isFinite())
        assertTrue(r.distanceMeters > 19_800_000.0 && r.distanceMeters < 20_100_000.0)
    }

    @Test
    fun `direct never returns longitude outside minus180 to 180`() {
        val end = GeoMath.direct(GeoPoint(10.0, 179.95), 90.0, 50_000.0)
        assertTrue(end.lon in -180.0..180.0)
    }
}
