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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reputationtenability.scanner.data.OpFile
import com.reputationtenability.scanner.data.Operator

private enum class OpTab(val label: String) { Rules("Blueprint rules"), Files("Output contract"), List("List of exhibits") }

/** The Operator (workspace app agent): the ten Blueprint rules on the live file, per-file output contract, backup. */
@Composable
fun OperatorPanel(vm: ScannerViewModel, state: UiState, op: Operator) {
    var tab by remember { mutableStateOf(OpTab.Rules) }
    BackHandler { vm.closeOperator() }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("The Operator · Pro se litigation agent")
                Text("The Operator", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = vm::closeOperator) { Icon(Icons.Default.Close, contentDescription = "Back to exhibits") }
        }
        Text(
            "${op.warnings} ${if (op.warnings == 1) "rule needs" else "rules need"} attention · ${op.files.size} filed · defendant: ${op.defendant ?: "not set"}",
            color = if (op.warnings > 0) Bad else Good, fontSize = 12.sp, fontWeight = FontWeight.Medium
        )
        Button(
            onClick = vm::exportOperatorBackup, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(12.dp),
            colors = if (op.backupDue) ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink) else ButtonDefaults.outlinedButtonColors()
        ) { Text(if (op.backupDue) "Export JSON backup (records changed)" else "Export JSON backup", maxLines = 1) }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OpTab.values().forEach { t ->
                val label = when (t) { OpTab.Rules -> "${t.label} (${op.warnings})"; OpTab.Files -> "${t.label} (${op.files.size})"; else -> t.label }
                if (t == tab) Button(onClick = {}, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text(label, maxLines = 1, fontSize = 12.sp) }
                else OutlinedButton(onClick = { tab = t }, shape = RoundedCornerShape(10.dp)) { Text(label, maxLines = 1, fontSize = 12.sp) }
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f).padding(top = 10.dp)) {
            when (tab) {
                OpTab.Rules -> items(op.rules, key = { "r-${it.rule}" }) { r ->
                    val accent = when (r.tone) { "warn" -> Bad; "ok" -> Good; else -> Gold }
                    Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, if (r.tone == "warn") Bad else Line), color = Card) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${if (r.tone == "ok") "✓" else if (r.tone == "warn") "!" else "•"} ${r.rule}. ${r.title}", fontWeight = FontWeight.SemiBold, color = accent)
                            Text(r.cite, color = Muted, fontSize = 11.sp)
                            Text(r.detail, fontSize = 13.sp)
                            r.items.take(12).forEach { Text("– $it", fontSize = 12.sp, color = Muted) }
                            if (r.items.size > 12) Text("…and ${r.items.size - 12} more", fontSize = 12.sp, color = Muted)
                        }
                    }
                }
                OpTab.Files -> {
                    item { Text(op.folders.joinToString(" · ") { "${it.first}: ${it.second}" }, color = Muted, fontSize = 11.sp) }
                    if (op.files.isEmpty()) item { Text("Nothing filed yet. Scan a document; it is filed the moment it arrives.", color = Muted) }
                    items(op.files, key = { "f-${it.id}" }) { f -> OpFileCard(f, vm) }
                }
                OpTab.List -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(op.listOfExhibits, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.fillMaxWidth().background(Line, RoundedCornerShape(8.dp)).padding(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = { clipboard.setText(AnnotatedString(op.listOfExhibits)); vm.showNotice("List copied.") }, modifier = Modifier.weight(1f)) { Text("Copy") }
                            OutlinedButton(onClick = { vm.shareAuditText("LIST_OF_EXHIBITS", "List of exhibits", op.listOfExhibits) }, modifier = Modifier.weight(1f)) { Text("Share") }
                        }
                    }
                }
            }
            item { Text("${op.footer} The Operator applies fixed rules; it doesn't read your documents with AI.", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 12.dp)) }
        }
    }
    ShareAndPrintEffects(vm, state, context)
}

@Composable
private fun OpFileCard(f: OpFile, vm: ScannerViewModel) {
    val clipboard = LocalClipboardManager.current
    var open by remember { mutableStateOf(false) }
    var note by remember(f.id, f.injuryNote) { mutableStateOf(f.injuryNote.orEmpty()) }
    var basis by remember(f.id) { mutableStateOf("") }
    Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Line), color = Card) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${f.exhibitLabel} · ${f.fileName}", fontWeight = FontWeight.SemiBold)
            Text("${f.folder} — ${f.signal}", color = Muted, fontSize = 12.sp)
            Text(f.status, color = Good, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            f.steps.forEach { s -> Text("${if (s.done) "✓" else "○"} ${s.label}", fontSize = 11.sp, color = if (s.done) Muted else Bad) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { open = !open }, modifier = Modifier.weight(1f)) { Text(if (open) "Hide output" else "Output contract", maxLines = 1, fontSize = 12.sp) }
                OutlinedButton(onClick = { clipboard.setText(AnnotatedString(f.contract)); vm.showNotice("Output copied.") }, modifier = Modifier.weight(1f)) { Text("Copy", maxLines = 1, fontSize = 12.sp) }
            }
            if (open) Text(f.contract, fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier.fillMaxWidth().background(Line, RoundedCornerShape(8.dp)).padding(8.dp))
            Text("Does this also prove concrete injury or actual damages?${if (f.injuryLikely && f.injury == null) " (likely yes)" else ""}", fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("yes" to "Yes", "no" to "No", "unsure" to "Unsure").forEach { (v, l) ->
                    if (f.injury == v) Button(onClick = {}, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text(l, maxLines = 1) }
                    else OutlinedButton(onClick = { vm.answerInjury(f.id, v, if (v == "yes") note else null) }, modifier = Modifier.weight(1f)) { Text(l, maxLines = 1) }
                }
            }
            if (f.injury == "yes") {
                OutlinedTextField(note, { note = it.take(1000) }, label = { Text("What injury? (denied, higher rate, time, distress)") }, modifier = Modifier.fillMaxWidth())
                if (note != f.injuryNote.orEmpty()) OutlinedButton(onClick = { vm.answerInjury(f.id, "yes", note) }, modifier = Modifier.fillMaxWidth()) { Text("Save injury note") }
            }
            if (f.hintStatute != null) {
                Column(Modifier.fillMaxWidth().background(Ink.copy(alpha = 0.35f), RoundedCornerShape(10.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Suggested violation row: ${f.hintStatute}", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    OutlinedTextField(basis, { basis = it.take(4000) }, label = { Text(f.hintPrompt ?: "Specific factual basis") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = { vm.logOperatorViolation(f.id, basis) { basis = "" } }, enabled = basis.trim().length >= 25, modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                    ) { Text("Log this violation row") }
                }
            }
        }
    }
}
