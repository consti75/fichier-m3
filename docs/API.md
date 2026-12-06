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

`file/ls.cgi`, `file/chattr.cgi`, `file/scan.cgi`, `remote/info.cgi`.
