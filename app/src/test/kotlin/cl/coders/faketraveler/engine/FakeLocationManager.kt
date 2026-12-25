package cl.coders.faketraveler.engine

import android.content.Context
import android.location.Location
import android.location.LocationManager
import androidx.test.core.app.ApplicationProvider
import org.robolectric.annotation.ClassName
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowLocationManager

/** Robolectric ignores test-provider calls. This one keeps to Android's rules for them. */
@Implements(LocationManager::class)
class FakeLocationManager : ShadowLocationManager() {
    /** Provider name to the last location pushed to it. */
    val providers = linkedMapOf<String, Location?>()

    /** Every provider ever added, in order. */
    val added = mutableListOf<String>()

    /** The provider whose registration Android refuses, as if this were not the mock app. */
    var refuse: String? = null

    /** Robolectric only dispatches here if the platform type is named rather than used. */
    @Suppress("UnusedParameter")
    @Implementation(minSdk = 31)
    fun addTestProvider(
        name: String,
        @ClassName("android.location.provider.ProviderProperties") properties: Any,
    ) = add(name)

    @Suppress("LongParameterList", "UnusedParameter")
    @Implementation
    fun addTestProvider(
        name: String,
        network: Boolean,
        satellite: Boolean,
        cell: Boolean,
        cost: Boolean,
        altitude: Boolean,
        speed: Boolean,
        bearing: Boolean,
        power: Int,
        accuracy: Int,
    ) = add(name)

    private fun add(name: String) {
        if (name == refuse) throw SecurityException("not allowed to mock location")
        require(name !in providers) { "provider \"$name\" already exists" }
        providers[name] = null
        added += name
    }

    @Implementation
    fun removeTestProvider(name: String) {
        require(name in providers) { "provider \"$name\" unknown" }
        providers.remove(name)
    }

    @Implementation
    fun setTestProviderEnabled(name: String, enabled: Boolean) = require(enabled && name in providers)

    @Implementation
    fun setTestProviderLocation(name: String, location: Location) {
        require(name in providers) { "$name is not a test provider" }
        providers[name] = location
    }

    companion object {
        fun get(context: Context = ApplicationProvider.getApplicationContext()): FakeLocationManager =
            Shadow.extract(context.getSystemService(LocationManager::class.java))
    }
}
