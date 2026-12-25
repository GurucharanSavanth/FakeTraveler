package cl.coders.faketraveler.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import cl.coders.faketraveler.data.MockStateStore
import cl.coders.faketraveler.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Resumes the mock after a reboot, if the user opted in, and after an update of this app. Starts
 * the service directly because these broadcasts are exempt from the background-start ban; a
 * WorkManager job would not be.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val updated = intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        if (!updated && intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                resumeOrForget(context.applicationContext, updated)
            } finally {
                pending.finish()
            }
        }
    }

    internal suspend fun resumeOrForget(context: Context, updated: Boolean) {
        val mockState = MockStateStore(context)
        if (mockState.state.first() == null) return
        when {
            // Already running if started before the boot broadcast arrived, which can take a while.
            !mockState.isFromEarlierBoot() -> if (updated) MockEngineService.resume(context)
            SettingsStore(context).settings.first().resumeOnBoot -> MockEngineService.resume(context)
            // The reboot ended this mock; it must not reappear after a later one.
            else -> mockState.clear()
        }
    }
}
