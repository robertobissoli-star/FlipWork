package it.simonlemon

import android.content.Context

/** Dati dell'app, salvati solo sul telefono: impostazioni audio e record. */
class Store(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("simonlemon", Context.MODE_PRIVATE)

    /** Musica di sottofondo attiva. */
    var music: Boolean
        get() = prefs.getBoolean("music", true)
        set(v) = prefs.edit().putBoolean("music", v).apply()

    /** Voce di Simon (sintesi vocale) attiva. */
    var voice: Boolean
        get() = prefs.getBoolean("voice", true)
        set(v) = prefs.edit().putBoolean("voice", v).apply()

    // ------------------------------------------------------------ record
    var highScore: Long
        get() = prefs.getLong("highScore", 0L)
        set(v) = prefs.edit().putLong("highScore", v).apply()

    /** Partite giocate. */
    var games: Int
        get() = prefs.getInt("games", 0)
        set(v) = prefs.edit().putInt("games", v).apply()
}
