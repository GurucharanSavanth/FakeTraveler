package cl.coders.faketraveler.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "routes")
data class SavedRoute(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val speedMps: Double,
    val loop: Boolean = false,
    val reverse: Boolean = false,
    val createdAtMillis: Long = 0,
)

@Entity(
    tableName = "route_points",
    foreignKeys = [
        ForeignKey(
            entity = SavedRoute::class,
            parentColumns = ["id"],
            childColumns = ["routeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("routeId")],
)
data class RoutePoint(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routeId: Long,
    val seq: Int,
    val lat: Double,
    val lon: Double,
    val ele: Double?,
)
