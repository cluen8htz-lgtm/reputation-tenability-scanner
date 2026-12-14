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
7. **Collector emails** (side menu) shows the debt-collector emails saved in the portal and what each may break under the FDCPA, Regulation F and Florida law. Add an `.eml` file from the phone, or connect a Titan, Yahoo or other IMAP mailbox (Titan: turn on third-party app access in Titan webmail first). Gmail and Outlook, the case facts form and the evidence packet are on the website. Setup and details: the portal's `docs/COLLECTOR-MAIL.md`.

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
