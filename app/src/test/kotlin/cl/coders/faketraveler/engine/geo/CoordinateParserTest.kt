package cl.coders.faketraveler.engine.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoordinateParserTest {

    @Test
    fun `parses plain decimal pair with comma`() {
        assertEquals(GeoPoint(48.8583, 2.2944), CoordinateParser.parse("48.8583, 2.2944"))
    }

    @Test
    fun `parses comma pair with no space and surrounding whitespace`() {
        // Most common clipboard paste shape (GeoHack, Wikipedia infoboxes).
        assertEquals(GeoPoint(48.8583, 2.2944), CoordinateParser.parse("48.8583,2.2944"))
        assertEquals(GeoPoint(48.8583, 2.2944), CoordinateParser.parse("  48.8583, 2.2944  "))
    }

    @Test
    fun `parses geo URI for null island`() {
        assertEquals(GeoPoint(0.0, 0.0), CoordinateParser.parse("geo:0,0"))
    }

    @Test
    fun `parses semicolon and whitespace separators`() {
        assertEquals(GeoPoint(-33.9, 151.2), CoordinateParser.parse("-33.9; 151.2"))
        assertEquals(GeoPoint(-33.9, 151.2), CoordinateParser.parse("-33.9 151.2"))
    }

    @Test
    fun `parses geo URI with and without query`() {
        assertEquals(GeoPoint(40.7128, -74.0060), CoordinateParser.parse("geo:40.7128,-74.0060"))
        assertEquals(GeoPoint(40.7128, -74.0060), CoordinateParser.parse("geo:40.7128,-74.0060?z=12"))
    }

    @Test
    fun `parses google maps URL formats`() {
        assertEquals(
            GeoPoint(48.858370, 2.294480),
            CoordinateParser.parse("https://www.google.com/maps/@48.858370,2.294480,15z"),
        )
        assertEquals(
            GeoPoint(48.858370, 2.294480),
            CoordinateParser.parse("https://maps.google.com/?q=48.858370,2.294480"),
        )
    }

    @Test
    fun `rejects out-of-range and garbage input`() {
        assertNull(CoordinateParser.parse("91.0, 10.0"))
        assertNull(CoordinateParser.parse("45.0, 181.0"))
        assertNull(CoordinateParser.parse("not coordinates"))
        assertNull(CoordinateParser.parse(""))
    }

    @Test
    fun `a labelled geo pin uses the query, not the 0,0 placeholder`() {
        val eiffel = GeoPoint(48.8583, 2.2944)
        assertEquals(eiffel, CoordinateParser.parse("geo:0,0?q=48.8583,2.2944(Eiffel Tower)"))
        assertEquals(eiffel, CoordinateParser.parse("geo:0,0?z=15&q=48.8583%2C2.2944"))
        assertEquals(eiffel, CoordinateParser.parse("https://www.google.com/maps/search/?api=1&query=48.8583%2C2.2944"))
    }

    @Test
    fun `an address search has no coordinates and must not become null island`() {
        assertNull(CoordinateParser.parse("geo:0,0?q=Eiffel+Tower"))
        // With a real position the query only refines it.
        assertEquals(GeoPoint(47.6, -122.3), CoordinateParser.parse("geo:47.6,-122.3?q=restaurants"))
    }

    @Test
    fun `an address that starts with numbers is not a coordinate`() {
        assertNull(CoordinateParser.parse("geo:0,0?q=12,1234+Main+Street"))
        assertNull(CoordinateParser.parse("geo:0.0,0.0?q=Eiffel+Tower"))
        assertEquals(GeoPoint(47.6, -122.3), CoordinateParser.parse("geo:47.6,-122.3?q=10,25th+Avenue"))
        assertEquals(GeoPoint(48.8583, 2.2944), CoordinateParser.parse("geo:0,0?q=48.8583%2C%202.2944"))
        assertEquals(GeoPoint(48.8583, 2.2944), CoordinateParser.parse("geo:0,0?q=48.8583,2.2944%28Paris%29&z=3"))
    }
}
