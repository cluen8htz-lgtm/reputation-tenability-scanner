package com.reputationtenability.scanner.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.reputationtenability.scanner.data.CallEntry
import com.reputationtenability.scanner.data.Recording

private val STATUS = mapOf(
    "waiting" to "Waiting for you to merge and press 1",
    "recording" to "Recording…",
    "processing" to "Saving…",
    "ready" to "Saved",
    "failed" to "Recording failed",
    "not_recorded" to "Not recorded"
)

/**
 * "Record a call" panel: the RT recording line, your registered numbers, and your recordings.
 * Drawn in the main window (not a Dialog) so pop-ups with text boxes get keyboard focus.
 */
@Composable
fun RecorderPanel(vm: ScannerViewModel, state: UiState, onClose: () -> Unit) {
    val context = LocalContext.current
    // Reload every time you come back to the app (e.g. after hanging up), not only when the panel opens.
    LifecycleResumeEffect(Unit) {
        vm.refreshRecorder(quiet = vm.state.value.recorder != null)
        onPauseOrDispose { }
    }
    // Recordings finish on the server after the call; check back while any is in progress.
    val pending = state.recorder?.recordings?.any { it.status in setOf("waiting", "recording", "processing") || it.transcriptStatus == "pending" } == true
    LaunchedEffect(pending) {
        while (pending) { kotlinx.coroutines.delay(15_000); vm.refreshRecorder(quiet = true) }
    }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Recording?>(null) }
    var attaching by remember { mutableStateOf<Recording?>(null) }

    BackHandler { vm.stopPlaying(); onClose() }
    run {
        Column(Modifier.fillMaxSize().background(Ink).padding(20.dp).verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Eyebrow("RT Call Recorder")
                    Text("Record a call", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = { vm.stopPlaying(); onClose() }) { Icon(Icons.Default.Close, contentDescription = "Close") }
            }
            val rec = state.recorder
            if (rec == null) {
                Text(if (state.busy) "Loading…" else "Couldn't load the recorder. Close and try again.", color = Muted)
                return@Column
            }
            if (!rec.enabled || rec.lineNumber == null) {
                Spacer(Modifier.height(12.dp))
                Text("The recording line isn't switched on yet. Your notes in the Call log still work.", color = Muted)
                return@Column
            }

            // The line
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().background(Card, RoundedCornerShape(14.dp)).padding(16.dp)) {
                Text("Recording line", color = Muted, fontSize = 12.sp)
                Text(rec.lineNumber, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Gold)
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${rec.lineNumber}"))) },
                    enabled = rec.phones.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                ) { Icon(Icons.Default.Call, contentDescription = null); Spacer(Modifier.width(6.dp)); Text("Call the recording line") }
                if (rec.phones.isEmpty()) Text("Add your mobile number below first.", color = Muted, fontSize = 12.sp)
            }

            Spacer(Modifier.height(14.dp))
            Text("How it works", fontWeight = FontWeight.SemiBold)
            Step("1", "Collector calls you: answer, tap Add call, call the recording line, then tap Merge.")
            Step("2", "You call a collector: call the recording line first, then Add call to the collector and Merge.")
            Step("3", "Press 1 when asked. Everyone hears: “This call is being recorded.” The notice is in the recording.")
            Step("4", "Hang up as usual. The recording${if (rec.transcripts) " and written transcript" else ""} appear here in a minute or two.")

            // Numbers
            Spacer(Modifier.height(14.dp))
            Text("Your numbers", fontWeight = FontWeight.SemiBold)
            Text("Only calls from these numbers can use your line (up to 3).", color = Muted, fontSize = 12.sp)
            rec.phones.forEach { p ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(p.phone, Modifier.weight(1f))
                    TextButton(onClick = { vm.removeRecorderPhone(p.id) }) { Text("Remove", color = Bad) }
                }
            }
            if (rec.phones.size < 3) {
                OutlinedButton(onClick = { adding = true }, shape = RoundedCornerShape(12.dp)) { Text("Add my number") }
            }

            // Recordings
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Recordings", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(onClick = { vm.refreshRecorder() }) { Text("Refresh") }
            }
            if (rec.recordings.isEmpty()) Text("No recordings yet.", color = Muted, fontSize = 13.sp)
            rec.recordings.forEach { r ->
                RecordingRow(
                    r, state.playingId == r.id, state.calls,
                    onPlay = { if (state.playingId == r.id) vm.stopPlaying() else vm.playRecording(r.id) },
                    onShare = { vm.shareRecording(r.id, r.title ?: "Call recording") },
                    onAttach = { attaching = r },
                    onDelete = { deleting = r }
                )
                HorizontalDivider(color = Line)
            }

            Spacer(Modifier.height(16.dp))
            Text(
                "Florida, California and some other states require every person on the call to agree to recording. " +
                    "The line plays a notice so everyone is told; anyone who doesn't agree should hang up. " +
                    "Reputation Tenability is not a law firm and this is not legal advice.",
                color = Muted, fontSize = 11.sp
            )
        }
    }

    if (adding) AddPhoneDialog(
        onDismiss = { adding = false },
        onSave = { phone, agreed ->
            when {
                phone.isBlank() -> vm.showError("Type your mobile number in the box first.")
                !agreed -> vm.showError("Tick the box to confirm you understand the recording rules.")
                else -> vm.addRecorderPhone(phone) { adding = false }
            }
        }
    )

    deleting?.let { r ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete this recording?") },
            text = { Text("The audio and transcript are removed for good, here and on the website.") },
            confirmButton = { TextButton(onClick = { vm.deleteRecording(r.id); deleting = null }) { Text("Delete", color = Bad) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }

    attaching?.let { r ->
        AlertDialog(
            onDismissRequest = { attaching = null },
            title = { Text("Attach to a logged call") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    TextButton(onClick = { vm.attachRecording(r.id, null); attaching = null }) { Text("None") }
                    state.calls.forEach { c ->
                        TextButton(onClick = { vm.attachRecording(r.id, c.id); attaching = null }) {
                            Text("${c.collectorName} · ${c.calledAt.replace('T', ' ')}")
                        }
                    }
                    if (state.calls.isEmpty()) Text("Log the call first in the Call log.", color = Muted)
                }
            },
            confirmButton = { TextButton(onClick = { attaching = null }) { Text("Close") } }
        )
    }
}

@Composable
private fun Step(n: String, text: String) {
    Row(Modifier.padding(top = 6.dp)) {
        Text(n, color = Gold, fontWeight = FontWeight.Bold, modifier = Modifier.width(20.dp))
        Text(text, fontSize = 13.sp)
    }
}

@Composable
private fun RecordingRow(
    r: Recording, playing: Boolean, calls: List<CallEntry>,
    onPlay: () -> Unit, onShare: () -> Unit, onAttach: () -> Unit, onDelete: () -> Unit
) {
    var showTranscript by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(r.title ?: "Call recording", fontWeight = FontWeight.SemiBold)
                val bits = listOfNotNull(
                    STATUS[r.status] ?: r.status,
                    r.durationSec?.let { "%d:%02d".format(it / 60, it % 60) },
                    if (r.announced) "notice played" else null
                )
                Text(bits.joinToString(" · "), color = if (r.status == "ready") Good else Muted, fontSize = 12.sp)
                calls.firstOrNull { it.id == r.callLogId }?.let { Text("Call: ${it.collectorName}", color = Muted, fontSize = 12.sp) }
            }
            if (r.hasAudio) {
                IconButton(onClick = onPlay) {
                    if (playing) Text("■", fontSize = 20.sp) else Icon(Icons.Default.PlayArrow, contentDescription = "Play")
                }
                IconButton(onClick = onShare) { Icon(Icons.Default.Share, contentDescription = "Share MP3") }
            }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = onAttach) { Text(if (r.callLogId == null) "Attach to call" else "Change call") }
            when (r.transcriptStatus) {
                "ready" -> TextButton(onClick = { showTranscript = !showTranscript }) { Text(if (showTranscript) "Hide transcript" else "Transcript") }
                "pending" -> Text("Transcript coming…", color = Muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterVertically))
                "failed" -> Text("No transcript", color = Muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterVertically))
            }
        }
        if (showTranscript && r.transcript != null) {
            Text(r.transcript, fontSize = 13.sp, modifier = Modifier.background(Card, RoundedCornerShape(10.dp)).padding(10.dp))
        }
    }
}

@Composable
private fun AddPhoneDialog(onDismiss: () -> Unit, onSave: (String, Boolean) -> Unit) {
    var phone by remember { mutableStateOf("") }
    var agreed by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add my number") },
        text = {
            Column {
                OutlinedTextField(
                    value = phone, onValueChange = { phone = it.take(20) }, singleLine = true,
                    label = { Text("Mobile number") },
                    placeholder = { Text("786 555 1234") },
                    modifier = Modifier.focusRequester(focus),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Checkbox(checked = agreed, onCheckedChange = { agreed = it })
                    Text(
                        "I understand everyone on a recorded call must be told and agree (required in FL, CA and other states). " +
                            "The line plays a recording notice, and I will end the call if anyone objects.",
                        fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(phone, agreed) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
