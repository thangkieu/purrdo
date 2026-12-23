#!/usr/bin/env bash
# Signs a release APK with the private release key.
# usage: PURRDO_KEYSTORE_PASSWORD=... sign-release.sh <in.apk> <release keystore> <out.apk>
#
# Purrdo builds up to 1.1 were signed with keystore/tick.keystore. That key signs a handover to the
# release key (APK key rotation), so a release installs over those builds and keeps the tasks:
# Android 13 and newer switch to the release key, Android 12 and older keep checking the old one.
set -euo pipefail
in=$1 keystore=$2 out=$3
root=$(cd "$(dirname "$0")/../.." && pwd)
tools=$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

old=(--ks "$root/keystore/tick.keystore" --ks-key-alias tick --ks-pass pass:android)
new=(--ks "$keystore" --ks-pass env:PURRDO_KEYSTORE_PASSWORD)
"$tools/apksigner" rotate --out "$work/lineage" --old-signer "${old[@]}" --new-signer "${new[@]}"
"$tools/apksigner" sign --lineage "$work/lineage" --out "$out" "${old[@]}" --next-signer "${new[@]}" "$in"
"$tools/apksigner" verify --verbose --print-certs "$out"
