# Umbra

![Umbra: Reddit, without the account.](branding/social-preview.png)

An account-free, privacy-oriented, and feature-rich Reddit client for Android.

Umbra is a fork of [Stealth](https://gitlab.com/cosmosapps/stealth) by CosmosDev, based on its last release (2.3.1) and largely rebuilt: new content sources, Material 3, Compose screens and a security review. It installs alongside Stealth and can restore Stealth backups. Please don't send bug reports for Umbra to the original developer.

The work to make it usable again, modernize it and harden it is planned in [docs/MODERNIZATION_PLAN.md](docs/MODERNIZATION_PLAN.md).

## Status

Preparing the first release, 3.0.0. Reddit loads without an account through the official app's anonymous access, with [Redlib](https://github.com/redlib-org/redlib) instances as a fallback or as the only source. See [CHANGELOG.md](CHANGELOG.md).

## Installing

Releases are published on this repository's Releases page as signed APKs, and can be tracked with [Obtainium](https://github.com/ImranR98/Obtainium).

Signing certificate SHA-256 (verify with Obtainium or AppVerifier):

```
PLACEHOLDER: added with the first release
```

## Features

- Browse Reddit (view posts, comments, subreddits, and users)
- Search posts, subreddits and users
- Subscribe to subreddits
- Sort
- History
- Save posts and comments
- Create different profiles (per-profile subscriptions, history and saved items)
- Show/hide NSFW content
- Image flairs
- Awards
- Save photos and videos
- Light/Dark theme, optional wallpaper colors
- Redlib fallback, proxy and Tor support

## Troubleshooting

### How Umbra loads Reddit

Umbra never logs in. It gets content from one or more *sources*, chosen in **Preferences › Reddit Source**:

| Source | What it is |
|---|---|
| **Automatic** (recommended) | Tries the sources below in order and uses the first one that answers. |
| Reddit app API | Reddit's own API, asked the way the official Android app asks before sign-in, with an anonymous token. |
| Redlib only | Your [Redlib](https://github.com/redlib-org/redlib) instances, which fetch Reddit for you from their own servers. |
| Reddit website JSON (legacy) | Reddit's public `.json` pages. Mostly blocked now. |
| Reddit (Web Scraping) | Reads old.reddit.com pages. Mostly blocked now. |

In **Automatic**, each request goes through:

1. Reddit app API
2. Your Redlib instances, if you added any and **Use Redlib as a fallback** is on (Preferences › Redlib)
3. Reddit website JSON, if on (Preferences › Sources & diagnostics)
4. old.reddit.com scraping, if on (same place)
5. Reddit app API over a browser-like connection, if you turned on this last resort (same place; off by default)

What happens along the way:

- **A source that fails is paused for that kind of request only.** If Reddit refuses posts, the app API is skipped for posts (30 seconds at first, doubling up to 10 minutes) while feeds keep coming from it. A Redlib instance that fails is paused on its own (1 minute, doubling up to 30), and your next instance is tried.
- **A short notice tells you when a fallback was used**, for example "Reddit refused the request. Loaded through Redlib instead." It appears at most once every few minutes.
- **When nothing could load it, the screen says why**, for example "Reddit refused this request" or "Couldn't connect", and what to try. Content that is really gone (deleted, private, banned) is reported as such, not retried elsewhere.
- **Preferences › Sources & diagnostics** shows what each source did, what is paused and for how long, and the recent requests. **Copy report** puts that on the clipboard for a bug report; it never includes your token or device ID.

### Common problems

**Feeds load, but posts, comments or search say "Reddit refused this request".**
This is the usual case right now. Reddit refuses most post and search requests from apps like this one, wherever you are, while still serving feeds. Add a Redlib instance (Preferences › Redlib instances) and keep **Use Redlib as a fallback** on. Automatic then gets feeds from Reddit and posts from Redlib. If the error mentions that Redlib is switched off for Automatic, turn that switch back on.

**You're on a VPN.**
Reddit refuses or limits many VPN addresses, sometimes even for feeds, because many people share them. Umbra notices when a VPN is active and says so in its errors. Either exclude Umbra from the VPN (most VPN apps call this split tunneling or per-app settings; a work profile has its own VPN settings), or use a Redlib instance, which reaches Reddit from its own address.

**"Reddit is limiting requests".**
Reddit allows each anonymous token only so many requests per few minutes, and limits shared addresses (VPNs, some mobile networks) sooner. Wait a few minutes; with a Redlib instance, Automatic loads through it meanwhile. If it never clears up, **Reset device identity** in Sources & diagnostics gets a fresh anonymous token.

**"Couldn't connect".**
No source could be reached: check your connection. If **Proxy / Tor** is set (Preferences, Data section), the proxy must be running; with Tor, Orbot must be on. Umbra never falls back to a direct connection when the proxy is down, so requests fail until it is back. Private DNS, ad blockers and firewalls that block `reddit.com`, `redd.it` or your Redlib instance cause the same error.

**Your Redlib instance doesn't work.**
Many public instances turn away apps: some show a "Verifying your browser" page, some rate-limit, some are simply down or blocked by Reddit themselves. Sources & diagnostics shows whether your instance last worked or is paused. Try another one from **Public list**, add more than one (they're tried in order), or run your own, which is the most reliable.

**Images or videos don't load with "Load images/videos through Redlib" on.**
That routes media through your instance, which then has to fetch it from Reddit for you. If your instance is slow or doesn't proxy media, turn those switches off to load media straight from Reddit's servers.

**"No Redlib instance added" or "The selected source can't load this".**
With **Redlib only** chosen, you need at least one instance. Some requests aren't possible through some sources (Redlib can't search users, for example); choose **Automatic** to let another source handle them.

**The log shows "The reply had no post in it" from old.reddit.com.**
old.reddit.com answered with a block page instead of the post. It's counted as a failure and the next source is tried. If the public JSON and scraping fallbacks never work for you, turning them off in Sources & diagnostics makes failures show sooner.

**Nothing above helps.**
As a last resort, turn on **Last resort: retry Reddit with a browser-like connection** in Sources & diagnostics. It retries Reddit's API with a TLS handshake closer to Firefox's. It sometimes gets past a refusal, but often doesn't, so it's off by default and tried after everything else.

### Reporting a problem

Open Sources & diagnostics, reproduce the problem, tap **Copy report** and paste it into an issue on this repository, with what you tapped and what you expected. If the app crashed, **Copy last crash log** on the same screen copies it too.

## Building

Requires JDK 21 and the Android SDK (compile SDK 37).

```bash
./gradlew assembleDebug
```

Releases are built and signed by CI; see [docs/RELEASING.md](docs/RELEASING.md).

## License

Copyright 2021 CosmosDev and Umbra contributors.

Licensed under the GPLv3: http://www.gnu.org/licenses/gpl-3.0.html

Umbra is not affiliated with or endorsed by Reddit.
