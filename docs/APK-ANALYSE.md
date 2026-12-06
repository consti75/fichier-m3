# Analyse der offiziellen App

Paket: `com.dstorage.fichier1` (DSTORAGE), untersucht: Version 1.0.7 (vom Besitzer geliefert).

## Zweck
Nur herausfinden, wie die App mit dem Server spricht, soweit die öffentliche API das nicht
beschreibt (Interoperabilität, § 69e UrhG – enge Voraussetzungen, keine Rechtsberatung).
APK und dekompilierte Dateien liegen **nicht** im Repo. Die Ergebnisse stehen in eigenen Worten
in `docs/API.md`. Kein Code und keine Grafiken wurden übernommen.

## Ergebnis

- **Technik:** native Android-App in Kotlin, klassische Views (kein Compose), Retrofit/OkHttp,
  kotlinx-serialization, Room, Glide, ein Download-Paket, ein QR-Scanner, Firebase
  (Analytics, Crashlytics, Messaging). Code mit R8 verkleinert und umbenannt.
- **Anmeldung:** QR-Code aus „Einstellungen → Verknüpfte Geräte“ auf 1fichier.com scannen,
  Gerät per `device/register.cgi` anmelden, danach dient der QR-Inhalt als Bearer-Schlüssel.
  Einzelheiten in `docs/API.md`.
- **Funktionen der offiziellen App:**
  - Einführung (2 Bildschirme), QR-Code scannen, „erfolgreich verbunden“
  - Ordner und Dateien durchsuchen, auch Ordner, die andere freigegeben haben
  - Sortieren nach Name, Größe, Typ, Datum
  - Neuer Ordner, Umbenennen (Datei/Ordner), Verschieben, Kopieren (Dateien), Löschen – jeweils
    mit Rückfrage
  - Dateidetails (Name, Größe, Typ, Datum)
  - Teilen: Dateilink bzw. Ordnerfreigabe
  - Downloads mit Warteschlange, Pause/Fortsetzen, 1–5 gleichzeitig, MP4 mit `inline`
  - Uploads (mehrere Dateien) mit Warteschlange, 1–5 gleichzeitig, als Hintergrunddienst
  - Remote-Upload per URL und Liste der Remote-Uploads
  - Nur über WLAN übertragen (Schalter)
  - Gutschein (Voucher) einlösen
  - Sprache Englisch/Französisch, Debug-Log senden, Abmelden

## Was Fichier M3 zusätzlich kann
Siehe README: Material 3 mit dynamischen Farben, Tablet-Layout, Suche, Mehrfachauswahl,
Speicherplatzanzeige, Videos im externen Player, Teilen-Menü von Android, Anmelden auch mit
API-Schlüssel, Deutsch.
