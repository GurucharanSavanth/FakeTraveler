package cl.coders.faketraveler.engine.geo

import cl.coders.faketraveler.engine.geo.GpxParser.Reason
import cl.coders.faketraveler.engine.geo.GpxParser.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GpxParserTest {
    private fun parse(xml: String) = GpxParser.parse(xml.byteInputStream())
    private fun points(xml: String) = (parse(xml) as Result.Success).points

    private val track = """
        <?xml version="1.0" encoding="UTF-8"?>
        <gpx version="1.1" creator="test">
          <wpt lat="9" lon="9"/>
          <trk><name>T</name><trkseg>
            <trkpt lat="48.0" lon="2.0"><time>x</time><ele> 35.0 </ele></trkpt>
            <trkpt lat="48.1" lon="2.1"/>
          </trkseg></trk>
        </gpx>
    """.trimIndent()

    @Test
    fun `prefers the track and reads optional elevation`() {
        val result = points(track)
        assertEquals(listOf(GeoPoint(48.0, 2.0), GeoPoint(48.1, 2.1)), result.map { it.point })
        assertEquals(35.0, result[0].ele!!, 1e-12)
        assertNull(result[1].ele)
    }

    @Test
    fun `falls back to a route and accepts prefixed tags`() {
        val route = """<g:gpx xmlns:g="x"><g:rte><g:rtept lat="1" lon="1"/><g:rtept lat="2" lon="2"/></g:rte></g:gpx>"""
        assertEquals(2, points(route).size)
    }

    @Test
    fun `bad coordinates report their line`() {
        assertEquals(Result.Error(Reason.BAD_COORDINATE, line = 5), parse(track.replace("48.0", "99.0")))
        assertEquals(Result.Error(Reason.BAD_COORDINATE, line = 5), parse(track.replace("48.0", "NaN")))
    }

    @Test
    fun `broken, empty and oversized files are errors, not exceptions`() {
        for (xml in listOf("<gpx><trk>", "not xml", "<gpx><trkpt lat=\"1\" lon=\"1\">")) {
            assertEquals(xml, Reason.MALFORMED, (parse(xml) as Result.Error).reason)
        }
        assertEquals(Result.Error(Reason.TOO_FEW_POINTS), parse("""<gpx><wpt lat="1" lon="1"/></gpx>"""))
        val huge = "<gpx>" + """<wpt lat="1" lon="1"/>""".repeat(GpxParser.MAX_POINTS + 1) + "</gpx>"
        assertEquals(Result.Error(Reason.TOO_MANY_POINTS), parse(huge))
    }

    @Test
    fun `undeclared prefixes, which real exporters produce, are tolerated`() {
        val gpx = """<gpx xsi:schemaLocation="x"><trk><trkseg>
            <trkpt lat="1" lon="1"><extensions><gpxtpx:hr>90</gpxtpx:hr></extensions></trkpt>
            <trkpt lat="2" lon="2"/></trkseg></trk></gpx>"""
        assertEquals(2, points(gpx).size)
    }
}
