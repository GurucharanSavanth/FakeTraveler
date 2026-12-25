package cl.coders.faketraveler.ui.main

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cl.coders.faketraveler.engine.geo.GeoPoint
import kotlinx.coroutines.delay
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleOpacity
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.MultiPoint
import org.maplibre.geojson.Point

/** Any MapLibre style URL works here. */
private const val STYLE_URL = "https://tiles.openfreemap.org/styles/dark"

private const val BLANK_COLOR = 0xFF161B22.toInt()
private const val ACCENT = "#00E58F"
private const val DARK = "#04140C"
private const val TRACK = "ft-track"
private const val DOTS = "ft-dots"
private const val TARGET = "ft-target"
private const val LIVE = "ft-live"

/** Space the sheet and chips take from the map, in pixels. */
data class MapInsets(val top: Int, val bottom: Int, val side: Int)

data class MapContent(
    /** The point in the form, not yet mocked. */
    val target: GeoPoint? = null,
    /** Where the device currently claims to be. */
    val live: GeoPoint? = null,
    val track: List<GeoPoint> = emptyList(),
    val dots: List<GeoPoint> = emptyList(),
    val focus: List<GeoPoint> = emptyList(),
)

class MapCallbacks(
    val onTap: (GeoPoint) -> Unit,
    val onLongPress: (GeoPoint) -> Unit,
    val onFocused: () -> Unit,
    val onOffline: (Boolean) -> Unit,
)

/** Bump [attempt] to fetch the style again after it failed. */
@Composable
fun MockMap(content: MapContent, callbacks: MapCallbacks, insets: MapInsets, attempt: Int, modifier: Modifier) {
    val camera = rememberSaveable { Bundle() } // survives navigation and rotation
    val view = rememberMapView(camera)
    val latest by rememberUpdatedState(callbacks)
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }

    AndroidView(factory = { view }, modifier = modifier)

    LaunchedEffect(view) {
        view.addOnDidFailLoadingMapListener { if (style == null) latest.onOffline(true) }
        view.getMapAsync {
            it.addOnMapClickListener { at -> at.toGeoPoint()?.let(latest.onTap) != null }
            it.addOnMapLongClickListener { at -> at.toGeoPoint()?.let(latest.onLongPress) != null }
            map = it
        }
    }
    LaunchedEffect(map, attempt) {
        val target = map ?: return@LaunchedEffect
        target.setStyle(Style.Builder().fromUri(STYLE_URL)) {
            style = it.withOverlays()
            latest.onOffline(false)
        }
        // Without any connection the library reports nothing. It waits, and loads once it is back.
        delay(5_000L)
        if (style == null) latest.onOffline(true)
    }
    LaunchedEffect(map, insets) { map?.placeOrnaments(insets) }
    LaunchedEffect(style, content.track) { style?.show(TRACK, content.track.takeIf { it.size >= 2 }?.toLine()) }
    LaunchedEffect(style, content.dots) { style?.show(DOTS, content.dots.takeIf { it.isNotEmpty() }?.toDots()) }
    LaunchedEffect(style, content.target) { style?.show(TARGET, content.target?.toFeature()) }
    LaunchedEffect(style, content.live) { style?.show(LIVE, content.live?.toFeature()) }
    LaunchedEffect(map, content.focus) {
        val target = map ?: return@LaunchedEffect
        if (content.focus.isEmpty()) return@LaunchedEffect
        target.frame(content.focus, insets)
        latest.onFocused()
    }
}

@Composable
private fun rememberMapView(camera: Bundle): MapView {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val view = remember {
        MapLibre.getInstance(context) // here, not in Application: a boot-time service needs no map
        // Covers the map until its style is drawn; the default is a bright cream.
        val options = MapLibreMapOptions.createFromAttributes(context).foregroundLoadColor(BLANK_COLOR)
        MapView(context, options).apply { onCreate(camera) }
    }
    DisposableEffect(view, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> {
                    view.onSaveInstanceState(camera)
                    view.onStop()
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer) // replays up to the current state
        onDispose {
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                view.onSaveInstanceState(camera)
                view.onStop()
            }
            view.onDestroy()
        }
    }
    return view
}

private fun Style.withOverlays(): Style = apply {
    listOf(TRACK, DOTS, TARGET, LIVE).forEach { addSource(GeoJsonSource(it)) }
    addLayer(LineLayer(TRACK, TRACK).withProperties(lineColor(ACCENT), lineWidth(3.5f), lineOpacity(0.85f)))
    addLayer(CircleLayer(DOTS, DOTS).withProperties(circleRadius(4f), circleColor(ACCENT)))
    addLayer(
        CircleLayer(TARGET, TARGET).withProperties(
            circleRadius(8f),
            circleColor(DARK),
            circleOpacity(0.6f),
            circleStrokeColor(ACCENT),
            circleStrokeWidth(3f),
        ),
    )
    addLayer(
        CircleLayer("$LIVE-glow", LIVE).withProperties(circleRadius(18f), circleColor(ACCENT), circleOpacity(0.35f))
    )
    addLayer(
        CircleLayer(LIVE, LIVE).withProperties(
            circleRadius(7f),
            circleColor(ACCENT),
            circleStrokeColor(DARK),
            circleStrokeWidth(2f),
        ),
    )
}

private fun Style.show(source: String, feature: Feature?) {
    if (!isFullyLoaded) return // replaced by a newer style, and any access to this one throws
    getSourceAs<GeoJsonSource>(source)?.setGeoJson(FeatureCollection.fromFeatures(listOfNotNull(feature)))
}

private fun MapLibreMap.frame(points: List<GeoPoint>, insets: MapInsets) {
    val distinct = points.distinct()
    val update = if (distinct.size == 1) {
        val at = distinct.single().toLatLng()
        CameraUpdateFactory.newLatLngPadding(at, 0.0, insets.top.toDouble(), 0.0, insets.bottom.toDouble())
    } else {
        val bounds = LatLngBounds.Builder().includes(distinct.map { it.toLatLng() }).build()
        val side = insets.side
        CameraUpdateFactory.newLatLngBounds(bounds, side, insets.top + side, side, insets.bottom + side)
    }
    if (distinct.size == 1 && cameraPosition.zoom < 12.0) {
        moveCamera(CameraUpdateFactory.zoomTo(14.0))
    }
    animateCamera(update)
}

/** The attribution is a licence obligation, so it must not end up underneath the sheet. */
private fun MapLibreMap.placeOrnaments(insets: MapInsets) = uiSettings.run {
    isLogoEnabled = false
    attributionGravity = Gravity.TOP or Gravity.START
    setAttributionMargins(insets.side / 2, insets.top, 0, 0)
    setAttributionTintColor(Color.LTGRAY)
    setCompassMargins(0, insets.top, insets.side / 2, 0)
}

/** wrap(): panning across the antimeridian yields longitudes beyond 180. */
private fun LatLng.toGeoPoint(): GeoPoint? = wrap().let { GeoPoint.orNull(it.latitude, it.longitude) }
private fun GeoPoint.toLatLng() = LatLng(lat, lon)
private fun GeoPoint.toPoint(): Point = Point.fromLngLat(lon, lat)
private fun GeoPoint.toFeature(): Feature = Feature.fromGeometry(toPoint())
private fun List<GeoPoint>.toLine(): Feature = Feature.fromGeometry(LineString.fromLngLats(map { it.toPoint() }))
private fun List<GeoPoint>.toDots(): Feature = Feature.fromGeometry(MultiPoint.fromLngLats(map { it.toPoint() }))
