package it.simonlemon

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * SIMON LEMON: lanciare i limoni nel cesto entro 60 secondi.
 * Il limone che cade fuori lo mangia Simon, che ingrassa:
 * oltre 3 limoni mangiati Simon esplode e la partita finisce.
 * Unita' di misura: u = 1% dell'altezza dello schermo (gioco in orizzontale).
 */
class SimonLemonView(context: Context) : View(context) {

    private val store = Store(context)
    private val phrases = store.phrases()
    private val sfx = Sfx()

    // ================================================================ modello
    private enum class Phase { READY, COUNTDOWN, PLAYING, EXPLODING, OVER }
    private enum class LState { FLY, EATEN }

    private class Lemon(var x: Float, var y: Float, var vx: Float, var vy: Float) {
        var state = LState.FLY
        var rot = Random.nextFloat() * 360f
        val spin = (Random.nextFloat() - 0.5f) * 900f
        var touchedRim = false
        var t = 0f
        var x0 = 0f
        var y0 = 0f
    }

    private class Particle(
        var x: Float, var y: Float, var vx: Float, var vy: Float,
        var life: Float, val maxLife: Float, val size: Float, val color: Int, val kind: Int
    ) { var rot = Random.nextFloat() * 360f }

    private class Pow(val x: Float, val y: Float, val text: String, val color: Int, val big: Boolean) {
        var t = 0f
    }

    private val lemons = ArrayList<Lemon>()
    private val particles = ArrayList<Particle>()
    private val pows = ArrayList<Pow>()

    // ================================================================= stato
    private var phase = Phase.READY
    private var phaseT = 0f
    private var time = 0f
    private var elapsed = 0f
    private var baskets = 0          // limoni nel cesto (punteggio)
    private var eaten = 0            // limoni mangiati
    private var thrown = 0
    private var swishes = 0
    private var exploded = false
    private var newRecord = false
    private var lastTick = -1

    // aspetto di Simon
    private var fat = 0f             // grassezza visualizzata (insegue "eaten")
    private var fatV = 0f
    private var chompT = 0f          // faccia "aspra" dopo il morso
    private var armT = 99f           // animazione del braccio dopo il lancio
    private var explodeT = 0f
    private var simonGone = false
    private var bubble: String? = null
    private var bubbleT = 0f
    private var lastPhrase: String? = null

    // mira
    private var aiming = false
    private var aimX0 = 0f
    private var aimY0 = 0f
    private var aimX = 0f
    private var aimY = 0f

    // cesto
    private var bx = 0f
    private var by = 0f
    private var bxTarget = 0f
    private var byTarget = 0f
    private var bxBase = 0f

    private var running = false
    private var lastFrameNs = 0L
    private var shake = 0f

    // ================================================================ grafica
    private var u = 10f
    private var outline = 4f
    private var groundY = 0f
    private val cartoon: Typeface = Typeface.create("casual", Typeface.BOLD)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = INK; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = cartoon }
    private val txtInk = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; typeface = cartoon; style = Paint.Style.STROKE
        color = INK; strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val shaderM = Matrix()
    private var skyShader: Shader? = null
    private var faceBitmap: Bitmap? = null
    private var faceShader: BitmapShader? = null
    private val clouds = ArrayList<FloatArray>()

    init {
        isHapticFeedbackEnabled = true
        store.heroFaceFile()?.let { f ->
            faceBitmap = BitmapFactory.decodeFile(f.absolutePath)
            faceBitmap?.let { faceShader = BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        }
    }

    // ================================================================ misure
    private val lr: Float get() = u * 3.2f          // raggio del limone
    private val bw: Float get() = u * 17f           // larghezza della bocca del cesto
    private val bh: Float get() = u * 11f           // altezza del cesto
    private val sx: Float get() = width * 0.13f     // posizione di Simon
    private val fatScale: Float get() = 1f + 0.38f * fat
    private val swell: Float get() = if (phase == Phase.EXPLODING) 1f + min(1f, explodeT / EXPLODE_DELAY) * 0.9f else 1f
    private val legH: Float get() = u * 10f
    private val bodyH: Float get() = u * 24f * (1f + 0.08f * fat) * swell
    private val bodyW: Float get() = u * 9f * fatScale * swell
    private val headR: Float get() = u * 9.5f * (1f + 0.04f * fat) * swell
    private val bodyCy: Float get() = groundY - legH - bodyH / 2f
    private val headX: Float get() = sx + u * 1f
    private val headY: Float get() = groundY - legH - bodyH - headR * 0.72f
    private val shoulderX: Float get() = sx + bodyW * 0.55f
    private val shoulderY: Float get() = groundY - legH - bodyH * 0.78f

    /** Mano che lancia: indietro mentre si mira, in alto a riposo. */
    private fun handPos(): Pair<Float, Float> {
        val armL = u * 10f
        val ang = when {
            aiming -> {
                val dx = aimX - aimX0
                val dy = aimY - aimY0
                if (hypot(dx, dy) < u * 2f) -PI.toFloat() * 0.6f else kotlin.math.atan2(dy, dx)
            }
            armT < 0.25f -> -PI.toFloat() * 0.1f + armT * 2f
            else -> -PI.toFloat() * 0.35f
        }
        return Pair(shoulderX + cos(ang) * armL, shoulderY + sin(ang) * armL)
    }

    private fun mouthPos(): Pair<Float, Float> = Pair(headX + headR * 0.2f, headY + headR * 0.45f)

    // ================================================================ partita
    private fun startCountdown() {
        phase = Phase.COUNTDOWN
        phaseT = 0f
        lastTick = -1
        baskets = 0; eaten = 0; thrown = 0; swishes = 0
        exploded = false; newRecord = false; simonGone = false
        fat = 0f; fatV = 0f; chompT = 0f; explodeT = 0f
        elapsed = 0f
        lemons.clear(); pows.clear()
        placeBasket(first = true)
        bx = bxTarget; by = byTarget; bxBase = bxTarget
        bubble = null
    }

    private fun startPlaying() {
        phase = Phase.PLAYING
        phaseT = 0f
        pows += Pow(width / 2f, height * 0.4f, "VIA!", Color.rgb(255, 235, 59), true)
    }

    private fun endGame() {
        phase = Phase.OVER
        phaseT = 0f
        aiming = false
        store.games = store.games + 1
        if (baskets > store.highScore) {
            store.highScore = baskets.toLong()
            newRecord = true
            sfx.play(Sfx.Id.RECORD)
        } else {
            sfx.play(Sfx.Id.END)
        }
    }

    /** Nuova posizione del cesto: a terra o su un piedistallo. */
    private fun placeBasket(first: Boolean = false) {
        val w = width.toFloat()
        val levels = if (first) floatArrayOf(0f) else floatArrayOf(0f, 0f, u * 16f, u * 30f)
        var nx: Float
        do { nx = w * (0.45f + Random.nextFloat() * 0.45f) } while (!first && kotlin.math.abs(nx - bxTarget) < u * 15f)
        bxTarget = nx
        bxBase = nx
        byTarget = groundY - levels.random()
    }

    private fun randomPhrase(): String? {
        if (phrases.isEmpty()) return null
        val pool = if (phrases.size > 1) phrases.filter { it != lastPhrase } else phrases
        return pool.random().also { lastPhrase = it }
    }

    // ================================================================= ciclo
    fun resume() {
        running = true
        lastFrameNs = 0L
        postInvalidateOnAnimation()
    }

    fun pause() {
        running = false
        aiming = false
    }

    fun release() {
        sfx.release()
        faceBitmap?.recycle()
        faceBitmap = null
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        u = h / 100f
        outline = max(3f, u * 0.55f)
        ink.strokeWidth = outline
        groundY = h * 0.86f
        skyShader = LinearGradient(0f, 0f, 0f, groundY,
            intArrayOf(Color.rgb(79, 195, 247), Color.rgb(179, 229, 252), Color.rgb(255, 249, 196)),
            floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        val rnd = Random(5)
        clouds.clear()
        repeat(4) { clouds += floatArrayOf(rnd.nextFloat() * w, h * (0.1f + rnd.nextFloat() * 0.25f), u * (4f + rnd.nextFloat() * 4f)) }
        if (bx == 0f) { placeBasket(first = true); bx = bxTarget; by = byTarget }
    }

    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        var dt = if (lastFrameNs == 0L) 1f / 60f else (now - lastFrameNs) / 1e9f
        lastFrameNs = now
        dt = dt.coerceIn(0f, 1f / 20f)
        if (running) update(dt)
        render(canvas)
        if (running) postInvalidateOnAnimation()
    }

    private fun update(dt: Float) {
        time += dt
        phaseT += dt
        shake = max(0f, shake - dt * 3f)
        armT += dt
        if (chompT > 0f) chompT -= dt
        if (bubbleT > 0f) { bubbleT -= dt; if (bubbleT <= 0f) bubble = null }
        for (c in clouds) {
            c[0] -= u * 1.5f * dt
            if (c[0] < -c[2] * 3f) c[0] = width + c[2] * 3f
        }

        // grassezza con effetto molla (Simon "rimbalza" quando ingrassa)
        val target = min(eaten, MAX_EATEN).toFloat()
        fatV += (target - fat) * 60f * dt
        fatV *= max(0f, 1f - 8f * dt)
        fat += fatV * dt

        // il cesto scivola verso la nuova posizione; dopo 30 s si muove avanti e indietro
        bxBase += (bxTarget - bxBase) * min(1f, dt * 6f)
        val sway = if (phase == Phase.PLAYING && elapsed > 30f) sin(time * 1.1f) * u * 14f else 0f
        bx = (bxBase + sway).coerceIn(width * 0.4f, width - bw)
        by += (byTarget - by) * min(1f, dt * 6f)

        when (phase) {
            Phase.READY, Phase.OVER -> {}
            Phase.COUNTDOWN -> {
                val n = 3 - phaseT.toInt()
                if (n != lastTick && n > 0) { lastTick = n; sfx.play(Sfx.Id.TICK) }
                if (phaseT >= 3f) startPlaying()
            }
            Phase.PLAYING -> {
                elapsed += dt
                val left = (GAME_TIME - elapsed).toInt()
                if (left in 0..4 && left != lastTick) { lastTick = left; sfx.play(Sfx.Id.TICK) }
                if (elapsed >= GAME_TIME) endGame()
            }
            Phase.EXPLODING -> {
                explodeT += dt
                if (!simonGone && explodeT >= EXPLODE_DELAY) boom()
                if (explodeT >= EXPLODE_DELAY + 1.6f) endGame()
            }
        }

        val steps = 4
        repeat(steps) { stepLemons(dt / steps) }
        updateEffects(dt)
    }

    // ================================================================ limoni
    private fun stepLemons(h: Float) {
        val g = u * 180f
        val it = lemons.iterator()
        val toEat = ArrayList<Lemon>()
        while (it.hasNext()) {
            val l = it.next()
            l.t += h
            if (l.state == LState.EATEN) {
                // il limone vola verso la bocca di Simon
                val k = (l.t / EAT_FLY_T).coerceIn(0f, 1f)
                val (mx, my) = mouthPos()
                l.x = l.x0 + (mx - l.x0) * k
                l.y = l.y0 + (my - l.y0) * k - 4f * u * 22f * k * (1f - k)
                l.rot += 720f * h
                if (k >= 1f) { it.remove(); toEat += l }
                continue
            }
            l.vy += g * h
            l.x += l.vx * h
            l.y += l.vy * h
            l.rot += l.spin * h
            collideBasket(l)
            if (insideBasket(l)) {
                it.remove()
                scored(l)
                continue
            }
            // caduto a terra o fuori dallo schermo: lo mangia Simon
            if (l.y + lr >= groundY || l.x > width + lr * 3f || l.x < -lr * 3f) {
                l.state = LState.EATEN
                l.t = 0f
                l.x0 = l.x.coerceIn(lr, width - lr)
                l.y0 = min(l.y, groundY - lr)
                pows += Pow(l.x0, l.y0 - u * 4f, "FUORI!", Color.rgb(255, 82, 82), false)
            }
        }
        toEat.forEach { onEat() }
    }

    /** Segmenti del cesto: parete sinistra, parete destra, fondo. */
    private fun basketSegs(): Array<FloatArray> {
        val rimY = by - bh
        return arrayOf(
            floatArrayOf(bx - bw / 2f, rimY, bx - bw * 0.36f, by),
            floatArrayOf(bx + bw / 2f, rimY, bx + bw * 0.36f, by),
            floatArrayOf(bx - bw * 0.36f, by, bx + bw * 0.36f, by)
        )
    }

    private fun collideBasket(l: Lemon) {
        val wallR = u * 0.9f
        for (s in basketSegs()) {
            val abx = s[2] - s[0]
            val aby = s[3] - s[1]
            val len2 = abx * abx + aby * aby
            val t = (((l.x - s[0]) * abx + (l.y - s[1]) * aby) / len2).coerceIn(0f, 1f)
            val px = s[0] + abx * t
            val py = s[1] + aby * t
            val dx = l.x - px
            val dy = l.y - py
            val minD = lr + wallR
            val d2 = dx * dx + dy * dy
            if (d2 >= minD * minD || d2 < 1e-6f) continue
            val d = sqrt(d2)
            val nx = dx / d
            val ny = dy / d
            l.x = px + nx * minD
            l.y = py + ny * minD
            val vn = l.vx * nx + l.vy * ny
            if (vn < 0f) {
                l.vx -= 1.4f * vn * nx
                l.vy -= 1.4f * vn * ny
                l.vx *= 0.92f
                if (-vn > u * 20f) sfx.play(Sfx.Id.BOUNCE)
            }
            l.touchedRim = true
        }
    }

    private fun insideBasket(l: Lemon): Boolean {
        val rimY = by - bh
        if (l.y < rimY + lr * 0.6f || l.y > by) return false
        val k = (l.y - rimY) / bh
        val left = (bx - bw / 2f) + (bw / 2f - bw * 0.36f) * k
        val right = (bx + bw / 2f) - (bw / 2f - bw * 0.36f) * k
        return l.x > left + lr * 0.2f && l.x < right - lr * 0.2f
    }

    private fun scored(l: Lemon) {
        if (phase != Phase.PLAYING) return
        baskets++
        sfx.play(Sfx.Id.SCORE)
        val rimY = by - bh
        val word = if (!l.touchedRim) { swishes++; "PERFETTO!" } else listOf("CANESTRO!", "DENTRO!", "SPLASH!").random()
        pows += Pow(bx, rimY - u * 6f, word, Color.rgb(255, 235, 59), false)
        pows += Pow(bx + u * 8f, rimY - u * 1f, "+1", Color.rgb(118, 255, 3), false)
        juice(bx, rimY, 10, false)
        placeBasket()
    }

    private fun onEat() {
        if (phase != Phase.PLAYING) return
        eaten++
        chompT = 0.7f
        fatV += 6f
        shake = 0.6f
        sfx.play(Sfx.Id.CHOMP)
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        val (mx, my) = mouthPos()
        pows += Pow(mx + u * 6f, my - u * 6f, "GNAM!", Color.WHITE, false)
        if (eaten > MAX_EATEN) {
            phase = Phase.EXPLODING
            explodeT = 0f
            aiming = false
            bubble = "Oh no... sto per..."
            bubbleT = EXPLODE_DELAY
        } else {
            bubble = if (eaten == MAX_EATEN) "Ancora uno e scoppio!" else randomPhrase()
            bubbleT = 2.2f
        }
    }

    private fun boom() {
        simonGone = true
        exploded = true
        shake = 2f
        sfx.play(Sfx.Id.EXPLODE)
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        juice(sx, bodyCy, 60, true)
        pows += Pow(sx + u * 20f, bodyCy - u * 15f, "SPLASH!!!", Color.rgb(255, 235, 59), true)
        bubble = null
    }

    /** Schizzi di succo di limone. */
    private fun juice(x: Float, y: Float, n: Int, big: Boolean) {
        repeat(n) {
            val a = Random.nextFloat() * 6.283f
            val s = (0.3f + Random.nextFloat()) * u * (if (big) 110f else 45f)
            val color = when (Random.nextInt(4)) {
                0 -> Color.rgb(255, 235, 59)
                1 -> Color.rgb(255, 249, 196)
                2 -> Color.rgb(205, 220, 57)
                else -> Color.WHITE
            }
            val kind = if (big && Random.nextFloat() < 0.2f) 1 else 0   // 1 = pezzo di buccia
            particles += Particle(x, y, cos(a) * s, sin(a) * s - u * 40f, 1.2f, 1.2f,
                u * (0.8f + Random.nextFloat() * (if (big) 2.2f else 1.2f)), color, kind)
        }
    }

    private fun updateEffects(dt: Float) {
        val it = particles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.life -= dt
            if (p.life <= 0f) { it.remove(); continue }
            p.vy += u * 160f * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.rot += 400f * dt
            if (p.y > groundY) { p.y = groundY; p.vy = 0f; p.vx *= 0.8f }
        }
        pows.forEach { it.t += dt }
        pows.removeAll { it.t > (if (it.big) 1.4f else 0.9f) }
    }

    // ================================================================ input
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> when (phase) {
                Phase.READY -> { if (phaseT > 0.4f) startCountdown() }
                Phase.OVER -> { if (phaseT > 1.5f) { phase = Phase.READY; phaseT = 0f; simonGone = false; fat = 0f; eaten = 0 } }
                Phase.PLAYING -> { aiming = true; aimX0 = ev.x; aimY0 = ev.y; aimX = ev.x; aimY = ev.y }
                else -> {}
            }
            MotionEvent.ACTION_MOVE -> if (aiming) { aimX = ev.x; aimY = ev.y }
            MotionEvent.ACTION_UP -> {
                if (aiming && phase == Phase.PLAYING) throwLemon()
                aiming = false
            }
            MotionEvent.ACTION_CANCEL -> aiming = false
        }
        return true
    }

    /** Velocita' di lancio: come una fionda, opposta al trascinamento. */
    private fun launchVelocity(): Pair<Float, Float> {
        var vx = (aimX0 - aimX) * POWER
        var vy = (aimY0 - aimY) * POWER
        val sp = hypot(vx, vy)
        val maxSp = u * 200f
        if (sp > maxSp) { vx *= maxSp / sp; vy *= maxSp / sp }
        return Pair(vx, vy)
    }

    private fun throwLemon() {
        val (vx, vy) = launchVelocity()
        if (hypot(vx, vy) < u * 30f) return
        if (lemons.count { it.state == LState.FLY } >= 3) return
        val (hx, hy) = handPos()
        lemons += Lemon(hx, hy, vx, vy)
        thrown++
        armT = 0f
        sfx.play(Sfx.Id.THROW)
    }

    // ============================================================== disegno
    private fun render(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        c.save()
        if (shake > 0f) c.translate((Random.nextFloat() - 0.5f) * shake * u * 2f, (Random.nextFloat() - 0.5f) * shake * u * 2f)
        drawBackground(c, w, h)
        drawBasketBack(c)
        for (l in lemons) LemonArt.drawLemon(c, l.x, l.y, lr, l.rot, outline)
        drawBasketFront(c)
        drawSimon(c)
        if (aiming && phase == Phase.PLAYING) drawAim(c)
        drawParticles(c)
        drawPows(c)
        bubble?.let { if (!simonGone) drawBubble(c, it) }
        c.restore()
        when (phase) {
            Phase.READY -> drawReady(c, w, h)
            Phase.COUNTDOWN -> {
                drawHud(c, w)
                val n = 3 - phaseT.toInt()
                outlinedText(c, if (n > 0) "$n" else "VIA!", w / 2f, h * 0.55f, u * (30f - 8f * (phaseT % 1f)), Color.rgb(255, 235, 59))
            }
            Phase.PLAYING, Phase.EXPLODING -> drawHud(c, w)
            Phase.OVER -> drawOver(c, w, h)
        }
    }

    private fun drawBackground(c: Canvas, w: Float, h: Float) {
        fill.shader = skyShader
        c.drawRect(-u * 5, -u * 5, w + u * 5, groundY + u, fill)
        fill.shader = null
        // sole
        fill.color = Color.rgb(255, 235, 59)
        c.drawCircle(w * 0.5f, h * 0.16f, u * 8f, fill)
        c.drawCircle(w * 0.5f, h * 0.16f, u * 8f, ink)
        // nuvole
        fill.color = Color.WHITE
        for (cl in clouds) {
            val x = cl[0]; val y = cl[1]; val r = cl[2]
            path.reset()
            path.addCircle(x, y, r, Path.Direction.CW)
            path.addCircle(x + r * 1.1f, y - r * 0.35f, r * 1.25f, Path.Direction.CW)
            path.addCircle(x + r * 2.3f, y, r * 0.95f, Path.Direction.CW)
            path.addRect(x, y, x + r * 2.3f, y + r * 0.95f, Path.Direction.CW)
            c.drawPath(path, fill)
        }
        // colline
        path.reset()
        path.moveTo(-u, groundY)
        path.quadTo(w * 0.3f, groundY - h * 0.25f, w * 0.6f, groundY - h * 0.05f)
        path.quadTo(w * 0.85f, groundY - h * 0.22f, w + u, groundY - h * 0.02f)
        path.lineTo(w + u, groundY + u)
        path.lineTo(-u, groundY + u)
        path.close()
        fill.color = Color.rgb(129, 199, 132)
        c.drawPath(path, fill)
        c.drawPath(path, ink)
        // alberi di limoni sullo sfondo
        drawTree(c, w * 0.32f, groundY, u * 1.0f)
        drawTree(c, w * 0.93f, groundY, u * 0.85f)
        // prato
        fill.color = Color.rgb(124, 179, 66)
        c.drawRect(-u, groundY, w + u, h + u, fill)
        c.drawLine(-u, groundY, w + u, groundY, ink)
        fill.color = Color.rgb(104, 159, 56)
        var gx = 0f
        while (gx < w) {
            c.drawCircle(gx, groundY + u * 6f + (gx.toInt() % 7) * u * 0.6f, u * 1.2f, fill)
            gx += u * 9f
        }
    }

    private fun drawTree(c: Canvas, x: Float, ground: Float, k: Float) {
        fill.color = Color.rgb(121, 85, 72)
        c.drawRect(x - u * 2f * k, ground - u * 22f * k, x + u * 2f * k, ground, fill)
        c.drawRect(x - u * 2f * k, ground - u * 22f * k, x + u * 2f * k, ground, ink)
        fill.color = Color.rgb(56, 142, 60)
        val cy = ground - u * 30f * k
        path.reset()
        path.addCircle(x, cy, u * 12f * k, Path.Direction.CW)
        path.addCircle(x - u * 10f * k, cy + u * 4f * k, u * 8f * k, Path.Direction.CW)
        path.addCircle(x + u * 10f * k, cy + u * 4f * k, u * 8f * k, Path.Direction.CW)
        c.drawPath(path, fill)
        c.drawPath(path, ink)
        for ((dx, dy) in listOf(-6f to -3f, 5f to -6f, 9f to 5f, -10f to 6f, 1f to 4f)) {
            LemonArt.drawLemon(c, x + u * dx * k, cy + u * dy * k, u * 1.6f * k, 20f, outline * 0.6f)
        }
    }

    private fun drawBasketBack(c: Canvas) {
        val rimY = by - bh
        // piedistallo
        if (by < groundY - u) {
            fill.color = Color.rgb(141, 110, 99)
            c.drawRect(bx - u * 2f, by, bx + u * 2f, groundY, fill)
            c.drawRect(bx - u * 2f, by, bx + u * 2f, groundY, ink)
            c.drawRect(bx - u * 7f, by, bx + u * 7f, by + u * 2f, fill)
            c.drawRect(bx - u * 7f, by, bx + u * 7f, by + u * 2f, ink)
        }
        // interno scuro del cesto
        fill.color = Color.rgb(93, 64, 55)
        c.drawOval(bx - bw / 2f, rimY - u * 2.2f, bx + bw / 2f, rimY + u * 2.2f, fill)
        // limoni gia' nel cesto (mucchietto)
        val shown = min(baskets, 5)
        for (i in 0 until shown) {
            val ox = (i - (shown - 1) / 2f) * lr * 1.6f
            LemonArt.drawLemon(c, bx + ox, rimY + lr * 0.3f - (if (i % 2 == 0) 0f else lr * 0.5f), lr * 0.9f, i * 37f, outline * 0.8f)
        }
    }

    private fun drawBasketFront(c: Canvas) {
        val rimY = by - bh
        path.reset()
        path.moveTo(bx - bw / 2f, rimY)
        path.lineTo(bx + bw / 2f, rimY)
        path.lineTo(bx + bw * 0.36f, by)
        path.lineTo(bx - bw * 0.36f, by)
        path.close()
        fill.color = Color.rgb(188, 140, 80)
        c.drawPath(path, fill)
        // intreccio di vimini
        c.save()
        c.clipPath(path)
        line.color = Color.rgb(141, 98, 47)
        line.strokeWidth = outline * 0.8f
        var yy = rimY + u * 2f
        while (yy < by) { c.drawLine(bx - bw, yy, bx + bw, yy, line); yy += u * 2.2f }
        var xx = bx - bw
        while (xx < bx + bw) { c.drawLine(xx, rimY, xx - u * 2f, by, line); xx += u * 3f }
        c.restore()
        c.drawPath(path, ink)
        // bordo anteriore
        fill.color = Color.rgb(161, 110, 60)
        c.drawRoundRect(bx - bw / 2f - u, rimY - u * 1.1f, bx + bw / 2f + u, rimY + u * 1.6f, u, u, fill)
        c.drawRoundRect(bx - bw / 2f - u, rimY - u * 1.1f, bx + bw / 2f + u, rimY + u * 1.6f, u, u, ink)
    }

    private fun drawSimon(c: Canvas) {
        if (simonGone) {
            // restano solo le scarpe fumanti
            for (k in -1..1 step 2) {
                fill.color = INK
                c.drawOval(sx + k * u * 4f - u * 3f, groundY - u * 2.5f, sx + k * u * 4f + u * 3.5f, groundY + u * 0.5f, fill)
            }
            fill.color = Color.argb(120, 200, 200, 200)
            c.drawCircle(sx - u * 4f, groundY - u * 5f - (time % 1f) * u * 6f, u * 2f, fill)
            c.drawCircle(sx + u * 4f, groundY - u * 6f - ((time + 0.5f) % 1f) * u * 6f, u * 2.5f, fill)
            return
        }
        c.save()
        if (phase == Phase.EXPLODING) {
            val jitter = explodeT / EXPLODE_DELAY * u * 1.2f
            c.translate((Random.nextFloat() - 0.5f) * jitter, (Random.nextFloat() - 0.5f) * jitter)
        }
        val legSpread = u * 3.5f * (1f + 0.25f * fat)
        // gambe e scarpe
        for (k in -1..1 step 2) {
            val lx = sx + k * legSpread
            fill.color = Color.rgb(48, 63, 159)
            c.drawRoundRect(lx - u * 2f, groundY - legH - u, lx + u * 2f, groundY - u * 1.5f, u, u, fill)
            c.drawRoundRect(lx - u * 2f, groundY - legH - u, lx + u * 2f, groundY - u * 1.5f, u, u, ink)
            fill.color = INK
            c.drawOval(lx - u * 3f, groundY - u * 2.5f, lx + u * 3.5f, groundY + u * 0.5f, fill)
        }
        // braccio dietro
        line.color = INK
        line.strokeWidth = u * 3.2f + outline * 2f
        c.drawLine(sx - bodyW * 0.6f, shoulderY, sx - bodyW * 0.95f, shoulderY + u * 9f, line)
        line.color = SHIRT
        line.strokeWidth = u * 3.2f
        c.drawLine(sx - bodyW * 0.6f, shoulderY, sx - bodyW * 0.95f, shoulderY + u * 9f, line)
        // corpo (maglietta) che si allarga
        val body = RectF(sx - bodyW, bodyCy - bodyH / 2f, sx + bodyW, bodyCy + bodyH / 2f)
        fill.color = if (phase == Phase.EXPLODING && ((explodeT * 10).toInt() % 2 == 0)) Color.rgb(239, 83, 80) else SHIRT
        c.drawOval(body, fill)
        // pancia che spunta
        if (fat > 0.3f) {
            val bw2 = bodyW * 0.55f
            val top = bodyCy + bodyH * 0.05f
            fill.color = SKIN
            c.drawOval(sx - bw2 + u, top, sx + bw2 + u, bodyCy + bodyH / 2f - u * 0.5f, fill)
            fill.color = Color.rgb(230, 150, 120)
            c.drawCircle(sx + u * 1.5f, bodyCy + bodyH * 0.28f, u * 0.8f, fill)
        }
        c.drawOval(body, ink)
        // bottoni (saltano quando e' troppo grasso)
        fill.color = Color.WHITE
        val popped = fat > 2.5f
        for (i in 0..2) {
            val byy = bodyCy - bodyH * 0.3f + i * bodyH * 0.16f
            if (popped && i == 2) continue
            c.drawCircle(sx + u * 1.5f, byy, u * 0.8f, fill)
            c.drawCircle(sx + u * 1.5f, byy, u * 0.8f, ink)
        }
        // braccio che lancia
        val (hx, hy) = handPos()
        line.color = INK
        line.strokeWidth = u * 3.2f + outline * 2f
        c.drawLine(shoulderX - u, shoulderY, hx, hy, line)
        line.color = SHIRT
        line.strokeWidth = u * 3.2f
        c.drawLine(shoulderX - u, shoulderY, hx, hy, line)
        fill.color = SKIN
        c.drawCircle(hx, hy, u * 2f, fill)
        c.drawCircle(hx, hy, u * 2f, ink)
        if (aiming && phase == Phase.PLAYING) LemonArt.drawLemon(c, hx, hy - u, lr, 0f, outline)
        // testa
        drawHead(c)
        c.restore()
    }

    private fun drawHead(c: Canvas) {
        val hx = headX
        val hy = headY
        val r = headR
        val widen = 1f + 0.12f * fat
        val sour = (chompT / 0.7f).coerceIn(0f, 1f)
        c.save()
        // la testa trema quando il limone e' aspro
        if (sour > 0f) c.translate(sin(time * 60f) * u * 0.6f * sour, 0f)
        c.scale(widen, 1f, hx, hy)
        val bmp = faceBitmap
        val sh = faceShader
        if (bmp != null && sh != null) {
            val k = (2f * r) / min(bmp.width, bmp.height)
            shaderM.reset()
            shaderM.postScale(k, k)
            shaderM.postTranslate(hx - bmp.width * k / 2f, hy - bmp.height * k / 2f)
            sh.setLocalMatrix(shaderM)
            fill.shader = sh
            fill.color = Color.WHITE
            c.drawCircle(hx, hy, r, fill)
            fill.shader = null
        } else {
            drawDefaultFace(c, hx, hy, r, sour)
        }
        // guance gonfie
        if (fat > 0.2f) {
            fill.color = Color.argb((60 + 50 * min(fat, 3f)).toInt(), 255, 138, 128)
            c.drawCircle(hx - r * 0.55f, hy + r * 0.3f, r * 0.18f * (1f + fat * 0.3f), fill)
            c.drawCircle(hx + r * 0.6f, hy + r * 0.3f, r * 0.18f * (1f + fat * 0.3f), fill)
        }
        // faccia "verde" per l'aspro
        if (sour > 0f) {
            fill.color = Color.argb((110 * sour).toInt(), 156, 204, 101)
            c.drawCircle(hx, hy, r, fill)
        }
        val old = ink.strokeWidth
        ink.strokeWidth = outline * 1.3f
        c.drawCircle(hx, hy, r, ink)
        ink.strokeWidth = old
        c.restore()
        // gocce di sudore
        if (sour > 0f || eaten >= MAX_EATEN) {
            fill.color = Color.rgb(129, 212, 250)
            val dy = (time * 2f % 1f) * u * 4f
            c.drawCircle(hx + r * widen * 1.05f, hy - r * 0.3f + dy, u * 1f, fill)
            c.drawCircle(hx + r * widen * 1.05f, hy - r * 0.3f + dy, u * 1f, ink)
        }
    }

    /** Volto cartoon predefinito (senza foto). */
    private fun drawDefaultFace(c: Canvas, x: Float, y: Float, r: Float, sour: Float) {
        fill.color = SKIN
        c.drawCircle(x, y, r, fill)
        // capelli
        fill.color = Color.rgb(109, 76, 65)
        c.drawArc(x - r, y - r, x + r, y + r * 0.1f, 180f, 180f, true, fill)
        // occhi
        if (sour > 0.2f) {
            c.drawLine(x - r * 0.5f, y - r * 0.05f, x - r * 0.15f, y + r * 0.05f, ink)
            c.drawLine(x + r * 0.15f, y + r * 0.05f, x + r * 0.5f, y - r * 0.05f, ink)
        } else {
            for (k in -1..1 step 2) {
                fill.color = Color.WHITE
                c.drawCircle(x + k * r * 0.32f, y, r * 0.16f, fill)
                c.drawCircle(x + k * r * 0.32f, y, r * 0.16f, ink)
                fill.color = INK
                c.drawCircle(x + k * r * 0.32f + r * 0.04f, y, r * 0.07f, fill)
            }
        }
        // bocca
        if (sour > 0.2f) {
            fill.color = Color.rgb(120, 40, 40)
            c.drawCircle(x + r * 0.15f, y + r * 0.5f, r * 0.1f, fill)
            c.drawCircle(x + r * 0.15f, y + r * 0.5f, r * 0.1f, ink)
        } else {
            c.drawArc(x - r * 0.35f, y + r * 0.2f, x + r * 0.45f, y + r * 0.65f, 10f, 160f, false, ink)
        }
    }

    /** Traiettoria prevista del limone (puntini). */
    private fun drawAim(c: Canvas) {
        val (vx, vy) = launchVelocity()
        if (hypot(vx, vy) < u * 30f) return
        var (x, y) = handPos()
        var cvx = vx
        var cvy = vy
        val g = u * 180f
        val dt = 0.06f
        for (i in 0 until 16) {
            cvy += g * dt
            x += cvx * dt
            y += cvy * dt
            if (y > groundY) break
            val a = 255 - i * 14
            fill.color = Color.argb(a, 255, 255, 255)
            c.drawCircle(x, y, u * (1.1f - i * 0.04f), fill)
            ink.alpha = a
            c.drawCircle(x, y, u * (1.1f - i * 0.04f), ink)
            ink.alpha = 255
        }
    }

    private fun drawParticles(c: Canvas) {
        for (p in particles) {
            val a = (255 * (p.life / p.maxLife).coerceIn(0f, 1f)).toInt()
            if (p.kind == 1) {
                LemonArt.drawLemon(c, p.x, p.y, p.size * 1.2f, p.rot, outline * 0.6f, a)
            } else {
                fill.color = (p.color and 0x00FFFFFF) or (a shl 24)
                c.drawCircle(p.x, p.y, p.size, fill)
            }
        }
    }

    private fun drawPows(c: Canvas) {
        for (p in pows) {
            val life = if (p.big) 1.4f else 0.9f
            val k = (p.t / 0.12f).coerceAtMost(1f)
            val scale = easeOutBack(k)
            val alpha = if (p.t > life - 0.25f) ((life - p.t) / 0.25f).coerceIn(0f, 1f) else 1f
            val size = u * (if (p.big) 12f else if (p.text.startsWith("+")) 4.5f else 6f) * scale
            outlinedText(c, p.text, p.x, p.y - p.t * u * 6f, size, p.color, alpha)
        }
    }

    private fun drawBubble(c: Canvas, text: String) {
        txt.textSize = u * 4.2f
        val lines = wrapText(text, u * 40f, 3)
        val lh = txt.textSize * 1.2f
        val bw2 = lines.maxOf { txt.measureText(it) } + u * 5f
        val bh2 = lh * lines.size + u * 3f
        val left = (headX + headR * 1.2f).coerceIn(u, width - bw2 - u)
        val top = (headY - headR - bh2).coerceIn(u * 14f, height - bh2 - u)
        val r = RectF(left, top, left + bw2, top + bh2)
        path.reset()
        path.moveTo(r.left + u * 2f, r.bottom - outline)
        path.lineTo(headX + headR * 0.7f, headY - headR * 0.5f)
        path.lineTo(r.left + u * 6f, r.bottom - outline)
        path.close()
        fill.color = Color.WHITE
        c.drawRoundRect(r, u * 3f, u * 3f, fill)
        c.drawRoundRect(r, u * 3f, u * 3f, ink)
        c.drawPath(path, fill)
        c.drawPath(path, ink)
        fill.color = Color.WHITE
        c.drawRect(r.left + u * 2.1f, r.bottom - outline * 2.2f, r.left + u * 5.9f, r.bottom - outline * 0.2f, fill)
        txt.color = INK
        for ((i, l) in lines.withIndex()) c.drawText(l, r.centerX(), r.top + u * 1.5f + lh * (i + 0.8f), txt)
    }

    private fun drawHud(c: Canvas, w: Float) {
        // punteggio: limoni nel cesto
        LemonArt.drawLemon(c, u * 7f, u * 7f, u * 3.5f, -15f, outline)
        txt.textAlign = Paint.Align.LEFT; txtInk.textAlign = Paint.Align.LEFT
        outlinedText(c, "x $baskets", u * 13f, u * 10f, u * 7f, Color.rgb(255, 235, 59))
        txt.textAlign = Paint.Align.CENTER; txtInk.textAlign = Paint.Align.CENTER
        // tempo
        val left = w / 2f - u * 22f
        val right = w / 2f + u * 22f
        val frac = (1f - elapsed / GAME_TIME).coerceIn(0f, 1f)
        fill.color = Color.WHITE
        c.drawRoundRect(left, u * 3f, right, u * 7f, u * 2f, u * 2f, fill)
        fill.color = when { frac > 0.5f -> Color.rgb(118, 255, 3); frac > 0.2f -> Color.rgb(255, 214, 0); else -> Color.rgb(255, 82, 82) }
        if (frac > 0f) c.drawRoundRect(left, u * 3f, left + (right - left) * frac, u * 7f, u * 2f, u * 2f, fill)
        c.drawRoundRect(left, u * 3f, right, u * 7f, u * 2f, u * 2f, ink)
        val secs = max(0, (GAME_TIME - elapsed + 0.999f).toInt())
        outlinedText(c, "$secs s", w / 2f, u * 13f, u * 5f, Color.WHITE)
        // limoni mangiati: 3 posti, il quarto fa esplodere
        txt.textAlign = Paint.Align.RIGHT; txtInk.textAlign = Paint.Align.RIGHT
        outlinedText(c, "Mangiati", w - u * 3f, u * 6f, u * 3.6f, Color.WHITE)
        txt.textAlign = Paint.Align.CENTER; txtInk.textAlign = Paint.Align.CENTER
        for (i in 0 until MAX_EATEN) {
            val x = w - u * 6f - (MAX_EATEN - 1 - i) * u * 8f
            val y = u * 12f
            if (i < eaten) {
                LemonArt.drawLemon(c, x, y, u * 2.6f, 0f, outline)
                line.color = Color.rgb(229, 57, 53)
                line.strokeWidth = outline * 1.5f
                c.drawLine(x - u * 3f, y - u * 3f, x + u * 3f, y + u * 3f, line)
                c.drawLine(x - u * 3f, y + u * 3f, x + u * 3f, y - u * 3f, line)
            } else {
                LemonArt.drawLemon(c, x, y, u * 2.6f, 0f, outline, 90)
            }
        }
        if (eaten >= MAX_EATEN && phase == Phase.PLAYING && ((time * 3).toInt() % 2 == 0)) {
            outlinedText(c, "ATTENTO! Ancora uno e Simon scoppia!", w / 2f, u * 21f, u * 4.5f, Color.rgb(255, 82, 82))
        }
    }

    private fun drawReady(c: Canvas, w: Float, h: Float) {
        val r = RectF(w * 0.3f, h * 0.06f, w * 0.97f, h * 0.94f)
        fill.color = Color.argb(225, 51, 105, 30)
        c.drawRoundRect(r, u * 5f, u * 5f, fill)
        ink.strokeWidth = outline * 1.5f
        c.drawRoundRect(r, u * 5f, u * 5f, ink)
        ink.strokeWidth = outline
        val cx = r.centerX()
        HeroTitle.draw(c, "SIMON LEMON", cx, r.top + u * 19f, r.width() * 0.9f)
        val lines = listOf(
            "Lancia i limoni nel cesto: hai 60 secondi!",
            "Trascina il dito all'indietro come una fionda e rilascia.",
            "Ogni limone fuori dal cesto... lo mangia Simon.",
            "Simon ingrassa: al quarto limone ESPLODE!"
        )
        for ((i, l) in lines.withIndex()) outlinedText(c, l, cx, r.top + u * (34f + i * 7f), u * 3.8f, Color.WHITE)
        outlinedText(c, "Record: ${store.highScore} limoni", cx, r.top + u * 66f, u * 4.2f, Color.rgb(255, 235, 59))
        val pulse = 1f + 0.05f * sin(time * 5f)
        if (phaseT > 0.4f) outlinedText(c, "Tocca per iniziare", cx, r.bottom - u * 6f, u * 6f * pulse, Color.WHITE)
    }

    private fun drawOver(c: Canvas, w: Float, h: Float) {
        val r = RectF(w * 0.3f, h * 0.1f, w * 0.97f, h * 0.9f)
        fill.color = Color.argb(225, 51, 105, 30)
        c.drawRoundRect(r, u * 5f, u * 5f, fill)
        ink.strokeWidth = outline * 1.5f
        c.drawRoundRect(r, u * 5f, u * 5f, ink)
        ink.strokeWidth = outline
        val cx = r.centerX()
        val title = if (exploded) "SIMON E' ESPLOSO!" else "TEMPO SCADUTO!"
        outlinedText(c, title, cx, r.top + u * 14f, u * 8.5f, if (exploded) Color.rgb(255, 82, 82) else Color.rgb(255, 235, 59))
        LemonArt.drawLemon(c, cx - u * 18f, r.top + u * 27f, u * 5f, -15f, outline)
        txt.textAlign = Paint.Align.LEFT; txtInk.textAlign = Paint.Align.LEFT
        outlinedText(c, "$baskets nel cesto", cx - u * 10f, r.top + u * 31f, u * 9f, Color.rgb(255, 235, 59))
        txt.textAlign = Paint.Align.CENTER; txtInk.textAlign = Paint.Align.CENTER
        val acc = if (thrown > 0) baskets * 100 / thrown else 0
        outlinedText(c, "Lanci: $thrown   Precisione: $acc%   Perfetti: $swishes", cx, r.top + u * 43f, u * 4f, Color.WHITE)
        outlinedText(c, "Limoni mangiati da Simon: $eaten", cx, r.top + u * 50f, u * 4f, Color.WHITE)
        if (newRecord) outlinedText(c, "NUOVO RECORD!", cx, r.top + u * 61f, u * 7f, Color.rgb(118, 255, 3))
        else outlinedText(c, "Record: ${store.highScore}", cx, r.top + u * 61f, u * 4.5f, Color.rgb(118, 255, 3))
        if (phaseT > 1.5f) outlinedText(c, "Tocca per continuare", cx, r.bottom - u * 5f, u * 5.5f, Color.WHITE)
    }

    private fun outlinedText(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, alpha: Float = 1f) {
        txtInk.textSize = size
        txtInk.strokeWidth = size * 0.16f
        txtInk.alpha = (255 * alpha).toInt().coerceIn(0, 255)
        txt.textSize = size
        txt.color = color
        txt.alpha = (255 * alpha).toInt().coerceIn(0, 255)
        c.drawText(s, x, y, txtInk)
        c.drawText(s, x, y, txt)
        txt.alpha = 255
    }

    private fun wrapText(text: String, maxW: Float, maxLines: Int): List<String> {
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val lines = ArrayList<String>()
        var cur = ""
        for (wd in words) {
            val cand = if (cur.isEmpty()) wd else "$cur $wd"
            if (txt.measureText(cand) <= maxW || cur.isEmpty()) cur = cand
            else { lines += cur; cur = wd }
        }
        if (cur.isNotEmpty()) lines += cur
        if (lines.size > maxLines) {
            val kept = lines.take(maxLines).toMutableList()
            kept[maxLines - 1] = kept[maxLines - 1].trimEnd() + "..."
            return kept
        }
        return lines
    }

    private fun easeOutBack(t: Float): Float {
        val c1 = 1.70158f
        val c3 = c1 + 1f
        val x = t - 1f
        return 1f + c3 * x * x * x + c1 * x * x
    }

    companion object {
        const val GAME_TIME = 60f
        const val MAX_EATEN = 3           // oltre questo numero Simon esplode
        const val EAT_FLY_T = 0.55f
        const val EXPLODE_DELAY = 1.1f
        const val POWER = 4.5f            // velocita' = trascinamento x POWER (al secondo)
        val INK = Color.rgb(25, 20, 30)
        val SHIRT = Color.rgb(67, 160, 71)
        val SKIN = Color.rgb(255, 204, 170)
    }
}
