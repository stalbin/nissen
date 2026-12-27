package app.nissen

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import kotlinx.coroutines.delay
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.android.gms.maps.StreetViewPanorama
import com.google.android.gms.maps.StreetViewPanoramaOptions
import com.google.android.gms.maps.StreetViewPanoramaView
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.StreetViewPanoramaCamera
import com.google.android.gms.maps.model.StreetViewPanoramaOrientation
import com.google.android.gms.maps.model.StreetViewSource
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Gatubilden från Google Street View, med nissen inritad där han är på tomten.
 *
 * Varje gång gatubilden öppnas kostar det pengar hos Google, så den kan öppnas högst [PER_DAY] gånger per dygn.
 * Om det finns en gatubild nära tomten frågas Googles metadatatjänst (gratis), som också ger var kameran stod.
 * Därmed vet appen om nissen är på framsidan (mellan vägen och huset) eller bakom huset.
 * Nyckeln (MAPS_API_KEY) läggs in vid bygget; saknas den finns ingen gatubild i appen.
 */
object StreetView {
    const val PER_DAY = 2
    private const val CAMERA_HEIGHT = 2.5 // meter över marken
    private const val NISSE_HEIGHT = 0.9 // meter, med luvan

    val enabled get() = BuildConfig.MAPS_API_KEY.isNotBlank()

    data class Camera(val lat: Double, val lon: Double)

    /** Var Googles kamera närmast tomten stod, eller null om det inte finns någon gatubild inom 150 meter. */
    suspend fun nearestCamera(context: Context, plot: Plot): Camera? = withContext(Dispatchers.IO) {
        if (!enabled) return@withContext null
        runCatching {
            val url = URL(
                "https://maps.googleapis.com/maps/api/streetview/metadata?location=${plot.lat},${plot.lon}" +
                    "&radius=${StreetView.SEARCH_RADIUS_M}&source=outdoor&key=${BuildConfig.MAPS_API_KEY}"
            )
            val c = url.openConnection() as HttpURLConnection
            c.connectTimeout = 10_000
            c.readTimeout = 10_000
            // Nyckeln är låst till appen: Google kontrollerar paketnamn och signeringscertifikat
            c.setRequestProperty("X-Android-Package", context.packageName)
            signingSha1(context)?.let { c.setRequestProperty("X-Android-Cert", it) }
            val body = c.inputStream.bufferedReader().use { it.readText() }
            val j = JSONObject(body)
            if (j.optString("status") != "OK") return@runCatching null
            val loc = j.getJSONObject("location")
            Camera(loc.getDouble("lat"), loc.getDouble("lng"))
        }.getOrNull()
    }

    @SuppressLint("PackageManagerGetSignatures")
    @Suppress("DEPRECATION")
    private fun signingSha1(context: Context): String? = runCatching {
        val pm = context.packageManager
        val sig = if (Build.VERSION.SDK_INT >= 28) {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo?.apkContentsSigners?.firstOrNull()
        } else {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()
        } ?: return@runCatching null
        MessageDigest.getInstance("SHA-1").digest(sig.toByteArray()).joinToString("") { "%02X".format(it) }
    }.getOrNull()

    // --- Geometri (meter i ett platt plan runt tomten, räcker på några hundra meter) ---

    private fun meters(from: Camera, lat: Double, lon: Double): Pair<Double, Double> {
        val x = (lon - from.lon) * 111_320 * cos(from.lat * PI / 180)
        val y = (lat - from.lat) * 111_320
        return x to y
    }

    private fun bearing(dx: Double, dy: Double) = ((atan2(dx, dy) * 180 / PI) + 360) % 360

    private fun angleDiff(a: Double, b: Double) = abs(((a - b + 540) % 360) - 180)

    fun bearingToPlot(cam: Camera, plot: Plot): Double {
        val (x, y) = meters(cam, plot.lat, plot.lon)
        return bearing(x, y)
    }

    /**
     * Nissen syns i gatubilden om han är närmare kameran än tomtens mitt (alltså på framsidan, eller ute på vägen)
     * och inte mer än 40 grader åt sidan från där kameran tittar.
     */
    /** Hur långt från tomtens mitt Googles bild får vara tagen (samma när bilden söks och när den öppnas). */
    const val SEARCH_RADIUS_M = 150

    /** Nissen tittar ut mot vägen i 2 minuter var 7:e minut; han går dit och tillbaka på 20 sekunder. */
    private const val VISIT_PERIOD = 7 * 60_000L
    private const val VISIT_LENGTH = 2 * 60_000L
    private const val VISIT_WALK = 20_000L

    /** 0 = på sin vanliga runda, 1 = framme vid vägen, däremellan på väg dit eller tillbaka. */
    fun visitWeight(now: Long): Double {
        val t = Math.floorMod(now, VISIT_PERIOD)
        if (t >= VISIT_LENGTH) return 0.0
        val f = when {
            t < VISIT_WALK -> t.toDouble() / VISIT_WALK
            t > VISIT_LENGTH - VISIT_WALK -> (VISIT_LENGTH - t).toDouble() / VISIT_WALK
            else -> 1.0
        }
        return f * f * (3 - 2 * f)
    }

    /** Hela minuter tills nästa besök vid vägen börjar, eller 0 om han redan är på väg dit eller tillbaka. */
    fun minutesToVisit(now: Long): Int {
        val t = Math.floorMod(now, VISIT_PERIOD)
        if (t < VISIT_WALK) return 0
        return ((VISIT_PERIOD - t + 59_999) / 60_000).toInt()
    }

    /**
     * Platsen där nissen tittar ut: 60 % av radien från mitten mot kameran på vägen,
     * men alltid minst 5 meter framför kameran (om fotot är taget nära eller inne på tomten).
     */
    private fun frontSpot(cam: Camera, plot: Plot): NisseWalk.Spot {
        val (px, py) = meters(cam, plot.lat, plot.lon)
        val d = hypot(px, py)
        if (d < 1) return NisseWalk.Spot(0.0, 0.0)
        val s = minOf(0.6 * plot.radius, d - 5).coerceAtLeast(0.0) / plot.radius
        return NisseWalk.Spot(-px / d * s, -py / d * s)
    }

    /** Om nissen syns i gatubilden: framme vid vägen under ett besök, eller på framsidan av huset. */
    fun visible(cam: Camera, plot: Plot, spot: NisseWalk.Spot, now: Long) =
        visitWeight(now) >= 1.0 || nisseInFront(cam, plot, spot)

    /** Var nissen är, med besöken vid vägen när det finns en gatubild. */
    fun position(seed: Int, now: Long, cam: Camera?, plot: Plot?): NisseWalk.Spot {
        val base = NisseWalk.position(seed, now)
        if (cam == null || plot == null) return base
        val w = visitWeight(now)
        if (w <= 0.0) return base
        val f = frontSpot(cam, plot)
        return NisseWalk.Spot(base.x + (f.x - base.x) * w, base.y + (f.y - base.y) * w)
    }

    fun nisseInFront(cam: Camera, plot: Plot, spot: NisseWalk.Spot): Boolean {
        val (nlat, nlon) = plot.toLatLon(spot)
        val (nx, ny) = meters(cam, nlat, nlon)
        val (px, py) = meters(cam, plot.lat, plot.lon)
        val dn = hypot(nx, ny)
        val dp = hypot(px, py)
        return dn < dp - 0.15 * plot.radius && dn > 2 && angleDiff(bearing(nx, ny), bearing(px, py)) < 40
    }

    /** Fötternas och luvans riktning sett från kameran: (bäring, lutning nedåt till fötterna, lutning till luvan). */
    fun look(camLat: Double, camLon: Double, plot: Plot, spot: NisseWalk.Spot): Triple<Float, Float, Float> {
        val (nlat, nlon) = plot.toLatLon(spot)
        val (x, y) = meters(Camera(camLat, camLon), nlat, nlon)
        val d = hypot(x, y).coerceAtLeast(1.5)
        val feet = atan(-CAMERA_HEIGHT / d) * 180 / PI
        val head = atan((NISSE_HEIGHT - CAMERA_HEIGHT) / d) * 180 / PI
        return Triple(bearing(x, y).toFloat(), feet.toFloat(), head.toFloat())
    }

    // --- Högst två per dygn ---

    private fun prefs(context: Context) = context.getSharedPreferences("gatubild", Context.MODE_PRIVATE)

    fun usedToday(context: Context): Int {
        val p = prefs(context)
        return if (p.getString("day", null) == LocalDate.now().toString()) p.getInt("count", 0) else 0
    }

    fun leftToday(context: Context) = (PER_DAY - usedToday(context)).coerceAtLeast(0)

    fun countOne(context: Context) {
        val n = usedToday(context) + 1
        prefs(context).edit().putString("day", LocalDate.now().toString()).putInt("count", n).apply()
    }
}

@Composable
fun StreetViewScreen(plot: Plot, seed: Int, now: Long, onClose: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var pano by remember { mutableStateOf<StreetViewPanorama?>(null) }
    var moved by remember { mutableIntStateOf(0) } // ökas när kameran vrids, så att nissen ritas om
    var missing by remember { mutableStateOf(false) }
    val tomte = remember { TomteIcon.bitmap(density.density * 3).asImageBitmap() }

    val view = remember {
        StreetViewPanoramaView(
            context,
            StreetViewPanoramaOptions()
                .position(LatLng(plot.lat, plot.lon), StreetView.SEARCH_RADIUS_M, StreetViewSource.OUTDOOR)
                .streetNamesEnabled(false)
                .userNavigationEnabled(false),
        ).apply { onCreate(null) }
    }
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) view.onStart()
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onResume()
        view.getStreetViewPanoramaAsync { p ->
            pano = p
            p.setOnStreetViewPanoramaChangeListener { loc ->
                if (loc == null) { missing = true; return@setOnStreetViewPanoramaChangeListener }
                // Titta mot tomtens mitt
                val cam = StreetView.Camera(loc.position.latitude, loc.position.longitude)
                p.animateTo(
                    StreetViewPanoramaCamera.Builder()
                        .bearing(StreetView.bearingToPlot(cam, plot).toFloat()).tilt(-4f).zoom(0f).build(), 0
                )
                moved++
            }
            p.setOnStreetViewPanoramaCameraChangeListener { moved++ }
        }
        onDispose {
            lifecycle.removeObserver(obs)
            view.onPause(); view.onStop(); view.onDestroy()
        }
    }

    val loc = pano?.location
    val spot = StreetView.position(seed, now, loc?.let { StreetView.Camera(it.position.latitude, it.position.longitude) }, plot)
    // Läses här så att nissen ritas om när kameran vrids
    check(moved >= 0)
    var feetPx: android.graphics.Point? = null
    var heightPx = 0
    var front = false
    if (loc != null) {
        val cam = StreetView.Camera(loc.position.latitude, loc.position.longitude)
        front = StreetView.visible(cam, plot, spot, now) || spot.dist > 1.0
        if (front) {
            val (b, feet, head) = StreetView.look(cam.lat, cam.lon, plot, spot)
            val f = pano?.orientationToPoint(StreetViewPanoramaOrientation(feet, b))
            val h = pano?.orientationToPoint(StreetViewPanoramaOrientation(head, b))
            if (f != null && h != null) { feetPx = f; heightPx = (f.y - h.y).coerceAtLeast(6) }
        }
    }

    // Har nissen gått tillbaka stängs gatubilden av sig själv efter några sekunder
    val gone = loc != null && !missing && !front
    LaunchedEffect(gone) { if (gone) { delay(6_000); onClose() } }

    Box(Modifier.fillMaxSize()) {
        AndroidView({ view }, Modifier.fillMaxSize())
        feetPx?.let { f ->
            val w = (heightPx * tomte.width / tomte.height.toFloat()).roundToInt()
            with(density) {
                Image(
                    tomte, null,
                    Modifier
                        .offset { IntOffset(f.x - w / 2, f.y - heightPx) }
                        .size(w.toDp(), heightPx.toDp()),
                )
            }
        }
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Card(
                    Modifier.weight(1f),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.93f)),
                ) {
                    val text = when {
                        missing -> stringResource(R.string.sv_none)
                        loc == null -> stringResource(R.string.sv_button)
                        !front -> stringResource(R.string.sv_gone)
                        feetPx == null -> stringResource(R.string.sv_out_of_view)
                        else -> when (NisseWalk.state(seed, now)) {
                            NisseWalk.State.WALKING -> stringResource(R.string.status_walking)
                            NisseWalk.State.RESTING -> stringResource(R.string.status_resting)
                            NisseWalk.State.OUTSIDE -> stringResource(R.string.status_outside)
                            NisseWalk.State.SLEEPING -> stringResource(R.string.status_sleeping)
                        }
                    }
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.pretend), style = MaterialTheme.typography.bodySmall)
                    }
                }
                FilledTonalButton(onClose, Modifier.padding(start = 8.dp)) { Text("✕") }
            }
            Spacer(Modifier.weight(1f))
            // Tydlig knapp längst ner för att stänga
            Button(onClose, Modifier.fillMaxWidth().height(52.dp)) {
                Text("‹  " + stringResource(R.string.sv_close), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Knappen på kartan som öppnar gatubilden, med hur många som är kvar i dag. */
@Composable
fun StreetViewButton(left: Int, onClick: () -> Unit) {
    // Pulserar svagt så att man ser att det är en knapp
    val pulse by rememberInfiniteTransition(label = "puls").animateFloat(
        1f, 1.035f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "puls",
    )
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().graphicsLayer { scaleX = pulse; scaleY = pulse },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.sv_button), color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold)
                if (left > 0) Text(
                    stringResource(R.string.sv_left, left),
                    color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.bodySmall,
                )
            }
            // Tydlig knapp till höger
            Text(
                stringResource(R.string.sv_look) + " ›",
                Modifier.background(Color.White, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** Syns när Google har en gatubild men nissen inte syns från vägen just nu. */
@Composable
fun StreetViewWaiting(now: Long) {
    val min = StreetView.minutesToVisit(now)
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.93f)),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(
                stringResource(R.string.sv_behind),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // Nedräkning till nästa besök vid vägen
            Text(
                if (min > 0) stringResource(R.string.sv_next_in, min) else stringResource(R.string.sv_coming),
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
