package com.reputationtenability.scanner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.reputationtenability.scanner.data.Audit
import com.reputationtenability.scanner.data.AuditIdentity
import com.reputationtenability.scanner.data.AuditLetter
import com.reputationtenability.scanner.data.AuditReceipt
import com.reputationtenability.scanner.data.ServiceEntry
import com.reputationtenability.scanner.data.AuditTradeline
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val BUREAUS = listOf("experian" to "Experian", "equifax" to "Equifax", "transunion" to "TransUnion")
private val ROLES = listOf(
    "original_creditor" to "Original creditor", "debt_buyer" to "Debt buyer", "collector" to "Collection agency"
)
private fun bureauLabel(b: String) = BUREAUS.firstOrNull { it.first == b }?.second ?: b.replaceFirstChar { it.uppercase() }
private fun verdictColor(v: String) = when (v) { "COMPLIANT" -> Good; "MISSING" -> Gold; else -> Bad }

private enum class AuditTab(val label: String) { Tradelines("Tradelines"), Defects("Defects"), Letters("Letters"), Ids("Identifiers"), Checklist("Checklist") }

private fun isoToday(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
private fun plusDays(iso: String, days: Int): String? = runCatching {
    val f = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
    val c = Calendar.getInstance().apply { time = f.parse(iso)!!; add(Calendar.DAY_OF_MONTH, days) }
    f.format(c.time)
}.getOrNull()

/** Metro 2 credit-report audit (workspace SOP-FCRA-001), same data as the website's Credit report audit page. Drawn in the main window. */
@Composable
fun AuditPanel(vm: ScannerViewModel, state: UiState, audit: Audit) {
    BackHandler { vm.closeAudit() }
    val context = LocalContext.current
    var tab by remember { mutableStateOf(AuditTab.Tradelines) }
    var editing by remember { mutableStateOf<AuditTradeline?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<AuditTradeline?>(null) }
    var identityFor by remember { mutableStateOf<String?>(null) }
    val pickProof = rememberProofPicker(vm)

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("Metro 2 audit · SOP-FCRA-001")
                Text("Credit report audit", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = vm::closeAudit) { Icon(Icons.Default.Close, contentDescription = "Back to exhibits") }
        }
        Text("Enter each account from each bureau's report. The audit compares bureaus, checks each field and drafts your letters for review.", color = Muted, fontSize = 12.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AuditTab.entries.forEach { t ->
                val count = when (t) {
                    AuditTab.Tradelines -> audit.tradelines.size; AuditTab.Defects -> audit.findings.size; AuditTab.Letters -> audit.letters.size
                    AuditTab.Checklist -> audit.qc.count { !it.ok }; AuditTab.Ids -> 0
                }
                FilterChip(selected = tab == t, onClick = { tab = t }, label = { Text(if (count > 0) "${t.label} $count" else t.label) })
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
            when (tab) {
                AuditTab.Tradelines -> {
                    item {
                        Button(
                            onClick = { adding = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                        ) { Icon(Icons.Default.Add, contentDescription = null); Text("  Add a tradeline") }
                    }
                    if (audit.tradelines.isEmpty()) item { Text("No tradelines yet. Add each account once per bureau that reports it.", color = Muted) }
                    items(audit.tradelines, key = { it.id }) { t ->
                        TradelineCard(t, audit.verdicts[t.id].orEmpty(), busy = state.busy, onEdit = { editing = t }, onDelete = { deleting = t }, onLeaveOut = { vm.setLeftOut(t.id, it) })
                    }
                }
                AuditTab.Defects -> {
                    if (audit.findings.isEmpty()) item { Text("No defects found yet. Add the same account from every bureau that reports it so the audit can compare them.", color = Muted) }
                    items(audit.findings) { f ->
                        Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, verdictColor(f.verdict).copy(alpha = 0.6f)), color = Card) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Flag ${f.flag} · ${f.verdict}", color = verdictColor(f.verdict), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(f.title, fontWeight = FontWeight.SemiBold)
                                Text("${f.item} · ${f.bureaus.joinToString(", ") { bureauLabel(it) }} · ${f.fields}", color = Muted, fontSize = 12.sp)
                                Text(f.defect, fontSize = 13.sp)
                                Text(f.cite, color = Muted, fontSize = 11.sp)
                            }
                        }
                    }
                    if (audit.findings.isNotEmpty()) item {
                        OutlinedButton(onClick = { vm.shareAuditText("Metro2_Defect_Table", "Metro 2 defect table", audit.defectTable) }, modifier = Modifier.fillMaxWidth()) { Text("Share the defect table") }
                    }
                }
                AuditTab.Letters -> {
                    item { EscalationCard() }
                    if (audit.letters.isEmpty()) item { Text("Letters appear once a tradeline is negative (late, charged off or in collection).", color = Muted) }
                    items(audit.letters) { l ->
                        // The letter's Proof of service entry: logged under this letter, or matched from a receipt with the same number.
                        val entry = state.auditService?.entries?.firstOrNull { e ->
                            e.letter == l.mailLabel || (e.letter == audit.certifiedFrom[l.mailLabel] && e.trackingNumber == l.certified)
                        }
                        val fits = audit.receiptFits[l.mailLabel].orEmpty().toSet()
                        val picks = if (l.certified == null) audit.receipts.sortedBy { if (it.id in fits) 0 else 1 } else emptyList()
                        LetterCard(l, audit.certifiedFrom[l.mailLabel], entry, picks, fits, state, vm, pickProof)
                    }
                }
                AuditTab.Ids -> {
                    item { Text("Compare the identifiers each bureau holds with yours. Mixed names, SSNs or addresses support a mixed-file dispute. SSN: last 4 digits only.", color = Muted, fontSize = 12.sp) }
                    items(listOf("consumer" to "You (correct identifiers)") + BUREAUS) { (b, label) ->
                        val id = audit.identities.firstOrNull { it.bureau == b }
                        Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Line), color = Card) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { identityFor = b }) { Text(if (id == null) "Add" else "Edit") }
                                }
                                if (id == null) Text("Not entered.", color = Muted, fontSize = 12.sp)
                                else {
                                    id.names?.let { Text("Names: $it", fontSize = 12.sp) }
                                    id.ssnLast4?.let { Text("SSN: XXX-XX-$it", fontSize = 12.sp) }
                                    id.dob?.let { Text("DOB: $it", fontSize = 12.sp) }
                                    id.addresses?.let { Text("Addresses: $it", fontSize = 12.sp) }
                                }
                            }
                        }
                    }
                }
                AuditTab.Checklist -> {
                    items(audit.qc) { q ->
                        Row(Modifier.fillMaxWidth().background(Card, RoundedCornerShape(10.dp)).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(if (q.ok) "✓" else "!", color = if (q.ok) Good else Bad, fontWeight = FontWeight.Bold)
                            Column {
                                Text(q.check, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(q.detail, color = Muted, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            item {
                Text(
                    "Drafts for your review, not legal advice. Fill every [BRACKET], confirm each bureau's address and have the letters reviewed before mailing. " +
                        "Reputation Tenability is not a law firm.",
                    color = Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 12.dp)
                )
            }
        }
    }

    if (adding || editing != null) TradelineDialog(editing, onDismiss = { adding = false; editing = null }) { fields ->
        vm.saveTradeline(editing?.id, fields) { adding = false; editing = null }
    }
    deleting?.let { t ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Remove this tradeline?") },
            text = { Text("${t.furnisher} …${t.accountRoot} at ${bureauLabel(t.bureau)}.") },
            confirmButton = { TextButton(onClick = { vm.deleteTradeline(t.id); deleting = null }) { Text("Remove", color = Bad) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
    identityFor?.let { b ->
        IdentityDialog(audit.identities.firstOrNull { it.bureau == b } ?: AuditIdentity(b, null, null, null, null), onDismiss = { identityFor = null }) {
            vm.saveIdentity(it) { identityFor = null }
        }
    }
    ShareAndPrintEffects(vm, state, context)
}

@Composable
private fun TradelineCard(t: AuditTradeline, verdicts: List<com.reputationtenability.scanner.data.AuditVerdict>, busy: Boolean, onEdit: () -> Unit, onDelete: () -> Unit, onLeaveOut: (Boolean) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val problems = verdicts.count { it.verdict != "COMPLIANT" }
    Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, if (problems > 0) Bad.copy(alpha = 0.5f) else Line), color = Card) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${t.furnisher} …${t.accountRoot}", fontWeight = FontWeight.SemiBold)
                    Text(listOfNotNull(bureauLabel(t.bureau), ROLES.firstOrNull { it.first == t.role }?.second, t.accountStatus).joinToString(" · "), color = Muted, fontSize = 12.sp)
                }
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Remove tradeline") }
            }
            Text(
                listOfNotNull(t.currentBalance?.let { "Balance $$it" }, t.dofd?.let { "DOFD $it" }, t.dateReported?.let { "Reported $it" }).joinToString(" · ").ifBlank { "No balance or dates entered" },
                fontSize = 12.sp, fontFamily = FontFamily.Monospace
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Leave out of letters", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (t.leftOut) "Not in the furnisher letter or any bureau letter." else "Applies to this account on every bureau.", color = if (t.leftOut) Gold else Muted, fontSize = 11.sp)
                }
                Switch(checked = t.leftOut, onCheckedChange = onLeaveOut, enabled = !busy)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { open = !open }, modifier = Modifier.weight(1f)) { Text(if (problems > 0) "$problems field issue(s)" else "Field verdicts", maxLines = 1, color = if (problems > 0) Bad else Color.Unspecified) }
                OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f)) { Text("Edit", maxLines = 1) }
            }
            if (open) verdicts.forEach { v ->
                Column(Modifier.fillMaxWidth().background(Line, RoundedCornerShape(8.dp)).padding(8.dp)) {
                    Text("${v.field} · ${v.verdict}", color = verdictColor(v.verdict), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(v.note, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun EscalationCard() {
    var mailed by remember { mutableStateOf(isoToday()) }
    Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Line), color = Card) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Mailing and escalation", fontWeight = FontWeight.SemiBold)
            Text("Mail every letter the same day by certified mail and log each one in Proof of service.", color = Muted, fontSize = 12.sp)
            OutlinedTextField(mailed, { mailed = it.take(10) }, label = { Text("Date mailed (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            listOf(
                0 to "Letters mailed by certified mail; log each in Proof of service.",
                30 to "No response, or \"verified\" without the records asked for: file a CFPB complaint.",
                31 to "Days 31–45: follow-up dispute citing the first dispute and the records not produced.",
                45 to "After day 45: consider state-law claims and a referral to counsel; keep everything under a litigation hold."
            ).forEach { (d, what) ->
                Text("Day $d · ${plusDays(mailed.trim(), d) ?: "[date]"}  $what", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun LetterCard(
    letter: AuditLetter, from: String?, entry: ServiceEntry?, picks: List<AuditReceipt>, fits: Set<Int>,
    state: UiState, vm: ScannerViewModel, pickProof: (Int, String) -> Unit
) {
    val (title, to, kind, text) = letter
    val clipboard = LocalClipboardManager.current
    var open by remember { mutableStateOf(false) }
    var editing by remember(letter.mailLabel) { mutableStateOf(false) }
    var number by remember(letter.mailLabel, letter.certified) { mutableStateOf(letter.certified.orEmpty()) }
    Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Line), color = Card) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (kind == "notice_demand") "Furnisher dispute and records demand" else "Bureau dispute", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(title, fontWeight = FontWeight.SemiBold)
            Text("To: $to", color = Muted, fontSize = 12.sp, maxLines = 2)
            if (open) Text(text, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.fillMaxWidth().background(Line, RoundedCornerShape(8.dp)).padding(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { open = !open }, modifier = Modifier.weight(1f)) { Text(if (open) "Hide" else "Read", maxLines = 1) }
                OutlinedButton(onClick = { clipboard.setText(AnnotatedString(text)); vm.showNotice("Letter copied.") }, modifier = Modifier.weight(1f)) { Text("Copy", maxLines = 1) }
                OutlinedButton(onClick = { vm.shareAuditText(title, title, text) }, modifier = Modifier.weight(1f)) { Text("Share", maxLines = 1) }
            }
            // Certified mail: the number prints on the letter and is logged in Proof of service.
            if (letter.certified != null && !editing) {
                Text(
                    "Certified Mail No. ${letter.certified.chunked(4).joinToString(" ")}" + (from?.let { " · from Proof of service: $it" } ?: ""),
                    fontFamily = FontFamily.Monospace, fontSize = 12.sp
                )
                if (from == null) TextButton(onClick = { editing = true }) { Text("Change the number") }
            } else {
                OutlinedTextField(
                    value = number, onValueChange = { v -> number = v.filter { it.isDigit() || it == ' ' }.take(30) },
                    label = { Text("Certified Mail No.") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { vm.logAuditCertified(letter.mailLabel, number) { editing = false } }, enabled = number.any { it.isDigit() },
                        modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                    ) { Text("Save number", maxLines = 1) }
                    if (editing) OutlinedButton(onClick = { editing = false; number = letter.certified.orEmpty() }, modifier = Modifier.weight(1f)) { Text("Cancel", maxLines = 1) }
                }
            }
            if (picks.isNotEmpty()) {
                Text(
                    if (picks.any { it.id in fits }) "Numbers already in Proof of service (from your uploaded receipts). Likely matches first:"
                    else "Numbers in Proof of service not used by a letter yet:",
                    color = Muted, fontSize = 12.sp
                )
                picks.forEach { r ->
                    Surface(shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, if (r.id in fits) Gold else Line), color = Card) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(r.trackingNumber.chunked(4).joinToString(" "), fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(r.addressee.ifBlank { r.letter } + if (r.id in fits) " · likely match" else "", color = Muted, fontSize = 12.sp, maxLines = 2)
                            OutlinedButton(onClick = { vm.useAuditReceipt(letter.mailLabel, r.id) }, modifier = Modifier.fillMaxWidth()) { Text("Use this number", maxLines = 1) }
                        }
                    }
                }
            }
            if (entry != null) {
                Text("Tracking and delivery evidence", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                EntryCard(entry, state.exhibits, vm, onDelete = null, onPick = { kind -> pickProof(entry.id, kind) })
            } else {
                Text("Save the certified number to track this letter and file its delivery confirmation and green card as evidence.", color = Muted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun Picker(label: String, options: List<Pair<String, String>>, value: String, onPick: (String) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Column {
        Text(label, color = Muted, fontSize = 12.sp)
        Box {
            OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) { Text(options.firstOrNull { it.first == value }?.second ?: value, maxLines = 1) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                options.forEach { (v, l) -> DropdownMenuItem(text = { Text(l) }, onClick = { onPick(v); menu = false }) }
            }
        }
    }
}

/** Add or edit a tradeline. Fields the app doesn't show are kept from the portal's copy. */
@Composable
private fun TradelineDialog(existing: AuditTradeline?, onDismiss: () -> Unit, onSave: (JSONObject) -> Unit) {
    var bureau by remember { mutableStateOf(existing?.bureau ?: "experian") }
    var role by remember { mutableStateOf(existing?.role ?: "original_creditor") }
    var furnisher by remember { mutableStateOf(existing?.furnisher.orEmpty()) }
    var root by remember { mutableStateOf(existing?.accountRoot.orEmpty()) }
    var oc by remember { mutableStateOf(existing?.originalCreditor.orEmpty()) }
    var status by remember { mutableStateOf(existing?.accountStatus.orEmpty()) }
    var history by remember { mutableStateOf(existing?.paymentHistory.orEmpty()) }
    var dofd by remember { mutableStateOf(existing?.dofd.orEmpty()) }
    var balance by remember { mutableStateOf(existing?.currentBalance?.toString().orEmpty()) }
    var reported by remember { mutableStateOf(existing?.dateReported.orEmpty()) }
    var since by remember { mutableStateOf(existing?.balanceSince.orEmpty()) }
    var ecoa by remember { mutableStateOf(existing?.ecoa.orEmpty()) }
    var excerpt by remember { mutableStateOf(existing?.excerpt.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add a tradeline" else "Edit tradeline") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Picker("Bureau", BUREAUS, bureau) { bureau = it }
                OutlinedTextField(furnisher, { furnisher = it.take(255) }, label = { Text("Furnisher (as printed)") }, singleLine = true)
                OutlinedTextField(root, { root = it.take(40) }, label = { Text("Account number, last digits") }, singleLine = true)
                Picker("Furnisher's role", ROLES, role) { role = it }
                if (role != "original_creditor") OutlinedTextField(oc, { oc = it.take(255) }, label = { Text("Original creditor (K1)") }, singleLine = true)
                OutlinedTextField(status, { status = it.take(120) }, label = { Text("Account status") }, placeholder = { Text("Collection / 30 days past due") }, singleLine = true)
                OutlinedTextField(history, { history = it.take(4000) }, label = { Text("Payment history") }, placeholder = { Text("2024-01:OK, 2024-02:30, 2024-03:60") }, minLines = 2)
                OutlinedTextField(dofd, { dofd = it.take(10) }, label = { Text("Date of first delinquency") }, placeholder = { Text("YYYY-MM-DD") }, singleLine = true)
                OutlinedTextField(balance, { balance = it.filter(Char::isDigit).take(9) }, label = { Text("Balance (whole dollars)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(reported, { reported = it.take(10) }, label = { Text("Date reported") }, placeholder = { Text("YYYY-MM-DD") }, singleLine = true)
                OutlinedTextField(since, { since = it.take(10) }, label = { Text("Balance unchanged since") }, placeholder = { Text("YYYY-MM-DD") }, singleLine = true)
                OutlinedTextField(ecoa, { ecoa = it.take(40) }, label = { Text("ECOA / responsibility") }, placeholder = { Text("Individual / Authorized user") }, singleLine = true)
                OutlinedTextField(excerpt, { excerpt = it.take(4000) }, label = { Text("Quote from the report") }, supportingText = { Text("Defects without a quote are marked [REQUIRES PROOF].") }, minLines = 2)
                if (existing != null) Text("Other fields entered on the website are kept.", color = Muted, fontSize = 11.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val o = JSONObject(existing?.raw?.toString() ?: "{}")
                o.remove("id")
                fun put(k: String, v: String) { o.put(k, v.trim().ifBlank { null } ?: JSONObject.NULL) }
                o.put("bureau", bureau).put("role", role).put("furnisher", furnisher.trim()).put("accountRoot", root.trim())
                put("originalCreditor", if (role == "original_creditor") "" else oc)
                put("accountStatus", status); put("paymentHistory", history); put("dofd", dofd); put("dateReported", reported)
                put("balanceSince", since); put("ecoa", ecoa); put("excerpt", excerpt)
                o.put("currentBalance", balance.toIntOrNull() ?: JSONObject.NULL)
                onSave(o)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun IdentityDialog(id: AuditIdentity, onDismiss: () -> Unit, onSave: (AuditIdentity) -> Unit) {
    var names by remember { mutableStateOf(id.names.orEmpty()) }
    var ssn by remember { mutableStateOf(id.ssnLast4.orEmpty()) }
    var dob by remember { mutableStateOf(id.dob.orEmpty()) }
    var addresses by remember { mutableStateOf(id.addresses.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (id.bureau == "consumer") "Your identifiers" else "${bureauLabel(id.bureau)} identifiers") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(names, { names = it.take(2000) }, label = { Text("Names (one per line)") }, minLines = 2)
                OutlinedTextField(ssn, { ssn = it.filter(Char::isDigit).take(4) }, label = { Text("SSN, last 4 only") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(dob, { dob = it.take(10) }, label = { Text("Date of birth") }, placeholder = { Text("YYYY-MM-DD") }, singleLine = true)
                OutlinedTextField(addresses, { addresses = it.take(2000) }, label = { Text("Addresses (one per line)") }, minLines = 2)
                Spacer(Modifier.height(2.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(AuditIdentity(id.bureau, names.trim().ifBlank { null }, ssn.ifBlank { null }, dob.trim().ifBlank { null }, addresses.trim().ifBlank { null }))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
