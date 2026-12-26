"""Erzeugt Schrift, Formen, Icons, Shader und Sprachdateien. Aufruf im Projektordner: python mod/tools/assets.py ."""
import json
import math
import shutil
import sys
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFont

sys.path.insert(0, str(Path(__file__).resolve().parent))
from logo import mark

root = Path(sys.argv[1])
assets = root / "mod/src/main/resources/assets/whitevisuals"
for old in ["textures/font", "textures/gui", "font"]:
    shutil.rmtree(assets / old, ignore_errors=True)
for folder in ["textures/font", "textures/gui/icons", "font"]:
    (assets / folder).mkdir(parents=True, exist_ok=True)

# --- Schrift: Inter Medium und SemiBold, für jede Pixelgröße einzeln gerastert. Das Spiel zeichnet sie 1:1, ohne zu skalieren. ---
# Dieselbe Liste steht in Ui.java
SIZES = list(range(6, 29)) + [30, 32, 34, 36, 38, 40]
TITLE_SIZES = SIZES + [44, 48, 52, 56, 60]  # nur fett, für große Überschriften
WEIGHTS = {"m": 500, "b": 650}
TRACK = -33  # Laufweite in Tausendstel Geviert, an der Vorlage des Nutzers gemessen
latin = [chr(c) for c in range(33, 127)] + list("ÄÖÜäöüß·–—…’„“”°×∞€→←‹›")
cyrillic = [chr(c) for c in range(0x410, 0x450)] + list("ЁёЄєІіЇїҐґ")


SHARP = [0 if a < 2 else round(255 * min(1.0, max(0.0, (a / 255 - 0.2) * 1.6)) ** 0.9) for a in range(256)]  # blasse Säume weg, Kanten satter


SIDES = {"m": {}, "b": {}}  # Rand links und rechts der Tinte und ihre Breite in Tausendstel Geviert
SHIFT = 0xE100  # Zeichen ohne Bild, die um -8 bis +119 Pixel rücken


def drawn(fine, char, width, height, x, y):
    """Zeichen in achtfacher Größe gezeichnet und verkleinert: FreeType zieht es sonst auf ganze Pixel und verfälscht Form und Breite"""
    big = Image.new("L", (width * 8, height * 8), 0)
    ImageDraw.Draw(big).text((round(x * 8), y * 8), char, font=fine, fill=255, anchor="ls")
    return big.resize((width, height), Image.BOX)


def atlas(name, woff, weight, size, chars):
    path = str(root / "mod/tools" / woff)
    font, big, fine = (ImageFont.truetype(path, s) for s in (size, 1000, size * 8))
    for f in (font, big, fine):
        f.set_variation_by_axes([weight])
    # Zeichen, die der Schrift fehlen, zeichnet sie als Kästchen: weglassen, dann nimmt das Spiel seine eigene Schrift
    box = bytes(font.getmask("\uffff"))
    chars = [c for c in chars if font.getmask(c).getbbox() is not None and bytes(font.getmask(c)) != box]
    boxes = {c: font.getbbox(c, anchor="ls") for c in chars}
    ascent = max(-b[1] for b in boxes.values())
    height = ascent + max(1, max(b[3] for b in boxes.values()))
    glyphs = {}
    for char in chars:
        mask, (offset, _) = big.getmask2(char, "L", anchor="ls")  # getbbox der Schrift nennt den Vorschub, nicht die Tinte
        left, right = (round(offset + mask.getbbox()[i]) for i in (0, 2))
        ink = right - left
        # Nur die Tinte, links bündig auf dem Pixel: Das Spiel rückt je Zeichen um die aufgerundete Breite + 1 weiter, die Abstände setzt Ui.spaced
        width = max(1, -(-ink * size // 1000))
        glyph = drawn(fine, char, width, height, -left * size / 1000, ascent).point(SHARP)
        if glyph.crop((width - 1, 0, width, height)).getbbox() is None:
            glyph.putpixel((width - 1, 0), 1)  # das Spiel misst die Breite an der letzten nicht leeren Spalte
        SIDES[name[0]][char] = (left, round(big.getlength(char)) - right + TRACK, ink)
        glyphs[char] = glyph
    cell = max(g.width for g in glyphs.values())
    rows = [chars[i:i + 16] for i in range(0, len(chars), 16)]
    alpha = Image.new("L", (cell * 16, height * len(rows)), 0)
    for y, row in enumerate(rows):
        for x, char in enumerate(row):
            alpha.paste(glyphs[char], (x * cell, y * height))
    image = Image.new("RGBA", alpha.size, (255, 255, 255, 0))
    image.putalpha(alpha)
    image.save(assets / f"textures/font/{name}.png", optimize=True)
    lines = ["".join(row).ljust(16, "\u0000") for row in rows]
    return {"type": "bitmap", "file": f"whitevisuals:font/{name}.png", "height": height, "ascent": ascent, "chars": lines}


for key, weight in WEIGHTS.items():
    for size in (TITLE_SIZES if key == "b" else SIZES):
        providers = [
            {"type": "space", "advances": {" ": max(2, round(size * 0.3)), **{chr(SHIFT + 8 + k): k for k in range(-8, 120)}}},
            atlas(f"{key}{size}_l", "inter-latin.woff2", weight, size, latin),
            atlas(f"{key}{size}_c", "inter-cyrillic.woff2", weight, size, cyrillic),
            {"type": "reference", "id": "minecraft:default"},
        ]
        (assets / f"font/{key}{size}.json").write_text(json.dumps({"providers": providers}, ensure_ascii=False), encoding="utf-8")


chars = "".join(sorted(SIDES["m"]))
assert set(chars) == set(SIDES["b"])
escaped = "".join(c if 32 < ord(c) < 127 and c not in '"\\' else f"\\u{ord(c):04x}" if c not in '"\\' else "\\" + c for c in chars)
(root / "mod/src/main/java/de/whitevisuals/GlyphSides.java").write_text("""package de.whitevisuals;

// Erzeugt von mod/tools/assets.py: Rand links und rechts der Tinte und ihre Breite in Tausendstel Geviert, erst normal, dann fett
final class GlyphSides {
    static final String CHARS = "%s";
    static final short[][] LEFT = {%s}, RIGHT = {%s}, INK = {%s};

    private GlyphSides() {}
}
""" % (escaped, *(", ".join("{" + ", ".join(str(SIDES[w][c][side]) for c in chars) + "}" for w in "mb") for side in (0, 1, 2))), encoding="utf-8")


# --- Schrift des Spiels (Modul customfont): Zeile 9, Oberlänge 7 wie im Original, für jede GUI-Größe in deren Auflösung gerastert ---
def game_atlas(name, woff, weight, scale, chars):
    path, size = str(root / "mod/tools" / woff), 8.6
    font, fine = ImageFont.truetype(path, round(size * scale)), ImageFont.truetype(path, round(size * scale) * 8)
    for f in (font, fine):
        f.set_variation_by_axes([weight])
    box = bytes(font.getmask("\uffff"))
    chars = [c for c in chars if font.getmask(c).getbbox() is not None and bytes(font.getmask(c)) != box]
    top, height = 9, 12  # GUI-Einheiten: Platz für Punkte und Akzente über der Oberlänge, darunter Unterlängen
    glyphs = {}
    for char in chars:
        glyph = drawn(fine, char, size.__ceil__() * 3 * scale, height * scale, scale, top * scale).point(SHARP)
        left, _, right, _ = glyph.getbbox()
        # Vorschub in ganzen GUI-Einheiten (so rechnet das Spiel), das Zeichen sitzt mittig darin
        units = max(2, round(fine.getlength(char) / 8 / scale), -(-(right - left) // scale))
        pad = max(0, ((units * scale - (right - left)) // 2))
        out = Image.new("L", (units * scale, height * scale), 0)
        out.paste(glyph.crop((left, 0, right, height * scale)), (pad, 0))
        last = max(0, (units - 1) * scale - 1)
        if out.getpixel((last, 0)) == 0:
            out.putpixel((last, 0), 1)
        glyphs[char] = out
    cell = max(-(-g.width // scale) for g in glyphs.values()) * scale
    rows = [chars[i:i + 16] for i in range(0, len(chars), 16)]
    alpha = Image.new("L", (cell * 16, height * scale * len(rows)), 0)
    for y, row in enumerate(rows):
        for x, char in enumerate(row):
            alpha.paste(glyphs[char], (x * cell, y * height * scale))
    image = Image.new("RGBA", alpha.size, (255, 255, 255, 0))
    image.putalpha(alpha)
    image.save(assets / f"textures/font/{name}.png", optimize=True)
    return {"type": "bitmap", "file": f"whitevisuals:font/{name}.png", "height": height, "ascent": top, "chars": ["".join(row).ljust(16, "\u0000") for row in rows]}


for key, weight in (("gm", 500), ("gb", 700)):
    for scale in range(1, 7):
        providers = [{"type": "space", "advances": {" ": 3}}, game_atlas(f"{key}{scale}_l", "inter-latin.woff2", weight, scale, latin),
                     game_atlas(f"{key}{scale}_c", "inter-cyrillic.woff2", weight, scale, cyrillic), {"type": "reference", "id": "minecraft:default"}]
        (assets / f"font/{key}{scale}.json").write_text(json.dumps({"providers": providers}, ensure_ascii=False), encoding="utf-8")


# --- Formen: Kreise und Ringe für jeden Pixelradius, mit exakt berechneter Kantenglättung ---
def disc(radius):
    big = Image.new("L", (radius * 16, radius * 16), 0)
    ImageDraw.Draw(big).ellipse([0, 0, radius * 16 - 1, radius * 16 - 1], fill=255)
    return big.resize((radius * 2, radius * 2), Image.BOX)


def white(alpha):
    image = Image.new("RGBA", alpha.size, (255, 255, 255, 0))
    image.putalpha(alpha)
    return image


for stroke in [0, 1, 2, 3]:
    sheet = Image.new("L", (1024, 1024), 0)
    for radius in range(1, 65):
        shape = disc(radius)
        if stroke and radius > stroke:
            inner = Image.new("L", shape.size, 0)
            inner.paste(disc(radius - stroke), (stroke, stroke))
            shape = ImageChops.subtract(shape, inner)
        sheet.paste(shape, ((radius - 1) % 8 * 128, (radius - 1) // 8 * 128))
    white(sheet).save(assets / f"textures/gui/{'disc' if stroke == 0 else f'ring{stroke}'}.png", optimize=True)

# Rand-Abdunklung für Low HP: innen frei, außen voll
vignette = Image.new("L", (256, 256))
vignette.putdata([min(255, int(255 * max(0.0, (math.hypot((x - 127.5) / 127.5, (y - 127.5) / 127.5) - 0.55) / 0.6) ** 1.6))
                  for y in range(256) for x in range(256)])
white(vignette).save(assets / "textures/gui/vignette.png")

# Weiche Textur für alle Welt-Effekte (128×64): links runder Schein, Mitte Linienprofil mit glatten Kanten, rechts weiß
# Zwischen den Bereichen bleiben leere Streifen, damit die weiche Filterung nichts vom Nachbarn mischt
def glow_value(x, y):
    if x < 64:  # runder Schein (u 0..0.5): kräftiger Kern, weicher Auslauf, ab 30 px genau 0
        r = math.hypot(x - 31.5, y - 31.5) / 30
        return 0 if r >= 1 else int(255 * (math.exp(-r * r * 5) - math.exp(-5)) / (1 - math.exp(-5)))
    if 72 <= x < 96:  # Linie (u = 0.656): volle Mitte, die letzten 30 % quer zur Richtung laufen weich aus
        d = abs(y - 31.5) / 32
        k = min(1.0, max(0.0, (1 - d) / 0.3))
        return int(255 * k * k * (3 - 2 * k))
    if x >= 104:  # Fläche (u = 0.906): weiß
        return 255
    return 0
effect_dir = assets / "textures/effect"
effect_dir.mkdir(parents=True, exist_ok=True)
glow = Image.new("L", (128, 64))
glow.putdata([glow_value(x, y) for y in range(64) for x in range(128)])
white(glow).save(effect_dir / "glow.png")
# Weich filtern statt Pixelkanten
(effect_dir / "glow.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n', encoding="utf-8")

# Flamme (64×128, unten breit, oben spitz, weicher Rand) für die Feuer-Aura um Spieler und Mobs
def flame_value(x, y):
    v = 1 - (y + 0.5) / 128          # 0 unten, 1 oben
    u = (x + 0.5) / 32 - 1            # -1..1
    width = 0.78 * (1 - v) ** 0.85 * min(1.0, v * 5 + 0.25)
    if width <= 0.001:
        return 0
    across = math.exp(-(u / width) ** 2 * 2.2)
    rise = min(1.0, v * 6) * (1 - v) ** 0.6
    return min(255, int(255 * across * rise * 1.25))
flame = Image.new("L", (64, 128))
flame.putdata([flame_value(x, y) for y in range(128) for x in range(64)])
white(flame).save(effect_dir / "flame.png")
(effect_dir / "flame.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n', encoding="utf-8")

# Lichtring für die Wellen im Modulmenü: feine helle Linie mit zartem Schein (Mitte des Rings bei 92 % des Radius)
def wave_value(x, y):
    d = math.hypot(x - 511.5, y - 511.5) / 511.5 - 0.92
    return min(255, int(255 * (math.exp(-(d / 0.0028) ** 2) + 0.28 * math.exp(-(d / 0.022) ** 2))))
wave = Image.new("L", (1024, 1024))
wave.putdata([wave_value(x, y) for y in range(1024) for x in range(1024)])
white(wave).save(assets / "textures/gui/wave.png")

# Verläufe für die Farbregler
ramp = Image.new("L", (256, 1))
ramp.putdata(list(range(256)))
white(ramp).save(assets / "textures/gui/ramp.png")
hue = Image.new("HSV", (256, 1))
hue.putdata([(x, 255, 255) for x in range(256)])
hue.convert("RGBA").save(assets / "textures/gui/hue.png")

# --- Icons: feine Linienzeichnungen, je Pixelgröße ein Streifen. Reihenfolge wie Ui.Icon ---
ICON_SIZES = list(range(8, 41)) + [44, 48, 52, 56, 60, 64]
G = 256  # Zeichenraster
W = 22   # Strichstärke


def icon(name):
    img = Image.new("L", (G, G), 0)
    d = ImageDraw.Draw(img)
    line = lambda *pts, w=W: (d.line(list(pts), fill=255, width=w, joint="curve"),
                              [d.ellipse([x - w / 2, y - w / 2, x + w / 2, y + w / 2], fill=255) for x, y in (pts[0], pts[-1])])
    circle = lambda x, y, r, w=W: d.ellipse([x - r, y - r, x + r, y + r], outline=255, width=w)
    dot = lambda x, y, r: d.ellipse([x - r, y - r, x + r, y + r], fill=255)
    if name == "logo":
        return mark(G)
    if name == "person":
        dot(128, 62, 40)
        d.rounded_rectangle([52, 128, 204, 236], radius=70, fill=255)
        d.rectangle([52, 200, 204, 236], fill=255)
    elif name == "fps":
        for x, h in [(40, 90), (96, 150), (152, 200), (208, 120)]:
            line((x, 128 - h / 2), (x, 128 + h / 2), w=30)
    elif name == "cloud":
        mask = Image.new("L", (G, G), 0)
        m = ImageDraw.Draw(mask)
        for box in [(24, 104, 128, 208), (64, 52, 188, 176), (136, 96, 236, 208)]:
            m.ellipse(box, fill=255)
        m.rectangle([76, 140, 186, 208], fill=255)
        inner = mask.resize((G, G))
        from PIL import ImageFilter
        inner = inner.filter(ImageFilter.MinFilter(41))
        img = ImageChops.subtract(mask, inner)
    elif name == "clock":
        circle(128, 128, 106)
        line((128, 66), (128, 128), (172, 156))
    elif name == "pin":
        circle(128, 100, 78)
        line((66, 148), (128, 232), (190, 148))
        d.rectangle([96, 150, 160, 176], fill=0)
        dot(128, 100, 28)
    elif name == "signal":
        for i, x in enumerate([40, 98, 156, 214]):
            line((x, 220), (x, 220 - 52 * i - 20), w=32)
    elif name == "gauge":
        d.arc([22, 40, 234, 252], 150, 390, fill=255, width=W)
        line((128, 146), (182, 96))
        dot(128, 146, 20)
    elif name == "globe":
        circle(128, 128, 106)
        d.ellipse([78, 22, 178, 234], outline=255, width=W - 4)
        line((24, 128), (232, 128), w=W - 4)
    elif name == "sliders":
        for y, x in [(60, 168), (128, 88), (196, 148)]:
            line((30, y), (226, y), w=W - 4)
            dot(x, y, 30)
    elif name == "gear":
        for i in range(8):
            a = math.tau * i / 8
            line((128 + math.cos(a) * 70, 128 + math.sin(a) * 70), (128 + math.cos(a) * 106, 128 + math.sin(a) * 106), w=40)
        circle(128, 128, 76, 34)
    elif name == "power":
        d.arc([34, 40, 222, 228], 300, 600, fill=255, width=W + 4)
        line((128, 24), (128, 116), w=W + 4)
    elif name == "search":
        circle(108, 108, 76)
        line((166, 166), (226, 226), w=W + 6)
    elif name == "dots":
        for x in [52, 128, 204]:
            dot(x, 128, 24)
    elif name == "heart":
        dot(82, 96, 56)
        dot(174, 96, 56)
        d.polygon([(30, 118), (128, 228), (226, 118), (128, 80)], fill=255)
    elif name == "layout":
        for box in [(28, 28, 114, 114), (142, 28, 228, 114), (28, 142, 114, 228), (142, 142, 228, 228)]:
            d.rounded_rectangle(box, radius=22, outline=255, width=W)
    elif name == "spark":
        d.polygon([(128, 14), (154, 102), (242, 128), (154, 154), (128, 242), (102, 154), (14, 128), (102, 102)], fill=255)
    elif name == "sun":
        circle(128, 128, 48)
        for i in range(8):
            a = math.tau * i / 8
            line((128 + math.cos(a) * 84, 128 + math.sin(a) * 84), (128 + math.cos(a) * 110, 128 + math.sin(a) * 110))
    elif name == "hand":
        for x, top in [(66, 76), (108, 40), (150, 48), (192, 82)]:
            line((x, top), (x, 160), w=30)
        d.rounded_rectangle([50, 128, 208, 232], radius=48, fill=255)
        line((26, 124), (70, 178), w=32)
    elif name == "pencil":
        d.polygon([(54, 170), (172, 52), (204, 84), (86, 202)], outline=255, width=W)
        d.polygon([(54, 170), (86, 202), (36, 222)], fill=255)
        line((152, 72), (184, 104), w=W)
    elif name == "export":
        line((128, 30), (128, 160), w=W + 2)
        line((72, 86), (128, 30), (184, 86), w=W + 2)
        line((44, 150), (44, 220), (212, 220), (212, 150), w=W)
    elif name == "close":
        line((62, 62), (194, 194), w=W + 4)
        line((194, 62), (62, 194), w=W + 4)
    elif name == "question":
        d.arc([66, 30, 190, 154], 180, 400, fill=255, width=W + 2)
        line((150, 140), (128, 162), (128, 178), w=W + 2)
        dot(128, 220, 16)
    elif name == "shield":
        d.polygon([(128, 18), (222, 54), (214, 150), (128, 238), (42, 150), (34, 54)], outline=255, width=W)
    elif name == "eye":
        d.arc([20, 54, 236, 254], 210, 330, fill=255, width=W)
        d.arc([20, 2, 236, 202], 30, 150, fill=255, width=W)
        dot(128, 128, 36)
    elif name == "star":
        pts = [(128 + math.cos(-math.pi / 2 + math.pi * i / 5) * (112 if i % 2 == 0 else 48), 136 + math.sin(-math.pi / 2 + math.pi * i / 5) * (112 if i % 2 == 0 else 48)) for i in range(10)]
        d.polygon(pts, outline=255, width=W)
    elif name == "cube":
        d.polygon([(128, 24), (224, 76), (128, 128), (32, 76)], outline=255, width=W)
        line((32, 76), (32, 180), (128, 232), (224, 180), (224, 76))
        line((128, 128), (128, 232))
    elif name == "wing":
        for i, (x, y) in enumerate([(232, 40), (220, 104), (196, 162), (160, 214)]):
            line((40, 196), (x, y), w=W - 2 * i)
        line((40, 196), (232, 40), w=W + 4)
    elif name == "crown":
        d.polygon([(30, 200), (30, 70), (88, 130), (128, 50), (168, 130), (226, 70), (226, 200)], outline=255, width=W)
    elif name == "sword":
        line((70, 186), (222, 34), w=W + 4)
        line((44, 136), (120, 212), w=W + 2)
        line((70, 186), (30, 226), w=W + 8)
    elif name == "drop":
        d.arc([44, 92, 212, 244], 0, 360, fill=255, width=W)
        line((60, 140), (128, 16), (196, 140))
    elif name == "wave":
        for y in (84, 172):
            pts = [(20 + i * 6, y + math.sin(i * 0.35) * 28) for i in range(37)]
            d.line(pts, fill=255, width=W, joint="curve")
    elif name == "bolt":
        d.polygon([(150, 14), (52, 146), (122, 146), (104, 242), (204, 104), (134, 104)], fill=255)
    elif name == "target":
        circle(128, 128, 104)
        circle(128, 128, 52)
        dot(128, 128, 18)
    elif name == "chest":
        d.rounded_rectangle([28, 60, 228, 224], radius=24, outline=255, width=W)
        line((28, 124), (228, 124))
        d.rectangle([110, 108, 146, 156], fill=255)
    elif name == "mic":
        d.rounded_rectangle([86, 20, 170, 160], radius=42, outline=255, width=W)
        d.arc([48, 70, 208, 200], 0, 180, fill=255, width=W)
        line((128, 200), (128, 238))
    elif name == "chat":
        d.rounded_rectangle([24, 34, 232, 186], radius=40, outline=255, width=W)
        d.polygon([(70, 180), (70, 236), (126, 180)], fill=255)
    elif name == "paw":
        d.ellipse([72, 120, 184, 222], fill=255)
        for x, y in [(52, 92), (100, 52), (156, 52), (204, 92)]:
            dot(x, y, 26)
    elif name == "palette":
        d.ellipse([20, 28, 236, 228], outline=255, width=W)
        for x, y in [(80, 92), (134, 70), (182, 110)]:
            dot(x, y, 18)
        d.ellipse([110, 150, 170, 210], fill=0)
        d.ellipse([110, 150, 170, 210], outline=255, width=W - 6)
    elif name == "steps":
        for x, y in [(70, 180), (160, 76)]:
            d.ellipse([x - 34, y - 52, x + 34, y + 30], fill=255)
            dot(x, y + 56, 22)
    elif name == "fire":
        d.polygon([(128, 18), (196, 120), (204, 176), (168, 232), (88, 232), (52, 176), (70, 110), (104, 140)], outline=255, width=W)
    elif name == "note":
        line((96, 196), (96, 40), (204, 22), (204, 168))
        dot(70, 200, 36)
        dot(178, 172, 36)
    elif name == "camera":
        d.rounded_rectangle([20, 70, 236, 220], radius=30, outline=255, width=W)
        circle(128, 146, 46)
        d.rectangle([84, 42, 156, 74], fill=255)
    elif name == "key":
        circle(76, 128, 52)
        line((128, 128), (236, 128))
        line((200, 128), (200, 176))
        line((228, 128), (228, 166))
    elif name == "saturn":
        dot(128, 128, 58)
        ring = Image.new("L", (G, G), 0)
        ImageDraw.Draw(ring).ellipse([8, 88, 248, 168], outline=255, width=18)
        gap = Image.new("L", (G, G), 0)
        ImageDraw.Draw(gap).ellipse([0, 78, 256, 178], outline=255, width=40)
        ImageDraw.Draw(gap).rectangle([0, 0, G, 128], fill=0)
        img.paste(0, (0, 0), gap)
        hidden = Image.new("L", (G, G), 0)
        ImageDraw.Draw(hidden).ellipse([58, 58, 198, 198], fill=255)
        ImageDraw.Draw(hidden).rectangle([0, 128, G, G], fill=0)
        ring.paste(0, (0, 0), hidden)
        return ImageChops.lighter(img, ring).rotate(20, resample=Image.BICUBIC)
    elif name == "blossom":
        for i in range(5):
            a = math.tau * i / 5 - math.pi / 2
            circle(128 + math.cos(a) * 62, 128 + math.sin(a) * 62, 44, W - 4)
        d.ellipse([92, 92, 164, 164], fill=0)
        dot(128, 128, 24)
    elif name == "leaf":
        pts = [(220, 36), (96, 52), (44, 120), (62, 194), (136, 212), (204, 160), (220, 36)]
        d.line(pts, fill=255, width=W, joint="curve")
        for x, y in pts:
            d.ellipse([x - W / 2, y - W / 2, x + W / 2, y + W / 2], fill=255)
        d.line([(34, 226), (150, 110)], fill=255, width=W)
    elif name == "snow":
        for i in range(3):
            a = math.pi * i / 3 + math.pi / 2
            c, s = math.cos(a), math.sin(a)
            line((128 - c * 104, 128 - s * 104), (128 + c * 104, 128 + s * 104), w=W - 4)
            for k in (-1, 1):
                for turn in (-0.75, 0.75):
                    bx, by = 128 + k * c * 62, 128 + k * s * 62
                    line((bx, by), (bx + k * math.cos(a + turn) * 38, by + k * math.sin(a + turn) * 38), w=W - 6)
    elif name == "aurora":
        for i, (y, top) in enumerate([(150, 40), (206, 110)]):
            pts = [(18 + k * 5.5, y + math.sin(k * 0.24 + i * 1.6) * 20) for k in range(41)]
            d.line(pts, fill=255, width=W - 2, joint="curve")
        for x, top, low in [(48, 56, 128), (90, 24, 122), (132, 44, 96), (174, 22, 94), (212, 60, 112)]:
            line((x, top), (x, low), w=14)
    elif name == "lock":
        d.arc([70, 20, 186, 136], 180, 360, fill=255, width=W)
        line((70 + W / 2, 78), (70 + W / 2, 124))
        line((186 - W / 2, 78), (186 - W / 2, 124))
        d.rounded_rectangle([40, 112, 216, 236], radius=30, fill=255)
        d.rounded_rectangle([117, 150, 139, 198], radius=11, fill=0)
    elif name == "check":
        line((44, 136), (104, 196), (214, 70), w=30)
    elif name == "group":
        dot(128, 74, 36)
        d.rounded_rectangle([68, 132, 188, 232], radius=54, fill=255)
        d.rectangle([68, 196, 188, 232], fill=255)
        for x in (44, 212):
            dot(x, 104, 24)
        d.pieslice([2, 146, 86, 230], 180, 270, fill=255)
        d.rectangle([2, 188, 48, 232], fill=255)
        d.rectangle([43, 146, 48, 200], fill=255)
        d.pieslice([170, 146, 254, 230], 270, 360, fill=255)
        d.rectangle([208, 188, 254, 232], fill=255)
        d.rectangle([208, 146, 213, 200], fill=255)
    elif name == "chevron":
        line((62, 100), (128, 164), (194, 100), w=26)
    elif name == "keyboard":
        d.rounded_rectangle([14, 60, 242, 196], radius=30, outline=255, width=W - 2)
        for x in (62, 106, 150, 194):
            dot(x, 106, 12)
        line((86, 152), (170, 152), w=W - 4)
    elif name == "play":
        d.polygon([(70, 40), (70, 216), (214, 128)], fill=255)
    return img


ICONS = ["logo", "person", "fps", "cloud", "clock", "pin", "signal", "gauge", "globe", "sliders", "gear", "power",
         "search", "dots", "heart", "layout", "spark", "sun", "hand", "shield", "pencil", "export", "close", "question",
         "eye", "star", "cube", "wing", "crown", "sword", "drop", "wave", "bolt", "target", "chest", "mic", "chat", "paw",
         "palette", "steps", "fire", "note", "camera", "key", "play", "chevron", "keyboard", "saturn", "blossom", "leaf", "snow", "aurora", "lock", "check", "group"]
masters = [icon(name) for name in ICONS]
for size in ICON_SIZES:
    strip = Image.new("L", (size * len(ICONS), size), 0)
    for i, master in enumerate(masters):
        strip.paste(master.resize((size, size), Image.LANCZOS), (i * size, 0))
    white(strip).save(assets / f"textures/gui/icons/{size}.png", optimize=True)

# Umhang „whitevisuals“: tools/capes.py (256×128, Schwarz-Weiß)

# Zwinker-Totem: nur das Lid über dem rechten Auge (Bildpunkte 9–10, Zeilen 5–6) als eigene Ebene.
# Der Totem selbst kommt zur Laufzeit aus dem Spiel; die Mod verteilt keine Minecraft-Dateien.
wink = Image.new("RGBA", (16, 16))
for x in (9, 10):
    wink.putpixel((x, 5), (209, 167, 93, 255))
    wink.putpixel((x, 6), (133, 64, 15, 255))
(assets / "textures/item").mkdir(parents=True, exist_ok=True)
wink.save(assets / "textures/item/totem_wink.png")
(assets / "models/item").mkdir(parents=True, exist_ok=True)
(assets / "models/item/totem_wink.json").write_text('{"parent": "minecraft:item/generated", "textures": {"layer0": "minecraft:item/totem_of_undying", "layer1": "whitevisuals:item/totem_wink"}}\n', encoding="utf-8")
(assets / "items").mkdir(parents=True, exist_ok=True)
(assets / "items/totem_wink.json").write_text('{"model": {"type": "minecraft:model", "model": "whitevisuals:item/totem_wink"}}\n', encoding="utf-8")

# Shop-Stücke: die Liste in Owned.java muss zu js/logic.js passen
import re as _re, subprocess as _sp, json as _json
_shop = set(_json.loads(_sp.check_output(["node", "-e", "console.log(JSON.stringify(require('./js/logic.js').SHOP.map((s) => s.id)))"], cwd=root, text=True)))
_owned = (root / "mod/src/main/java/de/whitevisuals/Owned.java").read_text(encoding="utf-8")
_mod = set(_re.findall(r'"([a-z_]+)"', _owned[_owned.index("SHOP = Set.of("):_owned.index(");", _owned.index("SHOP = Set.of("))]))
assert _mod == _shop, f"Owned.SHOP passt nicht zu js/logic.js: {sorted(_mod ^ _shop)}"

ui = (root / "mod/src/main/java/de/whitevisuals/Ui.java").read_text(encoding="utf-8")
assert ", ".join(name.upper() for name in ICONS) in ui, "Icon-Reihenfolge in Ui.java passt nicht"

# --- Saturn-Shader ---
core = (root / "mod/tools/saturn.glsl").read_text(encoding="utf-8")
(assets / "shaders/post/saturn.fsh").write_text("""#version 330
// Erzeugt aus mod/tools/saturn.glsl
uniform sampler2D InSampler;
uniform sampler2D ParamsSampler;
in vec2 texCoord;
out vec4 fragColor;

vec2 uRes;
float uTime;
vec3 uPlanet;
vec2 uPointer;

""" + core + """
float read16(int index) {
    vec3 c = texelFetch(ParamsSampler, ivec2(index, 0), 0).rgb;
    return (c.r * 255.0 * 256.0 + c.g * 255.0) / 65535.0;
}

void main() {
    uRes = vec2(textureSize(InSampler, 0));
    uTime = read16(0) * 600.0;
    uPlanet = vec3(read16(1) * uRes.x, read16(2) * uRes.y, read16(3) * uRes.y);
    uPointer = vec2(read16(4) - 0.5, read16(5) - 0.5);
    fragColor = vec4(saturn(vec2(texCoord.x, 1.0 - texCoord.y) * uRes), 1.0);
}
""", encoding="utf-8", newline="\n")

# --- Sprachdateien: de, en, uk, ru ---
T = {
    "key.category.whitevisuals.main": ["Aetheris", "Aetheris", "Aetheris", "Aetheris"],
    "key.whitevisuals.menu": ["Modulmenü öffnen", "Open module menu", "Відкрити меню модулів", "Открыть меню модулей"],
    "whitevisuals.armor_low": ["%s fast kaputt", "%s almost broken", "%s майже зламано", "%s почти сломано"],
    "whitevisuals.armor": ["Rüstung %s", "Armour %s", "Броня %s", "Броня %s"],
    "whitevisuals.search.start": ["Tippe den Namen eines Moduls", "Type the name of a module", "Введіть назву модуля", "Введите название модуля"],
    "whitevisuals.search": ["Suchen …", "Search …", "Пошук …", "Поиск …"],
    "whitevisuals.back": ["Zurück", "Back", "Назад", "Назад"],
    "whitevisuals.reset": ["Zurücksetzen", "Reset", "Скинути", "Сбросить"],
    "whitevisuals.design": ["Akzentfarbe", "Accent colour", "Колір акценту", "Цвет акцента"],
    "whitevisuals.category.hud": ["HUD", "HUD", "HUD", "HUD"],
    "whitevisuals.category.effects": ["Effekte", "Effects", "Ефекти", "Эффекты"],
    "whitevisuals.category.world": ["Welt", "World", "Світ", "Мир"],
    "whitevisuals.category.hand": ["Hand", "Hand", "Рука", "Рука"],
    "whitevisuals.module.island": ["Island-Leiste", "Island bar", "Острівець", "Островок"],
    "whitevisuals.module.targethud": ["Target-HUD", "Target HUD", "Target HUD", "Target HUD"],
    "whitevisuals.module.watermark": ["Wasserzeichen", "Watermark", "Водяний знак", "Водяной знак"],
    "whitevisuals.module.fps": ["FPS & Ping", "FPS & ping", "FPS і пінг", "FPS и пинг"],
    "whitevisuals.module.coords": ["Koordinaten", "Coordinates", "Координати", "Координаты"],
    "whitevisuals.module.keystrokes": ["Tastenanzeige", "Keystrokes", "Клавіші", "Клавиши"],
    "whitevisuals.module.potions": ["Trank-Effekte", "Potion effects", "Ефекти зілля", "Эффекты зелий"],
    "whitevisuals.module.armorwarn": ["Rüstungswarnung", "Armour warning", "Стан броні", "Прочность брони"],
    "whitevisuals.module.crosshair": ["Fadenkreuz", "Crosshair", "Приціл", "Прицел"],
    "whitevisuals.module.targetfx": ["Target-Effekte", "Target effects", "Ефекти цілі", "Эффекты цели"],
    "whitevisuals.module.particles": ["Treffer-Partikel", "Hit particles", "Частинки удару", "Частицы удара"],
    "whitevisuals.module.jump": ["Sprungkreis", "Jump circle", "Коло стрибка", "Круг прыжка"],
    "whitevisuals.module.trails": ["Spur", "Trail", "Слід", "След"],
    "whitevisuals.module.hat": ["China-Hut", "China hat", "Капелюх", "Шляпа"],
    "whitevisuals.module.blockoverlay": ["Block-Overlay", "Block overlay", "Підсвітка блока", "Подсветка блока"],
    "whitevisuals.module.sky": ["Himmel & Nebel", "Sky & fog", "Небо й туман", "Небо и туман"],
    "whitevisuals.module.bright": ["Helligkeit", "Fullbright", "Яскравість", "Яркость"],
    "whitevisuals.module.viewmodel": ["Hand-Ansicht", "View model", "Вигляд руки", "Вид руки"],
    "whitevisuals.module.outline": ["Hand-Shader", "Hand shader", "Шейдер руки", "Шейдер руки"],
    "whitevisuals.option.color": ["Farbe", "Colour", "Колір", "Цвет"],
    "whitevisuals.option.color2": ["Zweite Farbe", "Second colour", "Другий колір", "Второй цвет"],
    "whitevisuals.option.opacity": ["Deckkraft", "Opacity", "Непрозорість", "Непрозрачность"],
    "whitevisuals.option.music": ["Musik (Cover und Titel, Windows)", "Music (cover and title, Windows)", "Музика (обкладинка й назва, Windows)", "Музыка (обложка и название, Windows)"],
    "whitevisuals.option.bar": ["Lebensbalken", "Health bar", "Смуга здоров’я", "Полоса здоровья"],
    "whitevisuals.option.x": ["Position X", "Position X", "Позиція X", "Позиция X"],
    "whitevisuals.option.y": ["Position Y", "Position Y", "Позиція Y", "Позиция Y"],
    "whitevisuals.option.z": ["Abstand", "Distance", "Відстань", "Расстояние"],
    "whitevisuals.option.size": ["Größe", "Size", "Розмір", "Размер"],
    "whitevisuals.option.shape": ["Form", "Shape", "Форма", "Форма"],
    "whitevisuals.option.mode": ["Stil", "Style", "Стиль", "Стиль"],
    "whitevisuals.option.hit": ["Farbe beim Treffer", "Hit colour", "Колір удару", "Цвет удара"],
    "whitevisuals.option.speed": ["Tempo", "Speed", "Швидкість", "Скорость"],
    "whitevisuals.option.amount": ["Anzahl", "Amount", "Кількість", "Количество"],
    "whitevisuals.option.radius": ["Radius", "Radius", "Радіус", "Радиус"],
    "whitevisuals.option.length": ["Länge", "Length", "Довжина", "Длина"],
    "whitevisuals.option.fog": ["Nebelfarbe", "Fog colour", "Колір туману", "Цвет тумана"],
    "whitevisuals.option.fogdistance": ["Sichtweite im Nebel", "Fog distance", "Видимість у тумані", "Видимость в тумане"],
    "whitevisuals.option.time": ["Tageszeit", "Time of day", "Час доби", "Время суток"],
    "whitevisuals.option.scale": ["Größe", "Size", "Розмір", "Размер"],
    "whitevisuals.option.rotx": ["Drehung X", "Rotation X", "Поворот X", "Поворот X"],
    "whitevisuals.option.roty": ["Drehung Y", "Rotation Y", "Поворот Y", "Поворот Y"],
    "whitevisuals.option.rotz": ["Drehung Z", "Rotation Z", "Поворот Z", "Поворот Z"],
    "whitevisuals.option.fill": ["Füllung", "Fill", "Заливка", "Заливка"],
    "whitevisuals.option.width": ["Randbreite", "Edge width", "Ширина краю", "Ширина края"],
    "whitevisuals.option.glow": ["Leuchten", "Glow", "Світіння", "Свечение"],
    "whitevisuals.choice.cross": ["Kreuz", "Cross", "Хрест", "Крест"],
    "whitevisuals.choice.dot": ["Punkt", "Dot", "Крапка", "Точка"],
    "whitevisuals.choice.ring": ["Ring", "Ring", "Кільце", "Кольцо"],
    "whitevisuals.choice.ghosts": ["Geister", "Ghosts", "Привиди", "Призраки"],
    "whitevisuals.choice.crystals": ["Kristalle", "Crystals", "Кристали", "Кристаллы"],
    "whitevisuals.choice.marker": ["Marker", "Marker", "Маркер", "Маркер"],
    "whitevisuals.choice.cube": ["Würfel", "Cube", "Куб", "Куб"],
    "whitevisuals.module.menuwaves": ["Menü-Wellen", "Menu waves", "Хвилі меню", "Волны меню"],
    "whitevisuals.module.heathaze": ["Hitzeflimmern", "Heat haze", "Марево жару", "Марево жары"],
    "whitevisuals.module.swing": ["Swing-Animationen", "Swing animations", "Анімації удару", "Анимации удара"],
    "whitevisuals.module.customsounds": ["Eigene Klänge", "Custom sounds", "Власні звуки", "Свои звуки"],
    "whitevisuals.module.discord": ["Discord-Status", "Discord status", "Статус Discord", "Статус Discord"],
    "whitevisuals.desc.heathaze": ["Das Bild flimmert und wird weich, je näher du der Lava bist.", "The view shimmers and softens the closer you are to lava.", "Зображення мерехтить біля лави.", "Изображение дрожит и размывается у лавы."],
    "whitevisuals.desc.swing": ["Stil und Tempo des Arm-Schwungs. Nur Optik.", "Style and speed of the arm swing. Visual only.", "Стиль і швидкість змаху. Лише вигляд.", "Стиль и скорость взмаха. Только вид."],
    "whitevisuals.desc.customsounds": ["Weiche Klänge für Krit, Treffer und Klicks. Eigene WAVs in whitevisuals/sounds.", "Soft sounds for crits, hits and clicks. Own WAVs in whitevisuals/sounds.", "М’які звуки для крита, удару й кліку. Свої WAV у whitevisuals/sounds.", "Мягкие звуки для крита, удара и клика. Свои WAV в whitevisuals/sounds."],
    "whitevisuals.desc.discord": ["Zeigt in Discord, dass du Aetheris spielst. Braucht whitevisuals/discord.txt.", "Shows in Discord that you play Aetheris. Needs whitevisuals/discord.txt.", "Показує в Discord, що ти граєш у Aetheris. Потрібен whitevisuals/discord.txt.", "Показывает в Discord, что ты играешь в Aetheris. Нужен whitevisuals/discord.txt."],
    "whitevisuals.option.style": ["Stil", "Style", "Стиль", "Стиль"],
    "whitevisuals.option.scope": ["Für wen", "Who", "Для кого", "Для кого"],
    "whitevisuals.option.softness": ["Weichheit", "Softness", "М’якість", "Мягкость"],
    "whitevisuals.option.brightness": ["Helligkeit", "Brightness", "Яскравість", "Яркость"],
    "whitevisuals.option.reflection": ["Spiegelung", "Reflection", "Відблиск", "Отражение"],
    "whitevisuals.option.ripples": ["Ringe", "Ripples", "Брижі", "Рябь"],
    "whitevisuals.option.range": ["Reichweite zur Lava", "Distance to lava", "Відстань до лави", "Расстояние до лавы"],
    "whitevisuals.option.offx": ["Zweite Hand X", "Off hand X", "Друга рука X", "Вторая рука X"],
    "whitevisuals.option.offy": ["Zweite Hand Y", "Off hand Y", "Друга рука Y", "Вторая рука Y"],
    "whitevisuals.option.offz": ["Zweite Hand Z", "Off hand Z", "Друга рука Z", "Вторая рука Z"],
    "whitevisuals.option.offscale": ["Zweite Hand Größe", "Off hand scale", "Друга рука розмір", "Вторая рука размер"],
    "whitevisuals.option.critsound": ["Krit", "Crit", "Крит", "Крит"],
    "whitevisuals.option.hitsound": ["Treffer", "Hit", "Удар", "Удар"],
    "whitevisuals.option.clicksound": ["Klick", "Click", "Клік", "Клик"],
    "whitevisuals.option.volume": ["Lautstärke", "Volume", "Гучність", "Громкость"],
    "whitevisuals.option.pitch": ["Tonhöhe", "Pitch", "Висота", "Высота"],
    "whitevisuals.option.server": ["Server zeigen", "Show server", "Показати сервер", "Показать сервер"],
    "whitevisuals.option.modules": ["Module zählen", "Count modules", "Рахувати модулі", "Считать модули"],
    "whitevisuals.option.playtime": ["Spielzeit", "Play time", "Час гри", "Время игры"],
    "whitevisuals.choice.cubes": ["Würfel", "Cubes", "Куби", "Кубы"],
    "whitevisuals.choice.faclean": ["Clean-Schein", "Clean glow", "Чисте сяйво", "Чистое свечение"],
    "whitevisuals.option.menulayout": ["Menü-Aufbau", "Menu layout", "Вигляд меню", "Вид меню"],
    "whitevisuals.choice.mlcolumns": ["Spalten", "Columns", "Колонки", "Колонки"],
    "whitevisuals.choice.mlcards": ["Karten", "Cards", "Картки", "Карточки"],
    "whitevisuals.cards.all": ["Alle", "All", "Усі", "Все"],
    "whitevisuals.cards.categories": ["Kategorien", "Categories", "Категорії", "Категории"],
    "whitevisuals.cards.other": ["Weiteres", "Other", "Інше", "Другое"],
    "whitevisuals.cards.hint": ["Rechtsklick: Vorschau", "Right-click: preview", "ПКМ: прев'ю", "ПКМ: превью"],
    "whitevisuals.cards.none": ["Nichts gefunden", "Nothing found", "Нічого не знайдено", "Ничего не найдено"],
    "whitevisuals.color.copied": ["Farbe kopiert", "Colour copied", "Колір скопійовано", "Цвет скопирован"],
    "whitevisuals.color.pasted": ["Farbe aus der Zwischenablage übernommen", "Colour pasted from clipboard", "Колір вставлено з буфера", "Цвет вставлен из буфера"],
    "whitevisuals.guard.hmi": ["Gerade ohne Wirkung: Hold My Items bewegt Hand und Gegenstand selbst.", "No effect right now: Hold My Items animates hand and item itself.", "Зараз без дії: Hold My Items сам анімує руку й предмет.", "Сейчас без эффекта: Hold My Items сам анимирует руку и предмет."],
    "whitevisuals.guard.hmimaybe": ["Nicht mit Hold My Items kompatibel (Echte Hände oder Hold My Items an): dann ohne Wirkung.", "Not compatible with Hold My Items (Real hands or Hold My Items on): no effect then.", "Несумісно з Hold My Items (увімкнені «Справжні руки» або Hold My Items): тоді без дії.", "Несовместимо с Hold My Items (включены «Настоящие руки» или Hold My Items): тогда без эффекта."],
    "whitevisuals.guard.realhmi": ["Hold My Items ist installiert: Echte Hände nutzen seine Animationen.", "Hold My Items is installed: Real hands use its animations.", "Hold My Items встановлено: «Справжні руки» використовують його анімації.", "Hold My Items установлен: «Настоящие руки» используют его анимации."],
    "whitevisuals.choice.deck": ["Karten (wie CS2)", "Cards (CS2 style)", "Картки (як у CS2)", "Карточки (как в CS2)"],
    "whitevisuals.choice.feed": ["Killfeed", "Kill feed", "Кілфід", "Килфид"],
    "whitevisuals.option.pattern": ["Muster", "Pattern", "Візерунок", "Узор"],
    "whitevisuals.choice.pstripes": ["Streifen", "Stripes", "Смуги", "Полосы"],
    "whitevisuals.choice.pchevron": ["Winkel", "Chevrons", "Шеврони", "Шевроны"],
    "whitevisuals.choice.pdots": ["Punkte", "Dots", "Крапки", "Точки"],
    "whitevisuals.choice.pgrid": ["Raster", "Grid", "Сітка", "Сетка"],
    "whitevisuals.option.effect": ["Kill-Moment (Zeitlupe, Karte fliegt in den Stapel)", "Kill moment (slow motion, card flies into the stack)", "Момент кілу (сповільнення, картка летить у стос)", "Момент убийства (замедление, карта летит в стопку)"],
    "whitevisuals.option.edge": ["Farbe von den Seiten", "Colour from the sides", "Колір з боків", "Цвет по краям"],
    "whitevisuals.option.reset": ["Neue Runde nach (s ohne Kill)", "New round after (s without kill)", "Новий раунд через (с без кілу)", "Новый раунд через (с без убийства)"],
    "whitevisuals.choice.cfsky": ["Himmel (verteilt)", "Sky (scattered)", "Небо (розкидані)", "Небо (разбросаны)"],
    "whitevisuals.choice.cfring": ["Ring um dich", "Ring around you", "Кільце навколо", "Кольцо вокруг"],
    "whitevisuals.option.cfrange": ["Reichweite (Blöcke)", "Range (blocks)", "Радіус (блоки)", "Радиус (блоки)"],
    "whitevisuals.choice.pvpslash": ["PvP-Hieb", "PvP slash", "PvP-удар", "PvP-удар"],
    "whitevisuals.choice.poseflat": ["Waagrecht (PvP)", "Flat (PvP)", "Горизонтально (PvP)", "Горизонтально (PvP)"],
    "whitevisuals.guard.hmirestart": ["Die Mod ist noch nicht installiert: der Launcher lädt sie beim nächsten Start. Danach schaltet das Modul sie sofort an und aus.", "The mod is not installed yet: the launcher adds it on the next start. After that this module turns it on and off instantly.", "Мод ще не встановлено: лаунчер додасть його під час наступного запуску. Потім модуль вмикає й вимикає його одразу.", "Мод ещё не установлен: лаунчер добавит его при следующем запуске. Потом модуль включает и выключает его сразу."],
    "whitevisuals.choice.glow": ["Lichter", "Lights", "Вогники", "Огоньки"],
    "whitevisuals.choice.self": ["Ich", "Me", "Я", "Я"],
    "whitevisuals.choice.target": ["Ziel", "Target", "Ціль", "Цель"],
    "whitevisuals.choice.players": ["Alle Spieler", "All players", "Усі гравці", "Все игроки"],
    "whitevisuals.choice.aura": ["Aura", "Aura", "Аура", "Аура"],
    "whitevisuals.choice.vanilla": ["Normal", "Vanilla", "Звичайний", "Обычный"],
    "whitevisuals.choice.smooth": ["Weich", "Smooth", "Плавний", "Плавный"],
    "whitevisuals.choice.oldblock": ["1.7", "1.7", "1.7", "1.7"],
    "whitevisuals.choice.spin": ["Drehen", "Spin", "Оберт", "Вращение"],
    "whitevisuals.choice.bonk": ["Bonk", "Bonk", "Бонк", "Бонк"],
    "whitevisuals.choice.off": ["Aus", "Off", "Вимк.", "Выкл."],
    "whitevisuals.choice.glass": ["Glas", "Glass", "Скло", "Стекло"],
    "whitevisuals.choice.bubble": ["Blase", "Bubble", "Бульбашка", "Пузырь"],
    "whitevisuals.choice.pop": ["Plopp", "Pop", "Поп", "Поп"],
    "whitevisuals.choice.chime": ["Glöckchen", "Chime", "Дзвіночок", "Колокольчик"],
    "whitevisuals.choice.kalimba": ["Kalimba", "Kalimba", "Калімба", "Калимба"],
    "whitevisuals.choice.marimba": ["Marimba", "Marimba", "Марімба", "Маримба"],
    "whitevisuals.choice.coin": ["Münze", "Coin", "Монетка", "Монетка"],
    "whitevisuals.choice.boop": ["Boop", "Boop", "Буп", "Буп"],
    "whitevisuals.choice.sparkle": ["Funkeln", "Sparkle", "Іскри", "Искры"],
    "whitevisuals.choice.drop": ["Tropfen", "Drop", "Крапля", "Капля"],
    "whitevisuals.choice.duck": ["Ente", "Duck", "Качка", "Утка"],
    "whitevisuals.discord.menu": ["Im Hauptmenü", "In the main menu", "У головному меню", "В главном меню"],
    "whitevisuals.discord.single": ["Spielt Einzelspieler", "Playing singleplayer", "Грає в одиночній грі", "Играет в одиночной игре"],
    "whitevisuals.discord.multi": ["Spielt Mehrspieler", "Playing multiplayer", "Грає в мультиплеєрі", "Играет в мультиплеере"],
    "whitevisuals.discord.server": ["Spielt auf", "Playing on", "Грає на", "Играет на"],
    "whitevisuals.discord.modules": ["Module aktiv", "modules on", "модулів увімкнено", "модулей включено"],
    "whitevisuals.choice.server": ["Server", "Server", "Сервер", "Сервер"],
    "whitevisuals.choice.sunrise": ["Morgen", "Sunrise", "Світанок", "Рассвет"],
    "whitevisuals.choice.day": ["Tag", "Day", "День", "День"],
    "whitevisuals.choice.sunset": ["Abend", "Sunset", "Захід", "Закат"],
    "whitevisuals.choice.night": ["Nacht", "Night", "Ніч", "Ночь"],
    "whitevisuals.choice.glass": ["Glas", "Glass", "Скло", "Стекло"],
    "whitevisuals.choice.flow": ["Fluss", "Flow", "Потік", "Поток"],
    "whitevisuals.choice.outline": ["Umriss", "Outline", "Контур", "Контур"],
    "whitevisuals.module.mainmenu": ["Hauptmenü", "Main menu", "Головне меню", "Главное меню"],
    "whitevisuals.module.miniitems": ["Mini-Items", "Mini items", "Міні-предмети", "Мини-предметы"],
    "whitevisuals.module.lowfire": ["Low Fire", "Low fire", "Низький вогонь", "Низкий огонь"],
    "whitevisuals.option.offset": ["Wie tief", "How low", "Наскільки нижче", "Насколько ниже"],
    "whitevisuals.menu.modules": ["Module & Configs", "Modules & configs", "Модулі та конфіги", "Модули и конфиги"],
    "whitevisuals.config.name": ["Name eingeben …", "Type a name …", "Введіть назву …", "Введите название …"],
    "whitevisuals.config.save": ["Speichern", "Save", "Зберегти", "Сохранить"],
    "whitevisuals.config.load": ["Laden", "Load", "Увімкнути", "Загрузить"],
    "whitevisuals.config.empty": ["Noch keine Config gespeichert.", "No configs saved yet.", "Конфігів ще немає.", "Конфигов пока нет."],
    "whitevisuals.config.hint": ["Höchstens 12. Zweimal × löscht.", "Up to 12. Click × twice to delete.", "До 12. × двічі, щоб видалити.", "До 12. × дважды, чтобы удалить."],
    "whitevisuals.module.armorhud": ["Rüstungs-HUD", "Armour HUD", "HUD броні", "HUD брони"],
    "whitevisuals.module.inventory": ["Inventar-HUD", "Inventory HUD", "HUD інвентарю", "HUD инвентаря"],
    "whitevisuals.module.saturation": ["Sättigung", "Saturation", "Насичення", "Насыщение"],
    "whitevisuals.module.hitcounter": ["Treffer-Zähler", "Hit counter", "Лічильник ударів", "Счётчик ударов"],
    "whitevisuals.module.effectnotify": ["Effekt-Hinweis", "Effect notify", "Сповіщення ефектів", "Уведомления эффектов"],
    "whitevisuals.module.lowhp": ["Low HP", "Low HP", "Мало HP", "Мало HP"],
    "whitevisuals.module.killfx": ["Kill-Effekt", "Kill effect", "Ефект вбивства", "Эффект убийства"],
    "whitevisuals.module.worldparticles": ["Welt-Partikel", "World particles", "Частинки світу", "Частицы мира"],
    "whitevisuals.module.zoom": ["Zoom", "Zoom", "Зум", "Зум"],
    "whitevisuals.option.threshold": ["Ab Herzen", "From hearts", "Від сердець", "От сердец"],
    "whitevisuals.option.level": ["Stufe", "Level", "Рівень", "Уровень"],
    "whitevisuals.hud.saturation": ["Sättigung", "Saturation", "Насичення", "Насыщение"],
    "whitevisuals.hud.hits": ["Treffer", "Hits", "Удари", "Удары"],
    "whitevisuals.hud.combo": ["Combo", "Combo", "Комбо", "Комбо"],
    "whitevisuals.hud.minutes": ["%sm", "%sm", "%sхв", "%sм"],
    "whitevisuals.hud.seconds": ["%ss", "%ss", "%sс", "%sс"],
    "whitevisuals.hud.ended": ["%s abgelaufen", "%s ended", "%s закінчився", "%s закончился"],
    "whitevisuals.category.all": ["Alle", "All", "Усі", "Все"],
    "key.whitevisuals.inspect": ["Gegenstand ansehen", "Inspect item", "Оглянути предмет", "Осмотреть предмет"],
    "key.whitevisuals.zoom": ["Zoom", "Zoom", "Зум", "Зум"],
    "whitevisuals.category.extra": ["Extras", "Extras", "Інше", "Прочее"],
    "whitevisuals.module.hotbar": ["Hotbar", "Hotbar", "Хотбар", "Хотбар"],
    "whitevisuals.module.hitcolor": ["Trefferfarbe", "Hit colour", "Колір удару", "Цвет удара"],
    "whitevisuals.module.tnttimer": ["TNT-Timer", "TNT timer", "Таймер TNT", "Таймер TNT"],
    "whitevisuals.module.aspect": ["Seitenverhältnis", "Aspect ratio", "Співвідношення", "Соотношение сторон"],
    "whitevisuals.module.motionblur": ["Motion Blur", "Motion blur", "Розмиття руху", "Размытие движения"],
    "whitevisuals.module.rendertweaks": ["Render-Tweaks", "Render tweaks", "Твіки рендеру", "Твики рендера"],
    "whitevisuals.module.selfnametag": ["Eigener Name", "Self nametag", "Свій нікнейм", "Свой ник"],
    "whitevisuals.module.waypoints": ["Wegpunkte", "Waypoints", "Мітки", "Метки"],
    "whitevisuals.module.chathelper": ["Chat-Helfer", "Chat helper", "Помічник чату", "Помощник чата"],
    "whitevisuals.module.commandsafe": ["Befehlsschutz", "Commands safe", "Захист команд", "Защита команд"],
    "whitevisuals.module.lootbox": ["Loot-Box", "Loot box", "Вміст скринь", "Содержимое ящиков"],
    "whitevisuals.module.optimizations": ["Optimierung", "Optimizations", "Оптимізація", "Оптимизация"],
    "whitevisuals.module.sounds": ["Sound-Regler", "Sound controller", "Звуки", "Звуки"],
    "whitevisuals.option.ratio": ["Format", "Format", "Формат", "Формат"],
    "whitevisuals.option.distance": ["Sichtweite Wesen", "Entity distance", "Дальність істот", "Дальность сущностей"],
    "whitevisuals.option.explosions": ["Explosionen", "Explosions", "Вибухи", "Взрывы"],
    "whitevisuals.option.hits": ["Treffer", "Hits", "Удари", "Удары"],
    "whitevisuals.option.steps": ["Schritte", "Footsteps", "Кроки", "Шаги"],
    "whitevisuals.choice.r43": ["4:3", "4:3", "4:3", "4:3"],
    "whitevisuals.choice.r54": ["5:4", "5:4", "5:4", "5:4"],
    "whitevisuals.choice.r1610": ["16:10", "16:10", "16:10", "16:10"],
    "whitevisuals.choice.r11": ["1:1", "1:1", "1:1", "1:1"],
    "whitevisuals.contents": ["Inhalt", "Contents", "Вміст", "Содержимое"],
    "whitevisuals.confirm": ["Befehlsschutz: Sende %s innerhalb von 5 s erneut, um ihn auszuführen.", "Commands safe: send %s again within 5 s to run it.", "Захист команд: надішліть %s ще раз протягом 5 с.", "Защита команд: отправьте %s ещё раз в течение 5 с."],
    "whitevisuals.waypoint": ["Wegpunkt", "Waypoint", "Мітка", "Метка"],
    "whitevisuals.menu.welcome": ["Willkommen zurück,", "Welcome back,", "З поверненням,", "С возвращением,"],
    "whitevisuals.menu.subtitle": ["Aetheris gestaltet HUD, Licht, Nebel, Partikel und Animationen neu und hilft dir, dein Spiel flüssig zu halten.", "Aetheris restyles your HUD, light, fog, particles and animations and helps keep your game smooth.", "Aetheris по-новому оформлює HUD, світло, туман, частинки та анімації й допомагає грі працювати плавно.", "Aetheris по-новому оформляет HUD, свет, туман, частицы и анимации и помогает игре работать плавно."],
    "key.whitevisuals.mark": ["Wegpunkt setzen/entfernen", "Set/remove waypoint", "Поставити/прибрати мітку", "Поставить/убрать метку"],
    "whitevisuals.module.layout": ["HUD-Editor", "HUD editor", "Редактор HUD", "Редактор HUD"],
    "whitevisuals.option.key": ["Ein/Aus-Taste", "Toggle key", "Клавіша вкл/викл", "Клавиша вкл/выкл"],
    "whitevisuals.option.hurtcam": ["Kein Wackeln bei Schaden", "No hurt shake", "Без тряски від шкоди", "Без тряски от урона"],
    "whitevisuals.option.fire": ["Kein Feuer am Bildschirm", "No fire on screen", "Без вогню на екрані", "Без огня на экране"],
    "whitevisuals.key.none": ["Keine", "None", "Немає", "Нет"],
    "whitevisuals.key.press": ["Taste oder Maustaste …", "Key or mouse button …", "Клавіша або кнопка миші …", "Клавиша или кнопка мыши …"],
    "whitevisuals.editor.hint": ["Ziehen: verschieben · Mausrad: Größe · Rechtsklick: einstellen · Esc: fertig", "Drag: move · Scroll: size · Right-click: options · Esc: done", "Тягни: перемістити · Коліщатко: розмір · ПКМ: налаштувати · Esc: готово", "Тяни: переместить · Колёсико: размер · ПКМ: настроить · Esc: готово"],
    "whitevisuals.choice.polarwing": ["Polarlicht", "Polar Light", "Полярне сяйво", "Полярное сияние"],
    "whitevisuals.choice.emberwing": ["Glut", "Ember", "Жар", "Жар-птица"],
    "whitevisuals.choice.lilacwing": ["Flieder", "Lilac", "Бузок", "Сирень"],
    "whitevisuals.choice.tidewing": ["Gezeiten", "Tide", "Приплив", "Прилив"],
    "whitevisuals.choice.prismhelix": ["Prismenspirale", "Prism helix", "Спіраль призм", "Спираль призм"],
    "whitevisuals.choice.corona": ["Krone", "Corona", "Вінець", "Венец"],
    "whitevisuals.choice.starfall": ["Sternfall", "Starfall", "Зорепад", "Звездопад"],
    "whitevisuals.module.wardenflash": ["Trefferblitz", "Hit Flash", "Спалах удару", "Вспышка удара"],
    "whitevisuals.desc.wardenflash": ["Lässt jedes getroffene Wesen aufleuchten und eine Spirale aufsteigen: Mobs, Tiere und Spieler.", "Flashes every entity you hit and sends up a spiral: mobs, animals and players.", "Підсвічує кожну істоту, яку ви вдарили, і випускає спіраль: моби, тварини й гравці.", "Подсвечивает каждое существо, по которому вы ударили, и выпускает спираль: мобы, животные и игроки."],
    "whitevisuals.editor.column": ["Linke Spalte", "Left column", "Ліва колонка", "Левая колонка"],
    "whitevisuals.editor.all": ["Alle Anzeigen", "All widgets", "Усі віджети", "Все виджеты"],
    "whitevisuals.editor.again": ["Animation zeigen", "Play animation", "Показати анімацію", "Показать анимацию"],
    "whitevisuals.option.haanim": ["Animation", "Animation", "Анімація", "Анимация"],
    "whitevisuals.option.backdrop": ["Hintergrund", "Background", "Фон", "Фон"],
    "whitevisuals.option.menufps": ["FPS in Menüs (0 = aus)", "FPS in menus (0 = off)", "FPS у меню (0 = вимк.)", "FPS в меню (0 = выкл.)"],
    "whitevisuals.choice.hapop": ["Ploppen", "Pop", "Поява", "Поп"],
    "whitevisuals.choice.haslide": ["Gleiten", "Slide", "Ковзання", "Скольжение"],
    "whitevisuals.choice.hafade": ["Einblenden", "Fade", "Проявлення", "Проявление"],
    "whitevisuals.choice.haflip": ["Klappen", "Flip", "Розгортання", "Разворот"],
    "whitevisuals.choice.hanone": ["Keine", "None", "Немає", "Нет"],
    "whitevisuals.hands.title": ["Hand-Editor", "Hand editor", "Редактор рук", "Редактор рук"],
    "whitevisuals.hands.main": ["Haupthand", "Main hand", "Основна рука", "Основная рука"],
    "whitevisuals.hands.off": ["Nebenhand", "Off hand", "Друга рука", "Вторая рука"],
    "whitevisuals.hands.both": ["Beide", "Both", "Обидві", "Обе"],
    "whitevisuals.hands.swing": ["Schlagen", "Swing", "Удар", "Удар"],
    "whitevisuals.hands.revert": ["Zurück", "Revert", "Скасувати", "Отменить"],
    "whitevisuals.hands.done": ["Fertig", "Done", "Готово", "Готово"],
    "whitevisuals.hands.pose": ["Lage", "Pose", "Поза", "Поза"],
    "whitevisuals.hands.motion": ["Schwung", "Motion", "Рух", "Движение"],
    "whitevisuals.hands.glow": ["Leuchten", "Glow", "Сяйво", "Свечение"],
    "whitevisuals.hands.mirror": ["Auf Nebenhand spiegeln", "Mirror to off hand", "Віддзеркалити на другу руку", "Отразить на вторую руку"],
    "whitevisuals.hands.empty": ["Nimm einen Gegenstand in die Hand", "Hold an item", "Візьми предмет у руку", "Возьми предмет в руку"],
    "whitevisuals.hands.hint": ["Ziehen: verschieben · Umschalt + Ziehen: drehen · Mausrad: Größe · Rechtsklick: Regler", "Drag: move · Shift + drag: rotate · Scroll: size · Right-click: sliders", "Тягни: рух · Shift + тягни: поворот · Коліщатко: розмір · ПКМ: повзунки", "Тяни: движение · Shift + тяни: поворот · Колёсико: размер · ПКМ: ползунки"],
    "whitevisuals.editor.reset": ["Alles zurücksetzen", "Reset all", "Скинути все", "Сбросить всё"],
    "whitevisuals.config.import": ["Aus Zwischenablage", "From clipboard", "Із буфера", "Из буфера"],
    "whitevisuals.choice.punch": ["Faustschlag", "Punch", "Удар", "Удар"],
    "whitevisuals.choice.smack": ["Klatscher", "Smack", "Ляпас", "Шлепок"],
    "whitevisuals.choice.slice": ["Klinge", "Slice", "Клинок", "Клинок"],
    "whitevisuals.choice.ding": ["Pfeil-Ding", "Arrow ding", "Дзинь", "Дзынь"],
    "whitevisuals.choice.xp": ["Erfahrung", "XP orb", "Досвід", "Опыт"],
    "whitevisuals.choice.crystal": ["Kristall", "Crystal", "Кристал", "Кристалл"],
    "whitevisuals.choice.crack": ["Krit-Knall", "Crit crack", "Крит-тріск", "Крит-треск"],
    "whitevisuals.choice.heavy": ["Wucht", "Heavy", "Важкий", "Тяжёлый"],
    "whitevisuals.choice.metal": ["Metall", "Metal", "Метал", "Металл"],
    "whitevisuals.module.birds": ["Vögel", "Birds", "Птахи", "Птицы"],
    "whitevisuals.desc.birds": ["Vögel kreisen hoch über dir: Raben, Krähen, Möwen, Falken, Eulen oder Tauben. Nur Darstellung.", "Birds circle high above you: ravens, crows, gulls, falcons, owls or doves. Visual only.", "Птахи кружляють високо над тобою: круки, ворони, чайки, соколи, сови або голуби. Лише візуально.", "Птицы кружат высоко над тобой: вороны, грачи, чайки, соколы, совы или голуби. Только визуально."],
    "whitevisuals.option.offrotx": ["Zweite Hand Drehung X", "Off hand rotation X", "Друга рука поворот X", "Вторая рука поворот X"],
    "whitevisuals.option.offroty": ["Zweite Hand Drehung Y", "Off hand rotation Y", "Друга рука поворот Y", "Вторая рука поворот Y"],
    "whitevisuals.option.offrotz": ["Zweite Hand Drehung Z", "Off hand rotation Z", "Друга рука поворот Z", "Вторая рука поворот Z"],
    "whitevisuals.option.colormode": ["Farbmodus", "Colour mode", "Режим кольору", "Режим цвета"],
    "whitevisuals.option.color3": ["Dritte Farbe", "Third colour", "Третій колір", "Третий цвет"],
    "whitevisuals.option.saturation": ["Sättigung", "Saturation", "Насиченість", "Насыщенность"],
    "whitevisuals.option.colorspeed": ["Farbwechsel-Tempo", "Colour speed", "Швидкість кольорів", "Скорость цветов"],
    "whitevisuals.option.fade": ["Überblenden (ms)", "Blend time (ms)", "Перехід (мс)", "Переход (мс)"],
    "whitevisuals.option.species": ["Vogelart", "Species", "Вид", "Вид"],
    "whitevisuals.option.flapspeed": ["Flügelschlag-Tempo", "Flap speed", "Швидкість помаху", "Скорость взмаха"],
    "whitevisuals.option.look": ["Aussehen", "Look", "Вигляд", "Вид"],
    "whitevisuals.choice.single": ["Eine Farbe", "Single", "Один колір", "Один цвет"],
    "whitevisuals.choice.perparticle": ["Je Partikel", "Per particle", "Для кожної частинки", "Для каждой частицы"],
    "whitevisuals.choice.palette": ["Eigene Palette", "Custom palette", "Своя палітра", "Своя палитра"],
    "whitevisuals.choice.notes": ["Musiknoten", "Music notes", "Ноти", "Ноты"],
    "whitevisuals.choice.hanzi": ["Chinesische Zeichen", "Chinese characters", "Китайські ієрогліфи", "Китайские иероглифы"],
    "whitevisuals.choice.galaxy": ["Spiralgalaxie", "Spiral galaxy", "Спіральна галактика", "Спиральная галактика"],
    "whitevisuals.choice.starlight": ["Sternenlicht", "Starlight", "Зоряне світло", "Звёздный свет"],
    "whitevisuals.choice.twilight": ["Blaue Stunde", "Twilight", "Блакитна година", "Синий час"],
    "whitevisuals.choice.golden": ["Goldene Stunde", "Golden hour", "Золота година", "Золотой час"],
    "whitevisuals.choice.cyber": ["Neon-Horizont", "Neon horizon", "Неоновий горизонт", "Неоновый горизонт"],
    "whitevisuals.choice.void": ["Monochrome Leere", "Monochrome void", "Монохромна порожнеча", "Монохромная пустота"],
    "whitevisuals.choice.eclipse": ["Finsternis", "Eclipse", "Затемнення", "Затмение"],
    "whitevisuals.choice.ravens": ["Raben", "Ravens", "Круки", "Вороны"],
    "whitevisuals.choice.crows": ["Krähen", "Crows", "Ворони", "Грачи"],
    "whitevisuals.choice.gulls": ["Möwen", "Gulls", "Чайки", "Чайки"],
    "whitevisuals.choice.falcons": ["Falken", "Falcons", "Соколи", "Соколы"],
    "whitevisuals.choice.owls": ["Eulen", "Owls", "Сови", "Совы"],
    "whitevisuals.choice.doves": ["Tauben", "Doves", "Голуби", "Голуби"],
    "whitevisuals.choice.natural": ["Natürlich", "Natural", "Природний", "Природный"],
    "whitevisuals.reconnect": ["Neu verbinden", "Reconnect", "Перепідключитися", "Переподключиться"],
    "whitevisuals.reconnect.status": ["Verbinde neu …", "Reconnecting …", "Перепідключення …", "Переподключение …"],
    "whitevisuals.reconnect.none": ["Nur auf Servern: kein Server zum Neuverbinden gespeichert.", "Servers only: no server to reconnect to.", "Лише на серверах: немає сервера для перепідключення.", "Только на серверах: нет сервера для переподключения."],
    "whitevisuals.guard.shaderbright": ["Mit Shaderpack über die Nachtsicht des Packs. Packs, die sie nicht auswerten, bleiben dunkel.", "With a shader pack via the pack's night vision. Packs that ignore it stay dark.", "Зі шейдерпаком через нічне бачення пака. Паки, що його ігнорують, лишаються темними.", "С шейдерпаком через ночное зрение пака. Паки, которые его игнорируют, остаются тёмными."],
    "whitevisuals.choice.bat": ["Fledermaus", "Bat", "Кажан", "Летучая мышь"],
    "whitevisuals.choice.owl": ["Eule", "Owl", "Сова", "Сова"],
    "whitevisuals.choice.phantom": ["Phantom", "Phantom", "Фантом", "Фантом"],
    "whitevisuals.choice.cape_constellation": ["Sternbild", "Constellation", "Сузір'я", "Созвездие"],
    "whitevisuals.choice.cape_eclipse": ["Finsternis", "Eclipse", "Затемнення", "Затмение"],
    "whitevisuals.choice.cape_grid": ["Perspektive", "Perspective", "Перспектива", "Перспектива"],
    "whitevisuals.choice.cape_split": ["Geteilt", "Split", "Навпіл", "Пополам"],
    "whitevisuals.choice.cape_wave": ["Wellen", "Waves", "Хвилі", "Волны"],
    "whitevisuals.choice.comet": ["Komet", "Comet", "Комета", "Комета"],
    "whitevisuals.choice.double": ["Doppelband", "Twin ribbon", "Подвійна стрічка", "Двойная лента"],
    "whitevisuals.choice.confetti": ["Konfetti", "Confetti", "Конфеті", "Конфетти"],
    "whitevisuals.choice.grave": ["Grab", "Grave", "Могила", "Могила"],
    "whitevisuals.choice.implode": ["Implosion", "Implode", "Імплозія", "Имплозия"],
    "whitevisuals.choice.custom": ["Eigene Farbe", "Custom colour", "Свій колір", "Свой цвет"],
    "whitevisuals.choice.friends": ["Nur Freunde", "Friends only", "Лише друзі", "Только друзья"],
    "whitevisuals.choice.others": ["Alle außer Freunden", "Everyone but friends", "Усі, крім друзів", "Все, кроме друзей"],
    "whitevisuals.choice.gold": ["Gold", "Gold", "Золото", "Золото"],
    "whitevisuals.choice.hologram": ["Hologramm", "Hologram", "Голограма", "Голограмма"],
    "whitevisuals.choice.shadow": ["Schatten", "Shadow", "Тінь", "Тень"],
    "whitevisuals.choice.statue": ["Statue", "Statue", "Статуя", "Статуя"],
    "whitevisuals.module.potionfx": ["Trank-Glitzer", "Potion Sparkle", "Блиск зілль", "Блеск зелий"],
    "whitevisuals.desc.potionfx": ["Tränke funkeln in ihrer Farbe, im Inventar, in der Schnellleiste und in der Hand.", "Potions sparkle in their colour in the inventory, hotbar and hand.", "Зілля виблискують своїм кольором в інвентарі, на панелі та в руці.", "Зелья сверкают своим цветом в инвентаре, на панели и в руке."],
    "whitevisuals.option.slots": ["Im Inventar", "In inventory", "В інвентарі", "В инвентаре"],
    "whitevisuals.option.stars": ["Sterne", "Stars", "Зірки", "Звёзды"],
    "whitevisuals.option.starsize": ["Sterngröße", "Star size", "Розмір зірок", "Размер звёзд"],
    "whitevisuals.option.tint": ["Tönung", "Tint", "Відтінок", "Оттенок"],
    "whitevisuals.option.tintstrength": ["Stärke der Tönung", "Tint strength", "Сила відтінку", "Сила оттенка"],
    "whitevisuals.update.available": ["Update %s verfügbar · Launcher neu starten", "Update %s available · restart the launcher", "Доступне оновлення %s · перезапусти лаунчер", "Доступно обновление %s · перезапусти лаунчер"],
    "whitevisuals.preview": ["Vorschau", "Preview", "Перегляд", "Просмотр"],
    "whitevisuals.preview.live": ["Vorschau: live im Spiel rechts daneben", "Preview: live in the game to the right", "Перегляд: наживо у грі праворуч", "Превью: вживую в игре справа"],
    "whitevisuals.preview.hint": ["Ziehen zum Drehen", "Drag to rotate", "Тягни, щоб обернути", "Тяни, чтобы повернуть"],
    "whitevisuals.owned.none": ["Noch keine Stücke. Im Launcher oder auf der Website freischalten.", "No items yet. Unlock them in the launcher or on the website.", "Ще немає предметів. Відкрий їх у лаунчері або на сайті.", "Пока нет предметов. Открой их в лаунчере или на сайте."],
    "whitevisuals.cloud.unavailable": ["Cloud: kein Server eingetragen", "Cloud: no server configured", "Хмара: сервер не вказано", "Облако: сервер не указан"],
    "whitevisuals.cloud.offline": ["Cloud: Modul „Online“ einschalten", "Cloud: turn on the “Online” module", "Хмара: увімкни модуль «Онлайн»", "Облако: включи модуль «Онлайн»"],
    "whitevisuals.cloud.link": ["Cloud: Konto im Freunde-Menü mit dem Website-Code verknüpfen", "Cloud: link your account in the friends menu with the website code", "Хмара: прив'яжи акаунт у меню друзів кодом із сайту", "Облако: привяжи аккаунт в меню друзей кодом с сайта"],
    "whitevisuals.cloud.upload": ["In die Cloud", "To cloud", "У хмару", "В облако"],
    "whitevisuals.cloud.redeem": ["Code einlösen", "Redeem code", "Ввести код", "Ввести код"],
    "whitevisuals.cloud.pick": ["Erst eine gespeicherte Config anklicken", "Click a saved config first", "Спершу вибери збережений конфіг", "Сначала выбери сохранённый конфиг"],
    "whitevisuals.cloud.code": ["Code ins Namensfeld tippen", "Type the code into the name field", "Введи код у поле назви", "Введи код в поле названия"],
    "whitevisuals.cloud.empty": ["Noch keine Configs in der Cloud.", "No configs in the cloud yet.", "У хмарі ще немає конфігів.", "В облаке ещё нет конфигов."],
    "whitevisuals.cloud.share": ["Teilen", "Share", "Поділитися", "Поделиться"],
    "whitevisuals.cloud.shared": ["Code %s kopiert", "Code %s copied", "Код %s скопійовано", "Код %s скопирован"],
    "whitevisuals.cloud.uploaded": ["In der Cloud gespeichert", "Saved to cloud", "Збережено в хмарі", "Сохранено в облаке"],
    "whitevisuals.online.error.not_linked": ["Konto nicht verknüpft", "Account not linked", "Акаунт не прив'язано", "Аккаунт не привязан"],
    "whitevisuals.online.error.plan_required": ["Cloud-Configs brauchen einen Tarif", "Cloud configs need a plan", "Хмарні конфіги потребують тарифу", "Облачным конфигам нужен тариф"],
    "whitevisuals.online.error.config": ["Config ungültig", "Config invalid", "Конфіг недійсний", "Конфиг недействителен"],
    "whitevisuals.online.error.not_found": ["Nicht gefunden", "Not found", "Не знайдено", "Не найдено"],
    "whitevisuals.online.error.too_large": ["Zu groß", "Too large", "Завеликий", "Слишком большой"],
    "whitevisuals.config.copied": ["In die Zwischenablage kopiert", "Copied to clipboard", "Скопійовано", "Скопировано"],
    "whitevisuals.config.imported": ["Importiert als %s", "Imported as %s", "Імпортовано як %s", "Импортировано как %s"],
    "whitevisuals.config.failed": ["Keine gültige Config in der Zwischenablage", "No valid config in the clipboard", "У буфері немає конфігу", "В буфере нет конфига"],
    "whitevisuals.desc.island": ["Leiste oben mit Name, FPS, Ping, Uhrzeit, Koordinaten, TPS und Tempo. Optional Musik: Cover und Titel von dem, was gerade am PC läuft.", "Top bar with name, FPS, ping, clock, coordinates, TPS and speed. Optional music: cover and title of what is playing on your PC.", "Панель угорі: ім’я, FPS, пінг, час, координати, TPS і швидкість. Опційно музика: обкладинка й назва того, що грає на ПК.", "Панель сверху: имя, FPS, пинг, время, координаты, TPS и скорость. По желанию музыка: обложка и название того, что играет на ПК."],
    "whitevisuals.desc.targethud": ["Karte mit Kopf, Leben und Ausrüstung des Ziels.", "Card with the target’s head, health and gear.", "Картка з головою, здоров’ям і спорядженням цілі.", "Карточка с головой, здоровьем и снаряжением цели."],
    "whitevisuals.desc.mainmenu": ["Eigenes Hauptmenü: Saturn, vier Jahreszeiten oder Nordlicht als bewegter Hintergrund.", "Custom main menu: Saturn, four seasons or an aurora as a moving background.", "Власне головне меню: Сатурн, чотири пори року або полярне сяйво.", "Своё главное меню: Сатурн, четыре времени года или полярное сияние."],
    "whitevisuals.desc.watermark": ["Kleines Aetheris-Zeichen oben links.", "Small Aetheris mark in the top left.", "Малий знак Aetheris угорі ліворуч.", "Небольшой знак Aetheris слева сверху."],
    "whitevisuals.desc.fps": ["Bilder pro Sekunde und Ping.", "Frames per second and ping.", "Кадри за секунду та пінг.", "Кадры в секунду и пинг."],
    "whitevisuals.desc.coords": ["Deine Koordinaten.", "Your coordinates.", "Твої координати.", "Твои координаты."],
    "whitevisuals.desc.keystrokes": ["Zeigt gedrückte Tasten und Klicks.", "Shows pressed keys and clicks.", "Показує натиснуті клавіші й кліки.", "Показывает нажатые клавиши и клики."],
    "whitevisuals.desc.potions": ["Aktive Effekte mit Restzeit.", "Active effects with time left.", "Активні ефекти із залишком часу.", "Активные эффекты с оставшимся временем."],
    "whitevisuals.desc.armorwarn": ["Warnt, wenn Rüstung fast kaputt ist.", "Warns when armour is almost broken.", "Попереджає, коли броня майже зламана.", "Предупреждает, когда броня почти сломана."],
    "whitevisuals.desc.armorhud": ["Rüstung mit Haltbarkeit neben der Schnellleiste.", "Armour with durability next to the hotbar.", "Броня з міцністю біля хотбару.", "Броня с прочностью рядом с хотбаром."],
    "whitevisuals.desc.inventory": ["Inventar als kleines Raster.", "Inventory as a small grid.", "Інвентар у вигляді сітки.", "Инвентарь в виде сетки."],
    "whitevisuals.desc.saturation": ["Sättigung und Hunger als Zahl.", "Saturation and hunger as numbers.", "Насичення й голод числами.", "Насыщение и голод числами."],
    "whitevisuals.desc.hitcounter": ["Zählt deine Treffer und Combos.", "Counts your hits and combos.", "Рахує удари й комбо.", "Считает удары и комбо."],
    "whitevisuals.desc.effectnotify": ["Hinweis, wenn ein Effekt endet.", "Notice when an effect ends.", "Сповіщення, коли ефект закінчився.", "Уведомление, когда эффект закончился."],
    "whitevisuals.desc.lowhp": ["Roter Rand bei wenig Leben.", "Red edge when health is low.", "Червоний край при малому здоров’ї.", "Красный край при малом здоровье."],
    "whitevisuals.desc.hotbar": ["Schnellleiste im Glas-Stil.", "Hotbar in glass style.", "Хотбар у скляному стилі.", "Хотбар в стеклянном стиле."],
    "whitevisuals.desc.crosshair": ["Eigenes Fadenkreuz.", "Custom crosshair.", "Власний приціл.", "Свой прицел."],
    "whitevisuals.desc.targetfx": ["Leuchtende Effekte um dein Ziel.", "Glowing effects around your target.", "Сяйливі ефекти навколо цілі.", "Светящиеся эффекты вокруг цели."],
    "whitevisuals.desc.particles": ["Leuchtende Splitter bei Treffern.", "Glowing shards on hits.", "Сяйливі уламки при ударах.", "Светящиеся осколки при ударах."],
    "whitevisuals.desc.jump": ["Ring beim Abspringen.", "Ring when you jump.", "Кільце при стрибку.", "Кольцо при прыжке."],
    "whitevisuals.desc.trails": ["Lichtspur hinter dir.", "Light trail behind you.", "Світловий слід за тобою.", "Световой след за тобой."],
    "whitevisuals.desc.hat": ["Leuchtender Hut, von außen sichtbar.", "Glowing hat, seen from outside.", "Сяйливий капелюх, видно ззовні.", "Светящаяся шляпа, видна со стороны."],
    "whitevisuals.desc.hitcolor": ["Farbe getroffener Wesen.", "Colour of hit creatures.", "Колір уражених істот.", "Цвет поражённых существ."],
    "whitevisuals.desc.tnttimer": ["Ring über gezündetem TNT.", "Ring above lit TNT.", "Кільце над запаленим TNT.", "Кольцо над подожжённым TNT."],
    "whitevisuals.desc.killfx": ["Lichtsäule, wenn dein Ziel fällt.", "Light pillar when your target falls.", "Стовп світла, коли ціль падає.", "Столб света, когда цель падает."],
    "whitevisuals.desc.worldparticles": ["Schwebende Lichtpunkte um dich.", "Floating lights around you.", "Літаючі вогники навколо.", "Летающие огоньки вокруг."],
    "whitevisuals.desc.blockoverlay": ["Markierung des anvisierten Blocks.", "Highlight of the targeted block.", "Підсвітка блока в прицілі.", "Подсветка блока в прицеле."],
    "whitevisuals.desc.sky": ["Farbe von Himmel und Nebel, Tageszeit.", "Sky and fog colour, time of day.", "Колір неба й туману, час доби.", "Цвет неба и тумана, время суток."],
    "whitevisuals.desc.bright": ["Alles hell, auch in Höhlen.", "Everything bright, even in caves.", "Усе яскраве, навіть у печерах.", "Всё ярко, даже в пещерах."],
    "whitevisuals.desc.aspect": ["Gestrecktes Bild wie 4:3.", "Stretched view like 4:3.", "Розтягнуте зображення, як 4:3.", "Растянутое изображение, как 4:3."],
    "whitevisuals.desc.motionblur": ["Weiche Bewegungsunschärfe.", "Soft motion blur.", "М’яке розмиття руху.", "Мягкое размытие движения."],
    "whitevisuals.desc.rendertweaks": ["Blendet störende Effekte aus.", "Hides distracting effects.", "Приховує заважливі ефекти.", "Скрывает мешающие эффекты."],
    "whitevisuals.desc.shader": ["Bildlook: Leuchten, Kino, Schwarz-Weiß.", "Image look: bloom, cinema, black and white.", "Вигляд: сяйво, кіно, чорно-білий.", "Вид: свечение, кино, чёрно-белый."],
    "whitevisuals.desc.viewmodel": ["Hand verschieben, drehen, skalieren.", "Move, rotate and scale your hand.", "Рух, поворот і розмір руки.", "Сдвиг, поворот и размер руки."],
    "whitevisuals.desc.miniitems": ["Kleinere Gegenstände in der Hand.", "Smaller items in your hand.", "Менші предмети в руці.", "Меньшие предметы в руке."],
    "whitevisuals.desc.lowfire": ["Feuer am Bildschirm tiefer.", "Lower fire on screen.", "Нижчий вогонь на екрані.", "Огонь на экране ниже."],
    "whitevisuals.desc.selfnametag": ["Eigener Name in der Außenansicht.", "Own name in third person.", "Свій нік від третьої особи.", "Свой ник от третьего лица."],
    "whitevisuals.desc.outline": ["Glas- oder Farbshader auf der Hand.", "Glass or colour shader on your hand.", "Скляний чи кольоровий шейдер руки.", "Стеклянный или цветной шейдер руки."],
    "whitevisuals.desc.zoom": ["Heranzoomen mit Taste C.", "Zoom in with C.", "Наближення клавішею C.", "Приближение клавишей C."],
    "whitevisuals.desc.waypoints": ["Markierungen mit Taste B.", "Markers with B.", "Мітки клавішею B.", "Метки клавишей B."],
    "whitevisuals.desc.chathelper": ["Uhrzeit vor Chatzeilen.", "Time in front of chat lines.", "Час перед рядками чату.", "Время перед строками чата."],
    "whitevisuals.desc.commandsafe": ["Riskante Befehle erst beim zweiten Senden.", "Risky commands only on the second send.", "Ризиковані команди лише з другого разу.", "Опасные команды только со второго раза."],
    "whitevisuals.desc.lootbox": ["Kisteninhalt im Tooltip.", "Box contents in the tooltip.", "Вміст скринь у підказці.", "Содержимое ящиков в подсказке."],
    "whitevisuals.desc.optimizations": ["Ferne Wesen nicht zeichnen (Spieler immer).", "Skip far creatures (players always shown).", "Не малювати далеких істот (гравців завжди).", "Не рисовать дальних существ (игроков всегда)."],
    "whitevisuals.desc.sounds": ["Lautstärke für Explosionen, Treffer, Schritte.", "Volume for explosions, hits, steps.", "Гучність вибухів, ударів, кроків.", "Громкость взрывов, ударов, шагов."],
    "whitevisuals.module.shader": ["Shader", "Shaders", "Шейдери", "Шейдеры"],
    "whitevisuals.option.strength": ["Stärke", "Strength", "Сила", "Сила"],
    "whitevisuals.choice.bloom": ["Leuchten", "Bloom", "Сяйво", "Свечение"],
    "whitevisuals.choice.cinema": ["Kino", "Cinema", "Кіно", "Кино"],
    "whitevisuals.choice.mono": ["Schwarz-Weiß", "Black & white", "Чорно-білий", "Чёрно-белый"],
    "whitevisuals.choice.vivid": ["Kräftig", "Vivid", "Яскравий", "Яркий"],
}
(assets / "lang").mkdir(parents=True, exist_ok=True)
# Jahreszeiten, Free Look, Shulker-Vorschau, Hände, Himmel-Presets, Treffer-Formen (Reihenfolge: de, en, uk, ru)
SEASONS = {"winter": ["Winter", "Winter", "Зима", "Зима"], "spring": ["Frühling", "Spring", "Весна", "Весна"],
           "summer": ["Sommer", "Summer", "Літо", "Лето"], "autumn": ["Herbst", "Autumn", "Осінь", "Осень"]}
PARTS = {"tint": ["Lichtfarbe", "Light colour", "Колір світла", "Цвет света"], "fog": ["Nebel", "Fog", "Туман", "Туман"],
         "particles": ["Partikel", "Particles", "Частинки", "Частицы"], "contrast": ["Kontrast", "Contrast", "Контраст", "Контраст"]}
for season, names in SEASONS.items():
    T[f"whitevisuals.choice.{season}"] = names
    for part, labels in PARTS.items():
        T[f"whitevisuals.option.{season}{part}"] = [f"{names[i]}: {labels[i]}" for i in range(4)]
T.update({
    "whitevisuals.module.seasons": ["Jahreszeiten", "Seasons", "Пори року", "Времена года"],
    "whitevisuals.module.freelook": ["Free Look", "Free Look", "Вільний огляд", "Свободный обзор"],
    "whitevisuals.module.realhands": ["Echte Hände", "Realistic hands", "Справжні руки", "Настоящие руки"],
    "whitevisuals.desc.seasons": ["Stimmung der Welt: Licht, Nebel, Kontrast und Partikel je Jahreszeit.", "World mood: light, fog, contrast and particles per season.", "Настрій світу: світло, туман, контраст і частинки для кожної пори.", "Настроение мира: свет, туман, контраст и частицы для каждого сезона."],
    "whitevisuals.desc.freelook": ["Taste halten: frei umschauen, Figur läuft weiter geradeaus.", "Hold the key to look around freely while you keep walking straight.", "Утримуй клавішу: вільно озирайся, персонаж іде прямо.", "Держи клавишу: свободно осматривайся, персонаж идёт прямо."],
    "whitevisuals.desc.realhands": ["Echte Hand statt Block-Arm, bleibt mit Gegenstand sichtbar; folgt dem Umsehen mit leichter Trägheit und wippt beim Gehen.", "A real hand instead of the block arm, visible while holding items; follows your view with slight sway and bobs while walking.", "Справжня рука замість блокової, видна з предметом; м’яко відстає під час огляду й похитується при ходьбі.", "Настоящая рука вместо блочной, видна с предметом; мягко отстаёт при осмотре и покачивается при ходьбе."],
    "whitevisuals.desc.sky": ["Himmel: Farbe, Nebel, Tageszeit und Presets wie Polarlicht oder Saturn.", "Sky: colour, fog, time of day and presets like aurora or Saturn.", "Небо: колір, туман, час доби й пресети як полярне сяйво чи Сатурн.", "Небо: цвет, туман, время суток и пресеты как северное сияние или Сатурн."],
    "whitevisuals.desc.zoom": ["Weich heranzoomen mit C, Mausrad ändert die Stufe.", "Smooth zoom with C, the mouse wheel changes the level.", "Плавне наближення на C, коліщатко змінює рівень.", "Плавное приближение на C, колесо меняет уровень."],
    "whitevisuals.desc.particles": ["Sterne, Kreise, Würfel oder Rauten bei Treffern.", "Stars, circles, cubes or diamonds on hits.", "Зірки, кола, куби чи ромби при ударах.", "Звёзды, круги, кубы или ромбы при ударах."],
    "whitevisuals.desc.shader": ["Bildlook: Leuchten, Glas, Kino, Schwarz-Weiß; dazu Kantenglättung.", "Image look: bloom, glass, cinema, black and white; plus anti-aliasing.", "Вигляд: світіння, скло, кіно, ч/б; плюс згладжування.", "Вид: свечение, стекло, кино, ч/б; плюс сглаживание."],
    "whitevisuals.option.shape": ["Form", "Shape", "Форма", "Форма"],
    "whitevisuals.option.spread": ["Streuung", "Spread", "Розкид", "Разброс"],
    "whitevisuals.option.gravity": ["Schwerkraft", "Gravity", "Гравітація", "Гравитация"],
    "whitevisuals.option.life": ["Lebensdauer (ms)", "Lifetime (ms)", "Тривалість (мс)", "Время жизни (мс)"],
    "whitevisuals.option.preset": ["Himmel", "Sky", "Небо", "Небо"],
    "whitevisuals.option.contrast": ["Kontrast", "Contrast", "Контраст", "Контраст"],
    "whitevisuals.option.always": ["Auch ohne Regen nass", "Wet without rain", "Мокро й без дощу", "Мокро и без дождя"],
    "whitevisuals.option.season": ["Jahreszeit", "Season", "Пора року", "Время года"],
    "whitevisuals.option.smooth": ["Kantenglättung", "Anti-aliasing", "Згладжування", "Сглаживание"],
    "whitevisuals.option.scroll": ["Mausrad-Zoom", "Scroll zoom", "Зум коліщатком", "Зум колесом"],
    "whitevisuals.option.sensitivity": ["Ruhigere Maus beim Zoom", "Calmer mouse while zoomed", "Спокійніша миша при зумі", "Спокойнее мышь при зуме"],
    "whitevisuals.option.hold": ["Halten-Taste", "Hold key", "Клавіша утримання", "Клавиша удержания"],
    "whitevisuals.option.return": ["Rückkehr-Tempo", "Return speed", "Швидкість повернення", "Скорость возврата"],
    "whitevisuals.option.height": ["Höhe", "Height", "Висота", "Высота"],
    "whitevisuals.choice.mix": ["Gemischt", "Mixed", "Мікс", "Микс"],
    "whitevisuals.choice.stars": ["Sterne", "Stars", "Зірки", "Звёзды"],
    "whitevisuals.choice.circles": ["Kreise", "Circles", "Кола", "Круги"],
    "whitevisuals.choice.diamonds": ["Rauten", "Diamonds", "Ромби", "Ромбы"],
    "whitevisuals.choice.none": ["Keins", "None", "Немає", "Нет"],
    "whitevisuals.choice.aurora": ["Polarlicht", "Aurora", "Полярне сяйво", "Северное сияние"],
    "whitevisuals.choice.space": ["Kosmos", "Cosmos", "Космос", "Космос"],
    "whitevisuals.choice.dusk": ["Sonnenuntergang", "Sunset", "Захід сонця", "Закат"],
    "whitevisuals.choice.nebula": ["Nebula", "Nebula", "Туманність", "Туманность"],
})

T.update({
    "whitevisuals.choice.shards": ["Splitter", "Shards", "Уламки", "Осколки"],
    "whitevisuals.choice.arcs": ["Lichtbögen", "Light arcs", "Світлові дуги", "Световые дуги"],
    "whitevisuals.choice.orbits": ["Orbit-Bögen", "Orbits", "Орбіти", "Орбиты"],
    "whitevisuals.choice.pointers": ["Dreiecke", "Pointers", "Трикутники", "Треугольники"],
    "whitevisuals.choice.contour": ["Kontur", "Contour", "Контур", "Контур"],
    "whitevisuals.choice.ring": ["Zylinder", "Cylinder", "Циліндр", "Цилиндр"],
    "whitevisuals.choice.marker": ["Klammern", "Brackets", "Дужки", "Скобки"],
    "whitevisuals.choice.saturn": ["Black Hole", "Black Hole", "Black Hole", "Black Hole"],
    "whitevisuals.choice.lava": ["Lava", "Lava", "Лава", "Лава"],
    "whitevisuals.option.custom": ["Eigene Farben", "Custom colours", "Власні кольори", "Свои цвета"],
    "whitevisuals.option.primary": ["Hauptfarbe", "Main colour", "Основний колір", "Основной цвет"],
    "whitevisuals.option.secondary": ["Zweitfarbe", "Second colour", "Другий колір", "Второй цвет"],
    "whitevisuals.desc.targetfx": ["Leuchtende Markierung um dein Ziel: Bögen, Dreiecke, Zylinder, Klammern, Kontur, Kristalle, Würfel.", "Glowing marker around your target: arcs, pointers, cylinder, brackets, contour, crystals, cube.", "Сяйлива позначка навколо цілі: дуги, трикутники, циліндр, дужки, контур, кристали, куб.", "Светящаяся отметка вокруг цели: дуги, треугольники, цилиндр, скобки, контур, кристаллы, куб."],
    "whitevisuals.desc.particles": ["Splitter, Lichtbögen, Sterne, Kreise, Würfel oder Rauten bei Treffern, mit Farbverlauf.", "Shards, light arcs, stars, circles, cubes or diamonds on hits, with a colour gradient.", "Уламки, світлові дуги, зірки, кола, куби чи ромби при ударах, з переходом кольору.", "Осколки, световые дуги, звёзды, круги, кубы или ромбы при ударах, с переходом цвета."],
})

T.update({
    "whitevisuals.module.fireaura": ["Feuer-Aura", "Fire aura", "Вогняна аура", "Огненная аура"],
    "whitevisuals.module.crystalaura": ["Kristall-Aura", "Crystal aura", "Аура кристалів", "Аура кристаллов"],
    "whitevisuals.desc.fireaura": ["Leuchtende Flammen an deiner Hand und um dein Ziel; wehen mit der Bewegung, nach Treffern in der Trefferfarbe.", "Glowing flames on your hand and around your target; they sway with movement and turn to the hit colour after hits.", "Сяйливе полум’я на руці й навколо цілі; хитається від руху, після удару — колір удару.", "Светящееся пламя на руке и вокруг цели; колышется от движения, после удара — цвет удара."],
    "whitevisuals.desc.crystalaura": ["Leuchtende Aura um End-Kristalle: Ringe, Glas-Prisma oder Lichtwellen.", "Glowing aura around end crystals: rings, glass prism or light waves.", "Сяйлива аура навколо кристалів Енду: кільця, скляна призма або хвилі.", "Светящаяся аура вокруг кристаллов Энда: кольца, стеклянная призма или волны."],
    "whitevisuals.option.hand": ["An der Hand (wenn Hand-Shader aus)", "On the hand (when Hand shader is off)", "На руці (якщо шейдер руки вимкн.)", "На руке (если шейдер руки выкл.)"],
    "whitevisuals.option.who": ["Um wen", "Around", "Навколо кого", "Вокруг кого"],
    "whitevisuals.option.intensity": ["Stärke", "Intensity", "Сила", "Сила"],
    "whitevisuals.choice.halo": ["Ringe", "Halo", "Кільця", "Кольца"],
    "whitevisuals.choice.prism": ["Glas-Prisma", "Glass prism", "Скляна призма", "Стеклянная призма"],
    "whitevisuals.choice.pulse": ["Lichtwellen", "Pulse", "Хвилі", "Волны"],
})

T.update({
    "whitevisuals.option.marker": ["Landepunkt", "Landing marker", "Місце падіння", "Место падения"],
})

T.update({
    "whitevisuals.choice.star": ["Stern", "Star", "Зірка", "Звезда"],
    "whitevisuals.choice.hexagon": ["Sechseck", "Hexagon", "Шестикутник", "Шестиугольник"],
    "whitevisuals.choice.ripples": ["Wellen", "Ripples", "Хвилі", "Волны"],
    "whitevisuals.choice.burst": ["Strahlen", "Burst", "Промені", "Лучи"],
    "whitevisuals.choice.ribbon": ["Band", "Ribbon", "Стрічка", "Лента"],
    "whitevisuals.choice.line": ["Linie", "Line", "Лінія", "Линия"],
    "whitevisuals.choice.wave": ["Welle", "Wave", "Хвиля", "Волна"],
    "whitevisuals.choice.dots": ["Punkte", "Dots", "Точки", "Точки"],
    "whitevisuals.choice.ghost": ["Geist", "Ghost", "Привид", "Призрак"],
    "whitevisuals.choice.pillar": ["Lichtsäule", "Pillar", "Стовп світла", "Столп света"],
    "whitevisuals.choice.shatter": ["Zerspringen", "Shatter", "Розбиття", "Осколки"],
    "whitevisuals.choice.all": ["Alle in der Nähe", "Everyone nearby", "Усі поруч", "Все рядом"],
    "whitevisuals.desc.killfx": ["Effekt beim Tod: Geist steigt auf, Lichtsäule, Splitter oder Würfel.", "Effect on death: ghost rises, light pillar, shards or cubes.", "Ефект смерті: привид піднімається, стовп світла, уламки чи куби.", "Эффект смерти: призрак поднимается, столп света, осколки или кубы."],
    "whitevisuals.desc.jump": ["Form am Boden beim Springen: Ring, Stern, Würfel, Sechseck, Wellen, Strahlen.", "Shape on the ground when jumping: ring, star, cube, hexagon, ripples, burst.", "Фігура на землі при стрибку: кільце, зірка, куб, шестикутник, хвилі, промені.", "Фигура на земле при прыжке: кольцо, звезда, куб, шестиугольник, волны, лучи."],
    "whitevisuals.desc.trails": ["Spur hinter dir: Band, Linie, Welle, Punkte, Sterne oder Würfel.", "Trail behind you: ribbon, line, wave, dots, stars or cubes.", "Слід позаду: стрічка, лінія, хвиля, точки, зірки чи куби.", "След позади: лента, линия, волна, точки, звёзды или кубы."],
})

T.update({
    "whitevisuals.module.blockanim": ["Block-Animation", "Block animation", "Анімація блоків", "Анимация блоков"],
    "whitevisuals.desc.blockanim": ["Gesetzte Blöcke wachsen leuchtend auf ihre Größe.", "Placed blocks grow into place with a soft glow.", "Поставлені блоки виростають зі світінням.", "Поставленные блоки вырастают со свечением."],
    "whitevisuals.option.duration": ["Dauer (ms)", "Duration (ms)", "Тривалість (мс)", "Длительность (мс)"],
    "whitevisuals.desc.waypoints": ["Mausrad-Klick setzt einen Wegpunkt dort, wohin du schaust; nochmal klicken entfernt ihn.", "Middle-click sets a waypoint where you look; click again to remove it.", "Клік коліщатком ставить мітку туди, куди дивишся; ще клік — прибирає.", "Клик колёсиком ставит метку туда, куда смотришь; ещё клик — убирает."],
})

T.update({
    "whitevisuals.module.cps": ["CPS", "CPS", "CPS", "CPS"],
    "whitevisuals.module.streak": ["Serie", "Hit streak", "Серія ударів", "Серия ударов"],
    "whitevisuals.module.totems": ["Totem-Zähler", "Totem counter", "Лічильник тотемів", "Счётчик тотемов"],
    "whitevisuals.module.speed": ["Tempo", "Speedometer", "Швидкість", "Скорость"],
    "whitevisuals.module.compass": ["Kompass", "Compass", "Компас", "Компас"],
    "whitevisuals.module.scoreboard": ["Scoreboard", "Scoreboard", "Табло", "Табло"],
    "whitevisuals.module.bossbar": ["Bossleiste", "Boss bar", "Смуга боса", "Полоса босса"],
    "whitevisuals.module.paperdoll": ["Paperdoll", "Paperdoll", "Фігурка", "Фигурка"],
    "whitevisuals.module.hitmarker": ["Hitmarker", "Hitmarker", "Хітмаркер", "Хитмаркер"],
    "whitevisuals.module.cape": ["Umhang", "Cape", "Плащ", "Плащ"],
    "whitevisuals.module.breadcrumbs": ["Breadcrumbs", "Breadcrumbs", "Слід", "След"],
    "whitevisuals.module.itemphysics": ["Item Physics", "Item physics", "Фізика предметів", "Физика предметов"],
    "whitevisuals.module.hitboxes": ["Hitboxen", "Hitboxes", "Хітбокси", "Хитбоксы"],
    "whitevisuals.module.weather": ["Wetter", "Weather", "Погода", "Погода"],
    "whitevisuals.module.chattweaks": ["Chat-Tweaks", "Chat tweaks", "Чат", "Чат"],
    "whitevisuals.module.nameprotect": ["Name Protect", "Name protect", "Приховати ім’я", "Скрыть имя"],
    "whitevisuals.module.autogg": ["Auto GG", "Auto GG", "Auto GG", "Auto GG"],
    "whitevisuals.desc.cps": ["Klicks pro Sekunde links | rechts.", "Clicks per second, left | right.", "Кліки за секунду, ліво | право.", "Клики в секунду, лево | право."],
    "whitevisuals.desc.streak": ["Treffer seit du zuletzt Schaden bekommen hast.", "Hits since you last took damage.", "Удари з моменту останньої шкоди.", "Удары с момента последнего урона."],
    "whitevisuals.desc.totems": ["Wie viele Totems du noch hast.", "How many totems you have left.", "Скільки тотемів залишилось.", "Сколько тотемов осталось."],
    "whitevisuals.desc.speed": ["Dein Tempo in Blöcken pro Sekunde.", "Your speed in blocks per second.", "Швидкість у блоках за секунду.", "Скорость в блоках в секунду."],
    "whitevisuals.desc.compass": ["Himmelsrichtungen oben, darunter die Server-Adresse.", "Directions at the top, server address below.", "Сторони світу вгорі, нижче адреса сервера.", "Стороны света вверху, ниже адрес сервера."],
    "whitevisuals.desc.scoreboard": ["Seitenleiste in einer Glaskarte, rote Zahlen optional.", "Sidebar in a glass card, red numbers optional.", "Табло у скляній картці, червоні числа за бажанням.", "Табло в стеклянной карточке, красные числа по желанию."],
    "whitevisuals.desc.bossbar": ["Schlanke Bossleiste oder ganz ausblenden.", "Slim boss bar or hide it completely.", "Тонка смуга боса або приховати.", "Тонкая полоса босса или скрыть."],
    "whitevisuals.desc.paperdoll": ["Kleine Figur deines Skins am Rand.", "A small figure of your skin at the side.", "Маленька фігурка твого скіна збоку.", "Маленькая фигурка твоего скина сбоку."],
    "whitevisuals.desc.hitmarker": ["Kurzes Kreuz am Fadenkreuz bei einem Treffer.", "A short cross at the crosshair when you hit.", "Короткий хрестик при ударі.", "Короткий крестик при ударе."],
    "whitevisuals.desc.cape": ["Aetheris-Umhang, nur für dich sichtbar.", "Aetheris cape, only visible to you.", "Плащ Aetheris, видно лише тобі.", "Плащ Aetheris, виден только тебе."],
    "whitevisuals.desc.breadcrumbs": ["Dauerhafte Linie, wo du langgelaufen bist.", "A lasting line where you have walked.", "Постійна лінія твого шляху.", "Постоянная линия твоего пути."],
    "whitevisuals.desc.itemphysics": ["Gegenstände liegen flach auf dem Boden.", "Dropped items lie flat on the ground.", "Предмети лежать пласко на землі.", "Предметы лежат плоско на земле."],
    "whitevisuals.desc.hitboxes": ["Hitboxen (F3 + B) im eigenen Stil mit Augenhöhe.", "Hitboxes (F3 + B) in your style with eye height.", "Хітбокси (F3 + B) у твоєму стилі.", "Хитбоксы (F3 + B) в твоём стиле."],
    "whitevisuals.desc.weather": ["Wetter nur bei dir: klar, Regen oder Gewitter.", "Weather only for you: clear, rain or thunder.", "Погода лише в тебе.", "Погода только у тебя."],
    "whitevisuals.desc.chattweaks": ["Gleiche Zeilen als [x3], längerer Verlauf.", "Stacks repeats as [x3], longer history.", "Повтори як [x3], довша історія.", "Повторы как [x3], длиннее история."],
    "whitevisuals.desc.nameprotect": ["Ersetzt deinen Namen im Chat durch „You“ (zum Streamen); die Island-Leiste nur, wenn eingeschaltet.", "Replaces your name in chat with “You” (for streaming); the island bar only if switched on.", "Замінює твоє ім’я в чаті на «You» (для стрімів); панель Island — лише якщо ввімкнено.", "Заменяет твоё имя в чате на «You» (для стримов); панель Island — только если включено."],
    "whitevisuals.desc.autogg": ["Schreibt nach Rundenende auf Servern einmal „gg“.", "Sends “gg” once after a round ends on servers.", "Пише «gg» після кінця раунду.", "Пишет «gg» после конца раунда."],
    "whitevisuals.option.server": ["Server-Adresse", "Server address", "Адреса сервера", "Адрес сервера"],
    "whitevisuals.option.numbers": ["Rote Zahlen", "Red numbers", "Червоні числа", "Красные числа"],
    "whitevisuals.option.eyes": ["Augenhöhe und Blick", "Eye height and look", "Висота очей і погляд", "Высота глаз и взгляд"],
    "whitevisuals.option.water": ["Klares Wasser", "Clear water", "Чиста вода", "Чистая вода"],
    "whitevisuals.option.stack": ["Gleiche Zeilen stapeln", "Stack repeats", "Групувати повтори", "Группировать повторы"],
    "whitevisuals.option.history": ["Langer Verlauf", "Long history", "Довга історія", "Длинная история"],
    "whitevisuals.choice.compact": ["Schlank", "Compact", "Компактно", "Компактно"],
    "whitevisuals.choice.hide": ["Ausblenden", "Hide", "Сховати", "Скрыть"],
    "whitevisuals.choice.clear": ["Klar", "Clear", "Ясно", "Ясно"],
    "whitevisuals.choice.rain": ["Regen", "Rain", "Дощ", "Дождь"],
    "whitevisuals.choice.thunder": ["Gewitter", "Thunder", "Гроза", "Гроза"],
    "whitevisuals.hud.streak": ["Serie", "Streak", "Серія", "Серия"],
    "whitevisuals.hud.totems": ["Totems", "Totems", "Тотеми", "Тотемы"],
})

T.update({
})

T.update({
    "whitevisuals.module.totempop": ["Totem Pop", "Totem pop", "Тотем", "Тотем"],
    "whitevisuals.desc.totempop": ["Kleiner Totem auf dem Bildschirm und ein großer Ausbruch aus Splittern, Würfeln und Ringen, bei dir und bei Gegnern.", "Smaller totem on screen and a big burst of shards, cubes and rings, for you and opponents.", "Менший тотем на екрані та великий вибух уламків, кубів і кілець.", "Меньший тотем на экране и большой взрыв осколков, кубов и колец."],
    "whitevisuals.option.small": ["Kleiner Totem", "Small totem", "Малий тотем", "Маленький тотем"],
    "whitevisuals.option.burst": ["Partikel-Ausbruch", "Particle burst", "Вибух частинок", "Взрыв частиц"],
})

T.update({
    "whitevisuals.option.anim": ["Kopf neigen und zwinkern", "Tilt and wink", "Нахил і підморгування", "Наклон и подмигивание"],
    "whitevisuals.option.stay": ["Dauer (%)", "Duration (%)", "Тривалість (%)", "Длительность (%)"],
    "whitevisuals.option.tilt": ["Neigung (Grad)", "Tilt (degrees)", "Нахил (градуси)", "Наклон (градусы)"],
})

T.update({
    "whitevisuals.module.itemswap": ["Item Swap", "Item swap", "Зміна предмета", "Смена предмета"],
    "whitevisuals.desc.itemswap": ["Beim Wechseln gleitet der neue Gegenstand weich in die Hand.", "When switching, the new item glides smoothly into your hand.", "Новий предмет плавно з’являється в руці.", "Новый предмет плавно появляется в руке."],
    "whitevisuals.option.burst": ["Explosion mit Partikeln", "Explosion burst", "Вибух частинок", "Взрыв частиц"],
    "whitevisuals.waypoint.add": ["Hinzufügen", "Add", "Додати", "Добавить"],
    "whitevisuals.waypoint.list": ["Wegpunkte in dieser Welt", "Waypoints in this world", "Мітки в цьому світі", "Метки в этом мире"],
    "whitevisuals.waypoint.empty": ["Noch keine. Mausrad-Klick setzt einen.", "None yet. Middle-click sets one.", "Ще немає. Клік коліщатком ставить.", "Пока нет. Клик колёсиком ставит."],
    "whitevisuals.waypoint.added": ["Wegpunkt gesetzt", "Waypoint added", "Мітку додано", "Метка добавлена"],
    "whitevisuals.waypoint.full": ["Höchstens 30 Wegpunkte", "At most 30 waypoints", "Не більше 30 міток", "Не больше 30 меток"],
    "whitevisuals.waypoint.invalid": ["Bitte ganze Zahlen eingeben", "Please enter whole numbers", "Введіть цілі числа", "Введите целые числа"],
})

T.update({
    "whitevisuals.module.friends": ["Freunde", "Friends", "Друзі", "Друзья"],
    "whitevisuals.desc.friends": ["Freunde mit eigenem Spitznamen; im Esc-Menü siehst du ihre Ausrüstung.", "Friends with custom nicknames; the Esc menu shows their gear.", "Друзі з власними нікнеймами; в меню Esc видно їхнє спорядження.", "Друзья со своими никами; в меню Esc видно их снаряжение."],
    "whitevisuals.option.panel": ["Leiste im Esc-Menü", "Panel in Esc menu", "Панель у меню Esc", "Панель в меню Esc"],
    "whitevisuals.option.explosions": ["Explosions-Partikel des Spiels aus", "Hide vanilla explosion particles", "Сховати частинки вибухів", "Скрыть частицы взрывов"],
    "whitevisuals.friends.name": ["Minecraft-Name", "Minecraft name", "Нік Minecraft", "Ник Minecraft"],
    "whitevisuals.friends.nick": ["Spitzname", "Nickname", "Прізвисько", "Прозвище"],
    "whitevisuals.friends.list": ["Deine Freunde", "Your friends", "Твої друзі", "Твои друзья"],
    "whitevisuals.friends.empty": ["Noch keine Freunde", "No friends yet", "Ще немає друзів", "Пока нет друзей"],
    "whitevisuals.friends.added": ["Freund hinzugefügt", "Friend added", "Друга додано", "Друг добавлен"],
    "whitevisuals.friends.invalid": ["Ungültiger Name (3–16 Zeichen)", "Invalid name (3–16 characters)", "Невірне ім’я (3–16 символів)", "Неверное имя (3–16 символов)"],
    "whitevisuals.friends.offline": ["nicht in der Nähe", "not nearby", "не поруч", "не рядом"],
    "whitevisuals.friends.soon": ["Inventar und Wegpunkte teilen: bald mit dem Aetheris-Server", "Inventory and shared waypoints: coming with the Aetheris server", "Інвентар і мітки: скоро з сервером Aetheris", "Инвентарь и метки: скоро с сервером Aetheris"],
    "whitevisuals.friends.soonshort": ["Inventar: bald (Server)", "Inventory: soon (server)", "Інвентар: скоро", "Инвентарь: скоро"],
    "whitevisuals.choice.stab": ["Stich", "Stab", "Укол", "Укол"],
    "whitevisuals.choice.chop": ["Hieb", "Chop", "Рубка", "Рубка"],
    "whitevisuals.choice.swirl": ["Wirbel", "Swirl", "Вихор", "Вихрь"],
    "whitevisuals.choice.push": ["Stoß", "Push", "Поштовх", "Толчок"],
})

# Cosmetics, Emotes, Krit-Effekt (Namen der Stücke aus js/i18n.js)
T.update({
    "whitevisuals.category.cosmetics": ["Cosmetics", "Cosmetics", "Косметика", "Косметика"],
    "whitevisuals.choice.whitevisuals": ["Aetheris", "Aetheris", "Aetheris", "Aetheris"],
    "whitevisuals.choice.claws": ["Kratzer", "Claws", "Подряпини", "Царапины"],
    "whitevisuals.choice.slash": ["Schnitt", "Slash", "Розріз", "Разрез"],
    "whitevisuals.choice.strike": ["Treffer", "Strike", "Удар", "Удар"],
    "whitevisuals.choice.tick": ["Tick (Menü)", "Tick (menu)", "Тік (меню)", "Тик (меню)"],
    "whitevisuals.choice.shimmer": ["Schimmer", "Shimmer", "Мерехтіння", "Мерцание"],
    "whitevisuals.choice.thud": ["Wumms", "Thud", "Гуркіт", "Глухой удар"],
    "whitevisuals.module.wings": ["Flügel", "Wings", "Крила", "Крылья"],
    "whitevisuals.module.headwear": ["Kopfbedeckung", "Headwear", "Головний убір", "Головной убор"],
    "whitevisuals.module.backpack": ["Rucksack", "Backpack", "Рюкзак", "Рюкзак"],
    "whitevisuals.module.mood": ["Stimmung", "Mood", "Настрій", "Настроение"],
    "whitevisuals.module.helditem": ["Gegenstand", "Held item", "Предмет", "Предмет"],
    "whitevisuals.module.aura": ["Aura", "Aura", "Аура", "Аура"],
    "whitevisuals.module.emotes": ["Emotes", "Emotes", "Емоції", "Эмоции"],
    "whitevisuals.module.critfx": ["Krit-Effekt", "Crit effect", "Ефект крита", "Эффект крита"],
    "whitevisuals.desc.wings": ["Flügel aus dem Shop am Rücken, schlagen sanft (nur bei dir sichtbar)", "Shop wings on your back with a gentle flap (only you see them)", "Крила з магазину на спині (бачиш лише ти)", "Крылья из магазина на спине (видишь только ты)"],
    "whitevisuals.desc.headwear": ["Hut als 3D-Modell; Headsets mit Leuchtringen und Noten, die aus den Muscheln steigen", "Hat as a 3D model; headsets with glowing rings and notes rising from the ear cups", "Капелюх як 3D-модель; гарнітури зі світними кільцями й нотами з навушників", "Шляпа как 3D-модель; гарнитуры со светящимися кольцами и нотами из наушников"],
    "whitevisuals.desc.backpack": ["Rucksack aus dem Shop am Rücken", "Shop backpack on your back", "Рюкзак з магазину на спині", "Рюкзак из магазина на спине"],
    "whitevisuals.desc.mood": ["Gesicht und schwebendes Symbol", "Face and floating icon", "Обличчя та символ над головою", "Лицо и парящий символ"],
    "whitevisuals.desc.helditem": ["Ein Gegenstand in der leeren Hand (Laterne, Katana, Sense …), leicht nach vorn gehalten und beim Gehen mitschwingend.", "An item in your empty hand (lantern, katana, scythe …), held slightly forward and swinging as you walk.", "Предмет у порожній руці (ліхтар, катана, коса …), трохи нахилений уперед і погойдується під час ходьби.", "Предмет в пустой руке (фонарь, катана, коса …), чуть наклонён вперёд и покачивается при ходьбе."],
    "whitevisuals.desc.aura": ["Sterne oder Flocken um dich, Sterne in zwei frei wählbaren Farben", "Stars or flakes around you, stars in two colours of your choice", "Зірки або сніжинки навколо, зірки у двох кольорах на вибір", "Звёзды или хлопья вокруг, звёзды в двух цветах на выбор"],
    "whitevisuals.desc.emotes": ["Tänze und Stimmungen, Rad mit Taste B", "Dances and moods, wheel on key B", "Танці й настрої, коло на клавіші B", "Танцы и настроения, круг на клавише B"],
    "whitevisuals.desc.critfx": ["Mehr Funken, Zeichen in der Hitbox und eigener Klang beim Krit", "More sparks, a mark in the hitbox and its own sound on crits", "Більше іскор, знак у хітбоксі та звук при криті", "Больше искр, знак в хитбоксе и звук при крите"],
    "whitevisuals.option.design": ["Design", "Design", "Дизайн", "Дизайн"],
    "whitevisuals.option.flap": ["Flügelschlag", "Flap", "Помах", "Взмах"],
    "whitevisuals.option.icon": ["Symbol", "Icon", "Символ", "Символ"],
    "whitevisuals.option.camera": ["Kamera von vorn", "Front camera", "Камера спереду", "Камера спереди"],
    "whitevisuals.option.particles": ["+20 % Funken", "+20% sparks", "+20% іскор", "+20% искр"],
    "whitevisuals.option.sound": ["Klang", "Sound", "Звук", "Звук"],
    "key.whitevisuals.emotes": ["Emote-Rad", "Emote wheel", "Коло емоцій", "Круг эмоций"],
    "whitevisuals.emotes.pick": ["Emote wählen", "Pick an emote", "Обери емоцію", "Выбери эмоцию"],
    "whitevisuals.emotes.hint": ["Bewegen beendet das Emote · nur du siehst es", "Moving ends the emote · only you see it", "Рух завершує емоцію · бачиш лише ти", "Движение завершает эмоцию · видишь только ты"],
    "whitevisuals.choice.verdant": ["Dschungelranke", "Verdant Vine", "Лісова ліана", "Лесная лиана"],
    "whitevisuals.choice.sunstrike": ["Sonnenfang", "Sunstrike", "Сонячне ікло", "Солнечный клык"],
    "whitevisuals.choice.nightshade": ["Nachtschatten", "Nightshade", "Нічна тінь", "Ночная тень"],
    "whitevisuals.choice.crimson": ["Blutklaue", "Crimson Claw", "Багряний кіготь", "Багровый коготь"],
    "whitevisuals.choice.raven": ["Sturmrabe", "Storm Raven", "Грозовий крук", "Грозовой ворон"],
    "whitevisuals.choice.basalt": ["Basaltgeist", "Basalt Wraith", "Базальтовий дух", "Базальтовый дух"],
    "whitevisuals.choice.glacier": ["Gletscherflosse", "Glacier Fin", "Льодовиковий плавець", "Ледниковый плавник"],
    "whitevisuals.choice.blossom": ["Kirschblüte", "Cherry Bloom", "Вишневий цвіт", "Вишнёвый цвет"],
    "whitevisuals.choice.seraph": ["Seraph", "Seraph", "Серафим", "Серафим"],
    "whitevisuals.choice.obsidian": ["Obsidiandrache", "Obsidian Drake", "Обсидіановий дракон", "Обсидиановый дракон"],
    "whitevisuals.choice.sapphire": ["Saphirkrone", "Sapphire Crown", "Сапфірова корона", "Сапфировая корона"],
    "whitevisuals.choice.tidebreaker": ["Flutbrecher", "Tidebreaker", "Хвилеріз", "Волнорез"],
    "whitevisuals.choice.pumpkinwitch": ["Kürbiszauberer", "Pumpkin Wizard", "Гарбузовий чаклун", "Тыквенный маг"],
    "whitevisuals.choice.voidcap": ["Void-Kappe", "Void Cap", "Кепка пустоти", "Кепка пустоты"],
    "whitevisuals.choice.limeslime": ["Limettenschleim", "Lime Slime", "Лаймовий слиз", "Лаймовый слизень"],
    "whitevisuals.choice.springfruit": ["Frühlingsfrucht", "Spring Fruit", "Весняний плід", "Весенний плод"],
    "whitevisuals.choice.stoneguard": ["Steinwächter", "Stone Guard", "Кам’яний страж", "Каменный страж"],
    "whitevisuals.choice.desertmask": ["Wüstenläufer", "Desert nomad", "Мандрівник пустелі", "Странник пустыни"],
    "whitevisuals.choice.deepsea": ["Tiefseekapuze", "Deep-Sea Hood", "Глибоководний каптур", "Глубоководный капюшон"],
    "whitevisuals.choice.bearcap": ["Bärenmütze", "Bear Cap", "Ведмежа шапка", "Медвежья шапка"],
    "whitevisuals.choice.rustplate": ["Rostrüstung", "Rust Plate", "Іржавий шолом", "Ржавый шлем"],
    "whitevisuals.choice.capybara": ["Capybara-Freund", "Capybara Buddy", "Друг-капібара", "Друг-капибара"],
    "whitevisuals.choice.chicken": ["Hühnchen", "Chicken", "Курча", "Цыплёнок"],
    "whitevisuals.choice.frogking": ["Froschkönig", "Frog King", "Жаб’ячий король", "Лягушачий король"],
    "whitevisuals.choice.sheep": ["Schäfchen", "Little Sheep", "Ягнятко", "Барашек"],
    "whitevisuals.choice.pack_silver": ["Silberornament", "Silver Ornament", "Срібний орнамент", "Серебряный орнамент"],
    "whitevisuals.choice.pack_moon": ["Mondphase", "Moon Phase", "Фаза місяця", "Фаза луны"],
    "whitevisuals.choice.pack_bolt": ["Blitzschlag", "Lightning Strike", "Удар блискавки", "Удар молнии"],
    "whitevisuals.choice.pack_signal": ["Signalrot", "Signal Red", "Сигнальний червоний", "Сигнальный красный"],
    "whitevisuals.choice.pack_flame": ["Flammenkern", "Flame Core", "Вогняне ядро", "Огненное ядро"],
    "whitevisuals.choice.pack_jungle": ["Waldtarn", "Forest Camo", "Лісовий камуфляж", "Лесной камуфляж"],
    "whitevisuals.choice.crown": ["Königskrone", "Royal Crown", "Королівська корона", "Королевская корона"],
    "whitevisuals.choice.wizard": ["Zauberhut", "Wizard Hat", "Капелюх чарівника", "Шляпа волшебника"],
    "whitevisuals.choice.mushroom": ["Fliegenpilz", "Toadstool", "Мухомор", "Мухомор"],
    "whitevisuals.choice.headphones": ["Kopfhörer", "Headphones", "Навушники", "Наушники"],
    "whitevisuals.choice.cowboy": ["Cowboyhut", "Cowboy Hat", "Ковбойський капелюх", "Ковбойская шляпа"],
    "whitevisuals.choice.astronaut": ["Astronautenhelm", "Astronaut Helmet", "Шолом астронавта", "Шлем астронавта"],
    "whitevisuals.choice.pack_star": ["Sternenstaub", "Stardust", "Зоряний пил", "Звёздная пыль"],
    "whitevisuals.choice.pack_saturn": ["Saturn", "Saturn", "Сатурн", "Сатурн"],
    "whitevisuals.choice.pack_heart": ["Herzstück", "Heartfelt", "Від серця", "От сердца"],
    "whitevisuals.choice.pack_zigzag": ["Kontrast", "Contrast", "Контраст", "Контраст"],
    "whitevisuals.choice.mood_happy": ["Freude", "Joy", "Радість", "Радость"],
    "whitevisuals.choice.mood_angry": ["Wut", "Anger", "Гнів", "Гнев"],
    "whitevisuals.choice.mood_sad": ["Trauer", "Sadness", "Смуток", "Грусть"],
    "whitevisuals.choice.mood_love": ["Verliebt", "In Love", "Закоханість", "Влюблённость"],
    "whitevisuals.choice.mood_wow": ["Überraschung", "Surprise", "Подив", "Удивление"],
    "whitevisuals.choice.mood_cool": ["Cool", "Cool", "Крутий", "Крутой"],
    "whitevisuals.choice.orbit": ["Orbit", "Orbit", "Орбіта", "Орбита"],
    "whitevisuals.choice.raster": ["Kristall", "Crystal", "Кристал", "Кристалл"],
    "whitevisuals.choice.cape_blade": ["Klingenwacht", "Blade Guard", "Вартовий клинка", "Страж клинка"],
    "whitevisuals.choice.cape_night": ["Weiße Nacht", "White Night", "Біла ніч", "Белая ночь"],
    "whitevisuals.choice.cape_silver": ["Silbersterne", "Silver Stars", "Срібні зорі", "Серебряные звёзды"],
    "whitevisuals.choice.snow": ["Flocken", "Flakes", "Сніжинки", "Хлопья"],
    "whitevisuals.choice.cape_mono": ["Blutmond", "Blood moon", "Кривавий місяць", "Кровавая луна"],
    "whitevisuals.emote.floss": ["Floss", "Floss", "Флос", "Флосс"],
    "whitevisuals.emote.salute": ["Salutieren", "Salute", "Салют", "Салют"],
    "whitevisuals.emote.shuffle": ["Shuffle", "Shuffle", "Шафл", "Шаффл"],
    "whitevisuals.emote.headbang": ["Headbang", "Headbang", "Хедбенг", "Хедбэнг"],
    "whitevisuals.emote.zombie": ["Zombie", "Zombie", "Зомбі", "Зомби"],
    "whitevisuals.emote.airguitar": ["Luftgitarre", "Air guitar", "Повітряна гітара", "Воздушная гитара"],
    "whitevisuals.emote.bow": ["Verbeugen", "Bow", "Уклін", "Поклон"],
    "whitevisuals.emote.dab": ["Dab", "Dab", "Деб", "Дэб"],
    "whitevisuals.emote.wave": ["Winkewelle", "Big Wave", "Велика хвиля", "Большая волна"],
    "whitevisuals.emote.robot": ["Roboter", "Robot", "Робот", "Робот"],
    "whitevisuals.emote.spin": ["Kreisel", "Spin Top", "Дзиґа", "Юла"],
    "whitevisuals.emote.flex": ["Muskelshow", "Flex", "Силач", "Силач"],
    "whitevisuals.emote.clap": ["Applaus", "Applause", "Оплески", "Аплодисменты"],
    "whitevisuals.emote.disco": ["Discofieber", "Disco Fever", "Диско-лихоманка", "Диско-лихорадка"],
    "whitevisuals.emote.jacks": ["Hampelmann", "Jumping Jacks", "Стрибки «зірочка»", "Прыжки «звёздочка»"],
    "whitevisuals.emote.kicks": ["Kick-Tanz", "Kick Dance", "Танець із махами", "Танец с махами"],
    "whitevisuals.emote.mood_happy": ["Freude", "Joy", "Радість", "Радость"],
    "whitevisuals.emote.mood_angry": ["Wut", "Anger", "Гнів", "Гнев"],
    "whitevisuals.emote.mood_sad": ["Trauer", "Sadness", "Смуток", "Грусть"],
    "whitevisuals.emote.mood_love": ["Verliebt", "In Love", "Закоханість", "Влюблённость"],
    "whitevisuals.emote.mood_wow": ["Überraschung", "Surprise", "Подив", "Удивление"],
    "whitevisuals.emote.mood_cool": ["Cool", "Cool", "Крутий", "Крутой"],
})

# Inventar-Design, Hotbar-Stile, Autosprint
T.update({
    "whitevisuals.choice.dark": ["Dunkel", "Dark", "Темний", "Тёмный"],
    "whitevisuals.choice.light": ["Hell", "Light", "Світлий", "Светлый"],
    "whitevisuals.choice.minimal": ["Minimal", "Minimal", "Мінімал", "Минимал"],
    "whitevisuals.choice.neon": ["Neon", "Neon", "Неон", "Неон"],
    "whitevisuals.choice.pill": ["Kapsel", "Pill", "Капсула", "Капсула"],
    "whitevisuals.choice.slots": ["Felder", "Slots", "Комірки", "Ячейки"],
    "whitevisuals.choice.solid": ["Deckend", "Solid", "Суцільний", "Сплошной"],
    "whitevisuals.module.invstyle": ["Inventar-Design", "Inventory style", "Стиль інвентаря", "Стиль инвентаря"],
    "whitevisuals.desc.invstyle": ["Eigenes Aussehen für Inventar, Truhen und Shulker", "Own look for inventory, chests and shulkers", "Свій вигляд інвентаря, скринь і шалкерів", "Свой вид инвентаря, сундуков и шалкеров"],
})

# Skin, Hauptmenü
T.update({
    "whitevisuals.menu.hint": ["Module: rechte Umschalttaste", "Modules: Right Shift", "Модулі: правий Shift", "Модули: правый Shift"],
    "whitevisuals.option.model": ["Modell", "Model", "Модель", "Модель"],
    "whitevisuals.choice.classic": ["Klassisch", "Classic", "Класичний", "Классический"],
    "whitevisuals.choice.slim": ["Schmal", "Slim", "Тонкий", "Тонкий"],
    "whitevisuals.skin.title": ["Skin", "Skin", "Скін", "Скин"],
    "whitevisuals.skin.choose": ["PNG wählen …", "Choose PNG …", "Обрати PNG …", "Выбрать PNG …"],
    "whitevisuals.skin.model": ["Modell", "Model", "Модель", "Модель"],
    "whitevisuals.skin.classic": ["Klassisch", "Classic", "Класичний", "Классический"],
    "whitevisuals.skin.slim": ["Schmal", "Slim", "Тонкий", "Тонкий"],
    "whitevisuals.skin.reset": ["Zurücksetzen", "Reset", "Скинути", "Сбросить"],
    "whitevisuals.skin.active": ["Eigener Skin aktiv", "Custom skin active", "Свій скін увімкнено", "Свой скин включён"],
    "whitevisuals.skin.none": ["Konto-Skin wird verwendet", "Using your account skin", "Використовується скін акаунта", "Используется скин аккаунта"],
    "whitevisuals.skin.only": ["Nach dem Übernehmen sehen ihn alle Spieler.", "Once applied, every player sees it.", "Після застосування його бачать усі гравці.", "После применения его видят все игроки."],
    "whitevisuals.skin.everyone": ["Für alle übernehmen (Minecraft-Konto)", "Apply for everyone (Minecraft account)", "Застосувати для всіх (акаунт Minecraft)", "Применить для всех (аккаунт Minecraft)"],
    "whitevisuals.skin.uploading": ["Wird übernommen …", "Applying …", "Застосовується …", "Применяется …"],
    "whitevisuals.skin.uploaded": ["Übernommen: alle sehen jetzt deinen Skin.", "Applied: everyone now sees your skin.", "Застосовано: тепер усі бачать твій скін.", "Готово: теперь все видят твой скин."],
    "whitevisuals.skin.failed": ["Übernehmen fehlgeschlagen. Später noch einmal.", "Could not apply. Try again later.", "Не вдалося застосувати. Спробуй пізніше.", "Не удалось применить. Попробуй позже."],
    "whitevisuals.skin.offline": ["Nur mit Microsoft-Konto möglich.", "Only possible with a Microsoft account.", "Можливо лише з акаунтом Microsoft.", "Возможно только с аккаунтом Microsoft."],
    "whitevisuals.skin.offlinehint": ["Offline-Konto: sichtbar für dich und Aetheris-Freunde.", "Offline account: visible to you and Aetheris friends.", "Офлайн-акаунт: бачиш ти й друзі в Aetheris.", "Офлайн-аккаунт: видишь ты и друзья в Aetheris."],
    "whitevisuals.skin.esc": ["Esc: zurück", "Esc: back", "Esc: назад", "Esc: назад"],
    "whitevisuals.skin.size": ["Der Skin muss 64×64 Pixel groß sein", "The skin must be 64×64 pixels", "Скін має бути 64×64 пікселі", "Скин должен быть 64×64 пикселя"],
    "whitevisuals.skin.broken": ["Datei ist kein lesbares PNG", "File is not a readable PNG", "Файл не є коректним PNG", "Файл не является корректным PNG"],
})

# Neue Effekt-Stile, Breadcrumbs-Dauer
T.update({
    "whitevisuals.choice.bolt": ["Blitz", "Bolt", "Блискавка", "Молния"],
    "whitevisuals.choice.brackets": ["Klammern", "Brackets", "Дужки", "Скобки"],
    "whitevisuals.choice.bubbles": ["Blasen", "Bubbles", "Бульбашки", "Пузыри"],
    "whitevisuals.choice.comic": ["Comic", "Comic", "Комікс", "Комикс"],
    "whitevisuals.choice.dissolve": ["Auflösen", "Dissolve", "Розпад", "Распад"],
    "whitevisuals.choice.dust": ["Staub", "Dust", "Пил", "Пыль"],
    "whitevisuals.choice.embers": ["Glut", "Embers", "Жар", "Угли"],
    "whitevisuals.choice.fireflies": ["Glühwürmchen", "Fireflies", "Світлячки", "Светлячки"],
    "whitevisuals.choice.flame": ["Flammen", "Flame", "Полум'я", "Пламя"],
    "whitevisuals.choice.flare": ["Lichtreflex", "Flare", "Відблиск", "Блик"],
    "whitevisuals.choice.flower": ["Blüte", "Flower", "Квітка", "Цветок"],
    "whitevisuals.choice.fountain": ["Fontäne", "Fountain", "Фонтан", "Фонтан"],
    "whitevisuals.choice.grid": ["Raster", "Grid", "Сітка", "Сетка"],
    "whitevisuals.choice.hearts": ["Herzen", "Hearts", "Серця", "Сердца"],
    "whitevisuals.choice.helix": ["Helix", "Helix", "Спіраль", "Спираль"],
    "whitevisuals.choice.hoops": ["Reifen", "Hoops", "Обручі", "Обручи"],
    "whitevisuals.choice.leaves": ["Blätter", "Leaves", "Листя", "Листья"],
    "whitevisuals.choice.lightning": ["Blitzschlag", "Lightning", "Удар блискавки", "Удар молнии"],
    "whitevisuals.choice.loops": ["Ringe", "Loops", "Кільця", "Кольца"],
    "whitevisuals.choice.nova": ["Nova", "Nova", "Нова", "Нова"],
    "whitevisuals.choice.petals": ["Blüten", "Petals", "Пелюстки", "Лепестки"],
    "whitevisuals.choice.rainbow": ["Regenbogen", "Rainbow", "Веселка", "Радуга"],
    "whitevisuals.choice.risingrings": ["Aufsteigende Ringe", "Rising rings", "Кільця вгору", "Кольца вверх"],
    "whitevisuals.choice.soul": ["Seele", "Soul", "Душа", "Душа"],
    "whitevisuals.choice.sparkles": ["Funkeln", "Sparkles", "Мерехтіння", "Искорки"],
    "whitevisuals.choice.spiral": ["Spirale", "Spiral", "Спіраль", "Спираль"],
    "whitevisuals.choice.streaks": ["Funkenstriche", "Streaks", "Іскри-риски", "Искры-штрихи"],
    "whitevisuals.choice.triangles": ["Dreiecke", "Triangles", "Трикутники", "Треугольники"],
    "whitevisuals.choice.vortex": ["Wirbel", "Vortex", "Вихор", "Вихрь"],
    "whitevisuals.choice.wavy": ["Wellig", "Wavy", "Хвилястий", "Волнистый"],
    "whitevisuals.option.lifetime": ["Verblassen nach (s)", "Fades after (s)", "Зникає через (с)", "Исчезает через (с)"],
})

# Neue Module: Namensschilder, Lebensbalken, Block-Effekt, Haustier, No Overlay, Time Changer, Nebel-Distanz
T.update({
    "whitevisuals.module.nametags": ["Namensschilder", "Custom NameTags", "Таблички імен", "Таблички имён"],
    "whitevisuals.desc.nametags": ["Leben, Rüstung, Ping und Totem hinter dem Namen anderer Spieler", "Health, armour, ping and totem after other players' names", "Здоров'я, броня, пінг і тотем після імені гравців", "Здоровье, броня, пинг и тотем после имени игроков"],
    "whitevisuals.module.blockfx": ["Block-Effekt", "Block break / place", "Ефект блоків", "Эффект блоков"],
    "whitevisuals.desc.blockfx": ["Dezente Funken und Kanten beim Abbauen und Setzen", "Subtle sparks and edges when breaking and placing", "Іскри й контури при ламанні та встановленні", "Искры и контуры при ломании и установке"],
    "whitevisuals.module.nohurtcam": ["No Hurt Cam", "No hurt cam", "Без трясіння", "Без тряски"],
    "whitevisuals.desc.nohurtcam": ["Kamerawackeln bei Schaden aus oder schwächer", "Turn camera shake on damage off or down", "Вимкнути або зменшити трясіння від шкоди", "Выключить или ослабить тряску от урона"],
    "whitevisuals.module.equipsmooth": ["Equip-Glättung", "Equip smoothing", "Плавна зміна", "Плавная смена"],
    "whitevisuals.desc.equipsmooth": ["Sanfteres Hoch- und Runterfahren der Hand beim Wechseln", "Softer hand movement when switching items", "М'якший рух руки при зміні предмета", "Мягче движение руки при смене предмета"],
    "whitevisuals.module.nooverlay": ["No Overlay", "No overlay", "Без накладок", "Без наложений"],
    "whitevisuals.desc.nooverlay": ["Kürbis, Fernrohr, Portal, Übelkeit, Pulverschnee ausblenden", "Hide pumpkin, spyglass, portal, nausea, powder snow", "Прибрати гарбуз, підзорну трубу, портал, нудоту", "Убрать тыкву, подзорную трубу, портал, тошноту"],
    "whitevisuals.module.timechanger": ["Time Changer", "Time changer", "Зміна часу", "Смена времени"],
    "whitevisuals.desc.timechanger": ["Feste Tageszeit, nur bei dir", "Fixed time of day, only for you", "Фіксований час доби, лише в тебе", "Фиксированное время суток, только у тебя"],
    "whitevisuals.module.fogdistance": ["Nebel-Distanz", "Fog distance", "Відстань туману", "Дистанция тумана"],
    "whitevisuals.desc.fogdistance": ["Nebel-Anfang und -Ende getrennt einstellen", "Set fog start and end separately", "Окремо початок і кінець туману", "Отдельно начало и конец тумана"],
    "whitevisuals.module.vanillaplus": ["Vanilla Plus", "Vanilla Plus", "Vanilla Plus", "Vanilla Plus"],
    "whitevisuals.desc.vanillaplus": ["Ohne Shaderpack schöner: weicher Film-Look, Dunst zum Horizont, feiner Staub im Licht und nachts Glühwürmchen. Mit Shaderpack ohne Wirkung.", "Better looks without a shader pack: soft film look, haze towards the horizon, fine dust in the light and fireflies at night. No effect with a shader pack.", "Краще без шейдерпака: м’який кіно-вигляд, серпанок до горизонту, пил у світлі й світлячки вночі. З шейдерпаком не діє.", "Лучше без шейдерпака: мягкий кино-вид, дымка к горизонту, пыль в свете и светлячки ночью. С шейдерпаком не действует."],
    "whitevisuals.option.haze": ["Dunst in der Ferne", "Distant haze", "Серпанок удалині", "Дымка вдали"],
    "whitevisuals.option.island": ["Auch in der Island-Leiste", "Also in the island bar", "Також у панелі Island", "Также в панели Island"],
    "whitevisuals.option.sway": ["Trägheit beim Umsehen", "Sway when looking around", "Інерція під час огляду", "Инерция при осмотре"],
    "whitevisuals.option.bob": ["Wippen beim Gehen", "Bob while walking", "Похитування під час ходьби", "Покачивание при ходьбе"],
    "whitevisuals.option.motion": ["Bewegung", "Motion", "Рух", "Движение"],
    "whitevisuals.choice.still": ["Steht und schaut dich an", "Stands and faces you", "Стоїть і дивиться на тебе", "Стоит и смотрит на тебя"],
    "whitevisuals.choice.turn": ["Dreht sich", "Turns around", "Обертається", "Вращается"],
    "whitevisuals.choice.walk": ["Läuft im Kreis", "Walks in a circle", "Ходить по колу", "Ходит по кругу"],
    "whitevisuals.module.dummy": ["Übungs-Puppe", "Test dummy", "Тренувальний манекен", "Тренировочный манекен"],
    "whitevisuals.desc.dummy": ["Eine Kopie deines Skins vor dir, nur bei dir: Umriss, Aura, Leuchten, Target HUD und Kill-Effekte gefahrlos testen. Schläge gehen nie an den Server.", "A copy of your skin in front of you, only for you: test outline, aura, glow, target HUD and kill effects safely. Hits are never sent to the server.", "Копія твого скіна перед тобою, лише для тебе: безпечно тестуй контур, ауру, сяйво, Target HUD і ефекти вбивства. Удари не йдуть на сервер.", "Копия твоего скина перед тобой, только для тебя: безопасно тестируй контур, ауру, свечение, Target HUD и эффекты убийства. Удары не уходят на сервер."],
    "whitevisuals.choice.headset_studio": ["Headset Studio", "Studio headset", "Студійна гарнітура", "Студийная гарнитура"],
    "whitevisuals.choice.headset_neon": ["Headset Neon", "Neon headset", "Неонова гарнітура", "Неоновая гарнитура"],
    "whitevisuals.choice.headset_gamer": ["Gaming-Headset mit Mikro", "Gaming headset with mic", "Ігрова гарнітура з мікрофоном", "Игровая гарнитура с микрофоном"],
    "whitevisuals.choice.headset_aurora": ["Headset Aurora", "Aurora headset", "Гарнітура Аврора", "Гарнитура Аврора"],
    "whitevisuals.choice.headset_mono": ["Headset Mono (Schwarz-Weiß)", "Mono headset (black and white)", "Гарнітура Моно (чорно-біла)", "Гарнитура Моно (чёрно-белая)"],
    "whitevisuals.pause.online": ["online", "online", "онлайн", "онлайн"],
    "whitevisuals.option.firstperson": ["In Ego-Ansicht zeigen", "Show in first person", "Показувати від першої особи", "Показывать от первого лица"],
    "whitevisuals.option.health": ["Leben", "Health", "Здоров'я", "Здоровье"],
    "whitevisuals.option.armor": ["Rüstung", "Armour", "Броня", "Броня"],
    "whitevisuals.option.ping": ["Ping", "Ping", "Пінг", "Пинг"],
    "whitevisuals.option.totem": ["Totem in der Hand", "Totem in hand", "Тотем у руці", "Тотем в руке"],
    "whitevisuals.option.extra": ["Totem, Pops, Tränke", "Totem, pops, potions", "Тотем, попи, зілля", "Тотем, попы, зелья"],
    "whitevisuals.option.armorsplit": ["Geteilt (animiert)", "Split (animated)", "Розділений (анімовано)", "Разделённый (с анимацией)"],
    "whitevisuals.option.split": ["Buffs und Debuffs trennen", "Split buffs and debuffs", "Розділити бафи й дебафи", "Разделить баффы и дебаффы"],
    "whitevisuals.option.value": ["Anzeige", "Show as", "Показ", "Показ"],
    "whitevisuals.option.below": ["Warnung unter (%)", "Warn below (%)", "Попередження нижче (%)", "Предупреждение ниже (%)"],
    "whitevisuals.option.cps": ["CPS anzeigen", "Show CPS", "Показати CPS", "Показать CPS"],
    "whitevisuals.option.heal": ["Heilung anzeigen", "Show healing", "Показати лікування", "Показать лечение"],
    "whitevisuals.option.healcolor": ["Farbe Heilung", "Healing colour", "Колір лікування", "Цвет лечения"],
    "whitevisuals.option.show": ["Zeigen bei", "Show on", "Показувати", "Показывать"],
    "whitevisuals.option.flash": ["Bildschirm leuchtet", "Screen flash", "Спалах екрана", "Вспышка экрана"],
    "whitevisuals.option.flashcolor": ["Farbe Leuchten", "Flash colour", "Колір спалаху", "Цвет вспышки"],
    "whitevisuals.option.break": ["Abbauen", "Break", "Ламання", "Ломание"],
    "whitevisuals.option.place": ["Setzen", "Place", "Встановлення", "Установка"],
    "whitevisuals.option.type": ["Tier", "Pet", "Тварина", "Животное"],
    "whitevisuals.option.spot": ["Platz", "Spot", "Місце", "Место"],
    "whitevisuals.option.position": ["Position", "Position", "Позиція", "Позиция"],
    "whitevisuals.option.spyglass": ["Fernrohr", "Spyglass", "Підзорна труба", "Подзорная труба"],
    "whitevisuals.option.portal": ["Netherportal", "Nether portal", "Портал", "Портал"],
    "whitevisuals.option.nausea": ["Übelkeit", "Nausea", "Нудота", "Тошнота"],
    "whitevisuals.option.powdersnow": ["Pulverschnee", "Powder snow", "Сипкий сніг", "Рыхлый снег"],
    "whitevisuals.option.start": ["Anfang (% vom Ende)", "Start (% of end)", "Початок (% від кінця)", "Начало (% от конца)"],
    "whitevisuals.option.end": ["Ende (% Sichtweite)", "End (% of view)", "Кінець (% огляду)", "Конец (% обзора)"],
    "whitevisuals.option.info": ["Distanz und Flugzeit", "Distance and flight time", "Відстань і час польоту", "Дистанция и время полёта"],
    "whitevisuals.option.cinematic": ["Filmkamera beim Zoom", "Cinematic camera while zooming", "Кінокамера при зумі", "Кинокамера при зуме"],
    "whitevisuals.choice.percent": ["Prozent", "Percent", "Відсотки", "Проценты"],
    "whitevisuals.choice.number": ["Zahl", "Number", "Число", "Число"],
    "whitevisuals.choice.fox": ["Fuchs", "Fox", "Лис", "Лиса"],
    "whitevisuals.choice.slime": ["Schleim", "Slime", "Слиз", "Слизень"],
    "whitevisuals.choice.spirit": ["Geist", "Spirit", "Дух", "Дух"],
    "whitevisuals.choice.bee": ["Biene", "Bee", "Бджола", "Пчела"],
    "whitevisuals.choice.shoulder": ["Schulter", "Shoulder", "Плече", "Плечо"],
    "whitevisuals.choice.float": ["Schwebend", "Floating", "Ширяє", "Парит"],
    "whitevisuals.choice.catears": ["Katzenohren", "Cat ears", "Котячі вушка", "Кошачьи ушки"],
    "whitevisuals.choice.foxears": ["Kitsune", "Kitsune", "Кіцуне", "Кицунэ"],
    "whitevisuals.choice.bandana": ["Schattenband", "Shadow headband", "Пов’язка тіні", "Повязка тени"],
    "whitevisuals.choice.behind": ["Hinter dir", "Behind", "Позаду", "Сзади"],
    "whitevisuals.choice.feet": ["Füße", "Feet", "Ноги", "Ноги"],
    "whitevisuals.choice.hands": ["Hände", "Hands", "Руки", "Руки"],
    "whitevisuals.choice.noon": ["Mittag", "Noon", "Полудень", "Полдень"],
    "whitevisuals.choice.midnight": ["Mitternacht", "Midnight", "Північ", "Полночь"],
    "whitevisuals.target.totem": ["Totem", "Totem", "Тотем", "Тотем"],
    "whitevisuals.target.nototem": ["Kein Totem", "No totem", "Без тотема", "Без тотема"],
})

# Online (Server)
T.update({
    "whitevisuals.module.online": ["Online", "Online", "Онлайн", "Онлайн"],
    "whitevisuals.desc.online": ["Aetheris-Server: Looks anderer, Freunde, Emotes, Wegpunkte (sendet Name und sichtbare Spieler)", "Aetheris server: others' looks, friends, emotes, waypoints (sends your name and visible players)", "Сервер Aetheris: образи, друзі, емоції, мітки", "Сервер Aetheris: образы, друзья, эмоции, метки"],
    "whitevisuals.option.cosmetics": ["Cosmetics anderer zeigen", "Show others' cosmetics", "Косметика інших", "Косметика других"],
    "whitevisuals.option.inventory": ["Inventar mit Freunden teilen", "Share inventory with friends", "Ділитися інвентарем", "Делиться инвентарём"],
    "whitevisuals.online.state.none": ["Kein Server eingerichtet", "No server configured", "Сервер не налаштовано", "Сервер не настроен"],
    "whitevisuals.online.state.off": ["Online aus", "Online off", "Онлайн вимкнено", "Онлайн выключен"],
    "whitevisuals.online.state.connecting": ["Verbinde …", "Connecting …", "З'єднання …", "Соединение …"],
    "whitevisuals.online.state.online": ["Online", "Online", "Онлайн", "Онлайн"],
    "whitevisuals.online.state.offline": ["Server nicht erreichbar", "Server unreachable", "Сервер недоступний", "Сервер недоступен"],
    "whitevisuals.online.state.unverified": ["Konto nicht prüfbar", "Account not verified", "Акаунт не перевірено", "Аккаунт не проверен"],
    "whitevisuals.online.offline": ["Server nicht erreichbar", "Server unreachable", "Сервер недоступний", "Сервер недоступен"],
    "whitevisuals.online.waypoint": ["%s hat einen Wegpunkt geteilt", "%s shared a waypoint", "%s поділився міткою", "%s поделился меткой"],
    "whitevisuals.online.request": ["Neue Freundschaftsanfrage", "New friend request", "Новий запит у друзі", "Новый запрос в друзья"],
    "whitevisuals.online.sent": ["Anfrage an %s gesendet", "Request sent to %s", "Запит надіслано %s", "Запрос отправлен %s"],
    "whitevisuals.online.shared": ["Wegpunkt geteilt", "Waypoint shared", "Міткою поділилися", "Метка отправлена"],
    "whitevisuals.online.linked": ["Konto verknüpft", "Account linked", "Акаунт прив'язано", "Аккаунт привязан"],
    "whitevisuals.online.code": ["Code von der Website", "Code from website", "Код із сайту", "Код с сайта"],
    "whitevisuals.online.link": ["Verknüpfen", "Link", "Прив'язати", "Привязать"],
    "whitevisuals.online.error.unknown_player": ["Spieler nutzt Aetheris noch nicht online", "Player has not used Aetheris online", "Гравець ще не був онлайн", "Игрок ещё не был онлайн"],
    "whitevisuals.online.error.self": ["Das bist du selbst", "That is you", "Це ти", "Это ты"],
    "whitevisuals.online.error.limit": ["Limit erreicht", "Limit reached", "Досягнуто ліміту", "Достигнут лимит"],
    "whitevisuals.online.error.code": ["Code ungültig oder abgelaufen", "Code invalid or expired", "Код недійсний", "Код недействителен"],
    "whitevisuals.online.error.rate_limited": ["Zu viele Anfragen, kurz warten", "Too many requests, wait a moment", "Забагато запитів", "Слишком много запросов"],
    "whitevisuals.online.error.inbox_full": ["Posteingang des Freundes ist voll", "Friend's inbox is full", "Скринька друга повна", "Ящик друга полон"],
    "whitevisuals.online.error.not_friends": ["Ihr seid noch keine Freunde", "You are not friends yet", "Ви ще не друзі", "Вы ещё не друзья"],
    "whitevisuals.online.error.skin": ["Skin abgelehnt (64×64 PNG)", "Skin rejected (64×64 PNG)", "Скін відхилено", "Скин отклонён"],
    "whitevisuals.online.error.no_request": ["Keine offene Anfrage", "No open request", "Немає запиту", "Нет запроса"],
    "whitevisuals.online.error.unauthorized": ["Anmeldung abgelaufen, verbinde neu", "Session expired, reconnecting", "Сесія минула", "Сессия истекла"],
    "whitevisuals.friends.incoming": ["möchte befreundet sein", "wants to be friends", "хоче дружити", "хочет дружить"],
    "whitevisuals.friends.outgoing": ["Anfrage offen", "request pending", "запит надіслано", "запрос отправлен"],
    "whitevisuals.friends.accept": ["Annehmen", "Accept", "Прийняти", "Принять"],
    "whitevisuals.friends.hint": ["Pin: deine Position teilen", "Pin: share your position", "Пін: поділитися позицією", "Пин: поделиться позицией"],
    "whitevisuals.friends.offlinehint": ["Online-Funktionen: Modul „Online“ einschalten", "Online features: enable the Online module", "Увімкни модуль «Онлайн»", "Включи модуль «Онлайн»"],
    "whitevisuals.friends.dimension": ["Wechsle in die Dimension des Wegpunkts", "Switch to the waypoint's dimension", "Перейди у вимір мітки", "Перейди в измерение метки"],
    "whitevisuals.friends.pointadded": ["Wegpunkt übernommen", "Waypoint added", "Мітку додано", "Метка добавлена"],
    "whitevisuals.friends.local": ["Nur lokal gespeichert", "Saved locally only", "Лише локально", "Только локально"],
    "whitevisuals.friends.noshare": ["Teilt sein Inventar nicht", "Does not share inventory", "Не ділиться інвентарем", "Не делится инвентарём"],
    "whitevisuals.friends.shared": ["Geteiltes Inventar", "Shared inventory", "Спільний інвентар", "Общий инвентарь"],
})

# Server-Schutz, Configs als Datei
T.update({
    "whitevisuals.module.serverguard": ["Server-Schutz", "Server guard", "Захист на сервері", "Защита на сервере"],
    "whitevisuals.desc.serverguard": ["Sperrt riskante Module auf strengen Servern. Maßgeblich sind immer die Regeln des Servers.", "Locks risky modules on strict servers. The server's rules always decide.", "Блокує ризиковані модулі на суворих серверах. Вирішують правила сервера.", "Блокирует рискованные модули на строгих серверах. Решают правила сервера."],
    "whitevisuals.choice.strict": ["Strenge Server", "Strict servers", "Суворі сервери", "Строгие серверы"],
    "whitevisuals.option.guardscope": ["Gilt für", "Applies to", "Діє для", "Действует для"],
    "whitevisuals.choice.everywhere": ["Alle Server", "All servers", "Усі сервери", "Все серверы"],
    "whitevisuals.option.presence": ["Server mit Freunden teilen", "Share server with friends", "Ділитися сервером", "Делиться сервером"],
    "whitevisuals.guard.title": ["Server-Schutz", "Server guard", "Захист", "Защита"],
    "whitevisuals.guard.locked": ["%s Module sind hier gesperrt", "%s modules are locked here", "Заблоковано модулів: %s", "Заблокировано модулей: %s"],
    "whitevisuals.guard.check": ["%s aktive Module: Serverregeln prüfen", "%s active modules: check server rules", "Перевір правила: %s", "Проверь правила: %s"],
    "whitevisuals.guard.here": ["Hier gesperrt.", "Locked here.", "Тут заблоковано.", "Здесь заблокировано."],
    "whitevisuals.guard.reason.info": ["Achtung: zeigt Zusatzinfos. Auf manchen Servern verboten.", "Warning: shows extra information. Banned on some servers.", "Увага: показує додаткові дані. Заборонено на деяких серверах.", "Внимание: показывает доп. информацию. Запрещено на некоторых серверах."],
    "whitevisuals.guard.reason.aim": ["Achtung: Zielhilfe. Auf vielen Servern verboten.", "Warning: aiming aid. Banned on many servers.", "Увага: допомога прицілювання. Часто заборонено.", "Внимание: помощь прицеливания. Часто запрещено."],
    "whitevisuals.guard.reason.camera": ["Achtung: verändert die Sicht. Auf manchen Servern verboten.", "Warning: changes the camera. Banned on some servers.", "Увага: змінює камеру. Заборонено на деяких серверах.", "Внимание: меняет камеру. Запрещено на некоторых серверах."],
    "whitevisuals.guard.reason.sight": ["Achtung: bessere Sicht. Auf manchen Servern verboten.", "Warning: improves sight. Banned on some servers.", "Увага: покращує видимість. Заборонено на деяких серверах.", "Внимание: улучшает видимость. Запрещено на некоторых серверах."],
    "whitevisuals.guard.reason.highlight": ["Achtung: hebt Spieler hervor (nur sichtbare). Auf manchen Servern verboten.", "Warning: highlights visible players. Banned on some servers.", "Увага: виділяє гравців. Заборонено на деяких серверах.", "Внимание: выделяет игроков. Запрещено на некоторых серверах."],
    "whitevisuals.guard.reason.automation": ["Achtung: automatische Aktion. Auf manchen Servern verboten.", "Warning: automated action. Banned on some servers.", "Увага: автоматична дія. Заборонено на деяких серверах.", "Внимание: автоматическое действие. Запрещено на некоторых серверах."],
    "whitevisuals.guard.shaderpack": ["Ohne Wirkung, solange ein Shaderpack läuft.", "No effect while a shader pack is active.", "Не діє з шейдерпаком.", "Не действует с шейдерпаком."],
    "whitevisuals.config.importfile": ["Aus Datei", "From file", "З файлу", "Из файла"],
    "whitevisuals.config.file": ["Datei", "File", "Файл", "Файл"],
    "whitevisuals.config.saved": ["Datei gespeichert", "File saved", "Файл збережено", "Файл сохранён"],
})

# v0.1.8: Freundes-Wegpunkte, Block-Rahmen, Hold My Items, Breadcrumbs, Block-Animationen, Auren, Chest View, Gegenstände
T.update({
    "whitevisuals.option.labels": ["Name und Entfernung", "Name and distance", "Назва й відстань", "Название и расстояние"],
    "whitevisuals.option.friends": ["Wegpunkte von Freunden", "Friends' waypoints", "Мітки друзів", "Метки друзей"],
    "whitevisuals.option.friendcolor": ["Farbe für Freunde", "Friends' colour", "Колір друзів", "Цвет друзей"],
    "whitevisuals.waypoint.shared": ["An die Gruppe gesendet", "Sent to the group", "Надіслано групі", "Отправлено группе"],
    "whitevisuals.desc.waypoints": ["Mausrad-Klick setzt einen Wegpunkt; in der Liste (Teilen-Symbol) an Freunde senden. Wegpunkte von Freunden erscheinen in ihrer Farbe mit Name und Entfernung.", "Middle-click sets a waypoint; share it with friends from the list (share icon). Friends' waypoints show in their colour with name and distance.", "Клік коліщатком ставить мітку; поділитися з друзями — у списку (значок). Мітки друзів видно їхнім кольором з назвою й відстанню.", "Клик колёсиком ставит метку; поделиться с друзьями — в списке (значок). Метки друзей видны их цветом с названием и расстоянием."],
    "whitevisuals.option.chat": ["Auch im Chat", "Also in chat", "Також у чаті", "Также в чате"],
    "whitevisuals.desc.nameprotect": ["Ersetzt deinen Namen durch „You“ (zum Streamen): im Chat und in der Island-Leiste nur, wenn eingeschaltet. Sonst bleiben Nachrichten unverändert.", "Replaces your name with “You” (for streaming): in chat and in the island bar only when switched on. Otherwise messages stay untouched.", "Замінює твоє ім’я на «You» (для стрімів): у чаті й панелі Island лише якщо ввімкнено. Інакше повідомлення не змінюються.", "Заменяет твоё имя на «You» (для стримов): в чате и панели Island только если включено. Иначе сообщения не меняются."],
    "whitevisuals.module.blockoutline": ["Block-Rahmen", "Block outline", "Рамка блока", "Рамка блока"],
    "whitevisuals.desc.blockoutline": ["Feiner farbiger Rahmen um den anvisierten Block statt des schwarzen; folgt der Form (Treppen, Stufen).", "Fine coloured outline around the targeted block instead of the black one; follows its shape (stairs, slabs).", "Тонка кольорова рамка навколо блока в прицілі замість чорної; повторює форму.", "Тонкая цветная рамка вокруг блока в прицеле вместо чёрной; повторяет форму."],
    "whitevisuals.module.holdmyitems": ["Hold My Items", "Hold My Items", "Hold My Items", "Hold My Items"],
    "whitevisuals.desc.holdmyitems": ["Realistische Hand- und Gegenstands-Animationen der Mod Hold My Items (von sapling, eigenständig, von Modrinth). Der Launcher lädt sie dazu; dieses Modul (oder Echte Hände) schaltet sie im Spiel sofort an und aus.", "Realistic hand and item animations from the mod Hold My Items (by sapling, standalone, from Modrinth). The launcher adds it; this module (or Real hands) turns it on and off in game instantly.", "Реалістичні анімації руки й предметів з мода Hold My Items (від sapling, окремий, з Modrinth). Лаунчер додає його; цей модуль (або «Справжні руки») вмикає й вимикає його в грі одразу.", "Реалистичные анимации руки и предметов из мода Hold My Items (от sapling, отдельный, с Modrinth). Лаунчер добавляет его; этот модуль (или «Настоящие руки») включает и выключает его в игре сразу."],
    "whitevisuals.option.breakstyle": ["Abbauen", "Breaking", "Ламання", "Ломание"],
    "whitevisuals.option.placestyle": ["Setzen", "Placing", "Встановлення", "Установка"],
    "whitevisuals.choice.edges": ["Kanten", "Edges", "Ребра", "Рёбра"],
    "whitevisuals.choice.rings": ["Ringe", "Rings", "Кільця", "Кольца"],
    "whitevisuals.choice.aetheris": ["Aetheris-Stern", "Aetheris star", "Зірка Aetheris", "Звезда Aetheris"],
    "whitevisuals.choice.starcrown": ["Sternenkrone", "Star crown", "Зоряна корона", "Звёздная корона"],
    "whitevisuals.choice.comets": ["Kometen", "Comets", "Комети", "Кометы"],
    "whitevisuals.choice.constellation": ["Sternbild", "Constellation", "Сузір'я", "Созвездие"],
    "whitevisuals.choice.fall": ["Fällt ein", "Drops in", "Падає", "Падает"],
    "whitevisuals.choice.ripple": ["Wellen am Boden", "Ground ripple", "Хвилі на землі", "Волны по земле"],
    "whitevisuals.choice.flash": ["Aufleuchten", "Flash", "Спалах", "Вспышка"],
    "whitevisuals.choice.scan": ["Scan", "Scan", "Сканування", "Сканирование"],
    "whitevisuals.choice.arrows": ["Pfeile", "Arrows", "Стрілки", "Стрелки"],
    "whitevisuals.choice.dashes": ["Striche", "Dashes", "Штрихи", "Штрихи"],
    "whitevisuals.choice.footsteps": ["Fußspuren", "Footsteps", "Сліди", "Следы"],
    "whitevisuals.choice.runes": ["Runenkreis", "Rune circle", "Коло рун", "Круг рун"],
    "whitevisuals.module.chestview": ["Chest View", "Chest view", "Вигляд скрині", "Вид сундука"],
    "whitevisuals.desc.chestview": ["Truhen, Fässer und Shulker-Kisten ohne abgedunkelte Welt: die Kamera fährt in die Seitenansicht, das Fenster schwebt neben der Truhe, eigener Look, die geöffnete Truhe leuchtet.", "Chests, barrels and shulker boxes without a darkened world: the camera glides to a side view, the window floats next to the chest, own look, the open chest glows.", "Скрині, бочки й шалкери без затемнення світу: камера від'їжджає вбік, вікно ширяє біля скрині, власний вигляд, відкрита скриня світиться.", "Сундуки, бочки и шалкеры без затемнения мира: камера отъезжает в сторону, окно парит рядом с сундуком, свой вид, открытый сундук светится."],
    "whitevisuals.option.side": ["Seite", "Side", "Сторона", "Сторона"],
    "whitevisuals.option.sideview": ["Kamera zur Seite (Fahrt)", "Camera glides to the side", "Камера від'їжджає вбік", "Камера отъезжает в сторону"],
    "whitevisuals.option.highlight": ["Truhe leuchtet", "Chest glows", "Скриня світиться", "Сундук светится"],
    "whitevisuals.choice.frost": ["Milchglas", "Frosted", "Матове скло", "Матовое стекло"],
    "whitevisuals.choice.smoke": ["Rauchglas", "Smoked", "Димчасте скло", "Дымчатое стекло"],
    "whitevisuals.choice.left": ["Links", "Left", "Ліворуч", "Слева"],
    "whitevisuals.choice.center": ["Mitte", "Centre", "По центру", "По центру"],
    "whitevisuals.choice.right": ["Rechts", "Right", "Праворуч", "Справа"],
    "whitevisuals.choice.item_lantern": ["Laterne", "Lantern", "Ліхтар", "Фонарь"],
    "whitevisuals.choice.item_staff": ["Kristallstab", "Crystal staff", "Кришталевий посох", "Хрустальный посох"],
    "whitevisuals.choice.item_katana": ["Katana", "Katana", "Катана", "Катана"],
    "whitevisuals.choice.item_torch": ["Fackel", "Torch", "Смолоскип", "Факел"],
    "whitevisuals.choice.item_rose": ["Rose", "Rose", "Троянда", "Роза"],
    "whitevisuals.choice.item_wand": ["Sternenstab", "Star wand", "Зоряна паличка", "Звёздная палочка"],
    "whitevisuals.choice.item_scythe": ["Sense", "Scythe", "Коса", "Коса"],
    "whitevisuals.choice.item_spear": ["Speer", "Spear", "Спис", "Копьё"],
    "whitevisuals.choice.item_orb": ["Kristallkugel", "Crystal orb", "Кришталева сфера", "Хрустальная сфера"],
    "whitevisuals.choice.item_blossom": ["Kirschblütenzweig", "Blossom branch", "Гілка сакури", "Ветка сакуры"],
})

# v0.1.9: Gruppen, Freunde-Leuchten, Mob-Cosmetics, Schwerter, Flügel, Einfärbung, Block-Rahmen-Stile, Orbit-Kristalle, Icons, Thema
T.update({
    "whitevisuals.module.group": ["Gruppe", "Group", "Група", "Группа"],
    "whitevisuals.desc.group": ["Gruppe aus Freunden: Chat (Nachricht mit # beginnen) und Sprache (Taste halten). Sprache und Chat laufen nur über den Aetheris-Server an die Gruppe und werden nicht gespeichert.", "Group of friends: chat (start a message with #) and voice (hold the key). Voice and chat only pass through the Aetheris server to the group and are not stored.", "Група друзів: чат (повідомлення з #) і голос (утримуй клавішу). Голос і чат лише проходять через сервер Aetheris до групи й не зберігаються.", "Группа друзей: чат (сообщение с #) и голос (удерживай клавишу). Голос и чат только проходят через сервер Aetheris к группе и не сохраняются."],
    "whitevisuals.option.talk": ["Sprechen (halten)", "Talk (hold)", "Говорити (утримувати)", "Говорить (удерживать)"],
    "whitevisuals.option.mic": ["Mikrofon", "Microphone", "Мікрофон", "Микрофон"],
    "whitevisuals.option.friendlooks": ["Looks von Freunden und Gruppe", "Friends' and group looks", "Вигляд друзів і групи", "Вид друзей и группы"],
    "whitevisuals.group.title": ["Gruppe", "Group", "Група", "Группа"],
    "whitevisuals.group.name": ["Name der Gruppe", "Group name", "Назва групи", "Название группы"],
    "whitevisuals.group.invites": ["Einladungen", "Invites", "Запрошення", "Приглашения"],
    "whitevisuals.group.noinvites": ["Keine. Erstelle eine Gruppe und lade Freunde ein.", "None. Create a group and invite friends.", "Немає. Створи групу й запроси друзів.", "Нет. Создай группу и пригласи друзей."],
    "whitevisuals.group.join": ["Beitreten", "Join", "Приєднатися", "Вступить"],
    "whitevisuals.group.invite": ["Einladen", "Invite", "Запросити", "Пригласить"],
    "whitevisuals.group.invited": ["Einladung in die Gruppe %s", "Invite to group %s", "Запрошення до групи %s", "Приглашение в группу %s"],
    "whitevisuals.group.sent": ["Einladung gesendet", "Invite sent", "Запрошення надіслано", "Приглашение отправлено"],
    "whitevisuals.group.message": ["Nachricht an die Gruppe", "Message to the group", "Повідомлення групі", "Сообщение группе"],
    "whitevisuals.group.send": ["Senden", "Send", "Надіслати", "Отправить"],
    "whitevisuals.group.sharepos": ["Position teilen", "Share position", "Поділитися місцем", "Поделиться местом"],
    "whitevisuals.group.leave": ["Verlassen", "Leave", "Вийти", "Выйти"],
    "whitevisuals.group.talkhint": ["Sprechen: %s halten  ·  Chat: # vor der Nachricht", "Talk: hold %s  ·  Chat: start with #", "Говорити: утримуй %s  ·  Чат: # на початку", "Говорить: удерживай %s  ·  Чат: # в начале"],
    "whitevisuals.group.moduleoff": ["Modul „Gruppe“ einschalten für Sprache und Chat", "Turn on the Group module for voice and chat", "Увімкни модуль «Група» для голосу й чату", "Включи модуль «Группа» для голоса и чата"],
    "whitevisuals.group.nomic": ["Kein Mikrofon gefunden oder gesperrt", "No microphone found or access blocked", "Мікрофон не знайдено або заблоковано", "Микрофон не найден или заблокирован"],
    "whitevisuals.online.error.no_group": ["Du bist in keiner Gruppe", "You are not in a group", "Ти не в групі", "Ты не в группе"],
    "whitevisuals.online.error.group_only": ["Wegpunkte nur in der Gruppe", "Waypoints only within the group", "Мітки лише в групі", "Метки только в группе"],
    "whitevisuals.online.error.group_full": ["Gruppe ist voll (höchstens 8)", "Group is full (at most 8)", "Група заповнена (макс. 8)", "Группа заполнена (макс. 8)"],
    "whitevisuals.online.error.no_invite": ["Einladung abgelaufen", "Invite expired", "Запрошення застаріло", "Приглашение истекло"],
    "whitevisuals.online.error.not_friends": ["Nur angenommene Freunde", "Only accepted friends", "Лише прийняті друзі", "Только принятые друзья"],
    "whitevisuals.online.error.name": ["Bitte einen Namen eingeben", "Please enter a name", "Введи назву", "Введи название"],
    "whitevisuals.option.group": ["Gruppe in ihrer Farbe", "Group in its colour", "Група своїм кольором", "Группа своим цветом"],
    "whitevisuals.choice.shine": ["Leuchten", "Glow", "Сяйво", "Свечение"],
    "whitevisuals.choice.breathe": ["Atmen", "Breathing", "Дихання", "Дыхание"],
    "whitevisuals.choice.basic": ["Basic (weiß)", "Basic (white)", "Базовий (білий)", "Базовый (белый)"],
    "whitevisuals.choice.team": ["Teamfarbe", "Team colour", "Колір команди", "Цвет команды"],
    "whitevisuals.module.mobcosmetics": ["Mob-Cosmetics", "Mob cosmetics", "Косметика мобів", "Косметика мобов"],
    "whitevisuals.desc.mobcosmetics": ["Hüte auf Mobs, nur bei dir: benannte Mobs, alle Tiere oder alle. Mit Größe und Farbe.", "Hats on mobs, only for you: named mobs, all animals or all. With size and colour.", "Капелюхи на мобах, лише в тебе: названі, усі тварини або всі. З розміром і кольором.", "Шляпы на мобах, только у тебя: названные, все животные или все. С размером и цветом."],
    "whitevisuals.option.mobs": ["Welche Mobs", "Which mobs", "Які моби", "Какие мобы"],
    "whitevisuals.option.hat": ["Hut", "Hat", "Капелюх", "Шляпа"],
    "whitevisuals.choice.named": ["Benannte (Namensschild)", "Named (name tag)", "Названі (бирка)", "Названные (бирка)"],
    "whitevisuals.choice.animals": ["Alle Tiere", "All animals", "Усі тварини", "Все животные"],
    "whitevisuals.module.swords": ["Schwert-Designs", "Sword designs", "Дизайни мечів", "Дизайны мечей"],
    "whitevisuals.desc.swords": ["Eigenes Aussehen für deine Schwerter (nur Aussehen, nur bei dir). Andere Spieler sehen ihre normalen Schwerter.", "Own look for your swords (looks only, only for you). Other players see their normal swords.", "Власний вигляд твоїх мечів (лише вигляд, лише в тебе).", "Свой вид твоих мечей (только вид, только у тебя)."],
    "whitevisuals.choice.inferno": ["Inferno", "Inferno", "Інферно", "Инферно"],
    "whitevisuals.choice.frostbite": ["Frostbiss", "Frostbite", "Морозна", "Морозный"],
    "whitevisuals.choice.voidblade": ["Leerenklinge", "Void blade", "Клинок порожнечі", "Клинок пустоты"],
    "whitevisuals.choice.royal": ["Königlich", "Royal", "Королівський", "Королевский"],
    "whitevisuals.choice.laser": ["Laser", "Laser", "Лазер", "Лазер"],
    "whitevisuals.choice.jade": ["Jade", "Jade", "Нефрит", "Нефрит"],
    "whitevisuals.choice.wing_dragon": ["Drachenflügel (rot)", "Dragon wings (red)", "Крила дракона (червоні)", "Крылья дракона (красные)"],
    "whitevisuals.choice.wing_phoenix": ["Phönix", "Phoenix", "Фенікс", "Феникс"],
    "whitevisuals.choice.wing_butterfly": ["Schmetterling", "Butterfly", "Метелик", "Бабочка"],
    "whitevisuals.choice.wing_mecha": ["Mecha", "Mecha", "Меха", "Меха"],
    "whitevisuals.choice.pack_aetheris": ["Aetheris-Rucksack", "Aetheris backpack", "Рюкзак Aetheris", "Рюкзак Aetheris"],
    "whitevisuals.choice.pack_galaxy": ["Galaxie", "Galaxy", "Галактика", "Галактика"],
    "whitevisuals.choice.pack_crystal": ["Kristall", "Crystal", "Кристал", "Кристалл"],
    "whitevisuals.choice.pack_ember": ["Glut", "Ember", "Жар", "Жар"],
    "whitevisuals.choice.pack_neon": ["Neon-Gitter", "Neon grid", "Неонова сітка", "Неоновая сетка"],
    "whitevisuals.choice.pack_sakura": ["Sakura", "Sakura", "Сакура", "Сакура"],
    "whitevisuals.choice.aether": ["Lichtströme", "Light streams", "Світлові потоки", "Световые потоки"],
    "whitevisuals.choice.halolight": ["Lichtkranz", "Halo of light", "Світловий німб", "Световой нимб"],
    "whitevisuals.choice.wisps": ["Seelenlichter", "Wisps", "Блукаючі вогники", "Блуждающие огоньки"],
    "whitevisuals.choice.feathers": ["Federn", "Feathers", "Пір'я", "Перья"],
    "whitevisuals.choice.souls": ["Seelen", "Souls", "Душі", "Души"],
    "whitevisuals.choice.lanterns": ["Himmelslaternen", "Sky lanterns", "Небесні ліхтарики", "Небесные фонарики"],
    "whitevisuals.choice.meteors": ["Meteore", "Meteors", "Метеори", "Метеоры"],
    "whitevisuals.choice.goldwing": ["Goldflügel", "Golden wings", "Золоті крила", "Золотые крылья"],
    "whitevisuals.choice.bloodwing": ["Blutflügel", "Blood wings", "Криваві крила", "Кровавые крылья"],
    "whitevisuals.choice.frostwing": ["Frostflügel", "Frost wings", "Морозні крила", "Морозные крылья"],
    "whitevisuals.choice.nebulawing": ["Nebelflügel", "Nebula wings", "Крила туманності", "Крылья туманности"],
    "whitevisuals.choice.pack_crown": ["Krone", "Crown", "Корона", "Корона"],
    "whitevisuals.choice.pack_snow": ["Schneeflocke", "Snowflake", "Сніжинка", "Снежинка"],
    "whitevisuals.choice.pack_wave": ["Welle", "Wave", "Хвиля", "Волна"],
    "whitevisuals.choice.pack_comet": ["Komet", "Comet", "Комета", "Комета"],
    "whitevisuals.choice.islandsplit": ["Island, geteilt", "Island, split", "Island, розділений", "Island, разделённый"],
    "whitevisuals.choice.plmobs": ["Spieler und Mobs", "Players and mobs", "Гравці та моби", "Игроки и мобы"],
    "whitevisuals.choice.angelwing": ["Engelsflügel", "Angel wings", "Крила ангела", "Крылья ангела"],
    "whitevisuals.choice.aetherwing": ["Äther-Flügel", "Aether wings", "Крила ефіру", "Крылья эфира"],
    "whitevisuals.choice.aurorawing": ["Nordlicht-Flügel", "Aurora wings", "Крила полярного сяйва", "Крылья северного сияния"],
    "whitevisuals.choice.voidwing": ["Leerenflügel", "Void wings", "Крила порожнечі", "Крылья пустоты"],
    "whitevisuals.choice.sakurawing": ["Kirschblüten-Flügel", "Sakura wings", "Крила сакури", "Крылья сакуры"],
    "whitevisuals.choice.stormwing": ["Sturmflügel", "Storm wings", "Крила бурі", "Крылья бури"],
    "whitevisuals.choice.minicubes": ["Kleine Würfel mit Sternen", "Small cubes with stars", "Малі кубики із зірками", "Маленькие кубики со звёздами"],
    "whitevisuals.choice.starfield": ["Sternenhimmel", "Starfield", "Зоряне небо", "Звёздное небо"],
    "whitevisuals.choice.orbitcrystals": ["Orbit-Kristalle", "Orbit crystals", "Кристали на орбіті", "Кристаллы на орбите"],
    "whitevisuals.option.count": ["Anzahl", "Count", "Кількість", "Количество"],
    "whitevisuals.option.spin": ["Drehung", "Spin", "Обертання", "Вращение"],
    "whitevisuals.choice.energy": ["Energie", "Energy", "Енергія", "Энергия"],
    "whitevisuals.choice.dashed": ["Laufende Striche", "Marching dashes", "Біжучі штрихи", "Бегущие штрихи"],
    "whitevisuals.choice.corners": ["Ecken", "Corners", "Кути", "Углы"],
    "whitevisuals.option.glasscolor": ["Glas-Tönung", "Glass tint", "Відтінок скла", "Оттенок стекла"],
    "whitevisuals.option.icons": ["Modul-Icons", "Module icons", "Іконки модулів", "Иконки модулей"],
    "whitevisuals.option.starcolor": ["Sternfarbe", "Star colour", "Колір зірок", "Цвет звёзд"],
    "whitevisuals.module.armorfx": ["Rüstungs-Effekte", "Armour effects", "Ефекти броні", "Эффекты брони"],
    "whitevisuals.desc.armorfx": ["Leuchten, Energie, farbiger Glanz, Schimmer oder Wellen auf der Rüstung, dazu eine Tönung; für dich oder alle Spieler", "Glow, energy, coloured glint, shimmer or waves on armour, plus a tint; for you or every player", "Сяйво, енергія, кольоровий блиск, мерехтіння або хвилі на броні та відтінок; для тебе або всіх гравців", "Свечение, энергия, цветной блеск, мерцание или волны на броне и оттенок; для тебя или всех игроков"],
    "whitevisuals.choice.glint": ["Glanz", "Glint", "Блиск", "Блеск"],
    "whitevisuals.choice.cat": ["Katze", "Cat", "Кіт", "Кот"],
    "whitevisuals.choice.dragon": ["Drache", "Dragon", "Дракон", "Дракон"],
    "whitevisuals.choice.penguin": ["Pinguin", "Penguin", "Пінгвін", "Пингвин"],
    "whitevisuals.choice.axolotl": ["Axolotl", "Axolotl", "Аксолотль", "Аксолотль"],
    "whitevisuals.choice.frog": ["Frosch", "Frog", "Жаба", "Лягушка"],
})

# v0.2.6: Freunde, Wegpunkte, Statusleisten, Flugspuren, neue Stile
T.update({
    "whitevisuals.friends.decline": ["Ablehnen", "Decline", "Відхилити", "Отклонить"],
    "whitevisuals.waypoint.mark": ["Markierung", "Marker", "Позначка", "Метка"],
    "whitevisuals.waypoint.loot": ["Beute", "Loot", "Лут", "Лут"],
    "whitevisuals.waypoint.help": ["Hilfe", "Help", "Допомога", "Помощь"],
    "whitevisuals.waypoint.danger": ["Gefahr", "Danger", "Небезпека", "Опасность"],
    "whitevisuals.waypoint.home": ["Basis", "Base", "База", "База"],
    "whitevisuals.waypoint.meet": ["Treffpunkt", "Meeting point", "Місце зустрічі", "Место встречи"],
    "whitevisuals.option.arrows": ["Pfeile am Fadenkreuz", "Arrows at the crosshair", "Стрілки біля прицілу", "Стрелки у прицела"],
    "whitevisuals.option.arrowdistance": ["Entfernung unter den Pfeilen", "Distance under the arrows", "Відстань під стрілками", "Расстояние под стрелками"],
    "whitevisuals.option.reach": ["Reichweite", "Range", "Дальність", "Дальность"],
    "whitevisuals.option.healthcolor": ["Farbe Leben", "Health colour", "Колір здоров'я", "Цвет здоровья"],
    "whitevisuals.option.food": ["Hunger", "Hunger", "Голод", "Голод"],
    "whitevisuals.option.foodcolor": ["Farbe Hunger", "Hunger colour", "Колір голоду", "Цвет голода"],
    "whitevisuals.option.armorcolor": ["Farbe Rüstung", "Armour colour", "Колір броні", "Цвет брони"],
    "whitevisuals.option.trident": ["Dreizack", "Trident", "Тризуб", "Трезубец"],
    "whitevisuals.option.pearl": ["Enderperle", "Ender pearl", "Перлина Енду", "Жемчуг Эндера"],
    "whitevisuals.option.arrow": ["Pfeile", "Arrows", "Стріли", "Стрелы"],
    "whitevisuals.option.elytra": ["Elytra-Flug", "Elytra flight", "Політ на елітрах", "Полёт на элитрах"],
    "whitevisuals.module.enchants": ["Verzauberungen", "Enchantments", "Зачарування", "Зачарования"],
    "whitevisuals.desc.enchants": ["Zeigt die Verzauberungen des Gegenstands in deiner Haupthand; Höchststufe in der Farbe", "Shows the enchantments of the item in your main hand; max level in colour", "Показує зачарування предмета в основній руці; максимальний рівень кольором", "Показывает зачарования предмета в основной руке; максимальный уровень цветом"],
    "whitevisuals.module.statusbars": ["Leben, Hunger, Rüstung", "Health, hunger, armour", "Здоров'я, голод, броня", "Здоровье, голод, броня"],
    "whitevisuals.desc.statusbars": ["Eigene Stile für Leben, Hunger und Rüstung über der Schnellleiste: Balken, Kapsel, Felder, Zahl oder Symbole", "Own styles for health, hunger and armour above the hotbar: bar, pill, segments, number or icons", "Власні стилі здоров'я, голоду й броні над панеллю: смуга, капсула, сегменти, число або значки", "Свои стили здоровья, голода и брони над хотбаром: полоса, капсула, сегменты, число или значки"],
    "whitevisuals.module.flighttrails": ["Flugspuren", "Flight trails", "Сліди польоту", "Следы полёта"],
    "whitevisuals.desc.flighttrails": ["Leuchtende Spuren hinter allem Geworfenen und Geschossenen (Enderperle, Pfeile, Dreizack, Windkugel, Schneeball, Ei, Tränke, Erfahrungsfläschchen, Feuerwerk …) und beim Elytra-Flug; je Art schaltbar", "Glowing trails behind everything thrown or shot (ender pearl, arrows, trident, wind charge, snowball, egg, potions, bottles o' enchanting, fireworks …) and during elytra flight; each kind can be switched", "Сяючі сліди за всім кинутим і випущеним (перлина Енду, стріли, тризуб, вітряний заряд, сніжка, яйце, зілля, пляшечки досвіду, феєрверк …) і під час польоту на елітрах; кожен вид окремо", "Светящиеся следы за всем брошенным и выпущенным (жемчуг Эндера, стрелы, трезубец, заряд ветра, снежок, яйцо, зелья, пузырьки опыта, фейерверк …) и при полёте на элитрах; каждый вид отдельно"],
    "whitevisuals.choice.dock": ["Dock", "Dock", "Док", "Док"],
    "whitevisuals.choice.split": ["Geteilt", "Split", "Розділена", "Разделённая"],
    "whitevisuals.choice.carbon": ["Carbon", "Carbon", "Карбон", "Карбон"],
    "whitevisuals.choice.bar": ["Balken", "Bar", "Смуга", "Полоса"],
    "whitevisuals.choice.segments": ["Felder", "Segments", "Сегменти", "Сегменты"],
    "whitevisuals.choice.numeric": ["Zahl", "Number", "Число", "Число"],
    "whitevisuals.choice.icons": ["Symbole", "Icons", "Значки", "Значки"],
    "whitevisuals.choice.sakura": ["Sakura", "Sakura", "Сакура", "Сакура"],
    "whitevisuals.choice.storm": ["Sturm", "Storm", "Буря", "Буря"],
    "whitevisuals.choice.solar": ["Sonne", "Solar", "Сонце", "Солнце"],
    "whitevisuals.choice.abyss": ["Tiefsee", "Abyss", "Безодня", "Бездна"],
    "whitevisuals.choice.sunsetfade": ["Abendrot", "Sunset fade", "Захід сонця", "Закат"],
    "whitevisuals.choice.ocean": ["Ozean", "Ocean", "Океан", "Океан"],
    "whitevisuals.choice.candy": ["Zuckerwatte", "Candy", "Цукрова вата", "Сахарная вата"],
    "whitevisuals.choice.toxic": ["Giftig", "Toxic", "Токсичне", "Токсичное"],
    "whitevisuals.choice.ember": ["Glut", "Ember", "Жар", "Жар"],
    "whitevisuals.choice.polar": ["Polar", "Polar", "Полярне", "Полярное"],
    "whitevisuals.choice.halloween": ["Halloween", "Halloween", "Гелловін", "Хэллоуин"],
    "whitevisuals.choice.opalflow": ["Opalglut", "Opal glow", "Опалове сяйво", "Опаловое пламя"],
    "whitevisuals.option.autumnground": ["Herbstlaub", "Amber foliage", "Золоте листя", "Золотая листва"],
    "whitevisuals.option.autumnwind": ["Wind", "Wind", "Вітер", "Ветер"],
    "whitevisuals.option.bokeh": ["Lichtpunkte (Bokeh)", "Bokeh particles", "Світлові частинки", "Световые частицы"],
    "whitevisuals.option.halloweencontrast": ["Kontrast", "Contrast", "Контраст", "Контраст"],
    "whitevisuals.option.halloweenfog": ["Nebel", "Fog", "Туман", "Туман"],
    "whitevisuals.option.halloweenground": ["Violetter Boden", "Violet ground", "Лілова земля", "Лиловая земля"],
    "whitevisuals.option.halloweenparticles": ["Glut und Fledermäuse", "Embers and bats", "Іскри та кажани", "Искры и летучие мыши"],
    "whitevisuals.option.halloweentint": ["Lichtfarbe", "Light colour", "Колір світла", "Цвет света"],
    "whitevisuals.option.halloweenwind": ["Wind", "Wind", "Вітер", "Ветер"],
    "whitevisuals.option.lensflare": ["Sonnenblende", "Lens flare", "Відблиски об’єктива", "Блики объектива"],
    "whitevisuals.option.springground": ["Blüten am Boden", "Petal carpet", "Пелюстки на землі", "Лепестки на земле"],
    "whitevisuals.option.springwind": ["Wind", "Wind", "Вітер", "Ветер"],
    "whitevisuals.option.summerground": ["Grasgrün", "Grass colour", "Зелень трави", "Зелень травы"],
    "whitevisuals.option.summerwind": ["Wind", "Wind", "Вітер", "Ветер"],
    "whitevisuals.option.winterground": ["Schneedecke", "Snow cover", "Сніговий покрив", "Снежный покров"],
    "whitevisuals.option.winterwind": ["Wind", "Wind", "Вітер", "Ветер"],
    "whitevisuals.choice.bfprismatic": ["Prismenfalter", "Prismatic butterflies", "Призматичні метелики", "Призматические бабочки"],
    "whitevisuals.choice.crystalrelay": ["Kristall-Doppelorbit", "Twin crystal orbit", "Подвійна орбіта кристалів", "Двойная орбита кристаллов"],
    "whitevisuals.choice.fasilk": ["Seidenrauch", "Silk smoke", "Шовковий дим", "Шёлковый дым"],
    "whitevisuals.choice.fireveil": ["Flammenschleier", "Flame veil", "Вогняна завіса", "Огненная завеса"],
    "whitevisuals.choice.swdrop": ["Kippschnitt", "Drop cut", "Кивок клинка", "Кивок клинка"],
    "whitevisuals.choice.fluidslash": ["Flüssiger Hieb", "Fluid slash", "Плавний замах", "Плавный взмах"],
    "whitevisuals.choice.frostdawn": ["Frostdämmerung", "Frost Dawn", "Морозна зоря", "Морозная заря"],
    "whitevisuals.choice.glassdust": ["Glasstaub", "Glass dust", "Скляний пил", "Стеклянная пыль"],
    "whitevisuals.choice.handclassic": ["Klassisch", "Classic", "Класичний", "Классика"],
    "whitevisuals.choice.handflow": ["Flow", "Flow", "Плавний", "Плавное"],
    "whitevisuals.choice.impactnova": ["Impulsnova", "Impact nova", "Ударна нова", "Ударная нова"],
    "whitevisuals.choice.ionveil": ["Ionenschleier", "Ion veil", "Іонна завіса", "Ионная завеса"],
    "whitevisuals.choice.lineglyphs": ["Linienglyphen", "Line glyphs", "Лінійні гліфи", "Линейные глифы"],
    "whitevisuals.choice.magnetstorm": ["Magnetsturm", "Magnetic storm", "Магнітна буря", "Магнитная буря"],
    "whitevisuals.choice.polardrift": ["Polarstaub", "Polar dust", "Полярний пил", "Полярная пыль"],
    "whitevisuals.choice.rainclassic": ["Klassischer Regen", "Classic rain", "Класичний дощ", "Классический дождь"],
    "whitevisuals.choice.raincomet": ["Kometenregen", "Comet rain", "Кометний дощ", "Кометный дождь"],
    "whitevisuals.option.grip": ["Griffstärke (%)", "Grip strength (%)", "Сила хвату (%)", "Сила хвата (%)"],
    "whitevisuals.option.rainlook": ["Regenstil", "Rain style", "Стиль дощу", "Стиль дождя"],
    "whitevisuals.choice.cape_aurora": ["Polarlicht", "Aurora", "Полярне сяйво", "Северное сияние"],
    "whitevisuals.choice.cape_sunset": ["Abendmeer", "Evening sea", "Вечірнє море", "Вечернее море"],
    "whitevisuals.choice.cape_circuit": ["Leiterbahnen", "Circuit", "Схема", "Схема"],
    "whitevisuals.choice.sparks": ["Funken", "Sparks", "Іскри", "Искры"],
})

# v0.2.8: Schnell-Tasten, mehr Rüstungs-Effekte
T.update({
    "whitevisuals.choice.duo": ["Zwei Farben", "Two colours", "Два кольори", "Два цвета"],
    "whitevisuals.choice.heartbeat": ["Herzschlag", "Heartbeat", "Серцебиття", "Сердцебиение"],
    "whitevisuals.option.walk": ["Beim Gehen", "While walking", "Під час ходьби", "При ходьбе"],
    "whitevisuals.option.windcharge": ["Windkugel", "Wind charge", "Вітряний заряд", "Заряд ветра"],
    "whitevisuals.option.thrown": ["Würfe (Schneeball, Ei, Tränke)", "Thrown items (snowball, egg, potions)", "Кидки (сніжка, яйце, зілля)", "Броски (снежок, яйцо, зелья)"],
    "whitevisuals.choice.pixels": ["Pixel", "Pixels", "Пікселі", "Пиксели"],
    "whitevisuals.option.back": ["Letztes Fach", "Last slot", "Останній слот", "Последний слот"],
    "whitevisuals.option.sword": ["Schwert", "Sword", "Меч", "Меч"],
    "whitevisuals.option.axe": ["Axt", "Axe", "Сокира", "Топор"],
    "whitevisuals.option.mace": ["Streitkolben", "Mace", "Булава", "Булава"],
    "whitevisuals.option.pickaxe": ["Spitzhacke", "Pickaxe", "Кайло", "Кирка"],
    "whitevisuals.option.gapple": ["Goldener Apfel", "Golden apple", "Золоте яблуко", "Золотое яблоко"],
    "whitevisuals.option.bow": ["Bogen / Armbrust", "Bow / crossbow", "Лук / арбалет", "Лук / арбалет"],
    "whitevisuals.option.firework": ["Feuerwerksrakete", "Firework rocket", "Феєрверк", "Фейерверк"],
    "whitevisuals.module.fastxp": ["Fast XP", "Fast XP", "Fast XP", "Fast XP"],
    "whitevisuals.desc.fastxp": ["Rechtsklick halten mit Erfahrungsfläschchen wirft jeden Tick (Würfe pro Tick einstellbar); mit der Halten-Taste wird das Fläschchen auch gewählt", "Holding right-click with bottles o' enchanting throws every tick (throws per tick adjustable); the hold key also selects the bottle", "Утримання ПКМ з пляшечками досвіду кидає щотіку (кількість за тік налаштовується); клавіша утримання також вибирає пляшечку", "Удержание ПКМ с пузырьками опыта бросает каждый тик (количество за тик настраивается); клавиша удержания тоже выбирает пузырёк"],
    "whitevisuals.module.playerglow": ["Spieler-Leuchten", "Player glow", "Сяйво гравця", "Свечение игрока"],
    "whitevisuals.desc.playerglow": ["Weicher Lichtkranz um Spieler. Hinter Wänden unsichtbar.", "Soft halo around players. Hidden behind walls.", "М’яке сяйво навколо гравців. За стінами не видно.", "Мягкое свечение вокруг игроков. За стенами не видно."],
    "whitevisuals.module.cooldowns": ["Abklingzeiten", "Cooldowns", "Перезарядка", "Перезарядка"],
    "whitevisuals.module.autorespawn": ["Auto-Respawn", "Auto respawn", "Авто-відродження", "Авто-возрождение"],
    "whitevisuals.desc.autorespawn": ["Überspringt den Todesbildschirm und belebt dich sofort wieder. Nicht im Hardcore-Modus.", "Skips the death screen and respawns you at once. Not in hardcore.", "Пропускає екран смерті й одразу відроджує. Не в хардкорі.", "Пропускает экран смерти и сразу возрождает. Не в хардкоре."],
    "whitevisuals.module.playerstyle": ["Spieler-Look", "Player Style", "Вигляд гравців", "Вид игроков"],
    "whitevisuals.desc.playerstyle": ["Andere Spieler als Geist, Phantom, Schatten, Glas, Hologramm, Statue oder Gold. Nur Darstellung: Wände verdecken sie weiter.", "Show other players as ghost, phantom, shadow, glass, hologram, statue or gold. Visual only: walls still hide them.", "Інші гравці як привид, фантом, тінь, скло, голограма, статуя або золото. Лише візуально: стіни їх і далі ховають.", "Другие игроки как призрак, фантом, тень, стекло, голограмма, статуя или золото. Только визуально: стены их по-прежнему скрывают."],
    "whitevisuals.desc.cooldowns": ["Abklingzeiten, z. B. der Enderperle.", "Cooldowns, e.g. of ender pearls.", "Перезарядка, напр. перлини Енду.", "Перезарядка, напр. жемчуга Края."],
    "whitevisuals.module.shulker": ["Shulker-Vorschau", "Shulker preview", "Перегляд шалкера", "Просмотр шалкера"],
    "whitevisuals.desc.shulker": ["Shift über einer Shulker-Box zeigt alle 27 Fächer.", "Hold Shift over a shulker box to see all 27 slots.", "Shift над шалкером показує всі 27 слотів.", "Shift над шалкером показывает все 27 слотов."],
    "whitevisuals.module.trajectories": ["Flugbahn", "Trajectories", "Траєкторії", "Траектории"],
    "whitevisuals.desc.trajectories": ["Zeigt die Flugbahn von Perle, Pfeil, Dreizack, Tränken und mehr, mit Landepunkt.", "Shows the flight path of pearls, arrows, tridents, potions and more, with the landing spot.", "Показує траєкторію перлини, стріли, тризуба, зілля та іншого з місцем падіння.", "Показывает траекторию жемчуга, стрелы, трезубца, зелий и прочего с местом падения."],
    "whitevisuals.module.eathelper": ["Eat Helper", "Eat helper", "Підказка їжі", "Подсказка еды"],
    "whitevisuals.desc.eathelper": ["Im Inventar leuchtet passendes Essen: rot bei Hunger, gold bei wenig Leben, pink bei kritisch wenig Leben.", "Highlights food in your inventory: red when hungry, gold on low health, pink on critical health.", "Підсвічує їжу: червоним при голоді, золотим при малому здоров’ї, рожевим при критичному.", "Подсвечивает еду: красным при голоде, золотым при малом здоровье, розовым при критическом."],
    "whitevisuals.module.healthbar": ["Lebensbalken", "Health bar", "Смуга здоров'я", "Полоса здоровья"],
    "whitevisuals.desc.healthbar": ["Kompakter Balken über dem Kopf des Ziels", "Compact bar above the target's head", "Компактна смуга над головою цілі", "Компактная полоса над головой цели"],
    "whitevisuals.module.friendglow": ["Freunde-Leuchten", "Friends glow", "Сяйво друзів", "Свечение друзей"],
    "whitevisuals.desc.friendglow": ["Freunde (und deine Gruppe in ihrer Farbe) leuchten in deiner Farbe, nur wenn du sie direkt siehst.", "Friends (and your group in its colour) glow in your colour, only when you can see them directly.", "Друзі (і група своїм кольором) світяться твоїм кольором, лише коли ти їх бачиш.", "Друзья (и группа своим цветом) светятся твоим цветом, только когда ты их видишь."],
    "whitevisuals.module.fastswap": ["Fast Swap", "Fast Swap", "Fast Swap", "Fast Swap"],
    "whitevisuals.desc.fastswap": ["Je PvP-Gegenstand eine Taste (Schwert, Axt, Streitkolben, Speer, Perle, Äpfel, Tränke, Kristall, Anker, Eimer, Netz …): aus der Schnellleiste wählen oder aus dem Inventar ins gewählte Fach holen; Totem und Schild in die Zweithand. Dazu eine Taste zurück zum letzten Fach.", "One key per PvP item (sword, axe, mace, spear, pearl, apples, potions, crystal, anchor, buckets, cobweb …): selects it from the hotbar or swaps it from the inventory into the selected slot; totem and shield go to the offhand. Plus a key back to the last slot.", "Окрема клавіша для кожного PvP-предмета (меч, сокира, булава, спис, перлина, яблука, зілля, кристал, якір, відра, павутина …): вибирає з панелі або переносить з інвентаря в обраний слот; тотем і щит — у другу руку. Плюс клавіша до останнього слота.", "Отдельная клавиша для каждого PvP-предмета (меч, топор, булава, копьё, жемчуг, яблоки, зелья, кристалл, якорь, вёдра, паутина …): выбирает с хотбара или переносит из инвентаря в выбранный слот; тотем и щит — во вторую руку. Плюс клавиша к последнему слоту."],
    "whitevisuals.module.elytraswap": ["Elytra Swap", "Elytra Swap", "Elytra Swap", "Elytra Swap"],
    "whitevisuals.desc.elytraswap": ["Tausch-Taste legt die Elytra an oder wieder ab: Brustpanzer zurück, ohne Brustpanzer kommt die Elytra ins Inventar. Die Ein/Aus-Taste schaltet nur das Modul.", "The swap key puts the elytra on or takes it off again: chestplate back, without a chestplate the elytra goes into the inventory. The toggle key only switches the module.", "Клавіша заміни вдягає або знімає елітри: нагрудник назад, без нагрудника елітри йдуть в інвентар. Клавіша вкл/викл лише перемикає модуль.", "Клавиша замены надевает или снимает элитры: нагрудник обратно, без нагрудника элитры уходят в инвентарь. Клавиша вкл/выкл только переключает модуль."],
    "whitevisuals.module.swapwheel": ["Auswahlrad", "Swap wheel", "Колесо вибору", "Колесо выбора"],
    "whitevisuals.desc.swapwheel": ["Taste halten, Sorte wählen, loslassen: Wurftränke fliegen sofort, Pfeile und Totems kommen in die Zweithand.", "Hold the key, pick a kind, release: splash potions are thrown at once, arrows and totems go to your offhand.", "Утримуй клавішу, обери й відпусти: вибухові зілля летять одразу, стріли й тотеми йдуть у другу руку.", "Держи клавишу, выбери и отпусти: взрывные зелья летят сразу, стрелы и тотемы идут во вторую руку."],
    "whitevisuals.swapwheel.arrows": ["Pfeile", "Arrows", "Стріли", "Стрелы"],
    "whitevisuals.swapwheel.potions": ["Tränke", "Potions", "Зілля", "Зелья"],
    "whitevisuals.swapwheel.totems": ["Totem Swap", "Totem Swap", "Totem Swap", "Totem Swap"],
    "whitevisuals.swapwheel.none": ["Nichts im Inventar", "Nothing in inventory", "Нічого в інвентарі", "Ничего в инвентаре"],
    "whitevisuals.module.usetracker": ["Item-Nutzung", "Use tracker", "Трекер предметів", "Трекер предметов"],
    "whitevisuals.desc.usetracker": ["Meldet im Chat, wenn sichtbare Spieler ein Totem verlieren, Goldäpfel essen, Tränke trinken oder Perlen werfen.", "Tells you in chat when visible players lose a totem, eat golden apples, drink potions or throw pearls.", "Пише в чат, коли видимі гравці втрачають тотем, їдять яблука, п'ють зілля чи кидають перлини.", "Пишет в чат, когда видимые игроки теряют тотем, едят яблоки, пьют зелья или бросают жемчуг."],
    "whitevisuals.usetracker.totem": ["hat ein Totem verloren (%s)", "lost a totem (%s)", "втратив тотем (%s)", "потерял тотем (%s)"],
    "whitevisuals.usetracker.gapple": ["hat einen Goldapfel gegessen", "ate a golden apple", "з'їв золоте яблуко", "съел золотое яблоко"],
    "whitevisuals.usetracker.egapple": ["hat einen verzauberten Goldapfel gegessen", "ate an enchanted golden apple", "з'їв зачароване яблуко", "съел зачарованное яблоко"],
    "whitevisuals.usetracker.potion": ["hat einen Trank getrunken", "drank a potion", "випив зілля", "выпил зелье"],
    "whitevisuals.usetracker.pearl": ["hat eine Perle geworfen", "threw a pearl", "кинув перлину", "бросил жемчуг"],
    "whitevisuals.module.damagenumbers": ["Schadenszahlen", "Damage numbers", "Числа шкоди", "Числа урона"],
    "whitevisuals.desc.damagenumbers": ["Schwebende Schadenszahlen.", "Floating damage numbers.", "Числа шкоди над істотами.", "Числа урона над существами."],
    "whitevisuals.module.itemscroller": ["Item Scroller", "Item Scroller", "Item Scroller", "Item Scroller"],
    "whitevisuals.desc.itemscroller": ["Shift + linke Maustaste halten und über Fächer ziehen: jedes überfahrene Fach wird einmal wie mit Shift-Klick verschoben.", "Hold Shift + left mouse and drag over slots: every slot you pass is moved once, like a Shift-click.", "Утримуй Shift + ліву кнопку й веди по слотах: кожен слот переміщується один раз, як Shift-клік.", "Удерживай Shift + левую кнопку и веди по слотам: каждый слот перемещается один раз, как Shift-клик."],
    "whitevisuals.option.rate": ["Würfe pro Tick", "Throws per tick", "Кидків за тік", "Бросков за тик"],
    "whitevisuals.option.swap": ["Tausch-Taste", "Swap key", "Клавіша заміни", "Клавиша замены"],
    "whitevisuals.choice.chest": ["Wie Kistenansicht", "Like chest view", "Як вигляд скрині", "Как вид сундука"],
    "whitevisuals.choice.glimmer": ["Glimmer", "Glimmer", "Мерехтіння", "Мерцание"],
    "whitevisuals.option.spear": ["Speer", "Spear", "Спис", "Копьё"],
    "whitevisuals.option.egapple": ["Verzauberter Goldapfel", "Enchanted golden apple", "Зачароване золоте яблуко", "Зачарованное золотое яблоко"],
    "whitevisuals.option.chorus": ["Chorusfrucht", "Chorus fruit", "Плід хорусу", "Плод хоруса"],
    "whitevisuals.option.potion": ["Wurftrank", "Splash potion", "Вибухове зілля", "Взрывное зелье"],
    "whitevisuals.option.drink": ["Trank (trinken)", "Potion (drink)", "Зілля (пити)", "Зелье (пить)"],
    "whitevisuals.option.xpbottle": ["Erfahrungsfläschchen", "Bottle o' enchanting", "Пляшечка досвіду", "Пузырёк опыта"],
    "whitevisuals.option.crossbow": ["Armbrust", "Crossbow", "Арбалет", "Арбалет"],
    "whitevisuals.option.snowball": ["Schneeball / Ei", "Snowball / egg", "Сніжка / яйце", "Снежок / яйцо"],
    "whitevisuals.option.rod": ["Angel", "Fishing rod", "Вудка", "Удочка"],
    "whitevisuals.option.cobweb": ["Spinnennetz", "Cobweb", "Павутина", "Паутина"],
    "whitevisuals.option.waterbucket": ["Wassereimer", "Water bucket", "Відро води", "Ведро воды"],
    "whitevisuals.option.lavabucket": ["Lavaeimer", "Lava bucket", "Відро лави", "Ведро лавы"],
    "whitevisuals.option.flint": ["Feuerzeug", "Flint and steel", "Кресало", "Огниво"],
    "whitevisuals.option.obsidian": ["Obsidian", "Obsidian", "Обсидіан", "Обсидиан"],
    "whitevisuals.option.crystal": ["Endkristall", "End crystal", "Кристал Енду", "Кристалл Энда"],
    "whitevisuals.option.anchor": ["Seelenanker", "Respawn anchor", "Якір відродження", "Якорь возрождения"],
    "whitevisuals.option.glowstone": ["Glowstone", "Glowstone", "Світлокамінь", "Светокамень"],
    "whitevisuals.option.blocks": ["Bau-Blöcke", "Building blocks", "Будівельні блоки", "Строительные блоки"],
    "whitevisuals.option.shield": ["Schild", "Shield", "Щит", "Щит"],
    "whitevisuals.option.tools": ["Auch Äxte, Spitzhacken, Schaufeln, Hacken", "Also axes, pickaxes, shovels, hoes", "Також сокири, кайла, лопати, мотики", "Также топоры, кирки, лопаты, мотыги"],
    "whitevisuals.option.label": ["Beschriftung", "Label", "Підпис", "Подпись"],
    "whitevisuals.option.colorcode": ["Farbe nach FPS", "Colour by FPS", "Колір за FPS", "Цвет по FPS"],
    "whitevisuals.option.target": ["Ziel-FPS", "Target FPS", "Цільові FPS", "Целевые FPS"],
    "whitevisuals.option.graph": ["Verlauf", "Graph", "Графік", "График"],
    "whitevisuals.choice.relaxed": ["Locker", "Relaxed", "Розслаблено", "Расслабленно"],
    "whitevisuals.choice.close": ["Dicht am Griff", "Close grip", "Щільно", "Плотно"],
    "whitevisuals.choice.wide": ["Weit", "Wide", "Широко", "Широко"],
    "whitevisuals.choice.pro": ["PvP flach", "PvP flat", "PvP пласко", "PvP плоско"],
    "whitevisuals.choice.fill": ["Fläche", "Fill", "Заливка", "Заливка"],
    "whitevisuals.choice.lower": ["fps", "fps", "fps", "fps"],
    "whitevisuals.choice.upper": ["FPS", "FPS", "FPS", "FPS"],
    "whitevisuals.choice.wings": ["Lichtflügel", "Light wings", "Світлові крила", "Световые крылья"],
    "whitevisuals.module.nea": ["Not Enough Animations", "Not Enough Animations", "Not Enough Animations", "Not Enough Animations"],
    "whitevisuals.desc.nea": ["Echtere Bewegungen in der dritten Person und Ich-Sicht aus der Mod Not Enough Animations (von tr7zw, eigenständig, von Modrinth). Der Launcher lädt sie dazu; dieses Modul schaltet sie im Spiel sofort an und aus. Einstellungen im eigenen Menü der Mod.", "More natural movement in third and first person from the mod Not Enough Animations (by tr7zw, standalone, from Modrinth). The launcher adds it; this module turns it on and off in game instantly. Settings in the mod's own menu.", "Природніші рухи від третьої й першої особи з мода Not Enough Animations (від tr7zw, окремий, з Modrinth). Лаунчер додає його; цей модуль вмикає й вимикає його в грі одразу. Налаштування в меню самого мода.", "Более естественные движения от третьего и первого лица из мода Not Enough Animations (от tr7zw, отдельный, с Modrinth). Лаунчер добавляет его; этот модуль включает и выключает его в игре сразу. Настройки в меню самого мода."],
    "whitevisuals.option.projectiles": ["Alle Geschosse und Würfe", "All projectiles and throwables", "Усі снаряди й кидки", "Все снаряды и броски"],
    "whitevisuals.option.other": ["Sonstige (Feuerwerk, Feuerbälle …)", "Others (fireworks, fireballs …)", "Інші (феєрверк, вогняні кулі …)", "Прочие (фейерверк, огненные шары …)"],
})

# v0.2.0: Item Scroller, FT Helper (nur FunTime)
T.update({
    "whitevisuals.module.fthelper": ["FT Events HUD", "FT Events HUD", "FT Events HUD", "FT Events HUD"],
    "whitevisuals.desc.fthelper": ["FunTime-Events mit Live-Daten und lokalen Meldungen. Filter im Events-Menü.", "FunTime events from live data and local messages. Filters in Events.", "Події FunTime з API та локальних повідомлень. Фільтри в меню подій.", "События FunTime из API и локальных сообщений. Фильтры в разделе событий."],
    "whitevisuals.ft.active": ["Aktiv", "Active", "Активація", "Активация"],
    "whitevisuals.ft.back": ["Zurück", "Back", "Назад", "Назад"],
    "whitevisuals.ft.emptylist": ["Keine passenden Events", "No matching events", "Немає відповідних подій", "Нет подходящих событий"],
    "whitevisuals.ft.exact": ["Nur diese Anarchien · leer für alle", "Only these anarchies · leave empty for all", "Лише ці анархії · порожньо для всіх", "Только эти анархии · пусто для всех"],
    "whitevisuals.ft.filters": ["Filter", "Filters", "Фільтри", "Фильтры"],
    "whitevisuals.ft.group": ["Gruppieren", "Group same", "Об’єднати", "Объединить"],
    "whitevisuals.ft.live": ["Live", "Live", "Онлайн", "Онлайн"],
    "whitevisuals.ft.local": ["Nur lokal", "Local only", "Локально", "Локально"],
    "whitevisuals.ft.loot": ["Beute", "Loot", "Лут", "Лут"],
    "whitevisuals.ft.marks": ["Wegpunkte", "Waypoints", "Мітки", "Метки"],
    "whitevisuals.ft.none": ["Ohne", "None", "Без рідкості", "Без редкости"],
    "whitevisuals.ft.off": ["HUD aus", "HUD off", "HUD вимк.", "HUD выкл."],
    "whitevisuals.ft.other": ["Weitere", "Other", "Інші", "Другие"],
    "whitevisuals.ft.prep": ["Angekündigt", "Announced", "Підготовка", "Подготовка"],
    "whitevisuals.ft.ready": ["Loot bereit", "Loot ready", "Лут готовий", "Лут готов"],
    "whitevisuals.ft.refresh": ["Aktualisieren", "Refresh", "Оновити", "Обновить"],
    "whitevisuals.ft.series": ["Serien", "Series", "Серії", "Серии"],
    "whitevisuals.ft.soon": ["Bald", "Soon", "Скоро подія", "Скоро событие"],
    "whitevisuals.ft.sort": ["Sortieren", "Sort", "Порядок", "Порядок"],
    "whitevisuals.ft.stages": ["Phasen", "Phases", "Етапи", "Стадии"],
    "whitevisuals.ft.types": ["Events", "Events", "Події", "Ивенты"],
    "whitevisuals.option.eventcoords": ["Koordinaten und Entfernung", "Coordinates and distance", "Координати й відстань", "Координаты и расстояние"],
    "whitevisuals.ft.anarchy": ["Anarchie %s", "Anarchy %s", "Анархія %s", "Анархия %s"],
    "whitevisuals.ft.running": ["läuft", "running", "триває", "идёт"],
    "whitevisuals.events.title": ["Events", "Events", "Івенти", "Ивенты"],
    "whitevisuals.events.offline": ["Nur auf FunTime aktiv: Chat-Ereignisse kommen erst dort an", "Active on FunTime only: chat events arrive there", "Працює лише на FunTime: івенти з чату приходять там", "Работает только на FunTime: ивенты из чата приходят там"],
    "whitevisuals.events.name": ["Name", "Name", "Назва", "Название"],
    "whitevisuals.events.minutes": ["Min.", "Min", "Хв", "Мин"],
    "whitevisuals.events.current": ["Diese Anarchie", "This anarchy", "Ця анархія", "Эта анархия"],
    "whitevisuals.events.all": ["Alle", "All", "Усі", "Все"],
    "whitevisuals.events.own": ["Eigener Timer", "Own timer", "Свій таймер", "Свой таймер"],
    "whitevisuals.events.chat": ["Aus dem Chat", "From chat", "З чату", "Из чата"],
    "whitevisuals.events.clear": ["Eigene Timer löschen", "Clear own timers", "Видалити свої таймери", "Удалить свои таймеры"],
    "whitevisuals.events.tab.current": ["Aktiv", "Active", "Активні", "Активные"],
    "whitevisuals.events.tab.upcoming": ["Demnächst", "Upcoming", "Незабаром", "Скоро"],
    "whitevisuals.events.tab.mines": ["Minen", "Mines", "Шахти", "Шахты"],
    "whitevisuals.events.search": ["Suche", "Search", "Пошук", "Поиск"],
    "whitevisuals.events.anarchy": ["Anarchie", "Anarchy", "Анархія", "Анархия"],
    "whitevisuals.events.clearshort": ["Eigene löschen", "Clear own", "Видалити свої", "Удалить свои"],
    "whitevisuals.ft.empty": ["Warte auf Ankündigungen im Chat", "Waiting for announcements in chat", "Чекаю на оголошення в чаті", "Жду объявлений в чате"],
})


# v0.3.6: Kiste folgt dem Inventar, eigene Hitboxen
T.update({
    "whitevisuals.module.chunkborders": ["Chunk-Grenzen", "Chunk borders", "Межі чанків", "Границы чанков"],
    "whitevisuals.desc.chunkborders": ["Chunk-Grenzen (F3 + G) als Raster, Wände, Ecken oder Leuchtlinien; mit F3 + G oder immer.",
        "Chunk borders (F3 + G) as a grid, walls, corners or glowing lines; with F3 + G or always.",
        "Межі чанків (F3 + G) сіткою, стінами, кутами або сяйвом; з F3 + G або завжди.",
        "Границы чанков (F3 + G) сеткой, стенами, углами или свечением; с F3 + G или всегда."],
    "whitevisuals.module.itemcounter": ["Item-Zähler", "Item counter", "Лічильник предметів", "Счётчик предметов"],
    "whitevisuals.desc.itemcounter": ["Zeigt, wie viele vom gehaltenen Item du hast; mit Bogen die Pfeile, mit Elytra die Raketen.",
        "Shows how many of the held item you have; arrows with a bow, rockets with an elytra.",
        "Показує, скільки предметів у руці є в інвентарі; з луком стріли, з елітрами ракети.",
        "Показывает, сколько предметов из руки есть в инвентаре; с луком стрелы, с элитрами ракеты."],
    "whitevisuals.option.ammo": ["Pfeile und Raketen", "Arrows and rockets", "Стріли й ракети", "Стрелы и ракеты"],
    "whitevisuals.option.blocks": ["Auch Blöcke zählen", "Count blocks too", "Рахувати й блоки", "Считать и блоки"],
    "whitevisuals.choice.grid": ["Raster", "Grid", "Сітка", "Сетка"],
    "whitevisuals.choice.walls": ["Wände", "Walls", "Стіни", "Стены"],
    "whitevisuals.color.accent": ["Akzent", "Accent", "Акцент", "Акцент"],
    "whitevisuals.choice.inventory": ["Wie Inventar", "Like inventory", "Як інвентар", "Как инвентарь"],
    "whitevisuals.choice.lines": ["Linien", "Lines", "Лінії", "Линии"],
    "whitevisuals.choice.softglow": ["Weicher Schein", "Soft glow", "М'яке сяйво", "Мягкое свечение"],
    "whitevisuals.choice.gradient": ["Verlauf", "Gradient", "Градієнт", "Градиент"],
    "whitevisuals.choice.f3b": ["Mit F3 + B", "With F3 + B", "З F3 + B", "С F3 + B"],
    "whitevisuals.choice.always": ["Immer", "Always", "Завжди", "Всегда"],
    "whitevisuals.choice.mobs": ["Mobs", "Mobs", "Моби", "Мобы"],
    "whitevisuals.option.targets": ["Für", "For", "Для", "Для"],
    "whitevisuals.option.thickness": ["Linienstärke", "Line thickness", "Товщина ліній", "Толщина линий"],
    "whitevisuals.option.fillcolor": ["Füllfarbe", "Fill colour", "Колір заливки", "Цвет заливки"],
    "whitevisuals.option.fillopacity": ["Deckkraft der Füllung", "Fill opacity", "Непрозорість заливки", "Непрозрачность заливки"],
    "whitevisuals.option.targetcolor": ["Farbe des Ziels", "Target colour", "Колір цілі", "Цвет цели"],
    "whitevisuals.desc.hitboxes": ["Hitboxen mit eigenem Rahmen, Füllung und animierten Stilen; mit F3 + B oder immer, nie durch Wände.",
        "Hitboxes with your own outline, fill and animated styles; with F3 + B or always, never through walls.",
        "Хітбокси з власною рамкою, заливкою та анімованими стилями; з F3 + B або завжди, ніколи крізь стіни.",
        "Хитбоксы с собственной рамкой, заливкой и анимированными стилями; с F3 + B или всегда, никогда сквозь стены."],
})

# v0.3.7: weitere Module (Debug-Panel, Kill-Karten, Umgebungseffekte, Bogen, Wellen, Komfort)
T.update({
    "whitevisuals.module.debuginfo": ["Debug-Panel", "Debug panel", "Панель налагодження", "Панель отладки"],
    "whitevisuals.desc.debuginfo": ["Kompaktes F3 in einer Karte: FPS, Ping, Koordinaten, Richtung und Tempo.", "A compact F3 in one card: FPS, ping, coordinates, direction and speed.", "Компактний F3 в одній картці: FPS, пінг, координати, напрямок і швидкість.", "Компактный F3 в одной карточке: FPS, пинг, координаты, направление и скорость."],
    "whitevisuals.debuginfo.facing": ["Richtung", "Facing", "Напрямок", "Направление"],
    "whitevisuals.debuginfo.speed": ["Tempo", "Speed", "Швидкість", "Скорость"],
    "whitevisuals.debuginfo.north": ["Norden", "North", "Північ", "Север"],
    "whitevisuals.debuginfo.south": ["Süden", "South", "Південь", "Юг"],
    "whitevisuals.debuginfo.east": ["Osten", "East", "Схід", "Восток"],
    "whitevisuals.debuginfo.west": ["Westen", "West", "Захід", "Запад"],
    "whitevisuals.module.killcards": ["Kill-Karten", "Kill cards", "Картки вбивств", "Карточки убийств"],
    "whitevisuals.desc.killcards": ["Je Kill eine Karte mit Muster und Nummer wie in CS2: sie erscheint mit kleiner Neon-Explosion, die Zeit wirkt kurz langsamer, dann fliegt sie in den Stapel neben der Schnellleiste.", "A card with a pattern and number per kill, CS2 style: it appears with a small neon burst, time briefly feels slower, then it flies into the stack next to the hotbar.", "Картка з візерунком і номером за кожен кіл, як у CS2: з'являється з неоновим спалахом, час ніби сповільнюється, потім картка летить у стос біля панелі.", "Карточка с узором и номером за каждое убийство, как в CS2: появляется с неоновой вспышкой, время будто замедляется, потом карта летит в стопку у хотбара."],
    "whitevisuals.module.cubefield": ["Würfelfeld", "Cube field", "Поле кубів", "Поле кубов"],
    "whitevisuals.desc.cubefield": ["Weiche, gläserne Würfel schweben verteilt in der Luft und am Himmel, tauchen auf, treiben langsam und drehen sich; oder als Ring um dich.", "Soft glass cubes float scattered in the air and sky, appear, drift slowly and turn; or as a ring around you.", "М'які скляні куби ширяють у повітрі й небі, з'являються, повільно дрейфують і обертаються; або кільцем навколо тебе.", "Мягкие стеклянные кубы парят в воздухе и небе, появляются, медленно дрейфуют и вращаются; или кольцом вокруг тебя."],
    "whitevisuals.module.fireflies": ["Glühwürmchen", "Fireflies", "Світлячки", "Светлячки"],
    "whitevisuals.desc.fireflies": ["Glühwürmchen tauchen um dich auf, schwirren umher, blinken und verglühen.", "Fireflies appear around you, buzz about, blink and fade.", "Світлячки з'являються навколо, кружляють, блимають і згасають.", "Светлячки появляются вокруг, кружат, мигают и гаснут."],
    "whitevisuals.module.butterflies": ["Schmetterlinge", "Butterflies", "Метелики", "Бабочки"],
    "whitevisuals.desc.butterflies": ["Schmetterlinge der Leere sitzen auf Blöcken in der Nähe und flattern ab und zu auf.", "Void butterflies sit on nearby blocks and flutter up now and then.", "Метелики порожнечі сидять на блоках поруч і час від часу злітають.", "Бабочки пустоты сидят на блоках рядом и иногда вспархивают."],
    "whitevisuals.module.bowcharge": ["Bogen-Spannung", "Bow charge", "Натяг лука", "Натяжение лука"],
    "whitevisuals.desc.bowcharge": ["Energiefäden beim Spannen von Bogen und Armbrust, ein Lichtstoß beim Loslassen.", "Energy strands while drawing a bow or crossbow and a light pulse on release.", "Енергетичні нитки під час натягування лука чи арбалета й спалах при пострілі.", "Энергетические нити при натяжении лука или арбалета и вспышка при выстреле."],
    "whitevisuals.module.hitwave": ["Treffer-Welle", "Hit wave", "Хвиля удару", "Волна удара"],
    "whitevisuals.desc.hitwave": ["Bei jedem Treffer läuft ein Lichtring wie ein Sonar über das Gelände.", "Every hit sends a ring of light across the ground like a sonar.", "Кожен удар пускає світлове кільце по землі, як сонар.", "Каждый удар пускает световое кольцо по земле, как сонар."],
    "whitevisuals.module.tntwave": ["TNT-Druckwelle", "TNT shockwave", "Ударна хвиля TNT", "Ударная волна TNT"],
    "whitevisuals.desc.tntwave": ["Explodiert TNT in der Nähe, breiten sich ein Blitz und Ringe aus.", "When TNT explodes nearby, a flash and rings spread out.", "Коли поруч вибухає TNT, розходяться спалах і кільця.", "Когда рядом взрывается TNT, расходятся вспышка и кольца."],
    "whitevisuals.module.nbttooltips": ["NBT-Tooltips", "NBT tooltips", "NBT-підказки", "NBT-подсказки"],
    "whitevisuals.desc.nbttooltips": ["Zeigt im Tooltip alle Daten eines Gegenstands (mit erweiterten Tooltips, F3+H).", "Shows all data of an item in the tooltip (with advanced tooltips, F3+H).", "Показує в підказці всі дані предмета (з розширеними підказками, F3+H).", "Показывает в подсказке все данные предмета (с расширенными подсказками, F3+H)."],
    "whitevisuals.nbttooltips.title": ["Daten:", "Data:", "Дані:", "Данные:"],
    "whitevisuals.module.lockslot": ["Slot-Sperre", "Slot lock", "Блокування слотів", "Блокировка слотов"],
    "whitevisuals.desc.lockslot": ["Gesperrte Plätze der Schnellleiste lassen sich nicht mit Q wegwerfen, auch nicht im Inventar.", "Locked hotbar slots can't be dropped with Q, not even in the inventory.", "Заблоковані слоти хотбару не викидаються клавішею Q, навіть в інвентарі.", "Заблокированные слоты хотбара не выбрасываются клавишей Q, даже в инвентаре."],
    "whitevisuals.module.scoreboardhp": ["Scoreboard-Leben", "Scoreboard health", "Здоров'я зі скорборду", "Здоровье из скорборда"],
    "whitevisuals.desc.scoreboardhp": ["Die Zielkarte nimmt das Leben aus dem Wert unter dem Namen, wenn der Server es dort zeigt.", "The target card takes health from the value under the name when the server shows it there.", "Картка цілі бере здоров'я зі значення під ім'ям, якщо сервер його там показує.", "Карточка цели берёт здоровье из значения под именем, если сервер его там показывает."],
    "whitevisuals.choice.accent": ["Akzent", "Accent", "Акцент", "Акцент"],
    "whitevisuals.choice.random": ["Zufällig", "Random", "Випадково", "Случайно"],
    "whitevisuals.choice.scatter": ["Verstreut", "Scatter", "Розліт", "Разлёт"],
    "whitevisuals.choice.falling": ["Fallend", "Falling", "Падіння", "Падение"],
    "whitevisuals.option.animation": ["Animation", "Animation", "Анімація", "Анимация"],
    "whitevisuals.option.blockpulse": ["Blöcke leuchten auf", "Blocks light up", "Блоки спалахують", "Блоки вспыхивают"],
    "whitevisuals.option.darktrail": ["Dunkler Schweif", "Dark trail", "Темний слід", "Тёмный след"],
    "whitevisuals.option.dashed": ["Gestrichelt", "Dashed", "Пунктир", "Пунктир"],
    "whitevisuals.option.dashgap": ["Strich-Abstand", "Dash spacing", "Відстань штрихів", "Расстояние штрихов"],
    "whitevisuals.option.density": ["Dichte", "Density", "Щільність", "Плотность"],
    "whitevisuals.option.direction": ["Richtung", "Direction", "Напрямок", "Направление"],
    "whitevisuals.option.fixmax": ["Höchstwert anpassen", "Fix maximum health", "Виправляти максимум", "Исправлять максимум"],
    "whitevisuals.option.linelength": ["Zeilenlänge", "Line length", "Довжина рядка", "Длина строки"],
    "whitevisuals.option.needshift": ["Nur mit Umschalt", "Only with Shift", "Лише з Shift", "Только с Shift"],
    "whitevisuals.option.pulse": ["Lichtstoß beim Loslassen", "Pulse on release", "Спалах при пострілі", "Вспышка при выстреле"],
    "whitevisuals.option.pulseduration": ["Dauer des Lichtstoßes", "Pulse duration", "Тривалість спалаху", "Длительность вспышки"],
    "whitevisuals.option.slow": ["Langsam", "Slow", "Повільно", "Медленно"],
    "whitevisuals.option.spawndelay": ["Abstand zwischen neuen", "Spawn delay", "Затримка появи", "Задержка появления"],
    "whitevisuals.option.strands": ["Anzahl der Fäden", "Strand count", "Кількість ниток", "Количество нитей"],
    "whitevisuals.option.thirdperson": ["In der dritten Person", "In third person", "Від третьої особи", "От третьего лица"],
})
T.update({f"whitevisuals.option.slot{i}": [f"Platz {i} sperren", f"Lock slot {i}", f"Блокувати слот {i}", f"Блокировать слот {i}"] for i in range(1, 10)})

# v0.3.7: alle Nicht-Cheat-Funktionen (Shader, Kamera, Effekte, Komfort)
T2 = {
# Auswahlen
"choice.adaptive": ["Adaptiv", "Adaptive", "Адаптивно", "Адаптивно"],
"choice.arrow": ["Pfeil", "Arrow", "Стрілка", "Стрелка"],
"choice.back": ["Mit Überschwingen", "Back", "З відскоком", "С отскоком"],
"choice.blizzard": ["Schneesturm", "Blizzard", "Хуртовина", "Метель"],
"choice.bold": ["Fett", "Bold", "Жирний", "Жирный"],
"choice.bolts": ["Blitze", "Lightning", "Блискавки", "Молнии"],
"choice.circle": ["Kreis", "Circle", "Коло", "Круг"],
"choice.clicky": ["Klickend", "Clicky", "Клікаючі", "Кликающие"],
"choice.crowns": ["Kronen", "Crowns", "Корони", "Короны"],
"choice.dawn": ["Morgenrot", "Dawn", "Світанок", "Рассвет"],
"choice.diamond": ["Raute", "Diamond", "Ромб", "Ромб"],
"choice.dive": ["Abtauchen", "Dive", "Пірнання", "Нырок"],
"choice.dollars": ["Dollar", "Dollars", "Долари", "Доллары"],
"choice.elastic": ["Federnd", "Elastic", "Пружно", "Пружинно"],
"choice.enemy": ["Nach Gegner", "By enemy", "За ворогом", "По врагу"],
"choice.flakes": ["Flocken", "Snowflakes", "Сніжинки", "Снежинки"],
"choice.flick": ["Schnippen", "Flick", "Клацання", "Щелчок"],
"choice.fog": ["Nur Dunst", "Fog only", "Лише серпанок", "Только дымка"],
"choice.fracture": ["Bruch", "Fracture", "Тріщини", "Трещины"],
"choice.full": ["Dunst und Strahlen", "Haze and rays", "Серпанок і промені", "Дымка и лучи"],
"choice.gg": ["gg", "gg", "gg", "gg"],
"choice.ggwp": ["gg wp", "gg wp", "gg wp", "gg wp"],
"choice.wp": ["wp", "wp", "wp", "wp"],
"choice.health": ["Nach Leben", "By health", "За здоров'ям", "По здоровью"],
"choice.heart": ["Herz", "Heart", "Серце", "Сердце"],
"choice.high": ["Hoch", "High", "Висока", "Высокое"],
"choice.medium": ["Mittel", "Medium", "Середня", "Среднее"],
"choice.low": ["Niedrig", "Low", "Низька", "Низкое"],
"choice.ultra": ["Ultra", "Ultra", "Ультра", "Ультра"],
"choice.hover": ["Schweben", "Hovering", "Ширяння", "Парение"],
"choice.lens": ["Linse", "Impact lens", "Лінза", "Линза"],
"choice.linear": ["Linear", "Linear", "Лінійні", "Линейные"],
"choice.liquid": ["Flüssiges Glas", "Liquid glass", "Рідке скло", "Жидкое стекло"],
"choice.mixed": ["Gemischt", "Mixed", "Змішано", "Смешанно"],
"choice.moon": ["Mond", "Moon", "Місяць", "Луна"],
"choice.normal": ["Normal", "Normal", "Звичайно", "Обычно"],
"choice.pendulum": ["Pendel", "Pendulum", "Маятник", "Маятник"],
"choice.pulsar": ["Pulsar", "Pulsar", "Пульсар", "Пульсар"],
"choice.rays": ["Nur Strahlen", "Rays only", "Лише промені", "Только лучи"],
"choice.rift": ["Lichtriss", "Light rift", "Світловий розлом", "Световой разлом"],
"choice.storm": ["Sturmhimmel", "Stormy sky", "Грозове небо", "Грозовое небо"],
"choice.shader": ["Bildschirm-Shader", "Screen shader", "Екранний шейдер", "Экранный шейдер"],
"choice.shrink": ["Schrumpfen", "Shrink", "Стискання", "Сжатие"],
"choice.skull": ["Totenkopf", "Skull", "Череп", "Череп"],
"choice.slide": ["Gleiten", "Slide", "Ковзання", "Скольжение"],
"choice.snowflakes": ["Schneeflocken", "Snowflakes", "Сніжинки", "Снежинки"],
"choice.sphere": ["Kugel", "Sphere", "Сфера", "Сфера"],
"choice.tactile": ["Fühlbar", "Tactile", "Тактильні", "Тактильные"],
"choice.thock": ["Thock", "Thock", "Глухі", "Глухие"],
"choice.tumble": ["Taumeln", "Tumble", "Перекидання", "Кувырок"],
"choice.glass": ["Glas", "Glass", "Скло", "Стекло"],
"menu.tagline": ["Dein Minecraft. Dein Himmel.", "Your Minecraft. Your sky.", "Твій Minecraft. Твоє небо.", "Твой Minecraft. Твоё небо."],
"option.background": ["Hintergrund", "Background", "Фон", "Фон"],
"choice.mbsaturn": ["Saturn", "Saturn", "Сатурн", "Сатурн"],
"choice.mbspring": ["Frühling", "Spring", "Весна", "Весна"],
"choice.mbsummer": ["Sommer", "Summer", "Літо", "Лето"],
"choice.mbautumn": ["Herbst", "Autumn", "Осінь", "Осень"],
"choice.mbwinter": ["Winter", "Winter", "Зима", "Зима"],
"choice.mbaurora": ["Nordlicht", "Aurora", "Полярне сяйво", "Полярное сияние"],
# Module
"module.animations": ["Animationen", "Animations", "Анімації", "Анимации"],
"desc.animations": ["Inventar wächst weich auf, F5 gleitet in die dritte Person, Teleports (Perle) gleiten statt zu springen.", "The inventory grows in softly, F5 glides into third person, teleports (pearl) glide instead of jumping.", "Інвентар м'яко з'являється, F5 плавно переходить у третю особу, телепорти (перлина) ковзають замість стрибка.", "Инвентарь мягко появляется, F5 плавно переходит к третьему лицу, телепорты (жемчуг) скользят вместо прыжка."],
"module.atmosphere": ["Atmosphäre", "Atmosphere", "Атмосфера", "Атмосфера"],
"desc.atmosphere": ["Tiefer Dunst über dem Boden und Sonnenstrahlen am Himmel.", "Low haze above the ground and sun rays in the sky.", "Низький серпанок над землею і сонячні промені.", "Низкая дымка над землёй и солнечные лучи."],
"module.camera": ["Kamera", "Camera", "Камера", "Камера"],
"desc.camera": ["Entfernung und Seitenversatz der dritten Person, auf Wunsch mit weichem Nachlauf.", "Third person distance and side offset, optionally with smooth follow.", "Відстань і зсув камери від третьої особи, за бажанням з плавним рухом.", "Расстояние и сдвиг камеры от третьего лица, по желанию с плавным следованием."],
"module.colorgrade": ["Farbkorrektur", "Color grading", "Корекція кольору", "Цветокоррекция"],
"desc.colorgrade": ["Belichtung, Kontrast, Sättigung, Lebendigkeit, Gamma, Temperatur, Tönung, Schärfe und Vignette.", "Exposure, contrast, saturation, vibrance, gamma, temperature, tint, sharpness and vignette.", "Експозиція, контраст, насиченість, яскравість, гамма, температура, відтінок, різкість і віньєтка.", "Экспозиция, контраст, насыщенность, сочность, гамма, температура, оттенок, резкость и виньетка."],
"module.cursor": ["Mauszeiger", "Cursor", "Курсор", "Курсор"],
"desc.cursor": ["Eigener Mauszeiger in allen Menüs: Pfeil, Punkt, Ring oder Kreuz.", "Your own cursor in all menus: arrow, dot, ring or cross.", "Власний курсор у всіх меню: стрілка, крапка, кільце чи хрест.", "Свой курсор во всех меню: стрелка, точка, кольцо или крест."],
"module.customfont": ["Eigene Schrift", "Custom font", "Власний шрифт", "Свой шрифт"],
"desc.customfont": ["Ersetzt die Schrift des Spiels durch die Schrift von Aetheris in gleicher Größe.", "Replaces the game font with the Aetheris font at the same size.", "Замінює шрифт гри шрифтом Aetheris того ж розміру.", "Заменяет шрифт игры шрифтом Aetheris того же размера."],
"module.deathcam": ["Todes-Kamera", "Death camera", "Камера смерті", "Камера смерти"],
"desc.deathcam": ["Nach dem Tod kreist die Kamera um deinen Körper, oben erscheint eine Plakette mit den Koordinaten.", "After death the camera circles your body and a banner with the coordinates appears.", "Після смерті камера кружляє навколо тіла, вгорі з'являється плашка з координатами.", "После смерти камера кружит вокруг тела, сверху появляется плашка с координатами."],
"deathcam.title": ["Gestorben", "You died", "Загинув", "Погиб"],
"module.deathmark": ["Todesmarke", "Death mark", "Мітка смерті", "Метка смерти"],
"desc.deathmark": ["Markiert, wo Spieler oder Mobs in deiner Nähe gestorben sind, mit schwebendem Kreuz.", "Marks where players or mobs near you died, with a floating cross.", "Позначає, де поруч загинули гравці чи моби, плаваючим хрестом.", "Отмечает, где рядом погибли игроки или мобы, парящим крестом."],
"module.fogglow": ["Nebel-Leuchten", "Fog glow", "Світний туман", "Светящийся туман"],
"desc.fogglow": ["Eigener Nebel nach Tiefe, helle Stellen glühen weich im Nebel.", "Your own depth fog where bright spots glow softly.", "Власний туман за глибиною, яскраві місця м'яко світяться.", "Свой туман по глубине, яркие места мягко светятся."],
"module.hiteffect": ["Treffer-Effekt", "Hit effect", "Ефект удару", "Эффект удара"],
"desc.hiteffect": ["Effekt am getroffenen Ziel: Blase, Kugel, Markierung, Spirale, Bruch, Schrumpfen oder Bildschirm-Shader.", "Effect on the hit target: bubble, sphere, marker, spiral, fracture, shrink or screen shader.", "Ефект на цілі: бульбашка, сфера, маркер, спіраль, тріщини, стискання чи шейдер.", "Эффект на цели: пузырь, сфера, маркер, спираль, трещины, сжатие или шейдер."],
"module.hotkeys": ["Hotkeys", "Hotkeys", "Гарячі клавіші", "Горячие клавиши"],
"desc.hotkeys": ["Liste aller Module mit eigener Taste und ob sie an sind.", "List of all modules with their own key and whether they're on.", "Список модулів із власною клавішею та їхній стан.", "Список модулей со своей клавишей и их состояние."],
"module.keysounds": ["Tastenklänge", "Key sounds", "Звуки клавіш", "Звуки клавиш"],
"desc.keysounds": ["Mechanische Tastatur- und Mausklänge beim Tippen und Klicken.", "Mechanical keyboard and mouse sounds when typing and clicking.", "Звуки механічної клавіатури й миші під час натискання.", "Звуки механической клавиатуры и мыши при нажатиях."],
"module.killspray": ["Kill-Spray", "Kill spray", "Спрей вбивства", "Спрей убийства"],
"desc.killspray": ["Sprüht ein Graffiti auf den Boden, wo dein Ziel gestorben ist.", "Sprays a graffiti on the ground where your target died.", "Розпилює графіті на землі, де загинула твоя ціль.", "Распыляет граффити на земле, где погибла твоя цель."],
"module.kithelper": ["Kit-Warnung", "Kit helper", "Перевірка кіта", "Проверка кита"],
"desc.kithelper": ["Warnt, wenn das Totem fehlt oder Goldäpfel, Perlen oder Tränke knapp werden.", "Warns when the totem is missing or golden apples, pearls or potions run low.", "Попереджає, коли немає тотема або закінчуються яблука, перлини чи зілля.", "Предупреждает, когда нет тотема или кончаются яблоки, жемчуг или зелья."],
"kithelper.totem": ["Kein Totem", "No totem", "Немає тотема", "Нет тотема"],
"kithelper.gapples": ["Goldäpfel: %s", "Golden apples: %s", "Яблука: %s", "Яблоки: %s"],
"kithelper.pearls": ["Perlen: %s", "Pearls: %s", "Перлини: %s", "Жемчуг: %s"],
"kithelper.potions": ["Keine Tränke", "No potions", "Немає зілль", "Нет зелий"],
"module.notifications": ["Benachrichtigungen", "Notifications", "Сповіщення", "Уведомления"],
"desc.notifications": ["Kurze Karte unten rechts, wenn du ein Modul per Taste umschaltest.", "A short card at the bottom right when you toggle a module with its key.", "Коротка картка внизу праворуч, коли перемикаєш модуль клавішею.", "Короткая карточка справа снизу, когда переключаешь модуль клавишей."],
"notifications.on": ["an", "on", "увімк.", "вкл."],
"notifications.off": ["aus", "off", "вимк.", "выкл."],
"module.picture": ["Bild über dem Kopf", "Picture", "Картинка над головою", "Картинка над головой"],
"desc.picture": ["Ein Bild schwebt über deinem Kopf (oder über Freunden); eigene PNGs aus whitevisuals/pictures.", "A picture floats above your head (or friends); your own PNGs from whitevisuals/pictures.", "Картинка над головою (або над друзями); свої PNG з whitevisuals/pictures.", "Картинка над головой (или над друзьями); свои PNG из whitevisuals/pictures."],
"module.playtime": ["Spielzeit", "Play time", "Час гри", "Время игры"],
"desc.playtime": ["Wie lange du schon spielst, dazu die Uhrzeit.", "How long you've been playing, plus the time of day.", "Скільки ти вже граєш, і поточний час.", "Сколько ты уже играешь, и текущее время."],
"module.wetworld": ["Nasse Welt", "Wet world", "Мокрий світ", "Мокрый мир"],
"desc.wetworld": ["Nasse Böden spiegeln die Umgebung, Regen kräuselt die Pfützen, beim Laufen spritzt es.", "Wet ground reflects its surroundings, rain ripples the puddles, walking splashes.", "Мокра земля відбиває оточення, дощ брижить калюжі, кроки розбризкують.", "Мокрая земля отражает окружение, дождь рябит лужи, шаги разбрызгивают."],
# Optionen
"option.activity": ["Wasser-Bewegung", "Water activity", "Рух води", "Движение воды"],
"option.allkeys": ["Alle Tasten", "All keys", "Усі клавіші", "Все клавиши"],
"option.angle": ["Ausschlag", "Angle", "Кут", "Угол"],
"option.animalpha": ["Blinken", "Animated alpha", "Мерехтіння", "Мерцание"],
"option.animspeed": ["Tempo der Animation", "Animation speed", "Швидкість анімації", "Скорость анимации"],
"option.animstrength": ["Stärke der Animation", "Animation strength", "Сила анімації", "Сила анимации"],
"option.banner": ["Plakette", "Banner", "Плашка", "Плашка"],
"option.boost": ["Verstärkung", "Amplification", "Підсилення", "Усиление"],
"option.bossbar": ["Bossleisten", "Boss bars", "Смуги босів", "Полосы боссов"],
"option.breakparticles": ["Abbau-Partikel", "Break particles", "Частинки руйнування", "Частицы ломания"],
"option.clock": ["Uhrzeit", "Clock", "Годинник", "Часы"],
"option.crit": ["Krit hervorheben", "Highlight crits", "Виділяти крити", "Выделять криты"],
"option.critcolor": ["Farbe bei Krit", "Crit colour", "Колір криту", "Цвет крита"],
"option.critsonly": ["Nur bei Krit", "Crits only", "Лише крити", "Только криты"],
"option.delay": ["Verzögerung (ms)", "Delay (ms)", "Затримка (мс)", "Задержка (мс)"],
"option.display": ["Zeigen für", "Show for", "Показувати для", "Показывать для"],
"option.distortion": ["Verzerrung", "Distortion", "Спотворення", "Искажение"],
"option.dynamic": ["Dynamisch", "Dynamic", "Динамічний", "Динамический"],
"option.dynamicfov": ["Dynamisches Sichtfeld", "Dynamic FOV", "Динамічне поле зору", "Динамический FOV"],
"option.expansion": ["Ausdehnung", "Expansion strength", "Розширення", "Расширение"],
"option.exposure": ["Belichtung", "Exposure", "Експозиція", "Экспозиция"],
"option.gamma": ["Gamma", "Gamma", "Гамма", "Гамма"],
"option.gap": ["Lücke", "Gap", "Проміжок", "Зазор"],
"option.gapples": ["Goldäpfel", "Golden apples", "Золоті яблука", "Золотые яблоки"],
"option.glowsize": ["Größe des Scheins", "Glow size", "Розмір сяйва", "Размер свечения"],
"option.ground": ["Auf dem Boden", "On ground", "На землі", "На земле"],
"option.hands": ["In der Hand anderer", "In others' hands", "У руках інших", "В руках других"],
"option.hazecolor": ["Farbe des Dunstes", "Haze colour", "Колір серпанку", "Цвет дымки"],
"option.holograms": ["Hologramme", "Holograms", "Голограми", "Голограммы"],
"option.hover": ["Farbe auf Wesen", "Colour on entities", "Колір на істотах", "Цвет на существах"],
"option.hovercolor": ["Farbe auf Wesen", "Hover colour", "Колір наведення", "Цвет наведения"],
"option.image": ["Bild", "Picture", "Картинка", "Картинка"],
"option.itemsize": ["Größe des Gegenstands", "Item size", "Розмір предмета", "Размер предмета"],
"option.keyboard": ["Tastatur", "Keyboard", "Клавіатура", "Клавиатура"],
"option.lava": ["Lava", "Lava", "Лава", "Лава"],
"option.links": ["Links ausblenden", "Hide links", "Ховати посилання", "Скрывать ссылки"],
"option.magma": ["Magma und Öfen", "Magma and furnaces", "Магма й печі", "Магма и печи"],
"option.message": ["Nachricht", "Message", "Повідомлення", "Сообщение"],
"option.mingapples": ["Mindestens Goldäpfel", "Minimum golden apples", "Мінімум яблук", "Минимум яблок"],
"option.minpearls": ["Mindestens Perlen", "Minimum pearls", "Мінімум перлин", "Минимум жемчуга"],
"option.mouse": ["Maus", "Mouse", "Миша", "Мышь"],
"option.nomobs": ["Keine Mobs", "No mobs", "Без мобів", "Без мобов"],
"option.onhit": ["Bei Treffer", "On hit", "При ударі", "При ударе"],
"option.onkill": ["Nach Kill", "After kill", "Після вбивства", "После убийства"],
"option.onlyhit": ["Nur bei Treffer", "Only on hit", "Лише при ударі", "Только при ударе"],
"option.ontotem": ["Beim Totem-Pop", "On totem pop", "При знятті тотема", "При сносе тотема"],
"option.onwalk": ["Beim Laufen", "While walking", "Під час ходьби", "При ходьбе"],
"option.outline": ["Umrissstärke", "Outline width", "Товщина контуру", "Толщина контура"],
"option.palette": ["Farbschema", "Palette", "Палітра", "Палитра"],
"option.pearls": ["Perlen", "Pearls", "Перлини", "Жемчуг"],
"option.perspective": ["F5 weich", "Smooth F5", "Плавний F5", "Плавный F5"],
"option.physics": ["Physik (fallen)", "Physics (fall)", "Фізика (падіння)", "Физика (падение)"],
"option.players": ["Spieler", "Players", "Гравці", "Игроки"],
"option.playersonly": ["Nur Spieler", "Players only", "Лише гравці", "Только игроки"],
"option.potions": ["Tränke", "Potions", "Зілля", "Зелья"],
"option.pvp": ["Im Kampf: Verlassen bestätigen", "In combat: confirm leaving", "У бою: підтверджувати вихід", "В бою: подтверждать выход"],
"option.quality": ["Qualität", "Quality", "Якість", "Качество"],
"option.rain": ["Regen und Schnee", "Rain and snow", "Дощ і сніг", "Дождь и снег"],
"option.rainbow": ["Regenbogen", "Rainbow", "Веселка", "Радуга"],
"option.rainbowspeed": ["Tempo des Regenbogens", "Rainbow speed", "Швидкість веселки", "Скорость радуги"],
"option.rainonly": ["Nur bei Regen", "Only during rain", "Лише в дощ", "Только в дождь"],
"option.randomcolor": ["Zufällige Farben", "Random colour", "Випадкові кольори", "Случайные цвета"],
"option.raycolor": ["Farbe der Strahlen", "Ray colour", "Колір променів", "Цвет лучей"],
"option.rays": ["Sonnenstrahlen", "Sun rays", "Сонячні промені", "Солнечные лучи"],
"option.scoreboard": ["Scoreboard", "Scoreboard", "Скорборд", "Скорборд"],
"option.shaderduration": ["Dauer des Shaders (ms)", "Shader duration (ms)", "Тривалість шейдера (мс)", "Длительность шейдера (мс)"],
"option.shaderradius": ["Radius des Shaders", "Shader radius", "Радіус шейдера", "Радиус шейдера"],
"option.shaderstyle": ["Shader-Stil", "Shader style", "Стиль шейдера", "Стиль шейдера"],
"option.shadows": ["Schatten", "Shadows", "Тіні", "Тени"],
"option.sharpness": ["Schärfe", "Sharpness", "Різкість", "Резкость"],
"option.smoke": ["Rauch", "Smoke", "Дим", "Дым"],
"option.smoothspeed": ["Tempo des Nachlaufs", "Smoothing speed", "Швидкість плавності", "Скорость плавности"],
"option.splashes": ["Spritzer beim Laufen", "Walking splashes", "Бризки при ходьбі", "Брызги при ходьбе"],
"option.switch": ["Schalter", "Switch", "Перемикач", "Переключатель"],
"option.temperature": ["Temperatur", "Temperature", "Температура", "Температура"],
"option.throwables": ["Schneebälle und Eier", "Snowballs and eggs", "Сніжки й яйця", "Снежки и яйца"],
"option.titles": ["Titel", "Titles", "Заголовки", "Заголовки"],
"option.totems": ["Totems", "Totems", "Тотеми", "Тотемы"],
"option.vibrance": ["Lebendigkeit", "Vibrance", "Соковитість", "Сочность"],
"option.vignette": ["Vignette", "Vignette", "Віньєтка", "Виньетка"],
"option.visibility": ["Sichtbar von", "Visible from", "Видно від", "Видно от"],
"option.walkamount": ["Menge beim Laufen", "Amount when walking", "Кількість при ходьбі", "Количество при ходьбе"],
"option.waterfog": ["Nebel im Wasser", "Fog in water", "Туман у воді", "Туман в воде"],
"option.wavestrength": ["Wellenstärke", "Wave strength", "Сила хвилі", "Сила волны"],
"option.weight": ["Schriftstärke", "Weight", "Товщина", "Толщина"],
"option.wetness": ["Nässe", "Wetness", "Вологість", "Влажность"],
"option.worldtint": ["Farbe der Welt", "World colour", "Колір світу", "Цвет мира"],
"option.worldtintstrength": ["Stärke der Weltfarbe", "World colour strength", "Сила кольору світу", "Сила цвета мира"],
"option.xp": ["Erfahrungsfläschchen", "Bottles o' enchanting", "Пляшечки досвіду", "Пузырьки опыта"],
}
T.update({"whitevisuals." + k: v for k, v in T2.items()})

# v0.3.8: weitere Dimasik-Unterpunkte
T3 = {
"choice.ash": ["Asche", "Ash", "Попіл", "Пепел"],
"choice.black": ["Schwarz ABS", "Black ABS", "Чорні ABS", "Чёрные ABS"],
"choice.blackpbt": ["Schwarz PBT", "Black PBT", "Чорні PBT", "Чёрные PBT"],
"choice.blue": ["Blau ABS", "Blue ABS", "Сині ABS", "Синие ABS"],
"choice.blue2": ["Blau ABS 2", "Blue ABS 2", "Сині ABS 2", "Синие ABS 2"],
"choice.brown": ["Braun ABS", "Brown ABS", "Коричневі ABS", "Коричневые ABS"],
"choice.brownpbt": ["Braun PBT", "Brown PBT", "Коричневі PBT", "Коричневые PBT"],
"choice.red": ["Rot ABS", "Red ABS", "Червоні ABS", "Красные ABS"],
"choice.burn": ["Brennen", "Burn", "Горіння", "Горение"],
"choice.circle2": ["Doppelring", "Circle 2", "Подвійне коло", "Двойной круг"],
"choice.cloudnebula": ["Wolken-Nebel", "Cloud nebula", "Хмарна туманність", "Облачная туманность"],
"choice.cloudyhorizon": ["Wolkenhorizont", "Cloudy horizon", "Хмарний горизонт", "Облачный горизонт"],
"choice.crescent": ["Mondsichel", "Crescent", "Півмісяць", "Полумесяц"],
"choice.cubeburst": ["Würfel-Explosion", "Cube explosion", "Вибух кубів", "Взрыв кубов"],
"choice.cycle": ["Zyklus", "Cycle", "Цикл", "Цикл"],
"choice.dash": ["Striche", "Dash", "Риски", "Штрихи"],
"choice.explode": ["Explosion", "Explosion", "Вибух", "Взрыв"],
"choice.first": ["Erste Farbe", "First colour", "Перший колір", "Первый цвет"],
"choice.second": ["Zweite Farbe", "Second colour", "Другий колір", "Второй цвет"],
"choice.flexible": ["Flexibel", "Flexible", "Гнучке", "Гибкий"],
"choice.frag": ["Frag", "Frag", "Фраг", "Фраг"],
"choice.ghosts2": ["Geister 2", "Ghosts 2", "Привиди 2", "Призраки 2"],
"choice.ghosts3": ["Geister 3", "Ghosts 3", "Привиди 3", "Призраки 3"],
"choice.glows": ["Leuchten", "Glow", "Сяйво", "Свечение"],
"choice.juice": ["Saft", "Juice", "Сік", "Сок"],
"choice.leeches": ["Egel", "Leeches", "П'явки", "Пиявки"],
"choice.length": ["Nach Länge", "By length", "За довжиною", "По длине"],
"choice.name": ["Nach Name", "By name", "За назвою", "По названию"],
"choice.moonlit": ["Mondnacht", "Moonlit night", "Місячна ніч", "Лунная ночь"],
"choice.origin": ["Ursprung", "Origin", "Початок", "Исток"],
"choice.pearl": ["Perlmutt", "Pearl", "Перламутр", "Перламутр"],
"choice.ribbons": ["Bänder", "Ribbons", "Стрічки", "Ленты"],
"choice.short": ["Verkürzt", "Shortened", "Скорочено", "Укороченный"],
"choice.stars2": ["Sterne 2", "Stars 2", "Зірки 2", "Звёзды 2"],
"choice.text": ["Text", "Text", "Текст", "Текст"],
"choice.type1": ["Typ 1", "Type 1", "Тип 1", "Тип 1"],
"choice.type2": ["Typ 2", "Type 2", "Тип 2", "Тип 2"],
"module.arraylist": ["Modulliste", "Array list", "Список модулів", "Список модулей"],
"desc.arraylist": ["Alle eingeschalteten Module am Rand, nach Länge oder Name sortiert; gleiten herein und hinaus.", "All enabled modules at the screen edge, sorted by length or name; they slide in and out.", "Усі увімкнені модулі збоку, за довжиною чи назвою; виїжджають і ховаються.", "Все включённые модули сбоку, по длине или названию; выезжают и прячутся."],
"module.handtrail": ["Hand-Spur", "Hand trail", "Слід руки", "След руки"],
"desc.handtrail": ["Licht folgt deiner Hand beim Schlagen und Essen: als Linie, Energie oder Band.", "Light follows your hand when hitting and eating: as a line, energy or ribbon.", "Світло тягнеться за рукою при ударі та їжі: лінією, енергією чи стрічкою.", "Свет тянется за рукой при ударе и еде: линией, энергией или лентой."],
"option.alpha": ["Deckkraft", "Opacity", "Непрозорість", "Непрозрачность"],
"option.appear": ["Erscheinen (ms)", "Appear time (ms)", "Поява (мс)", "Появление (мс)"],
"option.disappear": ["Verblassen (ms)", "Disappear time (ms)", "Зникнення (мс)", "Исчезновение (мс)"],
"option.background": ["Hintergrund", "Background", "Фон", "Фон"],
"option.cloudamount": ["Wolkenmenge", "Cloud amount", "Кількість хмар", "Количество облаков"],
"option.cloudquality": ["Wolkenqualität", "Cloud quality", "Якість хмар", "Качество облаков"],
"option.clouds": ["Eigene Wolken", "Own clouds", "Власні хмари", "Свои облака"],
"option.cloudspeed": ["Wolkentempo", "Cloud speed", "Швидкість хмар", "Скорость облаков"],
"option.coloroffset": ["Farbversatz", "Colour offset", "Зсув кольору", "Сдвиг цвета"],
"option.cool": ["Kühle Tönung", "Cool tint", "Холодний відтінок", "Холодный оттенок"],
"option.warm": ["Warme Tönung", "Warm tint", "Теплий відтінок", "Тёплый оттенок"],
"option.cubic": ["Kubische Beschleunigung", "Cubic acceleration", "Кубічне прискорення", "Кубическое ускорение"],
"option.cycle": ["Minuten je Tag", "Minutes per day", "Хвилин на день", "Минут на день"],
"option.fallspeed": ["Fallgeschwindigkeit", "Fall speed", "Швидкість падіння", "Скорость падения"],
"option.filings": ["Tempo der Egel", "Leech speed", "Швидкість п'явок", "Скорость пиявок"],
"option.flicker": ["Flackern", "Flicker", "Мерехтіння", "Мерцание"],
"option.glare": ["Glanz", "Glare", "Відблиск", "Блик"],
"option.glowheight": ["Höhe des Scheins", "Glow height", "Висота сяйва", "Высота свечения"],
"option.glowopacity": ["Deckkraft des Scheins", "Glow opacity", "Непрозорість сяйва", "Непрозрачность свечения"],
"option.glowing": ["Leuchten (Server)", "Glowing (server)", "Світіння (сервер)", "Свечение (сервер)"],
"option.glowtype": ["Art des Scheins", "Glow type", "Тип сяйва", "Тип свечения"],
"option.groundsize": ["Größe am Boden", "Ground effect size", "Розмір на землі", "Размер на земле"],
"option.groundtime": ["Dauer am Boden (ms)", "Ground effect duration (ms)", "Тривалість на землі (мс)", "Длительность на земле (мс)"],
"option.horizon": ["Horizont-Tönung", "Horizon tint", "Відтінок горизонту", "Оттенок горизонта"],
"option.idleamount": ["Menge im Stand", "Amount when idle", "Кількість у спокої", "Количество в покое"],
"option.lightning": ["Blitze", "Lightning", "Блискавки", "Молнии"],
"option.lightningcount": ["Blitze gleichzeitig", "Lightning count", "Кількість блискавок", "Количество молний"],
"option.lightningspeed": ["Häufigkeit der Blitze", "Lightning frequency", "Частота блискавок", "Частота молний"],
"option.listoffset": ["Versatz von Tab-Liste und Bossleiste", "Offset for player list and boss bar", "Зсув списку гравців і смуги боса", "Сдвиг списка игроков и полосы босса"],
"option.maps": ["Karten in Rahmen", "Maps in frames", "Мапи в рамках", "Карты в рамках"],
"option.markersize": ["Größe der Markierung", "Marker size", "Розмір маркера", "Размер маркера"],
"option.maxsources": ["Höchstens Quellen", "Max heat sources", "Макс. джерел", "Макс. источников"],
"option.moonhaze": ["Mond-Dunst", "Moon haze", "Місячний серпанок", "Лунная дымка"],
"option.nighthaze": ["Nacht-Dunst", "Night haze", "Нічний серпанок", "Ночная дымка"],
"option.oneat": ["Beim Essen", "When eating", "Під час їжі", "При еде"],
"option.onidle": ["Im Stand", "When idle", "У спокої", "В покое"],
"option.outlineopacity": ["Deckkraft der Umrisse", "Outline opacity", "Непрозорість контуру", "Непрозрачность контура"],
"option.padding": ["Abstand zum Kopf", "Padding", "Відступ від голови", "Отступ от головы"],
"option.radius2": ["Radius des inneren Rings", "Circle 2 radius", "Радіус внутрішнього кола", "Радиус внутреннего круга"],
"option.raincolor": ["Regenfarbe", "Rain colour", "Колір дощу", "Цвет дождя"],
"option.snowcolor": ["Schneefarbe", "Snow colour", "Колір снігу", "Цвет снега"],
"option.rainsounds": ["Regengeräusche", "Rain sounds", "Звуки дощу", "Звуки дождя"],
"option.rainvolume": ["Lautstärke des Regens", "Rain volume", "Гучність дощу", "Громкость дождя"],
"option.removeclouds": ["Wolken des Spiels aus", "Remove clouds", "Прибрати хмари", "Убрать облака"],
"option.ring": ["Ring", "Ring", "Кільце", "Кольцо"],
"option.ringcolor": ["Farbe des Rings", "Ring colour", "Колір кільця", "Цвет кольца"],
"option.ringglow": ["Schein des Rings", "Ring glow", "Сяйво кільця", "Свечение кольца"],
"option.ringradius": ["Radius des Rings", "Ring radius", "Радіус кільця", "Радиус кольца"],
"option.ringtime": ["Dauer des Rings (ms)", "Ring time (ms)", "Час кільця (мс)", "Время кольца (мс)"],
"option.rise": ["Aufsteigen", "Rise", "Підйом", "Подъём"],
"option.scaleanim": ["Größen-Animation", "Scale animation", "Анімація розміру", "Анимация размера"],
"option.slash": ["Schnitt", "Slash", "Розріз", "Разрез"],
"option.slashsize": ["Größe des Schnitts", "Slash size", "Розмір розрізу", "Размер разреза"],
"option.slashtime": ["Dauer des Schnitts (ms)", "Slash time (ms)", "Час розрізу (мс)", "Время разреза (мс)"],
"option.sort": ["Sortierung", "Sort", "Сортування", "Сортировка"],
"option.splashstrength": ["Stärke der Spritzer", "Splash strength", "Сила бризок", "Сила брызг"],
"option.sunglow": ["Hof um die Sonne", "Sun glow", "Ореол сонця", "Ореол солнца"],
"option.tablist": ["Tab-Liste", "Player list", "Список гравців", "Список игроков"],
"option.thunder": ["Donner", "Thunder sounds", "Грім", "Гром"],
"option.thundervolume": ["Lautstärke des Donners", "Thunder volume", "Гучність грому", "Громкость грома"],
"option.trail": ["Schweiflänge", "Trail length", "Довжина сліду", "Длина следа"],
"option.turbulence": ["Turbulenz", "Turbulence", "Турбулентність", "Турбулентность"],
"option.wavecolor": ["Farbe der Welle", "Wave colour", "Колір хвилі", "Цвет волны"],
"option.wavelife": ["Dauer der Wellen (s)", "Wave lifetime (s)", "Час хвиль (с)", "Время волн (с)"],
"option.winddir": ["Windrichtung", "Wind direction", "Напрям вітру", "Направление ветра"],
"option.windspeed": ["Windstärke", "Wind speed", "Сила вітру", "Сила ветра"],
}
T.update({"whitevisuals." + k: v for k, v in T3.items()})

T.update({
    "whitevisuals.module.killedit": ["Kill-Edit", "Kill edit", "Кіл-едіт", "Кил-эдит"],
    "whitevisuals.desc.killedit": ["Nach einem Kill ein kurzer Moment wie in einem Anime-Edit: Schwarz-Weiß mit Akzentfarbe, Zoom auf den Takt, großer Text und düsterer Phonk.",
        "After a kill, a short moment like an anime edit: black and white with an accent colour, zoom on the beat, big text and dark phonk.",
        "Після вбивства — короткий момент як в аніме-едіті: чорно-біле з акцентним кольором, зум у такт, великий текст і темний фонк.",
        "После убийства — короткий момент как в аниме-эдите: чёрно-белое с акцентным цветом, зум в такт, крупный текст и мрачный фонк."],
    "whitevisuals.killedit.eliminated": ["Ausgeschaltet", "Eliminated", "Знищено", "Уничтожен"],
    "whitevisuals.choice.eliminated": ["„Ausgeschaltet“", "“Eliminated”", "«Знищено»", "«Уничтожен»"],
    "whitevisuals.choice.both": ["Beides", "Both", "Обидва", "Оба"],
    "whitevisuals.choice.none": ["Kein Text", "No text", "Без тексту", "Без текста"],
    "whitevisuals.option.text": ["Text", "Text", "Текст", "Текст"],
    "whitevisuals.option.zoom": ["Zoom-Stoß", "Zoom punch", "Ривок зуму", "Рывок зума"],
})

T.update({f"whitevisuals.{k}": v for k, v in {
    "module.nosky": ["No Sky", "No Sky", "Без неба", "Без неба"],
    "desc.nosky": ["Räumt den Himmel auf: Wolken weg (auch die von Complementary), auf Wunsch auch Sonne, Mond, Sterne und Abendrot.",
        "Clears the sky: no clouds (Complementary clouds too), and optionally no sun, moon, stars or sunset glow.",
        "Прибирає небо: без хмар (і хмар Complementary), за бажанням також без сонця, місяця, зірок і заграви.",
        "Убирает небо: без облаков (и облаков Complementary), по желанию также без солнца, луны, звёзд и заката."],
    "option.noclouds": ["Keine Wolken", "No clouds", "Без хмар", "Без облаков"],
    "option.nosun": ["Keine Sonne", "No sun", "Без сонця", "Без солнца"],
    "option.nomoon": ["Kein Mond", "No moon", "Без місяця", "Без луны"],
    "option.nostars": ["Keine Sterne", "No stars", "Без зірок", "Без звёзд"],
    "option.nosunset": ["Kein Abendrot", "No sunset glow", "Без заграви", "Без заката"],
    "module.widgets": ["Widgets", "Widgets", "Віджети", "Виджеты"],
    "desc.widgets": ["Kleine Anzeigen: Ziel-Bogen mit Fortschritt, dazu Tage der Welt, Sitzungszeit und FPS als Plaketten.",
        "Small displays: a goal arc with progress, plus world days, session time and FPS as badges.",
        "Маленькі показники: дуга цілі з прогресом, а також дні світу, час сесії та FPS як плашки.",
        "Маленькие показатели: дуга цели с прогрессом, а также дни мира, время сессии и FPS как плашки."],
    "module.totemskin": ["Totem-Design", "Totem design", "Дизайн тотема", "Дизайн тотема"],
    "desc.totemskin": ["Eigene Figuren für dein Totem der Unsterblichkeit: Sonnenbrille, Mono, Neon, Kristall, Königlich, Geist, Pixel. Nur für dich sichtbar.",
        "Own figures for your Totem of Undying: shades, mono, neon, crystal, royal, ghost, pixel. Only visible to you.",
        "Власні фігурки для твого тотема безсмертя: окуляри, моно, неон, кристал, королівський, привид, піксель. Бачиш лише ти.",
        "Свои фигурки для твоего тотема бессмертия: очки, моно, неон, кристалл, королевский, призрак, пиксель. Видишь только ты."],
    "module.handskin": ["Hand-Look", "Hand look", "Вигляд руки", "Вид руки"],
    "desc.handskin": ["Handschuhe, Rüstung oder Ärmel über deinem Arm in der Ich-Ansicht; dein Skin bleibt darunter.",
        "Gloves, armour or sleeves over your arm in first person; your skin stays underneath.",
        "Рукавички, броня чи рукави поверх руки від першої особи; скін лишається під ними.",
        "Перчатки, броня или рукава поверх руки от первого лица; скин остаётся под ними."],
    "widgets.xp": ["Erfahrung", "Experience", "Досвід", "Опыт"],
    "widgets.durability": ["Haltbarkeit", "Durability", "Міцність", "Прочность"],
    "widgets.day": ["Welttage", "World days", "Дні світу", "Дни мира"],
    "widgets.blocks": ["Abgebaute Blöcke", "Blocks mined", "Видобуті блоки", "Добытые блоки"],
    "widgets.hits": ["Treffer", "Hits", "Удари", "Удары"],
    "widgets.health": ["Leben", "Health", "Здоров'я", "Здоровье"],
    "widgets.daycount": ["%s Tage", "%s Days", "%s днів", "%s дней"],
    "choice.amethyst": ["Amethyst", "Amethyst", "Аметист", "Аметист"],
    "choice.apple": ["Äpfel", "Apples", "Яблука", "Яблоки"],
    "choice.aqua": ["Aqua", "Aqua", "Аква", "Аква"],
    "choice.armored": ["Eisen-Rüstung", "Iron armour", "Залізна броня", "Железная броня"],
    "choice.beacon": ["Lichtsäule", "Beacon", "Світловий стовп", "Световой столб"],
    "choice.block": ["Ganzer Block", "Whole block", "Увесь блок", "Весь блок"],
    "choice.blocks": ["Abgebaute Blöcke", "Blocks mined", "Видобуті блоки", "Добытые блоки"],
    "choice.bubblegum": ["Kaugummi", "Bubblegum", "Жуйка", "Жвачка"],
    "choice.clean": ["Klar", "Clean", "Чисто", "Чисто"],
    "choice.column": ["Spalte", "Column", "Стовпчик", "Столбец"],
    "choice.dotted": ["Punkte", "Dotted", "Крапки", "Точки"],
    "choice.drumstick": ["Keulen", "Drumsticks", "Ніжки", "Ножки"],
    "choice.durability": ["Haltbarkeit", "Durability", "Міцність", "Прочность"],
    "choice.face": ["Nur angesehene Seite", "Looked-at face only", "Лише грань під прицілом", "Только грань под прицелом"],
    "choice.fingerless": ["Fingerlos", "Fingerless", "Без пальців", "Без пальцев"],
    "choice.gem": ["Edelsteine", "Gems", "Самоцвіти", "Самоцветы"],
    "choice.gloves": ["Handschuhe", "Gloves", "Рукавички", "Перчатки"],
    "choice.hidden": ["Aus", "Hidden", "Сховано", "Скрыто"],
    "choice.hits": ["Treffer", "Hits", "Удари", "Удары"],
    "choice.ice": ["Eisärmel", "Ice sleeve", "Крижаний рукав", "Ледяной рукав"],
    "choice.pastel": ["Pastell", "Pastel", "Пастель", "Пастель"],
    "choice.pixel": ["Pixel", "Pixel", "Піксель", "Пиксель"],
    "choice.row": ["Reihe", "Row", "Ряд", "Ряд"],
    "choice.shades": ["Sonnenbrille", "Shades", "Окуляри", "Очки"],
    "choice.sleeve": ["Weißer Ärmel", "White sleeve", "Білий рукав", "Белый рукав"],
    "choice.striped": ["Streifen", "Striped", "Смужки", "Полоски"],
    "choice.totemling": ["Mini-Totem", "Totemling", "Міні-тотем", "Мини-тотем"],
    "choice.vine": ["Ranke", "Vine", "Ліана", "Лиана"],
    "option.days": ["Welttage", "World days", "Дні світу", "Дни мира"],
    "option.foodicon": ["Hunger-Symbol", "Hunger icon", "Іконка голоду", "Иконка голода"],
    "option.fps": ["FPS", "FPS", "FPS", "FPS"],
    "option.frame": ["Rahmenfarbe", "Frame colour", "Колір рамки", "Цвет рамки"],
    "option.gauge": ["Ziel-Bogen", "Goal arc", "Дуга цілі", "Дуга цели"],
    "option.goal": ["Ziel", "Goal", "Ціль", "Цель"],
    "option.head": ["Gesicht neben der Leiste", "Face next to the bar", "Обличчя біля панелі", "Лицо рядом с панелью"],
    "option.held": ["Gegenstand in der Hand", "Held item", "Предмет у руці", "Предмет в руке"],
    "option.layout": ["Anordnung", "Layout", "Розташування", "Расположение"],
    "option.session": ["Sitzungszeit", "Session time", "Час сесії", "Время сессии"],
    "option.source": ["Quelle", "Source", "Джерело", "Источник"],
    "option.xpcolor": ["Erfahrung Farbe", "XP colour", "Колір досвіду", "Цвет опыта"],
    "option.xpcolor2": ["Erfahrung Farbe 2", "XP colour 2", "Колір досвіду 2", "Цвет опыта 2"],
}.items()})

# Fadenkreuz-Nachladen, Handspur-Partikel, neue Wurf-Spuren und Schwert-Designs
T.update({
    "whitevisuals.option.reload": ["Nachladen anzeigen", "Show reload", "Показувати перезарядку", "Показывать перезарядку"],
    "whitevisuals.option.reloadstyle": ["Nachladen-Stil", "Reload style", "Стиль перезарядки", "Стиль перезарядки"],
    "whitevisuals.option.reloadcolor": ["Nachladen-Farbe", "Reload colour", "Колір перезарядки", "Цвет перезарядки"],
    "whitevisuals.option.reloadsize": ["Nachladen-Größe", "Reload size", "Розмір перезарядки", "Размер перезарядки"],
    "whitevisuals.option.reloadthick": ["Nachladen-Dicke", "Reload thickness", "Товщина перезарядки", "Толщина перезарядки"],
    "whitevisuals.option.reloadready": ["Aufblitzen wenn bereit", "Flash when ready", "Спалах, коли готово", "Вспышка, когда готово"],
    "whitevisuals.choice.sides": ["Klammern", "Brackets", "Дужки", "Скобки"],
    "whitevisuals.option.handsparks": ["Partikel", "Particles", "Частинки", "Частицы"],
    "whitevisuals.option.sparkstyle": ["Partikel-Art", "Particle type", "Вид частинок", "Вид частиц"],
    "whitevisuals.option.sparkamount": ["Partikel-Menge (%)", "Particle amount (%)", "Кількість частинок (%)", "Количество частиц (%)"],
    "whitevisuals.choice.glitter": ["Glitzer", "Glitter", "Блискітки", "Блёстки"],
    "whitevisuals.choice.fairy": ["Feenstaub", "Fairy dust", "Пил феї", "Пыльца феи"],
    "whitevisuals.choice.electric": ["Strom", "Electric", "Струм", "Ток"],
    "whitevisuals.choice.cosmos": ["Kosmos", "Cosmos", "Космос", "Космос"],
    "whitevisuals.choice.onyx": ["Onyx", "Onyx", "Онікс", "Оникс"],
    "whitevisuals.choice.venom": ["Gift", "Venom", "Отрута", "Яд"],
    "whitevisuals.choice.synth": ["Synthwave", "Synthwave", "Синтвейв", "Синтвейв"],
    "whitevisuals.choice.ruby": ["Rubin", "Ruby", "Рубін", "Рубин"],
    "whitevisuals.choice.azure": ["Saphir", "Sapphire", "Сапфір", "Сапфир"],
    "whitevisuals.choice.midas": ["Midas", "Midas", "Мідас", "Мидас"],
    "whitevisuals.choice.ivory": ["Elfenbein", "Ivory", "Слонова кістка", "Слоновая кость"],
})

# Kürzere Modulnamen, damit sie in die Zeile des Menüs passen
T.update({
    "whitevisuals.choice.flames": ["Flammen", "Flames", "Полум'я", "Пламя"],
    "whitevisuals.choice.swords": ["Schwerter", "Swords", "Мечі", "Мечи"],
    "whitevisuals.choice.twinkles": ["Funkeln", "Twinkles", "Мерехтіння", "Мерцание"],
    "whitevisuals.option.auraradius": ["Aura-Radius", "Aura radius", "Радіус аури", "Радиус ауры"],
    "whitevisuals.option.rim": ["Farbiger Rand", "Coloured rim", "Кольоровий край", "Цветной край"],
    "whitevisuals.option.sparks": ["Blitze", "Sparks", "Іскри", "Искры"],
    "whitevisuals.option.spawnrate": ["Spawnrate (%)", "Spawn rate (%)", "Частота появи (%)", "Частота появления (%)"],
    "whitevisuals.option.whirlduration": ["Wirbel-Dauer (ms)", "Whirl duration (ms)", "Тривалість вихору (мс)", "Длительность вихря (мс)"],
    "whitevisuals.option.whirlcolor": ["Wirbel-Farbe", "Whirl colour", "Колір вихору", "Цвет вихря"],
    "whitevisuals.option.whirlsize": ["Wirbel-Größe", "Whirl size", "Розмір вихору", "Размер вихря"],
    "whitevisuals.option.whirlarms": ["Wirbel-Arme", "Whirl arms", "Промені вихору", "Лучи вихря"],
    "whitevisuals.option.whirlspeed": ["Wirbel-Tempo", "Whirl speed", "Швидкість вихору", "Скорость вихря"],
    "whitevisuals.choice.onhit": ["Nur beim Schlag", "Only on hit", "Лише при ударі", "Только при ударе"],
    "whitevisuals.option.crystals": ["Anzahl Kristalle", "Crystal count", "Кількість кристалів", "Количество кристаллов"],
    "whitevisuals.option.crystalstyle": ["Kristall-Stil", "Crystal style", "Стиль кристалів", "Стиль кристаллов"],
    "whitevisuals.option.whirl": ["Wirbel", "Whirl", "Вихор", "Вихрь"],
    "whitevisuals.option.heat": ["Lava-Flimmern", "Lava haze", "Лавове марево", "Лавовое марево"],
    "whitevisuals.option.heatstrength": ["Stärke Flimmern", "Haze strength", "Сила марева", "Сила марева"],
    "whitevisuals.option.emptycolor": ["Farbe leer", "Empty colour", "Колір порожніх", "Цвет пустых"],
    "whitevisuals.option.absorbcolor": ["Farbe Absorption", "Absorption colour", "Колір поглинання", "Цвет поглощения"],
    "whitevisuals.option.lowpulse": ["Pulsieren bei wenig Leben", "Pulse at low health", "Пульс при малому здоров'ї", "Пульс при малом здоровье"],
    "whitevisuals.module.statusbars": ["Lebensleisten", "Health bars", "Смуги здоров'я", "Полоски здоровья"],
    "whitevisuals.module.nea": ["NE Animations", "NE Animations", "NE Animations", "NE Animations"],
    "whitevisuals.module.scoreboardhp": ["Scoreboard-HP", "Scoreboard HP", "HP зі скорборду", "HP из скорборда"],
    "whitevisuals.module.blockfx": ["Block-Effekt", "Block effects", "Ефект блоків", "Эффект блоков"],
    "whitevisuals.module.sounds": ["Sound-Regler", "Sound mixer", "Звуки", "Звуки"],
    "whitevisuals.module.notifications": ["Meldungen", "Notifications", "Сповіщення", "Уведомления"],
    "whitevisuals.module.picture": ["Kopfbild", "Picture", "Картинка", "Картинка"],
    "whitevisuals.module.itemcounter": ["Item-Zähler", "Item counter", "Лічильник речей", "Счётчик вещей"],
    "whitevisuals.module.dummy": ["Übungs-Puppe", "Test dummy", "Манекен", "Манекен"],
    "whitevisuals.module.effectnotify": ["Effekt-Hinweis", "Effect notify", "Нові ефекти", "Новые эффекты"],
    "whitevisuals.module.debuginfo": ["Debug-Panel", "Debug panel", "Міні-F3", "Мини-F3"],
    "whitevisuals.module.serverguard": ["Server-Schutz", "Server guard", "Сервер-захист", "Сервер-защита"],
    "whitevisuals.module.motionblur": ["Motion Blur", "Motion blur", "Розмиття руху", "Моушен-блюр"],
    "whitevisuals.module.aspect": ["Seitenverhältnis", "Aspect ratio", "Формат екрана", "Формат экрана"],
    "whitevisuals.module.lootbox": ["Loot-Box", "Loot box", "Вміст скринь", "Лут-ящики"],
    "whitevisuals.module.fogglow": ["Nebel-Leuchten", "Fog glow", "Світний туман", "Свет тумана"],
})

# Account Manager (standen nur in den Sprachdateien und gingen beim Erzeugen verloren)
T.update({
    "whitevisuals.accounts.active": ["Aktuell", "Current", "Поточний", "Текущий"],
    "whitevisuals.accounts.add": ["Hinzufügen", "Add", "Додати", "Добавить"],
    "whitevisuals.accounts.addHint": ["Neuer Name", "New nickname", "Новий нік", "Новый ник"],
    "whitevisuals.accounts.addLabel": ["Konto hinzufügen", "Add account", "Додати акаунт", "Добавить аккаунт"],
    "whitevisuals.accounts.added": ["Hinzugefügt %s", "Added %s", "Додано %s", "Добавлен %s"],
    "whitevisuals.accounts.brandGreeting": ["Willkommen zurück bei Aetheris", "Welcome back to Aetheris", "З поверненням до Aetheris", "С возвращением в Aetheris"],
    "whitevisuals.accounts.continue": ["Weiter als %s", "Continue as %s", "Продовжити як %s", "Продолжить как %s"],
    "whitevisuals.accounts.controls": ["+ hinzufügen · Profil anklicken · Esc zurück", "+ add · click a profile to select · Esc to go back", "+ додати · натисни профіль · Esc назад", "+ добавить · клик по профилю — выбрать · Esc — назад"],
    "whitevisuals.accounts.copy": ["Name kopieren", "Copy name", "Копіювати нік", "Копировать ник"],
    "whitevisuals.accounts.exists": ["Dieses Profil gibt es schon", "That profile already exists", "Такий профіль уже є", "Такой профиль уже есть"],
    "whitevisuals.accounts.greeting": ["Willkommen zurück, %s", "Welcome back, %s", "З поверненням, %s", "С возвращением, %s"],
    "whitevisuals.accounts.hint": ["Lokale Offline-Profile · 3–16 Zeichen", "Local offline profiles · 3–16 characters", "Локальні офлайн-профілі · 3–16 символів", "Локальные офлайн-профили · 3–16 символов"],
    "whitevisuals.accounts.hint.back": ["zurück", "back", "назад", "назад"],
    "whitevisuals.accounts.hint.enter": ["beitreten", "join", "увійти", "войти"],
    "whitevisuals.accounts.hint.select": ["wählen", "select", "вибрати", "выбрать"],
    "whitevisuals.accounts.hint.wheelKey": ["Mausrad / Pfeile", "Wheel / arrows", "Коліщатко / стрілки", "Колесико / стрелки"],
    "whitevisuals.accounts.history": ["Serververlauf", "Server history", "Історія серверів", "История серверов"],
    "whitevisuals.accounts.invalid": ["Buchstaben, Zahlen und _ (3–16)", "Use letters, numbers and _ (3–16)", "Літери, цифри та _ (3–16)", "Имя: латиница, цифры и _ (3–16)"],
    "whitevisuals.accounts.limit": ["Du kannst bis zu 8 Profile speichern", "You can save up to 8 profiles", "Можна зберегти до 8 профілів", "Можно сохранить до 8 профилей"],
    "whitevisuals.accounts.name": ["Profilname", "Profile name", "Назва профілю", "Имя профиля"],
    "whitevisuals.accounts.nameHint": ["Nickname eingeben...", "Enter nickname...", "Введи нікнейм...", "Введите ник..."],
    "whitevisuals.accounts.new": ["Neu", "New", "Новий", "Новый"],
    "whitevisuals.accounts.offline": ["Offline", "Offline", "Офлайн", "Офлайн"],
    "whitevisuals.accounts.old": ["Gespeichert", "Saved", "Збережені", "Старый"],
    "whitevisuals.accounts.options": ["Optionen", "Options", "Опції", "Опции"],
    "whitevisuals.accounts.random": ["Generieren", "Generate", "Згенерувати", "Сгенерировать"],
    "whitevisuals.accounts.remove": ["Löschen", "Remove", "Видалити", "Удалить"],
    "whitevisuals.accounts.subtitle": ["Wer spielt heute?", "Who will play?", "Хто гратиме?", "Кто будет играть?"],
    "whitevisuals.accounts.title": ["Deine Konten", "Your accounts", "Твої акаунти", "Ваши аккаунты"],
    "whitevisuals.accounts.use": ["Wählen", "Select", "Вибрати", "Выбрать"],
})

# Menü: Themen, Glas, Gruppen
T.update({
    "whitevisuals.option.theme": ["Thema", "Theme", "Тема", "Тема"],
    "whitevisuals.option.glassmode": ["Glas-Modus", "Glass mode", "Скляний режим", "Стеклянный режим"],
    "whitevisuals.choice.emerald": ["Smaragd", "Emerald", "Смарагд", "Изумруд"],
    "whitevisuals.choice.violet": ["Violett", "Violet", "Фіолет", "Фиолет"],
    "whitevisuals.choice.groups": ["5 Gruppen", "5 groups", "5 груп", "5 групп"],
    "whitevisuals.category.interface": ["Interface", "Interface", "Інтерфейс", "Интерфейс"],
    "whitevisuals.category.player": ["Spieler", "Player", "Гравець", "Игрок"],
    "whitevisuals.category.utility": ["Nützlich", "Utility", "Корисне", "Полезное"],
})

# Island: Zeilen und Inhalt
T.update({
    "whitevisuals.option.rows": ["Zeilen", "Rows", "Рядки", "Строки"],
    "whitevisuals.choice.tworows": ["2 Zeilen", "2 rows", "2 рядки", "2 строки"],
    "whitevisuals.choice.onerow": ["1 Zeile", "1 row", "1 рядок", "1 строка"],
    "whitevisuals.option.isname": ["Name", "Name", "Ім'я", "Имя"],
    "whitevisuals.option.isfps": ["FPS", "FPS", "FPS", "FPS"],
    "whitevisuals.option.isping": ["Ping", "Ping", "Пінг", "Пинг"],
    "whitevisuals.option.isclock": ["Uhrzeit", "Clock", "Годинник", "Часы"],
    "whitevisuals.option.iscoords": ["Koordinaten", "Coordinates", "Координати", "Координаты"],
    "whitevisuals.option.istps": ["TPS", "TPS", "TPS", "TPS"],
    "whitevisuals.option.isbps": ["Tempo (bps)", "Speed (bps)", "Швидкість (bps)", "Скорость (bps)"],
})

# HUD: Rüstung als Island, Verzauberungs-Zeichen
T.update({
    "whitevisuals.choice.islandbar": ["Island-Leiste", "Island bar", "Острівна смуга", "Островная полоса"],
    "whitevisuals.choice.enlist": ["Liste", "List", "Список", "Список"],
    "whitevisuals.choice.ensigns": ["Zeichen beim Wechsel", "Signs on switch", "Знаки при зміні", "Знаки при смене"],
})

# 0.4.16: Menügröße, Zeichen, Hand-Aura, Block-Muster, Better Minecraft, RW Helper
T.update({
    "whitevisuals.option.menusize": ["Menügröße", "Menu size", "Розмір меню", "Размер меню"],
    "whitevisuals.option.elytrastyle": ["Elytra-Stil", "Elytra style", "Стиль елітр", "Стиль элитр"],
    "whitevisuals.choice.fxsame": ["Wie oben", "Same as above", "Як вище", "Как выше"],
    "whitevisuals.choice.fxrunes": ["Zauberzeichen", "Enchant glyphs", "Чарівні знаки", "Знаки чар"],
    "whitevisuals.choice.fxpetals": ["Blütenblätter", "Petals", "Пелюстки", "Лепестки"],
    "whitevisuals.choice.fxfeathers": ["Federn", "Feathers", "Пір'я", "Перья"],
    "whitevisuals.choice.fxbubbles": ["Seifenblasen", "Soap bubbles", "Бульбашки", "Пузыри"],
    "whitevisuals.choice.fxnebula": ["Sternennebel", "Nebula", "Туманність", "Туманность"],
    "whitevisuals.choice.enicons": ["Symbole und Stufen", "Icons and levels", "Значки й рівні", "Значки и уровни"],
    "whitevisuals.module.stardust": ["Sternenstaub", "Stardust", "Зоряний пил", "Звёздная пыль"],
    "whitevisuals.desc.stardust": ["Leuchtende Sterne fallen aus deinen Schritten und glimmen am Boden aus.", "Glowing stars fall from your steps and fade out on the ground.", "Сяйливі зірки падають з твоїх кроків і згасають на землі.", "Светящиеся звёзды падают из твоих шагов и гаснут на земле."],
    "whitevisuals.option.sdidle": ["Auch im Stand", "Also while standing", "І коли стоїш", "И когда стоишь"],
    "whitevisuals.choice.boaurora": ["Aurora", "Aurora", "Аврора", "Аврора"],
    "whitevisuals.choice.boveins": ["Plasma-Adern", "Plasma veins", "Плазмові жили", "Плазменные жилы"],
    "whitevisuals.choice.bostripes": ["Lichtwellen", "Light waves", "Світлові хвилі", "Световые волны"],
    "whitevisuals.choice.bogrid": ["Gitter", "Grid", "Сітка", "Сетка"],
    "whitevisuals.choice.bofill": ["Glasfüllung", "Glass fill", "Скляна заливка", "Стеклянная заливка"],
    "whitevisuals.option.boscale": ["Größe des Musters", "Pattern size", "Розмір візерунка", "Размер узора"],
    "whitevisuals.option.bosmooth": ["Weich gleiten", "Glide smoothly", "Плавний рух", "Плавное движение"],
    "whitevisuals.choice.skglass": ["Glas-Aurora", "Glass aurora", "Скляна аврора", "Стеклянная аврора"],
    "whitevisuals.choice.wpfrost": ["Frost", "Frost", "Мороз", "Мороз"],
    "whitevisuals.choice.bfglass": ["Glasfalter", "Glass", "Скляні", "Стеклянные"],
    "whitevisuals.choice.hecrystals": ["Kristalle", "Crystals", "Кристали", "Кристаллы"],
    "whitevisuals.option.hecracks": ["Risse am Boden", "Ground cracks", "Тріщини на землі", "Трещины на земле"],
    "whitevisuals.choice.hasmoke": ["Rauch", "Smoke", "Дим", "Дым"],
    "whitevisuals.option.wavestyle": ["Art der Wellen", "Wave style", "Вид хвиль", "Вид волн"],
    "whitevisuals.choice.mwarcs": ["Lichtbögen", "Light arcs", "Світлові дуги", "Световые дуги"],
    "whitevisuals.choice.mwsilk": ["Seide", "Silk", "Шовк", "Шёлк"],
    "whitevisuals.choice.mwboth": ["Beide", "Both", "Обидва", "Обе"],
    "whitevisuals.choice.panels": ["Glas-Spalten", "Glass columns", "Скляні колонки", "Стеклянные колонки"],
    "whitevisuals.option.hudstyle": ["HUD-Stil", "HUD style", "Стиль HUD", "Стиль HUD"],
    "whitevisuals.choice.hudclean": ["Clean", "Clean", "Чистий", "Чистый"],
    "whitevisuals.choice.hudclassic": ["Klassisch", "Classic", "Класичний", "Классический"],
    "whitevisuals.choice.isclean": ["Schlank, Ort und Tempo einzeln", "Slim, position and speed apart", "Тонкий, місце й швидкість окремо", "Тонкий, место и скорость отдельно"],
    "whitevisuals.choice.ahclean": ["Schlicht mit Balken", "Plain with bars", "Проста зі смужками", "Простая с полосками"],
    "whitevisuals.choice.thcoral": ["Koralle", "Coral", "Корал", "Коралл"],
    "whitevisuals.choice.thamber": ["Bernstein", "Amber", "Бурштин", "Янтарь"],
    "whitevisuals.choice.thlime": ["Limette", "Lime", "Лайм", "Лайм"],
    "whitevisuals.choice.thteal": ["Türkis", "Teal", "Бірюза", "Бирюза"],
    "whitevisuals.menu.themes": ["Themen", "Themes", "Теми", "Темы"],
    "whitevisuals.menu.colors": ["Farben", "Colours", "Кольори", "Цвета"],
    "whitevisuals.menu.accent": ["Akzentfarbe", "Accent colour", "Колір акценту", "Цвет акцента"],
    "whitevisuals.category.themes": ["Themen", "Themes", "Теми", "Темы"],
    "whitevisuals.desc.menuwaves": ["Lichtbögen oder Seidenbänder hinter dem Modulmenü, oder beides zusammen.", "Light arcs or silk ribbons behind the module menu, or both together.", "Світлові дуги або шовкові стрічки за меню модулів, або разом.", "Световые дуги или шёлковые ленты за меню модулей, или вместе."],
    "whitevisuals.module.handaura": ["Hand-Aura", "Hand aura", "Аура руки", "Аура руки"],
    "whitevisuals.desc.handaura": ["Zauberzeichen, Sterne oder Glut schweben um deine Hand.", "Enchant glyphs, stars or embers float around your hand.", "Чарівні знаки, зорі чи жар ширяють навколо руки.", "Знаки чар, звёзды или угольки парят вокруг руки."],
    "whitevisuals.option.which": ["Welche Hand", "Which hand", "Яка рука", "Какая рука"],
    "whitevisuals.choice.haoff": ["Nebenhand", "Off hand", "Друга рука", "Вторая рука"],
    "whitevisuals.choice.hamain": ["Haupthand", "Main hand", "Основна рука", "Основная рука"],
    "whitevisuals.choice.haboth": ["Beide", "Both", "Обидві", "Обе"],
    "whitevisuals.option.haitem": ["Nur mit Gegenstand", "Only with an item", "Лише з предметом", "Только с предметом"],
    "whitevisuals.choice.bowaves": ["Wellen", "Waves", "Хвилі", "Волны"],
    "whitevisuals.choice.boripple": ["Ringe ab Blickpunkt", "Ripples", "Кола", "Круги"],
    "whitevisuals.choice.boplasma": ["Plasma", "Plasma", "Плазма", "Плазма"],
    "whitevisuals.choice.boliquid": ["Flüssigkeit", "Liquid", "Рідина", "Жидкость"],
    "whitevisuals.choice.bohex": ["Waben", "Honeycomb", "Соти", "Соты"],
    "whitevisuals.choice.borunes": ["Zauberzeichen", "Enchant glyphs", "Чарівні знаки", "Знаки чар"],
    "whitevisuals.choice.bogalaxy": ["Galaxie", "Galaxy", "Галактика", "Галактика"],
    "whitevisuals.option.boedges": ["Kanten (neue Stile)", "Edges (new styles)", "Краї (нові стилі)", "Края (новые стили)"],
    "whitevisuals.module.betterminecraft": ["Better Minecraft", "Better Minecraft", "Better Minecraft", "Better Minecraft"],
    "whitevisuals.desc.betterminecraft": ["Ein Schalter für ein satteres, klareres Bild: Farben, Kontrast, Schärfe und weiches Leuchten.", "One switch for a richer, clearer picture: colours, contrast, sharpness and soft glow.", "Один перемикач для соковитішої й чіткішої картинки: кольори, контраст, різкість і м'яке сяйво.", "Один переключатель для более насыщенной и чёткой картинки: цвета, контраст, резкость и мягкое свечение."],
    "whitevisuals.option.bmlook": ["Look", "Look", "Вигляд", "Вид"],
    "whitevisuals.choice.bmrich": ["Satt", "Rich", "Насичений", "Насыщенный"],
    "whitevisuals.choice.bmwarm": ["Warm", "Warm", "Теплий", "Тёплый"],
    "whitevisuals.choice.bmcold": ["Kühl", "Cool", "Холодний", "Холодный"],
    "whitevisuals.option.bmsharp": ["Schärfe", "Sharpness", "Різкість", "Резкость"],
    "whitevisuals.option.bmglow": ["Weiches Leuchten", "Soft glow", "М'яке сяйво", "Мягкое свечение"],
    "whitevisuals.module.rwhelper": ["RW Helper", "RW Helper", "RW Helper", "RW Helper"],
    "whitevisuals.desc.rwhelper": ["Nur auf ReallyWorld: Airdrop mit Richtung und Entfernung, PvP-Modus und Fristen aus dem Chat. Reine Anzeige.", "ReallyWorld only: airdrop with direction and distance, PvP mode and time limits from chat. Display only.", "Лише на ReallyWorld: аирдроп з напрямком і відстанню, PvP-режим і таймери з чату. Лише показ.", "Только на ReallyWorld: аирдроп с направлением и расстоянием, PvP-режим и таймеры из чата. Только отображение."],
    "whitevisuals.option.rwdrop": ["Airdrop anzeigen", "Show airdrop", "Показувати аирдроп", "Показывать аирдроп"],
    "whitevisuals.option.rwbeacon": ["Airdrop in der Welt", "Airdrop in the world", "Аирдроп у світі", "Аирдроп в мире"],
    "whitevisuals.option.rwpvp": ["PvP-Modus anzeigen", "Show PvP mode", "Показувати PvP-режим", "Показывать PvP-режим"],
    "whitevisuals.rw.pvp": ["PvP: nicht ausloggen", "PvP: don't log out", "PvP: не виходь", "PvP: не выходи"],
    "whitevisuals.rw.loot": ["Beute aufheben", "Pick up loot", "Підбери здобич", "Подбери ресурсы"],
    "whitevisuals.rw.round": ["Kampf endet", "Fight ends", "Бій закінчиться", "Бой закончится"],
    "whitevisuals.rw.boss": ["Boss: %s", "Boss: %s", "Бос: %s", "Босс: %s"],
})

# Menü-Leiste, Haltung in der Schwung-Animation
T.update({
    "whitevisuals.option.blur": ["Hintergrund unscharf", "Blur background", "Розмити фон", "Размытый фон"],
    "whitevisuals.option.dim": ["Hintergrund abdunkeln", "Darken background", "Затемнити фон", "Затемнить фон"],
    "whitevisuals.design.more": ["Alle Einstellungen", "All settings", "Усі налаштування", "Все настройки"],
    "whitevisuals.choice.cleancut": ["Clean", "Clean", "Clean", "Clean"],
    "whitevisuals.choice.crisp": ["Knackig", "Crisp", "Чіткий", "Чёткий"],
    "whitevisuals.option.pose": ["Haltung", "Hold", "Тримання", "Хват"],
    "whitevisuals.choice.posegame": ["Wie im Spiel", "Like the game", "Як у грі", "Как в игре"],
    "whitevisuals.choice.poseclean": ["PvP clean", "PvP clean", "PvP clean", "PvP clean"],
    "whitevisuals.choice.poselow": ["Tief", "Low", "Низько", "Низко"],
    "whitevisuals.choice.poseclose": ["Nah", "Close", "Близько", "Близко"],
    "whitevisuals.choice.poseside": ["Außen", "Side", "Збоку", "Сбоку"],
    "whitevisuals.choice.posetilt": ["Geneigt", "Tilted", "Нахилено", "С наклоном"],
    "whitevisuals.option.posx": ["Haltung · Seite", "Hold · side", "Тримання · вбік", "Хват · в сторону"],
    "whitevisuals.option.posy": ["Haltung · Höhe", "Hold · height", "Тримання · висота", "Хват · высота"],
    "whitevisuals.option.posz": ["Haltung · Abstand", "Hold · distance", "Тримання · відстань", "Хват · расстояние"],
    "whitevisuals.option.posscale": ["Haltung · Größe", "Hold · size", "Тримання · розмір", "Хват · размер"],
    "whitevisuals.option.posrx": ["Haltung · Drehung X", "Hold · rotation X", "Тримання · оберт X", "Хват · поворот X"],
    "whitevisuals.option.posry": ["Haltung · Drehung Y", "Hold · rotation Y", "Тримання · оберт Y", "Хват · поворот Y"],
    "whitevisuals.option.posrz": ["Haltung · Drehung Z", "Hold · rotation Z", "Тримання · оберт Z", "Хват · поворот Z"],
    "whitevisuals.option.posoff": ["Haltung auch für die Nebenhand", "Hold also for the off hand", "Тримання і для другої руки", "Хват и для второй руки"],
})

# Wegpunkte teilen
T.update({
    "whitevisuals.option.share": ["Teilen mit", "Share with", "Ділитися з", "Делиться с"],
    "whitevisuals.choice.group": ["Gruppe", "Group", "Група", "Группа"],
})

# Chunk-Animation
T.update({
    "whitevisuals.module.chunkanim": ["Chunk-Animation", "Chunk animation", "Анімація чанків", "Анимация чанков"],
    "whitevisuals.desc.chunkanim": ["Neue Chunks fahren von oben oder unten an ihren Platz. Ohne Sodium.", "New chunks slide in from above or below. Without Sodium.", "Нові чанки з'їжджають згори або знизу. Без Sodium.", "Новые чанки въезжают сверху или снизу. Без Sodium."],
    "whitevisuals.choice.fromtop": ["Von oben", "From above", "Згори", "Сверху"],
    "whitevisuals.choice.frombottom": ["Von unten", "From below", "Знизу", "Снизу"],
})

# Himmel und Nebel getrennt (0.4.12)
T.update({
    "whitevisuals.module.sky": ["Himmel", "Sky", "Небо", "Небо"],
    "whitevisuals.desc.sky": ["Himmel: Farbe, Tageszeit und Presets wie Polarlicht oder Saturn.", "Sky: colour, time of day and presets like aurora or Saturn.", "Небо: колір, час доби й пресети як полярне сяйво чи Сатурн.", "Небо: цвет, время суток и пресеты как северное сияние или Сатурн."],
    "whitevisuals.module.fog": ["Nebel", "Fog", "Туман", "Туман"],
    "whitevisuals.desc.fog": ["Nebelfarbe und Sichtweite im Nebel.", "Fog colour and how far you see in fog.", "Колір туману й видимість у ньому.", "Цвет тумана и видимость в нём."],
})

# Resource Packs (PacksScreen, tools/packs.py)
T.update({
    "whitevisuals.module.packs": ["Resource Packs", "Resource Packs", "Ресурспаки", "Ресурспаки"],
    "whitevisuals.desc.packs": ["Eigene Texturen in zehn Farbwelten: FunTime-Talismane, Streitkolben, Rüstung, Goldäpfel, Perle und Feuer. Nur Aussehen, nur bei dir. Auswahl im Menü unter Resource Packs.", "Own textures in ten colour worlds: FunTime talismans, mace, armour, golden apples, pearl and fire. Looks only, only for you. Pick them in the menu under Resource Packs.", "Власні текстури в десяти кольорових світах: талісмани FunTime, булава, броня, золоті яблука, перлина й вогонь. Лише вигляд, лише в тебе. Вибір у меню «Ресурспаки».", "Свои текстуры в десяти цветовых мирах: талисманы FunTime, булава, броня, золотые яблоки, жемчуг и огонь. Только вид, только у тебя. Выбор в меню «Ресурспаки»."],
    "whitevisuals.option.talisman": ["Talismane", "Talismans", "Талісмани", "Талисманы"],
    "whitevisuals.option.items": ["Äpfel und Perle", "Apples and pearl", "Яблука й перлина", "Яблоки и жемчуг"],
    "whitevisuals.option.flame": ["Feuer am Bildschirm", "Fire on screen", "Вогонь на екрані", "Огонь на экране"],
    "whitevisuals.packs.talisman": ["Talismane", "Talismans", "Талісмани", "Талисманы"],
    "whitevisuals.packs.totem": ["Totems", "Totems", "Тотеми", "Тотемы"],
    "whitevisuals.packs.swords": ["Schwerter", "Swords", "Мечі", "Мечи"],
    "whitevisuals.packs.mace": ["Streitkolben", "Maces", "Булави", "Булавы"],
    "whitevisuals.packs.armor": ["Rüstung", "Armour", "Броня", "Броня"],
    "whitevisuals.packs.items": ["Äpfel, Perle", "Apples, pearl", "Яблука, перлина", "Яблоки, жемчуг"],
    "whitevisuals.packs.gui": ["Inventar", "Inventory", "Інвентар", "Инвентарь"],
    "whitevisuals.packs.fire": ["Feuer", "Fire", "Вогонь", "Огонь"],
    "whitevisuals.packs.particles": ["Partikel", "Particles", "Частинки", "Частицы"],
    "whitevisuals.packs.sky": ["Himmel", "Sky", "Небо", "Небо"],
    "whitevisuals.packs.own": ["Eigene Texturen · nur bei dir", "Own textures · only for you", "Власні текстури · лише в тебе", "Свои текстуры · только у тебя"],
    "whitevisuals.packs.vanilla": ["Original", "Original", "Оригінал", "Оригинал"],
    "whitevisuals.choice.pkaether": ["Aether", "Aether", "Етер", "Эфир"],
    "whitevisuals.choice.pkinferno": ["Inferno", "Inferno", "Інферно", "Инферно"],
    "whitevisuals.choice.pkvoid": ["Leere", "Void", "Безодня", "Бездна"],
    "whitevisuals.choice.pkjade": ["Jade", "Jade", "Нефрит", "Нефрит"],
    "whitevisuals.choice.pksakura": ["Sakura", "Sakura", "Сакура", "Сакура"],
    "whitevisuals.choice.pkroyal": ["Königlich", "Royal", "Королівський", "Королевский"],
    "whitevisuals.choice.pkfrost": ["Frost", "Frost", "Мороз", "Мороз"],
    "whitevisuals.choice.pktoxic": ["Toxisch", "Toxic", "Токсик", "Токсик"],
    "whitevisuals.choice.pkobsidian": ["Obsidian", "Obsidian", "Обсидіан", "Обсидиан"],
    "whitevisuals.choice.pkstorm": ["Gewitter", "Storm", "Гроза", "Гроза"],
    "whitevisuals.packs.done": ["Fertig", "Done", "Готово", "Готово"],
})

from texts import apply as _apply
_apply(T)

# Jeder ausgeschriebene Schlüssel im Code braucht einen Text, sonst steht im Spiel der Schlüssel selbst
import re as _re
_used = set()
for _java in (assets.parents[2] / "java").rglob("*.java"):
    _used |= set(_re.findall(r'"(whitevisuals\.[a-zA-Z0-9_.]*[a-zA-Z0-9])"', _java.read_text(encoding="utf-8")))
_missing = sorted(k for k in _used if k not in T and not any(other.startswith(k + ".") for other in T))
assert not _missing, f"Ohne Text: {_missing}"

# Alle vier Sprachen ausliefern (Umschalter im Hauptmenü); andere Spielsprachen nehmen en_us
for index, code in [(0, "de_de"), (1, "en_us"), (2, "uk_ua"), (3, "ru_ru")]:
    (assets / f"lang/{code}.json").write_text(
        json.dumps({k: v[index] for k, v in T.items()}, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

# Selbsttest: jedes Modul, jede Option und Auswahl aus Catalog.java hat einen Text
import re
catalog = (root / "mod/src/main/java/de/whitevisuals/Catalog.java").read_text(encoding="utf-8")
needed = {f"whitevisuals.module.{m}" for m in re.findall(r'module\("(\w+)", "', catalog)}
needed |= {f"whitevisuals.option.{o}" for o in re.findall(r'(?:color|slider)\("\w+\.(\w+)"', catalog) if o != "accent"}
needed |= {f"whitevisuals.option.{o}" for o in re.findall(r'choice\("\w+\.(\w+)"', catalog)}
for block in re.findall(r'choice\("[\w.]+", "\w+", ([^)]*)\)', catalog):
    needed |= {f"whitevisuals.choice.{c}" for c in re.findall(r'"(\w+)"', block)}
needed.discard("whitevisuals.option.accent")
needed |= {f"whitevisuals.desc.{m}" for m in re.findall(r'module\("(\w+)", "', catalog)}
needed |= {f"whitevisuals.option.{o}" for o in re.findall(r'(?:toggle|sound)\("\w+\.(\w+)"', catalog)}
needed |= {f"whitevisuals.choice.{c}" for c in re.findall(r'"(\w+)"', re.search(r'SOUNDS = List\.of\(([^)]*)\)', catalog).group(1))}
needed.add("whitevisuals.choice.off")
missing = sorted(needed - set(T) - {"whitevisuals.option.design"})
assert not missing, f"Texte fehlen: {missing}"
print("ok", len(T), "Texte,", len(needed), "geprüft")

# Farbiges N-Logo (Hauptmenü, Versions-Chip): textures/gui wird oben geleert, daher hier neu erzeugen
import runpy
runpy.run_path(str(Path(__file__).resolve().parent / "logo.py"), run_name="__main__")

# Modul-Icons, Island-Icons, Startbildschirm-Wortmarke und Schreibschrift fürs HUD liegen ebenfalls unter textures/gui (oben geleert): neu erzeugen
for _tool in ("icons.py", "splash.py", "hud_script.py"):
    runpy.run_path(str(Path(__file__).resolve().parent / _tool), run_name="__main__")

# Jedes fest genannte Bild im Code muss es geben: dieses Skript leert textures/gui, fremde Dateien darin gingen in 1.0.9 verloren
_art = set()
for _java in (assets.parents[2] / "java").rglob("*.java"):
    _art |= set(_re.findall(r'"(textures/gui/[\w/.-]+\.png)"', _java.read_text(encoding="utf-8")))
_gone = sorted(p for p in _art if not (assets / p).exists())
assert not _gone, f"Ohne Bild: {_gone}"
