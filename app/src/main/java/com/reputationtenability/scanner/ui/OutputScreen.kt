package com.reputationtenability.scanner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reputationtenability.scanner.data.OutDoc
import com.reputationtenability.scanner.data.OutDraft
import com.reputationtenability.scanner.data.OutPick
import com.reputationtenability.scanner.data.OutputContract

private enum class OutTab(val label: String) { Docs("Documents"), Edit("New document"), Import("Bring in a letter") }

private val blankDraft = OutDraft("", "letter", "", null, emptyList(), emptyList(), "", "", "", "", false)

/** Output contract (Section 13): every document ends with the same block, and THE CHIEF's gates must pass before it ships. */
@Composable
fun OutputPanel(vm: ScannerViewModel, state: UiState, out: OutputContract) {
    var tab by remember { mutableStateOf(OutTab.Docs) }
    var editId by remember { mutableStateOf<Int?>(null) }
    var draft by remember { mutableStateOf(blankDraft) }
    BackHandler { if (tab == OutTab.Edit) tab = OutTab.Docs else vm.closeOutput() }
    val context = LocalContext.current
    val open = out.deliverables.count { !it.shipped }
    val ready = out.deliverables.count { it.ready && !it.shipped }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("Section 13 · THE CHIEF")
                Text("Output contract", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = vm::closeOutput) { Icon(Icons.Default.Close, contentDescription = "Back to exhibits") }
        }
        Text("$open open · $ready ready to ship · forum: ${out.state ?: "not set"}", color = if (out.state == null) Bad else Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        if (out.state == null) Text("Set the forum state (FL or CA) in Case intake, or no document can pass the state conversion gate.", color = Bad, fontSize = 11.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutTab.values().forEach { t ->
                val label = when (t) {
                    OutTab.Docs -> "${t.label} (${out.deliverables.size})"
                    OutTab.Edit -> if (editId != null) "Edit document" else t.label
                    OutTab.Import -> "${t.label} (${out.importable.count { !it.imported }})"
                }
                if (t == tab) Button(onClick = {}, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text(label, maxLines = 1, fontSize = 12.sp) }
                else OutlinedButton(onClick = { if (t == OutTab.Edit && tab != OutTab.Edit) { editId = null; draft = blankDraft }; tab = t }, shape = RoundedCornerShape(10.dp)) { Text(label, maxLines = 1, fontSize = 12.sp) }
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f).padding(top = 10.dp)) {
            when (tab) {
                OutTab.Docs -> {
                    if (out.deliverables.isEmpty()) item { Text("No documents yet. Write or paste one, or bring in a Dispute Center letter.", color = Muted) }
                    items(out.deliverables, key = { "d-${it.id}" }) { d ->
                        OutDocCard(d, vm, onEdit = {
                            editId = d.id
                            draft = OutDraft(d.title, d.kind, d.body, d.exhibitId, d.violationIds, d.precedentIds, d.nextStep.orEmpty(), d.nextDate.orEmpty(), d.clockBasis.orEmpty(), d.risk.orEmpty(), false)
                            tab = OutTab.Edit
                        })
                    }
                }
                OutTab.Edit -> item { OutEditor(out, draft, { draft = it }) { vm.saveOutput(editId, draft) { editId = null; draft = blankDraft; tab = OutTab.Docs } } }
                OutTab.Import -> {
                    if (out.importable.isEmpty()) item { Text("Letters you build in the Dispute Center appear here.", color = Muted) }
                    items(out.importable, key = { "i-${it.roundId}" }) { x ->
                        Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Line), color = Card) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(x.title, fontWeight = FontWeight.SemiBold)
                                Text(if (x.deadline != null) "Response clock: ${x.deadline} (${x.basis})" else "Clock starts when it's delivered.", color = Muted, fontSize = 12.sp)
                                if (!x.approved) Text("Not approved yet in the Dispute Center.", color = Bad, fontSize = 11.sp)
                                if (x.imported) Text("Brought in", color = Good, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                else OutlinedButton(onClick = { vm.importOutputLetter(x.roundId); tab = OutTab.Docs }, modifier = Modifier.fillMaxWidth()) { Text("Bring in") }
                            }
                        }
                    }
                }
            }
            item { Text("${out.footer} THE CHIEF applies fixed rules; it doesn't read your documents with AI.", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 12.dp)) }
        }
    }
    ShareAndPrintEffects(vm, state, context)
}

@Composable
private fun OutDocCard(d: OutDoc, vm: ScannerViewModel, onEdit: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    var show by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, if (d.ready && !d.shipped) Good else Line), color = Card) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(d.title, fontWeight = FontWeight.SemiBold)
            Text(d.kindLabel, color = Muted, fontSize = 12.sp)
            Text(d.status, color = if (d.shipped || d.ready) Good else Bad, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            if (!d.shipped) d.gates.forEach { g ->
                Text("${if (g.ok) "✓" else "!"} ${g.title}. ${g.detail}", fontSize = 11.sp, color = if (g.ok) Muted else Bad)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { show = !show }, modifier = Modifier.weight(1f)) { Text(if (show) "Hide text" else "Full text", maxLines = 1, fontSize = 12.sp) }
                OutlinedButton(onClick = { clipboard.setText(AnnotatedString(d.text)); vm.showNotice("Copied.") }, modifier = Modifier.weight(1f)) { Text("Copy", maxLines = 1, fontSize = 12.sp) }
                OutlinedButton(onClick = { vm.shareAuditText(d.title.replace(Regex("[^\\w.-]+"), "_").take(80), d.title, d.text) }, modifier = Modifier.weight(1f)) { Text("Share", maxLines = 1, fontSize = 12.sp) }
            }
            if (show) Text(d.text, fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier.fillMaxWidth().background(Line, RoundedCornerShape(8.dp)).padding(8.dp))
            if (!d.shipped) {
                Button(
                    onClick = { vm.shipOutput(d.id) }, enabled = d.ready, modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                ) { Text(if (d.ready) "Ship it" else "Ship (gates open)") }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f)) { Text("Edit", maxLines = 1) }
                    if (confirm) TextButton(onClick = { confirm = false; vm.deleteOutput(d.id) }, modifier = Modifier.weight(1f)) { Text("Tap to delete", color = Bad, maxLines = 1) }
                    else OutlinedButton(onClick = { confirm = true }, modifier = Modifier.weight(1f)) { Text("Delete", color = Bad, maxLines = 1) }
                }
            }
        }
    }
}

@Composable
private fun OutEditor(out: OutputContract, d: OutDraft, onChange: (OutDraft) -> Unit, onSave: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(d.title, { onChange(d.copy(title = it.take(255))) }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("Kind", fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            out.kinds.forEach { k ->
                val short = k.label.substringBefore(" (")
                if (d.kind == k.value) Button(onClick = {}, colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text(short, maxLines = 1, fontSize = 12.sp) }
                else OutlinedButton(onClick = { onChange(d.copy(kind = k.value)) }) { Text(short, maxLines = 1, fontSize = 12.sp) }
            }
        }
        OutlinedTextField(d.body, { onChange(d.copy(body = it.take(200_000))) }, label = { Text("Document text (fill every [BRACKET])") }, minLines = 8, modifier = Modifier.fillMaxWidth())
        Text("Filed as exhibit", fontSize = 12.sp, fontWeight = FontWeight.Medium)
        OutPickOne(out.exhibits, d.exhibitId) { onChange(d.copy(exhibitId = it)) }
        OutlinedTextField(d.nextStep, { onChange(d.copy(nextStep = it.take(500))) }, label = { Text("Next step") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(d.nextDate, { onChange(d.copy(nextDate = it.take(10))) }, label = { Text("By (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(d.clockBasis, { onChange(d.copy(clockBasis = it.take(255))) }, label = { Text("Deadline basis (cite)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(d.risk, { onChange(d.copy(risk = it.take(500))) }, label = { Text("Risk (one line)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("Violation rows this document affects", fontSize = 12.sp, fontWeight = FontWeight.Medium)
        if (out.violations.isEmpty()) Text("No violation rows logged.", color = Muted, fontSize = 12.sp)
        out.violations.forEach { v -> OutCheck(v, v.id in d.violationIds) { onChange(d.copy(violationIds = if (v.id in d.violationIds) d.violationIds - v.id else d.violationIds + v.id)) } }
        Text("Attached precedents (Case-law bank)", fontSize = 12.sp, fontWeight = FontWeight.Medium)
        if (out.precedents.isEmpty()) Text("No precedents attached to exhibits yet.", color = Muted, fontSize = 12.sp)
        out.precedents.forEach { p -> OutCheck(p, p.id in d.precedentIds) { onChange(d.copy(precedentIds = if (p.id in d.precedentIds) d.precedentIds - p.id else d.precedentIds + p.id)) } }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(d.truthAttested, { onChange(d.copy(truthAttested = it)) })
            Text("Every fact is true and personally known to me; nothing was manufactured. (Asked again after every edit.)", fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Button(onClick = onSave, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text("Save and check") }
    }
}

@Composable
private fun OutPickOne(options: List<OutPick>, selected: Int?, onPick: (Int?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(selected == null, { onPick(null) })
            Text("Not filed yet", fontSize = 12.sp)
        }
        options.forEach { o ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(selected == o.id, { onPick(if (it) o.id else null) })
                Text(o.label, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun OutCheck(p: OutPick, checked: Boolean, onToggle: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, { onToggle() })
        Text(p.label + (p.note?.let { " ($it)" } ?: ""), fontSize = 12.sp, color = if (p.note != null) Bad else Color.Unspecified)
    }
}
