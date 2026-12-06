package dk.blitzen.overvaagnav.ui.map

import android.graphics.RectF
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dk.blitzen.overvaagnav.domain.model.BoundingBox
import dk.blitzen.overvaagnav.domain.model.LatLng
import dk.blitzen.overvaagnav.domain.model.LocationFix
import dk.blitzen.overvaagnav.domain.model.SurveillancePoint
import dk.blitzen.overvaagnav.ui.theme.InfoBlue
import kotlinx.coroutines.flow.Flow
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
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
import androidx.compose.ui.graphics.toArgb
import org.maplibre.android.geometry.LatLng as MlLatLng

/** En rute tegnet på kortet. [highlighted] tegnes bredest og øverst. */
data class RouteLine(
    val coordinates: List<LatLng>,
    val color: androidx.compose.ui.graphics.Color,
    val highlighted: Boolean,
)

/** Kommandoer til kortets kamera fra ViewModel'en. */
sealed interface CameraCommand {
    data class FitBounds(val bounds: BoundingBox) : CameraCommand
    data class CenterOn(val location: LatLng, val zoom: Double? = null) : CameraCommand
}

/**
 * OpenFreeMap-kort (mørk stil) med overvågningspunkter og brugerens position.
 * MapLibre-viewet styres af skærmens livscyklus og lever kun, mens composable'n er vist.
 */
@Composable
fun SurveillanceMap(
    points: List<SurveillancePoint>,
    userLocation: LocationFix?,
    initialBounds: BoundingBox,
    followUser: Boolean,
    cameraCommands: Flow<CameraCommand>,
    onViewportIdle: (bounds: BoundingBox, zoom: Double) -> Unit,
    onPointClick: (pointId: String) -> Unit,
    onUserGesture: () -> Unit,
    modifier: Modifier = Modifier,
    routes: List<RouteLine> = emptyList(),
    destination: LatLng? = null,
    followZoom: Double? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val markerBitmaps = rememberMarkerBitmaps()

    val currentOnIdle by rememberUpdatedState(onViewportIdle)
    val currentOnClick by rememberUpdatedState(onPointClick)
    val currentOnGesture by rememberUpdatedState(onUserGesture)

    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }

    val mapView = remember {
        MapLibre.getInstance(context)
        MapTileHttp.install()
        MapView(context).apply { onCreate(null) }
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
            val state = lifecycle.currentState
            if (state.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (state.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.onDestroy()
        }
    }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { m ->
            val px = { dp: Int -> (dp * density.density).toInt() }
            m.uiSettings.apply {
                isRotateGesturesEnabled = true
                isTiltGesturesEnabled = false
                isCompassEnabled = true
                setCompassMargins(px(16), px(96), px(16), 0)
                // Plads til knapperne i højre side; OSM-kreditering forbliver synlig nederst til venstre.
                setLogoMargins(px(12), 0, 0, px(12))
                setAttributionMargins(px(96), 0, 0, px(12))
            }
            m.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) currentOnGesture()
            }
            m.addOnCameraIdleListener {
                val b = m.projection.visibleRegion.latLngBounds
                runCatching {
                    BoundingBox(
                        minLat = b.latitudeSouth.coerceIn(-90.0, 90.0),
                        minLon = b.longitudeWest.coerceIn(-180.0, 180.0),
                        maxLat = b.latitudeNorth.coerceIn(-90.0, 90.0),
                        maxLon = b.longitudeEast.coerceIn(-180.0, 180.0),
                    )
                }.onSuccess { currentOnIdle(it, m.cameraPosition.zoom) }
            }
            m.addOnMapClickListener { latLng ->
                val p = m.projection.toScreenLocation(latLng)
                val r = 22 * density.density
                val hit = m.queryRenderedFeatures(RectF(p.x - r, p.y - r, p.x + r, p.y + r), LAYER_POINTS)
                    .firstNotNullOfOrNull { it.getStringProperty(PROP_ID) }
                if (hit != null) currentOnClick(hit)
                hit != null
            }
            m.setStyle(Style.Builder().fromUri(STYLE_URL)) { s ->
                markerBitmaps.forEach { (id, bitmap) -> s.addImage(id, bitmap) }
                addRouteLayers(s)
                addPointLayers(s)
                addUserLayers(s)
                m.moveCamera(CameraUpdateFactory.newLatLngBounds(initialBounds.toMl(), px(24)))
                style = s
                map = m
            }
        }
    }

    LaunchedEffect(style, points) {
        style?.getSourceAs<GeoJsonSource>(SRC_POINTS)?.setGeoJson(points.toFeatureCollection())
    }

    LaunchedEffect(style, userLocation) {
        style?.getSourceAs<GeoJsonSource>(SRC_USER)?.setGeoJson(userLocation.toFeatureCollection())
    }

    LaunchedEffect(style, routes) {
        style?.getSourceAs<GeoJsonSource>(SRC_ROUTES)?.setGeoJson(routes.toRouteFeatures())
    }

    LaunchedEffect(style, destination) {
        style?.getSourceAs<GeoJsonSource>(SRC_DESTINATION)?.setGeoJson(destination.toPointFeatures())
    }

    LaunchedEffect(map) {
        val m = map ?: return@LaunchedEffect
        cameraCommands.collect { command ->
            when (command) {
                is CameraCommand.FitBounds ->
                    m.animateCamera(CameraUpdateFactory.newLatLngBounds(command.bounds.toMl(), (24 * density.density).toInt()), 800)
                is CameraCommand.CenterOn -> {
                    val target = MlLatLng(command.location.latitude, command.location.longitude)
                    val update = command.zoom?.let { CameraUpdateFactory.newLatLngZoom(target, it) }
                        ?: CameraUpdateFactory.newLatLng(target)
                    m.animateCamera(update, 800)
                }
            }
        }
    }

    LaunchedEffect(map, followUser, userLocation) {
        val m = map ?: return@LaunchedEffect
        val fix = userLocation ?: return@LaunchedEffect
        if (followUser) {
            val target = MlLatLng(fix.location.latitude, fix.location.longitude)
            val update = followZoom?.let { CameraUpdateFactory.newLatLngZoom(target, it) } ?: CameraUpdateFactory.newLatLng(target)
            m.animateCamera(update, 600)
        }
    }

    AndroidView(factory = { mapView }, modifier = modifier)
}

private fun addRouteLayers(style: Style) {
    style.addSource(GeoJsonSource(SRC_ROUTES))
    // Mørk kant under ruterne, så de kan ses på alle baggrunde.
    style.addLayer(
        LineLayer(LAYER_ROUTE_CASING, SRC_ROUTES).withProperties(
            PropertyFactory.lineColor(android.graphics.Color.parseColor("#0E1116")),
            PropertyFactory.lineWidth(Expression.sum(Expression.get(PROP_WIDTH), Expression.literal(3f))),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ),
    )
    style.addLayer(
        LineLayer(LAYER_ROUTES, SRC_ROUTES).withProperties(
            PropertyFactory.lineColor(Expression.toColor(Expression.get(PROP_COLOR))),
            PropertyFactory.lineWidth(Expression.get(PROP_WIDTH)),
            PropertyFactory.lineOpacity(Expression.get(PROP_OPACITY)),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ),
    )
    style.addSource(GeoJsonSource(SRC_DESTINATION))
    style.addLayer(
        CircleLayer(LAYER_DESTINATION, SRC_DESTINATION).withProperties(
            PropertyFactory.circleRadius(10f),
            PropertyFactory.circleColor(android.graphics.Color.WHITE),
            PropertyFactory.circleStrokeColor(android.graphics.Color.parseColor("#0E1116")),
            PropertyFactory.circleStrokeWidth(4f),
        ),
    )
}

private fun List<RouteLine>.toRouteFeatures(): FeatureCollection =
    // Fremhævet rute sidst, så den tegnes øverst.
    FeatureCollection.fromFeatures(
        sortedBy { it.highlighted }.filter { it.coordinates.size >= 2 }.map { line ->
            Feature.fromGeometry(
                LineString.fromLngLats(line.coordinates.map { Point.fromLngLat(it.longitude, it.latitude) }),
            ).apply {
                addStringProperty(PROP_COLOR, String.format(java.util.Locale.ROOT, "#%06X", 0xFFFFFF and line.color.toArgb()))
                addNumberProperty(PROP_WIDTH, if (line.highlighted) 7f else 4f)
                addNumberProperty(PROP_OPACITY, if (line.highlighted) 1f else 0.6f)
            }
        },
    )

private fun LatLng?.toPointFeatures(): FeatureCollection =
    FeatureCollection.fromFeatures(
        listOfNotNull(this?.let { Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude)) }),
    )

private fun addPointLayers(style: Style) {
    style.addSource(GeoJsonSource(SRC_POINTS))
    style.addLayer(
        SymbolLayer(LAYER_DIRECTION, SRC_POINTS).withProperties(
            PropertyFactory.iconImage(MarkerIds.DIRECTION),
            PropertyFactory.iconRotate(Expression.get(PROP_DIRECTION)),
            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        ).withFilter(Expression.has(PROP_DIRECTION)),
    )
    style.addLayer(
        SymbolLayer(LAYER_POINTS, SRC_POINTS).withProperties(
            PropertyFactory.iconImage(Expression.get(PROP_ICON)),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        ),
    )
}

private fun addUserLayers(style: Style) {
    style.addSource(GeoJsonSource(SRC_USER))
    style.addLayer(
        SymbolLayer(LAYER_USER_HEADING, SRC_USER).withProperties(
            PropertyFactory.iconImage(MarkerIds.USER_HEADING),
            PropertyFactory.iconRotate(Expression.get(PROP_BEARING)),
            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        ).withFilter(Expression.has(PROP_BEARING)),
    )
    style.addLayer(
        CircleLayer(LAYER_USER_DOT, SRC_USER).withProperties(
            PropertyFactory.circleRadius(8f),
            PropertyFactory.circleColor(InfoBlue.toArgb()),
            PropertyFactory.circleStrokeColor(android.graphics.Color.WHITE),
            PropertyFactory.circleStrokeWidth(3f),
        ),
    )
}

private fun List<SurveillancePoint>.toFeatureCollection(): FeatureCollection =
    FeatureCollection.fromFeatures(
        map { p ->
            Feature.fromGeometry(Point.fromLngLat(p.location.longitude, p.location.latitude)).apply {
                addStringProperty(PROP_ID, p.id)
                addStringProperty(PROP_ICON, MarkerIds.marker(p.category, p.status))
                p.direction?.let { addNumberProperty(PROP_DIRECTION, it) }
            }
        },
    )

private fun LocationFix?.toFeatureCollection(): FeatureCollection {
    val fix = this ?: return FeatureCollection.fromFeatures(emptyList<Feature>())
    val feature = Feature.fromGeometry(Point.fromLngLat(fix.location.longitude, fix.location.latitude)).apply {
        fix.bearing?.let { addNumberProperty(PROP_BEARING, it) }
    }
    return FeatureCollection.fromFeatures(listOf(feature))
}

private fun BoundingBox.toMl(): LatLngBounds = LatLngBounds.from(maxLat, maxLon, minLat, minLon)

private const val STYLE_URL = "https://tiles.openfreemap.org/styles/dark"
private const val SRC_POINTS = "surveillance-points"
private const val SRC_USER = "user-location"
private const val LAYER_POINTS = "surveillance-points-markers"
private const val LAYER_DIRECTION = "surveillance-points-direction"
private const val LAYER_USER_DOT = "user-location-dot"
private const val LAYER_USER_HEADING = "user-location-heading"
private const val PROP_ID = "id"
private const val PROP_ICON = "icon"
private const val PROP_DIRECTION = "direction"
private const val PROP_BEARING = "bearing"
private const val SRC_ROUTES = "routes"
private const val SRC_DESTINATION = "destination"
private const val LAYER_ROUTES = "routes-line"
private const val LAYER_ROUTE_CASING = "routes-casing"
private const val LAYER_DESTINATION = "destination-dot"
private const val PROP_COLOR = "color"
private const val PROP_WIDTH = "width"
private const val PROP_OPACITY = "opacity"
