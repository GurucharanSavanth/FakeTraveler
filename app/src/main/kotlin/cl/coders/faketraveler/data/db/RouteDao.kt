package cl.coders.faketraveler.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RouteDao {
    @Insert
    suspend fun insertRoute(route: SavedRoute): Long

    @Insert
    suspend fun insertPoints(points: List<RoutePoint>)

    /** One transaction, so a failed import leaves no route without its points. */
    @Transaction
    suspend fun insertRouteWithPoints(route: SavedRoute, points: List<RoutePoint>): Long {
        val routeId = insertRoute(route)
        insertPoints(points.map { it.copy(routeId = routeId) })
        return routeId
    }

    @Query("SELECT * FROM routes ORDER BY createdAtMillis DESC")
    fun observeRoutes(): Flow<List<SavedRoute>>

    @Query("SELECT * FROM routes WHERE id = :id")
    suspend fun routeById(id: Long): SavedRoute?

    @Query("SELECT * FROM route_points WHERE routeId = :routeId ORDER BY seq ASC")
    suspend fun pointsFor(routeId: Long): List<RoutePoint>

    @Update
    suspend fun updateRoute(route: SavedRoute)

    @Query("DELETE FROM routes WHERE id = :id")
    suspend fun deleteRoute(id: Long)
}
