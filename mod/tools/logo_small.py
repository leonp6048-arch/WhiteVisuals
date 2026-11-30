"""Kleines Saturn-Logo (wie dist/discord-logo.png, vereinfacht für kleine Größen) in pixelgenauen Stufen.
Aufruf aus WhiteVisuals/: python mod/tools/logo_small.py  ->  textures/gui/logo/<px>.png"""
import math
from pathlib import Path
from PIL import Image, ImageChops, ImageDraw

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/whitevisuals/textures/gui/logo"
N = 1024
TILT = -18  # Grad, Ring steigt nach rechts an
SIZES = [12, 14, 16, 18, 20, 22, 24, 26, 28, 30, 32, 36, 40, 44, 48, 56, 64, 72, 80, 96, 112, 128]


def ellipse_mask(cx, cy, rx, ry, width=None):
    m = Image.new("L", (N, N), 0)
    d = ImageDraw.Draw(m)
    box = [cx - rx, cy - ry, cx + rx, cy + ry]
    if width:
        d.ellipse(box, outline=255, width=width)
    else:
        d.ellipse(box, fill=255)
    return m


def rotate(m):
    return m.rotate(TILT, resample=Image.BICUBIC, center=(N / 2, N / 2))


def build():
    """Malerreihenfolge: hinterer Ring, Planet (dunkel, Bänder, Rand), dunkle Fuge, vorderer Ring; dann alles neigen"""
    c, cy, R = N / 2, N / 2, 240
    img = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    rings = [(470, 128, 36, (255, 255, 255, 255)), (400, 104, 16, (190, 190, 196, 255))]

    def arcs(draw, start, end, extra=0, color=None):
        for rx, ry, w, col in rings:
            draw.arc([c - rx, cy - ry, c + rx, cy + ry], start, end, fill=color or col, width=w + extra)

    arcs(ImageDraw.Draw(img), 180, 360)  # hinten (obere Hälfte)
    planet = Image.new("L", (N, N), 0)
    ImageDraw.Draw(planet).ellipse([c - R, cy - R, c + R, cy + R], fill=255)
    body = Image.new("RGBA", (N, N), (16, 16, 20, 255))
    bd = ImageDraw.Draw(body)
    for i, (y, w) in enumerate([(cy + 30, 12), (cy + 66, 16), (cy + 104, 10), (cy + 170, 14), (cy + 204, 10)]):
        shade = 150 - i * 14
        bd.rectangle([0, y, N, y + w], fill=(shade, shade, shade + 6, 255))
    img.paste(body, (0, 0), planet)
    ImageDraw.Draw(img).ellipse([c - R, cy - R, c + R, cy + R], outline=(245, 245, 250, 255), width=14)
    # Fuge nur auf dem Planeten, damit der vordere Ring sauber vor ihm liegt
    gap = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    arcs(ImageDraw.Draw(gap), 0, 180, extra=34, color=(8, 8, 10, 255))
    mask = ImageChops.multiply(gap.getchannel("A"), planet)
    img.paste(gap, (0, 0), mask)
    arcs(ImageDraw.Draw(img), 0, 180)  # vorne (untere Hälfte)
    img = img.rotate(-TILT, resample=Image.BICUBIC, center=(c, cy))
    return img.crop(img.getbbox())


logo = build()
w, h = logo.size
side = max(w, h)
square = Image.new("RGBA", (side, side), (0, 0, 0, 0))
square.paste(logo, ((side - w) // 2, (side - h) // 2))
OUT.mkdir(parents=True, exist_ok=True)
for size in SIZES:
    square.resize((size, size), Image.LANCZOS).save(OUT / f"{size}.png", optimize=True)

print("ok", len(SIZES), "Größen")
