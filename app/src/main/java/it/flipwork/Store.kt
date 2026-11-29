package it.flipwork

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/** Foto di un collega usata come sfondo del tavolo e sui bumper. */
data class Background(val file: String, val name: String)

/** Frase ironica mostrata sul ledwall. */
data class Phrase(val author: String, val text: String) {
    fun display(): String =
        if (author.isBlank()) "«$text»" else "${author.trim()}: «$text»"
}

/** Persistenza semplice: SharedPreferences (JSON) + file interni per le immagini. */
class Store(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("flipwork", Context.MODE_PRIVATE)
    private val bgDir = File(ctx.filesDir, "backgrounds").apply { mkdirs() }

    // ---------- Sfondi ----------
    fun backgrounds(): List<Background> {
        val arr = JSONArray(prefs.getString("backgrounds", "[]"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Background(o.getString("file"), o.optString("name", ""))
        }.filter { File(bgDir, it.file).exists() }
    }

    private fun saveBackgrounds(list: List<Background>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("file", it.file).put("name", it.name)) }
        prefs.edit().putString("backgrounds", arr.toString()).apply()
    }

    fun fileOf(bg: Background) = File(bgDir, bg.file)

    /** Copia l'immagine scelta nella memoria interna, ridimensionata (lato max 1600 px). */
    fun importImage(uri: Uri, name: String): Background {
        val src = ImageDecoder.createSource(ctx.contentResolver, uri)
        val bmp = ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val scale = minOf(1f, 1600f / maxOf(w, h))
            decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val fileName = UUID.randomUUID().toString() + ".jpg"
        FileOutputStream(File(bgDir, fileName)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        bmp.recycle()
        val bg = Background(fileName, name.trim())
        saveBackgrounds(backgrounds() + bg)
        return bg
    }

    fun renameBackground(bg: Background, name: String) {
        saveBackgrounds(backgrounds().map { if (it.file == bg.file) it.copy(name = name.trim()) else it })
    }

    fun deleteBackground(bg: Background) {
        fileOf(bg).delete()
        saveBackgrounds(backgrounds().filter { it.file != bg.file })
        if (selectedBackground == bg.file) selectedBackground = ""
    }

    /** File dello sfondo fisso scelto ("" = primo disponibile / sfondo predefinito). */
    var selectedBackground: String
        get() = prefs.getString("selectedBg", "") ?: ""
        set(v) = prefs.edit().putString("selectedBg", v).apply()

    /** true = cambia sfondo a ogni pallina. */
    var rotateBackground: Boolean
        get() = prefs.getBoolean("rotateBg", true)
        set(v) = prefs.edit().putBoolean("rotateBg", v).apply()

    // ---------- Frasi ----------
    fun phrases(): List<Phrase> {
        val raw = prefs.getString("phrases", null) ?: return DEFAULT_PHRASES
        val arr = JSONArray(raw)
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Phrase(o.optString("author", ""), o.getString("text"))
        }
    }

    fun savePhrases(list: List<Phrase>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("author", it.author).put("text", it.text)) }
        prefs.edit().putString("phrases", arr.toString()).apply()
    }

    // ---------- Record ----------
    var highScore: Long
        get() = prefs.getLong("highScore", 0L)
        set(v) = prefs.edit().putLong("highScore", v).apply()

    var highScoreName: String
        get() = prefs.getString("highScoreName", "") ?: ""
        set(v) = prefs.edit().putString("highScoreName", v).apply()

    companion object {
        val DEFAULT_PHRASES = listOf(
            Phrase("Il Capo", "Lo voglio per ieri"),
            Phrase("", "Questa riunione poteva essere una mail"),
            Phrase("IT", "Hai provato a spegnere e riaccendere?"),
            Phrase("Contabilita'", "La quadratura c'e'... quasi"),
            Phrase("", "Ho risposto a tutti per sbaglio"),
            Phrase("Il Collega", "Non e' il mio ufficio"),
            Phrase("", "Ci aggiorniamo con una call veloce di 2 ore"),
            Phrase("Il Capo", "Facciamo un brainstorming alle 18:55"),
            Phrase("", "Il file finale_definitivo_v7_OK.xlsx"),
            Phrase("Il Collega", "Io l'avevo detto")
        )
    }
}
