package com.redminavigator.core.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.redminavigator.core.model.GeoPoint
import com.redminavigator.core.model.Route
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/** User position on the map. */
data class UserMarker(val point: GeoPoint, val bearingDeg: Double?)

/** Camera mode. [key] changes each time a new move is requested. */
sealed interface CameraMode {
    data object Free : CameraMode
    data class Center(val point: GeoPoint, val zoom: Double = 15.0, val key: Int = 0) : CameraMode
    data class FitRoute(val routeId: String) : CameraMode
    data class Follow(val point: GeoPoint, val bearingDeg: Double, val zoom: Double = 17.0) : CameraMode
}

/**
 * MapLibre map for Compose: draws the route (main one in blue, alternatives in grey), user position,
 * destination; long-press to pick a point.
 */
@Composable
fun NavMap(
    styleUrl: String,
    routes: List<Route>,
    selectedRoute: Int,
    user: UserMarker?,
    destination: GeoPoint?,
    camera: CameraMode,
    onLongPress: (GeoPoint) -> Unit,
    onUserGesture: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    val longPress by rememberUpdatedState(onLongPress)
    val gesture by rememberUpdatedState(onUserGesture)

    val mapView = remember {
        MapLibre.getInstance(context.applicationContext)
        MapView(context).also { it.onCreate(null) }
    }

    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.onPause(); mapView.onStop(); mapView.onDestroy()
        }
    }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { m ->
            m.uiSettings.isCompassEnabled = true
            m.uiSettings.isRotateGesturesEnabled = true
            m.addOnMapLongClickListener { latLng ->
                longPress(GeoPoint(latLng.latitude, latLng.longitude)); true
            }
            m.addOnMoveListener(object : MapLibreMap.OnMoveListener {
                override fun onMoveBegin(detector: org.maplibre.android.gestures.MoveGestureDetector) = gesture()
                override fun onMove(detector: org.maplibre.android.gestures.MoveGestureDetector) = Unit
                override fun onMoveEnd(detector: org.maplibre.android.gestures.MoveGestureDetector) = Unit
            })
            map = m
        }
    }

    LaunchedEffect(map, styleUrl) {
        val m = map ?: return@LaunchedEffect
        style = null
        m.setStyle(Style.Builder().fromUri(styleUrl)) { s ->
            installLayers(s)
            style = s
        }
    }

    LaunchedEffect(style, routes, selectedRoute) {
        val s = style ?: return@LaunchedEffect
        val main = routes.getOrNull(selectedRoute)
        s.getSourceAs<GeoJsonSource>(SRC_ROUTE)?.setGeoJson(
            FeatureCollection.fromFeatures(listOfNotNull(main?.let { Feature.fromGeometry(it.toLineString()) }))
        )
        s.getSourceAs<GeoJsonSource>(SRC_ALT)?.setGeoJson(
            FeatureCollection.fromFeatures(
                routes.filterIndexed { i, _ -> i != selectedRoute }.map { Feature.fromGeometry(it.toLineString()) }
            )
        )
    }

    LaunchedEffect(style, user) {
        val s = style ?: return@LaunchedEffect
        val features = user?.let {
            val f = Feature.fromGeometry(Point.fromLngLat(it.point.lon, it.point.lat))
            f.addNumberProperty("bearing", it.bearingDeg ?: 0.0)
            f.addBooleanProperty("hasBearing", it.bearingDeg != null)
            listOf(f)
        } ?: emptyList()
        s.getSourceAs<GeoJsonSource>(SRC_USER)?.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    LaunchedEffect(style, destination) {
        val s = style ?: return@LaunchedEffect
        val features = destination?.let { listOf(Feature.fromGeometry(Point.fromLngLat(it.lon, it.lat))) } ?: emptyList()
        s.getSourceAs<GeoJsonSource>(SRC_DEST)?.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    LaunchedEffect(map, camera, routes, selectedRoute) {
        val m = map ?: return@LaunchedEffect
        when (camera) {
            CameraMode.Free -> Unit
            is CameraMode.Center -> m.animateCamera(
                CameraUpdateFactory.newLatLngZoom(LatLng(camera.point.lat, camera.point.lon), camera.zoom), 600
            )
            is CameraMode.FitRoute -> {
                val r = routes.getOrNull(selectedRoute) ?: return@LaunchedEffect
                val b = LatLngBounds.Builder()
                r.geometry.forEach { b.include(LatLng(it.lat, it.lon)) }
                runCatching {
                    m.animateCamera(CameraUpdateFactory.newLatLngBounds(b.build(), 120, 260, 120, 520), 700)
                }
            }
            is CameraMode.Follow -> m.animateCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(LatLng(camera.point.lat, camera.point.lon))
                        .zoom(camera.zoom)
                        .bearing(camera.bearingDeg)
                        .tilt(45.0)
                        .padding(0.0, 500.0, 0.0, 0.0)
                        .build()
                ), 900
            )
        }
    }

    AndroidView(factory = { mapView }, modifier = modifier)
}

private const val SRC_ROUTE = "rn-route"
private const val SRC_ALT = "rn-alt"
private const val SRC_USER = "rn-user"
private const val SRC_DEST = "rn-dest"
private const val IMG_ARROW = "rn-arrow"

const val ROUTE_BLUE = "#1A73E8"

private fun installLayers(s: Style) {
    s.addImage(IMG_ARROW, arrowBitmap())
    s.addSource(GeoJsonSource(SRC_ALT))
    s.addSource(GeoJsonSource(SRC_ROUTE))
    s.addSource(GeoJsonSource(SRC_DEST))
    s.addSource(GeoJsonSource(SRC_USER))
    s.addLayer(
        LineLayer("rn-alt-line", SRC_ALT).withProperties(
            PropertyFactory.lineColor("#9AA0A6"), PropertyFactory.lineWidth(6f), PropertyFactory.lineOpacity(0.8f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        )
    )
    s.addLayer(
        LineLayer("rn-route-casing", SRC_ROUTE).withProperties(
            PropertyFactory.lineColor("#0B47A1"), PropertyFactory.lineWidth(10f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        )
    )
    s.addLayer(
        LineLayer("rn-route-line", SRC_ROUTE).withProperties(
            PropertyFactory.lineColor(ROUTE_BLUE), PropertyFactory.lineWidth(7f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        )
    )
    s.addLayer(
        CircleLayer("rn-dest", SRC_DEST).withProperties(
            PropertyFactory.circleColor("#D93025"), PropertyFactory.circleRadius(9f),
            PropertyFactory.circleStrokeColor("#FFFFFF"), PropertyFactory.circleStrokeWidth(3f),
        )
    )
    s.addLayer(
        CircleLayer("rn-user-halo", SRC_USER).withProperties(
            PropertyFactory.circleColor(ROUTE_BLUE), PropertyFactory.circleRadius(18f), PropertyFactory.circleOpacity(0.18f),
        )
    )
    s.addLayer(
        SymbolLayer("rn-user-arrow", SRC_USER).withProperties(
            PropertyFactory.iconImage(IMG_ARROW),
            PropertyFactory.iconRotate(Expression.get("bearing")),
            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        )
    )
}

/** Navigation arrow (pointing up = north before rotation). */
private fun arrowBitmap(size: Int = 72): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val path = Path().apply {
        moveTo(size / 2f, size * 0.08f)
        lineTo(size * 0.85f, size * 0.88f)
        lineTo(size / 2f, size * 0.68f)
        lineTo(size * 0.15f, size * 0.88f)
        close()
    }
    c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(ROUTE_BLUE); style = Paint.Style.FILL })
    c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = size * 0.06f })
    return bmp
}

private fun Route.toLineString(): LineString =
    LineString.fromLngLats(geometry.map { Point.fromLngLat(it.lon, it.lat) })
