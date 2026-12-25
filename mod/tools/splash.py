"""Schreibschrift-Wortmarke „Aetheris“ als Textur: Startbildschirm (statt Mojang Studios) und Kopf im Menü, Pause und Laden.

Der Startbildschirm erscheint, bevor die Ressourcen des Spiels geladen sind: Splash.java liest diese Bilder direkt aus dem Jar
und zeichnet sie 1:1 in Bildschirmpixeln, deshalb eine Datei je Höhe. Ui.wordmark nutzt dieselben Dateien.
Schreibt außerdem assets/wordmark-letters.svg: nur die Buchstaben, für Leisten neben dem Stern (Website, Launcher).
Quelle: assets/wordmark-script.svg (mod/tools/wordmark_script.py). Aufruf aus WhiteVisuals/: python mod/tools/splash.py
"""
from pathlib import Path

import re

import numpy as np
from PIL import Image

import svgfill

ASSETS = Path(__file__).resolve().parents[2] / "mod/src/main/resources/assets/whitevisuals/textures/gui"
HEIGHTS = [16, 20, 24, 28, 32, 36, 40, 48, 56, 64, 80, 96, 128]  # dieselbe Liste steht in Splash.java und Ui.java


PEN_HEIGHT = 420   # Vorlage der geschriebenen Wortmarke, Wordmark.java rechnet sie auf Bildschirmgröße herunter
PEN_SECONDS = 2.0  # so lange dauert das Schreiben; Rot 0…255 = Zeitpunkt darin, steht auch in Wordmark.java


def ease(t, x1, y1, x2, y2):
    """Zeitpunkt (0…1), zu dem cubic-bezier(x1, y1, x2, y2) den Fortschritt t erreicht"""
    s = np.linspace(0, 1, 400)
    curve = lambda a, b: 3 * (1 - s) ** 2 * s * a + 3 * (1 - s) * s * s * b + s ** 3
    return np.interp(t, curve(y1, y2), curve(x1, x2))


def pen():
    """Wortmarke mit Schreibzeit je Bildpunkt (Schwünge, Strahlen, Buchstaben) und der Stern einzeln, Zeiten wie im Intro der Website"""
    svg = svgfill.WORDMARK.read_text(encoding="utf-8")
    paths, star = svgfill.wordmark_paths()
    x0, y0, x1, y1 = svgfill.bounds(paths)
    box = (min(x0, 36) - 4, min(y0, 40) - 4, x1 + 4, max(y1, 240) + 4)
    unit = PEN_HEIGHT / (box[3] - box[1])
    w, h = round((box[2] - box[0]) * unit), PEN_HEIGHT
    gx, gy = np.meshgrid(box[0] + (np.arange(w) + 0.5) / unit, box[1] + (np.arange(h) + 0.5) / unit)
    mask, when = np.zeros((h, w)), np.full((h, w), PEN_SECONDS)

    def put(cover, time):
        hit = cover > 0.02
        when[hit] = np.minimum(when[hit], time[hit])
        np.maximum(mask, cover, out=mask)

    # Strahlen des Sterns: Haarlinien von der Mitte nach außen
    for along, across, reach in ((gy - 140, gx - 120, 100), (gx - 120, gy - 140, 84)):
        line = np.clip(1.1 - np.abs(across) * unit, 0, 1) * np.clip(1 - np.abs(along) / reach, 0, 1) ** 0.6 * 0.6
        put(line, 0.1 + 0.9 * np.abs(along) / reach)
    # Schwünge: Zeitpunkt nach der Strecke auf der Mittellinie (die Maske, die auf der Website den Strich freigibt)
    swash = re.findall(r'<path class="wm-swash" d="([^"]+)"', svg)
    middle = re.findall(r'<path class="wm-pen" d="([^"]+)"', svg)
    for shape, line, (start, length) in zip(swash, middle, ((0.35, 1.5), (0.9, 1.1), (0.25, 0.6)), strict=True):
        cover = np.asarray(svgfill.fill([shape], box, w, h)) / 255
        pts = np.array(svgfill.subpaths(line, 80)[0])
        way = np.concatenate([[0], np.cumsum(np.hypot(*np.diff(pts, axis=0).T))])
        rows, cols = np.nonzero(cover > 0.02)
        near = np.empty(len(rows))
        for i in range(0, len(rows), 4000):
            part = slice(i, i + 4000)
            near[part] = way[np.argmin((gx[rows[part], cols[part], None] - pts[:, 0]) ** 2 + (gy[rows[part], cols[part], None] - pts[:, 1]) ** 2, axis=1)] / way[-1]
        time = np.full((h, w), PEN_SECONDS)
        time[rows, cols] = start + length * ease(near, 0.45, 0, 0.2, 1)
        put(cover, time)
    letters = re.search(r'<path id="wm-letters" d="([^"]+)"', svg).group(1)
    a, _, b, _ = svgfill.bounds([letters])
    put(np.asarray(svgfill.fill([letters], box, w, h)) / 255, 0.5 + 1.4 * ease(np.clip((gx - a) / (b - a), 0, 1), 0.45, 0, 0.2, 1))

    out = np.zeros((h, w, 4), np.uint8)
    out[..., 0] = np.clip(when / PEN_SECONDS * 255, 0, 255)
    out[..., 3] = np.round(mask * 255)
    out[mask == 0] = 0
    Image.fromarray(out, "RGBA").save(ASSETS / "pen.png", optimize=True)
    # Stern allein, Quadrat um seine Mitte (120, 140) mit 80 Einheiten nach jeder Seite
    side = 256
    img = Image.new("RGBA", (side, side), (255, 255, 255, 0))
    img.putalpha(svgfill.fill([star], (40, 60, 200, 220), side, side))
    img.save(ASSETS / "penstar.png", optimize=True)
    print("ok pen", w, h, "Stern bei", round((120 - box[0]) * unit / h, 4), round((140 - box[1]) * unit / h, 4), "Seite", round(160 * unit / h, 4))


def main():
    pen()
    out = ASSETS / "splash"
    out.mkdir(parents=True, exist_ok=True)
    for h in HEIGHTS:
        svgfill.wordmark(h).save(out / f"{h}.png", optimize=True)
    svg = svgfill.WORDMARK.read_text(encoding="utf-8")
    letters = re.search(r'<path id="wm-letters" d="([^"]+)"', svg).group(1)
    x0, y0, x1, y1 = svgfill.bounds([letters])
    (svgfill.ROOT / "assets/wordmark-letters.svg").write_text(
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{x0 - 2:.1f} {y0 - 2:.1f} {x1 - x0 + 4:.1f} {y1 - y0 + 4:.1f}" role="img" aria-label="Aetheris">'
        f'<path d="{letters}" fill="#ffffff"/></svg>\n', encoding="utf-8", newline="\n")
    print("ok", len(HEIGHTS), "Wortmarken, aspect", round(svgfill.aspect(), 4))


if __name__ == "__main__":
    main()
