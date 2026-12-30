package com.jonaflow.tv.net

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class ReceivedFileEntry(
    val fileName: String,
    val category: String,
    val destinationFolder: String,
    val sizeBytes: Long
)

/**
 * Lightweight on-demand HTTP file server on port 8080 using native ServerSocket.
 * Streams multipart uploads via a small buffer to stay well within a 96 MB heap.
 */
class LocalFileServer(
    private val context: Context,
    private val port: Int = 8080,
    private val onFileReceived: (ReceivedFileEntry) -> Unit
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var workers: ExecutorService? = null

    fun start(): Boolean {
        if (running.get()) return true
        return try {
            val ss = ServerSocket().apply {
                reuseAddress = true
                bind(java.net.InetSocketAddress(port))
            }
            serverSocket = ss
            workers = Executors.newFixedThreadPool(3)
            running.set(true)
            acceptThread = Thread({
                while (running.get()) {
                    try {
                        val client = ss.accept()
                        workers?.execute { handleClient(client) }
                    } catch (_: SocketException) {
                        break
                    } catch (_: Exception) {
                        if (!running.get()) break
                    }
                }
            }, "JonaFlow-HTTP-Accept").apply { start() }
            true
        } catch (_: Exception) {
            stop()
            false
        }
    }

    fun stop() {
        running.set(false)
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        workers?.shutdownNow()
        workers = null
        acceptThread = null
    }

    private fun handleClient(socket: Socket) {
        socket.use { sock ->
            sock.soTimeout = 30_000
            val input = BufferedInputStream(sock.getInputStream(), 8192)
            val output = sock.getOutputStream()

            val requestLine = readLineCrlf(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val path = parts[1].substringBefore("?")

            val headers = HashMap<String, String>()
            while (true) {
                val line = readLineCrlf(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase()] =
                        line.substring(colon + 1).trim()
                }
            }

            when {
                method == "GET" && (path == "/" || path == "/index.html") -> {
                    sendHtmlResponse(output, 200, "OK", buildUploadPageHtml(null))
                }
                method == "POST" && path == "/upload" -> {
                    val contentType = headers["content-type"].orEmpty()
                    val contentLength = headers["content-length"]?.toLongOrNull() ?: -1L
                    val boundary = extractBoundary(contentType)
                    if (boundary == null || contentLength <= 0L) {
                        sendHtmlResponse(
                            output,
                            400,
                            "Bad Request",
                            buildUploadPageHtml("Error: petición multipart inválida.")
                        )
                        return
                    }
                    val saved = processMultipartUpload(input, contentLength, boundary)
                    val msg = if (saved.isEmpty()) {
                        "No se recibió ningún archivo válido."
                    } else {
                        "Recibidos ${saved.size} archivo(s): " + saved.joinToString(", ") { it.fileName }
                    }
                    sendHtmlResponse(output, 200, "OK", buildUploadPageHtml(msg))
                }
                else -> {
                    sendHtmlResponse(output, 404, "Not Found", "<h1>404 Not Found</h1>")
                }
            }
        }
    }

    private fun processMultipartUpload(
        input: BufferedInputStream,
        contentLength: Long,
        boundary: String
    ): List<ReceivedFileEntry> {
        // Stream entire request body to a temp file in cacheDir to parse boundaries safely with minimal RAM
        val tempBody = File.createTempFile("upload_", ".tmp", context.cacheDir)
        val savedEntries = ArrayList<ReceivedFileEntry>()
        try {
            FileOutputStream(tempBody).use { fos ->
                val buf = ByteArray(8192)
                var remaining = contentLength
                while (remaining > 0) {
                    val toRead = minOf(buf.size.toLong(), remaining).toInt()
                    val read = input.read(buf, 0, toRead)
                    if (read <= 0) break
                    fos.write(buf, 0, read)
                    remaining -= read
                }
            }

            val boundaryBytes = "--$boundary".toByteArray(Charsets.ISO_8859_1)
            val crlf = byteArrayOf('\r'.code.toByte(), '\n'.code.toByte())
            val headerEndMarker = "\r\n\r\n".toByteArray(Charsets.ISO_8859_1)

            // Parse parts sequentially from tempBody using RandomAccessFile / buffered scan
            val raf = java.io.RandomAccessFile(tempBody, "r")
            raf.use { file ->
                val fileLen = file.length()
                var pos = indexOfBytes(file, boundaryBytes, 0L, fileLen)
                while (pos >= 0) {
                    var partStart = pos + boundaryBytes.size
                    if (partStart + 2 <= fileLen) {
                        file.seek(partStart)
                        val b0 = file.read()
                        val b1 = file.read()
                        if (b0 == '-'.code && b1 == '-'.code) break // closing boundary
                        if (b0 == '\r'.code && b1 == '\n'.code) partStart += 2
                    } else {
                        break
                    }

                    val hdrEnd = indexOfBytes(file, headerEndMarker, partStart, fileLen)
                    if (hdrEnd < 0) break
                    val hdrLen = (hdrEnd - partStart).toInt().coerceAtMost(8192)
                    val hdrBytes = ByteArray(hdrLen)
                    file.seek(partStart)
                    file.readFully(hdrBytes)
                    val hdrStr = String(hdrBytes, Charsets.UTF_8)

                    val dataStart = hdrEnd + headerEndMarker.size
                    val nextBoundary = indexOfBytes(file, boundaryBytes, dataStart, fileLen)
                    if (nextBoundary < 0) break

                    // Strip trailing \r\n before next boundary
                    var dataEnd = nextBoundary
                    if (dataEnd - 2 >= dataStart) {
                        file.seek(dataEnd - 2)
                        if (file.read() == crlf[0].toInt() && file.read() == crlf[1].toInt()) {
                            dataEnd -= 2
                        }
                    }

                    val fileName = extractFilename(hdrStr)
                    if (!fileName.isNullOrBlank() && dataEnd > dataStart) {
                        val safeName = sanitizeFileName(fileName)
                        val entry = saveStreamedPart(file, dataStart, dataEnd - dataStart, safeName)
                        if (entry != null) {
                            savedEntries.add(entry)
                            onFileReceived(entry)
                        }
                    }

                    pos = nextBoundary
                }
            }
        } catch (_: Exception) {
        } finally {
            tempBody.delete()
        }
        return savedEntries
    }

    private fun saveStreamedPart(
        raf: java.io.RandomAccessFile,
        offset: Long,
        length: Long,
        fileName: String
    ): ReceivedFileEntry? {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val (subFolder, category) = when (ext) {
            "smc", "sfc", "fig", "nes", "gba", "zip" -> "JonaFlow/ROMs" to "ROM"
            "webp", "jpg", "jpeg", "png" -> "JonaFlow/imgs" to "Portada"
            else -> "JonaFlow" to "Archivo"
        }

        // Try direct file write first (works on <= Android 10 or userdebug)
        val downloadsRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val targetDir = File(downloadsRoot, subFolder)
        val directSuccess = try {
            if (!targetDir.exists()) targetDir.mkdirs()
            val outFile = File(targetDir, fileName)
            FileOutputStream(outFile).use { fos ->
                copyRafRange(raf, offset, length, fos)
            }
            true
        } catch (_: Exception) {
            false
        }

        if (directSuccess) {
            return ReceivedFileEntry(fileName, category, "Download/$subFolder/", length)
        }

        // Fallback to MediaStore.Downloads on Android 10+ scoped storage
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return try {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$subFolder")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return null
                resolver.openOutputStream(uri)?.use { os ->
                    copyRafRange(raf, offset, length, os)
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                ReceivedFileEntry(fileName, category, "Download/$subFolder/", length)
            } catch (_: Exception) {
                null
            }
        }
        return null
    }

    private fun copyRafRange(
        raf: java.io.RandomAccessFile,
        offset: Long,
        length: Long,
        out: OutputStream
    ) {
        raf.seek(offset)
        val buf = ByteArray(8192)
        var remaining = length
        while (remaining > 0) {
            val toRead = minOf(buf.size.toLong(), remaining).toInt()
            val read = raf.read(buf, 0, toRead)
            if (read <= 0) break
            out.write(buf, 0, read)
            remaining -= read
        }
    }

    private fun indexOfBytes(
        raf: java.io.RandomAccessFile,
        pattern: ByteArray,
        fromIndex: Long,
        limit: Long
    ): Long {
        if (pattern.isEmpty() || fromIndex + pattern.size > limit) return -1L
        val chunkSize = 8192
        val buf = ByteArray(chunkSize + pattern.size)
        var pos = fromIndex
        while (pos < limit) {
            val toRead = minOf(buf.size.toLong(), limit - pos).toInt()
            if (toRead < pattern.size) break
            raf.seek(pos)
            val read = raf.read(buf, 0, toRead)
            if (read < pattern.size) break
            val searchLimit = read - pattern.size
            for (i in 0..searchLimit) {
                var match = true
                for (j in pattern.indices) {
                    if (buf[i + j] != pattern[j]) {
                        match = false
                        break
                    }
                }
                if (match) return pos + i
            }
            pos += (read - pattern.size + 1).coerceAtLeast(1)
        }
        return -1L
    }

    private fun readLineCrlf(input: InputStream): String? {
        val baos = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) return if (baos.size() == 0) null else baos.toString("UTF-8")
            if (b == '\n'.code) break
            if (b != '\r'.code) baos.write(b)
        }
        return baos.toString("UTF-8")
    }

    private fun extractBoundary(contentType: String): String? {
        val idx = contentType.indexOf("boundary=", ignoreCase = true)
        if (idx < 0) return null
        return contentType.substring(idx + 9).trim().trim('"').substringBefore(';')
    }

    private fun extractFilename(headers: String): String? {
        val match = Regex("filename=\"([^\"]+)\"").find(headers) ?: return null
        return match.groupValues[1].substringAfterLast('/').substringAfterLast('\\')
    }

    private fun sanitizeFileName(name: String): String {
        return name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "archivo.bin" }
    }

    private fun sendHtmlResponse(output: OutputStream, code: Int, status: String, html: String) {
        val body = html.toByteArray(Charsets.UTF_8)
        val header = buildString {
            append("HTTP/1.1 $code $status\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(Charsets.US_ASCII)
        output.write(header)
        output.write(body)
        output.flush()
    }

    private fun buildUploadPageHtml(statusMessage: String?): String {
        val banner = if (statusMessage != null) {
            """<div class="msg">$statusMessage</div>"""
        } else {
            ""
        }
        return """
            <!DOCTYPE html>
            <html lang="es">
            <head>
              <meta charset="utf-8">
              <meta name="viewport" content="width=device-width, initial-scale=1">
              <title>JonaFlow · Send Files to TV</title>
              <style>
                body { background:#070B14; color:#F0F6FC; font-family:system-ui,sans-serif; margin:0; padding:24px; display:flex; justify-content:center; }
                .card { max-width:520px; width:100%; background:#0E1626; border:2px solid #00E5FF; border-radius:14px; padding:24px; }
                h1 { margin:0 0 8px; color:#00E5FF; font-size:24px; }
                p { color:#8FA3BF; font-size:14px; line-height:1.5; }
                .tag { color:#FFB300; font-weight:700; }
                input[type=file] { width:100%; margin:16px 0; padding:12px; background:#070B14; border:1px solid #1E2E4A; border-radius:8px; color:#F0F6FC; box-sizing:border-box; }
                button { width:100%; padding:14px; background:#00E5FF; color:#070B14; font-weight:800; font-size:16px; border:none; border-radius:10px; cursor:pointer; }
                .msg { background:#131E33; border:1px solid #FFB300; color:#FFB300; padding:12px; border-radius:8px; margin-bottom:14px; font-weight:600; }
              </style>
            </head>
            <body>
              <div class="card">
                <h1>JonaFlow · Send Files to TV</h1>
                <p>Sube tus archivos desde el teléfono o PC:</p>
                <p>
                  <span class="tag">ROMs</span> (.smc, .sfc, .fig, .nes, .gba, .zip) → Download/JonaFlow/ROMs/<br>
                  <span class="tag">Portadas</span> (.webp, .jpg, .png) → Download/JonaFlow/imgs/<br>
                  <span class="tag">Otros</span> (.apk, etc.) → Download/JonaFlow/
                </p>
                $banner
                <form method="POST" action="/upload" enctype="multipart/form-data">
                  <input type="file" name="files" multiple required>
                  <button type="submit">Enviar al TV</button>
                </form>
              </div>
            </body>
            </html>
        """.trimIndent()
    }

    companion object {
        fun getLocalIpAddress(): String {
            return try {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "127.0.0.1"
                for (intf in interfaces) {
                    if (!intf.isUp || intf.isLoopback) continue
                    val addrs = intf.inetAddresses
                    while (addrs.hasMoreElements()) {
                        val addr = addrs.nextElement()
                        if (addr is Inet4Address && !addr.isLoopbackAddress) {
                            return addr.hostAddress ?: continue
                        }
                    }
                }
                "127.0.0.1"
            } catch (_: Exception) {
                "127.0.0.1"
            }
        }
    }
}
