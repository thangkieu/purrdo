#!/usr/bin/env bash
# Runs on the emulator with the debug build installed: the signed release must install over it
# without an uninstall, and open. Uses a throwaway key, so it needs no secrets.
# usage: test-release-update.sh <debug.apk> <release.apk>
set -euo pipefail
debug=$1 release=$2
app=com.thangkieu.tick
work=$(mktemp -d)
export PURRDO_KEYSTORE_PASSWORD=throwaway
keytool -genkeypair -keystore "$work/test.jks" -storetype PKCS12 -storepass throwaway -alias purrdo \
  -keyalg RSA -keysize 2048 -validity 1 -dname "CN=Purrdo CI test"
"$(dirname "$0")/sign-release.sh" "$release" "$work/test.jks" "$work/signed.apk"

first_install() { adb shell dumpsys package $app | grep -m1 firstInstallTime; }
before=$(first_install)
adb install -r "$work/signed.apk"
after=$(first_install)
echo "before: $before / after: $after"
[ -n "$before" ] && [ "$before" = "$after" ] || { echo "The app was reinstalled, not updated"; exit 1; }

adb logcat -c
adb shell am start -W -n $app/.MainActivity
sleep 6
adb shell pidof $app || { adb logcat -d | grep -A 30 "FATAL EXCEPTION" | head -60; echo "The release build did not stay open"; exit 1; }

if adb install -r "$debug"; then echo "The old key can still replace a release"; exit 1; fi
echo "Release update works, and the old key can no longer replace it"
