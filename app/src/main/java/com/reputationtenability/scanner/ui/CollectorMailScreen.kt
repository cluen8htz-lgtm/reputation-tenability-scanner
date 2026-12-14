package com.reputationtenability.scanner.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reputationtenability.scanner.data.ImapPreset
import com.reputationtenability.scanner.data.MailAccount
import com.reputationtenability.scanner.data.MailDetail
import com.reputationtenability.scanner.data.MailMessage
import java.io.File

private val STATUS_LABEL = mapOf("possible_issue" to "Possible issue", "review" to "Needs review")

/** Copies a picked email into the cache so it can be uploaded untouched. */
private fun copyEml(context: Context, uri: Uri): Pair<File, String>? = runCatching {
    val resolver = context.contentResolver
    val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "email.eml"
    val out = File(context.cacheDir, "mail-${System.currentTimeMillis()}-${name.replace(Regex("[^\\w.-]"), "_")}")
    resolver.openInputStream(uri)!!.use { input -> out.outputStream().use { input.copyTo(it) } }
    out to name
}.getOrNull()

/**
 * Collector Mail: the same saved emails and findings as the website's Collector emails page. Add an .eml, connect a
 * Titan / Yahoo / other IMAP mailbox, open an email to see what it may break. Case facts (opt-out date, dispute date…)
 * are edited on the website. Screening is for attorney review, never legal advice.
 */
@Composable
fun CollectorMailScreen(vm: ScannerViewModel, state: UiState) {
    val context = LocalContext.current
    val mail = state.mail
    var connecting by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val picked = copyEml(context, uri)
            if (picked == null) vm.showError("Couldn't read that file.") else vm.uploadEml(picked.first, picked.second)
        }
    }

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(Modifier.heroCard()) {
            Column(Modifier.weight(1f)) {
                Eyebrow("Collector emails")
                PageTitle("Keep every email, see what it breaks")
            }
        }
        Text(
            "Each collection email is saved untouched with a fingerprint, then checked against the FDCPA, Regulation F and Florida law. " +
                "These are flags for an attorney, not legal advice. We never send, delete or change your mail.",
            color = Muted, fontSize = 12.sp
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = { picker.launch(arrayOf("*/*")) }, shape = RoundedCornerShape(12.dp), colors = rtPrimary(), modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Add, contentDescription = null); Text("  Add an .eml")
            }
            OutlinedButton(onClick = { connecting = true }, enabled = mail != null, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) { Text("Connect Titan / IMAP") }
        }
        Spacer(Modifier.height(10.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
            if (mail == null) item { Text("Loading…", color = Muted) }
            else {
                items(mail.accounts, key = { "a${it.id}" }) { a -> AccountCard(a, vm) }
                if (mail.messages.isEmpty()) item { Text("No collector emails yet. Add an .eml, or connect a mailbox.", color = Muted) }
                items(mail.messages, key = { "m${it.id}" }) { m -> MessageCard(m) { vm.openMailMessage(m.id) } }
                item {
                    Text(
                        "To set your facts (opt-out, dispute and attorney dates), connect Gmail or Outlook, or download the evidence packet, use the website's Collector emails page.",
                        color = Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            }
        }
    }

    if (connecting && mail != null) ImapDialog(mail.imapPresets, onDismiss = { connecting = false }) { host, port, user, pass ->
        vm.connectImap(host, port, user, pass) { connecting = false }
    }
    state.mailDetail?.let { d -> DetailDialog(d, onClose = vm::closeMailMessage) }
}

@Composable
private fun AccountCard(a: MailAccount, vm: ScannerViewModel) {
    var confirm by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Line), color = Card) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(a.address, fontWeight = FontWeight.SemiBold)
            Text(
                (if (a.provider == "imap") "IMAP" else a.provider.replaceFirstChar { it.uppercase() }) + " · " +
                    when (a.status) { "active" -> "last checked ${a.lastSyncAt ?: "never"}"; "needs_reconnect" -> "sign-in expired, reconnect on the website"; else -> "paused" } +
                    (a.lastError?.let { " · $it" } ?: ""),
                color = if (a.status == "active") Muted else Bad, fontSize = 12.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.syncMail(a.id) }) { Text("Check now") }
                TextButton(onClick = { confirm = true }) { Text("Disconnect", color = Bad) }
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Disconnect this mailbox?") },
        text = { Text("${a.address}. Emails already saved stay in your evidence.") },
        confirmButton = { TextButton(onClick = { vm.disconnectMail(a.id); confirm = false }) { Text("Disconnect", color = Bad) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } }
    )
}

@Composable
private fun MessageCard(m: MailMessage, onOpen: () -> Unit) {
    val accent = if (m.possibleIssues > 0) Bad else Muted
    Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)), color = Card, modifier = Modifier.clickable(onClick = onOpen)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(m.subject.ifBlank { "(no subject)" }, fontWeight = FontWeight.SemiBold, maxLines = 2)
            Text("${m.fromAddress.ifBlank { "unknown sender" }} · ${m.sentAt?.take(10) ?: "date unknown"}", color = Muted, fontSize = 12.sp)
            Text(
                (if (m.possibleIssues > 0) "${m.possibleIssues} possible issue(s)" else "No possible issues") +
                    (if (m.reviewItems > 0) " · ${m.reviewItems} to review" else "") + (if (!m.screened) " · not screened yet" else ""),
                color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun DetailDialog(d: MailDetail, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(d.message.subject.ifBlank { "(no subject)" }, maxLines = 2) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${d.message.fromAddress} · ${d.message.sentAt?.take(16)?.replace('T', ' ') ?: "date unknown"}", color = Muted, fontSize = 12.sp)
                if (d.findings.isEmpty()) Text("No possible issues or review items found by the rules we check. That does not mean the email is lawful.", color = Good, fontSize = 13.sp)
                d.findings.forEach { f ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${f.title} · ${STATUS_LABEL[f.status] ?: f.status} · ${f.confidence} confidence", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = if (f.status == "possible_issue") Bad else Muted)
                        Text(f.explanation, fontSize = 13.sp)
                        f.evidence.forEach { Text("“$it”", color = Muted, fontSize = 12.sp) }
                        Text(f.citations.joinToString(" · "), color = Muted, fontSize = 11.sp)
                        f.suitDeadline?.let { Text("Estimated deadline to sue: $it. Confirm with an attorney.", color = Muted, fontSize = 11.sp) }
                    }
                }
                Text("Fingerprint (SHA-256): ${d.sha256}", fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = Muted)
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } }
    )
}

@Composable
private fun ImapDialog(presets: List<ImapPreset>, onDismiss: () -> Unit, onConnect: (String, Int, String, String) -> Unit) {
    val titan = presets.firstOrNull { it.key == "titan" } ?: presets.firstOrNull()
    var preset by remember { mutableStateOf(titan) }
    var menu by remember { mutableStateOf(false) }
    var host by remember { mutableStateOf(titan?.host ?: "") }
    var port by remember { mutableStateOf((titan?.port ?: 993).toString()) }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Connect Titan, Yahoo or other email") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column {
                    OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) { Text(preset?.label ?: "Choose provider") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        presets.forEach { p -> DropdownMenuItem(text = { Text(p.label) }, onClick = { preset = p; host = p.host; port = p.port.toString(); menu = false }) }
                    }
                }
                preset?.let { Text(it.note, color = Muted, fontSize = 12.sp) }
                OutlinedTextField(host, { host = it.trim() }, label = { Text("Server") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(port, { port = it.filter(Char::isDigit).take(5) }, label = { Text("Port") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(user, { user = it.trim() }, label = { Text("Full email address") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(pass, { pass = it }, label = { Text("Password or app password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                Text("The password is encrypted on our server and used only to read your mail over a secure connection.", color = Muted, fontSize = 11.sp)
            }
        },
        confirmButton = {
            TextButton(enabled = host.isNotBlank() && user.isNotBlank() && pass.isNotEmpty() && port.isNotBlank(), onClick = { onConnect(host, port.toIntOrNull() ?: 993, user, pass) }) { Text("Connect") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
