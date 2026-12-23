# 1fichier-API (Notizen)

Quellen: Open-Source-Clients (rclone `backend/fichier`, `nunsie/1fichier-ts`) und die eigene
Analyse der offiziellen App 1.0.7 (siehe `docs/APK-ANALYSE.md`). Hier steht nur, **wie der Server
angesprochen wird**, in eigenen Worten. Kein Code aus der offiziellen App.

## Grundsätzliches

- Basis: `https://api.1fichier.com/v1/`
- Anfragen: JSON im Body, `Content-Type: application/json`, Header `Authorization: Bearer <Schlüssel>`.
- Antworten: `status` ist `OK` oder `KO`, bei Fehlern zusätzlich `message`. Bei falschem Schlüssel
  kommt HTTP 401/403. „Flood detected“ = zu viele Anfragen, dann wird die IP eine Weile gesperrt.
- Die offizielle App setzt ein Zeitlimit von 30 s für den Verbindungsaufbau, sonst keines
  (große Uploads/Downloads).

## Anmelden ohne API-Schlüssel: Gerät verknüpfen (QR-Code)

So meldet sich die offizielle App an:

1. Auf 1fichier.com unter **Parameter / Settings → Verknüpfte Geräte (Linked devices)** wird ein
   QR-Code angezeigt. Sein Inhalt ist ein langer Text (Registrierungs-Token).
2. Die App schickt `POST device/register.cgi` **ohne** Authorization-Header mit
   `registration_id` = Inhalt des QR-Codes und `device` = Gerätename
   (Hersteller + Modell + vier Zufallszeichen, ohne Leerzeichen, Bindestriche und Klammern).
3. Antwort `status: OK` → von da an wird **genau dieser Token** als `Bearer`-Schlüssel für alle
   weiteren Anfragen benutzt.

Die normale Anmeldung mit dem API-Schlüssel aus den Kontoeinstellungen funktioniert genauso gut
(gleicher Header).

## Endpunkte, die die offizielle App benutzt

Methode POST, wenn nicht anders angegeben.

| Endpunkt | Inhalt der Anfrage | Antwort (wichtigste Felder) |
|---|---|---|
| `device/register.cgi` | `registration_id`, `device` | `status`, `message` |
| `folder/ls.cgi` | `folder_id` (0/weglassen = Hauptordner), `files: 1` (Dateien gleich mitliefern), optional `sharing_user` (E-Mail, für Ordner, die jemand anderes freigegeben hat) | `folder_id`, `name`, `sub_folders[]` (`id`, `name`, `create_date`, `pass`, `shared`, `email`), `items[]` (`filename`, `url`, `size`, `date`, `checksum`, `content-type`, `pass`, `acl`, `cdn`) |
| `folder/mkdir.cgi` | `name`, `folder_id` (Elternordner) | `status`, `message`, Ordner-ID |
| `folder/mv.cgi` | `folder_id`, `destination_folder_id`, optional `rename` | `old_name`, `new_name` – **Ordner umbenennen** = „verschieben“ in denselben Elternordner mit `rename` |
| `folder/rm.cgi` | `folder_id` | `status` |
| `folder/share.cgi` | `folder_id`, `share: 1` | `url` (Freigabelink) |
| `file/info.cgi` | `url` | `filename`, `size`, `date`, `checksum`, `content-type`, `description`, `pass`, `acl`, `path`, `folder_id`, `cdn` |
| `file/rename.cgi` | `urls: [{url, filename}]` | `urls[]` mit `old_filename`, `new_filename` |
| `file/mv.cgi` | `urls: [...]`, `destination_folder_id` | `status` |
| `file/cp.cgi` | `urls: [...]`, `folder_id` (Ziel) | `status` |
| `file/rm.cgi` | `files: [{url}]` | `status` |
| `download/get_token.cgi` | `url`, optional `inline: 1` (für Videos zum Abspielen) | `url` (Download-Link, kurz gültig), `content-type` |
| `upload/get_upload_server.cgi` | **GET** | `url` (Upload-Server), `id` |
| `remote/request.cgi` | `urls: [...]`, `folder_id` | `status` |
| `remote/ls.cgi` | **GET** | `data[]` (`id`, `request_date`, `execution_date`) |
| `user/info.cgi` | leeres JSON | `email`, `offer`, `subscription_end`, `hot_storage`, `cold_storage`, `available_storage`, `allowed_cold_storage`, `available_cold_storage`, `upload_forbidden`, … |
| `vouchers/check.cgi`, `vouchers/use.cgi` | `voucher`, bei `use` zusätzlich `user_email` (aus `user/info.cgi`) | `status`, `message` |

## Hochladen

1. `GET upload/get_upload_server.cgi` → Server `url` und `id`.
2. `POST https://<url>/upload.cgi?id=<id>` als `multipart/form-data` mit den Feldern
   `did` (Zielordner-ID) und `file[]` (Datei mit Dateiname).
3. Optional (macht die offizielle App nicht, rclone schon): `GET https://<url>/end.pl?xid=<id>`
   mit Header `JSON: 1` liefert die Links der hochgeladenen Dateien.

## Herunterladen

`download/get_token.cgi` liefert einen kurzlebigen Link. Der Link unterstützt HTTP-Range,
damit lassen sich Downloads pausieren und fortsetzen (für jeden neuen Anlauf einen neuen Token holen).

## Weitere bekannte Endpunkte (nicht in der offiziellen App)

`file/ls.cgi`, `file/scan.cgi`, `remote/info.cgi`, `vouchers/ls.cgi`.

Quelle für die Felder unten: die öffentliche OpenAPI-Beschreibung im Projekt
`nunsie/1fichier-ts` (`swagger.yml`), abgeglichen mit rclone.

### `file/chattr.cgi` (von Fichier M3 genutzt)
`{"urls": [...], "pass": "…"}`: Passwort setzen (mind. 6 Zeichen), `"pass": ""` entfernt es.
Weitere Felder: `filename`, `description`, `no_ssl`, `inline`, `cdn`,
`acl: {ip, country, email, premium}`. Antwort: `status`, `updated`, `urls`.

### `user/info.cgi`: weitere Felder
- `cdn`: CDN-Guthaben in GB (Zahl; bei manchen Konten als Text)
- `use_cdn`: ob eigene Downloads das CDN-Guthaben nutzen; per POST `{"use_cdn": 0|1}` setzbar
- `offer`: 0 = kostenlos, 1 = Premium, 2 = Access
- `extended_quota` (TB), `extended_quota_end`: zusätzlicher Cold Storage
- `overquota`, `2fa`, `allowed_cold_storage`, `available_cold_storage`

### `folder/share.cgi`: Optionen
`folder_id`, `share` (0/1), `pass` (mind. 6 Zeichen), `shares: [{email, rw, hide_links}]`.
Achtung: Ein leeres `shares`-Array entfernt alle Nutzer-Freigaben. Fichier M3 sendet `shares`
deshalb nur, wenn Nutzer eingetragen wurden.

### Zugriff, Virenprüfung, Prüfsumme (seit 1.8)
- `file/chattr.cgi` mit `acl: {ip: ["203.0.113.0/24"], country: ["DE"], email: [...], premium: 1}` beschränkt den
  Zugriff, ein leeres `acl` hebt alles auf. `file/info.cgi` liefert das eingestellte `acl` zurück.
- `file/scan.cgi` `{"url": …}`: nur Dateien unter 5 GB, Ergebnis wird 6 Stunden gemerkt. **Bei einem Treffer
  löscht 1fichier die Datei.**
- `checksum` ist Whirlpool (128 Hex-Zeichen), siehe `transfer/Whirlpool.kt`.
- Öffentliche Ordner: `GET https://1fichier.com/dir/<id>?json=1`.

### Grenzen
Höchstens 3 Anfragen pro Sekunde, derselbe Ordner höchstens alle 30 Sekunden, `file/ls.cgi` mit
`folder_id: -1` (alle Dateien des Kontos) höchstens einmal pro Stunde, `user/info.cgi` höchstens alle
5 Minuten. Links von `download/get_token.cgi` gelten 5 Minuten.

### Preise
Die API liefert keine Angebote oder Preise, und die offizielle App enthält keine Kauf-Adressen.
Fichier M3 zeigt öffentlich genannte Richtpreise (ohne Gewähr) und öffnet zum Kaufen
`https://1fichier.com/tarifs.html`.
