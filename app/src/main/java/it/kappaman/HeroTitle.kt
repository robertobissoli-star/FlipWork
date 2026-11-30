package it.kappaman

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Titolo "da supereroe dei fumetti": lettere spesse e inclinate disposte ad arco,
 * estrusione 3D blu, contorno nero, bordo giallo e riempimento rosso sfumato.
 */
object HeroTitle {
    private val font: Typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = font
        textAlign = Paint.Align.CENTER
        textSkewX = -0.18f
        strokeJoin = Paint.Join.ROUND
    }

    private val INK = Color.rgb(25, 20, 30)
    private val NAVY = Color.rgb(13, 71, 161)
    private val YELLOW = Color.rgb(255, 214, 0)

    /**
     * Disegna il titolo centrato in (cx, baseY) entro la larghezza maxW.
     * Restituisce l'altezza occupata (circa).
     */
    fun draw(c: Canvas, text: String, cx: Float, baseY: Float, maxW: Float): Float {
        // dimensione del carattere per stare nella larghezza disponibile
        p.textSize = 100f
        p.style = Paint.Style.FILL
        val w100 = p.measureText(text) * 1.25f
        val size = min(maxW / w100 * 100f, maxW * 0.3f)
        p.textSize = size

        val widths = FloatArray(text.length)
        p.getTextWidths(text, widths)
        val spacing = size * 0.02f
        val total = widths.sum() + spacing * (text.length - 1)
        val radius = total * 1.5f          // raggio dell'arco
        val depth = size * 0.15f           // profondita' dell'estrusione

        // posizione e rotazione di ogni lettera lungo l'arco
        val xs = FloatArray(text.length)
        val ys = FloatArray(text.length)
        val rots = FloatArray(text.length)
        var acc = -total / 2f
        for (i in text.indices) {
            val ox = acc + widths[i] / 2f
            val a = ox / radius
            xs[i] = cx + radius * sin(a)
            ys[i] = baseY + radius * (1f - cos(a))
            rots[i] = Math.toDegrees(a.toDouble()).toFloat()
            acc += widths[i] + spacing
        }

        // 1) estrusione 3D blu (verso il basso a destra)
        val steps = 10
        for (s in steps downTo 1) {
            val d = depth * s / steps
            for (i in text.indices) letter(c, text[i], xs[i] + d * 0.6f, ys[i] + d, rots[i]) {
                p.style = Paint.Style.FILL_AND_STROKE
                p.strokeWidth = size * 0.16f
                p.shader = null
                p.color = if (s == steps) INK else NAVY
            }
        }
        // 2) contorno nero spesso
        for (i in text.indices) letter(c, text[i], xs[i], ys[i], rots[i]) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = size * 0.2f
            p.shader = null
            p.color = INK
        }
        // 3) bordo giallo
        for (i in text.indices) letter(c, text[i], xs[i], ys[i], rots[i]) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = size * 0.11f
            p.shader = null
            p.color = YELLOW
        }
        // 4) riempimento rosso sfumato
        val grad = LinearGradient(0f, -size * 0.75f, 0f, 0f,
            intArrayOf(Color.rgb(255, 112, 67), Color.rgb(229, 57, 53), Color.rgb(183, 28, 28)),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        for (i in text.indices) letter(c, text[i], xs[i], ys[i], rots[i]) {
            p.style = Paint.Style.FILL
            p.shader = grad
            p.color = Color.WHITE
        }
        p.shader = null
        // 5) riflesso bianco in alto
        for (i in text.indices) letter(c, text[i], xs[i] - size * 0.015f, ys[i] - size * 0.03f, rots[i]) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = size * 0.025f
            p.color = Color.argb(110, 255, 255, 255)
        }
        return size * 1.3f + depth
    }

    private inline fun letter(c: Canvas, ch: Char, x: Float, y: Float, rot: Float, setup: () -> Unit) {
        setup()
        c.save()
        c.rotate(rot, x, y)
        c.drawText(ch.toString(), x, y, p)
        c.restore()
    }
}

/** Vista per il menu: mostra il titolo da supereroe. */
@SuppressLint("ViewConstructor")
class HeroTitleView(ctx: Context, private val text: String) : View(ctx) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, (w * 0.3f).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        HeroTitle.draw(canvas, text, width / 2f, height * 0.5f, width * 0.94f)
    }
}
