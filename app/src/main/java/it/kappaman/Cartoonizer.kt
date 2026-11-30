package it.kappaman

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.media.FaceDetector
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Trasforma la foto del volto di Kappaman in un volto da cartone animato.
 *
 * Passaggi:
 * 1. trova il viso (FaceDetector di Android) e ritaglia un quadrato centrato sul viso;
 * 2. ingrandisce gli occhi (effetto caricatura);
 * 3. filtro Kuwahara: colori uniformi a zone, bordi netti;
 * 4. riduce la luminosita' a pochi livelli e ravviva i colori;
 * 5. disegna i contorni neri (Sobel).
 */
object Cartoonizer {

    const val SIZE = 384

    /**
     * Viso: centro tra gli occhi e distanza tra gli occhi, in pixel della foto.
     * eyesKnown=false: posizione stimata da un tocco (niente ingrandimento degli occhi).
     */
    data class Face(val midX: Float, val midY: Float, val eyeDist: Float, val eyesKnown: Boolean = true)

    /** Ritaglio quadrato del volto senza effetti (foto originale). */
    fun plainFace(photo: Bitmap, face: Face?): Bitmap = cropAroundFace(photo, face).first

    fun cartoonize(photo: Bitmap, face: Face?): Bitmap {
        val (crop, eyesRaw) = cropAroundFace(photo, face)
        val eyes = if (face != null && face.eyesKnown) eyesRaw else null
        var px = IntArray(SIZE * SIZE)
        crop.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        crop.recycle()
        stretchContrast(px)
        if (eyes != null) {
            px = bulge(px, eyes[0], eyes[1], eyes[2], 0.22f)
            px = bulge(px, eyes[3], eyes[4], eyes[2], 0.22f)
        }
        px = kuwahara(px, 6)
        px = kuwahara(px, 4)
        val lum = boxBlur(boxBlur(boxBlur(luminance(px))))
        posterize(px)
        drawEdges(px, lum)
        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        return out
    }

    // ------------------------------------------------------------------ viso
    /** Tutti i visi trovati nella foto (lista vuota se nessuno). */
    fun detectFaces(photo: Bitmap): List<Face> = try {
        // FaceDetector vuole RGB_565 e larghezza pari: si lavora su una copia ridotta.
        val scale = min(1f, 640f / max(photo.width, photo.height))
        var w = (photo.width * scale).roundToInt().coerceAtLeast(2)
        if (w % 2 == 1) w -= 1
        val h = (photo.height * scale).roundToInt().coerceAtLeast(2)
        val small = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        Canvas(small).drawBitmap(photo, null, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        val faces = arrayOfNulls<FaceDetector.Face>(8)
        val n = FaceDetector(w, h, faces.size).findFaces(small, faces)
        small.recycle()
        faces.take(n).filterNotNull()
            .filter { it.confidence() >= 0.3f }
            .map { f ->
                val p = PointF()
                f.getMidPoint(p)
                Face(p.x / scale, p.y / scale, f.eyesDistance() / scale)
            }
    } catch (e: Throwable) {
        emptyList()
    }

    /**
     * Volto scelto con un tocco in (x, y): si usa il viso trovato piu' vicino,
     * altrimenti una stima centrata sul tocco.
     */
    fun faceAt(photo: Bitmap, x: Float, y: Float): Face {
        val near = detectFaces(photo).minByOrNull { (it.midX - x) * (it.midX - x) + (it.midY - y) * (it.midY - y) }
        if (near != null) {
            val dx = near.midX - x
            val dy = near.midY - y
            if (sqrt(dx * dx + dy * dy) < near.eyeDist * 2.5f) return near
        }
        val ed = min(photo.width, photo.height) * 0.09f
        return Face(x, y - ed * 0.3f, ed, eyesKnown = false)
    }

    /**
     * Ritaglio quadrato SIZE x SIZE. Restituisce anche la posizione degli occhi nel ritaglio:
     * [occhioSx.x, occhioSx.y, raggio, occhioDx.x, occhioDx.y], oppure null senza viso.
     */
    private fun cropAroundFace(photo: Bitmap, face: Face?): Pair<Bitmap, FloatArray?> {
        val w = photo.width.toFloat()
        val h = photo.height.toFloat()
        var cx: Float
        var cy: Float
        var side: Float
        if (face != null) {
            side = face.eyeDist * 4.6f
            cx = face.midX
            cy = face.midY + face.eyeDist * 0.25f
        } else {
            side = min(w, h)
            cx = w / 2f
            cy = if (h > w) h * 0.42f else h / 2f
        }
        side = min(side, min(w, h))
        cx = cx.coerceIn(side / 2f, w - side / 2f)
        cy = cy.coerceIn(side / 2f, h - side / 2f)
        val src = RectF(cx - side / 2f, cy - side / 2f, cx + side / 2f, cy + side / 2f)
        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.WHITE)
        val srcRect = Rect(src.left.roundToInt(), src.top.roundToInt(), src.right.roundToInt(), src.bottom.roundToInt())
        c.drawBitmap(photo, srcRect, Rect(0, 0, SIZE, SIZE), Paint(Paint.FILTER_BITMAP_FLAG))
        if (face == null) return out to null
        val k = SIZE / side
        val ex = (face.midX - src.left) * k
        val ey = (face.midY - src.top) * k
        val d = face.eyeDist * k
        return out to floatArrayOf(ex - d / 2f, ey, d * 0.55f, ex + d / 2f, ey)
    }

    // ------------------------------------------------------------- contrasto
    /** Allarga la luminosita' tra il 2% e il 98% dei pixel (foto scure o sbiadite). */
    private fun stretchContrast(px: IntArray) {
        val hist = IntArray(256)
        for (c in px) {
            val l = (((c shr 16) and 0xFF) * 299 + ((c shr 8) and 0xFF) * 587 + (c and 0xFF) * 114) / 1000
            hist[l]++
        }
        val lowCount = px.size * 0.02f
        val highCount = px.size * 0.98f
        var acc = 0
        var lo = 0
        var hi = 255
        for (i in 0..255) {
            acc += hist[i]
            if (acc <= lowCount) lo = i
            if (acc < highCount) hi = i + 1
        }
        if (hi - lo < 10) return
        val k = 255f / (hi - lo)
        for (i in px.indices) {
            val c = px[i]
            val r = (((c shr 16) and 0xFF) - lo) * k
            val g = (((c shr 8) and 0xFF) - lo) * k
            val b = ((c and 0xFF) - lo) * k
            px[i] = Color.rgb(r.toInt().coerceIn(0, 255), g.toInt().coerceIn(0, 255), b.toInt().coerceIn(0, 255))
        }
    }

    // ------------------------------------------------------------ caricatura
    /** Lente d'ingrandimento locale centrata in (ex, ey), raggio r. */
    private fun bulge(src: IntArray, ex: Float, ey: Float, r: Float, strength: Float): IntArray {
        val out = src.copyOf()
        val x0 = max(0, (ex - r).toInt())
        val x1 = min(SIZE - 1, (ex + r).toInt())
        val y0 = max(0, (ey - r).toInt())
        val y1 = min(SIZE - 1, (ey + r).toInt())
        for (y in y0..y1) for (x in x0..x1) {
            val dx = x - ex
            val dy = y - ey
            val d = sqrt(dx * dx + dy * dy)
            if (d >= r) continue
            val t = d / r
            val f = 1f - strength * (1f - t * t)
            val sx = (ex + dx * f).roundToInt().coerceIn(0, SIZE - 1)
            val sy = (ey + dy * f).roundToInt().coerceIn(0, SIZE - 1)
            out[y * SIZE + x] = src[sy * SIZE + sx]
        }
        return out
    }

    // -------------------------------------------------------------- kuwahara
    /** Filtro Kuwahara con tabelle a somma (tempo lineare). */
    private fun kuwahara(px: IntArray, rad: Int): IntArray {
        val n = SIZE
        val s = n + 1
        val sr = LongArray(s * s)
        val sg = LongArray(s * s)
        val sb = LongArray(s * s)
        val sl = LongArray(s * s)
        val sl2 = LongArray(s * s)
        for (y in 0 until n) {
            var ar = 0L; var ag = 0L; var ab = 0L; var al = 0L; var al2 = 0L
            for (x in 0 until n) {
                val c = px[y * n + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val l = (r * 299 + g * 587 + b * 114) / 1000
                ar += r; ag += g; ab += b; al += l; al2 += (l * l).toLong()
                val i = (y + 1) * s + (x + 1)
                val up = y * s + (x + 1)
                sr[i] = sr[up] + ar; sg[i] = sg[up] + ag; sb[i] = sb[up] + ab
                sl[i] = sl[up] + al; sl2[i] = sl2[up] + al2
            }
        }
        fun box(t: LongArray, x0: Int, y0: Int, x1: Int, y1: Int): Long =
            t[(y1 + 1) * s + (x1 + 1)] - t[y0 * s + (x1 + 1)] - t[(y1 + 1) * s + x0] + t[y0 * s + x0]

        val out = IntArray(n * n)
        for (y in 0 until n) for (x in 0 until n) {
            var bestVar = Double.MAX_VALUE
            var br = 0L; var bg = 0L; var bb = 0L; var bc = 1L
            for (q in 0 until 4) {
                val xa = if (q % 2 == 0) max(0, x - rad) else x
                val xb = if (q % 2 == 0) x else min(n - 1, x + rad)
                val ya = if (q < 2) max(0, y - rad) else y
                val yb = if (q < 2) y else min(n - 1, y + rad)
                val cnt = ((xb - xa + 1) * (yb - ya + 1)).toLong()
                val m = box(sl, xa, ya, xb, yb).toDouble() / cnt
                val v = box(sl2, xa, ya, xb, yb).toDouble() / cnt - m * m
                if (v < bestVar) {
                    bestVar = v
                    br = box(sr, xa, ya, xb, yb); bg = box(sg, xa, ya, xb, yb); bb = box(sb, xa, ya, xb, yb); bc = cnt
                }
            }
            out[y * n + x] = Color.rgb((br / bc).toInt(), (bg / bc).toInt(), (bb / bc).toInt())
        }
        return out
    }

    /** Sfocatura 3x3: i contorni si cercano su un'immagine morbida (meno trattini sparsi). */
    private fun boxBlur(src: FloatArray): FloatArray {
        val n = SIZE
        val out = FloatArray(n * n)
        for (y in 0 until n) for (x in 0 until n) {
            var sum = 0f
            for (dy in -1..1) for (dx in -1..1) {
                val xx = (x + dx).coerceIn(0, n - 1)
                val yy = (y + dy).coerceIn(0, n - 1)
                sum += src[yy * n + xx]
            }
            out[y * n + x] = sum / 9f
        }
        return out
    }

    // ------------------------------------------------------------- colori
    private fun luminance(px: IntArray) = FloatArray(px.size) {
        val c = px[it]
        (((c shr 16) and 0xFF) * 0.299f + ((c shr 8) and 0xFF) * 0.587f + (c and 0xFF) * 0.114f)
    }

    /** Pochi livelli di luce, colori piu' saturi. */
    private fun posterize(px: IntArray) {
        val hsv = FloatArray(3)
        val levels = 4f
        for (i in px.indices) {
            Color.colorToHSV(px[i], hsv)
            hsv[1] = min(1f, hsv[1] * 1.3f + 0.04f)
            val v = (hsv[2] * levels).roundToInt() / levels
            hsv[2] = (v * 0.92f + 0.08f).coerceIn(0f, 1f)
            px[i] = Color.HSVToColor(hsv)
        }
    }

    // ------------------------------------------------------------- contorni
    private fun drawEdges(px: IntArray, lum: FloatArray) {
        val n = SIZE
        val edge = BooleanArray(n * n)
        for (y in 1 until n - 1) for (x in 1 until n - 1) {
            fun l(dx: Int, dy: Int) = lum[(y + dy) * n + (x + dx)]
            val gx = -l(-1, -1) - 2 * l(-1, 0) - l(-1, 1) + l(1, -1) + 2 * l(1, 0) + l(1, 1)
            val gy = -l(-1, -1) - 2 * l(0, -1) - l(1, -1) + l(-1, 1) + 2 * l(0, 1) + l(1, 1)
            if (abs(gx) + abs(gy) > EDGE_THRESHOLD) edge[y * n + x] = true
        }
        val ink = Color.rgb(25, 20, 30)
        for (y in 0 until n) for (x in 0 until n) {
            // linee spesse 2 px
            if (edge[y * n + x] || (x > 0 && edge[y * n + x - 1]) || (y > 0 && edge[(y - 1) * n + x])) {
                px[y * n + x] = ink
            }
        }
    }

    private const val EDGE_THRESHOLD = 110f
}
