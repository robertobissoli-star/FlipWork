package it.flipwork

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
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * "Martella il collega": gioco della talpa in stile cartone animato.
 * Dai buchi del prato spuntano le facce dei colleghi: toccarle per martellarle.
 */
class WhackView(context: Context) : View(context) {

    // ------------------------------------------------------------------ dati
    private val store = Store(context)
    private val colleagues = store.backgrounds()
    private val phrases = store.phrases()
    private val led = LedMatrix()
    private val sfx = Sfx()
    private val fmt = NumberFormat.getIntegerInstance(Locale.ITALY)

    private enum class Phase { READY, COUNTDOWN, PLAYING, OVER }
    private enum class HoleState { HIDDEN, RISING, UP, FALLING, HIT }

    private class Hole(val col: Int, val row: Int) {
        var cx = 0f
        var cy = 0f
        var state = HoleState.HIDDEN
        var t = 0f
        var upTime = 1f
        var face = -1          // indice del collega (-1 = talpa cartoon)
        var golden = false
        var bubble: List<String>? = null
        var cooldown = 0f
    }

    private class Particle(
        var x: Float, var y: Float, var vx: Float, var vy: Float,
        var life: Float, val maxLife: Float, var rot: Float, val spin: Float,
        val size: Float, val color: Int
    )

    private class Pow(val x: Float, val y: Float, val text: String, val color: Int) {
        var t = 0f
    }

    private val holes = ArrayList<Hole>().apply {
        for (r in 0 until ROWS) for (c in 0 until COLS) add(Hole(c, r))
    }
    private val particles = ArrayList<Particle>()
    private val pows = ArrayList<Pow>()

    // ----------------------------------------------------------------- stato
    private var phase = Phase.READY
    private var phaseT = 0f
    private var elapsed = 0f
    private var score = 0L
    private var combo = 0
    private var bestCombo = 0
    private var hits = 0
    private var misses = 0
    private var escaped = 0
    private var spawnTimer = 0f
    private var lastFace = -1
    private var lastPhrase: Phrase? = null
    private var lastCount = -1
    private var newRecord = false
    private var shake = 0f
    private var running = false
    private var lastFrameNs = 0L

    // martello
    private var hamX = -1000f
    private var hamY = -1000f
    private var hamT = 99f

    // ----------------------------------------------------------------- layout
    private val ledRect = RectF()
    private val boardRect = RectF()
    private var timerTop = 0f
    private var timerH = 0f
    private var fieldTop = 0f
    private var holeRx = 0f
    private var holeRy = 0f
    private var faceR = 0f
    private var outline = 4f

    // ---------------------------------------------------------------- grafica
    private val cartoon: Typeface = Typeface.create("casual", Typeface.BOLD)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = INK; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = cartoon }
    private val txtInk = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; typeface = cartoon; style = Paint.Style.STROKE
        color = INK; strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val clip = Path()
    private val shaderM = Matrix()
    private var skyShader: Shader? = null
    private var grassShader: Shader? = null
    private val faceBitmaps = HashMap<Int, Bitmap>()
    private val faceShaders = HashMap<Int, BitmapShader>()
    private val tufts = ArrayList<FloatArray>()
    private val flowers = ArrayList<FloatArray>()

    init {
        isHapticFeedbackEnabled = true
        led.color = Color.rgb(255, 200, 40)
        led.show("Martella il collega!", urgent = true)
        led.show("Tocca per iniziare")
        // volti cartoon mancanti: si disegnano in background, poi si ricaricano le facce
        val missing = if (store.cartoonFaces) store.missingCartoons() else emptyList()
        if (missing.isNotEmpty()) {
            Thread {
                missing.forEach { store.ensureCartoon(it) }
                post { reloadFaces() }
            }.start()
        }
    }

    private fun reloadFaces() {
        faceShaders.clear()
        faceBitmaps.values.forEach { it.recycle() }
        faceBitmaps.clear()
    }

    // ============================================================== partita
    private fun startCountdown() {
        phase = Phase.COUNTDOWN
        phaseT = 0f
        lastCount = -1
        score = 0; combo = 0; bestCombo = 0; hits = 0; misses = 0; escaped = 0
        elapsed = 0f; spawnTimer = 0.4f; newRecord = false
        holes.forEach { it.state = HoleState.HIDDEN; it.t = 0f; it.cooldown = 0f; it.bubble = null }
        led.clear()
        led.show("Pronti?", urgent = true)
    }

    private fun startPlaying() {
        phase = Phase.PLAYING
        phaseT = 0f
        led.show("Via! Martellali tutti!", urgent = true)
    }

    private fun endGame() {
        phase = Phase.OVER
        phaseT = 0f
        holes.forEach {
            if (it.state == HoleState.UP || it.state == HoleState.RISING) { it.state = HoleState.FALLING; it.t = 0f }
            it.bubble = null
        }
        sfx.play(Sfx.Id.END)
        led.show("Tempo scaduto!", urgent = true)
        if (score > store.whackHighScore) {
            store.whackHighScore = score
            newRecord = true
            led.show("Nuovo record! ${fmt.format(score)}")
        }
        randomPhrase(null)?.let { led.show(it.display()) }
        led.show("Tocca per rigiocare")
    }

    private fun difficulty(): Float = (elapsed / GAME_TIME).coerceIn(0f, 1f)

    private fun spawn() {
        val d = difficulty()
        val maxUp = 1 + (elapsed / 17f).toInt().coerceAtMost(2)
        val up = holes.count { it.state != HoleState.HIDDEN }
        if (up >= maxUp) return
        val free = holes.filter { it.state == HoleState.HIDDEN && it.cooldown <= 0f }
        if (free.isEmpty()) return
        val h = free.random()
        h.state = HoleState.RISING
        h.t = 0f
        h.golden = Random.nextFloat() < 0.08f
        h.face = pickFace()
        h.upTime = lerp(1.35f, 0.62f, d) * (if (h.golden) 0.8f else 1f)
        h.bubble = null
        if (Random.nextFloat() < 0.33f) {
            randomPhrase(nameOf(h.face))?.let {
                h.bubble = wrapText(it.text, faceR * 3.2f, faceR * 0.36f, 3)
                h.upTime += 0.7f
            }
        }
        sfx.play(Sfx.Id.POP)
    }

    private fun pickFace(): Int {
        if (colleagues.isEmpty()) return -1
        if (colleagues.size == 1) return 0
        var f: Int
        do { f = Random.nextInt(colleagues.size) } while (f == lastFace)
        lastFace = f
        return f
    }

    private fun nameOf(face: Int): String? = colleagues.getOrNull(face)?.name?.takeIf { it.isNotBlank() }

    private fun randomPhrase(author: String?): Phrase? {
        if (phrases.isEmpty()) return null
        var pool = phrases
        if (!author.isNullOrBlank()) {
            val own = phrases.filter { it.author.trim().equals(author.trim(), ignoreCase = true) }
            if (own.isNotEmpty()) pool = own
        }
        val candidates = if (pool.size > 1) pool.filter { it != lastPhrase } else pool
        return candidates.random().also { lastPhrase = it }
    }

    // ================================================================ ciclo
    fun resume() {
        running = true
        lastFrameNs = 0L
        postInvalidateOnAnimation()
    }

    fun pause() {
        running = false
    }

    fun release() {
        sfx.release()
        faceBitmaps.values.forEach { it.recycle() }
        faceBitmaps.clear(); faceShaders.clear()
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
        phaseT += dt
        led.update(dt)
        hamT += dt
        shake = max(0f, shake - dt * 3f)

        when (phase) {
            Phase.READY -> led.setStatus("Record ${fmt.format(store.whackHighScore)}")
            Phase.COUNTDOWN -> {
                val n = 3 - phaseT.toInt()
                if (n != lastCount && n > 0) { lastCount = n; sfx.play(Sfx.Id.TICK) }
                if (phaseT >= 3f) startPlaying()
                led.setStatus("0 - ${GAME_TIME.toInt()}s")
            }
            Phase.PLAYING -> {
                elapsed += dt
                spawnTimer -= dt
                if (spawnTimer <= 0f) {
                    spawn()
                    spawnTimer = lerp(0.95f, 0.40f, difficulty()) * (0.75f + Random.nextFloat() * 0.5f)
                }
                val left = max(0, (GAME_TIME - elapsed + 0.999f).toInt())
                led.setStatus("${fmt.format(score)} - ${left}s")
                if (elapsed >= GAME_TIME) endGame()
            }
            Phase.OVER -> led.setStatus("${fmt.format(score)} punti")
        }

        for (h in holes) {
            h.t += dt
            h.cooldown -= dt
            when (h.state) {
                HoleState.HIDDEN -> {}
                HoleState.RISING -> if (h.t >= RISE_T) { h.state = HoleState.UP; h.t = 0f }
                HoleState.UP -> if (h.t >= h.upTime) { h.state = HoleState.FALLING; h.t = 0f; onEscape(h) }
                HoleState.FALLING -> if (h.t >= FALL_T) hide(h)
                HoleState.HIT -> if (h.t >= HIT_T) hide(h)
            }
        }

        val g = height * 1.6f
        val it = particles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.life -= dt
            if (p.life <= 0f) { it.remove(); continue }
            p.vy += g * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.rot += p.spin * dt
        }
        pows.forEach { it.t += dt }
        pows.removeAll { it.t > 0.7f }
    }

    private fun hide(h: Hole) {
        h.state = HoleState.HIDDEN
        h.t = 0f
        h.bubble = null
        h.cooldown = 0.25f
    }

    private fun onEscape(h: Hole) {
        if (phase != Phase.PLAYING) return
        escaped++
        if (combo >= 3) led.show("Combo persa!", urgent = false)
        combo = 0
        h.bubble = null
    }

    /** Quanto la faccia e' uscita dal buco: 0 = nascosta, 1 = fuori. */
    private fun rise(h: Hole): Float = when (h.state) {
        HoleState.HIDDEN -> 0f
        HoleState.RISING -> easeOutBack((h.t / RISE_T).coerceIn(0f, 1f))
        HoleState.UP -> 1f
        HoleState.FALLING -> 1f - easeIn((h.t / FALL_T).coerceIn(0f, 1f))
        HoleState.HIT -> if (h.t < 0.28f) 1f else 1f - easeIn(((h.t - 0.28f) / (HIT_T - 0.28f)).coerceIn(0f, 1f))
    }

    private fun faceY(h: Hole) = h.cy + faceR * 1.25f - rise(h) * faceR * 2.35f

    // ================================================================ input
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        val a = ev.actionMasked
        if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_POINTER_DOWN) {
            val i = ev.actionIndex
            tap(ev.getX(i), ev.getY(i))
        }
        return true
    }

    private fun tap(x: Float, y: Float) {
        when (phase) {
            Phase.READY -> { startCountdown(); return }
            Phase.OVER -> { if (phaseT > 1.5f) startCountdown(); return }
            Phase.COUNTDOWN -> return
            Phase.PLAYING -> {}
        }
        hamX = x; hamY = y; hamT = 0f
        // controlla prima i buchi in primo piano (righe in basso)
        val target = holes.sortedByDescending { it.row }.firstOrNull { h ->
            (h.state == HoleState.RISING || h.state == HoleState.UP) && rise(h) > 0.35f &&
                hypot(x - h.cx, y - faceY(h)) < faceR * 1.3f
        }
        if (target == null) {
            misses++
            sfx.play(Sfx.Id.MISS)
            burst(x, y, 5, Color.rgb(120, 200, 80), 0.5f)
            return
        }
        whack(target)
    }

    private fun whack(h: Hole) {
        h.state = HoleState.HIT
        h.t = 0f
        h.bubble = null
        hits++
        combo++
        bestCombo = max(bestCombo, combo)
        val mult = min(4, 1 + combo / 5)
        val pts = (if (h.golden) 50 else 10) * mult
        score += pts
        shake = 1f
        sfx.play(Sfx.Id.BONK)
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)

        val fy = faceY(h)
        burst(h.cx, fy - faceR * 0.4f, 10, Color.rgb(255, 214, 0), 1f)
        pows += Pow(h.cx, fy - faceR * 1.1f, POW_WORDS.random(), if (h.golden) Color.rgb(255, 215, 0) else Color.WHITE)
        pows += Pow(h.cx + faceR * 0.9f, fy - faceR * 0.2f, "+$pts", Color.rgb(118, 255, 3))

        if (combo > 0 && combo % 5 == 0) {
            led.show("Combo x$mult!", urgent = true)
        } else if (!led.isBusy && Random.nextFloat() < 0.4f) {
            randomPhrase(nameOf(h.face))?.let { led.show(it.display()) }
        }
    }

    private fun burst(x: Float, y: Float, n: Int, color: Int, power: Float) {
        repeat(n) {
            val a = Random.nextFloat() * PI.toFloat() * 2f
            val s = (0.5f + Random.nextFloat()) * width * 0.9f * power
            particles += Particle(
                x, y, cos(a) * s, sin(a) * s - width * 0.6f * power,
                0.6f, 0.6f, Random.nextFloat() * 360f, (Random.nextFloat() - 0.5f) * 900f,
                faceR * (0.16f + Random.nextFloat() * 0.12f) * (if (power < 1f) 0.6f else 1f), color
            )
        }
    }

    // =============================================================== layout
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        outline = max(3f, w * 0.008f)
        ink.strokeWidth = outline
        val ledW = w * 0.86f
        val pitch = ledW / led.cols
        val ledH = pitch * led.rows
        val top = h * 0.028f
        ledRect.set((w - ledW) / 2f, top, (w + ledW) / 2f, top + ledH)
        boardRect.set(ledRect.left - w * 0.035f, ledRect.top - w * 0.03f, ledRect.right + w * 0.035f, ledRect.bottom + w * 0.03f)
        timerTop = boardRect.bottom + h * 0.018f
        timerH = h * 0.028f
        fieldTop = timerTop + timerH + h * 0.05f

        val cellW = w / COLS.toFloat()
        val availH = h - fieldTop - h * 0.03f
        val cellH = availH / ROWS
        holeRx = min(cellW * 0.37f, cellH * 0.45f)
        holeRy = holeRx * 0.36f
        faceR = holeRx * 0.8f
        for (hole in holes) {
            hole.cx = cellW * (hole.col + 0.5f)
            hole.cy = fieldTop + cellH * (hole.row + 0.5f) + cellH * 0.28f
        }
        skyShader = LinearGradient(0f, 0f, 0f, fieldTop + h * 0.06f,
            intArrayOf(Color.rgb(79, 195, 247), Color.rgb(179, 229, 252)), null, Shader.TileMode.CLAMP)
        grassShader = LinearGradient(0f, fieldTop, 0f, h.toFloat(),
            intArrayOf(Color.rgb(124, 205, 72), Color.rgb(76, 160, 50)), null, Shader.TileMode.CLAMP)
        tufts.clear(); flowers.clear()
        val rnd = Random(7)
        repeat(40) { tufts += floatArrayOf(rnd.nextFloat() * w, fieldTop + h * 0.04f + rnd.nextFloat() * (h - fieldTop)) }
        repeat(14) { flowers += floatArrayOf(rnd.nextFloat() * w, fieldTop + h * 0.05f + rnd.nextFloat() * (h - fieldTop), rnd.nextInt(3).toFloat()) }
        reloadFaces()
    }

    // ============================================================== disegno
    private fun render(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        c.save()
        if (shake > 0f) c.translate((Random.nextFloat() - 0.5f) * shake * outline * 3f, (Random.nextFloat() - 0.5f) * shake * outline * 3f)

        drawScenery(c, w, h)
        drawBoard(c)
        drawTimer(c, w)

        for (hole in holes) drawHole(c, hole) // gia' ordinati per riga
        for (hole in holes) hole.bubble?.let { if (rise(hole) > 0.9f) drawBubble(c, hole, it) }

        drawParticles(c)
        drawPows(c)
        drawHammer(c)
        drawOverlay(c, w, h)
        c.restore()
    }

    private fun drawScenery(c: Canvas, w: Float, h: Float) {
        fill.shader = skyShader
        c.drawRect(-20f, -20f, w + 20f, h + 20f, fill)
        fill.shader = null
        // sole
        val sunX = w * 0.88f
        val sunY = fieldTop - h * 0.02f
        val sunR = w * 0.07f
        fill.color = Color.rgb(255, 235, 59)
        for (i in 0 until 12) {
            val a = i * PI.toFloat() / 6f + phaseT * 0.4f
            c.drawLine(sunX + cos(a) * sunR * 1.2f, sunY + sin(a) * sunR * 1.2f,
                sunX + cos(a) * sunR * 1.6f, sunY + sin(a) * sunR * 1.6f, ink.apply { color = Color.rgb(255, 193, 7) })
        }
        ink.color = INK
        c.drawCircle(sunX, sunY, sunR, fill)
        c.drawCircle(sunX, sunY, sunR, ink)
        // nuvola
        drawCloud(c, w * 0.15f + (phaseT * w * 0.01f) % (w * 0.2f), fieldTop - h * 0.035f, w * 0.06f)
        // colline
        path.reset()
        path.moveTo(-10f, fieldTop + h * 0.03f)
        path.quadTo(w * 0.25f, fieldTop - h * 0.06f, w * 0.55f, fieldTop + h * 0.02f)
        path.quadTo(w * 0.8f, fieldTop - h * 0.045f, w + 10f, fieldTop + h * 0.02f)
        path.lineTo(w + 10f, h + 10f)
        path.lineTo(-10f, h + 10f)
        path.close()
        fill.color = Color.rgb(102, 187, 106)
        c.drawPath(path, fill)
        c.drawPath(path, ink)
        // prato
        path.reset()
        path.moveTo(-10f, fieldTop + h * 0.045f)
        path.quadTo(w * 0.5f, fieldTop + h * 0.01f, w + 10f, fieldTop + h * 0.045f)
        path.lineTo(w + 10f, h + 10f)
        path.lineTo(-10f, h + 10f)
        path.close()
        fill.shader = grassShader
        c.drawPath(path, fill)
        fill.shader = null
        c.drawPath(path, ink)
        // ciuffi d'erba e fiori
        ink.color = Color.rgb(46, 125, 50)
        val s = faceR * 0.12f
        for (t in tufts) {
            c.drawLine(t[0], t[1], t[0] - s, t[1] - s * 1.6f, ink)
            c.drawLine(t[0], t[1], t[0], t[1] - s * 2f, ink)
            c.drawLine(t[0], t[1], t[0] + s, t[1] - s * 1.6f, ink)
        }
        ink.color = INK
        for (f in flowers) {
            fill.color = FLOWER_COLORS[f[2].toInt()]
            for (k in 0 until 5) {
                val a = k * 2f * PI.toFloat() / 5f
                c.drawCircle(f[0] + cos(a) * s * 0.9f, f[1] + sin(a) * s * 0.9f, s * 0.6f, fill)
            }
            fill.color = Color.rgb(255, 235, 59)
            c.drawCircle(f[0], f[1], s * 0.5f, fill)
        }
    }

    private fun drawCloud(c: Canvas, x: Float, y: Float, r: Float) {
        fill.color = Color.WHITE
        path.reset()
        path.addCircle(x, y, r, Path.Direction.CW)
        path.addCircle(x + r * 1.1f, y - r * 0.3f, r * 1.2f, Path.Direction.CW)
        path.addCircle(x + r * 2.2f, y, r * 0.9f, Path.Direction.CW)
        path.addRect(x, y, x + r * 2.2f, y + r * 0.9f, Path.Direction.CW)
        c.drawPath(path, fill)
    }

    private fun drawBoard(c: Canvas) {
        // cartello di legno con il ledwall
        val r = boardRect.height() * 0.18f
        fill.color = Color.rgb(141, 85, 36)
        c.drawRoundRect(boardRect, r, r, fill)
        fill.color = Color.rgb(166, 106, 52)
        c.drawRoundRect(boardRect.left + outline, boardRect.top + outline, boardRect.right - outline,
            boardRect.centerY(), r, r, fill)
        c.drawRoundRect(boardRect, r, r, ink)
        // chiodi
        fill.color = Color.rgb(200, 200, 210)
        val n = boardRect.height() * 0.08f
        for ((x, y) in listOf(
            boardRect.left + n * 2.5f to boardRect.top + n * 2.5f,
            boardRect.right - n * 2.5f to boardRect.top + n * 2.5f,
            boardRect.left + n * 2.5f to boardRect.bottom - n * 2.5f,
            boardRect.right - n * 2.5f to boardRect.bottom - n * 2.5f
        )) { c.drawCircle(x, y, n, fill); c.drawCircle(x, y, n, ink) }
        led.draw(c, ledRect)
        c.drawRect(ledRect, ink)
    }

    private fun drawTimer(c: Canvas, w: Float) {
        val left = w * 0.08f
        val right = w * 0.92f
        val r = timerH / 2f
        fill.color = Color.WHITE
        c.drawRoundRect(left, timerTop, right, timerTop + timerH, r, r, fill)
        val frac = when (phase) {
            Phase.PLAYING -> (1f - elapsed / GAME_TIME).coerceIn(0f, 1f)
            Phase.OVER -> 0f
            else -> 1f
        }
        if (frac > 0f) {
            fill.color = when {
                frac > 0.5f -> Color.rgb(118, 255, 3)
                frac > 0.2f -> Color.rgb(255, 214, 0)
                else -> Color.rgb(255, 82, 82)
            }
            c.drawRoundRect(left, timerTop, left + (right - left) * frac, timerTop + timerH, r, r, fill)
        }
        c.drawRoundRect(left, timerTop, right, timerTop + timerH, r, r, ink)
        if (phase == Phase.PLAYING && combo >= 2) {
            outlinedText(c, "Combo x${min(4, 1 + combo / 5)}  ($combo)", w / 2f, timerTop + timerH * 2.3f,
                timerH * 1.2f, Color.rgb(255, 214, 0))
        }
    }

    private fun drawHole(c: Canvas, h: Hole) {
        // monticello di terra
        fill.color = Color.rgb(121, 85, 72)
        c.drawOval(h.cx - holeRx * 1.28f, h.cy - holeRy * 1.45f, h.cx + holeRx * 1.28f, h.cy + holeRy * 1.7f, fill)
        c.drawOval(h.cx - holeRx * 1.28f, h.cy - holeRy * 1.45f, h.cx + holeRx * 1.28f, h.cy + holeRy * 1.7f, ink)
        // buco
        fill.color = Color.rgb(40, 24, 16)
        c.drawOval(h.cx - holeRx, h.cy - holeRy, h.cx + holeRx, h.cy + holeRy, fill)

        val p = rise(h)
        if (p > 0f) {
            c.save()
            clip.reset()
            clip.addRect(h.cx - holeRx * 2f, h.cy - faceR * 4f, h.cx + holeRx * 2f, h.cy, Path.Direction.CW)
            clip.addOval(h.cx - holeRx, h.cy - holeRy, h.cx + holeRx, h.cy + holeRy, Path.Direction.CW)
            c.clipPath(clip)
            drawCharacter(c, h, faceY(h))
            c.restore()
        }
        // bordo anteriore del buco (copre il mento)
        ink.strokeWidth = outline * 1.2f
        c.drawOval(h.cx - holeRx, h.cy - holeRy, h.cx + holeRx, h.cy + holeRy, ink)
        ink.strokeWidth = outline

        // mani aggrappate al bordo
        if (p > 0.85f && h.state != HoleState.HIT) {
            fill.color = Color.rgb(255, 204, 170)
            for (sx in floatArrayOf(-1f, 1f)) {
                val hx = h.cx + sx * holeRx * 0.62f
                val hy = h.cy - holeRy * 0.15f
                c.drawOval(hx - faceR * 0.2f, hy - faceR * 0.13f, hx + faceR * 0.2f, hy + faceR * 0.13f, fill)
                c.drawOval(hx - faceR * 0.2f, hy - faceR * 0.13f, hx + faceR * 0.2f, hy + faceR * 0.13f, ink)
            }
        }
        // cartellino con il nome
        val name = nameOf(h.face)
        if (name != null && p > 0.5f) {
            val ty = h.cy + holeRy * 2.6f
            txt.textSize = faceR * 0.3f
            val tw = txt.measureText(name.take(14)) + faceR * 0.3f
            val r = RectF(h.cx - tw / 2f, ty - faceR * 0.3f, h.cx + tw / 2f, ty + faceR * 0.12f)
            fill.color = if (h.golden) Color.rgb(255, 215, 0) else Color.WHITE
            c.drawRoundRect(r, faceR * 0.12f, faceR * 0.12f, fill)
            c.drawRoundRect(r, faceR * 0.12f, faceR * 0.12f, ink)
            txt.color = INK
            c.drawText(name.take(14), h.cx, ty, txt)
        }
    }

    private fun drawCharacter(c: Canvas, h: Hole, fy: Float) {
        val hit = h.state == HoleState.HIT
        // corpo / camicia
        val shirt = SHIRT_COLORS[((h.face + 1).coerceAtLeast(0)) % SHIRT_COLORS.size]
        fill.color = if (h.golden) Color.rgb(255, 193, 7) else shirt
        val bodyTop = fy + faceR * 0.7f
        c.drawRoundRect(h.cx - faceR * 1.05f, bodyTop, h.cx + faceR * 1.05f, bodyTop + faceR * 3f, faceR * 0.6f, faceR * 0.6f, fill)
        c.drawRoundRect(h.cx - faceR * 1.05f, bodyTop, h.cx + faceR * 1.05f, bodyTop + faceR * 3f, faceR * 0.6f, faceR * 0.6f, ink)
        // cravatta
        fill.color = Color.rgb(229, 57, 53)
        path.reset()
        path.moveTo(h.cx, bodyTop + faceR * 0.1f)
        path.lineTo(h.cx - faceR * 0.16f, bodyTop + faceR * 0.35f)
        path.lineTo(h.cx, bodyTop + faceR * 1.1f)
        path.lineTo(h.cx + faceR * 0.16f, bodyTop + faceR * 0.35f)
        path.close()
        c.drawPath(path, fill)
        c.drawPath(path, ink)

        // testa (schiacciata se colpita)
        c.save()
        if (hit && h.t < 0.28f) {
            val k = 1f - h.t / 0.28f
            c.scale(1f + 0.22f * k, 1f - 0.25f * k, h.cx, fy + faceR)
        }
        if (h.golden) {
            fill.color = Color.argb(150, 255, 215, 0)
            c.drawCircle(h.cx, fy, faceR * 1.22f, fill)
        }
        val sh = faceShader(h.face)
        if (sh != null) {
            val bmp = faceBitmaps[h.face]!!
            val s = (2f * faceR) / min(bmp.width, bmp.height)
            shaderM.reset()
            shaderM.postScale(s, s)
            shaderM.postTranslate(h.cx - bmp.width * s / 2f, fy - bmp.height * s / 2f)
            sh.setLocalMatrix(shaderM)
            fill.shader = sh
            fill.color = Color.WHITE
            c.drawCircle(h.cx, fy, faceR, fill)
            fill.shader = null
            // lucido cartoon
            fill.color = Color.argb(70, 255, 255, 255)
            c.drawOval(h.cx - faceR * 0.6f, fy - faceR * 0.85f, h.cx - faceR * 0.05f, fy - faceR * 0.45f, fill)
        } else {
            drawMole(c, h.cx, fy, hit)
        }
        ink.strokeWidth = outline * 1.4f
        c.drawCircle(h.cx, fy, faceR, ink)
        ink.strokeWidth = outline
        c.restore()

        if (hit) {
            // bernoccolo
            val b = (h.t / 0.2f).coerceAtMost(1f)
            fill.color = Color.rgb(255, 128, 171)
            c.drawCircle(h.cx + faceR * 0.25f, fy - faceR * 0.95f, faceR * 0.28f * b, fill)
            c.drawCircle(h.cx + faceR * 0.25f, fy - faceR * 0.95f, faceR * 0.28f * b, ink)
            // stelline che girano
            for (k in 0 until 3) {
                val a = h.t * 9f + k * 2.094f
                drawStar(c, h.cx + cos(a) * faceR * 0.9f, fy - faceR * 1.1f + sin(a) * faceR * 0.25f,
                    faceR * 0.2f, a * 57f, Color.rgb(255, 235, 59))
            }
        }
    }

    /** Talpa cartoon usata quando non ci sono foto. */
    private fun drawMole(c: Canvas, x: Float, y: Float, hit: Boolean) {
        fill.color = Color.rgb(141, 110, 99)
        c.drawCircle(x, y, faceR, fill)
        fill.color = Color.rgb(188, 170, 164)
        c.drawOval(x - faceR * 0.55f, y - faceR * 0.05f, x + faceR * 0.55f, y + faceR * 0.75f, fill)
        if (hit) {
            for (sx in floatArrayOf(-1f, 1f)) {
                val ex = x + sx * faceR * 0.35f
                val ey = y - faceR * 0.3f
                val e = faceR * 0.13f
                c.drawLine(ex - e, ey - e, ex + e, ey + e, ink)
                c.drawLine(ex - e, ey + e, ex + e, ey - e, ink)
            }
        } else {
            for (sx in floatArrayOf(-1f, 1f)) {
                fill.color = Color.WHITE
                c.drawCircle(x + sx * faceR * 0.35f, y - faceR * 0.3f, faceR * 0.2f, fill)
                c.drawCircle(x + sx * faceR * 0.35f, y - faceR * 0.3f, faceR * 0.2f, ink)
                fill.color = INK
                c.drawCircle(x + sx * faceR * 0.3f, y - faceR * 0.28f, faceR * 0.09f, fill)
            }
        }
        fill.color = Color.rgb(244, 143, 177)
        c.drawOval(x - faceR * 0.2f, y + faceR * 0.05f, x + faceR * 0.2f, y + faceR * 0.3f, fill)
        c.drawOval(x - faceR * 0.2f, y + faceR * 0.05f, x + faceR * 0.2f, y + faceR * 0.3f, ink)
        fill.color = Color.WHITE
        c.drawRect(x - faceR * 0.14f, y + faceR * 0.42f, x + faceR * 0.14f, y + faceR * 0.62f, fill)
        c.drawRect(x - faceR * 0.14f, y + faceR * 0.42f, x + faceR * 0.14f, y + faceR * 0.62f, ink)
        c.drawLine(x, y + faceR * 0.42f, x, y + faceR * 0.62f, ink)
    }

    private fun drawBubble(c: Canvas, h: Hole, lines: List<String>) {
        val fy = faceY(h)
        txt.textSize = faceR * 0.36f
        val lh = txt.textSize * 1.15f
        val bw = lines.maxOf { txt.measureText(it) } + faceR * 0.5f
        val bh = lh * lines.size + faceR * 0.35f
        var left = h.cx - bw / 2f
        left = left.coerceIn(outline * 2f, width - bw - outline * 2f)
        var top = fy - faceR * 1.25f - bh
        top = max(top, fieldTop - faceR * 0.2f)
        val r = RectF(left, top, left + bw, top + bh)
        fill.color = Color.WHITE
        // codina del fumetto
        path.reset()
        val tx = h.cx.coerceIn(r.left + faceR * 0.4f, r.right - faceR * 0.4f)
        path.moveTo(tx - faceR * 0.2f, r.bottom - outline)
        path.lineTo(h.cx + faceR * 0.1f, fy - faceR * 0.95f)
        path.lineTo(tx + faceR * 0.2f, r.bottom - outline)
        path.close()
        c.drawRoundRect(r, faceR * 0.3f, faceR * 0.3f, fill)
        c.drawRoundRect(r, faceR * 0.3f, faceR * 0.3f, ink)
        c.drawPath(path, fill)
        c.drawPath(path, ink)
        fill.color = Color.WHITE
        c.drawRect(tx - faceR * 0.19f, r.bottom - outline * 2.2f, tx + faceR * 0.19f, r.bottom - outline * 0.2f, fill)
        txt.color = INK
        for ((i, line) in lines.withIndex()) {
            c.drawText(line, r.centerX(), r.top + faceR * 0.18f + lh * (i + 0.8f), txt)
        }
    }

    private fun drawParticles(c: Canvas) {
        for (p in particles) {
            val a = (p.life / p.maxLife).coerceIn(0f, 1f)
            drawStar(c, p.x, p.y, p.size * (0.5f + 0.5f * a), p.rot, p.color)
        }
    }

    private fun drawStar(c: Canvas, x: Float, y: Float, r: Float, rotDeg: Float, color: Int) {
        path.reset()
        val rot = rotDeg * PI.toFloat() / 180f
        for (i in 0 until 10) {
            val rr = if (i % 2 == 0) r else r * 0.45f
            val a = rot + i * PI.toFloat() / 5f - PI.toFloat() / 2f
            val px = x + cos(a) * rr
            val py = y + sin(a) * rr
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        fill.color = color
        c.drawPath(path, fill)
        val old = ink.strokeWidth
        ink.strokeWidth = outline * 0.7f
        c.drawPath(path, ink)
        ink.strokeWidth = old
    }

    private fun drawPows(c: Canvas) {
        for (p in pows) {
            val k = (p.t / 0.12f).coerceAtMost(1f)
            val scale = easeOutBack(k)
            val alpha = if (p.t > 0.5f) 1f - (p.t - 0.5f) / 0.2f else 1f
            val size = faceR * (if (p.text.startsWith("+")) 0.45f else 0.7f) * scale
            val y = p.y - p.t * faceR * 0.6f
            if (!p.text.startsWith("+")) {
                // esplosione da fumetto dietro la scritta
                path.reset()
                val n = 12
                for (i in 0 until n * 2) {
                    val rr = (if (i % 2 == 0) size * 1.5f else size * 0.95f)
                    val a = i * PI.toFloat() / n
                    val px = p.x + cos(a) * rr * 1.3f
                    val py = y - size * 0.3f + sin(a) * rr * 0.8f
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                fill.color = Color.argb((255 * alpha).toInt(), 255, 87, 34)
                c.drawPath(path, fill)
                ink.alpha = (255 * alpha).toInt()
                c.drawPath(path, ink)
                ink.alpha = 255
            }
            outlinedText(c, p.text, p.x, y, size, p.color, alpha)
        }
    }

    private fun drawHammer(c: Canvas) {
        if (hamT > 0.45f) return
        val len = width * 0.24f
        // angolo: alzato (-60) -> colpo (0) -> ritorno
        val ang = when {
            hamT < 0.06f -> -60f + 60f * (hamT / 0.06f)
            hamT < 0.16f -> 0f
            else -> -60f * ((hamT - 0.16f) / 0.29f).coerceAtMost(1f)
        }
        val alpha = if (hamT > 0.35f) 1f - (hamT - 0.35f) / 0.1f else 1f
        val px = hamX + len
        val py = hamY
        c.save()
        c.rotate(ang, px, py)
        ink.alpha = (255 * alpha).toInt()
        // manico
        fill.color = Color.argb((255 * alpha).toInt(), 161, 105, 60)
        val hw = len * 0.07f
        c.drawRoundRect(hamX, py - hw, px + len * 0.1f, py + hw, hw, hw, fill)
        c.drawRoundRect(hamX, py - hw, px + len * 0.1f, py + hw, hw, hw, ink)
        // testa del martello
        val headW = len * 0.42f
        val headH = len * 0.62f
        val hr = RectF(hamX - headW / 2f, py - headH / 2f, hamX + headW / 2f, py + headH / 2f)
        fill.color = Color.argb((255 * alpha).toInt(), 229, 57, 53)
        c.drawRoundRect(hr, headW * 0.25f, headW * 0.25f, fill)
        fill.color = Color.argb((120 * alpha).toInt(), 255, 255, 255)
        c.drawRoundRect(hr.left + headW * 0.15f, hr.top + headH * 0.08f, hr.left + headW * 0.35f, hr.bottom - headH * 0.08f,
            headW * 0.1f, headW * 0.1f, fill)
        c.drawRoundRect(hr, headW * 0.25f, headW * 0.25f, ink)
        // fasce metalliche
        fill.color = Color.argb((255 * alpha).toInt(), 176, 190, 197)
        c.drawRect(hr.left, hr.top, hr.right, hr.top + headH * 0.14f, fill)
        c.drawRect(hr.left, hr.bottom - headH * 0.14f, hr.right, hr.bottom, fill)
        c.drawRect(hr.left, hr.top, hr.right, hr.top + headH * 0.14f, ink)
        c.drawRect(hr.left, hr.bottom - headH * 0.14f, hr.right, hr.bottom, ink)
        ink.alpha = 255
        c.restore()
    }

    private fun drawOverlay(c: Canvas, w: Float, h: Float) {
        val cy = fieldTop + (h - fieldTop) * 0.42f
        when (phase) {
            Phase.READY -> {
                panel(c, w, cy, h * 0.3f)
                outlinedText(c, "MARTELLA", w / 2f, cy - h * 0.07f, w * 0.13f, Color.rgb(255, 214, 0))
                outlinedText(c, "IL COLLEGA!", w / 2f, cy + h * 0.005f, w * 0.11f, Color.rgb(255, 87, 34))
                val pulse = 1f + 0.06f * sin(phaseT * 6f)
                outlinedText(c, "Tocca per iniziare", w / 2f, cy + h * 0.09f, w * 0.065f * pulse, Color.WHITE)
                if (colleagues.isEmpty()) {
                    outlinedText(c, "(aggiungi le foto dei colleghi dal menu)", w / 2f, cy + h * 0.13f, w * 0.035f, Color.WHITE)
                }
            }
            Phase.COUNTDOWN -> {
                val n = 3 - phaseT.toInt()
                val k = phaseT % 1f
                outlinedText(c, if (n > 0) "$n" else "VIA!", w / 2f, cy + w * 0.1f, w * (0.35f - 0.1f * k), Color.rgb(255, 214, 0))
            }
            Phase.OVER -> {
                panel(c, w, cy, h * 0.42f)
                outlinedText(c, "TEMPO SCADUTO!", w / 2f, cy - h * 0.13f, w * 0.09f, Color.rgb(255, 87, 34))
                outlinedText(c, "${fmt.format(score)} punti", w / 2f, cy - h * 0.055f, w * 0.12f, Color.rgb(255, 214, 0))
                val s = w * 0.05f
                outlinedText(c, "Colpiti: $hits   Scappati: $escaped", w / 2f, cy + h * 0.0f, s, Color.WHITE)
                outlinedText(c, "Colpi a vuoto: $misses   Combo max: $bestCombo", w / 2f, cy + h * 0.04f, s, Color.WHITE)
                if (newRecord) outlinedText(c, "NUOVO RECORD!", w / 2f, cy + h * 0.095f, w * 0.08f, Color.rgb(118, 255, 3))
                if (phaseT > 1.5f) outlinedText(c, "Tocca per rigiocare", w / 2f, cy + h * 0.155f, w * 0.06f, Color.WHITE)
            }
            Phase.PLAYING -> {}
        }
    }

    private fun panel(c: Canvas, w: Float, cy: Float, ph: Float) {
        val r = RectF(w * 0.06f, cy - ph / 2f, w * 0.94f, cy + ph / 2f)
        fill.color = Color.argb(215, 63, 81, 181)
        c.drawRoundRect(r, w * 0.06f, w * 0.06f, fill)
        ink.strokeWidth = outline * 1.5f
        c.drawRoundRect(r, w * 0.06f, w * 0.06f, ink)
        ink.strokeWidth = outline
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

    // ============================================================ immagini
    private fun faceShader(idx: Int): BitmapShader? {
        if (idx < 0 || idx >= colleagues.size) return null
        faceShaders[idx]?.let { return it }
        val file = store.faceFile(colleagues[idx]).absolutePath
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file, o)
        var s = 1
        val target = max(64, (faceR * 2).toInt())
        while (min(o.outWidth, o.outHeight) / (s * 2) >= target) s *= 2
        val bmp = BitmapFactory.decodeFile(file, BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
        faceBitmaps[idx] = bmp
        return BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { faceShaders[idx] = it }
    }

    // =============================================================== utilita'
    private fun wrapText(text: String, maxW: Float, size: Float, maxLines: Int): List<String> {
        txt.textSize = size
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

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun easeIn(t: Float) = t * t
    private fun easeOutBack(t: Float): Float {
        val c1 = 1.70158f
        val c3 = c1 + 1f
        val u = t - 1f
        return 1f + c3 * u * u * u + c1 * u * u
    }

    companion object {
        const val COLS = 3
        const val ROWS = 4
        const val GAME_TIME = 60f
        const val RISE_T = 0.18f
        const val FALL_T = 0.16f
        const val HIT_T = 0.5f
        val INK = Color.rgb(25, 20, 30)
        val POW_WORDS = listOf("SBAM!", "BONK!", "TOC!", "PAF!", "STOCK!", "DONG!")
        val SHIRT_COLORS = intArrayOf(
            Color.rgb(66, 165, 245), Color.rgb(171, 71, 188), Color.rgb(255, 167, 38),
            Color.rgb(38, 166, 154), Color.rgb(236, 64, 122), Color.rgb(92, 107, 192)
        )
        val FLOWER_COLORS = intArrayOf(Color.WHITE, Color.rgb(255, 128, 171), Color.rgb(179, 157, 219))
    }
}
