package cl.coders.faketraveler.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class Settings(
    val tickIntervalMs: Long = 1_000L,
    val jitterSigmaMeters: Double = 0.0,
    val baseAccuracyMeters: Float = 5f,
    val altitudeMeters: Double = 0.0,
    val resumeOnBoot: Boolean = false,
)

private val Context.settingsDataStore by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

@Singleton
class SettingsStore @Inject constructor(@param:ApplicationContext private val context: Context) {
    private object Keys {
        val TICK_MS = longPreferencesKey("tick_interval_ms")
        val SIGMA_M = doublePreferencesKey("jitter_sigma_m")
        val ACCURACY_M = floatPreferencesKey("base_accuracy_m")
        val ALTITUDE_M = doublePreferencesKey("altitude_m")
        val RESUME_ON_BOOT = booleanPreferencesKey("resume_on_boot")
    }

    val settings: Flow<Settings> = context.settingsDataStore.data.map { p ->
        val default = Settings()
        Settings(
            tickIntervalMs = p[Keys.TICK_MS] ?: default.tickIntervalMs,
            jitterSigmaMeters = p[Keys.SIGMA_M] ?: default.jitterSigmaMeters,
            baseAccuracyMeters = p[Keys.ACCURACY_M] ?: default.baseAccuracyMeters,
            altitudeMeters = p[Keys.ALTITUDE_M] ?: default.altitudeMeters,
            resumeOnBoot = p[Keys.RESUME_ON_BOOT] ?: default.resumeOnBoot,
        )
    }

    suspend fun setTickIntervalMs(value: Long) =
        context.settingsDataStore.edit { it[Keys.TICK_MS] = value.coerceIn(TICK_MS_RANGE) }

    suspend fun setJitterSigmaMeters(value: Double) =
        context.settingsDataStore.edit { it[Keys.SIGMA_M] = value.coerceIn(SIGMA_M_RANGE) }

    suspend fun setBaseAccuracyMeters(value: Float) =
        context.settingsDataStore.edit { it[Keys.ACCURACY_M] = value.coerceIn(ACCURACY_M_RANGE) }

    suspend fun setAltitudeMeters(value: Double) =
        context.settingsDataStore.edit { it[Keys.ALTITUDE_M] = value.coerceIn(ALTITUDE_M_RANGE) }

    suspend fun setResumeOnBoot(value: Boolean) =
        context.settingsDataStore.edit { it[Keys.RESUME_ON_BOOT] = value }

    companion object {
        val TICK_MS_RANGE = 200L..60_000L
        val SIGMA_M_RANGE = 0.0..100.0
        val ACCURACY_M_RANGE = 1.0f..100.0f
        val ALTITUDE_M_RANGE = -500.0..10_000.0
    }
}
