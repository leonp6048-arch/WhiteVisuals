# WhiteVisuals-Server

Node.js (ab 22.13), Express, WebSocket. Datenbank: PostgreSQL über `DATABASE_URL`, sonst lokal SQLite.
Der Server liefert auch die Website aus (nur `index.html`, die Rechtsseiten, `css/`, `js/`, `assets/`, `downloads/`).

## Lokal

```
cd server
npm install
npm test                 # API und WebSocket, mit SQLite und PostgreSQL (PGlite)
node test/dev.js         # http://localhost:8787, Beta: Käufe gratis
npm start                # wie auf dem Hoster, Shop zu, solange keine Stripe-Schlüssel gesetzt sind
```

## Auf Render

1. Bei neon.tech kostenlos ein Projekt anlegen, Connection string kopieren (endet auf `?sslmode=require`).
2. Projekt in ein GitHub-Repository hochladen (`.gitignore` schließt Schlüssel, Bauergebnisse und Datenbanken aus).
3. Render → New → Blueprint → Repository wählen (`render.yaml`), bei `DATABASE_URL` die Neon-Adresse einfügen.
3. Nach dem Start die Adresse (`https://….onrender.com`) eintragen:
   - Mod: `mod/src/main/resources/assets/whitevisuals/backend.txt`, dann neu bauen
     (oder je Spielordner `whitevisuals/backend.txt`; der Launcher schreibt sie).
   - Launcher: `launcher/release.json`.
   - Website: nichts, wenn sie vom selben Server kommt; sonst `<meta name="wv-api">` und `CORS_ORIGINS`.

Kostenlose Render-Dienste schlafen nach 15 Minuten Leerlauf (erste Anfrage dauert dann bis zu einer Minute; Mod und
Launcher verbinden sich danach von selbst neu). Die Daten liegen in Neon und bleiben erhalten. `PAYMENTS=beta` schaltet
alles kostenlos frei; Stripe wird erst benutzt, wenn `PAYMENTS` entfernt ist.

## Umgebungsvariablen

Siehe `.env.example`.

## Endpunkte

| Bereich | Wege |
|---|---|
| Allgemein | `GET /api/health`, `GET /api/shop`, `GET /api/updates/manifest` |
| Konto (Website) | `POST /api/auth/register·login·logout`, `GET·PUT·DELETE /api/me`, `GET /api/me/export`, `POST /api/me/link-code`, `DELETE /api/me/players/:uuid`, `POST·DELETE /api/me/configs` |
| Kauf | `POST /api/shop/checkout`, `POST /api/shop/webhook` (Stripe) |
| Mod-Configs | `GET·POST /api/mc/configs`, `DELETE /api/mc/configs/:id`, `POST /api/mc/configs/:id/share`, `GET /api/mc/configs/shared/:code` |
| Mod | `POST /api/mc/challenge·verify`, `GET /api/mc/me`, `PUT /api/mc/profile`, `PUT·DELETE /api/mc/skin`, `POST·DELETE /api/mc/link`, `GET /api/players`, `GET /api/players/:uuid/skin` |
| Freunde | `GET /api/mc/friends`, `POST /api/mc/friends/request·accept`, `DELETE /api/mc/friends/:uuid`, `POST·GET /api/mc/waypoints`, `DELETE /api/mc/waypoints/:id` |
| Berichte | `POST /api/reports` (ZIP), `GET /api/admin/reports[/:id]` mit Kopf `X-Admin-Token` |
| Kontakt | `POST /api/contact` (Name, E-Mail, Nachricht; Löschung nach 180 Tagen), `GET /api/admin/contacts` mit Kopf `X-Admin-Token` |
| Widerruf | `POST /api/withdrawal` (Name, E-Mail, Vertrag), `GET /api/admin/withdrawals` mit Kopf `X-Admin-Token` |
| Echtzeit | `GET /ws`: erste Nachricht `{"type":"auth","token":…}`, dann `status`, `watch`, `emote`, `inv-watch`, `inventory` |

Anmeldung der Mod: Der Server gibt eine zufällige `serverId`, die Mod meldet sie bei Mojang (`joinServer`),
der Server prüft mit `hasJoined`. Passwort und Zugriffstoken erreichen diesen Server nie.
Konten ohne gültige Microsoft/Mojang-Anmeldung können die Online-Funktionen nicht nutzen.

## Widerrufe

Der Server speichert jeden Widerruf und zeigt der Person eine Eingangsbestätigung zum Speichern. Er verschickt **keine E-Mail**.
Bis ein Mail-Dienst angebunden ist: Eingänge regelmäßig unter `/api/admin/withdrawals` abrufen, per E-Mail bestätigen und erstatten.
Liegt die Website nicht beim selben Server, `<meta name="wv-api">` auch in `widerruf.html` setzen.
