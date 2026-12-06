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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reputationtenability.scanner.data.OutPick
import com.reputationtenability.scanner.data.Templates
import com.reputationtenability.scanner.data.TplDraft
import com.reputationtenability.scanner.data.TplRevision
import com.reputationtenability.scanner.data.TplSelections

private enum class TplTab(val label: String) { List("Revisions"), Edit("New template") }

private val blankTpl = TplDraft("", "bureau_dispute", "", TplSelections(emptyList(), emptyList(), null, null, emptyList(), null))

/** Template revision (Stage 08): six locks revise a pasted template from the file; the client accepts or rejects each change. */
@Composable
fun TemplatePanel(vm: ScannerViewModel, state: UiState, t: Templates) {
    var tab by remember { mutableStateOf(TplTab.List) }
    var editId by remember { mutableStateOf<Int?>(null) }
    var draft by remember { mutableStateOf(blankTpl) }
    BackHandler { if (tab == TplTab.Edit) tab = TplTab.List else vm.closeTemplates() }
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("Stage 08 · Template revision engine")
                Text("Template revision", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = vm::closeTemplates) { Icon(Icons.Default.Close, contentDescription = "Back to exhibits") }
        }
        Text("Six locks: facts, prior-stage evidence, exact statutes, field-by-field specificity, exhibits, clocks. You approve every change.", color = Muted, fontSize = 12.sp)
        if (t.state == null) Text("Set the forum state (FL or CA) in Case intake for the state conversion note.", color = Bad, fontSize = 11.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TplTab.values().forEach { x ->
                val label = when (x) { TplTab.List -> "${x.label} (${t.revisions.size})"; TplTab.Edit -> if (editId != null) "Edit template" else x.label }
                if (x == tab) Button(onClick = {}, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text(label, maxLines = 1, fontSize = 12.sp) }
                else OutlinedButton(onClick = { if (x == TplTab.Edit) { editId = null; draft = blankTpl }; tab = x }, shape = RoundedCornerShape(10.dp)) { Text(label, maxLines = 1, fontSize = 12.sp) }
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f).padding(top = 10.dp)) {
            when (tab) {
                TplTab.List -> {
                    if (t.revisions.isEmpty()) item { Text("No templates yet. Paste one you already have; every change is shown for your review.", color = Muted) }
                    items(t.revisions, key = { "t-${it.id}" }) { r ->
                        TplCard(r, vm, onEdit = { editId = r.id; draft = TplDraft(r.title, r.kind, r.original, r.selections); tab = TplTab.Edit })
                    }
                }
                TplTab.Edit -> item { TplEditor(t, draft, { draft = it }) { vm.saveTemplate(editId, draft) { editId = null; draft = blankTpl; tab = TplTab.List } } }
            }
            item { Text(t.footer, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 12.dp)) }
        }
    }
    ShareAndPrintEffects(vm, state, context)
}

@Composable
private fun TplCard(r: TplRevision, vm: ScannerViewModel, onEdit: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    var show by remember { mutableStateOf(if (r.approved) "" else "changes") }
    var confirm by remember { mutableStateOf("") }
    Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Line), color = Card) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(r.title, fontWeight = FontWeight.SemiBold)
            Text("${r.kindLabel} · ${r.changes.count { it.accepted }}/${r.changes.size} accepted · ${r.need.size} still needed", color = Muted, fontSize = 12.sp)
            Text(r.status, color = if (r.approved) Good else Bad, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            r.warnings.forEach { Text("! $it", color = Bad, fontSize = 11.sp) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("changes" to "Changes", "text" to "Text", "log" to "Log").forEach { (k, l) ->
                    if (show == k) Button(onClick = { show = "" }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text(l, maxLines = 1, fontSize = 12.sp) }
                    else OutlinedButton(onClick = { show = k }, modifier = Modifier.weight(1f)) { Text(l, maxLines = 1, fontSize = 12.sp) }
                }
            }
            when (show) {
                "changes" -> r.changes.forEach { c ->
                    Column(Modifier.fillMaxWidth().background(Ink.copy(alpha = 0.35f), RoundedCornerShape(10.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(c.lockLabel, color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(c.note, color = Muted, fontSize = 11.sp)
                        Text(c.before, color = Bad, fontSize = 11.sp, textDecoration = TextDecoration.LineThrough)
                        Text(c.after, color = if (c.accepted) Good else Muted, fontSize = 11.sp, textDecoration = if (c.accepted) null else TextDecoration.LineThrough)
                        if (!r.approved) OutlinedButton(onClick = { vm.decideTemplateChange(r.id, c.id, !c.accepted) }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (c.accepted) "Reject — keep original" else "Accept", maxLines = 1, fontSize = 12.sp)
                        }
                    }
                }
                "text" -> Text(r.text, fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier.fillMaxWidth().background(Line, RoundedCornerShape(8.dp)).padding(8.dp))
                "log" -> r.log.reversed().forEach { (at, action) -> Text("${at.take(16).replace("T", " ")}  $action", fontSize = 11.sp, color = Muted) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { clipboard.setText(AnnotatedString(r.text)); vm.showNotice("Copied.") }, modifier = Modifier.weight(1f)) { Text("Copy", maxLines = 1, fontSize = 12.sp) }
                OutlinedButton(onClick = { vm.shareAuditText(r.title.replace(Regex("[^\\w.-]+"), "_").take(80), r.title, r.text) }, modifier = Modifier.weight(1f)) { Text("Share", maxLines = 1, fontSize = 12.sp) }
            }
            if (!r.approved) {
                if (confirm == "approve") Button(onClick = { confirm = ""; vm.approveTemplate(r.id) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text("Tap again: approve and lock") }
                else Button(onClick = { confirm = "approve" }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text("Approve revision") }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f)) { Text("Edit", maxLines = 1) }
                    if (confirm == "delete") TextButton(onClick = { confirm = ""; vm.deleteTemplate(r.id) }, modifier = Modifier.weight(1f)) { Text("Tap to delete", color = Bad, maxLines = 1) }
                    else OutlinedButton(onClick = { confirm = "delete" }, modifier = Modifier.weight(1f)) { Text("Delete", color = Bad, maxLines = 1) }
                }
            } else {
                if (!r.sent) Button(onClick = { vm.templateToOutput(r.id) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text("Send to Output contract") }
                else OutlinedButton(onClick = vm::openOutput, modifier = Modifier.fillMaxWidth()) { Text("Open in Output contract") }
                OutlinedButton(onClick = { vm.reviseTemplateAgain(r.id) }, modifier = Modifier.fillMaxWidth()) { Text("Revise again") }
            }
        }
    }
}

@Composable
private fun TplEditor(t: Templates, d: TplDraft, onChange: (TplDraft) -> Unit, onSave: () -> Unit) {
    val s = d.selections
    fun sel(x: TplSelections) = onChange(d.copy(selections = x))
    val prior = t.kinds.firstOrNull { it.value == d.kind }?.prior
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(d.title, { onChange(d.copy(title = it.take(255))) }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("Type", fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            t.kinds.forEach { k ->
                if (d.kind == k.value) Button(onClick = {}, colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text(k.label, maxLines = 1, fontSize = 12.sp) }
                else OutlinedButton(onClick = { onChange(d.copy(kind = k.value)) }) { Text(k.label, maxLines = 1, fontSize = 12.sp) }
            }
        }
        OutlinedTextField(d.original, { onChange(d.copy(original = it.take(200_000))) }, label = { Text("Template text ([Name], {{Creditor}}, ____, XXXX…)") }, minLines = 8, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(s.startDate.orEmpty(), { sel(s.copy(startDate = it.take(10))) }, label = { Text("Mailing / service date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("Account (Dispute Center)", fontSize = 12.sp, fontWeight = FontWeight.Medium)
        TplPickOne(t.disputes, s.disputeId, "None") { sel(s.copy(disputeId = it)) }
        Text("This document will be filed as", fontSize = 12.sp, fontWeight = FontWeight.Medium)
        TplPickOne(t.exhibits, s.filedAsId, "Not filed yet") { sel(s.copy(filedAsId = it)) }
        Text("Prior-stage evidence (Doctrine 9)${prior?.let { " — the $it" } ?: ""}", fontSize = 12.sp, fontWeight = FontWeight.Medium)
        if (t.exhibits.isEmpty()) Text("No exhibits filed yet.", color = Muted, fontSize = 12.sp)
        t.exhibits.forEach { e -> TplCheck(e.label, e.id in s.priorExhibitIds) { sel(s.copy(priorExhibitIds = if (e.id in s.priorExhibitIds) s.priorExhibitIds - e.id else s.priorExhibitIds + e.id)) } }
        Text("Exhibits the template refers to, in order (Exhibit 1 → first picked)", fontSize = 12.sp, fontWeight = FontWeight.Medium)
        t.exhibits.forEach { e ->
            val n = s.exhibitIds.indexOf(e.id)
            TplCheck((if (n >= 0) "${n + 1}. " else "") + e.label, n >= 0) { sel(s.copy(exhibitIds = if (n >= 0) s.exhibitIds - e.id else s.exhibitIds + e.id)) }
        }
        Text("Violation rows (exact statutes and deadlines)", fontSize = 12.sp, fontWeight = FontWeight.Medium)
        if (t.violations.isEmpty()) Text("No violation rows logged.", color = Muted, fontSize = 12.sp)
        t.violations.forEach { v -> TplCheck(v.label, v.id in s.violationIds) { sel(s.copy(violationIds = if (v.id in s.violationIds) s.violationIds - v.id else s.violationIds + v.id)) } }
        Button(onClick = onSave, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text("Revise") }
    }
}

@Composable
private fun TplPickOne(options: List<OutPick>, selected: Int?, none: String, onPick: (Int?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        TplCheck(none, selected == null) { onPick(null) }
        options.forEach { o -> TplCheck(o.label, selected == o.id) { onPick(if (selected == o.id) null else o.id) } }
    }
}

@Composable
private fun TplCheck(label: String, checked: Boolean, onToggle: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, { onToggle() })
        Text(label, fontSize = 12.sp)
    }
}
