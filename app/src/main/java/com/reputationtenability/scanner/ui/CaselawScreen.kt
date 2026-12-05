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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reputationtenability.scanner.data.CaselawBank
import com.reputationtenability.scanner.data.CaselawEntry
import com.reputationtenability.scanner.data.CaselawPick
import com.reputationtenability.scanner.data.CaselawQuote
import org.json.JSONArray
import org.json.JSONObject

private enum class ClTab(val label: String) { Bank("Bank"), Find("Find precedent"), Attached("Attached"), Patterns("Pattern banks") }

/** What the entry form is doing: a new entry, editing a draft, or a correction to a reviewed entry. */
private data class ClEdit(val base: CaselawEntry?, val correction: Boolean)

/** Case-law bank (Stage 09): 8-part entries, review gate, append-only corrections, retrieval, attached precedent. */
@Composable
fun CaselawPanel(vm: ScannerViewModel, state: UiState, bank: CaselawBank) {
    var edit by remember { mutableStateOf<ClEdit?>(null) }
    var tab by remember { mutableStateOf(ClTab.Bank) }
    BackHandler { if (edit != null) edit = null else vm.closeCaselaw() }
    val context = LocalContext.current

    edit?.let { e ->
        CaselawForm(bank, e, onCancel = { edit = null }) { json ->
            vm.saveCaselawEntry(if (e.correction) null else e.base?.id, json) { edit = null }
        }
        return
    }

    var deleting by remember { mutableStateOf<CaselawEntry?>(null) }
    var reviewing by remember { mutableStateOf<CaselawEntry?>(null) }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("Case-law bank · Stage 09")
                Text("Case-law bank", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = vm::closeCaselaw) { Icon(Icons.Default.Close, contentDescription = "Back to exhibits") }
        }
        Text("Each opinion is dissected once into eight parts. Reviewed entries are locked; a correction replaces one and both stay.", color = Muted, fontSize = 12.sp)
        Text(
            bank.caseState?.let { "Weight is checked for a case in $it." } ?: "Set your case state in Case intake so binding weight can be checked.",
            color = if (bank.caseState == null) Bad else Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp)
        )
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ClTab.values().forEach { t ->
                val label = when (t) { ClTab.Bank -> "${t.label} (${bank.entries.size})"; ClTab.Attached -> "${t.label} (${bank.uses.size})"; else -> t.label }
                if (t == tab) Button(onClick = {}, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text(label, maxLines = 1, fontSize = 12.sp) }
                else OutlinedButton(onClick = { tab = t }, shape = RoundedCornerShape(10.dp)) { Text(label, maxLines = 1, fontSize = 12.sp) }
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f).padding(top = 10.dp)) {
            when (tab) {
                ClTab.Bank -> {
                    item {
                        Button(onClick = { edit = ClEdit(null, false) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) {
                            Icon(Icons.Default.Add, contentDescription = null); Text("  Add an opinion")
                        }
                    }
                    if (bank.entries.isEmpty()) item { Text("The bank is empty. Add the first opinion you've read; Pattern banks lists the topics to research first.", color = Muted) }
                    items(bank.entries, key = { it.id }) { e ->
                        EntryCard(e, vm, onEdit = { edit = ClEdit(e, false) }, onCorrect = { edit = ClEdit(e, true) }, onDelete = { deleting = e }, onReview = { reviewing = e })
                    }
                }
                ClTab.Find -> {
                    item { Text("Strongest binding, strongest persuasive and one defense-side case per statute, from reviewed entries only.", color = Muted, fontSize = 12.sp) }
                    items(bank.retrieval, key = { "r-${it.statute}" }) { r ->
                        Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Line), color = Card) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(r.label, fontWeight = FontWeight.SemiBold, color = Gold)
                                PickRow("Binding", r.binding)
                                PickRow("Persuasive", r.persuasive)
                                PickRow("Defense-side", r.defense)
                                r.gaps.filter { !it.startsWith("Set the case state") }.forEach { Text(it, color = Muted, fontSize = 11.sp) }
                            }
                        }
                    }
                }
                ClTab.Attached -> {
                    item { AttachForm(bank, vm) }
                    items(bank.uses, key = { "u-${it.id}" }) { u ->
                        val clipboard = LocalClipboardManager.current
                        Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, if (u.problems.isEmpty()) Line else Bad), color = Card) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(u.cite, fontWeight = FontWeight.SemiBold)
                                        Text(u.exhibitLabel, color = Muted, fontSize = 12.sp)
                                    }
                                    IconButton(onClick = { vm.deletePrecedentUse(u.id) }) { Icon(Icons.Default.Delete, contentDescription = "Remove attached precedent") }
                                }
                                Text(if (u.problems.isEmpty()) "READY" else "DON'T SHIP", color = if (u.problems.isEmpty()) Good else Bad, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                u.problems.forEach { Text(it, color = Bad, fontSize = 12.sp) }
                                if (u.block.isNotBlank()) Text(u.block, fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier.fillMaxWidth().background(Line, RoundedCornerShape(8.dp)).padding(8.dp))
                                if (u.block.isNotBlank() && u.problems.isEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { clipboard.setText(AnnotatedString(u.block)); vm.showNotice("Block copied.") }, modifier = Modifier.weight(1f)) { Text("Copy", fontSize = 12.sp) }
                                    OutlinedButton(onClick = { vm.shareAuditText("precedent_${u.id}", "Precedent attached", u.block) }, modifier = Modifier.weight(1f)) { Text("Share", fontSize = 12.sp) }
                                }
                            }
                        }
                    }
                }
                ClTab.Patterns -> {
                    item { Text("Research topics from the workspace master (§ 7B). Not citations: find the opinions, read them, add each one. [VERIFY] must be checked against the reporter.", color = Muted, fontSize = 12.sp) }
                    items(bank.coverage, key = { "p-${it.bank}" }) { b ->
                        Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Line), color = Card) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${b.bank} · ${b.count} reviewed", fontWeight = FontWeight.SemiBold, color = Gold)
                                b.topics.forEach { t ->
                                    Text("${if ((t.count ?: 0) > 0) "✓" else "○"} ${t.label}${t.count?.let { " — $it with a quote" } ?: ""}", fontSize = 12.sp, color = if ((t.count ?: 0) > 0) Good else Muted)
                                }
                            }
                        }
                    }
                }
            }
            item { Text(bank.footer, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 12.dp)) }
        }
    }
    deleting?.let { e ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete this draft?") },
            text = { Text("${e.cite}. It was never reviewed, so it isn't in the bank yet.") },
            confirmButton = { TextButton(onClick = { vm.deleteCaselawEntry(e.id); deleting = null }) { Text("Delete", color = Bad) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
    reviewing?.let { e ->
        AlertDialog(
            onDismissRequest = { reviewing = null },
            title = { Text("Mark reviewed?") },
            text = { Text("Have you read this entry once against the opinion — citation, holding, quotes and pinpoints? Reviewed entries are locked; later fixes are added as corrections.") },
            confirmButton = { TextButton(onClick = { vm.reviewCaselawEntry(e.id); reviewing = null }) { Text("Yes, mark reviewed") } },
            dismissButton = { TextButton(onClick = { reviewing = null }) { Text("Cancel") } }
        )
    }
    ShareAndPrintEffects(vm, state, context)
}

@Composable
private fun PickRow(title: String, p: CaselawPick?) {
    Column(Modifier.fillMaxWidth().background(Ink.copy(alpha = 0.35f), RoundedCornerShape(10.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(if (p == null) "$title: none in the bank yet" else "$title · ${p.weight}", color = if (p == null) Muted else Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        if (p != null) {
            Text(p.cite, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            p.quote?.let { Text(it, fontSize = 12.sp, fontStyle = FontStyle.Italic) }
        }
    }
}

@Composable
private fun EntryCard(e: CaselawEntry, vm: ScannerViewModel, onEdit: () -> Unit, onCorrect: () -> Unit, onDelete: () -> Unit, onReview: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    var open by remember { mutableStateOf(false) }
    val status = when { e.supersededById != null -> "SUPERSEDED BY ${e.supersededById}"; e.reviewed -> "IN THE BANK"; else -> "DRAFT — NOT REVIEWED" }
    Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Line), color = Card) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(e.cite, fontWeight = FontWeight.SemiBold, color = if (e.supersededById != null) Muted else androidx.compose.ui.graphics.Color.Unspecified)
                    Text("Entry ${e.id} · ${e.levelLabel} · ${e.postureLabel} · favors ${e.side}", color = Muted, fontSize = 11.sp)
                }
                if (!e.reviewed) IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Delete draft") }
            }
            Text(status, color = if (e.reviewed && e.supersededById == null) Good else Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(e.statuteLabels.joinToString("; "), color = Muted, fontSize = 11.sp)
            Text(e.holding, fontSize = 13.sp)
            Text("${e.weightLabel}. ${e.weightNote}", color = if (e.weightOutside) Bad else Muted, fontSize = 11.sp)
            if (!e.reviewed && e.missing.isNotEmpty()) Text("To finish before review: ${e.missing.joinToString(" · ")}", color = Bad, fontSize = 12.sp)
            if (!e.reviewed) e.warnings.forEach { Text(it, color = Muted, fontSize = 11.sp) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { open = !open }, modifier = Modifier.weight(1f)) { Text(if (open) "Hide" else "8 parts", maxLines = 1, fontSize = 12.sp) }
                OutlinedButton(onClick = { clipboard.setText(AnnotatedString(e.bankLine)); vm.showNotice("Bank line copied.") }, modifier = Modifier.weight(1f)) { Text("Copy line", maxLines = 1, fontSize = 12.sp) }
                OutlinedButton(onClick = { vm.shareAuditText("caselaw_entry_${e.id}", e.cite, e.text) }, modifier = Modifier.weight(1f)) { Text("Share", maxLines = 1, fontSize = 12.sp) }
            }
            if (open) Text(e.text, fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier.fillMaxWidth().background(Line, RoundedCornerShape(8.dp)).padding(8.dp))
            if (!e.reviewed) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f)) { Text("Edit draft", maxLines = 1) }
                Button(
                    onClick = onReview, enabled = e.missing.isEmpty(), modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                ) { Text("Mark reviewed", maxLines = 1) }
            }
            if (e.reviewed && e.supersededById == null) OutlinedButton(onClick = onCorrect, modifier = Modifier.fillMaxWidth()) { Text("Add a correction (locked)", maxLines = 1) }
        }
    }
}

@Composable
private fun AttachForm(bank: CaselawBank, vm: ScannerViewModel) {
    val live = bank.entries.filter { it.current }
    var entryId by remember { mutableStateOf(live.firstOrNull()?.id) }
    var quoteIndex by remember { mutableStateOf(0) }
    var exhibitId by remember { mutableStateOf<Int?>(null) }
    var because by remember { mutableStateOf("") }
    val entry = live.firstOrNull { it.id == entryId } ?: live.firstOrNull()
    Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Gold), color = Card) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Attach precedent to an exhibit", fontWeight = FontWeight.SemiBold, color = Gold)
            when {
                live.isEmpty() -> Text("Review at least one bank entry first. Only reviewed, current entries can be cited.", color = Muted, fontSize = 12.sp)
                bank.exhibits.isEmpty() -> Text("File an exhibit first. Precedent is tied to an Evidence Log row.", color = Muted, fontSize = 12.sp)
                else -> {
                    ClPicker("Bank entry", live.map { it.id.toString() to it.cite }, entry?.id?.toString().orEmpty()) { entryId = it.toIntOrNull(); quoteIndex = 0 }
                    ClPicker("Quote", entry?.quotes.orEmpty().mapIndexed { i, q -> i.toString() to "at ${q.pinpoint}: ${q.text.take(70)}" }, quoteIndex.toString()) { quoteIndex = it.toIntOrNull() ?: 0 }
                    ClPicker("Evidence Log row", bank.exhibits.map { it.id.toString() to "${it.label} · ${it.fileName}" }, exhibitId?.toString().orEmpty()) { exhibitId = it.toIntOrNull() }
                    OutlinedTextField(because, { because = it.take(500) }, label = { Text("Use here because (one line)") }, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = { val e = entry; val x = exhibitId; if (e != null && x != null) vm.attachPrecedent(e.id, quoteIndex, x, because) { because = "" } else vm.showError("Pick an entry and an exhibit.") },
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                    ) { Text("Attach") }
                }
            }
        }
    }
}

@Composable
private fun ClCheck(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onChecked(!checked) }) {
        Checkbox(checked = checked, onCheckedChange = onChecked)
        Text(label, fontSize = 12.sp)
    }
}

@Composable
private fun ClPicker(label: String, options: List<Pair<String, String>>, value: String, onPick: (String) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Column {
        Text(label, color = Muted, fontSize = 12.sp)
        Box {
            OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) { Text(options.firstOrNull { it.first == value }?.second ?: "Pick…", maxLines = 1) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                options.forEach { (v, l) -> DropdownMenuItem(text = { Text(l, maxLines = 2) }, onClick = { onPick(v); menu = false }) }
            }
        }
    }
}

/** Full-screen entry editor: the 8-part ingestion protocol (weight and the bank line are computed by the portal). */
@Composable
private fun CaselawForm(bank: CaselawBank, edit: ClEdit, onCancel: () -> Unit, onSave: (JSONObject) -> Unit) {
    val b = edit.base
    var caseName by remember { mutableStateOf(b?.caseName.orEmpty()) }
    var citation by remember { mutableStateOf(b?.citation.orEmpty()) }
    var court by remember { mutableStateOf(b?.court.orEmpty()) }
    var year by remember { mutableStateOf(b?.year?.takeIf { it > 0 }?.toString().orEmpty()) }
    var judge by remember { mutableStateOf(b?.judge.orEmpty()) }
    var posture by remember { mutableStateOf(b?.posture ?: "msj") }
    var level by remember { mutableStateOf(b?.level ?: "circuit") }
    var circuit by remember { mutableStateOf(b?.circuit.orEmpty()) }
    var st by remember { mutableStateOf(b?.state.orEmpty()) }
    var holding by remember { mutableStateOf(b?.holding.orEmpty()) }
    var statutes by remember { mutableStateOf(b?.statutes.orEmpty().toSet()) }
    var elements by remember { mutableStateOf(b?.elements.orEmpty().toSet()) }
    var issue by remember { mutableStateOf(b?.issue.orEmpty()) }
    var side by remember { mutableStateOf(b?.side ?: "consumer") }
    var winning by remember { mutableStateOf(b?.winningFacts.orEmpty()) }
    var losing by remember { mutableStateOf(b?.losingFacts.orEmpty()) }
    var damages by remember { mutableStateOf(b?.damages.orEmpty()) }
    var quotes by remember { mutableStateOf(b?.quotes?.ifEmpty { null } ?: listOf(CaselawQuote("", "", null))) }
    val federal = level == "circuit" || level == "district" || level == "magistrate"
    val stateCourt = level.startsWith("state_")
    val elementChoices = bank.statutes.filter { it.value in statutes }.flatMap { it.elements }.distinct()
    val title = when { edit.correction -> "Correction to entry ${b?.id}"; b != null -> "Edit draft ${b.id}"; else -> "New bank entry" }
    val head = @Composable { t: String -> Text(t, fontWeight = FontWeight.SemiBold, color = Gold, modifier = Modifier.padding(top = 8.dp)) }

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = onCancel) { Icon(Icons.Default.Close, contentDescription = "Cancel") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            item {
                Text(
                    if (edit.correction) "The original stays in the bank, marked superseded once you review this correction." else "Copy from the opinion itself. Quotes must be verbatim with a pinpoint page.",
                    color = Muted, fontSize = 12.sp
                )
            }
            item { head("1. Cite-block") }
            item { OutlinedTextField(caseName, { caseName = it.take(300) }, label = { Text("Case name") }, modifier = Modifier.fillMaxWidth()) }
            item { OutlinedTextField(citation, { citation = it.take(120) }, label = { Text("Reporter citation, e.g. 123 F.4th 456") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item { OutlinedTextField(court, { court = it.take(120) }, label = { Text("Court as cited, e.g. 11th Cir.") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item {
                OutlinedTextField(year, { year = it.filter(Char::isDigit).take(4) }, label = { Text("Year") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            }
            item { OutlinedTextField(judge, { judge = it.take(200) }, label = { Text("Judge") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item { ClPicker("Posture", bank.postures.map { it.value to it.label }, posture) { posture = it } }
            item { ClPicker("Court level", bank.levels.map { it.value to it.label }, level) { level = it } }
            if (federal) item { ClPicker("Circuit", bank.circuits.map { it to it }, circuit) { circuit = it } }
            if (stateCourt) item { OutlinedTextField(st, { st = it.filter(Char::isLetter).take(2).uppercase() }, label = { Text("State, e.g. FL") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item { head("2. Holding") }
            item { OutlinedTextField(holding, { holding = it.take(2000) }, label = { Text("The one-sentence rule of decision") }, minLines = 2, modifier = Modifier.fillMaxWidth()) }
            item { head("3. Elements applied") }
            item { OutlinedTextField(issue, { issue = it.take(500) }, label = { Text("Issue") }, modifier = Modifier.fillMaxWidth()) }
            item { ClPicker("Holding favors", listOf("consumer" to "Consumer", "defense" to "Defense"), side) { side = it } }
            items(bank.statutes, key = { "s-${it.value}" }) { s ->
                ClCheck(s.label, s.value in statutes) { on ->
                    statutes = if (on) statutes + s.value else statutes - s.value
                    val allowed = bank.statutes.filter { it.value in statutes }.flatMap { it.elements }.toSet()
                    elements = elements.filter { it in allowed }.toSet()
                }
            }
            if (elementChoices.isNotEmpty()) {
                item { Text("Elements the court required, found or rejected", color = Muted, fontSize = 12.sp) }
                items(elementChoices, key = { "e-$it" }) { el -> ClCheck(el, el in elements) { on -> elements = if (on) elements + el else elements - el } }
            }
            item { head("4. Winning / losing facts") }
            item { OutlinedTextField(winning, { winning = it.take(4000) }, label = { Text("Facts that carried the day") }, minLines = 2, modifier = Modifier.fillMaxWidth()) }
            item { OutlinedTextField(losing, { losing = it.take(4000) }, label = { Text("Facts that lost") }, minLines = 2, modifier = Modifier.fillMaxWidth()) }
            item { head("5. Damages standard") }
            item { OutlinedTextField(damages, { damages = it.take(2000) }, label = { Text("Statutory vs. actual, willfulness, fees (or Not reached)") }, minLines = 2, modifier = Modifier.fillMaxWidth()) }
            item { head("6. Quotable language") }
            itemsIndexed(quotes) { i, q ->
                fun set(n: CaselawQuote) { quotes = quotes.toMutableList().also { l -> l[i] = n } }
                Column(Modifier.fillMaxWidth().background(Card, RoundedCornerShape(10.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(q.text, { v -> set(q.copy(text = v.take(3000))) }, label = { Text("Quote ${i + 1}, verbatim") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(q.pinpoint, { v -> set(q.copy(pinpoint = v.take(40))) }, label = { Text("Pinpoint page") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    ClPicker("Topic", listOf("" to "None") + bank.topics.map { it.value to it.label }, q.topic.orEmpty()) { v -> set(q.copy(topic = v.ifBlank { null })) }
                    if (quotes.size > 1) TextButton(onClick = { quotes = quotes.filterIndexed { j, _ -> j != i } }) { Text("Remove quote", color = Bad) }
                }
            }
            item { OutlinedButton(onClick = { quotes = quotes + CaselawQuote("", "", null) }, modifier = Modifier.fillMaxWidth()) { Text("Add a quote") } }
            item { Text("7. Weight and 8. the bank line are worked out by the portal from the court and your case state.", color = Muted, fontSize = 11.sp) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Cancel") }
            Button(onClick = {
                val o = JSONObject()
                    .put("caseName", caseName.trim()).put("citation", citation.trim()).put("court", court.trim()).put("year", year.toIntOrNull() ?: 0)
                    .put("judge", judge.trim().ifBlank { null } ?: JSONObject.NULL).put("posture", posture).put("level", level)
                    .put("circuit", if (federal && circuit.isNotBlank()) circuit else JSONObject.NULL)
                    .put("state", if (stateCourt && st.isNotBlank()) st else JSONObject.NULL)
                    .put("holding", holding.trim()).put("statutes", JSONArray(statutes.toList())).put("elements", JSONArray(elements.toList()))
                    .put("issue", issue.trim()).put("side", side).put("winningFacts", winning.trim()).put("losingFacts", losing.trim()).put("damages", damages.trim())
                    .put("quotes", JSONArray(quotes.filter { it.text.isNotBlank() || it.pinpoint.isNotBlank() }.map {
                        JSONObject().put("text", it.text.trim()).put("pinpoint", it.pinpoint.trim()).put("topic", it.topic ?: JSONObject.NULL)
                    }))
                if (edit.correction && b != null) o.put("supersedesId", b.id)
                onSave(o)
            }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text("Save draft") }
        }
    }
}
