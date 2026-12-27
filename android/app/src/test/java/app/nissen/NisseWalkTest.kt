package app.nissen

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NisseWalkTest {
    private val zone = ZoneId.of("Europe/Stockholm")
    private val start = 1_798_326_000_000L // 2026-12-27 00:00 i Stockholm

    @Test
    fun sammaFroGerSammaVag() {
        val t = start + 3_600_000
        assertEquals(NisseWalk.position(42, t, zone), NisseWalk.position(42, t, zone))
    }

    @Test
    fun hallerSigMestPaTomtenMenSmiterIbland() {
        val dygn = (0 until 24 * 60).map { NisseWalk.position(7, start + it * 60_000L, zone) }
        val utanfor = dygn.count { it.dist > 1.0 }
        assertTrue("för ofta utanför: $utanfor", utanfor < dygn.size / 4)
        assertTrue("aldrig längre bort än 1,6 radier", dygn.all { it.dist < 1.7 })
        // Över en vecka och några frön ska han ha varit utanför minst någon gång
        val vecka = (1..5).sumOf { seed ->
            (0 until 7 * 24 * 12).count { NisseWalk.position(seed, start + it * 300_000L, zone).dist > 1.0 }
        }
        assertTrue(vecka > 0)
    }

    @Test
    fun rorSigMerPaNattenAnPaDagen() {
        fun rorelse(fromHour: Int, toHour: Int) = (1..20).sumOf { seed ->
            (fromHour * 60 until toHour * 60).zipWithNext().sumOf { (a, b) ->
                val p = NisseWalk.position(seed, start + a * 60_000L, zone)
                val q = NisseWalk.position(seed, start + b * 60_000L, zone)
                kotlin.math.hypot(q.x - p.x, q.y - p.y)
            }
        }
        assertTrue(rorelse(0, 4) > rorelse(10, 14) * 2)
    }

    @Test
    fun sparetSlutarDarNissenAr() {
        val t = start + 12_345_678
        val spar = NisseWalk.trail(3, t, zone = zone)
        assertEquals(NisseWalk.position(3, t, zone), spar.last())
        assertEquals(3 * 60 + 2, spar.size)
    }
}
