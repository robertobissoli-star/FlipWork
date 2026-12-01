package it.poliziescogso

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Aggiornamento dell'app dalle Release pubbliche di GitHub.
 *
 * 1. check():    legge l'ultima Release (tag "vN", N = numero di versione).
 * 2. download(): scarica l'APK nella cache dell'app.
 * 3. install():  passa l'APK al programma di installazione di Android.
 */
object Updater {

    data class Release(val versionCode: Int, val name: String, val notes: String, val apkUrl: String)

    private const val TIMEOUT_MS = 15000

    /** Versione installata. */
    val currentVersion: Int get() = BuildConfig.VERSION_CODE

    /** Restituisce l'ultima Release, oppure null se non c'e'. Eseguire fuori dal thread UI. */
    fun check(): Release? {
        val url = URL("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest")
        val con = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "PoliziescoGSO-app")
        }
        try {
            if (con.responseCode == 404) return null
            if (con.responseCode != 200) throw IllegalStateException("HTTP ${con.responseCode}")
            val json = JSONObject(con.inputStream.bufferedReader().use { it.readText() })
            val tag = json.optString("tag_name", "")
            val code = tag.trimStart('v', 'V').toIntOrNull() ?: return null
            val assets = json.optJSONArray("assets") ?: return null
            var apk: String? = null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                    apk = a.optString("browser_download_url"); break
                }
            }
            if (apk.isNullOrBlank()) return null
            return Release(code, json.optString("name", tag), json.optString("body", ""), apk)
        } finally {
            con.disconnect()
        }
    }

    /** Scarica l'APK. progress riceve valori da 0 a 100 (-1 se la dimensione non e' nota). */
    fun download(ctx: Context, release: Release, progress: (Int) -> Unit): File {
        val out = File(ctx.cacheDir, "update.apk")
        var link = release.apkUrl
        // GitHub reindirizza verso il server dei file: si seguono i reindirizzamenti a mano.
        repeat(5) {
            val con = (URL(link).openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "PoliziescoGSO-app")
            }
            try {
                val code = con.responseCode
                if (code in 300..399) {
                    link = con.getHeaderField("Location") ?: throw IllegalStateException("reindirizzamento senza destinazione")
                    return@repeat
                }
                if (code != 200) throw IllegalStateException("HTTP $code")
                val total = con.contentLength.toLong()
                var done = 0L
                var lastPct = -2
                con.inputStream.use { input ->
                    FileOutputStream(out).use { output ->
                        val buf = ByteArray(32 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            done += n
                            val pct = if (total > 0) (done * 100 / total).toInt() else -1
                            if (pct != lastPct) { lastPct = pct; progress(pct) }
                        }
                    }
                }
                if (total > 0 && done != total) throw IllegalStateException("download incompleto")
                return out
            } finally {
                con.disconnect()
            }
        }
        throw IllegalStateException("troppi reindirizzamenti")
    }

    /** true se Android permette a questa app di installare APK (Android 8+ lo chiede all'utente). */
    fun canInstall(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ctx.packageManager.canRequestPackageInstalls()

    /** Avvia l'installazione: Android mostra la richiesta di conferma. */
    fun install(ctx: Context, apk: File) {
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(ctx.packageName)
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            FileInputStream(apk).use { input ->
                session.openWrite("poliziesco-gso.apk", 0, apk.length()).use { output ->
                    input.copyTo(output)
                    session.fsync(output)
                }
            }
            val intent = Intent(ctx, InstallReceiver::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            val pi = PendingIntent.getBroadcast(ctx, sessionId, intent, flags)
            session.commit(pi.intentSender)
        }
    }
}

/** Riceve l'esito dell'installazione e apre la richiesta di conferma di Android. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(confirm)
            }
            PackageInstaller.STATUS_SUCCESS -> {
                Toast.makeText(context, "Aggiornamento installato", Toast.LENGTH_LONG).show()
            }
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "errore sconosciuto"
                Toast.makeText(context, "Aggiornamento non riuscito: $msg", Toast.LENGTH_LONG).show()
            }
        }
    }
}
