package it.simonlemon

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Musica di sottofondo: motivetto originale in stile tarantella (6/8, la minore),
 * 16 battute generate al volo e ripetute senza fine. Nessun file audio.
 */
class Music {
    private val rate = 22050
    @Volatile private var track: AudioTrack? = null
    @Volatile private var released = false
    private var playing = false
    private var fast = false

    init {
        Thread { build() }.start()
    }

    private fun build() {
        try {
            val pcm = compose()
            val t = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(rate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            t.write(pcm, 0, pcm.size)
            t.setLoopPoints(0, pcm.size, -1)
            t.setVolume(0.45f)
            if (released) t.release() else track = t
        } catch (e: Throwable) {
            // musica non disponibile: il gioco continua senza
        }
    }

    /** Avvia o mette in pausa la musica (chiamabile a ogni fotogramma). */
    @Synchronized
    fun setPlaying(on: Boolean) {
        val t = track ?: return
        if (on == playing) return
        playing = on
        try { if (on) t.play() else t.pause() } catch (e: Exception) { }
    }

    /** Musica piu' veloce negli ultimi secondi. */
    @Synchronized
    fun setFast(on: Boolean) {
        val t = track ?: return
        if (on == fast) return
        fast = on
        try { t.playbackRate = if (on) (rate * 1.12f).toInt() else rate } catch (e: Exception) { }
    }

    @Synchronized
    fun release() {
        released = true
        track?.release()
        track = null
    }

    // ================================================================ composizione
    private class Note(val midi: Int, val eighths: Int)

    /** Melodia: 16 battute da 6 crome (0 = pausa). */
    private val melody = listOf(
        // parte A (la minore)
        listOf(Note(76, 2), Note(72, 1), Note(69, 2), Note(72, 1)),
        listOf(Note(76, 2), Note(77, 1), Note(76, 2), Note(74, 1)),
        listOf(Note(72, 2), Note(74, 1), Note(76, 2), Note(72, 1)),
        listOf(Note(71, 3), Note(68, 3)),
        listOf(Note(76, 2), Note(72, 1), Note(69, 2), Note(72, 1)),
        listOf(Note(76, 2), Note(77, 1), Note(79, 2), Note(77, 1)),
        listOf(Note(76, 1), Note(74, 1), Note(72, 1), Note(71, 1), Note(72, 1), Note(74, 1)),
        listOf(Note(69, 6)),
        // parte B (do maggiore)
        listOf(Note(72, 2), Note(76, 1), Note(79, 2), Note(76, 1)),
        listOf(Note(77, 2), Note(76, 1), Note(74, 3)),
        listOf(Note(71, 2), Note(74, 1), Note(77, 2), Note(74, 1)),
        listOf(Note(76, 3), Note(72, 3)),
        listOf(Note(72, 2), Note(76, 1), Note(79, 2), Note(81, 1)),
        listOf(Note(79, 2), Note(77, 1), Note(76, 2), Note(74, 1)),
        listOf(Note(72, 1), Note(71, 1), Note(69, 1), Note(68, 1), Note(71, 1), Note(74, 1)),
        listOf(Note(69, 3), Note(0, 3))
    )

    /** Accordo di ogni battuta: fondamentale (MIDI) e terza minore (true) o maggiore. */
    private val chords = listOf(
        45 to true, 45 to true, 45 to true, 40 to false,
        45 to true, 41 to false, 40 to false, 45 to true,
        48 to false, 41 to false, 43 to false, 48 to false,
        48 to false, 41 to false, 40 to false, 45 to true
    )

    private fun freq(midi: Int) = 440.0 * 2.0.pow((midi - 69) / 12.0)

    private fun compose(): ShortArray {
        val eighth = 0.15                      // 6/8 vivace
        val barLen = (eighth * 6 * rate).toInt()
        val total = barLen * melody.size
        val mix = FloatArray(total)
        val e = (eighth * rate).toInt()

        for ((b, bar) in melody.withIndex()) {
            val barStart = b * barLen
            // melodia: onda a impulso con un leggero vibrato
            var pos = barStart
            for (n in bar) {
                val len = n.eighths * e
                if (n.midi > 0) voice(mix, pos, len, freq(n.midi), 0.30f, pulse = 0.25f, vibrato = true)
                pos += len
            }
            // basso "um" sui tempi 1 e 4, accordo "pa-pa" sugli altri (stile fisarmonica)
            val (root, minor) = chords[b]
            voice(mix, barStart, e * 2, freq(root), 0.38f, triangle = true)
            voice(mix, barStart + e * 3, e * 2, freq(root + 7), 0.32f, triangle = true)
            val third = if (minor) 3 else 4
            for (s in intArrayOf(1, 2, 4, 5)) {
                for (iv in intArrayOf(12, 12 + third, 19)) {
                    voice(mix, barStart + e * s, (e * 0.55).toInt(), freq(root + iv), 0.05f, pulse = 0.5f)
                }
            }
            // percussioni: cassa sui tempi forti, tamburello su ogni croma
            for (s in 0 until 6) {
                val at = barStart + e * s
                if (s == 0 || s == 3) kick(mix, at)
                tambourine(mix, at, if (s == 0 || s == 3) 0.12f else 0.07f)
            }
        }
        // normalizzazione
        var peak = 0.001f
        for (v in mix) peak = maxOf(peak, abs(v))
        val k = 0.85f / peak
        return ShortArray(total) { (mix[it] * k * 32000).toInt().coerceIn(-32767, 32767).toShort() }
    }

    private fun voice(
        mix: FloatArray, start: Int, len: Int, f: Double, vol: Float,
        pulse: Float = 0.5f, triangle: Boolean = false, vibrato: Boolean = false
    ) {
        var phase = 0.0
        val attack = (0.008 * rate).toInt()
        val release = minOf((0.04 * rate).toInt(), len / 3)
        for (i in 0 until len) {
            val idx = start + i
            if (idx >= mix.size) break
            val t = i.toDouble() / rate
            val ff = if (vibrato && t > 0.12) f * (1 + 0.006 * sin(2 * PI * 6 * t)) else f
            phase += ff / rate
            val p = (phase % 1.0).toFloat()
            val wave = if (triangle) 4f * abs(p - 0.5f) - 1f else if (p < pulse) 1f else -1f
            val env = when {
                i < attack -> i.toFloat() / attack
                i > len - release -> (len - i).toFloat() / release
                else -> 1f - 0.35f * (i.toFloat() / len)
            }
            mix[idx] += wave * env * vol
        }
    }

    private fun kick(mix: FloatArray, start: Int) {
        val len = (0.12 * rate).toInt()
        var phase = 0.0
        for (i in 0 until len) {
            val idx = start + i
            if (idx >= mix.size) break
            val t = i.toDouble() / rate
            phase += (55 + 90 * exp(-t * 40)) / rate
            mix[idx] += (sin(2 * PI * phase) * exp(-t * 25)).toFloat() * 0.45f
        }
    }

    private fun tambourine(mix: FloatArray, start: Int, vol: Float) {
        val len = (0.06 * rate).toInt()
        var prev = 0f
        for (i in 0 until len) {
            val idx = start + i
            if (idx >= mix.size) break
            val n = Random.nextFloat() * 2 - 1
            val hp = n - prev          // rumore "acuto"
            prev = n
            mix[idx] += hp * exp(-i / (0.015f * rate)) * vol
        }
    }
}
