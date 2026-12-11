# Fichier M3

[English](README.md) · **Deutsch**

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="96" align="right">

Inoffizielle Android-App für [1fichier.com](https://1fichier.com) im Material-3-Design.

> **Diese App ist nicht mit 1fichier.com oder DSTORAGE verbunden und wird von ihnen nicht unterstützt.**
> Sie ist ein kostenloses Bastelprojekt – ohne Werbung, ohne Tracking, ohne In-App-Käufe.
> Benutzung auf eigene Gefahr. Für die 1fichier-API wird ein **Premium-Konto** benötigt.

<a href="https://ko-fi.com/consti75"><img src="https://img.shields.io/badge/Unterst%C3%BCtzen-Ko--fi-FF5E5B?style=for-the-badge&logo=kofi&logoColor=white" alt="Auf Ko-fi unterstützen"/></a>

<p>
<img src="docs/screenshots/files.png" width="200">
<img src="docs/screenshots/file_menu.png" width="200">
<img src="docs/screenshots/transfers.png" width="200">
<img src="docs/screenshots/settings.png" width="200">
</p>

*Die Bilder zeigen den eingebauten Demo-Modus mit Beispieldaten (App-Sprache Englisch).*

## Herunterladen

Die APK gibt es beim [neuesten Release](../../releases/latest). Updates einfach über die alte
Version installieren (alle Versionen haben denselben Signaturschlüssel). Ab Android 8.0.

## Funktionen

**Anmelden**
- per QR-Code wie die offizielle App (1fichier.com → Einstellungen → Verknüpfte Geräte) oder mit API-Schlüssel
- der Schlüssel liegt nur verschlüsselt (Android Keystore) auf dem Gerät

**Dateien**
- Ordner durchsuchen, Pfadleiste, Ziehen zum Aktualisieren, Liste oder Raster
- Ordner, die andere für dich freigegeben haben
- Sortieren nach Name, Datum, Größe, Typ; Suche im aktuellen Ordner
- Mehrfachauswahl (lange drücken): herunterladen, an JDownloader senden, verschieben, kopieren, Passwort, löschen
- Neuer Ordner, Umbenennen, Verschieben, Kopieren, Löschen (immer mit Rückfrage)
- Dateidetails (Größe, Typ, Datum, Prüfsumme, Passwortschutz, Link)
- Link teilen oder kopieren
- Datei-Passwort setzen/ändern/entfernen (auch für mehrere Dateien), Beschreibung bearbeiten
- Ordner freigeben: öffentlicher Link (optional mit Passwort), Freigabe für andere 1fichier-Nutzer
  (nur lesen, darf ändern, Links verbergen)
- Videos und Musik direkt im externen Player streamen (z. B. VLC)
- **Download-Statistik** für Dateien und ganze Ordner: Downloads gesamt und Balken pro Land
  (meiste/wenigste). Die App liest sie unsichtbar von der 1fichier-Webseite (die API bietet keine
  Statistik); zu sehen ist nur eine eigene Ansicht und beim ersten Mal ein kleines Anmeldeformular
- **Android-Dateiauswahl**: 1fichier-Dateien direkt im „Datei anhängen“-Dialog anderer Apps wählen,
  gelesen wird nur, was gebraucht wird, ohne Vorab-Download
- **An JDownloader senden**: Dateien, ganze Ordner (samt Unterordnern) oder eine Auswahl gehen über
  die MyJD-App an JDownloader auf dem PC

**Übertragungen**
- Downloads nach „Download/Fichier M3“ mit Pause und Fortsetzen
- Uploads, auch mehrere Dateien und direkt aus dem Android-Teilen-Menü
- Warteschlange, 1–5 gleichzeitig, läuft im Hintergrund weiter, Benachrichtigungen, optional nur über WLAN
- Remote-Upload per Link und Liste der Remote-Aufträge

**Automatisches Sichern**
- lädt neue Dateien aus gewählten Ordnern (z. B. Kamera) regelmäßig hoch, auch bei geschlossener App
- Intervall, nur WLAN, nur beim Laden, Statusanzeige

**Konto und Aussehen**
- Speicherplatz (Hot/Cold, zusätzlicher Cold Storage), Abo-Ende, CDN-Guthaben; CDN für eigene Downloads ein/aus
- Angebote: aktuelle Preise und Aktionen, unsichtbar von der Preisseite von 1fichier gelesen und als
  eigene Karten gezeigt (sonst Richtpreise); gekauft wird immer auf der Seite von 1fichier im Browser
- Gutschein einlösen
- 13 Sprachen: Deutsch, Englisch, Französisch, Spanisch, Italienisch, Portugiesisch, Niederländisch,
  Polnisch, Kroatisch, Russisch, Türkisch, Japanisch, Chinesisch (vereinfacht) – ab Android 13 in der App wählbar
- Hell/Dunkel/System, Material-You-Farben, Tablet-Layout mit Seitenleiste
- Entwickler-Optionen (in den Einstellungen 7× auf die Versionsnummer tippen): **Demo-Modus** mit
  Beispieldaten für Screenshots ohne persönliche Daten

<p>
<img src="docs/screenshots/files_dark.png" width="200">
<img src="docs/screenshots/folder.png" width="200">
<img src="docs/screenshots/offers.png" width="200">
<img src="docs/screenshots/backup.png" width="200">
<img src="docs/screenshots/stats.png" width="200">
</p>
<img src="docs/screenshots/tablet.png" width="820">

## Datenschutz

Die App spricht nur mit 1fichier (API, Download- und Upload-Server und – für Statistik und Preise –
die 1fichier-Webseite, unsichtbar geladen). Das Webseiten-Passwort wird nicht gespeichert, nur das
Anmelde-Cookie. Keine Analyse-Dienste, keine Drittanbieter. Der API-Schlüssel verlässt das Gerät
nur in Anfragen an die 1fichier-API.

## ☕ Unterstützen

Fichier M3 ist kostenlos und ohne Werbung. Wenn dir die App gefällt, kannst du die Entwicklung mit
einer kleinen Spende unterstützen:

<a href="https://ko-fi.com/consti75"><img src="https://ko-fi.com/img/githubbutton_sm.svg" alt="Auf Ko-fi unterstützen"/></a>

## Lizenz

Fichier M3 ist freie Software unter der [GNU General Public License v3.0](LICENSE) (GPL-3.0-only).
Vorbereitung für F-Droid: [docs/FDROID.md](docs/FDROID.md).

## Bauen

Kotlin, Jetpack Compose, Material 3, WorkManager. `./gradlew assembleRelease` (Android SDK, JDK 17+).
GitHub Actions baut bei jedem Push eine signierte Release-APK (Secrets `SIGNING_KEYSTORE_BASE64` und
`SIGNING_PASSWORD`; ohne sie wird mit dem Debug-Schlüssel signiert).

- Wie die App mit 1fichier spricht: [docs/API.md](docs/API.md)
- Analyse der offiziellen App: [docs/APK-ANALYSE.md](docs/APK-ANALYSE.md)
- Texte liegen in `tools/i18n/<sprache>.txt`; `python3 tools/i18n/gen_strings.py` prüft sie und
  schreibt alle `strings.xml`
- QR-Scanner: [zxing-android-embedded](https://github.com/journeyapps/zxing-android-embedded) (Apache 2.0)
