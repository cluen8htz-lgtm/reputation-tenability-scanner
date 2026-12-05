package com.reputationtenability.scanner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reputationtenability.scanner.data.FieldSpec
import com.reputationtenability.scanner.data.Intake
import com.reputationtenability.scanner.data.IntakeSheet
import com.reputationtenability.scanner.data.SectionSpec
import com.reputationtenability.scanner.data.TimelineRow
import org.json.JSONArray
import org.json.JSONObject

private enum class IntakeTab(val label: String) { Routing("Routing"), Sheets("Sheets"), Timeline("Timeline"), Questionnaire("Questionnaire") }

/** What the form is editing: the questionnaire, or one extraction sheet (id null = new). */
private sealed interface Editing {
    data object Params : Editing
    data class Sheet(val id: Int?, val exhibitId: Int?, val title: String) : Editing
}

/** Form values: String for text/date/money/select, Boolean for bool, List<String> for multi. */
private fun JSONObject.toForm(): Map<String, Any> = keys().asSequence().mapNotNull { k ->
    when (val v = opt(k)) {
        is Boolean -> k to v
        is JSONArray -> k to (0 until v.length()).map { v.optString(it) }
        null, JSONObject.NULL -> null
        is Number -> k to (if (v.toDouble() % 1.0 == 0.0) v.toLong().toString() else v.toString())
        else -> k to v.toString()
    }
}.toMap()

private fun Map<String, Any>.toJson(sections: List<SectionSpec>): JSONObject {
    val o = JSONObject()
    val types = sections.flatMap { it.fields }.associate { it.key to it.type }
    for ((k, v) in this) {
        when (v) {
            is Boolean -> if (v) o.put(k, true)
            is List<*> -> if (v.isNotEmpty()) o.put(k, JSONArray(v))
            is String -> if (v.isNotBlank()) {
                if (types[k] == "money") o.put(k, v.replace(Regex("[$,\\s]"), "").toDoubleOrNull() ?: v) else o.put(k, v.trim())
            }
        }
    }
    return o
}

/** Intake module: routing, extraction sheets (review gate), master timeline and the case questionnaire. Drawn in the main window. */
@Composable
fun IntakePanel(vm: ScannerViewModel, state: UiState, intake: Intake) {
    var editing by remember { mutableStateOf<Editing?>(null) }
    var form by remember { mutableStateOf<Map<String, Any>>(emptyMap()) }
    BackHandler { if (editing != null) editing = null else vm.closeIntake() }
    val context = LocalContext.current

    editing?.let { e ->
        val sections = if (e is Editing.Params) intake.questionnaire else intake.sheetSections
        SpecFormScreen(
            title = if (e is Editing.Params) "Case questionnaire" else if ((e as Editing.Sheet).id == null) "New extraction sheet" else "Edit extraction sheet",
            sections = sections, values = form, onChange = { form = it }, sheet = e as? Editing.Sheet, intake = intake,
            onSheetMeta = { editing = it },
            onCancel = { editing = null },
            onSave = {
                val json = form.toJson(sections)
                if (e is Editing.Params) vm.saveIntakeParams(json) { editing = null }
                else (e as Editing.Sheet).let { s -> vm.saveIntakeSheet(s.id, s.exhibitId, s.title.ifBlank { null }, json) { editing = null } }
            }
        )
        return
    }

    var tab by remember { mutableStateOf(IntakeTab.Routing) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<IntakeSheet?>(null) }
    val clipboard = LocalClipboardManager.current

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("Intake · Stage 01")
                Text("Case intake", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = vm::closeIntake) { Icon(Icons.Default.Close, contentDescription = "Back to exhibits") }
        }
        Text("Fill in the questionnaire, make an extraction sheet for each document, and the timeline and routing build themselves.", color = Muted, fontSize = 12.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IntakeTab.entries.forEach { t ->
                val count = when (t) {
                    IntakeTab.Routing -> intake.routes.count { it.urgent }; IntakeTab.Sheets -> intake.sheets.size
                    IntakeTab.Timeline -> intake.timeline.size; IntakeTab.Questionnaire -> 0
                }
                FilterChip(selected = tab == t, onClick = { tab = t }, label = { Text(if (count > 0) "${t.label} $count" else t.label) })
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
            when (tab) {
                IntakeTab.Routing -> {
                    if (intake.routes.isEmpty()) item { Text("Fill in the questionnaire (Section C, theories) to route the case.", color = Muted) }
                    items(intake.routes) { r ->
                        InfoCard(r.module, r.why, if (r.urgent) Bad else Good)
                    }
                    items(intake.notes) { n -> Text(n, color = Bad, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().background(Bad.copy(alpha = 0.1f), RoundedCornerShape(8.dp)).padding(10.dp)) }
                    item { Text("Missing documents", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp)) }
                    item { Text(if (intake.missingDocs.isEmpty()) "Nothing missing for the theories you picked." else intake.missingDocs.joinToString("\n") { "• $it" }, fontSize = 13.sp, color = if (intake.missingDocs.isEmpty()) Muted else Bad) }
                    item { Text("Clocks (estimates)", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp)) }
                    if (intake.clocks.isEmpty()) item { Text("Enter dates in Section D to see clocks.", color = Muted, fontSize = 12.sp) }
                    items(intake.clocks) { c -> InfoCard("${c.label}: ${c.date}", c.basis, Gold) }
                }
                IntakeTab.Sheets -> {
                    item {
                        Button(
                            onClick = { form = emptyMap(); editing = Editing.Sheet(null, null, "") }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                        ) { Icon(Icons.Default.Add, contentDescription = null); Text("  New extraction sheet") }
                    }
                    if (intake.sheets.isEmpty()) item { Text("No sheets yet. Make one for each document: statements, credit reports, letters, the summons.", color = Muted) }
                    items(intake.sheets, key = { it.id }) { s ->
                        SheetCard(
                            s, onEdit = { form = s.values.toForm(); editing = Editing.Sheet(s.id, s.exhibitId, s.title.orEmpty()) },
                            onConfirm = { vm.confirmIntakeSheet(s.id, !s.confirmed) },
                            onShare = { vm.shareAuditText("Extraction_sheet_${s.id}", "Extraction sheet", s.text) },
                            onDelete = { deleting = s }
                        )
                    }
                }
                IntakeTab.Timeline -> {
                    item { Text("Nothing enters a pleading that is not a timeline row. Rows from the questionnaire, sheets, evidence log, proof of service and violation log appear here automatically.", color = Muted, fontSize = 12.sp) }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { adding = true }, modifier = Modifier.weight(1f)) { Text("Add a row", maxLines = 1) }
                            OutlinedButton(onClick = { vm.shareAuditText("Master_Timeline", "Master timeline", intake.timelineText) }, enabled = intake.timeline.isNotEmpty(), modifier = Modifier.weight(1f)) { Text("Share", maxLines = 1) }
                        }
                    }
                    if (intake.timeline.isEmpty()) item { Text("No dates yet. Fill in Section D of the questionnaire or add a row.", color = Muted) }
                    items(intake.timeline) { r -> TimelineCard(r) { id -> vm.deleteIntakeEvent(id) } }
                }
                IntakeTab.Questionnaire -> {
                    item {
                        Button(
                            onClick = { form = intake.params.toForm(); editing = Editing.Params }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                        ) { Text("Edit the questionnaire") }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { clipboard.setText(AnnotatedString(intake.caseParamsMd)); vm.showNotice("case-params.md copied.") }, modifier = Modifier.weight(1f)) { Text("Copy", maxLines = 1) }
                            OutlinedButton(onClick = { vm.shareAuditText("case-params", "case-params.md", intake.caseParamsMd) }, modifier = Modifier.weight(1f)) { Text("Share", maxLines = 1) }
                        }
                    }
                    item { Text(intake.caseParamsMd, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().background(Card, RoundedCornerShape(10.dp)).padding(12.dp)) }
                }
            }
            item { Text(intake.footer, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 12.dp)) }
        }
    }

    if (adding) AddRowDialog(onDismiss = { adding = false }) { date, event, source, statute -> vm.addIntakeEvent(date, event, source, statute) { adding = false } }
    deleting?.let { s ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete this extraction sheet?") },
            text = { Text(s.title ?: "Untitled document") },
            confirmButton = { TextButton(onClick = { vm.deleteIntakeSheet(s.id); deleting = null }) { Text("Delete", color = Bad) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
    ShareAndPrintEffects(vm, state, context)
}

@Composable
private fun InfoCard(title: String, body: String, accent: androidx.compose.ui.graphics.Color) {
    Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)), color = Card) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = accent)
            Text(body, fontSize = 12.sp)
        }
    }
}

@Composable
private fun SheetCard(s: IntakeSheet, onEdit: () -> Unit, onConfirm: () -> Unit, onShare: () -> Unit, onDelete: () -> Unit) {
    val accent = if (s.confirmed) Good else Gold
    Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, if (s.flags.isNotEmpty()) Bad.copy(alpha = 0.5f) else Line), color = Card) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(listOfNotNull(s.title ?: s.values.optString("furnisher").ifBlank { "Untitled document" }, s.exhibitLabel).joinToString(" · "), fontWeight = FontWeight.SemiBold)
                    Text(
                        listOfNotNull(s.values.optString("furnisher").ifBlank { null }, s.values.optString("accountLast4").ifBlank { null }?.let { "…$it" }, s.values.optString("f17a").ifBlank { null }?.let { "status $it" })
                            .joinToString(" · ").ifBlank { "No identity block yet" },
                        color = Muted, fontSize = 12.sp
                    )
                }
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Delete sheet") }
            }
            Text(
                if (s.confirmed) "CONFIRMED" else "NOT CONFIRMED", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.background(accent.copy(alpha = 0.15f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp)
            )
            if (s.flags.isEmpty()) Text("No red flags from the values entered.", color = Muted, fontSize = 12.sp)
            s.flags.forEach { f ->
                Column(Modifier.fillMaxWidth().background(Line, RoundedCornerShape(8.dp)).padding(8.dp)) {
                    Text("${f.code} ${f.title}", color = Bad, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(f.detail, fontSize = 12.sp)
                    Text(f.cite, color = Muted, fontSize = 11.sp)
                }
            }
            Button(
                onClick = onConfirm, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp),
                colors = if (s.confirmed) ButtonDefaults.outlinedButtonColors() else ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
            ) { Text(if (s.confirmed) "Unconfirm" else "I checked it against the document", maxLines = 1) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f)) { Text("Edit", maxLines = 1) }
                OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f)) { Text("Share", maxLines = 1) }
            }
        }
    }
}

@Composable
private fun TimelineCard(r: TimelineRow, onDelete: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Card, RoundedCornerShape(10.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(r.date, color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(r.event, fontSize = 13.sp)
            Text(listOf(r.source, r.statute.ifBlank { null }, r.exhibit.ifBlank { null }).filterNotNull().joinToString(" · "), color = Muted, fontSize = 11.sp)
        }
        if (r.origin == "manual" && r.id != null) IconButton(onClick = { onDelete(r.id) }) { Icon(Icons.Default.Delete, contentDescription = "Delete row") }
    }
}

@Composable
private fun AddRowDialog(onDismiss: () -> Unit, onSave: (String, String, String, String) -> Unit) {
    var date by remember { mutableStateOf("") }
    var event by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("") }
    var statute by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a timeline row") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(date, { date = it.take(10) }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                OutlinedTextField(event, { event = it.take(500) }, label = { Text("Event") }, minLines = 2)
                OutlinedTextField(source, { source = it.take(255) }, label = { Text("Source document") }, singleLine = true)
                OutlinedTextField(statute, { statute = it.take(255) }, label = { Text("Statute triggered") }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(date, event, source, statute) }) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Full-screen form drawn from the portal's field specs (no dialog, so the keyboard behaves). */
@Composable
private fun SpecFormScreen(
    title: String, sections: List<SectionSpec>, values: Map<String, Any>, onChange: (Map<String, Any>) -> Unit,
    sheet: Editing.Sheet?, intake: Intake, onSheetMeta: (Editing.Sheet) -> Unit, onCancel: () -> Unit, onSave: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = onCancel) { Icon(Icons.Default.Close, contentDescription = "Cancel") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            if (sheet != null) {
                item { Text("Copy values exactly as printed; leave blank what the document doesn't show. Saving clears the confirmation.", color = Muted, fontSize = 12.sp) }
                item {
                    OutlinedTextField(sheet.title, { onSheetMeta(sheet.copy(title = it.take(255))) }, label = { Text("Document title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                item {
                    val options = listOf<Pair<String, String>>("" to "Not filed as an exhibit") + intake.exhibits.filter { it.parentId == null }.map { it.id.toString() to "${it.label} · ${it.fileName}" }
                    SelectField("Exhibit", options, sheet.exhibitId?.toString() ?: "") { onSheetMeta(sheet.copy(exhibitId = it.toIntOrNull())) }
                }
            }
            sections.forEach { sec ->
                item {
                    Column(Modifier.padding(top = 10.dp)) {
                        Text((if (sec.id.length == 1) "Section ${sec.id} — " else "") + sec.title, fontWeight = FontWeight.SemiBold, color = Gold)
                        Text(sec.blurb, color = Muted, fontSize = 12.sp)
                    }
                }
                items(sec.fields, key = { "${sec.id}-${it.key}" }) { f -> SpecField(f, values[f.key]) { v -> onChange(if (v == null) values - f.key else values + (f.key to v)) } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Cancel") }
            Button(onClick = onSave, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text("Save") }
        }
    }
}

@Composable
private fun SelectField(label: String, options: List<Pair<String, String>>, value: String, onPick: (String) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Column {
        Text(label, color = Muted, fontSize = 12.sp)
        Box {
            OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) { Text(options.firstOrNull { it.first == value }?.second ?: "Not set", maxLines = 1) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                options.forEach { (v, l) -> DropdownMenuItem(text = { Text(l) }, onClick = { onPick(v); menu = false }) }
            }
        }
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onChecked(!checked) }) {
        Checkbox(checked = checked, onCheckedChange = onChecked)
        Text(label, fontSize = 13.sp)
    }
}

@Composable
private fun SpecField(f: FieldSpec, value: Any?, onChange: (Any?) -> Unit) {
    val text = value as? String ?: ""
    val setText: (String) -> Unit = { s -> onChange(s.ifEmpty { null }) }
    when (f.type) {
        "bool" -> CheckRow(f.label, value == true) { onChange(if (it) true else null) }
        "multi" -> {
            @Suppress("UNCHECKED_CAST") val picked = (value as? List<String>).orEmpty()
            Column {
                Text(f.label, color = Muted, fontSize = 12.sp)
                f.options.forEach { o -> CheckRow(o.label, o.value in picked) { on -> onChange((if (on) picked + o.value else picked - o.value).ifEmpty { null }) } }
            }
        }
        "select" -> {
            val options = (if (f.options.any { it.value.isEmpty() }) emptyList() else listOf("" to "Not set")) + f.options.map { it.value to it.label }
            SelectField(f.label, options, text) { setText(it) }
        }
        "textarea" -> OutlinedTextField(text, { setText(it.take(f.max ?: 2000)) }, label = { Text(f.label) }, placeholder = if (f.hint != null) { { Text(f.hint) } } else null, minLines = 2, modifier = Modifier.fillMaxWidth())
        "date" -> OutlinedTextField(text, { setText(it.take(10)) }, label = { Text(f.label) }, placeholder = { Text("YYYY-MM-DD") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        "money" -> OutlinedTextField(
            text, { setText(it.filter { c -> c.isDigit() || c == '.' }.take(12)) }, label = { Text(f.label) }, placeholder = { Text("$") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
        )
        else -> OutlinedTextField(text, { setText(it.take(f.max ?: 255)) }, label = { Text(f.label) }, placeholder = if (f.hint != null) { { Text(f.hint) } } else null, singleLine = true, modifier = Modifier.fillMaxWidth())
    }
}
