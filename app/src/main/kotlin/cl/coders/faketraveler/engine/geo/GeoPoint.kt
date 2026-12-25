package cl.coders.faketraveler.engine.geo

/** A WGS84 coordinate. Construction validates ranges — invalid input is a programmer error. */
data class GeoPoint(val lat: Double, val lon: Double) {
    init {
        require(lat in LAT_RANGE) { "lat $lat outside [-90, 90]" }
        require(lon in LON_RANGE) { "lon $lon outside [-180, 180]" }
    }

    companion object {
        val LAT_RANGE = -90.0..90.0
        val LON_RANGE = -180.0..180.0

        /** For untrusted input: null when a value is missing, NaN or out of range. */
        fun orNull(lat: Double?, lon: Double?): GeoPoint? {
            if (lat == null || lon == null) return null
            return if (lat in LAT_RANGE && lon in LON_RANGE) GeoPoint(lat, lon) else null
        }
    }
}

/** "48.858370, 2.294480" — always a dot, whatever the locale, so it pastes back in. */
fun GeoPoint.format(): String = String.format(java.util.Locale.ROOT, "%.6f, %.6f", lat, lon)
