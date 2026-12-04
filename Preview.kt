package net.slade.android

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.nio.ByteBuffer
import java.nio.ByteOrder

sealed class Preview {
    class Image(val bitmap: Bitmap, val info: String) : Preview()
    class Text(val text: String) : Preview()
    class Hex(val text: String) : Preview()
    object Empty : Preview()
}

object Previews {

    /** Ambil palet dari lump PLAYPAL (14 palet x 768 byte; yang dipakai hanya palet pertama). */
    fun paletteFrom(entries: List<Entry>): IntArray? {
        val e = entries.firstOrNull { it.name.equals("PLAYPAL", ignoreCase = true) } ?: return null
        if (e.data.size < 768) return null
        return IntArray(256) { i ->
            val r = e.data[i * 3].toInt() and 0xFF
            val g = e.data[i * 3 + 1].toInt() and 0xFF
            val b = e.data[i * 3 + 2].toInt() and 0xFF
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }

    private fun grayPalette() = IntArray(256) { i -> (0xFF shl 24) or (i shl 16) or (i shl 8) or i }

    fun build(entry: Entry, palette: IntArray?): Preview {
        val d = entry.data
        if (d.isEmpty()) return Preview.Empty
        val pal = palette ?: grayPalette()
        val palNote = if (palette == null) " (palet abu-abu: PLAYPAL tidak ada)" else ""

        decodeStandardImage(d)?.let {
            return Preview.Image(it, "${it.width}x${it.height}")
        }
        decodeDoomPicture(d, pal)?.let {
            return Preview.Image(it, "Gambar Doom ${it.width}x${it.height}$palNote")
        }
        decodeFlat(d, pal)?.let {
            return Preview.Image(it, "Flat ${it.width}x${it.height}$palNote")
        }
        if (looksLikeText(d)) {
            val limit = minOf(d.size, 256 * 1024)
            val s = String(d, 0, limit, Charsets.ISO_8859_1)
            return Preview.Text(if (limit < d.size) s + "\n\n[... dipotong, total ${d.size} byte]" else s)
        }
        return Preview.Hex(hexDump(d))
    }

    private fun decodeStandardImage(d: ByteArray): Bitmap? {
        fun at(i: Int) = d[i].toInt() and 0xFF
        val isImage = d.size > 8 && (
            (at(0) == 0x89 && at(1) == 0x50 && at(2) == 0x4E && at(3) == 0x47) ||
                (at(0) == 0xFF && at(1) == 0xD8 && at(2) == 0xFF) ||
                (at(0) == 'G'.code && at(1) == 'I'.code && at(2) == 'F'.code) ||
                (at(0) == 'B'.code && at(1) == 'M'.code)
            )
        if (!isImage) return null
        return BitmapFactory.decodeByteArray(d, 0, d.size)
    }

    /** Format "patch" Doom: header 8 byte, tabel offset kolom, lalu post-post. */
    private fun decodeDoomPicture(d: ByteArray, pal: IntArray): Bitmap? {
        if (d.size < 8) return null
        val bb = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN)
        val w = bb.getShort(0).toInt()
        val h = bb.getShort(2).toInt()
        if (w !in 1..2048 || h !in 1..2048) return null
        val tableEnd = 8 + w * 4
        if (d.size < tableEnd) return null

        val px = IntArray(w * h) // 0 = transparan
        for (x in 0 until w) {
            var p = bb.getInt(8 + x * 4)
            if (p < tableEnd || p >= d.size) return null
            while (true) {
                if (p >= d.size) return null
                val top = d[p].toInt() and 0xFF
                if (top == 255) break
                if (p + 2 >= d.size) return null
                val len = d[p + 1].toInt() and 0xFF
                val start = p + 3
                if (start + len + 1 > d.size) return null
                for (i in 0 until len) {
                    val y = top + i
                    if (y < h) px[y * w + x] = pal[d[start + i].toInt() and 0xFF]
                }
                p = start + len + 1
            }
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Flat Doom: 64x64 (4096 byte) atau 64x128 (8192 byte), piksel mentah berindeks palet. */
    private fun decodeFlat(d: ByteArray, pal: IntArray): Bitmap? {
        val (w, h) = when (d.size) {
            4096 -> 64 to 64
            8192 -> 64 to 128
            else -> return null
        }
        val px = IntArray(w * h) { pal[d[it].toInt() and 0xFF] }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun looksLikeText(d: ByteArray): Boolean {
        val n = minOf(d.size, 8192)
        var good = 0
        for (i in 0 until n) {
            val c = d[i].toInt() and 0xFF
            if (c == 0) return false
            if (c == 9 || c == 10 || c == 13 || c in 32..126) good++
        }
        return good.toDouble() / n >= 0.95
    }

    private fun hexDump(d: ByteArray): String {
        val limit = minOf(d.size, 4096)
        val sb = StringBuilder()
        var i = 0
        while (i < limit) {
            sb.append(String.format("%06X  ", i))
            val end = minOf(i + 16, limit)
            for (j in i until i + 16) {
                if (j < end) sb.append(String.format("%02X ", d[j].toInt() and 0xFF)) else sb.append("   ")
            }
            sb.append(' ')
            for (j in i until end) {
                val c = d[j].toInt() and 0xFF
                sb.append(if (c in 32..126) c.toChar() else '.')
            }
            sb.append('\n')
            i += 16
        }
        if (limit < d.size) sb.append("\n[... dipotong, total ${d.size} byte]")
        return sb.toString()
    }
}
