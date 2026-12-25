package cl.coders.faketraveler.engine.geo

/** Parses shared or pasted text into a GeoPoint: "lat, lng", geo: URIs, Google Maps URLs. */
object CoordinateParser {
    private const val LAT = """([+-]?\d{1,2}(?:\.\d+)?)"""
    private const val LON = """([+-]?\d{1,3}(?:\.\d+)?)"""

    private const val SPACE = """(?:\s|%20|\+)*"""
    private const val ZERO = """0(?:\.0+)?"""

    // Order matters: "geo:0,0?q=48.85,2.29(Label)" is Android's standard labelled pin, and there
    // the query holds the real point while the path is a placeholder.
    private val PATTERNS = listOf(
        // The pair must fill the query: "q=10,25th Avenue" is an address, not a coordinate.
        """[?&](?:q|query)=$LAT(?:,|%2C)$SPACE$LON(?=$SPACE(?:$|[&#(]|%28))""",
        // "geo:0,0?q=Some+address" asks for a search, which needs a geocoder; it is not null island.
        """^geo:(?!$ZERO,$ZERO\?(?:.*&)?q=)$LAT,$LON(?:[,?;].*)?$""",
        """/@$LAT,$LON[,/]""",
        """^$LAT[,;\s]+$LON$""",
    ).map { Regex(it, RegexOption.IGNORE_CASE) }

    fun parse(text: String): GeoPoint? {
        val match = PATTERNS.firstNotNullOfOrNull { it.find(text.trim()) } ?: return null
        val (lat, lon) = match.destructured
        return GeoPoint.orNull(lat.toDoubleOrNull(), lon.toDoubleOrNull())
    }
}
