package app.nissen

import java.time.Instant
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Var nissen är just nu, helt på låtsas. Samma regler finns i iPhone-appen (NisseWalk.swift) och beskrivs i README.
 *
 * Nissen går mellan punkter som byts var femte minut. Punkterna räknas fram ur ett frö (slumpat en gång per
 * installation) och tidpunkten, så att vägen han gått tidigare kan ritas upp i efterhand som ett spår.
 * Allt räknas i bråkdelar av tomtens radie: x österut, y norrut, 1.0 = tomtgränsen.
 */
object NisseWalk {
    const val SEGMENT_MIN = 5L

    enum class State { WALKING, RESTING, OUTSIDE, SLEEPING }

    data class Spot(val x: Double, val y: Double) {
        val dist get() = hypot(x, y)
    }

    private fun mix(v: Int): Int {
        var h = v
        h = h xor (h ushr 16)
        h *= 0x7feb352d
        h = h xor (h ushr 15)
        h *= 0x846ca68b.toInt()
        h = h xor (h ushr 16)
        return h
    }

    /** Ett tal i [0, 1) som bara beror på fröet, segmentet och vad det ska användas till. */
    fun rnd(seed: Int, k: Long, salt: Int): Double {
        val h = mix(seed xor mix(k.toInt() xor mix(salt)))
        return (h.toLong() and 0xffffffffL) / 4294967296.0
    }

    /** Timmen på dygnet (lokal tid) då segmentet börjar. */
    private fun hourOf(k: Long, zone: ZoneId): Int =
        Instant.ofEpochSecond(k * SEGMENT_MIN * 60).atZone(zone).hour

    /** Sannolikheten att nissen står kvar: han är ute mest i mörker och sover på dagen. */
    fun restChance(hour: Int): Double = when (hour) {
        in 10..13 -> 0.9
        in 8..9, in 14..15 -> 0.55
        else -> 0.25
    }

    fun isDay(hour: Int) = hour in 10..13

    /** Nissens tre favoritställen på tomten (ladugården, förrådet, trappan …), fasta för varje frö. */
    private fun favorite(seed: Int, i: Int): Spot {
        val a = 2 * PI * rnd(seed, -1000L - i, 21)
        val d = 0.25 + 0.6 * rnd(seed, -1000L - i, 22)
        return Spot(d * cos(a), d * sin(a))
    }

    /** Dit nissen går i segment k, utan hänsyn till vilopauser. */
    private fun target(seed: Int, k: Long): Spot {
        val r3 = rnd(seed, k, 3)
        return when {
            // Ibland smiter han ut en bit utanför tomten
            r3 < 0.07 -> {
                val a = 2 * PI * rnd(seed, k, 1)
                val d = 1.08 + 0.5 * rnd(seed, k, 2)
                Spot(d * cos(a), d * sin(a))
            }
            r3 < 0.40 -> favorite(seed, (rnd(seed, k, 4) * 3).toInt().coerceIn(0, 2))
            else -> {
                val a = 2 * PI * rnd(seed, k, 1)
                val d = 0.92 * sqrt(rnd(seed, k, 2))
                Spot(d * cos(a), d * sin(a))
            }
        }
    }

    private fun resting(seed: Int, k: Long, zone: ZoneId) = rnd(seed, k, 5) < restChance(hourOf(k, zone))

    /** Där nissen är i början av segment k (står han kvar är det samma ställe som förra segmentet). */
    fun waypoint(seed: Int, k: Long, zone: ZoneId = ZoneId.systemDefault()): Spot {
        var j = k
        while (j > k - 288 && resting(seed, j, zone)) j--
        return target(seed, j)
    }

    private fun smooth(f: Double) = f * f * (3 - 2 * f)

    /** Positionen vid en viss tidpunkt (millisekunder sedan 1970). */
    fun position(seed: Int, millis: Long, zone: ZoneId = ZoneId.systemDefault()): Spot {
        val minutes = millis / 60000.0
        val k = floor(minutes / SEGMENT_MIN).toLong()
        val f = (minutes - k * SEGMENT_MIN) / SEGMENT_MIN
        val a = waypoint(seed, k, zone)
        val b = waypoint(seed, k + 1, zone)
        // Han går den sista delen av segmentet och står still resten av tiden
        val walkFrom = 0.35 + 0.3 * rnd(seed, k, 6)
        val s = if (f < walkFrom) 0.0 else smooth((f - walkFrom) / (1 - walkFrom))
        val len = hypot(b.x - a.x, b.y - a.y)
        // Lite vinglande när han går, så att han inte går spikrakt
        val wob = if (len > 0.01) 0.06 * len * sin(PI * s) * sin(7 * s + rnd(seed, k, 7) * 6) else 0.0
        val nx = if (len > 0.01) -(b.y - a.y) / len else 0.0
        val ny = if (len > 0.01) (b.x - a.x) / len else 0.0
        return Spot(a.x + (b.x - a.x) * s + nx * wob, a.y + (b.y - a.y) * s + ny * wob)
    }

    fun state(seed: Int, millis: Long, zone: ZoneId = ZoneId.systemDefault()): State {
        val now = position(seed, millis, zone)
        val before = position(seed, millis - 4000, zone)
        val moving = hypot(now.x - before.x, now.y - before.y) > 0.0005
        val hour = Instant.ofEpochMilli(millis).atZone(zone).hour
        return when {
            now.dist > 1.0 -> State.OUTSIDE
            moving -> State.WALKING
            isDay(hour) -> State.SLEEPING
            else -> State.RESTING
        }
    }

    /** Spåret de senaste timmarna, en punkt i minuten (äldst först). */
    fun trail(seed: Int, millis: Long, hours: Int = 3, zone: ZoneId = ZoneId.systemDefault()): List<Spot> {
        val step = 60_000L
        val end = millis / step * step
        return (hours * 60 downTo 0).map { position(seed, end - it * step, zone) } + position(seed, millis, zone)
    }

    /** Om nissen flyttar sig just nu (då tar benen steg). */
    fun isMoving(seed: Int, now: Long): Boolean {
        val a = position(seed, now)
        val b = position(seed, now - 1000)
        return kotlin.math.hypot(a.x - b.x, a.y - b.y) > 0.003
    }

    /** Vilken bild av benen som visas: 0 står stilla, annars 1 och 2 om vartannat. */
    fun legStep(moving: Boolean, now: Long): Int = if (moving) 1 + ((now / 220) % 2).toInt() else 0
}
