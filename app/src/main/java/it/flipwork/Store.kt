package it.flipwork

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/** Foto di un collega: diventa la faccia che spunta dal buco. */
data class Background(val file: String, val name: String)

/** Frase ironica mostrata nel fumetto e sul ledwall. */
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

    /** Versione cartoon della foto (quadrata, centrata sul viso). */
    fun cartoonFile(bg: Background) = File(bgDir, bg.file + ".toon.png")

    /** Immagine da usare per la faccia: cartoon se attivo e gia' pronto, altrimenti la foto. */
    fun faceFile(bg: Background): File {
        val toon = cartoonFile(bg)
        return if (cartoonFaces && toon.exists()) toon else fileOf(bg)
    }

    /** true = volti dei colleghi disegnati in stile cartone animato. */
    var cartoonFaces: Boolean
        get() = prefs.getBoolean("cartoonFaces", true)
        set(v) = prefs.edit().putBoolean("cartoonFaces", v).apply()

    /**
     * Crea la versione cartoon se manca. Operazione lenta (fino a 1 s):
     * chiamarla fuori dal thread dell'interfaccia. Restituisce true se il file esiste.
     */
    fun ensureCartoon(bg: Background): Boolean {
        val toon = cartoonFile(bg)
        if (toon.exists()) return true
        return try {
            val path = fileOf(bg).absolutePath
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, o)
            var s = 1
            while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= 1200) s *= 2
            val photo = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s })
                ?: return false
            val out = Cartoonizer.cartoonize(photo)
            photo.recycle()
            val tmp = File(bgDir, bg.file + ".toon.tmp")
            FileOutputStream(tmp).use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
            out.recycle()
            tmp.renameTo(toon)
        } catch (e: Throwable) {
            false
        }
    }

    /** Foto senza versione cartoon. */
    fun missingCartoons(): List<Background> = backgrounds().filter { !cartoonFile(it).exists() }

    /** Copia l'immagine scelta nella memoria interna, ridimensionata (lato max 1600 px). */
    fun importImage(uri: Uri, name: String): Background {
        val cr = ctx.contentResolver
        // 1) dimensioni originali
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IllegalArgumentException("immagine non valida")
        // 2) decodifica ridotta (potenza di 2), poi scala fine a lato max 1600 px
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1600) sample *= 2
        val raw = cr.openInputStream(uri).use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw IllegalArgumentException("immagine non valida")
        // 3) rotazione secondo i dati EXIF della fotocamera
        val orientation = try {
            cr.openInputStream(uri).use { s ->
                if (s == null) ExifInterface.ORIENTATION_NORMAL
                else ExifInterface(s).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val scale = minOf(1f, 1600f / maxOf(raw.width, raw.height))
        val m = Matrix().apply { postScale(scale, scale); postRotate(degrees) }
        val bmp = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
        if (bmp !== raw) raw.recycle()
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
        cartoonFile(bg).delete()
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

    /** Record del gioco "Martella il collega". */
    var whackHighScore: Long
        get() = prefs.getLong("whackHighScore", 0L)
        set(v) = prefs.edit().putLong("whackHighScore", v).apply()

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
