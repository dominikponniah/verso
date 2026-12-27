package io.github.dominikponniah.verso.data

import android.graphics.Bitmap
import android.util.LruCache
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * Decoder for ThumbHash placeholders (https://evanw.github.io/thumbhash/), which Immich returns for every asset. Port
 * of the reference implementation by Evan Wallace (MIT), as the Apple editions have it.
 */
object ThumbHash {
    class Picture(val width: Int, val height: Int, val argb: IntArray)

    private val cache = LruCache<String, Bitmap>(2000)

    fun cached(base64: String): Bitmap? = cache.get(base64)

    fun bitmap(base64: String): Bitmap? = cache.get(base64) ?: runCatching {
        val picture = decode(java.util.Base64.getDecoder().decode(base64)) ?: return null
        Bitmap.createBitmap(picture.argb, picture.width, picture.height, Bitmap.Config.ARGB_8888).also { cache.put(base64, it) }
    }.getOrNull()

    fun decode(hash: ByteArray): Picture? {
        if (hash.size < 5) return null
        fun byte(index: Int) = if (index < hash.size) hash[index].toInt() and 255 else 0
        val header24 = byte(0) or (byte(1) shl 8) or (byte(2) shl 16)
        val header16 = byte(3) or (byte(4) shl 8)
        val lDc = (header24 and 63) / 63.0
        val pDc = ((header24 shr 6) and 63) / 31.5 - 1
        val qDc = ((header24 shr 12) and 63) / 31.5 - 1
        val lScale = ((header24 shr 18) and 31) / 31.0
        val hasAlpha = (header24 shr 23) != 0
        val pScale = ((header16 shr 3) and 63) / 63.0
        val qScale = ((header16 shr 9) and 63) / 63.0
        val landscape = (header16 shr 15) != 0
        val lx = maxOf(3, if (landscape) (if (hasAlpha) 5 else 7) else header16 and 7)
        val ly = maxOf(3, if (landscape) header16 and 7 else (if (hasAlpha) 5 else 7))
        val aDc = if (hasAlpha && hash.size > 5) (byte(5) and 15) / 15.0 else 1.0
        val aScale = if (hasAlpha && hash.size > 5) (byte(5) shr 4) / 15.0 else 0.0

        val start = if (hasAlpha) 6 else 5
        var index = 0
        fun channel(nx: Int, ny: Int, scale: Double): DoubleArray {
            val values = ArrayList<Double>()
            for (cy in 0 until ny) {
                var cx = if (cy > 0) 0 else 1
                while (cx * ny < nx * (ny - cy)) {
                    val nibble = (byte(start + (index shr 1)) shr ((index and 1) shl 2)) and 15
                    values.add((nibble / 7.5 - 1) * scale)
                    index++
                    cx++
                }
            }
            return values.toDoubleArray()
        }
        val lAc = channel(lx, ly, lScale)
        val pAc = channel(3, 3, pScale * 1.25)
        val qAc = channel(3, 3, qScale * 1.25)
        val aAc = if (hasAlpha) channel(5, 5, aScale) else DoubleArray(0)

        val ratio = lx.toDouble() / ly
        val width = (if (ratio > 1) 32.0 else 32 * ratio).roundToInt()
        val height = (if (ratio > 1) 32 / ratio else 32.0).roundToInt()
        if (width <= 0 || height <= 0) return null

        val argb = IntArray(width * height)
        val fx = DoubleArray(maxOf(lx, if (hasAlpha) 5 else 3))
        val fy = DoubleArray(maxOf(ly, if (hasAlpha) 5 else 3))
        var pixel = 0
        for (y in 0 until height) {
            for (cy in fy.indices) fy[cy] = cos(Math.PI / height * (y + 0.5) * cy)
            for (x in 0 until width) {
                for (cx in fx.indices) fx[cx] = cos(Math.PI / width * (x + 0.5) * cx)
                var l = lDc
                var p = pDc
                var q = qDc
                var a = aDc
                var j = 0
                for (cy in 0 until ly) {
                    var cx = if (cy > 0) 0 else 1
                    while (cx * ly < lx * (ly - cy)) {
                        l += lAc[j++] * fx[cx] * fy[cy] * 2
                        cx++
                    }
                }
                j = 0
                for (cy in 0 until 3) {
                    var cx = if (cy > 0) 0 else 1
                    while (cx < 3 - cy) {
                        val f = fx[cx] * fy[cy] * 2
                        p += pAc[j] * f
                        q += qAc[j] * f
                        j++
                        cx++
                    }
                }
                if (hasAlpha) {
                    j = 0
                    for (cy in 0 until 5) {
                        var cx = if (cy > 0) 0 else 1
                        while (cx < 5 - cy) {
                            a += aAc[j++] * fx[cx] * fy[cy] * 2
                            cx++
                        }
                    }
                }
                val b = l - 2.0 / 3 * p
                val r = (3 * l - b + q) / 2
                val g = r - q
                fun byteOf(value: Double) = (255 * value.coerceIn(0.0, 1.0)).roundToInt()
                argb[pixel++] = (byteOf(a) shl 24) or (byteOf(r) shl 16) or (byteOf(g) shl 8) or byteOf(b)
            }
        }
        return Picture(width, height, argb)
    }
}
