package it.kappaman

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream

/**
 * Dati dell'app, salvati solo sul telefono:
 * - foto del volto di Kappaman (originale, ritaglio e versione cartoon);
 * - frasi di Kappaman;
 * - record.
 */
class Store(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("kappaman", Context.MODE_PRIVATE)
    private val dir = File(ctx.filesDir, "hero").apply { mkdirs() }

    private val photoFile = File(dir, "photo.jpg")
    private val plainFile = File(dir, "face.png")
    private val toonFile = File(dir, "face_toon.png")

    // ------------------------------------------------------------ volto
    val hasPhoto: Boolean get() = photoFile.exists()

    /** Immagine del volto da usare in gioco (null = volto cartoon predefinito). */
    fun heroFaceFile(): File? = when {
        cartoonFaces && toonFile.exists() -> toonFile
        plainFile.exists() -> plainFile
        else -> null
    }

    /** true = volto disegnato in stile cartone animato. */
    var cartoonFaces: Boolean
        get() = prefs.getBoolean("cartoonFaces", true)
        set(v) = prefs.edit().putBoolean("cartoonFaces", v).apply()

    /** Copia la foto scelta (raddrizzata secondo EXIF, lato max 1600 px). */
    fun importPhoto(uri: Uri) {
        val cr = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IllegalArgumentException("immagine non valida")
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1600) sample *= 2
        val raw = cr.openInputStream(uri).use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw IllegalArgumentException("immagine non valida")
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
        FileOutputStream(photoFile).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bmp.recycle()
        plainFile.delete()
        toonFile.delete()
    }

    /**
     * Foto per la scelta del volto, lato max 1200 px.
     * Le coordinate del tocco si riferiscono a questa immagine.
     */
    fun loadPhotoForPicking(): Bitmap? {
        if (!photoFile.exists()) return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(photoFile.absolutePath, o)
        var s = 1
        while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= 1200) s *= 2
        return BitmapFactory.decodeFile(photoFile.absolutePath, BitmapFactory.Options().apply { inSampleSize = s })
    }

    /** Crea ritaglio e volto cartoon centrati sul volto toccato in (x, y). Operazione lenta: fuori dal thread UI. */
    fun makeHeroFace(x: Float, y: Float): Boolean {
        val photo = loadPhotoForPicking() ?: return false
        return try {
            val face = Cartoonizer.faceAt(photo, x, y)
            save(Cartoonizer.plainFace(photo, face), plainFile)
            save(Cartoonizer.cartoonize(photo, face), toonFile)
            true
        } catch (e: Throwable) {
            false
        } finally {
            photo.recycle()
        }
    }

    fun deletePhoto() {
        photoFile.delete(); plainFile.delete(); toonFile.delete()
    }

    private fun save(bmp: Bitmap, target: File) {
        val tmp = File(dir, target.name + ".tmp")
        FileOutputStream(tmp).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        tmp.renameTo(target)
    }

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

    // ------------------------------------------------------------ record
    var highScore: Long
        get() = prefs.getLong("highScore", 0L)
        set(v) = prefs.edit().putLong("highScore", v).apply()

    /** Partite vinte (600.000 punti raggiunti). */
    var wins: Int
        get() = prefs.getInt("wins", 0)
        set(v) = prefs.edit().putInt("wins", v).apply()

    /** Tempo migliore per vincere, in secondi (0 = nessuna vittoria). */
    var bestWinSeconds: Int
        get() = prefs.getInt("bestWinSeconds", 0)
        set(v) = prefs.edit().putInt("bestWinSeconds", v).apply()

    companion object {
        val DEFAULT_PHRASES = listOf(
            "K come KABOOM!",
            "Nessuna K restera' in piedi!",
            "Mostri K? K.O.!",
            "Vi rimetto in ordine alfabetico!",
            "Questa citta' ha bisogno di me!",
            "Per la giustizia... e per il caffe'!",
            "Volare e' il mio lavoro!",
            "Arrendetevi, lettere ribelli!",
            "Oggi si chiude in K.O.!",
            "Kappaman non dorme mai!"
        )
    }
}
