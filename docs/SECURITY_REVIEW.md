# Security and privacy review

Date: 2026-12-18 · Scope: the whole app at commit `919b77e` (upstream 2.3.1 plus this fork's
changes through Phase 3). Method: source review of network configuration, manifest and
intents, link handling, HTML rendering, storage and backups, logging, the new Reddit token
layer, the Redlib source and the media hosts. No dynamic testing on a device yet (see the
2026-12-22 addendum for testing since).

Severity: **High**: easy to trigger, real harm. **Medium**: real exposure under ordinary
use. **Low**: needs unusual conditions or has small impact. **Info**: hardening or a
decision to record.

Each finding names the phase that should fix it (see `MODERNIZATION_PLAN.md`). Fixed findings are marked;
the rest are open.

## Summary

| ID | Severity | Finding | Fix in |
|---|---|---|---|
| S-01 | High | A link with a non-web address crashes the app when tapped | **Fixed** |
| S-02 | Medium | Cleartext HTTP allowed to redgifs.com and i.imgur.com | **Fixed** |
| S-03 | Medium | Android backups upload history, saved posts and settings | **Fixed** |
| S-04 | Medium | "Redlib only" still loads media from Reddit, exposing the IP | **Fixed** |
| S-05 | Medium | Backup export is unencrypted JSON | **Fixed** |
| S-06 | Medium | Download notifications show the image on the lock screen | **Fixed** |
| S-07 | Low | Redgifs URLs can inject HTTP headers into later media requests | **Fixed** |
| S-08 | Low | Crash logs kept forever on external storage | **Fixed** |
| S-09 | Low | Names from deep links reach URL paths unchecked | **Fixed** |
| S-10 | Low | A Redlib instance can make the app fetch any URL | **Fixed** |
| S-11 | Low | HTTP Redlib instances (LAN, .onion) are accepted but can't work | **Fixed** (.onion); LAN needs HTTPS |
| S-12 | Low | Error logging stays in release builds | **Fixed** |
| S-13 | Info | Local data relies on Android's storage encryption | **Options added** |
| S-14 | Info | No screenshot / recent-apps protection option | **Fixed** |
| S-15 | Info | Anonymous token and device identity: handled; residual linkability | **Fixed** (optional rotation) |
| S-16 | Info | Supply chain: good start, verification metadata missing | **Fixed** |
| S-17 | Info | Exported activity accepts deep links from any app | Covered by S-09 |
| S-19 | Medium | Repeated comment IDs from a source crash the post screen (Compose) | **Fixed** |
| S-20 | Low | Navigation's deep-link extras from other apps reach the navigation host | **Hardened** (not reproduced) |
| S-21 | Low | An invalid privacy-enhancer instance crashed every matching link tap | **Fixed** |
| S-22 | Info | Debug builds export two test-helper activities from Compose libraries | Accepted |
| S-23 | Info | Copied diagnostics and crash logs aren't marked sensitive on the clipboard | **Fixed** |
| S-24 | Info | Privacy-enhancer lists point to shut-down services | **Fixed** |
| S-25 | Low | Release/issue script put the forge token on curl's command line | **Fixed** |
| S-26 | Info | Guava 33.3.1 in the APK has a deserialization advisory (not reachable) | **Fixed** |
| S-27 | Info | Build-tool advisories would fail the OSV scan on every run | Accepted (expires) |
| S-28 | Info | A self-hosted runner executes pull-request code | Documented |
| S-29 | Info | About screen linked a credit over plain HTTP | **Fixed** |
| S-18 | Info | Impersonating the official app is a terms-of-service risk | Decision recorded |

---

## S-01 · High · A link with a non-web address crashes the app when tapped

**Where:** `util/LinkHandler.kt` (`handleLink` → `openLink` → `openBrowser`),
`ui/base/BaseFragment.kt` (`openRedditLink`).

**Issue:** Links in posts, comments and sidebars that aren't `http(s)` fall through to
`openBrowser`, which hands them to Custom Tabs (`startActivity`) without checking the scheme
and without catching `ActivityNotFoundException`. Examples:
- Reddit's own relative links that aren't `/r/…` or `/u/…`, very common in sidebars:
  `/message/compose/?to=/r/…`, `/wiki/…`, `/search?q=…`. With no scheme, no app handles
  them, so the app crashes.
- `javascript:…`, `file:///…` (FileUriExposedException), unknown schemes: crash.
- `content://reddit/…`, `tel:`, `market:` and other app schemes are passed on to whatever
  app handles them.

**Impact:** Anyone who can post a comment can make the app crash for every reader who taps
the link. No code runs (there is no WebView), but it is an easy, repeatable denial of service.

**Status: fixed.** `LinkUtil.normalizeLink` resolves Reddit-relative and scheme-less
links, keeps the in-app `/r/…` and `/u/…` forms, and refuses everything that isn't http,
https or mailto. `LinkHandler.openBrowser` only opens http(s) and catches
`ActivityNotFoundException`; mailto opens the mail app. Covered by `LinkSafetyTest`.

**Original fix proposal:** In `LinkHandler`, resolve Reddit-relative paths against `https://www.reddit.com`.
Then allow only `http` and `https` (perhaps `mailto:` with a confirmation), drop everything
else with a short message, and wrap `startActivity` / `launchUrl` in
`try { … } catch (ActivityNotFoundException)`. Add tests for these link shapes.

## S-02 · Medium · Cleartext HTTP allowed to redgifs.com and i.imgur.com

**Status: fixed.** `network_security_config` forbids cleartext everywhere; `HttpsUpgrade` upgrades http media URLs in the image loader, the generic client and the video player; ExoPlayer no longer follows HTTPS→HTTP redirects.

**Where:** `res/xml/network_security_config.xml`.

**Issue:** `cleartextTrafficPermitted="true"` for `redgifs.com` (with subdomains) and
`i.imgur.com`. Any `http://` link to these hosts is fetched unencrypted. The viewer upgrades
some links (`String.https`), but thumbnails and other paths don't go through it.

**Impact:** Anyone on the network path (public Wi-Fi, a hostile VPN) can see what media is
viewed, including NSFW, and can replace it.

**Fix:** Remove the `domain-config`. Upgrade every media URL to HTTPS in one place (a Coil
and ExoPlayer interceptor) instead of relying on each call site.

## S-03 · Medium · Android backups upload history, saved posts and settings

**Status: fixed.** Cloud backup excludes the database, DataStore and shared preferences. Device-to-device transfer keeps them, except the Reddit token file. Android 11 and older (one rule set) exclude them entirely.

**Where:** `AndroidManifest.xml` (`allowBackup="true"`), `res/xml/backup_rules.xml`,
`res/xml/data_extraction_rules.xml`.

**Issue:** Only the encrypted Reddit token file is excluded. The Room database
(subscriptions, saved posts and comments, viewing history, profiles) and the preferences
(including Redlib instances) go to Google Drive backup and to device-to-device transfer.

**Impact:** For a privacy-focused client, a copy of what you read and subscribe to sits in
your Google account without you being asked.

**Fix:** Exclude `database/` and `datastore/` from `cloud-backup`, keeping
`device-transfer` if wanted, or set `allowBackup="false"`. The app's own export
(S-05) is the supported way to move data.

## S-04 · Medium · "Redlib only" still loads media from Reddit, exposing the IP

**Where:** `data/remote/api/redlib/RedlibUrls.kt` (by design), settings copy.

**Issue:** The Redlib source turns Redlib's media links (`/img/…`, `/vid/…`) back into
Reddit CDN links, so the app's media handling recognises them. In "Redlib only" mode, page
requests go to the instance, but images and videos still load from `i.redd.it`,
`v.redd.it` and `preview.redd.it`, so Reddit sees the phone's IP. The settings text said
"Reddit never sees your phone's IP".

**Status: fixed.** The wording was corrected first. Then `RedlibMediaProxy` was added:
an OkHttp interceptor on the image, media and download clients (Media3 now plays through
OkHttp) that rewrites Reddit CDN requests to the instance's proxy routes
(`RedlibUrls.toInstance`, the inverse of `toReddit`). Posts keep their Reddit media URLs,
so media type detection is unchanged, and posts from Reddit's own API are proxied too.
Settings → Redlib has separate switches for images and videos (an earlier single setting
carries over to both). Unset means on in "Redlib only" mode. When it's on, Reddit media the instance can't carry is refused, not
fetched directly. Not verified against a live instance yet.

**Fix:** Add "Load media through the instance". Keep the instance's `/img`, `/vid`,
`/hls` and `/preview` URLs, and teach `PostData.mediaType` and the media viewer to recognise
them. Make it the default in "Redlib only" mode.

## S-05 · Medium · Backup export is unencrypted JSON

**Status: fixed.** `BackupCrypto`: optional passphrase on export, AES-256-GCM with the
header as associated data, key from PBKDF2-HMAC-SHA256 with 600,000 iterations and a
random salt. PBKDF2 is implemented on HmacSHA256 because `PBKDF2WithHmacSHA256` needs
API 26; it is checked against the RFC 7914 test vectors. Restore detects encrypted files
and asks for the passphrase. Files over 50 MB are refused before parsing. The passphrase
is wiped after use. Plain JSON stays available by leaving the passphrase empty.

**Where:** `data/local/backup/StealthBackupManager.kt`, `ui/backup/*`.

**Issue:** The export writes subscriptions, profiles and saved items as plain JSON to a
location the user picks (often a cloud folder). An earlier plan draft assumed an encrypted
export; there is none.

**Fix:** Offer a passphrase. Encrypt with AES-256-GCM, a key derived with
PBKDF2-HMAC-SHA256 (≥ 600k iterations) or Argon2id, and a random salt and nonce, with a
format version header. Keep plain JSON as an explicit choice for interoperability. Import
must reject files over a size limit before parsing.

## S-06 · Medium · Download notifications show the image on the lock screen

**Status: fixed.** The download notification is `VISIBILITY_PRIVATE` with an image-free public version, so the picture only shows when the phone is unlocked.

**Where:** `data/worker/MediaDownloadWorker.kt` (BigPictureStyle, no visibility set).

**Issue:** The "download complete" notification shows the downloaded image as a big
picture. The visibility isn't set, so the lock screen follows the system setting, which
often shows full content.

**Impact:** NSFW or private images appear on the lock screen.

**Fix:** `setVisibility(VISIBILITY_PRIVATE)` with a `setPublicVersion` that has no image.
Never attach the picture for NSFW posts, and offer a setting to drop previews altogether.

## S-07 · Low · Redgifs URLs can inject HTTP headers into later media requests

**Status: fixed.** Headers only for `redgifs.com` and its subdomains, only plain token names, and set on a per-item data source instead of the shared factory.

**Where:** `ui/mediaviewer/MediaViewerAdapter.kt` (`bind`), `util/ExoPlayerHelper.kt`.

**Issue:** For any video URL whose host *contains* "redgifs" (`redgifs.attacker.example`
matches), every query parameter becomes an HTTP request header. The headers are set on the
helper's shared data source factory, so later videos in the same viewer get them too.

**Fix:** Match the host exactly (`redgifs.com` or a subdomain). Allow only the parameters
Redgifs actually needs. Set headers per media item instead of on the shared factory.

## S-08 · Low · Crash logs kept forever on external storage

**Status: fixed.** Logs go to internal storage (`files/crash`), the last 5 are kept, contents pass through `SourceDiagnostics.redact`, the old external folder is deleted at start, and the handler chains to Android's. "Copy last crash log" is in Sources & diagnostics.

**Where:** `util/FileUncaughtExceptionHandler.kt`.

**Issue:** Every crash writes a full stack trace to `Android/data/<app>/files/uncaught/`,
and files are never removed. On Android 7–9 any app with storage permission can read them.
Messages may contain subreddit names and URLs. The handler also calls `exitProcess(0)`,
which hides crashes from Android's own reporting.

**Fix:** Write to internal storage, keep the last few, redact with
`SourceDiagnostics.redact`, and let the user share them from Settings. Chain to the previous
default handler instead of `exitProcess`.

## S-09 · Low · Names from deep links reach URL paths unchecked

**Status: fixed.** `RedditNames` checks subreddit and user names, permalinks and more-children IDs at the router, before any source; invalid values are reported as 404.

**Where:** `res/navigation/*.xml` deep links (`content://reddit/subreddit/{subreddit}`,
`.*.reddit.com/r/{subreddit}`, …); `RedlibSource` (`encodedPath("/r/$subreddit/…")`);
`RedditApi.getPost` (`@Path(encoded = true) permalink`).

**Issue:** Subreddit and user names, and permalinks, from links and other apps' intents
are placed into request paths unchecked. Dot segments or encoded characters can steer a GET
to another path on the same host (Reddit's API with the anonymous token, or the user's
Redlib instance).

**Impact:** Small: GET requests only, same host, no secrets beyond the anonymous token.
Still worth closing.

**Fix:** Validate names (`^[A-Za-z0-9_+-]{1,50}$` for subreddits, `^[A-Za-z0-9_-]{1,30}$`
for users) and permalinks (`^/r/[^/]+/comments/[a-z0-9]+(/…)?$`) at the navigation boundary
and in the sources.

## S-10 · Low · A Redlib instance can make the app fetch any URL

**Status: fixed.** `RedlibParser.media` accepts only HTTPS URLs on Reddit's media hosts (redd.it, redditmedia.com, redditstatic.com); anything else is dropped. Outbound article links are unaffected.

**Where:** `RedlibParser` / `RedlibUrls.toReddit` keep absolute URLs that don't point at
the instance.

**Issue:** Thumbnails, icons and media URLs in a page are trusted. A malicious or
compromised instance can make the app load images from any server (tracking pixels), or
point "video" at any host.

**Fix:** Accept media only from the instance itself or from Reddit's media hosts; drop
anything else.

## S-11 · Low · HTTP Redlib instances (LAN, .onion) are accepted but can't work

**Status: fixed for .onion.** Settings → Proxy / Tor offers Tor through Orbot (SOCKS
127.0.0.1:9050), a custom SOCKS5 proxy, or a custom HTTP proxy. One `AppProxySelector` is
used by every OkHttp client: Reddit, Redlib, images, video (now OkHttp-based), downloads and
the token request. It waits for the saved setting before the first connection and never
falls back to a direct connection. With SOCKS, host names go to the proxy unresolved, so
DNS goes through Tor. The network security config allows cleartext only for `*.onion`.
Plain-HTTP LAN instances still can't work; use HTTPS on the LAN (the instance editor
accepts http only for .onion, .local and private IPs, and only .onion is permitted at the
network layer).

**Where:** `RedlibInstances.normalize` vs. the network security config.

**Issue:** `normalize` accepts `http://` for `.onion`, `.local` and private IPs. The
network security config blocks cleartext by default, so these instances fail with a
generic error.

**Fix:** Support `.onion` properly: an Orbot/SOCKS proxy setting (Phase 4 "Proxy / Tor")
plus `<domain includeSubdomains="true">onion</domain>` with cleartext. For LAN instances,
require HTTPS, or explain the limitation in the instance editor. Don't allow cleartext
broadly.

## S-12 · Low · Error logging stays in release builds

**Status: fixed.** R8 removes `android.util.Log` calls in release builds (`-assumenosideeffects` with `***` return types; checked in the release dex: no Log calls left).

**Where:** `data/remote/datasource/*DataSource.kt` (`Log.e(..., exception)`),
`PullToRefreshLayout`.

**Issue:** Exceptions, including request URLs with subreddit and user names, go to logcat
in release builds. Since Android 4.1 other apps can't read logcat, but `adb`, bug reports
and some OEM tools can.

**Fix:** R8 `-assumenosideeffects class android.util.Log { *; }` for release, and route
useful errors to `SourceDiagnostics` (already redacted, in memory only).

## S-13 · Info · Local data relies on Android's storage encryption

**Status: options added.** Settings → Privacy: "Remember read posts" (on by default) and
"Clear history and caches" (read posts in every profile, the image memory and disk caches,
the video cache). Saved posts and subscriptions are kept.

The Room database (history, saved items), Coil's image disk cache and the media cache are
stored unencrypted in the app sandbox. That is normal and protected by file-based encryption
on modern devices. Options for Phase 5: turn off history, clear caches on exit, and "panic
clear" (wipe history, caches and identity).

## S-14 · Info · No screenshot / recent-apps protection option

**Status: fixed.** Settings → Privacy → "Hide content in recent apps" sets `FLAG_SECURE` on
the main window and on every dialog window (media viewer, menus) through a fragment
lifecycle callback.

There's no option to set `FLAG_SECURE`, so content shows in the recent-apps preview and can
be screenshotted. Add an opt-in setting.

## S-15 · Info · Anonymous token and device identity

**Status: addressed.** Sources & diagnostics → "New identity automatically": never (default),
weekly or monthly. Checked at app start and when the setting changes. Identities saved
before their age was recorded count as old.

Handled well: the token, loid, session and device identity are AES-GCM encrypted with an
Android Keystore key, excluded from backups, never logged, and redacted in diagnostics
(tested). No user account or credentials are involved.

Residual: the random device ID is stable until the user resets it, so Reddit can link all
of a device's activity. Consider an "automatic new identity every N days" option. Keep the
manual reset.

## S-16 · Info · Supply chain

**Status: addressed.** `gradle/verification-metadata.xml` pins all 594 components by
SHA-256; a full build verifies cleanly. CI scans them with OSV-Scanner (action pinned by
SHA). Two clean release builds are byte-identical, and Git details are no longer embedded.
The update procedure is in `RELEASING.md`. Dependabot PRs need a checksum refresh before
CI passes.

Good: JitPack removed (all dependencies from Google Maven and Maven Central), GitHub Actions
pinned to commit SHAs, Dependabot, Gradle wrapper checksum pinned, release certificate
checked in CI.

Missing: `gradle/verification-metadata.xml` (checksum verification of every dependency),
an OSV/dependency vulnerability scan in CI, and reproducible-build settings for F-Droid and
IzzyOnDroid verification (Phase 4 table).

## S-17 · Info · Exported activity accepts deep links from any app

`MainActivity` is exported (it must be, as the launcher), and the navigation graph adds
VIEW intent filters for `*.reddit.com`, `redd.it` and `content://reddit/…`. Any app can open
a subreddit, user or post screen. That's navigation only, with no state change. Input
validation is covered by S-09.

## S-18 · Info · Impersonating the official app

The Reddit source presents itself as Reddit's Android app to get an anonymous token. That
is a terms-of-service and distribution risk, not a technical vulnerability. It was decided
knowingly (no Play Store; F-Droid-style repos and Obtainium) and is recorded in the plan.
Reddit can revoke it at any time; the source router and Redlib are the mitigation.

---

## Not issues (checked)

- No WebView. Post and comment HTML is rendered with `HtmlCompat.fromHtml` and **no
  image getter**, so body HTML can't load remote images or run scripts.
- No custom TLS trust managers, hostname verifiers or certificate overrides.
- No raw SQL with user input (Room queries; `execSQL` only in migrations with constants).
- PendingIntents are explicit and immutable (fixed in Phase 1); no runtime-registered
  receivers; no foreground services.
- The Media3 video cache has its own folder and is cleared off the main thread (fixed in
  Phase 1).
- Diagnostics are in memory only and redacted; "Copy report" contains no secrets (tested).

---

# Addendum 2026-12-19: Compose refactor and Phase 6

Scope: commits `b3629d0` (Compose, Settings and Sources), `f1d75a4` (post details comment
list), `4147f9d` (opening posts through Navigation) and the Phase 6 test and CI changes.
Method: source review of everything those commits changed, comparison with the code they
replaced, the release manifest and APK contents, plus tests written to reproduce each
finding. The Robolectric smoke test is the first run of the app's real screens; still no
device.

## S-19 · Medium · Repeated comment IDs from a source crash the post screen

*Introduced by the Compose refactor; fixed.* The comment list keyed each row by the
comment's name. Compose's lazy lists throw when a key repeats, while the old RecyclerView
tolerated it. IDs come from Reddit or from a Redlib instance, which is a third-party server
(or a user-added one): a Redlib page whose comments have no `id` attribute (a fork, a
template change, or a hostile instance) names every comment `t1_`, and Reddit's
`morechildren` occasionally returns a comment already shown. Either crashed post details
every time it opened. Fix: `CommentRow.rowsOf` gives repeated keys a `#2`, `#3`… suffix,
and the ViewModel finds rows by the comment object, not by recomputing the key. Test:
`CommentListTest.repeatedIdsFromASourceDoNotCrashAndStayDistinct` (fails with "Key "t1_" was
already used" without the fix).

## S-20 · Low · Navigation's deep-link extras from other apps reach the navigation host

*Not introduced by the refactor; hardened.* `MainActivity` is exported. Links (VIEW) and
shares (SEND) were already rebuilt as fresh intents, but any other intent was passed to the
navigation host unchanged, and Navigation reads its own `android-support-nav:` extras as an
explicit deep link: in principle, any app could open any screen with arguments of its
choosing (post details now takes a `PostEntity` or a thread link from its arguments). A test
sending both a hand-built and a `NavDeepLinkBuilder`-made intent did not reach post details,
so it was not reproduced; but nothing in the app guaranteed that. Fix: those extras are
removed before the navigation host is created, and an extras bundle that can't be read
starts the app clean. The app never sends itself such extras. Test: `ExternalIntentTest`.

## S-21 · Low · An invalid privacy-enhancer instance crashed every matching link tap

*Not introduced by the refactor; fixed while adding tests.* `LinkRedirector` built the
redirected URL with `HttpUrl.Builder.host(instance)`, which throws for a value that isn't a
host. A bad instance therefore crashed the app on every tap of a matching link. The rule is
now skipped instead. Test: `LinkRedirectorTest`, which also checks that the bundled patterns
match only their services' hosts (no `youtube.com.evil.example`). The one nested pattern,
`(.*\.)*medium\.com`, was timed by hand on hostile host names: no slowdown.

## S-22 · Info · Debug builds export two test-helper activities

`ui-tooling` (`PreviewActivity`) and `ui-test-manifest` (`ComponentActivity`) are debug-only
dependencies and are absent from the release manifest and APK (checked). In debug builds
both are exported. The app has no `@Preview` functions, so `PreviewActivity` can't show
anything. Accepted; don't hand out debug APKs (CI keeps them as 14-day artifacts).

## S-23 · Info · Copied diagnostics and crash logs aren't marked sensitive

"Copy report" and "Copy last crash log" put text on the clipboard without
`ClipDescription.EXTRA_IS_SENSITIVE`, so Android 13+ shows it in the copy preview and
keyboards may keep it in clipboard history. The report is redacted; a crash log may name
subreddits or posts. Unchanged by the refactor. **Fixed:** both are copied with the flag
(`sensitiveClip`), under the same key on Android 12 and older, where some keyboards honour
it. Test: `SensitiveClipTest` (Android 14 and 9).

## S-24 · Info · Privacy-enhancer lists point to shut-down services

The bundled `res/raw/instances.json` (upstream's) redirects Instagram to Bibliogram and
Reddit links to Teddit or Libreddit, all shut down, plus many Nitter instances that no longer
work. Following such a redirect fails or lands on whoever now owns the domain. The two
CloudTube entries were written with `https://`, so they weren't valid hosts at all (S-21).
**Fixed:** the lists now come from LibRedirect's maintained instance data, reduced to plain
HTTPS hosts by `scripts/update-privacy-instances.py`. Instagram uses Kittygram and
Proxigram, Reddit pages the app can't show go to Redlib, Wikipedia adds Wikimore, YouTube
Music keeps Hyperpipe, Medium adds LibMedium; LBRY/Odysee is gone (no frontend left). The
Twitter rule also matches `x.com`. `LinkRedirectorTest` checks that every bundled instance
is a usable host. Rules a user saved earlier keep their stored host (only relevant to a
restored backup, as the fork has its own app ID).

## Checked in the refactor, not issues

- Release manifest: no new components; Compose tooling and test manifests are debug-only;
  no schemas or test classes in the release APK.
- Comment and post HTML still goes through `RedditView` and `LinkHandler` (S-01's checks);
  Compose `Text` only shows plain strings (author, flair text, counts).
- Lazy-list view reuse: each `AndroidView`'s `update` rebinds text, link listener and both
  click listeners, so a reused view never acts on the previous comment.
- Settings: every confirmation dialog and every "only with an instance" / "only with NSFW"
  dependency of the old screen is kept (compared call by call).
- "Hide content in recent apps" covers the Compose screens (same window; no Compose popups
  or dialogs are used).
- No logging in the new code. The fake sources and the Hilt test runner live only in test
  source sets.
- CI: the job allowed to open issues runs only on schedule or by hand, never on pull
  requests; repository variables reach scripts through the environment, not expression
  substitution; every action is pinned by commit.

Also found while writing the smoke test (a crash, not a security issue): every post tap
crashed under Navigation 2.10, which rejects fragments added to its host by hand. Fixed in
`4147f9d`.

---

# Pre-release audit (2026-12-19)

Scope: everything since the Compose audit (rename to Umbra, translations, removal of the
2023 policy notice and unused resources, `forge.sh`), plus a fresh pass over the release APK
and the dependency tree. Method: release-manifest and dex inspection, a source sweep for
risky APIs, workflow review, OSV-Scanner with its offline database, and `forge.sh` run
against a local mock of the GitHub and Gitea APIs. Still nothing run on a device.

## S-25 · Low · Release/issue script put the forge token on curl's command line

**Where:** `.github/scripts/forge.sh` (new in this round, before it was ever run in CI).

The first version passed `-H "Authorization: token …"` as an argument. Command lines are
visible to every process on the machine, so on a shared self-hosted runner (the planned
Gitea setup) another job could read a token that can publish releases.

**Fixed:** the header reaches curl through a process-substitution file descriptor. Checked by
sampling `ps` during uploads: the old form showed the header, the new one doesn't.

## S-26 · Info · Guava in the APK had a deserialization advisory

Media3 brings Guava 33.3.1-android, affected by GHSA-xxph-c9ww-hj94 (huge allocation when
deserializing crafted `CompactHashMap` data). The app never uses Java serialization
(`ObjectInputStream` doesn't appear in the source), so it wasn't reachable. **Fixed** anyway:
a constraint in `app/build.gradle.kts` raises Guava to 33.8.0-android. No other advisory
matches a library on the release runtime classpath.

## S-27 · Info · Build-tool advisories would fail the OSV scan on every run

OSV-Scanner reads `gradle/verification-metadata.xml`, which also lists the Android Gradle
Plugin's, lint's and KSP's own libraries. Eleven advisories (Bouncy Castle 1.80.2, jose4j,
JDOM, HttpClient, commons-lang3, Okio 2, old Guava) match those, none of them on the release
runtime classpath. They run on the build machine with our own sources and keys as input.
**Accepted** in `osv-scanner.toml`, each with a reason and an expiry (2027-06-30) so they get
looked at again; a newer Android Gradle Plugin is the real fix.

## S-28 · Info · A self-hosted runner executes pull-request code

`ci.yml` runs on pull requests. On GitHub's hosted runners that's isolated; on a homelab
Gitea runner it means a stranger's pull request could run code on your network.
**Documented** in `RELEASING.md`: require approval for fork pull requests (or turn them off),
and keep the runner in a container or VM that holds nothing else of value.

## S-29 · Info · About screen linked a credit over plain HTTP

The Mono Icons credit opened `http://icons.mono.company/` in the browser. **Fixed:** HTTPS.

## Checked in this round, not issues

- Release manifest: only `MainActivity` is exported, plus AndroidX's WorkManager and
  profile-installer components, which are guarded by system permissions. The rename changed
  the custom broadcast actions to `io.github.natethesage.umbra.*`; the receiver stays
  unexported. Storage permission is limited to Android 9 and older. Backup rules and the
  network security config are unchanged.
- Release dex: no log calls (stripped by R8), no test runner, fakes or fixtures, no Room
  schemas. Robolectric only appears as library-internal strings.
- Source sweep: no WebView, no custom trust managers or hostname verifiers, no
  `Intent.parseUri`, no Java deserialization. The only SQL with string interpolation inserts
  two constants. `SecureRandom` for backup encryption. All three PendingIntents are immutable on every
  supported Android version.
- Removing the policy notice leaves an unused `policy_disclaimer_shown` key in DataStore,
  which holds nothing sensitive.
- Translations: all placeholders match English. Strings go through `getString` or `Text`,
  not HTML, so a translation can't inject markup.
- Workflows: no `${{ }}` expressions inside scripts; tokens are read-only except
  `issues: write` on the scheduled live checks and `contents: write` on the release job;
  signing secrets are scoped to the steps that use them; checkouts don't keep credentials.
  The Redlib-template check only reads git history from the clone and runs nothing from it.
- `forge.sh` builds every JSON body with `jq --arg`, so titles and changelog text can't break
  out of the request.

---

# Addendum 2026-12-22: testing on devices

A note on testing, not a new audit.

- **Phone:** the app has been run on a phone since 2026-12-20. That found the startup crash (OkHttp 5 and AndroidX Startup) and the crash on a reply with no post in it. Both are fixed, and neither is a security issue.
- **Emulator:** since 2026-12-22, CI runs the device tests on an Android 14 emulator. `ExternalIntentTest` passes there, so S-20's hardening holds on a real Android system, not only under Robolectric: navigation extras sent by another app are ignored.
- **Not reviewed:** these changes since the pre-release audit haven't had a security pass yet:
  - the error messages, including the VPN check through `ACCESS_NETWORK_STATE`;
  - the browser-like TLS source;
  - per-operation backoff;
  - the `CradleView` fix;
  - the CI diagnostics.

