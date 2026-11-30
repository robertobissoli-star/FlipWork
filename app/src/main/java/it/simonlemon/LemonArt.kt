package it.simonlemon

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path

/** Disegni cartoon condivisi: il limone. */
object LemonArt {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = Color.rgb(25, 20, 30)
        strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()

    /** Limone cartoon centrato in (x, y), raggio r, ruotato di rot gradi. */
    fun drawLemon(c: Canvas, x: Float, y: Float, r: Float, rot: Float, outline: Float, alpha: Int = 255) {
        c.save()
        c.translate(x, y)
        c.rotate(rot)
        ink.strokeWidth = outline
        ink.alpha = alpha
        // corpo: ellisse con due punte
        path.reset()
        path.moveTo(-r * 1.32f, 0f)
        path.cubicTo(-r * 1.15f, -r * 0.25f, -r * 1.0f, -r * 0.95f, 0f, -r * 0.92f)
        path.cubicTo(r * 1.0f, -r * 0.95f, r * 1.15f, -r * 0.25f, r * 1.32f, 0f)
        path.cubicTo(r * 1.15f, r * 0.25f, r * 1.0f, r * 0.95f, 0f, r * 0.92f)
        path.cubicTo(-r * 1.0f, r * 0.95f, -r * 1.15f, r * 0.25f, -r * 1.32f, 0f)
        path.close()
        fill.color = Color.argb(alpha, 255, 235, 59)
        c.drawPath(path, fill)
        // ombra in basso
        fill.color = Color.argb(alpha * 90 / 255, 245, 127, 23)
        c.drawOval(-r * 0.9f, r * 0.15f, r * 0.9f, r * 0.85f, fill)
        // riflesso
        fill.color = Color.argb(alpha * 170 / 255, 255, 255, 255)
        c.drawOval(-r * 0.6f, -r * 0.7f, -r * 0.05f, -r * 0.4f, fill)
        c.drawPath(path, ink)
        // foglia
        path.reset()
        path.moveTo(r * 1.1f, -r * 0.2f)
        path.quadTo(r * 1.3f, -r * 1.1f, r * 0.45f, -r * 1.25f)
        path.quadTo(r * 0.7f, -r * 0.5f, r * 1.1f, -r * 0.2f)
        path.close()
        fill.color = Color.argb(alpha, 102, 187, 106)
        c.drawPath(path, fill)
        c.drawPath(path, ink)
        c.restore()
        ink.alpha = 255
    }
}
