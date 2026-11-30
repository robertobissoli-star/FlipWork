package it.kappaman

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
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * KAPPAMAN: sparatutto a scorrimento orizzontale in stile cartone animato.
 * Kappaman vola da sinistra a destra e spara ai mostri a forma di K.
 * Unita' di misura: u = 1% dell'altezza dello schermo.
 */
class KappamanView(context: Context) : View(context) {

    private val store = Store(context)
    private val phrases = store.phrases()
    private val sfx = Sfx()
    private val fmt = NumberFormat.getIntegerInstance(Locale.ITALY)

    // ================================================================ modello
    private enum class Phase { INTRO, PLAYING, OVER, WIN }
    private enum class Kind { GRUNT, WAVER, SHOOTER, BOSS }
    private enum class Bonus { TRIPLE, SHIELD, HEART }

    private class Shot(var x: Float, var y: Float, val vx: Float, val vy: Float, val enemy: Boolean, val r: Float)

    private class Enemy(val kind: Kind, var x: Float, var y: Float, val size: Float, var hp: Int, val color: Int) {
        val maxHp = hp
        var baseY = y
        var t = 0f
        val phase = Random.nextFloat() * 6.28f
        var fireT = 1f
        var stayT = 0f
        var flash = 0f
    }

    private class PowerUp(var x: Float, val y: Float, val type: Bonus) {
        var t = 0f
    }

    private class Particle(
        var x: Float, var y: Float, var vx: Float, var vy: Float,
        var life: Float, val maxLife: Float, var rot: Float, val spin: Float,
        val size: Float, val color: Int, val smoke: Boolean
    )

    private class Pow(val x: Float, val y: Float, val text: String, val color: Int, val big: Boolean) {
        var t = 0f
    }

    private val shots = ArrayList<Shot>()
    private val enemies = ArrayList<Enemy>()
    private val bonuses = ArrayList<PowerUp>()
    private val particles = ArrayList<Particle>()
    private val pows = ArrayList<Pow>()

    // ================================================================= stato
    private var phase = Phase.INTRO
    private var phaseT = 0f
    private var time = 0f          // tempo totale (animazioni)
    private var elapsed = 0f       // tempo di gioco
    private var score = 0L
    private var lives = 3
    private var kills = 0
    private var level = 1
    private var spawnT = 1.5f
    private var bossT = BOSS_EVERY
    private var bossAlive = false
    private var bossesBeaten = 0
    private var fireT = 0f
    private var tripleT = 0f
    private var shieldT = 0f
    private var invulnT = 0f
    private var shake = 0f
    private var newRecord = false
    private var winTime = 0f
    private var winPending = false   // la vittoria scatta a fine aggiornamento (mai durante i cicli sulle liste)
    private var fireworkT = 0f
    private var bubble: String? = null
    private var bubbleT = 0f
    private var nextBubble = 6f
    private var lastPhrase: String? = null
    private var running = false
    private var lastFrameNs = 0L

    // Kappaman
    private var hx = 0f
    private var hy = 0f
    private var hvy = 0f
    private var targetX = 0f
    private var targetY = 0f
    private var touchId = -1
    private var touchX0 = 0f
    private var touchY0 = 0f
    private var heroX0 = 0f
    private var heroY0 = 0f

    // ================================================================ grafica
    private var u = 10f
    private var outline = 4f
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

    // sfondo: nuvole e due file di palazzi (parallasse)
    private val clouds = ArrayList<FloatArray>()      // x, y, raggio
    private val farCity = ArrayList<FloatArray>()     // x, larghezza, altezza
    private val nearCity = ArrayList<FloatArray>()
    private var farW = 1f
    private var nearW = 1f
    private var farOff = 0f
    private var nearOff = 0f

    init {
        isHapticFeedbackEnabled = true
        store.heroFaceFile()?.let { f ->
            faceBitmap = BitmapFactory.decodeFile(f.absolutePath)
            faceBitmap?.let { faceShader = BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        }
    }

    // ================================================================ partita
    private fun startGame() {
        phase = Phase.PLAYING
        phaseT = 0f
        elapsed = 0f; score = 0; lives = 3; kills = 0; level = 1
        spawnT = 1.2f; bossT = BOSS_EVERY; bossAlive = false; bossesBeaten = 0
        tripleT = 0f; shieldT = 0f; invulnT = 1.5f; newRecord = false; winPending = false
        shots.clear(); enemies.clear(); bonuses.clear(); pows.clear()
        hx = width * 0.2f; hy = height * 0.5f; targetX = hx; targetY = hy
        say(randomPhrase(), 2.5f)
        nextBubble = 18f
    }

    private fun endGame() {
        phase = Phase.OVER
        phaseT = 0f
        sfx.play(Sfx.Id.END)
        explode(hx, hy, Color.rgb(66, 165, 245), 26, "NOOO!")
        if (score > store.highScore) {
            store.highScore = score
            newRecord = true
        }
        bubble = null
    }

    /** 600.000 punti: la citta' e' salva. */
    private fun win() {
        phase = Phase.WIN
        phaseT = 0f
        winTime = elapsed
        for (e in enemies) explode(e.x, e.y, e.color, 10, "K.O.!")
        enemies.clear(); shots.clear(); bonuses.clear()
        sfx.play(Sfx.Id.WIN)
        shake = 1f
        newRecord = score > store.highScore
        if (newRecord) store.highScore = score
        store.wins = store.wins + 1
        val secs = winTime.toInt()
        if (store.bestWinSeconds == 0 || secs < store.bestWinSeconds) store.bestWinSeconds = secs
        say("Citta' salva! Missione compiuta!", 4f)
    }

    private fun firework(w: Float, h: Float) {
        val x = w * (0.45f + Random.nextFloat() * 0.5f)
        val y = h * (0.12f + Random.nextFloat() * 0.45f)
        val color = FIREWORK_COLORS.random()
        repeat(22) { i ->
            val a = i * 6.283f / 22f
            val s = width * (0.18f + Random.nextFloat() * 0.06f)
            particles += Particle(x, y, cos(a) * s, sin(a) * s - height * 0.1f, 1.1f, 1.1f,
                Random.nextFloat() * 360f, 300f, u * (1.2f + Random.nextFloat()), color, false)
        }
        if (Random.nextFloat() < 0.3f) pows += Pow(x, y, listOf("EVVIVA!", "SALVI!", "GRANDE!").random(), color, false)
        sfx.play(Sfx.Id.BOOM)
    }

    private fun randomPhrase(): String? {
        if (phrases.isEmpty()) return null
        val pool = if (phrases.size > 1) phrases.filter { it != lastPhrase } else phrases
        return pool.random().also { lastPhrase = it }
    }

    private fun say(text: String?, seconds: Float) {
        if (text.isNullOrBlank()) return
        bubble = text
        bubbleT = seconds
    }

    // ================================================================= ciclo
    fun resume() {
        running = true
        lastFrameNs = 0L
        postInvalidateOnAnimation()
    }

    fun pause() {
        running = false
        touchId = -1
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
        skyShader = LinearGradient(0f, 0f, 0f, h.toFloat(),
            intArrayOf(Color.rgb(66, 165, 245), Color.rgb(144, 202, 249), Color.rgb(255, 224, 178)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        val rnd = Random(11)
        clouds.clear()
        repeat(6) { clouds += floatArrayOf(rnd.nextFloat() * w, h * (0.08f + rnd.nextFloat() * 0.4f), u * (4f + rnd.nextFloat() * 5f)) }
        farCity.clear(); nearCity.clear()
        var x = 0f
        while (x < w * 1.6f) {
            val bw = u * (8f + rnd.nextFloat() * 10f)
            farCity += floatArrayOf(x, bw, h * (0.18f + rnd.nextFloat() * 0.22f)); x += bw + u * 1.5f
        }
        farW = x
        x = 0f
        while (x < w * 1.6f) {
            val bw = u * (12f + rnd.nextFloat() * 14f)
            nearCity += floatArrayOf(x, bw, h * (0.1f + rnd.nextFloat() * 0.16f)); x += bw + u * 3f
        }
        nearW = x
        if (hx == 0f) { hx = w * 0.22f; hy = h * 0.5f; targetX = hx; targetY = hy }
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
        shake = max(0f, shake - dt * 2.5f)
        val w = width.toFloat()
        val h = height.toFloat()
        val scroll = if (phase == Phase.PLAYING) 1f + level * 0.08f else 0.6f
        farOff = (farOff + w * 0.05f * scroll * dt) % farW
        nearOff = (nearOff + w * 0.13f * scroll * dt) % nearW
        for (c in clouds) {
            c[0] -= w * 0.03f * scroll * dt
            if (c[0] < -c[2] * 3f) { c[0] = w + c[2] * 3f; c[1] = h * (0.08f + Random.nextFloat() * 0.4f) }
        }
        if (bubbleT > 0f) { bubbleT -= dt; if (bubbleT <= 0f) bubble = null }

        // movimento di Kappaman (insegue il dito in modo morbido)
        if (phase != Phase.OVER) {
            if (phase == Phase.INTRO) { targetX = w * 0.3f; targetY = h * 0.55f + sin(time * 2f) * u * 6f }
            if (phase == Phase.WIN) { targetX = w * 0.25f + cos(time * 1.3f) * w * 0.12f; targetY = h * 0.55f + sin(time * 2.6f) * h * 0.18f }
            val oldY = hy
            hx += (targetX - hx) * min(1f, dt * 12f)
            hy += (targetY - hy) * min(1f, dt * 12f)
            hvy = (hy - oldY) / max(dt, 0.001f)
        }

        if (phase == Phase.PLAYING) {
            updatePlaying(dt, w, h)
            if (winPending && phase == Phase.PLAYING) win()
            winPending = false
        }
        if (phase == Phase.WIN) {
            fireworkT -= dt
            if (fireworkT <= 0f) { firework(w, h); fireworkT = 0.35f + Random.nextFloat() * 0.4f }
        }
        updateEffects(dt)
    }

    private fun updatePlaying(dt: Float, w: Float, h: Float) {
        elapsed += dt
        level = 1 + (elapsed / 30f).toInt()
        if (tripleT > 0f) tripleT -= dt
        if (shieldT > 0f) shieldT -= dt
        if (invulnT > 0f) invulnT -= dt

        // fuoco automatico dal pugno di Kappaman
        fireT -= dt
        if (fireT <= 0f) {
            fireT = FIRE_EVERY
            val (fx, fy) = fistPos()
            val sp = w * 1.25f
            shots += Shot(fx, fy, sp, 0f, false, u * 1.1f)
            if (tripleT > 0f) {
                shots += Shot(fx, fy, sp * 0.97f, -sp * 0.18f, false, u * 1.1f)
                shots += Shot(fx, fy, sp * 0.97f, sp * 0.18f, false, u * 1.1f)
            }
            sfx.play(Sfx.Id.SHOOT)
        }

        // comparsa dei mostri
        if (!bossAlive) bossT -= dt
        if (bossT <= 0f && !bossAlive) spawnBoss(w, h)
        spawnT -= dt
        if (spawnT <= 0f) {
            spawnEnemy(w, h)
            val base = max(0.45f, 1.3f - level * 0.12f)
            spawnT = base * (if (bossAlive) 2.2f else 1f) * (0.7f + Random.nextFloat() * 0.6f)
        }

        // frasi di Kappaman durante il volo
        nextBubble -= dt
        if (nextBubble <= 0f) { say(randomPhrase(), 2.5f); nextBubble = 15f + Random.nextFloat() * 10f }

        // proiettili
        val sIt = shots.iterator()
        while (sIt.hasNext()) {
            val s = sIt.next()
            s.x += s.vx * dt
            s.y += s.vy * dt
            if (s.x < -u * 5 || s.x > w + u * 5 || s.y < -u * 5 || s.y > h + u * 5) sIt.remove()
        }

        // mostri
        val eIt = enemies.iterator()
        while (eIt.hasNext()) {
            val e = eIt.next()
            e.t += dt
            e.flash = max(0f, e.flash - dt * 6f)
            val speed = w * (0.16f + level * 0.015f)
            when (e.kind) {
                Kind.GRUNT -> { e.x -= speed * dt; e.y = e.baseY + sin(e.t * 2.5f + e.phase) * u * 2f }
                Kind.WAVER -> { e.x -= speed * 0.9f * dt; e.y = e.baseY + sin(e.t * 2.6f + e.phase) * u * 16f }
                Kind.SHOOTER -> {
                    if (e.x > w * 0.74f && e.stayT == 0f) e.x -= speed * dt
                    else {
                        e.stayT += dt
                        if (e.stayT > 4.5f) e.x -= speed * 1.6f * dt
                        else {
                            e.y += (hy - e.y) * min(1f, dt * 0.8f)
                            e.fireT -= dt
                            if (e.fireT <= 0f) { e.fireT = 1.3f; enemyFire(e, 1, 0f) }
                        }
                    }
                }
                Kind.BOSS -> {
                    if (e.x > w * 0.8f) e.x -= w * 0.12f * dt
                    e.y = h * 0.5f + sin(e.t * 0.9f) * h * 0.28f
                    e.fireT -= dt
                    if (e.fireT <= 0f) {
                        e.fireT = max(0.9f, 1.8f - level * 0.1f)
                        enemyFire(e, 5, 0.22f)
                    }
                }
            }
            if (e.x < -e.size * 2f) {
                eIt.remove()
                if (e.kind == Kind.BOSS) bossAlive = false
            }
        }

        // colpi di Kappaman sui mostri
        val sIt2 = shots.iterator()
        while (sIt2.hasNext()) {
            val s = sIt2.next()
            if (s.enemy) continue
            val e = enemies.firstOrNull { hypot(it.x - s.x, it.y - s.y) < it.size * 0.85f + s.r } ?: continue
            sIt2.remove()
            e.hp--
            e.flash = 1f
            spark(s.x, s.y)
            if (e.hp <= 0) killEnemy(e)
        }

        // collisioni con Kappaman
        val (bx, by) = bodyCenter()
        val heroR = u * 6.5f
        val sIt3 = shots.iterator()
        while (sIt3.hasNext()) {
            val s = sIt3.next()
            if (!s.enemy) continue
            if (hypot(s.x - bx, s.y - by) < heroR + s.r) { sIt3.remove(); hurt() }
        }
        for (e in enemies.toList()) {
            if (hypot(e.x - bx, e.y - by) < heroR + e.size * 0.7f) {
                hurt()
                if (e.kind != Kind.BOSS) { enemies.remove(e); explode(e.x, e.y, e.color, 10, "POW!") }
            }
        }

        // bonus
        val bIt = bonuses.iterator()
        while (bIt.hasNext()) {
            val b = bIt.next()
            b.t += dt
            b.x -= w * 0.12f * dt
            if (b.x < -u * 10) { bIt.remove(); continue }
            if (hypot(b.x - bx, b.y + sin(b.t * 3f) * u * 2f - by) < heroR + u * 4f) {
                bIt.remove()
                collect(b.type)
            }
        }
    }

    private fun spawnEnemy(w: Float, h: Float) {
        val r = Random.nextFloat()
        val kind = when {
            level >= 2 && r < 0.18f -> Kind.SHOOTER
            r < 0.45f -> Kind.WAVER
            else -> Kind.GRUNT
        }
        val y = h * (0.15f + Random.nextFloat() * 0.7f)
        val e = when (kind) {
            Kind.GRUNT -> Enemy(kind, w + u * 10, y, u * 6.5f, 1, Color.rgb(102, 187, 106))
            Kind.WAVER -> Enemy(kind, w + u * 10, y, u * 7f, 2, Color.rgb(171, 71, 188))
            Kind.SHOOTER -> Enemy(kind, w + u * 10, y, u * 8.5f, 4, Color.rgb(255, 152, 0))
            Kind.BOSS -> return
        }
        e.baseY = e.y
        enemies += e
    }

    private fun spawnBoss(w: Float, h: Float) {
        val e = Enemy(Kind.BOSS, w + u * 30, h * 0.5f, u * 20f, 30 + 15 * bossesBeaten, Color.rgb(229, 57, 53))
        e.fireT = 2f
        enemies += e
        bossAlive = true
        sfx.play(Sfx.Id.BOSS)
        pows += Pow(w * 0.5f, h * 0.3f, "ARRIVA IL RE K!", Color.rgb(255, 82, 82), true)
        say("Finalmente un avversario serio!", 2.5f)
    }

    private fun enemyFire(e: Enemy, count: Int, spread: Float) {
        val base = atan2(hy - e.y, hx - e.x)
        val sp = width * 0.42f
        for (i in 0 until count) {
            val a = base + (i - (count - 1) / 2f) * spread
            shots += Shot(e.x - e.size * 0.5f, e.y, cos(a) * sp, sin(a) * sp, true, u * 1.6f)
        }
    }

    private fun killEnemy(e: Enemy) {
        enemies.remove(e)
        kills++
        val pts = when (e.kind) { Kind.GRUNT -> 100; Kind.WAVER -> 200; Kind.SHOOTER -> 400; Kind.BOSS -> 5000 }
        score += pts.toLong() * level
        if (e.kind == Kind.BOSS) {
            bossAlive = false
            bossesBeaten++
            bossT = BOSS_EVERY
            explode(e.x, e.y, e.color, 50, "K.O.!!!")
            bonuses += PowerUp(e.x, e.y, Bonus.HEART)
            say(randomPhrase() ?: "K.O.!", 3f)
            shake = 1.5f
        } else {
            explode(e.x, e.y, e.color, 14, POW_WORDS.random())
            if (Random.nextFloat() < 0.12f) bonuses += PowerUp(e.x, e.y, Bonus.values().random())
            pows += Pow(e.x, e.y + e.size, "+${pts * level}", Color.rgb(118, 255, 3), false)
        }
        sfx.play(Sfx.Id.BOOM)
        if (phase == Phase.PLAYING && score >= WIN_SCORE) winPending = true
    }

    private fun hurt() {
        if (invulnT > 0f) return
        if (shieldT > 0f) { shieldT = 0f; invulnT = 1f; sfx.play(Sfx.Id.BOOM); return }
        lives--
        invulnT = 2f
        shake = 1.2f
        sfx.play(Sfx.Id.HURT)
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        if (lives <= 0) endGame() else say(listOf("Ahia!", "Mi hanno preso!", "Solo un graffio!").random(), 1.5f)
    }

    private fun collect(b: Bonus) {
        sfx.play(Sfx.Id.POWER)
        when (b) {
            Bonus.TRIPLE -> { tripleT = 10f; pows += Pow(hx, hy - u * 12, "TRIPLO RAGGIO!", Color.rgb(255, 214, 0), false) }
            Bonus.SHIELD -> { shieldT = 12f; pows += Pow(hx, hy - u * 12, "SCUDO!", Color.rgb(79, 195, 247), false) }
            Bonus.HEART -> { lives = min(5, lives + 1); pows += Pow(hx, hy - u * 12, "+1 VITA!", Color.rgb(255, 82, 82), false) }
        }
    }

    private fun updateEffects(dt: Float) {
        val it = particles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.life -= dt
            if (p.life <= 0f) { it.remove(); continue }
            if (!p.smoke) p.vy += height * 1.2f * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.rot += p.spin * dt
        }
        pows.forEach { it.t += dt }
        pows.removeAll { it.t > (if (it.big) 1.6f else 0.8f) }
    }

    private fun explode(x: Float, y: Float, color: Int, n: Int, word: String) {
        repeat(n) {
            val a = Random.nextFloat() * 6.283f
            val s = (0.3f + Random.nextFloat()) * width * 0.35f
            particles += Particle(x, y, cos(a) * s, sin(a) * s - height * 0.3f, 0.7f, 0.7f,
                Random.nextFloat() * 360f, (Random.nextFloat() - 0.5f) * 800f,
                u * (1.4f + Random.nextFloat() * 1.6f), if (Random.nextBoolean()) color else Color.rgb(255, 214, 0), false)
        }
        repeat(n / 2) {
            val a = Random.nextFloat() * 6.283f
            val s = Random.nextFloat() * u * 20f
            particles += Particle(x, y, cos(a) * s, sin(a) * s, 0.6f, 0.6f, 0f, 0f,
                u * (2.5f + Random.nextFloat() * 3f), Color.rgb(238, 238, 238), true)
        }
        pows += Pow(x, y - u * 6, word, Color.WHITE, false)
    }

    private fun spark(x: Float, y: Float) {
        repeat(3) {
            val a = Random.nextFloat() * 6.283f
            val s = width * 0.15f
            particles += Particle(x, y, cos(a) * s, sin(a) * s, 0.25f, 0.25f, 0f, 400f, u * 1f, Color.WHITE, false)
        }
    }

    // ============================================================ geometria
    /** Scala di Kappaman. */
    private val hs: Float get() = u * 6.5f

    private fun fistPos(): Pair<Float, Float> = Pair(hx + hs * 1.55f, hy - hs * 0.02f)
    private fun bodyCenter(): Pair<Float, Float> = Pair(hx - hs * 0.2f, hy - hs * 0.2f)

    // ================================================================ input
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                when (phase) {
                    Phase.INTRO -> { if (phaseT > 0.5f) startGame(); return true }
                    Phase.OVER -> { if (phaseT > 1.5f) { phase = Phase.INTRO; phaseT = 0f }; return true }
                    Phase.WIN -> { if (phaseT > 2.5f) { phase = Phase.INTRO; phaseT = 0f }; return true }
                    Phase.PLAYING -> beginDrag(ev, 0)
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> if (touchId == -1) beginDrag(ev, ev.actionIndex)
            MotionEvent.ACTION_MOVE -> {
                val i = ev.findPointerIndex(touchId)
                if (i >= 0 && phase == Phase.PLAYING) {
                    targetX = (heroX0 + (ev.getX(i) - touchX0) * DRAG_GAIN).coerceIn(width * 0.08f, width * 0.7f)
                    targetY = (heroY0 + (ev.getY(i) - touchY0) * DRAG_GAIN).coerceIn(height * 0.1f, height * 0.92f)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> touchId = -1
            MotionEvent.ACTION_POINTER_UP -> if (ev.getPointerId(ev.actionIndex) == touchId) touchId = -1
        }
        return true
    }

    private fun beginDrag(ev: MotionEvent, index: Int) {
        touchId = ev.getPointerId(index)
        touchX0 = ev.getX(index)
        touchY0 = ev.getY(index)
        heroX0 = targetX
        heroY0 = targetY
    }

    // ============================================================== disegno
    private fun render(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        c.save()
        if (shake > 0f) c.translate((Random.nextFloat() - 0.5f) * shake * u * 2f, (Random.nextFloat() - 0.5f) * shake * u * 2f)
        drawBackground(c, w, h)
        for (b in bonuses) drawBonus(c, b)
        for (e in enemies) drawMonsterK(c, e)
        for (s in shots) drawShot(c, s)
        if (phase != Phase.OVER) {
            val blink = invulnT > 0f && phase == Phase.PLAYING && ((invulnT * 10).toInt() % 2 == 0)
            if (!blink) drawHero(c)
        }
        drawParticles(c)
        drawPows(c)
        bubble?.let { if (phase != Phase.OVER) drawBubble(c, it) }
        c.restore()
        when (phase) {
            Phase.INTRO -> drawIntro(c, w, h)
            Phase.PLAYING -> drawHud(c, w)
            Phase.OVER -> drawGameOver(c, w, h)
            Phase.WIN -> drawWin(c, w, h)
        }
    }

    private fun drawBackground(c: Canvas, w: Float, h: Float) {
        fill.shader = skyShader
        c.drawRect(-u * 5, -u * 5, w + u * 5, h + u * 5, fill)
        fill.shader = null
        // sole
        fill.color = Color.rgb(255, 235, 59)
        c.drawCircle(w * 0.82f, h * 0.2f, u * 9f, fill)
        c.drawCircle(w * 0.82f, h * 0.2f, u * 9f, ink)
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
        drawCity(c, farCity, farOff, farW, h, Color.rgb(121, 134, 203), Color.rgb(255, 241, 118), 0.55f)
        drawCity(c, nearCity, nearOff, nearW, h, Color.rgb(57, 73, 171), Color.rgb(255, 213, 79), 1f)
    }

    private fun drawCity(c: Canvas, list: List<FloatArray>, off: Float, total: Float, h: Float, body: Int, win: Int, lit: Float) {
        val w = width.toFloat()
        for (rep in 0..1) {
            for (b in list) {
                val x = b[0] - off + rep * total
                if (x > w || x + b[1] < 0) continue
                val top = h - b[2]
                fill.color = body
                c.drawRect(x, top, x + b[1], h + u, fill)
                c.drawRect(x, top, x + b[1], h + u, ink)
                // finestre
                fill.color = win
                val ws = u * 1.6f
                var wy = top + u * 2f
                var row = 0
                while (wy < h - u * 2f) {
                    var wx = x + u * 1.5f
                    var col = 0
                    while (wx < x + b[1] - u * 2.5f) {
                        if (((b[0].toInt() / 7 + row * 3 + col * 5) % 4) != 0 || lit >= 1f) {
                            if (((row + col + b[0].toInt()) % 3) != 0) c.drawRect(wx, wy, wx + ws, wy + ws * 1.3f, fill)
                        }
                        wx += ws * 2.2f; col++
                    }
                    wy += ws * 2.6f; row++
                }
            }
        }
    }

    /** Kappaman in volo orizzontale, verso destra. */
    private fun drawHero(c: Canvas) {
        val s = hs
        c.save()
        c.translate(hx, hy)
        c.rotate((hvy / (u * 8f)).coerceIn(-14f, 14f))
        val wave = sin(time * 14f)
        val wave2 = sin(time * 14f + 1.5f)

        // mantello rosso che sventola
        path.reset()
        path.moveTo(-s * 0.1f, -s * 0.5f)
        path.cubicTo(-s * 1.0f, -s * (0.9f + 0.15f * wave), -s * 1.9f, -s * (0.2f + 0.25f * wave), -s * 2.9f, -s * (0.55f + 0.3f * wave2))
        path.lineTo(-s * 2.6f, s * (0.25f + 0.3f * wave))
        path.cubicTo(-s * 1.8f, s * (0.35f + 0.2f * wave2), -s * 1.0f, s * 0.1f, -s * 0.3f, s * 0.2f)
        path.close()
        fill.color = Color.rgb(229, 57, 53)
        c.drawPath(path, fill)
        c.drawPath(path, ink)

        // gambe con stivali
        for (k in 0..1) {
            val y0 = -s * 0.1f + k * s * 0.32f
            val lx = -s * 2.0f + k * s * 0.15f
            fill.color = Color.rgb(30, 136, 229)
            c.drawRoundRect(lx, y0, -s * 0.7f, y0 + s * 0.3f, s * 0.15f, s * 0.15f, fill)
            c.drawRoundRect(lx, y0, -s * 0.7f, y0 + s * 0.3f, s * 0.15f, s * 0.15f, ink)
            fill.color = Color.rgb(198, 40, 40)
            c.drawRoundRect(lx - s * 0.12f, y0 - s * 0.03f, lx + s * 0.4f, y0 + s * 0.33f, s * 0.15f, s * 0.15f, fill)
            c.drawRoundRect(lx - s * 0.12f, y0 - s * 0.03f, lx + s * 0.4f, y0 + s * 0.33f, s * 0.15f, s * 0.15f, ink)
        }

        // busto
        fill.color = Color.rgb(30, 136, 229)
        c.drawRoundRect(-s * 1.05f, -s * 0.5f, s * 0.45f, s * 0.42f, s * 0.4f, s * 0.4f, fill)
        c.drawRoundRect(-s * 1.05f, -s * 0.5f, s * 0.45f, s * 0.42f, s * 0.4f, s * 0.4f, ink)
        // cintura gialla
        fill.color = Color.rgb(255, 214, 0)
        c.drawRect(-s * 0.95f, -s * 0.47f, -s * 0.78f, s * 0.39f, fill)
        c.drawRect(-s * 0.95f, -s * 0.47f, -s * 0.78f, s * 0.39f, ink)
        // stemma K sul petto
        fill.color = Color.rgb(255, 214, 0)
        c.drawCircle(-s * 0.28f, -s * 0.03f, s * 0.33f, fill)
        c.drawCircle(-s * 0.28f, -s * 0.03f, s * 0.33f, ink)
        txt.textSize = s * 0.5f
        txt.color = Color.rgb(229, 57, 53)
        c.drawText("K", -s * 0.28f, s * 0.15f, txt)

        // braccio teso con pugno (da qui partono i raggi)
        fill.color = Color.rgb(30, 136, 229)
        c.drawRoundRect(s * 0.1f, -s * 0.16f, s * 1.35f, s * 0.12f, s * 0.14f, s * 0.14f, fill)
        c.drawRoundRect(s * 0.1f, -s * 0.16f, s * 1.35f, s * 0.12f, s * 0.14f, s * 0.14f, ink)
        fill.color = Color.rgb(198, 40, 40)
        c.drawCircle(s * 1.45f, -s * 0.02f, s * 0.21f, fill)
        c.drawCircle(s * 1.45f, -s * 0.02f, s * 0.21f, ink)

        // testa con il volto
        val headX = s * 0.6f
        val headY = -s * 0.85f
        val r = s * 0.62f
        drawFace(c, headX, headY, r)
        c.restore()

        if (shieldT > 0f && phase == Phase.PLAYING) {
            val (bx, by) = bodyCenter()
            fill.color = Color.argb(70, 79, 195, 247)
            c.drawCircle(bx, by, u * 13f, fill)
            line.color = Color.argb(200, 129, 212, 250)
            line.strokeWidth = outline
            c.drawCircle(bx, by, u * 13f + sin(time * 8f) * u * 0.6f, line)
        }
    }

    private fun drawFace(c: Canvas, x: Float, y: Float, r: Float) {
        val bmp = faceBitmap
        val sh = faceShader
        if (bmp != null && sh != null) {
            val k = (2f * r) / min(bmp.width, bmp.height)
            shaderM.reset()
            shaderM.postScale(k, k)
            shaderM.postTranslate(x - bmp.width * k / 2f, y - bmp.height * k / 2f)
            sh.setLocalMatrix(shaderM)
            fill.shader = sh
            fill.color = Color.WHITE
            c.drawCircle(x, y, r, fill)
            fill.shader = null
        } else {
            // volto cartoon predefinito con mascherina
            fill.color = Color.rgb(255, 204, 170)
            c.drawCircle(x, y, r, fill)
            fill.color = Color.rgb(93, 64, 55)
            c.drawArc(x - r, y - r, x + r, y + r * 0.2f, 180f, 180f, true, fill)
            fill.color = Color.rgb(229, 57, 53)
            c.drawRoundRect(x - r * 0.75f, y - r * 0.15f, x + r * 0.85f, y + r * 0.22f, r * 0.15f, r * 0.15f, fill)
            fill.color = Color.WHITE
            c.drawCircle(x - r * 0.05f, y + r * 0.03f, r * 0.13f, fill)
            c.drawCircle(x + r * 0.5f, y + r * 0.03f, r * 0.13f, fill)
            fill.color = INK
            c.drawCircle(x + r * 0.02f, y + r * 0.03f, r * 0.06f, fill)
            c.drawCircle(x + r * 0.57f, y + r * 0.03f, r * 0.06f, fill)
            c.drawArc(x - r * 0.05f, y + r * 0.3f, x + r * 0.55f, y + r * 0.65f, 10f, 160f, false, ink)
        }
        val old = ink.strokeWidth
        ink.strokeWidth = outline * 1.3f
        c.drawCircle(x, y, r, ink)
        ink.strokeWidth = old
    }

    /** Mostro a forma di K: lettera spessa con un occhio, bocca dentata e braccia che si agitano. */
    private fun drawMonsterK(c: Canvas, e: Enemy) {
        val s = e.size
        c.save()
        c.translate(e.x, e.y)
        if (e.kind != Kind.BOSS) c.rotate(sin(e.t * 4f + e.phase) * 6f)
        val wig = sin(e.t * 9f + e.phase) * 0.12f
        val th = s * 0.42f
        // segmenti della K
        val segs = arrayOf(
            floatArrayOf(-s * 0.3f, -s * 0.85f, -s * 0.3f, s * 0.85f),
            floatArrayOf(-s * 0.22f, s * 0.05f, s * 0.55f, -s * (0.85f + wig)),
            floatArrayOf(-s * 0.12f, -s * 0.05f, s * 0.55f, s * (0.85f - wig))
        )
        // contorno nero, poi colore
        line.color = INK
        line.strokeWidth = th + outline * 2f
        for (sg in segs) c.drawLine(sg[0], sg[1], sg[2], sg[3], line)
        line.color = if (e.flash > 0f) Color.WHITE else e.color
        line.strokeWidth = th
        for (sg in segs) c.drawLine(sg[0], sg[1], sg[2], sg[3], line)
        // riflesso
        line.color = Color.argb(90, 255, 255, 255)
        line.strokeWidth = th * 0.25f
        c.drawLine(-s * 0.38f, -s * 0.7f, -s * 0.38f, s * 0.2f, line)

        // occhio (guarda Kappaman)
        val ex = -s * 0.3f
        val ey = -s * 0.42f
        val er = s * 0.2f
        fill.color = Color.WHITE
        c.drawCircle(ex, ey, er, fill)
        c.drawCircle(ex, ey, er, ink)
        val look = atan2(hy - e.y, hx - e.x)
        fill.color = INK
        c.drawCircle(ex + cos(look) * er * 0.45f, ey + sin(look) * er * 0.45f, er * 0.45f, fill)
        // sopracciglio arrabbiato
        line.color = INK
        line.strokeWidth = outline * 1.4f
        c.drawLine(ex - er * 1.2f, ey - er * 1.5f, ex + er * 1.1f, ey - er * 0.9f, line)
        // bocca con denti
        val my = s * 0.35f
        fill.color = Color.rgb(60, 10, 20)
        c.drawOval(ex - s * 0.16f, my - s * 0.12f, ex + s * 0.16f, my + s * 0.14f, fill)
        fill.color = Color.WHITE
        path.reset()
        path.moveTo(ex - s * 0.13f, my - s * 0.08f)
        path.lineTo(ex - s * 0.07f, my + s * 0.02f)
        path.lineTo(ex - s * 0.01f, my - s * 0.08f)
        path.lineTo(ex + s * 0.05f, my + s * 0.02f)
        path.lineTo(ex + s * 0.12f, my - s * 0.08f)
        path.close()
        c.drawPath(path, fill)
        c.drawOval(ex - s * 0.16f, my - s * 0.12f, ex + s * 0.16f, my + s * 0.14f, ink)

        if (e.kind == Kind.BOSS) {
            // corona del Re K
            fill.color = Color.rgb(255, 214, 0)
            path.reset()
            val cy = -s * 1.05f
            path.moveTo(-s * 0.6f, cy)
            path.lineTo(-s * 0.6f, cy - s * 0.35f)
            path.lineTo(-s * 0.4f, cy - s * 0.15f)
            path.lineTo(-s * 0.3f, cy - s * 0.45f)
            path.lineTo(-s * 0.2f, cy - s * 0.15f)
            path.lineTo(0f, cy - s * 0.35f)
            path.lineTo(0f, cy)
            path.close()
            c.drawPath(path, fill)
            c.drawPath(path, ink)
        }
        c.restore()

        if (e.maxHp > 1) {
            // barra energia
            val bw = if (e.kind == Kind.BOSS) s * 1.6f else s * 1.2f
            val bh = if (e.kind == Kind.BOSS) u * 1.8f else u * 1f
            val top = e.y - s * (if (e.kind == Kind.BOSS) 1.65f else 1.15f)
            fill.color = Color.rgb(66, 66, 66)
            c.drawRect(e.x - bw / 2, top, e.x + bw / 2, top + bh, fill)
            fill.color = Color.rgb(118, 255, 3)
            c.drawRect(e.x - bw / 2, top, e.x - bw / 2 + bw * e.hp / e.maxHp, top + bh, fill)
            c.drawRect(e.x - bw / 2, top, e.x + bw / 2, top + bh, ink)
        }
    }

    private fun drawShot(c: Canvas, s: Shot) {
        if (s.enemy) {
            fill.color = Color.rgb(213, 0, 249)
            c.drawCircle(s.x, s.y, s.r, fill)
            c.drawCircle(s.x, s.y, s.r, ink)
            txt.textSize = s.r * 1.4f
            txt.color = Color.WHITE
            c.drawText("k", s.x, s.y + s.r * 0.45f, txt)
        } else {
            val len = u * 4f
            val ang = atan2(s.vy, s.vx)
            val dx = cos(ang) * len
            val dy = sin(ang) * len
            line.color = INK
            line.strokeWidth = s.r * 2f + outline * 1.6f
            c.drawLine(s.x - dx, s.y - dy, s.x, s.y, line)
            line.color = Color.rgb(255, 214, 0)
            line.strokeWidth = s.r * 2f
            c.drawLine(s.x - dx, s.y - dy, s.x, s.y, line)
            line.color = Color.WHITE
            line.strokeWidth = s.r * 0.8f
            c.drawLine(s.x - dx * 0.8f, s.y - dy * 0.8f, s.x, s.y, line)
        }
    }

    private fun drawBonus(c: Canvas, b: PowerUp) {
        val y = b.y + sin(b.t * 3f) * u * 2f
        val r = u * 4f
        fill.color = when (b.type) {
            Bonus.TRIPLE -> Color.rgb(255, 214, 0)
            Bonus.SHIELD -> Color.rgb(79, 195, 247)
            Bonus.HEART -> Color.rgb(255, 82, 82)
        }
        c.drawCircle(b.x, y, r, fill)
        c.drawCircle(b.x, y, r, ink)
        when (b.type) {
            Bonus.HEART -> drawHeart(c, b.x, y + r * 0.1f, r * 0.55f, Color.WHITE)
            Bonus.TRIPLE -> outlinedText(c, "x3", b.x, y + r * 0.35f, r, Color.WHITE)
            Bonus.SHIELD -> outlinedText(c, "S", b.x, y + r * 0.35f, r, Color.WHITE)
        }
    }

    private fun drawHeart(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        path.reset()
        path.moveTo(x, y + r)
        path.cubicTo(x - r * 1.6f, y - r * 0.1f, x - r * 0.7f, y - r * 1.3f, x, y - r * 0.45f)
        path.cubicTo(x + r * 0.7f, y - r * 1.3f, x + r * 1.6f, y - r * 0.1f, x, y + r)
        path.close()
        fill.color = color
        c.drawPath(path, fill)
        c.drawPath(path, ink)
    }

    private fun drawParticles(c: Canvas) {
        for (p in particles) {
            val a = (p.life / p.maxLife).coerceIn(0f, 1f)
            if (p.smoke) {
                fill.color = Color.argb((180 * a).toInt(), 238, 238, 238)
                c.drawCircle(p.x, p.y, p.size * (1.6f - a), fill)
            } else {
                drawStar(c, p.x, p.y, p.size * (0.5f + 0.5f * a), p.rot, p.color)
            }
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
        ink.strokeWidth = outline * 0.6f
        c.drawPath(path, ink)
        ink.strokeWidth = old
    }

    private fun drawPows(c: Canvas) {
        for (p in pows) {
            val life = if (p.big) 1.6f else 0.8f
            val k = (p.t / 0.12f).coerceAtMost(1f)
            val scale = easeOutBack(k)
            val alpha = if (p.t > life - 0.25f) ((life - p.t) / 0.25f).coerceIn(0f, 1f) else 1f
            val size = u * (if (p.big) 9f else if (p.text.startsWith("+")) 4f else 6f) * scale
            val y = p.y - p.t * u * 6f
            if (!p.text.startsWith("+") && !p.big) {
                path.reset()
                val n = 12
                for (i in 0 until n * 2) {
                    val rr = if (i % 2 == 0) size * 1.4f else size * 0.9f
                    val a = i * PI.toFloat() / n
                    val px = p.x + cos(a) * rr * 1.4f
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

    private fun drawBubble(c: Canvas, text: String) {
        val lines = wrapText(text, u * 38f, u * 4.2f, 3)
        txt.textSize = u * 4.2f
        val lh = txt.textSize * 1.2f
        val bw = lines.maxOf { txt.measureText(it) } + u * 5f
        val bh = lh * lines.size + u * 3f
        val headX = hx + hs * 0.6f
        val headY = hy - hs * 0.85f
        var left = headX + u * 2f
        var top = headY - hs * 0.6f - bh - u * 3f
        left = left.coerceIn(u, width - bw - u)
        top = top.coerceIn(u, height - bh - u)
        val r = RectF(left, top, left + bw, top + bh)
        path.reset()
        val tx = (headX + u * 4f).coerceIn(r.left + u * 3f, r.right - u * 3f)
        path.moveTo(tx - u * 2f, r.bottom - outline)
        path.lineTo(headX + u * 1f, headY - hs * 0.5f)
        path.lineTo(tx + u * 2f, r.bottom - outline)
        path.close()
        fill.color = Color.WHITE
        c.drawRoundRect(r, u * 3f, u * 3f, fill)
        c.drawRoundRect(r, u * 3f, u * 3f, ink)
        c.drawPath(path, fill)
        c.drawPath(path, ink)
        fill.color = Color.WHITE
        c.drawRect(tx - u * 1.9f, r.bottom - outline * 2.2f, tx + u * 1.9f, r.bottom - outline * 0.2f, fill)
        txt.color = INK
        for ((i, l) in lines.withIndex()) c.drawText(l, r.centerX(), r.top + u * 1.5f + lh * (i + 0.8f), txt)
    }

    private fun drawHud(c: Canvas, w: Float) {
        for (i in 0 until lives) drawHeart(c, u * 5f + i * u * 6.5f, u * 6f, u * 2.4f, Color.rgb(255, 82, 82))
        outlinedText(c, fmt.format(score), w / 2f, u * 9f, u * 7f, Color.rgb(255, 214, 0))
        // barra dell'obiettivo: 600.000 punti
        val gl = w / 2f - u * 22f
        val gr = w / 2f + u * 22f
        val gt = u * 11.5f
        val gb = u * 14f
        val frac = (score.toFloat() / WIN_SCORE).coerceIn(0f, 1f)
        fill.color = Color.WHITE
        c.drawRoundRect(gl, gt, gr, gb, u, u, fill)
        fill.color = Color.rgb(229, 57, 53)
        if (frac > 0f) c.drawRoundRect(gl, gt, gl + (gr - gl) * frac, gb, u, u, fill)
        c.drawRoundRect(gl, gt, gr, gb, u, u, ink)
        outlinedText(c, "Obiettivo ${fmt.format(WIN_SCORE)}", w / 2f, gb + u * 4f, u * 3f, Color.WHITE)
        txt.textAlign = Paint.Align.RIGHT
        txtInk.textAlign = Paint.Align.RIGHT
        outlinedText(c, "LIVELLO $level", w - u * 3f, u * 8f, u * 4.5f, Color.WHITE)
        txt.textAlign = Paint.Align.CENTER
        txtInk.textAlign = Paint.Align.CENTER
        var y = u * 14f
        if (tripleT > 0f) { powerBar(c, "x3", tripleT / 10f, y, Color.rgb(255, 214, 0)); y += u * 6f }
        if (shieldT > 0f) { powerBar(c, "S", shieldT / 12f, y, Color.rgb(79, 195, 247)) }
    }

    private fun powerBar(c: Canvas, label: String, frac: Float, y: Float, color: Int) {
        txt.textAlign = Paint.Align.LEFT
        txtInk.textAlign = Paint.Align.LEFT
        outlinedText(c, label, u * 3f, y + u * 1.6f, u * 4f, color)
        txt.textAlign = Paint.Align.CENTER
        txtInk.textAlign = Paint.Align.CENTER
        val left = u * 10f
        val right = left + u * 20f
        fill.color = Color.WHITE
        c.drawRoundRect(left, y - u, right, y + u * 1.5f, u, u, fill)
        fill.color = color
        c.drawRoundRect(left, y - u, left + (right - left) * frac.coerceIn(0f, 1f), y + u * 1.5f, u, u, fill)
        c.drawRoundRect(left, y - u, right, y + u * 1.5f, u, u, ink)
    }

    private fun drawIntro(c: Canvas, w: Float, h: Float) {
        val px = w * 0.42f
        val r = RectF(px, h * 0.08f, w * 0.97f, h * 0.92f)
        fill.color = Color.argb(225, 26, 35, 126)
        c.drawRoundRect(r, u * 5f, u * 5f, fill)
        ink.strokeWidth = outline * 1.5f
        c.drawRoundRect(r, u * 5f, u * 5f, ink)
        ink.strokeWidth = outline
        val cx = r.centerX()
        val pulse = 1f + 0.04f * sin(time * 4f)
        HeroTitle.draw(c, "KAPPAMAN", cx, r.top + u * 19f, r.width() * 0.88f)
        val story = listOf(
            "Una nube d'inchiostro ha colpito la citta':",
            "le lettere K hanno preso vita",
            "e vogliono cancellare tutto!",
            "Solo un eroe puo' fermarle..."
        )
        for ((i, l) in story.withIndex()) outlinedText(c, l, cx, r.top + u * (32f + i * 5.5f), u * 4f, Color.WHITE)
        outlinedText(c, "Salva la citta': arriva a ${fmt.format(WIN_SCORE)} punti!", cx, r.top + u * 57f, u * 4.2f, Color.rgb(255, 214, 0))
        outlinedText(c, "Trascina il dito per volare: Kappaman spara da solo.", cx, r.top + u * 63f, u * 3.2f, Color.rgb(179, 229, 252))
        val wins = store.wins
        val rec = "Record: ${fmt.format(store.highScore)}" + if (wins > 0) "   Vittorie: $wins" else ""
        outlinedText(c, rec, cx, r.top + u * 69f, u * 3.6f, Color.rgb(118, 255, 3))
        if (phaseT > 0.5f) outlinedText(c, "Tocca per iniziare", cx, r.bottom - u * 5f, u * 6f * pulse, Color.WHITE)
    }

    private fun drawGameOver(c: Canvas, w: Float, h: Float) {
        val r = RectF(w * 0.2f, h * 0.12f, w * 0.8f, h * 0.88f)
        fill.color = Color.argb(225, 26, 35, 126)
        c.drawRoundRect(r, u * 5f, u * 5f, fill)
        ink.strokeWidth = outline * 1.5f
        c.drawRoundRect(r, u * 5f, u * 5f, ink)
        ink.strokeWidth = outline
        val cx = r.centerX()
        outlinedText(c, "GAME OVER", cx, r.top + u * 15f, u * 12f, Color.rgb(255, 82, 82))
        outlinedText(c, "${fmt.format(score)} punti", cx, r.top + u * 30f, u * 9f, Color.rgb(255, 214, 0))
        outlinedText(c, "Mostri K sconfitti: $kills   Re K battuti: $bossesBeaten", cx, r.top + u * 41f, u * 4.2f, Color.WHITE)
        outlinedText(c, "Livello raggiunto: $level", cx, r.top + u * 48f, u * 4.2f, Color.WHITE)
        if (newRecord) outlinedText(c, "NUOVO RECORD!", cx, r.top + u * 59f, u * 7f, Color.rgb(118, 255, 3))
        if (phaseT > 1.5f) outlinedText(c, "Tocca per continuare", cx, r.bottom - u * 5f, u * 5.5f, Color.WHITE)
    }

    private fun drawWin(c: Canvas, w: Float, h: Float) {
        val r = RectF(w * 0.42f, h * 0.08f, w * 0.97f, h * 0.92f)
        fill.color = Color.argb(215, 26, 35, 126)
        c.drawRoundRect(r, u * 5f, u * 5f, fill)
        ink.strokeWidth = outline * 1.5f
        c.drawRoundRect(r, u * 5f, u * 5f, ink)
        ink.strokeWidth = outline
        val cx = r.centerX()
        val pulse = 1f + 0.06f * sin(time * 5f)
        HeroTitle.draw(c, "HAI VINTO!", cx, r.top + u * 19f, r.width() * 0.85f * pulse)
        outlinedText(c, "La citta' e' salva grazie a Kappaman!", cx, r.top + u * 33f, u * 4.3f, Color.WHITE)
        outlinedText(c, "${fmt.format(score)} punti", cx, r.top + u * 44f, u * 8f, Color.rgb(255, 214, 0))
        val t = winTime.toInt()
        outlinedText(c, "Tempo: ${t / 60}:${"%02d".format(t % 60)}   Mostri K: $kills   Re K: $bossesBeaten", cx, r.top + u * 53f, u * 3.6f, Color.WHITE)
        val best = store.bestWinSeconds
        if (best > 0) outlinedText(c, "Miglior tempo: ${best / 60}:${"%02d".format(best % 60)}   Vittorie: ${store.wins}",
            cx, r.top + u * 60f, u * 3.6f, Color.rgb(118, 255, 3))
        if (newRecord) outlinedText(c, "NUOVO RECORD!", cx, r.top + u * 69f, u * 5.5f, Color.rgb(118, 255, 3))
        if (phaseT > 2.5f) outlinedText(c, "Tocca per continuare", cx, r.bottom - u * 4f, u * 5f, Color.WHITE)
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

    // ============================================================== utilita'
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

    private fun easeOutBack(t: Float): Float {
        val c1 = 1.70158f
        val c3 = c1 + 1f
        val x = t - 1f
        return 1f + c3 * x * x * x + c1 * x * x
    }

    companion object {
        const val FIRE_EVERY = 0.2f
        const val BOSS_EVERY = 45f
        const val DRAG_GAIN = 1.3f
        const val WIN_SCORE = 600_000L
        val FIREWORK_COLORS = intArrayOf(
            Color.rgb(255, 214, 0), Color.rgb(255, 82, 82), Color.rgb(118, 255, 3),
            Color.rgb(79, 195, 247), Color.rgb(234, 128, 252), Color.WHITE
        )
        val INK = Color.rgb(25, 20, 30)
        val POW_WORDS = listOf("KABOOM!", "ZAP!", "POW!", "SBAM!", "K.O.!", "CRASH!")
    }
}
