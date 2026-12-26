# RivetIT for iOS

Native iOS companion for [RivetIT](https://github.com/TheTractorHacker/RivetIT), mirroring the Android app screen for
screen. The design reference is [`docs/ios-mockup/index.html`](../docs/ios-mockup/index.html) (28 screens, light and dark).

- **UI:** SwiftUI, iOS 16+, iPhone and iPad.
- **Logic:** `RivetCore`, a Swift package with no UI dependencies (models, API client, certificate trust, permissions,
  deep links, formatting). It builds on Linux and macOS.
- **Project:** generated with [XcodeGen](https://github.com/yonaskolb/XcodeGen) from `project.yml`.

## Build

```sh
brew install xcodegen
cd ios
xcodegen generate          # creates RivetIT.xcodeproj (git-ignored)
open RivetIT.xcodeproj     # run on a simulator or device
swift test                 # RivetCore unit tests (also runs on Linux: docker run --rm -v "$PWD":/pkg -w /pkg swift:5.10-jammy swift test)
```

Set your own development team in Xcode to run on a device. The app talks to `<server>/api/v1/`; point it at your
RivetIT server (a self-signed certificate is supported, see below).

## What has and has not been verified

| Part | Status |
|---|---|
| `RivetCore` (models, API client, errors, permissions, deep links, dates, certificate reader) | **Built and unit-tested on Linux (44 tests).** Models are decoded from real responses of a RivetIT demo server. |
| SwiftUI app (`App/`) | **Compiles for the iOS Simulator** (Xcode 16, built in CI on every push; see `.github/workflows/ios.yml`). A CI step also launches it and uploads a first-launch screenshot. It has not been exercised against a real server in a simulator or on a device. |
| Certificate pinning / trust flow, Face ID lock, barcode scanner | Compile; behaviour untested on a device. |

## Screens (parity with Android)

Done: server setup with certificate confirmation, sign in (incl. authentication code), dashboard, side menu, tickets
(search, filters, saved views, open/closed), ticket detail, reply / internal note / time / status sheet, resolve,
create ticket, live chat, departments and department detail, assets and asset detail, barcode scanner, projects
(with task toggle), contracts, alerts, notifications, appointments (with create), reports hub + Overview report,
profile (account, password, app lock, theme), knowledge base, credentials list behind Face ID, global search.

Behaviour carried over from the Android app: permission-based hiding of menu items and write controls (`/me`
permissions), writes only close or change the screen after the server confirms, repeat taps are blocked while a
write is in flight, a failed write keeps what the user typed, an unconfirmed network write tells the user to check
before retrying, deep links are allow-listed, and `rivetit://tickets/157` style links wait until sign-in.

## Not in this build yet

- Passkey sign-in (the button is hidden).
- Revealing a credential's secret (needs the signed biometric-challenge flow the Android app uses).
- Worksheet and outtake create / fill / sign (the ticket shows their lists only).
- Report screens other than Overview (the rows say so).
- Real push (APNs) — needs a paid Apple Developer account. See *Notification alerts* below for the free substitute.
- Rich rendering of knowledge-base HTML (shown as text).
- Expiring-asset and per-report details, and iPad-specific split layouts.

## Notification alerts (free, not instant)

APNs push needs a paid Apple Developer account (and a Firebase key on the server), so the app does not use it. Instead
`App/Core/NotificationAlerts.swift` uses **Background App Refresh**: iOS wakes the app now and then, it reads
`GET /api/v1/notifications`, and raises a **local** notification for anything newer than the last one it saw. Tapping
an alert opens that ticket/screen (validated by `DeepLinks`). The "what is new" rules are in RivetCore
(`NotificationAlertPlan`) and unit tested.

Limits, by design of iOS: the wake-ups are scheduled by iOS, typically every 15 min to a few hours and less often if the
app is rarely opened; none happen with Background App Refresh or Low Power Mode off, or after the user force-quits the
app. Turn it on/off in Profile → Notification Alerts. Real-time push stays a follow-up (needs the paid account).

## Layout

```
ios/
  Package.swift          RivetCore package
  Sources/RivetCore/     models, APIClient, transport + certificate trust, logic
  Tests/RivetCoreTests/  unit tests (+ Fixtures.swift from real API responses)
  project.yml            XcodeGen definition of the app target
  App/                   SwiftUI app: Core/ (session, loaders), Design/, Navigation/, Screens/
```

## Signed builds for App Store Connect / TestFlight

CI always builds an unsigned `.ipa` (not installable on a device). The `signed` job in `.github/workflows/ios.yml` also builds a signed App Store `.ipa`, but only when these repository secrets exist (otherwise it skips itself):

| Secret | What it is |
|---|---|
| `APPLE_TEAM_ID` | Your 10-character Team ID (Apple Developer > Membership) |
| `ASC_KEY_ID` | App Store Connect API key ID (Users and Access > Integrations > Keys) |
| `ASC_ISSUER_ID` | The Issuer ID shown on that same page |
| `ASC_KEY_P8_BASE64` | The downloaded `AuthKey_XXXX.p8`, base64-encoded (`base64 -w0 AuthKey_XXXX.p8`) |

Create the key with the App Manager (or Admin) role. Xcode uses it to create and fetch the distribution certificate and provisioning profile (`-allowProvisioningUpdates`), so no `.p12` or profile is stored. Before the first upload, register the app in App Store Connect with bundle ID `com.foleyit.itflow.ios`.

When it runs: on every `v*` / `ios-v*` tag and on manual runs. The signed `.ipa` is attached to the release. It is uploaded to TestFlight only for `ios-v*` tags or a manual run with "upload" ticked. The build number is the workflow run number, so it always increases.

`ios/App/PrivacyInfo.xcprivacy` is the privacy manifest App Store Connect requires (UserDefaults, reason CA92.1; no tracking). The App Privacy answers in App Store Connect are yours to give.
