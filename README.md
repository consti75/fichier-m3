# Fichier M3

Inoffizielle Android-App für 1fichier im Material-3-Design.

**Diese App ist nicht mit 1fichier.com oder DSTORAGE verbunden und wird von ihnen nicht unterstützt.**
Sie ist ein kostenloses Bastelprojekt ohne Gewinnabsicht und ohne Werbung. Benutzung auf eigene Gefahr.

## Funktionen (0.5)

- 1fichier-Dateien direkt im Android-Dateiauswahl-Dialog anderer Apps auswählen (ohne Vorab-Download)
- Dateien und Ordner per MyJD-App an JDownloader auf dem PC senden

**Anmelden**
- per QR-Code wie die offizielle App (1fichier.com → Einstellungen → Verknüpfte Geräte)
- oder mit API-Schlüssel; der Schlüssel liegt nur verschlüsselt (Android Keystore) auf dem Gerät

**Dateien**
- Ordner durchsuchen, Pfadleiste, Ziehen zum Aktualisieren
- Ordner, die andere für dich freigegeben haben (nur lesen/herunterladen)
- Sortieren nach Name, Datum, Größe, Typ (auf- oder absteigend), Liste oder Raster
- Suche im aktuellen Ordner
- Mehrfachauswahl (lange drücken): herunterladen, verschieben, kopieren, löschen
- Neuer Ordner, Umbenennen, Verschieben, Kopieren, Löschen (immer mit Rückfrage)
- Dateidetails (Größe, Typ, Datum, Prüfsumme, Passwortschutz, Link)
- Link teilen oder kopieren
- Datei-Passwort setzen/ändern/entfernen (auch für mehrere Dateien), Beschreibung bearbeiten
- Ordner freigeben: öffentlicher Link (optional mit Passwort), Freigabe für andere 1fichier-Nutzer
  (nur lesen, darf ändern, Links verbergen)
- Videos und Musik direkt im externen Player streamen (z. B. VLC)

**Übertragungen**
- Downloads nach „Download/Fichier M3“, mit Pause/Fortsetzen (HTTP-Range)
- Uploads, auch mehrere Dateien und direkt aus dem Android-Teilen-Menü
- Warteschlange, 1–5 gleichzeitig, läuft im Hintergrund weiter (WorkManager), Benachrichtigungen
- Nur über WLAN (optional)
- Remote-Upload per Link und Liste der Remote-Aufträge

**Konto und Aussehen**
- Speicherplatzanzeige (Hot/Cold Storage, zusätzlicher Cold Storage), Abo-Ende, CDN-Guthaben
- CDN-Guthaben für eigene Downloads ein-/ausschalten
- Angebote: live die aktuelle Preisseite von 1fichier, dazu eine Übersicht mit Richtpreisen
  (ohne Gewähr); gekauft wird im Browser auf der Seite von 1fichier
- Gutschein einlösen
- Automatisches Sichern: neue Dateien aus gewählten Ordnern (z. B. Kamera) regelmäßig hochladen,
  auch bei geschlossener App (WorkManager); Intervall, nur WLAN, nur beim Laden, Statusanzeige
- 13 Sprachen: Deutsch, Englisch, Französisch, Spanisch, Italienisch, Portugiesisch,
  Niederländisch, Polnisch, Kroatisch, Russisch, Türkisch, Japanisch, Chinesisch (vereinfacht);
  Sprachwahl in der App ab Android 13. Texte: `tools/i18n/*.txt`, daraus erzeugt
  `python3 tools/i18n/gen_strings.py` alle `strings.xml`
- Hell/Dunkel/System, Material You (Farben vom Hintergrundbild), Tablet-Layout mit Seitenleiste

Für die API wird ein Premium-Konto bei 1fichier benötigt.

## Installieren

GitHub → **Actions** → neuester grüner Lauf „APK bauen“ → unten bei **Artifacts** `fichier-m3-apk`
herunterladen, entpacken, APK installieren. Ab Version 0.3 haben alle Builds denselben
Signaturschlüssel: Updates einfach drüber installieren.

### Signatur (einmalig)
Der Schlüssel liegt als zwei Repository-Secrets bei GitHub (Settings → Secrets and variables →
Actions): `SIGNING_KEYSTORE_BASE64` (Schlüsseldatei als Base64) und `SIGNING_PASSWORD`.
Fehlen sie, signiert der Build mit einem wechselnden Debug-Schlüssel.

## Technik

Kotlin, Jetpack Compose, Material 3, WorkManager. Wie die App mit 1fichier spricht, steht in
[docs/API.md](docs/API.md), die Analyse der offiziellen App in [docs/APK-ANALYSE.md](docs/APK-ANALYSE.md).
QR-Scanner: [zxing-android-embedded](https://github.com/journeyapps/zxing-android-embedded) (Apache 2.0).

## Bilder

<p>
<img src="docs/screenshots/login.png" width="200">
<img src="docs/screenshots/dateien.png" width="200">
<img src="docs/screenshots/uebertragungen.png" width="200">
<img src="docs/screenshots/einstellungen.png" width="200">
</p>
