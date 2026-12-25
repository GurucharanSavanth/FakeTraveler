package cl.coders.faketraveler.engine.geo

import java.util.Random

/**
 * Adds zero-mean Gaussian noise to a point: dN, dE ~ N(0, sigma^2) meters, applied
 * geodesically. sigma = 0 is a no-op (exact fixes, the default). Seedable for tests.
 */
class FixJitter(seed: Long = System.nanoTime()) {
    private val rng = Random(seed)

    fun apply(point: GeoPoint, sigmaMeters: Double): GeoPoint {
        if (sigmaMeters <= 0.0) return point
        val dNorth = rng.nextGaussian() * sigmaMeters
        val dEast = rng.nextGaussian() * sigmaMeters
        val distance = kotlin.math.hypot(dNorth, dEast)
        val bearing = Math.toDegrees(kotlin.math.atan2(dEast, dNorth))
        return GeoMath.direct(point, bearing, distance)
    }

    /**
     * Reported accuracy coherent with the jitter actually applied.
     * 2*sigma covers ~86.5% of radial (Rayleigh) error — label UI accordingly.
     */
    fun coherentAccuracy(baseAccuracyMeters: Float, sigmaMeters: Double): Float =
        maxOf(baseAccuracyMeters, (2.0 * sigmaMeters).toFloat())
}
