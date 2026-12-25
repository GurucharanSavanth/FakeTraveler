package cl.coders.faketraveler.di

import android.content.Context
import android.location.LocationManager
import android.os.SystemClock
import androidx.room.Room
import cl.coders.faketraveler.data.MockStateStore
import cl.coders.faketraveler.data.SettingsStore
import cl.coders.faketraveler.data.db.AppDatabase
import cl.coders.faketraveler.data.db.BookmarkDao
import cl.coders.faketraveler.data.db.RouteDao
import cl.coders.faketraveler.engine.MockEngine
import cl.coders.faketraveler.engine.TestProviderManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        // v2.4 kept unrelated tables under this name at a higher schema version, so opening it
        // would crash. v3 starts fresh by design; this also drops v2's privacy-scan leftovers.
        context.deleteDatabase("faketraveler.db")
        return Room.databaseBuilder(context, AppDatabase::class.java, "library.db").build()
    }

    @Provides
    fun provideBookmarkDao(db: AppDatabase): BookmarkDao = db.bookmarkDao()

    @Provides
    fun provideRouteDao(db: AppDatabase): RouteDao = db.routeDao()

    /** One per process: the service drives it, the UI observes it. */
    @Provides
    @Singleton
    fun provideMockEngine(
        @ApplicationContext context: Context,
        settingsStore: SettingsStore,
        mockState: MockStateStore,
        routeDao: RouteDao,
    ) = MockEngine(
        sink = TestProviderManager(context.getSystemService(LocationManager::class.java)),
        settingsStore = settingsStore,
        mockState = mockState,
        routeDao = routeDao,
        elapsedNanos = SystemClock::elapsedRealtimeNanos,
        wallMillis = System::currentTimeMillis,
    )
}
