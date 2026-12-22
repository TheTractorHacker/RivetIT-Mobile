#!/usr/bin/env bash
# Installs the MINIFIED release build on a running emulator, then drives it (release-smoke.py).
# Debug builds are not shrunk, so R8 faults only show up here: WorkDatabase's constructor stripped
# (v0.9.8 crashed at launch) and the server's error messages lost (up to v0.9.9).
#
#   scripts/release-smoke.sh [path-to-app-release-unsigned.apk]
#
# Needs: ANDROID_HOME with build-tools, python3, openssl, a booted Android 14+ emulator.
# It UNINSTALLS the app from that device first.
set -euo pipefail
cd "$(dirname "$0")/.."

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
ADB="${ADB:-$(command -v adb || echo "$SDK/platform-tools/adb")}"
BT="$(ls -d "$SDK"/build-tools/* 2>/dev/null | sort -V | tail -1)"
APK="${1:-app/build/outputs/apk/release/app-release-unsigned.apk}"
PKG=com.foleyit.itflow.internal
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT

[ -f "$APK" ] || { echo "No release APK at $APK (run ./gradlew assembleRelease first)"; exit 2; }
"$BT/zipalign" -f 4 "$APK" "$TMP/aligned.apk"
# Throwaway signature: this only proves the build works, it is never published.
"$BT/apksigner" sign --ks app/debug.keystore --ks-pass pass:android --key-pass pass:android \
  --out "$TMP/signed.apk" "$TMP/aligned.apk"

"$ADB" wait-for-device
"$ADB" uninstall "$PKG" >/dev/null 2>&1 || true
"$ADB" install -r "$TMP/signed.apk" >/dev/null
ADB="$ADB" python3 -I scripts/release-smoke.py
