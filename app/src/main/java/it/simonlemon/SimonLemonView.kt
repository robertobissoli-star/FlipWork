package it.simonlemon

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.LightingColorFilter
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
    private val music = Music()
    private val musicOn = store.music

    // ================================================================ modello
    private enum class Phase { READY, COUNTDOWN, PLAYING, EXPLODING, OVER }
    private enum class LState { FLY, GROUND }
    /** Cosa sta facendo Simon. */
    private enum class SState { IDLE, WALK, PICK, EAT, HOME }
    private enum class Pose { FRONT, THROW, VICTORY, RUN, PICKUP }

    private class Lemon(var x: Float, var y: Float, var vx: Float, var vy: Float) {
        var state = LState.FLY
        var rot = Random.nextFloat() * 360f
        val spin = (Random.nextFloat() - 0.5f) * 900f
        var touchedRim = false
        var landed = false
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
    private var celebrateT = 0f      // posa di festa dopo un canestro
    private var eatPoseT = 0f        // dopo il morso Simon guarda lo schermo
    private var burpDelay = -1f      // attesa prima del rutto
    private var burpT = 99f          // tempo dal rutto/peto (sobbalzo)
    private var gasCount = 0         // alterna rutto (pari) e peto (dispari)
    private var armT = 99f           // animazione del braccio dopo il lancio
    private var explodeT = 0f
    private var simonGone = false
    private var bubble: String? = null
    private var bubbleT = 0f
    private var lastPhrase: String? = null

    // movimento di Simon (raccolta dei limoni caduti)
    private var sx = 0f              // posizione attuale di Simon
    private var sState = SState.IDLE
    private var sT = 0f
    private var facing = 1f          // 1 = verso destra, -1 = verso sinistra
    private var targetLemon: Lemon? = null
    private var walkSpeed = 0f
    private var stepDist = 0f        // distanza percorsa (scandisce i passi)
    private var curSpeed = 0f        // velocita' effettiva (con la frenata)
    private var lastStep = -1
    private var busyMsgT = 0f
    // pose con dissolvenza
    private var pose = Pose.FRONT
    private var prevPose = Pose.FRONT
    private var poseBlend = 1f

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
    private val sprites = Sprites(context.resources)
    private val spritePaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val sourFilter = LightingColorFilter(0xFFB8FFB0.toInt(), 0)
    private val redFilter = LightingColorFilter(0xFFFF9A9A.toInt(), 0x00300000)
    private val dst = RectF()
    private val spriteM = Matrix()
    private val clouds = ArrayList<FloatArray>()
    private var bgBitmap: Bitmap? = null

    init {
        isHapticFeedbackEnabled = true
    }

    // ================================================================ misure
    private val lr: Float get() = u * 3.4f          // raggio del limone
    private val bw: Float get() = u * 17f           // larghezza della bocca del cesto
    private val bh: Float get() = u * 11f           // altezza del cesto
    private val homeX: Float get() = width * 0.12f  // posto di lancio di Simon
    private val charH: Float get() = u * 36f        // altezza di Simon in piedi
    private val k: Float get() = charH / sprites.front.height   // scala comune degli sprite
    private val fatX: Float get() = 1f + 0.3f * fat
    private val swell: Float get() = if (phase == Phase.EXPLODING) 1f + min(1f, explodeT / EXPLODE_DELAY) * 0.9f else 1f
    private val headX: Float get() = sx
    private val headY: Float get() = groundY - charH * 0.82f
    private val headR: Float get() = charH * 0.1f

    /** Punto da cui parte il limone. */
    private fun handPos(): Pair<Float, Float> =
        Pair(sx + sprites.front.width * k * 0.55f * fatX, groundY - charH * 0.7f)

    private fun mouthPos(): Pair<Float, Float> = Pair(sx, groundY - charH * 0.74f)

    // ================================================================ partita
    private fun startCountdown() {
        phase = Phase.COUNTDOWN
        phaseT = 0f
        lastTick = -1
        baskets = 0; eaten = 0; thrown = 0; swishes = 0
        exploded = false; newRecord = false; simonGone = false
        fat = 0f; fatV = 0f; chompT = 0f; explodeT = 0f
        eatPoseT = 0f; burpDelay = -1f; burpT = 99f; gasCount = 0
        resetSimon()
        elapsed = 0f
        lemons.clear(); pows.clear()
        placeBasket(first = true)
        bx = bxTarget; by = byTarget; bxBase = bxTarget
        bubble = null
    }

    private fun resetSimon() {
        sx = homeX; sState = SState.IDLE; sT = 0f; facing = 1f; targetLemon = null
        walkSpeed = 0f; curSpeed = 0f; pose = Pose.FRONT; prevPose = Pose.FRONT; poseBlend = 1f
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
        music.setPlaying(false)
    }

    fun release() {
        sfx.release()
        music.release()
        bgBitmap?.recycle()
        bgBitmap = null
        sprites.recycle()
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
        repeat(4) { clouds += floatArrayOf(rnd.nextFloat() * w, h * (0.05f + rnd.nextFloat() * 0.13f), u * (3.5f + rnd.nextFloat() * 3f)) }
        if (bx == 0f) { placeBasket(first = true); bx = bxTarget; by = byTarget }
        if (sx == 0f || sState == SState.IDLE) sx = homeX
        if (w > 0 && h > 0) buildBackground(w, h)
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
        if (celebrateT > 0f) celebrateT -= dt
        if (eatPoseT > 0f) eatPoseT -= dt
        burpT += dt
        if (burpDelay > 0f) {
            burpDelay -= dt
            if (burpDelay <= 0f) burp()
        }
        // musica: suona prima e durante la partita, si ferma all'esplosione e a fine partita
        music.setPlaying(musicOn && running && (phase == Phase.READY || phase == Phase.COUNTDOWN || phase == Phase.PLAYING))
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
        if (busyMsgT > 0f) busyMsgT -= dt
        if (phase == Phase.PLAYING) updateSimon(dt)
        updatePose(dt)
        updateEffects(dt)
    }

    // ================================================================ Simon
    /** Limone a terra piu' vicino a Simon. */
    private fun nextGroundLemon(): Lemon? =
        lemons.filter { it.state == LState.GROUND }.minByOrNull { kotlin.math.abs(it.x - sx) }

    private fun goTo(l: Lemon) {
        targetLemon = l
        sState = SState.WALK
        sT = 0f
        aiming = false
    }

    /** Muove Simon verso x con accelerazione e frenata morbide. Restituisce true all'arrivo. */
    private fun moveToward(x: Float, dt: Float): Boolean {
        val d = x - sx
        if (kotlin.math.abs(d) < u * 0.8f) { sx = x; walkSpeed = 0f; curSpeed = 0f; return true }
        facing = if (d > 0f) 1f else -1f
        walkSpeed = min(WALK_SPEED * u, walkSpeed + WALK_ACCEL * u * dt)
        val v = min(walkSpeed, kotlin.math.abs(d) * 6f)
        curSpeed = v
        sx += facing * v * dt
        // i passi seguono la distanza percorsa: i piedi non scivolano
        stepDist += v * dt
        val step = (stepDist / strideLen).toInt()
        if (step != lastStep) {
            lastStep = step
            if (step % 2 == 0) footstep()
        }
        return false
    }

    private fun updateSimon(dt: Float) {
        sT += dt
        val reach = sprites.pickup.width * k * 0.38f * fatX
        when (sState) {
            SState.IDLE -> nextGroundLemon()?.let { goTo(it) }
            SState.WALK -> {
                val l = targetLemon
                if (l == null || l !in lemons) { sState = SState.HOME; return }
                val dir = if (l.x >= sx) 1f else -1f
                val stand = (l.x - dir * reach).coerceIn(u * 4f, width - u * 4f)
                if (moveToward(stand, dt) && l.state == LState.GROUND) {
                    facing = dir
                    sState = SState.PICK
                    sT = 0f
                }
            }
            SState.PICK -> {
                if (sT >= 0.3f) targetLemon?.let { lemons.remove(it); targetLemon = null }
                if (sT >= 0.5f) {
                    sState = SState.EAT
                    sT = 0f
                    onEat()
                }
            }
            SState.EAT -> {
                if (sT >= 1.6f) {
                    val n = nextGroundLemon()
                    if (n != null) goTo(n) else { sState = SState.HOME; sT = 0f }
                }
            }
            SState.HOME -> {
                nextGroundLemon()?.let { goTo(it); return }
                if (moveToward(homeX, dt)) { sState = SState.IDLE; facing = 1f }
            }
        }
    }

    /** Lunghezza di mezzo passo (un fotogramma del ciclo di corsa). */
    private val strideLen: Float get() = charH * 0.34f

    /** Piede a terra: rumore del passo e sbuffo di polvere dietro il tallone. */
    private fun footstep() {
        sfx.play(Sfx.Id.STEP)
        val fx = sx - facing * sprites.run.width * k * 0.3f
        repeat(3) {
            particles += Particle(fx, groundY - u * 0.5f,
                -facing * u * (6f + Random.nextFloat() * 8f), -u * (3f + Random.nextFloat() * 5f),
                0.45f, 0.45f, u * (0.9f + Random.nextFloat() * 0.8f), Color.rgb(215, 204, 170), 3)
        }
    }

    private fun targetPose(): Pose = when {
        sState == SState.WALK || (sState == SState.HOME && kotlin.math.abs(sx - homeX) > u) -> Pose.RUN
        sState == SState.PICK -> Pose.PICKUP
        eatPoseT > 0f -> Pose.FRONT
        celebrateT > 0f && phase == Phase.PLAYING -> Pose.VICTORY
        armT < 0.35f -> Pose.THROW
        else -> Pose.FRONT
    }

    /** Cambio di posa in dissolvenza (POSE_FADE secondi). */
    private fun updatePose(dt: Float) {
        val tp = targetPose()
        if (tp != pose) { prevPose = pose; pose = tp; poseBlend = 0f }
        poseBlend = min(1f, poseBlend + dt / POSE_FADE)
    }

    // ================================================================ limoni
    private fun stepLemons(h: Float) {
        val g = u * 180f
        val it = lemons.iterator()
        val restY = groundY - lr * 0.8f
        while (it.hasNext()) {
            val l = it.next()
            if (l.state == LState.GROUND) {
                // il limone rotola e si ferma
                l.vx *= max(0f, 1f - 2.5f * h)
                l.x = (l.x + l.vx * h).coerceIn(lr, width - lr)
                l.y = restY
                l.rot += l.vx * h * 57.3f / lr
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
            // bordi dello schermo: il limone rimbalza e ricade nel prato
            if (l.x > width - lr) { l.x = width - lr; l.vx = -kotlin.math.abs(l.vx) * 0.3f }
            if (l.x < lr) { l.x = lr; l.vx = kotlin.math.abs(l.vx) * 0.3f }
            // a terra: rimbalza, poi resta li' e Simon va a raccoglierlo
            if (l.y >= restY && l.vy > 0f) {
                l.y = restY
                if (!l.landed) {
                    l.landed = true
                    pows += Pow(l.x, restY - u * 6f, "FUORI!", Color.rgb(255, 82, 82), false)
                }
                if (l.vy > u * 25f) { l.vy = -l.vy * 0.35f; l.vx *= 0.7f }
                else { l.vy = 0f; l.state = LState.GROUND }
            }
        }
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
        celebrateT = 0.6f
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
            // Simon si gira verso lo schermo e, dopo un attimo, fa un rutto
            eatPoseT = 1.6f
            burpDelay = 0.55f
        }
    }

    /** Dopo il limone: rutto e peto si alternano. */
    private fun burp() {
        if (simonGone || phase == Phase.EXPLODING) return
        burpT = 0f
        shake = max(shake, 0.4f)
        if (gasCount % 2 == 0) {
            sfx.play(Sfx.Id.BURP)
            val (mx, my) = mouthPos()
            pows += Pow(mx + u * 12f, my - u * 3f, "BUUURP!", Color.rgb(205, 220, 57), false)
            // nuvoletta verde che esce dalla bocca
            repeat(9) {
                val a = -0.9f + Random.nextFloat() * 1.8f
                val s = u * (8f + Random.nextFloat() * 14f)
                particles += Particle(mx, my, kotlin.math.cos(a) * s + u * 6f, kotlin.math.sin(a) * s - u * 6f,
                    1.2f, 1.2f, u * (1.5f + Random.nextFloat() * 1.5f), Color.rgb(197, 225, 165), 3)
            }
        } else {
            sfx.play(Sfx.Id.FART)
            // nuvoletta verdastra che esce dal fondoschiena, verso sinistra e verso il basso
            val fx = sx - sprites.front.width * k * fatX * 0.18f
            val fy = groundY - charH * 0.42f
            pows += Pow(fx - u * 14f, fy - u * 2f, "PRRRT!", Color.rgb(174, 213, 129), false)
            repeat(12) {
                val a = PI.toFloat() * (0.85f + Random.nextFloat() * 0.45f)   // da sinistra-alto a sinistra-basso
                val s = u * (8f + Random.nextFloat() * 16f)
                particles += Particle(fx, fy, kotlin.math.cos(a) * s, kotlin.math.sin(a) * s + u * 3f,
                    1.5f, 1.5f, u * (1.8f + Random.nextFloat() * 2f), Color.rgb(190, 205, 120), 3)
            }
        }
        gasCount++
        bubble = if (eaten == MAX_EATEN) "Ancora uno e scoppio!" else randomPhrase()
        bubbleT = 2.2f
    }

    private fun boom() {
        simonGone = true
        exploded = true
        shake = 2f
        sfx.play(Sfx.Id.EXPLODE)
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        val cy = groundY - charH * 0.5f
        juice(sx, cy, 60, true)
        repeat(6) {
            val a = Random.nextFloat() * 6.283f
            particles += Particle(sx + cos(a) * u * 12f, cy + sin(a) * u * 12f, cos(a) * u * 30f, sin(a) * u * 30f - u * 30f,
                0.9f, 0.9f, u * (6f + Random.nextFloat() * 6f), Color.WHITE, 2)
        }
        pows += Pow(sx + u * 20f, cy - u * 15f, "SPLASH!!!", Color.rgb(255, 235, 59), true)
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
            if (p.kind == 3) { p.vx *= 1f - 1.5f * dt; p.vy *= 1f - 1.5f * dt; p.vy -= u * 3f * dt }
            else p.vy += u * 160f * dt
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
                Phase.OVER -> { if (phaseT > 1.5f) { phase = Phase.READY; phaseT = 0f; simonGone = false; fat = 0f; eaten = 0; resetSimon(); lemons.clear() } }
                Phase.PLAYING -> {
                    if (sState == SState.IDLE) { aiming = true; aimX0 = ev.x; aimY0 = ev.y; aimX = ev.x; aimY = ev.y }
                    else if (busyMsgT <= 0f) {
                        busyMsgT = 1.2f
                        pows += Pow(sx, groundY - charH * 1.1f, "Un attimo!", Color.WHITE, false)
                    }
                }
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
        if (sState != SState.IDLE) return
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
        for (l in lemons) drawLemon(c, l.x, l.y, lr, l.rot)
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
        // limoneto disegnato una sola volta (vedi buildBackground)
        bgBitmap?.let { c.drawBitmap(it, 0f, 0f, null) } ?: run {
            fill.color = Color.rgb(179, 229, 252)
            c.drawRect(0f, 0f, w, h, fill)
        }
        // nuvole in movimento, sopra le chiome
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
    }

    /** Sfondo statico: cielo, sole, due file di alberi di limoni, prato. */
    private fun buildBackground(w: Int, h: Int) {
        bgBitmap?.recycle()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val wf = w.toFloat()
        val hf = h.toFloat()
        fill.shader = skyShader
        c.drawRect(0f, 0f, wf, groundY + u, fill)
        fill.shader = null
        // sole
        fill.color = Color.rgb(255, 241, 118)
        c.drawCircle(wf * 0.5f, hf * 0.13f, u * 11f, fill)
        fill.color = Color.rgb(255, 235, 59)
        c.drawCircle(wf * 0.5f, hf * 0.13f, u * 8f, fill)
        c.drawCircle(wf * 0.5f, hf * 0.13f, u * 8f, ink)

        val rnd = Random(21)
        // fila lontana: alberi piccoli, poi foschia
        var x = -wf * 0.03f
        while (x < wf * 1.05f) {
            drawLemonTree(c, x + rnd.nextFloat() * u * 4f, groundY - u * 1.5f, hf * (0.25f + rnd.nextFloat() * 0.07f), true, rnd)
            x += wf * (0.075f + rnd.nextFloat() * 0.03f)
        }
        fill.color = Color.argb(80, 255, 255, 235)
        c.drawRect(0f, groundY - hf * 0.42f, wf, groundY, fill)
        // fila vicina: alberi grandi distanziati
        for (fx in floatArrayOf(-0.02f, 0.3f, 0.6f, 0.97f)) {
            drawLemonTree(c, wf * fx + (rnd.nextFloat() - 0.5f) * u * 6f, groundY + u * 0.5f, hf * (0.46f + rnd.nextFloat() * 0.06f), false, rnd)
        }
        // prato con ciuffi e foglie cadute
        fill.color = Color.rgb(124, 179, 66)
        c.drawRect(0f, groundY, wf, hf, fill)
        c.drawLine(0f, groundY, wf, groundY, ink)
        fill.color = Color.rgb(104, 159, 56)
        var gx = 0f
        while (gx < wf) {
            c.drawCircle(gx, groundY + u * 6f + (gx.toInt() % 7) * u * 0.6f, u * 1.2f, fill)
            gx += u * 9f
        }
        fill.color = Color.rgb(85, 139, 47)
        repeat(30) {
            val lx = rnd.nextFloat() * wf
            val ly = groundY + u * 2f + rnd.nextFloat() * (hf - groundY - u * 3f)
            c.drawOval(lx - u * 1.2f, ly - u * 0.5f, lx + u * 1.2f, ly + u * 0.5f, fill)
        }
        bgBitmap = bmp
    }

    /** Albero di limoni: tronco ricurvo, chioma tonda con contorno unico, limoni del mockup. */
    private fun drawLemonTree(c: Canvas, x: Float, ground: Float, s: Float, far: Boolean, rnd: Random) {
        val o = outline * (if (far) 0.6f else 1f)
        ink.strokeWidth = o
        // tronco
        path.reset()
        path.moveTo(x - s * 0.06f, ground)
        path.cubicTo(x - s * 0.08f, ground - s * 0.2f, x + s * 0.03f, ground - s * 0.32f, x - s * 0.015f, ground - s * 0.52f)
        path.lineTo(x + s * 0.045f, ground - s * 0.52f)
        path.cubicTo(x + s * 0.08f, ground - s * 0.32f, x + s * 0.0f, ground - s * 0.2f, x + s * 0.06f, ground)
        path.close()
        fill.color = if (far) Color.rgb(161, 136, 127) else Color.rgb(121, 85, 72)
        c.drawPath(path, fill)
        c.drawPath(path, ink)
        // chioma: cerchi neri leggermente piu' grandi, poi cerchi verdi (contorno unico)
        val cy = ground - s * 0.68f
        val blobs = arrayOf(
            floatArrayOf(0f, 0f, 0.3f), floatArrayOf(-0.27f, 0.06f, 0.21f), floatArrayOf(0.27f, 0.05f, 0.21f),
            floatArrayOf(-0.14f, -0.19f, 0.2f), floatArrayOf(0.15f, -0.18f, 0.2f), floatArrayOf(0f, 0.15f, 0.22f)
        )
        fill.color = INK
        for (b in blobs) c.drawCircle(x + b[0] * s, cy + b[1] * s, b[2] * s + o, fill)
        fill.color = if (far) Color.rgb(102, 160, 90) else Color.rgb(46, 125, 50)
        for (b in blobs) c.drawCircle(x + b[0] * s, cy + b[1] * s, b[2] * s, fill)
        // luce in alto a sinistra
        fill.color = if (far) Color.rgb(130, 185, 110) else Color.rgb(76, 175, 80)
        for (b in blobs) c.drawCircle(x + b[0] * s - b[2] * s * 0.2f, cy + b[1] * s - b[2] * s * 0.25f, b[2] * s * 0.7f, fill)
        // foglioline chiare
        fill.color = if (far) Color.rgb(160, 205, 140) else Color.rgb(129, 199, 132)
        repeat(if (far) 6 else 14) {
            val a = rnd.nextFloat() * 6.283f
            val r = rnd.nextFloat() * s * 0.3f
            val lx = x + kotlin.math.cos(a) * r
            val ly = cy + kotlin.math.sin(a) * r * 0.8f
            c.drawOval(lx - s * 0.025f, ly - s * 0.012f, lx + s * 0.025f, ly + s * 0.012f, fill)
        }
        // limoni appesi
        val n = if (far) 5 else 9
        repeat(n) {
            val a = rnd.nextFloat() * 6.283f
            val r = (0.25f + 0.75f * rnd.nextFloat()) * s * 0.3f
            drawBitmapAt(c, sprites.lemon, x + kotlin.math.cos(a) * r, cy + s * 0.05f + kotlin.math.sin(a) * r * 0.75f,
                s * (if (far) 0.075f else 0.085f), rnd.nextFloat() * 60f - 30f, if (far) 210 else 255)
        }
        ink.strokeWidth = outline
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
            drawLemon(c, bx + ox, rimY + lr * 0.3f - (if (i % 2 == 0) 0f else lr * 0.5f), lr * 0.9f, i * 37f)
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

    /** Disegna uno sprite con la base centrata in (cx, bottom). */
    private fun drawSprite(c: Canvas, b: Bitmap, cx: Float, bottom: Float, scaleX: Float, scaleY: Float) {
        val w = b.width * k * scaleX
        val h = b.height * k * scaleY
        dst.set(cx - w / 2f, bottom - h, cx + w / 2f, bottom)
        c.drawBitmap(b, null, dst, spritePaint)
    }

    /** Disegna una bitmap centrata in (x, y), lato maggiore = size, ruotata di rot gradi. */
    private fun drawBitmapAt(c: Canvas, b: Bitmap, x: Float, y: Float, size: Float, rot: Float, alpha: Int = 255) {
        val s = size / max(b.width, b.height)
        spriteM.reset()
        spriteM.postTranslate(-b.width / 2f, -b.height / 2f)
        spriteM.postScale(s, s)
        spriteM.postRotate(rot)
        spriteM.postTranslate(x, y)
        spritePaint.alpha = alpha
        c.drawBitmap(b, spriteM, spritePaint)
        spritePaint.alpha = 255
    }

    /** Limone del mockup, raggio r. */
    private fun drawLemon(c: Canvas, x: Float, y: Float, r: Float, rot: Float, alpha: Int = 255) =
        drawBitmapAt(c, sprites.lemon, x, y, r * 2.4f, rot, alpha)

    private fun drawSimon(c: Canvas) {
        if (simonGone) {
            // Simon a terra, stordito, tra il fumo
            drawSprite(c, sprites.death, sx + u * 8f, groundY + u * 1.5f, 1f, 1f)
            fill.color = Color.argb(120, 220, 220, 220)
            c.drawCircle(sx - u * 2f, groundY - u * 8f - (time % 1f) * u * 8f, u * 3f, fill)
            c.drawCircle(sx + u * 14f, groundY - u * 10f - ((time + 0.5f) % 1f) * u * 8f, u * 3.5f, fill)
            return
        }
        val sour = (chompT / 0.7f).coerceIn(0f, 1f)
        val exploding = phase == Phase.EXPLODING
        spritePaint.colorFilter = when {
            exploding && ((explodeT * 10).toInt() % 2 == 0) -> redFilter
            sour > 0f -> sourFilter
            else -> null
        }
        c.save()
        if (exploding) {
            val j = explodeT / EXPLODE_DELAY * u * 1.5f
            c.translate((Random.nextFloat() - 0.5f) * j, (Random.nextFloat() - 0.5f) * j)
        } else if (sour > 0f) {
            c.translate(sin(time * 60f) * u * 0.6f * sour, 0f)
        }
        val sw = swell
        if (exploding) {
            val sy = 1f + (sw - 1f) * 0.45f
            drawSprite(c, sprites.front, sx, groundY, fatX * sw, sy)
            drawBelly(c, fatX * sw, sy, fat + (sw - 1f) * 3f)
        } else if (poseBlend < 1f) {
            drawPoseFaded(c, prevPose, 1f - poseBlend)
            drawPoseFaded(c, pose, poseBlend)
        } else {
            drawPose(c, pose)
        }
        spritePaint.colorFilter = null
        c.restore()
        if (aiming && phase == Phase.PLAYING) {
            val (hx, hy) = handPos()
            drawLemon(c, hx, hy, lr, 0f)
        }
        // gocce di sudore
        if (sour > 0f || eaten >= MAX_EATEN) {
            fill.color = Color.rgb(129, 212, 250)
            val dy = (time * 2f % 1f) * u * 4f
            val x = sx + charH * 0.12f * fatX
            c.drawCircle(x, headY - u * 2f + dy, u * 1f, fill)
            c.drawCircle(x, headY - u * 2f + dy, u * 1f, ink)
        }
    }

    /** Disegna una posa con trasparenza (dissolvenza tra pose). */
    private fun drawPoseFaded(c: Canvas, p: Pose, alpha: Float) {
        if (alpha <= 0.01f) return
        dst.set(sx - charH * 1.3f, groundY - charH * 1.4f, sx + charH * 1.3f, groundY + u * 3f)
        val save = c.saveLayerAlpha(dst, (255 * alpha).toInt())
        drawPose(c, p)
        c.restoreToCount(save)
    }

    private fun drawPose(c: Canvas, p: Pose) {
        val breathe = 1f + 0.012f * sin(time * 2.4f)    // respiro da fermo
        when (p) {
            Pose.FRONT -> {
                // al rutto il corpo sobbalza
                val bump = if (burpT < 0.5f) sin(burpT * 30f) * 0.05f * (1f - burpT / 0.5f) else 0f
                val sy = breathe * (1f - bump)
                drawSprite(c, sprites.front, sx, groundY, fatX * (1f + bump), sy)
                drawBelly(c, fatX * (1f + bump), sy, fat)
            }
            Pose.VICTORY -> {
                // piccolo salto di gioia
                val k0 = ((0.6f - celebrateT) / 0.6f).coerceIn(0f, 1f)
                val hop = sin(k0 * PI.toFloat()) * u * 3f
                drawSprite(c, sprites.victory, sx, groundY - hop, fatX, 1f)
            }
            Pose.THROW -> drawSprite(c, sprites.throwing, sx + sprites.throwing.width * k * 0.18f, groundY, fatX, 1f)
            Pose.RUN -> drawRunCycle(c)
            Pose.PICKUP -> {
                c.save()
                if (facing < 0f) c.scale(-1f, 1f, sx, 0f)
                drawSprite(c, sprites.pickup, sx, groundY, fatX, 1f)
                c.restore()
            }
        }
    }

    /**
     * Ciclo di corsa: piede a terra (CORSA) e passo in volo (SALTO) si alternano
     * ogni mezzo passo; a bassa velocita' (partenza, frenata) Simon e' di profilo.
     */
    private fun drawRunCycle(c: Canvas) {
        val speed = curSpeed / (WALK_SPEED * u)           // 0..1
        val phase = (stepDist / strideLen) % 2f           // 0..2
        val inStep = phase % 1f                           // avanzamento nel mezzo passo
        c.save()
        // busto inclinato in avanti in proporzione alla velocita'
        c.rotate(facing * 5f * speed, sx, groundY)
        if (facing < 0f) c.scale(-1f, 1f, sx, 0f)
        when {
            speed < 0.3f -> {
                // partenza e frenata: profilo, con un leggero dondolio del passo
                val bob = kotlin.math.abs(sin(inStep * PI.toFloat())) * u * 0.8f
                drawSprite(c, sprites.side, sx, groundY - bob, fatX, 1f)
            }
            phase < 1f -> {
                // appoggio: il corpo si abbassa e si schiaccia appena
                val squash = sin(inStep * PI.toFloat()) * 0.035f
                drawSprite(c, sprites.run, sx, groundY, fatX * (1f + squash), 1f - squash)
            }
            else -> {
                // volo: il corpo sale e ricade
                val lift = sin(inStep * PI.toFloat()) * u * 3f
                drawSprite(c, sprites.jump, sx + sprites.jump.width * k * 0.05f, groundY - lift, fatX, 1f)
            }
        }
        c.restore()
    }

    /** Pancia a righe da marinaio che cresce con i limoni mangiati (solo posa frontale). */
    private fun drawBelly(c: Canvas, scaleX: Float, scaleY: Float, amount: Float) {
        if (amount < 0.15f) return
        val a = amount.coerceAtMost(5f)
        val w = sprites.front.width * k * scaleX * (0.3f + 0.12f * a)
        val h = charH * scaleY * (0.09f + 0.03f * a)
        val cy = groundY - charH * scaleY * 0.535f
        val oval = RectF(sx - w / 2f, cy - h / 2f, sx + w / 2f, cy + h / 2f)
        path.reset()
        path.addOval(oval, Path.Direction.CW)
        c.save()
        c.clipPath(path)
        val stripe = charH * 0.026f
        var y = oval.top
        var white = true
        while (y < oval.bottom) {
            fill.color = if (white) Color.rgb(245, 245, 250) else Color.rgb(30, 50, 130)
            c.drawRect(oval.left, y, oval.right, y + stripe, fill)
            y += stripe
            white = !white
        }
        // ombra per dare volume
        fill.color = Color.argb(50, 0, 0, 40)
        c.drawOval(oval.left, cy, oval.right, oval.bottom + h * 0.3f, fill)
        c.restore()
        c.drawOval(oval, ink)
        // ombelico che spunta quando e' molto grasso
        if (a > 2.5f) {
            fill.color = Color.rgb(255, 204, 170)
            c.drawOval(sx - w * 0.12f, oval.bottom - h * 0.22f, sx + w * 0.12f, oval.bottom + h * 0.02f, fill)
            c.drawOval(sx - w * 0.12f, oval.bottom - h * 0.22f, sx + w * 0.12f, oval.bottom + h * 0.02f, ink)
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
                drawBitmapAt(c, sprites.lemonHalf, p.x, p.y, p.size * 2.6f, p.rot, a)
            } else if (p.kind == 3) {
                // nuvoletta del rutto: si allarga e svanisce
                val g = 1f + (1f - p.life / p.maxLife) * 1.8f
                fill.color = (p.color and 0x00FFFFFF) or ((a * 0.7f).toInt() shl 24)
                c.drawCircle(p.x, p.y, p.size * g, fill)
            } else if (p.kind == 2) {
                val grow = 1.6f - (p.life / p.maxLife)
                drawBitmapAt(c, sprites.star, p.x, p.y, p.size * 2f * grow, p.rot * 0.2f, a)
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
        drawLemon(c, u * 7f, u * 7f, u * 3.5f, -15f)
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
                drawLemon(c, x, y, u * 2.6f, 0f)
                line.color = Color.rgb(229, 57, 53)
                line.strokeWidth = outline * 1.5f
                c.drawLine(x - u * 3f, y - u * 3f, x + u * 3f, y + u * 3f, line)
                c.drawLine(x - u * 3f, y + u * 3f, x + u * 3f, y - u * 3f, line)
            } else {
                drawLemon(c, x, y, u * 2.6f, 0f, 90)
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
            "Limone fuori? Simon corre a prenderlo e lo mangia!",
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
        drawLemon(c, cx - u * 18f, r.top + u * 27f, u * 5f, -15f)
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
        const val WALK_SPEED = 85f        // velocita' massima di corsa (u al secondo)
        const val WALK_ACCEL = 260f       // accelerazione (u al secondo quadrato)
        const val POSE_FADE = 0.13f       // durata della dissolvenza tra pose
        const val EXPLODE_DELAY = 1.1f
        const val POWER = 4.5f            // velocita' = trascinamento x POWER (al secondo)
        val INK = Color.rgb(25, 20, 30)
        val SHIRT = Color.rgb(67, 160, 71)
        val SKIN = Color.rgb(255, 204, 170)
    }
}
