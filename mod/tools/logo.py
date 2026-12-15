"""NightClient-Zeichen: ein N aus drei Teilen (durchgehende Schräge, abgesetzte Säulen). Einzige Quelle für alle Fassungen.
Schreibt die kleinen Stufen für den Mod (textures/gui/logo/<px>.png) und mit --icons auch App-Icons, Favicons und assets/logo.svg.
Aufruf im Projektordner: python mod/tools/logo.py [--icons]"""
import random
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "mod/src/main/resources/assets/whitevisuals"
SIZES = [12, 14, 16, 18, 20, 22, 24, 26, 28, 30, 32, 36, 40, 44, 48, 56, 64, 72, 80, 96, 112, 128]  # dieselbe Liste steht in Ui.java
# Punkte im 48er-Raster; dieselben Formen stehen als SVG-Symbol „mark“ in index.html und launcher/ui/index.html
PARTS = [[(5, 18), (14, 32), (14, 42), (5, 42)], [(5, 6), (15, 6), (43, 42), (33, 42), (5, 12)], [(34, 6), (43, 6), (43, 34.5), (34, 22.5)]]
ICE = (143, 196, 255)


def mark(size, over=8):
    """Alpha-Maske des Zeichens, Kantenlänge size"""
    n = size * over
    img = Image.new("L", (n, n), 0)
    d = ImageDraw.Draw(img)
    for part in PARTS:
        pts = [(x / 48 * n, y / 48 * n) for x, y in part]
        d.polygon(pts, fill=255)
        w = n * 1.8 / 48  # runde Ecken wie stroke-linejoin="round"
        d.line(pts + pts[:1], fill=255, width=round(w))
        for x, y in pts:
            d.ellipse([x - w / 2, y - w / 2, x + w / 2, y + w / 2], fill=255)
    return img.resize((size, size), Image.BOX)


def coloured(size):
    """Oben weiß, nach unten Eisblau"""
    column = Image.new("RGB", (1, size))
    column.putdata([tuple(round(245 + (c - 245) * min(1, y / size * 1.15)) for c in ICE) for y in range(size)])
    img = column.resize((size, size)).convert("RGBA")
    img.putalpha(mark(size))
    return img


def tile(size):
    """App-Icon: schwarze Kachel mit leisen Sternen, Zeichen mit blauem Schein"""
    n = 1024
    img = Image.new("RGB", (n, n), (6, 7, 11))
    glow = Image.new("L", (n, n), 0)
    ImageDraw.Draw(glow).ellipse([200, 200, 824, 824], fill=90)
    img.paste((38, 66, 110), (0, 0), glow.filter(ImageFilter.GaussianBlur(150)))
    d, rnd = ImageDraw.Draw(img), random.Random(7)
    for _ in range(46):
        x, y, r, v = rnd.randrange(n), rnd.randrange(n), rnd.choice([1.5, 2, 2.5, 4]), rnd.randrange(60, 170)
        d.ellipse([x - r, y - r, x + r, y + r], fill=(v, v, min(255, v + 20)))
    logo = coloured(600)
    halo = Image.new("L", (n, n), 0)
    halo.paste(logo.getchannel("A"), (212, 212))
    img.paste(ICE, (0, 0), halo.filter(ImageFilter.GaussianBlur(46)).point(lambda v: v * 0.45))
    img.paste(logo, (212, 212), logo)
    shape = Image.new("L", (n * 2, n * 2), 0)
    ImageDraw.Draw(shape).rounded_rectangle([0, 0, n * 2 - 1, n * 2 - 1], radius=460, fill=255)
    img.putalpha(shape.resize((n, n), Image.LANCZOS))
    return img.resize((size, size), Image.LANCZOS)


def main():
    out = ASSETS / "textures/gui/logo"
    out.mkdir(parents=True, exist_ok=True)
    for size in SIZES:
        coloured(size).save(out / f"{size}.png", optimize=True)
    if "--icons" in sys.argv:
        tile(256).save(ASSETS / "icon.png", optimize=True)
        tile(256).save(ROOT / "launcher/ui/icon.png", optimize=True)
        tile(64).save(ROOT / "assets/icon-64.png", optimize=True)
        tile(180).save(ROOT / "assets/apple-touch-icon.png", optimize=True)
        tile(1024).save(ROOT / "launcher/build/icon-1024.png", optimize=True)
        tile(256).save(ROOT / "launcher/build/icon-256.png", optimize=True)
        tile(256).save(ROOT / "launcher/build/icon.ico", sizes=[(s, s) for s in (16, 24, 32, 48, 64, 128, 256)])
        big = Image.new("RGBA", (2048, 2048), (0, 0, 0, 255))
        logo = coloured(1200)
        big.alpha_composite(logo, (424, 424))
        big.save(ROOT / "launcher/build/logo-2048.png", optimize=True)
    print("ok", len(SIZES), "Logo-Größen")


if __name__ == "__main__":
    main()
