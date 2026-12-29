# RivetIT-Mobile

[![Build APK](https://github.com/TheTractorHacker/RivetIT-Mobile/actions/workflows/build.yml/badge.svg)](https://github.com/TheTractorHacker/RivetIT-Mobile/actions/workflows/build.yml)
![Platform](https://img.shields.io/badge/platform-Android-3ddc84)

The native Android companion for [RivetIT](https://github.com/TheTractorHacker/RivetIT), built with Kotlin, Jetpack Compose, and Material 3. This is the internal IT edition: it uses Departments in the UI and keeps the existing `client`/`client_id` API fields for server compatibility. Billing screens follow the connected server's module settings.

## Screenshots

Captured on a Pixel 7 (Android 36) against a demo server with fictional data.

<table>
<tr><td align="center" width="25%"><b>Sign in</b></td><td align="center" width="25%"><b>Dashboard</b></td><td align="center" width="25%"><b>Tickets</b></td><td align="center" width="25%"><b>Ticket detail</b></td></tr>
<tr><td><img src="docs/screenshots/01_login.png" width="100%" alt="Sign in"></td><td><img src="docs/screenshots/02_dashboard.png" width="100%" alt="Dashboard"></td><td><img src="docs/screenshots/03_tickets.png" width="100%" alt="Tickets"></td><td><img src="docs/screenshots/04_ticket_detail.png" width="100%" alt="Ticket detail"></td></tr>
</table>

<table>
<tr><td align="center" width="25%"><b>Departments</b></td><td align="center" width="25%"><b>Assets</b></td><td align="center" width="25%"><b>New ticket</b></td><td align="center" width="25%"><b>Projects</b></td></tr>
<tr><td><img src="docs/screenshots/05_departments.png" width="100%" alt="Departments"></td><td><img src="docs/screenshots/06_assets.png" width="100%" alt="Assets"></td><td><img src="docs/screenshots/07_create_ticket.png" width="100%" alt="New ticket"></td><td><img src="docs/screenshots/08_projects.png" width="100%" alt="Projects"></td></tr>
</table>

## Features

Tickets, public replies and internal notes, live chat, appointments, assets and barcode scanning, departments, credentials, projects, contracts, worksheets, knowledge base, alerts, notifications, search, reports, and optional billing modules.

## Install and setup

Download the signed APK from the latest [release](https://github.com/TheTractorHacker/RivetIT-Mobile/releases/latest). Test builds are available as artifacts of the [Actions workflow](https://github.com/TheTractorHacker/RivetIT-Mobile/actions/workflows/build.yml). Enter your RivetIT server URL, then sign in with a technician account. Source builds require Android SDK 36 and a valid `app/google-services.json` for Firebase push notifications; the checked-in file is only a placeholder.

The application ID remains `com.foleyit.itflow.internal` (`.beta` for debug builds) so existing installations can update without losing their local settings. The legacy Java/Kotlin package namespace and API route names are also retained for compatibility.

### Beta signing

Install betas only from this repository's own workflow runs. The beta (debug) build is signed with a private key when CI has these repository secrets, and with the public `app/debug.keystore` (password `android`) otherwise. Local builds and pull request builds always use the public key unless `BETA_KEYSTORE_*` is set. Beta APKs are still debuggable, so treat them as test builds.

Owner setup, once:

1. Create a new key, separate from the release key, and keep a backup outside the repository:
   `keytool -genkeypair -v -keystore beta.keystore -alias beta -keyalg RSA -keysize 4096 -validity 10000`
2. Add the secrets (each command after the first prompts for the value):
   `base64 -w0 beta.keystore | gh secret set BETA_KEYSTORE_BASE64`
   `gh secret set BETA_KEYSTORE_PASSWORD`, `gh secret set BETA_KEY_ALIAS`, `gh secret set BETA_KEY_PASSWORD`
3. Replace the beta fingerprint in the server's `assetlinks.json` with the new SHA-256 (`keytool -list -v -keystore beta.keystore -alias beta`).
4. Uninstall the old beta before installing the first one signed with the new key; Android will not update across keys.

The release job runs in the `production` environment. Under Settings, Environments, restrict it to `v*` tags, add a required reviewer, and keep the release signing secrets there rather than in repository secrets.

## Development

### Releasing

A `v*` tag builds a **draft** GitHub release with the signed APK. It is not public yet:

1. Download it: `gh release download vX.Y.Z -p '*release.apk'` (needs write access).
2. Install it over the previous release and check it.
3. Publish it: `gh release edit vX.Y.Z --draft=false --latest`.

Do not re-run the release job after publishing; it would turn the release back into a draft. `ios-v*` tags also make drafts.

`main` is the RivetIT-Mobile branch. Pushes run lint and unit tests and produce a beta APK. Version tags also trigger a signed release build when the repository's signing secrets are configured. Run local checks with `./gradlew :app:testDebugUnitTest :app:lintDebug`.

[Issue #9 screen audit](docs/issue-9-android-screen-audit.md) tracks UI review and device verification. The screenshots above were captured from a QA build (`./gradlew :app:assembleDebug -PqaScreenshots=true`), which is the only build that disables `FLAG_SECURE`.

RivetIT-Mobile is based on ITFlow and is not the official ITFlow app.
