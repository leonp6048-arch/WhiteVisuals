# WhiteVisuals live schalten (Beta)

Reihenfolge einhalten: die Server-Adresse und der Update-Schlüssel stecken im Launcher, also erst eintragen, dann bauen.
Alle Befehle in PowerShell, vom Projektordner `WhiteVisuals` aus.

## 1. Datenbank (Neon, dauerhaft kostenlos)

1. Auf neon.tech ein Konto und ein Projekt anlegen (Region: Frankfurt, `eu-central-1`).
2. Unter „Connection string“ die Adresse kopieren. Sie sieht so aus:
   `postgresql://USER:PASSWORT@ep-….eu-central-1.aws.neon.tech/neondb?sslmode=require`
3. Die Adresse ist ein Passwort: nirgends ins Repository und nicht in einen Chat schreiben.

## 2. GitHub

1. Neues **privates** Repository anlegen, z. B. `whitevisuals`.
2. Hochladen (die `.gitignore` lässt Schlüssel, Datenbanken und Bauergebnisse weg):

```powershell
git init
git add .
git commit -m "WhiteVisuals Beta"
git branch -M main
git remote add origin https://github.com/NAME/whitevisuals.git
git push -u origin main
```

## 3. Render

1. render.com → **New → Blueprint** → Repository wählen. Render liest `render.yaml`.
2. Beim Anlegen fragt Render nach den Werten:
   - `DATABASE_URL`: die Neon-Adresse aus Schritt 1
   - `STRIPE_SECRET_KEY`, `STRIPE_WEBHOOK_SECRET`: **leer lassen** (Beta, es fließt kein Geld)
3. Gesetzt sind schon: `NODE_ENV=production`, `PAYMENTS=beta`, `ADMIN_TOKEN` (zufällig; unter „Environment“ ablesen).
4. Nach dem Deploy prüfen: `https://DEIN-NAME.onrender.com/api/health` muss `"db":"postgres"` und `"payments":"beta"` zeigen.

## 4. Update-Schlüssel und Adressen eintragen

```powershell
cd launcher
node tools/release.js keygen
```

- Legt `launcher/release-keys/update.private.pem` an. **Sicher aufbewahren** (z. B. Passwort-Manager, USB-Stick). Ohne diese Datei
  kann niemand mehr Updates veröffentlichen. Nie hochladen.
- Schreibt den öffentlichen Schlüssel in `launcher/release.json`. Dort jetzt noch die Server-Adresse eintragen:

```json
{ "server": "https://DEIN-NAME.onrender.com", "updateUrl": "", "publicKey": "-----BEGIN PUBLIC KEY-----…" }
```

`updateUrl` leer lassen: dann gilt `https://DEIN-NAME.onrender.com/api/updates/manifest`.
Der Launcher schreibt die Server-Adresse beim Spielstart in die Mod (`whitevisuals/backend.txt`).

## 5. Bauen

```powershell
cd launcher
npm run bundle -- --offline
npm test
npm run dist
```

Ergebnis: `launcher/dist/WhiteVisuals-Setup.exe` und `launcher/bundle/1.21.11/whitevisuals-0.1.0.jar`.

## 6. Veröffentlichen (GitHub Releases)

Die Setup-Datei ist zu groß fürs Repository (über 100 MB). Sie kommt in ein GitHub Release.

```powershell
cd launcher
node tools/release.js publish https://github.com/NAME/whitevisuals/releases/download/v0.1.0
```

1. Auf GitHub → Releases → **Draft a new release**, Tag `v0.1.0`.
2. Hochladen: `launcher/dist/WhiteVisuals-Setup.exe` und `launcher/bundle/1.21.11/whitevisuals-0.1.0.jar`.
3. In `index.html` den Download-Link setzen:
   `<meta name="wv-download" content="https://github.com/NAME/whitevisuals/releases/latest/download/WhiteVisuals-Setup.exe">`
   (Das Repository muss dafür öffentlich sein, sonst kommt bei Besuchern ein 404. Alternativ ein eigenes, öffentliches Repository nur für Releases.)
4. Das neue Update-Verzeichnis und die Seite hochladen; Render baut danach von selbst neu:

```powershell
git add server/updates/manifest.json launcher/release.json index.html
git commit -m "Release v0.1.0"
git push
```

## 7. Live testen

1. Website öffnen, Konto anlegen, einen Tarif „Kostenlos freischalten (Beta)“.
2. Setup installieren, „Mit Shadern“ wählen, Spielen: Der Launcher lädt Sodium, Iris und Complementary von Modrinth.
3. Im Spiel: Modul „Online“ einschalten (echtes Microsoft-Konto nötig), im Freunde-Menü mit dem Code aus der Website
   verknüpfen, im Modulmenü → Configs → „In die Cloud“.
4. Fehlerberichte und Widerrufe abrufen (Kopf `X-Admin-Token` = Wert aus Render):

```powershell
curl.exe -H "X-Admin-Token: DEIN_ADMIN_TOKEN" https://DEIN-NAME.onrender.com/api/admin/reports
```

```powershell
curl.exe -H "X-Admin-Token: DEIN_ADMIN_TOKEN" https://DEIN-NAME.onrender.com/api/admin/withdrawals
```

## Spätere Updates

Version erhöhen (`mod/build.gradle` `version`, `launcher/package.json` `version`), dann Schritt 5 und 6 mit neuem Tag (`v0.2.0`).
Der Launcher lädt neue Mod-Dateien selbst und bietet neue Setups per Knopf an.

## Hinweise

- Render (kostenlos) schläft nach 15 Minuten ohne Besuch; der erste Aufruf dauert dann bis zu einer Minute.
- Echte Zahlungen erst nach rechtlicher Klärung: `PAYMENTS` in Render löschen, Stripe-Werte setzen,
  Webhook-Adresse in Stripe: `https://DEIN-NAME.onrender.com/api/shop/webhook`.
- Rechtsseiten (`impressum.html`, `datenschutz.html`, `agb.html`, `widerruf.html`): markierte Stellen ausfüllen, rechtlich prüfen lassen.
