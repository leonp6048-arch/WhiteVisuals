"""Aetheris-Zeichen: ein A mit Umlaufbahn, einfarbig. Einzige Quelle für alle Fassungen.
Schreibt die kleinen Stufen für den Mod (textures/gui/logo/<px>.png) und mit --icons auch App-Icons, Favicons und assets/logo.svg.
Aufruf im Projektordner: python mod/tools/logo.py [--icons]"""
import math
import re
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "mod/src/main/resources/assets/whitevisuals"
SIZES = [12, 14, 16, 18, 20, 22, 24, 26, 28, 30, 32, 36, 40, 44, 48, 56, 64, 72, 80, 96, 112, 128]  # dieselbe Liste steht in Ui.java
ICE, WHITE = (143, 196, 255), (255, 255, 255)


def curve(a, b, c, n=14):
    return [tuple((1 - t) ** 2 * a[k] + 2 * t * (1 - t) * b[k] + t * t * c[k] for k in (0, 1)) for t in (i / n for i in range(n + 1))]


# Aetheris: ein A, um das eine Umlaufbahn läuft. Zwei Schenkel (Spitze flach), davor ein Bogen um einen Mittelpunkt
# unter dem Zeichen; um den Bogen ist das A ausgespart. Punkte im 48er-Raster; dieselben Formen stehen als SVG-Symbol
# „mark“ in index.html und im Startbild von launcher/ui/index.html
LEGS = [
    [(20, 4), (28, 4), (14, 44), (5, 44)],
    [(28, 4), (43, 44), (34, 44), (24, 15)],
]
ORBIT = (24, 62, 32.75)       # Mittelpunkt und Radius des Bogens
RING, GAP = 2.5, 5.0          # Breite des Bogens und der Aussparung darum
SPAN, CUT = (224, 316), (216, 324)  # Winkel in Grad (0 = rechts, im Uhrzeigersinn, y nach unten)


def mark(size, over=8):
    """Einfarbige Maske des ganzen Zeichens"""
    n = size * over
    k = n / 48
    img = Image.new("L", (n, n), 0)
    draw = ImageDraw.Draw(img)
    for leg in LEGS:
        draw.polygon([(x * k, y * k) for x, y in leg], fill=255)
    cx, cy, r = ORBIT

    def arc(width, span, value):
        outer = r + width / 2
        draw.arc([(cx - outer) * k, (cy - outer) * k, (cx + outer) * k, (cy + outer) * k], span[0], span[1], fill=value, width=max(1, round(width * k)))

    arc(GAP, CUT, 0)
    arc(RING, SPAN, 255)
    return img.resize((size, size), Image.BOX)


def svg_arc(span):
    cx, cy, r = ORBIT
    point = lambda a: (cx + r * math.cos(math.radians(a)), cy + r * math.sin(math.radians(a)))
    (x1, y1), (x2, y2) = point(span[0]), point(span[1])
    return f"M{x1:.2f} {y1:.2f}A{r:g} {r:g} 0 0 1 {x2:.2f} {y2:.2f}"


def svg_paths(prefix="m"):
    """Schenkel mit ausgesparter Bahn (SVG-Maske), dazu die Bahn als Strich"""
    legs = "".join('<path d="M' + "L".join(f"{x:g} {y:g}" for x, y in leg) + 'Z"/>' for leg in LEGS)
    return (f'<mask id="{prefix}cut" maskUnits="userSpaceOnUse" x="0" y="0" width="48" height="48"><rect width="48" height="48" fill="#fff"/>'
            f'<path d="{svg_arc(CUT)}" fill="none" stroke="#000" stroke-width="{GAP:g}"/></mask>'
            f'<g fill="currentColor" mask="url(#{prefix}cut)">{legs}</g>'
            f'<path d="{svg_arc(SPAN)}" fill="none" stroke="currentColor" stroke-width="{RING:g}"/>')


def ramp(size, top, bottom):
    column = Image.new("RGB", (1, size))
    column.putdata([tuple(round(a + (b - a) * y / max(1, size - 1)) for a, b in zip(top, bottom)) for y in range(size)])
    return column.resize((size, size))


def coloured(size):
    """Einfarbig: Eisblau, ohne Verlauf"""
    img = Image.new("RGBA", (size, size), ICE + (0,))
    img.putalpha(mark(size))
    return img


def tile(size):
    """App-Icon: nachtblaue Kachel, unten der Lichtrand eines Planeten, darüber das Zeichen"""
    import numpy as np
    n = 1024
    y, x = np.mgrid[0:n, 0:n].astype(np.float64)
    sky = np.array([19, 26, 47]) + (np.array([7, 9, 17]) - np.array([19, 26, 47])) * (y / n)[..., None]
    # Planetenrand: großer Kreis unter der Kachel, d = Abstand zur Kante (innen negativ)
    d = np.hypot(x - 512, y - 1980) - 1130
    side = np.cos(np.clip((x - 512) / 560, -1, 1) * np.pi / 2) ** 1.6
    glow = np.where(d > 0, 0.55 * np.exp(-d / 34) + 0.3 * np.exp(-d / 120), 0.3 * np.exp(d / 26)) * side
    sky = sky * (1 - glow[..., None]) + np.array(ICE) * glow[..., None]
    rim = np.exp(-(d / 3.2) ** 2) * side * 0.9
    sky = sky * (1 - rim[..., None]) + np.array([236, 244, 255]) * rim[..., None]
    sky += np.random.default_rng(1).uniform(-0.6, 0.6, sky.shape)  # gegen Stufen im Verlauf
    img = Image.fromarray(np.clip(np.round(sky), 0, 255).astype(np.uint8), "RGB")
    logo = coloured(640)
    shade = Image.new("L", (n, n), 0)
    shade.paste(logo.getchannel("A"), (192, 186))
    img.paste((2, 4, 12), (0, 0), shade.filter(ImageFilter.GaussianBlur(34)).point(lambda v: round(v * 0.6)))
    img.paste(logo, (192, 168), logo)
    shape = Image.new("L", (n * 2, n * 2), 0)
    ImageDraw.Draw(shape).rounded_rectangle([0, 0, n * 2 - 1, n * 2 - 1], radius=470, fill=255)
    shape = shape.resize((n, n), Image.LANCZOS)
    line = Image.new("L", (n, n), 0)  # haarfeiner heller Rand
    ImageDraw.Draw(line).rounded_rectangle([3, 3, n - 4, n - 4], radius=232, outline=255, width=5)
    img.paste((150, 175, 230), (0, 0), line.point(lambda v: round(v * 0.22)))
    img.putalpha(shape)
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
        coloured(184).save(ROOT / "launcher/ui/mark.png", optimize=True)
        for page in ("index.html",):  # SVG-Symbol der Website
            path = ROOT / page
            html = path.read_text(encoding="utf-8")
            html = re.sub(r'(<symbol id="mark" viewBox="0 0 48 48">)\s*.*?\s*(</symbol>)', lambda m: m.group(1) + "\n      " + svg_paths() + "\n    " + m.group(2), html, count=1, flags=re.S)
            path.write_text(html, encoding="utf-8", newline="\n")
    print("ok", len(SIZES), "Logos")


if __name__ == "__main__":
    main()
