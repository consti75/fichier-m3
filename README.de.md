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
<img src="docs/screenshots/player.png" width="200">
<img src="docs/screenshots/lyrics.png" width="200">
</p>

*Die Bilder zeigen den eingebauten Demo-Modus mit Beispieldaten (App-Sprache Englisch).*

## Herunterladen

Die APK gibt es beim [neuesten Release](../../releases/latest). Updates einfach über die alte
Version installieren (alle Versionen haben denselben Signaturschlüssel). Ab Android 8.0.

Ab Version 1.10 **aktualisiert sich die App selbst**: Sie schlägt neue Versionen vor, zeigt die Neuigkeiten
und installiert sie, ohne dass man die App verlassen muss (in den Einstellungen abschaltbar).

## Funktionen

Was in welcher Version neu ist: [Neuigkeiten je Version](.github/releases) und [Release-Seite](../../releases).

**Anmelden**
- per QR-Code wie die offizielle App (1fichier.com → Einstellungen → Verknüpfte Geräte) oder mit API-Schlüssel
- der Schlüssel liegt nur verschlüsselt (Android Keystore) auf dem Gerät

**Dateien**
- Ordner öffnen sofort mit dem letzten Stand und aktualisieren sich im Hintergrund; Liste oder Raster
- Ordner, die andere für dich freigegeben haben
- Sortieren nach Name (natürlich: 2 vor 10), Datum, Größe, Typ
- **Suche im ganzen Konto** oder nur im aktuellen Ordner
- **Favoriten und Farben**: Dateien und Ordner mit Stern oder Farbe markieren und auf einer eigenen Seite finden
- **Wischgesten** nach links und rechts mit frei wählbarer Aktion
- Mehrfachauswahl (lange drücken): herunterladen, an JDownloader senden, verschieben, kopieren, Passwort, löschen
- Neuer Ordner, Umbenennen, Verschieben, Kopieren, Löschen (immer mit Rückfrage), Details, Link teilen oder kopieren
- **Aufräumen**: große, alte und doppelte Dateien im ganzen Konto finden
- Datei-Passwort setzen/ändern/entfernen, Beschreibung bearbeiten
- **Zugriff beschränken**: Länder, Konten, IP-Adressen oder nur Premium
- **Virenprüfung** durch 1fichier (bis 5 GB; die App warnt vorher, weil 1fichier befallene Dateien löscht)
- Ordner freigeben: öffentlicher Link (optional mit Passwort), Freigabe für andere 1fichier-Nutzer
  (nur lesen, darf ändern, Links verbergen)
- **1fichier-Links öffnen**: Links einfügen, teilen oder antippen, prüfen, herunterladen oder ins eigene
  Konto kopieren – auch öffentliche Ordner und Links mit Passwort
- **Download-Statistik** für Dateien und ganze Ordner: Downloads gesamt, Balken pro Land, Verlauf seit
  der letzten Abfrage und beliebteste Dateien. Die App liest sie unsichtbar von der 1fichier-Webseite
  (die API bietet keine Statistik); beim ersten Mal fragt sie nach der Anmeldung dort
- **Android-Dateiauswahl**: 1fichier-Dateien direkt im „Datei anhängen“-Dialog anderer Apps wählen,
  gelesen wird nur, was gebraucht wird, ohne Vorab-Download
- **An JDownloader senden**: Dateien, ganze Ordner (samt Unterordnern) oder eine Auswahl gehen über
  die MyJD-App an JDownloader auf dem PC

**Lesen und Archive**
- **Comics** (CBR, CBZ, CB7, CBT): blättern, Manga von rechts nach links oder durchlaufend, zwei Seiten im
  Querformat, Zoom; die Seite wird gemerkt, am Ende geht es mit dem nächsten Band weiter
- **PDFs** und **E-Books** (EPUB) mit Inhaltsverzeichnis, Schriftgröße und dunkler Ansicht
- **Textdateien**: TXT, NFO, Untertitel, Protokolle, Quellcode …
- **In Archive hineinschauen** (ZIP, RAR, 7z, TAR, ISO …), ohne sie ganz herunterzuladen: Inhalte ansehen, einzeln
  speichern oder alles entpacken. Nicht möglich: Archive mit Passwort und mehrteilige Archive

**Musik, Videos und Bilder**
- **Eingebauter Player** auf Basis der freien Player Media3/ExoPlayer und FFmpeg, spielt direkt von 1fichier
- **Musik**: Ansicht mit großem Titelbild und passenden Farben, Mini-Player, Warteschlange, Zufall,
  Wiederholen, ganze Ordner als Wiedergabeliste, Wiedergabe im Hintergrund und auf dem Sperrbildschirm
- **Songtexte Wort für Wort**: Die Wörter füllen sich im Takt, direkt unter dem Titelbild oder im Vollbild, mit
  Duetten, Hintergrundgesang, Übersetzung und Sprung zur angetippten Zeile. Vier Bewegungen (fließend, scharfe Kante, Wort für Wort, Karaoke). Aus der Datei, einer passenden `.lrc`- oder `.ttml`-Datei oder
  online aus acht Quellen (LyricsPlus, lrc.red, AMLL, LRCLIB, Unison, NetEase, KuGou, LunaBeat), sortierbar und einzeln abschaltbar
- **Songtext selbst suchen**: Titel und Interpret eingeben, Treffer aller Quellen vergleichen und je Lied einen wählen
- **Videos**: Untertitel, Tonspuren, kleines Fenster (Bild-in-Bild), Gesten für Helligkeit, Lautstärke und
  Spulen, Bediensperre, im Hintergrund weiterhören
- Tempo, Einschlaf-Timer, A-B-Wiederholung, Stille überspringen, weicher Übergang zwischen Liedern;
  lange Titel gehen an der letzten Stelle weiter
- **Bildbetrachter** mit Wischen und Zoom
- Abspielen in einer anderen App (z. B. VLC) geht weiterhin

**Übertragungen**
- Downloads nach „Download/Fichier M3“ mit Pause und Fortsetzen, auch **ganze Ordner** samt Unterordnern
- **Geprüfte Downloads**: fertige Dateien werden mit der Prüfsumme von 1fichier verglichen
- **Automatisch herunterladen**: neue Dateien in gewählten 1fichier-Ordnern landen im WLAN auf dem Handy
  (gelöscht wird nie etwas)
- Uploads, auch mehrere Dateien und direkt aus dem Android-Teilen-Menü; fertige Uploads öffnen sich beim Antippen
- Warteschlange, 1–5 gleichzeitig, läuft im Hintergrund weiter, Benachrichtigungen, optional nur über WLAN
- Remote-Upload per Link und Liste der Remote-Aufträge

**Automatisches Sichern**
- lädt neue Dateien aus gewählten Ordnern (z. B. Kamera) regelmäßig hoch, auch bei geschlossener App
- Intervall, nur WLAN, nur beim Laden, Statusanzeige

**Konto**
- Speicherplatz (Hot/Cold, zusätzlicher Cold Storage), Abo-Ende, CDN-Guthaben; CDN für eigene Downloads ein/aus
- **Hinweise**, wenn Premium bald abläuft oder der Speicher fast voll ist
- Angebote: aktuelle Preise und Aktionen, unsichtbar von der Preisseite von 1fichier gelesen (sonst
  Richtpreise); gekauft wird immer auf der Seite von 1fichier im Browser
- Gutschein einlösen

**Nach deinem Geschmack**
- Glas-Design, Hell/Dunkel/System, **echtes Schwarz**, Material You oder eigene **Akzentfarbe**, vier **App-Symbole**
- **Startseite** oder Startordner wählen, unnötige Menüpunkte ausblenden, Einstellungen durchsuchen
- **App-Sperre** mit Fingerabdruck, Gesicht oder Displaysperre
- **Widget** mit Speicher und Schnellzugriffen; Schnellzugriffe bei langem Druck auf das App-Symbol
- 13 Sprachen: Deutsch, Englisch, Französisch, Spanisch, Italienisch, Portugiesisch, Niederländisch,
  Polnisch, Kroatisch, Russisch, Türkisch, Japanisch, Chinesisch (vereinfacht) – ab Android 13 in der App wählbar
- Für Handy und Tablet
- Entwickler-Optionen (in den Einstellungen 7× auf die Versionsnummer tippen): **Demo-Modus** mit
  Beispieldaten für Screenshots ohne persönliche Daten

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

## Datenschutz

Die App spricht nur mit 1fichier (API, Download- und Upload-Server und – für Statistik und Preise –
die 1fichier-Webseite, unsichtbar geladen), mit zwei Ausnahmen:

- **Updates**: Höchstens einmal am Tag fragt die App bei GitHub nach neuen Versionen (in den Einstellungen abschaltbar).
- **Songtexte aus dem Internet** (in den Einstellungen abschaltbar, auch jede Quelle einzeln): Läuft ein Lied ohne Text
  Wort für Wort, gehen Titel, Interpret, Album und Länge an die eingeschalteten Quellen, nacheinander, bis eine einen
  Text Wort für Wort hat: [LyricsPlus](https://github.com/ibratabian17/LyricsPlus), [lrc.red](https://lrc.red),
  [LRCLIB](https://lrclib.net), [Unison](https://unison.betterlyrics.org), NetEase Cloud Music und KuGou. Die Listen der
  [AMLL TTML DB](https://github.com/amll-dev/amll-ttml-db) und von LunaBeat werden auf dem Gerät durchsucht. Diese
  Dienste gehören nicht zur App; die Songtexte gehören ihren Rechteinhabern.

Das Webseiten-Passwort wird nicht gespeichert, nur das Anmelde-Cookie.
Keine Analyse-Dienste, kein Tracking. Der API-Schlüssel verlässt das Gerät nur in Anfragen an die
1fichier-API. Favoriten, Farben und der Statistik-Verlauf bleiben auf dem Gerät.

## ☕ Unterstützen

Fichier M3 ist kostenlos und ohne Werbung. Wenn dir die App gefällt, kannst du die Entwicklung mit
einer kleinen Spende unterstützen:

<a href="https://ko-fi.com/consti75"><img src="https://ko-fi.com/img/githubbutton_sm.svg" alt="Auf Ko-fi unterstützen"/></a>

## Lizenz

Auswahl und Reihenfolge der Songtext-Quellen folgen der quelloffenen (GPLv3) Songtext-Funktion von
[Morphe](https://github.com/MorpheApp/morphe-patches). Diese App hat mit Morphe sonst nichts zu tun.

Fichier M3 ist freie Software unter der [GNU General Public License v3.0](LICENSE) (GPL-3.0-only).
Vorbereitung für F-Droid: [docs/FDROID.md](docs/FDROID.md).

## Bauen

Kotlin, Jetpack Compose, Material 3, Media3, WorkManager. `./gradlew assembleRelease` (Android SDK, JDK 17+).
GitHub Actions baut bei jedem Push eine signierte Release-APK (Secrets `SIGNING_KEYSTORE_BASE64` und
`SIGNING_PASSWORD`; ohne sie wird mit dem Debug-Schlüssel signiert).

- Wie die App mit 1fichier spricht: [docs/API.md](docs/API.md)
- Analyse der offiziellen App: [docs/APK-ANALYSE.md](docs/APK-ANALYSE.md)
- Texte liegen in `tools/i18n/<sprache>.txt`; `python3 tools/i18n/gen_strings.py` prüft sie und
  schreibt alle `strings.xml`

## Verwendete freie Software

- [AndroidX](https://github.com/androidx/androidx), Jetpack Compose und
  [Media3/ExoPlayer](https://github.com/androidx/media) (Apache 2.0)
- [libarchive](https://www.libarchive.org) (BSD) mit [libarchive-android](https://github.com/zhanghai/libarchive-android) (Apache 2.0)
- [nextlib](https://github.com/anilbeesetti/nextlib) mit Decodern von [FFmpeg](https://ffmpeg.org) (GPLv3)
- [Haze](https://github.com/chrisbanes/haze) für die Glas-Unschärfe (Apache 2.0)
- [zxing-android-embedded](https://github.com/journeyapps/zxing-android-embedded) für QR-Codes (Apache 2.0)
