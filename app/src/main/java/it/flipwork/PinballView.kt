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
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Tavolo del flipper. Coordinate logiche: 1000 x 1800 unita'.
 * La vista scala il tavolo sullo schermo; sopra al tavolo c'e' il ledwall.
 */
class PinballView(context: Context) : View(context) {

    // ------------------------------------------------------------------ dati
    private val store = Store(context)
    private val backgrounds = store.backgrounds()
    private val phrases = store.phrases()
    private val led = LedMatrix()
    private val fmt = NumberFormat.getIntegerInstance(Locale.ITALY)

    // ------------------------------------------------------------- geometria
    private class Seg(
        val ax: Float, val ay: Float, val bx: Float, val by: Float,
        val e: Float = 0.45f, val kick: Boolean = false, val owner: Int = -1
    )

    private class Bumper(val x: Float, val y: Float, val r: Float) {
        var flash = 0f
    }

    private class Flipper(val px: Float, val py: Float, val rest: Float, val up: Float) {
        var angle = rest
        var omega = 0f
        var pressed = false
        val len = 140f
        val radPivot = 19f
        val radTip = 10f
        val tipX get() = px + len * cos(angle)
        val tipY get() = py + len * sin(angle)
    }

    private class Sensor(val x: Float, val y: Float, val r: Float) {
        var lit = false
        var inside = false
    }

    private val walls = ArrayList<Seg>()
    private val slingFlash = FloatArray(2)
    private val bumpers = listOf(
        Bumper(290f, 560f, 52f),
        Bumper(570f, 540f, 52f),
        Bumper(430f, 770f, 52f)
    )
    private val leftFlipper = Flipper(300f, 1545f, rad(30f), rad(-28f))
    private val rightFlipper = Flipper(630f, 1545f, rad(150f), rad(208f))
    private val flippers = listOf(leftFlipper, rightFlipper)
    private val sensors = listOf(Sensor(345f, 230f, 26f), Sensor(450f, 205f, 26f), Sensor(555f, 230f, 26f))
    private val tablePath = Path()

    // ---------------------------------------------------------------- pallina
    private var bx = LANE_X
    private var by = PLUNGER_Y
    private var bvx = 0f
    private var bvy = 0f
    private var stillTime = 0f

    // ----------------------------------------------------------------- stato
    private var score = 0L
    private var ball = 1
    private var ballsLeft = 3
    private var gameOver = false
    private var gameOverTime = 0f
    private var ballInPlunger = true
    private var charging = false
    private var charge = 0f
    private var ballSave = 0f
    private var bumperHits = 0
    private var bgIndex = 0
    private var attractTimer = 0f
    private var lastPhrase: Phrase? = null
    private var running = false
    private var lastFrameNs = 0L

    // ----------------------------------------------------------------- grafica
    private var scale = 1f
    private var offX = 0f
    private var offY = 0f
    private val ledRect = RectF()
    private var bgBitmap: Bitmap? = null
    private val bgMatrix = Matrix()
    private val bgPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val bumperShaders = HashMap<Int, BitmapShader>()
    private val bumperBitmaps = HashMap<Int, Bitmap>()
    private val shaderMatrix = Matrix()

    private val wallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 9f; strokeCap = Paint.Cap.ROUND; color = Color.rgb(0, 229, 255)
    }
    private val wallGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 24f; strokeCap = Paint.Cap.ROUND; color = Color.argb(70, 0, 229, 255)
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD
    }
    private val shade = Paint().apply { color = Color.argb(105, 0, 0, 0) }
    private val ballPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val flipPath = Path()
    private val tmpPath = Path()

    init {
        buildTable()
        isHapticFeedbackEnabled = true
        startGame()
    }

    // ================================================================ tavolo
    private fun buildTable() {
        // Arco superiore: centro (500,500), raggio 460, da sinistra a destra passando in alto.
        val n = 28
        var px = 40f
        var py = 500f
        for (i in 1..n) {
            val a = PI + PI * i / n
            val x = (500 + 460 * cos(a)).toFloat()
            val y = (500 + 460 * sin(a)).toFloat()
            walls += Seg(px, py, x, y, 0.4f)
            px = x; py = y
        }
        walls += Seg(40f, 500f, 40f, 1330f)            // parete sinistra
        walls += Seg(40f, 1330f, 292f, 1540f, 0.3f)    // scivolo sinistro
        walls += Seg(960f, 500f, 960f, 1740f)          // parete esterna destra
        walls += Seg(890f, 560f, 890f, 1740f)          // parete corsia di lancio
        walls += Seg(890f, 1735f, 960f, 1735f, 0.1f)   // fondo corsia di lancio
        walls += Seg(890f, 1330f, 638f, 1540f, 0.3f)   // scivolo destro

        // Slingshot: la faccia interna "calcia" la pallina.
        addSling(120f, 1150f, 120f, 1300f, 250f, 1440f, 0)
        addSling(810f, 1150f, 810f, 1300f, 680f, 1440f, 1)

        // Contorno usato per ritagliare la foto di sfondo.
        tablePath.reset()
        tablePath.moveTo(40f, 1800f)
        tablePath.lineTo(40f, 500f)
        tablePath.arcTo(RectF(40f, 40f, 960f, 960f), 180f, 180f, false)
        tablePath.lineTo(960f, 1800f)
        tablePath.close()
    }

    private fun addSling(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float, id: Int) {
        walls += Seg(ax, ay, bx, by, 0.4f, owner = 10 + id)
        walls += Seg(bx, by, cx, cy, 0.4f, owner = 10 + id)
        walls += Seg(cx, cy, ax, ay, 0.5f, kick = true, owner = 10 + id)
    }

    // ================================================================ partita
    private fun startGame() {
        score = 0; ball = 1; ballsLeft = 3; gameOver = false; bumperHits = 0
        sensors.forEach { it.lit = false }
        led.clear()
        led.show("Benvenuti a FlipWork!", urgent = true)
        randomPhrase(null)?.let { led.show(it.display()) }
        newBall(first = true)
    }

    private fun newBall(first: Boolean = false) {
        if (!first && store.rotateBackground && backgrounds.size > 1) {
            bgIndex = (bgIndex + 1) % backgrounds.size
        } else if (first) {
            val sel = backgrounds.indexOfFirst { it.file == store.selectedBackground }
            bgIndex = if (sel >= 0) sel else if (store.rotateBackground && backgrounds.isNotEmpty()) Random.nextInt(backgrounds.size) else 0
        }
        loadBackground()
        placeOnPlunger()
        currentBackground()?.name?.takeIf { it.isNotBlank() }?.let { led.show("In campo: $it") }
        led.show("Tieni premuto e rilascia per lanciare")
    }

    private fun placeOnPlunger() {
        ballInPlunger = true
        charging = false
        charge = 0f
        bx = LANE_X; by = PLUNGER_Y; bvx = 0f; bvy = 0f
    }

    private fun drain() {
        if (ballSave > 0f) {
            led.show("Pallina salvata!", urgent = true)
            placeOnPlunger()
            return
        }
        ballsLeft--
        if (ballsLeft <= 0) {
            gameOver = true
            gameOverTime = 0f
            ballInPlunger = false
            bx = -100f; by = -100f
            led.show("Game over", urgent = true)
            if (score > store.highScore) {
                store.highScore = score
                led.show("Nuovo record! ${fmt.format(score)}")
            }
            randomPhrase(null)?.let { led.show(it.display()) }
            led.show("Tocca per giocare")
        } else {
            ball++
            led.show("Pallina persa!", urgent = true)
            randomPhrase(currentBackground()?.name)?.let { led.show(it.display()) }
            newBall()
        }
    }

    private fun addScore(points: Int) {
        if (!gameOver) score += points
    }

    private fun currentBackground(): Background? = backgrounds.getOrNull(bgIndex)

    /** Collega mostrato sul bumper i (ruota con la pallina in gioco). */
    private fun bumperColleague(i: Int): Int =
        if (backgrounds.isEmpty()) -1 else (bgIndex + i + 1) % backgrounds.size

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

    // ============================================================== immagini
    private fun loadBackground() {
        bgBitmap?.recycle()
        bgBitmap = null
        val bg = currentBackground() ?: return
        bgBitmap = decodeScaled(store.fileOf(bg).absolutePath, max(width, 800))
        updateBgMatrix()
    }

    private fun decodeScaled(path: String, target: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        var sample = 1
        while (max(o.outWidth, o.outHeight) / (sample * 2) >= target) sample *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun updateBgMatrix() {
        val b = bgBitmap ?: return
        // "center crop" sull'area del tavolo (40..960 x 40..1800)
        val tw = 920f
        val th = 1760f
        val s = max(tw / b.width, th / b.height)
        bgMatrix.reset()
        bgMatrix.postScale(s, s)
        bgMatrix.postTranslate(40f + (tw - b.width * s) / 2f, 40f + (th - b.height * s) / 2f)
    }

    private fun bumperShader(idx: Int): BitmapShader? {
        if (idx < 0) return null
        bumperShaders[idx]?.let { return it }
        val bmp = decodeScaled(store.fileOf(backgrounds[idx]).absolutePath, 256) ?: return null
        bumperBitmaps[idx] = bmp
        return BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { bumperShaders[idx] = it }
    }

    // ================================================================ ciclo
    fun resume() {
        running = true
        lastFrameNs = 0L
        postInvalidateOnAnimation()
    }

    fun pause() {
        running = false
        flippers.forEach { it.pressed = false }
        charging = false
    }

    fun release() {
        bgBitmap?.recycle()
        bumperBitmaps.values.forEach { it.recycle() }
        bumperBitmaps.clear(); bumperShaders.clear()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val ledW = w * 0.96f
        val pitch = ledW / led.cols
        val ledH = pitch * led.rows
        val top = h * 0.012f
        ledRect.set((w - ledW) / 2f, top, (w + ledW) / 2f, top + ledH)
        val playTop = ledRect.bottom + h * 0.008f
        val playH = h - playTop
        scale = min(w / 1000f, playH / 1780f)
        offX = (w - 1000f * scale) / 2f
        offY = playTop + (playH - 1780f * scale) / 2f - 30f * scale
        if (bgBitmap == null) loadBackground()
    }

    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        var dt = if (lastFrameNs == 0L) 1f / 60f else (now - lastFrameNs) / 1e9f
        lastFrameNs = now
        dt = dt.coerceIn(0f, 1f / 30f)
        if (running) update(dt)
        render(canvas)
        if (running) postInvalidateOnAnimation()
    }

    private fun update(dt: Float) {
        led.update(dt)
        if (gameOver) {
            gameOverTime += dt
            attractTimer += dt
            if (!led.isBusy && attractTimer > 5f) {
                attractTimer = 0f
                randomPhrase(null)?.let { led.show(it.display()) }
                led.show("Tocca per giocare")
            }
            led.setStatus("Record ${fmt.format(store.highScore)}")
        } else {
            led.setStatus("${fmt.format(score)}  P$ball")
        }
        if (charging) charge = min(1f, charge + dt / 1.1f)
        if (ballSave > 0f) ballSave -= dt
        bumpers.forEach { it.flash = max(0f, it.flash - dt * 4f) }
        for (i in slingFlash.indices) slingFlash[i] = max(0f, slingFlash[i] - dt * 5f)

        val h = dt / SUBSTEPS
        repeat(SUBSTEPS) { step(h) }

        // Pallina ferma troppo a lungo: piccola spinta.
        if (!ballInPlunger && !gameOver) {
            if (hypot(bvx, bvy) < 8f) stillTime += dt else stillTime = 0f
            if (stillTime > 2.5f) {
                bvy -= 600f; bvx += if (bx < 465f) 250f else -250f
                stillTime = 0f
                led.show("Scossone!")
            }
        }
    }

    private fun step(h: Float) {
        for (f in flippers) {
            val target = if (f.pressed) f.up else f.rest
            val prev = f.angle
            val speed = if (f.pressed) FLIP_UP_SPEED else FLIP_DOWN_SPEED
            val d = target - f.angle
            val stepA = speed * h
            f.angle = if (abs(d) <= stepA) target else f.angle + stepA * sign(d)
            f.omega = (f.angle - prev) / h
        }
        if (gameOver) return
        if (ballInPlunger) {
            bx = LANE_X; by = PLUNGER_Y + charge * 45f; bvx = 0f; bvy = 0f
            return
        }

        bvy += GRAVITY * h
        val sp = hypot(bvx, bvy)
        if (sp > MAX_SPEED) { bvx *= MAX_SPEED / sp; bvy *= MAX_SPEED / sp }
        bx += bvx * h
        by += bvy * h

        for (w in walls) {
            val imp = collideCapsule(w.ax, w.ay, w.bx, w.by, 0f, 0f, w.e, null)
            if (imp > 0f && w.kick && imp > 120f) {
                // spinta dello slingshot lungo la normale
                bvx += lastNx * SLING_KICK
                bvy += lastNy * SLING_KICK
                slingFlash[w.owner - 10] = 1f
                addScore(10)
                hapticTick()
            }
        }
        for (f in flippers) {
            collideCapsule(f.px, f.py, f.tipX, f.tipY, f.radPivot, f.radTip, 0.25f, f)
        }
        for ((i, b) in bumpers.withIndex()) collideBumper(b, i)

        for ((i, s) in sensors.withIndex()) {
            val inside = hypot(bx - s.x, by - s.y) < s.r + BALL_R * 0.5f
            if (inside && !s.inside) onSensor(i)
            s.inside = inside
        }

        // Pallina tornata nella corsia di lancio
        if (bx > 890f && by > PLUNGER_Y - 10f && abs(bvy) < 60f) placeOnPlunger()

        if (by > 1820f + BALL_R || bx < 0f || bx > 1000f) drain()
    }

    private var lastNx = 0f
    private var lastNy = 0f

    /**
     * Collisione pallina / capsula (segmento con raggio variabile).
     * Restituisce la velocita' d'impatto (0 se nessun contatto).
     */
    private fun collideCapsule(
        ax: Float, ay: Float, bxx: Float, byy: Float,
        ra: Float, rb: Float, e: Float, f: Flipper?
    ): Float {
        val abx = bxx - ax
        val aby = byy - ay
        val len2 = abx * abx + aby * aby
        var t = if (len2 > 0f) ((bx - ax) * abx + (by - ay) * aby) / len2 else 0f
        t = t.coerceIn(0f, 1f)
        val px = ax + abx * t
        val py = ay + aby * t
        val rad = ra + (rb - ra) * t
        val dx = bx - px
        val dy = by - py
        val minD = BALL_R + rad
        val d2 = dx * dx + dy * dy
        if (d2 >= minD * minD || d2 < 1e-6f) return 0f
        val d = sqrt(d2)
        val nx = dx / d
        val ny = dy / d
        bx = px + nx * minD
        by = py + ny * minD
        lastNx = nx; lastNy = ny
        var svx = 0f
        var svy = 0f
        if (f != null) {
            val cx = px + nx * rad
            val cy = py + ny * rad
            svx = -f.omega * (cy - f.py)
            svy = f.omega * (cx - f.px)
        }
        var rvx = bvx - svx
        var rvy = bvy - svy
        val vn = rvx * nx + rvy * ny
        if (vn < 0f) {
            rvx -= (1f + e) * vn * nx
            rvy -= (1f + e) * vn * ny
            // attrito tangenziale leggero
            val tx = -ny
            val ty = nx
            val vt = rvx * tx + rvy * ty
            rvx -= vt * 0.01f * tx
            rvy -= vt * 0.01f * ty
            bvx = rvx + svx
            bvy = rvy + svy
            return -vn
        }
        return 0.001f
    }

    private fun collideBumper(b: Bumper, i: Int) {
        val dx = bx - b.x
        val dy = by - b.y
        val minD = b.r + BALL_R
        val d2 = dx * dx + dy * dy
        if (d2 >= minD * minD || d2 < 1e-6f) return
        val d = sqrt(d2)
        val nx = dx / d
        val ny = dy / d
        bx = b.x + nx * minD
        by = b.y + ny * minD
        val vn = bvx * nx + bvy * ny
        if (vn < BUMPER_KICK) {
            bvx += (BUMPER_KICK - vn) * nx
            bvy += (BUMPER_KICK - vn) * ny
        }
        b.flash = 1f
        addScore(100)
        bumperHits++
        hapticTick()
        if (!led.isBusy && (bumperHits % 4 == 0 || Random.nextFloat() < 0.25f)) {
            val idx = bumperColleague(i)
            val name = if (idx >= 0) backgrounds[idx].name else null
            randomPhrase(name)?.let { led.show(it.display()) }
        }
    }

    private fun onSensor(i: Int) {
        val s = sensors[i]
        addScore(250)
        if (!s.lit) {
            s.lit = true
            addScore(250)
            if (sensors.all { it.lit }) {
                addScore(5000)
                sensors.forEach { it.lit = false }
                led.show("Bonus 5.000!", urgent = true)
                randomPhrase(currentBackground()?.name)?.let { led.show(it.display()) }
                ballSave = max(ballSave, 4f)
            }
        }
    }

    private fun hapticTick() {
        post { performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
    }

    // ================================================================ input
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (gameOver) {
                    if (gameOverTime > 1.2f) startGame()
                    return true
                }
                if (ballInPlunger) { charging = true; charge = 0f }
            }
            MotionEvent.ACTION_UP -> {
                if (ballInPlunger && charging) launch()
            }
            MotionEvent.ACTION_CANCEL -> charging = false
        }
        var left = false
        var right = false
        val upIndex = if (ev.actionMasked == MotionEvent.ACTION_POINTER_UP || ev.actionMasked == MotionEvent.ACTION_UP) ev.actionIndex else -1
        if (ev.actionMasked != MotionEvent.ACTION_CANCEL) {
            for (p in 0 until ev.pointerCount) {
                if (p == upIndex) continue
                if (ev.getX(p) < width / 2f) left = true else right = true
            }
        }
        if (ballInPlunger || gameOver) { left = false; right = false }
        leftFlipper.pressed = left
        rightFlipper.pressed = right
        return true
    }

    private fun launch() {
        charging = false
        ballInPlunger = false
        bvx = 0f
        bvy = -(LAUNCH_MIN + (LAUNCH_MAX - LAUNCH_MIN) * charge)
        charge = 0f
        ballSave = 8f
        stillTime = 0f
    }

    // ============================================================== disegno
    private fun render(c: Canvas) {
        c.drawColor(Color.BLACK)
        led.draw(c, ledRect)

        c.save()
        c.translate(offX, offY)
        c.scale(scale, scale)
        c.clipRect(0f, 0f, 1000f, 1800f)

        drawBackground(c)
        drawSensors(c)
        drawSlings(c)
        drawWalls(c)
        drawBumpers(c)
        drawPlunger(c)
        drawFlippers(c)
        drawBall(c)
        drawInfo(c)

        c.restore()
    }

    private fun drawBackground(c: Canvas) {
        c.save()
        c.clipPath(tablePath)
        val b = bgBitmap
        if (b != null) {
            c.drawBitmap(b, bgMatrix, bgPaint)
            c.drawRect(0f, 0f, 1000f, 1800f, shade)
        } else {
            fill.shader = LinearGradient(0f, 0f, 0f, 1800f,
                intArrayOf(Color.rgb(40, 10, 70), Color.rgb(10, 20, 60), Color.rgb(0, 0, 0)), null, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, 1000f, 1800f, fill)
            fill.shader = null
            text.textSize = 120f
            text.color = Color.argb(60, 255, 255, 255)
            c.drawText("FLIPWORK", 465f, 1080f, text)
            text.textSize = 34f
            c.drawText("Aggiungi le foto dei colleghi", 465f, 1150f, text)
            c.drawText("dalle Impostazioni", 465f, 1195f, text)
        }
        c.restore()
    }

    private fun drawWalls(c: Canvas) {
        for (w in walls) {
            if (w.owner >= 10) continue
            c.drawLine(w.ax, w.ay, w.bx, w.by, wallGlow)
            c.drawLine(w.ax, w.ay, w.bx, w.by, wallPaint)
        }
    }

    private fun drawSlings(c: Canvas) {
        for (id in 0..1) {
            val s = walls.filter { it.owner == 10 + id }
            tmpPath.reset()
            tmpPath.moveTo(s[0].ax, s[0].ay)
            tmpPath.lineTo(s[1].ax, s[1].ay)
            tmpPath.lineTo(s[2].ax, s[2].ay)
            tmpPath.close()
            val f = slingFlash[id]
            fill.color = Color.argb((120 + 135 * f).toInt(), 255, 64, 129)
            c.drawPath(tmpPath, fill)
            stroke.strokeWidth = 7f
            stroke.color = if (f > 0f) Color.WHITE else Color.rgb(255, 128, 171)
            c.drawPath(tmpPath, stroke)
        }
    }

    private fun drawBumpers(c: Canvas) {
        for ((i, b) in bumpers.withIndex()) {
            val idx = bumperColleague(i)
            val grow = 1f + 0.08f * b.flash
            val r = b.r * grow
            // anello luminoso
            fill.color = Color.argb((90 + 165 * b.flash).toInt(), 255, 176, 0)
            c.drawCircle(b.x, b.y, r + 14f, fill)
            val sh = bumperShader(idx)
            if (sh != null) {
                val bmp = bumperBitmaps[idx]!!
                val s = (2 * r) / min(bmp.width, bmp.height)
                shaderMatrix.reset()
                shaderMatrix.postScale(s, s)
                shaderMatrix.postTranslate(b.x - bmp.width * s / 2f, b.y - bmp.height * s / 2f)
                sh.setLocalMatrix(shaderMatrix)
                fill.shader = sh
                fill.color = Color.WHITE
                c.drawCircle(b.x, b.y, r, fill)
                fill.shader = null
            } else {
                fill.color = Color.rgb(64, 196, 255)
                c.drawCircle(b.x, b.y, r, fill)
                text.textSize = 34f
                text.color = Color.rgb(10, 20, 60)
                c.drawText("100", b.x, b.y + 12f, text)
            }
            stroke.strokeWidth = 8f
            stroke.color = if (b.flash > 0f) Color.WHITE else Color.rgb(255, 176, 0)
            c.drawCircle(b.x, b.y, r, stroke)
            if (idx >= 0) {
                val name = backgrounds[idx].name
                if (name.isNotBlank()) {
                    text.textSize = 26f
                    text.color = Color.WHITE
                    c.drawText(name.take(14), b.x, b.y + r + 44f, text)
                }
            }
        }
    }

    private fun drawSensors(c: Canvas) {
        for (s in sensors) {
            fill.color = if (s.lit) Color.rgb(118, 255, 3) else Color.argb(110, 118, 255, 3)
            c.drawCircle(s.x, s.y, if (s.lit) 18f else 13f, fill)
            stroke.strokeWidth = 4f
            stroke.color = Color.argb(160, 255, 255, 255)
            c.drawCircle(s.x, s.y, s.r, stroke)
        }
    }

    private fun drawPlunger(c: Canvas) {
        val top = PLUNGER_Y + BALL_R + (if (ballInPlunger) charge * 45f else 0f)
        fill.color = Color.rgb(180, 180, 190)
        c.drawRect(LANE_X - 18f, top, LANE_X + 18f, top + 14f, fill)
        stroke.strokeWidth = 4f
        stroke.color = Color.rgb(150, 150, 160)
        tmpPath.reset()
        var y = top + 14f
        var left = true
        tmpPath.moveTo(LANE_X, y)
        while (y < 1730f) {
            y += 8f
            tmpPath.lineTo(if (left) LANE_X - 14f else LANE_X + 14f, y)
            left = !left
        }
        c.drawPath(tmpPath, stroke)
        if (ballInPlunger) {
            // indicatore di potenza
            fill.color = Color.argb(200, 255, (176 * (1 - charge)).toInt(), 0)
            c.drawRect(968f, 1730f - 300f * charge, 990f, 1730f, fill)
        }
    }

    private fun drawFlippers(c: Canvas) {
        for (f in flippers) {
            val cosA = cos(f.angle)
            val sinA = sin(f.angle)
            val nx = -sinA
            val ny = cosA
            flipPath.reset()
            flipPath.moveTo(f.px + nx * f.radPivot, f.py + ny * f.radPivot)
            flipPath.lineTo(f.tipX + nx * f.radTip, f.tipY + ny * f.radTip)
            flipPath.lineTo(f.tipX - nx * f.radTip, f.tipY - ny * f.radTip)
            flipPath.lineTo(f.px - nx * f.radPivot, f.py - ny * f.radPivot)
            flipPath.close()
            fill.color = Color.rgb(245, 245, 245)
            c.drawPath(flipPath, fill)
            c.drawCircle(f.px, f.py, f.radPivot, fill)
            c.drawCircle(f.tipX, f.tipY, f.radTip, fill)
            stroke.strokeWidth = 6f
            stroke.color = Color.rgb(255, 64, 129)
            c.drawPath(flipPath, stroke)
            fill.color = Color.rgb(255, 64, 129)
            c.drawCircle(f.px, f.py, 7f, fill)
        }
    }

    private fun drawBall(c: Canvas) {
        if (gameOver) return
        ballPaint.shader = RadialGradient(bx - 7f, by - 8f, BALL_R * 1.3f,
            intArrayOf(Color.WHITE, Color.rgb(170, 175, 185), Color.rgb(60, 62, 70)),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(bx, by, BALL_R, ballPaint)
    }

    private fun drawInfo(c: Canvas) {
        text.textSize = 30f
        text.color = Color.argb(200, 255, 255, 255)
        val balls = if (gameOver) "" else "Palline: " + "● ".repeat(ballsLeft).trim()
        c.drawText(balls, 465f, 1760f, text)
        if (ballSave > 0f && !ballInPlunger && !gameOver) {
            text.color = Color.rgb(118, 255, 3)
            c.drawText("BALL SAVE", 465f, 1700f, text)
        }
    }

    private fun rad(deg: Float) = (deg * PI / 180.0).toFloat()
    private fun sign(v: Float) = if (v < 0f) -1f else 1f

    companion object {
        const val BALL_R = 20f
        const val GRAVITY = 1750f
        const val MAX_SPEED = 4200f
        const val SUBSTEPS = 10
        const val FLIP_UP_SPEED = 22f
        const val FLIP_DOWN_SPEED = 13f
        const val BUMPER_KICK = 1150f
        const val SLING_KICK = 900f
        const val LAUNCH_MIN = 2000f
        const val LAUNCH_MAX = 3500f
        const val LANE_X = 925f
        const val PLUNGER_Y = 1690f
    }
}
