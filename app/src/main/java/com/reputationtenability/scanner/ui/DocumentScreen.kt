package com.reputationtenability.scanner.ui

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.print.PrintManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.reputationtenability.scanner.doc.PageFilter
import com.reputationtenability.scanner.doc.PdfPrintAdapter

// ── Icons not in the core icon set (Material Design paths, Apache 2.0) ─────
object RtIcons {
    private fun icon(name: String, path: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
            .addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black))
            .build()

    val Camera = icon("camera", "M12 15.2a3.2 3.2 0 1 0 0-6.4 3.2 3.2 0 0 0 0 6.4zM9 2L7.17 4H4c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2h-3.17L15 2H9zm3 15c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 5-2.24 5-5 5z")
    val Photos = icon("photos", "M22 16V4c0-1.1-.9-2-2-2H8c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2zm-11-4l2.03 2.71L16 11l4 5H8l3-4zM2 6v14c0 1.1.9 2 2 2h14v-2H4V6H2z")
    val Print = icon("print", "M19 8H5c-1.66 0-3 1.34-3 3v6h4v4h12v-4h4v-6c0-1.66-1.34-3-3-3zm-3 11H8v-5h8v5zm3-7c-.55 0-1-.45-1-1s.45-1 1-1 1 .45 1 1-.45 1-1 1zm-1-9H6v4h12V3z")
    val Text = icon("text", "M2.5 4v3h5v12h3V7h5V4h-13zm19 5h-9v3h3v7h3v-7h3V9z")
    val Export = icon("export", "M5 20h14v-2H5v2zm0-10h4v6h6v-6h4l-7-7-7 7z")
    val FlashOn = icon("flash_on", "M7 2v11h3v9l7-12h-4l4-8z")
    val FlashOff = icon("flash_off", "M3.27 3L2 4.27l5 5V13h3v9l3.58-6.14L17.73 20 19 18.73 3.27 3zM17 10h-4l4-8H7v2.18l8.46 8.46L17 10z")
    val RotateRight = icon("rotate", "M15.55 5.55L11 1v3.07C7.06 4.56 4 7.92 4 12s3.05 7.44 7 7.93v-2.02c-2.84-.48-5-2.94-5-5.91s2.16-5.43 5-5.91V10l4.55-4.45zM19.93 11c-.17-1.39-.72-2.73-1.62-3.89l-1.42 1.42c.54.75.88 1.6 1.02 2.47h2.02zM13 17.9v2.02c1.39-.17 2.74-.71 3.9-1.61l-1.44-1.44c-.75.54-1.59.89-2.46 1.03zm3.89-2.42l1.42 1.41c.9-1.16 1.45-2.5 1.62-3.89h-2.02c-.14.87-.48 1.72-1.02 2.48z")
}

// ── Capture launchers shared by the Scan and Document screens ───────────────

/** Returns start(append): opens Google's document scanner (live edge detection, auto-crop, retake). */
@Composable
fun rememberDocScanner(vm: ScannerViewModel): (Boolean) -> Unit {
    val activity = LocalContext.current as Activity
    var appendNext by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val pages = GmsDocumentScanningResult.fromActivityResultIntent(result.data)?.pages.orEmpty()
            vm.onScanned(pages.map { it.imageUri }, appendNext)
        }
    }
    return { append ->
        appendNext = append
        val state = vm.state.value
        val room = ScannerViewModel.MAX_PAGES - (if (append) state.pages.size else 0)
        if (room <= 0) {
            vm.showError("A document can have up to ${ScannerViewModel.MAX_PAGES} pages.")
        } else {
            val options = GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(true)
                .setPageLimit(minOf(room, state.mode.pageLimit))
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .build()
            GmsDocumentScanning.getClient(options).getStartScanIntent(activity)
                .addOnSuccessListener { sender -> launcher.launch(IntentSenderRequest.Builder(sender).build()) }
                .addOnFailureListener { vm.showError("The scanner couldn't start: ${it.message ?: "please update Google Play services"}.") }
        }
    }
}

/** Returns pick(append): choose photos and/or PDFs already on the phone. */
@Composable
fun rememberImporter(vm: ScannerViewModel): (Boolean) -> Unit {
    var appendNext by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm.importFiles(uris, appendNext)
    }
    return { append -> appendNext = append; launcher.launch(arrayOf("image/*", "application/pdf")) }
}

// ── Small building blocks ───────────────────────────────────────────────────

@Composable
fun <T> PillRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(50), color = Card, border = BorderStroke(1.dp, Line), modifier = modifier) {
        Row(Modifier.padding(4.dp).horizontalScroll(rememberScrollState())) {
            options.forEach { o ->
                val on = o == selected
                Surface(
                    onClick = { onSelect(o) }, shape = RoundedCornerShape(50),
                    color = if (on) Ink else Color.Transparent
                ) {
                    Text(
                        label(o), color = if (on) Color.White else Muted, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 14.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

/**
 * Scan-type tabs with < > arrows: Quick scan · Clean text · Convert file.
 * Tap a tab, tap the arrows, or swipe left/right on the row to move between them.
 */
@Composable
fun PresetTabs(selected: Preset, onSelect: (Preset) -> Unit, modifier: Modifier = Modifier, dark: Boolean = false) {
    val all = Preset.entries
    val i = all.indexOf(selected)
    val current by androidx.compose.runtime.rememberUpdatedState(i)
    val select by androidx.compose.runtime.rememberUpdatedState(onSelect)
    Row(
        modifier.fillMaxWidth().pointerInput(Unit) {
            var dragged = 0f
            detectHorizontalDragGestures(
                onDragStart = { dragged = 0f },
                onDragEnd = {
                    val step = if (dragged < -60f) 1 else if (dragged > 60f) -1 else 0
                    val next = (current + step).coerceIn(0, all.size - 1)
                    if (next != current) select(all[next])
                },
                onHorizontalDrag = { change, amount -> change.consume(); dragged += amount }
            )
        },
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = { onSelect(all[i - 1]) }, enabled = i > 0) {
            Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "Previous scan type", tint = if (i > 0) (if (dark) Color.White else Ink) else Line)
        }
        // Equal-width tabs (no scrolling), so all three names always show in full, even on narrow phones.
        Row(Modifier.weight(1f)) {
            all.forEach { p ->
                val on = p == selected
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { onSelect(p) }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        p.label, color = if (on) Gold else if (dark) Color.White.copy(alpha = 0.7f) else Muted,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 13.sp, maxLines = 1, softWrap = false, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.width(24.dp).height(2.dp).background(if (on) Gold else Color.Transparent, RoundedCornerShape(1.dp)))
                }
            }
        }
        IconButton(onClick = { onSelect(all[i + 1]) }, enabled = i < all.size - 1) {
            Icon(Icons.Default.KeyboardArrowRight, contentDescription = "Next scan type", tint = if (i < all.size - 1) (if (dark) Color.White else Ink) else Line)
        }
    }
}

@Composable
fun RoundIcon(icon: ImageVector, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, shape = CircleShape, color = Card, border = BorderStroke(1.dp, Line), modifier = Modifier.size(52.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = description, tint = Ink, modifier = Modifier.size(24.dp)) }
    }
}

@Composable
private fun ActionButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(onClick = onClick, enabled = enabled, color = Color.Transparent, modifier = modifier) {
        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = if (enabled) Ink else Muted, modifier = Modifier.size(24.dp))
            Spacer(Modifier.height(4.dp))
            Text(label, fontSize = 12.sp, color = if (enabled) Ink else Muted, maxLines = 1)
        }
    }
}

// ── Document viewer ─────────────────────────────────────────────────────────

private enum class Sheet { EDIT, EXPORT, PORTAL }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentScreen(vm: ScannerViewModel, state: UiState) {
    val context = LocalContext.current
    val pages = state.pages
    if (pages.isEmpty()) return
    val current = state.pageIndex.coerceIn(pages.indices)
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var renaming by remember { mutableStateOf(false) }
    var askExtract by remember { mutableStateOf(false) }
    var cornersFor by remember { mutableStateOf<Int?>(null) }
    // "Save to phone" pickers live here (not in the sheet) so the result still arrives after the sheet closes.
    val savePdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(OutFormat.PDF.mime)) { uri -> uri?.let { vm.saveTo(OutFormat.PDF, it) } }
    val saveDocx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(OutFormat.WORD.mime)) { uri -> uri?.let { vm.saveTo(OutFormat.WORD, it) } }
    val saveXlsx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(OutFormat.EXCEL.mime)) { uri -> uri?.let { vm.saveTo(OutFormat.EXCEL, it) } }
    val saveAs: (OutFormat, String) -> Unit = { f, fileName ->
        when (f) {
            OutFormat.PDF -> savePdf.launch(fileName)
            OutFormat.WORD -> saveDocx.launch(fileName)
            OutFormat.EXCEL -> saveXlsx.launch(fileName)
            OutFormat.IMAGE -> vm.saveImagesToGallery()
        }
    }
    val addImport = rememberImporter(vm)

    BackHandler { vm.go(Screen.Scan) }
    ShareAndPrintEffects(vm, state, context)

    Column(Modifier.fillMaxSize()) {
        // Top bar: back · title (tap to rename) · share
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.go(Screen.Scan) }) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
            Row(
                Modifier.weight(1f).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(state.docTitle, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                IconButton(onClick = { renaming = true }) { Icon(Icons.Default.Edit, contentDescription = "Rename", tint = Muted, modifier = Modifier.size(18.dp)) }
            }
            IconButton(onClick = { vm.share(state.format) }, enabled = !state.busy) { Icon(Icons.Default.Share, contentDescription = "Share as ${state.format.label}") }
        }

        // Format switcher: Image | PDF | Word | Excel
        PillRow(OutFormat.entries, state.format, { it.label }, vm::setFormat, Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(10.dp))

        // Page area
        val pagerState = rememberPagerState(initialPage = current, pageCount = { pages.size })
        LaunchedEffect(pagerState.currentPage) { if (pagerState.currentPage != state.pageIndex) vm.setPageIndex(pagerState.currentPage) }
        LaunchedEffect(current) { if (pagerState.currentPage != current) pagerState.animateScrollToPage(current) }
        HorizontalPager(state = pagerState, modifier = Modifier.weight(1f).fillMaxWidth()) { i ->
            val page = pages[i]
            Box(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                when (state.format) {
                    OutFormat.IMAGE, OutFormat.PDF -> PagePreview(vm, page)
                    OutFormat.WORD -> TextPreview(vm, state, page)
                    OutFormat.EXCEL -> TablePreview(vm, state, page)
                }
            }
        }

        // < N/M >
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Surface(onClick = { vm.setPageIndex(current - 1) }, enabled = current > 0, shape = CircleShape, color = Card, modifier = Modifier.size(48.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "Previous page", tint = if (current > 0) Ink else Line) }
            }
            Text("${current + 1}/${pages.size}", fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.padding(horizontal = 22.dp))
            Surface(onClick = { vm.setPageIndex(current + 1) }, enabled = current < pages.size - 1, shape = CircleShape, color = Card, modifier = Modifier.size(48.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.KeyboardArrowRight, contentDescription = "Next page", tint = if (current < pages.size - 1) Ink else Line) }
            }
        }
        Text(
            if (state.format == OutFormat.PDF) "One PDF · ${pages.size} page${if (pages.size == 1) "" else "s"}. Check each page is clear, then Export to name and save it."
            else "Check each page is clear. Tap PDF above to combine them into one PDF.",
            color = Muted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { if (state.preset == Preset.CONVERT) addImport(true) else vm.openCamera(true) },
                enabled = !state.busy, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)
            ) { Text("+ Add pages") }
            val proof = state.proofTarget
            Button(onClick = { if (proof != null) vm.uploadScan() else sheet = Sheet.PORTAL }, enabled = !state.busy, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                Text(if (proof == null) "File to portal" else if (proof.kind == "receipt") "File green card" else "File confirmation", fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
        state.proofTarget?.let { p ->
            Text(
                "Proof of service for \"${p.letter}\": this scan files as the letter's ${if (p.kind == "receipt") "sub-exhibit (signed return receipt)" else "addendum (delivery confirmation)"}.",
                color = Gold, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
        Spacer(Modifier.height(6.dp))

        // Bottom action bar: Edit | Print | Extract Text | Export
        Row(Modifier.fillMaxWidth().background(Card)) {
            ActionButton(Icons.Default.Edit, "Edit", !state.busy, { sheet = Sheet.EDIT }, Modifier.weight(1f))
            ActionButton(RtIcons.Print, "Print", !state.busy, vm::print, Modifier.weight(1f))
            ActionButton(RtIcons.Text, "Extract text", !state.busy, { if (pages.size > 1) askExtract = true else vm.extractText(false) }, Modifier.weight(1f))
            ActionButton(RtIcons.Export, "Export", !state.busy, { sheet = Sheet.EXPORT }, Modifier.weight(1f))
        }
    }

    when (sheet) {
        Sheet.EDIT -> ModalBottomSheet(onDismissRequest = { sheet = null }, containerColor = Card) { EditSheet(vm, state, current, onCorners = { sheet = null; cornersFor = current }) { sheet = null } }
        Sheet.EXPORT -> ModalBottomSheet(onDismissRequest = { sheet = null }, containerColor = Card) { ExportSheet(vm, state, saveAs) { sheet = null } }
        Sheet.PORTAL -> ModalBottomSheet(onDismissRequest = { sheet = null }, containerColor = Card) { PortalSheet(vm, state) { sheet = null } }
        null -> Unit
    }

    cornersFor?.let { i ->
        val page = pages.getOrNull(i)
        if (page != null) CornerEditor(vm, page, onApply = { q -> vm.setQuad(i, q); cornersFor = null }, onCancel = { cornersFor = null })
    }

    if (renaming) RenameDialog(state.docTitle, onDone = { vm.rename(it); renaming = false }, onCancel = { renaming = false })

    if (askExtract) {
        AlertDialog(
            onDismissRequest = { askExtract = false },
            title = { Text("Extract text") },
            text = { Text("Read the text on this page, or on all ${pages.size} pages?") },
            confirmButton = { TextButton(onClick = { askExtract = false; vm.extractText(true) }) { Text("All pages") } },
            dismissButton = { TextButton(onClick = { askExtract = false; vm.extractText(false) }) { Text("This page") } }
        )
    }

    state.extracted?.let { text ->
        val clipboard = LocalClipboardManager.current
        AlertDialog(
            onDismissRequest = vm::dismissExtracted,
            title = { Text("Extracted text") },
            text = {
                Box(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    SelectionContainer { Text(text, fontSize = 14.sp) }
                }
            },
            confirmButton = { TextButton(onClick = { clipboard.setText(AnnotatedString(text)); vm.dismissExtracted() }) { Text("Copy") } },
            dismissButton = { TextButton(onClick = vm::dismissExtracted) { Text("Close") } }
        )
    }
}

@Composable
private fun PagePreview(vm: ScannerViewModel, page: DocPage) {
    val bitmap by produceState<Bitmap?>(initialValue = null, page) { value = runCatching { vm.preview(page) }.getOrNull() }
    val bmp = bitmap
    if (bmp == null) CircularProgressIndicator(color = Gold)
    else Image(
        bmp.asImageBitmap(), contentDescription = "Scanned page",
        contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()
    )
}

@Composable
private fun PaperCard(content: @Composable () -> Unit) {
    Surface(color = Color.White, shape = RoundedCornerShape(6.dp), modifier = Modifier.fillMaxSize()) {
        Box(Modifier.padding(16.dp)) { content() }
    }
}

@Composable
private fun TextPreview(vm: ScannerViewModel, state: UiState, page: DocPage) {
    LaunchedEffect(page.ocrKey) { vm.ensureOcr(page) }
    val result = state.ocr[page.ocrKey]
    PaperCard {
        if (result == null) ReadingText()
        else Column(Modifier.verticalScroll(rememberScrollState())) {
            SelectionContainer { Text(result.text.ifBlank { "No text found on this page." }, color = Color(0xFF111111), fontSize = 14.sp) }
        }
    }
}

@Composable
private fun TablePreview(vm: ScannerViewModel, state: UiState, page: DocPage) {
    LaunchedEffect(page.ocrKey) { vm.ensureOcr(page) }
    val result = state.ocr[page.ocrKey]
    PaperCard {
        if (result == null) ReadingText()
        else if (result.rows.isEmpty()) Text("No text found on this page.", color = Color(0xFF111111))
        else Column(Modifier.verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState())) {
            result.rows.forEach { row ->
                Row {
                    row.forEach { cell ->
                        Box(Modifier.widthIn(min = 64.dp, max = 220.dp).background(Color(0xFFF4F4F5)).padding(1.dp)) {
                            Text(cell, color = Color(0xFF111111), fontSize = 12.sp, modifier = Modifier.background(Color.White).padding(6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadingText() {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        CircularProgressIndicator(color = Gold)
        Spacer(Modifier.height(10.dp))
        Text("Reading text on the phone…", color = Color(0xFF555555), fontSize = 13.sp)
    }
}

@Composable
private fun EditSheet(vm: ScannerViewModel, state: UiState, index: Int, onCorners: () -> Unit, close: () -> Unit) {
    val page = state.pages.getOrNull(index) ?: return
    Column(Modifier.fillMaxWidth().padding(20.dp)) {
        Text("Edit page ${index + 1} of ${state.pages.size}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(Modifier.height(14.dp))
        Text("Filter", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        PillRow(PageFilter.entries, page.filter, { it.label }, { vm.setFilter(index, it) })
        if (state.pages.size > 1) TextButton(onClick = { vm.setFilterAll(page.filter) }) { Text("Use ${page.filter.label} on all pages") }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onCorners, shape = RoundedCornerShape(12.dp)) {
            Text(if (page.quad == null) "Crop / adjust corners" else "Adjust corners (cropped)")
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { vm.rotate(index, -90) }, shape = RoundedCornerShape(12.dp)) { Text("Rotate left") }
            OutlinedButton(onClick = { vm.rotate(index, 90) }, shape = RoundedCornerShape(12.dp)) { Text("Rotate right") }
        }
        if (state.pages.size > 1) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { vm.movePage(index, -1) }, enabled = index > 0, shape = RoundedCornerShape(12.dp)) { Text("Move earlier") }
                OutlinedButton(onClick = { vm.movePage(index, 1) }, enabled = index < state.pages.size - 1, shape = RoundedCornerShape(12.dp)) { Text("Move later") }
            }
        }
        Spacer(Modifier.height(10.dp))
        TextButton(onClick = { vm.deletePage(index); close() }) { Text("Delete this page", color = Bad) }
        Text("To retake a page, delete it and use + Add pages.", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ExportSheet(vm: ScannerViewModel, state: UiState, saveAs: (OutFormat, String) -> Unit, close: () -> Unit) {
    var name by remember { mutableStateOf(state.docTitle) }
    val base = com.reputationtenability.scanner.doc.ScanNaming.safeFileName(name, state.docTitle)
    Column(Modifier.fillMaxWidth().padding(20.dp)) {
        Text("Export", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = name, onValueChange = { name = it.take(80) }, singleLine = true,
            label = { Text("File name") }, supportingText = { Text("$base.${state.format.ext}") },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(6.dp))
        PillRow(OutFormat.entries, state.format, { it.label }, vm::setFormat)
        Spacer(Modifier.height(8.dp))
        Text(
            when (state.format) {
                OutFormat.IMAGE -> "One JPG per page, with your filters."
                OutFormat.PDF -> "One PDF with all ${state.pages.size} page(s)." + if (state.pageNumbers) " Page numbers at the bottom." else ""
                OutFormat.WORD -> "A Word file with the text read from each page (layout and images are not kept)."
                OutFormat.EXCEL -> "An Excel file, one sheet per page. Columns are detected from gaps in the text; amounts become numbers."
            },
            color = Muted, fontSize = 13.sp
        )
        if (state.format == OutFormat.PDF) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Page numbers (1/${state.pages.size}) at the bottom", Modifier.weight(1f))
                Switch(checked = state.pageNumbers, onCheckedChange = vm::setPageNumbers)
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(onClick = { vm.rename(name); close(); vm.share(state.format) }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp)) {
            Text("Share ${state.format.label}", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        val canSaveImages = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        OutlinedButton(
            onClick = {
                vm.rename(name)
                close()
                when (state.format) {
                    OutFormat.IMAGE -> vm.saveImagesToGallery()
                    else -> saveAs(state.format, "$base.${state.format.ext}")
                }
            },
            enabled = state.format != OutFormat.IMAGE || canSaveImages,
            modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp)
        ) { Text(if (state.format == OutFormat.IMAGE) "Save to gallery" else "Save to phone") }
        Spacer(Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PortalSheet(vm: ScannerViewModel, state: UiState, close: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(20.dp)) {
        Text("File to my portal", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("Sent as one PDF and labeled as the next exhibit in your billing-error file.", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(14.dp))
        ExposedDropdownMenuBox(expanded = menuOpen, onExpandedChange = { menuOpen = it }) {
            OutlinedTextField(
                value = state.categories.firstOrNull { it.value == state.category }?.label ?: state.category,
                onValueChange = {}, readOnly = true, label = { Text("Exhibit category") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuOpen) },
                modifier = Modifier.menuAnchor().fillMaxWidth()
            )
            ExposedDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                state.categories.forEach { c ->
                    DropdownMenuItem(text = { Text(c.label) }, onClick = { vm.setCategory(c.value); menuOpen = false })
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = state.cycle, onValueChange = vm::setCycle, label = { Text("Billing cycle (optional)") },
            placeholder = { Text("07/15/25 – 08/05/25") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("First statement on the account", Modifier.weight(1f))
            Switch(checked = state.isFirstStatement, onCheckedChange = vm::setFirstStatement)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Page numbers (1/${state.pages.size}) at the bottom", Modifier.weight(1f))
            Switch(checked = state.pageNumbers, onCheckedChange = vm::setPageNumbers)
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { close(); vm.uploadScan() }, enabled = !state.busy,
            modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(12.dp)
        ) { Text("Upload ${state.pages.size} page(s)", fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun RenameDialog(current: String, onDone: (String) -> Unit, onCancel: () -> Unit) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Rename document") },
        text = { OutlinedTextField(value = text, onValueChange = { text = it.take(80) }, singleLine = true, modifier = Modifier.width(280.dp)) },
        confirmButton = { TextButton(onClick = { onDone(text) }, enabled = text.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } }
    )
}

/** Opens the share sheet / print dialog when the ViewModel has a file ready. */
@Composable
internal fun ShareAndPrintEffects(vm: ScannerViewModel, state: UiState, context: Context) {
    LaunchedEffect(state.share) {
        val req = state.share ?: return@LaunchedEffect
        vm.shareHandled()
        val authority = "${context.packageName}.files"
        val uris: List<Uri> = req.files.map { FileProvider.getUriForFile(context, authority, it) }
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
        intent.type = req.mime
        intent.putExtra(Intent.EXTRA_SUBJECT, req.title)
        intent.clipData = ClipData.newRawUri(req.title, uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { context.startActivity(Intent.createChooser(intent, "Share ${req.title}")) }
            .onFailure { vm.showError("No app on this phone can receive that file.") }
    }
    LaunchedEffect(state.print) {
        val req = state.print ?: return@LaunchedEffect
        vm.printHandled()
        val pm = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        pm.print(req.title, PdfPrintAdapter(req.pdf, req.title, req.pages), null)
    }
}
