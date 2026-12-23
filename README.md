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
<img src="docs/screenshots/player.png" width="200">
<img src="docs/screenshots/lyrics.png" width="200">
</p>

*Screenshots show the built-in demo mode with sample data.*

## Download

Get the APK from the [latest release](../../releases/latest) and install it. Updates can simply be
installed over the previous version (all builds share the same signing key).
Android 8.0 or newer.

From version 1.10 the app **updates itself**: it suggests new releases, shows what is new and installs them
without leaving the app (can be turned off in the settings).

## Features

What is new in each version: [release notes](.github/releases) and the [releases page](../../releases).

**Sign in**
- QR code like the official app (1fichier.com → Settings → Linked devices), or with an API key
- The key is stored only on the device, encrypted with the Android Keystore

**Files**
- Folders open instantly from the last known state and refresh in the background; list or grid
- Folders other users shared with you
- Sort by name (natural order: 2 before 10), date, size or type
- **Search the whole account** or just the current folder
- **Favourites and colours**: star or colour files and folders and find them on their own page
- **Swipe gestures** left and right with a freely chosen action
- Multi-select (long press): download, send to JDownloader, move, copy, password, delete
- New folder, rename, move, copy, delete (always with confirmation), details, share or copy links
- **Clean-up**: find large, old and duplicate files across the account
- Set/change/remove file passwords, edit descriptions
- **Restrict access** to a file: countries, accounts, IP addresses or premium only
- **Virus scan** by 1fichier (up to 5 GB; the app warns first, because 1fichier deletes infected files)
- Share folders: public link (optionally with password), sharing with other 1fichier users
  (read only, write access, hide links)
- **Open 1fichier links**: paste, share or tap links, check them, download them or copy them to your
  own account – also public folders and links with a password
- **Download statistics** for files and whole folders: total downloads, a bar chart per country,
  history since the last check and most popular files. The app reads them invisibly from the 1fichier
  website (the API offers no statistics); the first time it asks you to sign in there
- **Android file picker**: choose 1fichier files directly in other apps' “Attach file” dialogs,
  streamed on demand without downloading the whole file first
- **Send to JDownloader**: files, whole folders (including subfolders) or a selection go to
  JDownloader on your PC through the MyJD app

**Reading and archives**
- **Comics** (CBR, CBZ, CB7, CBT): turn pages, manga from right to left or continuous, two pages in landscape,
  zoom; remembers your page and continues with the next volume
- **PDFs** and **e-books** (EPUB) with table of contents, text size and dark mode
- **Text files**: TXT, NFO, subtitles, logs, source code …
- **Look inside archives** (ZIP, RAR, 7z, TAR, ISO …) without downloading them completely: view files, save single
  ones or extract everything. Not possible: archives with a password and multi-part archives

**Music, videos and images**
- **Built-in player** based on the free engines Media3/ExoPlayer and FFmpeg, streams straight from 1fichier
- **Music**: view with large cover in matching colours, mini player, queue, shuffle, repeat, whole folders
  as a playlist, background playback with controls on the lock screen
- **Word-by-word lyrics**: words fill in time with the music, right below the cover or full screen, with
  duets, backing vocals, translation, tap a line to jump there. Four animations (flowing, sharp edge, word by word, karaoke). From the file, a matching `.lrc` or `.ttml` file, or online from eight
  sources (LyricsPlus, lrc.red, AMLL, LRCLIB, Unison, NetEase, KuGou, LunaBeat) that can be sorted and turned off
- **Find lyrics yourself**: enter title and artist, compare the results of all sources and pick one per song
- **Videos**: subtitles, audio tracks, picture-in-picture, gestures for brightness, volume and seeking,
  control lock, listen in the background
- Speed, sleep timer, A-B repeat, skip silence, soft transition between songs; long titles continue
  where you left off
- **Image viewer** with swiping and zoom
- Playing in another app (e.g. VLC) is still possible

**Transfers**
- Downloads to “Download/Fichier M3” with pause and resume, also **whole folders** with their subfolders
- **Verified downloads**: finished files are compared with the checksum from 1fichier
- **Automatic download**: new files in chosen 1fichier folders arrive on the phone over Wi-Fi
  (nothing is ever deleted)
- Uploads, also several files at once and straight from Android's share menu; tap a finished upload to open it
- Queue with 1–5 parallel transfers, keeps running in the background, notifications, Wi-Fi only (optional)
- Remote upload by link, list of remote jobs

**Automatic backup**
- Uploads new files from chosen folders (e.g. camera) regularly, even when the app is closed
- Interval, Wi-Fi only, only while charging, status display

**Account**
- Storage (hot/cold, extra cold storage), subscription end, CDN credit; CDN on/off for own downloads
- **Notices** when premium is about to expire or storage is almost full
- Offers: current prices and promotions, read invisibly from the 1fichier price page (reference prices
  if that fails); purchases always happen on the 1fichier website in your browser
- Redeem vouchers

**Make it yours**
- Glass design, light/dark/system, **pure black**, Material You or your own **accent colour**, four **app icons**
- Choose the **start page** or a start folder, hide menu entries you don't need, search the settings
- **App lock** with fingerprint, face or screen lock
- **Widget** with storage and shortcuts; shortcuts when long-pressing the app icon
- 13 languages: English, German, French, Spanish, Italian, Portuguese, Dutch, Polish, Croatian,
  Russian, Turkish, Japanese, Chinese (simplified) – selectable in the app from Android 13
- Works on phones and tablets
- Developer options (tap the version number in Settings 7×): **demo mode** with sample data for
  screenshots without personal data

<p>
<img src="docs/screenshots/files_dark.png" width="200">
<img src="docs/screenshots/favorites.png" width="200">
<img src="docs/screenshots/links.png" width="200">
<img src="docs/screenshots/cleanup.png" width="200">
</p>
<p>
<img src="docs/screenshots/look.png" width="200">
<img src="docs/screenshots/offers.png" width="200">
<img src="docs/screenshots/backup.png" width="200">
<img src="docs/screenshots/stats.png" width="200">
</p>
<img src="docs/screenshots/tablet.png" width="820">

## Privacy

The app talks only to 1fichier (API, download and upload servers, and – for statistics and prices –
the 1fichier website, loaded invisibly), with two exceptions:

- **Updates**: at most once a day the app asks GitHub for new releases (can be turned off in the settings).
- **Online lyrics** (can be turned off in the settings, each source separately): when a song without word-by-word
  lyrics plays, its title, artist, album and length are sent to the sources that are turned on, one after another
  until one has word-by-word lyrics: [LyricsPlus](https://github.com/ibratabian17/LyricsPlus),
  [lrc.red](https://lrc.red), [LRCLIB](https://lrclib.net), [Unison](https://unison.betterlyrics.org), NetEase Cloud
  Music and KuGou. The lists of the [AMLL TTML DB](https://github.com/amll-dev/amll-ttml-db) and LunaBeat are
  searched on the device. These services are independent of this app; the lyrics belong to their rights holders.

Your website password is not stored, only the login cookie.
No analytics, no tracking. Your API key never leaves the device except in requests to the 1fichier API.
Favourites, colours and the statistics history stay on the device.

## ☕ Support

Fichier M3 is free and has no ads. If you like the app, you can support its development with a
small donation:

<a href="https://ko-fi.com/consti75"><img src="https://ko-fi.com/img/githubbutton_sm.svg" alt="Support me on Ko-fi"/></a>

## License

The selection and order of the lyrics sources follow the open source (GPLv3) lyrics feature of
[Morphe](https://github.com/MorpheApp/morphe-patches). This app is not affiliated with Morphe.

Fichier M3 is free software under the [GNU General Public License v3.0](LICENSE) (GPL-3.0-only).
F-Droid preparation: [docs/FDROID.md](docs/FDROID.md).

## Building

Kotlin, Jetpack Compose, Material 3, Media3, WorkManager. `./gradlew assembleRelease` (Android SDK, JDK 17+).
GitHub Actions builds a signed release APK on every push (secrets `SIGNING_KEYSTORE_BASE64` and
`SIGNING_PASSWORD`; without them the debug key is used).

- How the app talks to 1fichier: [docs/API.md](docs/API.md) (German)
- Texts live in `tools/i18n/<language>.txt`; `python3 tools/i18n/gen_strings.py` checks them and
  writes all `strings.xml`

## Free software used

- [AndroidX](https://github.com/androidx/androidx), Jetpack Compose and
  [Media3/ExoPlayer](https://github.com/androidx/media) (Apache 2.0)
- [libarchive](https://www.libarchive.org) (BSD) with [libarchive-android](https://github.com/zhanghai/libarchive-android) (Apache 2.0)
- [nextlib](https://github.com/anilbeesetti/nextlib) with [FFmpeg](https://ffmpeg.org) decoders (GPLv3)
- [Haze](https://github.com/chrisbanes/haze) for the glass blur (Apache 2.0)
- [zxing-android-embedded](https://github.com/journeyapps/zxing-android-embedded) for QR codes (Apache 2.0)
