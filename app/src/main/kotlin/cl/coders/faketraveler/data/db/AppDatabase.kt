package cl.coders.faketraveler.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [Bookmark::class, SavedRoute::class, RoutePoint::class],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun routeDao(): RouteDao
}
