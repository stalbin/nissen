package app.nissen

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

/** Kartbilder från OpenFreeMap: gratis, utan nyckel, byggda på OpenStreetMap. */
private const val STYLE = "https://tiles.openfreemap.org/styles/liberty"

/** Hur många meter i bredd kartan visar i läget Nära nissen. */
private const val CLOSE_UP_M = 12.0

class MainActivity : ComponentActivity() {
    private lateinit var billing: Billing

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val settings = Settings(this)
        val store = TrialStore(this)
        billing = Billing(this, store)
        setContent {
            val dark = isSystemInDarkTheme()
            val colors = if (dark) darkColorScheme(primary = Color(0xFFE05A5A))
            else lightColorScheme(primary = Color(0xFFB3202B))
            MaterialTheme(colorScheme = colors) {
                val subscribed by billing.subscribed.collectAsState()
                val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
                LaunchedEffect(Unit) { while (true) { delay(60_000); now.longValue = System.currentTimeMillis() } }
                val phase = remember(subscribed, now.longValue) { store.phase() }
                if (phase == TrialPolicy.Phase.LOCKED) LockedScreen(billing) { billing.buy(this) }
                else NissenScreen(settings, billing, reminder = phase == TrialPolicy.Phase.REMINDER)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        billing.refresh()
    }
}

@Composable
fun NissenScreen(settings: Settings, billing: Billing, reminder: Boolean) {
    val context = LocalContext.current
    val price by billing.price.collectAsState()
    val billingMessage by billing.message.collectAsState()
    var streetOpen by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<StreetView.Camera?>(null) }
    var plot by remember { mutableStateOf(settings.plot) }
    var editing by remember { mutableStateOf(false) }
    var showTrail by remember { mutableStateOf(settings.showTrail) }
    var showAbout by remember { mutableStateOf(false) }
    // Första gången: välkomstrutan och sedan introduktionen
    var showWelcome by remember { mutableStateOf(!settings.welcomed) }
    var showGuide by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var chase by remember { mutableStateOf<Chase?>(null) }
    var closeUp by remember { mutableStateOf(false) }
    var aerial by remember { mutableStateOf(false) }
    // Nissedockan: föräldern märker ut var den är gömd, barnen letar med varmt och kallt
    var doll by remember { mutableStateOf(settings.doll) }
    var parentMode by remember { mutableStateOf(false) }
    val dollTracker = remember(doll) { DollHunt.Tracker() }
    var hasLocation by remember { mutableStateOf(hasLocationPermission(context)) }
    val phone by rememberPhoneLocation(hasLocation)
    val chaseNoLocation = stringResource(R.string.chase_no_location)
    val noLocation = stringResource(R.string.no_location)
    val noneLeft = stringResource(R.string.sv_none_left)
    val reminderText = stringResource(R.string.trial_reminder, price ?: "1 €")
    val thanks = stringResource(R.string.thanks)
    val parentHold = stringResource(R.string.parent_hold)
    val unavailable = stringResource(R.string.store_unavailable)
    LaunchedEffect(reminder) { if (reminder) message = reminderText }
    LaunchedEffect(billingMessage) {
        when (billingMessage) {
            Billing.Message.THANKS -> message = thanks
            Billing.Message.UNAVAILABLE -> message = unavailable
            null -> {}
        }
        billing.clearMessage()
    }
    // Var Googles närmaste gatubild togs (gratis att fråga); behövs för att veta om nissen syns från vägen
    LaunchedEffect(plot) { camera = plot?.let { StreetView.nearestCamera(context, it) } }
    BackHandler(streetOpen) { streetOpen = false }

    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            // Under jakten behövs fler bilder i sekunden, så att nissens spurt syns,
            // och när han går byter benen läge några gånger i sekunden
            delay(when {
                chase != null -> 100
                NisseWalk.isMoving(settings.seed, now) -> 220
                camera != null && StreetView.visitWeight(now).let { it > 0.0 && it < 1.0 } -> 220
                else -> 1000
            })
        }
    }

    fun savePlot(p: Plot) {
        plot = p
        settings.plot = p
    }

    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        hasLocation = hasLocationPermission(context)
        if (res.values.any { it }) currentLocation(context) { loc ->
            if (loc == null) message = noLocation
            else savePlot(Plot(loc.latitude, loc.longitude, plot?.radius ?: Plot.DEFAULT_RADIUS))
        } else {
            message = noLocation
            editing = true
        }
    }
    fun locate() = askLocation.launch(
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    )

    // Var nissen är: på sin vanliga runda, eller under jakten där telefonen jagar honom
    val c = chase
    val pl = plot
    val phoneSpot = phone?.let { l -> pl?.toSpot(l.latitude, l.longitude) }
    val nisse = when {
        pl == null -> null
        c != null -> c.update(
            phoneSpot, pl.radius, c.catchMeters(phone?.takeIf { it.hasAccuracy() }?.accuracy?.toDouble()), now,
        )
        else -> StreetView.position(settings.seed, now, camera, pl)
    }

    // Avståndet till dockan när barnen letar (för termometern)
    val huntMeters: Double? = doll?.takeIf { !parentMode && !editing && chase == null }?.let { d ->
        phone?.let { DollHunt.distance(it.latitude, it.longitude, d.first, d.second) }
    }
    val hunt: Pair<String, String?>? = doll?.takeIf { !parentMode && !editing && chase == null }?.let { d ->
        val ph = phone
        if (ph == null) stringResource(R.string.hunt_no_location) to null
        else {
            val m = DollHunt.distance(ph.latitude, ph.longitude, d.first, d.second)
            val trend = dollTracker.update(m)
            stringResource(when (DollHunt.level(m)) {
                DollHunt.Level.ICE -> R.string.hunt_ice
                DollHunt.Level.COLD -> R.string.hunt_cold
                DollHunt.Level.COOL -> R.string.hunt_cool
                DollHunt.Level.WARM -> R.string.hunt_warm
                DollHunt.Level.HOT -> R.string.hunt_hot
                DollHunt.Level.FOUND -> R.string.hunt_found
            }) to when (trend) {
                DollHunt.Trend.WARMER -> stringResource(R.string.hunt_warmer)
                DollHunt.Trend.COLDER -> stringResource(R.string.hunt_colder)
                DollHunt.Trend.NONE -> null
            }
        }
    }
    val setDoll: (Double, Double) -> Unit = { lat, lon -> doll = lat to lon; settings.doll = doll }

    val visit = if (camera != null) StreetView.visitWeight(now) else 0.0
    val legStep = NisseWalk.legStep(
        chase?.dashing(now) ?: (NisseWalk.isMoving(settings.seed, now) || (visit > 0.0 && visit < 1.0)), now,
    )

    Box(Modifier.fillMaxSize()) {
        // Kartan tas bort medan gatubilden är öppen och byggs upp på nytt när den stängs.
        // Annars kunde gatubildens grafik ta kartans med sig, så att nissen och spåret försvann.
        if (streetOpen) Box(Modifier.fillMaxSize())
        else if (aerial) AerialMap(
            plot = plot,
            seed = settings.seed,
            now = now,
            nisse = nisse,
            phone = phone?.let { it.latitude to it.longitude },
            showTrail = showTrail && chase == null,
            closeUp = closeUp,
            legStep = legStep,
            doll = doll.takeIf { parentMode },
            onTap = { ll ->
                if (parentMode) setDoll(ll.first, ll.second)
                else if (editing) savePlot(Plot(ll.first, ll.second, plot?.radius ?: Plot.DEFAULT_RADIUS))
            },
        ) else NisseMap(
            plot = plot,
            seed = settings.seed,
            now = now,
            nisse = nisse,
            phone = phone?.let { it.latitude to it.longitude },
            showTrail = showTrail && chase == null,
            closeUp = closeUp,
            legStep = legStep,
            doll = doll.takeIf { parentMode },
            onTap = { ll ->
                if (parentMode) setDoll(ll.latitude, ll.longitude)
                else if (editing) savePlot(Plot(ll.latitude, ll.longitude, plot?.radius ?: Plot.DEFAULT_RADIUS))
            },
        )

        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // (i) och kugghjulet uppe till höger, alltid synliga
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { StatusCard(plot, settings.seed, now, editing, chase, hunt, parentMode, peeking = visit >= 1.0) }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton({ showGuide = true }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(44.dp)) {
                        Text("i", fontWeight = FontWeight.Bold)
                    }
                    FilledTonalButton({ showSettings = true }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(44.dp)) {
                        Text("⚙")
                    }
                    // Föräldraläget: håll inne i tre sekunder
                    ParentButton(onHint = { message = parentHold }) { editing = false; chase = null; parentMode = true }
                    huntMeters?.let { Thermometer(DollHunt.warmth(it), Modifier.padding(top = 6.dp)) }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val cam = camera
                val p = plot
                // Gatubilden: knappen när nissen syns från vägen, annars en rad om att han är på baksidan
                if (!editing && !parentMode && chase == null && cam != null && p != null) {
                    if (StreetView.visible(cam, p, StreetView.position(settings.seed, now, cam, p), now)) {
                        val left = StreetView.leftToday(context)
                        StreetViewButton(left) {
                            if (left == 0) message = noneLeft
                            else { StreetView.countOne(context); streetOpen = true }
                        }
                    } else StreetViewWaiting(now)
                }
                message?.let {
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(it, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            TextButton({ message = null }) { Text(stringResource(R.string.close)) }
                        }
                    }
                }
                if (parentMode) {
                    // Föräldraläget: tryck på kartan där dockan är gömd
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(stringResource(R.string.parent_hint), style = MaterialTheme.typography.bodyMedium)
                            if (doll == null) Text(
                                stringResource(R.string.doll_none),
                                Modifier.padding(top = 6.dp),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            // Föräldern står vid dockan: telefonens position blir gömstället
                            OutlinedButton(
                                { phone?.let { setDoll(it.latitude, it.longitude) } },
                                Modifier.fillMaxWidth().padding(top = 8.dp),
                                enabled = phone != null,
                            ) { Text("📍 " + stringResource(R.string.doll_here)) }
                            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton({ doll = null; settings.doll = null }, enabled = doll != null) {
                                    Text(stringResource(R.string.doll_remove))
                                }
                                Spacer(Modifier.weight(1f))
                                Button({ parentMode = false }) { Text(stringResource(R.string.done)) }
                            }
                        }
                    }
                } else if (editing) {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(stringResource(R.string.edit_hint), style = MaterialTheme.typography.bodyMedium)
                            val r = plot?.radius ?: Plot.DEFAULT_RADIUS
                            Text(stringResource(R.string.size, r.toInt()), Modifier.padding(top = 8.dp))
                            Slider(
                                value = r.toFloat(),
                                onValueChange = { v -> plot?.let { savePlot(it.copy(radius = v.toDouble())) } },
                                valueRange = Plot.MIN_RADIUS.toFloat()..Plot.MAX_RADIUS.toFloat(),
                                enabled = plot != null,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(::locate) { Text(stringResource(R.string.my_location)) }
                                Spacer(Modifier.weight(1f))
                                Button({ editing = false }, enabled = plot != null) { Text(stringResource(R.string.done)) }
                            }
                        }
                    }
                } else {
                    // Knapparna kan skrollas i sidled om de inte får plats
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                    Row(
                        Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalButton({ editing = true }) { Text(stringResource(R.string.move_plot)) }
                        FilterChip(
                            selected = closeUp,
                            onClick = { closeUp = !closeUp },
                            label = { Text(stringResource(R.string.close_up)) },
                        )
                        // Flygbild från Google; kräver nyckeln
                        if (BuildConfig.MAPS_API_KEY.isNotEmpty()) FilterChip(
                            selected = aerial,
                            onClick = { aerial = !aerial },
                            label = { Text(stringResource(R.string.satellite)) },
                        )
                        FilterChip(
                            selected = chase != null,
                            onClick = {
                                if (chase != null) chase = null
                                else if (!hasLocation) { message = chaseNoLocation; locate() }
                                else plot?.let { chase = Chase(StreetView.position(settings.seed, now, camera, it)) }
                            },
                            label = { Text(stringResource(if (chase != null) R.string.chase_stop else R.string.chase)) },
                        )
                        if (chase == null) FilterChip(
                            selected = showTrail,
                            onClick = { showTrail = !showTrail; settings.showTrail = showTrail },
                            label = { Text(stringResource(R.string.trail)) },
                        )
                    }
                    }
                }
            }
        }
    }

    plot?.let { p -> if (streetOpen) StreetViewScreen(p, settings.seed, now) { streetOpen = false } }

    // Första gången: fråga efter platsen så att tomten hamnar rätt
    // (väntar tills välkomstrutan och introduktionen är stängda)
    LaunchedEffect(showWelcome, showGuide) {
        if (!showWelcome && !showGuide && plot == null && !editing) { editing = true; locate() }
    }

    if (showWelcome) WelcomeDialog(price ?: "1 €") {
        showWelcome = false; settings.welcomed = true; showGuide = true
    }
    if (showGuide) GuideDialog(onAbout = { showGuide = false; showAbout = true }) { showGuide = false }
    if (showSettings) LanguageDialog { showSettings = false }

    if (showAbout) AlertDialog(
        onDismissRequest = { showAbout = false },
        confirmButton = { TextButton({ showAbout = false }) { Text(stringResource(R.string.close)) } },
        title = { Text(stringResource(R.string.about_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.about_text))
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.about_privacy), style = MaterialTheme.typography.bodySmall)
            }
        },
    )
}

@Composable
private fun StatusCard(
    plot: Plot?, seed: Int, now: Long, editing: Boolean, chase: Chase?,
    hunt: Pair<String, String?>?, parentMode: Boolean, peeking: Boolean,
) {
    val text = when {
        parentMode -> stringResource(R.string.parent_mode)
        hunt != null -> hunt.first
        plot == null -> stringResource(R.string.first_hint)
        editing -> stringResource(R.string.move_plot)
        chase != null && now - chase.lastDash < 4000 -> stringResource(R.string.chase_fled)
        chase != null -> stringResource(R.string.chase_waiting)
        peeking -> stringResource(R.string.status_peeking)
        else -> when (NisseWalk.state(seed, now)) {
            NisseWalk.State.WALKING -> stringResource(R.string.status_walking)
            NisseWalk.State.RESTING -> stringResource(R.string.status_resting)
            NisseWalk.State.OUTSIDE -> stringResource(R.string.status_outside)
            NisseWalk.State.SLEEPING -> stringResource(R.string.status_sleeping)
        }
    }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.93f)),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (hunt?.second != null) Text(hunt.second!!, style = MaterialTheme.typography.bodyMedium)
            if (chase != null && chase.dashes > 0) Text(
                stringResource(R.string.chase_count, chase.dashes),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                stringResource(if (hunt != null) R.string.hunt_title else R.string.pretend),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun latLng(p: Pair<Double, Double>) = LatLng(p.first, p.second)
private fun point(p: Pair<Double, Double>) = Point.fromLngLat(p.second, p.first)

@Composable
private fun NisseMap(
    plot: Plot?,
    seed: Int,
    now: Long,
    nisse: NisseWalk.Spot?,
    phone: Pair<Double, Double>?,
    showTrail: Boolean,
    closeUp: Boolean,
    legStep: Int,
    doll: Pair<Double, Double>?,
    onTap: (LatLng) -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    val tap by rememberUpdatedState(onTap)

    val mapView = remember {
        MapLibre.getInstance(context)
        MapView(context).apply { onCreate(null) }
    }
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

    LaunchedEffect(mapView) {
        mapView.getMapAsync { m ->
            map = m
            m.uiSettings.isRotateGesturesEnabled = false
            m.uiSettings.isTiltGesturesEnabled = false
            m.addOnMapClickListener { tap(it); true }
            // Utan tomt: hela Norden
            m.cameraPosition = org.maplibre.android.camera.CameraPosition.Builder()
                .target(LatLng(62.0, 15.0)).zoom(3.5).build()
            m.setStyle(Style.Builder().fromUri(STYLE)) { s ->
                for (step in 0..2) s.addImage("tomte$step", TomteIcon.bitmap(context.resources.displayMetrics.density, step))
                s.addSource(GeoJsonSource("tomt"))
                s.addSource(GeoJsonSource("spar"))
                s.addSource(GeoJsonSource("nisse"))
                s.addSource(GeoJsonSource("telefon"))
                s.addSource(GeoJsonSource("docka"))
                s.addLayer(FillLayer("tomt-yta", "tomt").withProperties(
                    PropertyFactory.fillColor("#2E7D32"), PropertyFactory.fillOpacity(0.10f),
                ))
                s.addLayer(LineLayer("tomt-kant", "tomt").withProperties(
                    PropertyFactory.lineColor("#2E7D32"), PropertyFactory.lineWidth(2.5f),
                    PropertyFactory.lineDasharray(arrayOf(2f, 1.5f)), PropertyFactory.lineOpacity(0.8f),
                ))
                s.addLayer(LineLayer("spar-linje", "spar").withProperties(
                    PropertyFactory.lineColor("#6D4C41"), PropertyFactory.lineWidth(3f),
                    PropertyFactory.lineDasharray(arrayOf(0.2f, 1.6f)), PropertyFactory.lineOpacity(0.75f),
                    PropertyFactory.lineCap("round"),
                ))
                // Telefonen: en blå prick med vit kant, under nissen
                s.addLayer(CircleLayer("telefon-prick", "telefon").withProperties(
                    PropertyFactory.circleRadius(8f), PropertyFactory.circleColor("#1E88E5"),
                    PropertyFactory.circleStrokeColor("#FFFFFF"), PropertyFactory.circleStrokeWidth(3f),
                ))
                // Dockans gömställe, bara i föräldraläget: en guldprick
                s.addLayer(CircleLayer("docka-prick", "docka").withProperties(
                    PropertyFactory.circleRadius(9f), PropertyFactory.circleColor("#FFB300"),
                    PropertyFactory.circleStrokeColor("#5D4037"), PropertyFactory.circleStrokeWidth(3f),
                ))
                s.addLayer(SymbolLayer("nisse-ikon", "nisse").withProperties(
                    PropertyFactory.iconImage("tomte0"), PropertyFactory.iconAnchor("bottom"),
                    PropertyFactory.iconAllowOverlap(true), PropertyFactory.iconIgnorePlacement(true),
                ))
                style = s
            }
        }
    }

    // Nära nissen: kameran följer honom och visar ungefär 12 meter i bredd
    LaunchedEffect(map, plot, closeUp, nisse) {
        val m = map ?: return@LaunchedEffect
        val p = plot ?: return@LaunchedEffect
        val n = nisse ?: return@LaunchedEffect
        if (!closeUp) return@LaunchedEffect
        val widthDp = mapView.width / context.resources.displayMetrics.density
        if (widthDp <= 0f) return@LaunchedEffect
        // I MapLibre är jorden 512 dp bred vid zoom 0
        val zoom = kotlin.math.log2(40_075_016.686 * kotlin.math.cos(p.lat * Math.PI / 180) * widthDp / (512 * CLOSE_UP_M))
        m.easeCamera(CameraUpdateFactory.newLatLngZoom(latLng(p.toLatLon(n)), zoom), 900)
    }

    // Kameran visar hela tomten när den flyttas, ändrar storlek eller när man lämnar Nära nissen
    LaunchedEffect(map, plot, closeUp) {
        if (closeUp) return@LaunchedEffect
        val m = map ?: return@LaunchedEffect
        val p = plot ?: return@LaunchedEffect
        val wide = p.copy(radius = p.radius * 1.9)
        val b = LatLngBounds.Builder().includes(wide.ring(16).map(::latLng)).build()
        m.animateCamera(CameraUpdateFactory.newLatLngBounds(b, 40), 600)
    }

    // Tomtgränsen
    LaunchedEffect(style, plot) {
        val s = style ?: return@LaunchedEffect
        val src = s.getSourceAs<GeoJsonSource>("tomt") ?: return@LaunchedEffect
        val p = plot
        src.setGeoJson(
            if (p == null) FeatureCollection.fromFeatures(emptyList())
            else FeatureCollection.fromFeature(Feature.fromGeometry(Polygon.fromLngLats(listOf(p.ring().map(::point)))))
        )
    }

    // Spåret räknas om en gång i minuten
    val minute = now / 60_000
    LaunchedEffect(style, plot, showTrail, minute) {
        val s = style ?: return@LaunchedEffect
        val src = s.getSourceAs<GeoJsonSource>("spar") ?: return@LaunchedEffect
        val p = plot
        src.setGeoJson(
            if (p == null || !showTrail) FeatureCollection.fromFeatures(emptyList())
            else FeatureCollection.fromFeature(
                Feature.fromGeometry(LineString.fromLngLats(NisseWalk.trail(seed, now).map { point(p.toLatLon(it)) }))
            )
        )
    }

    // Nissen själv
    LaunchedEffect(style, plot, nisse) {
        val s = style ?: return@LaunchedEffect
        val src = s.getSourceAs<GeoJsonSource>("nisse") ?: return@LaunchedEffect
        val p = plot
        src.setGeoJson(
            if (p == null || nisse == null) FeatureCollection.fromFeatures(emptyList())
            else FeatureCollection.fromFeature(Feature.fromGeometry(point(p.toLatLon(nisse))))
        )
    }

    // Benen tar steg när nissen flyttar sig
    LaunchedEffect(style, legStep) {
        val s = style ?: return@LaunchedEffect
        s.getLayer("nisse-ikon")?.setProperties(PropertyFactory.iconImage("tomte$legStep"))
    }

    LaunchedEffect(style, doll) {
        val s = style ?: return@LaunchedEffect
        val src = s.getSourceAs<GeoJsonSource>("docka") ?: return@LaunchedEffect
        src.setGeoJson(
            if (doll == null) FeatureCollection.fromFeatures(emptyList())
            else FeatureCollection.fromFeature(Feature.fromGeometry(point(doll)))
        )
    }

    // Telefonens position
    LaunchedEffect(style, phone) {
        val s = style ?: return@LaunchedEffect
        val src = s.getSourceAs<GeoJsonSource>("telefon") ?: return@LaunchedEffect
        src.setGeoJson(
            if (phone == null) FeatureCollection.fromFeatures(emptyList())
            else FeatureCollection.fromFeature(Feature.fromGeometry(point(phone)))
        )
    }

    AndroidView({ mapView }, Modifier.fillMaxSize())
}

/** Hämtar telefonens position en gång. Den används bara för att lägga tomten rätt och lämnar aldrig telefonen. */
@SuppressLint("MissingPermission")
private fun currentLocation(context: Context, done: (Location?) -> Unit) {
    val granted = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    if (!granted) return done(null)
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
    val provider = providers.firstOrNull() ?: return done(null)
    var answered = false
    val fallback = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }
    LocationManagerCompat.getCurrentLocation(
        lm, provider, CancellationSignal(), ContextCompat.getMainExecutor(context),
    ) { loc ->
        if (!answered) { answered = true; done(loc ?: fallback) }
    }
}

private fun hasLocationPermission(context: Context) =
    listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

/**
 * Telefonens position medan appen syns på skärmen (uppdateras ungefär varje sekund). Stängs av när appen
 * hamnar i bakgrunden. Positionen används bara i telefonen.
 */
@SuppressLint("MissingPermission")
@Composable
private fun rememberPhoneLocation(enabled: Boolean): androidx.compose.runtime.State<Location?> {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state = remember { mutableStateOf<Location?>(null) }
    DisposableEffect(enabled, lifecycle) {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val listener = android.location.LocationListener { loc ->
            val cur = state.value
            // En GPS-position är exaktare: nätets position används bara om GPS inte hörts av på en stund
            val skip = loc.provider == LocationManager.NETWORK_PROVIDER && cur?.provider == LocationManager.GPS_PROVIDER &&
                loc.time - cur.time < 10_000
            if (!skip) state.value = loc
        }
        fun start() {
            if (!enabled || !hasLocationPermission(context)) return
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
                .forEach { runCatching { lm.requestLocationUpdates(it, 1000L, 0f, listener, android.os.Looper.getMainLooper()) } }
        }
        fun stop() = runCatching { lm.removeUpdates(listener) }
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> start()
                Lifecycle.Event.ON_STOP -> stop()
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) start()
        onDispose { lifecycle.removeObserver(obs); stop() }
    }
    return state
}
