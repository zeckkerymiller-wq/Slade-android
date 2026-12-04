package net.slade.android

import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    App()
                }
            }
        }
    }
}

private fun formatSize(n: Int): String = when {
    n < 1024 -> "$n B"
    n < 1024 * 1024 -> String.format("%.1f KB", n / 1024.0)
    else -> String.format("%.2f MB", n / 1024.0 / 1024.0)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(vm: ArchiveViewModel = viewModel()) {
    val snack = remember { SnackbarHostState() }
    var topMenu by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var previewIndex by remember { mutableStateOf<Int?>(null) }
    var renameIndex by remember { mutableStateOf<Int?>(null) }
    var deleteIndex by remember { mutableStateOf<Int?>(null) }
    var exportIndex by remember { mutableStateOf<Int?>(null) }
    var showNew by remember { mutableStateOf(false) }

    LaunchedEffect(vm.message) {
        vm.message?.let {
            snack.showSnackbar(it)
            vm.message = null
        }
    }

    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.open(uri)
    }
    val saveAsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> if (uri != null) vm.saveAs(uri) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val e = exportIndex?.let { vm.entries.getOrNull(it) }
        if (uri != null && e != null) vm.export(e, uri)
        exportIndex = null
    }
    val addLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm.addFiles(uris)
    }

    fun suggestedName(): String {
        val n = vm.fileName ?: "arsip.wad"
        return if (n.contains('.')) n else "$n.${vm.format.extension}"
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            (vm.fileName ?: "SLADE Mobile") + if (vm.dirty) " *" else "",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (vm.hasArchive) {
                            Text(
                                "${vm.format.label} - ${vm.entries.size} entri",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                },
                actions = {
                    TextButton(onClick = { openLauncher.launch(arrayOf("*/*")) }) { Text("Buka") }
                    Box {
                        IconButton(onClick = { topMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Menu")
                        }
                        DropdownMenu(expanded = topMenu, onDismissRequest = { topMenu = false }) {
                            DropdownMenuItem(text = { Text("Arsip baru") }, onClick = {
                                topMenu = false
                                showNew = true
                            })
                            if (vm.hasArchive) {
                                DropdownMenuItem(text = { Text("Simpan") }, onClick = {
                                    topMenu = false
                                    if (!vm.save()) saveAsLauncher.launch(suggestedName())
                                })
                                DropdownMenuItem(text = { Text("Simpan sebagai...") }, onClick = {
                                    topMenu = false
                                    saveAsLauncher.launch(suggestedName())
                                })
                                DropdownMenuItem(text = { Text("Tambah entri dari file...") }, onClick = {
                                    topMenu = false
                                    addLauncher.launch(arrayOf("*/*"))
                                })
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            if (!vm.hasArchive) {
                Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("SLADE Mobile", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Manajer arsip Doom untuk Android.\nBuka file WAD atau PK3/ZIP, atau buat arsip baru.",
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                    TextButton(onClick = { openLauncher.launch(arrayOf("*/*")) }) { Text("Buka arsip") }
                    TextButton(onClick = { showNew = true }) { Text("Arsip baru") }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Cari entri") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                    val shown = vm.entries.withIndex().filter {
                        query.isBlank() || it.value.path.contains(query, ignoreCase = true)
                    }
                    LazyColumn(Modifier.fillMaxSize()) {
                        itemsIndexed(shown, key = { _, item -> item.index }) { _, item ->
                            EntryRow(
                                entry = item.value,
                                onClick = { previewIndex = item.index },
                                onExport = {
                                    exportIndex = item.index
                                    exportLauncher.launch(item.value.name.ifEmpty { "entry" })
                                },
                                onRename = { renameIndex = item.index },
                                onDelete = { deleteIndex = item.index },
                                onUp = { vm.moveUp(item.index) },
                                onDown = { vm.moveDown(item.index) },
                                canReorder = vm.format == Format.WAD && query.isBlank()
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
            if (vm.busy) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            }
        }
    }

    // ---------------------------------------------------------------- dialog

    if (showNew) {
        AlertDialog(
            onDismissRequest = { showNew = false },
            title = { Text("Arsip baru") },
            text = { Text("Pilih format arsip.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.newArchive(Format.WAD)
                    showNew = false
                }) { Text("WAD") }
            },
            dismissButton = {
                TextButton(onClick = {
                    vm.newArchive(Format.ZIP)
                    showNew = false
                }) { Text("PK3/ZIP") }
            }
        )
    }

    previewIndex?.let { idx ->
        val entry = vm.entries.getOrNull(idx)
        if (entry == null) {
            previewIndex = null
        } else {
            PreviewDialog(entry, vm.palette()) { previewIndex = null }
        }
    }

    renameIndex?.let { idx ->
        val entry = vm.entries.getOrNull(idx)
        if (entry == null) {
            renameIndex = null
        } else {
            var text by remember(idx) { mutableStateOf(entry.name) }
            AlertDialog(
                onDismissRequest = { renameIndex = null },
                title = { Text("Ganti nama") },
                text = {
                    Column {
                        OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true)
                        if (vm.format == Format.WAD) {
                            Text(
                                "Nama lump WAD maksimal 8 karakter, otomatis huruf besar.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        vm.rename(idx, text)
                        renameIndex = null
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { renameIndex = null }) { Text("Batal") } }
            )
        }
    }

    deleteIndex?.let { idx ->
        val entry = vm.entries.getOrNull(idx)
        if (entry == null) {
            deleteIndex = null
        } else {
            AlertDialog(
                onDismissRequest = { deleteIndex = null },
                title = { Text("Hapus entri?") },
                text = { Text(entry.path) },
                confirmButton = {
                    TextButton(onClick = {
                        vm.delete(idx)
                        deleteIndex = null
                    }) { Text("Hapus") }
                },
                dismissButton = { TextButton(onClick = { deleteIndex = null }) { Text("Batal") } }
            )
        }
    }
}

@Composable
private fun EntryRow(
    entry: Entry,
    onClick: () -> Unit,
    onExport: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    canReorder: Boolean
) {
    var menu by remember { mutableStateOf(false) }
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(entry.path, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(formatSize(entry.size)) },
        trailingContent = {
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Aksi")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Ekspor...") }, onClick = { menu = false; onExport() })
                    DropdownMenuItem(text = { Text("Ganti nama") }, onClick = { menu = false; onRename() })
                    if (canReorder) {
                        DropdownMenuItem(text = { Text("Naikkan") }, onClick = { menu = false; onUp() })
                        DropdownMenuItem(text = { Text("Turunkan") }, onClick = { menu = false; onDown() })
                    }
                    DropdownMenuItem(text = { Text("Hapus") }, onClick = { menu = false; onDelete() })
                }
            }
        }
    )
}

@Composable
private fun PreviewDialog(entry: Entry, palette: IntArray?, onDismiss: () -> Unit) {
    val preview by produceState<Preview?>(initialValue = null, entry, palette) {
        value = withContext(Dispatchers.Default) { Previews.build(entry, palette) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(entry.path, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.heightIn(max = 460.dp)) {
                Text(formatSize(entry.size), style = MaterialTheme.typography.bodySmall)
                Box(Modifier.padding(top = 8.dp)) {
                    when (val p = preview) {
                        null -> CircularProgressIndicator()
                        is Preview.Empty -> Text("Entri kosong (mis. penanda namespace).")
                        is Preview.Image -> Column {
                            Text(p.info, style = MaterialTheme.typography.bodySmall)
                            Image(
                                bitmap = p.bitmap.asImageBitmap(),
                                contentDescription = entry.name,
                                filterQuality = FilterQuality.None,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp).padding(top = 8.dp)
                            )
                        }
                        is Preview.Text -> Box(Modifier.verticalScroll(rememberScrollState())) {
                            Text(p.text, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                        }
                        is Preview.Hex -> Box(Modifier.verticalScroll(rememberScrollState())) {
                            Box(Modifier.horizontalScroll(rememberScrollState())) {
                                Text(p.text, fontFamily = FontFamily.Monospace, fontSize = 11.sp, softWrap = false)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}
