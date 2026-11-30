package it.simonlemon

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Frasi di Simon. */
class SettingsActivity : Activity() {

    private lateinit var store: Store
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

        // ----------------------------------------------------------- musica
        col.addView(Ui.title(this, "Musica"))
        col.addView(android.widget.Switch(this).apply {
            text = "Musica di sottofondo durante il gioco"
            setTextColor(Color.WHITE)
            textSize = 16f
            isChecked = store.music
            setOnCheckedChangeListener { _, checked -> store.music = checked }
        })

        // ----------------------------------------------------------- frasi
        col.addView(Ui.title(this, "Frasi di Simon"))
        col.addView(Ui.label(this, "Simon le dice nel fumetto quando mangia un limone.", 14f, Color.WHITE))
        val phrase = edit("Nuova frase (es. Che aspro!)")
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
        refreshPhrases()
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

}
