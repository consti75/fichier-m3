# Fichier M3 – Hinweise für Claude Code

## Projekt
Inoffizielle, kostenlose 1fichier-App für Android (Kotlin, Jetpack Compose, Material 3).
Der Besitzer programmiert nicht selbst: auf Deutsch antworten, Schritte selbst erledigen,
nach Änderungen sagen, was er auf dem Handy testen soll. Er hat ein 1fichier-Premium-Konto,
ein Redmi-Smartphone (Android 16, HyperOS 3) und ein Xiaomi Pad 6.

## Bauen
- CI: `.github/workflows/build.yml` baut bei jedem Push eine Debug-APK (Artifact `fichier-m3-apk`).
- Lokal: `./gradlew assembleDebug` (braucht Android SDK 37.2 und JDK 17+).

## Code
`app/src/main/java/io/github/consti75/fichierm3/`
- `FichierApi.kt` – API-Client (alle Endpunkte), alle Anfragen nacheinander mit 500 ms Abstand
- `Session.kt` – Anmeldung (QR-Code über `device/register.cgi` oder API-Schlüssel)
- `KeyVault.kt` – API-Schlüssel verschlüsselt im Android Keystore
- `AppSettings.kt` – Einstellungen (Parallelität, WLAN, Design, Sortierung)
- `MainViewModel.kt` – Zustand, Ordner-Cache, alle Aktionen
- `MainActivity.kt` – Navigation (NavigationSuiteScaffold), Teilen-Menü
- `transfer/` – Downloads/Uploads: Liste (JSON-Datei), WorkManager-Worker, Benachrichtigungen
- `ui/` – Bildschirme (Login, Dateien, Übertragungen, Einstellungen), Dialoge, Theme

## Regeln
- Eigener Code, eigenes Icon, eigener Name. **Kein Code, keine Grafiken oder Texte aus der
  offiziellen App ins Repo**, auch nicht umgeschrieben Zeile für Zeile.
- Original-APK und dekompilierte Dateien bleiben außerhalb des Repos.
- Keine API-Schlüssel, Tokens oder Passwörter in Code, Logs, Commits oder Chat.
- 1fichier sperrt IPs bei zu vielen Anfragen: nichts parallel abfragen, nicht blind wiederholen.
- Immer klar als „inoffiziell“ kennzeichnen, keine Werbung, keine Bezahlfunktionen.

## Aufgaben
Erledigt (0.2): APK-Analyse (1.0.7), QR-Login, Downloads mit Pause/Fortsetzen, Uploads (auch
Teilen-Menü), Ordner/Datei-Verwaltung, Remote-Upload, Ordnerfreigabe, Videos im externen Player,
Suche, Speicherplatzanzeige, Gutschein.

Offen:
- Auf echtem Gerät testen (Besitzer), Fehler beheben.
- Dateipasswörter setzen (`file/chattr.cgi`, Format erst prüfen).
- Automatisches Sichern von Ordnern (z. B. Kamera).
- Übersetzungen (EN/FR), Texte stehen derzeit direkt auf Deutsch im Code.

## Offen
- Funktionen, die der Besitzer aus der Web-Oberfläche vermisst und die die API nicht bietet:
  bei ihm konkret nachfragen, welche das sind. Die App-Analyse hilft nur für das, was die
  offizielle App selbst kann.
- Fester Signaturschlüssel (GitHub Secret), damit Updates ohne Deinstallieren gehen.
- Lizenz wählen, bevor das Repo öffentlich wird.
