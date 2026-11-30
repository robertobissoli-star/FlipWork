package it.simonlemon

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Voce di Simon con la sintesi vocale del telefono (italiano, tono un po' buffo).
 * Se la voce italiana non e' disponibile, say() non fa nulla: resta il fumetto.
 */
class SimonVoice(context: Context, enabled: Boolean) {
    private var tts: TextToSpeech? = null
    @Volatile private var ready = false

    init {
        if (enabled) {
            try {
                tts = TextToSpeech(context.applicationContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        val t = tts ?: return@TextToSpeech
                        val r = t.setLanguage(Locale.ITALIAN)
                        if (r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED) {
                            t.setPitch(1.35f)
                            t.setSpeechRate(1.05f)
                            ready = true
                        }
                    }
                }
            } catch (e: Exception) {
                tts = null
            }
        }
    }

    fun say(text: String) {
        if (!ready) return
        try {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "simon")
        } catch (e: Exception) {
            // voce non disponibile: resta il fumetto
        }
    }

    fun release() {
        ready = false
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) { }
        tts = null
    }
}
