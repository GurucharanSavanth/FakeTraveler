package cl.coders.faketraveler.ui

import android.app.AppOpsManager
import android.content.Context
import android.location.LocationManager
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.location.LocationManagerCompat

data class SetupStatus(
    val developerOptions: Boolean,
    val mockApp: Boolean,
    val locationOn: Boolean,
    val notifications: Boolean,
) {
    /** Notifications are a convenience; Android runs the service without them. */
    val ready: Boolean get() = mockApp && locationOn

    companion object {
        fun read(context: Context) = SetupStatus(
            developerOptions = Settings.Global.getInt(
                context.contentResolver,
                Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
                0,
            ) == 1,
            mockApp = isMockApp(context),
            locationOn = LocationManagerCompat.isLocationEnabled(context.getSystemService(LocationManager::class.java)),
            notifications = NotificationManagerCompat.from(context).areNotificationsEnabled(),
        )

        /** The same app-op LocationManagerService checks before it accepts a test provider. */
        @Suppress("DEPRECATION") // the replacement needs API 29
        private fun isMockApp(context: Context): Boolean =
            context.getSystemService(AppOpsManager::class.java)
                .checkOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), context.packageName) ==
                AppOpsManager.MODE_ALLOWED
    }
}
