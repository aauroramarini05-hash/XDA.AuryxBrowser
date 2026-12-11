# AuryxBrowser Changelog

## 1.1211.08 — 2026-12-11

Version: `1.1211.08`, versionCode `2211008`.
Version-code encoding: `1*1_000_000 + 1211*1000 + 8 = 2211008`, which is
greater than `1422007` (1.422.07), so devices on 1.422.07 still receive
1.1211.08 as an update.

### Added
- **Auryx Turbo** (`utils/AuryxTurbo.kt`): optimised WebView caching
  (`LOAD_DEFAULT`), DOM/database storage, mixed-content compatibility,
  offscreen pre-raster (except in "Eco RAM" mode) and media playback
  without a tap; Data Saver switch in Settings blocks network images.
- **Update checker from GitHub Releases** (`utils/UpdateChecker.kt`
  rewritten): primary source is the GitHub Releases API for
  `aauroramarini05-hash/XDA.AuryxBrowser`, with the old GitHub Pages
  HTML check as fallback only. `MainActivity.checkForUpdates()` and the
  new Settings button use it; an update opens the GitHub release page.
  Play in-app update is still attempted first, as before.
- **What's New at first launch** (`utils/AuryxWhatsNew.kt`): the
  1.1211.08 changelog (IT + EN) is shown once per version in an
  AlertDialog, with "Check for updates" as a second action; it can be
  re-opened from Settings ("Novità di questa versione").
- **Auryx Shield** (`utils/TrackingBlocklist.kt`): a small blocklist of
  well-known tracker domains, blocked only for sub-resource requests
  (never the main frame); the blocked count is stored in
  `auryx_prefs` (`blocked_trackers`) and shown in Settings.
- **Release workflow** (`.github/workflows/release.yml`): pushing a
  `v*` tag builds the signed release APK (same keystore secrets as
  `build.yml`) and publishes a GitHub Release with the APK attached.
  `build.yml` now also triggers on `v*` tags.

### Changed
- Version aligned everywhere: `app/build.gradle.kts` (1.1211.08 /
  2211008), `UpdateChecker.CURRENT_VERSION`, README, the site
  (`index.html`), the Settings screen (version text and changelog) and
  `AuryxBrowser/scripts/build.sh`.
- `UpdateChecker.getCurrentVersion()` now returns
  `BuildConfig.VERSION_NAME` instead of a stale hard-coded constant.

### Notes
- No new dependencies, permissions or secrets. Force-dark on web pages
  was intentionally NOT added: it needs `androidx.webkit`
  (`WebSettingsCompat`), which this project does not depend on.
- The release APK is signed in GitHub Actions from the repository
  secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`,
  `KEY_PASSWORD`); local builds without those secrets stay unsigned.
