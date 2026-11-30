package it.simonlemon

import android.content.Context
import org.json.JSONArray

/** Dati dell'app, salvati solo sul telefono: frasi di Simon e record. */
class Store(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("simonlemon", Context.MODE_PRIVATE)

    // ------------------------------------------------------------ frasi
    fun phrases(): List<String> {
        val raw = prefs.getString("phrases", null) ?: return DEFAULT_PHRASES
        val arr = JSONArray(raw)
        return (0 until arr.length()).map { arr.getString(it) }
    }

    fun savePhrases(list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        prefs.edit().putString("phrases", arr.toString()).apply()
    }

    /** Musica di sottofondo attiva. */
    var music: Boolean
        get() = prefs.getBoolean("music", true)
        set(v) = prefs.edit().putBoolean("music", v).apply()

    // ------------------------------------------------------------ record
    var highScore: Long
        get() = prefs.getLong("highScore", 0L)
        set(v) = prefs.edit().putLong("highScore", v).apply()

    /** Partite giocate. */
    var games: Int
        get() = prefs.getInt("games", 0)
        set(v) = prefs.edit().putInt("games", v).apply()

    companion object {
        val DEFAULT_PHRASES = listOf(
            "Che aspro!",
            "Gnam... forse no.",
            "Mi si chiudono gli occhi!",
            "Ancora uno e scoppio!",
            "Limonata a chilometro zero!",
            "Questo era per il cesto...",
            "Vitamina C a volonta'!",
            "La dieta comincia lunedi'",
            "Sento la buccia nei denti!",
            "Chi ha messo il cesto cosi' lontano?"
        )
    }
}
