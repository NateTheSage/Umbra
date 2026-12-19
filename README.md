# Umbra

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
