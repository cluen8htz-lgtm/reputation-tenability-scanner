package com.reputationtenability.scanner.data

import com.reputationtenability.scanner.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

data class Category(val value: String, val label: String)
data class Exhibit(
    val id: Int,
    val exhibitLabel: String,
    val fileName: String,
    val folder: String,
    val cycle: String?,
    val analysisStatus: String,
    val complianceScore: Int?,
    // Evidence log — every exhibit is filed on arrival (no pending state)
    val filingStatus: String = "filed",
    val storedAs: String? = null,
    val docDate: String? = null,
    val parentId: Int? = null,
    val source: String? = null,
    val proves: String? = null,
    val statute: String? = null,
    val createdAt: String? = null
)
data class ExhibitList(val text: String, val defendant: String, val matter: String)

/** One row of the violation log, with its own estimated deadline to sue. */
data class LoggedViolation(
    val id: Int,
    val violationDate: String,
    val discoveryDate: String?,
    val defendant: String,
    val statute: String,
    val basis: String,
    val solDeadline: String?,
    val solRule: String,
    val exhibitId: Int?
)
data class FiledExhibit(val exhibitLabel: String, val folder: String, val message: String, val analysisQueued: Boolean)

/** Metro 2 audit (workspace SOP-FCRA-001). Fields mirror the portal's m2_tradelines table; money is whole dollars. */
data class AuditTradeline(
    val id: Int, val bureau: String, val furnisher: String, val accountRoot: String, val role: String,
    val originalCreditor: String?, val accountStatus: String?, val paymentHistory: String?, val dofd: String?,
    val currentBalance: Int?, val dateReported: String?, val balanceSince: String?, val ecoa: String?, val excerpt: String?,
    /** Staff left this account out of every letter (furnisher and bureau); it stays in the audit. */
    val leftOut: Boolean = false,
    /** Every field as the portal sent it, so an edit keeps the fields the app doesn't show. */
    val raw: JSONObject
)
data class AuditFinding(val flag: Int, val title: String, val item: String, val bureaus: List<String>, val fields: String, val defect: String, val cite: String, val verdict: String)
data class AuditVerdict(val field: String, val verdict: String, val note: String)
/** [mailLabel] names the letter's Proof of service entry; [certified] is the number printed on it (null until logged). */
data class AuditLetter(val kind: String, val to: String, val title: String, val text: String, val mailLabel: String, val certified: String?)
data class AuditCheck(val check: String, val ok: Boolean, val detail: String)
data class AuditIdentity(val bureau: String, val names: String?, val ssnLast4: String?, val dob: String?, val addresses: String?)
data class Audit(
    val tradelines: List<AuditTradeline>, val identities: List<AuditIdentity>, val findings: List<AuditFinding>,
    val verdicts: Map<Int, List<AuditVerdict>>, val letters: List<AuditLetter>, val qc: List<AuditCheck>, val defectTable: String,
    /** mailLabel → the Proof of service entry (logged another way, e.g. from a receipt) whose number prints on that letter. */
    val certifiedFrom: Map<String, String> = emptyMap(),
    /** Numbers in Proof of service no letter uses yet (e.g. read from an uploaded receipt). */
    val receipts: List<AuditReceipt> = emptyList(),
    /** mailLabel → ids of the receipts that look addressed to that letter's recipient. */
    val receiptFits: Map<String, List<Int>> = emptyMap()
)
data class AuditReceipt(val id: Int, val trackingNumber: String, val letter: String, val addressee: String)

/** Intake module (workspace questionnaire + Stage 01). Forms are drawn from the field specs the portal sends. */
data class FieldOption(val value: String, val label: String)
data class FieldSpec(val key: String, val label: String, val type: String, val options: List<FieldOption>, val hint: String?, val max: Int?)
data class SectionSpec(val id: String, val title: String, val blurb: String, val fields: List<FieldSpec>)
data class IntakeFlag(val code: String, val title: String, val detail: String, val cite: String)
data class IntakeSheet(val id: Int, val exhibitId: Int?, val title: String?, val exhibitLabel: String?, val values: JSONObject, val confirmed: Boolean, val flags: List<IntakeFlag>, val text: String)
data class TimelineRow(val date: String, val event: String, val source: String, val statute: String, val exhibit: String, val origin: String, val id: Int?)
data class IntakeRoute(val module: String, val why: String, val urgent: Boolean)
data class IntakeClock(val label: String, val date: String, val basis: String)
data class IntakeExhibit(val id: Int, val label: String, val fileName: String, val parentId: Int?)
data class Intake(
    val questionnaire: List<SectionSpec>, val sheetSections: List<SectionSpec>, val params: JSONObject, val caseParamsMd: String,
    val sheets: List<IntakeSheet>, val flagCount: Int, val exhibits: List<IntakeExhibit>, val timeline: List<TimelineRow>,
    val timelineText: String, val timelineCsv: String, val clocks: List<IntakeClock>, val routes: List<IntakeRoute>,
    val missingDocs: List<String>, val notes: List<String>, val footer: String
)

/** Dispute Center (Stage 03): bureau-first packets, furnisher escalation, violation suggestions. */
data class DisputeItem(val field: String, val reported: String, val correct: String, val why: String)
data class DisputeRound(
    val id: Int, val kind: String, val bureau: String?, val label: String, val approved: Boolean, val serviceEntryId: Int?,
    val mailedDate: String?, val deliveredDate: String?, val trackingNumber: String?, val extended: Boolean, val result: String, val resultLabel: String,
    val resultDate: String?, val noticesProduced: Boolean, val docsProduced: Boolean, val deadline: String?, val basis: String, val overdue: Boolean, val letter: String
)
data class DisputeSuggestion(val key: String, val date: String, val defendant: String, val statute: String, val basis: String)
data class DisputeCase(
    val id: Int, val furnisher: String, val furnisherAddress: String?, val accountLast4: String, val playbook: String, val playbookLabel: String,
    val items: List<DisputeItem>, val reportPulledDate: String?, val dofd: String?, val reportedBalance: Int?, val form1099: String?, val form1099Date: String?,
    val form1099Amount: Int?, val exhibitIds: List<Int>, val gateOpen: Boolean, val gateMissing: List<String>, val vague: List<String>, val next: String,
    val notes1099: List<String>, val suggestions: List<DisputeSuggestion>, val accepted: List<DisputeSuggestion>, val rounds: List<DisputeRound>
)
data class ServiceOption(val id: Int, val letter: String, val trackingNumber: String)
data class DisputeCenter(
    val disputes: List<DisputeCase>, val fields: List<String>, val playbooks: List<FieldOption>, val results: List<FieldOption>,
    val exhibits: List<IntakeExhibit>, val service: List<ServiceOption>, val consumerMissing: Boolean, val footer: String
)

/** The Operator (workspace app agent): Blueprint rule checks, per-file output contract, JSON backup. Rule-based. */
data class OpRule(val rule: Int, val title: String, val cite: String, val tone: String, val detail: String, val items: List<String>)
data class OpStep(val label: String, val done: Boolean)
data class OpFile(
    val id: Int, val exhibitLabel: String, val fileName: String, val status: String, val folder: String, val signal: String, val hook: String,
    val hintStatute: String?, val hintPrompt: String?, val injuryLikely: Boolean, val injury: String?, val injuryNote: String?, val steps: List<OpStep>, val contract: String
)
data class Operator(
    val defendant: String?, val rules: List<OpRule>, val warnings: Int, val files: List<OpFile>, val folders: List<Pair<String, Int>>,
    val listOfExhibits: String, val backupDue: Boolean, val lastBackupAt: String?, val footer: String
)
data class OperatorBackup(val fileName: String, val json: String)

/** Output contract (Section 13) and THE CHIEF's ship gate. Rule-based. */
data class OutGate(val key: String, val title: String, val ok: Boolean, val detail: String)
data class OutDoc(
    val id: Int, val title: String, val kind: String, val kindLabel: String, val body: String, val exhibitId: Int?, val violationIds: List<Int>, val precedentIds: List<Int>,
    val nextStep: String?, val nextDate: String?, val clockBasis: String?, val risk: String?, val status: String, val ready: Boolean, val shipped: Boolean,
    val gates: List<OutGate>, val text: String
)
data class OutPick(val id: Int, val label: String, val note: String?)
data class OutImport(val roundId: Int, val title: String, val deadline: String?, val basis: String, val approved: Boolean, val imported: Boolean)
data class OutputContract(
    val deliverables: List<OutDoc>, val state: String?, val exhibits: List<OutPick>, val violations: List<OutPick>, val precedents: List<OutPick>,
    val importable: List<OutImport>, val kinds: List<FieldOption>, val footer: String
)
data class OutDraft(
    val title: String, val kind: String, val body: String, val exhibitId: Int?, val violationIds: List<Int>, val precedentIds: List<Int>,
    val nextStep: String, val nextDate: String, val clockBasis: String, val risk: String, val truthAttested: Boolean
)

/** Template revision (Stage 08): six locks, accept/reject each change, logged review gate. Rule-based. */
data class TplChange(val id: String, val lock: String, val lockLabel: String, val before: String, val after: String, val note: String, val accepted: Boolean)
data class TplClock(val label: String, val date: String, val basis: String)
data class TplSelections(
    val exhibitIds: List<Int>, val priorExhibitIds: List<Int>, val filedAsId: Int?, val disputeId: Int?, val violationIds: List<Int>, val startDate: String?
)
data class TplRevision(
    val id: Int, val title: String, val kind: String, val kindLabel: String, val original: String, val selections: TplSelections,
    val changes: List<TplChange>, val need: List<String>, val warnings: List<String>, val clocks: List<TplClock>, val text: String,
    val approved: Boolean, val sent: Boolean, val status: String, val log: List<Pair<String, String>>
)
data class TplKind(val value: String, val label: String, val prior: String)
data class Templates(
    val revisions: List<TplRevision>, val state: String?, val exhibits: List<OutPick>, val violations: List<OutPick>, val disputes: List<OutPick>,
    val kinds: List<TplKind>, val footer: String
)
data class TplDraft(val title: String, val kind: String, val original: String, val selections: TplSelections)

/** Case-law bank (Stage 09): 8-part entries, append-only once reviewed, retrieval, PRECEDENT ATTACHED blocks. */
data class CaselawQuote(val text: String, val pinpoint: String, val topic: String?)
data class CaselawEntry(
    val id: Int, val caseName: String, val citation: String, val court: String, val year: Int, val judge: String?, val posture: String, val level: String,
    val circuit: String?, val state: String?, val holding: String, val statutes: List<String>, val elements: List<String>, val issue: String, val side: String,
    val winningFacts: String, val losingFacts: String, val damages: String, val quotes: List<CaselawQuote>, val reviewed: Boolean, val supersedesId: Int?,
    val supersededById: Int?, val cite: String, val current: Boolean, val missing: List<String>, val warnings: List<String>, val weightLabel: String,
    val weightNote: String, val weightOutside: Boolean, val levelLabel: String, val postureLabel: String, val statuteLabels: List<String>, val bankLine: String, val text: String
)
data class CaselawUse(val id: Int, val cite: String, val exhibitLabel: String, val because: String, val problems: List<String>, val block: String)
data class CaselawPick(val id: Int, val cite: String, val quote: String?, val weight: String)
data class CaselawRetrieval(val statute: String, val label: String, val binding: CaselawPick?, val persuasive: CaselawPick?, val defense: CaselawPick?, val gaps: List<String>)
data class CaselawStatute(val value: String, val label: String, val elements: List<String>)
data class PatternTopic(val label: String, val count: Int?)
data class PatternBank(val bank: String, val count: Int, val topics: List<PatternTopic>)
data class CaselawBank(
    val caseState: String?, val entries: List<CaselawEntry>, val uses: List<CaselawUse>, val retrieval: List<CaselawRetrieval>, val coverage: List<PatternBank>,
    val exhibits: List<IntakeExhibit>, val statutes: List<CaselawStatute>, val topics: List<FieldOption>, val postures: List<FieldOption>, val levels: List<FieldOption>,
    val circuits: List<String>, val footer: String
)

/** Collector Mail: a connected mailbox, one saved email, and one screening finding. Mirrors /api/mobile/collector-mail. */
data class MailAccount(val id: Int, val provider: String, val address: String, val status: String, val lastSyncAt: String?, val lastError: String?)
data class MailMessage(
    val id: Int, val subject: String, val fromAddress: String, val sentAt: String?, val senderType: String,
    val possibleIssues: Int, val reviewItems: Int, val screened: Boolean
)
data class ImapPreset(val key: String, val label: String, val host: String, val port: Int, val note: String)
data class MailOverview(val accounts: List<MailAccount>, val messages: List<MailMessage>, val imapPresets: List<ImapPreset>, val gmail: Boolean, val outlook: Boolean)
data class MailFinding(
    val title: String, val status: String, val confidence: String, val explanation: String, val evidence: List<String>,
    val citations: List<String>, val suitDeadline: String?
)
data class MailDetail(val message: MailMessage, val sha256: String, val capturedAt: String?, val findings: List<MailFinding>, val reasons: List<String>)
data class MailSyncResult(val captured: Int, val duplicates: Int)

/** A collection-call note in the portal's Call log (same record the website shows). Never audio. */
data class CallEntry(
    val id: Int,
    val collectorName: String,
    val phoneNumber: String?,
    val calledAt: String,      // "YYYY-MM-DDTHH:mm", the client's local time
    val direction: String,     // "incoming" | "outgoing"
    val summary: String,
    val notes: String?
)

/** A call recorded through the RT recording line (audio stays on the portal; played on demand). */
data class Recording(
    val id: Int,
    val title: String?,
    val callLogId: Int?,
    val status: String,          // waiting | recording | processing | ready | failed | not_recorded
    val durationSec: Int?,
    val announced: Boolean,
    val transcriptStatus: String, // none | pending | ready | failed
    val transcript: String?,
    val createdAt: String,
    val hasAudio: Boolean
)
data class RecorderPhone(val id: Int, val phone: String)
data class RecorderState(
    val enabled: Boolean,
    val lineNumber: String?,
    val transcripts: Boolean,
    val phones: List<RecorderPhone>,
    val recordings: List<Recording>
)

/** One file of the ICM workspace document (GET /api/workspace). */
data class WorkspaceSection(val id: String, val path: String, val group: String, val title: String, val module: String?, val text: String)
data class Workspace(val build: String, val compiled: String, val pages: Int, val knownGaps: List<String>, val sections: List<WorkspaceSection>)

/** Proof of Service (certified-mail register), GET /api/mobile/service. */
data class ServiceClock(val label: String, val deadline: String?, val basis: String)
data class ServiceEntry(
    val id: Int,
    val letter: String,
    val letterType: String,
    val letterTypeLabel: String,
    val addressee: String,
    val trackingNumber: String,
    val checkDigitOk: Boolean,
    val mailedDate: String?,
    val status: String,
    val statusLabel: String,
    val statusAt: String?,
    val served: Boolean,
    val exceptionFix: String?,
    val deliveredDate: String?,
    val clocks: List<ServiceClock>,
    val letterExhibitId: Int?,
    val letterExhibit: String?,
    val deliveryExhibit: String?,
    val receiptExhibit: String?,
    val serviceBlock: String,
    val trackUrl: String
)
data class ServiceRegister(val entries: List<ServiceEntry>, val untracked: List<String>, val registerText: String, val registerCsv: String)

open class ApiException(message: String, val unauthorized: Boolean = false) : Exception(message)

/** The password (or Google) step worked, but the account has two-factor sign-in on: send [challenge] and a code to [PortalApi.loginSecondFactor]. */
class TwoFactorRequired(val challenge: String) : ApiException("Enter the 6-digit code from your authenticator app.")

/** Talks to the Reputation Tenability portal's /api/mobile endpoints. */
class PortalApi(private val baseUrl: String = BuildConfig.PORTAL_URL.trimEnd('/')) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    /**
     * [signIn] is for the sign-in endpoints: a 401 there means a wrong password or code, not an
     * expired session, so it must not sign the app out; a 401 asking for a second factor becomes
     * [TwoFactorRequired].
     */
    private suspend fun call(request: Request, signIn: Boolean = false): JSONObject = withContext(Dispatchers.IO) {
        try {
            http.newCall(request).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val json = runCatching { JSONObject(body) }.getOrElse { JSONObject() }
                if (!res.isSuccessful) {
                    if (signIn && res.code == 401 && json.optBoolean("twoFactorRequired")) throw TwoFactorRequired(json.getString("challenge"))
                    throw ApiException(json.optString("error").ifBlank { "Server error (${res.code})." }, res.code == 401 && !signIn)
                }
                json
            }
        } catch (e: IOException) {
            throw ApiException("No connection to the portal. Check your internet and try again.")
        }
    }

    private fun authed(path: String, token: String) =
        Request.Builder().url("$baseUrl$path").header("Authorization", "Bearer $token")

    suspend fun login(identifier: String, password: String): SignedIn {
        val body = JSONObject().put("identifier", identifier).put("password", password).toString()
            .toRequestBody("application/json".toMediaType())
        return signedIn(call(Request.Builder().url("$baseUrl/api/mobile/login").post(body).build(), signIn = true))
    }

    /** Second sign-in step for accounts with two-factor on: the challenge from [TwoFactorRequired] plus an authenticator or recovery code. */
    suspend fun loginSecondFactor(challenge: String, code: String): SignedIn {
        val body = JSONObject().put("challenge", challenge).put("code", code).toString()
            .toRequestBody("application/json".toMediaType())
        return signedIn(call(Request.Builder().url("$baseUrl/api/mobile/login/2fa").post(body).build(), signIn = true))
    }

    private fun signedIn(json: JSONObject): SignedIn {
        val user = json.getJSONObject("user")
        val name = user.optString("name").ifBlank { user.optString("username") }
        return SignedIn(json.getString("token"), name, user.str("email"), user.optString("role", "user"))
    }

    /** Finish "Continue with Google": trade the one-time code (and our verifier) for a session token. */
    suspend fun googleExchange(code: String, verifier: String): SignedIn {
        val body = JSONObject().put("code", code).put("verifier", verifier).toString()
            .toRequestBody("application/json".toMediaType())
        return signedIn(call(Request.Builder().url("$baseUrl/api/mobile/google/exchange").post(body).build(), signIn = true))
    }

    fun googleStartUrl(challenge: String): String =
        "$baseUrl/api/oauth/google/start?intent=signin&app_challenge=$challenge"

    suspend fun categories(): List<Category> {
        val json = call(Request.Builder().url("$baseUrl/api/mobile/categories").build())
        val arr = json.getJSONArray("categories")
        return List(arr.length()) { i -> arr.getJSONObject(i).let { Category(it.getString("value"), it.getString("label")) } }
    }

    suspend fun exhibits(token: String): List<Exhibit> {
        val json = call(authed("/api/mobile/fcba/exhibits", token).build())
        val arr = json.getJSONArray("exhibits")
        return List(arr.length()) { i ->
            arr.getJSONObject(i).let {
                Exhibit(
                    id = it.getInt("id"),
                    exhibitLabel = it.getString("exhibitLabel"),
                    fileName = it.getString("fileName"),
                    folder = it.getString("folder"),
                    cycle = it.optString("cycle").takeIf { c -> c.isNotBlank() && c != "null" },
                    analysisStatus = it.optString("analysisStatus"),
                    complianceScore = if (it.isNull("complianceScore")) null else it.optInt("complianceScore"),
                    filingStatus = it.optString("filingStatus", "filed").ifBlank { "filed" },
                    storedAs = it.str("storedAs"),
                    docDate = it.str("docDate"),
                    parentId = if (it.isNull("parentId")) null else it.optInt("parentId"),
                    source = it.str("source"),
                    proves = it.str("proves"),
                    statute = it.str("statute"),
                    createdAt = it.str("createdAt")
                )
            }
        }
    }

    private fun JSONObject.str(key: String) = optString(key).takeIf { !isNull(key) && it.isNotBlank() }

    /** Save an exhibit's evidence-log columns and Filed / Served / Received. */
    suspend fun updateExhibit(token: String, id: Int, docDate: String, source: String, proves: String, statute: String, filingStatus: String) {
        val body = JSONObject().put("docDate", docDate).put("source", source).put("proves", proves).put("statute", statute).put("filingStatus", filingStatus)
        call(authed("/api/mobile/fcba/exhibits/$id", token).patch(body.body()).build())
    }

    private fun JSONObject.toViolations(): List<LoggedViolation> {
        val arr = getJSONArray("violations")
        return List(arr.length()) { i ->
            arr.getJSONObject(i).let {
                LoggedViolation(
                    id = it.getInt("id"),
                    violationDate = it.getString("violationDate"),
                    discoveryDate = it.str("discoveryDate"),
                    defendant = it.optString("defendant"),
                    statute = it.optString("statute"),
                    basis = it.optString("basis"),
                    solDeadline = it.str("solDeadline"),
                    solRule = it.optString("solRule"),
                    exhibitId = if (it.isNull("exhibitId")) null else it.optInt("exhibitId")
                )
            }
        }
    }

    suspend fun violations(token: String): List<LoggedViolation> =
        call(authed("/api/mobile/fcba/violations", token).build()).toViolations()

    /** Returns the deadline message and the updated log. */
    suspend fun addViolation(
        token: String, violationDate: String, discoveryDate: String?, defendant: String, statute: String,
        basis: String, solDeadline: String?, exhibitId: Int?
    ): Pair<String, List<LoggedViolation>> {
        val body = JSONObject().put("violationDate", violationDate).put("defendant", defendant).put("statute", statute).put("basis", basis)
        if (discoveryDate != null) body.put("discoveryDate", discoveryDate)
        if (solDeadline != null) body.put("solDeadline", solDeadline)
        if (exhibitId != null) body.put("exhibitId", exhibitId)
        val json = call(authed("/api/mobile/fcba/violations", token).post(body.body()).build())
        val deadline = json.str("solDeadline")
        val rule = json.optString("solRule")
        val message = if (deadline != null) "Violation logged. Estimated deadline to sue: $deadline ($rule)." else "Violation logged. $rule"
        return message to json.toViolations()
    }

    suspend fun workspace(token: String): Workspace {
        val json = call(authed("/api/workspace", token).build())
        val gaps = json.optJSONArray("knownGaps")
        val arr = json.optJSONArray("sections")
        return Workspace(
            build = json.optString("build"),
            compiled = json.optString("compiled"),
            pages = json.optInt("pages"),
            knownGaps = (0 until (gaps?.length() ?: 0)).map { gaps!!.getString(it) },
            sections = (0 until (arr?.length() ?: 0)).map { i ->
                val o = arr!!.getJSONObject(i)
                WorkspaceSection(o.optString("id"), o.optString("path"), o.optString("group"), o.optString("title"), o.str("module"), o.optString("text"))
            }
        )
    }

    /** Saves the original workspace PDF to [dest]. */
    suspend fun workspacePdf(token: String, dest: File) = withContext(Dispatchers.IO) {
        try {
            http.newCall(authed("/api/workspace/pdf", token).build()).execute().use { res ->
                if (!res.isSuccessful) throw ApiException("Could not download the PDF (${res.code}).", res.code == 401)
                dest.outputStream().use { out -> res.body!!.byteStream().copyTo(out) }
            }
        } catch (e: IOException) {
            throw ApiException("No connection to the portal. Check your internet and try again.")
        }
    }

    private fun JSONObject.toRegister(): ServiceRegister {
        val arr = optJSONArray("entries")
        val un = optJSONArray("untracked")
        return ServiceRegister(
            entries = (0 until (arr?.length() ?: 0)).map { i ->
                val o = arr!!.getJSONObject(i)
                val clocks = o.optJSONArray("clocks")
                ServiceEntry(
                    id = o.getInt("id"), letter = o.optString("letter"), letterType = o.optString("letterType"), letterTypeLabel = o.optString("letterTypeLabel"),
                    addressee = o.optString("addressee"), trackingNumber = o.optString("trackingNumber"), checkDigitOk = o.optBoolean("checkDigitOk", true),
                    mailedDate = o.str("mailedDate"), status = o.optString("status"), statusLabel = o.optString("statusLabel"), statusAt = o.str("statusAt"),
                    served = o.optBoolean("served"), exceptionFix = o.str("exceptionFix"), deliveredDate = o.str("deliveredDate"),
                    clocks = (0 until (clocks?.length() ?: 0)).map { j -> clocks!!.getJSONObject(j).let { c -> ServiceClock(c.optString("label"), c.str("deadline"), c.optString("basis")) } },
                    letterExhibitId = if (o.isNull("letterExhibitId")) null else o.optInt("letterExhibitId"),
                    letterExhibit = o.str("letterExhibit"), deliveryExhibit = o.str("deliveryExhibit"), receiptExhibit = o.str("receiptExhibit"),
                    serviceBlock = o.optString("serviceBlock"), trackUrl = o.optString("trackUrl")
                )
            },
            untracked = (0 until (un?.length() ?: 0)).map { i -> un!!.getJSONObject(i).let { "${it.optString("label")} · ${it.optString("fileName")}" } },
            registerText = optString("registerText"),
            registerCsv = optString("registerCsv")
        )
    }

    suspend fun service(token: String): ServiceRegister = call(authed("/api/mobile/service", token).build()).toRegister()

    /** Returns the check-digit warning (if any) and the updated register. */
    suspend fun addService(
        token: String, letter: String, letterType: String, addressee: String, trackingNumber: String, mailedDate: String?, returnReceipt: Boolean, letterExhibitId: Int?
    ): Pair<String?, ServiceRegister> {
        val body = JSONObject().put("letter", letter).put("letterType", letterType).put("addressee", addressee).put("trackingNumber", trackingNumber)
            .put("addons", org.json.JSONArray(if (returnReceipt) listOf("return_receipt") else emptyList<String>()))
        if (mailedDate != null) body.put("mailedDate", mailedDate)
        if (letterExhibitId != null) body.put("letterExhibitId", letterExhibitId)
        val json = call(authed("/api/mobile/service", token).post(body.body()).build())
        return json.str("warning") to json.toRegister()
    }

    suspend fun updateService(token: String, id: Int, patch: JSONObject): ServiceRegister =
        call(authed("/api/mobile/service/$id", token).patch(patch.body()).build()).toRegister()

    suspend fun deleteService(token: String, id: Int): ServiceRegister =
        call(authed("/api/mobile/service/$id", token).delete().build()).toRegister()

    /** Files the delivery confirmation ("delivery") or signed return receipt ("receipt"). Returns the message and the register. */
    suspend fun attachProof(token: String, id: Int, kind: String, file: File, mime: String, fileName: String): Pair<String, ServiceRegister> {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("file", fileName, file.asRequestBody(mime.toMediaType()))
            .addFormDataPart("kind", kind)
            .build()
        val json = call(authed("/api/mobile/service/$id/proof", token).post(body).build())
        return json.optString("message") to json.toRegister()
    }

    private fun org.json.JSONArray?.objs(): List<JSONObject> = (0 until (this?.length() ?: 0)).map { this!!.getJSONObject(it) }

    private fun JSONObject.toAudit(): Audit = Audit(
        tradelines = optJSONArray("tradelines").objs().map { o ->
            AuditTradeline(
                id = o.getInt("id"), bureau = o.optString("bureau"), furnisher = o.optString("furnisher"), accountRoot = o.optString("accountRoot"),
                role = o.optString("role", "original_creditor"), originalCreditor = o.str("originalCreditor"), accountStatus = o.str("accountStatus"),
                paymentHistory = o.str("paymentHistory"), dofd = o.str("dofd"), currentBalance = if (o.isNull("currentBalance")) null else o.optInt("currentBalance"),
                dateReported = o.str("dateReported"), balanceSince = o.str("balanceSince"), ecoa = o.str("ecoa"), excerpt = o.str("excerpt"), leftOut = o.optBoolean("leftOut", false), raw = o
            )
        },
        identities = optJSONArray("identities").objs().map { AuditIdentity(it.optString("bureau"), it.str("names"), it.str("ssnLast4"), it.str("dob"), it.str("addresses")) },
        findings = optJSONArray("findings").objs().map { f ->
            val b = f.optJSONArray("bureaus")
            AuditFinding(f.optInt("flag"), f.optString("title"), f.optString("item"), (0 until (b?.length() ?: 0)).map { b!!.getString(it) },
                f.optString("fields"), f.optString("defect"), f.optString("cite"), f.optString("verdict"))
        },
        verdicts = optJSONArray("verdicts").objs().associate { v ->
            v.getInt("tradelineId") to v.optJSONArray("fields").objs().map { AuditVerdict(it.optString("field"), it.optString("verdict"), it.optString("note")) }
        },
        letters = optJSONArray("letters").objs().map {
            AuditLetter(it.optString("kind"), it.optString("to"), it.optString("title"), it.optString("text"), it.optString("mailLabel"), it.str("certified"))
        },
        qc = optJSONArray("qc").objs().map { AuditCheck(it.optString("check"), it.optBoolean("ok"), it.optString("detail")) },
        defectTable = optString("defectTable"),
        certifiedFrom = optJSONObject("certifiedFrom")?.let { m -> m.keys().asSequence().associateWith { m.optString(it) } } ?: emptyMap(),
        receipts = optJSONArray("receipts").objs().map { AuditReceipt(it.optInt("id"), it.optString("trackingNumber"), it.optString("letter"), it.optString("addressee")) },
        receiptFits = optJSONObject("receiptFits")?.let { m ->
            m.keys().asSequence().associateWith { k -> m.optJSONArray(k).let { a -> (0 until (a?.length() ?: 0)).map { a!!.optInt(it) } } }
        } ?: emptyMap()
    )

    suspend fun audit(token: String): Audit = call(authed("/api/mobile/audit", token).build()).toAudit()

    /** Adds ([id] null) or replaces a tradeline. [fields] is the full tradeline as the portal expects it. */
    suspend fun saveTradeline(token: String, id: Int?, fields: JSONObject): Audit =
        call((if (id == null) authed("/api/mobile/audit/tradelines", token).post(fields.body()) else authed("/api/mobile/audit/tradelines/$id", token).put(fields.body())).build()).toAudit()

    suspend fun deleteTradeline(token: String, id: Int): Audit =
        call(authed("/api/mobile/audit/tradelines/$id", token).delete().build()).toAudit()

    /** Leaves the account (on every bureau) out of the furnisher and bureau letters, or puts it back. Returns how many entries changed and the audit. */
    suspend fun setLeftOut(token: String, id: Int, leftOut: Boolean): Pair<Int, Audit> {
        val json = call(authed("/api/mobile/audit/tradelines/$id/leave-out", token).post(JSONObject().put("leftOut", leftOut).body()).build())
        return json.optInt("updated") to json.getJSONObject("audit").toAudit()
    }

    /** Prints the certified number on the letter and logs it in Proof of service. Returns the check-digit warning (if any) and the audit. */
    suspend fun logAuditCertified(token: String, mailLabel: String, trackingNumber: String, mailedDate: String?): Pair<String?, Audit> {
        val body = JSONObject().put("mailLabel", mailLabel).put("trackingNumber", trackingNumber)
        if (mailedDate != null) body.put("mailedDate", mailedDate)
        val json = call(authed("/api/mobile/audit/certified", token).post(body.body()).build())
        return json.str("warning") to json.getJSONObject("audit").toAudit()
    }

    /** Puts a number already in Proof of service on the letter. Returns the check-digit warning (if any) and the audit. */
    suspend fun useAuditReceipt(token: String, mailLabel: String, entryId: Int): Pair<String?, Audit> {
        val json = call(authed("/api/mobile/audit/use-receipt", token).post(JSONObject().put("mailLabel", mailLabel).put("entryId", entryId).body()).build())
        return json.str("warning") to json.getJSONObject("audit").toAudit()
    }

    suspend fun saveIdentity(token: String, identity: AuditIdentity): Audit {
        val body = JSONObject().put("bureau", identity.bureau)
        listOf("names" to identity.names, "ssnLast4" to identity.ssnLast4, "dob" to identity.dob, "addresses" to identity.addresses)
            .forEach { (k, v) -> body.put(k, v ?: JSONObject.NULL) }
        return call(authed("/api/mobile/audit/identity", token).put(body.body()).build()).toAudit()
    }

    private fun org.json.JSONArray?.strings(): List<String> = (0 until (this?.length() ?: 0)).map { this!!.optString(it) }
    private fun JSONObject.intOrNull(key: String) = if (isNull(key) || !has(key)) null else optInt(key)

    private fun JSONObject.toSections(key: String): List<SectionSpec> = optJSONArray(key).objs().map { s ->
        SectionSpec(s.optString("id"), s.optString("title"), s.optString("blurb"), s.optJSONArray("fields").objs().map { f ->
            FieldSpec(f.optString("key"), f.optString("label"), f.optString("type"),
                f.optJSONArray("options").objs().map { FieldOption(it.optString("value"), it.optString("label")) }, f.str("hint"), f.intOrNull("max"))
        })
    }

    private fun JSONObject.toIntake(): Intake = Intake(
        questionnaire = toSections("questionnaire"),
        sheetSections = toSections("sheetSections"),
        params = optJSONObject("params") ?: JSONObject(),
        caseParamsMd = optString("caseParamsMd"),
        sheets = optJSONArray("sheets").objs().map { s ->
            IntakeSheet(
                id = s.getInt("id"), exhibitId = s.intOrNull("exhibitId"), title = s.str("title"), exhibitLabel = s.str("exhibitLabel"),
                values = s.optJSONObject("values") ?: JSONObject(), confirmed = s.optBoolean("confirmed"),
                flags = s.optJSONArray("flags").objs().map { IntakeFlag(it.optString("code"), it.optString("title"), it.optString("detail"), it.optString("cite")) },
                text = s.optString("text")
            )
        },
        flagCount = optJSONArray("flags")?.length() ?: 0,
        exhibits = optJSONArray("exhibits").objs().map { IntakeExhibit(it.getInt("id"), it.optString("exhibitLabel"), it.optString("fileName"), it.intOrNull("parentId")) },
        timeline = optJSONArray("timeline").objs().map {
            TimelineRow(it.optString("date"), it.optString("event"), it.optString("source"), it.optString("statute"), it.optString("exhibit"), it.optString("origin"), it.intOrNull("id"))
        },
        timelineText = optString("timelineText"),
        timelineCsv = optString("timelineCsv"),
        clocks = optJSONArray("clocks").objs().map { IntakeClock(it.optString("label"), it.optString("date"), it.optString("basis")) },
        routes = optJSONArray("routes").objs().map { IntakeRoute(it.optString("module"), it.optString("why"), it.optBoolean("urgent")) },
        missingDocs = optJSONArray("missingDocs").strings(),
        notes = optJSONArray("notes").strings(),
        footer = optString("footer")
    )

    suspend fun intake(token: String): Intake = call(authed("/api/mobile/intake", token).build()).toIntake()

    suspend fun saveIntakeParams(token: String, values: JSONObject): Intake =
        call(authed("/api/mobile/intake/params", token).put(values.body()).build()).toIntake()

    /** Adds ([id] null) or replaces an extraction sheet; saving clears its confirmation. */
    suspend fun saveIntakeSheet(token: String, id: Int?, exhibitId: Int?, title: String?, values: JSONObject): Intake {
        val body = JSONObject().put("values", values).put("exhibitId", exhibitId ?: JSONObject.NULL).put("title", title ?: JSONObject.NULL)
        val req = if (id == null) authed("/api/mobile/intake/sheets", token).post(body.body()) else authed("/api/mobile/intake/sheets/$id", token).put(body.body())
        return call(req.build()).toIntake()
    }

    suspend fun confirmIntakeSheet(token: String, id: Int, confirmed: Boolean): Intake =
        call(authed("/api/mobile/intake/sheets/$id/confirm", token).post(JSONObject().put("confirmed", confirmed).body()).build()).toIntake()

    suspend fun deleteIntakeSheet(token: String, id: Int): Intake =
        call(authed("/api/mobile/intake/sheets/$id", token).delete().build()).toIntake()

    suspend fun addIntakeEvent(token: String, date: String, event: String, source: String?, statute: String?): Intake {
        val body = JSONObject().put("date", date).put("event", event).put("source", source ?: JSONObject.NULL).put("statute", statute ?: JSONObject.NULL)
        return call(authed("/api/mobile/intake/events", token).post(body.body()).build()).toIntake()
    }

    suspend fun deleteIntakeEvent(token: String, id: Int): Intake =
        call(authed("/api/mobile/intake/events/$id", token).delete().build()).toIntake()

    private fun JSONObject.toSuggestion() = DisputeSuggestion(optString("key"), optString("date"), optString("defendant"), optString("statute"), optString("basis"))

    private fun JSONObject.toDisputes(): DisputeCenter = DisputeCenter(
        disputes = optJSONArray("disputes").objs().map { d ->
            val gate = d.optJSONObject("gate") ?: JSONObject()
            val ex = d.optJSONArray("exhibitIds")
            DisputeCase(
                id = d.getInt("id"), furnisher = d.optString("furnisher"), furnisherAddress = d.str("furnisherAddress"), accountLast4 = d.optString("accountLast4"),
                playbook = d.optString("playbook"), playbookLabel = d.optString("playbookLabel"),
                items = d.optJSONArray("items").objs().map { DisputeItem(it.optString("field"), it.optString("reported"), it.optString("correct"), it.optString("why")) },
                reportPulledDate = d.str("reportPulledDate"), dofd = d.str("dofd"), reportedBalance = d.intOrNull("reportedBalance"), form1099 = d.str("form1099"),
                form1099Date = d.str("form1099Date"), form1099Amount = d.intOrNull("form1099Amount"),
                exhibitIds = (0 until (ex?.length() ?: 0)).map { ex!!.getInt(it) },
                gateOpen = gate.optBoolean("open"), gateMissing = gate.optJSONArray("missing").strings(), vague = d.optJSONArray("vague").strings(),
                next = d.optString("next"), notes1099 = d.optJSONArray("notes1099").strings(),
                suggestions = d.optJSONArray("suggestions").objs().map { it.toSuggestion() }, accepted = d.optJSONArray("accepted").objs().map { it.toSuggestion() },
                rounds = d.optJSONArray("rounds").objs().map { r ->
                    val clock = r.optJSONObject("clock") ?: JSONObject()
                    DisputeRound(
                        id = r.getInt("id"), kind = r.optString("kind"), bureau = r.str("bureau"), label = r.optString("label"), approved = r.optBoolean("approved"),
                        serviceEntryId = r.intOrNull("serviceEntryId"), mailedDate = r.str("mailedDate"), deliveredDate = r.str("deliveredDate"), trackingNumber = r.str("trackingNumber"),
                        extended = r.optBoolean("extended"), result = r.optString("result"), resultLabel = r.optString("resultLabel"), resultDate = r.str("resultDate"),
                        noticesProduced = r.optBoolean("noticesProduced"), docsProduced = r.optBoolean("docsProduced"), deadline = clock.str("deadline"),
                        basis = clock.optString("basis"), overdue = r.optBoolean("overdue"), letter = r.optString("letter")
                    )
                }
            )
        },
        fields = optJSONArray("fields").strings(),
        playbooks = optJSONArray("playbooks").objs().map { FieldOption(it.optString("value"), it.optString("label")) },
        results = optJSONArray("results").objs().map { FieldOption(it.optString("value"), it.optString("label")) },
        exhibits = optJSONArray("exhibits").objs().map { IntakeExhibit(it.getInt("id"), it.optString("exhibitLabel"), it.optString("fileName"), it.intOrNull("parentId")) },
        service = optJSONArray("service").objs().map { ServiceOption(it.getInt("id"), it.optString("letter"), it.optString("trackingNumber")) },
        consumerMissing = optBoolean("consumerMissing"),
        footer = optString("footer")
    )

    suspend fun disputes(token: String): DisputeCenter = call(authed("/api/mobile/disputes", token).build()).toDisputes()

    /** Creates ([id] null; the three bureau packets come with it) or updates a dispute. [fields] is the full dispute. */
    suspend fun saveDispute(token: String, id: Int?, fields: JSONObject): DisputeCenter =
        call((if (id == null) authed("/api/mobile/disputes", token).post(fields.body()) else authed("/api/mobile/disputes/$id", token).put(fields.body())).build()).toDisputes()

    suspend fun deleteDispute(token: String, id: Int): DisputeCenter = call(authed("/api/mobile/disputes/$id", token).delete().build()).toDisputes()

    suspend fun addDisputeRound(token: String, disputeId: Int, kind: String): DisputeCenter =
        call(authed("/api/mobile/disputes/$disputeId/rounds", token).post(JSONObject().put("kind", kind).body()).build()).toDisputes()

    suspend fun patchDisputeRound(token: String, roundId: Int, patch: JSONObject): DisputeCenter =
        call(authed("/api/mobile/disputes/rounds/$roundId", token).patch(patch.body()).build()).toDisputes()

    suspend fun deleteDisputeRound(token: String, roundId: Int): DisputeCenter =
        call(authed("/api/mobile/disputes/rounds/$roundId", token).delete().build()).toDisputes()

    suspend fun acceptDisputeViolation(token: String, disputeId: Int, key: String): DisputeCenter =
        call(authed("/api/mobile/disputes/$disputeId/violations", token).post(JSONObject().put("key", key).body()).build()).toDisputes()

    private fun JSONObject.toPick(): CaselawPick {
        val q = optJSONObject("quote")
        return CaselawPick(getInt("id"), optString("cite"), q?.let { "\"${it.optString("text")}\" (at ${it.optString("pinpoint")})" }, optString("weight"))
    }

    private fun org.json.JSONArray?.options() = objs().map { FieldOption(it.optString("value"), it.optString("label")) }

    private fun JSONObject.toCaselaw(): CaselawBank {
        val options = optJSONObject("options") ?: JSONObject()
        return CaselawBank(
            caseState = str("caseState"),
            entries = optJSONArray("entries").objs().map { e ->
                val w = e.optJSONObject("weight") ?: JSONObject()
                CaselawEntry(
                    id = e.getInt("id"), caseName = e.optString("caseName"), citation = e.optString("citation"), court = e.optString("court"), year = e.optInt("year"),
                    judge = e.str("judge"), posture = e.optString("posture"), level = e.optString("level"), circuit = e.str("circuit"), state = e.str("state"),
                    holding = e.optString("holding"), statutes = e.optJSONArray("statutes").strings(), elements = e.optJSONArray("elements").strings(), issue = e.optString("issue"),
                    side = e.optString("side"), winningFacts = e.optString("winningFacts"), losingFacts = e.optString("losingFacts"), damages = e.optString("damages"),
                    quotes = e.optJSONArray("quotes").objs().map { CaselawQuote(it.optString("text"), it.optString("pinpoint"), it.str("topic")) },
                    reviewed = e.optBoolean("reviewed"), supersedesId = e.intOrNull("supersedesId"), supersededById = e.intOrNull("supersededById"), cite = e.optString("cite"),
                    current = e.optBoolean("current"), missing = e.optJSONArray("missing").strings(), warnings = e.optJSONArray("warnings").strings(),
                    weightLabel = w.optString("label"), weightNote = w.optString("note"), weightOutside = w.optBoolean("outside"), levelLabel = e.optString("levelLabel"),
                    postureLabel = e.optString("postureLabel"), statuteLabels = e.optJSONArray("statuteLabels").strings(), bankLine = e.optString("bankLine"), text = e.optString("text")
                )
            },
            uses = optJSONArray("uses").objs().map {
                CaselawUse(it.getInt("id"), it.optString("cite"), it.optString("exhibitLabel"), it.optString("because"), it.optJSONArray("problems").strings(), it.optString("block"))
            },
            retrieval = optJSONArray("retrieval").objs().map { r ->
                CaselawRetrieval(
                    r.optString("statute"), r.optString("label"), r.optJSONObject("binding")?.toPick(), r.optJSONObject("persuasive")?.toPick(),
                    r.optJSONObject("defense")?.toPick(), r.optJSONArray("gaps").strings()
                )
            },
            coverage = optJSONArray("coverage").objs().map { b ->
                PatternBank(b.optString("bank"), b.optInt("count"), b.optJSONArray("topics").objs().map { PatternTopic(it.optString("label"), it.intOrNull("count")) })
            },
            exhibits = optJSONArray("exhibits").objs().map { IntakeExhibit(it.getInt("id"), it.optString("exhibitLabel"), it.optString("fileName"), null) },
            statutes = options.optJSONArray("statutes").objs().map { CaselawStatute(it.optString("value"), it.optString("label"), it.optJSONArray("elements").strings()) },
            topics = options.optJSONArray("topics").options(),
            postures = options.optJSONArray("postures").options(),
            levels = options.optJSONArray("levels").options(),
            circuits = options.optJSONArray("circuits").strings(),
            footer = optString("footer")
        )
    }

    private fun JSONObject.toOperator(): Operator = Operator(
        defendant = str("defendant"),
        rules = optJSONArray("rules").objs().map { OpRule(it.optInt("rule"), it.optString("title"), it.optString("cite"), it.optString("tone"), it.optString("detail"), it.optJSONArray("items").strings()) },
        warnings = optInt("warnings"),
        files = optJSONArray("files").objs().map { f ->
            val hint = f.optJSONObject("hint")
            OpFile(
                id = f.getInt("id"), exhibitLabel = f.optString("exhibitLabel"), fileName = f.optString("fileName"), status = f.optString("status"),
                folder = f.optString("blueprintFolder"), signal = f.optString("signal"), hook = f.optString("hook"),
                hintStatute = hint?.optString("statute"), hintPrompt = hint?.optString("prompt"), injuryLikely = f.optBoolean("injuryLikely"),
                injury = f.str("injury"), injuryNote = f.str("injuryNote"),
                steps = f.optJSONArray("steps").objs().map { OpStep(it.optString("label"), it.optBoolean("done")) }, contract = f.optString("contract")
            )
        },
        folders = optJSONArray("folders").objs().map { it.optString("name") to it.optInt("count") },
        listOfExhibits = optString("listOfExhibits"),
        backupDue = optBoolean("backupDue"),
        lastBackupAt = str("lastBackupAt"),
        footer = optString("footer")
    )

    suspend fun operator(token: String): Operator = call(authed("/api/mobile/operator", token).build()).toOperator()

    suspend fun operatorInjury(token: String, exhibitId: Int, injury: String, note: String?): Operator =
        call(authed("/api/mobile/operator/exhibits/$exhibitId/injury", token).put(JSONObject().put("injury", injury).put("injuryNote", note ?: JSONObject.NULL).body()).build()).toOperator()

    /** Logs the suggested violation row with the client's specific factual basis (its own deadline). */
    suspend fun operatorViolation(token: String, exhibitId: Int, basis: String): Operator =
        call(authed("/api/mobile/operator/exhibits/$exhibitId/violation", token).post(JSONObject().put("basis", basis).body()).build()).toOperator()

    suspend fun operatorBackup(token: String): OperatorBackup {
        val o = call(authed("/api/mobile/operator/backup", token).post(JSONObject().body()).build())
        return OperatorBackup(o.optString("fileName"), o.optString("json"))
    }

    private fun org.json.JSONArray?.ints(): List<Int> = (0 until (this?.length() ?: 0)).map { this!!.optInt(it) }

    private fun JSONObject.toOutput(): OutputContract = OutputContract(
        deliverables = optJSONArray("deliverables").objs().map { d ->
            OutDoc(
                id = d.getInt("id"), title = d.optString("title"), kind = d.optString("kind"), kindLabel = d.optString("kindLabel"), body = d.optString("body"),
                exhibitId = d.intOrNull("exhibitId"), violationIds = d.optJSONArray("violationIds").ints(), precedentIds = d.optJSONArray("precedentIds").ints(),
                nextStep = d.str("nextStep"), nextDate = d.str("nextDate"), clockBasis = d.str("clockBasis"), risk = d.str("risk"), status = d.optString("status"),
                ready = d.optBoolean("ready"), shipped = d.str("shippedAt") != null,
                gates = d.optJSONArray("gates").objs().map { OutGate(it.optString("key"), it.optString("title"), it.optBoolean("ok"), it.optString("detail")) },
                text = d.optString("text")
            )
        },
        state = str("state"),
        exhibits = optJSONArray("exhibits").objs().map { OutPick(it.getInt("id"), it.optString("label"), null) },
        violations = optJSONArray("violations").objs().map { OutPick(it.getInt("id"), it.optString("label"), if (it.str("solDeadline") == null) "no deadline" else null) },
        precedents = optJSONArray("precedents").objs().map { OutPick(it.getInt("id"), it.optString("label"), it.optJSONArray("problems").strings().firstOrNull()) },
        importable = optJSONArray("importable").objs().map {
            OutImport(it.getInt("roundId"), it.optString("title"), it.str("deadline"), it.optString("basis"), it.optBoolean("approved"), it.optBoolean("imported"))
        },
        kinds = optJSONArray("kinds").options(),
        footer = optString("footer")
    )

    private fun OutDraft.json() = JSONObject()
        .put("title", title).put("kind", kind).put("body", body).put("exhibitId", exhibitId ?: JSONObject.NULL)
        .put("violationIds", org.json.JSONArray(violationIds)).put("precedentIds", org.json.JSONArray(precedentIds))
        .put("nextStep", nextStep.ifBlank { null } ?: JSONObject.NULL).put("nextDate", nextDate.ifBlank { null } ?: JSONObject.NULL)
        .put("clockBasis", clockBasis.ifBlank { null } ?: JSONObject.NULL).put("risk", risk.ifBlank { null } ?: JSONObject.NULL).put("truthAttested", truthAttested)

    suspend fun output(token: String): OutputContract = call(authed("/api/mobile/output", token).build()).toOutput()

    suspend fun saveOutput(token: String, id: Int?, d: OutDraft): OutputContract =
        call((if (id == null) authed("/api/mobile/output", token).post(d.json().body()) else authed("/api/mobile/output/$id", token).put(d.json().body())).build()).toOutput()

    suspend fun deleteOutput(token: String, id: Int): OutputContract = call(authed("/api/mobile/output/$id", token).delete().build()).toOutput()

    suspend fun importOutput(token: String, roundId: Int): OutputContract =
        call(authed("/api/mobile/output/import", token).post(JSONObject().put("roundId", roundId).body()).build()).toOutput()

    /** THE CHIEF: ships only when every gate passes; the server freezes the text. */
    suspend fun shipOutput(token: String, id: Int): OutputContract = call(authed("/api/mobile/output/$id/ship", token).post(JSONObject().body()).build()).toOutput()

    private fun JSONObject.toTemplates(): Templates = Templates(
        revisions = optJSONArray("revisions").objs().map { r ->
            val sel = r.optJSONObject("selections") ?: JSONObject()
            TplRevision(
                id = r.getInt("id"), title = r.optString("title"), kind = r.optString("kind"), kindLabel = r.optString("kindLabel"), original = r.optString("original"),
                selections = TplSelections(
                    sel.optJSONArray("exhibitIds").ints(), sel.optJSONArray("priorExhibitIds").ints(), sel.intOrNull("filedAsId"), sel.intOrNull("disputeId"),
                    sel.optJSONArray("violationIds").ints(), sel.str("startDate")
                ),
                changes = r.optJSONArray("changes").objs().map {
                    TplChange(it.optString("id"), it.optString("lock"), it.optString("lockLabel"), it.optString("before"), it.optString("after"), it.optString("note"), it.optBoolean("accepted"))
                },
                need = r.optJSONArray("need").strings(), warnings = r.optJSONArray("warnings").strings(),
                clocks = r.optJSONArray("clocks").objs().map { TplClock(it.optString("label"), it.optString("date"), it.optString("basis")) },
                text = r.optString("text"), approved = r.str("approvedAt") != null, sent = r.intOrNull("outputId") != null, status = r.optString("status"),
                log = r.optJSONArray("log").objs().map { it.optString("at") to it.optString("action") }
            )
        },
        state = str("state"),
        exhibits = optJSONArray("exhibits").objs().map { OutPick(it.getInt("id"), it.optString("label"), null) },
        violations = optJSONArray("violations").objs().map { OutPick(it.getInt("id"), it.optString("label"), null) },
        disputes = optJSONArray("disputes").objs().map { OutPick(it.getInt("id"), it.optString("label"), null) },
        kinds = optJSONArray("kinds").objs().map { TplKind(it.optString("value"), it.optString("label"), it.optString("prior")) },
        footer = optString("footer")
    )

    private fun TplDraft.json() = JSONObject().put("title", title).put("kind", kind).put("original", original).put(
        "selections", JSONObject()
            .put("exhibitIds", org.json.JSONArray(selections.exhibitIds)).put("priorExhibitIds", org.json.JSONArray(selections.priorExhibitIds))
            .put("filedAsId", selections.filedAsId ?: JSONObject.NULL).put("disputeId", selections.disputeId ?: JSONObject.NULL)
            .put("violationIds", org.json.JSONArray(selections.violationIds)).put("startDate", selections.startDate?.ifBlank { null } ?: JSONObject.NULL)
    )

    suspend fun templates(token: String): Templates = call(authed("/api/mobile/templates", token).build()).toTemplates()

    suspend fun saveTemplate(token: String, id: Int?, d: TplDraft): Templates =
        call((if (id == null) authed("/api/mobile/templates", token).post(d.json().body()) else authed("/api/mobile/templates/$id", token).put(d.json().body())).build()).toTemplates()

    suspend fun deleteTemplate(token: String, id: Int): Templates = call(authed("/api/mobile/templates/$id", token).delete().build()).toTemplates()

    /** Accept or reject one change; the server logs the decision. */
    suspend fun decideTemplateChange(token: String, id: Int, changeId: String, accept: Boolean): Templates =
        call(authed("/api/mobile/templates/$id/changes", token).post(JSONObject().put("changeId", changeId).put("accept", accept).body()).build()).toTemplates()

    suspend fun approveTemplate(token: String, id: Int): Templates = call(authed("/api/mobile/templates/$id/approve", token).post(JSONObject().body()).build()).toTemplates()

    suspend fun templateToOutput(token: String, id: Int): Templates = call(authed("/api/mobile/templates/$id/output", token).post(JSONObject().body()).build()).toTemplates()

    suspend fun reviseTemplateAgain(token: String, id: Int): Templates = call(authed("/api/mobile/templates/$id/again", token).post(JSONObject().body()).build()).toTemplates()

    suspend fun caselaw(token: String): CaselawBank = call(authed("/api/mobile/caselaw", token).build()).toCaselaw()

    /** Creates ([id] null; pass supersedesId in [fields] for a correction) or edits a draft. Reviewed entries are locked on the server. */
    suspend fun saveCaselawEntry(token: String, id: Int?, fields: JSONObject): CaselawBank =
        call((if (id == null) authed("/api/mobile/caselaw/entries", token).post(fields.body()) else authed("/api/mobile/caselaw/entries/$id", token).put(fields.body())).build()).toCaselaw()

    suspend fun deleteCaselawEntry(token: String, id: Int): CaselawBank = call(authed("/api/mobile/caselaw/entries/$id", token).delete().build()).toCaselaw()

    suspend fun reviewCaselawEntry(token: String, id: Int): CaselawBank =
        call(authed("/api/mobile/caselaw/entries/$id/review", token).post(JSONObject().body()).build()).toCaselaw()

    suspend fun attachPrecedent(token: String, entryId: Int, quoteIndex: Int, exhibitId: Int, because: String): CaselawBank =
        call(authed("/api/mobile/caselaw/uses", token).post(JSONObject().put("entryId", entryId).put("quoteIndex", quoteIndex).put("exhibitId", exhibitId).put("because", because).body()).build()).toCaselaw()

    suspend fun deletePrecedentUse(token: String, id: Int): CaselawBank = call(authed("/api/mobile/caselaw/uses/$id", token).delete().build()).toCaselaw()

    suspend fun deleteViolation(token: String, id: Int): List<LoggedViolation> =
        call(authed("/api/mobile/fcba/violations/$id", token).delete().build()).toViolations()

    private fun JSONObject.toList() = ExhibitList(optString("text"), optString("defendant"), optString("matter"))

    suspend fun listOfExhibits(token: String): ExhibitList =
        call(authed("/api/mobile/fcba/list-of-exhibits", token).build()).toList()

    suspend fun saveCase(token: String, defendant: String, matter: String): ExhibitList =
        call(authed("/api/mobile/fcba/case", token).put(JSONObject().put("defendant", defendant).put("matter", matter).body()).build()).toList()

    private fun JSONObject.toCall() = CallEntry(
        id = getInt("id"),
        collectorName = getString("collectorName"),
        phoneNumber = str("phoneNumber"),
        calledAt = getString("calledAt"),
        direction = optString("direction", "incoming"),
        summary = optString("summary"),
        notes = str("notes")
    )

    private fun CallEntry.toJson(): JSONObject = JSONObject()
        .put("collectorName", collectorName)
        .put("phoneNumber", phoneNumber ?: "")
        .put("calledAt", calledAt)
        .put("direction", direction)
        .put("summary", summary)
        .put("notes", notes ?: "")

    private fun JSONObject.body() = toString().toRequestBody("application/json".toMediaType())

    // ── Collector Mail ────────────────────────────────────────────────────────────────────────────────────────
    private fun org.json.JSONArray?.strings(): List<String> = (0 until (this?.length() ?: 0)).map { this!!.getString(it) }

    private fun JSONObject.toMailMessage() = MailMessage(
        id = getInt("id"), subject = optString("subject"), fromAddress = optString("fromAddress"), sentAt = str("sentAt"), senderType = optString("senderType", "unknown"),
        possibleIssues = optInt("possibleIssues"), reviewItems = optInt("reviewItems"), screened = optBoolean("screened")
    )

    suspend fun mailOverview(token: String): MailOverview {
        val j = call(authed("/api/mobile/collector-mail", token).build())
        val accounts = j.optJSONArray("accounts").objs().map { MailAccount(it.getInt("id"), it.optString("provider"), it.optString("address"), it.optString("status"), it.str("lastSyncAt"), it.str("lastError")) }
        val presets = j.optJSONArray("imapPresets").objs().map { ImapPreset(it.optString("key"), it.optString("label"), it.optString("host"), it.optInt("port", 993), it.optString("note")) }
        val providers = j.optJSONObject("providers")
        return MailOverview(accounts, j.optJSONArray("messages").objs().map { it.toMailMessage() }, presets, providers?.optBoolean("gmail") == true, providers?.optBoolean("outlook") == true)
    }

    suspend fun mailDetail(token: String, id: Int): MailDetail {
        val j = call(authed("/api/mobile/collector-mail/messages/$id", token).build())
        val findings = j.optJSONArray("findings").objs().map {
            MailFinding(
                title = it.optString("title"), status = it.optString("status"), confidence = it.optString("confidence"), explanation = it.optString("explanation"),
                evidence = it.optJSONArray("evidence").strings(), citations = it.optJSONArray("citations").strings(),
                suitDeadline = it.optJSONObject("limitation")?.str("deadline")
            )
        }
        return MailDetail(j.toMailMessage(), j.optString("sha256"), j.str("capturedAt"), findings, j.optJSONArray("detectReasons").strings())
    }

    /** Saves an .eml exactly as chosen. Returns true when it was already saved. */
    suspend fun mailUpload(token: String, file: File, fileName: String): Boolean {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("file", fileName, file.asRequestBody("message/rfc822".toMediaType()))
            .build()
        return call(authed("/api/mobile/collector-mail/upload", token).post(body).build()).optBoolean("duplicate")
    }

    suspend fun mailConnectImap(token: String, host: String, port: Int, username: String, password: String) {
        val body = JSONObject().put("host", host).put("port", port).put("username", username).put("password", password)
        call(authed("/api/mobile/collector-mail/imap", token).post(body.body()).build())
    }

    suspend fun mailSync(token: String, accountId: Int): MailSyncResult {
        val j = call(authed("/api/mobile/collector-mail/accounts/$accountId/sync", token).post("{}".toRequestBody("application/json".toMediaType())).build())
        return MailSyncResult(j.optInt("captured"), j.optInt("duplicates"))
    }

    suspend fun mailDisconnect(token: String, accountId: Int) {
        call(authed("/api/mobile/collector-mail/accounts/$accountId", token).delete().build())
    }

    suspend fun calls(token: String): List<CallEntry> {
        val arr = call(authed("/api/mobile/calls", token).build()).getJSONArray("calls")
        return List(arr.length()) { arr.getJSONObject(it).toCall() }
    }

    suspend fun createCall(token: String, entry: CallEntry): CallEntry =
        call(authed("/api/mobile/calls", token).post(entry.toJson().put("consentAcknowledged", true).body()).build())
            .getJSONObject("call").toCall()

    suspend fun updateCall(token: String, entry: CallEntry): CallEntry =
        call(authed("/api/mobile/calls/${entry.id}", token).patch(entry.toJson().body()).build())
            .getJSONObject("call").toCall()

    suspend fun deleteCall(token: String, id: Int) {
        call(authed("/api/mobile/calls/$id", token).delete().build())
    }

    // ── RT Call Recorder ──
    private fun JSONObject.toRecorder(): RecorderState {
        val phones = getJSONArray("phones")
        val recs = getJSONArray("recordings")
        return RecorderState(
            enabled = optBoolean("enabled"),
            lineNumber = str("lineNumber"),
            transcripts = optBoolean("transcripts"),
            phones = List(phones.length()) { phones.getJSONObject(it).let { p -> RecorderPhone(p.getInt("id"), p.getString("phone")) } },
            recordings = List(recs.length()) { recs.getJSONObject(it).toRecording() }
        )
    }

    private fun JSONObject.toRecording() = Recording(
        id = getInt("id"),
        title = str("title"),
        callLogId = if (isNull("callLogId")) null else optInt("callLogId"),
        status = optString("status"),
        durationSec = if (isNull("durationSec")) null else optInt("durationSec"),
        announced = optBoolean("announced"),
        transcriptStatus = optString("transcriptStatus", "none"),
        transcript = str("transcript"),
        createdAt = optString("createdAt"),
        hasAudio = optBoolean("hasAudio")
    )

    suspend fun recorder(token: String): RecorderState =
        call(authed("/api/mobile/recorder", token).build()).toRecorder()

    suspend fun addRecorderPhone(token: String, phone: String): RecorderState =
        call(authed("/api/mobile/recorder/phones", token).post(JSONObject().put("phone", phone).put("consentAcknowledged", true).body()).build()).toRecorder()

    suspend fun removeRecorderPhone(token: String, id: Int): RecorderState =
        call(authed("/api/mobile/recorder/phones/$id", token).delete().build()).toRecorder()

    suspend fun updateRecording(token: String, id: Int, callLogId: Int?, title: String? = null): Recording {
        val body = JSONObject().put("callLogId", callLogId ?: JSONObject.NULL)
        if (title != null) body.put("title", title)
        return call(authed("/api/mobile/recordings/$id", token).patch(body.body()).build()).getJSONObject("recording").toRecording()
    }

    suspend fun deleteRecording(token: String, id: Int) {
        call(authed("/api/mobile/recordings/$id", token).delete().build())
    }

    /** Download the MP3 to [dest] (for playing or sharing). */
    suspend fun downloadRecording(token: String, id: Int, dest: File) = withContext(Dispatchers.IO) {
        try {
            http.newCall(authed("/api/recordings/$id/audio", token).build()).execute().use { res ->
                if (!res.isSuccessful) throw ApiException(if (res.code == 401) "Please sign in again." else "Couldn't load that recording.", res.code == 401)
                dest.outputStream().use { out -> res.body!!.byteStream().copyTo(out) }
            }
        } catch (e: IOException) {
            throw ApiException("No connection to the portal. Check your internet and try again.")
        }
    }

    suspend fun uploadExhibit(
        token: String, pdf: File, fileName: String, category: String, cycle: String, isFirstStatement: Boolean
    ): FiledExhibit {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("file", fileName, pdf.asRequestBody("application/pdf".toMediaType()))
            .addFormDataPart("category", category)
            .addFormDataPart("cycle", cycle)
            .addFormDataPart("isFirstStatement", isFirstStatement.toString())
            .build()
        val json = call(authed("/api/mobile/fcba/exhibits", token).post(body).build())
        return FiledExhibit(
            exhibitLabel = json.getString("exhibitLabel"),
            folder = json.getString("folder"),
            message = json.getString("message"),
            analysisQueued = json.optBoolean("analysisQueued")
        )
    }
}

/** A finished sign-in: the session token and who signed in ([role] "admin" is staff, "user" is a client). */
data class SignedIn(val token: String, val name: String, val email: String?, val role: String)
