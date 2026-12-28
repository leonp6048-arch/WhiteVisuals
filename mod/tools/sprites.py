"""Partikel-Bilder der Treffer-Partikel (textures/effect/particles.png) und der Schein der Navigationspfeile (textures/gui/finglow.png).
Je Form zwei Felder untereinander: oben der milchige Körper mit runden Ecken, darunter nur sein weicher Schein.
Reihenfolge = SPRITES in WorldFx.java. Aufruf im Projektordner: python mod/tools/sprites.py"""
import math
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter

TEXTURES = Path(__file__).resolve().parents[2] / "mod/src/main/resources/assets/whitevisuals/textures"
CELL, OVER, FILL = 128, 4, 0.52  # FILL: Anteil des Felds, den die Form füllt; der Rest ist Platz für den Schein


def star(points, inner, turn=0):
    return [(math.sin(math.pi * i / points + turn) * (1 if i % 2 == 0 else inner), math.cos(math.pi * i / points + turn) * (1 if i % 2 == 0 else inner)) for i in range(points * 2)]


def heart():
    out = []
    for i in range(80):
        t = math.tau * i / 80
        out.append((math.sin(t) ** 3 * 0.98, (13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t)) / 16.5 + 0.08))
    return out


# Polygone in -1..1 (y nach oben), dazu die Rundung der Ecken; Striche als (Linien, Breite)
SHAPES = [
    ("poly", star(5, 0.5), 0.15), ("poly", heart(), 0.05), ("poly", [(0, 1), (0.68, 0), (0, -1), (-0.68, 0)], 0.12),
    ("poly", [(math.cos(math.tau * i / 48) * 0.8, math.sin(math.tau * i / 48) * 0.8) for i in range(48)], 0),
    ("poly", [(0.1, 1), (0.5, -0.45), (0.05, -0.95), (-0.45, -0.3)], 0.08), ("poly", [(0, 0.92), (0.88, -0.62), (-0.88, -0.62)], 0.18),
    ("line", [[(math.cos(math.tau * i / 48) * 0.74, math.sin(math.tau * i / 48) * 0.74) for i in range(49)]], 0.3),
    ("poly", [(-0.95, 0.5), (-0.42, 0.02), (0, 0.85), (0.42, 0.02), (0.95, 0.5), (0.74, -0.7), (-0.74, -0.7)], 0.1),
    ("line", [[(0.5, 0.42), (0.3, 0.64), (-0.1, 0.68), (-0.45, 0.5), (-0.45, 0.2), (0, 0), (0.45, -0.2), (0.45, -0.5), (0.1, -0.68), (-0.3, -0.64), (-0.5, -0.42)], [(0, 0.98), (0, -0.98)]], 0.24),
    ("poly", [(0.25, 1), (-0.6, -0.12), (-0.08, -0.12), (-0.25, -1), (0.6, 0.16), (0.08, 0.16)], 0.08),
    ("line", [[(-math.cos(a) * 0.95, -math.sin(a) * 0.95), (math.cos(a) * 0.95, math.sin(a) * 0.95)] for a in (math.pi / 2, math.pi / 6, -math.pi / 6)]
        + [[(math.cos(a) * 0.55, math.sin(a) * 0.55), (math.cos(a) * 0.55 + math.cos(a + d) * 0.32, math.sin(a) * 0.55 + math.sin(a + d) * 0.32)] for a in (math.pi * k / 3 + math.pi / 6 for k in range(6)) for d in (-0.95, 0.95)], 0.15),
    ("poly", star(4, 0.3), 0.08),
]


def mask(kind, data, extra):
    n = CELL * OVER
    img = Image.new("L", (n, n), 0)
    d, r = ImageDraw.Draw(img), n / 2 * FILL
    at = lambda p, k=1: (n / 2 + p[0] * r * k, n / 2 - p[1] * r * k)
    w = max(1, round(extra * r * 2 if kind == "poly" else extra * r))
    if kind == "poly":  # etwas kleiner, dann mit rundem Strich umzogen: runde Ecken, gleiche Größe
        pts = [at(p, 1 - extra) for p in data]
        d.polygon(pts, fill=255)
        paths = [pts + pts[:1]] if extra else []
    else:
        paths = [[at(p) for p in path] for path in data]
    for path in paths:
        d.line(path, fill=255, width=w)
        for x, y in path:
            d.ellipse([x - w / 2, y - w / 2, x + w / 2, y + w / 2], fill=255)
    return img.resize((CELL, CELL), Image.LANCZOS)


def body(shape):
    """Milchglas: heller Rand, innen etwas zarter, von oben beleuchtet; außen 1 px weich"""
    soft = shape.filter(ImageFilter.GaussianBlur(0.9))
    inner = shape.filter(ImageFilter.GaussianBlur(7))
    grey = Image.new("L", shape.size)
    px = inner.load()
    grey.putdata([max(0, min(255, round(255 - 44 * (px[x, y] / 255) ** 3 * (0.35 + 0.65 * y / CELL)))) for y in range(CELL) for x in range(CELL)])
    return Image.merge("RGBA", (grey, grey, grey, soft))


def glow(shape):
    out = Image.new("L", shape.size, 0)
    for radius, share in ((5, 0.75), (12, 0.6)):
        out = ImageChops.lighter(out, shape.filter(ImageFilter.GaussianBlur(radius)).point(lambda v: round(v * share)))
    # zum Feldrand auf genau 0
    edge = Image.new("L", shape.size)
    edge.putdata([round(255 * max(0, min(1, (63 - math.hypot(x - 63.5, y - 63.5)) / 14))) for y in range(CELL) for x in range(CELL)])
    out = ImageChops.multiply(out, edge)
    img = Image.new("RGBA", shape.size, (255, 255, 255, 0))
    img.putalpha(out)
    return img


def main():
    sheet = Image.new("RGBA", (CELL * 8, CELL * 4), (255, 255, 255, 0))
    for i, shape in enumerate(SHAPES):
        m = mask(*shape)
        x, y = i % 8 * CELL, i // 8 * 2 * CELL
        sheet.paste(body(m), (x, y))
        sheet.paste(glow(m), (x, y + CELL))
    sheet.save(TEXTURES / "effect/particles.png", optimize=True)
    (TEXTURES / "effect/particles.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n', encoding="utf-8")
    fin = Image.open(TEXTURES / "gui/fin.png").convert("RGBA").getchannel("A")
    small = Image.new("L", (128, 128), 0)
    small.paste(fin.resize((64, 64), Image.LANCZOS), (32, 32))
    glow(small).save(TEXTURES / "gui/finglow.png", optimize=True)
    (TEXTURES / "gui/finglow.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n', encoding="utf-8")
    print("ok", len(SHAPES), "Partikel")


if __name__ == "__main__":
    main()
