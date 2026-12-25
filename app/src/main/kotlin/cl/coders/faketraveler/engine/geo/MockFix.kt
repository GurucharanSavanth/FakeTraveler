package cl.coders.faketraveler.engine.geo

/** One fully-specified mock location fix, provider-agnostic. */
data class MockFix(
    val point: GeoPoint,
    val altitudeMeters: Double,
    val accuracyMeters: Float,
    val bearingDeg: Float,
    val speedMps: Float,
    val timeMillis: Long,
    val elapsedRealtimeNanos: Long,
)
