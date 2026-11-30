package it.simonlemon

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Musica di sottofondo: barcarola originale (6/8 lento, do maggiore), rilassante:
 * melodia morbida, basso dolce e accordi arpeggiati, senza percussioni.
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
            t.setVolume(VOLUME)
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

    /** Melodia: 16 battute da 6 crome. */
    private val melody = listOf(
        listOf(Note(76, 3), Note(74, 1), Note(72, 2)),
        listOf(Note(74, 3), Note(76, 1), Note(77, 2)),
        listOf(Note(76, 3), Note(72, 3)),
        listOf(Note(67, 6)),
        listOf(Note(69, 3), Note(71, 1), Note(72, 2)),
        listOf(Note(74, 3), Note(72, 1), Note(71, 2)),
        listOf(Note(72, 3), Note(74, 3)),
        listOf(Note(76, 6)),
        listOf(Note(79, 3), Note(77, 1), Note(76, 2)),
        listOf(Note(77, 3), Note(76, 1), Note(74, 2)),
        listOf(Note(76, 3), Note(74, 1), Note(72, 2)),
        listOf(Note(69, 6)),
        listOf(Note(77, 3), Note(76, 1), Note(74, 2)),
        listOf(Note(76, 3), Note(74, 1), Note(72, 2)),
        listOf(Note(74, 3), Note(71, 3)),
        listOf(Note(72, 6))
    )

    /** Accordo di ogni battuta: fondamentale (MIDI) e terza minore (true) o maggiore. */
    private val chords = listOf(
        48 to false, 43 to false, 48 to false, 43 to false,
        45 to true, 43 to false, 41 to false, 48 to false,
        48 to false, 38 to true, 48 to false, 45 to true,
        41 to false, 48 to false, 43 to false, 48 to false
    )

    private fun freq(midi: Int) = 440.0 * 2.0.pow((midi - 69) / 12.0)

    private fun compose(): ShortArray {
        val eighth = 0.25                      // 6/8 lento, cullante
        val barLen = (eighth * 6 * rate).toInt()
        val total = barLen * melody.size
        val mix = FloatArray(total)
        val e = (eighth * rate).toInt()

        for ((b, bar) in melody.withIndex()) {
            val barStart = b * barLen
            // melodia: suono morbido (sinusoide + un po' di triangolo), attacco dolce, vibrato leggero
            var pos = barStart
            for (n in bar) {
                val len = n.eighths * e
                if (n.midi > 0) soft(mix, pos, len, freq(n.midi), 0.30f, attackS = 0.04, vibrato = true, bright = 0.25f)
                pos += len
            }
            // basso dolce sui tempi 1 e 4
            val (root, minor) = chords[b]
            soft(mix, barStart, e * 3, freq(root), 0.30f, attackS = 0.02, bright = 0f)
            soft(mix, barStart + e * 3, e * 3, freq(root + 7), 0.22f, attackS = 0.02, bright = 0f)
            // accordo arpeggiato come una chitarra (crome 1, 2, 3, 4, 5)
            val third = if (minor) 3 else 4
            val arp = intArrayOf(7, 12, 12 + third, 12, 7)
            for ((k, iv) in arp.withIndex()) {
                pluck(mix, barStart + e * (k + 1), (e * 2.2).toInt(), freq(root + 12 + iv), 0.09f)
            }
        }
        // normalizzazione
        var peak = 0.001f
        for (v in mix) peak = maxOf(peak, abs(v))
        val k = 0.8f / peak
        return ShortArray(total) { (mix[it] * k * 32000).toInt().coerceIn(-32767, 32767).toShort() }
    }

    /** Nota morbida: sinusoide con un po' di armonica (triangolo), inviluppo lento. */
    private fun soft(
        mix: FloatArray, start: Int, len: Int, f: Double, vol: Float,
        attackS: Double, vibrato: Boolean = false, bright: Float
    ) {
        var phase = 0.0
        val attack = (attackS * rate).toInt().coerceAtLeast(1)
        val release = minOf((0.12 * rate).toInt(), len / 2)
        for (i in 0 until len) {
            val idx = start + i
            if (idx >= mix.size) break
            val t = i.toDouble() / rate
            val ff = if (vibrato && t > 0.25) f * (1 + 0.004 * sin(2 * PI * 5 * t)) else f
            phase += ff / rate
            val p = (phase % 1.0).toFloat()
            val sine = sin(2 * PI * phase).toFloat()
            val tri = 4f * abs(p - 0.5f) - 1f
            val wave = sine * (1f - bright) + tri * bright
            val env = when {
                i < attack -> i.toFloat() / attack
                i > len - release -> (len - i).toFloat() / release
                else -> 1f - 0.25f * (i.toFloat() / len)
            }
            mix[idx] += wave * env * vol
        }
    }

    /** Nota pizzicata (arpeggio): attacco rapido e smorzamento naturale. */
    private fun pluck(mix: FloatArray, start: Int, len: Int, f: Double, vol: Float) {
        for (i in 0 until len) {
            val idx = start + i
            if (idx >= mix.size) break
            val t = i.toDouble() / rate
            val w = sin(2 * PI * f * t) + 0.3 * sin(2 * PI * f * 2 * t) * exp(-t * 6)
            val env = minOf(1.0, i / (0.004 * rate)) * exp(-t * 3.2)
            mix[idx] += (w * env).toFloat() * vol
        }
    }

    companion object {
        /** Volume della musica (0..1): basso, per non coprire gli effetti. */
        const val VOLUME = 0.22f
    }
}
