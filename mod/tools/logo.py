"""NightClient-Zeichen: ein N aus zwei ineinandergreifenden Klingen. Einzige Quelle für alle Fassungen.
Schreibt die kleinen Stufen für den Mod (textures/gui/logo/<px>.png) und mit --icons auch App-Icons, Favicons und assets/logo.svg.
Aufruf im Projektordner: python mod/tools/logo.py [--icons]"""
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "mod/src/main/resources/assets/whitevisuals"
SIZES = [12, 14, 16, 18, 20, 22, 24, 26, 28, 30, 32, 36, 40, 44, 48, 56, 64, 72, 80, 96, 112, 128]  # dieselbe Liste steht in Ui.java
ICE, WHITE = (143, 196, 255), (255, 255, 255)


def curve(a, b, c, n=14):
    return [tuple((1 - t) ** 2 * a[k] + 2 * t * (1 - t) * b[k] + t * t * c[k] for k in (0, 1)) for t in (i / n for i in range(n + 1))]


# Zwei gleiche Klingen, die zweite um 180° gedreht: zusammen ein N. Punkte im 48er-Raster; dieselben Formen stehen als
# SVG-Symbol „mark“ in index.html und launcher/ui/index.html
BLADE = [(5, 43), (5, 14)] + curve((5, 14), (5, 5), (13, 5)) + [(17, 5), (39, 39.5), (14, 17.5), (14, 34)]
BLADES = [BLADE, [(48 - x, 48 - y) for x, y in BLADE]]
SHADES = [(WHITE, (160, 200, 255)), ((143, 190, 255), (86, 112, 255))]  # je Klinge oben → unten


def blade(index, size, over=8):
    img = Image.new("L", (size * over, size * over), 0)
    ImageDraw.Draw(img).polygon([(x / 48 * size * over, y / 48 * size * over) for x, y in BLADES[index]], fill=255)
    return img.resize((size, size), Image.BOX)


def mark(size):
    """Einfarbige Maske: die zweite Klinge etwas blasser, damit beide Teile zu unterscheiden sind"""
    from PIL import ImageChops
    return ImageChops.lighter(blade(0, size), blade(1, size).point(lambda v: round(v * 0.72)))


def ramp(size, top, bottom):
    column = Image.new("RGB", (1, size))
    column.putdata([tuple(round(a + (b - a) * y / max(1, size - 1)) for a, b in zip(top, bottom)) for y in range(size)])
    return column.resize((size, size))


def coloured(size):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    for index in (1, 0):
        part = ramp(size, *SHADES[index]).convert("RGBA")
        part.putalpha(blade(index, size))
        img.alpha_composite(part)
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
    print("ok", len(SIZES), "Logos")


if __name__ == "__main__":
    main()
