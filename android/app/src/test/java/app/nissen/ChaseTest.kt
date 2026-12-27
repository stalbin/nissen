package app.nissen

import kotlin.math.hypot
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChaseTest {
    private val r = 30.0

    @Test
    fun stårKvarNärTelefonenÄrLångtBort() {
        val c = Chase(NisseWalk.Spot(0.2, 0.2), Random(1))
        val p = c.update(NisseWalk.Spot(-0.8, -0.8), r, 6.0, 1_000)
        assertEquals(NisseWalk.Spot(0.2, 0.2), p)
        assertEquals(0, c.dashes)
    }

    @Test
    fun smiterNärTelefonenKommerNäraOchHållerSigNäraTomten() {
        for (seed in 1..50) {
            val c = Chase(NisseWalk.Spot(0.9, 0.0), Random(seed))
            val phone = NisseWalk.Spot(0.8, 0.0) // 3 m bort
            c.update(phone, r, 6.0, 0)
            assertEquals(1, c.dashes)
            val after = c.position(Chase.DASH_MS)
            val moved = hypot(after.x - 0.9, after.y) * r
            assertTrue("flyttade $moved m", moved in 5.0..25.1)
            assertTrue("för långt från tomten: ${after.dist}", after.dist <= Chase.MAX_DIST + 1e-9)
            assertTrue("inte längre bort från telefonen", hypot(after.x - phone.x, after.y - phone.y) * r > 3)
        }
    }

    @Test
    fun flyttarInteIgenMittISpurten() {
        val c = Chase(NisseWalk.Spot(0.0, 0.0), Random(3))
        c.update(NisseWalk.Spot(0.0, 0.0), r, 6.0, 0)
        c.update(c.position(500), r, 6.0, 500)
        assertEquals(1, c.dashes)
    }
}
