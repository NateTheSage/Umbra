<img src="stealth.png">

# Stealth Revived

An account-free, privacy-oriented, and feature-rich Reddit client for Android.

Stealth Revived is a community-maintained fork of [Stealth](https://gitlab.com/cosmosapps/stealth) by CosmosDev, based on its last release (2.3.1). It installs alongside the original app. Please don't send bug reports for this fork to the original developer.

The work to make it usable again, modernize it and harden it is planned in [docs/MODERNIZATION_PLAN.md](docs/MODERNIZATION_PLAN.md).

## Status

Early. The first builds are upstream 2.3.1 under a new app ID, and Reddit content will mostly fail to load until the new content sources (Phase 2 of the plan) land.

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
- Light/Dark theme

## Building

Requires JDK 21 and the Android SDK (compile SDK 36).

```bash
./gradlew assembleDebug
```

Releases are built and signed by CI; see [docs/RELEASING.md](docs/RELEASING.md).

## License

Copyright 2021 CosmosDev and Stealth Revived contributors.

Licensed under the GPLv3: http://www.gnu.org/licenses/gpl-3.0.html

Stealth Revived is not affiliated with or endorsed by Reddit.
