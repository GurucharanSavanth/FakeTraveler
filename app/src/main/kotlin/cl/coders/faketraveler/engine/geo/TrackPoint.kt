package cl.coders.faketraveler.engine.geo

/** A route vertex: coordinate plus optional elevation in meters. */
data class TrackPoint(val point: GeoPoint, val ele: Double? = null)
