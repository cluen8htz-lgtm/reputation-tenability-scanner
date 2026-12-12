package com.reputationtenability.scanner.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import com.reputationtenability.scanner.data.Exhibit
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private val STATUS_LABEL = mapOf("filed" to "Filed", "served" to "Served", "received" to "Received")

/** "4:27 PM" from the server's ISO timestamp (UTC), in the phone's time zone. */
private fun filedTime(iso: String?): String {
    if (iso == null) return ""
    return runCatching {
        val parse = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(parse.parse(iso.take(19))!!)
    }.getOrDefault("")
}

@Composable
private fun Badge(text: String, color: Color) {
    Text(
        text, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.background(color.copy(alpha = 0.15f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

/** Billing-error exhibits: each one Filed (with its time), tap to fill in the evidence log; plus the list of exhibits. */
@Composable
fun ExhibitsScreen(vm: ScannerViewModel, state: UiState) {
    val context = LocalContext.current
    var editing by remember { mutableStateOf<Exhibit?>(null) }
    state.violations?.let { rows ->
        ViolationLogPanel(vm, state, rows)
        return
    }
    state.service?.let { reg ->
        ProofOfServicePanel(vm, state, reg)
        return
    }
    state.audit?.let { a ->
        AuditPanel(vm, state, a)
        return
    }
    state.intake?.let { i ->
        IntakePanel(vm, state, i)
        return
    }
    state.disputes?.let { d ->
        DisputesPanel(vm, state, d)
        return
    }
    state.caselaw?.let { b ->
        CaselawPanel(vm, state, b)
        return
    }
    state.operator?.let { o ->
        OperatorPanel(vm, state, o)
        return
    }
    state.templates?.let { t ->
        TemplatePanel(vm, state, t)
        return
    }
    state.output?.let { o ->
        OutputPanel(vm, state, o)
        return
    }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(Modifier.heroCard(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("Billing-error file")
                PageTitle("My exhibits")
            }
            TextButton(onClick = { vm.go(Screen.Scan) }) { Text("Scan") }
        }
        Text("Tap an exhibit to add its source and what it proves.", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = vm::refreshExhibits) { Text("Refresh") }
            OutlinedButton(onClick = vm::loadExhibitList, enabled = state.exhibits.isNotEmpty()) { Text("List of exhibits") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
            OutlinedButton(onClick = vm::openViolations, modifier = Modifier.weight(1f), border = BorderStroke(1.5.dp, Ink)) {
                Text("Violation log", color = Ink, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
            OutlinedButton(onClick = vm::openService, modifier = Modifier.weight(1f), border = BorderStroke(1.5.dp, Ink)) {
                Text("Proof of service", color = Ink, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
            OutlinedButton(onClick = vm::openIntake, modifier = Modifier.weight(1f), border = BorderStroke(1.5.dp, Ink)) {
                Text("Case intake", color = Ink, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
            OutlinedButton(onClick = vm::openAudit, modifier = Modifier.weight(1f), border = BorderStroke(1.5.dp, Ink)) {
                Text("Credit audit", color = Ink, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
            OutlinedButton(onClick = vm::openDisputes, modifier = Modifier.weight(1f), border = BorderStroke(1.5.dp, Ink)) {
                Text("Dispute Center", color = Ink, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
            OutlinedButton(onClick = vm::openCaselaw, modifier = Modifier.weight(1f), border = BorderStroke(1.5.dp, Ink)) {
                Text("Case-law bank", color = Ink, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
        }
        Button(
            onClick = vm::openOperator, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(12.dp),
            colors = rtPrimary()
        ) { Text("The Operator: check my file", maxLines = 1) }
        OutlinedButton(onClick = vm::openOutput, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), border = BorderStroke(1.5.dp, Ink)) {
            Text("Output contract: ready to ship?", color = Ink, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
        OutlinedButton(onClick = vm::openTemplates, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), border = BorderStroke(1.5.dp, Ink)) {
            Text("Template revision: lock my template", color = Ink, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
        Spacer(Modifier.height(12.dp))
        if (state.exhibits.isEmpty() && !state.busy) {
            Text("No exhibits yet. Scan your first statement.", color = Muted)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(state.exhibits, key = { it.id }) { e ->
                Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Line), color = Card, modifier = Modifier.clickable { editing = e }) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(10.dp), color = Gold.copy(alpha = 0.12f), modifier = Modifier.size(46.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(e.exhibitLabel.removePrefix("Exhibit "), color = Gold, fontWeight = FontWeight.Bold, fontSize = if (e.exhibitLabel.length > 10) 13.sp else 18.sp, maxLines = 1)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.fileName, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 3.dp)) {
                                Badge("${STATUS_LABEL[e.filingStatus] ?: "Filed"} ${filedTime(e.createdAt)}".trim(), Good)
                                if (e.parentId != null) Badge("Addendum", Gold)
                            }
                            Text(listOfNotNull(e.docDate, e.folder).joinToString(" · "), color = Muted, fontSize = 12.sp, maxLines = 2)
                            if (e.proves != null) Text(e.proves, fontSize = 12.sp, maxLines = 2)
                            else Text("Add what it proves", color = Gold, fontSize = 12.sp)
                        }
                        e.complianceScore?.let {
                            Column(horizontalAlignment = Alignment.End) {
                                Text("$it/100", fontWeight = FontWeight.Bold)
                                Text("score", color = Muted, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { e -> ExhibitDetailsDialog(e, onDismiss = { editing = null }) { d, src, pr, st, fs -> vm.saveExhibitDetails(e.id, d, src, pr, st, fs) { editing = null } } }
    state.exhibitList?.let { list -> ExhibitListDialog(vm, list.text, list.defendant, list.matter) }
    ShareAndPrintEffects(vm, state, context)
}

@Composable
private fun ExhibitDetailsDialog(e: Exhibit, onDismiss: () -> Unit, onSave: (String, String, String, String, String) -> Unit) {
    var date by remember { mutableStateOf(e.docDate ?: e.createdAt?.take(10) ?: "") }
    var source by remember { mutableStateOf(e.source ?: "") }
    var proves by remember { mutableStateOf(e.proves ?: "") }
    var statute by remember { mutableStateOf(e.statute ?: "") }
    var status by remember { mutableStateOf(e.filingStatus) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(e.exhibitLabel) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(e.fileName, color = Muted, fontSize = 12.sp)
                e.storedAs?.let { Text(it, color = Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("filed", "served", "received").forEach { s ->
                        FilterChip(selected = status == s, onClick = { status = s }, label = { Text(STATUS_LABEL[s]!!) })
                    }
                }
                OutlinedTextField(date, { date = it.take(10) }, label = { Text("Document date (YYYY-MM-DD)") }, singleLine = true)
                OutlinedTextField(source, { source = it.take(255) }, label = { Text("Source") }, placeholder = { Text("Certified mail, issuer website…") }, singleLine = true)
                OutlinedTextField(proves, { proves = it.take(4000) }, label = { Text("What it proves") }, placeholder = { Text("The exact fact and the statute it supports") }, minLines = 3)
                OutlinedTextField(statute, { statute = it.take(255) }, label = { Text("Statute (optional)") }, placeholder = { Text("15 U.S.C. §1666(a)") }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(date.trim(), source, proves, statute, status) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ExhibitListDialog(vm: ScannerViewModel, text: String, defendant: String, matter: String) {
    val clipboard = LocalClipboardManager.current
    var def by remember(defendant) { mutableStateOf(defendant) }
    var mat by remember(matter) { mutableStateOf(matter) }
    AlertDialog(
        onDismissRequest = vm::closeExhibitList,
        title = { Text("List of exhibits") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(def, { def = it.take(255) }, label = { Text("Defendant") }, singleLine = true)
                OutlinedTextField(mat, { mat = it.take(255) }, label = { Text("Case / matter") }, singleLine = true)
                if (def != defendant || mat != matter) TextButton(onClick = { vm.saveCase(def, mat) }) { Text("Save case") }
                Text(text, fontFamily = FontFamily.Monospace, fontSize = 12.sp, modifier = Modifier.background(Card, RoundedCornerShape(8.dp)).padding(10.dp))
                Text("Paste it into your complaint before the signature block.", color = Muted, fontSize = 11.sp)
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = { clipboard.setText(AnnotatedString(text)); vm.showNotice("List copied.") }) { Text("Copy") }
                TextButton(onClick = vm::shareExhibitList) { Text("Share") }
            }
        },
        dismissButton = { TextButton(onClick = vm::closeExhibitList) { Text("Close") } }
    )
}
