package cl.coders.faketraveler.ui

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import cl.coders.faketraveler.data.db.AppDatabase
import cl.coders.faketraveler.data.db.Bookmark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LibraryViewModelTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    private lateinit var vm: LibraryViewModel

    /** runBlocking parks the main thread, so viewModelScope must not depend on it. */
    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        vm = LibraryViewModel(context, db.bookmarkDao(), db.routeDao())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        db.close()
    }

    @Test
    fun `importing saves the points in order, and a bad file saves nothing`() = runBlocking {
        val gpx = """<gpx><rte><rtept lat="1" lon="1"/><rtept lat="2" lon="2"/></rte></gpx>"""
        assertEquals("", vm.import("walk", gpx.byteInputStream()))
        val bad = "<gpx>\n<wpt lat=\"99\" lon=\"0\"/></gpx>"
        assertEquals("Invalid coordinate (line 2)", vm.import("bad", bad.byteInputStream()))
        val route = db.routeDao().observeRoutes().first().single()
        assertEquals("walk", route.name)
        assertEquals(listOf(1.0, 2.0), db.routeDao().pointsFor(route.id).map { it.lat })
    }

    @Test
    fun `undo brings back a route with its points and a bookmark under the same id`() = runBlocking {
        val gpx = """<gpx><rte><rtept lat="1" lon="1"/><rtept lat="2" lon="2"/></rte></gpx>"""
        vm.import("walk", gpx.byteInputStream())
        val route = db.routeDao().observeRoutes().first().single()
        vm.delete(route)
        vm.deleted.first { it != null }
        assertTrue(db.routeDao().observeRoutes().first().isEmpty())
        vm.onDeletedShown(undo = true)
        assertEquals(route, withTimeout(5_000L) { db.routeDao().observeRoutes().first { it.isNotEmpty() } }.single())
        assertEquals(2, db.routeDao().pointsFor(route.id).size)

        val id = db.bookmarkDao().insert(Bookmark(name = "b", lat = 1.0, lon = 2.0))
        val bookmark = db.bookmarkDao().observeAll().first().single()
        vm.delete(bookmark)
        vm.deleted.first { it?.name == "b" }
        vm.onDeletedShown(undo = true)
        assertEquals(id, withTimeout(5_000L) { db.bookmarkDao().observeAll().first { it.isNotEmpty() } }.single().id)
    }
}
