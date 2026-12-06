"""Capes der Website (js/voxel.js paintCape) als Minecraft-Umhang-Texturen, vierfache Auflösung (256×128).
Aufruf aus WhiteVisuals/: python mod/tools/capes.py"""
import colorsys
import math
import random
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/whitevisuals/textures/cape"
SS = 4  # Überabtastung für glatte Kanten


def hexc(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))


def gradient(img, x, y, w, h, top, bottom):
    a, b = hexc(top), hexc(bottom)
    d = ImageDraw.Draw(img)
    for i in range(h):
        t = i / max(1, h - 1)
        d.line([(x, y + i), (x + w - 1, y + i)], fill=tuple(round(a[k] + (b[k] - a[k]) * t) for k in range(3)))


def paint(design):
    base = {"orbit": "#101a4a", "raster": "#2a0f66", "cape_night": "#cfc9bd", "cape_grid": "#e6e6ea", "cape_split": "#101012",
            "whitevisuals": "#050506"}.get(design, "#101012")
    img = Image.new("RGB", (256 * SS, 128 * SS), hexc(base))
    d = ImageDraw.Draw(img)
    # Außenseite: 40×64 Pixel ab (4, 4), in Überabtastung
    S = SS
    X, Y = 4 * S, 4 * S

    def rect(x, y, w, h, color):
        d.rectangle([X + x * S, Y + y * S, X + (x + w) * S - 1, Y + (y + h) * S - 1], fill=hexc(color) if isinstance(color, str) else color)

    def frame(color, inset=2, width=2):
        d.rectangle([X + inset * S, Y + inset * S, X + (40 - inset) * S - 1, Y + (64 - inset) * S - 1], outline=hexc(color), width=round(width * S))

    if design == "orbit":
        gradient(img, X, Y, 40 * S, 64 * S, "#14246b", "#3b1660")
        frame("#ffffff")
        def arc(rx, ry, start, end, width, color):
            pts = []
            for i in range(41):
                a = start + (end - start) * i / 40
                px, py = rx * math.cos(a), ry * math.sin(a)
                r = -0.35
                pts.append((X + (20 + px * math.cos(r) - py * math.sin(r)) * S, Y + (28 + px * math.sin(r) + py * math.cos(r)) * S))
            d.line(pts, fill=hexc(color), width=round(width * S), joint="curve")
        arc(17, 6, math.pi, math.pi * 2, 1.8, "#4dd8ff")
        planet = Image.new("RGB", (18 * S, 18 * S))
        gradient(planet, 0, 0, 18 * S, 18 * S, "#ffd45a", "#e2452c")
        mask = Image.new("L", planet.size, 0)
        ImageDraw.Draw(mask).ellipse([0, 0, 18 * S - 1, 18 * S - 1], fill=255)
        img.paste(planet, (X + 11 * S, Y + 18 * S), mask)
        arc(17, 6, 0, math.pi, 2.2, "#4dd8ff")
        arc(13.5, 4.2, 0, math.pi, 1, "#ffffff")
        for x, y in [(8, 10), (31, 14), (12, 48), (28, 53), (20, 57)]:
            rect(x, y, 1.5, 1.5, "#ffffff")
    elif design == "raster":
        for y in range(16):
            for x in range(10):
                if (x + y) % 2:
                    r, g, b = colorsys.hls_to_rgb(((185 + y * 8) % 360) / 360, 0.6, 0.95)
                    rect(x * 4, y * 4, 4, 4, (round(r * 255), round(g * 255), round(b * 255)))
                else:
                    rect(x * 4, y * 4, 4, 4, "#2a0f66")
    elif design == "cape_mono":
        rect(15, 0, 10, 64, "#ff2f45"); rect(9, 0, 2, 64, "#ffffff"); rect(29, 0, 2, 64, "#ffffff")
    elif design == "cape_blade":
        rnd = random.Random(61)
        for y in range(0, 64, 8):
            for x in range(0, 40, 8):
                rect(x, y, 8, 8, rnd.choice(["#17171a", "#222226", "#303036", "#1c1c20"]))
        sword = [".............kkk", "............kwwk", "...........kwgwk", "..........kwgwk.", ".........kwgwk..", "........kwgwk...", ".......kwgwk....", "..kk..kwgwk.....",
                 "..kdkkwgwk......", "...kdkgwk.......", "...kddkk........", "....kddk........", "...kgkkddk......", "..kgk..kkk......", "kkgk............", "kdk............."]
        tone = {"k": "#0b3a44", "w": "#d6fffb", "g": "#3fe0d8", "d": "#8a5a2e"}
        for y, row in enumerate(sword):
            for x, c in enumerate(row):
                if c != ".":
                    rect(4 + x * 2, 16 + y * 2, 2, 2, tone[c])
    elif design == "cape_night":
        rect(2, 2, 36, 60, "#fbf8f1")
        font = None
        for name in ["C:/Windows/Fonts/YuGothB.ttc", "C:/Windows/Fonts/msgothic.ttc", "C:/Windows/Fonts/meiryob.ttc"]:
            try:
                font = ImageFont.truetype(name, 21 * S)
                break
            except OSError:
                continue
        if font:
            for ch, y in [("白", 26), ("夜", 49)]:
                d.text((X + 20 * S, Y + y * S), ch, font=font, fill=hexc("#23232e"), anchor="ms")
        rect(27, 52, 7, 7, "#d92c3a")
    elif design == "whitevisuals":
        # Hauptumhang: reines Schwarz-Weiß, scharf. Doppelrahmen, großer Saturn mit Ring, feine Sterne, Signatur-Strich unten.
        rect(0, 0, 40, 64, "#050506")
        frame("#ffffff", 1.5, 1)
        frame("#ffffff", 3.2, 0.5)
        cx, cy = 20, 27
        def ring(rx, ry, start, end, width):
            pts = []
            for i in range(81):
                a = start + (end - start) * i / 80
                px, py = rx * math.cos(a), ry * math.sin(a)
                r = -0.32
                pts.append((X + (cx + px * math.cos(r) - py * math.sin(r)) * S, Y + (cy + px * math.sin(r) + py * math.cos(r)) * S))
            d.line(pts, fill=(255, 255, 255), width=round(width * S), joint="curve")
        ring(15, 4.6, math.pi, math.pi * 2, 1.1)  # Ring hinter dem Planeten
        r = 7.5
        d.ellipse([X + (cx - r - 1) * S, Y + (cy - r - 1) * S, X + (cx + r + 1) * S, Y + (cy + r + 1) * S], fill=(5, 5, 6))
        d.ellipse([X + (cx - r) * S, Y + (cy - r) * S, X + (cx + r) * S, Y + (cy + r) * S], fill=(255, 255, 255))
        # Bänder auf dem Planeten: schwarze Linien, an der Kugel abgeschnitten
        band = Image.new("L", (40 * S, 64 * S), 0)
        bd = ImageDraw.Draw(band)
        for off, w in ((-3.2, 0.7), (0.8, 1.1), (4.2, 0.5)):
            bd.line([(0, (cy + off + 3) * S), (40 * S, (cy + off - 3) * S)], fill=255, width=round(w * S))
        disc = Image.new("L", (40 * S, 64 * S), 0)
        ImageDraw.Draw(disc).ellipse([(cx - r) * S, (cy - r) * S, (cx + r) * S, (cy + r) * S], fill=255)
        from PIL import ImageChops
        img.paste((5, 5, 6), (X, Y), ImageChops.multiply(band, disc))
        # vorderer Ringbogen mit schwarzer Fuge, damit er vor dem Planeten liegt
        ring(15, 4.6, 0, math.pi, 2.4)
        ringd = []
        for i in range(81):
            a = math.pi * i / 80
            px, py = 15 * math.cos(a), 4.6 * math.sin(a)
            ringd.append((X + (cx + px * math.cos(-0.32) - py * math.sin(-0.32)) * S, Y + (cy + px * math.sin(-0.32) + py * math.cos(-0.32)) * S))
        d.line(ringd, fill=(5, 5, 6), width=round(0.9 * S), joint="curve")
        ring(15, 4.6, 0, math.pi, 0.6)
        rnd = random.Random(9)
        for _ in range(26):
            x, y = rnd.uniform(5, 35), rnd.uniform(5, 59)
            if (x - cx) ** 2 + ((y - cy) * 1.6) ** 2 < 19 ** 2:
                continue
            s = rnd.choice([0.5, 0.5, 0.75, 1.0])
            rect(x, y, s, s, "#ffffff")
        rect(14, 52, 12, 0.6, "#ffffff")
        rect(19.25, 55, 1.5, 1.5, "#ffffff")
    elif design == "cape_eclipse":
        rect(0, 0, 40, 64, "#000000")
        cx, cy = 20, 26
        for i in range(60, 0, -1):  # Korona: weicher Schein nach außen
            k = i / 60
            v = round(255 * (1 - k) ** 2.2)
            rr = 9 + k * 14
            d.ellipse([X + (cx - rr) * S, Y + (cy - rr) * S, X + (cx + rr) * S, Y + (cy + rr) * S], fill=(v, v, v))
        d.ellipse([X + (cx - 9.4) * S, Y + (cy - 9.4) * S, X + (cx + 9.4) * S, Y + (cy + 9.4) * S], fill=(255, 255, 255))
        d.ellipse([X + (cx - 8.6) * S, Y + (cy - 8.6) * S, X + (cx + 8.6) * S, Y + (cy + 8.6) * S], fill=(0, 0, 0))
        frame("#ffffff", 1.5, 0.75)
        rect(8, 50, 24, 0.5, "#ffffff"); rect(12, 53, 16, 0.5, "#9a9a9a"); rect(16, 56, 8, 0.5, "#5a5a5a")
    elif design == "cape_wave":
        rect(0, 0, 40, 64, "#08080a")
        for k in range(14):
            pts = []
            for i in range(81):
                x = i / 80 * 40
                y = 6 + k * 4.2 + math.sin(x * 0.22 + k * 0.55) * (1.6 + k * 0.12)
                pts.append((X + x * S, Y + y * S))
            shade = round(255 - k * 9)
            d.line(pts, fill=(shade, shade, shade), width=round((0.35 + 0.05 * k) * S), joint="curve")
    elif design == "cape_grid":
        rect(0, 0, 40, 64, "#f4f4f6")
        for i in range(0, 41, 4):  # Fluchtpunkt-Raster: Linien laufen nach unten zusammen
            d.line([(X + i * S, Y), (X + (20 + (i - 20) * 0.25) * S, Y + 64 * S)], fill=(20, 20, 24), width=max(1, round(0.3 * S)))
        y = 0.0
        step = 9.0
        while y < 64:
            d.line([(X, Y + y * S), (X + 40 * S, Y + y * S)], fill=(20, 20, 24), width=max(1, round(0.3 * S)))
            step = max(1.2, step * 0.82)
            y += step
        frame("#141418", 0.5, 1)
    elif design == "cape_constellation":
        rect(0, 0, 40, 64, "#06070c")
        stars = [(9, 10), (16, 15), (24, 12), (31, 18), (27, 27), (19, 31), (12, 27), (20, 41), (14, 49), (26, 50), (20, 57)]
        lines = [(0, 1), (1, 2), (2, 3), (3, 4), (4, 5), (5, 6), (6, 1), (5, 7), (7, 8), (7, 9), (8, 10), (9, 10)]
        for a, b in lines:
            d.line([(X + stars[a][0] * S, Y + stars[a][1] * S), (X + stars[b][0] * S, Y + stars[b][1] * S)], fill=(150, 150, 160), width=max(1, round(0.3 * S)))
        for i, (x, y) in enumerate(stars):
            r = 1.1 if i % 3 == 0 else 0.7
            d.ellipse([X + (x - r) * S, Y + (y - r) * S, X + (x + r) * S, Y + (y + r) * S], fill=(255, 255, 255))
        rnd = random.Random(4)
        for _ in range(40):
            rect(rnd.uniform(2, 38), rnd.uniform(2, 62), 0.4, 0.4, "#8a8a96")
    elif design == "cape_split":
        rect(0, 0, 40, 64, "#ffffff")
        d.polygon([(X + 40 * S, Y), (X + 40 * S, Y + 64 * S), (X, Y + 64 * S)], fill=(6, 6, 8))
        cx, cy, r = 20, 32, 8
        d.ellipse([X + (cx - r) * S, Y + (cy - r) * S, X + (cx + r) * S, Y + (cy + r) * S], fill=(6, 6, 8))
        half = Image.new("L", (40 * S, 64 * S), 0)
        ImageDraw.Draw(half).polygon([(40 * S, 0), (40 * S, 64 * S), (0, 64 * S)], fill=255)
        disc = Image.new("L", (40 * S, 64 * S), 0)
        ImageDraw.Draw(disc).ellipse([(cx - r) * S, (cy - r) * S, (cx + r) * S, (cy + r) * S], fill=255)
        from PIL import ImageChops
        img.paste((255, 255, 255), (X, Y), ImageChops.multiply(half, disc))
    elif design == "cape_aurora":  # Polarlicht: weiche Bänder von Grün über Türkis zu Violett
        gradient(img, X, Y, 40 * S, 64 * S, "#03140f", "#0a0420")
        for k, color in enumerate(["#4dff9a", "#5cffc8", "#6ad8ff", "#b070ff"]):
            pts = []
            for i in range(81):
                x = i / 80 * 40
                pts.append((X + x * S, Y + (14 + k * 9 + math.sin(x * 0.18 + k * 1.3) * 4) * S))
            d.line(pts, fill=hexc(color), width=round((2.6 - k * 0.4) * S), joint="curve")
        for x, y in [(6, 6), (33, 9), (12, 52), (29, 58), (21, 4)]:
            rect(x, y, 0.8, 0.8, "#ffffff")
    elif design == "cape_sunset":  # Verlauf in vier Farben mit tief stehender Sonne und Streifen
        top, bottom = Image.new("RGB", (40 * S, 32 * S)), Image.new("RGB", (40 * S, 32 * S))
        gradient(top, 0, 0, 40 * S, 32 * S, "#1a0a3a", "#ff3d7a")
        gradient(bottom, 0, 0, 40 * S, 32 * S, "#ff6a3d", "#ffd23f")
        img.paste(top, (X, Y)); img.paste(bottom, (X, Y + 32 * S))
        d.ellipse([X + 10 * S, Y + 22 * S, X + 30 * S, Y + 42 * S], fill=hexc("#fff2c8"))
        for i, y in enumerate([34, 37, 40, 43]):
            rect(8, y, 24, 0.6 + i * 0.25, "#ff5a6a")
    elif design == "cape_circuit":  # Leiterbahnen: dunkel mit leuchtenden Linien und Knoten
        rect(0, 0, 40, 64, "#05070a")
        rnd = random.Random(7)
        for _ in range(16):
            x, y = rnd.randrange(3, 37), rnd.randrange(3, 61)
            pts = [(x, y)]
            for _ in range(3):
                if rnd.random() < 0.5:
                    x = max(2, min(38, x + rnd.choice([-1, 1]) * rnd.randrange(4, 10)))
                else:
                    y = max(2, min(62, y + rnd.choice([-1, 1]) * rnd.randrange(4, 12)))
                pts.append((x, y))
            d.line([(X + a * S, Y + b * S) for a, b in pts], fill=hexc("#4fe3ff"), width=max(1, round(0.5 * S)))
            for a, b in (pts[0], pts[-1]):
                d.ellipse([X + (a - 0.9) * S, Y + (b - 0.9) * S, X + (a + 0.9) * S, Y + (b + 0.9) * S], fill=hexc("#e8fcff"))
        frame("#4fe3ff", 1, 0.5)
    else:  # cape_silver
        frame("#e9edf6", 1.5, 2)
        def star(x, y, r, color):
            pts = []
            for i in range(64):
                a = i / 64 * math.tau
                k = r * (0.25 + 0.75 * abs(math.cos(a * 2)) ** 3)  # vierzackig, nach innen gewölbt
                pts.append((X + (x + math.sin(a) * k) * S, Y + (y - math.cos(a) * k) * S))
            d.polygon(pts, fill=hexc(color))
        for y in (16, 33, 50):
            star(20, y, 9, "#e9edf6"); star(20, y, 3.5, "#8fb8ff")
        for x, y in [(7, 8), (33, 8), (7, 56), (33, 56), (9, 25), (31, 42)]:
            star(x, y, 3.5, "#cdd5e6")
    return img.resize((256, 128), Image.LANCZOS)


OUT.mkdir(parents=True, exist_ok=True)
for design in ["whitevisuals", "orbit", "raster", "cape_mono", "cape_blade", "cape_night", "cape_silver", "cape_eclipse", "cape_wave", "cape_grid",
               "cape_constellation", "cape_split", "cape_aurora", "cape_sunset", "cape_circuit"]:
    paint(design).save(OUT / f"{design}.png")
# weiße Fläche für Voxel-Cosmetics (Farbe kommt aus den Ecken)
Image.new("RGBA", (16, 16), (255, 255, 255, 255)).save(OUT.parent / "effect" / "white.png")
print("ok", OUT)
