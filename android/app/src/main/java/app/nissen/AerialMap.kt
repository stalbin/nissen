package app.nissen

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.maps.MapsInitializer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.Dash
import com.google.android.gms.maps.model.Dot
import com.google.android.gms.maps.model.Gap
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polygon
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState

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
    val density = LocalContext.current.resources.displayMetrics.density
    val camera = rememberCameraPositionState {
        position = plot?.let { CameraPosition.fromLatLngZoom(LatLng(it.lat, it.lon), 18f) }
            ?: CameraPosition.fromLatLngZoom(LatLng(62.0, 15.0), 3.5f)
    }
    var loaded by remember { mutableStateOf(false) }

    // Felsökning i testversionen: vad telefonen och Google svarar
    val context = LocalContext.current
    var renderer by remember { mutableStateOf("?") }
    val playServices = remember {
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
    }
    LaunchedEffect(Unit) {
        try {
            MapsInitializer.initialize(context, MapsInitializer.Renderer.LATEST) { renderer = it.name }
        } catch (e: Exception) {
            renderer = "fel: ${e.javaClass.simpleName} ${e.message}"
        }
    }

    Box(Modifier.fillMaxSize()) {
    GoogleMap(
        modifier = Modifier.fillMaxSize(),
        cameraPositionState = camera,
        properties = MapProperties(mapType = MapType.HYBRID),
        uiSettings = MapUiSettings(
            rotationGesturesEnabled = false, tiltGesturesEnabled = false,
            mapToolbarEnabled = false, zoomControlsEnabled = false,
        ),
        onMapClick = { onTap(it.latitude to it.longitude) },
        onMapLoaded = { loaded = true },
    ) {
        // Bilderna kan först skapas när kartan har startat
        val icons = remember { (0..2).map { BitmapDescriptorFactory.fromBitmap(TomteIcon.bitmap(density, it)) } }
        val phoneIcon = remember { BitmapDescriptorFactory.fromBitmap(dot(density, 0xFF1E88E5.toInt(), 0xFFFFFFFF.toInt())) }
        val dollIcon = remember { BitmapDescriptorFactory.fromBitmap(dot(density, 0xFFFFB300.toInt(), 0xFF5D4037.toInt())) }

        if (plot != null) {
            Polygon(
                points = plot.ring().map(::gl),
                fillColor = Color(0x1A2E7D32),
                strokeColor = Color(0xCC66BB6A),
                strokeWidth = 2.5f * density,
                strokePattern = listOf(Dash(8f * density), Gap(6f * density)),
            )
            if (showTrail) {
                val minute = now / 60_000
                val points = remember(plot, seed, minute) { NisseWalk.trail(seed, now).map { gl(plot.toLatLon(it)) } }
                Polyline(points = points, color = Color(0xCCFFE0B2), width = 3f * density, pattern = listOf(Dot(), Gap(6f * density)))
            }
        }
        if (phone != null) Spot(gl(phone), phoneIcon, Offset(0.5f, 0.5f), 1f)
        if (doll != null) Spot(gl(doll), dollIcon, Offset(0.5f, 0.5f), 1.5f)
        if (plot != null && nisse != null) Spot(gl(plot.toLatLon(nisse)), icons[legStep.coerceIn(0, 2)], Offset(0.5f, 1f), 2f)
    }
    if (BuildConfig.DEBUG) Text(
        "Play-tjänster: $playServices (0 = ok) · renderare: $renderer · laddad: $loaded · " +
            "nyckel: ${BuildConfig.MAPS_API_KEY.length} tecken · zoom: ${"%.1f".format(camera.position.zoom)}",
        Modifier.align(Alignment.Center).background(Color(0xCCFFFFFF)).padding(8.dp),
        color = Color.Black,
        fontSize = 12.sp,
    )
    }

    // Nära nissen: kameran följer honom
    LaunchedEffect(loaded, plot, closeUp, nisse) {
        val p = plot ?: return@LaunchedEffect
        val n = nisse ?: return@LaunchedEffect
        if (!loaded || !closeUp) return@LaunchedEffect
        // I Google-kartan är jorden 256 dp bred vid zoom 0; ungefär 400 dp bred skärm
        val zoom = kotlin.math.log2(40_075_016.686 * kotlin.math.cos(p.lat * Math.PI / 180) * 400 / (256 * AERIAL_CLOSE_UP_M))
        // Googles flygbilder räcker sällan längre än zoom 20
        camera.animate(CameraUpdateFactory.newLatLngZoom(gl(p.toLatLon(n)), zoom.toFloat().coerceAtMost(20f)), 900)
    }

    // Hela tomten när kartan har startat, när tomten flyttas eller när man lämnar Nära nissen
    LaunchedEffect(loaded, plot, closeUp) {
        val p = plot ?: return@LaunchedEffect
        if (!loaded || closeUp) return@LaunchedEffect
        val b = LatLngBounds.builder().apply { p.copy(radius = p.radius * 1.9).ring(16).forEach { include(gl(it)) } }.build()
        camera.animate(CameraUpdateFactory.newLatLngBounds(b, (40 * density).toInt()), 600)
    }
}

@Composable
private fun Spot(pos: LatLng, icon: com.google.android.gms.maps.model.BitmapDescriptor, anchor: Offset, z: Float) {
    val state = remember { MarkerState(pos) }
    SideEffect { state.position = pos }
    Marker(state = state, icon = icon, anchor = anchor, zIndex = z)
}

/** En rund prick med kant: blå för telefonen, guld för dockan. */
private fun dot(density: Float, fill: Int, edge: Int): Bitmap {
    val r = 11f * density
    val b = Bitmap.createBitmap((2 * r).toInt(), (2 * r).toInt(), Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = edge; c.drawCircle(r, r, r, paint)
    paint.color = fill; c.drawCircle(r, r, r - 3f * density, paint)
    return b
}
