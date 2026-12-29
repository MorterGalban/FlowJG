package com.jonaflow.tv.ui

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.util.DisplayMetrics
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.jonaflow.tv.R
import java.io.File
import java.util.Locale

class TvInfoActivity : AppCompatActivity() {

    private lateinit var tvRamSummary: TextView
    private lateinit var pbRam: ProgressBar
    private lateinit var tvHeapDetail: TextView
    private lateinit var tvStorageSummary: TextView
    private lateinit var pbStorage: ProgressBar
    private lateinit var tvStorageDetail: TextView
    private lateinit var tvSystemSpecs: TextView
    private lateinit var tvCleanStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_tv_info)

        tvRamSummary = findViewById(R.id.tvRamSummary)
        pbRam = findViewById(R.id.pbRam)
        tvHeapDetail = findViewById(R.id.tvHeapDetail)
        tvStorageSummary = findViewById(R.id.tvStorageSummary)
        pbStorage = findViewById(R.id.pbStorage)
        tvStorageDetail = findViewById(R.id.tvStorageDetail)
        tvSystemSpecs = findViewById(R.id.tvSystemSpecs)
        tvCleanStatus = findViewById(R.id.tvCleanStatus)

        val btnRefresh: Button = findViewById(R.id.btnRefreshInfo)
        val btnClean: Button = findViewById(R.id.btnCleanRam)
        val btnBack: Button = findViewById(R.id.btnBackInfo)

        FocusAnimHelper.attachFocusScale(btnRefresh, btnClean, btnBack)

        btnRefresh.setOnClickListener {
            tvCleanStatus.text = "Diagnóstico actualizado."
            refreshDiagnostics()
        }

        btnClean.setOnClickListener {
            val freedBytes = cleanCachesAndSuggestGc()
            val freedKb = freedBytes / 1024L
            tvCleanStatus.text = "Caché limpiada (${freedKb} KB liberados) + GC solicitado."
            refreshDiagnostics()
        }

        btnBack.setOnClickListener { finish() }

        btnRefresh.requestFocus()
        refreshDiagnostics()
    }

    private fun refreshDiagnostics() {
        updateRamInfo()
        updateStorageInfo()
        updateSystemSpecs()
    }

    private fun updateRamInfo() {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val totalMb = memInfo.totalMem / (1024L * 1024L)
        val availMb = memInfo.availMem / (1024L * 1024L)
        val usedMb = (totalMb - availMb).coerceAtLeast(0L)
        val pct = if (totalMb > 0) ((usedMb * 100L) / totalMb).toInt() else 0

        tvRamSummary.text = String.format(
            Locale.US,
            "Usada: %d MB / %d MB  (Libre: %d MB)",
            usedMb,
            totalMb,
            availMb
        )
        pbRam.progress = pct

        val rt = Runtime.getRuntime()
        val heapMaxMb = rt.maxMemory() / (1024L * 1024L)
        val heapUsedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)
        tvHeapDetail.text = String.format(
            Locale.US,
            "Heap VM app: %d MB en uso / %d MB máximo · LowMemory: %s",
            heapUsedMb,
            heapMaxMb,
            if (memInfo.lowMemory) "Sí" else "No"
        )
    }

    private fun updateStorageInfo() {
        val stat = StatFs(Environment.getDataDirectory().path)
        val totalBytes = stat.totalBytes
        val availBytes = stat.availableBytes
        val usedBytes = (totalBytes - availBytes).coerceAtLeast(0L)

        val gb = 1024.0 * 1024.0 * 1024.0
        val totalGb = totalBytes / gb
        val usedGb = usedBytes / gb
        val availGb = availBytes / gb
        val pct = if (totalBytes > 0) ((usedBytes * 100L) / totalBytes).toInt() else 0

        tvStorageSummary.text = String.format(
            Locale.US,
            "Usado: %.2f GB / %.2f GB  (Libre: %.2f GB)",
            usedGb,
            totalGb,
            availGb
        )
        pbStorage.progress = pct

        val jonaDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "JonaFlow"
        )
        tvStorageDetail.text = "Carpeta externa: ${jonaDir.absolutePath}"
    }

    private fun updateSystemSpecs() {
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(dm)

        val cores = Runtime.getRuntime().availableProcessors()
        val abi = Build.SUPPORTED_ABIS.joinToString(", ")
        val cpuModel = readCpuHardware()
        val maxFreqMhz = readCpuMaxFreqMhz()

        tvSystemSpecs.text = buildString {
            appendLine("Modelo: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · Build: ${Build.TYPE}")
            appendLine("CPU: $cpuModel")
            appendLine("Núcleos: $cores · Frecuencia máx: $maxFreqMhz")
            appendLine("ABI soportadas: $abi")
            append("Pantalla: ${dm.widthPixels}x${dm.heightPixels} px · ${dm.densityDpi} dpi")
        }
    }

    private fun readCpuHardware(): String {
        return try {
            val lines = File("/proc/cpuinfo").readLines()
            val hw = lines.firstOrNull { it.startsWith("Hardware") }?.substringAfter(":")?.trim()
            val model = lines.firstOrNull { it.startsWith("model name") || it.startsWith("Processor") }
                ?.substringAfter(":")?.trim()
            hw ?: model ?: "ARM"
        } catch (_: Exception) {
            "ARM"
        }
    }

    private fun readCpuMaxFreqMhz(): String {
        return try {
            val raw = File("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq").readText().trim()
            val khz = raw.toLongOrNull() ?: return "N/D"
            "${khz / 1000L} MHz"
        } catch (_: Exception) {
            "N/D"
        }
    }

    private fun cleanCachesAndSuggestGc(): Long {
        var freed = 0L
        freed += deleteDirContents(cacheDir)
        externalCacheDir?.let { freed += deleteDirContents(it) }
        System.gc()
        return freed
    }

    private fun deleteDirContents(dir: File): Long {
        var bytes = 0L
        val children = dir.listFiles() ?: return 0L
        for (child in children) {
            if (child.isDirectory) {
                bytes += deleteDirContents(child)
                child.delete()
            } else {
                val len = child.length()
                if (child.delete()) bytes += len
            }
        }
        return bytes
    }
}
