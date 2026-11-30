package it.simonlemon

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory

/**
 * Immagini di Simon ritagliate dal mockup (res/drawable, generate con tools/extract_sprites.py).
 * Tutte le pose hanno la stessa scala: l'altezza di simon_front corrisponde a Simon in piedi.
 */
class Sprites(res: Resources) {
    private fun load(res: Resources, id: Int): Bitmap =
        BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false })

    val front: Bitmap = load(res, R.drawable.simon_front)
    val throwing: Bitmap = load(res, R.drawable.simon_throw)
    val pickup: Bitmap = load(res, R.drawable.simon_pickup)
    val run: Bitmap = load(res, R.drawable.simon_run)       // passo: piede a terra
    val jump: Bitmap = load(res, R.drawable.simon_jump)     // passo: in volo
    val side: Bitmap = load(res, R.drawable.simon_side)     // profilo: partenza e frenata
    val victory: Bitmap = load(res, R.drawable.simon_victory)
    val death: Bitmap = load(res, R.drawable.simon_death)
    val lemon: Bitmap = load(res, R.drawable.lemon)
    val lemonHalf: Bitmap = load(res, R.drawable.lemon_half)
    val star: Bitmap = load(res, R.drawable.fx_star)

    fun recycle() {
        listOf(front, throwing, pickup, run, jump, side, victory, death, lemon, lemonHalf, star).forEach { it.recycle() }
    }
}
