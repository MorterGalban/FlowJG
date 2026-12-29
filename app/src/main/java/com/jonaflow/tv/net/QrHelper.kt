package com.jonaflow.tv.net

import android.graphics.Bitmap
import android.graphics.Color
import io.nayuki.qrcodegen.QrCode

object QrHelper {
    fun generateNeonQr(url: String, sizePx: Int = 260): Bitmap {
        val qr = QrCode.encodeText(url, QrCode.Ecc.MEDIUM)
        val border = 2
        val modules = qr.size + border * 2
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565)
        val fg = Color.parseColor("#00E5FF")
        val bg = Color.parseColor("#0E1626")

        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val my = (y * modules) / sizePx - border
            for (x in 0 until sizePx) {
                val mx = (x * modules) / sizePx - border
                val isDark = mx in 0 until qr.size && my in 0 until qr.size && qr.getModule(mx, my)
                pixels[y * sizePx + x] = if (isDark) fg else bg
            }
        }
        bmp.setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        return bmp
    }
}
