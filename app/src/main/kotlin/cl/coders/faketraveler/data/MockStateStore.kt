package cl.coders.faketraveler.data

import android.content.Context
import android.provider.Settings
import android.util.Log
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import cl.coders.faketraveler.engine.geo.GeoPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** What must survive process death or a reboot for the mock to resume. */
sealed interface PersistedMockState {
    data class Fixed(val point: GeoPoint) : PersistedMockState

    /** Times are elapsedRealtimeNanos, so they are only meaningful within one boot. */
    data class Route(
        val routeId: Long,
        val startedAtNanos: Long,
        val pausedAtNanos: Long? = null,
    ) : PersistedMockState
}

// A corrupt file must read as "nothing to resume": throwing here would kill every collector.
private val Context.mockStateDataStore by preferencesDataStore(
    name = "mock_state",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

@Singleton
class MockStateStore @Inject constructor(@param:ApplicationContext private val context: Context) {
    private object Keys {
        val LAT = doublePreferencesKey("lat")
        val LON = doublePreferencesKey("lon")
        val ROUTE_ID = longPreferencesKey("route_id")
        val STARTED_AT = longPreferencesKey("started_at_nanos")
        val PAUSED_AT = longPreferencesKey("paused_at_nanos")
        val BOOT = intPreferencesKey("boot_count")
        val LAST_LAT = doublePreferencesKey("last_lat")
        val LAST_LON = doublePreferencesKey("last_lon")
    }

    val state: Flow<PersistedMockState?> = context.mockStateDataStore.data.map { p ->
        val routeId = p[Keys.ROUTE_ID]
        val startedAt = p[Keys.STARTED_AT]
        if (routeId != null && startedAt != null) {
            PersistedMockState.Route(routeId, startedAt, p[Keys.PAUSED_AT])
        } else {
            p.point(Keys.LAT, Keys.LON)?.let(PersistedMockState::Fixed)
        }
    }

    /** The last fixed point mocked. Outlives [clear], so the app can offer it again. */
    val lastPoint: Flow<GeoPoint?> = context.mockStateDataStore.data.map { it.point(Keys.LAST_LAT, Keys.LAST_LON) }

    /** Whether the saved mock predates the last reboot. */
    suspend fun isFromEarlierBoot(): Boolean = context.mockStateDataStore.data.first()[Keys.BOOT] != bootCount()

    private fun bootCount() = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)

    suspend fun save(state: PersistedMockState) {
        edit { p ->
            ACTIVE_KEYS.forEach { p.remove(it) }
            p[Keys.BOOT] = bootCount()
            when (state) {
                is PersistedMockState.Fixed -> {
                    p[Keys.LAT] = state.point.lat
                    p[Keys.LON] = state.point.lon
                    p[Keys.LAST_LAT] = state.point.lat
                    p[Keys.LAST_LON] = state.point.lon
                }
                is PersistedMockState.Route -> {
                    p[Keys.ROUTE_ID] = state.routeId
                    p[Keys.STARTED_AT] = state.startedAtNanos
                    state.pausedAtNanos?.let { p[Keys.PAUSED_AT] = it }
                }
            }
        }
    }

    suspend fun clear() {
        edit { p -> ACTIVE_KEYS.forEach { p.remove(it) } }
    }

    /** With a full disk the mock cannot be resumed later, but it must not die now because of it. */
    private suspend fun edit(change: (MutablePreferences) -> Unit) {
        try {
            context.mockStateDataStore.edit { change(it) }
        } catch (e: IOException) {
            Log.w("MockStateStore", "mock state not saved", e)
        }
    }

    private fun Preferences.point(lat: Preferences.Key<Double>, lon: Preferences.Key<Double>): GeoPoint? =
        GeoPoint.orNull(this[lat], this[lon])

    private companion object {
        val ACTIVE_KEYS = listOf(Keys.LAT, Keys.LON, Keys.ROUTE_ID, Keys.STARTED_AT, Keys.PAUSED_AT)
    }
}
