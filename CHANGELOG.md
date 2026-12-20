# 3.0.0 - Unreleased - Umbra

First release of Umbra, a fork of Stealth 2.3.1 by CosmosDev. New name, app ID
(`io.github.natethesage.umbra`) and version line; installs next to Stealth and restores its
backups. Requires Android 7.0 or later.

Entries below this release are Stealth's own history.

### Added
- Reddit works again without an account: anonymous requests as the official Android app
- Redlib as a fallback when Reddit limits or blocks the phone (VPNs), or as the only source
- Optional last resort in Automatic: retry Reddit over a browser-like (Firefox-style) TLS handshake
- Separate choices for loading images and videos through Redlib
- Sources & diagnostics screen: status of each source, rate limit, copyable report
- A notice when the main source is down and another one answered
- Error messages that say what failed and what to try (VPN, Redlib, connection), not "Something went wrong"
- Reddit links and shared links open in the app
- Proxy and Tor (Orbot) support, failing closed
- Optional passphrase encryption for backups
- Optional rotation of the anonymous identity
- Text size, "Hide content in recent apps", "Remember read posts", "Clear history and caches"
- Wallpaper (dynamic) colors on Android 12+, off by default
- German and Spanish translations for everything new

### Changed
- Material 3, keeping the original look; Settings, Sources and comments rebuilt with Compose
- Targets Android 16; edge-to-edge and predictive back
- Tracking parameters are removed from shared and copied links
- Teddit and Gfycat removed (both shut down)
- The 2023 "API policy change" notice is gone
- Privacy enhancer: current instance lists for every service; dead ones (Bibliogram, Teddit,
  Libreddit, LBRY) replaced or removed; Twitter rule also covers x.com
- Copied diagnostics and crash logs are marked sensitive (kept out of clipboard history)

### Fixed
- Reddit videos play with sound; Redgifs and Streamable links
- Crash when tapping a link with a non-web address
- Restoring a collapsed comment thread no longer drops its last reply
- Fixes from the security reviews; each finding and its status is in docs/SECURITY_REVIEW.md

# 2.3.1 - 2025/06/01

### Fixed
- Redgifs videos

# 2.3.0 - 2023/08/15

This version is only compatible with Android 6.0 onwards.

### Added
- Monochrome icon

### Changed
- Improve NSFW consent when scraping
- Minimum Android version (now Android 6.0)

### Fixed
- App not starting on Android 14
- Email intent on About page

# 2.2.2 - 2023/07/30

### Fixed
- Missing audio in Reddit videos

# 2.2.1 - 2023/06/05

### Fixed
- Missing ratio in post details

# 2.2.0 - 2023/06/04

### Added
- Web Scraping source (based on old.reddit.com)
- Disclaimer for Reddit's API policy change

# 2.1.1 - 2023/03/18

### Added
- More Teddit API endpoints

### Fixed
- Redgifs videos

# 2.1.0 - 2022/12/28

### Added
- Privacy Enhancer: redirect services to privacy-friendly frontends
- More Teddit instances

### Changed
- Automatically upgrade media links to HTTPS

### Fixed
- Various bugs

# 2.0.3 - 2022/12/13

### Fixed
- Fix unselectable backup files when using the import feature

# 2.0.2 - 2022/12/10

### Fixed
- Crashes with blank profile names

# 2.0.1 - 2022/11/28

### Changed
- Better sorting when having more than 100 subscriptions

### Fixed
- Endless loading in case of errors
- Padding on home screen

# 2.0.0 - 2022/11/26

This includes changes from previous alpha versions.

### Added
- Teddit API: choose between Reddit official API and Teddit API to fetch data (experimental)
- Amoled theme
- Import/Export feature: back up and restore data from Stealth or Reddit
- Profile Switcher on home screen
- Pull to refresh
- Support for more than 100 subscriptions

### Changed
- Improved performances
- Various UI improvements

### Removed
- In-app browser: replace with CustomTab

### Fixed
- Some crashes and UI bugs

# 2.0.0-alpha04 - 2022/09/10

### Added
- Support for body text in all posts
- Log crashes to a file on external storage

### Changed
- Moved bottom navigation bar to the side (with left-handed support)

### Fixed
- Redgifs videos (temporary fix)
- Crashes when domain or url is null in a post

# 2.0.0-alpha03 - 2022/04/17

### Fixed
- Crashes when restoring backups

# 2.0.0-alpha02 - 2022/04/17

### Added
- Import/Export feature: back up and restore data from Stealth or Reddit

### Fixed
- Discrepancies in comments when leaving and coming back to post detail
- Bottom navigation not hiding on scroll in Post List
- Crashes when clicking on poll links (thanks to @mwiggins)

# 2.0.0-alpha01 - 2021/12/13

### Added
- Teddit API: choose between Reddit official API and Teddit API to fetch data (experimental)
- Amoled theme
- Incognito mode by default for keyboard

### Changed
- Improved performances
- Various UI updates

### Removed
- In-app browser: replace with CustomTab
- Max limit for search queries

### Fixed
- Unordered images in galleries
- Comments not saved on configuration change
- Banner not collapsing when navigating to/from Subreddits

# 1.1.3 - 2021/10/25

### Fixed
- Crashes on Android 12+

# 1.1.2 - 2021/08/28

### Added
- Support for redd.it links

### Fixed
- Redgifs videos
- Reddit permalinks opened as external links

# 1.1.1 - 2021/08/19

### Added
- Support for physical keyboards

### Fixed
- NSFW content not showing in search results
- Reddit galleries not loading in saved posts
- Crashes with some user and Subreddit links

# 1.1.0 - 2021/07/17

### Added
- Built-in browser
- Media downloader: save images and videos from posts
- Ability to rename profiles

### Changed
- Improve navigation

### Fixed
- Crashes on some Subreddits
- Wiki links opened as Subreddit links

# 1.0.1 - 2021/05/09

### Fixed
- Fix external links on Android 11+

# 1.0.0 - 2021/05/09

### Added
- Profiles: create different profiles to have distinct subscriptions, history and saved items
- Support for crossposts
- Ability to save posts and comments
- Suggested sort
- Mute button in Media Viewer
- Clickable links in tables
- German translation (thanks to @uDEV2019)
- Spanish translation (thanks to @another-sapiens)

### Changed
- Open drawer more easily on a Subreddit page

# 0.1.1 - 2021/04/06

### Fixed
- Fix Reddit videos not playing when audio is not found
- Fix crash when opening Subreddit from user page
- Fix share feature
- Fix wrong search query being displayed in search page
- Fix for some Gfycat videos not playing

# 0.1.0 - 2021/03/27

### Added
- Subscriptions
- Search
- Sort
- History
- NSFW filter
- Flairs
- Awards
- Light/Dark theme
