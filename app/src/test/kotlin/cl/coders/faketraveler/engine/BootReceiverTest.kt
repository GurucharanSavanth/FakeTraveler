package cl.coders.faketraveler.engine

import android.app.Application
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import cl.coders.faketraveler.data.MockStateStore
import cl.coders.faketraveler.data.PersistedMockState
import cl.coders.faketraveler.data.SettingsStore
import cl.coders.faketraveler.engine.geo.GeoPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class BootReceiverTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val mockState = MockStateStore(app)

    private val settings = SettingsStore(app)
    private val mock = PersistedMockState.Fixed(GeoPoint(1.0, 2.0))

    private fun reboot() {
        val boots = Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, 0)
        Settings.Global.putInt(app.contentResolver, Settings.Global.BOOT_COUNT, boots + 1)
    }

    private fun resumed(): Boolean {
        val intent = shadowOf(app).nextStartedService ?: return false
        assertEquals(MockEngineService::class.java.name, intent.component?.className)
        assertNull("anything else would start a different mock", intent.action)
        return true
    }

    @Test
    fun `a reboot resumes only when opted in, and otherwise ends the mock for good`() = runBlocking {
        mockState.save(mock)
        reboot()
        settings.setResumeOnBoot(true)
        BootReceiver().resumeOrForget(app, updated = false)
        assertTrue(resumed())

        settings.setResumeOnBoot(false)
        BootReceiver().resumeOrForget(app, updated = false)
        assertFalse(resumed())
        assertNull(mockState.state.first())
    }

    @Test
    fun `a mock started before the boot broadcast arrives is left alone`() = runBlocking {
        reboot()
        mockState.save(mock)
        for (optedIn in listOf(true, false)) {
            settings.setResumeOnBoot(optedIn)
            BootReceiver().resumeOrForget(app, updated = false)
            assertFalse(resumed())
            assertEquals(mock, mockState.state.first())
        }
    }

    @Test
    fun `an app update resumes a running mock, and does nothing without one`() = runBlocking {
        settings.setResumeOnBoot(false)
        mockState.save(mock)
        BootReceiver().resumeOrForget(app, updated = true)
        assertTrue(resumed())

        mockState.clear()
        BootReceiver().resumeOrForget(app, updated = true)
        assertFalse(resumed())
    }
}
