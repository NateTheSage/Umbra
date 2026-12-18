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

## Updating dependencies

Every dependency is pinned by SHA-256 in `gradle/verification-metadata.xml`: Gradle refuses
any artifact whose checksum doesn't match. After changing a dependency (by hand or by merging
a Dependabot pull request, whose CI fails until this is done), regenerate the file and
review the diff:

```bash
./gradlew --write-verification-metadata sha256 assembleDebug assembleRelease testDebugUnitTest lintDebug
```

Run it on Linux (as CI does). `aapt2` has one artifact per operating system; when the
Android Gradle Plugin changes, add the `-osx` and `-windows` jars' checksums too (download
them from Google Maven and `sha256sum` them), or builds on macOS and Windows will fail
verification.

Only new or changed versions should appear in the diff. A changed checksum for a version
that was already listed means the artifact itself changed: stop and investigate.

CI also scans the pinned dependencies for known vulnerabilities (OSV-Scanner).

## Reproducible builds

The release APK is reproducible: two clean builds of the same commit are byte-identical
(checked on one machine; across machines and paths, not yet). Git details are left out of
the APK (`vcsInfo.include = false`), and dependency metadata is disabled
(`dependenciesInfo`), so a build from a source archive matches a build from a checkout.
