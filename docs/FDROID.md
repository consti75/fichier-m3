# F-Droid

Stand: Vorbereitung. Die App steht unter **GPLv3** (`LICENSE`). Store-Texte, Symbol und Bilder liegen
in `fastlane/metadata/android/<sprache>/` (F-Droid liest sie von dort). Für jede Version gibt es
`changelogs/<versionCode>.txt`.

## Was noch nötig ist

1. ~~Repo öffentlich machen~~ (erledigt am 23.12.2026).
2. **Git-Tag je Version** (`v1.10.0` ist da). Der Release-Workflow legt ihn von selbst an, sobald
   eine neue Versionsnummer auf `main` liegt. F-Droid baut genau diesen Stand.
3. **Antrag bei F-Droid**: `docs/fdroid/io.github.consti75.fichierm3.yml` als
   `metadata/io.github.consti75.fichierm3.yml` in einem Fork von
   <https://gitlab.com/fdroid/fdroiddata> ablegen und einen Merge-Request öffnen. Dafür braucht es ein
   GitLab-Konto (nicht in dieser Umgebung machbar).

## Eigene Signatur behalten (damit Updates von GitHub und F-Droid zusammenpassen)

Standardmäßig signiert F-Droid mit eigenem Schlüssel. Mit einem *reproduzierbaren Build* übernimmt
F-Droid stattdessen die Signatur der Release-APK:

- Der Build ist dafür vorbereitet (`dependenciesInfo` und `vcsInfo` in `app/build.gradle.kts` aus).
- In der Metadaten-Datei dann `Binaries:` (Adresse der Release-APK) und `AllowedAPKSigningKeys:`
  (SHA-256 des Zertifikats) ergänzen. Den Zertifikats-Hash gibt `apksigner verify --print-certs` aus.
- Ob der Build wirklich byte-gleich ist, prüft F-Droid; bei Abweichungen zeigt das Protokoll die Datei.

## Hinweise für die Prüfung

- Anti-Feature `NonFreeNet`: Die App funktioniert nur mit 1fichier.
- Keine Google-Dienste, keine Werbung, kein Tracking. Bibliotheken: AndroidX/Compose (Apache 2.0),
  zxing-android-embedded (Apache 2.0), Haze (Apache 2.0), Media3/ExoPlayer (Apache 2.0),
  nextlib-media3ext mit FFmpeg (GPLv3), libarchive-android mit libarchive (Apache 2.0 / BSD).
- **Fertige Programmteile:** nextlib bringt die FFmpeg-Decoder als fertig übersetzte `.so`-Dateien von
  Maven Central mit (arm64-v8a, armeabi-v7a). Die Bibliothek ist frei und der Quelltext offen, F-Droid
  kann trotzdem verlangen, sie selbst zu bauen. Vergleichsfall: *Next Player* (gleicher Entwickler,
  gleiche Bibliothek) ist bei F-Droid gelistet. Notfalls lässt sich die Abhängigkeit weglassen: Der
  Player nutzt dann nur die Decoder des Geräts (`player/PlayerHub.kt`). Dasselbe gilt für libarchive-android
  (RAR, 7z, TAR; `reader/Archives.kt`), das auch *Material Files* bei F-Droid verwendet.
- Songtexte aus dem Internet sind seit 1.11.0 ab Werk an (`player/LyricSources.kt`: LyricsPlus, lrc.red, AMLL, LRCLIB,
  Unison, NetEase, KuGou; LunaBeat aus). Beim Antrag angeben, gehört zum Anti-Feature NonFreeNet.
- **Updates in der App** sind bei F-Droid nicht erwünscht, F-Droid aktualisiert selbst. Die Vorlage baut deshalb mit
  `-Pupdater=false`: ohne Update-Abfrage und ohne die Berechtigung `REQUEST_INSTALL_PACKAGES`.
  Folge für „Eigene Signatur behalten“: Die normale Release-APK (mit Updater) ist dann nicht byte-gleich. Dafür
  bräuchte jedes Release zusätzlich eine APK, die mit `-Pupdater=false` gebaut ist.
