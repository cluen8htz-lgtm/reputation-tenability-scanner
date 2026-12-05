package com.reputationtenability.scanner.ui

import android.Manifest
import android.app.DatePickerDialog
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.reputationtenability.scanner.data.CallEntry
import com.reputationtenability.scanner.data.PhoneCall
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/*
 * Call log — adapted from the CallRecorder CallLogScreen (list rows with an edit
 * button; edit caller name, number, date and time), but stored in the portal's
 * Call log instead of a local recordings database. RT Scanner never records audio.
 */

private val ISO = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US)
private fun isoToMillis(iso: String): Long = runCatching { ISO.parse(iso)!!.time }.getOrDefault(System.currentTimeMillis())
private fun millisToIso(ms: Long): String = ISO.format(Date(ms))

/** Same as CallLogViewModel.combineDateAndTime in the original code. */
private fun combineDateAndTime(dateMillis: Long, hourOfDay: Int, minute: Int): Long =
    Calendar.getInstance().apply {
        timeInMillis = dateMillis
        set(Calendar.HOUR_OF_DAY, hourOfDay); set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

@Composable
fun BottomTabs(current: Screen, go: (Screen) -> Unit, scan: () -> Unit) {
    NavigationBar(containerColor = Card) {
        listOf(
            Triple(Screen.Scan, "Scan", Icons.Default.Add),
            Triple(Screen.Exhibits, "Exhibits", Icons.Default.List),
            Triple(Screen.Calls, "Call log", Icons.Default.Phone),
            Triple(Screen.Workspace, "Workspace", Icons.Default.Info)
        ).forEach { (screen, label, icon) ->
            NavigationBarItem(
                selected = current == screen || (current == Screen.Document && screen == Screen.Scan),
                // The Scan tab always opens the camera (it used to do nothing on the Scan screen).
                onClick = { if (screen == Screen.Scan) scan() else if (current != screen) go(screen) },
                icon = { Icon(icon, contentDescription = label) },
                label = { Text(label) },
                colors = NavigationBarItemDefaults.colors(selectedIconColor = Ink, indicatorColor = Gold, selectedTextColor = Gold)
            )
        }
    }
}

@Composable
fun CallLogScreen(vm: ScannerViewModel, state: UiState) {
    val context = LocalContext.current
    var editing by remember { mutableStateOf<CallEntry?>(null) }
    var deleting by remember { mutableStateOf<CallEntry?>(null) }
    var recording by remember { mutableStateOf(false) }
    val askCallLog = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.loadPhoneCalls() else vm.showError("Without call-history access you can still add calls by hand.")
    }
    val fmt = remember { SimpleDateFormat("EEE, MMM d, yyyy  h:mm a", Locale.getDefault()) }
    if (recording) {
        RecorderPanel(vm, state, onClose = { recording = false })
        ShareAndPrintEffects(vm, state, context)
        return
    }

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Eyebrow("Collection calls")
        Text("Call log", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("Nothing is recorded unless you use Record a call. Entries appear on the website's Call log too.", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { recording = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
        ) { Icon(Icons.Default.Phone, contentDescription = null); Spacer(Modifier.width(6.dp)); Text("Record a call") }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { editing = newEntry() }, shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Default.Add, contentDescription = null); Spacer(Modifier.width(6.dp)); Text("Add call")
            }
            OutlinedButton(onClick = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED) vm.loadPhoneCalls()
                else askCallLog.launch(Manifest.permission.READ_CALL_LOG)
            }, shape = RoundedCornerShape(12.dp)) { Text("From phone history") }
        }
        Spacer(Modifier.height(12.dp))
        if (state.calls.isEmpty() && !state.busy) {
            Text("No calls logged yet. Log every collection call: who called, when, and what they said.", color = Muted)
        }
        LazyColumn {
            items(state.calls, key = { it.id }) { rec ->
                Row(
                    Modifier.fillMaxWidth().clickable { editing = rec }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(rec.collectorName, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text(fmt.format(Date(isoToMillis(rec.calledAt))), fontSize = 13.sp)
                        Text(listOfNotNull(rec.direction, rec.phoneNumber).joinToString(" · "), color = Muted, fontSize = 12.sp)
                        Text(rec.summary, color = Muted, fontSize = 12.sp, maxLines = 2)
                    }
                    IconButton(onClick = { editing = rec }) { Icon(Icons.Default.Edit, contentDescription = "Edit name, date, time") }
                    IconButton(onClick = { deleting = rec }) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
                }
                HorizontalDivider(color = Line)
            }
        }
    }


    state.phoneCalls?.let { list ->
        PhoneHistoryDialog(list, onPick = { call ->
            vm.closePhoneCalls()
            editing = newEntry().copy(
                collectorName = call.cachedName ?: call.number ?: "",
                phoneNumber = call.number,
                calledAt = millisToIso(call.timeMillis),
                direction = if (call.outgoing) "outgoing" else "incoming"
            )
        }, onDismiss = vm::closePhoneCalls)
    }

    editing?.let { rec ->
        EditCallDialog(rec, onDismiss = { editing = null }, onSave = { vm.saveCall(it) { editing = null } })
    }

    deleting?.let { rec ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete this call?") },
            text = { Text("${rec.collectorName} — it will also be removed from the website.") },
            confirmButton = { TextButton(onClick = { vm.deleteCall(rec.id); deleting = null }) { Text("Delete", color = Bad) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
}

private fun newEntry() = CallEntry(0, "", null, millisToIso(System.currentTimeMillis()), "incoming", "", null)

@Composable
private fun PhoneHistoryDialog(calls: List<PhoneCall>, onPick: (PhoneCall) -> Unit, onDismiss: () -> Unit) {
    val fmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pick a call") },
        text = {
            if (calls.isEmpty()) Text("No recent calls found.")
            else LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(calls) { c ->
                    Column(Modifier.fillMaxWidth().clickable { onPick(c) }.padding(vertical = 10.dp)) {
                        Text(c.cachedName ?: c.number ?: "Private number", fontWeight = FontWeight.SemiBold)
                        Text("${if (c.outgoing) "Outgoing" else "Incoming"} · ${fmt.format(Date(c.timeMillis))} · ${c.durationSec / 60}m ${c.durationSec % 60}s", color = Muted, fontSize = 12.sp)
                    }
                    HorizontalDivider(color = Line)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun EditCallDialog(rec: CallEntry, onDismiss: () -> Unit, onSave: (CallEntry) -> Unit) {
    val context = LocalContext.current
    val start = remember { isoToMillis(rec.calledAt) }
    val cal = remember { Calendar.getInstance().apply { timeInMillis = start } }
    var name by remember { mutableStateOf(rec.collectorName) }
    var number by remember { mutableStateOf(rec.phoneNumber ?: "") }
    var dateMillis by remember { mutableLongStateOf(start) }
    var hour by remember { mutableIntStateOf(cal.get(Calendar.HOUR_OF_DAY)) }
    var minute by remember { mutableIntStateOf(cal.get(Calendar.MINUTE)) }
    var direction by remember { mutableStateOf(rec.direction) }
    var summary by remember { mutableStateOf(rec.summary) }
    var notes by remember { mutableStateOf(rec.notes ?: "") }
    var consent by remember { mutableStateOf(rec.id != 0) }
    var showTime by remember { mutableStateOf(false) }
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }
    val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (rec.id == 0) "Log a call" else "Edit call log") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it }, label = { Text("Caller / collector name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(number, { number = it }, label = { Text("Phone number (optional)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Date", Modifier.weight(1f))
                    TextButton(onClick = {
                        val c = Calendar.getInstance().apply { timeInMillis = dateMillis }
                        DatePickerDialog(context, { _, y, m, d ->
                            dateMillis = Calendar.getInstance().apply { timeInMillis = dateMillis; set(y, m, d) }.timeInMillis
                        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
                    }) { Text(dateFmt.format(Date(dateMillis))) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Time", Modifier.weight(1f))
                    TextButton(onClick = { showTime = true }) { Text(timeFmt.format(Date(combineDateAndTime(dateMillis, hour, minute)))) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(direction == "incoming", { direction = "incoming" }, label = { Text("Incoming") })
                    FilterChip(direction == "outgoing", { direction = "outgoing" }, label = { Text("Outgoing") })
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(summary, { summary = it }, label = { Text("What was said") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes (optional)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                if (rec.id == 0) {
                    Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(top = 8.dp)) {
                        Checkbox(consent, { consent = it })
                        Text("I understand this app does not record audio, and I will not record or share a call unless consent and applicable law permit it.",
                            fontSize = 12.sp, color = Muted, modifier = Modifier.padding(top = 12.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = consent, onClick = {
                onSave(rec.copy(
                    collectorName = name, phoneNumber = number, direction = direction, summary = summary, notes = notes,
                    calledAt = millisToIso(combineDateAndTime(dateMillis, hour, minute))
                ))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (showTime) TimeDialog(hour, minute, onConfirm = { h, m -> hour = h; minute = m; showTime = false }, onDismiss = { showTime = false })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(initialHour: Int, initialMinute: Int, onConfirm: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initialHour = initialHour, initialMinute = initialMinute)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onConfirm(state.hour, state.minute) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        text = { TimePicker(state = state) }
    )
}
