package com.jonaflow.tv.net

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.content.FileProvider
import com.jonaflow.tv.BuildConfig
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Lightweight OTA updater without Google Play.
 * Checks GitHub Releases `latest/version.json`, downloads APK to cacheDir/updates/update.apk,
 * and installs via silent `su -c pm install -r` (userdebug) or standard FileProvider Intent.
 */
object AppUpdater {
    private const val VERSION_JSON_URL =
        "https://github.com/MorterGalban/FlowJG/releases/download/latest/version.json"
    private const val DEFAULT_APK_URL =
        "https://github.com/MorterGalban/FlowJG/releases/download/latest/JonaFlow.apk"

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var checkedThisSession = false

    fun checkInBackground(activity: Activity) {
        if (checkedThisSession) return
        checkedThisSession = true

        executor.execute {
            try {
                val jsonText = fetchText(VERSION_JSON_URL) ?: return@execute
                val obj = JSONObject(jsonText)
                val remoteCode = obj.optInt("versionCode", 0)
                val remoteName = obj.optString("versionName", remoteCode.toString())
                val apkUrl = obj.optString("apkUrl", DEFAULT_APK_URL).ifBlank { DEFAULT_APK_URL }

                if (remoteCode > BuildConfig.VERSION_CODE) {
                    mainHandler.post {
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            showUpdatePrompt(activity, remoteName, remoteCode, apkUrl)
                        }
                    }
                }
            } catch (_: Exception) {
                // Offline or unreachable: fail silently so TV UX is never interrupted
            }
        }
    }

    private fun showUpdatePrompt(
        activity: Activity,
        remoteName: String,
        remoteCode: Int,
        apkUrl: String
    ) {
        AlertDialog.Builder(activity)
            .setTitle("Actualización disponible")
            .setMessage(
                "Nueva versión de JonaFlow: v$remoteName (código $remoteCode).\n" +
                    "Versión actual: v${BuildConfig.VERSION_NAME} (código ${BuildConfig.VERSION_CODE})."
            )
            .setPositiveButton("Actualizar ahora") { _, _ ->
                downloadAndInstall(activity, apkUrl)
            }
            .setNegativeButton("Más tarde", null)
            .show()
    }

    private fun downloadAndInstall(activity: Activity, apkUrl: String) {
        val progressDialog = AlertDialog.Builder(activity)
            .setTitle("Descargando actualización...")
            .setMessage("0%")
            .setCancelable(false)
            .show()

        executor.execute {
            val updatesDir = File(activity.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(updatesDir, "update.apk")
            try {
                val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15_000
                    readTimeout = 30_000
                }
                conn.connect()
                if (conn.responseCode !in 200..299) {
                    throw RuntimeException("HTTP ${conn.responseCode}")
                }
                val total = conn.contentLength.toLong()
                var downloaded = 0L
                var lastPct = -1

                conn.inputStream.use { input ->
                    FileOutputStream(apkFile).use { output ->
                        val buf = ByteArray(8192)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            downloaded += read
                            if (total > 0) {
                                val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    mainHandler.post {
                                        if (progressDialog.isShowing) {
                                            progressDialog.setMessage("Descargando... $pct%")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                conn.disconnect()

                mainHandler.post {
                    if (progressDialog.isShowing) {
                        progressDialog.setMessage("Instalando actualización...")
                    }
                }

                val installedSilently = trySilentRootInstall(apkFile)
                mainHandler.post {
                    if (progressDialog.isShowing) progressDialog.dismiss()
                    if (!installedSilently && !activity.isFinishing) {
                        launchStandardInstaller(activity, apkFile)
                    }
                }
            } catch (_: Exception) {
                mainHandler.post {
                    if (progressDialog.isShowing) progressDialog.dismiss()
                    if (!activity.isFinishing) {
                        AlertDialog.Builder(activity)
                            .setTitle("Error de actualización")
                            .setMessage("No se pudo descargar el APK. Intenta más tarde.")
                            .setPositiveButton("OK", null)
                            .show()
                    }
                }
            }
        }
    }

    private fun trySilentRootInstall(apkFile: File): Boolean {
        return try {
            val proc = Runtime.getRuntime().exec(
                arrayOf("su", "-c", "pm install -r \"${apkFile.absolutePath}\"")
            )
            proc.waitFor() == 0
        } catch (_: Exception) {
            false
        }
    }

    private fun launchStandardInstaller(activity: Activity, apkFile: File) {
        val uri: Uri = FileProvider.getUriForFile(
            activity,
            "${activity.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        activity.startActivity(intent)
    }

    private fun fetchText(urlStr: String): String? {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 8_000
            readTimeout = 8_000
        }
        return try {
            if (conn.responseCode !in 200..299) null
            else conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
