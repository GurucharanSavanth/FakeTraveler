package cl.coders.faketraveler.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.coders.faketraveler.R
import cl.coders.faketraveler.data.db.Bookmark
import cl.coders.faketraveler.data.db.BookmarkDao
import cl.coders.faketraveler.data.db.RouteDao
import cl.coders.faketraveler.data.db.RoutePoint
import cl.coders.faketraveler.data.db.SavedRoute
import cl.coders.faketraveler.engine.geo.GpxParser
import cl.coders.faketraveler.ui.main.WALKING_MPS
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import javax.inject.Inject

/** A row just deleted, and how to bring it back. */
class Deleted(val name: String, val restore: suspend () -> Unit)

/** Saved bookmarks and routes. */
@HiltViewModel
class LibraryViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val bookmarkDao: BookmarkDao,
    private val routeDao: RouteDao,
) : ViewModel() {

    /** Null until the first read, so the empty message does not flash. */
    val bookmarks: StateFlow<List<Bookmark>?> = bookmarkDao.observeAll().stateWhileVisible()
    val routes: StateFlow<List<SavedRoute>?> = routeDao.observeRoutes().stateWhileVisible()

    private val _importError = MutableStateFlow<String?>(null)
    val importError: StateFlow<String?> = _importError.asStateFlow()

    private val _deleted = MutableStateFlow<Deleted?>(null)
    val deleted: StateFlow<Deleted?> = _deleted.asStateFlow()

    fun delete(bookmark: Bookmark) {
        viewModelScope.launch {
            bookmarkDao.deleteById(bookmark.id)
            _deleted.value = Deleted(bookmark.name) { bookmarkDao.insert(bookmark) }
        }
    }

    fun delete(route: SavedRoute) {
        viewModelScope.launch {
            val points = routeDao.pointsFor(route.id)
            routeDao.deleteRoute(route.id)
            _deleted.value = Deleted(route.name) { routeDao.insertRouteWithPoints(route, points) }
        }
    }

    fun onDeletedShown(undo: Boolean) {
        val deleted = _deleted.value ?: return
        _deleted.value = null
        if (undo) viewModelScope.launch { deleted.restore() }
    }

    fun update(route: SavedRoute) {
        viewModelScope.launch { routeDao.updateRoute(route) }
    }

    fun import(uri: Uri) {
        viewModelScope.launch {
            _importError.value = withContext(Dispatchers.IO) {
                // Any app can be the file's provider, so any exception can come out of it.
                runCatching {
                    context.contentResolver.openInputStream(uri)!!.use { import(displayName(uri), it) }
                }.getOrElse {
                    if (it is CancellationException) throw it
                    Log.w("LibraryViewModel", "import failed", it)
                    context.getString(R.string.gpx_unreadable)
                }
            }.ifEmpty { null }
        }
    }

    /** Saves the route, or returns what is wrong with it. Empty means saved. */
    internal suspend fun import(name: String, input: InputStream): String =
        when (val result = GpxParser.parse(input)) {
            is GpxParser.Result.Error -> describe(result)
            is GpxParser.Result.Success -> {
                routeDao.insertRouteWithPoints(
                    SavedRoute(name = name, speedMps = WALKING_MPS, createdAtMillis = System.currentTimeMillis()),
                    result.points.mapIndexed { i, p ->
                        RoutePoint(routeId = 0, seq = i, lat = p.point.lat, lon = p.point.lon, ele = p.ele)
                    },
                )
                ""
            }
        }

    private fun describe(error: GpxParser.Result.Error): String {
        val reason = when (error.reason) {
            GpxParser.Reason.MALFORMED -> context.getString(R.string.gpx_malformed)
            GpxParser.Reason.BAD_COORDINATE -> context.getString(R.string.gpx_bad_coordinate)
            GpxParser.Reason.TOO_FEW_POINTS -> context.getString(R.string.gpx_too_few)
            GpxParser.Reason.TOO_MANY_POINTS -> context.getString(R.string.gpx_too_many, GpxParser.MAX_POINTS)
        }
        return error.line?.let { context.getString(R.string.gpx_line, reason, it) } ?: reason
    }

    /** A document URI carries no usable path, so the file name has to be asked for. */
    private fun displayName(uri: Uri): String {
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
        return name?.removeSuffix(".gpx")?.ifBlank { null } ?: context.getString(R.string.imported_route)
    }

    private fun <T> Flow<T>.stateWhileVisible(): StateFlow<T?> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
