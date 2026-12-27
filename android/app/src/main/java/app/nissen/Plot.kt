package app.nissen

import android.content.Context
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Tomten: mittpunkt och radie i meter. Sparas bara i telefonen. */
data class Plot(val lat: Double, val lon: Double, val radius: Double) {
    /** Omvandlar en punkt i nissens koordinater (bråkdelar av radien) till latitud och longitud. */
    fun toLatLon(s: NisseWalk.Spot): Pair<Double, Double> {
        val dLat = s.y * radius / 111_320.0
        val dLon = s.x * radius / (111_320.0 * cos(lat * PI / 180))
        return (lat + dLat) to (lon + dLon)
    }

    fun ring(points: Int = 72): List<Pair<Double, Double>> =
        (0..points).map { i ->
            val a = 2 * PI * i / points
            toLatLon(NisseWalk.Spot(cos(a), sin(a)))
        }

    companion object {
        const val MIN_RADIUS = 10.0
        const val MAX_RADIUS = 150.0
        const val DEFAULT_RADIUS = 30.0
    }
}

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("nissen", Context.MODE_PRIVATE)

    val seed: Int = if (prefs.contains("seed")) prefs.getInt("seed", 1) else
        Random.nextInt().also { prefs.edit().putInt("seed", it).apply() }

    var plot: Plot?
        get() = if (!prefs.contains("lat")) null else Plot(
            Double.fromBits(prefs.getLong("lat", 0L)),
            Double.fromBits(prefs.getLong("lon", 0L)),
            prefs.getFloat("radius", Plot.DEFAULT_RADIUS.toFloat()).toDouble(),
        )
        set(p) {
            val e = prefs.edit()
            if (p == null) e.remove("lat").remove("lon")
            else e.putLong("lat", p.lat.toRawBits()).putLong("lon", p.lon.toRawBits())
                .putFloat("radius", p.radius.toFloat())
            e.apply()
        }

    var showTrail: Boolean
        get() = prefs.getBoolean("trail", true)
        set(v) = prefs.edit().putBoolean("trail", v).apply()

    /** Var nissedockan är gömd (bara i telefonen). */
    var doll: Pair<Double, Double>?
        get() = if (!prefs.contains("docka.lat")) null else
            Double.fromBits(prefs.getLong("docka.lat", 0L)) to Double.fromBits(prefs.getLong("docka.lon", 0L))
        set(v) {
            val e = prefs.edit()
            if (v == null) e.remove("docka.lat").remove("docka.lon")
            else e.putLong("docka.lat", v.first.toRawBits()).putLong("docka.lon", v.second.toRawBits())
            e.apply()
        }

    /** Om välkomstrutan har visats. */
    var welcomed: Boolean
        get() = prefs.getBoolean("welcomed", false)
        set(v) = prefs.edit().putBoolean("welcomed", v).apply()
}
