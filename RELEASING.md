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
