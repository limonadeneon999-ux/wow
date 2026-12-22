package com.orbit.pedometer.ui.map

import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.orbit.pedometer.domain.walk.GeoPoint
import kotlinx.coroutines.suspendCancellableCoroutine
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import kotlin.coroutines.resume

private const val ROUTE_SOURCE = "orbit-route"
private const val START_SOURCE = "orbit-start"
private const val CURRENT_SOURCE = "orbit-position"
private const val GLOW_LAYER = "orbit-route-glow"
private const val ROUTE_LAYER = "orbit-route-line"
private const val START_LAYER = "orbit-start-dot"
private const val CURRENT_LAYER = "orbit-position-dot"

/**
 * Carte géographique réelle (MapLibre + tuiles OpenStreetMap) avec le parcours
 * GPS superposé. La caméra suit la position tant que l'utilisateur n'a pas
 * déplacé la carte lui-même.
 */
@Composable
fun OrbitWalkMap(
    route: List<GeoPoint>,
    current: GeoPoint?,
    follow: Boolean,
    dark: Boolean,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    onUserGesture: () -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val gesture = rememberUpdatedState(onUserGesture)
    var ready by remember { mutableStateOf(false) }
    var mapInstance by remember { mutableStateOf<MapLibreMap?>(null) }
    var lastCameraAt by remember { mutableLongStateOf(0L) }
    var positioned by remember { mutableStateOf(false) }

    val mapView =
        remember {
            MapView(context).apply {
                onCreate(null)
                setOnTouchListener { _, event ->
                    if (event.actionMasked == MotionEvent.ACTION_MOVE) gesture.value()
                    false
                }
            }
        }

    DisposableEffect(lifecycleOwner, mapView) {
        val lifecycle = lifecycleOwner.lifecycle
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> mapView.onStart()
                    Lifecycle.Event.ON_RESUME -> mapView.onResume()
                    Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                    Lifecycle.Event.ON_STOP -> mapView.onStop()
                    else -> Unit
                }
            }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStart()
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    Box(modifier) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.matchParentSize(),
        )
    }

    LaunchedEffect(mapView) {
        val instance = mapView.awaitMap()
        mapInstance = instance
        instance.uiSettings.apply {
            isCompassEnabled = false
            isAttributionEnabled = true
            isTiltGesturesEnabled = false
            isRotateGesturesEnabled = interactive
            isZoomGesturesEnabled = interactive
            isScrollGesturesEnabled = interactive
        }
    }

    // Une carte de consultation ne doit pas intercepter le défilement.
    LaunchedEffect(interactive, mapInstance) {
        mapInstance?.uiSettings?.apply {
            isRotateGesturesEnabled = interactive
            isZoomGesturesEnabled = interactive
            isScrollGesturesEnabled = interactive
        }
    }

    LaunchedEffect(dark, mapInstance) {
        val instance = mapInstance ?: return@LaunchedEffect
        instance.setStyle(Style.Builder().fromJson(OsmMapStyle.build(dark))) { style ->
            runCatching { installLayers(style) }
            ready = true
        }
    }

    LaunchedEffect(route, current, ready, mapInstance) {
        val instance = mapInstance ?: return@LaunchedEffect
        if (!ready) return@LaunchedEffect
        val style = instance.style ?: return@LaunchedEffect
        val routeSource = style.getSourceAs<GeoJsonSource>(ROUTE_SOURCE) ?: return@LaunchedEffect
        routeSource.setGeoJson(routeFeature(route))
        style.getSourceAs<GeoJsonSource>(START_SOURCE)?.setGeoJson(startFeature(route))
        style.getSourceAs<GeoJsonSource>(CURRENT_SOURCE)?.setGeoJson(positionFeature(current))
    }

    LaunchedEffect(current, follow, ready, mapInstance) {
        val instance = mapInstance ?: return@LaunchedEffect
        val target = current ?: return@LaunchedEffect
        if (!ready) return@LaunchedEffect
        if (!follow && positioned) return@LaunchedEffect
        val now = SystemClock.elapsedRealtime()
        if (now - lastCameraAt < 2_500L) return@LaunchedEffect
        lastCameraAt = now
        val camera = instance.cameraPosition
        val zoom = if (positioned) camera.zoom.coerceIn(15.5, 18.5) else OsmMapStyle.DEFAULT_ZOOM
        instance.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(LatLng(target.latitude, target.longitude))
                    .zoom(zoom)
                    .build(),
            ),
            900,
        )
        positioned = true
    }
}

private fun installLayers(style: Style) {
    style.addSource(GeoJsonSource(ROUTE_SOURCE, emptyCollection()))
    style.addSource(GeoJsonSource(START_SOURCE, emptyCollection()))
    style.addSource(GeoJsonSource(CURRENT_SOURCE, emptyCollection()))

    style.addLayer(
        LineLayer(GLOW_LAYER, ROUTE_SOURCE).withProperties(
            PropertyFactory.lineColor("#22D3EE"),
            PropertyFactory.lineWidth(13f),
            PropertyFactory.lineOpacity(0.20f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ),
    )
    style.addLayer(
        LineLayer(ROUTE_LAYER, ROUTE_SOURCE).withProperties(
            PropertyFactory.lineColor("#67E8F9"),
            PropertyFactory.lineWidth(4.5f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ),
    )
    style.addLayer(
        CircleLayer(START_LAYER, START_SOURCE).withProperties(
            PropertyFactory.circleRadius(6f),
            PropertyFactory.circleColor("#2DD4BF"),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
            PropertyFactory.circleStrokeWidth(2.5f),
        ),
    )
    style.addLayer(
        CircleLayer(CURRENT_LAYER, CURRENT_SOURCE).withProperties(
            PropertyFactory.circleRadius(7.5f),
            PropertyFactory.circleColor("#22D3EE"),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
            PropertyFactory.circleStrokeWidth(3f),
        ),
    )
}

private fun emptyCollection(): FeatureCollection = FeatureCollection.fromFeatures(emptyArray<Feature>())

private fun routeFeature(route: List<GeoPoint>): FeatureCollection {
    if (route.size < 2) return emptyCollection()
    val line = LineString.fromLngLats(route.map { Point.fromLngLat(it.longitude, it.latitude) })
    return FeatureCollection.fromFeature(Feature.fromGeometry(line))
}

private fun startFeature(route: List<GeoPoint>): FeatureCollection {
    val first = route.firstOrNull() ?: return emptyCollection()
    return FeatureCollection.fromFeature(
        Feature.fromGeometry(Point.fromLngLat(first.longitude, first.latitude)),
    )
}

private fun positionFeature(point: GeoPoint?): FeatureCollection {
    if (point == null) return emptyCollection()
    return FeatureCollection.fromFeature(
        Feature.fromGeometry(Point.fromLngLat(point.longitude, point.latitude)),
    )
}

private suspend fun MapView.awaitMap(): MapLibreMap =
    suspendCancellableCoroutine { continuation ->
        getMapAsync { instance -> if (continuation.isActive) continuation.resume(instance) }
    }
