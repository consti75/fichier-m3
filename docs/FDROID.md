# F-Droid

Stand: Vorbereitung. Die App steht unter **GPLv3** (`LICENSE`). Store-Texte, Symbol und Bilder liegen
in `fastlane/metadata/android/<sprache>/` (F-Droid liest sie von dort). Für jede Version gibt es
`changelogs/<versionCode>.txt`.

## Was noch nötig ist

1. **Repo öffentlich machen** (GitHub: Settings → Danger Zone → Change visibility).
2. **Git-Tag je Version**, z. B. `v1.5.1`. Der Release-Workflow legt ihn an (Actions → Release →
   „Run workflow“). F-Droid baut genau diesen Stand.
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
  zxing-android-embedded (Apache 2.0).
