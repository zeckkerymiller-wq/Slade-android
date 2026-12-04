package net.slade.android

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Satu entri (lump / file) di dalam arsip. Immutable supaya aman dipakai di state Compose. */
class Entry(val path: String, val data: ByteArray) {
    val name: String get() = path.substringAfterLast('/')
    val size: Int get() = data.size
}

enum class Format(val label: String, val extension: String) {
    WAD("WAD", "wad"),
    ZIP("PK3/ZIP", "pk3")
}

class Loaded(val format: Format, val wadType: String, val entries: List<Entry>)

object ArchiveIO {

    fun read(bytes: ByteArray, fileName: String): Loaded {
        if (bytes.size >= 12) {
            val magic = String(bytes, 0, 4, Charsets.ISO_8859_1)
            if (magic == "IWAD" || magic == "PWAD") return readWad(bytes, magic)
        }
        if (bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
            return readZip(bytes)
        }
        throw IllegalArgumentException(
            "Format tidak dikenali ($fileName). Saat ini hanya WAD dan PK3/ZIP yang didukung."
        )
    }

    fun write(format: Format, wadType: String, entries: List<Entry>): ByteArray = when (format) {
        Format.WAD -> writeWad(wadType, entries)
        Format.ZIP -> writeZip(entries)
    }

    // ---------------------------------------------------------------- WAD

    private fun readWad(b: ByteArray, magic: String): Loaded {
        val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
        val count = bb.getInt(4)
        val dirOfs = bb.getInt(8)
        require(count >= 0 && dirOfs >= 12 && dirOfs.toLong() + count.toLong() * 16 <= b.size) {
            "Direktori WAD rusak atau terpotong"
        }
        val list = ArrayList<Entry>(count)
        for (i in 0 until count) {
            val o = dirOfs + i * 16
            val pos = bb.getInt(o)
            val size = bb.getInt(o + 4)
            var len = 0
            while (len < 8 && b[o + 8 + len].toInt() != 0) len++
            val name = String(b, o + 8, len, Charsets.ISO_8859_1)
            val data = if (pos >= 0 && size > 0 && pos.toLong() + size <= b.size) {
                b.copyOfRange(pos, pos + size)
            } else {
                ByteArray(0)
            }
            list.add(Entry(name, data))
        }
        return Loaded(Format.WAD, magic, list)
    }

    private fun writeWad(type: String, entries: List<Entry>): ByteArray {
        val out = ByteArrayOutputStream()
        val dir = ByteBuffer.allocate(entries.size * 16).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        for (e in entries) {
            out.write(e.data)
            dir.putInt(if (e.data.isEmpty()) 0 else pos)
            dir.putInt(e.data.size)
            val nm = e.name.uppercase().take(8).toByteArray(Charsets.ISO_8859_1)
            dir.put(nm)
            repeat(8 - nm.size) { dir.put(0) }
            pos += e.data.size
        }
        val header = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
        header.put((if (type == "IWAD") "IWAD" else "PWAD").toByteArray(Charsets.ISO_8859_1))
        header.putInt(entries.size)
        header.putInt(pos)

        val result = ByteArrayOutputStream()
        result.write(header.array())
        result.write(out.toByteArray())
        result.write(dir.array())
        return result.toByteArray()
    }

    // ---------------------------------------------------------------- ZIP / PK3

    private fun readZip(b: ByteArray): Loaded {
        val list = ArrayList<Entry>()
        ZipInputStream(ByteArrayInputStream(b), Charsets.UTF_8).use { zin ->
            while (true) {
                val e = zin.nextEntry ?: break
                if (e.isDirectory) continue
                list.add(Entry(e.name, zin.readBytes()))
            }
        }
        return Loaded(Format.ZIP, "PWAD", list)
    }

    private fun writeZip(entries: List<Entry>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos, Charsets.UTF_8).use { zout ->
            for (e in entries) {
                zout.putNextEntry(ZipEntry(e.path))
                zout.write(e.data)
                zout.closeEntry()
            }
        }
        return bos.toByteArray()
    }
}
