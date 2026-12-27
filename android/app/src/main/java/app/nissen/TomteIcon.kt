package app.nissen

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/** Ritar nissen som kartmarkering: grå rock, vitt skägg och röd luva. */
object TomteIcon {
    fun bitmap(density: Float): Bitmap {
        val s = 44 * density
        val bmp = Bitmap.createBitmap(s.toInt(), (s * 1.15f).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val w = s
        val h = s * 1.15f

        // Skugga
        p.color = Color.argb(70, 0, 0, 0)
        c.drawOval(RectF(w * 0.2f, h * 0.88f, w * 0.8f, h * 0.99f), p)

        // Rocken
        p.color = Color.rgb(110, 110, 118)
        c.drawPath(Path().apply {
            moveTo(w * 0.5f, h * 0.45f)
            lineTo(w * 0.82f, h * 0.93f)
            lineTo(w * 0.18f, h * 0.93f)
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
