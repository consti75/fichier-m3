# Fichier M3

**English** · [Deutsch](README.de.md)

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="96" align="right">

Unofficial Android app for [1fichier.com](https://1fichier.com) in Material 3 design.

> **This app is not affiliated with, endorsed or supported by 1fichier.com or DSTORAGE.**
> It is a free hobby project – no ads, no tracking, no in-app purchases. Use at your own risk.
> The 1fichier API requires a **Premium account**.

<a href="https://ko-fi.com/consti75"><img src="https://img.shields.io/badge/Support-Ko--fi-FF5E5B?style=for-the-badge&logo=kofi&logoColor=white" alt="Support on Ko-fi"/></a>

<p>
<img src="docs/screenshots/files.png" width="200">
<img src="docs/screenshots/file_menu.png" width="200">
<img src="docs/screenshots/transfers.png" width="200">
<img src="docs/screenshots/settings.png" width="200">
</p>

*Screenshots show the built-in demo mode with sample data.*

## Download

Get the APK from the [latest release](../../releases/latest) and install it. Updates can simply be
installed over the previous version (all builds share the same signing key).
Android 8.0 or newer.

## Features

**Sign in**
- QR code like the official app (1fichier.com → Settings → Linked devices), or with an API key
- The key is stored only on the device, encrypted with the Android Keystore

**Files**
- Browse folders, breadcrumb bar, pull to refresh, list or grid
- Folders other users shared with you
- Sort by name, date, size or type; search in the current folder
- Multi-select (long press): download, send to JDownloader, move, copy, password, delete
- New folder, rename, move, copy, delete (always with confirmation)
- File details (size, type, date, checksum, password protection, link)
- Share or copy links
- Set/change/remove file passwords (also for several files), edit descriptions
- Share folders: public link (optionally with password), sharing with other 1fichier users
  (read only, write access, hide links)
- Stream videos and music in an external player (e.g. VLC)
- **Download statistics** for files and whole folders: total downloads and a bar chart per country
  (most/fewest). The app reads them invisibly from the 1fichier website (the API offers no
  statistics); you only see a native screen and, the first time, a small sign-in form
- **Android file picker**: choose 1fichier files directly in other apps' “Attach file” dialogs,
  streamed on demand without downloading the whole file first
- **Send to JDownloader**: files, whole folders (including subfolders) or a selection go to
  JDownloader on your PC through the MyJD app

**Transfers**
- Downloads to “Download/Fichier M3” with pause and resume
- Uploads, also several files at once and straight from Android's share menu
- Queue with 1–5 parallel transfers, keeps running in the background, notifications, Wi-Fi only (optional)
- Remote upload by link, list of remote jobs

**Automatic backup**
- Uploads new files from chosen folders (e.g. camera) regularly, even when the app is closed
- Interval, Wi-Fi only, only while charging, status display

**Account and appearance**
- Storage (hot/cold, extra cold storage), subscription end, CDN credit; CDN on/off for own downloads
- Offers: current prices and promotions, read invisibly from the 1fichier price page and shown as
  native cards (reference prices if that fails); purchases always happen on the 1fichier website
  in your browser
- Redeem vouchers
- 13 languages: English, German, French, Spanish, Italian, Portuguese, Dutch, Polish, Croatian,
  Russian, Turkish, Japanese, Chinese (simplified) – selectable in the app from Android 13
- Light/dark/system theme, Material You colors, tablet layout with navigation rail
- Developer options (tap the version number in Settings 7×): **demo mode** with sample data for
  screenshots without personal data

<p>
<img src="docs/screenshots/files_dark.png" width="200">
<img src="docs/screenshots/folder.png" width="200">
<img src="docs/screenshots/offers.png" width="200">
<img src="docs/screenshots/backup.png" width="200">
<img src="docs/screenshots/stats.png" width="200">
</p>
<img src="docs/screenshots/tablet.png" width="820">

## Privacy

The app talks only to 1fichier (API, download and upload servers, and – for statistics and prices –
the 1fichier website, loaded invisibly). Your website password is not stored, only the login cookie. No analytics, no third-party services. Your API key never leaves the device except in
requests to the 1fichier API.

## ☕ Support

Fichier M3 is free and has no ads. If you like the app, you can support its development with a
small donation:

<a href="https://ko-fi.com/consti75"><img src="https://ko-fi.com/img/githubbutton_sm.svg" alt="Support me on Ko-fi"/></a>

## License

Fichier M3 is free software under the [GNU General Public License v3.0](LICENSE) (GPL-3.0-only).
F-Droid preparation: [docs/FDROID.md](docs/FDROID.md).

## Building

Kotlin, Jetpack Compose, Material 3, WorkManager. `./gradlew assembleRelease` (Android SDK, JDK 17+).
GitHub Actions builds a signed release APK on every push (secrets `SIGNING_KEYSTORE_BASE64` and
`SIGNING_PASSWORD`; without them the debug key is used).

- How the app talks to 1fichier: [docs/API.md](docs/API.md) (German)
- Texts live in `tools/i18n/<language>.txt`; `python3 tools/i18n/gen_strings.py` checks them and
  writes all `strings.xml`
- QR scanner: [zxing-android-embedded](https://github.com/journeyapps/zxing-android-embedded) (Apache 2.0)
