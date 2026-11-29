package it.flipwork

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface

/**
 * Ledwall a matrice di punti (stile display dei flipper).
 * Un messaggio scorre da destra a sinistra; quando non c'e' un messaggio
 * mostra il testo di stato (punteggio, palline).
 */
class LedMatrix(val cols: Int = 128, val rows: Int = 16) {

    private class Message(val pixels: BooleanArray, val width: Int, val scroll: Boolean, var holdTime: Float)

    private val queue = ArrayDeque<Message>()
    private var current: Message? = null
    private var offset = 0f
    private var statusText = ""
    private var statusPixels: Message? = null

    private val font = Paint().apply {
        isAntiAlias = false
        color = Color.WHITE
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textSize = rows * 0.95f
    }
    private val litPaint = Paint().apply { strokeCap = Paint.Cap.ROUND; isAntiAlias = true }
    private val offPaint = Paint().apply { strokeCap = Paint.Cap.ROUND; isAntiAlias = true; color = Color.rgb(45, 22, 0) }
    private val glowPaint = Paint().apply { strokeCap = Paint.Cap.ROUND; isAntiAlias = true }
    private val framePaint = Paint().apply { color = Color.rgb(15, 8, 0) }

    private val litPts = FloatArray(cols * rows * 2)
    private val offPts = FloatArray(cols * rows * 2)

    /** Colore dei led (ambra di default). */
    var color: Int = Color.rgb(255, 150, 20)

    val isBusy: Boolean get() = current != null || queue.isNotEmpty()

    /** Accoda un messaggio. Se urgent=true sostituisce quello in corso. */
    fun show(text: String, urgent: Boolean = false) {
        val msg = render(text.uppercase(), forceScroll = false)
        if (urgent) {
            queue.clear()
            current = null
        }
        if (queue.size < 4) queue.addLast(msg)
    }

    fun setStatus(text: String) {
        if (text == statusText) return
        statusText = text
        statusPixels = render(text.uppercase(), forceScroll = false)
    }

    fun clear() {
        queue.clear(); current = null
    }

    private fun render(text: String, forceScroll: Boolean): Message {
        val textW = font.measureText(text).toInt() + 2
        val scroll = forceScroll || textW > cols
        val w = if (scroll) textW + cols * 2 else cols
        val bmp = Bitmap.createBitmap(w, rows, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val x = if (scroll) cols.toFloat() else (cols - textW) / 2f + 1
        val fm = font.fontMetrics
        val y = (rows - (fm.descent - fm.ascent)) / 2f - fm.ascent
        c.drawText(text, x, y, font)
        val px = IntArray(w * rows)
        bmp.getPixels(px, 0, w, 0, 0, w, rows)
        bmp.recycle()
        val bits = BooleanArray(w * rows) { Color.alpha(px[it]) > 110 }
        return Message(bits, w, scroll, if (scroll) 0f else 2.2f)
    }

    fun update(dt: Float) {
        val cur = current
        if (cur == null) {
            current = queue.removeFirstOrNull()
            offset = 0f
            return
        }
        if (cur.scroll) {
            offset += SCROLL_SPEED * dt
            if (offset >= cur.width - cols) current = null
        } else {
            cur.holdTime -= dt
            if (cur.holdTime <= 0f) current = null
        }
    }

    fun draw(canvas: Canvas, rect: RectF) {
        canvas.drawRoundRect(rect, rect.height() * 0.08f, rect.height() * 0.08f, framePaint)
        val pitch = minOf(rect.width() / cols, rect.height() / rows)
        val ox = rect.left + (rect.width() - pitch * cols) / 2f + pitch / 2f
        val oy = rect.top + (rect.height() - pitch * rows) / 2f + pitch / 2f
        val msg = current ?: statusPixels
        val off = if (current != null) offset.toInt() else 0
        var nl = 0
        var no = 0
        for (r in 0 until rows) {
            for (cIdx in 0 until cols) {
                val sx = cIdx + off
                val lit = msg != null && sx < msg.width && msg.pixels[r * msg.width + sx]
                val x = ox + cIdx * pitch
                val y = oy + r * pitch
                if (lit) {
                    litPts[nl++] = x; litPts[nl++] = y
                } else {
                    offPts[no++] = x; offPts[no++] = y
                }
            }
        }
        offPaint.strokeWidth = pitch * 0.62f
        canvas.drawPoints(offPts, 0, no, offPaint)
        glowPaint.color = (color and 0x00FFFFFF) or 0x55000000
        glowPaint.strokeWidth = pitch * 1.05f
        canvas.drawPoints(litPts, 0, nl, glowPaint)
        litPaint.color = color
        litPaint.strokeWidth = pitch * 0.72f
        canvas.drawPoints(litPts, 0, nl, litPaint)
    }

    companion object {
        const val SCROLL_SPEED = 55f // colonne al secondo
    }
}
