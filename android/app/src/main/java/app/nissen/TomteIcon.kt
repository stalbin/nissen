package app.nissen

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/**
 * Ritar nissen som kartmarkering: grå rock, vitt skägg, röd luva, korta ben och stövlar.
 * step 0 = står stilla, 1 = vänster fot lyft, 2 = höger fot lyft (växlas när han går).
 */
object TomteIcon {
    fun bitmap(density: Float, step: Int = 0): Bitmap {
        val s = 44 * density
        val bmp = Bitmap.createBitmap(s.toInt(), (s * 1.15f).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val w = s
        val h = s * 1.15f

        // Skugga
        p.color = Color.argb(70, 0, 0, 0)
        c.drawOval(RectF(w * 0.2f, h * 0.88f, w * 0.8f, h * 0.99f), p)

        // Benen och stövlarna; den lyfta foten sitter lite högre
        for ((i, x) in listOf(0.37f, 0.55f).withIndex()) {
            val lift = if (step == i + 1) 0.045f else 0f
            p.color = Color.rgb(70, 70, 78)
            c.drawRect(w * x, h * 0.78f, w * (x + 0.08f), h * (0.89f - lift), p)
            p.color = Color.rgb(78, 52, 40)
            val bx = if (i == 0) 0.30f else 0.54f
            c.drawOval(RectF(w * bx, h * (0.86f - lift), w * (bx + 0.16f), h * (0.93f - lift)), p)
        }

        // Rocken, som slutar ovanför knäna
        p.color = Color.rgb(110, 110, 118)
        c.drawPath(Path().apply {
            moveTo(w * 0.5f, h * 0.45f)
            lineTo(w * 0.747f, h * 0.82f)
            lineTo(w * 0.253f, h * 0.82f)
            close()
        }, p)

        // Ansiktet
        p.color = Color.rgb(242, 200, 170)
        c.drawCircle(w * 0.5f, h * 0.47f, w * 0.13f, p)

        // Skägget
        p.color = Color.WHITE
        c.drawPath(Path().apply {
            moveTo(w * 0.34f, h * 0.5f)
            quadTo(w * 0.5f, h * 0.9f, w * 0.66f, h * 0.5f)
            close()
        }, p)

        // Näsan
        p.color = Color.rgb(222, 150, 130)
        c.drawCircle(w * 0.5f, h * 0.5f, w * 0.035f, p)

        // Luvan, med spetsen böjd åt sidan
        p.color = Color.rgb(200, 30, 40)
        c.drawPath(Path().apply {
            moveTo(w * 0.3f, h * 0.44f)
            quadTo(w * 0.42f, h * 0.05f, w * 0.78f, h * 0.12f)
            quadTo(w * 0.6f, h * 0.22f, w * 0.7f, h * 0.44f)
            close()
        }, p)
        p.color = Color.WHITE
        c.drawCircle(w * 0.8f, h * 0.13f, w * 0.06f, p)

        // Kant runt alltihop så att han syns mot kartan
        p.style = Paint.Style.STROKE
        p.strokeWidth = density
        p.color = Color.argb(90, 0, 0, 0)
        c.drawCircle(w * 0.5f, h * 0.47f, w * 0.13f, p)
        return bmp
    }
}
