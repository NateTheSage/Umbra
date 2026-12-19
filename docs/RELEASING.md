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
6. Optional, for the weekly live checks: the repository variable `STEALTH_REDLIB_INSTANCES`, a
   space-separated list of Redlib hosts that accept scripts (most public ones don't).

## Each release

1. Bump `versionCode` and `versionName` in `buildSrc/src/main/kotlin/Config.kt`.
2. Add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`, at most 500 characters
   (F-Droid's limit). It becomes the release notes; the workflow stops if it is missing or longer.
3. Move the `Unreleased` section of `CHANGELOG.md` under the new version and date.
4. Check that CI is green for the commit, including the emulator smoke test.
5. Commit, then tag and push:
   ```bash
   git tag v2.3.1-r1 && git push origin v2.3.1-r1
   ```
   The tag must equal `v` + `versionName`, or the workflow stops.

The workflow runs the unit tests (with the Robolectric smoke test), builds and signs the APK,
checks the signing certificate, and publishes:

- `stealth-revived-<version>.apk`: one APK for all devices. The app's native code is about
  70 KB, so per-ABI APKs would save nothing worth a second download to pick from.
- `stealth-revived-<version>-mapping.txt.gz`: the R8 mapping. Release builds are obfuscated;
  use it with `retrace` (Android SDK `cmdline-tools`) to read a stack trace from a user's crash log.
- `SHA256SUMS.txt` for both.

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

## Privacy enhancer instances

`app/src/main/res/raw/instances.json` comes from LibRedirect's instance list. Before a
release, refresh it and review the diff (the hosts are third-party data):

```bash
curl -sSLo /tmp/libredirect.json https://raw.githubusercontent.com/libredirect/instances/main/data.json
python3 -I scripts/update-privacy-instances.py /tmp/libredirect.json
```

Then update the commit in `THIRD_PARTY_NOTICES.md`.

## Checks that run without a release

- **CI** (every push and pull request): debug build, unit tests (including the smoke test on
  Robolectric), lint, the smoke test on an Android 14 emulator, and a dependency
  vulnerability scan.
- **Live checks** (`.github/workflows/live-checks.yml`, Mondays and on demand): Reddit's app
  API with the anonymous token, the Redlib instances in `STEALTH_REDLIB_INSTANCES`, whether
  Redlib's page templates changed since the parser fixtures were written, and the dependency
  scan again for new advisories. A failure opens an issue labelled `live-check` (or comments
  on the open one). Reddit often refuses GitHub's IPs, so confirm a Reddit API failure from a
  home connection before changing code.
