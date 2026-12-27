package app.nissen

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.Dash
import com.google.android.gms.maps.model.Dot
import com.google.android.gms.maps.model.Gap
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.Polygon
import com.google.android.gms.maps.model.PolygonOptions
import com.google.android.gms.maps.model.Polyline
import com.google.android.gms.maps.model.PolylineOptions

/** Hur många meter i bredd flygbilden visar i läget Nära nissen. */
private const val AERIAL_CLOSE_UP_M = 12.0

private fun gl(p: Pair<Double, Double>) = LatLng(p.first, p.second)

/**
 * Flygbilden: Googles satellitbild med vägnamn, och samma tomt, spår, telefon och nisse som på kartan.
 * Kartvisningar i Maps SDK för Android är gratis.
 */
@Composable
fun AerialMap(
    plot: Plot?,
    seed: Int,
    now: Long,
    nisse: NisseWalk.Spot?,
    phone: Pair<Double, Double>?,
    showTrail: Boolean,
    closeUp: Boolean,
    legStep: Int,
    doll: Pair<Double, Double>?,
    onTap: (Pair<Double, Double>) -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val density = context.resources.displayMetrics.density
    var map by remember { mutableStateOf<GoogleMap?>(null) }
    val tap by rememberUpdatedState(onTap)
    val mapView = remember { MapView(context).apply { onCreate(null) } }

    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStart()
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
        onDispose {
            lifecycle.removeObserver(obs)
            mapView.onPause(); mapView.onStop(); mapView.onDestroy()
        }
    }

    // Kartobjekten skapas en gång och flyttas sedan
    var area by remember { mutableStateOf<Polygon?>(null) }
    var trail by remember { mutableStateOf<Polyline?>(null) }
    var nisseMarker by remember { mutableStateOf<Marker?>(null) }
    var phoneMarker by remember { mutableStateOf<Marker?>(null) }
    var dollMarker by remember { mutableStateOf<Marker?>(null) }
    var legIcons by remember { mutableStateOf<List<com.google.android.gms.maps.model.BitmapDescriptor>>(emptyList()) }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { m ->
            m.mapType = GoogleMap.MAP_TYPE_HYBRID
            m.uiSettings.isRotateGesturesEnabled = false
            m.uiSettings.isTiltGesturesEnabled = false
            m.uiSettings.isMapToolbarEnabled = false
            m.setOnMapClickListener { tap(it.latitude to it.longitude) }
            m.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(62.0, 15.0), 3.5f))
            area = m.addPolygon(PolygonOptions().add(LatLng(0.0, 0.0), LatLng(0.0, 0.0001), LatLng(0.0001, 0.0))
                .fillColor(0x1A2E7D32).strokeColor(0xCC66BB6A.toInt()).strokeWidth(2.5f * density)
                .strokePattern(listOf(Dash(8f * density), Gap(6f * density))).visible(false))
            trail = m.addPolyline(PolylineOptions().color(0xCCFFE0B2.toInt()).width(3f * density)
                .pattern(listOf(Dot(), Gap(6f * density))).visible(false))
            phoneMarker = m.addMarker(MarkerOptions().position(LatLng(0.0, 0.0)).anchor(0.5f, 0.5f)
                .icon(BitmapDescriptorFactory.fromBitmap(phoneDot(density))).visible(false).zIndex(1f))
            dollMarker = m.addMarker(MarkerOptions().position(LatLng(0.0, 0.0)).anchor(0.5f, 0.5f)
                .icon(BitmapDescriptorFactory.fromBitmap(phoneDot(density, 0xFFFFB300.toInt(), 0xFF5D4037.toInt())))
                .visible(false).zIndex(1.5f))
            nisseMarker = m.addMarker(MarkerOptions().position(LatLng(0.0, 0.0)).anchor(0.5f, 1f)
                .icon(BitmapDescriptorFactory.fromBitmap(TomteIcon.bitmap(density, 0))).visible(false).zIndex(2f))
            legIcons = (0..2).map { BitmapDescriptorFactory.fromBitmap(TomteIcon.bitmap(density, it)) }
            map = m
        }
    }

    // Nära nissen: kameran följer honom
    LaunchedEffect(map, plot, closeUp, nisse) {
        val m = map ?: return@LaunchedEffect
        val p = plot ?: return@LaunchedEffect
        val n = nisse ?: return@LaunchedEffect
        if (!closeUp) return@LaunchedEffect
        val widthDp = mapView.width / density
        if (widthDp <= 0f) return@LaunchedEffect
        // I Google-kartan är jorden 256 dp bred vid zoom 0
        val zoom = kotlin.math.log2(40_075_016.686 * kotlin.math.cos(p.lat * Math.PI / 180) * widthDp / (256 * AERIAL_CLOSE_UP_M))
        m.animateCamera(CameraUpdateFactory.newLatLngZoom(gl(p.toLatLon(n)), zoom.toFloat().coerceAtMost(m.maxZoomLevel)), 900, null)
    }

    // Hela tomten när den flyttas eller när man lämnar Nära nissen
    LaunchedEffect(map, plot, closeUp) {
        if (closeUp) return@LaunchedEffect
        val m = map ?: return@LaunchedEffect
        val p = plot ?: return@LaunchedEffect
        val b = LatLngBounds.builder().apply { p.copy(radius = p.radius * 1.9).ring(16).forEach { include(gl(it)) } }.build()
        mapView.post { m.animateCamera(CameraUpdateFactory.newLatLngBounds(b, (40 * density).toInt()), 600, null) }
    }

    LaunchedEffect(map, plot) {
        val a = area ?: return@LaunchedEffect
        val p = plot
        if (p == null) a.isVisible = false else { a.points = p.ring().map(::gl); a.isVisible = true }
    }

    val minute = now / 60_000
    LaunchedEffect(map, plot, showTrail, minute) {
        val t = trail ?: return@LaunchedEffect
        val p = plot
        if (p == null || !showTrail) t.isVisible = false
        else { t.points = NisseWalk.trail(seed, now).map { gl(p.toLatLon(it)) }; t.isVisible = true }
    }

    LaunchedEffect(map, plot, nisse) {
        val mk = nisseMarker ?: return@LaunchedEffect
        val p = plot
        if (p == null || nisse == null) mk.isVisible = false else { mk.position = gl(p.toLatLon(nisse)); mk.isVisible = true }
    }

    // Benen tar steg när nissen flyttar sig
    LaunchedEffect(map, legStep) {
        val mk = nisseMarker ?: return@LaunchedEffect
        legIcons.getOrNull(legStep)?.let(mk::setIcon)
    }

    LaunchedEffect(map, doll) {
        val mk = dollMarker ?: return@LaunchedEffect
        if (doll == null) mk.isVisible = false else { mk.position = gl(doll); mk.isVisible = true }
    }

    LaunchedEffect(map, phone) {
        val mk = phoneMarker ?: return@LaunchedEffect
        if (phone == null) mk.isVisible = false else { mk.position = gl(phone); mk.isVisible = true }
    }

    AndroidView({ mapView }, Modifier.fillMaxSize())
}

/** Telefonen: en blå prick med vit kant, samma som på kartan. */
private fun phoneDot(density: Float, fill: Int = 0xFF1E88E5.toInt(), edge: Int = 0xFFFFFFFF.toInt()): Bitmap {
    val r = 11f * density
    val b = Bitmap.createBitmap((2 * r).toInt(), (2 * r).toInt(), Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = edge; c.drawCircle(r, r, r, paint)
    paint.color = fill; c.drawCircle(r, r, r - 3f * density, paint)
    return b
}
