package com.reputationtenability.scanner.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.reputationtenability.scanner.data.ApiException
import com.reputationtenability.scanner.data.CallEntry
import com.reputationtenability.scanner.data.Category
import com.reputationtenability.scanner.data.PhoneCall
import com.reputationtenability.scanner.data.recentPhoneCalls
import com.reputationtenability.scanner.data.Exhibit
import com.reputationtenability.scanner.data.FiledExhibit
import com.reputationtenability.scanner.data.PortalApi
import com.reputationtenability.scanner.data.Session
import com.reputationtenability.scanner.pdf.PdfEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Screen { Login, Scan, Exhibits, Calls }

data class UiState(
    val screen: Screen = Screen.Login,
    val userName: String? = null,
    val busy: Boolean = false,
    val busyLabel: String = "",
    val error: String? = null,
    val categories: List<Category> = DEFAULT_CATEGORIES,
    val category: String = "statements",
    val cycle: String = "",
    val isFirstStatement: Boolean = false,
    val pages: List<Uri> = emptyList(),
    val receipt: FiledExhibit? = null,
    val exhibits: List<Exhibit> = emptyList(),
    val calls: List<CallEntry> = emptyList(),
    val phoneCalls: List<PhoneCall>? = null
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

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        if (session.token != null) {
            _state.update { it.copy(screen = Screen.Scan, userName = session.displayName) }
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
    fun setPages(uris: List<Uri>) = _state.update { it.copy(pages = uris, receipt = null) }
    fun clearPages() = _state.update { it.copy(pages = emptyList()) }
    fun showError(message: String) = _state.update { it.copy(error = message) }

    fun go(screen: Screen) {
        _state.update { it.copy(screen = screen, error = null) }
        if (screen == Screen.Exhibits) refreshExhibits()
        if (screen == Screen.Calls) refreshCalls()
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

    fun login(identifier: String, password: String) {
        if (identifier.isBlank() || password.isBlank()) return showError("Enter your username or email and password.")
        launchBusy("Signing in…") {
            val (token, name) = api.login(identifier.trim(), password)
            session.token = token
            session.displayName = name
            _state.update { it.copy(screen = Screen.Scan, userName = name) }
        }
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
            val (token, name) = api.googleExchange(code, verifier)
            session.token = token
            session.displayName = name
            _state.update { it.copy(screen = Screen.Scan, userName = name) }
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

    /** Build one PDF from the scanned pages with PdfEngine, then file it as the next exhibit. */
    fun uploadScan() {
        val s = _state.value
        val token = session.token ?: return logout()
        if (s.pages.isEmpty()) return showError("Scan at least one page first.")
        launchBusy("Building PDF…") {
            val stamp = SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date())
            val fileName = "RT-Scan-$stamp.pdf"
            val out = File(getApplication<Application>().cacheDir, fileName)
            withContext(Dispatchers.IO) {
                val bitmaps = s.pages.map { decodeScaled(it) }
                try {
                    pdf.createPdfFromBitmaps(bitmaps, out, PdfEngine.PageSize.LETTER, quality = 85)
                } finally {
                    bitmaps.forEach { it.recycle() }
                }
            }
            _state.update { it.copy(busyLabel = "Uploading to your portal…") }
            try {
                val filed = api.uploadExhibit(token, out, fileName, s.category, s.cycle, s.isFirstStatement)
                _state.update { it.copy(receipt = filed, pages = emptyList(), cycle = "", isFirstStatement = false) }
            } finally {
                out.delete()
            }
        }
    }

    /** Decode a scanned page, downscaling large photos to keep memory in check (~2000px long edge). */
    private fun decodeScaled(uri: Uri): Bitmap {
        val resolver = getApplication<Application>().contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 2000) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw ApiException("Could not read a scanned page. Please scan again.")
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
