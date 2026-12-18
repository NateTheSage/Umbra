# Releasing

Releases are built, signed and published by `.github/workflows/release.yml` when a tag `v<versionName>` is pushed.

## One-time setup

1. On a computer you trust (not a CI or cloud machine), run:
   ```bash
   scripts/generate-release-key.sh
   ```
   It creates `stealth-revived-release.jks` and prints the values below. Back up the file and its password offline, in two places. If you lose them, existing installs can never update; if they leak, others can ship updates that look like yours.
2. In GitHub, create an Environment named `release` (Settings > Environments). Optionally restrict it to tags matching `v*` and require your approval.
3. Add these as **Environment secrets** of `release`:
   - `STEALTH_KEYSTORE_BASE64`: `base64 -w0 stealth-revived-release.jks` (macOS: `base64 -i …`)
   - `STEALTH_KEYSTORE_PASSWORD`
   - `STEALTH_KEY_PASSWORD` (same as the keystore password for PKCS12 keys)
   - `STEALTH_KEY_ALIAS`
4. Add the repository **variable** `STEALTH_CERT_SHA256` with the printed fingerprint. The workflow refuses to publish an APK signed with any other certificate.
5. Put the same fingerprint in the README.

## Each release

1. Bump `versionCode` and `versionName` in `buildSrc/src/main/kotlin/Config.kt`.
2. Add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`. It becomes the release notes.
3. Commit, then tag and push:
   ```bash
   git tag v2.3.1-r1 && git push origin v2.3.1-r1
   ```
   The tag must equal `v` + `versionName`, or the workflow stops.

A version name containing `alpha`, `beta` or `rc` is published as a pre-release. Obtainium hides those unless "include prereleases" is on.

## Local signed builds

Create a git-ignored `keystore.properties` in the repository root:

```
storeFile=/absolute/path/to/stealth-revived-release.jks
storePassword=…
keyAlias=stealth-revived
keyPassword=…
```

Then run `./gradlew assembleRelease`. Without the file or the `STEALTH_*` environment variables, release builds are produced unsigned.
