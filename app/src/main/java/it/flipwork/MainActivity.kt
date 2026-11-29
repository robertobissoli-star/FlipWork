package it.flipwork

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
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
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF4FC3F7.toInt(), 0xFFB3E5FC.toInt(), 0xFF7CCD48.toInt(), 0xFF4CA032.toInt())
            )
            setPadding(pad, pad, pad, pad)
        }
        root.addView(TextView(this).apply {
            text = "MARTELLA\nIL COLLEGA!"
            textSize = 42f
            typeface = Ui.CARTOON
            setTextColor(Ui.AMBER)
            setShadowLayer(2f, Ui.dp(context, 4f).toFloat(), Ui.dp(context, 4f).toFloat(), Ui.INK)
            gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text = "FlipWork"
            textSize = 20f
            typeface = Ui.CARTOON
            setTextColor(Ui.INK)
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@MainActivity, 4f), 0, Ui.dp(this@MainActivity, 36f))
        })
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            .apply { bottomMargin = Ui.dp(this@MainActivity, 16f) }
        root.addView(Ui.button(this, "Gioca!") { startActivity(Intent(this, GameActivity::class.java)) }, lp)
        root.addView(Ui.button(this, "Facce e frasi dei colleghi", Ui.PINK) {
            startActivity(Intent(this, SettingsActivity::class.java))
        }, lp)
        record = TextView(this).apply {
            textSize = 20f
            typeface = Ui.CARTOON
            setTextColor(Color.WHITE)
            setShadowLayer(1f, Ui.dp(context, 2f).toFloat(), Ui.dp(context, 2f).toFloat(), Ui.INK)
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@MainActivity, 20f), 0, 0)
        }
        root.addView(record)
        root.addView(TextView(this).apply {
            text = "Tocca le facce che spuntano dai buchi.\nHai 60 secondi. Colpi di fila = combo!"
            textSize = 15f
            setTextColor(Color.WHITE)
            setShadowLayer(1f, 2f, 2f, Ui.INK)
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@MainActivity, 20f), 0, 0)
        })
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        val hs = Store(this).whackHighScore
        record.text = "Record: " + NumberFormat.getIntegerInstance(Locale.ITALY).format(hs)
    }
}
