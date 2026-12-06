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
- `FichierApi.kt` – API-Client, alle Anfragen nacheinander mit 500 ms Abstand
- `KeyVault.kt` – API-Schlüssel verschlüsselt im Android Keystore
- `MainViewModel.kt` – Zustand, Ordner-Cache
- `MainActivity.kt` – Oberfläche

## Regeln
- Eigener Code, eigenes Icon, eigener Name. **Kein Code, keine Grafiken oder Texte aus der
  offiziellen App ins Repo**, auch nicht umgeschrieben Zeile für Zeile.
- Original-APK und dekompilierte Dateien bleiben außerhalb des Repos.
- Keine API-Schlüssel, Tokens oder Passwörter in Code, Logs, Commits oder Chat.
- 1fichier sperrt IPs bei zu vielen Anfragen: nichts parallel abfragen, nicht blind wiederholen.
- Immer klar als „inoffiziell“ kennzeichnen, keine Werbung, keine Bezahlfunktionen.

## Aufgaben (Reihenfolge)
1. APK-Analyse der offiziellen App, siehe `docs/APK-ANALYSE.md` (Besitzer muss die APK liefern).
2. Downloads (`download/get_token.cgi`), Pause/Fortsetzen per HTTP Range, WorkManager.
3. Uploads, auch mehrere Dateien und über das Android-Teilen-Menü.
4. Neuer Ordner, Umbenennen, Verschieben, Kopieren, Löschen (mit Rückfrage).
5. Remote-Upload per URL.
6. Mehr als die Original-App: Ordnerfreigaben, Dateipasswörter, Videos in externem Player,
   automatisches Sichern von Ordnern, Suche, Speicherplatzanzeige.

## Offen
- Funktionen, die der Besitzer aus der Web-Oberfläche vermisst und die die API nicht bietet:
  bei ihm konkret nachfragen, welche das sind. Die App-Analyse hilft nur für das, was die
  offizielle App selbst kann.
- Fester Signaturschlüssel (GitHub Secret), damit Updates ohne Deinstallieren gehen.
- Lizenz wählen, bevor das Repo öffentlich wird.
