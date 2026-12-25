package cl.coders.faketraveler.engine

import cl.coders.faketraveler.engine.geo.GeoMath
import cl.coders.faketraveler.engine.geo.GeoPoint
import cl.coders.faketraveler.engine.geo.TrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutePlayerTest {
    private val start = GeoPoint(0.0, 0.0)
    private val line = listOf(TrackPoint(start, ele = 100.0), TrackPoint(GeoPoint(0.0, 1.0), ele = 200.0))
    private val total = GeoMath.inverse(line[0].point, line[1].point).distanceMeters

    /** Speed is one full length per second, so elapsed milliseconds read as thousandths of the route. */
    private fun lapPerSecond(loop: Boolean, reverse: Boolean) = RoutePlayer(line, total, loop, reverse)

    private fun fromStart(p: RoutePlayer.Position) = GeoMath.inverse(start, p.point).distanceMeters

    @Test
    fun `starts on the first point, heading along the route`() {
        val pos = RoutePlayer(line, speedMps = 100.0, loop = false, reverse = false).positionAt(0L)
        assertEquals(start, pos.point)
        assertEquals(90.0, pos.bearingDeg, 1e-6)
        assertFalse(pos.finished)
    }

    @Test
    fun `advances exactly speed times time and interpolates elevation`() {
        val pos = RoutePlayer(line, speedMps = 100.0, loop = false, reverse = false).positionAt(50_000L)
        assertEquals(5_000.0, fromStart(pos), 0.001)
        assertEquals(100.0 + 100.0 * 5_000.0 / total, pos.ele!!, 1e-6)
    }

    @Test
    fun `one-way finishes on the last point`() {
        val pos = lapPerSecond(loop = false, reverse = false).positionAt(5_000L)
        assertEquals(1.0, pos.point.lon, 1e-9)
        assertEquals(90.0, pos.bearingDeg, 1e-6)
        assertTrue(pos.finished)
    }

    @Test
    fun `loop starts over`() {
        val pos = lapPerSecond(loop = true, reverse = false).positionAt(1_250L)
        assertEquals(total * 0.25, fromStart(pos), 1.0)
        assertFalse(pos.finished)
    }

    @Test
    fun `return trip comes back facing the other way and ends at the start`() {
        val player = lapPerSecond(loop = false, reverse = true)
        val back = player.positionAt(1_250L)
        assertEquals(total * 0.75, fromStart(back), 1.0)
        assertEquals(270.0, back.bearingDeg, 1e-6)
        assertFalse(back.finished)

        val end = player.positionAt(2_000L)
        assertEquals(0.0, fromStart(end), 1e-6)
        assertTrue(end.finished)
    }

    @Test
    fun `turns the corner into the right segment`() {
        val corner = GeoPoint(0.0, 0.1)
        val track = listOf(start, corner, GeoPoint(0.1, 0.1)).map { TrackPoint(it) }
        val toCorner = GeoMath.inverse(start, corner).distanceMeters
        val pos = RoutePlayer(track, 100.0, loop = false, reverse = false)
            .positionAt(((toCorner + 500.0) * 10.0).toLong())
        assertEquals(500.0, GeoMath.inverse(corner, pos.point).distanceMeters, 0.2)
        assertEquals(0.0, pos.bearingDeg, 1e-6)
    }

    @Test
    fun `repeated points neither crash nor stall`() {
        val still = List(3) { TrackPoint(start) }
        assertTrue(RoutePlayer(still, 1.0, loop = false, reverse = true).positionAt(10L).finished)
        assertEquals(start, RoutePlayer(still, 1.0, loop = true, reverse = false).positionAt(10L).point)

        val doubled = listOf(line[0], line[0], line[1], line[1])
        assertEquals(1.0, RoutePlayer(doubled, total, loop = false, reverse = false).positionAt(1_000L).point.lon, 1e-9)
    }

    @Test
    fun `heading follows the curve of a long leg`() {
        // Due east along the 50th parallel is not a geodesic: it leaves north of east, is level
        // half-way, and arrives south of east by the same angle.
        val leg = listOf(GeoPoint(50.0, 0.0), GeoPoint(50.0, 90.0)).map { TrackPoint(it) }
        val length = GeoMath.inverse(leg[0].point, leg[1].point).distanceMeters
        val player = RoutePlayer(leg, length, loop = false, reverse = false)
        val departure = player.positionAt(0L).bearingDeg
        assertTrue(departure < 60.0)
        assertEquals(90.0, player.positionAt(500L).bearingDeg, 1e-3)
        assertEquals(180.0 - departure, player.positionAt(1_000L).bearingDeg, 1e-6)
    }
}
