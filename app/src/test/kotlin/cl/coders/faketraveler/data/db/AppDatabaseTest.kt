package cl.coders.faketraveler.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppDatabaseTest {
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `bookmark insert, observe, delete`() = runTest {
        val id = db.bookmarkDao().insert(
            Bookmark(name = "Eiffel", lat = 48.858370, lon = 2.294480),
        )
        val all = db.bookmarkDao().observeAll().first()
        assertEquals(1, all.size)
        assertEquals("Eiffel", all[0].name)
        db.bookmarkDao().deleteById(id)
        assertTrue(db.bookmarkDao().observeAll().first().isEmpty())
    }

    @Test
    fun `route with points round-trips ordered by seq`() = runTest {
        val routeId = db.routeDao().insertRoute(SavedRoute(name = "Walk", speedMps = 1.4))
        db.routeDao().insertPoints(
            listOf(
                RoutePoint(routeId = routeId, seq = 1, lat = 1.0, lon = 1.1, ele = null),
                RoutePoint(routeId = routeId, seq = 0, lat = 0.0, lon = 0.1, ele = 12.0),
            ),
        )
        val points = db.routeDao().pointsFor(routeId)
        assertEquals(listOf(0, 1), points.map { it.seq })
        assertEquals(0.0, points[0].lat, 1e-12)
    }

    @Test
    fun `deleting a route cascades to its points`() = runTest {
        val routeId = db.routeDao().insertRoute(SavedRoute(name = "Gone", speedMps = 2.0))
        db.routeDao().insertPoints(listOf(RoutePoint(routeId = routeId, seq = 0, lat = 0.0, lon = 0.0, ele = null)))
        // Prove the point is actually there first — otherwise the cascade assertion is vacuous
        // and would pass even if FK enforcement were silently off.
        assertEquals(1, db.routeDao().pointsFor(routeId).size)
        db.routeDao().deleteRoute(routeId)
        assertTrue(db.routeDao().pointsFor(routeId).isEmpty())
    }

    @Test
    fun `insertRouteWithPoints stamps the route id onto points`() = runTest {
        val routeId = db.routeDao().insertRouteWithPoints(
            SavedRoute(name = "Atomic", speedMps = 1.4),
            listOf(
                RoutePoint(routeId = 0, seq = 0, lat = 0.0, lon = 0.0, ele = null),
                RoutePoint(routeId = 0, seq = 1, lat = 0.1, lon = 0.1, ele = 9.0),
            ),
        )
        val points = db.routeDao().pointsFor(routeId)
        assertEquals(2, points.size)
        assertTrue(points.all { it.routeId == routeId })
    }

    @Test
    fun `a failing point leaves no route behind`() = runTest {
        val clash = RoutePoint(id = 5, routeId = 0, seq = 0, lat = 0.0, lon = 0.0, ele = null)
        val result = runCatching {
            db.routeDao().insertRouteWithPoints(SavedRoute(name = "half", speedMps = 1.0), listOf(clash, clash))
        }
        assertTrue(result.isFailure)
        assertTrue(db.routeDao().observeRoutes().first().isEmpty())
    }
}
