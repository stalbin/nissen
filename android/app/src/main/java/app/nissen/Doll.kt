package app.nissen

/**
 * Leta efter nissedockan: en vuxen märker ut var dockan är gömd,
 * och appen säger varmt eller kallt efter hur långt telefonen är från den.
 */
object DollHunt {
    enum class Level { ICE, COLD, COOL, WARM, HOT, FOUND }
    enum class Trend { NONE, WARMER, COLDER }

    /** Avstånd i meter till dockan. GPS:en missar ofta några meter, så "hittad" är inom 3 meter. */
    fun level(meters: Double): Level = when {
        meters < 3 -> Level.FOUND
        meters < 6 -> Level.HOT
        meters < 12 -> Level.WARM
        meters < 20 -> Level.COOL
        meters < 35 -> Level.COLD
        else -> Level.ICE
    }

    /** Varmare eller kallare jämfört med förra mätningen, när skillnaden är minst 1,5 meter. */
    class Tracker {
        private var ref: Double? = null
        var trend = Trend.NONE; private set

        fun update(meters: Double): Trend {
            val r = ref
            if (r == null) ref = meters
            else if (r - meters >= 1.5) { trend = Trend.WARMER; ref = meters }
            else if (meters - r >= 1.5) { trend = Trend.COLDER; ref = meters }
            return trend
        }
    }

    /** Hur högt termometern står: 0 = iskallt (35 m eller mer), 1 = dockan hittad (3 m). */
    fun warmth(meters: Double): Float = ((35.0 - meters) / 32.0).coerceIn(0.04, 1.0).toFloat()

    fun distance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dx = (lon2 - lon1) * 111_320 * kotlin.math.cos(lat1 * Math.PI / 180)
        val dy = (lat2 - lat1) * 111_320
        return kotlin.math.hypot(dx, dy)
    }
}
