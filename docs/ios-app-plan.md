# RivetIT for iOS: plan (issue #6)

Status, stated plainly: **no iOS code was written or built for this plan.** It was prepared on a Linux host with no Xcode, no Swift toolchain run and no simulator, from reading the Android app (this repo, branch `beta-i9`), `ios/README.md`, and the server's `api/v1/openapi.yaml` and `includes/firebase.php` (RivetIT 26.10.81). Estimates are judgement, not measurement.

Where this lives: this repo (RivetIT-Mobile) next to `ios/`, because the Swift sources, the Android app and the QA screenshots are here. The server repo should link to it rather than copy it.

## 0. What already exists (important)

`ios/` is not empty. It holds a SwiftUI app (30 Swift files) plus `RivetCore`, a Swift package (models, API client, certificate trust, permissions, deep links, dates; 44 unit tests that run on Linux per its README), generated with XcodeGen from `ios/project.yml`. Its README states the app compiles for the Simulator in GitHub Actions (`.github/workflows/ios.yml`) but has never been exercised against a real server in a simulator or on a device. I did not re-verify any of that. Also note the server-side package named "RivetCore" (PHP) is unrelated to this Swift package of the same name; consider renaming to avoid confusion.

So issue #6 is mostly "finish, device-test, and ship", not "start". The mockup `docs/ios-mockup/index.html` (28 screens) is the design reference.

## 1. Screen inventory (mirrors Android)

Status column is from `ios/README.md` (claimed, not re-run by me). Android routes are in `docs/issue-9-android-screen-audit.md`.

| Screen | Android route | iOS status per README |
|---|---|---|
| Server setup + certificate confirm | `setup` | done |
| Sign in (password, TOTP) | `login` | done; passkey hidden |
| Dashboard | `dashboard` | done |
| Tickets list, filters, saved views | `tickets` | done |
| Ticket detail, reply/note/time/status, resolve | `tickets/{id}` | done |
| Create ticket | `tickets/create` | done |
| Live chat | `tickets/{id}/chat` | done |
| Worksheets / outtakes (create, fill, sign) | `worksheets/{id}/fill`, `outtakes/{id}/sign` | list only |
| Departments + detail | `clients`, `clients/{id}` | done |
| Assets + detail, barcode scan | `assets`, `scan/barcode` | done |
| Projects (task toggle) | `projects`, `projects/{id}` | partial: lacks 26.10.80 task features |
| Contracts | `contracts` | done (list); detail unchecked |
| Credentials | `credentials` | list behind Face ID; secret reveal missing |
| Alerts | `alerts` | done |
| Notifications | `notifications` | done |
| Appointments (+ create) | `appointments` | done |
| Reports hub | `reports*` | Overview only |
| Profile, password, app lock, theme | `profile` | done |
| Knowledge base | `kb`, `kb/{id}` | text only, no rich HTML |
| Global search | `search` | done |
| Push (APNs), ticket attachments | n/a | missing |

Gaps shared with Android (not built on either): service-catalog requests and approvals, employee/department directory views, LMS, workflow tasks. They have API endpoints but no mobile screens on either platform; decide scope first (section 9).

## 2. API per screen (from `api/v1/openapi.yaml`)

All under `<server>/api/v1/`, bearer token. Paths as in the spec.

- Setup/branding: `GET /branding` (unauthenticated).
- Login: `POST /auth`, `GET /auth` (passkey begin), `POST /auth` (passkey complete), `DELETE /auth` (logout). Profile and push registration: `GET/PUT /me`.
- Dashboard: `GET /dashboard`, `GET /appointments`, `GET /alerts`.
- Tickets: `GET/POST /tickets`, `GET /tickets/{id}`, `POST /tickets/{id}/reply`, `DELETE /tickets/{id}/reply/{replyId}`, `POST /tickets/{id}/time`, `PUT /tickets/{id}/status`, `GET/POST /tickets/{id}/chat`, `/tickets/{id}/charges`, `/tickets/{id}/attachments`, `/ticket_attachments`, `GET /statuses`, `/ticket-categories`, `/ticket-views`.
- Worksheets: `/tickets/{id}/worksheets`, `/worksheet-templates`, `/worksheets/{id}` (+ `/responses`, `/sign`, `/complete`), `/tickets/{id}/outtakes`, `/outtakes/{id}` (+ `/sign`).
- Departments (API names `client`): `/clients`, `/clients/{id}` and `/tickets`, `/assets`, `/locations`, `/credentials`, `/contracts`, `/files`, `/allowance`; `/contacts`.
- Assets: `/assets`, `/assets/types`, `/assets/{id}`.
- Projects and tasks: `/projects`, `/projects/{id}`, `/tasks` (POST), `/tasks/{id}` (GET, PATCH), `/tasks/{id}/checklist[/{itemId}]`, `/subtasks`, `/comments[/{commentId}]`, `/attachments[/{attachmentId}]`, `/toggle`, `/milestones/{id}/toggle`. Task fields added in 26.10.80: priority, labels, colour, description, parent_id, assignees, checklist/subtask progress, comment_count, `reminder_at`, `reminder_sent_at`, `repeat`.
- Contracts: `/contracts`, `/contracts/{id}`. Credentials: `/credentials`, `/credentials/{id}`.
- Alerts: `/alerts`. Notifications: `/notifications`, `/notifications/{id}/read`, `/notifications/read-all`, `/notifications/stream` (server-sent events).
- Reports: `/reports/overview`, `/tickets`, `/time`, `/tickets-by-client`, `/time-by-tech`, `/tech-performance`, `/service-desk`, `/csat`, `/rmm-health`, `/expiring`.
- KB: `/kb/categories`, `/kb/articles`, `/kb/articles/{id}`. Search: `/search`.
- Diagnostics: `POST /crash-reports` (accepts `platform`, so iOS can report into the same log).
- Not yet in any app: `/service_catalog`, `/approvals`, `/workflow_tasks`, `/employees`, `/departments`, `/lms/*`.

## 3. Auth, token, MFA, passkeys

- Password: `POST /auth` with `username`, `password`, optional `totp_code`, `device_name`. Response is a token plus user, or `requires_2fa: true`, in which case the app asks for the code and resubmits. 429 is rate limiting; show a wait message.
- Token: opaque bearer, stored in the Keychain (`kSecAttrAccessibleWhenUnlockedThisDeviceOnly`), never in UserDefaults or logs. Logout calls `DELETE /auth` then wipes Keychain and URL cache. Any 401 drops to sign-in and keeps the pending deep link (README says this is already implemented).
- App lock: Face ID via LocalAuthentication, a local gate only. Credential reveal needs the same signed biometric-challenge flow Android uses (`PUT /me` with a biometric key, then `GET/POST /auth` assertion). The exact protocol must be copied from `CredentialDetailScreen.kt` and the server handler before building; I have not read the server side of it.
- Passkeys: `GET /auth` returns `challenge`, `rpId`, `allowCredentials`, `challengeToken`; the client completes with `POST /auth` carrying `passkey_response` and `challenge_token`. On iOS use `ASAuthorizationPlatformPublicKeyCredentialProvider`; this needs the Associated Domains entitlement (`webauthn:<server host>`) and an `apple-app-site-association` file on every customer's server. Self-hosted servers on arbitrary hostnames make this the hardest auth item; passkeys may only work for hosts that serve that file. Treat as a stretch goal and keep the button hidden when unavailable.
- Certificates: self-signed servers are supported by pinning after a typed last-6-characters fingerprint confirmation (same UX as Android). iOS App Transport Security applies; a custom `URLSessionDelegate` implements the trust decision (already in `Certificates.swift`/`Transport.swift`, unverified on a device). Pin per server and drop the pin on "change server".

## 4. Push notifications

The server sends through Firebase Cloud Messaging HTTP v1 (`includes/firebase.php`, `firebase_send_push`): body has `notification` {title, body} and a string `data` map, with no APNs-specific block. The app registers its token with `PUT /me` `{fcm_token}` (empty clears it).

iOS plan: add the Firebase Messaging SDK (Swift Package), upload an APNs auth key (.p8) to the Firebase project, enable Push Notifications and Background Modes (remote notifications), request permission after sign-in, send the FCM registration token to `PUT /me`, clear it on logout. Route taps with the `data` payload (type/ticket id) through the existing deep-link allow list. Possible server follow-up: add an `apns` block (sound, badge, `mutable-content`, thread id) so iOS banners group and badge correctly; not required for a first version. The Firebase `GoogleService-Info.plist` is the iOS analogue of the Android `google-services.json`. Alternative without Firebase (direct APNs from PHP) would be new server code and is not recommended.

Everything push-related is unverified: it needs a real device (the Simulator cannot receive APNs from Firebase reliably).

## 5. SwiftUI architecture

Keep the existing split: `RivetCore` (no UI, Linux-testable: models, `APIClient`, errors, permissions, deep links, dates, certificate reader) and an app target (`App/Core` session and loaders, `Design`, `Navigation`, `Screens`). Guidance:

- iOS 16+, `NavigationStack`/`NavigationSplitView` (iPad), `async/await`, `@Observable` is iOS 17 so use `ObservableObject` unless the minimum moves.
- One generic `Loadable<T>` state (idle/loading/loaded/empty/failed(retry)) so every list gets the same four states the Android audit demands.
- Decode with tolerant models: every field added after the first release is optional (Gson on Android bypasses defaults; Swift `Decodable` should use `decodeIfPresent`) so older servers keep working.
- Writes mirror Android rules from the audit: close or navigate only after server success, block repeat taps, keep drafts on failure, say "check before retrying" on ambiguous network errors.
- Permissions: hide controls from `/me` `permissions` and `is_admin`; absent permissions means old behaviour.
- Accessibility: Dynamic Type to the largest size without clipping (Android found clipping at 150-200 percent), VoiceOver labels on icon buttons, Reduce Motion respected (`accessibilityReduceMotion`; no new infinite animations), dark mode, 390 pt width and iPad.
- Task board (26.10.80): checklist, subtasks, comments, reminder and repeat shown and cleared, status move via menu and drag (`draggable`/`dropDestination` or a long-press gesture), mirroring the Android sheet.

## 6. Offline and caching

Mirror Android: `URLCache` for GETs with a policy that never caches failed responses, cleared on account or server change (the Android bug in the audit). Show an offline banner from `NWPathMonitor`. No offline writes or sync queue in v1; stale-while-revalidate for lists only, and no credentials or secrets on disk, ever. Sensitive screens set the snapshot privacy cover (blur on app switcher) as Android sets FLAG_SECURE.

## 7. Test plan

1. `RivetCore` unit tests on Linux (`swift test` in a `swift:5.10` container, as the README describes), with fixtures from real responses; add decoding cases for old-server payloads (missing fields) and the new task fields.
2. App compile in CI on macOS runners (exists).
3. XCUITest smoke against a mock HTTPS API with fictional data (same approach as the Android QA mock): setup and certificate flow, login with and without 2FA, tickets list/detail, task sheet, error and retry states, Dynamic Type XXL, dark mode, iPad.
4. Manual device checklist (Blake): Face ID, self-signed pin flow on a real LAN server, push delivery, background/foreground token refresh, deep link from a notification, passkey if built, barcode scanner, 100 percent offline behaviour, TestFlight install on a clean device.
5. Security checks: no token or credential in logs, Keychain only, pin dropped on server change, ATS exceptions absent.

## 8. Apple developer and TestFlight requirements

- Apple Developer Program membership (99 USD/year) under the owning legal entity; an Apple ID with App Store Connect access; a macOS machine with current Xcode (or a hosted macOS CI runner) because Linux cannot build or sign.
- Bundle ID (e.g. the RivetIT identifier), certificates and provisioning profiles (automatic signing is enough for TestFlight), an APNs auth key, App Store Connect app record, privacy policy URL, App Privacy answers (credentials, contact info, diagnostics from crash reports), export-compliance answer (standard HTTPS: exempt encryption), screenshots, support URL.
- TestFlight: internal testers need no review; external testing needs Beta App Review. Builds expire after 90 days.
- App Review risks: a self-hosted-server app needs a working demo server and credentials in the review notes; the self-signed-certificate pinning flow and Face ID text must be explained; the app is a client for an admin's own server, so describe that clearly.
- Entitlements: Push Notifications, Associated Domains (only if passkeys), Keychain.

## 9. Work breakdown estimate

Assumes one developer with a Mac, the existing `ios/` code as the base, and no scope growth. Days are working days.

| Item | Estimate |
|---|---|
| Set up Mac/CI signing, run existing app on Simulator against a mock, fix compile/runtime defects found | 3-5 |
| Device pass: certificate pin flow, Face ID lock, scanner | 2-3 |
| Project task features (checklist, subtasks, comments, reminders, drag) | 4-6 |
| Worksheets and outtakes (create, fill, sign with signature canvas) | 5-7 |
| Remaining reports, contract detail, KB rich text | 3-5 |
| Credentials reveal (biometric challenge flow) | 2-4 |
| Push (Firebase, APNs key, tap routing, optional server `apns` block) | 3-4 |
| Ticket attachments (photo picker, upload) | 2-3 |
| Passkeys (incl. apple-app-site-association story) | 4-8, optional |
| iPad split layouts | 3-5 |
| Accessibility, Dynamic Type, dark mode polish | 3-4 |
| XCUITest suite + mock server | 3-4 |
| TestFlight, App Store metadata, review notes, fixes | 3-5 |
| Catalog/approvals/employee views (new on both platforms) | 6-10, only if wanted |

Rough total for TestFlight parity with Android, excluding passkeys and the new-feature screens: about 35-55 working days (7-11 weeks). A minimal first TestFlight (device-verified core: sign in, tickets, dashboard, notifications with push) is plausible in about 3-4 weeks. These are estimates, not commitments, and the largest uncertainty is how many runtime defects the never-run SwiftUI code has.

## 10. Decisions needed from Blake

1. Developer account owner and bundle ID; who has a Mac.
2. Push route: Firebase (recommended) or direct APNs.
3. Passkeys in v1 or later.
4. Whether catalog, approvals, employee and LMS screens are in scope for either mobile app.
5. Rename the Swift `RivetCore` package to avoid clashing with the PHP RivetCore.

## 11. Unverified

Everything above about the existing iOS code comes from its README and a file listing, not from building it. No endpoint was called, and the passkey, push and Keychain notes are design intent, not tested behaviour.
