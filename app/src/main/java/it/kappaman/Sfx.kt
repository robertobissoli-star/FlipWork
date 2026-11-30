package it.kappaman

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Effetti sonori cartoon sintetizzati al volo (nessun file audio). */
class Sfx {
    enum class Id { SHOOT, BOOM, HURT, POWER, BOSS, END, WIN }

    private val rate = 22050
    private val pools = HashMap<Id, Array<AudioTrack?>>()
    private val next = HashMap<Id, Int>()
    var enabled = true

    init {
        try {
            Id.values().forEach { id ->
                val pcm = synth(id)
                pools[id] = Array(if (id == Id.SHOOT || id == Id.BOOM) 3 else 2) { build(pcm) }
                next[id] = 0
            }
        } catch (e: Exception) {
            enabled = false
        }
    }

    private fun build(pcm: ShortArray): AudioTrack? = try {
        AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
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
            .also { it.write(pcm, 0, pcm.size) }
    } catch (e: Exception) {
        null
    }

    fun play(id: Id) {
        if (!enabled) return
        val pool = pools[id] ?: return
        val i = next[id] ?: 0
        next[id] = (i + 1) % pool.size
        val t = pool[i] ?: return
        try {
            if (t.playState == AudioTrack.PLAYSTATE_PLAYING) t.stop()
            t.reloadStaticData()
            t.play()
        } catch (e: Exception) {
            // audio non disponibile: ignorare
        }
    }

    fun release() {
        pools.values.forEach { arr -> arr.forEach { it?.release() } }
        pools.clear()
    }

    /** Genera il campione PCM di ogni effetto. */
    private fun synth(id: Id): ShortArray {
        return when (id) {
            // raggio K: "piu'" acuto che scende
            Id.SHOOT -> tone(0.09f) { t, _ ->
                val f = 1800f - 1300f * (t / 0.09f)
                square(f * t) * 0.12f * exp(-t * 25f)
            }
            // esplosione: rumore con decadimento e tono basso
            Id.BOOM -> tone(0.45f) { t, _ ->
                (Random.nextFloat() * 2 - 1) * exp(-t * 8f) * 0.55f +
                    sin(2 * PI * (70f + 60f * exp(-t * 10f)) * t).toFloat() * exp(-t * 6f) * 0.4f
            }
            // Kappaman colpito
            Id.HURT -> tone(0.35f) { t, _ ->
                val f = 500f - 380f * (t / 0.35f)
                square(f * t) * 0.35f * exp(-t * 4f)
            }
            // bonus raccolto: arpeggio che sale
            Id.POWER -> tone(0.36f) { t, _ ->
                val f = when { t < 0.09f -> 523f; t < 0.18f -> 659f; t < 0.27f -> 784f; else -> 1047f }
                sin(2 * PI * f * t).toFloat() * 0.4f
            }
            // allarme: arriva il boss
            Id.BOSS -> tone(1.0f) { t, _ ->
                val f = if ((t * 4f).toInt() % 2 == 0) 330f else 247f
                square(f * t) * 0.25f
            }
            // vittoria: fanfara che sale
            Id.WIN -> tone(1.6f) { t, _ ->
                val notes = floatArrayOf(523f, 523f, 523f, 659f, 784f, 659f, 784f, 1047f)
                val dur = floatArrayOf(0.12f, 0.12f, 0.12f, 0.3f, 0.2f, 0.12f, 0.2f, 0.6f)
                var start = 0f
                var f = 0f
                var local = 0f
                for (i in notes.indices) {
                    if (t >= start && t < start + dur[i]) { f = notes[i]; local = t - start }
                    start += dur[i]
                }
                if (f == 0f) 0f
                else (square(f * t) * 0.18f + sin(2 * PI * f * t).toFloat() * 0.25f) * exp(-local * 3f)
            }
            // fine partita: tre note discendenti
            Id.END -> tone(0.75f) { t, _ ->
                val f = when {
                    t < 0.2f -> 660f
                    t < 0.4f -> 520f
                    else -> 392f
                }
                val local = when {
                    t < 0.2f -> t
                    t < 0.4f -> t - 0.2f
                    else -> t - 0.4f
                }
                square(f * t) * 0.3f * exp(-local * 6f)
            }
        }
    }

    private inline fun tone(seconds: Float, fn: (Float, Int) -> Float): ShortArray {
        val n = (rate * seconds).toInt()
        return ShortArray(n) { i ->
            val v = fn(i / rate.toFloat(), i).coerceIn(-1f, 1f)
            (v * 30000).toInt().toShort()
        }
    }

    private fun square(phase: Float): Float = if ((phase % 1f) < 0.5f) 1f else -1f
}
