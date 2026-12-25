package cl.coders.faketraveler.ui

import android.app.AppOpsManager
import android.app.Application
import android.location.LocationManager
import android.os.Looper
import android.os.Process
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import cl.coders.faketraveler.data.MockStateStore
import cl.coders.faketraveler.data.PersistedMockState
import cl.coders.faketraveler.data.SettingsStore
import cl.coders.faketraveler.data.db.AppDatabase
import cl.coders.faketraveler.engine.EngineState
import cl.coders.faketraveler.engine.FakeLocationManager
import cl.coders.faketraveler.engine.MockEngine
import cl.coders.faketraveler.engine.MockEngineService
import cl.coders.faketraveler.engine.TestProviderManager
import cl.coders.faketraveler.engine.geo.GeoPoint
import cl.coders.faketraveler.ui.main.MainViewModel
import cl.coders.faketraveler.ui.main.MockMode
import cl.coders.faketraveler.ui.main.MockSheet
import cl.coders.faketraveler.ui.main.toBundle
import cl.coders.faketraveler.ui.main.toMainUiState
import cl.coders.faketraveler.ui.theme.FakeTravelerTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The sheet and its real ViewModel together: what the user types and presses, and what starts. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [FakeLocationManager::class])
class MockSheetTest {
    @get:Rule
    val compose = createComposeRule()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val locationManager = app.getSystemService(LocationManager::class.java)
    private val opened = mutableListOf<Screen>()
    private val saved = MockStateStore(app)
    private val savedState = SavedStateHandle()
    private lateinit var db: AppDatabase
    private lateinit var engine: MockEngine
    private lateinit var vm: MainViewModel

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        runBlocking {
            saved.save(PersistedMockState.Fixed(GeoPoint(5.0, 6.0))) // becomes the last point
            saved.clear()
        }
        val providers = TestProviderManager(locationManager)
        engine = MockEngine(providers, SettingsStore(app), saved, db.routeDao(), { 0L }, { 0L })
        vm = MainViewModel(app, engine, saved, db.routeDao(), db.bookmarkDao(), savedState)
        compose.setContent { FakeTravelerTheme { MockSheet(vm, onOpen = { opened += it }) } }
        await { vm.state.value.latText == "5" } // offered again on opening
    }

    @After
    fun tearDown() = db.close()

    /** compose.waitUntil alone does not run what the stores and database post back to the main thread. */
    private fun await(condition: () -> Boolean) = compose.waitUntil(5_000L) {
        shadowOf(Looper.getMainLooper()).idle()
        condition()
    }

    private fun setMockApp(selected: Boolean) {
        val mode = if (selected) AppOpsManager.MODE_ALLOWED else AppOpsManager.MODE_ERRORED
        shadowOf(app.getSystemService(AppOpsManager::class.java))
            .setMode(AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), app.packageName, mode)
        shadowOf(locationManager).setLocationEnabled(true)
    }

    @Test
    fun `start needs valid coordinates`() {
        compose.onNodeWithTag("lat").performTextReplacement("")
        compose.onNodeWithTag("start-stop").assertIsNotEnabled()
        compose.onNodeWithTag("lat").performTextReplacement("95")
        compose.onNodeWithTag("lon").performTextReplacement("10")
        compose.onNodeWithTag("lat").assertTextContains("-90 to 90")
        compose.onNodeWithTag("start-stop").assertIsNotEnabled()
        compose.onNodeWithTag("lat").performTextReplacement("-33.5")
        compose.onNodeWithTag("start-stop").assertIsEnabled()
    }

    @Test
    fun `pasting a pair fills both fields, typing a decimal comma does not`() {
        compose.onNodeWithTag("lat").performTextReplacement("https://maps.google.com/?q=40.7128,-74.0060")
        compose.runOnIdle { assertEquals(GeoPoint(40.7128, -74.006), vm.state.value.point) }
        // About as long as what it replaces, so length alone cannot tell this is a paste.
        compose.onNodeWithTag("lat").performTextReplacement("1.5, 2.5")
        compose.runOnIdle { assertEquals(GeoPoint(1.5, 2.5), vm.state.value.point) }

        compose.onNodeWithTag("lat").performTextReplacement("")
        for (key in "48,8") compose.onNodeWithTag("lat").performTextInput(key.toString())
        compose.runOnIdle {
            assertEquals("48.8", vm.state.value.latText)
            assertEquals("2.5", vm.state.value.lonText)
        }
    }

    @Test
    fun `start opens setup until this is the mock app, then starts the service`() {
        compose.runOnIdle { vm.onMapLongPress(GeoPoint(1.5, 2.5)) }
        setMockApp(selected = false)
        compose.onNodeWithTag("start-stop").performClick()
        compose.runOnIdle {
            assertEquals(listOf(Screen.SETUP), opened)
            assertNull(shadowOf(app).nextStartedService)
        }
        setMockApp(selected = true)
        compose.onNodeWithTag("start-stop").performClick()
        compose.runOnIdle {
            val intent = shadowOf(app).nextStartedService
            assertEquals(MockEngineService::class.java.name, intent.component?.className)
            assertEquals(1.5, intent.getDoubleExtra("lat", 0.0), 0.0)
        }
    }

    @Test
    fun `route mode collects taps and needs two`() {
        compose.onNodeWithTag("mode-ROUTE").performClick()
        compose.runOnIdle { vm.onMapTap(GeoPoint(1.0, 1.0)) }
        compose.onNodeWithTag("start-stop").assertIsNotEnabled()
        compose.runOnIdle { vm.onMapTap(GeoPoint(2.0, 2.0)) }
        compose.onNodeWithTag("start-stop").assertIsEnabled()
    }

    @Test
    fun `a link without coordinates says so`() {
        compose.runOnIdle { vm.openLink("geo:0,0?q=Eiffel+Tower") }
        compose.onNodeWithTag("error").assertExists()
        compose.runOnIdle { vm.openLink("geo:48.85,2.29") }
        compose.onNodeWithTag("error").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(MockMode.FIXED, vm.state.value.mode)
            assertTrue(vm.state.value.focus.isNotEmpty())
        }
    }

    @Test
    fun `route mode saves what was tapped once, and not with a broken speed`() {
        setMockApp(selected = true)
        compose.runOnIdle {
            vm.setMode(MockMode.ROUTE)
            vm.onMapTap(GeoPoint(1.0, 1.0))
            vm.onMapTap(GeoPoint(2.0, 2.0))
        }
        compose.onNodeWithTag("speed").performTextReplacement("")
        compose.onNodeWithTag("start-stop").assertIsNotEnabled()
        compose.onNodeWithTag("speed").performTextReplacement("36")
        repeat(2) {
            compose.onNodeWithTag("start-stop").performClick()
            await { shadowOf(app).peekNextStartedService() != null }
            val id = shadowOf(app).nextStartedService.getLongExtra("route_id", -1L)
            val route = runBlocking { db.routeDao().observeRoutes().first() }.single()
            assertEquals(route.id, id)
            assertEquals(10.0, route.speedMps, 1e-9)
        }
    }

    @Test
    fun `while live it offers stop, and apply only once the target has changed`() {
        setMockApp(selected = true)
        compose.onNodeWithTag("start-stop").performClick()
        shadowOf(app).nextStartedService
        val scope = CoroutineScope(Dispatchers.Main)
        scope.launch { engine.runFixed(GeoPoint(5.0, 6.0)) }
        await { engine.state.value is EngineState.Running }
        compose.onNodeWithTag("start-stop").assertTextContains("Stop")
        compose.onNodeWithTag("apply").assertDoesNotExist()
        compose.onNodeWithTag("lat").performTextReplacement("8")
        compose.onNodeWithTag("apply").performClick()
        compose.runOnIdle { assertEquals(8.0, shadowOf(app).nextStartedService.getDoubleExtra("lat", 0.0), 0.0) }
        scope.cancel()
    }

    @Test
    fun `what was typed and tapped survives the process`() {
        compose.runOnIdle {
            vm.setMode(MockMode.ROUTE)
            vm.onMapTap(GeoPoint(1.0, 1.5))
            vm.onMapTap(GeoPoint(2.0, 2.5))
            vm.setSpeed(9.0)
        }
        val restored = vm.state.value.toBundle().toMainUiState()
        assertEquals(vm.state.value.copy(focus = emptyList()), restored)
    }

    @Test
    fun `opening the app picks up a mock that outlived its process`() {
        runBlocking { saved.save(PersistedMockState.Fixed(GeoPoint(5.0, 6.0))) }
        val reopened = MainViewModel(app, engine, saved, db.routeDao(), db.bookmarkDao(), SavedStateHandle())
        await { reopened.state.value.started != null }
        assertNull(shadowOf(app).nextStartedService.action)
        assertEquals("nothing new to apply", reopened.state.value.request, reopened.state.value.started)
        runBlocking { saved.clear() }
    }
}
