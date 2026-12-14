package com.reputationtenability.scanner.ui

import android.app.Application
import android.content.ContentValues
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.reputationtenability.scanner.data.ApiException
import com.reputationtenability.scanner.data.TwoFactorRequired
import com.reputationtenability.scanner.data.CallEntry
import com.reputationtenability.scanner.data.MailDetail
import com.reputationtenability.scanner.data.MailOverview
import com.reputationtenability.scanner.data.Category
import com.reputationtenability.scanner.data.ServiceRegister
import com.reputationtenability.scanner.data.Audit
import com.reputationtenability.scanner.data.Intake
import com.reputationtenability.scanner.data.CaselawBank
import com.reputationtenability.scanner.data.Operator
import com.reputationtenability.scanner.data.OutDraft
import com.reputationtenability.scanner.data.OutputContract
import com.reputationtenability.scanner.data.Templates
import com.reputationtenability.scanner.data.TplDraft
import com.reputationtenability.scanner.data.DisputeCenter
import com.reputationtenability.scanner.data.AuditIdentity
import com.reputationtenability.scanner.data.Workspace
import com.reputationtenability.scanner.data.PhoneCall
import com.reputationtenability.scanner.data.recentPhoneCalls
import com.reputationtenability.scanner.data.RecorderState
import com.reputationtenability.scanner.data.ExhibitList
import com.reputationtenability.scanner.data.LoggedViolation
import android.media.MediaPlayer
import com.reputationtenability.scanner.data.Exhibit
import com.reputationtenability.scanner.data.FiledExhibit
import com.reputationtenability.scanner.data.PortalApi
import com.reputationtenability.scanner.data.Session
import com.reputationtenability.scanner.doc.DocDetect
import com.reputationtenability.scanner.doc.OcrPage
import com.reputationtenability.scanner.doc.OcrService
import com.reputationtenability.scanner.doc.OfficeWriter
import com.reputationtenability.scanner.doc.PageFilter
import com.reputationtenability.scanner.doc.PageRender
import com.reputationtenability.scanner.doc.ScanNaming
import com.reputationtenability.scanner.pdf.PdfEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class Screen { Login, Scan, Camera, Document, Exhibits, Calls, Workspace, CollectorMail }

enum class ScanMode(val label: String, val pageLimit: Int) { SINGLE("Single page", 1), MULTIPLE("Multiple pages", 20) }

enum class Preset(val label: String, val blurb: String, val defaultFilter: PageFilter) {
    QUICK("Quick scan", "Point and shoot. Edges are found and the page is flattened automatically.", PageFilter.ORIGINAL),
    CLEAN("Clean text", "For letters, forms and statements: whiter paper and sharper text.", PageFilter.MAGIC),
    CONVERT("Convert file", "Pick photos or a PDF already on your phone and turn them into Image, PDF, Word or Excel.", PageFilter.ORIGINAL)
}

enum class OutFormat(val label: String, val ext: String, val mime: String) {
    IMAGE("Image", "jpg", "image/jpeg"),
    PDF("PDF", "pdf", "application/pdf"),
    WORD("Word", "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    EXCEL("Excel", "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
}

/**
 * One page of the open document: the captured image plus the edits applied to it.
 * [quad] = page corners (normalised TL, TR, BR, BL) to flatten; null = use the whole image.
 */
data class DocPage(val uri: Uri, val filter: PageFilter = PageFilter.ORIGINAL, val rotation: Int = 0, val quad: List<Float>? = null) {
    val ocrKey: String get() = "$uri#$rotation#${quad?.joinToString(",") { "%.3f".format(java.util.Locale.US, it) } ?: "full"}"
}

/** A scan to be filed as proof for a register row instead of as a new exhibit. */
data class ProofTarget(val entryId: Int, val kind: String, val letter: String)

data class ShareRequest(val files: List<File>, val mime: String, val title: String)
data class PrintRequest(val pdf: File, val title: String, val pages: Int)

data class UiState(
    val screen: Screen = Screen.Login,
    val userName: String? = null,
    val userEmail: String? = null,
    /** Staff ("admin") see the back-office menu; clients see the client-portal menu. */
    val staff: Boolean = false,
    val busy: Boolean = false,
    val busyLabel: String = "",
    val error: String? = null,
    /** Set while the sign-in screen asks for a two-factor code (the portal's short-lived challenge). */
    val twoFactorChallenge: String? = null,
    val categories: List<Category> = DEFAULT_CATEGORIES,
    val category: String = "statements",
    val cycle: String = "",
    val isFirstStatement: Boolean = false,
    val mode: ScanMode = ScanMode.MULTIPLE,
    val preset: Preset = Preset.QUICK,
    val pages: List<DocPage> = emptyList(),
    /** Photos taken on the camera screen that haven't been added to the document yet. */
    val shots: List<DocPage> = emptyList(),
    /** The camera was opened from "+ Add pages" (shots are appended to the open document). */
    val shotsAppend: Boolean = false,
    val docTitle: String = "",
    val format: OutFormat = OutFormat.IMAGE,
    /** Print "1/3", "2/3"… at the bottom of each PDF page (export, print and portal filing). */
    val pageNumbers: Boolean = true,
    val pageIndex: Int = 0,
    val ocr: Map<String, OcrPage> = emptyMap(),
    val ocrLoading: Set<String> = emptySet(),
    val extracted: String? = null,
    val share: ShareRequest? = null,
    val print: PrintRequest? = null,
    val notice: String? = null,
    val receipt: FiledExhibit? = null,
    val exhibits: List<Exhibit> = emptyList(),
    val calls: List<CallEntry> = emptyList(),
    /** Collector Mail: mailboxes and saved emails, and the email open on screen. */
    val mail: MailOverview? = null,
    val mailDetail: MailDetail? = null,
    val phoneCalls: List<PhoneCall>? = null,
    val recorder: RecorderState? = null,
    /** Complaint-ready list + case names, shown in the Exhibits tab. */
    val exhibitList: ExhibitList? = null,
    /** Violation log; null while the panel is closed. */
    val violations: List<LoggedViolation>? = null,
    /** Defendant from the case folder, used to prefill new violations. */
    val caseDefendant: String = "",
    /** Recording currently playing, or null. */
    val playingId: Int? = null,
    /** The ICM workspace document, loaded the first time the Workspace tab opens. */
    val workspace: Workspace? = null,
    /** Proof of Service register; null while the panel is closed. */
    val service: ServiceRegister? = null,
    /** The same register, loaded for the tracking cards under the audit letters. */
    val auditService: ServiceRegister? = null,
    /** Set while scanning a delivery confirmation or green card for a register row. */
    val proofTarget: ProofTarget? = null,
    /** Metro 2 credit-report audit; null while the panel is closed. */
    val audit: Audit? = null,
    /** Intake module (questionnaire, extraction sheets, timeline, routing); null while the panel is closed. */
    val intake: Intake? = null,
    /** Dispute Center; null while the panel is closed. */
    val disputes: DisputeCenter? = null,
    /** Case-law bank; null while the panel is closed. */
    val caselaw: CaselawBank? = null,
    /** The Operator; null while the panel is closed. */
    val operator: Operator? = null,
    /** Output contract (Section 13 + THE CHIEF); null while the panel is closed. */
    val output: OutputContract? = null,
    /** Template revision (Stage 08); null while the panel is closed. */
    val templates: Templates? = null
)

val DEFAULT_CATEGORIES = listOf(
    Category("statements", "Periodic Statements"),
    Category("credit_reports", "Credit Reports & Balances"),
    Category("disputes", "Disputes & Correspondence"),
    Category("agreement", "Cardmember Agreement / Credit Documents"),
    Category("tracking", "Proof of Mailing / Tracking"),
    Category("scores", "Score Reports & Damages"),
    Category("responses", "Creditor Responses")
)

class ScannerViewModel(app: Application) : AndroidViewModel(app) {
    private val api = PortalApi()
    private val session = Session(app)
    private val pdf = PdfEngine()
    private val ocrService = OcrService()
    private val resolver get() = getApplication<Application>().contentResolver
    private val cache get() = getApplication<Application>().cacheDir

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        if (session.token != null) {
            _state.update { it.copy(screen = Screen.Scan, userName = session.displayName, userEmail = session.email, staff = session.role == "admin") }
        }
        viewModelScope.launch {
            runCatching { api.categories() }.onSuccess { list -> if (list.isNotEmpty()) _state.update { it.copy(categories = list) } }
        }
    }

    fun dismissError() = _state.update { it.copy(error = null) }
    fun dismissReceipt() = _state.update { it.copy(receipt = null) }
    fun setCategory(value: String) = _state.update { it.copy(category = value) }
    fun setCycle(value: String) = _state.update { it.copy(cycle = value.take(40)) }
    fun setFirstStatement(value: Boolean) = _state.update { it.copy(isFirstStatement = value) }
    fun clearPages() = _state.update { it.copy(pages = emptyList(), pageIndex = 0, screen = Screen.Scan) }
    fun showError(message: String) = _state.update { it.copy(error = message) }

    fun go(screen: Screen) {
        _state.update { it.copy(screen = screen, error = null, proofTarget = if (screen == Screen.Camera || screen == Screen.Document) it.proofTarget else null) }
        if (screen == Screen.Exhibits) refreshExhibits()
        if (screen == Screen.Calls) refreshCalls()
        if (screen == Screen.CollectorMail) refreshMail()
        if (screen == Screen.Workspace && _state.value.workspace == null) loadWorkspace()
    }

    fun loadWorkspace() {
        val token = session.token ?: return logout()
        launchBusy("Loading the workspace…") {
            val doc = api.workspace(token)
            _state.update { it.copy(workspace = doc) }
        }
    }

    fun shareWorkspacePdf() {
        val token = session.token ?: return logout()
        launchBusy("Downloading the PDF…") {
            val f = File(File(cache, "exports").apply { mkdirs() }, "ICM-RT-003_Reputation-Tenability-Workspace.pdf")
            api.workspacePdf(token, f)
            _state.update { it.copy(share = ShareRequest(listOf(f), "application/pdf", "Workspace PDF")) }
        }
    }


    // ── Scanner: capture options ─────────────────────────────────────────
    fun setMode(value: ScanMode) = _state.update { it.copy(mode = value) }
    fun setPreset(value: Preset) = _state.update { it.copy(preset = value) }

    /** Pages arrived from Google's scanner or the importer. [append] adds to the open document ("Add pages"). */
    fun onScanned(uris: List<Uri>, append: Boolean) {
        if (uris.isEmpty()) return
        addPages(uris.map { DocPage(it, _state.value.preset.defaultFilter) }, append)
    }

    private fun addPages(added: List<DocPage>, append: Boolean) {
        if (added.isEmpty()) return
        _state.update { s ->
            val keep = if (append) s.pages else emptyList()
            s.copy(
                pages = (keep + added).take(MAX_PAGES),
                pageIndex = if (append) keep.size.coerceAtMost(MAX_PAGES - 1) else 0,
                docTitle = if (append && s.docTitle.isNotBlank()) s.docTitle else ScanNaming.autoName(),
                // A new scan opens as one PDF; the < 1/3 > arrows page through it.
                format = if (append) s.format else OutFormat.PDF,
                screen = Screen.Document, receipt = null, error = null, shots = emptyList()
            )
        }
    }

    // ── Scanner: our own camera screen ───────────────────────────────────
    /** Pages the camera may still take: the mode's limit and the 20-page document limit. */
    fun cameraRoom(s: UiState = _state.value): Int {
        val base = if (s.shotsAppend) s.pages.size else 0
        return minOf(s.mode.pageLimit, MAX_PAGES - base) - s.shots.size
    }

    /** Scan screen: Single scan or Multiple scan opens the camera in that mode. */
    fun startScan(mode: ScanMode) {
        _state.update { it.copy(mode = mode, preset = if (it.preset == Preset.CONVERT) Preset.QUICK else it.preset) }
        openCamera(false)
    }

    fun openCamera(append: Boolean) {
        val s = _state.value
        if (append && s.pages.size >= MAX_PAGES) return showError("A document can have up to $MAX_PAGES pages.")
        _state.update { it.copy(screen = Screen.Camera, shots = emptyList(), shotsAppend = append && it.pages.isNotEmpty(), error = null, receipt = null) }
    }

    /** A photo was saved by the camera; [quad] is the page outline seen at that moment (upright, normalised). */
    fun onCaptured(file: File, quad: List<Float>?) {
        _state.update { s -> s.copy(shots = s.shots + DocPage(Uri.fromFile(file), s.preset.defaultFilter, 0, quad)) }
        if (cameraRoom() <= 0) finishCapture()
    }

    fun undoLastShot() = _state.update { s -> s.copy(shots = s.shots.dropLast(1)) }

    /** "Next": the photos become pages of the document. */
    fun finishCapture() {
        val s = _state.value
        if (s.shots.isEmpty()) return closeCamera()
        addPages(s.shots, s.shotsAppend)
    }

    fun closeCamera() = _state.update { s ->
        s.copy(shots = emptyList(), screen = if (s.shotsAppend && s.pages.isNotEmpty()) Screen.Document else Screen.Scan)
    }

    /** Small upright image for the camera's last-shot thumbnail. */
    suspend fun thumbnail(uri: Uri): Bitmap = withContext(Dispatchers.IO) { PageRender.load(resolver, uri, 240) }

    /** Upright, un-cropped page image for the corner editor. */
    suspend fun original(page: DocPage): Bitmap = withContext(Dispatchers.IO) { PageRender.load(resolver, page.uri, 1400) }

    fun setQuad(i: Int, quad: List<Float>?) = editPage(i) { it.copy(quad = quad?.takeUnless(DocDetect::isFull)) }

    /** "Convert file": photos and/or PDFs from the phone become pages of a new document. */
    fun importFiles(uris: List<Uri>, append: Boolean) {
        if (uris.isEmpty()) return
        launchBusy("Importing…") {
            val pages = withContext(Dispatchers.IO) {
                val dir = File(cache, "pages").apply { mkdirs() }
                val out = mutableListOf<Uri>()
                for (uri in uris) {
                    val room = MAX_PAGES - out.size
                    if (room <= 0) break
                    val type = resolver.getType(uri).orEmpty()
                    if (type == "application/pdf") {
                        PageRender.pdfToImages(resolver, uri, dir, room).forEach { out += Uri.fromFile(it) }
                    } else if (type.startsWith("image/")) {
                        // Copy so the page stays readable after the picker's access expires.
                        val f = File(dir, "import_${System.nanoTime()}.jpg")
                        val bmp = PageRender.load(resolver, uri, 2400)
                        PageRender.saveJpeg(bmp, f); bmp.recycle()
                        out += Uri.fromFile(f)
                    }
                }
                out
            }
            if (pages.isEmpty()) throw IllegalStateException("Choose photos or a PDF.")
            if (_state.value.screen == Screen.Camera) {
                // Imported from the camera screen: they join the photos taken so far.
                val room = cameraRoom()
                _state.update { s -> s.copy(shots = s.shots + pages.take(maxOf(0, room)).map { DocPage(it, s.preset.defaultFilter) }) }
                if (cameraRoom() <= 0) finishCapture()
            } else onScanned(pages, append)
        }
    }

    // ── Scanner: the open document ───────────────────────────────────────
    fun rename(title: String) = _state.update { it.copy(docTitle = title.trim().take(80).ifBlank { it.docTitle }) }
    fun setPageNumbers(on: Boolean) = _state.update { it.copy(pageNumbers = on) }
    fun setFormat(value: OutFormat) = _state.update { it.copy(format = value) }
    fun setPageIndex(i: Int) = _state.update { it.copy(pageIndex = i.coerceIn(0, maxOf(0, it.pages.size - 1))) }
    fun setFilter(i: Int, f: PageFilter) = editPage(i) { it.copy(filter = f) }
    fun rotate(i: Int, degrees: Int) = editPage(i) { it.copy(rotation = ((it.rotation + degrees) % 360 + 360) % 360) }
    fun setFilterAll(f: PageFilter) = _state.update { s -> s.copy(pages = s.pages.map { it.copy(filter = f) }) }

    fun movePage(i: Int, delta: Int) = _state.update { s ->
        val j = i + delta
        if (i !in s.pages.indices || j !in s.pages.indices) return@update s
        val list = s.pages.toMutableList(); val p = list.removeAt(i); list.add(j, p)
        s.copy(pages = list, pageIndex = j)
    }

    fun deletePage(i: Int) = _state.update { s ->
        if (i !in s.pages.indices) return@update s
        val list = s.pages.toMutableList().also { it.removeAt(i) }
        if (list.isEmpty()) s.copy(pages = list, pageIndex = 0, screen = Screen.Scan)
        else s.copy(pages = list, pageIndex = i.coerceAtMost(list.size - 1))
    }

    private fun editPage(i: Int, change: (DocPage) -> DocPage) = _state.update { s ->
        if (i !in s.pages.indices) s else s.copy(pages = s.pages.toMutableList().also { it[i] = change(it[i]) })
    }

    /** Preview-sized image of a page with its edits (for the viewer). */
    suspend fun preview(page: DocPage): Bitmap = withContext(Dispatchers.IO) {
        PageRender.process(resolver, page.uri, page.rotation, page.filter, 1600, page.quad)
    }

    /** Read a page's text in the background (Word/Excel preview). Cached per page + rotation. */
    fun ensureOcr(page: DocPage) {
        val key = page.ocrKey
        val s = _state.value
        if (key in s.ocr || key in s.ocrLoading) return
        _state.update { it.copy(ocrLoading = it.ocrLoading + key) }
        viewModelScope.launch {
            runCatching { readPage(page) }
                .onSuccess { r -> _state.update { it.copy(ocr = it.ocr + (key to r), ocrLoading = it.ocrLoading - key) } }
                .onFailure { _state.update { it.copy(ocrLoading = it.ocrLoading - key, error = "Couldn't read text on that page. Google Play services may still be downloading the text reader; try again in a minute.") } }
        }
    }

    private suspend fun readPage(page: DocPage): OcrPage {
        _state.value.ocr[page.ocrKey]?.let { return it }
        // Text is read from the un-filtered page (filters can erase faint text), at the page's rotation.
        val bmp = withContext(Dispatchers.IO) { PageRender.process(resolver, page.uri, page.rotation, PageFilter.ORIGINAL, 2400, page.quad) }
        try {
            val r = ocrService.read(bmp)
            _state.update { it.copy(ocr = it.ocr + (page.ocrKey to r)) }
            return r
        } finally {
            bmp.recycle()
        }
    }

    fun extractText(allPages: Boolean) {
        val s = _state.value
        if (s.pages.isEmpty()) return
        launchBusy("Reading text…") {
            val targets = if (allPages) s.pages else listOf(s.pages[s.pageIndex.coerceIn(s.pages.indices)])
            val texts = targets.mapIndexed { i, p ->
                _state.update { it.copy(busyLabel = "Reading text… page ${i + 1} of ${targets.size}") }
                readPage(p).text
            }
            val joined = if (targets.size == 1) texts.first()
            else texts.mapIndexed { i, t -> "Page ${i + 1}\n$t" }.joinToString("\n\n")
            _state.update { it.copy(extracted = joined.ifBlank { "No text was found. Try a sharper, well-lit scan." }) }
        }
    }

    fun dismissExtracted() = _state.update { it.copy(extracted = null) }
    fun shareHandled() = _state.update { it.copy(share = null) }
    fun printHandled() = _state.update { it.copy(print = null) }
    fun dismissNotice() = _state.update { it.copy(notice = null) }
    fun showNotice(message: String) = _state.update { it.copy(notice = message) }

    /** Build the export in the chosen format and open the share sheet. */
    fun share(format: OutFormat) {
        launchBusy("Preparing ${format.label}…") {
            val files = buildExport(format)
            _state.update { it.copy(share = ShareRequest(files, format.mime, it.docTitle)) }
        }
    }

    /** Write a single-file export (PDF/Word/Excel) to a location the user picked. */
    fun saveTo(format: OutFormat, target: Uri) {
        launchBusy("Saving ${format.label}…") {
            val file = buildExport(format).single()
            withContext(Dispatchers.IO) {
                resolver.openOutputStream(target)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                    ?: throw IllegalStateException("Couldn't write to that location.")
            }
            _state.update { it.copy(notice = "Saved ${file.name}.") }
        }
    }

    /** Images go to Pictures/RT Scanner (Android 10+). */
    fun saveImagesToGallery() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return showError("Saving to the gallery needs Android 10 or newer. Use Share instead.")
        launchBusy("Saving images…") {
            val files = buildExport(OutFormat.IMAGE)
            withContext(Dispatchers.IO) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) for (f in files) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, f.name)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/RT Scanner")
                    }
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: throw IllegalStateException("Couldn't save to the gallery.")
                    resolver.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
                }
            }
            _state.update { it.copy(notice = "Saved ${files.size} image(s) to Pictures/RT Scanner.") }
        }
    }

    fun print() {
        launchBusy("Preparing to print…") {
            val pdfFile = buildExport(OutFormat.PDF).single()
            _state.update { it.copy(print = PrintRequest(pdfFile, it.docTitle, it.pages.size)) }
        }
    }

    /** Files for the chosen format, written to cache/exports (shared through FileProvider). */
    private suspend fun buildExport(format: OutFormat): List<File> {
        val s = _state.value
        if (s.pages.isEmpty()) throw IllegalStateException("Scan at least one page first.")
        val base = ScanNaming.safeFileName(s.docTitle, ScanNaming.autoName())
        val dir = File(cache, "exports").apply { deleteRecursively(); mkdirs() }
        return when (format) {
            OutFormat.IMAGE -> withContext(Dispatchers.IO) {
                s.pages.mapIndexed { i, p ->
                    val bmp = PageRender.process(resolver, p.uri, p.rotation, p.filter, 2400, p.quad)
                    val f = File(dir, if (s.pages.size == 1) "$base.jpg" else "${base}_p${i + 1}.jpg")
                    PageRender.saveJpeg(bmp, f, 92); bmp.recycle(); f
                }
            }
            OutFormat.PDF -> listOf(withContext(Dispatchers.IO) { File(dir, "$base.pdf").also { buildPdf(s.pages, it) } })
            OutFormat.WORD -> {
                val texts = s.pages.mapIndexed { i, p ->
                    _state.update { it.copy(busyLabel = "Reading text… page ${i + 1} of ${s.pages.size}") }
                    readPage(p).text
                }
                listOf(withContext(Dispatchers.IO) { File(dir, "$base.docx").also { it.writeBytes(OfficeWriter.docx(s.docTitle, texts)) } })
            }
            OutFormat.EXCEL -> {
                val sheets = s.pages.mapIndexed { i, p ->
                    _state.update { it.copy(busyLabel = "Finding tables… page ${i + 1} of ${s.pages.size}") }
                    "Page ${i + 1}" to readPage(p).rows
                }
                listOf(withContext(Dispatchers.IO) { File(dir, "$base.xlsx").also { it.writeBytes(OfficeWriter.xlsx(sheets)) } })
            }
        }
    }

    private fun buildPdf(pages: List<DocPage>, out: File) {
        val bitmaps = pages.map { PageRender.process(resolver, it.uri, it.rotation, it.filter, 2000, it.quad) }
        try {
            pdf.createPdfFromBitmaps(bitmaps, out, PdfEngine.PageSize.LETTER, quality = 85, pageNumbers = _state.value.pageNumbers)
        } finally {
            bitmaps.forEach { it.recycle() }
        }
    }

    override fun onCleared() {
        player?.release()
        ocrService.close()
        super.onCleared()
    }

    // ── Collector Mail (same records as the website's Collector emails page) ──────────────────────────────────
    fun refreshMail() {
        val token = session.token ?: return logout()
        launchBusy("Loading collector emails…") { _state.update { it.copy(mail = api.mailOverview(token)) } }
    }

    fun openMailMessage(id: Int) {
        val token = session.token ?: return logout()
        launchBusy("Opening…") { _state.update { it.copy(mailDetail = api.mailDetail(token, id)) } }
    }

    fun closeMailMessage() = _state.update { it.copy(mailDetail = null) }

    /** Saves an .eml the person picked. Nothing is changed in the file; the portal fingerprints and screens it. */
    fun uploadEml(file: java.io.File, name: String) {
        val token = session.token ?: return logout()
        launchBusy("Saving email…") {
            val duplicate = api.mailUpload(token, file, name)
            _state.update { it.copy(mail = api.mailOverview(token), notice = if (duplicate) "You already have that exact email." else "Email saved and screened.") }
        }
    }

    fun connectImap(host: String, port: Int, username: String, password: String, onDone: () -> Unit) {
        val token = session.token ?: return logout()
        launchBusy("Testing the login…") {
            api.mailConnectImap(token, host, port, username, password)
            _state.update { it.copy(mail = api.mailOverview(token), notice = "Mailbox connected. Collector emails are being collected.") }
            onDone()
        }
    }

    fun syncMail(accountId: Int) {
        val token = session.token ?: return logout()
        launchBusy("Checking the mailbox…") {
            val r = api.mailSync(token, accountId)
            _state.update { it.copy(mail = api.mailOverview(token), notice = "${r.captured} new collector email(s); ${r.duplicates} already saved.") }
        }
    }

    fun disconnectMail(accountId: Int) {
        val token = session.token ?: return logout()
        launchBusy("Disconnecting…") {
            api.mailDisconnect(token, accountId)
            _state.update { it.copy(mail = api.mailOverview(token)) }
        }
    }

    // ── Call log (synced to the portal's Call log page) ──────────────────
    fun refreshCalls() {
        val token = session.token ?: return logout()
        launchBusy("Loading call log…") {
            val list = api.calls(token)
            _state.update { it.copy(calls = list) }
        }
    }

    /** Saves a new entry (id == 0) or edits an existing one; edits show on the website too. */
    fun saveCall(entry: CallEntry, onSaved: () -> Unit) {
        val token = session.token ?: return logout()
        if (entry.collectorName.trim().length < 2) return showError("Enter who called (at least 2 characters).")
        if (entry.summary.trim().length < 3) return showError("Add a short summary of what was said.")
        launchBusy("Saving…") {
            val clean = entry.copy(
                collectorName = entry.collectorName.trim(),
                phoneNumber = entry.phoneNumber?.trim()?.ifBlank { null },
                summary = entry.summary.trim(),
                notes = entry.notes?.trim()?.ifBlank { null }
            )
            val saved = if (clean.id == 0) api.createCall(token, clean) else api.updateCall(token, clean)
            _state.update { s ->
                val rest = s.calls.filterNot { it.id == saved.id }
                s.copy(calls = (rest + saved).sortedWith(compareByDescending<CallEntry> { it.calledAt }.thenByDescending { it.id }))
            }
            onSaved()
        }
    }

    fun deleteCall(id: Int) {
        val token = session.token ?: return logout()
        launchBusy("Deleting…") {
            api.deleteCall(token, id)
            _state.update { s -> s.copy(calls = s.calls.filterNot { it.id == id }) }
        }
    }

    fun loadPhoneCalls() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { runCatching { recentPhoneCalls(getApplication()) } }
            list.onSuccess { calls -> _state.update { it.copy(phoneCalls = calls) } }
                .onFailure { showError("Couldn't read your phone's call history.") }
        }
    }

    fun closePhoneCalls() = _state.update { it.copy(phoneCalls = null) }

    // ── RT Call Recorder (recording line; audio lives on the portal) ─────
    private var player: MediaPlayer? = null

    fun refreshRecorder(quiet: Boolean = false) {
        val token = session.token ?: return logout()
        if (quiet) viewModelScope.launch {
            runCatching { api.recorder(token) }.onSuccess { r -> _state.update { it.copy(recorder = r) } }
        } else launchBusy("Loading recordings…") {
            val r = api.recorder(token)
            _state.update { it.copy(recorder = r) }
        }
    }

    fun addRecorderPhone(phone: String, onDone: () -> Unit) {
        val token = session.token ?: return logout()
        if (phone.filter(Char::isDigit).length < 10) return showError("Enter your mobile number with area code.")
        launchBusy("Saving number…") {
            val r = api.addRecorderPhone(token, phone)
            _state.update { it.copy(recorder = r, notice = "Number saved. You can now use the recording line from it.") }
            onDone()
        }
    }

    fun removeRecorderPhone(id: Int) {
        val token = session.token ?: return logout()
        launchBusy("Removing…") { _state.update { it.copy(recorder = api.removeRecorderPhone(token, id)) } }
    }

    fun attachRecording(id: Int, callLogId: Int?) {
        val token = session.token ?: return logout()
        launchBusy("Saving…") {
            val updated = api.updateRecording(token, id, callLogId)
            _state.update { s -> s.copy(recorder = s.recorder?.let { r -> r.copy(recordings = r.recordings.map { if (it.id == id) updated else it }) }) }
        }
    }

    fun deleteRecording(id: Int) {
        val token = session.token ?: return logout()
        if (_state.value.playingId == id) stopPlaying()
        launchBusy("Deleting…") {
            api.deleteRecording(token, id)
            _state.update { s -> s.copy(recorder = s.recorder?.let { r -> r.copy(recordings = r.recordings.filterNot { it.id == id }) }) }
        }
    }

    private suspend fun recordingFile(id: Int): File {
        val token = session.token ?: throw IllegalStateException("Please sign in again.")
        val f = File(File(cache, "exports").apply { mkdirs() }, "RT-call-$id.mp3")
        if (!f.exists() || f.length() == 0L) api.downloadRecording(token, id, f)
        return f
    }

    fun playRecording(id: Int) {
        stopPlaying()
        launchBusy("Loading audio…") {
            val f = recordingFile(id)
            val mp = MediaPlayer()
            try {
                mp.setDataSource(f.absolutePath)
                mp.setOnCompletionListener { stopPlaying() }
                mp.prepare()
                mp.start()
            } catch (e: Exception) {
                mp.release()
                throw IllegalStateException("This recording couldn't be played.")
            }
            player = mp
            _state.update { it.copy(playingId = id) }
        }
    }

    fun stopPlaying() {
        player?.runCatching { stop() }
        player?.release()
        player = null
        _state.update { it.copy(playingId = null) }
    }

    fun shareRecording(id: Int, title: String) {
        launchBusy("Preparing MP3…") {
            val f = recordingFile(id)
            _state.update { it.copy(share = ShareRequest(listOf(f), "audio/mpeg", title)) }
        }
    }

    fun login(identifier: String, password: String) {
        if (identifier.isBlank() || password.isBlank()) return showError("Enter your username or email and password.")
        launchBusy("Signing in…") {
            try {
                signedIn(api.login(identifier.trim(), password))
            } catch (e: TwoFactorRequired) {
                _state.update { it.copy(twoFactorChallenge = e.challenge) }
            }
        }
    }

    /** Second step for accounts with two-factor on: a 6-digit authenticator code or a recovery code. */
    fun submitTwoFactor(code: String) {
        val challenge = _state.value.twoFactorChallenge ?: return
        val trimmed = code.trim()
        if (trimmed.length < 6) return showError("Enter the 6-digit code from your authenticator app.")
        launchBusy("Checking code…") {
            try {
                signedIn(api.loginSecondFactor(challenge, trimmed))
            } catch (e: ApiException) {
                // An expired challenge means starting over; a wrong code keeps the code screen open.
                if (e.message?.contains("timed out") == true) _state.update { it.copy(twoFactorChallenge = null) }
                throw e
            }
        }
    }

    fun cancelTwoFactor() = _state.update { it.copy(twoFactorChallenge = null, error = null) }

    private fun signedIn(result: com.reputationtenability.scanner.data.SignedIn) {
        session.token = result.token
        session.displayName = result.name
        session.email = result.email
        session.role = result.role
        _state.update { it.copy(screen = Screen.Scan, userName = result.name, userEmail = result.email, staff = result.role == "admin", twoFactorChallenge = null) }
    }

    /** Start Google sign-in: returns the portal URL to open in a Custom Tab. */
    fun beginGoogleSignIn(): String {
        val bytes = ByteArray(48).also { SecureRandom().nextBytes(it) }
        val verifier = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        session.pendingGoogleVerifier = verifier
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        val challenge = Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        return api.googleStartUrl(challenge)
    }

    /** Handle rtscanner://auth?code=… or ?error=… coming back from the browser. */
    fun handleAuthRedirect(uri: Uri) {
        if (uri.scheme != "rtscanner" || uri.host != "auth") return
        val verifier = session.pendingGoogleVerifier
        session.pendingGoogleVerifier = null
        val error = uri.getQueryParameter("error")
        val code = uri.getQueryParameter("code")
        if (error != null || code == null || verifier == null) {
            return showError(
                when (error) {
                    "google_cancelled" -> "Google sign-in was cancelled."
                    "invite_only" -> "This portal is invitation-only. Ask Reputation Tenability for an invitation first."
                    "google_unavailable" -> "Google sign-in isn't available right now. Use your username and password."
                    else -> "Google sign-in didn't finish. Please try again."
                }
            )
        }
        launchBusy("Signing in with Google…") {
            try {
                signedIn(api.googleExchange(code, verifier))
            } catch (e: TwoFactorRequired) {
                _state.update { it.copy(twoFactorChallenge = e.challenge) }
            }
        }
    }

    fun logout() {
        session.clear()
        _state.value = UiState(categories = _state.value.categories)
    }

    fun refreshExhibits() {
        val token = session.token ?: return logout()
        launchBusy("Loading exhibits…") {
            val list = api.exhibits(token)
            _state.update { it.copy(exhibits = list) }
        }
    }

    fun saveExhibitDetails(id: Int, docDate: String, source: String, proves: String, statute: String, filingStatus: String, onDone: () -> Unit) {
        val token = session.token ?: return logout()
        if (!Regex("""\d{4}-\d{2}-\d{2}""").matches(docDate)) return showError("Enter the document date as YYYY-MM-DD.")
        launchBusy("Saving…") {
            api.updateExhibit(token, id, docDate, source.trim(), proves.trim(), statute.trim(), filingStatus)
            val list = api.exhibits(token)
            _state.update { it.copy(exhibits = list, notice = "Evidence log updated.") }
            onDone()
        }
    }

    fun loadExhibitList() {
        val token = session.token ?: return logout()
        launchBusy("Building list…") {
            val l = api.listOfExhibits(token)
            _state.update { it.copy(exhibitList = l) }
        }
    }

    fun saveCase(defendant: String, matter: String) {
        val token = session.token ?: return logout()
        launchBusy("Saving case…") {
            val l = api.saveCase(token, defendant.trim(), matter.trim())
            _state.update { it.copy(exhibitList = l, notice = "Case saved.") }
        }
    }

    fun closeExhibitList() = _state.update { it.copy(exhibitList = null) }

    // ── Violation log ──
    fun openViolations() {
        val token = session.token ?: return logout()
        launchBusy("Loading violation log…") {
            val list = api.violations(token)
            val case = runCatching { api.listOfExhibits(token) }.getOrNull()
            _state.update { it.copy(violations = list, exhibitList = null, service = null, audit = null, intake = null, disputes = null, caselaw = null, operator = null, output = null, templates = null, caseDefendant = case?.defendant ?: it.caseDefendant) }
        }
    }

    fun closeViolations() = _state.update { it.copy(violations = null) }

    /** The plain Billing error page (exhibits), with no module panel open on top of it. */
    fun showBillingError() {
        _state.update { it.copy(violations = null, service = null, audit = null, auditService = null, intake = null, disputes = null, caselaw = null, operator = null, output = null, templates = null, exhibitList = null) }
        go(Screen.Exhibits)
    }

    fun addViolation(
        violationDate: String, discoveryDate: String?, defendant: String, statute: String, basis: String,
        solDeadline: String?, exhibitId: Int?, onDone: () -> Unit
    ) {
        val token = session.token ?: return logout()
        if (defendant.isBlank() || statute.isBlank() || basis.isBlank()) return showError("Fill in the defendant, the statute and the factual basis.")
        launchBusy("Logging violation…") {
            val (message, list) = api.addViolation(token, violationDate, discoveryDate, defendant.trim(), statute.trim(), basis.trim(), solDeadline, exhibitId)
            _state.update { it.copy(violations = list, notice = message) }
            onDone()
        }
    }

    fun deleteViolation(id: Int) {
        val token = session.token ?: return logout()
        launchBusy("Deleting…") {
            val list = api.deleteViolation(token, id)
            _state.update { it.copy(violations = list) }
        }
    }

    // ── Proof of Service (certified-mail register) ───────────────────────
    fun openService() {
        val token = session.token ?: return logout()
        launchBusy("Loading proof of service…") {
            val reg = api.service(token)
            _state.update { it.copy(service = reg, violations = null, exhibitList = null, audit = null, intake = null, disputes = null, caselaw = null, operator = null, output = null, templates = null) }
        }
    }

    fun openDisputes() {
        val token = session.token ?: return logout()
        launchBusy("Loading the Dispute Center…") {
            val d = api.disputes(token)
            _state.update { it.copy(disputes = d, caselaw = null, operator = null, output = null, templates = null, intake = null, audit = null, service = null, violations = null, exhibitList = null) }
        }
    }

    fun closeDisputes() = _state.update { it.copy(disputes = null) }

    fun openCaselaw() {
        val token = session.token ?: return logout()
        launchBusy("Loading the case-law bank…") {
            val b = api.caselaw(token)
            _state.update { it.copy(caselaw = b, operator = null, output = null, templates = null, disputes = null, intake = null, audit = null, service = null, violations = null, exhibitList = null) }
        }
    }

    fun closeCaselaw() = _state.update { it.copy(caselaw = null) }

    fun openOperator() {
        val token = session.token ?: return logout()
        launchBusy("The Operator is reading your file…") {
            val o = api.operator(token)
            _state.update { it.copy(operator = o, output = null, templates = null, caselaw = null, disputes = null, intake = null, audit = null, service = null, violations = null, exhibitList = null) }
        }
    }

    fun closeOperator() = _state.update { it.copy(operator = null, output = null, templates = null) }

    private fun operatorCall(label: String, notice: String?, onDone: () -> Unit = {}, work: suspend (String) -> Operator) {
        val token = session.token ?: return logout()
        launchBusy(label) {
            val o = work(token)
            _state.update { it.copy(operator = o, notice = notice ?: it.notice) }
            onDone()
        }
    }

    fun answerInjury(exhibitId: Int, injury: String, note: String?) = operatorCall("Saving…", null) { api.operatorInjury(it, exhibitId, injury, note?.trim()?.ifBlank { null }) }

    fun logOperatorViolation(exhibitId: Int, basis: String, onDone: () -> Unit) {
        if (basis.trim().length < 25) return showError("Write the specific factual basis in at least one full sentence.")
        operatorCall("Logging the violation…", "Violation row logged with its own deadline.", onDone) { api.operatorViolation(it, exhibitId, basis.trim()) }
    }

    fun openTemplates() {
        val token = session.token ?: return logout()
        launchBusy("Loading your templates…") {
            val t = api.templates(token)
            _state.update { it.copy(templates = t, output = null, operator = null, caselaw = null, disputes = null, intake = null, audit = null, service = null, violations = null, exhibitList = null) }
        }
    }

    fun closeTemplates() = _state.update { it.copy(templates = null) }

    private fun templateCall(label: String, notice: String?, onDone: () -> Unit = {}, work: suspend (String) -> Templates) {
        val token = session.token ?: return logout()
        launchBusy(label) {
            val t = work(token)
            _state.update { it.copy(templates = t, notice = notice ?: it.notice) }
            onDone()
        }
    }

    fun saveTemplate(id: Int?, d: TplDraft, onDone: () -> Unit) {
        if (d.title.isBlank()) return showError("Give the template a title.")
        if (d.original.isBlank()) return showError("Paste the template text.")
        templateCall("Revising…", "Revised. Review each change, then approve.", onDone) { api.saveTemplate(it, id, d.copy(title = d.title.trim())) }
    }

    fun decideTemplateChange(id: Int, changeId: String, accept: Boolean) = templateCall("Saving…", null) { api.decideTemplateChange(it, id, changeId, accept) }

    fun approveTemplate(id: Int) = templateCall("Approving…", "Approved and locked. Send it to the Output contract next.") { api.approveTemplate(it, id) }

    fun templateToOutput(id: Int) = templateCall("Sending…", "Sent to the Output contract. Finish its gates there.") { api.templateToOutput(it, id) }

    fun reviseTemplateAgain(id: Int) = templateCall("Starting a new revision…", "New draft revision started.") { api.reviseTemplateAgain(it, id) }

    fun deleteTemplate(id: Int) = templateCall("Deleting…", "Template deleted.") { api.deleteTemplate(it, id) }

    fun openOutput() {
        val token = session.token ?: return logout()
        launchBusy("THE CHIEF is checking your documents…") {
            val o = api.output(token)
            _state.update { it.copy(output = o, templates = null, operator = null, caselaw = null, disputes = null, intake = null, audit = null, service = null, violations = null, exhibitList = null) }
        }
    }

    fun closeOutput() = _state.update { it.copy(output = null, templates = null) }

    private fun outputCall(label: String, notice: String?, onDone: () -> Unit = {}, work: suspend (String) -> OutputContract) {
        val token = session.token ?: return logout()
        launchBusy(label) {
            val o = work(token)
            _state.update { it.copy(output = o, notice = notice ?: it.notice) }
            onDone()
        }
    }

    fun saveOutput(id: Int?, d: OutDraft, onDone: () -> Unit) {
        if (d.title.isBlank()) return showError("Give the document a title.")
        outputCall("Saving…", "Saved. THE CHIEF re-checked it.", onDone) { api.saveOutput(it, id, d.copy(title = d.title.trim())) }
    }

    fun deleteOutput(id: Int) = outputCall("Deleting…", "Document deleted.") { api.deleteOutput(it, id) }

    fun importOutputLetter(roundId: Int) = outputCall("Bringing the letter in…", "Letter brought in. Finish its gates.") { api.importOutput(it, roundId) }

    fun shipOutput(id: Int) = outputCall("Shipping…", "Shipped. The text is frozen with its Section 13 block.") { api.shipOutput(it, id) }

    /** Rule 8: export the JSON backup and hand it to the share sheet (save to Drive, email it to yourself…). */
    fun exportOperatorBackup() {
        val token = session.token ?: return logout()
        launchBusy("Exporting the backup…") {
            val b = api.operatorBackup(token)
            val f = File(File(cache, "exports").apply { mkdirs() }, b.fileName.replace(Regex("[^\\w.-]+"), "_"))
            f.writeText(b.json)
            val o = api.operator(token)
            _state.update { it.copy(operator = o, share = ShareRequest(listOf(f), "application/json", "Case backup"), notice = "Backup ready. Save it somewhere off this phone too.") }
        }
    }


    private fun caselawCall(label: String, notice: String?, onDone: () -> Unit = {}, work: suspend (String) -> CaselawBank) {
        val token = session.token ?: return logout()
        launchBusy(label) {
            val b = work(token)
            _state.update { it.copy(caselaw = b, notice = notice ?: it.notice) }
            onDone()
        }
    }

    fun saveCaselawEntry(id: Int?, fields: org.json.JSONObject, onDone: () -> Unit) {
        if (fields.optString("caseName").isBlank()) return showError("Enter the case name.")
        caselawCall("Saving the draft…", "Draft saved. Read it once against the opinion, then mark it reviewed.", onDone) { api.saveCaselawEntry(it, id, fields) }
    }

    fun deleteCaselawEntry(id: Int) = caselawCall("Deleting the draft…", null) { api.deleteCaselawEntry(it, id) }
    fun reviewCaselawEntry(id: Int) = caselawCall("Marking reviewed…", "Reviewed and locked. It's in the bank and can be cited.") { api.reviewCaselawEntry(it, id) }
    fun attachPrecedent(entryId: Int, quoteIndex: Int, exhibitId: Int, because: String, onDone: () -> Unit) {
        if (because.isBlank()) return showError("Write the \"use here because\" line.")
        caselawCall("Attaching…", "Precedent attached. Copy the block into the deliverable that cites it.", onDone) { api.attachPrecedent(it, entryId, quoteIndex, exhibitId, because.trim()) }
    }
    fun deletePrecedentUse(id: Int) = caselawCall("Removing…", null) { api.deletePrecedentUse(it, id) }


    private fun disputeCall(label: String, notice: String?, onDone: () -> Unit = {}, work: suspend (String) -> DisputeCenter) {
        val token = session.token ?: return logout()
        launchBusy(label) {
            val d = work(token)
            _state.update { it.copy(disputes = d, notice = notice ?: it.notice) }
            onDone()
        }
    }

    fun saveDispute(id: Int?, fields: org.json.JSONObject, onDone: () -> Unit) {
        if (fields.optString("furnisher").isBlank() || fields.optString("accountLast4").isBlank()) return showError("Enter the furnisher and the last digits of the account.")
        disputeCall("Saving the dispute…", if (id == null) "Dispute created with one packet per bureau. Review each packet before mailing." else "Dispute updated. Letters redrafted.", onDone) { api.saveDispute(it, id, fields) }
    }

    fun deleteDispute(id: Int) = disputeCall("Deleting…", null) { api.deleteDispute(it, id) }
    fun addDisputeRound(disputeId: Int, kind: String) = disputeCall("Adding the letter…", "Letter drafted. Review and approve it before mailing.") { api.addDisputeRound(it, disputeId, kind) }
    fun patchDisputeRound(roundId: Int, patch: org.json.JSONObject) = disputeCall("Saving…", null) { api.patchDisputeRound(it, roundId, patch) }
    fun deleteDisputeRound(roundId: Int) = disputeCall("Removing…", null) { api.deleteDisputeRound(it, roundId) }
    fun acceptDisputeViolation(disputeId: Int, key: String) = disputeCall("Logging the violation…", "Added to the violation log with its own deadline.") { api.acceptDisputeViolation(it, disputeId, key) }

    fun openIntake() {
        val token = session.token ?: return logout()
        launchBusy("Loading the case intake…") {
            val i = api.intake(token)
            _state.update { it.copy(intake = i, audit = null, service = null, violations = null, exhibitList = null, disputes = null, caselaw = null, operator = null, output = null, templates = null) }
        }
    }

    fun closeIntake() = _state.update { it.copy(intake = null) }

    private fun intakeCall(label: String, notice: String?, onDone: () -> Unit = {}, work: suspend (String) -> Intake) {
        val token = session.token ?: return logout()
        launchBusy(label) {
            val i = work(token)
            _state.update { it.copy(intake = i, notice = notice ?: it.notice) }
            onDone()
        }
    }

    fun saveIntakeParams(values: org.json.JSONObject, onDone: () -> Unit) =
        intakeCall("Saving the questionnaire…", "Questionnaire saved. Routing and clocks updated.", onDone) { api.saveIntakeParams(it, values) }

    fun saveIntakeSheet(id: Int?, exhibitId: Int?, title: String?, values: org.json.JSONObject, onDone: () -> Unit) =
        intakeCall("Saving the sheet…", "Sheet saved. Check it against the document, then confirm it.", onDone) { api.saveIntakeSheet(it, id, exhibitId, title, values) }

    fun confirmIntakeSheet(id: Int, confirmed: Boolean) =
        intakeCall("Saving…", if (confirmed) "Sheet confirmed." else null) { api.confirmIntakeSheet(it, id, confirmed) }

    fun deleteIntakeSheet(id: Int) = intakeCall("Removing…", null) { api.deleteIntakeSheet(it, id) }

    fun addIntakeEvent(date: String, event: String, source: String?, statute: String?, onDone: () -> Unit) {
        if (!Regex("""\d{4}-\d{2}-\d{2}""").matches(date.trim())) return showError("Enter the date as YYYY-MM-DD.")
        if (event.isBlank()) return showError("Describe the event.")
        intakeCall("Adding the row…", "Timeline row added.", onDone) { api.addIntakeEvent(it, date.trim(), event.trim(), source?.trim()?.ifBlank { null }, statute?.trim()?.ifBlank { null }) }
    }

    fun deleteIntakeEvent(id: Int) = intakeCall("Removing…", null) { api.deleteIntakeEvent(it, id) }

    fun openAudit() {
        val token = session.token ?: return logout()
        launchBusy("Loading the audit…") {
            val a = api.audit(token)
            val reg = runCatching { api.service(token) }.getOrNull()
            _state.update { it.copy(audit = a, auditService = reg, service = null, violations = null, exhibitList = null, intake = null, disputes = null, caselaw = null, operator = null, output = null, templates = null) }
        }
    }

    fun closeAudit() = _state.update { it.copy(audit = null, auditService = null) }

    /** Saves the certified number under an audit letter: it prints on the letter and is logged in Proof of service. */
    fun logAuditCertified(mailLabel: String, number: String, onDone: () -> Unit) {
        val token = session.token ?: return logout()
        val digits = number.filter { it.isDigit() }
        if (digits.length !in 20..22) return showError("Enter the 20 to 22 digit certified number from the receipt.")
        launchBusy("Saving the certified number…") {
            val (warning, a) = api.logAuditCertified(token, mailLabel, digits, null)
            val reg = runCatching { api.service(token) }.getOrNull()
            _state.update { it.copy(audit = a, auditService = reg ?: it.auditService, notice = warning ?: "Saved. The number now prints on the letter.") }
            onDone()
        }
    }

    /** Puts a number already in Proof of service (e.g. from an uploaded receipt) on an audit letter. */
    fun useAuditReceipt(mailLabel: String, entryId: Int) {
        val token = session.token ?: return logout()
        launchBusy("Saving the certified number…") {
            val (warning, a) = api.useAuditReceipt(token, mailLabel, entryId)
            val reg = runCatching { api.service(token) }.getOrNull()
            _state.update { it.copy(audit = a, auditService = reg ?: it.auditService, notice = warning ?: "Saved. The number from Proof of service now prints on the letter.") }
        }
    }

    /** After a register change, refresh whichever view shows it (Proof of service or the audit letters). */
    private fun UiState.withRegister(reg: ServiceRegister) =
        copy(service = if (service != null || audit == null) reg else null, auditService = if (audit != null) reg else auditService)

    /** Adds ([id] null) or updates a tradeline; [fields] is the full tradeline. */
    fun saveTradeline(id: Int?, fields: org.json.JSONObject, onDone: () -> Unit) {
        val token = session.token ?: return logout()
        if (fields.optString("furnisher").isBlank() || fields.optString("accountRoot").isBlank()) return showError("Enter the furnisher and the last digits of the account.")
        launchBusy("Saving the tradeline…") {
            val a = api.saveTradeline(token, id, fields)
            _state.update { it.copy(audit = a, notice = "Tradeline saved. ${a.findings.size} defect(s) found so far.") }
            onDone()
        }
    }

    fun deleteTradeline(id: Int) {
        val token = session.token ?: return logout()
        launchBusy("Removing…") {
            val a = api.deleteTradeline(token, id)
            _state.update { it.copy(audit = a) }
        }
    }

    fun setLeftOut(id: Int, leftOut: Boolean) {
        val token = session.token ?: return logout()
        launchBusy(if (leftOut) "Leaving it out of the letters…" else "Putting it back in the letters…") {
            val (n, a) = api.setLeftOut(token, id, leftOut)
            _state.update { it.copy(audit = a, notice = "${if (leftOut) "Left out of" else "Back in"} every letter ($n bureau entr${if (n == 1) "y" else "ies"} for this account).") }
        }
    }

    fun saveIdentity(identity: AuditIdentity, onDone: () -> Unit) {
        val token = session.token ?: return logout()
        if (identity.ssnLast4 != null && !Regex("^\\d{4}$").matches(identity.ssnLast4)) return showError("SSN: enter the last 4 digits only.")
        launchBusy("Saving identifiers…") {
            val a = api.saveIdentity(token, identity)
            _state.update { it.copy(audit = a, notice = "Identifiers saved.") }
            onDone()
        }
    }

    /** Shares one letter or the defect table as a .txt file. */
    fun shareAuditText(fileName: String, title: String, text: String) {
        launchBusy("Preparing…") {
            val safe = fileName.replace(Regex("[^\\w.-]+"), "_").take(80)
            val f = File(File(cache, "exports").apply { mkdirs() }, "$safe.txt")
            f.writeText(text)
            _state.update { it.copy(share = ShareRequest(listOf(f), "text/plain", title)) }
        }
    }

    fun closeService() = _state.update { it.copy(service = null) }

    fun addService(letter: String, letterType: String, addressee: String, tracking: String, mailedDate: String?, returnReceipt: Boolean, letterExhibitId: Int?, onDone: () -> Unit) {
        val token = session.token ?: return logout()
        if (letter.isBlank() || addressee.isBlank()) return showError("Fill in the letter and the addressee.")
        if (tracking.filter { it.isDigit() }.length !in 20..22) return showError("A certified-mail number has 20 to 22 digits.")
        launchBusy("Adding to the register…") {
            val (warning, reg) = api.addService(token, letter.trim(), letterType, addressee.trim(), tracking, mailedDate, returnReceipt, letterExhibitId)
            _state.update { it.copy(service = reg, notice = warning ?: "Added. Copy the service block onto the letter before you mail it.") }
            onDone()
        }
    }

    private fun patchService(id: Int, patch: org.json.JSONObject, label: String = "Saving…") {
        val token = session.token ?: return logout()
        launchBusy(label) {
            val reg = api.updateService(token, id, patch)
            _state.update { it.withRegister(reg) }
        }
    }

    fun setServiceStatus(id: Int, status: String) {
        val now = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date())
        patchService(id, org.json.JSONObject().put("status", status).put("statusAt", now))
    }

    fun linkServiceExhibit(id: Int, exhibitId: Int) = patchService(id, org.json.JSONObject().put("letterExhibitId", exhibitId))

    fun deleteService(id: Int) {
        val token = session.token ?: return logout()
        launchBusy("Removing…") {
            val reg = api.deleteService(token, id)
            _state.update { it.withRegister(reg) }
        }
    }

    /** Scan the delivery confirmation or green card; "File" then attaches it to this register row. */
    fun scanProof(entryId: Int, kind: String, letter: String) {
        _state.update { it.copy(proofTarget = ProofTarget(entryId, kind, letter)) }
        startScan(ScanMode.MULTIPLE)
    }

    /** Attach a PDF or photo picked from the phone. */
    fun attachProofFile(entryId: Int, kind: String, file: File, mime: String, fileName: String) {
        val token = session.token ?: return logout()
        launchBusy("Filing…") {
            try {
                val (message, reg) = api.attachProof(token, entryId, kind, file, mime, fileName)
                _state.update { it.withRegister(reg).copy(notice = message) }
                refreshExhibitsQuietly(token)
            } finally {
                file.delete()
            }
        }
    }

    private suspend fun refreshExhibitsQuietly(token: String) {
        runCatching { api.exhibits(token) }.onSuccess { list -> _state.update { it.copy(exhibits = list) } }
    }

    fun shareRegister(csv: Boolean) {
        val reg = _state.value.service ?: return
        launchBusy("Preparing…") {
            val f = File(File(cache, "exports").apply { mkdirs() }, if (csv) "Service_of_Process_Register.csv" else "Service_of_Process_Register.txt")
            f.writeText(if (csv) reg.registerCsv else reg.registerText)
            _state.update { it.copy(share = ShareRequest(listOf(f), if (csv) "text/csv" else "text/plain", "Service-of-Process Register")) }
        }
    }

    fun shareExhibitList() {
        val text = _state.value.exhibitList?.text ?: return
        launchBusy("Preparing…") {
            val f = File(File(cache, "exports").apply { mkdirs() }, "List_of_Exhibits.txt")
            f.writeText(text)
            _state.update { it.copy(share = ShareRequest(listOf(f), "text/plain", "List of Exhibits")) }
        }
    }

    /** Build one PDF from the document (with its filters) and file it as the next exhibit. */
    fun uploadScan() {
        val s = _state.value
        val token = session.token ?: return logout()
        if (s.pages.isEmpty()) return showError("Scan at least one page first.")
        launchBusy("Building PDF…") {
            val fileName = ScanNaming.safeFileName(s.docTitle, ScanNaming.autoName()) + ".pdf"
            val out = File(cache, fileName)
            withContext(Dispatchers.IO) { buildPdf(s.pages, out) }
            _state.update { it.copy(busyLabel = "Uploading to your portal…") }
            val target = s.proofTarget
            if (target != null) {
                try {
                    val (message, reg) = api.attachProof(token, target.entryId, target.kind, out, "application/pdf", fileName)
                    _state.update {
                        it.withRegister(reg).copy(notice = message, proofTarget = null, pages = emptyList(), pageIndex = 0, ocr = emptyMap(), screen = Screen.Exhibits)
                    }
                    refreshExhibitsQuietly(token)
                } finally {
                    out.delete()
                }
                return@launchBusy
            }
            try {
                val filed = api.uploadExhibit(token, out, fileName, s.category, s.cycle, s.isFirstStatement)
                _state.update {
                    it.copy(receipt = filed, pages = emptyList(), pageIndex = 0, ocr = emptyMap(), cycle = "", isFirstStatement = false, screen = Screen.Scan)
                }
            } finally {
                out.delete()
            }
        }
    }

    companion object {
        const val MAX_PAGES = 20
    }

    private fun launchBusy(label: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, busyLabel = label, error = null) }
            try {
                block()
            } catch (e: ApiException) {
                if (e.unauthorized) {
                    logout()
                    _state.update { it.copy(error = "Your session expired. Please sign in again.") }
                } else {
                    _state.update { it.copy(error = e.message) }
                }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "Something went wrong. Please try again.") }
            } finally {
                _state.update { it.copy(busy = false, busyLabel = "") }
            }
        }
    }
}
