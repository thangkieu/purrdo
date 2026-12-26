# Releasing Purrdo

| | Tag | GitHub release | File |
|---|---|---|---|
| Version | `v1.4.0` | normal, marked Latest | `purrdo.apk` |
| Test version | `v1.4.0-beta.1` | pre-release | `purrdo.apk` |

The version name is the tag without the `v`. `versionCode` is the Build workflow's run number, so it
goes up with every build. Don't rename or replace `build.yml` without starting above the last number.

A push to main only builds and tests the app. The APK from that run is on its Actions page, as
`purrdo-apk`.

## Make a release

1. Optional: add `.github/release-notes/v1.4.0.md`.
2. Tag the commit on main and push the tag:

   ```
   git tag v1.4.0
   git push origin v1.4.0
   ```

GitHub Actions tests the app, signs the release build and publishes it.

The same run also builds the Mac app and adds `purrdo-mac.dmg` (Macs with an Apple chip) and
`purrdo-mac-intel.dmg` (older Macs with an Intel chip) to the release.

## The Mac app

It isn't signed with an Apple Developer ID, so macOS stops it the first time:

1. Open the DMG and drag Purrdo to Applications.
2. Open Purrdo. macOS says it can't check it. Click Done.
3. Go to System Settings > Privacy & Security, scroll down and click Open Anyway next to Purrdo.

A new version may ask for this again. Talking and video covers aren't on the Mac yet.

Closing the window keeps Purrdo in the menu bar, so reminders still ring. After you quit it (Cmd+Q), the
Mac opens it again in the menu bar when a reminder is due, unless you turn that off in Settings. For that Purrdo keeps
`~/Library/LaunchAgents/com.thangkieu.tick.reminders.plist`, which macOS may list under Login Items as "sh". Purrdo has
to be in Applications for this, not opened from the DMG.

For Google Drive sync it needs its own client, once:

1. In Google Cloud, in the same project as the phone app, go to APIs & Services > Credentials and choose
   Create credentials > OAuth client ID > Desktop app.
2. In this repository's Settings > Secrets and variables > Actions, add `PURRDO_GOOGLE_CLIENT_ID` and
   `PURRDO_GOOGLE_CLIENT_SECRET` from it.

It has to be the same project, because the phone and the Mac can only see each other's files in Drive when Google
counts them as one app.

## Set up the signing key (once)

Do this on your own computer. `keytool` comes with Java and with Android Studio.

1. Make the key. It asks for a password:

   ```
   keytool -genkeypair -keystore purrdo-release.jks -storetype PKCS12 -alias purrdo -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Purrdo"
   ```

2. Back up `purrdo-release.jks` and its password, for example in a password manager. If you lose
   them, no phone can be updated without uninstalling the app. Never commit the file.
3. In the repository's Settings > Secrets and variables > Actions, add:
   - `PURRDO_KEYSTORE_BASE64`: the output of `base64 < purrdo-release.jks`
   - `PURRDO_KEYSTORE_PASSWORD`: the password
4. For Google Drive backup, add the key's SHA-1 to Google Cloud as another Android client for
   `com.thangkieu.tick`, and keep the old one. The release run's summary shows the SHA-1.

## How the key change works

Builds up to 1.1 were signed with `keystore/tick.keystore`, which is in this repository and still signs
test builds. That key signs a handover to the release key, so releases install over older builds and
keep the tasks. Keep the file: every release needs it for the handover. On Android 13 and newer, a
build signed with the old key, such as one from the Actions page, can't replace a release.
