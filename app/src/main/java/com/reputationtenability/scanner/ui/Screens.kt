package com.reputationtenability.scanner.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Color
import androidx.browser.customtabs.CustomTabsIntent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reputationtenability.scanner.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AppRoot(vm: ScannerViewModel, state: UiState) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.systemBarsPadding().imePadding()) {
            if (state.screen == Screen.Login) {
                LoginScreen(vm, state)
            } else if (state.screen == Screen.Camera || state.screen == Screen.Document) {
                // Full-screen tools: no portal header.
                if (state.screen == Screen.Camera) {
                    // The camera stays dark, so its plain text is light.
                    CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Color(0xFFF4F4F5)) { CameraScreen(vm, state) }
                } else DocumentScreen(vm, state)
            } else {
                // The website portal's phone layout: cream header with the badge and a menu that slides in from the right.
                val drawer = rememberDrawerState(DrawerValue.Closed)
                val scope = rememberCoroutineScope()
                BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    ModalNavigationDrawer(
                        drawerState = drawer, gesturesEnabled = drawer.isOpen, scrimColor = Color.Black.copy(alpha = 0.7f),
                        drawerContent = {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                PortalMenu(vm, state) { scope.launch { drawer.close() } }
                            }
                        }
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Column(Modifier.fillMaxSize().background(Paper)) {
                                PortalHeader { scope.launch { drawer.open() } }
                                Box(Modifier.weight(1f)) {
                                    when (state.screen) {
                                        Screen.Scan -> ScanScreen(vm, state)
                                        Screen.Exhibits -> ExhibitsScreen(vm, state)
                                        Screen.Calls -> CallLogScreen(vm, state)
                                        Screen.CollectorMail -> CollectorMailScreen(vm, state)
                                        Screen.Workspace -> WorkspaceScreen(vm, state)
                                        else -> Unit
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (state.busy) BusyOverlay(state.busyLabel)
            state.error?.let { msg ->
                AlertDialog(
                    onDismissRequest = vm::dismissError,
                    confirmButton = { TextButton(onClick = vm::dismissError) { Text("OK") } },
                    title = { Text("Something needs attention") },
                    text = { Text(msg) }
                )
            }
            state.notice?.let { msg ->
                AlertDialog(
                    onDismissRequest = vm::dismissNotice,
                    confirmButton = { TextButton(onClick = vm::dismissNotice) { Text("OK") } },
                    text = { Text(msg) }
                )
            }
        }
    }
}

/** The page label: the website's white pill (.page-title .overline). */
@Composable
internal fun Eyebrow(text: String) =
    Text(
        text.uppercase(), color = Ink, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.3.sp, maxLines = 2,
        modifier = Modifier.padding(bottom = 12.dp)
            .background(Color.White, RoundedCornerShape(50))
            .border(1.dp, Gold.copy(alpha = 0.35f), RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 6.dp)
    )

@Composable
private fun BusyOverlay(label: String) {
    Box(Modifier.fillMaxSize().background(Ink.copy(alpha = 0.75f)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = Gold)
            Spacer(Modifier.height(16.dp))
            Text(label, color = Color.White)
        }
    }
}

@Composable
fun LoginScreen(vm: ScannerViewModel, state: UiState) {
    if (state.twoFactorChallenge != null) return TwoFactorScreen(vm, state)
    var identifier by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Eyebrow("Reputation Tenability")
        Spacer(Modifier.height(12.dp))
        Text("Scan statements straight into your file.", fontSize = 30.sp, fontWeight = FontWeight.Bold, lineHeight = 36.sp)
        Spacer(Modifier.height(8.dp))
        Text("Sign in with Google, or with the same username or email and password you use on the website.", color = Muted)
        Spacer(Modifier.height(28.dp))
        val context = LocalContext.current
        OutlinedButton(
            onClick = { CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, Uri.parse(vm.beginGoogleSignIn())) },
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Muted)
        ) {
            Text("G", fontWeight = FontWeight.Black, fontSize = 18.sp, color = Color(0xFF4285F4))
            Spacer(Modifier.width(10.dp))
            Text("Continue with Google", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(18.dp))
        Text("or use your username", color = Muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = identifier, onValueChange = { identifier = it }, label = { Text("Username or email") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = password, onValueChange = { password = it }, label = { Text("Password") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = { vm.login(identifier, password) }, enabled = !state.busy,
            modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(12.dp)
        ) { Text("Sign in", fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(16.dp))
        Text(
            "No account yet? Continue with Google to create one, or sign up on the website.",
            color = Muted, fontSize = 12.sp
        )
    }
}

/** Second sign-in step for accounts with two-factor on. */
@Composable
fun TwoFactorScreen(vm: ScannerViewModel, state: UiState) {
    var code by rememberSaveable { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Eyebrow("Two-factor sign-in")
        Spacer(Modifier.height(12.dp))
        Text("Enter your sign-in code.", fontSize = 30.sp, fontWeight = FontWeight.Bold, lineHeight = 36.sp)
        Spacer(Modifier.height(8.dp))
        Text("Open your authenticator app and enter the 6-digit code for Reputation Tenability. Lost your phone? Enter one of your recovery codes instead.", color = Muted)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = code, onValueChange = { code = it.take(20) }, label = { Text("Code") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii)
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = { vm.submitTwoFactor(code) }, enabled = !state.busy,
            modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(12.dp)
        ) { Text("Verify and sign in", fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = { vm.cancelTwoFactor() }, enabled = !state.busy, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Back to sign in")
        }
    }
}

@Composable
fun ScanScreen(vm: ScannerViewModel, state: UiState) {
    val startScan = rememberDocScanner(vm)
    val importFiles = rememberImporter(vm)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Row(Modifier.heroCard(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("Scanner")
                PageTitle("Hi${state.userName?.let { ", $it" } ?: ""}")
                Text("Version ${BuildConfig.VERSION_NAME}", color = Muted, fontSize = 12.sp)
            }
            TextButton(onClick = { vm.go(Screen.Exhibits) }) { Text("My exhibits") }
        }
        Spacer(Modifier.height(16.dp))

        state.receipt?.let { r ->
            Surface(shape = RoundedCornerShape(14.dp), color = Good.copy(alpha = 0.12f), border = BorderStroke(1.dp, Good)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Filed as ${r.exhibitLabel}", color = Good, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(r.message)
                    if (r.analysisQueued) Text("The statement is being read now; results appear in your portal.", color = Muted, fontSize = 13.sp)
                    TextButton(onClick = vm::dismissReceipt) { Text("Scan another") }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        if (state.pages.isNotEmpty()) {
            OutlinedButton(onClick = { vm.go(Screen.Document) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Text("Open ${state.docTitle} (${state.pages.size} page${if (state.pages.size == 1) "" else "s"})", maxLines = 1)
            }
            Spacer(Modifier.height(16.dp))
        }

        // Step 1: choose Single or Multiple, then the camera opens.
        Text("What are you scanning?", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ScanChoice("Single scan", "One page. Scan, check it, save as PDF.", "1", !state.busy, Modifier.weight(1f)) { vm.startScan(ScanMode.SINGLE) }
            ScanChoice("Multiple scan", "Up to 20 pages combined into one PDF.", "1-20", !state.busy, Modifier.weight(1f)) { vm.startScan(ScanMode.MULTIPLE) }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = { importFiles(false) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
            androidx.compose.material3.Icon(RtIcons.Photos, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Convert photos or a PDF already on your phone")
        }
        Spacer(Modifier.height(18.dp))

        // Scan style used by the camera
        Text("Scan style", color = Muted, fontSize = 12.sp)
        PresetTabs(state.preset, vm::setPreset)
        Text(state.preset.blurb, color = Muted, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp))
        run {
            TextButton(onClick = { startScan(false) }, enabled = !state.busy, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Use Google's scanner instead", color = Muted, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            "Tip: lay the page flat on a dark surface with even light. The scanner finds the edges, flattens the page, and lets you retake or crop before you finish.",
            color = Muted, fontSize = 12.sp
        )

        Spacer(Modifier.height(28.dp))
        Text(
            "Scans stay on your phone until you share them or file them to your private Reputation Tenability workspace. Text is read on the phone. Education and record organization, not legal advice.",
            color = Muted, fontSize = 12.sp
        )
        TextButton(onClick = vm::logout) { Text("Sign out") }
        Text("RT Scanner version ${BuildConfig.VERSION_NAME}", color = Muted, fontSize = 11.sp)
        Text("© 2026 Reputation Tenability. All rights reserved. Proprietary software.", color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun ScanChoice(title: String, blurb: String, badge: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(16.dp), color = Card,
        border = BorderStroke(2.dp, Gold), modifier = modifier.height(150.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = Gold, modifier = Modifier.size(40.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Icon(RtIcons.Camera, contentDescription = null, tint = Ink, modifier = Modifier.size(22.dp))
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(badge, color = Gold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            Spacer(Modifier.height(10.dp))
            Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(blurb, color = Muted, fontSize = 12.sp, lineHeight = 15.sp)
        }
    }
}

