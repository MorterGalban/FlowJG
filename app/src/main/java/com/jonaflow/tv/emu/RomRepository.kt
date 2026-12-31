package com.jonaflow.tv.emu

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
import android.util.LruCache
import org.json.JSONArray
import java.io.File
import java.util.Locale
import java.util.zip.ZipInputStream

data class RomEntry(
    val id: String,
    val title: String,
    val console: String, // "SNES" or "NES"
    val romFileName: String,
    val isAsset: Boolean,
    val externalRomPath: String?,
    val assetImgName: String?,
    val externalImgPath: String?
)

/**
 * Loads ROM catalog from assets/roms_manifest.json + Download/JonaFlow/ROMs/
 * and caches covers in a 5 MB RGB_565 LruCache without Glide/Coil.
 */
object RomRepository {

    private val snesExts = setOf("smc", "sfc", "fig")
    private val nesExts = setOf("nes")
    private val gbaExts = setOf("gba")
    private val imgExts = listOf("webp", "jpg", "jpeg", "png")

    // 5 MB LruCache for RGB_565 cover bitmaps
    private val coverCache = object : LruCache<String, Bitmap>(5 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun clearCoverCache() {
        coverCache.evictAll()
    }

    fun loadCatalog(context: Context): List<RomEntry> {
        val list = ArrayList<RomEntry>()

        // 1. Read bundled assets/roms_manifest.json
        try {
            val jsonStr = context.assets.open("roms_manifest.json").bufferedReader().use { it.readText() }
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val rom = obj.getString("archivo_rom")
                val img = if (obj.isNull("archivo_img")) null else obj.optString("archivo_img", "")
                val console = obj.getString("consola")
                val title = obj.getString("titulo_limpio")
                list.add(
                    RomEntry(
                        id = "asset:$rom",
                        title = title,
                        console = console,
                        romFileName = rom,
                        isAsset = true,
                        externalRomPath = null,
                        assetImgName = img?.takeIf { it.isNotBlank() },
                        externalImgPath = null
                    )
                )
            }
        } catch (_: Exception) {
        }

        // 2. Scan Download/JonaFlow/ROMs/ and Download/JonaFlow/imgs/
        val jonaRoot = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "JonaFlow"
        )
        val extRomsDir = File(jonaRoot, "ROMs")
        val extImgsDir = File(jonaRoot, "imgs")

        val extImgMap = HashMap<String, String>()
        extImgsDir.listFiles()?.forEach { f ->
            if (f.isFile && f.extension.lowercase(Locale.US) in imgExts) {
                val stem = f.nameWithoutExtension.lowercase(Locale.US)
                extImgMap[stem] = f.absolutePath
                for (suffix in listOf(".nes", ".sfc", ".smc", ".fig")) {
                    if (stem.endsWith(suffix)) {
                        extImgMap[stem.removeSuffix(suffix)] = f.absolutePath
                    }
                }
            }
        }

        val extFiles = ArrayList<File>()
        extRomsDir.listFiles()?.forEach { f ->
            if (f.isFile) extFiles.add(f)
            else if (f.isDirectory) {
                f.listFiles()?.filter { it.isFile }?.let { extFiles.addAll(it) }
            }
        }
        extFiles.sortedBy { it.name.lowercase(Locale.US) }.forEach { f ->
            if (f.length() == 0L) return@forEach
            val console = detectConsole(f) ?: return@forEach
            val matchImg = extImgMap[f.name.lowercase(Locale.US)]
                ?: extImgMap[f.nameWithoutExtension.lowercase(Locale.US)]
            list.add(
                RomEntry(
                    id = "ext:${f.name}",
                    title = cleanTitle(f.name),
                    console = console,
                    romFileName = f.name,
                    isAsset = false,
                    externalRomPath = f.absolutePath,
                    assetImgName = null,
                    externalImgPath = matchImg
                )
            )
        }

        return list.sortedBy { it.title.lowercase(Locale.US) }
    }

    fun loadCoverBitmap(context: Context, entry: RomEntry): Bitmap? {
        coverCache.get(entry.id)?.let { return it }

        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
            inScaled = false
        }

        val bmp: Bitmap? = try {
            when {
                entry.externalImgPath != null -> BitmapFactory.decodeFile(entry.externalImgPath, opts)
                entry.assetImgName != null -> context.assets.open("imgs/${entry.assetImgName}").use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }

        if (bmp != null) {
            coverCache.put(entry.id, bmp)
        }
        return bmp
    }

    /**
     * Streams ROM (or extracts from .zip) into a real file in cacheDir so cores with
     * need_fullpath=true (like gpSP) can open it directly without exhausting the 96 MB Java heap.
     */
    fun prepareRomFile(context: Context, entry: RomEntry): File? {
        return try {
            val cacheRomsDir = File(context.cacheDir, "active_rom").apply { mkdirs() }
            cacheRomsDir.listFiles()?.forEach { it.delete() }

            val inputStream = if (entry.isAsset) {
                context.assets.open("roms/${entry.romFileName}")
            } else {
                File(entry.externalRomPath ?: return null).inputStream()
            }

            inputStream.use { rawIn ->
                if (entry.romFileName.lowercase(Locale.US).endsWith(".zip")) {
                    ZipInputStream(rawIn).use { zis ->
                        var ze = zis.nextEntry
                        while (ze != null) {
                            val ext = ze.name.substringAfterLast('.', "").lowercase(Locale.US)
                            if (ext in snesExts || ext in nesExts || ext in gbaExts) {
                                val outFile = File(cacheRomsDir, "rom.$ext")
                                outFile.outputStream().use { zis.copyTo(it, 16384) }
                                return outFile
                            }
                            ze = zis.nextEntry
                        }
                    }
                    null
                } else {
                    val ext = entry.romFileName.substringAfterLast('.', "bin").lowercase(Locale.US)
                    val outFile = File(cacheRomsDir, "rom.$ext")
                    outFile.outputStream().use { rawIn.copyTo(it, 16384) }
                    outFile
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    fun readRomBytes(context: Context, entry: RomEntry): Pair<String, ByteArray>? {
        return try {
            val rawBytes = if (entry.isAsset) {
                context.assets.open("roms/${entry.romFileName}").use { it.readBytes() }
            } else {
                File(entry.externalRomPath ?: return null).readBytes()
            }

            if (entry.romFileName.lowercase(Locale.US).endsWith(".zip")) {
                ZipInputStream(rawBytes.inputStream()).use { zis ->
                    var ze = zis.nextEntry
                    while (ze != null) {
                        val ext = ze.name.substringAfterLast('.', "").lowercase(Locale.US)
                        if (ext in snesExts || ext in nesExts || ext in gbaExts) {
                            return ze.name to zis.readBytes()
                        }
                        ze = zis.nextEntry
                    }
                }
                null
            } else {
                entry.romFileName to rawBytes
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun detectConsole(file: File): String? {
        val ext = file.extension.lowercase(Locale.US)
        if (ext in snesExts) return "SNES"
        if (ext in nesExts) return "NES"
        if (ext in gbaExts) return "GBA"
        if (ext == "zip") {
            return try {
                ZipInputStream(file.inputStream()).use { zis ->
                    var ze = zis.nextEntry
                    while (ze != null) {
                        val innerExt = ze.name.substringAfterLast('.', "").lowercase(Locale.US)
                        if (innerExt in snesExts) return "SNES"
                        if (innerExt in nesExts) return "NES"
                        if (innerExt in gbaExts) return "GBA"
                        ze = zis.nextEntry
                    }
                    null
                }
            } catch (_: Exception) {
                null
            }
        }
        return null
    }

    private fun cleanTitle(name: String): String {
        var stem = name.substringBeforeLast('.')
        for (ext in listOf(".nes", ".sfc", ".smc", ".fig", ".gba")) {
            if (stem.lowercase(Locale.US).endsWith(ext)) {
                stem = stem.dropLast(ext.length)
            }
        }
        return stem.replace(Regex("\\[[^\\]]*\\]|\\([^)]*\\)"), "")
            .replace('_', ' ')
            .replace(Regex("\\s+"), " ")
            .trim(' ', '-')
    }
}
