"""Aetheris-Zeichen: ein Stern mit A, einfarbig. Einzige Quelle für alle Fassungen.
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
ICE, WHITE = (77, 255, 181), (255, 255, 255)  # ICE heißt noch so, ist aber das Aurora-Grün


import svgfill

# Aetheris-Zeichen: der geschwungene vierzackige Stern aus der Schreibschrift-Wortmarke (assets/wordmark-script.svg).
# Im 48er-Raster; dieselbe Form steht als SVG-Symbol „mark“ in index.html und im Launcher (launcher/ui/index.html)
_, STAR = svgfill.wordmark_paths()
_x0, _y0, _x1, _y1 = svgfill.bounds([STAR])
CX, CY, K = (_x0 + _x1) / 2, (_y0 + _y1) / 2, 46 / (_y1 - _y0)  # 1 Einheit Rand oben und unten


def mark(size, over=8):
    """Einfarbige Maske des ganzen Zeichens"""
    half = 24 / K
    return svgfill.fill([STAR], (CX - half, CY - half, CX + half, CY + half), size, size, over)


def svg_d():
    return re.sub(r"(-?\d*\.?\d+)[ ,]+(-?\d*\.?\d+)", lambda m: f"{(float(m.group(1)) - CX) * K + 24:.2f} {(float(m.group(2)) - CY) * K + 24:.2f}", STAR)


def svg_paths():
    return f'<path fill="currentColor" d="{svg_d()}"/>'


def ramp(size, top, bottom):
    column = Image.new("RGB", (1, size))
    column.putdata([tuple(round(a + (b - a) * y / max(1, size - 1)) for a, b in zip(top, bottom)) for y in range(size)])
    return column.resize((size, size))


def coloured(size, rgb=WHITE):
    """Einfarbig, ohne Verlauf"""
    img = Image.new("RGBA", (size, size), rgb + (0,))
    img.putalpha(mark(size))
    return img


def tile(size):
    """App-Icon: schwarze Kachel, unten ein Aurora-Lichtrand, darüber das Zeichen"""
    import numpy as np
    n = 1024
    y, x = np.mgrid[0:n, 0:n].astype(np.float64)
    sky = np.array([6, 10, 9]) + (np.array([0, 0, 0]) - np.array([6, 10, 9])) * (y / n)[..., None]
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
    img.paste((180, 255, 225), (0, 0), line.point(lambda v: round(v * 0.22)))
    img.putalpha(shape)
    return img.resize((size, size), Image.LANCZOS)


def main():
    out = ASSETS / "textures/gui/logo"
    out.mkdir(parents=True, exist_ok=True)
    for size in SIZES:
        coloured(size, WHITE).save(out / f"{size}.png", optimize=True)  # weiß, Ui.logo färbt ein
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
        lite = ROOT / "lite/common/src/main/resources/assets/nightclient"  # Lite 1.16.5 und 26.3: Stern in der Leiste, Mod-Icon
        coloured(64).save(lite / "textures/logo.png", optimize=True)
        tile(128).save(lite / "icon.png", optimize=True)
        for page in ("index.html", "launcher/ui/index.html"):  # SVG-Symbol der Website und des Launchers
            path = ROOT / page
            html = path.read_text(encoding="utf-8")
            html = re.sub(r'(<symbol id="mark" viewBox="0 0 48 48">)\s*.*?\s*(</symbol>)', lambda m: m.group(1) + svg_paths() + m.group(2), html, count=1, flags=re.S)
            path.write_text(html, encoding="utf-8", newline="\n")
    print("ok", len(SIZES), "Logos")


if __name__ == "__main__":
    main()
