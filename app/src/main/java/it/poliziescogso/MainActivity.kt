package it.poliziescogso

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.ProgressDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast

/**
 * Poliziesco G.S.O. per Android.
 * Il gioco e' la versione web (cartella docs/ del progetto), inclusa nell'app e
 * mostrata a schermo intero: funziona senza connessione ed e' identica alla versione web.
 */
class MainActivity : Activity() {
    private lateinit var web: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        web = WebView(this).apply {
            setBackgroundColor(Color.rgb(26, 35, 126))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true                  // record e impostazioni (localStorage)
            settings.mediaPlaybackRequiresUserGesture = false  // musica ed effetti sonori
            webViewClient = object : WebViewClient() {
                // i link esterni (es. il libro) si aprono nel browser
                @Deprecated("Deprecated in Java")
                override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                    if (url.startsWith("file:")) return false
                    openExternal(url)
                    return true
                }
            }
            webChromeClient = WebChromeClient()
            addJavascriptInterface(Bridge(), "AndroidBridge")
            loadUrl("file:///android_asset/index.html")
        }
        val frame = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(web)
        }
        setContentView(frame)
        Ui.applySafeInsets(frame, cutoutOnly = true)   // il gioco resta fuori dal foro della fotocamera
        hideSystemBars()
        if (savedInstanceState == null) checkUpdate()
    }

    /** Funzioni del telefono richiamabili dal gioco (window.AndroidBridge). */
    inner class Bridge {
        @JavascriptInterface
        fun openUrl(url: String) = runOnUiThread { openExternal(url) }

        @Suppress("DEPRECATION")
        @JavascriptInterface
        fun vibrate(ms: Int) {
            try {
                val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                val t = ms.toLong().coerceIn(1, 500)
                if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(t, VibrationEffect.DEFAULT_AMPLITUDE))
                else v.vibrate(t)
            } catch (e: Exception) { /* vibrazione non disponibile */ }
        }
    }

    private fun openExternal(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            toast("Nessun browser disponibile per aprire il link")
        }
    }

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        }
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
        web.resumeTimers()
        hideSystemBars()
    }

    override fun onPause() {
        web.onPause()
        web.pauseTimers()
        super.onPause()
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }

    // ============================================================ aggiornamenti
    /** Controlla in silenzio se su GitHub c'e' una versione piu' recente. */
    private fun checkUpdate() {
        Thread {
            val rel = try { Updater.check() } catch (e: Exception) { null }
            runOnUiThread {
                if (!isFinishing && rel != null && rel.versionCode > Updater.currentVersion) offerUpdate(rel)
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
                .setMessage("Per aggiornare, consenti a Poliziesco G.S.O. di installare app.\n\n" +
                    "1. Premi \"Apri impostazioni\".\n2. Attiva \"Consenti da questa fonte\".\n" +
                    "3. Torna nel gioco: al prossimo avvio l'app propone di nuovo l'aggiornamento.")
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
}
