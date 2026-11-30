package it.kappaman

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import kotlin.math.min

/** Volto di Kappaman e frasi del supereroe. */
class SettingsActivity : Activity() {

    private lateinit var store: Store
    private lateinit var preview: ImageView
    private lateinit var previewLabel: TextView
    private lateinit var phraseList: LinearLayout
    private val phrases = ArrayList<String>()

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

        // ------------------------------------------------------------ volto
        col.addView(Ui.title(this, "Volto di Kappaman"))
        col.addView(Ui.label(this,
            "Scegli una foto dalla galleria, poi tocca il volto da dare al supereroe. " +
                "La foto resta solo su questo telefono.", 14f, Color.WHITE))
        val size = Ui.dp(this, 160f)
        preview = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Ui.CARD)
                setStroke(Ui.dp(context, 4f), Ui.INK)
            }
            clipToOutline = true
            outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
        }
        col.addView(preview, LinearLayout.LayoutParams(size, size).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = Ui.dp(this@SettingsActivity, 16f)
        })
        previewLabel = Ui.label(this, "", 14f, Color.WHITE).apply { gravity = Gravity.CENTER }
        col.addView(previewLabel, fullWidth(top = 6f))
        col.addView(Ui.button(this, "Scegli foto del volto") { pickImage() }, fullWidth(top = 12f))
        col.addView(Ui.button(this, "Cambia volto nella stessa foto", 0xFF90CAF9.toInt()) {
            if (store.hasPhoto) showFacePicker() else toast("Scegli prima una foto")
        }, fullWidth(top = 10f))
        col.addView(Switch(this).apply {
            text = "Volto in stile cartone animato"
            setTextColor(Color.WHITE)
            textSize = 16f
            isChecked = store.cartoonFaces
            setPadding(0, Ui.dp(this@SettingsActivity, 12f), 0, 0)
            setOnCheckedChangeListener { _, checked -> store.cartoonFaces = checked; refreshPreview() }
        })

        // ----------------------------------------------------------- frasi
        col.addView(Ui.title(this, "Frasi di Kappaman"))
        col.addView(Ui.label(this, "Kappaman le dice nel fumetto mentre combatte.", 14f, Color.WHITE))
        val phrase = edit("Nuova frase (es. Arrendetevi, lettere ribelli!)")
        col.addView(phrase, fullWidth(top = 12f))
        col.addView(Ui.button(this, "+ Aggiungi frase", Ui.PINK) {
            val t = phrase.text.toString().trim()
            if (t.isEmpty()) toast("Scrivi prima la frase")
            else {
                phrases.add(0, t); store.savePhrases(phrases)
                phrase.setText(""); refreshPhrases()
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
        refreshPreview()
        refreshPhrases()
    }

    // ================================================================ volto
    private fun pickImage() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        @Suppress("DEPRECATION")
        startActivityForResult(i, REQ_PICK)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != REQ_PICK || resultCode != RESULT_OK || uri == null) return
        toast("Carico la foto...")
        Thread {
            val ok = try { store.importPhoto(uri); true } catch (e: Exception) { false }
            runOnUiThread {
                if (!ok) toast("Impossibile leggere l'immagine")
                else showFacePicker()
                refreshPreview()
            }
        }.start()
    }

    /** Mostra la foto: l'utente tocca il volto da usare. */
    private fun showFacePicker() {
        val photo = store.loadPhotoForPicking() ?: return
        var dialog: AlertDialog? = null
        val picker = FacePickView(this, photo) { x, y ->
            dialog?.dismiss()
            makeFace(x, y)
        }
        dialog = AlertDialog.Builder(this)
            .setTitle("Tocca il volto di Kappaman")
            .setView(picker)
            .setNegativeButton("Annulla", null)
            .setOnDismissListener { photo.recycle() }
            .show()
    }

    private fun makeFace(x: Float, y: Float) {
        previewLabel.text = "Disegno il volto..."
        Thread {
            val ok = store.makeHeroFace(x, y)
            runOnUiThread {
                if (!ok) toast("Impossibile creare il volto")
                refreshPreview()
            }
        }.start()
    }

    private fun refreshPreview() {
        val f = store.heroFaceFile()
        if (f == null) {
            preview.setImageDrawable(null)
            previewLabel.text = if (store.hasPhoto) "Tocca \"Cambia volto\" e scegli il volto" else "Nessuna foto: volto cartoon predefinito"
        } else {
            preview.setImageBitmap(BitmapFactory.decodeFile(f.absolutePath))
            previewLabel.text = if (store.cartoonFaces) "Volto cartoon" else "Volto originale"
        }
    }

    // ================================================================ frasi
    private fun refreshPhrases() {
        phraseList.removeAllViews()
        if (phrases.isEmpty()) phraseList.addView(Ui.label(this, "Nessuna frase.", 14f, Color.WHITE))
        for ((i, p) in phrases.withIndex()) {
            val row = TextView(this).apply {
                text = "«$p»"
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
        AlertDialog.Builder(this)
            .setTitle("Frase")
            .setMessage(phrases[index])
            .setPositiveButton("Modifica") { _, _ -> editPhrase(index) }
            .setNegativeButton("Elimina") { _, _ ->
                phrases.removeAt(index); store.savePhrases(phrases); refreshPhrases()
            }
            .setNeutralButton("Chiudi", null)
            .show()
    }

    private fun editPhrase(index: Int) {
        val t = edit("Frase").apply { setText(phrases[index]) }
        AlertDialog.Builder(this)
            .setTitle("Modifica frase")
            .setView(wrap(t))
            .setPositiveButton("Salva") { _, _ ->
                val txt = t.text.toString().trim()
                if (txt.isNotEmpty()) { phrases[index] = txt; store.savePhrases(phrases); refreshPhrases() }
            }
            .setNegativeButton("Annulla", null)
            .show()
    }

    // ============================================================= helper
    private fun edit(hintText: String) = EditText(this).apply {
        hint = hintText
        setTextColor(Color.WHITE)
        setHintTextColor(Color.LTGRAY)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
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

/** Mostra la foto intera; al tocco restituisce il punto toccato in coordinate della foto. */
@SuppressLint("ViewConstructor")
class FacePickView(ctx: Context, private val photo: Bitmap, private val onPick: (Float, Float) -> Unit) : View(ctx) {
    private val dst = RectF()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val hint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; setShadowLayer(4f, 0f, 0f, Color.BLACK)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = (w.toFloat() * photo.height / photo.width).toInt()
        val maxH = (resources.displayMetrics.heightPixels * 0.6f).toInt()
        setMeasuredDimension(w, min(h, maxH))
    }

    override fun onDraw(canvas: Canvas) {
        val k = min(width.toFloat() / photo.width, height.toFloat() / photo.height)
        val dw = photo.width * k
        val dh = photo.height * k
        dst.set((width - dw) / 2f, (height - dh) / 2f, (width + dw) / 2f, (height + dh) / 2f)
        canvas.drawBitmap(photo, null, dst, paint)
        hint.textSize = width * 0.045f
        canvas.drawText("Tocca il volto", width / 2f, dst.bottom - hint.textSize * 0.6f, hint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP && dst.width() > 0f && dst.contains(event.x, event.y)) {
            val x = (event.x - dst.left) / dst.width() * photo.width
            val y = (event.y - dst.top) / dst.height() * photo.height
            onPick(x, y)
        }
        return true
    }
}
