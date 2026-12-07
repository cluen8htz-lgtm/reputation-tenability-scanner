package com.reputationtenability.scanner.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reputationtenability.scanner.data.Exhibit
import com.reputationtenability.scanner.data.ServiceEntry
import com.reputationtenability.scanner.data.ServiceRegister
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val STATUSES = listOf(
    "label_created" to "Label created", "in_possession" to "USPS in possession", "in_transit" to "In transit",
    "delivered" to "Delivered", "return_receipt" to "Return receipt received", "held" to "Held at post office",
    "notice_left" to "Notice left", "returned" to "Returned to sender", "no_such_number" to "No such number"
)
private val EXCEPTIONS = setOf("held", "notice_left", "returned", "no_such_number")

private val LETTER_TYPES = listOf(
    "fcba_billing_error" to "FCBA billing-error notice (§1026.13)", "fcra_bureau" to "FCRA bureau dispute (§1681i)",
    "furnisher_direct" to "Furnisher direct dispute (§1681s-2(a)(8))", "ucc_9210" to "UCC §9-210 demand",
    "fl_77211" to "Florida §772.11 pre-suit notice", "fdcpa_validation" to "FDCPA validation request (§1692g)", "other" to "Other letter"
)

private val DAY = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
private fun todayIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
private fun daysLeft(iso: String): Long? = runCatching { (DAY.parse(iso)!!.time - DAY.parse(todayIso())!!.time) / 86_400_000L }.getOrNull()
private fun grouped(digits: String) = digits.chunked(4).joinToString(" ")

/** Copies a picked document into the cache so it can be uploaded. */
private fun copyPicked(context: Context, uri: Uri): Triple<File, String, String>? = runCatching {
    val resolver = context.contentResolver
    val mime = resolver.getType(uri) ?: "application/pdf"
    val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        ?: "proof.${if (mime.startsWith("image/")) "jpg" else "pdf"}"
    val out = File(context.cacheDir, "proof-${System.currentTimeMillis()}-${name.replace(Regex("[^\\w.-]"), "_")}")
    resolver.openInputStream(uri)!!.use { input -> out.outputStream().use { input.copyTo(it) } }
    Triple(out, mime, name)
}.getOrNull()

/** Picks a PDF or photo from the phone and files it as an entry's delivery proof ("delivery") or green card ("receipt"). */
@Composable
internal fun rememberProofPicker(vm: ScannerViewModel): (Int, String) -> Unit {
    val context = LocalContext.current
    var pickFor by remember { mutableStateOf<Pair<Int, String>?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = pickFor
        pickFor = null
        if (uri != null && target != null) {
            val picked = copyPicked(context, uri)
            if (picked == null) vm.showError("Couldn't read that file.") else vm.attachProofFile(target.first, target.second, picked.first, picked.second, picked.third)
        }
    }
    return { id, kind -> pickFor = id to kind; picker.launch(arrayOf("application/pdf", "image/*")) }
}

/** Proof of Service: the certified-mail register (workspace Stage 10). Drawn in the main window. */
@Composable
fun ProofOfServicePanel(vm: ScannerViewModel, state: UiState, reg: ServiceRegister) {
    BackHandler { vm.closeService() }
    val context = LocalContext.current
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<ServiceEntry?>(null) }
    val pickProof = rememberProofPicker(vm)

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("Billing-error file")
                Text("Proof of service", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = vm::closeService) { Icon(Icons.Default.Close, contentDescription = "Back to exhibits") }
        }
        Text("Untracked means unserved. Log every certified letter and print its number on the letter.", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { adding = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
        ) { Icon(Icons.Default.Add, contentDescription = null); Text("  Log a certified letter") }
        Spacer(Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
            if (reg.untracked.isNotEmpty()) item {
                Text("Not served yet (no certified number): ${reg.untracked.joinToString("; ")}", color = Bad, fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth().background(Bad.copy(alpha = 0.1f), RoundedCornerShape(8.dp)).padding(10.dp))
            }
            if (reg.entries.isEmpty()) item { Text("No certified letters yet. Log each one when you buy its label.", color = Muted) }
            items(reg.entries, key = { it.id }) { e ->
                EntryCard(e, state.exhibits, vm, onDelete = { deleting = e }, onPick = { kind -> pickProof(e.id, kind) })
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
                    OutlinedButton(onClick = { vm.shareRegister(false) }, enabled = reg.entries.isNotEmpty()) { Text("Share register") }
                    OutlinedButton(onClick = { vm.shareRegister(true) }, enabled = reg.entries.isNotEmpty()) { Text("Share .csv") }
                }
                Text(
                    "Update each status from USPS tracking; automatic tracking isn't connected yet. Clocks are estimates that start on delivery. " +
                        "Confirm with an attorney. Reputation Tenability is not a law firm.",
                    color = Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 12.dp)
                )
            }
        }
    }

    if (adding) AddLetterDialog(state.exhibits.filter { it.parentId == null }, onDismiss = { adding = false }) { letter, type, addressee, tracking, mailed, rr, exhibitId ->
        vm.addService(letter, type, addressee, tracking, mailed, rr, exhibitId) { adding = false }
    }
    deleting?.let { e ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Remove from the register?") },
            text = { Text("${e.letter} · ${grouped(e.trackingNumber)}. Its filed exhibits stay.") },
            confirmButton = { TextButton(onClick = { vm.deleteService(e.id); deleting = null }) { Text("Remove", color = Bad) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
    ShareAndPrintEffects(vm, state, context)
}

@Composable
internal fun EntryCard(e: ServiceEntry, exhibits: List<Exhibit>, vm: ScannerViewModel, onDelete: (() -> Unit)?, onPick: (String) -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var statusMenu by remember { mutableStateOf(false) }
    var linkMenu by remember { mutableStateOf(false) }
    var proofMenu by remember { mutableStateOf<String?>(null) }
    val accent = when { e.served -> Good; e.status in EXCEPTIONS -> Bad; else -> Muted }
    Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)), color = Card) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(listOfNotNull(e.letter, e.letterExhibit).joinToString(" · "), fontWeight = FontWeight.SemiBold)
                    Text("${e.letterTypeLabel} · to ${e.addressee}", color = Muted, fontSize = 12.sp, maxLines = 3)
                }
                if (onDelete != null) IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Remove from register") }
            }
            Text(
                (if (e.served) "SERVED" else e.statusLabel) + (e.statusAt?.let { " · $it" } ?: ""),
                color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.background(accent.copy(alpha = 0.15f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp)
            )
            Text("Certified No. ${grouped(e.trackingNumber)} · mailed ${e.mailedDate ?: "[date]"}" + if (e.checkDigitOk) "" else " · check this number",
                fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            Text(e.serviceBlock, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.fillMaxWidth().background(Line, RoundedCornerShape(8.dp)).padding(8.dp))
            e.exceptionFix?.let { Text(it, color = Bad, fontSize = 12.sp) }
            e.clocks.forEach { c ->
                val days = c.deadline?.let(::daysLeft)
                val color = when { c.deadline == null -> Gold; days == null -> Muted; days < 0 -> Bad; days <= 7 -> Gold; else -> Good }
                Text(
                    c.label + (c.deadline?.let { d -> ": $d" + (days?.let { if (it < 0) " · ${-it} day(s) passed" else " · $it day(s) left" } ?: "") } ?: ""),
                    color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold
                )
                Text(c.basis, color = Muted, fontSize = 11.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { clipboard.setText(AnnotatedString(e.serviceBlock)); vm.showNotice("Service block copied. Paste it on the letter.") }, modifier = Modifier.weight(1f)) { Text("Copy block", maxLines = 1) }
                OutlinedButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(e.trackUrl))) } }, modifier = Modifier.weight(1f)) { Text("Track", maxLines = 1) }
            }
            Box {
                OutlinedButton(onClick = { statusMenu = true }, modifier = Modifier.fillMaxWidth(), border = BorderStroke(1.dp, Gold)) { Text("Status: ${e.statusLabel}", color = Gold) }
                DropdownMenu(expanded = statusMenu, onDismissRequest = { statusMenu = false }) {
                    STATUSES.forEach { (value, label) -> DropdownMenuItem(text = { Text(label) }, onClick = { statusMenu = false; if (value != e.status) vm.setServiceStatus(e.id, value) }) }
                }
            }
            if (e.letterExhibitId == null) Box {
                OutlinedButton(onClick = { linkMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("Link the letter's exhibit", maxLines = 1) }
                DropdownMenu(expanded = linkMenu, onDismissRequest = { linkMenu = false }) {
                    exhibits.filter { it.parentId == null }.forEach { x -> DropdownMenuItem(text = { Text("${x.exhibitLabel} · ${x.fileName}", maxLines = 1) }, onClick = { linkMenu = false; vm.linkServiceExhibit(e.id, x.id) }) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("delivery" to (e.deliveryExhibit?.let { "Delivery: $it" } ?: "Delivery proof"), "receipt" to (e.receiptExhibit?.let { "Green card: $it" } ?: "Green card")).forEach { (kind, label) ->
                    Box(Modifier.weight(1f)) {
                        OutlinedButton(onClick = { proofMenu = kind }, modifier = Modifier.fillMaxWidth()) { Text(label, maxLines = 1, fontSize = 12.sp) }
                        DropdownMenu(expanded = proofMenu == kind, onDismissRequest = { proofMenu = null }) {
                            DropdownMenuItem(text = { Text("Scan it") }, onClick = { proofMenu = null; vm.scanProof(e.id, kind, e.letter) })
                            DropdownMenuItem(text = { Text("Choose a PDF or photo") }, onClick = { proofMenu = null; onPick(kind) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddLetterDialog(
    exhibits: List<Exhibit>, onDismiss: () -> Unit,
    onSave: (String, String, String, String, String?, Boolean, Int?) -> Unit
) {
    var letter by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("fcba_billing_error") }
    var addressee by remember { mutableStateOf("") }
    var tracking by remember { mutableStateOf("") }
    var mailed by remember { mutableStateOf(todayIso()) }
    var rr by remember { mutableStateOf(true) }
    var exhibit by remember { mutableStateOf<Exhibit?>(null) }
    var typeMenu by remember { mutableStateOf(false) }
    var exhibitMenu by remember { mutableStateOf(false) }
    val digits = tracking.filter { it.isDigit() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log a certified letter") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(letter, { letter = it.take(255) }, label = { Text("Letter") }, placeholder = { Text("Billing-error notice to Chase") }, singleLine = true)
                Box {
                    OutlinedButton(onClick = { typeMenu = true }, modifier = Modifier.fillMaxWidth()) { Text(LETTER_TYPES.first { it.first == type }.second, maxLines = 1) }
                    DropdownMenu(expanded = typeMenu, onDismissRequest = { typeMenu = false }) {
                        LETTER_TYPES.forEach { (v, l) -> DropdownMenuItem(text = { Text(l) }, onClick = { type = v; typeMenu = false }) }
                    }
                }
                OutlinedTextField(addressee, { addressee = it.take(500) }, label = { Text("Addressee and full address") }, minLines = 2)
                OutlinedTextField(
                    tracking, { tracking = it.take(40) }, label = { Text("Certified number") }, placeholder = { Text("9589 0710 5270 …") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    supportingText = { Text(if (digits.length in 20..22) grouped(digits) else "${digits.length} of 20–22 digits") }
                )
                OutlinedTextField(mailed, { mailed = it.take(10) }, label = { Text("Date mailed (YYYY-MM-DD)") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = rr, onCheckedChange = { rr = it })
                    Text("Return Receipt (green card, PS 3811)")
                }
                Column {
                    Text("Letter's exhibit (optional)", color = Muted, fontSize = 12.sp)
                    Box {
                        OutlinedButton(onClick = { exhibitMenu = true }, modifier = Modifier.fillMaxWidth()) { Text(exhibit?.let { "${it.exhibitLabel} · ${it.fileName}" } ?: "Not filed yet", maxLines = 1) }
                        DropdownMenu(expanded = exhibitMenu, onDismissRequest = { exhibitMenu = false }) {
                            DropdownMenuItem(text = { Text("Not filed yet") }, onClick = { exhibit = null; exhibitMenu = false })
                            exhibits.forEach { x -> DropdownMenuItem(text = { Text("${x.exhibitLabel} · ${x.fileName}", maxLines = 1) }, onClick = { exhibit = x; exhibitMenu = false }) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(letter, type, addressee, tracking, mailed.trim().ifBlank { null }, rr, exhibit?.id) }) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
