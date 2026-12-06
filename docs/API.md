# 1fichier-API (Notizen)

Zusammengetragen aus Open-Source-Clients (rclone `backend/fichier`, `nunsie/1fichier-ts`).
Nicht gegen die offizielle Doku geprüft.

Basis: `https://api.1fichier.com/v1/`, POST mit JSON, Header `Authorization: Bearer <Schlüssel>`.
Fehler: `{"status":"KO","message":"…"}`, oft mit HTTP 403. „Flood detected“ = zu viele Anfragen.

| Bereich | Endpunkte |
|---|---|
| Ordner | `folder/ls.cgi`, `folder/mkdir.cgi`, `folder/mv.cgi`, `folder/rm.cgi`, `folder/share.cgi` |
| Dateien | `file/ls.cgi`, `file/info.cgi`, `file/rename.cgi`, `file/mv.cgi`, `file/cp.cgi`, `file/rm.cgi`, `file/chattr.cgi`, `file/scan.cgi` |
| Download | `download/get_token.cgi` (Token kurz gültig, Range-Anfragen möglich) |
| Upload | `upload/get_upload_server.cgi`, dann `https://<server>/upload.cgi?id=…` (multipart `file[]`, `did`), dann `https://<server>/end.pl?xid=…` mit Header `JSON: 1` |
| Remote-Upload | `remote/request.cgi`, `remote/ls.cgi`, `remote/info.cgi` |
| Konto | `user/info.cgi` (sehr streng begrenzt) |
