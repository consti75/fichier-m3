# Fichier M3 – Hinweise für Claude Code

## Projekt
Inoffizielle, kostenlose 1fichier-App für Android (Kotlin, Jetpack Compose, Material 3).
Der Besitzer programmiert nicht selbst: auf Deutsch antworten, Schritte selbst erledigen,
nach Änderungen sagen, was er auf dem Handy testen soll. Er hat ein 1fichier-Premium-Konto,
ein Redmi-Smartphone (Android 16, HyperOS 3) und ein Xiaomi Pad 6.

## Bauen
- CI: `.github/workflows/build.yml` baut bei jedem Push eine optimierte Release-APK (R8),
  signiert mit dem festen Schlüssel aus den GitHub-Secrets `SIGNING_KEYSTORE_BASE64` und
  `SIGNING_PASSWORD` (Alias `fichierm3`, PKCS12). Artifact `fichier-m3-apk`.
- Lokal: `./gradlew assembleRelease` bzw. `assembleDebug` (Android SDK 37.2, JDK 17+). Ohne die
  Umgebungsvariablen `SIGNING_KEYSTORE`/`SIGNING_PASSWORD` wird mit dem Debug-Schlüssel signiert.
- Release: läuft von selbst (Wunsch des Besitzers). `.github/workflows/release.yml` veröffentlicht bei jedem Push auf `main`
  die Version aus `app/build.gradle.kts`, wenn es dazu noch keinen Release gibt (Text: `.github/release-notes.md` und
  `.github/releases/`). Also: neue Version erst auf dem Arbeitszweig bauen lassen, dann nach `main` schieben und prüfen, ob
  der Release da ist. Achtung: Was auf `main` eine neue Versionsnummer hat, bekommen alle Nutzer als Update.
- Debug-Builds ruckeln bei Compose deutlich: Leistung immer mit Release-Build beurteilen.

## Code
`app/src/main/java/io/github/consti75/fichierm3/`
- `FichierApi.kt` – API-Client (alle Endpunkte), alle Anfragen nacheinander mit 500 ms Abstand
- `Session.kt` – Anmeldung (QR-Code über `device/register.cgi` oder API-Schlüssel)
- `KeyVault.kt` – API-Schlüssel verschlüsselt im Android Keystore
- `AppSettings.kt` – Einstellungen (Parallelität, WLAN, Design, Sortierung)
- `MainViewModel.kt` – Zustand, Ordner-Cache, alle Aktionen
- `AppActivity.kt` – Navigation (schwebende Glas-Leiste `GlassPillBar`), `GlassBackdrop`, Teilen-Menü, Links, Sperre.
  Heißt nicht mehr `MainActivity`: Diesen Namen trägt der Standard-`activity-alias` im Manifest (App-Symbole, `AppIcon.kt`),
  damit das Symbol auf dem Startbildschirm Updates übersteht. Alias nie umbenennen.
- `ListingStore.kt`, `AccountIndex.kt` – gemerkte Ordnerinhalte bzw. Liste aller Dateien des Kontos (1 Abfrage/Stunde)
- `Marks.kt` (Favoriten/Farben), `MenuAction.kt` (ausblendbare Menüpunkte), `AppLock.kt`, `StorageWidget.kt`,
  `AccountWatch.kt` (Hinweise Premium/Speicher), `Links.kt` (1fichier-Links aus Text)
- `Updater.kt` + `ui/UpdateDialog.kt` – Updates in der App (GitHub-Releases, höchstens 1×/Tag, prüft Größe, SHA-256, Paketname).
  Geht nur, wenn das Repo öffentlich ist. Berechtigung in `app/src/updater/AndroidManifest.xml`; F-Droid baut mit `-Pupdater=false`
- `player/` – `PlayerHub` (ein ExoPlayer für alles, Zustand als Flow), `PlaybackService` (Media-Sitzung),
  `VideoActivity`, `FichierDataSource` (holt Links von 1fichier, erneuert abgelaufene genau einmal), `Lyrics`, `ImageCache`
- `player/Lyrics.kt` – Songtexte: liest LRC (auch mit Wort-Zeiten), TTML, Lyricsfile (YAML von LRCLIB); `ui/LyricsView.kt` zeichnet sie Wort für Wort
- `player/LyricSources.kt` – Songtext-Quellen (`LyricSource`, `OnlineLyrics.find` fragt versetzt nach Reihenfolge und endet beim
  ersten Text Wort für Wort, `SongMatch` vergleicht Namen auch über Schriften hinweg, `OwnLyrics` = Wahl von Hand je Datei).
  `ui/LyricSearch.kt` – Suche von Hand, Quellen sortieren. Quellen ändern sich: mit echter Abfrage prüfen, nicht raten
- `player/LyricClock.kt` – `SmoothClock` (gleichmäßige Uhr für Songtexte), `FlowPath` (Weg der hellen Kante), `LyricMotion` (vier Arten)
- `reader/` – Lesen: `ReadKind` (welche Endung was ist), `ReadSource` (Server, Download, aus Archiv), `Archives` (libarchive),
  `ZipDirectory` (ZIP über das Verzeichnis am Ende, spart Anfragen), `Pages` (Comic/PDF-Seiten), `Book` (EPUB), `ReadMarks` (Lesestellen).
  Dazu `ui/ReaderScreen.kt` (Rahmen, `model.readers` ist ein Stapel), `PageReader`, `BookReader` (WebView ohne JavaScript und Internet),
  `TextReader`, `ArchiveScreen`, `Zoomable`
- `ui/AppMenu.kt` – alle Menüs (`AppMenu`, `MenuItem`, `MenuTiles`, `MenuPages`): öffnen sich an der Berührung (`TouchPoint`)
- `ui/GlassBar.kt` – Glas-Bausteine (`GlassPillBar`, `glassTopBar`, `glassPanel`, `GlassGroup`, `GlassFab`, `GlassBackdrop`, Haze-Unschärfe)
- `transfer/` – Downloads/Uploads: Liste (JSON-Datei), `TransferRunner` (Ablauf), `TransferJobService` (ab Android 14)
  bzw. Worker, Benachrichtigungen, `Whirlpool` (Prüfsumme), `FolderSync` (Ordner automatisch laden, löscht nie)
- `ui/` – Bildschirme (Login, Dateien, Übertragungen, Einstellungen, Angebote, Sichern), Dialoge, Theme
- `backup/` – automatisches Sichern (WorkManager-Job, gemerkte Dateien in `backup_seen.json`)
- `FichierDocumentsProvider.kt` – Dateien im Android-Dateiauswahl-Dialog anderer Apps (nur lesen,
  Proxy-Dateinummer mit Range-Anfragen, kein Vorab-Download)
- `Demo.kt` – Demo-Modus (`DemoApi` mit Beispieldaten, Entwickler-Optionen: 7× auf Version tippen)
- `stats/WebStats.kt` – Download-Statistik: lädt die Web-Konsole (`console/index.pl`) unsichtbar in einem
  WebView, meldet per JavaScript an (Passwort wird nicht gespeichert, nur Cookies), liest Downloads über
  `files.pl`/`info.pl` (siehe 1.2); API hat dafür keinen Endpunkt. `diagnostics()` liefert anonymisierten
  Seitenaufbau, falls das Auslesen scheitert (Menü „Diagnose senden“)
- `ui/StatsScreen.kt` – native Statistik-Ansicht (Gesamt, meiste/wenigste, Balken pro Land)
- `stats/WebPrices.kt` – liest `tarifs.html` unsichtbar (Aufbau siehe 1.3) für die Angebote-Ansicht
  (`ui/OffersScreen.kt`), sonst Richtpreise; `stats/PageLoader.kt` lädt Seiten im unsichtbaren WebView
- `L.kt` – App-Sprache (LocaleManager) und `tr()` für Texte außerhalb von Compose

## Regeln
- Eigenes Icon, eigener Name. Code aus der offiziellen App darf (laut Besitzer) übernommen
  werden, wenn er dort wirklich besser gelöst ist. Hinweis: Er ist mit R8 verschleiert und
  View-basiert, meist ist eine eigene Compose-Lösung sinnvoller. Vor einer Veröffentlichung
  des Repos übernommene Stellen prüfen (Urheberrecht DSTORAGE).
- Original-APK und kompletter dekompilierter Code nicht ins Repo.
- Keine API-Schlüssel, Tokens oder Passwörter in Code, Logs, Commits oder Chat.
- 1fichier sperrt IPs bei zu vielen Anfragen: nichts parallel abfragen, nicht blind wiederholen.
- Immer klar als „inoffiziell“ kennzeichnen, keine Werbung. Käufe (Premium, Cold Storage)
  nur über die Seiten von 1fichier, kein eigenes Bezahlsystem.

## Aufgaben
Erledigt (0.4): CDN-Guthaben (+ Schalter `use_cdn`), zusätzlicher Cold Storage, Angebote mit
Richtpreisen (Kauf nur über 1fichier.com/tarifs.html), Datei-Passwörter und Beschreibung
(`file/chattr.cgi`), erweiterte Ordnerfreigabe, automatisches Sichern (`backup/`), 13 Sprachen
mit Sprachwahl.
0.4.1: Datei-/Ordner-Menüs scrollbar (vorher auf HyperOS nicht antippbar, wenn das Menü etwa
bildschirmhoch war), Angebote mit Reiter „Live“ (WebView mit 1fichier.com/tarifs.html, nur diese
Seite in der App, alle anderen Links im Browser) und „Übersicht“ (Richtpreise als Ersatz).
0.5: neues Logo (Würfel, weißer Hintergrund, Mipmap-PNGs), 1fichier im Android-Dateiauswahl-Dialog
(`FichierDocumentsProvider`), „An JDownloader senden“ (Datei, Ordner samt Unterordnern, Auswahl) per
Teilen an die MyJD-App `com.simonsturge.myjdownloader` bzw. offizielle `org.appwork.myjdandroid`,
sonst Zwischenablage + Teilen-Auswahl.
1.0: Download-Statistik über die Web-Konsole (`console/index.pl`, eigene Web-Anmeldung im WebView),
Demo-Modus für Screenshots, neues Logo auch beim Anmelden, README Englisch (`README.md`) und
Deutsch (`README.de.md`) mit Screenshots aus dem Demo-Modus (`docs/screenshots`), erster Release.
1.1: sichtbare Web-Konsole entfernt (Besitzer will keine Webseite in der App), Statistik jetzt nativ
(`StatsScreen.kt`) für Dateien und Ordner (max. 25 Dateien, nacheinander). Aufbau der echten
Statistik-Seite unbekannt: bei Fehlern Diagnose-Text vom Besitzer auswerten.
1.2: Diagnose zeigte: Konsole lädt Dateien per JavaScript (`<a href="#" onclick="return false">`),
kein Statistik-Link. Jetzt wie das Konsolen-Skript: `console/files.pl?dir_id=…&oby=0&search=` (li[rel],
Datei-Code nach dem letzten `_`), dann POST `console/info.pl` mit `selected[]=<rel>` (bis 100 Dateien;
Zeilen `tr.t`/`tr.t1` = Downloads, Summenzeile Zelle 3). Quelle: Userscript „1fichier tools“
(greasyfork 6728) und Plowshare-Modul. Spalte mit dem Land noch unbestätigt (Diagnose enthält
info.pl-Aufbau). Angebote ohne WebView-Reiter (nativ, `WebPrices`), Ko-fi-Link
(https://ko-fi.com/consti75, wie bei MEGA Untis) in Einstellungen, README und `.github/FUNDING.yml`.
1.2.1: Test des Besitzers: Statistik scheiterte schon an files.pl (Datei nicht gefunden), Preisseite
lieferte viel doppeltes (Reiter für Laufzeiten, Karten ohne erkannte Überschrift). Diagnose wird jetzt
als Textdatei geteilt (`ui/ShareDiagnostics.kt`, FileProvider `${applicationId}.files`) und enthält die
rohen Antworten von files.pl/info.pl bzw. das bereinigte HTML von tarifs.html (`data-fm-hidden` =
unsichtbar). Zusätzlich: Suche per Name (`files.pl?dir_id=0&search=…`), Code irgendwo im Element.
1.3: echter Aufbau (Diagnose des Besitzers, Dezember 2026):
- Fehler „files.pl: no result“: neuer WebView meldete zuerst about:blank als geladen, XHR lief dort ins
  Leere. `onPageFinished` ignoriert jetzt about:-Seiten.
- files.pl: `<li class="file ext_gif" rel="C_<dir>_<code>"><div class="dF"><a …>Name</a></div><div class="dD">…`
  (Suche: Parameter `search`).
- info.pl ist eine ganze Seite „File statistics“: Tabelle Datei/Größe/Prüfsumme, `h2` „Downloads by date“
  mit Tabelle Date | Downloads (`td.dt-num`), lädt jVectorMap (Weltkarte). Länderwerte vermutet im
  Karten-Skript (`"FR": 12`) oder in einer Tabelle – noch mit einer Datei MIT Downloads zu bestätigen
  (die getestete hatte keine). „Statistiken werden alle 24 Stunden aktualisiert.“
- tarifs.html: `.tier` (`.tier-name`, `.tier-from`, `.tier-badge`, `.tier-feat` mit „ · “, `.tier-price`,
  Klasse `current` = eigener Tarif), danach je Tarif `h2.plans-title` + `.notice` + `.plans` mit
  `a.plan` (`.promo-tag`, `.plan-dur`, `.plan-now`, `s.plan-was`, `.plan-meta`, Klasse `best`, href
  `console/abo.pl?abo=N` bzw. `cdn.pl?ddl=N`), Hinweise `.tier-notes p`, Aktion `#promobar a`.
  Seite ist Englisch/Französisch (`?lg=`). Echte Antworten liegen nicht im Repo.
1.3.1: Beim ersten Öffnen scheiterten Statistik und Preise (zweiter Versuch ging): vollständiges Laden
der Seiten (Bilder, Karte) dauerte im frischen WebView zu lange. `stats/PageLoader.kt`: keine Bilder
(`blockNetworkImage`), wartet nur auf das neue Dokument (Markierung `window.__fm_old`, `readyState`),
45 s; Statistik und Preise versuchen es bei Fehler einmal automatisch erneut; Grund wird klein angezeigt.
1.5.0: Durchgehendes Glas-Design wie in MEGA Untis (`ui/GlassBar.kt`, Haze 1.6.10): schwebende
Glas-Navigationsleiste mit gleich breiten, exakt zentrierten Knöpfen, Option zum Ausblenden des Textes
mit größeren Symbolen (22 dp → 30 dp, Bereich „Glas-Design“ in den Einstellungen), verschwimmende
Kopfzeilen (`glassTopBar`), Glas-„Neu“-Knopf (`GlassFab`), Glas-Karten (`glassPanel`/`GlassGroup`),
`GlassBackdrop`, Fenster-Unschärfe hinter `AppSheet` (Android 12+) sowie Sprung zurück ins
Startverzeichnis bei erneutem Tippen auf „Dateien“ (`MainViewModel.goHome()`).
1.5.1: GPLv3 (`LICENSE`, README-Abschnitt), F-Droid-Vorbereitung: `fastlane/metadata/android/` (Texte, Symbol,
Bilder, `changelogs/<versionCode>.txt` je Version nachpflegen), `docs/FDROID.md`, Vorlage
`docs/fdroid/io.github.consti75.fichierm3.yml` (Anti-Feature NonFreeNet), Build ohne `dependenciesInfo`/`vcsInfo`.
1.6.0: Ordner-Speicher, neue Übertragungs-Warteschlange, Konto-Suche, Aufräumen, ganze Ordner laden.
1.7.0: Player auf Basis von Media3 + nextlib/FFmpeg (Besitzer will keinen selbst gebauten Player), Musik-Ansicht
im Stil von YouTube Music, Songtexte (LRCLIB nur auf Wunsch), Bildbetrachter. APK dadurch ca. 15,6 MB.
1.8.0: 1fichier-Links, Zugriff beschränken, Virenprüfung (1fichier löscht bei Treffer: immer vorher warnen),
Prüfsumme nach Downloads (bei Fehler nie löschen), `FolderSync`, Statistik-Verlauf, Konto-Hinweise.
1.9.0: Favoriten/Farben, Wischgesten, App-Sperre, Widget, Schnellzugriffe (`res/xml/shortcuts.xml`), Akzentfarben,
echtes Schwarz, App-Symbole, Startseite/Startordner, Menüs anpassen, Einstellungs-Suche.
1.10.0: Songtexte Wort für Wort (Vorbild YouTube Music Morphe), Updates in der App, `AppMenu` statt `AppSheet`,
fertige Uploads vom Server öffnen, Wischgesten repariert.
1.10.1: Besitzer sah keine Songtexte, weil die Suche ab Werk aus und versteckt war und einfacher Text in der Datei sie
verhinderte. Jetzt `LiveLyric` unter dem Titelbild, einmalige Frage (`PlayerHub.lyricChoice`: null = nicht gefragt),
Internet-Text ersetzt den aus der Datei nur, wenn er genauer mitläuft (`Lyrics.rank`).
Lehre: Neue Funktionen müssen ohne Suchen sichtbar sein.
1.11.0: Acht Songtext-Quellen nach dem Vorbild von Morphe (Repo MorpheApp/morphe-patches, `patches/lyrics/requests`), Suche ab
Werk an. Prüffall des Besitzers: „二口魔菜 Futakuchi Mana - QUEEN.opus“ (163 s) – LRCLIB kennt es nicht, LyricsPlus/lrc.red nur
unter „二口魔菜“. Nicht eingebaut: bLyrics (API-Schlüssel), SimpMusic (nur eigene Apps), Spotify/Deezer/Musixmatch/Apple direkt
(Konto oder Token), PetitLyrics (Kennung der offiziellen App), QQ direkt (abgelehnt), Kuwo (fand nichts), Genius (403, ohne Zeiten).
1.11.1: Songtext ruckelte. Video des Besitzers Bild für Bild gemessen: `ExoPlayer.currentPosition` steht auf seinem Redmi rund
260 ms still und springt dann um etwa 300 ms. Mitlaufendes deshalb nie direkt an `currentPosition` hängen, sondern an
`PlayerHub.lyricPosition(frame)`. Dazu Auswahl der Bewegung wie bei Morphe.
1.12.0: Lesen (CBR/CBZ/CB7/CBT, PDF, EPUB, Texte) und Archive. libarchive-android statt junrar (UnRar-Lizenz, F-Droid). libarchive
meldet bloße Warnungen als Exception (`ERRNO_WARN` = Eintrag gültig, alles andere abbrechen, sonst Endlosschleife) und erkennt
RAR5-Passwörter nicht (`rar5Locked`). `DisposableEffect(state)`: im `onDispose` steht in `state` schon der neue Wert.
Bewusst nicht: MOBI/AZW, Office, Passwort-Archive (kann libarchive nur bei ZIP), mehrteilige Archive.
Bewusst nicht: Chromecast (unfreier Google-Code, würde F-Droid ausschließen).
0.4.2: Menüs von unten als eigenes `AppSheet` statt ModalBottomSheet (Tipps gingen weiter verloren).
Hinweis: 1fichier.com ist aus der Claude-Umgebung nicht erreichbar, der Aufbau der Preisseite
ist daher unbekannt; ein Zerlegen der Seite (Scraping) wäre erst mit ihrem HTML möglich.

Erledigt (0.3): fester Signaturschlüssel, Release-Build mit R8 (Scrollen flüssiger),
Hot Storage ohne Limit-Anzeige.

Erledigt (0.2): APK-Analyse (1.0.7), QR-Login, Downloads mit Pause/Fortsetzen, Uploads (auch
Teilen-Menü), Ordner/Datei-Verwaltung, Remote-Upload, Ordnerfreigabe, Videos im externen Player,
Suche, Speicherplatzanzeige, Gutschein.

## Neue Version herausbringen (Wunsch des Besitzers)
Jede Version sagt, was neu ist. Zu jeder Versionsnummer gehören:
1. `versionCode`/`versionName` in `app/build.gradle.kts`
2. `.github/releases/<version>.md`: je Zeile `- Englisch · Deutsch` (ohne diese Datei bricht `release.yml` ab;
   `.github/release_notes.py` fasst alle Versionen seit dem letzten Release zusammen)
3. `fastlane/metadata/android/{en-US,de-DE}/changelogs/<versionCode>.txt` (höchstens 500 Zeichen)
4. README.md und README.de.md, wenn Funktionen dazukommen, dazu dieser Abschnitt „Aufgaben“

## Compose-Hinweise
- Kein `ModalBottomSheet`: Auf HyperOS nahm es bei bildschirmhohen Menüs keine Tipps an (auch mit
  scrollbarem Inhalt, 0.4/0.4.1). Der Besitzer mag keine
  Menüs, die von unten hochfahren: immer `AppMenu` (`ui/AppMenu.kt`, eigener Dialog) nehmen.
- Bewegungen (Wischen) nie über `scope.launch { snapTo }` je Ereignis verschieben: Ein verspätetes `snapTo` bricht die
  Animation danach ab (Fehler „Wischen zu Favoriten“ in 1.9.0). Wert direkt setzen, Aktion vor der Animation ausführen.
  Test dafür nur mit `createComposeRule(StandardTestDispatcher())` aussagekräftig.
- Dialoge mit Textfeld lassen sich in Robolectric nicht abbilden (Compose wird nie „idle“).

## Texte und Übersetzungen
- Keine festen Texte im Code: `tr(R.string.…)` (in `L.kt`) bzw. `stringResource`.
- Quelle sind `tools/i18n/<sprache>.txt` (eine Zeile `schlüssel=Text`, `en` ist Standard).
  Nach Änderungen `python3 tools/i18n/gen_strings.py` ausführen: prüft, dass jede Sprache alle
  Schlüssel und dieselben Platzhalter hat, und schreibt alle `strings.xml`. Nie die
  `strings.xml` direkt bearbeiten.
- Neue Texte immer in allen 13 Sprachen anlegen. Schlüssel dürfen keine Java-Wörter sein (`new`).
- Richtpreise stehen in den Texten `price_*` und `prices_disclaimer` (mit Stand-Datum): bei
  Änderungen in allen Sprachen anpassen.

## Offen
- Funktionen, die der Besitzer aus der Web-Oberfläche vermisst und die die API nicht bietet:
  bei ihm konkret nachfragen, welche das sind. Die App-Analyse hilft nur für das, was die
  offizielle App selbst kann.
- Repo ist seit 23.12.2026 öffentlich (Verlauf vorher auf Geheimnisse geprüft), Releases ab v1.10.0 sind da. Für F-Droid fehlt
  nur noch der Antrag (siehe `docs/FDROID.md`). Lizenz: GPLv3 (`LICENSE`).
