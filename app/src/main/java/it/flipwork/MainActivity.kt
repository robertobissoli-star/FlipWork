package it.flipwork

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import java.text.NumberFormat
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var record: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = Ui.dp(this, 28f)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Ui.BG)
            setPadding(pad, pad, pad, pad)
        }
        root.addView(TextView(this).apply {
            text = "FLIPWORK"
            textSize = 46f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(Ui.AMBER)
            gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text = "Il flipper dell'ufficio"
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, Ui.dp(this@MainActivity, 36f))
        })
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            .apply { bottomMargin = Ui.dp(this@MainActivity, 16f) }
        root.addView(Ui.button(this, "Gioca") { startActivity(Intent(this, GameActivity::class.java)) }, lp)
        root.addView(Ui.button(this, "Foto e frasi dei colleghi", Ui.PINK) {
            startActivity(Intent(this, SettingsActivity::class.java))
        }, lp)
        record = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@MainActivity, 24f), 0, 0)
        }
        root.addView(record)
        root.addView(TextView(this).apply {
            text = "Comandi: tocca a sinistra o a destra per i flipper.\nTieni premuto e rilascia per lanciare la pallina."
            textSize = 13f
            setTextColor(Color.GRAY)
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@MainActivity, 24f), 0, 0)
        })
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        val hs = Store(this).highScore
        record.text = "Record: " + NumberFormat.getIntegerInstance(Locale.ITALY).format(hs)
    }
}
