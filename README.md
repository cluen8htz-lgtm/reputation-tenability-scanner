# RT Scanner: Reputation Tenability Android app

Scan credit-card statements and related documents with the phone camera and file them straight into the client's **billing-error (FCBA) exhibit file** in the Reputation Tenability portal. Each upload becomes the next labeled exhibit (Exhibit A, B, C…) and appears immediately on the website's Billing error page.

**Download:** [RT-Scanner.apk (latest release)](https://github.com/cluen8htz-lgtm/reputation-tenability-scanner/releases/latest/download/RT-Scanner.apk). Open the link on the phone and allow installs from the browser when asked. Android 7.0 or newer.

## What it does
1. **Sign in** with the same username or email and password as the website. The token is stored with Android's hardware-backed encrypted storage.
2. **Scan** with Google's ML Kit document scanner: automatic edge detection, perspective correction, cleanup, multi-page, gallery import. No camera permission is needed.
3. **Build the PDF on the phone** with `PdfEngine` (PdfBox-Android). Pages fit Letter size, aspect ratio kept, JPEG 85%.
4. **Label it:** exhibit category, billing cycle, and whether it's the first statement on the account.
5. **Upload** to `POST /api/mobile/fcba/exhibits`. A receipt shows "Filed as Exhibit C…". If Claude is configured on the portal, the statement is read and screened automatically.
6. **My exhibits** lists everything filed, with analysis status and screening score.
7. **Collector emails** (side menu): saved debt-collector emails and what each may break. See [Collector Mail](#collector-mail) below.

## Collector Mail
The **Collector emails** screen shows the same saved emails and findings as the website's Collector emails page. Each collection email is kept exactly as received with a SHA-256 fingerprint, then checked against the FDCPA, Regulation F and Florida's collection law. Findings are flags for an attorney to review, not legal advice. Nothing is ever sent, deleted or changed in the mailbox.

**Before it works:** the portal must be deployed with Collector Mail (portal PR #130). Until then the screen shows a load error.

**On the screen**
* The list shows connected mailboxes, then each saved email with its subject, sender, date, and counts of possible issues and items to review. Tap an email to see each finding with its status (possible issue or needs review), confidence, quoted evidence, legal citations and estimated deadline to sue, plus the email's SHA-256 fingerprint.
* **Add an .eml:** save the email as an `.eml` file on the phone (for example with the mail app's download or "save as" option), tap the button and pick the file (up to 30 MB). The app reports "Email saved and screened." or "You already have that exact email."
* **Connect Titan / IMAP:** choose a provider and the server and port fill in, then enter the full email address and the password or app password. The login is tested before anything is saved, and the password is stored encrypted on the portal.

  | Provider | Server | Port |
  |---|---|---|
  | Titan Email | `imap.titan.email` | 993 |
  | Titan Email (EU) | `imap0101.titan.email` | 993 |
  | GoDaddy Professional Email (Titan) | `imap.secureserver.net` | 993 |
  | Yahoo Mail | `imap.mail.yahoo.com` (needs a Yahoo app password) | 993 |
  | Other | ask the provider | 993 |

  Titan: turn on third-party app access in Titan webmail first, or the login is refused.
* Each mailbox card has **Check now** (reports how many new collector emails were saved) and **Disconnect** (removes the saved login; emails already saved stay). The portal also checks connected mailboxes every hour.

**On the website only:** connecting Gmail or Outlook, the "My facts" form (opt-out, dispute, attorney and limitation dates), setting the sender type, the integrity check and the evidence packet download.

Full setup, the rules and the evidence packet: the portal's [`docs/COLLECTOR-MAIL.md`](https://github.com/cluen8htz-lgtm/REPUTATION-TENABILITY-CONSUMER-PORTAL/blob/main/docs/COLLECTOR-MAIL.md).

## Build
- Android Studio (Ladybug or newer): **Open** this folder → Run.
- Command line: `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`
- CI: every pull request and every push to `main` builds an APK, downloadable from the Actions run (**rt-scanner-apk**). A manual run on `main` with **publish** ticked makes it the latest GitHub Release: `https://github.com/cluen8htz-lgtm/reputation-tenability-scanner/releases/latest/download/RT-Scanner.apk`.

The portal this app talks to lives in [REPUTATION-TENABILITY-CONSUMER-PORTAL](https://github.com/cluen8htz-lgtm/REPUTATION-TENABILITY-CONSUMER-PORTAL) (`api/mobile-route.ts`; Collector emails: `api/mail/routes.ts`).

The portal address defaults to the live site (`https://www.reputation-tenability.com`). Override it with `./gradlew assembleDebug -PportalUrl=https://your-domain`.

## Requirements
- Android 7.0+ (API 24) with Google Play services (for the ML Kit scanner).
- A portal account with a password. Google-only accounts can add a username and password under **Account** on the website.

## Portal API used
| Method | Path | Purpose |
|---|---|---|
| POST | `/api/mobile/login` | `{identifier, password}` → `{token, user}` |
| GET | `/api/mobile/categories` | Exhibit categories |
| POST | `/api/mobile/fcba/exhibits` | Multipart `file`, `category`, `cycle`, `isFirstStatement` |
| GET | `/api/mobile/fcba/exhibits` | The client's exhibits |
| GET | `/api/mobile/collector-mail` | Mailboxes, saved collector emails, IMAP presets |
| GET | `/api/mobile/collector-mail/messages/{id}` | One email's findings and fingerprint |
| POST | `/api/mobile/collector-mail/upload` | Multipart `file` (.eml, up to 30 MB) |
| POST | `/api/mobile/collector-mail/imap` | Connect an IMAP mailbox: host, port, username, password |
| POST | `/api/mobile/collector-mail/accounts/{id}/sync` | Check a mailbox now |
| DELETE | `/api/mobile/collector-mail/accounts/{id}` | Disconnect a mailbox |

All calls except login send `Authorization: Bearer <token>`.

## Releasing to Google Play
Create an upload keystore (never commit it), add a `signingConfigs` block reading it from environment variables, build with `./gradlew bundleRelease`, and upload the `.aab` in Play Console. Play requires a privacy policy URL and a Data safety form. The app uploads financial documents, so declare them as collected, encrypted in transit, and deletable on request.
