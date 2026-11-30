package it.simonlemon

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Schermata di avvio SIMON LEMON.
 * Passa al menu dopo 6 secondi o con un tocco. Il pulsante "Compra il libro" apre il link
 * nel browser e annulla il passaggio automatico.
 */
class SplashActivity : Activity() {
    private var done = false
    private val autoGo = Runnable { goOn() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(SplashView(this, onTap = { goOn() }, onBuy = { buyBook() }))
        window.decorView.postDelayed(autoGo, AUTO_MS)
    }

    private fun buyBook() {
        window.decorView.removeCallbacks(autoGo)
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BOOK_URL)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Nessun browser disponibile per aprire il link", Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroy() {
        window.decorView.removeCallbacks(autoGo)
        super.onDestroy()
    }

    companion object {
        /** Link del libro. */
        const val BOOK_URL = "https://amzn.eu/d/0jldOF6u"
        const val AUTO_MS = 6000L
    }

    private fun goOn() {
        if (done || isFinishing) return
        done = true
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}

@SuppressLint("ViewConstructor")
class SplashView(ctx: Context, private val onTap: () -> Unit, private val onBuy: () -> Unit) : View(ctx) {
    private val buyRect = RectF()
    private var buyPressed = false
    private val txtStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; typeface = Typeface.create("casual", Typeface.BOLD)
        style = Paint.Style.STROKE; color = Color.rgb(25, 20, 30); strokeJoin = Paint.Join.ROUND
    }
    private val start = System.nanoTime()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = Color.rgb(25, 20, 30); strokeJoin = Paint.Join.ROUND
    }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; typeface = Typeface.create("casual", Typeface.BOLD); color = Color.rgb(51, 105, 30)
    }
    private val path = Path()
    private val drops = Array(14) { floatArrayOf(Random.nextFloat(), Random.nextFloat(), 0.5f + Random.nextFloat(), Random.nextFloat() * 360f) }

    /** Immagine di avvio del mockup: res/drawable/splash_art.jpg. */
    private val art: Bitmap? = try {
        BitmapFactory.decodeResource(resources, R.drawable.splash_art, BitmapFactory.Options().apply { inScaled = false })
    } catch (e: Exception) {
        null
    }

    override fun onDraw(c: Canvas) {
        val t = (System.nanoTime() - start) / 1e9f
        val w = width.toFloat()
        val h = height.toFloat()
        val u = min(w, h) / 100f
        val outline = u * 0.8f
        ink.strokeWidth = outline

        // raggi di sole che ruotano
        c.drawColor(Color.rgb(255, 213, 79))
        val cx = w / 2f
        val cy = h * 0.42f
        val big = maxOf(w, h)
        fill.color = Color.rgb(255, 238, 88)
        for (i in 0 until 16) {
            val a0 = t * 0.3f + i * (Math.PI.toFloat() * 2f / 16f)
            val a1 = a0 + Math.PI.toFloat() / 16f
            path.reset()
            path.moveTo(cx, cy)
            path.lineTo(cx + cos(a0) * big, cy + sin(a0) * big)
            path.lineTo(cx + cos(a1) * big, cy + sin(a1) * big)
            path.close()
            c.drawPath(path, fill)
        }

        // limoni che cadono
        for (d in drops) {
            val y = ((d[1] + t * 0.25f * d[2]) % 1.2f) * h - h * 0.1f
            LemonArt.drawLemon(c, d[0] * w, y, u * 4f * d[2], d[3] + t * 90f * d[2], outline * 0.7f)
        }

        // immagine dell'utente, oppure un grande limone disegnato
        val a = art
        if (a != null) {
            val maxW = w * 0.96f
            val maxH = h * 0.34f
            val k = min(maxW / a.width, maxH / a.height) * (1f + 0.015f * sin(t * 3f))
            val dw = a.width * k
            val dh = a.height * k
            val top = h * 0.36f
            val r = RectF(cx - dw / 2f, top, cx + dw / 2f, top + dh)
            fill.color = Color.WHITE
            c.drawRoundRect(r.left - u * 1.5f, r.top - u * 1.5f, r.right + u * 1.5f, r.bottom + u * 1.5f, u * 3f, u * 3f, fill)
            ink.strokeWidth = outline * 1.5f
            c.drawRoundRect(r.left - u * 1.5f, r.top - u * 1.5f, r.right + u * 1.5f, r.bottom + u * 1.5f, u * 3f, u * 3f, ink)
            ink.strokeWidth = outline
            c.drawBitmap(a, null, r, null)
        } else {
            val bounce = 1f + 0.04f * sin(t * 6f)
            LemonArt.drawLemon(c, cx, h * 0.55f, u * 22f * bounce, -12f, outline * 1.5f)
            // faccina del limone
            fill.color = Color.WHITE
            c.drawCircle(cx - u * 9f, h * 0.53f, u * 4f, fill); c.drawCircle(cx - u * 9f, h * 0.53f, u * 4f, ink)
            c.drawCircle(cx + u * 7f, h * 0.53f, u * 4f, fill); c.drawCircle(cx + u * 7f, h * 0.53f, u * 4f, ink)
            fill.color = Color.rgb(25, 20, 30)
            c.drawCircle(cx - u * 8f, h * 0.535f, u * 1.8f, fill)
            c.drawCircle(cx + u * 8f, h * 0.535f, u * 1.8f, fill)
            c.drawArc(cx - u * 8f, h * 0.55f, cx + u * 6f, h * 0.55f + u * 8f, 10f, 160f, false, ink)
        }

        // titolo
        val titleW = w * 0.92f
        HeroTitle.draw(c, "SIMON", cx, h * 0.14f, titleW * 0.75f)
        HeroTitle.draw(c, "LEMON", cx, h * 0.26f, titleW * 0.75f)
        txt.textSize = u * 5f
        drawBuyButton(c, cx, h * 0.8f, w, u, outline, t)
        txt.textSize = u * 5f
        txt.color = Color.rgb(51, 105, 30)
        c.drawText("Tocca per entrare", cx, h * 0.94f, txt)
        postInvalidateOnAnimation()
    }

    /** Pulsante cartoon "Compra il libro" con l'icona di un libro. */
    private fun drawBuyButton(c: Canvas, cx: Float, cy: Float, w: Float, u: Float, outline: Float, t: Float) {
        val pulse = if (buyPressed) 0.95f else 1f + 0.03f * sin(t * 4f)
        val bw = w * 0.78f * pulse
        val bh = u * 15f * pulse
        buyRect.set(cx - bw / 2f, cy - bh / 2f, cx + bw / 2f, cy + bh / 2f)
        val r = bh / 2f
        // ombra 3D
        fill.color = Color.rgb(27, 94, 32)
        c.drawRoundRect(buyRect.left, buyRect.top + u * 1.5f, buyRect.right, buyRect.bottom + u * 1.5f, r, r, fill)
        fill.color = if (buyPressed) Color.rgb(56, 142, 60) else Color.rgb(67, 160, 71)
        c.drawRoundRect(buyRect, r, r, fill)
        ink.strokeWidth = outline * 1.4f
        c.drawRoundRect(buyRect, r, r, ink)
        // icona libro
        val ix = buyRect.left + bh * 0.75f
        val iy = cy
        val s = bh * 0.32f
        fill.color = Color.rgb(255, 235, 59)
        c.drawRoundRect(ix - s, iy - s * 0.8f, ix, iy + s * 0.8f, s * 0.15f, s * 0.15f, fill)
        c.drawRoundRect(ix, iy - s * 0.8f, ix + s, iy + s * 0.8f, s * 0.15f, s * 0.15f, fill)
        ink.strokeWidth = outline
        c.drawRoundRect(ix - s, iy - s * 0.8f, ix, iy + s * 0.8f, s * 0.15f, s * 0.15f, ink)
        c.drawRoundRect(ix, iy - s * 0.8f, ix + s, iy + s * 0.8f, s * 0.15f, s * 0.15f, ink)
        for (k in 1..2) {
            val ly = iy - s * 0.5f + k * s * 0.3f
            c.drawLine(ix - s * 0.75f, ly, ix - s * 0.25f, ly, ink)
            c.drawLine(ix + s * 0.25f, ly, ix + s * 0.75f, ly, ink)
        }
        // testo
        txt.textSize = bh * 0.4f
        txt.color = Color.WHITE
        val tx = (buyRect.left + bh * 1.2f + buyRect.right) / 2f
        val ty = cy + txt.textSize * 0.35f
        txtStroke.textSize = txt.textSize
        txtStroke.strokeWidth = txt.textSize * 0.16f
        c.drawText("Compra il libro", tx, ty, txtStroke)
        c.drawText("Compra il libro", tx, ty, txt)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val onButton = buyRect.contains(event.x, event.y)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> buyPressed = onButton
            MotionEvent.ACTION_UP -> {
                if (buyPressed && onButton) onBuy() else if (!buyPressed) onTap()
                buyPressed = false
            }
            MotionEvent.ACTION_CANCEL -> buyPressed = false
        }
        return true
    }
}
