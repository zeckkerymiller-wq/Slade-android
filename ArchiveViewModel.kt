package net.slade.android

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ArchiveViewModel(app: Application) : AndroidViewModel(app) {

    val entries = mutableStateListOf<Entry>()

    var format by mutableStateOf(Format.WAD)
        private set
    var fileName by mutableStateOf<String?>(null)
        private set
    var dirty by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)

    private var wadType = "PWAD"
    private var sourceUri: Uri? = null

    private val resolver get() = getApplication<Application>().contentResolver

    val hasArchive: Boolean get() = fileName != null

    val canSaveInPlace: Boolean get() = sourceUri != null

    fun palette(): IntArray? = Previews.paletteFrom(entries)

    private fun displayName(uri: Uri): String {
        val fromProvider = try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
        return fromProvider ?: uri.lastPathSegment ?: "file"
    }

    // ------------------------------------------------------------ buka / baru

    fun open(uri: Uri) {
        viewModelScope.launch {
            busy = true
            try {
                val name = displayName(uri)
                val loaded = withContext(Dispatchers.IO) {
                    val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Tidak bisa membuka file")
                    ArchiveIO.read(bytes, name)
                }
                entries.clear()
                entries.addAll(loaded.entries)
                format = loaded.format
                wadType = loaded.wadType
                fileName = name
                sourceUri = uri
                dirty = false
            } catch (e: Throwable) {
                message = "Gagal membuka: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                busy = false
            }
        }
    }

    fun newArchive(f: Format) {
        entries.clear()
        format = f
        wadType = "PWAD"
        fileName = "Tanpa judul.${f.extension}"
        sourceUri = null
        dirty = true
    }

    // ------------------------------------------------------------ simpan

    /** Simpan ke file asal. Mengembalikan false kalau belum punya file tujuan (butuh "Simpan sebagai"). */
    fun save(): Boolean {
        val uri = sourceUri ?: return false
        writeTo(uri)
        return true
    }

    fun saveAs(uri: Uri) = writeTo(uri)

    private fun writeTo(uri: Uri) {
        viewModelScope.launch {
            busy = true
            try {
                val snapshot = entries.toList()
                val fmt = format
                val wt = wadType
                withContext(Dispatchers.IO) {
                    val bytes = ArchiveIO.write(fmt, wt, snapshot)
                    val os = resolver.openOutputStream(uri, "wt") ?: error("Tidak bisa menulis ke file tujuan")
                    os.use { it.write(bytes) }
                }
                sourceUri = uri
                fileName = displayName(uri)
                dirty = false
                message = "Tersimpan"
            } catch (e: Throwable) {
                message = "Gagal menyimpan: ${e.message ?: e.javaClass.simpleName}. Coba 'Simpan sebagai'."
            } finally {
                busy = false
            }
        }
    }

    // ------------------------------------------------------------ operasi entri

    fun export(entry: Entry, uri: Uri) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val os = resolver.openOutputStream(uri, "wt") ?: error("Tidak bisa menulis file")
                    os.use { it.write(entry.data) }
                }
                message = "Diekspor: ${entry.name}"
            } catch (e: Throwable) {
                message = "Gagal ekspor: ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    fun addFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            busy = true
            try {
                var added = 0
                for (u in uris) {
                    val raw = displayName(u)
                    val data = withContext(Dispatchers.IO) {
                        resolver.openInputStream(u)?.use { it.readBytes() } ?: ByteArray(0)
                    }
                    val path = if (format == Format.WAD) normalizeWadName(raw.substringBeforeLast('.')) else raw
                    if (path.isEmpty()) continue
                    if (format == Format.ZIP && entries.any { it.path == path }) {
                        message = "Lewati '$path': nama sudah ada"
                        continue
                    }
                    entries.add(Entry(path, data))
                    added++
                }
                if (added > 0) {
                    dirty = true
                    message = "$added entri ditambahkan"
                }
            } catch (e: Throwable) {
                message = "Gagal menambah: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                busy = false
            }
        }
    }

    fun delete(index: Int) {
        if (index in entries.indices) {
            entries.removeAt(index)
            dirty = true
        }
    }

    fun rename(index: Int, newName: String) {
        val old = entries.getOrNull(index) ?: return
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) {
            message = "Nama tidak boleh kosong"
            return
        }
        val newPath = if (format == Format.WAD) {
            normalizeWadName(trimmed)
        } else {
            val dir = old.path.substringBeforeLast('/', "")
            if (dir.isEmpty()) trimmed else "$dir/$trimmed"
        }
        if (format == Format.ZIP && entries.withIndex().any { it.index != index && it.value.path == newPath }) {
            message = "Nama '$newPath' sudah dipakai"
            return
        }
        entries[index] = Entry(newPath, old.data)
        dirty = true
    }

    fun moveUp(index: Int) {
        if (index > 0 && index < entries.size) {
            val e = entries.removeAt(index)
            entries.add(index - 1, e)
            dirty = true
        }
    }

    fun moveDown(index: Int) {
        if (index >= 0 && index < entries.size - 1) {
            val e = entries.removeAt(index)
            entries.add(index + 1, e)
            dirty = true
        }
    }

    private fun normalizeWadName(s: String): String =
        s.trim().uppercase().filter { it.code in 33..126 }.take(8)
}
