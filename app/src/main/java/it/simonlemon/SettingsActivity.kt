package it.simonlemon

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch

/** Impostazioni: musica di sottofondo e voce di Simon. */
class SettingsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store(this)
        val pad = Ui.dp(this, 16f)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        col.addView(Ui.title(this, "Audio"))
        col.addView(switch("Musica di sottofondo durante il gioco", store.music) { store.music = it })
        col.addView(switch("Voce di Simon (\"Oh oh... scorreggio!\")", store.voice) { store.voice = it })
        col.addView(Ui.label(this,
            "La voce usa la sintesi vocale del telefono. Se la lingua italiana non e' installata, " +
                "Simon parla solo nel fumetto.", 14f, Color.WHITE).apply {
            setPadding(0, Ui.dp(this@SettingsActivity, 12f), 0, 0)
        })
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Ui.BG)
            addView(col)
        }
        setContentView(scroll)
        Ui.applySafeInsets(scroll)
    }

    private fun switch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) = Switch(this).apply {
        text = label
        setTextColor(Color.WHITE)
        textSize = 16f
        isChecked = checked
        setPadding(0, Ui.dp(this@SettingsActivity, 12f), 0, 0)
        setOnCheckedChangeListener { _, on -> onChange(on) }
    }
}
