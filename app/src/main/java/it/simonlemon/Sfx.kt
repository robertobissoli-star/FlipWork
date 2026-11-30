package it.simonlemon

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Effetti sonori cartoon sintetizzati al volo (nessun file audio). */
class Sfx {
    enum class Id { THROW, BOUNCE, SCORE, CHOMP, BURP, FART, STEP, EXPLODE, TICK, END, RECORD }

    private val rate = 22050
    private val pools = HashMap<Id, Array<AudioTrack?>>()
    private val next = HashMap<Id, Int>()
    var enabled = true

    init {
        try {
            Id.values().forEach { id ->
                val pcm = synth(id)
                pools[id] = Array(if (id == Id.THROW || id == Id.BOUNCE || id == Id.STEP) 3 else 2) { build(pcm) }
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
            // lancio: soffio d'aria
            Id.THROW -> {
                var lp = 0f
                tone(0.22f) { t, _ ->
                    val env = sin(PI * (t / 0.22f)).toFloat()
                    lp += ((Random.nextFloat() * 2 - 1) - lp) * (0.08f + 0.25f * (t / 0.22f))
                    lp * env * 1.4f
                }
            }
            // limone che sbatte sul bordo del cesto
            Id.BOUNCE -> tone(0.08f) { t, _ ->
                sin(2 * PI * 520f * t).toFloat() * exp(-t * 60f) * 0.6f +
                    (Random.nextFloat() * 2 - 1) * exp(-t * 120f) * 0.3f
            }
            // canestro: due note allegre
            Id.SCORE -> tone(0.35f) { t, _ ->
                val f = if (t < 0.12f) 880f else 1320f
                val local = if (t < 0.12f) t else t - 0.12f
                sin(2 * PI * f * t).toFloat() * exp(-local * 9f) * 0.45f
            }
            // morso: due "crunch"
            Id.CHOMP -> tone(0.32f) { t, _ ->
                val local = if (t < 0.16f) t else t - 0.16f
                (Random.nextFloat() * 2 - 1) * exp(-local * 30f) * 0.55f +
                    sin(2 * PI * 140f * t).toFloat() * exp(-local * 25f) * 0.3f
            }
            // rutto: ronzio basso che scende, con tremolio irregolare
            Id.BURP -> {
                var phase = 0f
                var lp = 0f
                var wob = 0f
                tone(0.75f) { t, _ ->
                    wob += ((Random.nextFloat() * 2 - 1) - wob) * 0.02f
                    val f = 105f - 40f * (t / 0.75f) + 14f * sin(2 * PI * 9f * t).toFloat() + 25f * wob
                    phase += f / 22050f
                    val p = phase % 1f
                    val saw = 2f * p - 1f
                    lp += ((Random.nextFloat() * 2 - 1) - lp) * 0.05f
                    val am = 0.55f + 0.45f * sin(2 * PI * 31f * t).toFloat()
                    val env = when {
                        t < 0.04f -> t / 0.04f
                        t > 0.55f -> ((0.75f - t) / 0.2f).coerceAtLeast(0f)
                        else -> 1f
                    }
                    (saw * 0.6f * am + lp * 1.2f) * env * 0.75f
                }
            }
            // peto: vibrazione bassa a impulsi ("prrrt") con tono che sale e poi scende
            Id.FART -> {
                var phase = 0f
                var flutter = 0f
                var lp = 0f
                tone(0.9f) { t, _ ->
                    val k = t / 0.9f
                    val f = 70f + 60f * sin(PI * k).toFloat() + 8f * sin(2 * PI * 5f * t).toFloat()
                    phase += f / 22050f
                    val p = phase % 1f
                    val buzz = if (p < 0.3f) 1f else -0.4f              // onda "pernacchia"
                    flutter += (28f + 14f * Random.nextFloat()) / 22050f
                    val gate = if ((flutter % 1f) < 0.65f) 1f else 0.25f // impulsi irregolari
                    lp += ((Random.nextFloat() * 2 - 1) - lp) * 0.08f
                    val env = when {
                        t < 0.03f -> t / 0.03f
                        t > 0.7f -> ((0.9f - t) / 0.2f).coerceAtLeast(0f)
                        else -> 1f
                    }
                    (buzz * gate * 0.55f + lp * 0.6f) * env * 0.8f
                }
            }
            // passo: tonfo morbido sul prato
            Id.STEP -> {
                var lp = 0f
                tone(0.07f) { t, _ ->
                    lp += ((Random.nextFloat() * 2 - 1) - lp) * 0.15f
                    (lp * 0.5f + sin(2 * PI * 110f * t).toFloat() * 0.4f) * exp(-t * 55f) * 0.5f
                }
            }
            // esplosione di Simon
            Id.EXPLODE -> tone(0.9f) { t, _ ->
                (Random.nextFloat() * 2 - 1) * exp(-t * 5f) * 0.6f +
                    sin(2 * PI * (55f + 80f * exp(-t * 6f)) * t).toFloat() * exp(-t * 3.5f) * 0.5f
            }
            // ultimi secondi
            Id.TICK -> tone(0.06f) { t, _ ->
                sin(2 * PI * 1200f * t).toFloat() * exp(-t * 70f) * 0.4f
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
            // nuovo record: fanfara
            Id.RECORD -> tone(1.6f) { t, _ ->
                val notes = floatArrayOf(523f, 523f, 523f, 659f, 784f, 659f, 784f, 1047f)
                val dur = floatArrayOf(0.12f, 0.12f, 0.12f, 0.3f, 0.2f, 0.12f, 0.2f, 0.6f)
                var st = 0f
                var f = 0f
                var local = 0f
                for (i in notes.indices) {
                    if (t >= st && t < st + dur[i]) { f = notes[i]; local = t - st }
                    st += dur[i]
                }
                if (f == 0f) 0f
                else (square(f * t) * 0.18f + sin(2 * PI * f * t).toFloat() * 0.25f) * exp(-local * 3f)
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
