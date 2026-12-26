"""Umhang-Texturen für Mod und Website: vierfache Auflösung (256×128), gemalte Szenen achtfach (512×256).
Aufruf aus WhiteVisuals/: python mod/tools/capes.py"""
import math
import random
from pathlib import Path
import numpy as np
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
    base = {"cape_night": "#cfc9bd", "cape_grid": "#e6e6ea", "cape_split": "#101012",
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

    if design == "cape_blade":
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


# ---------- Gemalte Szenen: jeder Bildpunkt gerechnet, doppelte Auflösung (512×256) ----------
W, H = 320, 512  # Außenseite in vierfacher Überabtastung, im Spiel 80×128
YY, XX = np.mgrid[0:H, 0:W].astype(float)
U, V = (XX + 0.5) / W * 10, (YY + 0.5) / H * 16  # Umhang in Skin-Pixeln: 10 breit, 16 hoch


def ramp(t, stops):
    """Farbverlauf: stops = [(Lage 0…1, '#rrggbb'), …]"""
    at = [x for x, _ in stops]
    rgb = np.array([hexc(c) for _, c in stops], float)
    return np.stack([np.interp(t, at, rgb[:, k]) for k in range(3)], -1)


def over(img, color, alpha):
    a = np.clip(alpha, 0, 1)[..., None]
    return img * (1 - a) + (np.array(hexc(color), float) if isinstance(color, str) else color) * a


def glow(img, color, amount):
    return img + np.array(hexc(color), float) * np.clip(amount, 0, None)[..., None]


def fbm(seed, sx, sy, octaves=5):
    """Weiches Wolkenrauschen 0…1"""
    rnd, out, total = np.random.default_rng(seed), np.zeros((H, W)), 0
    for o in range(octaves):
        nx, ny = max(2, int(sx * 2 ** o)) + 1, max(2, int(sy * 2 ** o)) + 1
        grid = Image.fromarray((rnd.random((ny, nx)) * 255).astype("uint8")).resize((W, H), Image.BICUBIC)
        out += np.asarray(grid, float) / 255 * 0.5 ** o
        total += 0.5 ** o
    out /= total
    return np.clip((out - 0.25) / 0.5, 0, 1)


def soft(d, edge=0.04):
    """1 innen (d < 0), 0 außen, mit glatter Kante"""
    return np.clip(0.5 - d / edge / 2, 0, 1)


def stars(img, seed, count, until=16.0, tint="#ffffff"):
    rnd = random.Random(seed)
    for _ in range(count):
        x, y, r = rnd.uniform(0.3, 9.7), rnd.uniform(0.2, until), rnd.choice([0.05, 0.05, 0.07, 0.1])
        img = glow(img, tint, np.exp(-((U - x) ** 2 + (V - y) ** 2) / r ** 2) * rnd.uniform(0.5, 1))
    return img


def ridge(seed, base, height, rough=5):
    """Bergkamm: Höhe je Spalte"""
    rnd, line = np.random.default_rng(seed), np.zeros(W)
    for o in range(rough):
        n = 3 * 2 ** o + 1
        line += np.interp(np.linspace(0, n - 1, W), np.arange(n), rnd.random(n)) * 0.5 ** o
    return base - (line / 2 * height)[None, :]


def orbit():
    """Ringplanet: angestrahlter Gasriese mit Schatten auf den Ringen vor einem Nebel"""
    img = ramp(V / 16, [(0, "#05060f"), (0.5, "#0b1030"), (1, "#05050c")])
    cloud = fbm(3, 2, 3)
    img = glow(img, "#3b2a8c", np.clip(cloud - 0.45, 0, 1) * 1.3 * np.exp(-((U - 7 + (V - 6) * 0.5) / 3.2) ** 2))
    img = glow(img, "#0f7c86", np.clip(fbm(8, 2, 3) - 0.5, 0, 1) * 1.1 * np.exp(-((V - 13) / 3) ** 2))
    img = stars(img, 5, 70)
    cx, cy, r, tilt = 5.0, 7.2, 2.75, -0.42
    dx, dy = U - cx, V - cy
    a, b = dx * math.cos(tilt) + dy * math.sin(tilt), -dx * math.sin(tilt) + dy * math.cos(tilt)
    ringr = np.hypot(a, b / 0.27)
    band = (np.sin(ringr * 9) * 0.25 + np.sin(ringr * 23) * 0.15 + 0.75) * np.where(abs(ringr - 4.25) < 0.1, 0.1, 1)
    ring = soft(ringr - 5.1, 0.12) * soft(3.4 - ringr, 0.12) * band
    ringcol = ramp((ringr - 3.4) / 1.7, [(0, "#7fe9ff"), (0.45, "#fff3dc"), (1, "#c58bff")])
    img = over(img, ringcol, ring * 0.95 * (b < 0))
    d = np.hypot(dx, dy)
    z = np.sqrt(np.clip(r * r - d * d, 0, None)) / r
    light = np.clip((-dx * 0.62 - dy * 0.55) / r + z * 0.55, 0, 1)
    lines = np.sin(b * 4.2 + np.sin(a * 1.6) * 0.25 + fbm(4, 3, 8) * 1.8) * 0.5 + 0.5
    ball = ramp(lines, [(0, "#b8432f"), (0.35, "#f08a4b"), (0.7, "#ffd08a"), (1, "#fff0cf")]) * (0.06 + 1.05 * light)[..., None]
    img = glow(img, "#ff9a5c", np.exp(-np.clip(d - r, 0, None) / 0.45) * 0.35 * np.clip(-(dx + dy) / r, 0, 1))
    img = over(img, ball, soft(d - r))
    img = glow(img, "#ffd9a8", soft(d - r) * (1 - z) ** 3 * np.clip(-(dx + dy) / r, 0, 1) * 0.6)
    img = over(img, ringcol, ring * (b >= 0))
    moon = np.hypot(U - 7.9, V - 2.6)
    img = over(img, ramp(np.clip((U - 7.9 + V - 2.6) / 1.1 + 0.5, 0, 1), [(0, "#eaf6ff"), (0.6, "#6d7f9e"), (1, "#10142a")]), soft(moon - 0.55))
    return img, "#0a0e2a"


def raster():
    """Kristall: geschliffene Flächen von Eisweiß über Polargrün bis Schwarz"""
    rnd = random.Random(21)
    pts = [[(i + rnd.uniform(-0.32, 0.32) * (0 < i < 5)) * 2, (j + rnd.uniform(-0.32, 0.32) * (0 < j < 8)) * 2, rnd.random()] for j in range(9) for i in range(6)]
    pic = Image.new("RGB", (W, H))
    d = ImageDraw.Draw(pic)
    tones = [(0, "#f4fcff"), (0.22, "#9fe9f2"), (0.42, "#3fd9b0"), (0.62, "#0f7f78"), (0.82, "#0a2c3c"), (1, "#04080f")]
    edges = []
    for j in range(8):
        for i in range(5):
            q = [pts[j * 6 + i], pts[j * 6 + i + 1], pts[(j + 1) * 6 + i + 1], pts[(j + 1) * 6 + i]]
            for tri in ((q[0], q[1], q[2]), (q[0], q[2], q[3])) if rnd.random() < 0.5 else ((q[0], q[1], q[3]), (q[1], q[2], q[3])):
                nx = (tri[1][2] - tri[0][2]) + (tri[2][2] - tri[0][2]) * 0.6  # Neigung der Fläche gegen das Licht
                t = sum(p[1] for p in tri) / 48 + nx * 0.2
                color = ramp(np.array(min(1, max(0, t))), tones)
                xy = [(p[0] * W / 10, p[1] * H / 16) for p in tri]
                d.polygon(xy, fill=tuple(int(c) for c in color))
                edges.append(xy)
    img = np.asarray(pic, float)
    line = Image.new("L", (W, H))
    ld = ImageDraw.Draw(line)
    for xy in edges:
        ld.line(xy + xy[:1], fill=255, width=2)
    img = glow(img, "#c9fff0", np.asarray(line, float) / 255 * 0.22)
    img = glow(img, "#ffffff", np.exp(-((U + V * 0.55 - 6.4) / 0.5) ** 2) * 0.1)  # Lichtstreif über den Schliff
    for x, y, r, _ in [(p[0], p[1], 0.5, 0) for p in pts if p[2] > 0.86]:
        img = glow(img, "#ffffff", np.exp(-abs(U - x) / 0.06 - abs(V - y) / r) + np.exp(-abs(V - y) / 0.06 - abs(U - x) / r))
    return img, "#071820"


def cape_mono():
    """Blutmond: roter Mond hinter einem Torii, gespiegelt im Wasser"""
    img = ramp(V / 16, [(0, "#070407"), (0.35, "#22060c"), (0.68, "#5a0c16"), (0.7, "#1c0408"), (1, "#050203")])
    sky = V < 11
    d = np.hypot(U - 5, V - 6)
    img = glow(img, "#ff2a35", np.exp(-np.clip(d - 3, 0, None) / 1.5) * 0.5 * sky)
    crater = fbm(17, 4, 6)
    moon = ramp(np.clip(crater * 0.7 + (V - 3) / 12, 0, 1), [(0, "#ffb199"), (0.4, "#ff4a46"), (1, "#b3121f")])
    img = over(img, moon, soft(d - 3.05))
    mist = fbm(31, 2, 14)
    img = over(img, "#1a0408", np.clip(mist - 0.5, 0, 1) * 1.7 * sky * np.clip((V - 5) / 4, 0, 1))
    far = ridge(6, 10.9, 1.7)
    img = over(img, "#2c060d", soft(far - V, 0.05) * sky)
    # Torii: geschwungener Balken, zweiter Balken, zwei Pfosten
    bow = 0.09 * ((U - 5) / 1.0) ** 2 * 0.35
    gate = np.zeros((H, W), bool)
    gate |= (abs(U - 5) < 3.7) & (abs(V - (6.35 - bow)) < 0.27)
    gate |= (abs(U - 5) < 3.4) & (abs(V - (6.8 - bow)) < 0.14)
    gate |= (abs(U - 5) < 2.9) & (abs(V - 7.75) < 0.17)
    gate |= (abs(U - 5) < 0.2) & (V > 6.8) & (V < 7.7)
    gate |= (abs(abs(U - 5) - (2.05 + (V - 6) * 0.05)) < 0.27) & (V > 6.5) & (V <= 11)
    img = np.where(gate[..., None], np.array(hexc("#0a0305"), float), img)
    # Wasser: gespiegelt, gestaucht, mit Wellen verschoben
    row = np.clip(((11 - (V - 11) * 1.25) / 16 * H).astype(int), 0, H - 1)
    col = np.clip((XX + np.sin(V * 9 + np.sin(U * 1.3)) * (V - 11) * 3.2).astype(int), 0, W - 1)
    img = np.where((V >= 11)[..., None], img[row, col] * 0.62, img)
    img = glow(img, "#ff5a50", (V > 11) * np.clip(np.sin(V * 15 + np.sin(U * 2.2) * 1.4) - 0.6, 0, 1) * np.exp(-((U - 5) / 2) ** 2) * 0.8)
    rnd = random.Random(12)
    for _ in range(26):  # Funken
        x, y = rnd.uniform(0.3, 9.7), rnd.uniform(1, 15)
        img = glow(img, "#ff8a5c", np.exp(-((U - x) ** 2 + (V - y) ** 2) / 0.05 ** 2))
    return img, "#12040a"


def cape_aurora():
    """Polarlicht: Vorhänge aus Licht über verschneiten Bergen und einem See"""
    img = ramp(V / 16, [(0, "#030712"), (0.45, "#07182a"), (0.72, "#0c3038"), (1, "#02070c")])
    img = stars(img, 14, 70, 9)
    for k, (base, amp, tall, low, high, power) in enumerate([(5.2, 1.0, 3.6, "#2fffb0", "#8a5cff", 0.8), (7.3, 0.8, 4.2, "#5dffc4", "#2fa8ff", 1.0), (8.7, 0.45, 2.6, "#35f59a", "#25c7d8", 0.6)]):
        foot = base + np.sin(U * 0.75 + k * 2.1) * amp + np.sin(U * 1.9 + k) * amp * 0.35
        up = foot - V
        rays = 0.45 + 0.55 * fbm(40 + k, 14, 1.5, 3)
        body = np.where(up > 0, np.exp(-up / (tall * 0.42)), np.exp(up / 0.16)) * rays * power
        img = img + ramp(np.clip(up / tall, 0, 1), [(0, low), (0.45, low), (1, high)]) * body[..., None]
    for seed, base, height, tone, snow in [(2, 11.2, 3.6, "#12303c", "#8fd8dc"), (9, 11.6, 2.2, "#081a24", "#3c8a8c")]:
        top = ridge(seed, base, height)
        inside = soft(top - V, 0.05) * (V < 11.6)
        img = over(img, tone, inside)
        cap = np.clip(1.15 - (V - top) / (0.25 + fbm(seed + 50, 9, 14, 3) * 0.8), 0, 1) * fbm(seed + 60, 12, 22, 3)
        img = over(img, snow, inside * cap * 0.8)
    row = np.clip(((11.6 - (V - 11.6) * 1.7) / 16 * H).astype(int), 0, H - 1)
    col = np.clip((XX + np.sin(V * 11) * (V - 11.6) * 1.6).astype(int), 0, W - 1)
    img = np.where((V >= 11.6)[..., None], np.clip(img, 0, 255)[row, col] * (0.7 - (V - 11.6) * 0.07)[..., None], img)
    trees = np.zeros((H, W))
    rnd = random.Random(8)
    for _ in range(17):  # Tannen am Ufer
        x = rnd.choice([rnd.uniform(-0.2, 3), rnd.uniform(7, 10.2)])
        tall = rnd.uniform(1.0, 2.6) * (0.6 + 0.4 * abs(x - 5) / 5)
        t = (V - (15.6 - tall)) / tall
        saw = (t * 6) % 1
        trees = np.maximum(trees, soft(abs(U - x) - (0.06 + t * 0.42 * (0.55 + 0.45 * saw)), 0.04) * (t > 0))
    img = over(img, "#01060a", trees)
    return over(img, "#01060a", soft(15.3 + np.sin(U * 1.1) * 0.15 - V, 0.05)), "#04121a"


def cape_sunset():
    """Abendmeer: Sonne hinter Wolkenbänken, Lichtweg auf dem Wasser"""
    img = ramp(V / 16, [(0, "#1b1140"), (0.2, "#4a1f6b"), (0.38, "#b23a72"), (0.52, "#ff7a55"), (0.62, "#ffc27a")])
    d = np.hypot(U - 5, V - 8.6)
    img = glow(img, "#ffb060", np.exp(-d / 2.3) * 0.75)
    img = over(img, ramp((V - 6.8) / 3.4, [(0, "#fffbe8"), (1, "#ffcf7d")]), soft(d - 1.75, 0.05))
    for seed, y0, wide, tone, lit in [(61, 3.0, 1.3, "#5a2a78", "#ff8fa0"), (62, 5.2, 1.0, "#8a3570", "#ffb08a"), (63, 7.6, 0.7, "#a8446a", "#ffe0a8")]:
        n = fbm(seed, 2, 13)
        cover = np.clip(n - 0.42 - abs(V - y0) / wide * 0.32, 0, 1) * 5
        img = over(img, tone, np.clip(cover, 0, 1) * 0.85)
        rim = np.clip(cover, 0, 1) - np.clip(np.roll(cover, -5, axis=0), 0, 1)  # Unterkante im Licht
        img = over(img, lit, np.clip(rim, 0, 1) * 0.9)
    stars_ = stars(np.zeros((H, W, 3)), 3, 22, 2.6)
    img = img + stars_ * 0.8
    sea = V >= 10
    water = ramp((V - 10) / 6, [(0, "#e8705c"), (0.25, "#8f3a70"), (0.65, "#3a1c5c"), (1, "#150b30")])
    img = np.where(sea[..., None], water, img)
    wave = np.sin(V * V * 0.55 + np.sin(U * 1.7 + V * 2) * 1.2 + fbm(70, 6, 30) * 5)
    img = glow(img, "#ffd08a", sea * np.clip(wave - 0.1, 0, 1) * np.exp(-((U - 5) / (0.55 + (V - 10) * 0.42)) ** 2) * 1.1)
    img = glow(img, "#ff7f8a", sea * np.clip(wave - 0.7, 0, 1) * 0.35)
    for x0, side in ((1.3, 1), (9.0, -1)):  # ferne Landzungen
        img = over(img, "#5a2458", soft((9.98 - np.clip(1.1 - abs(U - x0) * 0.5, 0, 9) * (0.75 + 0.25 * np.sin(U * 4))) - V, 0.05) * ~sea * (abs(U - x0) < 2.2))
    rnd = random.Random(4)
    for _ in range(5):  # Möwen
        x, y, s = rnd.uniform(2, 8), rnd.uniform(4.2, 6.6), rnd.uniform(0.25, 0.4)
        img = over(img, "#2a1038", soft(abs(V - y + 0.22 * np.sin(np.clip(abs(U - x) / s, 0, 1) * math.pi)) - 0.05, 0.05) * (abs(U - x) < s))
    return img, "#1b1140"


SCENES = {"orbit": orbit, "raster": raster, "cape_mono": cape_mono, "cape_aurora": cape_aurora, "cape_sunset": cape_sunset}


def scene(design):
    art, lining = SCENES[design]()
    fold = 1 + 0.05 * np.sin(U * 1.9 + 0.6) - 0.10 * np.clip((abs(U - 5) - 4.6) / 0.4, 0, 1)  # weiche Falten, Saum
    art = np.clip(art * fold[..., None], 0, 255).astype("uint8")
    front = Image.fromarray(art).resize((80, 128), Image.LANCZOS)
    out = Image.new("RGB", (512, 256), hexc(lining))  # Futter und Elytra in der Grundfarbe
    out.paste(front, (8, 8))
    out.paste(front.crop((0, 0, 1, 128)).resize((8, 128)), (0, 8))  # Kanten in der Farbe des Randes
    out.paste(front.crop((79, 0, 80, 128)).resize((8, 128)), (88, 8))
    out.paste(front.crop((0, 0, 80, 1)).resize((80, 8)), (8, 0))
    out.paste(front.crop((0, 127, 80, 128)).resize((80, 8)), (88, 0))
    return out


OUT.mkdir(parents=True, exist_ok=True)
for design in ["whitevisuals", "orbit", "raster", "cape_mono", "cape_blade", "cape_night", "cape_silver", "cape_eclipse", "cape_wave", "cape_grid",
               "cape_constellation", "cape_split", "cape_aurora", "cape_sunset", "cape_circuit"]:
    (scene if design in SCENES else paint)(design).save(OUT / f"{design}.png")
# weiße Fläche für Voxel-Cosmetics (Farbe kommt aus den Ecken)
Image.new("RGBA", (16, 16), (255, 255, 255, 255)).save(OUT.parent / "effect" / "white.png")
print("ok", OUT)
