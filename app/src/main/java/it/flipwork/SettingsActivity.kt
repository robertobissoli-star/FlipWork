package it.flipwork

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/** Gestione delle foto dei colleghi (sfondi / bumper) e delle frasi del ledwall. */
class SettingsActivity : Activity() {

    private lateinit var store: Store
    private lateinit var photoRow: LinearLayout
    private lateinit var phraseList: LinearLayout
    private val phrases = ArrayList<Phrase>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        phrases.addAll(store.phrases())

        val pad = Ui.dp(this, 16f)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Ui.BG)
            addView(col)
        }

        // ------------------------------------------------------------ foto
        col.addView(Ui.title(this, "Facce dei colleghi"))
        col.addView(Ui.label(this,
            "Ogni foto diventa una faccia che spunta dal buco. Usa foto con il viso al centro. " +
                "Tocca una foto per rinominarla o eliminarla.", 14f, Color.WHITE))
        photoRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        col.addView(HorizontalScrollView(this).apply {
            addView(photoRow)
            setPadding(0, Ui.dp(this@SettingsActivity, 12f), 0, Ui.dp(this@SettingsActivity, 12f))
        })
        col.addView(Ui.button(this, "+ Aggiungi foto") { pickImages() }, fullWidth())
        col.addView(Switch(this).apply {
            text = "Volti in stile cartone animato"
            setTextColor(Color.WHITE)
            textSize = 16f
            isChecked = store.cartoonFaces
            setPadding(0, Ui.dp(this@SettingsActivity, 12f), 0, 0)
            setOnCheckedChangeListener { _, checked -> store.cartoonFaces = checked; refreshPhotos() }
        })

        // ----------------------------------------------------------- frasi
        col.addView(Ui.title(this, "Frasi dei colleghi"))
        col.addView(Ui.label(this,
            "Le frasi compaiono nel fumetto e sul ledwall. Se l'autore ha lo stesso nome di una foto, " +
                "quel collega dice le sue frasi.", 14f, Color.WHITE))
        val author = edit("Autore (es. Mario)", singleLine = true)
        val phrase = edit("Frase ironica", singleLine = false)
        col.addView(author, fullWidth(top = 12f))
        col.addView(phrase, fullWidth(top = 8f))
        col.addView(Ui.button(this, "+ Aggiungi frase", Ui.PINK) {
            val t = phrase.text.toString().trim()
            if (t.isEmpty()) {
                toast("Scrivi prima la frase")
            } else {
                phrases.add(0, Phrase(author.text.toString().trim(), t))
                store.savePhrases(phrases)
                phrase.setText("")
                refreshPhrases()
            }
        }, fullWidth(top = 8f))
        phraseList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(phraseList, fullWidth(top = 12f))
        col.addView(Ui.button(this, "Ripristina frasi di esempio", Color.GRAY) {
            AlertDialog.Builder(this)
                .setMessage("Sostituire le frasi attuali con quelle di esempio?")
                .setPositiveButton("Ripristina") { _, _ ->
                    phrases.clear(); phrases.addAll(Store.DEFAULT_PHRASES)
                    store.savePhrases(phrases); refreshPhrases()
                }
                .setNegativeButton("Annulla", null)
                .show()
        }, fullWidth(top = 16f))

        setContentView(scroll)
        refreshPhotos()
        refreshPhrases()
        cartoonizeMissing()
    }

    /** Disegna in background i volti cartoon delle foto importate prima di questa funzione. */
    private fun cartoonizeMissing() {
        val missing = store.missingCartoons()
        if (missing.isEmpty()) return
        toast("Disegno i volti cartoon...")
        Thread {
            missing.forEach { store.ensureCartoon(it) }
            runOnUiThread { if (!isFinishing) refreshPhotos() }
        }.start()
    }

    // ================================================================ foto
    private fun pickImages() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        @Suppress("DEPRECATION")
        startActivityForResult(i, REQ_PICK)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_PICK || resultCode != RESULT_OK || data == null) return
        val uris = ArrayList<Uri>()
        data.clipData?.let { cd -> for (k in 0 until cd.itemCount) uris.add(cd.getItemAt(k).uri) }
        if (uris.isEmpty()) data.data?.let { uris.add(it) }
        askNamesAndImport(uris, 0)
    }

    /** Chiede il nome del collega per ogni foto, poi la importa. */
    private fun askNamesAndImport(uris: List<Uri>, index: Int) {
        if (index >= uris.size) return
        val input = edit("Nome del collega (facoltativo)", singleLine = true)
        AlertDialog.Builder(this)
            .setTitle("Foto ${index + 1} di ${uris.size}")
            .setView(wrap(input))
            .setPositiveButton("OK") { _, _ ->
                importAsync(uris[index], input.text.toString()) { askNamesAndImport(uris, index + 1) }
            }
            .setNegativeButton("Salta") { _, _ -> askNamesAndImport(uris, index + 1) }
            .setCancelable(false)
            .show()
    }

    private fun importAsync(uri: Uri, name: String, then: () -> Unit) {
        Thread {
            val ok = try {
                val bg = store.importImage(uri, name)
                store.ensureCartoon(bg)
                true
            } catch (e: Exception) {
                false
            }
            runOnUiThread {
                if (!ok) toast("Impossibile leggere l'immagine")
                refreshPhotos()
                then()
            }
        }.start()
    }

    private fun refreshPhotos() {
        photoRow.removeAllViews()
        val list = store.backgrounds()
        if (list.isEmpty()) {
            photoRow.addView(Ui.label(this, "Nessuna foto: dai buchi spunta una talpa cartoon.", 14f, Color.WHITE))
            return
        }
        val size = Ui.dp(this, 96f)
        for (bg in list) {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(Ui.dp(context, 4f), Ui.dp(context, 4f), Ui.dp(context, 4f), Ui.dp(context, 4f))
                background = GradientDrawable().apply {
                    cornerRadius = Ui.dp(context, 10f).toFloat()
                    setColor(Ui.CARD)
                    setStroke(Ui.dp(context, 3f), Ui.INK)
                }
            }
            val img = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageBitmap(thumb(store.faceFile(bg).absolutePath, size))
            }
            box.addView(img, LinearLayout.LayoutParams(size, size))
            box.addView(TextView(this).apply {
                text = bg.name.ifBlank { "(senza nome)" }
                setTextColor(Color.WHITE)
                textSize = 12f
                maxLines = 1
                gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(size, LinearLayout.LayoutParams.WRAP_CONTENT))
            box.setOnClickListener { photoMenu(bg) }
            photoRow.addView(box, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { rightMargin = Ui.dp(this@SettingsActivity, 8f) })
        }
    }

    private fun photoMenu(bg: Background) {
        val items = arrayOf("Rinomina", "Elimina")
        AlertDialog.Builder(this)
            .setTitle(bg.name.ifBlank { "Foto" })
            .setItems(items) { _, which ->
                when (which) {
                    0 -> {
                        val input = edit("Nome del collega", singleLine = true).apply { setText(bg.name) }
                        AlertDialog.Builder(this)
                            .setTitle("Rinomina")
                            .setView(wrap(input))
                            .setPositiveButton("OK") { _, _ -> store.renameBackground(bg, input.text.toString()); refreshPhotos() }
                            .setNegativeButton("Annulla", null)
                            .show()
                    }
                    1 -> AlertDialog.Builder(this)
                        .setMessage("Eliminare questa foto?")
                        .setPositiveButton("Elimina") { _, _ -> store.deleteBackground(bg); refreshPhotos() }
                        .setNegativeButton("Annulla", null)
                        .show()
                }
            }
            .show()
    }

    private fun thumb(path: String, size: Int) = run {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        var s = 1
        while (minOf(o.outWidth, o.outHeight) / (s * 2) >= size) s *= 2
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s })
    }

    // =============================================================== frasi
    private fun refreshPhrases() {
        phraseList.removeAllViews()
        if (phrases.isEmpty()) {
            phraseList.addView(Ui.label(this, "Nessuna frase.", 14f, Color.GRAY))
        }
        for ((i, p) in phrases.withIndex()) {
            val row = TextView(this).apply {
                text = p.display()
                setTextColor(Color.WHITE)
                textSize = 15f
                val pd = Ui.dp(context, 12f)
                setPadding(pd, pd, pd, pd)
                background = GradientDrawable().apply {
                    cornerRadius = Ui.dp(context, 10f).toFloat()
                    setColor(Ui.CARD)
                }
                setOnClickListener { phraseMenu(i) }
            }
            phraseList.addView(row, fullWidth(top = 6f))
        }
    }

    private fun phraseMenu(index: Int) {
        val p = phrases[index]
        AlertDialog.Builder(this)
            .setTitle("Frase")
            .setMessage(p.display())
            .setPositiveButton("Modifica") { _, _ -> editPhrase(index) }
            .setNegativeButton("Elimina") { _, _ ->
                phrases.removeAt(index); store.savePhrases(phrases); refreshPhrases()
            }
            .setNeutralButton("Chiudi", null)
            .show()
    }

    private fun editPhrase(index: Int) {
        val p = phrases[index]
        val a = edit("Autore", singleLine = true).apply { setText(p.author) }
        val t = edit("Frase", singleLine = false).apply { setText(p.text) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(a); addView(t)
        }
        AlertDialog.Builder(this)
            .setTitle("Modifica frase")
            .setView(wrap(box))
            .setPositiveButton("Salva") { _, _ ->
                val txt = t.text.toString().trim()
                if (txt.isNotEmpty()) {
                    phrases[index] = Phrase(a.text.toString().trim(), txt)
                    store.savePhrases(phrases); refreshPhrases()
                }
            }
            .setNegativeButton("Annulla", null)
            .show()
    }

    // ============================================================= helper
    private fun edit(hintText: String, singleLine: Boolean) = EditText(this).apply {
        hint = hintText
        setTextColor(Color.WHITE)
        setHintTextColor(Color.GRAY)
        inputType = if (singleLine) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        isSingleLine = singleLine
        background = GradientDrawable().apply {
            cornerRadius = Ui.dp(context, 10f).toFloat()
            setColor(Ui.CARD)
        }
        val pd = Ui.dp(context, 12f)
        setPadding(pd, pd, pd, pd)
    }

    private fun wrap(v: View) = LinearLayout(this).apply {
        val pd = Ui.dp(context, 20f)
        setPadding(pd, pd / 2, pd, 0)
        addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun fullWidth(top: Float = 0f) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = Ui.dp(this@SettingsActivity, top) }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    companion object {
        private const val REQ_PICK = 42
    }
}
