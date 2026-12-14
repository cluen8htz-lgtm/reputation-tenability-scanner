package com.reputationtenability.scanner.ui

import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reputationtenability.scanner.BuildConfig
import com.reputationtenability.scanner.R

// The website portal's shell on a phone (src/components/AuthLayout.tsx, mobile view): a cream header with the gold
// badge and a menu button, and a menu that slides in with the portal label, who is signed in, the pages and Sign out.

/** Line icons drawn like the website's (Lucide, 24 × 24, rounded strokes). */
object PortalIcons {
    private fun line(name: String, vararg paths: String): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        paths.forEach { p ->
            b.addPath(
                pathData = addPathNodes(p), fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round
            )
        }
        return b.build()
    }
    private fun circle(cx: Float, cy: Float, r: Float) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

    val Menu = line("menu", "M4 6h16", "M4 12h16", "M4 18h16")
    val Close = line("x", "M18 6 6 18", "M6 6l12 12")
    val LogOut = line("log_out", "M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4", "M16 17l5-5-5-5", "M21 12H9")
    val ClipboardList = line(
        "clipboard_list", "M9 2h6a1 1 0 0 1 1 1v2a1 1 0 0 1-1 1H9a1 1 0 0 1-1-1V3a1 1 0 0 1 1-1z",
        "M16 4h2a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h2", "M12 11h4", "M12 16h4", "M8 11h.01", "M8 16h.01"
    )
    val UserRound = line("user_round", circle(12f, 8f, 5f), "M20 21a8 8 0 0 0-16 0")
    val FileText = line("file_text", "M14.5 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7.5L14.5 2z", "M14 2v6h6", "M16 13H8", "M16 17H8", "M10 9H8")
    val TriangleAlert = line("triangle_alert", "M21.73 18l-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3z", "M12 9v4", "M12 17h.01")
    val FileSearch = line(
        "file_search", "M14 2v4a2 2 0 0 0 2 2h4", "M4.27 21.73A2 2 0 0 0 6 22h12a2 2 0 0 0 2-2V7l-5-5H6a2 2 0 0 0-2 2v3",
        circle(5f, 14f, 3f), "M7.1 16.1 9 18"
    )
    val Gavel = line("gavel", "M14.5 12.5l-8 8a2.12 2.12 0 1 1-3-3l8-8", "M16 16l6-6", "M8 8l6-6", "M9 7l8 8", "M21 11l-8-8")
    val Scale = line(
        "scale", "M16 16l3-8 3 8c-.87.65-1.92 1-3 1s-2.13-.35-3-1z", "M2 16l3-8 3 8c-.87.65-1.92 1-3 1s-2.13-.35-3-1z",
        "M7 21h10", "M12 3v18", "M3 7h2c2 0 5-1 7-2 2 1 5 2 7 2h2"
    )
    val Bot = line("bot", "M5 8h14a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2z", "M12 8V4H8", "M2 14h2", "M20 14h2", "M15 13v2", "M9 13v2")
    val FilePen = line(
        "file_pen", "M12 22h6a2 2 0 0 0 2-2V7l-5-5H6a2 2 0 0 0-2 2v10", "M14 2v4a2 2 0 0 0 2 2h4", "M10.4 12.6a2 2 0 1 1 3 3L8 21l-4 1 1-4z"
    )
    val ShieldCheck = line(
        "shield_check",
        "M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z",
        "M9 12l2 2 4-4"
    )
    val PhoneCall = line(
        "phone_call",
        "M22 16.92v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6 19.79 19.79 0 0 1-3.07-8.67A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72 12.84 12.84 0 0 0 .7 2.81 2 2 0 0 1-.45 2.11L8.09 9.91a16 16 0 0 0 6 6l1.27-1.27a2 2 0 0 1 2.11-.45 12.84 12.84 0 0 0 2.81.7A2 2 0 0 1 22 16.92z",
        "M14.05 2a9 9 0 0 1 8 7.94", "M14.05 6A5 5 0 0 1 18 10"
    )
    val Library = line("library", "M16 6l4 14", "M12 6v14", "M8 8v12", "M4 4v16")
    val Landmark = line("landmark", "M3 22h18", "M6 18v-7", "M10 18v-7", "M14 18v-7", "M18 18v-7", "M12 2l8 5H4z")
    val BookOpen = line("book_open", "M2 3h6a4 4 0 0 1 4 4v14a3 3 0 0 0-3-3H2z", "M22 3h-6a4 4 0 0 0-4 4v14a3 3 0 0 1 3-3h7z")
    val Video = line(
        "video", "M16 13l5.22 3.48a.5.5 0 0 0 .78-.42V7.87a.5.5 0 0 0-.75-.43L16 10.5",
        "M4 6h10a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2z"
    )
    val KeyRound = line(
        "key_round",
        "M2.59 17.41A2 2 0 0 0 2 18.83V21a1 1 0 0 0 1 1h3a1 1 0 0 0 1-1v-1a1 1 0 0 1 1-1h1a1 1 0 0 0 1-1v-1a1 1 0 0 1 1-1h.17a2 2 0 0 0 1.41-.59l.82-.81a6.5 6.5 0 1 0-4-4z",
        circle(16.5f, 7.5f, 0.5f)
    )
    val Camera = line("camera", "M14.5 4h-5L7 7H4a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-3l-2.5-3z", circle(12f, 13f, 3f))
    val Globe = line("globe", circle(12f, 12f, 10f), "M12 2a14.5 14.5 0 0 0 0 20 14.5 14.5 0 0 0 0-20", "M2 12h20")
}

/** One page in the menu. [active] decides which row is highlighted. A page with [web] set opens that website path instead. */
data class PortalPage(
    val label: String, val icon: ImageVector,
    val active: (UiState) -> Boolean = { false }, val open: (ScannerViewModel) -> Unit = {}, val web: String? = null
)

private fun panelOpen(s: UiState) = s.violations != null || s.service != null || s.audit != null || s.intake != null || s.disputes != null ||
    s.caselaw != null || s.operator != null || s.output != null || s.templates != null

/** The pages, in the website's back-office order (OFFICE_NAV), limited to what the app has. */
val PORTAL_PAGES = listOf(
    PortalPage("Intake review", PortalIcons.ClipboardList, { it.screen == Screen.Exhibits && it.intake != null }, { it.go(Screen.Exhibits); it.openIntake() }),
    PortalPage("Documents", PortalIcons.FileText, { it.screen == Screen.Scan || it.screen == Screen.Document }, { it.go(Screen.Scan) }),
    PortalPage("Billing error", PortalIcons.TriangleAlert, { it.screen == Screen.Exhibits && (!panelOpen(it) || it.violations != null || it.service != null) }, { it.showBillingError() }),
    PortalPage("Credit report audit", PortalIcons.FileSearch, { it.screen == Screen.Exhibits && it.audit != null }, { it.go(Screen.Exhibits); it.openAudit() }),
    PortalPage("Dispute Center", PortalIcons.Gavel, { it.screen == Screen.Exhibits && it.disputes != null }, { it.go(Screen.Exhibits); it.openDisputes() }),
    PortalPage("Case-law bank", PortalIcons.Scale, { it.screen == Screen.Exhibits && it.caselaw != null }, { it.go(Screen.Exhibits); it.openCaselaw() }),
    PortalPage("The Operator", PortalIcons.Bot, { it.screen == Screen.Exhibits && it.operator != null && it.output == null && it.templates == null }, { it.go(Screen.Exhibits); it.openOperator() }),
    PortalPage("Template revision", PortalIcons.FilePen, { it.screen == Screen.Exhibits && it.templates != null }, { it.go(Screen.Exhibits); it.openTemplates() }),
    PortalPage("Output contract", PortalIcons.ShieldCheck, { it.screen == Screen.Exhibits && it.output != null && it.templates == null }, { it.go(Screen.Exhibits); it.openOutput() }),
    PortalPage("Call log", PortalIcons.PhoneCall, { it.screen == Screen.Calls }, { it.go(Screen.Calls) }),
    PortalPage("Collector emails", PortalIcons.FileSearch, { it.screen == Screen.CollectorMail }, { it.go(Screen.CollectorMail) }),
    PortalPage("Litigation Counsel workspace", PortalIcons.Library, { it.screen == Screen.Workspace }, { it.go(Screen.Workspace) }),
)

/**
 * The client portal (the website's CLIENT_NAV, same order): the pages a client fills in or uses themselves.
 * Pages the app doesn't have yet open the same page on the website. The scanner stays first: it is what the app is for.
 */
val CLIENT_PAGES = listOf(
    PortalPage("Scan documents", PortalIcons.Camera, { it.screen == Screen.Scan || it.screen == Screen.Document }, { it.go(Screen.Scan) }),
    PortalPage("Client intake", PortalIcons.UserRound, web = "/portal/intake"),
    PortalPage("My lawsuit", PortalIcons.Landmark, web = "/portal/lawsuit"),
    PortalPage("Call log", PortalIcons.PhoneCall, { it.screen == Screen.Calls }, { it.go(Screen.Calls) }),
    PortalPage("Collector emails", PortalIcons.FileSearch, { it.screen == Screen.CollectorMail }, { it.go(Screen.CollectorMail) }),
    PortalPage("Learn", PortalIcons.BookOpen, web = "/portal/learn"),
    PortalPage("Video classes", PortalIcons.Video, web = "/portal/videos"),
    PortalPage("Account", PortalIcons.KeyRound, web = "/portal/account"),
)

/** The cream bar at the top of every signed-in page: the badge on the left, the menu button on the right. */
@Composable
fun PortalHeader(onMenu: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(PaperDeep)) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(
                painterResource(R.drawable.rt_badge_gold), contentDescription = "Reputation Tenability",
                contentScale = ContentScale.Fit, modifier = Modifier.height(46.dp).width(74.dp)
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onMenu) { Icon(PortalIcons.Menu, contentDescription = "Open navigation", tint = Ink, modifier = Modifier.size(28.dp)) }
        }
        HorizontalDivider(color = Line)
    }
}

/** The slide-in menu (the website's .mobile-menu). */
@Composable
fun PortalMenu(vm: ScannerViewModel, state: UiState, onClose: () -> Unit) {
    val context = LocalContext.current
    val label = if (state.staff) "BACK OFFICE" else "CLIENT PORTAL"
    ModalDrawerSheet(drawerContainerColor = Paper, drawerShape = RoundedCornerShape(0.dp), modifier = Modifier.width(306.dp)) {
        Column(Modifier.fillMaxHeight().padding(horizontal = 22.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = Gold, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose) { Icon(PortalIcons.Close, contentDescription = "Close navigation", tint = Ink, modifier = Modifier.size(26.dp)) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(Tint).border(1.dp, Gold, CircleShape),
                    contentAlignment = Alignment.Center
                ) { Text((state.userName?.firstOrNull() ?: 'C').uppercaseChar().toString(), color = Gold, fontSize = 20.sp) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(state.userName ?: "Welcome", color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    state.userEmail?.let { Text(it, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
            HorizontalDivider(color = Line)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val openWeb = { path: String ->
                    CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, Uri.parse(BuildConfig.PORTAL_URL.trimEnd('/') + path))
                }
                (if (state.staff) PORTAL_PAGES else CLIENT_PAGES).forEach { page ->
                    MenuRow(page.label, page.icon, page.active(state)) {
                        onClose()
                        val web = page.web
                        if (web != null) openWeb(web) else page.open(vm)
                    }
                }
                if (state.staff) MenuRow("Full portal on the website", PortalIcons.Globe, false) { onClose(); openWeb("/office") }
            }
            HorizontalDivider(color = Line)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onClose(); vm.logout() }.padding(vertical = 18.dp, horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(PortalIcons.LogOut, contentDescription = null, tint = Gold, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text("Sign out", color = Gold, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun MenuRow(label: String, icon: ImageVector, active: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
            .background(if (active) GoldBright.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(3.dp).height(46.dp).background(if (active) Gold else Color.Transparent))
        Spacer(Modifier.width(11.dp))
        Icon(icon, contentDescription = null, tint = Gold, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, color = if (active) Ink else InkText, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal, fontSize = 16.sp)
    }
}

/** The tinted page-header card (the website's .page-title): use on the Row or Column holding a page's label and title. */
fun Modifier.heroCard(): Modifier = this
    .fillMaxWidth()
    .clip(RoundedCornerShape(20.dp))
    .background(Brush.verticalGradient(listOf(Color(0xFFF8F2E7), Tint)))
    .background(Brush.radialGradient(listOf(Color(0x3DD4A55C), Color.Transparent), center = Offset.Zero, radius = 700f))
    .border(1.dp, Line, RoundedCornerShape(20.dp))
    .padding(horizontal = 20.dp, vertical = 22.dp)

/** Page title type (the website's .page-title h1). */
@Composable
fun PageTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, color = Ink, fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp, modifier = modifier)
