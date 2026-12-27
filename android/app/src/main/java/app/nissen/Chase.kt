package app.nissen

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Jakten på nissen. Samma regler som i iPhone-appen (Chase i NisseWalk.swift).
 *
 * Nissen står kvar där han är tills telefonen kommer riktigt nära ([catchMeters]). Då smiter han på
 * [DASH_MS] till ett nytt ställe 10–25 meter bort, ungefär bort från telefonen men inte för långt från tomten.
 * Positioner i bråkdelar av tomtens radie, som i [NisseWalk].
 */
class Chase(start: NisseWalk.Spot, private val random: Random = Random.Default) {
    companion object {
        const val DASH_MS = 1500L
        const val MIN_CATCH_M = 6.0
        const val MAX_CATCH_M = 15.0
        const val MAX_DIST = 1.25 // hur långt från tomtens mitt han flyr, i radier
    }

    private var from = start
    private var to = start
    private var dashStart = Long.MIN_VALUE / 2
    var lastDash = Long.MIN_VALUE / 2
        private set
    var dashes = 0
        private set

    /** Hur nära telefonen måste komma: minst 6 m, mer om positionen är osäker, högst 15 m. */
    fun catchMeters(accuracyM: Double?) = (accuracyM ?: MIN_CATCH_M).coerceIn(MIN_CATCH_M, MAX_CATCH_M)

    fun position(now: Long): NisseWalk.Spot {
        val f = ((now - dashStart).toDouble() / DASH_MS).coerceIn(0.0, 1.0)
        val s = f * f * (3 - 2 * f)
        return NisseWalk.Spot(from.x + (to.x - from.x) * s, from.y + (to.y - from.y) * s)
    }

    fun dashing(now: Long) = now - dashStart < DASH_MS

    /** Flyttar nissen om telefonen är för nära. Ger var nissen är nu. */
    fun update(phone: NisseWalk.Spot?, radiusM: Double, catchM: Double, now: Long): NisseWalk.Spot {
        val cur = position(now)
        if (phone == null || dashing(now)) return cur
        if (hypot(cur.x - phone.x, cur.y - phone.y) * radiusM >= catchM) return cur
        from = cur
        to = escape(cur, phone, radiusM)
        dashStart = now
        lastDash = now
        dashes++
        return cur
    }

    private fun escape(cur: NisseWalk.Spot, phone: NisseWalk.Spot, radiusM: Double): NisseWalk.Spot {
        val away = atan2(cur.y - phone.y, cur.x - phone.x)
        val len = (10 + 15 * random.nextDouble()) / radiusM
        repeat(12) { i ->
            // Först bort från telefonen, sedan allt mer åt sidan och tillbaka mot tomten
            val spread = 1.1 + i * 0.25
            val a = away + (random.nextDouble() - 0.5) * 2 * spread
            val c = NisseWalk.Spot(cur.x + len * cos(a), cur.y + len * sin(a))
            if (c.dist <= MAX_DIST && hypot(c.x - phone.x, c.y - phone.y) > hypot(cur.x - phone.x, cur.y - phone.y)) return c
        }
        // Instängd vid kanten: spring mot tomtens mitt, förbi telefonen
        val a = atan2(-cur.y, -cur.x) + (random.nextDouble() - 0.5)
        val c = NisseWalk.Spot(cur.x + len * cos(a), cur.y + len * sin(a))
        return if (c.dist <= MAX_DIST) c else NisseWalk.Spot(c.x / c.dist * MAX_DIST, c.y / c.dist * MAX_DIST)
    }
}

/** Telefonens position i nissens koordinater (bråkdelar av tomtens radie). */
fun Plot.toSpot(lat: Double, lon: Double) = NisseWalk.Spot(
    (lon - this.lon) * 111_320.0 * cos(this.lat * PI / 180) / radius,
    (lat - this.lat) * 111_320.0 / radius,
)
