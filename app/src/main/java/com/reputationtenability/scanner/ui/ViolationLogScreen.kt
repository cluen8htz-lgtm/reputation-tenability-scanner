package com.reputationtenability.scanner.ui

import android.app.DatePickerDialog
import android.content.Context
import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reputationtenability.scanner.data.Exhibit
import com.reputationtenability.scanner.data.LoggedViolation
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val DAY = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

/** Whole days from today until [iso] (negative once passed). */
private fun daysUntil(iso: String): Long? = runCatching {
    val target = DAY.parse(iso)!!.time
    val now = DAY.parse(today())!!.time
    (target - now) / 86_400_000L
}.getOrNull()

private fun pickDate(context: Context, current: String?, onPick: (String) -> Unit) {
    val cal = Calendar.getInstance()
    runCatching { cal.time = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(current ?: "")!! }
    DatePickerDialog(context, { _, y, m, d -> onPick("%04d-%02d-%02d".format(y, m + 1, d)) }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
}

/** Violation log (one row per violation, each with its own deadline to sue). Drawn in the main window. */
@Composable
fun ViolationLogPanel(vm: ScannerViewModel, state: UiState, rows: List<LoggedViolation>) {
    BackHandler { vm.closeViolations() }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<LoggedViolation?>(null) }
    val labelOf = state.exhibits.associate { it.id to it.exhibitLabel }

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("Billing-error file")
                Text("Violation log", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = vm::closeViolations) { Icon(Icons.Default.Close, contentDescription = "Back to exhibits") }
        }
        Text("One row per violation. Each has its own deadline to sue.", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { adding = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
        ) { Icon(Icons.Default.Add, contentDescription = null); Text("  Log a violation") }
        Spacer(Modifier.height(12.dp))
        if (rows.isEmpty()) Text("No violations logged yet. Log each one as soon as you spot it.", color = Muted)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
            items(rows, key = { it.id }) { v ->
                Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Line), color = Card) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(v.statute, fontWeight = FontWeight.SemiBold)
                                Text(listOfNotNull(v.violationDate, v.defendant, v.exhibitId?.let { labelOf[it] }).joinToString(" · "), color = Muted, fontSize = 12.sp)
                            }
                            IconButton(onClick = { deleting = v }) { Icon(Icons.Default.Delete, contentDescription = "Delete violation") }
                        }
                        Text(v.basis, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp))
                        DeadlineChip(v.solDeadline)
                        Text(v.solRule, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            item {
                Text(
                    "Deadlines are estimates (FCRA: 2 years from discovery, 5 at most; FDCPA and TILA/FCBA: 1 year). " +
                        "Tolling, arbitration clauses and state law can change them. Confirm with an attorney. " +
                        "Reputation Tenability is not a law firm.",
                    color = Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 12.dp)
                )
            }
        }
    }

    if (adding) AddViolationDialog(state.caseDefendant, state.exhibits, onDismiss = { adding = false }) { date, disc, def, stat, basis, sol, ex ->
        vm.addViolation(date, disc, def, stat, basis, sol, ex) { adding = false }
    }
    deleting?.let { v ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete this violation?") },
            text = { Text("${v.statute} · ${v.violationDate}. It's removed from the website too.") },
            confirmButton = { TextButton(onClick = { vm.deleteViolation(v.id); deleting = null }) { Text("Delete", color = Bad) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun DeadlineChip(deadline: String?) {
    if (deadline == null) {
        Text("Deadline: enter it on the website or re-log with a date", color = Muted, fontSize = 12.sp)
        return
    }
    val days = daysUntil(deadline)
    val (color, text) = when {
        days == null -> Muted to "Sue by $deadline"
        days < 0 -> Bad to "Sue by $deadline · ${-days} day(s) passed"
        days <= 90 -> Gold to "Sue by $deadline · $days day(s) left"
        else -> Good to "Sue by $deadline · $days day(s) left"
    }
    Box(Modifier.background(color.copy(alpha = 0.15f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun DateButton(label: String, value: String?, onPick: (String) -> Unit) {
    val context = LocalContext.current
    Column {
        Text(label, color = Muted, fontSize = 12.sp)
        OutlinedButton(onClick = { pickDate(context, value, onPick) }, modifier = Modifier.fillMaxWidth()) {
            Text(value ?: "Choose a date", color = if (value == null) Muted else Color.Unspecified)
        }
    }
}

@Composable
private fun AddViolationDialog(
    defendant: String, exhibits: List<Exhibit>, onDismiss: () -> Unit,
    onSave: (String, String?, String, String, String, String?, Int?) -> Unit
) {
    var date by remember { mutableStateOf(today()) }
    var discovery by remember { mutableStateOf<String?>(null) }
    var def by remember { mutableStateOf(defendant) }
    var statute by remember { mutableStateOf("") }
    var basis by remember { mutableStateOf("") }
    var sol by remember { mutableStateOf<String?>(null) }
    var exhibit by remember { mutableStateOf<Exhibit?>(null) }
    var pickExhibit by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log a violation") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DateButton("Date of violation", date) { date = it }
                DateButton("Date you discovered it (optional)", discovery) { discovery = it }
                OutlinedTextField(def, { def = it.take(255) }, label = { Text("Defendant") }, singleLine = true)
                OutlinedTextField(statute, { statute = it.take(255) }, label = { Text("Statute violated") }, placeholder = { Text("15 U.S.C. §1666(a)(3)") }, singleLine = true)
                OutlinedTextField(basis, { basis = it.take(4000) }, label = { Text("Specific factual basis") }, placeholder = { Text("What happened, when, and the document that shows it") }, minLines = 3)
                Column {
                    Text("Supporting exhibit (optional)", color = Muted, fontSize = 12.sp)
                    Box {
                        OutlinedButton(onClick = { pickExhibit = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(exhibit?.let { "${it.exhibitLabel} · ${it.fileName}" } ?: "None", maxLines = 1)
                        }
                        DropdownMenu(expanded = pickExhibit, onDismissRequest = { pickExhibit = false }) {
                            DropdownMenuItem(text = { Text("None") }, onClick = { exhibit = null; pickExhibit = false })
                            exhibits.forEach { e -> DropdownMenuItem(text = { Text("${e.exhibitLabel} · ${e.fileName}", maxLines = 1) }, onClick = { exhibit = e; pickExhibit = false }) }
                        }
                    }
                }
                DateButton("Deadline to sue (leave empty to estimate)", sol) { sol = it }
                if (sol != null) TextButton(onClick = { sol = null }) { Text("Estimate it for me instead") }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(date, discovery, def, statute, basis, sol, exhibit?.id) }) { Text("Log it") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
