package com.reputationtenability.scanner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reputationtenability.scanner.data.WorkspaceSection

private val GROUP_ORDER = listOf("Workspace", "Setup", "Rules", "Stages", "References")

private fun matches(text: String, q: String): Int {
    if (q.isEmpty()) return 0
    var n = 0
    var i = text.indexOf(q, ignoreCase = true)
    while (i >= 0) { n++; i = text.indexOf(q, i + q.length, ignoreCase = true) }
    return n
}

private fun highlight(text: String, q: String): AnnotatedString = buildAnnotatedString {
    if (q.isEmpty()) { append(text); return@buildAnnotatedString }
    var start = 0
    var i = text.indexOf(q, ignoreCase = true)
    while (i >= 0) {
        append(text.substring(start, i))
        withStyle(SpanStyle(background = Gold.copy(alpha = 0.45f), fontWeight = FontWeight.Bold)) { append(text.substring(i, i + q.length)) }
        start = i + q.length
        i = text.indexOf(q, start, ignoreCase = true)
    }
    append(text.substring(start))
}

/** The ICM workspace document (The Litigation Counsel v1.5), split into its files: search and read. */
@Composable
fun WorkspaceScreen(vm: ScannerViewModel, state: UiState) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    val doc = state.workspace
    val q = query.trim()

    if (doc == null) {
        Column(Modifier.fillMaxSize().padding(20.dp)) {
            Column(Modifier.heroCard()) {
                Eyebrow("Workspace")
                PageTitle("The Litigation Counsel")
            }
            Spacer(Modifier.height(12.dp))
            if (!state.busy) OutlinedButton(onClick = vm::loadWorkspace) { Text("Load the workspace") }
        }
        ShareAndPrintEffects(vm, state, context)
        return
    }

    doc.sections.firstOrNull { it.id == openId }?.let { section ->
        SectionReader(section, q) { openId = null }
        return
    }

    val hits = remember(doc, q) { doc.sections.associate { it.id to matches(it.title + "\n" + it.text, q) } }
    val visible = doc.sections.filter { q.isEmpty() || (hits[it.id] ?: 0) > 0 }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Spacer(Modifier.height(20.dp))
            Column(Modifier.heroCard()) {
                Eyebrow("Workspace · build ${doc.build}")
                PageTitle("The Litigation Counsel")
                Text("The full ${doc.pages}-page document (compiled ${doc.compiled}) in ${doc.sections.size} files. Educational material, not legal advice.", color = Muted, fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 10.dp))
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = vm::shareWorkspacePdf, border = BorderStroke(1.5.dp, Ink)) { Text("Open the original PDF", color = Ink, fontWeight = FontWeight.ExtraBold) }
            doc.knownGaps.forEach { gap ->
                Text(gap, color = Bad, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp).background(Bad.copy(alpha = 0.1f), RoundedCornerShape(8.dp)).padding(10.dp))
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                query, { query = it.take(80) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = "Clear search") } },
                placeholder = { Text("Search: DOFD, §1681i, Doctrine 3…") }
            )
            if (q.isNotEmpty()) {
                val total = visible.sumOf { hits[it.id] ?: 0 }
                Text(if (visible.isEmpty()) "No matches" else "$total matches in ${visible.size} files", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        GROUP_ORDER.forEach { group ->
            val rows = visible.filter { it.group == group }
            if (rows.isNotEmpty()) {
                item(key = "g-$group") { Text(group.uppercase(), color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp)) }
                items(rows, key = { it.id }) { s ->
                    Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Line), color = Card, modifier = Modifier.fillMaxWidth().clickable { openId = s.id }) {
                        Column(Modifier.padding(14.dp)) {
                            Text(s.title, fontWeight = FontWeight.SemiBold)
                            Text(listOfNotNull(s.path, s.module?.let { "feeds $it" }, if (q.isNotEmpty()) "${hits[s.id]} matches" else null).joinToString(" · "), color = Muted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
    ShareAndPrintEffects(vm, state, context)
}

@Composable
private fun SectionReader(section: WorkspaceSection, q: String, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val paragraphs = remember(section.id) { section.text.split("\n\n") }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                Column(Modifier.weight(1f)) {
                    Eyebrow(section.path)
                    Text(section.title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Back to the file list") }
            }
            section.module?.let { Text("Feeds the $it module", color = Muted, fontSize = 12.sp) }
        }
        items(paragraphs) { p -> Text(highlight(p, q), fontSize = 14.sp, lineHeight = 21.sp) }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
