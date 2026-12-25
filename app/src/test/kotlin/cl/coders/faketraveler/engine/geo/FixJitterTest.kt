package cl.coders.faketraveler.engine.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class FixJitterTest {

    @Test
    fun `sigma zero returns the exact input point`() {
        val jitter = FixJitter(seed = 42L)
        val p = GeoPoint(48.858370, 2.294480)
        assertEquals(p, jitter.apply(p, sigmaMeters = 0.0))
    }

    @Test
    fun `jittered points have RMS radial error close to sigma root two`() {
        val jitter = FixJitter(seed = 42L)
        val p = GeoPoint(48.858370, 2.294480)
        val sigma = 10.0
        val n = 4000
        var sumSq = 0.0
        repeat(n) {
            val q = jitter.apply(p, sigma)
            val d = GeoMath.inverse(p, q).distanceMeters
            sumSq += d * d
        }
        // dN, dE ~ N(0, sigma^2) independent => E[d^2] = 2 sigma^2 => RMS = sigma*sqrt(2) ~ 14.142
        val rms = sqrt(sumSq / n)
        assertTrue("rms=$rms", rms > sigma * 1.30 && rms < sigma * 1.55)
    }

    @Test
    fun `reported accuracy never claims better than the jitter`() {
        assertEquals(5f, FixJitter().coherentAccuracy(5f, sigmaMeters = 1.0))
        assertEquals(20f, FixJitter().coherentAccuracy(5f, sigmaMeters = 10.0))
    }
}
