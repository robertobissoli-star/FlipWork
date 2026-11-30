package it.simonlemon

import android.app.Activity
import android.app.AlertDialog
import android.app.ProgressDialog
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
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
                intArrayOf(0xFF4FC3F7.toInt(), 0xFFFFF59D.toInt(), 0xFFFFEB3B.toInt(), 0xFF7CB342.toInt())
            )
            setPadding(pad, pad, pad, pad)
        }
        root.addView(HeroTitleView(this, "SIMON LEMON"),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(android.widget.ImageView(this).apply {
            setImageResource(R.drawable.simon_victory)
            adjustViewBounds = true
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(this, 170f)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
        root.addView(TextView(this).apply {
            text = "Tutti i limoni nel cesto... o se li mangia Simon!"
            textSize = 18f
            typeface = Ui.CARTOON
            setTextColor(Ui.INK)
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@MainActivity, 4f), 0, Ui.dp(this@MainActivity, 36f))
        })
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            .apply { bottomMargin = Ui.dp(this@MainActivity, 16f) }
        root.addView(Ui.button(this, "Gioca!") { startActivity(Intent(this, GameActivity::class.java)) }, lp)
        root.addView(Ui.button(this, "Impostazioni audio", Ui.PINK) {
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
        root.addView(Ui.button(this, "Cerca aggiornamenti", 0xFF90CAF9.toInt()) { checkUpdate(manual = true) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = Ui.dp(this@MainActivity, 20f) })
        root.addView(TextView(this).apply {
            text = "Trascina all'indietro come una fionda e rilascia.\n60 secondi. Oltre 3 limoni mangiati, Simon esplode!"
            textSize = 15f
            setTextColor(Color.WHITE)
            setShadowLayer(1f, 2f, 2f, Ui.INK)
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@MainActivity, 20f), 0, 0)
        })
        root.addView(TextView(this).apply {
            text = "Versione ${BuildConfig.VERSION_NAME}"
            textSize = 12f
            setTextColor(Ui.INK)
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@MainActivity, 12f), 0, 0)
        })
        setContentView(root)
        Ui.applySafeInsets(root)
        if (savedInstanceState == null) checkUpdate(manual = false)
    }

    // ============================================================ aggiornamenti
    /** Controlla se su GitHub c'e' una versione piu' recente. manual=false: nessun messaggio se e' tutto aggiornato. */
    private fun checkUpdate(manual: Boolean) {
        if (manual) toast("Controllo aggiornamenti...")
        Thread {
            val result = try { Result.success(Updater.check()) } catch (e: Exception) { Result.failure(e) }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                val rel = result.getOrNull()
                when {
                    result.isFailure -> if (manual) toast("Impossibile controllare: verificare la connessione")
                    rel == null || rel.versionCode <= Updater.currentVersion ->
                        if (manual) toast("Hai gia' l'ultima versione (${BuildConfig.VERSION_NAME})")
                    else -> offerUpdate(rel)
                }
            }
        }.start()
    }

    private fun offerUpdate(rel: Updater.Release) {
        val notes = rel.notes.lines().filter { it.isNotBlank() }.take(8).joinToString("\n")
        AlertDialog.Builder(this)
            .setTitle("Nuova versione disponibile")
            .setMessage("Versione installata: ${Updater.currentVersion}\nNuova versione: ${rel.versionCode}" +
                (if (notes.isNotBlank()) "\n\n$notes" else ""))
            .setPositiveButton("Aggiorna") { _, _ -> startUpdate(rel) }
            .setNegativeButton("Non ora", null)
            .show()
    }

    private fun startUpdate(rel: Updater.Release) {
        if (!Updater.canInstall(this)) {
            AlertDialog.Builder(this)
                .setTitle("Permesso necessario")
                .setMessage("Per aggiornare, consenti a Simon Lemon di installare app.\n\n" +
                    "1. Premi \"Apri impostazioni\".\n2. Attiva \"Consenti da questa fonte\".\n" +
                    "3. Torna indietro e premi di nuovo \"Cerca aggiornamenti\".")
                .setPositiveButton("Apri impostazioni") { _, _ ->
                    startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
                }
                .setNegativeButton("Annulla", null)
                .show()
            return
        }
        @Suppress("DEPRECATION")
        val dlg = ProgressDialog(this).apply {
            setTitle("Download aggiornamento")
            setProgressStyle(ProgressDialog.STYLE_HORIZONTAL)
            max = 100
            setCancelable(false)
            show()
        }
        Thread {
            try {
                val apk = Updater.download(this, rel) { pct ->
                    runOnUiThread {
                        @Suppress("DEPRECATION")
                        if (pct >= 0) { dlg.isIndeterminate = false; dlg.progress = pct } else dlg.isIndeterminate = true
                    }
                }
                runOnUiThread { dlg.dismiss() }
                Updater.install(this, apk)
            } catch (e: Exception) {
                runOnUiThread {
                    dlg.dismiss()
                    toast("Aggiornamento non riuscito: ${e.message}")
                }
            }
        }.start()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    override fun onResume() {
        super.onResume()
        val hs = Store(this).highScore
        record.text = "Record: " + NumberFormat.getIntegerInstance(Locale.ITALY).format(hs) + " limoni"
    }
}
