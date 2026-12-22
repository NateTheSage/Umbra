# Umbra (formerly Stealth Revived) Modernization Plan

Status: draft v1 · 2026-12-18
Scope: bring Stealth back to a working, maintained, privacy-first Reddit reader, distributed via F-Droid-style repos and Obtainium (not Google Play).

> Basis: upstream Cosmos Apps Stealth (`gitlab.com/cosmosapps/stealth`, `master` = 2.3.1, `preview/3.0.0` = 3.0.0-alpha03).
>
> **Fork parity check (2026-12-18):** `github.com/everything-gripe/Stealth-For-Everything` has no commits of its own. Its `master` (`72841e4`) and `develop` (`fd436f5`, HEAD) are upstream commits from 2023-06-05 (release 2.2.1), and all 587 files are byte-identical to upstream tag `2.2.1`. Upstream has since added 19 commits on `master` (2.3.0: Android 14 startup fix, minSdk 23, NSFW scraping consent, monochrome icon; 2.3.1: Redgifs fix) and 72 on `preview/3.0.0`. **Upstream `master` 2.3.1 is therefore the latest code in this lineage and the correct base.** No `everything-gripe/Stealth` repository is publicly reachable.

---

## 0. Decisions already made

| Decision | Choice | Why |
|---|---|---|
| Base branch | Upstream `master` (2.3.1), **not** `preview/3.0.0` | 3.0 depends on the hosted Stealth API (`cosmosapps/stealth-api`, inactive since 2024-03) through `stealth-sdk-android`. 2.3.1 talks to Reddit directly and already has a pluggable source layer. |
| Primary Reddit access | Spoof the official Reddit Android app's OAuth on-device (same technique as Redlib) | Works without user setup. Returns the same Reddit JSON Stealth already parses. Each phone gets its own token and IP, so rate limits are per device, not shared across a public instance. |
| Distribution | Obtainium (GitHub Releases) first; own F-Droid repo; optionally IzzyOnDroid | The F-Droid main repo is likely to reject or flag a client that impersonates Reddit's app; don't depend on it. |
| Alternative front-ends | Redlib first-class; architecture open to others | Requested; also a useful fallback when Reddit tightens the spoof. |

---

## 1. Target architecture: content sources

Replace today's `CurrentSource` switch (Reddit JSON / old.reddit scraper / Teddit) with a list of sources, tried in order, that share one interface.

```
                 ┌──────────────────────────────┐
 UI / repos ───▶ │ SourceRouter                 │  per-request fallback chain,
                 │  (health, rate-limit aware)  │  user-ordered priority list
                 └──────┬───────┬───────┬───────┘
                        │       │       │
       ┌────────────────┘       │       └─────────────────┐
       ▼                        ▼                         ▼
 RedditOAuthSource       RedlibSource             LegacyJsonSource
 (oauth.reddit.com)      (HTML scraping,          (www.reddit.com/*.json,
  ├ SpoofedAndroidAuth    instance manager)         old.reddit scraper –
  ├ GenericWebAuth                                  last resort, may 403)
  └ UserClientIdAuth
```

### 1.1 `RedditOAuthSource` (new default)
Reuses the existing `RedditApi` Retrofit interface and Reddit JSON models with **only these changes**:
- Base URL `https://oauth.reddit.com/`. Swap the `.json` suffix in `JsonInterceptor` for a `raw_json=1` query parameter; keep the `.json` path suffix only where Redlib also uses it.
- New `RedditAuthInterceptor` adds `Authorization: Bearer …` plus the device header set.
- New `Authenticator` (OkHttp) handles a 401/403 by refreshing the token once and retrying.

**Token providers** (a `RedditTokenProvider` interface; the user can pick one in Settings; the default is automatic):

1. **SpoofedAndroidAuth** (default)
   - `POST https://www.reddit.com/auth/v2/oauth/access-token/loid`, Basic auth `<android client id>:`, JSON body `{"scopes":["*","email","pii"]}`.
   - Per-install device identity: random UUID used as `client-vendor-id` and `X-Reddit-Device-Id`. It's stored only on the device and can be reset in Settings.
   - Headers: `User-Agent: Reddit/Version <ver>/Build <build>/Android <n>`, `x-reddit-retry`, `x-reddit-compression`, `x-reddit-qos`, `x-reddit-media-codecs`.
   - Persist `x-reddit-loid` / `x-reddit-session` from the response and send them on refresh.
   - App-version list ships as a JSON asset. It can **optionally** be refreshed from a URL the user controls (default: the project's GitHub raw file), so a Reddit-side bump doesn't require an app release.
   - Refresh about 2 minutes before `expires_in`, using a coroutine scheduler rather than `runBlocking`.
2. ~~**GenericWebAuth**~~ *(dropped 2026-12-18)*: the `installed_client` grant with the web client ID now returns HTTP 401, and Redlib's own test for it is disabled.
3. ~~**UserClientIdAuth**~~ *(dropped)*: it needs a Reddit account to register a client ID, and this app uses no login at all.

**Rate limiting.** Read `x-ratelimit-remaining/reset/used` and show them in a debug panel. Throttle requests before hitting zero. Treat a 429, or a 403 with a policy body, as "rotate the token, then fall back to the next source."

**TLS fingerprint note.** The real Reddit Android app uses OkHttp, so OkHttp's handshake is the right fingerprint. Don't add a custom TLS stack. Do keep OkHttp current and leave HTTP/2 enabled.

**NSFW content.** Anonymous app tokens may hide some over-18 subreddits. Keep the existing `over18` consent flow. If the OAuth source returns a gated result, route that request to Redlib or the legacy source.

**Licensing.** Redlib is AGPL-3.0 and Stealth is GPL-3.0. Reimplement the flow from protocol observations rather than translating Redlib's code line by line, and credit Redlib in About. If any code is copied directly, the combined app's license needs a deliberate decision (GPLv3 §13 allows combining with AGPLv3 code).

### 1.2 `RedlibSource`
Redlib has **no JSON API**, so this is an HTML scraper (jsoup, already a dependency), modeled on `RedditScrapingSource` / `ui` scraper classes.

- **Pages to parse:** `/r/{sub}/{sort}`, `/r/{sub}/about` (sidebar), `/r/{sub}/search`, `/{permalink}` (post and comment tree), `/user/{u}`, `/search?type=…`, and pagination via the `after=` links.
- **Instance settings via request headers or cookies** (avoids persisting server-side preferences): `use_hls=on`, `show_nsfw=on`, `autoplay_videos=off`, `hide_hls_notification=on`, `fixed_navbar=off`. Theme and layout don't matter for parsing.
- **Scraper versioning.** Key parsers on Redlib's version (from the footer or `/info`). Keep fixture HTML from each supported Redlib version for tests.
- **Media URLs** come back as instance proxies (`/img/…`, `/vid/…`, `/hls/…`). A setting decides whether media also goes through the instance (more private) or directly to Reddit's CDN (faster).
- **Instance manager** *(revised 2026-12-18)*.
  - **Only instances the user adds are used**, in their order (last working one first, failing ones backed off). Public instances were tested from a script: one answered with an Anubis bot wall, another with a decoy page of generated text served as HTTP 200. Their operators turn away apps on purpose, so the app doesn't rotate through them by itself and doesn't pose as a browser.
  - A bundled snapshot of `redlib-org/redlib-instances` is offered as suggestions in Settings, next to the advice to self-host or use a friend's instance.
  - Every page is checked for Redlib's own markup before parsing, so a bot wall or decoy is treated as instance failure, never shown as content.
  - Requests send an honest user agent (`Umbra/<version> (Android; Redlib client)`) and Redlib's display settings as cookies, so nothing is stored on the instance.
- **Expected gaps vs. the OAuth source:** "load more comments" (Redlib renders a link to a deeper thread page; follow it), fewer sorting options on some pages, and no subreddit rules endpoint. The UI must handle a missing capability: sources declare a `Capabilities` set and the UI hides what isn't supported.

### 1.3 `LegacyJsonSource`
The current `RedditSource` + `RedditScrapingSource`, kept as the last fallback. It can be disabled.

### 1.4 Removed
- `TedditSource`, `TedditApi` and their preferences. Teddit is dead. Add a one-time preference migration so users who had it selected land on the automatic choice.
- The hard-coded Firefox 15 `USER_AGENT`. Each source supplies its own UA. The legacy source gets a current, rotating desktop UA.

### 1.5 Extensibility
`ContentSource` is a plain Kotlin interface with `capabilities`, `healthCheck()`, and the read methods. Adding another front-end later (e.g. a future Redlib JSON API, or a self-hosted `stealth-api`) is one class plus one registry entry.

---

## 2. Phases

Estimates assume one experienced Android developer. "Done when" is the exit criterion for each phase.

### Phase 0: Fork setup (2–3 days)
- [x] Fork parity check: Stealth-For-Everything = upstream 2.2.1 with no changes. Base on upstream 2.3.1 (done 2026-12-18).
- [x] New repo layout: `main` branched from upstream history, base tagged `upstream-2.3.1`. *(Pushed once a GitHub repo exists.)*
- [x] **New `applicationId`** and name, set in one place (`buildSrc/.../Config.kt`). Final values (2026-12-19): `io.github.natethesage.umbra` / "Umbra", version 3.0.0 (versionCode = major×10000 + minor×100 + patch = 30000). Icon tint not done yet. Upstream data moves over with the existing backup/restore screen (export in Stealth, import in the fork).
- [x] About page contact links configurable; upstream's email/GitLab/Matrix removed (buttons hidden while empty).
- [ ] Release signing key, generated and stored offline (`scripts/generate-release-key.sh`; **run by the maintainer on their own computer**). Publish its fingerprint in the README for Obtainium/AppVerifier.
- [x] GitHub Actions: `ci.yml` (build + unit tests blocking, lint non-blocking: 91 pre-existing MissingTranslation errors), `release.yml` (tag `v<versionName>` → signed APK, certificate pinned via `UMBRA_CERT_SHA256`, SHA256SUMS, GitHub Release). Single universal APK: the app has no native libraries, so per-ABI splits add nothing. Actions pinned to commit SHAs; Dependabot for actions. See `docs/RELEASING.md`.
- [x] `fastlane/metadata` refresh (en-US title, descriptions, changelog 30000; es-AR name).

**Done when:** the unmodified 2.3.1 code builds in CI under the new ID.

*Status 2026-12-18:* verified locally with the same commands as CI (JDK 17, SDK 33): debug build and unit tests pass; unsigned and signed (throwaway key, via the signing variables, then named `STEALTH_*`) release builds work; APK reports `com.cosmos.unreddit.revived`, versionCode 24, label "Stealth Revived". Not yet run on GitHub Actions or on a device. Remaining: GitHub repo, signing key and secrets, final app ID/name.

### Phase 1: Toolchain modernization (1.5–2 weeks)
Order matters. Do each step as its own PR with the app running at the end.

1. Gradle 7.5.1 → 8.x wrapper; Android Gradle Plugin 7.3 → 8.x; JDK 17 toolchain. Move `buildSrc/Dependencies.kt` to `gradle/libs.versions.toml`.
2. Kotlin 1.7.20 → 2.x (K2). Coroutines 1.4.1 → 1.9+ (big jump; watch `Flow` operator changes).
3. kapt → KSP for Room, Moshi and Hilt. Remove `dataBinding`, keep `viewBinding`. Check the few layouts using `<layout>` tags and convert them.
4. AndroidX bumps: core, appcompat, fragment, lifecycle, navigation (2.5 → 2.8+, safe-args), Room 2.4 → 2.6+ (verify migrations against `app/schemas`), Paging 3.1 → 3.3, WorkManager, DataStore, Material 1.7 → 1.12+.
5. ExoPlayer 2.18 → **Media3** (ExoPlayer + `media3-ui` + HLS/DASH). Package renames and `PlayerView` changes.
6. Coil 2 → 3 (new package names; OkHttp network fetcher); Retrofit 2.9 → 2.11+; OkHttp 4.12 / 5; Moshi 1.15; jsoup 1.18+.
7. `compileSdk`/`targetSdk` 33 → 35 (36 once stable in tooling). Adapt to:
   - Edge-to-edge being enforced (insets on every screen, toolbar/bottom nav).
   - Predictive back (`OnBackPressedCallback` everywhere; remove `onBackPressed` overrides).
   - Foreground-service type for `MediaDownloadWorker` if it uses `setForeground`.
   - The notification permission runtime flow (manifest entry exists; check the request UX).
   - 16 KB page-size alignment (check bundled native libs, mostly from Media3).
8. Replace third-party UI libs that are abandoned:
   - `com.drakeet.drawer` (unmaintained) → `DrawerLayout` or Material side sheet.
   - `TouchImageView` via JitPack → `subsampling-scale-image-view` or `Telephoto` (Compose) later.
   - Drop the JitPack repository if nothing else needs it (supply-chain hygiene).
9. Enable R8 full mode and fix the keep rules for Moshi codegen and Retrofit.

**Done when:** the app builds on current tooling, targets SDK 35, lint passes with no new baseline items, and the old features still work through the legacy source (or with mocked data where Reddit blocks).

**Status (done in code, not yet run on a device):**
- Gradle 9.9, AGP 9.5 (built-in Kotlin), Kotlin 2.5, KSP2, JDK 21 build / Java 17 bytecode, version catalog. `compileSdk` 37.1, `targetSdk` **36**, `minSdk` 24 (Navigation 2.10 requires it).
- kapt is gone: Room and Hilt use KSP; Moshi uses the MoshiX compiler plugin, because Moshi's KSP processor crashes under KSP2. Data binding was replaced by view binding plus `ui/common/ViewBinders.kt`.
- AndroidX, Material, Retrofit 3, OkHttp 5, Coil 3 and Media3 1.11 are all current. Room schemas are unchanged.
- TouchImageView and the drawer helper were **vendored** (MIT / Apache-2.0, see `THIRD_PARTY_NOTICES.md`) rather than replaced. That keeps behaviour identical and removes JitPack: every dependency now resolves from Google Maven or Maven Central. Replacing them is still an option during the Compose work.
- Target 36: the app already drew edge-to-edge, so insets now also include the display cutout. Predictive back is enabled; fragments already route back through `OnBackPressedDispatcher`. There is no foreground service, and the one native library (DataStore) is 16 KB aligned.
- R8 full mode is the AGP default. Release-build checks confirm that all 47 Moshi adapters keep their names and constructors, and that the API interfaces are present.
- Bugs fixed on the way: the video cache wiped the whole app cache (image and HTTP caches) on the main thread whenever the media viewer closed; download notifications shared one retry/cancel PendingIntent; notifications could throw when the permission was denied.
- Tests: 11 JVM/Robolectric tests (JSON parsing, the former data-binding layouts, the media viewer layouts).
- Left open: lint still reports 91 pre-existing `MissingTranslation` errors (the CI lint job is non-blocking); deprecation warnings remain (`bundleOf`, etc.); nothing has been run on a device or emulator yet.

### Phase 2: Working data again (2–3 weeks), *highest user value*
1. `ContentSource` interface, `Capabilities`, `SourceRouter` with fallback and per-source health/backoff. Remove the `runBlocking` in `CurrentSource` init and the other 12 call sites.
2. `RedditOAuthSource` with `SpoofedAndroidAuth` → then `GenericWebAuth` → then `UserClientIdAuth`.
3. Token persistence in an encrypted DataStore (see §3), refresh scheduling, `Authenticator` retry, rate-limit throttle.
4. `RedlibSource` scraper plus instance manager and settings UI.
5. Remove Teddit; migrate preferences.
6. Settings → "Sources" screen: drag to reorder, enable/disable, per-source status (last success, rate limit left, instance latency), "reset device identity."
7. Diagnostics screen (debug toggle): last N requests with source, status and latency, **with tokens redacted**. Users can copy it when reporting bugs.

**Done when:** feeds, posts and comments (including "more"), subreddit info, user pages and search all work on the OAuth source, *and* on Redlib with the documented capability gaps. Killing the OAuth source mid-session falls back without a visible error.

**Status 2026-12-18: all seven steps done in code; not yet run on a device.**
- **Settings → Redlib** (added after Phase 4): the instance list, "Use Redlib as a fallback" (whether Automatic tries Redlib at all), "Load images through Redlib" and "Load videos through Redlib". The switches are disabled until an instance is added.
- **Sources & diagnostics (steps 6 and 7)**, under Settings. A status for each source: last success, last failure with reason, pause countdown, the Reddit API rate limit, the anonymous identity (app and Android version only) and token validity, and each Redlib instance's health. Switches remove the legacy JSON and scraping fallbacks from Automatic. "Reset device identity" (with confirmation). A log of the last 100 source attempts (source, operation, outcome, duration), with "Copy report" for bug reports. Everything is in memory only, and error texts are redacted (tokens, loid and session values, device IDs). Instead of drag-to-reorder, the order stays fixed (app API → Redlib → legacy → scraper) with on/off switches: the order follows reliability, and a reorder UI would mostly let users make things slower. Easy to add later if wanted.
- **Redlib (step 4):** `data/remote/api/redlib/`. `RedlibSource` (HTML via jsoup, up to 3 of the user's instances per request), `RedlibParser` (listings, post page with nested comments, "More replies" sub-threads, subreddit sidebar, user page, post and subreddit search, Redlib's error page mapped to Reddit-style 403/404), `RedlibUrls` (media back to Reddit's CDN so the app's media handling works), `RedlibInstances`. Automatic order is now app API → Redlib → legacy JSON → scraper; a "Redlib only" choice keeps page requests off Reddit (media still comes from Reddit's CDN; see SECURITY_REVIEW.md, S-04). Settings: instance list editor with the public list as suggestions. Gaps: no user search, no top-level "load more comments", counts on user pages are totals only.
- The parsers are tested against **hand-written fixtures derived from Redlib's templates** (most public instances refuse scripts, and running a local Redlib binary wasn't possible here).
- **Live check against safereddit.com (2026-12-18, a Redlib fork):** subreddit feed with paging, subreddit info, a post with 124 top-level comments and "More replies" all parsed correctly from real pages. A real user page (fetched once, parsed offline) gave the right name, karma, avatar, created date, paging and 25 comments, and exposed one bug, now fixed: Redlib nests a `<div>` in a `<p>` for user-page comment bodies, so they came out empty. Under repeated requests the instance answered with HTTP 403 or its own "Reddit refused this request" / "Reddit rate limit exceeded" pages; these are correctly treated as instance failures. Search was rate-limited upstream throughout, so **search results parsing is still unverified on a real page**; listing parsing was made independent of where posts sit in the page to tolerate fork layouts.
- `data/remote/api/reddit/oauth/`: per-install `DeviceIdentity`, `RedditTokenFetcher` (loid endpoint, app client ID, no login), `RedditTokenManager` (lazy refresh 2 min before expiry; one shared refresh after a 401; rotation when the rate limit is low; 30 s cooldown after a failure), `RedditOAuthInterceptor` (API host, `raw_json`, shuffled app headers, redirects kept on Reddit with the token, `%2F` comment-route encoding), Keystore-encrypted DataStore excluded from backups. The planned coroutine refresh scheduler wasn't needed: lazy refresh on use does the same with no background work.
- `SourceRouter` replaces `CurrentSource`: Automatic = app API → legacy JSON → old.reddit scraper, falling back only on source failures, with per-source backoff. `ContentSource`/`Capabilities` is deferred to the Redlib step; for now the scraper's stubbed operations are skipped explicitly.
- Teddit removed, with a one-time preference migration. The settings picker is simplified.
- Tests: 37 new JVM tests (URL rewriting, token fetch/manager/interceptor against a mock server, router rules, migration) plus an opt-in live test (`UMBRA_LIVE_TESTS=1`).
- **Live result from a cloud data-center IP:** the token, subreddit feeds (paging, sorting) and subreddit info work. Post threads (with or without the `%2F` encoding), `/api/info`, user pages and search return Reddit's "blocked by network security" page, while feeds keep working with the same token, so the block is per route, not per token. Reddit judges data-center IPs more strictly, so **this must be re-run from a home or mobile connection** before deciding anything. If threads stay blocked there too, comments depend on the fallbacks (scraper, Redlib), which makes step 4 urgent.

### Phase 3: Media hosts (3–5 days)
**Status 2026-12-18: done in code; hosts not verified live** (the environment refused v.redd.it, api.redgifs.com and api.streamable.com). Gfycat removed (saved posts keep their type; tapping one offers the Internet Archive copy). Reddit video plays from its HLS playlist (video and audio together) with the MP4 as a silent fallback and as the download. Redgifs: token renewed after 20 h or when rejected, no more empty tokens, SD when there's no HD, current user agent. Streamable: `mp4-mobile` and schemeless URLs handled; plain `streamable.com` links detected. HTTP 451 gets a "not available in your region" message. Downloads share one OkHttp client and close responses. Not done: muxing audio into downloaded Reddit videos (needs Media3 Transformer), and an Imgur fallback via a Redlib media proxy (Redlib doesn't proxy Imgur). **To verify on a device:** HLS without query parameters, Redgifs token and media fetch, Streamable response shape, and whether Imgur's UK block really answers 451.

- [x] Delete Gfycat (shut down 2023): API, models, link detection. Redirect `gfycat.com` links to the Wayback Machine or show a "media no longer available" placeholder.
- [x] Reddit video: DASH/HLS through Media3, with audio (prefer the HLS playlist; it fixes the old audio issues).
- [x] Redgifs: re-check the temporary-token flow (fixed in 2.3.1; verify still OK) and force HTTPS.
- [x] Imgur: HTTPS only. Handle the regional block (e.g. UK) with a clear error message and an optional fallback through the Redlib media proxy. *(Message done; no fallback: Redlib doesn't proxy Imgur.)*
- [x] Streamable: verify the API still returns file URLs. *(Handled in code; live check still to do on a device.)*
- [x] Reddit galleries, `i.redd.it`, `preview.redd.it` and `external-preview` (signed URLs; don't strip their query parameters).
- [x] Shared media `OkHttpClient` (fixes per-download `OkHttpClient()` in `MediaDownloadWorker`). Downloads go to MediaStore; no storage permission needed on API 29+.

### Phase 4: Security & privacy hardening
> Findings to fix are listed in [`SECURITY_REVIEW.md`](SECURITY_REVIEW.md) (S-01 to S-18).

**Status 2026-12-18: done in code; not run on a device.** Fixed: S-01 to S-12, S-15, S-16 (see the review for each). Done from the table below: cleartext (none except `.onion`), backups (cloud backup gets nothing personal), secrets at rest (Keystore-encrypted token store, Phase 2), logging (stripped from release, verified in the dex), instance URL validation (HTTPS only; Redlib host checks), link handling (S-01), tracking parameters (stripped on share and copy), proxy / Tor (Orbot, SOCKS5, HTTP; fails closed), exported components (deep-link names validated, S-09), dependency hygiene (checksums, OSV scan), reproducible builds (byte-identical on one machine). Also: encrypted backup export (S-05), media through Redlib (S-04), private download notifications (S-06), optional identity rotation (S-15).
Not done: showing an instance's certificate issuer when it's added (trust on first use), and cross-machine reproducibility testing. S-13, S-14 and S-17 are Phase 5 options or accepted.
 (~1 week, partly parallel with Phase 2)
| Item | Change |
|---|---|
| Cleartext | Remove the `cleartextTrafficPermitted` domains; set `cleartextTrafficPermitted="false"` globally in `network_security_config.xml`. Allow cleartext only to user-added `.onion` / LAN instances, gated behind an explicit per-instance toggle. |
| Backups | `allowBackup="false"`, or `dataExtractionRules` excluding the token store and device ID. The in-app encrypted export stays the supported backup path. |
| Secrets at rest | Store the OAuth token, loid, session and device UUID in DataStore encrypted with an Android Keystore AES-GCM key. Don't use `EncryptedSharedPreferences`; it's deprecated. |
| Logging | Strip `Log.*` in release via R8 `-assumenosideeffects`. Never log headers. The diagnostics screen redacts. |
| Instance URLs | Validate the scheme and host and require HTTPS; block `file:`, `intent:`, `javascript:`; normalize IDNs. Reuse `LinkValidator` but tighten it. Show the certificate issuer on first add (trust-on-first-use display). |
| Link handling | Every outbound link goes through the existing privacy-enhancer redirect logic. Custom Tabs stay optional; offer "open in external browser" and "copy link." |
| Tracking parameters | Extend the existing privacy enhancer: strip `utm_*`, `share_id`, `rdt`, `$deep_link`, etc. from shared links. |
| Proxy / Tor | Settings: SOCKS5/HTTP proxy (OkHttp `proxy`), plus an "Orbot detected" quick toggle. Applies to all clients, image loader included. |
| Exported components | Audit the manifest; only `MainActivity` and the new link-handling filters are exported. Sanitize intents coming in from share sheets. |
| Dependency hygiene | Dependency verification metadata (`gradle/verification-metadata.xml`), Renovate/Dependabot, OSV scan in CI. |
| Reproducible builds | Pin the JDK/AGP, set `SOURCE_DATE_EPOCH`, and turn off build-time variable data, so F-Droid / IzzyOnDroid can verify the binaries. |

### Phase 5: Usability (3–6 weeks; can ship in pieces after 1.0)
**Status 2026-12-19, Step 1 partly done in code; not run on a device.**
Done: Reddit links opened or shared from other apps open in the app (bare domain, `/u/`, share links resolved through the app's client; unsupported pages go to a named browser so they can't bounce back), with a Settings shortcut to Android's "Open by default". A notice when Automatic falls back ("Reddit is limiting requests. Loaded through Redlib instead.", at most once per 3 minutes). Text size, "Hide content in recent apps" (S-14), "Remember read posts" and "Clear history and caches" (S-13). Accessibility: every lint accessibility issue fixed (labels for all icon buttons and status icons, decoration hidden from TalkBack, translatable descriptions).
Material 3 (2026-12-18): the theme now builds on `Theme.Material3.DayNight` with the old palette mapped onto the M3 color roles, and every default M3 changes (bar height, button/chip/text-field type and shape, dialog layout, surface tints, text and control colors) pinned to the old values. `ThemeRenderTest` draws all 80 layouts plus dialogs, sheets, snackbars, tabs and chips in light, dark and AMOLED; compared with the old theme, all 246 renders match except one deliberate fix (the snackbar action text in dark mode, which was a barely readable gray, is now white).
Dynamic color (2026-12-19): opt-in "Use wallpaper colors" switch in Settings, shown only on Android 12 and later; off by default, so the purple look stays unless chosen. The app's own colors are now theme attributes (`appColor*`, 87 references in layouts, drawables and styles moved over), so wallpaper colors reach every screen, not only the Material widgets. `ThemeOverlay.App.DynamicColors` maps them onto the wallpaper's Material 3 roles; AMOLED keeps pure-black surfaces on top of it. Snackbar and info-bar text follow the theme's "on" colors, so they stay readable when the wallpaper palette is light. With the switch off, all 249 light/dark/AMOLED renders are pixel-identical to the Material 3 commit; dynamic light, dark and AMOLED renders are added to `ThemeRenderTest`.
Compose (2026-12-19, Step 2 started early): Jetpack Compose added (BOM 2026.12.00, Material 3 1.5); release APK 5.3 → 6.2 MB. `StealthTheme` reads every color from the Activity's View theme, so Compose screens follow the fixed, wallpaper and AMOLED themes with no second palette to maintain. Moved: **Settings** and **Sources** (whole screens; dialogs stay as before), and the **post details comment list** (the post header and its media stay Views inside the list; rich comment text, flairs and awards are the existing views embedded with `AndroidView`). The comment tree's logic moved out of the adapter into the ViewModel and a tested `CommentTree`; this fixed a bug where restoring a collapsed thread dropped its last reply. `ComposeRenderTest` and Compose UI tests cover all three. Not moved: feeds, profile, search, media viewer, the privacy-enhancer settings (last screen using the preference library).
Not done yet: **two-pane tablet layout** (a navigation change best done with Compose in Step 2); touch-target size, contrast and TalkBack reading order, which need a device or emulator to check. German and Spanish translations are missing for about 200 strings.

Step 1 (in 1.0):
- Material 3 theming with dynamic color, an AMOLED-black option and adjustable font size.
- Open `reddit.com`, `old.reddit.com`, `np.reddit.com`, `redd.it` and configured Redlib host links in the app. Declare the intent filters without `autoVerify`; the user enables "open by default" from a settings shortcut. Also handle shared links.
- Accessibility pass: content descriptions, touch-target size, TalkBack order in post/comment lists, and contrast in all themes.
- Clear error states when a source is down ("Reddit is rate-limiting; using Redlib instance X").
- Tablet/foldable: two-pane list-detail for the feed and post.

Step 2 (post-1.0):
- Incremental Jetpack Compose migration, screen by screen, starting with Settings/Sources (new code), then post details/comments (biggest UX win), then feeds. Fragments host `ComposeView` while the migration is in progress.
- Comment-tree improvements: collapse by swipe or tap, jump to next top-level comment, "load more" inline.
- Offline: cache the last N feed pages and saved posts with Room.
- Optional per-profile keyword/domain/user filters (the profiles feature already exists; extend it).

### Phase 6: Testing & release (ongoing; ~1 week to set up)
**Status 2026-12-19: set up in code; the workflows have not run on GitHub yet (no repository).** *(They run there since 2026-12-21, all green since 2026-12-22; see the last section.)*
Tests: 177 unit tests (token layer, `SourceRouter` fallback and rate-limit pauses, Redlib parser on fixtures, link safety and incoming links, backup crypto, proxy, media hosts, Compose screens and the comment tree) plus:
- **Smoke test** (`app/src/sharedTest`): the real activity with fake sources (Hilt test module, no network), feed → post with comments → media viewer → back. The same test runs on Robolectric in every unit-test run and on an Android 14 emulator in CI. Writing it found a crash on every post tap (Navigation 2.10 rejects the fragments upstream added by hand), now fixed.
- **Room migrations**: every path from schema 1 (rebuilt from upstream's history) to 4. The schema hasn't changed since upstream 2.3.1.
- **Privacy-enhancer rules**: the bundled patterns match their services and no lookalike hosts.
Weekly live checks (`live-checks.yml`): Reddit app API, Redlib instances from a repository variable, Redlib template drift against the commit the fixtures were written from (instead of fixture sets per Redlib version; the parser handles the known variations), and the dependency scan. Failures open an issue.
Release: unit tests before signing, changelog file required (≤ 500 characters), one universal APK named `umbra-<version>.apk` (native code is ~70 KB, so no per-ABI split), the R8 mapping, and checksums. `CHANGELOG.md` and the versionCode 30000 notes describe the fork's first release.
Not done: running the workflows on GitHub, choosing the version number scheme and the final app ID/name before the first public tag.

- Unit tests: token providers (mock web server), `SourceRouter` fallback, rate-limit logic, URL validator, privacy-enhancer rules.
- Redlib parser tests on stored HTML fixtures, one set per supported Redlib version. A scheduled CI job (weekly) fetches live pages from a few instances and opens an issue when parsing fails.
- Reddit OAuth contract test (scheduled, live, allowed to fail): gets a token, loads `/r/popular`, and reports. It catches Reddit-side changes early.
- Room migration tests from the 2.3.1 schema onward.
- One instrumented smoke test (feed → post → media viewer) on an emulator in CI.
- Release: semantic versioning, changelog, signed APKs + checksums, and Obtainium-friendly asset names (`umbra-<ver>.apk`).

---

## 3. Milestones

| Milestone | Contents | Est. |
|---|---|---|
| **M0** Fork builds | Phase 0 | 0.5 wk |
| **M1** Modern toolchain | Phase 1 | 2 wk |
| **M2** "It works again" alpha | Phase 2 (OAuth spoof only) + Phase 3 + cleartext/backup fixes | 2 wk |
| **M3** Redlib beta | Redlib source + instance manager + rest of Phase 4 | 1.5–2 wk |
| **M4** 1.0 | Phase 5 step 1, tests and release pipeline, own F-Droid repo | 1.5–2 wk |
| **M5+** | Compose migration, offline cache, filters | ongoing |

About **8–9 weeks to 1.0** for one developer. M2 alone (about 4.5 weeks in) already gives a usable app.

---

## 4. Risks

| Risk | Likelihood | Impact | Mitigation |
|---|---|---|---|
| Reddit changes or revokes the Android OAuth client ID, or flags the header set | Medium–High (has happened to Redlib before) | Main source breaks | Version list and constants are remotely updatable data; automatic fallback to GenericWeb → Redlib → legacy; live contract test in CI |
| Reddit device-fingerprints or bans heavy installs | Medium | Users get 403s | Per-install identity, conservative rate limiting, identity reset button |
| Redlib HTML changes | High over time | Redlib source breaks | Version-keyed parsers, fixtures, weekly live parse job |
| Public Redlib instances rate-limited or down | High | Fallback quality | Health checks, rotation, self-hosting docs |
| F-Droid main repo rejection | High | Discovery | Obtainium + own repo + IzzyOnDroid |
| Legal/ToS (impersonating Reddit's app) | Low for the user, non-zero for the maintainer | Takedown of the repo/releases | Keep the spoof isolated in one module that can be disabled; mirror the repo (e.g. Codeberg) |

---

## 5. Open questions
1. ~~App name and application ID?~~ Resolved: **Umbra**, `io.github.natethesage.umbra` (see Rename).
2. ~~Fork backend?~~ Resolved: the fork has no changes of its own.
3. ~~Minimum Android version?~~ Resolved: 24 (Android 7.0), the minimum current AndroidX (Navigation 2.10) requires.
4. ~~Media through Redlib by default when the Redlib source is active?~~ Resolved: images and videos are separate settings. Left unset, they go through Redlib in "Redlib only" mode and come from Reddit otherwise.
5. ~~Compose migration in 1.0, or strictly after?~~ Resolved: Settings, Sources and the post screen's comments are Compose; the other screens stay Views for now.

## Rename (2026-12-19)

The fork is now **Umbra**: app ID `io.github.natethesage.umbra`, version 3.0.0 (versionCode 30000; `major×10000 + minor×100 + patch`). Existing Stealth Revived test installs are a different app and need a reinstall; Stealth backups still restore. Release assets are `umbra-<version>.apk`; CI secrets and variables use the `UMBRA_` prefix. The Kotlin package stays `com.cosmos.unreddit`. The launcher icon was still Stealth's until the branding below (2026-12-21).

## Pre-release cleanup (2026-12-19)

- German and Spanish: the 193 missing strings are filled in (machine-drafted, marked in the files for a native speaker to review). Lint has no errors left, so the CI lint step now blocks.
- Removed upstream's 2023 "Reddit's API policy change" snackbar and dialog. It appeared on every new install, named Stealth and pointed at the old.reddit scraper as the fix.
- Removed the resources lint reported as unused (old post layouts, icons, colors, dimensions, the pre-Android 12 splash image, dead strings).
- Release and live-check scripts use `.github/scripts/forge.sh` (curl + jq) instead of the `gh` CLI, so they work on GitHub and on Gitea/Forgejo. Tested against a local mock of both APIs only.
- First device test (2026-12-20): every Reddit response crashed the app. Upstream removed AndroidX Startup's provider in 2021 to configure WorkManager itself; OkHttp 5 initializes through that provider and needs it to parse cookies. The provider is back with only the WorkManager and EmojiCompat initializers removed, and `StartupInitializersTest` covers it. JVM tests couldn't see this (OkHttp reads the list from the classpath there); the emulator smoke test would have, which is another reason to get it running.

## On the phone and on GitHub (2026-12-20 to 2026-12-22)

- **Reddit on the test phone:** feeds load through the app API, but Reddit refuses post pages (403) from every Reddit source. In Automatic with a Redlib instance and "Use Redlib as a fallback" on, feeds come from Reddit and posts from Redlib. safereddit.com puts a browser check (Anubis) in front of its pages, so the app can't use it.
- **Error messages** say what failed and why for each source, with hints for when Redlib isn't set up, is switched off or failed too, and VPN wording when the phone is on a VPN (`AllSourcesFailedException`, `util/LoadErrors.kt`).
- **A reply with no post in it** (old.reddit's block page) crashed the post screen; it now counts as that source failing, and the router tries the next one.
- **Browser-like connection:** an optional source that connects with a browser's TLS cipher order. Last in Automatic and off by default; it didn't get past the 403s in testing.
- **Backoff per source and operation**, so a source refusing posts keeps serving feeds. The diagnostics show what is paused.
- **README Troubleshooting:** how sources work, common problems, and what to include in a report.
- **Repository:** github.com/NateTheSage/Umbra, default branch `main`.
- **Branding (2026-12-21):** an eclipse with Stealth's paper plane, a themed icon, store graphics and a GitHub social preview. `branding/README.md` has the palette and how to regenerate them.
- **CI on GitHub (2026-12-22):** two fixes before everything went green.
  - The dependency verification file lacked 11 BOM and parent POM checksums. A local build never fetched them, because the files were already in its cache.
  - The emulator smoke test hung. `CradleView` (the loading animation) restarted itself forever: with animations off it looped every frame, so the main thread never went idle. On phones, a cradle in a list item RecyclerView had dropped kept looping in the background. It now animates only while on screen, and shows a still frame with animations off.
  - `HangGuard` in the device tests fails a test stuck for 3 minutes, with thread and main-looper dumps in the job log.

