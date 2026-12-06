# Analyse der offiziellen App

Paket: `com.dstorage.fichier1` (DSTORAGE), erste öffentliche Beta, Stand September 2026.

## Zweck
Nur herausfinden, wie die App mit dem Server spricht, soweit die öffentliche API das nicht
beschreibt (Interoperabilität, § 69e UrhG – enge Voraussetzungen, keine Rechtsberatung).

## APK beschaffen
Vom eigenen Handy, auf dem die App aus dem Play Store installiert ist, z. B. mit dem
Open-Source-Tool „App Manager“ exportieren. Keine APKs von Spiegelseiten verwenden.

## Vorgehen
1. In einem Ordner **außerhalb** des Repos mit `jadx` bzw. `apktool` öffnen
   (bei Split-APKs reicht für den Code meist `base.apk`).
2. Zuerst prüfen, womit die App gebaut ist (Kotlin/Java, Flutter, React Native, WebView).
3. Nur Schnittstellen suchen: Ablauf „Parameter → Verknüpfte Geräte“, Basis-URLs,
   Endpunkte, Header, Token-Format.
4. Ergebnis in eigenen Worten in `docs/API.md` festhalten. Keine Codeausschnitte.
5. Keine Schutzmechanismen umgehen und nur mit dem eigenen Konto testen.
