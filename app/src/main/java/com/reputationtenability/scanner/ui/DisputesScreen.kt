package com.reputationtenability.scanner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reputationtenability.scanner.data.DisputeCase
import com.reputationtenability.scanner.data.DisputeCenter
import com.reputationtenability.scanner.data.DisputeItem
import com.reputationtenability.scanner.data.DisputeRound
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun dToday(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

/** Dispute Center (Stage 03): bureau-first packets, furnisher escalation, violation rows. Drawn in the main window. */
@Composable
fun DisputesPanel(vm: ScannerViewModel, state: UiState, center: DisputeCenter) {
    var editing by remember { mutableStateOf<DisputeCase?>(null) }
    var creating by remember { mutableStateOf(false) }
    BackHandler { if (editing != null || creating) { editing = null; creating = false } else vm.closeDisputes() }
    val context = LocalContext.current

    if (editing != null || creating) {
        DisputeForm(center, editing, onCancel = { editing = null; creating = false }) { json ->
            vm.saveDispute(editing?.id, json) { editing = null; creating = false }
        }
        return
    }

    var deleting by remember { mutableStateOf<DisputeCase?>(null) }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("Dispute Center · Stage 03")
                Text("Disputes", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = vm::closeDisputes) { Icon(Icons.Default.Close, contentDescription = "Back to exhibits") }
        }
        Text("Bureau first: dispute with all three bureaus and get their results before writing to the furnisher. Approve each letter before mailing it certified.", color = Muted, fontSize = 12.sp)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f).padding(top = 10.dp)) {
            if (center.consumerMissing) item {
                Text("Your name and address aren't on file for the letters. Add them in Credit audit → Identifiers (You).", color = Bad, fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth().background(Bad.copy(alpha = 0.1f), RoundedCornerShape(8.dp)).padding(10.dp))
            }
            item {
                Button(onClick = { creating = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) {
                    Icon(Icons.Default.Add, contentDescription = null); Text("  New dispute")
                }
            }
            if (center.disputes.isEmpty()) item { Text("No disputes yet. Start with the account you're disputing; each dispute begins with one packet per bureau.", color = Muted) }
            items(center.disputes, key = { it.id }) { d -> DisputeCard(d, center, vm, onEdit = { editing = d }, onDelete = { deleting = d }) }
            item { Text(center.footer, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 12.dp)) }
        }
    }
    deleting?.let { d ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete this dispute?") },
            text = { Text("${d.furnisher} …${d.accountLast4}. Its letters are deleted; logged violations and certified letters stay.") },
            confirmButton = { TextButton(onClick = { vm.deleteDispute(d.id); deleting = null }) { Text("Delete", color = Bad) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
    ShareAndPrintEffects(vm, state, context)
}

@Composable
private fun DisputeCard(d: DisputeCase, center: DisputeCenter, vm: ScannerViewModel, onEdit: () -> Unit, onDelete: () -> Unit) {
    val hasDirect = d.rounds.any { it.kind == "furnisher_direct" }
    val directMailed = d.rounds.any { it.kind == "furnisher_direct" && it.mailedDate != null }
    Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Line), color = Card) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${d.furnisher} …${d.accountLast4}", fontWeight = FontWeight.SemiBold)
                    Text(d.playbookLabel, color = Muted, fontSize = 12.sp)
                }
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Delete dispute") }
            }
            Text("Next: ${d.next}", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Gold)
            d.vague.forEach { Text(it, color = Bad, fontSize = 12.sp) }
            d.notes1099.forEach { Text(it, color = Muted, fontSize = 11.sp) }
            d.rounds.forEach { r -> RoundCard(r, d, center, vm) }
            if (!hasDirect) {
                Button(
                    onClick = { vm.addDisputeRound(d.id, "furnisher_direct") }, enabled = d.gateOpen, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                ) { Text(if (d.gateOpen) "Start the furnisher direct dispute" else "Furnisher dispute locked (bureau first)", maxLines = 1) }
                if (!d.gateOpen) Text(d.gateMissing.joinToString(" "), color = Muted, fontSize = 11.sp)
            } else {
                OutlinedButton(onClick = { vm.addDisputeRound(d.id, "escalation") }, enabled = directMailed, modifier = Modifier.fillMaxWidth()) { Text("Add an escalation letter", maxLines = 1) }
            }
            OutlinedButton(onClick = onEdit, modifier = Modifier.fillMaxWidth()) { Text("Edit dispute") }
            if (d.suggestions.isNotEmpty()) Text("Suggested violation rows (one row each)", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
            d.suggestions.forEach { s ->
                Column(Modifier.fillMaxWidth().background(Line, RoundedCornerShape(8.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${s.statute} · ${s.defendant} · ${s.date}", color = Bad, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(s.basis, fontSize = 12.sp)
                    OutlinedButton(onClick = { vm.acceptDisputeViolation(d.id, s.key) }) { Text("Add to violation log", fontSize = 12.sp) }
                }
            }
            if (d.accepted.isNotEmpty()) Text("Logged: ${d.accepted.joinToString("; ") { "${it.statute} (${it.defendant})" }}", color = Good, fontSize = 11.sp)
        }
    }
}

@Composable
private fun RoundCard(r: DisputeRound, d: DisputeCase, center: DisputeCenter, vm: ScannerViewModel) {
    val clipboard = LocalClipboardManager.current
    var open by remember { mutableStateOf(false) }
    var resultMenu by remember { mutableStateOf(false) }
    var linkMenu by remember { mutableStateOf(false) }
    var dates by remember { mutableStateOf(false) }
    val accent = when { r.overdue -> Bad; r.result == "deleted" || r.result == "corrected" -> Good; r.mailedDate != null -> Gold; else -> Muted }
    val patch = { o: JSONObject -> vm.patchDisputeRound(r.id, o) }
    Column(Modifier.fillMaxWidth().background(Ink.copy(alpha = 0.35f), RoundedCornerShape(10.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(r.label, fontWeight = FontWeight.SemiBold)
        Text(
            listOfNotNull(if (r.approved) "Approved" else "Not approved", r.mailedDate?.let { "mailed $it" }, r.deliveredDate?.let { "delivered $it" }, r.resultLabel).joinToString(" · "),
            color = Muted, fontSize = 12.sp
        )
        r.deadline?.let { Text("Response due $it${if (r.overdue) " · overdue" else ""} — ${r.basis}", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { open = !open }, modifier = Modifier.weight(1f)) { Text(if (open) "Hide" else "Letter", maxLines = 1, fontSize = 12.sp) }
            OutlinedButton(onClick = { clipboard.setText(AnnotatedString(r.letter)); vm.showNotice("Letter copied.") }, modifier = Modifier.weight(1f)) { Text("Copy", maxLines = 1, fontSize = 12.sp) }
            OutlinedButton(onClick = { vm.shareAuditText("${r.label}_${d.furnisher}", r.label, r.letter) }, modifier = Modifier.weight(1f)) { Text("Share", maxLines = 1, fontSize = 12.sp) }
        }
        if (open) Text(r.letter, fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier.fillMaxWidth().background(Line, RoundedCornerShape(8.dp)).padding(8.dp))
        if (r.mailedDate == null) {
            Button(
                onClick = { patch(JSONObject().put("approved", !r.approved)) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp),
                colors = if (r.approved) ButtonDefaults.outlinedButtonColors() else ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
            ) { Text(if (r.approved) "Unapprove" else "I reviewed it: approve this packet", maxLines = 1) }
        }
        if (r.approved) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.weight(1f)) {
                OutlinedButton(onClick = { linkMenu = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(r.trackingNumber?.let { "Certified …${it.takeLast(6)}" } ?: "Link certified letter", maxLines = 1, fontSize = 12.sp)
                }
                DropdownMenu(expanded = linkMenu, onDismissRequest = { linkMenu = false }) {
                    DropdownMenuItem(text = { Text("Not linked") }, onClick = { linkMenu = false; patch(JSONObject().put("serviceEntryId", JSONObject.NULL)) })
                    if (center.service.isEmpty()) DropdownMenuItem(text = { Text("Log it first in Exhibits → Proof of service") }, onClick = { linkMenu = false })
                    center.service.forEach { s -> DropdownMenuItem(text = { Text("${s.letter} · …${s.trackingNumber.takeLast(6)}", maxLines = 1) }, onClick = { linkMenu = false; patch(JSONObject().put("serviceEntryId", s.id)) }) }
                }
            }
            if (r.serviceEntryId == null) OutlinedButton(onClick = { dates = true }, modifier = Modifier.weight(1f)) { Text("Dates", maxLines = 1, fontSize = 12.sp) }
        }
        if (r.mailedDate != null) Box {
            OutlinedButton(onClick = { resultMenu = true }, modifier = Modifier.fillMaxWidth(), border = BorderStroke(1.dp, Gold)) { Text("Result: ${r.resultLabel}", color = Gold, maxLines = 1, fontSize = 12.sp) }
            DropdownMenu(expanded = resultMenu, onDismissRequest = { resultMenu = false }) {
                center.results.forEach { o ->
                    DropdownMenuItem(text = { Text(o.label) }, onClick = {
                        resultMenu = false
                        patch(JSONObject().put("result", o.value).put("resultDate", if (o.value == "pending") JSONObject.NULL else (r.resultDate ?: dToday())))
                    })
                }
            }
        }
        if (r.kind == "bureau" && r.mailedDate != null) DCheck("Extended 15 days (I sent new information)", r.extended) { patch(JSONObject().put("extended", it)) }
        if (r.kind != "bureau" && r.result == "verified") {
            DCheck("They produced the (a)(7) notices", r.noticesProduced) { patch(JSONObject().put("noticesProduced", it)) }
            DCheck("They produced the records demanded", r.docsProduced) { patch(JSONObject().put("docsProduced", it)) }
        }
        if (r.kind != "bureau" && r.mailedDate == null) TextButton(onClick = { vm.deleteDisputeRound(r.id) }) { Text("Remove this letter", color = Bad) }
    }
    if (dates) DatesDialog(r, onDismiss = { dates = false }) { mailed, delivered, result ->
        val o = JSONObject().put("mailedDate", mailed ?: JSONObject.NULL).put("deliveredDate", delivered ?: JSONObject.NULL)
        if (r.result != "pending") o.put("resultDate", result ?: JSONObject.NULL)
        patch(o); dates = false
    }
}

@Composable
private fun DCheck(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onChecked(!checked) }) {
        Checkbox(checked = checked, onCheckedChange = onChecked)
        Text(label, fontSize = 12.sp)
    }
}

@Composable
private fun DatesDialog(r: DisputeRound, onDismiss: () -> Unit, onSave: (String?, String?, String?) -> Unit) {
    var mailed by remember { mutableStateOf(r.mailedDate ?: dToday()) }
    var delivered by remember { mutableStateOf(r.deliveredDate.orEmpty()) }
    var result by remember { mutableStateOf(r.resultDate.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mailing dates") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Linking the certified letter from Proof of service fills these in for you.", color = Muted, fontSize = 12.sp)
                OutlinedTextField(mailed, { mailed = it.take(10) }, label = { Text("Mailed (YYYY-MM-DD)") }, singleLine = true)
                OutlinedTextField(delivered, { delivered = it.take(10) }, label = { Text("Delivered (YYYY-MM-DD)") }, singleLine = true)
                if (r.result != "pending") OutlinedTextField(result, { result = it.take(10) }, label = { Text("Result date (YYYY-MM-DD)") }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(mailed.trim().ifBlank { null }, delivered.trim().ifBlank { null }, result.trim().ifBlank { null }) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun DPicker(label: String, options: List<Pair<String, String>>, value: String, onPick: (String) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Column {
        Text(label, color = Muted, fontSize = 12.sp)
        Box {
            OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) { Text(options.firstOrNull { it.first == value }?.second ?: value.ifBlank { "Not set" }, maxLines = 1) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                options.forEach { (v, l) -> DropdownMenuItem(text = { Text(l) }, onClick = { onPick(v); menu = false }) }
            }
        }
    }
}

/** Full-screen dispute editor (no dialog, so the keyboard behaves). */
@Composable
private fun DisputeForm(center: DisputeCenter, existing: DisputeCase?, onCancel: () -> Unit, onSave: (JSONObject) -> Unit) {
    var furnisher by remember { mutableStateOf(existing?.furnisher.orEmpty()) }
    var account by remember { mutableStateOf(existing?.accountLast4.orEmpty()) }
    var address by remember { mutableStateOf(existing?.furnisherAddress.orEmpty()) }
    var playbook by remember { mutableStateOf(existing?.playbook ?: "late_payments") }
    var pulled by remember { mutableStateOf(existing?.reportPulledDate.orEmpty()) }
    var dofd by remember { mutableStateOf(existing?.dofd.orEmpty()) }
    var balance by remember { mutableStateOf(existing?.reportedBalance?.toString().orEmpty()) }
    var form1099 by remember { mutableStateOf(existing?.form1099.orEmpty()) }
    var date1099 by remember { mutableStateOf(existing?.form1099Date.orEmpty()) }
    var amount1099 by remember { mutableStateOf(existing?.form1099Amount?.toString().orEmpty()) }
    var rows by remember { mutableStateOf(existing?.items?.ifEmpty { null } ?: listOf(DisputeItem(center.fields.firstOrNull { it.startsWith("Payment History") } ?: "Other", "", "", ""))) }
    var exhibits by remember { mutableStateOf(existing?.exhibitIds.orEmpty().toSet()) }
    val money = KeyboardOptions(keyboardType = KeyboardType.Number)
    val chargeOff = playbook == "charge_off" || playbook == "foreclosure"

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (existing == null) "New dispute" else "Edit dispute", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = onCancel) { Icon(Icons.Default.Close, contentDescription = "Cancel") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            item { Text("Be specific: for each item, the exact field, what is reported, what is correct, and why.", color = Muted, fontSize = 12.sp) }
            item { OutlinedTextField(furnisher, { furnisher = it.take(255) }, label = { Text("Furnisher") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item { OutlinedTextField(account, { account = it.take(40) }, label = { Text("Account, last digits") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item { DPicker("Playbook", center.playbooks.map { it.value to it.label }, playbook) { playbook = it } }
            item { OutlinedTextField(pulled, { pulled = it.take(10) }, label = { Text("Date of the report pull (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item { OutlinedTextField(dofd, { dofd = it.take(10) }, label = { Text("DOFD as reported (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item { OutlinedTextField(balance, { balance = it.filter(Char::isDigit).take(9) }, label = { Text("Balance reported ($)") }, singleLine = true, keyboardOptions = money, modifier = Modifier.fillMaxWidth()) }
            if (chargeOff) {
                item { DPicker("1099 received", listOf("" to "Not asked yet", "none" to "Asked; none received", "1099-C" to "1099-C", "1099-A" to "1099-A"), form1099) { form1099 = it } }
                item { OutlinedTextField(date1099, { date1099 = it.take(10) }, label = { Text("1099 date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(amount1099, { amount1099 = it.filter(Char::isDigit).take(9) }, label = { Text("1099 amount ($)") }, singleLine = true, keyboardOptions = money, modifier = Modifier.fillMaxWidth()) }
            }
            item { OutlinedTextField(address, { address = it.take(1000) }, label = { Text("Furnisher's dispute address") }, minLines = 2, modifier = Modifier.fillMaxWidth()) }
            item { Text("Disputed items", fontWeight = FontWeight.SemiBold, color = Gold, modifier = Modifier.padding(top = 8.dp)) }
            itemsIndexed(rows) { i, row ->
                fun set(n: DisputeItem) { rows = rows.toMutableList().also { l -> l[i] = n } }
                Column(Modifier.fillMaxWidth().background(Card, RoundedCornerShape(10.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DPicker("Item ${i + 1}: field", center.fields.map { f -> f to f }, row.field) { f -> set(row.copy(field = f)) }
                    OutlinedTextField(row.reported, { v -> set(row.copy(reported = v.take(500))) }, label = { Text("As reported") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(row.correct, { v -> set(row.copy(correct = v.take(500))) }, label = { Text("Correct value") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(row.why, { v -> set(row.copy(why = v.take(2000))) }, label = { Text("Why it is inaccurate (cite your proof)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    if (rows.size > 1) TextButton(onClick = { rows = rows.filterIndexed { j, _ -> j != i } }) { Text("Remove item", color = Bad) }
                }
            }
            item { OutlinedButton(onClick = { rows = rows + DisputeItem("Other", "", "", "") }, modifier = Modifier.fillMaxWidth()) { Text("Add an item") } }
            val top = center.exhibits.filter { it.parentId == null }
            if (top.isNotEmpty()) {
                item { Text("Enclosures (listed on every letter)", fontWeight = FontWeight.SemiBold, color = Gold, modifier = Modifier.padding(top = 8.dp)) }
                items(top, key = { "ex-${it.id}" }) { x -> DCheck("${x.label} · ${x.fileName}", x.id in exhibits) { on -> exhibits = if (on) exhibits + x.id else exhibits - x.id } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Cancel") }
            Button(onClick = {
                val o = JSONObject()
                    .put("furnisher", furnisher.trim()).put("accountLast4", account.trim()).put("playbook", playbook)
                    .put("furnisherAddress", address.trim().ifBlank { null } ?: JSONObject.NULL)
                    .put("reportPulledDate", pulled.trim().ifBlank { null } ?: JSONObject.NULL)
                    .put("dofd", dofd.trim().ifBlank { null } ?: JSONObject.NULL)
                    .put("reportedBalance", balance.toIntOrNull() ?: JSONObject.NULL)
                    .put("form1099", if (chargeOff && form1099.isNotBlank()) form1099 else JSONObject.NULL)
                    .put("form1099Date", if (chargeOff) date1099.trim().ifBlank { null } ?: JSONObject.NULL else JSONObject.NULL)
                    .put("form1099Amount", if (chargeOff) amount1099.toIntOrNull() ?: JSONObject.NULL else JSONObject.NULL)
                    .put("items", JSONArray(rows.filter { it.reported.isNotBlank() || it.correct.isNotBlank() || it.why.isNotBlank() }.map {
                        JSONObject().put("field", it.field).put("reported", it.reported.trim()).put("correct", it.correct.trim()).put("why", it.why.trim())
                    }))
                    .put("exhibitIds", JSONArray(exhibits.toList()))
                onSave(o)
            }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text("Save") }
        }
    }
}
