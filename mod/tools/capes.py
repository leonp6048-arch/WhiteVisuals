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
    base = {"orbit": "#101a4a", "raster": "#2a0f66", "cape_night": "#cfc9bd"}.get(design, "#101012")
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
for design in ["orbit", "raster", "cape_mono", "cape_blade", "cape_night", "cape_silver"]:
    paint(design).save(OUT / f"{design}.png")
# weiße Fläche für Voxel-Cosmetics (Farbe kommt aus den Ecken)
Image.new("RGBA", (16, 16), (255, 255, 255, 255)).save(OUT.parent / "effect" / "white.png")
print("ok", OUT)
