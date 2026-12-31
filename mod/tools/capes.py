"""Umhang-Texturen für Mod und Website: gemalte Szenen in sechzehnfacher Auflösung (1024×512).
Aufruf aus WhiteVisuals/: python mod/tools/capes.py"""
import math
import random
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFont

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/whitevisuals/textures/cape"


def hexc(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))


# ---------- Gemalte Szenen: jeder Bildpunkt gerechnet ----------
W, H = 640, 1024  # Außenseite in vierfacher Überabtastung, im Spiel 160×256
Q = W / 320  # Maße in Bildpunkten sind für 320 geschrieben


def grid(high):
    """Malfläche 10 breit und high hoch (Skin-Pixel); elytra.py stellt sie auf 20"""
    global H, XX, YY, U, V
    H = W * high // 10
    YY, XX = np.mgrid[0:H, 0:W].astype(float)
    U, V = (XX + 0.5) / W * 10, (YY + 0.5) / H * high


grid(16)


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
        ld.line(xy + xy[:1], fill=255, width=round(2 * Q))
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
    col = np.clip((XX + np.sin(V * 9 + np.sin(U * 1.3)) * (V - 11) * 3.2 * Q).astype(int), 0, W - 1)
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
    col = np.clip((XX + np.sin(V * 11) * (V - 11.6) * 1.6 * Q).astype(int), 0, W - 1)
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
        rim = np.clip(cover, 0, 1) - np.clip(np.roll(cover, round(-5 * Q), axis=0), 0, 1)  # Unterkante im Licht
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


# ---------- Werkzeuge für Linien, Formen und Licht ----------
def seg(ax, ay, bx, by):
    """Abstand jedes Bildpunkts zur Strecke"""
    dx, dy = bx - ax, by - ay
    t = np.clip(((U - ax) * dx + (V - ay) * dy) / max(1e-9, dx * dx + dy * dy), 0, 1)
    return np.hypot(U - ax - t * dx, V - ay - t * dy)


def path(points):
    return np.minimum.reduce([seg(*a, *b) for a, b in zip(points, points[1:])])


def neon(img, d, color, width=0.05, power=1.0, halo=0.35):
    """Leuchtlinie: weißer Kern, farbiger Schein"""
    img = glow(img, color, (np.exp(-np.clip(d - width, 0, None) / halo) * 0.55 + np.exp(-np.clip(d - width, 0, None) / (halo * 0.25)) * 0.6) * power)
    return glow(img, "#ffffff", soft(d - width, 0.05) * 0.85 * power)


def sparkle(img, x, y, size, color="#ffffff", power=1.0):
    """Vierzackiger Lichtpunkt"""
    a, b = abs(U - x), abs(V - y)
    return glow(img, color, (np.exp(-a / (size * 0.05) - b / (size * 0.42)) + np.exp(-b / (size * 0.05) - a / (size * 0.42)) + np.exp(-(a * a + b * b) / (size * 0.16) ** 2) * 0.8) * power)


def planet(palette, ringpal, sky, seed=4, light=1.0):
    """Ringplanet in beliebigen Farben"""
    img = sky
    cx, cy, r, tilt = 5.0, 7.2, 2.75, -0.42
    dx, dy = U - cx, V - cy
    a, b = dx * math.cos(tilt) + dy * math.sin(tilt), -dx * math.sin(tilt) + dy * math.cos(tilt)
    ringr = np.hypot(a, b / 0.27)
    band = (np.sin(ringr * 9) * 0.25 + np.sin(ringr * 23) * 0.15 + 0.75) * np.where(abs(ringr - 4.25) < 0.1, 0.1, 1)
    ring = soft(ringr - 5.1, 0.12) * soft(3.4 - ringr, 0.12) * band
    col = ramp((ringr - 3.4) / 1.7, ringpal)
    img = over(img, col, ring * 0.95 * (b < 0))
    d = np.hypot(dx, dy)
    z = np.sqrt(np.clip(r * r - d * d, 0, None)) / r
    lit = np.clip((-dx * 0.62 - dy * 0.55) / r + z * 0.55, 0, 1)
    lines = np.sin(b * 4.2 + np.sin(a * 1.6) * 0.25 + fbm(seed, 3, 8) * 1.8) * 0.5 + 0.5
    img = glow(img, palette[-1][1], np.exp(-np.clip(d - r, 0, None) / 0.5) * 0.4 * light * np.clip(-(dx + dy) / r, 0, 1))
    img = over(img, ramp(lines, palette) * (0.05 + 1.05 * lit)[..., None], soft(d - r))
    img = glow(img, palette[-1][1], soft(d - r) * (1 - z) ** 3 * np.clip(-(dx + dy) / r, 0, 1) * 0.6)
    return over(img, col, ring * (b >= 0))


def hem(img, color, inset=0.32, width=0.05):
    """Feine Zierlinie am Rand"""
    d = np.minimum(np.minimum(U, 10 - U), np.minimum(V, 16 - V))
    return over(img, color, soft(abs(d - inset) - width, 0.04) * 0.9)


def whitevisuals():
    """Hauptumhang: Saturn in reinem Schwarz-Weiß vor feinem Sternenstaub"""
    sky = ramp(V / 16, [(0, "#000000"), (0.45, "#0b0b0e"), (1, "#000000")])
    dust = fbm(3, 2, 3)
    sky = glow(sky, "#8a8f9c", np.clip(dust - 0.42, 0, 1) * 0.5 * np.exp(-((U - 5 + (V - 7) * 0.55) / 2.4) ** 2))
    sky = stars(sky, 5, 130)
    img = planet([(0, "#55585f"), (0.35, "#a4a8b0"), (0.7, "#e6e8ec"), (1, "#ffffff")], [(0, "#ffffff"), (0.45, "#b9bdc6"), (1, "#5e626b")], sky)
    for x, y, s in ((2.0, 2.4, 1.5), (8.3, 12.2, 1.1), (7.7, 3.6, 0.7), (1.9, 12.9, 0.8)):
        img = sparkle(img, x, y, s)
    img = over(img, "#ffffff", soft(seg(3.6, 14.2, 6.4, 14.2) - 0.03, 0.04) * np.clip(1 - abs(U - 5) / 1.5, 0, 1))
    return hem(img, "#ffffff"), "#050506"


def cape_blade():
    """Lichtklinge: Schwert aus Eis senkrecht vor einem Sturm aus Splittern"""
    img = ramp(V / 16, [(0, "#04070f"), (0.5, "#0b2036"), (1, "#02040a")])
    img = glow(img, "#1b6f9c", np.clip(fbm(12, 3, 5) - 0.4, 0, 1) * 0.9 * np.exp(-((U - 5) / 3.2) ** 2))
    img = glow(img, "#35c8ff", np.exp(-abs(U - 5) / 0.9) * 0.45 * np.exp(-((V - 6.5) / 5) ** 2))
    half = np.where(V < 2.6, np.clip((V - 1.0) / 1.6, 0, 1) * 0.62, 0.62 - (V - 2.6) * 0.012)
    blade = soft(abs(U - 5) - half) * (V > 1.0) * (V < 11.0)
    facet = np.where(U < 5, 0.95, 0.5) - np.exp(-((abs(U - 5) - 0.26) / 0.05) ** 2) * 0.25 + np.sin(V * 2.1 + U * 3) * 0.05
    img = glow(img, "#58dcff", np.exp(-np.clip(abs(U - 5) - half, 0, None) / 0.22) * 0.6 * (V > 0.9) * (V < 11.1))
    img = over(img, ramp(np.clip(facet, 0, 1), [(0, "#0c4a70"), (0.5, "#5fd2f5"), (1, "#f4fdff")]), blade)
    guard = soft(abs(V - 11.2 + 0.10 * (U - 5) ** 2) - (0.34 - abs(U - 5) * 0.07)) * (abs(U - 5) < 2.7)
    img = over(img, ramp((V - 10) / 1.6, [(0, "#fff2c0"), (0.5, "#d9a441"), (1, "#5d3a10")]), guard)
    grip = soft(abs(U - 5) - 0.26) * (V > 11.4) * (V < 14.0)
    img = over(img, ramp((np.sin(V * 13 + U * 5) + 1) / 2, [(0, "#0e1522"), (1, "#3d5270")]), grip)
    for y, r, c in ((14.3, 0.46, "#d9a441"), (14.3, 0.26, "#7df0ff"), (11.2, 0.3, "#7df0ff")):
        img = over(img, c, soft(np.hypot(U - 5, V - y) - r))
    img = sparkle(img, 5, 1.3, 2.2, "#dff8ff")
    rnd = random.Random(61)
    for _ in range(38):  # Eissplitter
        x, y, s, a = rnd.uniform(0.4, 9.6), rnd.uniform(0.6, 15.4), rnd.uniform(0.08, 0.3), rnd.uniform(0, 3.14)
        if abs(x - 5) < 0.9:
            continue
        p, q = (U - x) * math.cos(a) + (V - y) * math.sin(a), -(U - x) * math.sin(a) + (V - y) * math.cos(a)
        img = over(img, "#bff2ff" if rnd.random() < 0.5 else "#3aa7d6", soft(abs(p) + abs(q) * 3 - s) * rnd.uniform(0.35, 0.95))
    return img, "#06101e"


def brush(points, width, seed):
    """Tuschestrich: breit, am Rand ausgefranst, zum Ende trocken"""
    d = np.full((H, W), 99.0)
    along = np.zeros((H, W))
    for i, (a, b) in enumerate(zip(points, points[1:])):
        e = seg(*a, *b)
        along = np.where(e < d, i / len(points), along)
        d = np.minimum(d, e)
    rough = fbm(seed, 26, 40, 3)
    return soft(d - width * (0.8 + 0.35 * rough) * (1 - along * 0.35), 0.06) * np.clip(1.45 - along * 1.1 * (0.35 + rough), 0, 1)


def cape_night():
    """Weiße Nacht: Tuschekreis und Schriftzeichen auf Papier, rotes Siegel"""
    paper = fbm(5, 16, 24)
    img = ramp(V / 16, [(0, "#fbf8f1"), (1, "#ece5d6")]) - (paper * 9)[..., None]
    ring = [(5 + math.cos(t) * 3.35, 6.1 + math.sin(t) * 3.35) for t in np.linspace(-1.9, 3.9, 60)]
    img = over(img, "#14141b", brush(ring, 0.42, 7) * 0.94)
    for seed, base, tall, tone in ((4, 14.2, 2.4, "#b9b6b2"), (8, 15.0, 1.9, "#76757a"), (13, 15.8, 1.6, "#2b2b33")):  # Berge im Dunst
        top = ridge(seed, base, tall)
        img = over(img, tone, soft(top - V, 0.08) * np.clip(1.05 - (V - top) / 2.6, 0, 1))
    font = None
    for name in ["C:/Windows/Fonts/YuGothB.ttc", "C:/Windows/Fonts/msgothic.ttc", "C:/Windows/Fonts/meiryob.ttc"]:
        try:
            font = ImageFont.truetype(name, round(2.5 * W / 10))
            break
        except OSError:
            continue
    if font:
        mask = Image.new("L", (W, H))
        for ch, y in (("白", 5.9), ("夜", 8.5)):
            ImageDraw.Draw(mask).text((W / 2, y * W / 10), ch, font=font, fill=255, anchor="ms")
        img = over(img, "#14141b", np.asarray(mask, float) / 255)
    seal = soft(np.maximum(abs(U - 8.1), abs(V - 11.2)) - 0.62, 0.06) * (0.82 + 0.18 * fbm(9, 20, 30))
    img = over(img, "#c9202e", seal)
    img = over(img, "#fbf3e8", soft(abs(np.hypot(U - 8.1, V - 11.2) - 0.32) - 0.05))
    return img, "#e6dfd0"


def cape_silver():
    """Silbersterne: geschliffene Sterne auf dunklem Samt, eisblaues Licht"""
    velvet = fbm(21, 5, 8)
    img = ramp(V / 16, [(0, "#0b0d16"), (0.5, "#171b2c"), (1, "#080910")]) * (0.85 + velvet * 0.3)[..., None]
    img = glow(img, "#3c5fb8", np.exp(-((U - 5) / 2.4) ** 2) * 0.35)
    def star(img, x, y, r):
        dx, dy = U - x, V - y
        a = np.arctan2(dy, dx)
        rad = np.hypot(dx, dy)
        edge = r * 0.24 / np.clip(np.maximum(abs(np.cos(a)), abs(np.sin(a))) * 0.24 + np.minimum(abs(np.cos(a)), abs(np.sin(a))), 1e-6, None)  # vier Zacken
        side = (np.floor((a + math.pi) / (math.pi / 4)) % 2)
        img = glow(img, "#7fa8ff", np.exp(-np.clip(rad - edge, 0, None) / (r * 0.16)) * 0.45)
        return over(img, ramp(np.clip(0.25 + side * 0.55 + (1 - rad / r) * 0.35 - dy / r * 0.12, 0, 1), [(0, "#5d6a8c"), (0.5, "#c3cde6"), (1, "#ffffff")]), soft(rad - edge, 0.05))
    for x, y, r in ((5, 3.3, 2.0), (5, 8, 2.9), (5, 12.7, 2.0), (1.7, 5.6, 0.8), (8.3, 5.6, 0.8), (1.7, 10.4, 0.8), (8.3, 10.4, 0.8), (1.5, 1.6, 0.6), (8.5, 1.6, 0.6), (1.5, 14.4, 0.6), (8.5, 14.4, 0.6)):
        img = star(img, x, y, r)
    img = stars(img, 8, 60, tint="#a9c2ff")
    return hem(hem(img, "#dfe6f6"), "#6f7fa8", 0.52, 0.025), "#10131f"


def cape_eclipse():
    """Sonnenfinsternis: Strahlenkranz mit Diamantring über einem Wolkenmeer"""
    img = ramp(V / 16, [(0, "#020204"), (0.6, "#0c0d14"), (1, "#050507")])
    img = stars(img, 31, 90, 11)
    dx, dy = U - 5, V - 5.6
    d, a = np.hypot(dx, dy), np.arctan2(dy, dx)
    rays = 0.55 + 0.45 * np.sin(a * 9 + np.sin(a * 4) * 1.4) * np.sin(a * 23 + 1)
    img = glow(img, "#dfe6f4", np.exp(-np.clip(d - 2.5, 0, None) / (0.55 + rays * 0.85)) * 0.95)
    img = glow(img, "#ffb070", np.exp(-np.clip(d - 2.5, 0, None) / 0.28) * 0.5)
    img = over(img, "#010102", soft(d - 2.5))
    img = glow(img, "#ffffff", np.exp(-(abs(d - 2.5) / 0.07) ** 2) * (0.35 + 0.65 * np.clip(-(dx - dy) / 3.4, 0, 1)))
    img = sparkle(img, 5 + 2.5 * 0.72, 5.6 - 2.5 * 0.69, 3.0)
    for seed, y0, tone, lit in ((41, 11.4, "#14161f", "#aeb7c9"), (42, 12.9, "#0d0e15", "#7d869a"), (43, 14.5, "#06070a", "#4c5365")):  # Wolken mit Lichtkante
        n = fbm(seed, 4, 2)
        top = y0 - n * 1.9
        img = over(img, tone, soft(top - V, 0.3))
        img = over(img, lit, np.exp(-(np.clip(V - top, 0, None) / 0.22)) * (V > top) * np.exp(-((U - 5) / 3.4) ** 2) * 0.8)
    return img, "#07080c"


def cape_wave():
    """Seidenwellen: überlagerte Bänder aus Licht auf Schwarz"""
    img = ramp(V / 16, [(0, "#060609"), (0.5, "#0e0f16"), (1, "#040406")])
    for k in range(15):
        y = -0.5 + k * 1.18 + np.sin(U * 0.62 + k * 0.42) * (1.0 + k * 0.03) + np.sin(U * 1.35 - k * 0.7) * 0.28
        below = V - y
        sheet = (below > 0) * np.exp(-below / (0.75 + 0.35 * np.sin(U * 0.8 + k)))
        tone = 1 - k * 0.035
        img = over(img, "#08080c", (below > 0) * np.clip(1 - below / 1.6, 0, 1) * 0.6)
        img = glow(img, "#cfd6e6", sheet * 0.42 * tone * (0.55 + 0.45 * np.sin(U * 0.9 + k * 1.3)))
        img = glow(img, "#ffffff", np.exp(-(below / 0.045) ** 2) * 0.85 * tone)
    return img, "#08080a"


def cape_grid():
    """Horizont: Lichtgitter unter einer gestreiften Sonne, Eis und Weiß"""
    img = ramp(V / 16, [(0, "#04050d"), (0.35, "#0d1836"), (0.58, "#2b5f9c"), (0.605, "#c9f1ff"), (0.61, "#040713"), (1, "#0a1330")])
    img = stars(img, 6, 80, 7)
    d = np.hypot(U - 5, V - 6.7)
    img = glow(img, "#7fdcff", np.exp(-np.clip(d - 2.9, 0, None) / 1.2) * 0.5 * (V < 9.75))
    gaps = np.where(V > 6.2, ((V * 2.1) % 1) > 0.18 + (V - 6.2) * 0.13, True)
    img = over(img, ramp((V - 3.8) / 5.8, [(0, "#ffffff"), (0.5, "#b8ecff"), (1, "#4aa6e8")]), soft(d - 2.9) * (V < 9.7) * gaps)
    top = ridge(77, 9.72, 1.5)
    img = over(img, "#071022", soft(top - V, 0.04) * (V < 9.75) * (abs(U - 5) > 1.4))
    img = glow(img, "#9fe8ff", np.exp(-(abs(V - top) / 0.05) ** 2) * (abs(U - 5) > 1.4) * 0.7)
    floor = V > 9.75
    depth = 1 / np.clip(V - 9.68, 0.03, None)
    gx, gy = abs(((U - 5) * depth * 1.15 + 0.5) % 1 - 0.5) / depth, abs((depth * 3.2) % 1 - 0.5) / np.clip(depth ** 2 * 3.2, 0.1, None)
    line = np.maximum(np.exp(-(gx / 0.045) ** 2), np.exp(-(gy / 0.045) ** 2))
    img = glow(img, "#7fe3ff", floor * line * np.clip((V - 9.7) / 1.2, 0.15, 1))
    img = glow(img, "#ffffff", floor * line ** 4 * 0.45 * np.clip((V - 9.7) / 2, 0, 1))
    return glow(img, "#dff8ff", np.exp(-(abs(V - 9.73) / 0.09) ** 2)), "#060b1c"


def cape_constellation():
    """Sternbild: Lichtlinien vor blauem Nebel"""
    img = ramp(V / 16, [(0, "#04050e"), (0.5, "#0a1030"), (1, "#04040c")])
    img = glow(img, "#3c52c8", np.clip(fbm(14, 2, 4) - 0.4, 0, 1) * 1.1 * np.exp(-((U - 6 + (V - 8) * 0.35) / 2.6) ** 2))
    img = glow(img, "#a64fd0", np.clip(fbm(19, 3, 4) - 0.52, 0, 1) * 0.9 * np.exp(-((U - 3.5 - (V - 8) * 0.2) / 2.4) ** 2))
    img = stars(img, 4, 190)
    at = [(2.3, 2.4), (4, 3.7), (6, 3.0), (7.8, 4.5), (6.8, 6.8), (4.8, 7.8), (3, 6.8), (5, 10.2), (3.4, 12.3), (6.6, 12.6), (5, 14.3)]
    for a, b in [(0, 1), (1, 2), (2, 3), (3, 4), (4, 5), (5, 6), (6, 1), (5, 7), (7, 8), (7, 9), (8, 10), (9, 10)]:
        img = glow(img, "#9fc0ff", np.exp(-(seg(*at[a], *at[b]) / 0.035) ** 2) * 0.8 + np.exp(-seg(*at[a], *at[b]) / 0.16) * 0.22)
    for i, (x, y) in enumerate(at):
        img = sparkle(img, x, y, 1.9 if i % 3 == 0 else 1.1, "#e6efff")
    return img, "#070a1c"


def cape_split():
    """Kintsugi: schwarzer und weißer Marmor, von Gold zusammengehalten"""
    edge = (U - 5) + (V - 8) * 0.62 + (fbm(33, 3, 5, 4) - 0.5) * 1.5
    def marble(seed, base, vein):
        n = fbm(seed, 3, 4)
        v = np.exp(-(abs(np.sin((U * 0.7 + V * 0.5 + n * 5.5) * 1.5)) / 0.07)) + 0.5 * np.exp(-(abs(np.sin((U * -0.6 + V * 0.8 + n * 4) * 2.3)) / 0.05))
        return over(ramp(n, base), vein, v * 0.5 * (0.4 + n))
    img = np.where((edge > 0)[..., None], marble(5, [(0, "#050507"), (1, "#1b1b22")], "#8b8c98"), marble(9, [(0, "#ffffff"), (1, "#dfe0e6")], "#8d8f9c"))
    gold = abs(edge)
    for pts in ([(1.0, 4.2), (2.4, 5.6), (3.2, 5.2), (4.9, 7.6)], [(8.9, 9.0), (7.4, 9.7), (6.6, 9.1), (5.4, 8.4)], [(2.0, 14.8), (2.6, 12.9), (2.0, 11.9)], [(8.4, 1.0), (8.2, 2.6), (9.0, 3.6)]):
        gold = np.minimum(gold, path(pts) + (fbm(35, 12, 18, 3) - 0.5) * 0.12)
    img = glow(img, "#ffb93c", np.exp(-gold / 0.16) * 0.25)
    return over(img, ramp(fbm(36, 10, 16), [(0, "#9c6412"), (0.5, "#f2b93d"), (1, "#fff3bf")]), soft(gold - 0.09, 0.05)), "#101014"


def cape_circuit():
    """Platine: leuchtende Bahnen laufen in einen Kern"""
    img = ramp(V / 16, [(0, "#03080c"), (0.5, "#06161c"), (1, "#020609")])
    img = over(img, "#0a2229", (((U * 2) % 1 < 0.03) | ((V * 2) % 1 < 0.03)) * 0.5)
    rnd = random.Random(7)
    lines, ends = np.full((H, W), 9.0), []
    for i in range(26):
        side, y = (-1 if i % 2 else 1), 8 + (i // 2 - 6) * 0.26
        x, pts = 5 + side * 1.7, []
        pts.append((x, y))
        x += side * rnd.uniform(0.3, 1.5)
        pts.append((x, y))
        down = (y - 8) * 3.6 + rnd.uniform(-0.6, 0.6)
        slant = min(abs(down), abs(5 + side * 4.6 - x))
        x, y = x + side * slant, y + math.copysign(slant, down)
        pts.append((x, y))
        y = min(15.4, max(0.6, y + down * rnd.uniform(0.3, 1)))
        pts.append((x, y))
        lines = np.minimum(lines, path(pts))
        ends.append((x, y))
    img = glow(img, "#1fd6c0", np.exp(-lines / 0.2) * 0.4)
    img = over(img, "#7ffff0", soft(lines - 0.045, 0.04))
    for x, y in ends:
        e = np.hypot(U - x, V - y)
        img = over(img, "#04141a", soft(e - 0.2))
        img = neon(img, abs(e - 0.17), "#1fd6c0", 0.03, 0.9, 0.18)
    core = np.maximum(abs(U - 5), abs(V - 8))
    img = over(img, ramp((V - 6.2) / 3.6, [(0, "#12323a"), (1, "#081a20")]), soft(core - 1.75))
    img = neon(img, abs(core - 1.72), "#2ff5dc", 0.04, 1, 0.3)
    img = neon(img, abs(abs(U - 5) + abs(V - 8) - 1.05), "#2ff5dc", 0.05, 1, 0.3)
    return sparkle(img, 5, 8, 2.4, "#d8fffa"), "#04100f"


def petals(img, seed, count, tones, low=0.12, high=0.26, until=15.7):
    rnd = random.Random(seed)
    for _ in range(count):
        x, y, s, a = rnd.uniform(0.2, 9.8), rnd.uniform(0.3, until), rnd.uniform(low, high), rnd.uniform(0, 6.28)
        p, q = (U - x) * math.cos(a) + (V - y) * math.sin(a), -(U - x) * math.sin(a) + (V - y) * math.cos(a)
        img = over(img, rnd.choice(tones), soft(np.hypot(p, q * (1.7 + p / s * 0.5)) - s, 0.05) * rnd.uniform(0.6, 1))
    return img


def cape_sakura():
    """Kirschblüte: blühender Ast vor einem großen Mond"""
    img = ramp(V / 16, [(0, "#2a1440"), (0.45, "#8a3f7a"), (0.8, "#f59bb8"), (1, "#ffd9e0")])
    d = np.hypot(U - 5.6, V - 5.8)
    img = glow(img, "#ffd6e6", np.exp(-np.clip(d - 3.1, 0, None) / 1.5) * 0.5)
    img = over(img, ramp(fbm(17, 4, 6), [(0, "#ffe9ee"), (1, "#fffaf4")]), soft(d - 3.1) * 0.96)
    for seed, base, tall, tone in ((6, 13.4, 1.8, "#c86a98"), (12, 14.6, 1.6, "#8a3f78"), (15, 15.8, 1.3, "#4a1f56")):
        top = ridge(seed, base, tall)
        img = over(img, tone, soft(top - V, 0.05) * np.clip(1.1 - (V - top) / 3, 0, 1))
    boughs = [([(10.4, 9.6), (8.4, 8.4), (6.6, 7.4), (4.4, 7.0), (2.2, 5.6)], 0.26), ([(6.6, 7.4), (5.2, 5.6), (3.9, 4.4), (3.4, 2.9)], 0.15), ([(8.4, 8.4), (7.8, 6.2), (6.9, 4.2)], 0.14), ([(4.4, 7.0), (3.0, 7.9), (1.6, 8.2)], 0.1)]
    for pts, w in boughs:
        img = over(img, "#2a1028", soft(path(pts) - w * (0.55 + (U / 10) * 0.6) - (fbm(44, 14, 20, 2) - 0.5) * 0.08))
    rnd = random.Random(23)
    for pts, _ in boughs:
        for (ax, ay), (bx, by) in zip(pts, pts[1:]):
            for _ in range(9):
                t = rnd.random()
                x, y, s = ax + (bx - ax) * t + rnd.gauss(0, 0.42), ay + (by - ay) * t + rnd.gauss(0, 0.38), rnd.uniform(0.26, 0.46)
                a, turn = np.arctan2(V - y, U - x), rnd.uniform(0, 1.2)
                rad, edge = np.hypot(U - x, V - y), s * (0.62 + 0.38 * abs(np.cos((a + turn) * 2.5)))
                img = over(img, "#7a2a5a", soft(np.hypot(U - x - 0.05, V - y - 0.08) - edge, 0.14) * 0.35)
                img = over(img, ramp(np.clip(rad / s, 0, 1), [(0, "#e2557f"), (0.35, "#ffb4cb"), (1, "#fff2f6")]), soft(rad - edge, 0.05))
    return petals(img, 5, 34, ["#ffd3e0", "#ffb1c9", "#fff0f4"], 0.09, 0.18), "#4a1f4e"


def cape_koi():
    """Koi: zwei Karpfen kreisen im dunklen Teich"""
    img = ramp(np.hypot(U - 5, V - 8) / 9, [(0, "#0e4a5c"), (0.5, "#07283a"), (1, "#020b14")])
    ripple = np.zeros((H, W))
    for x, y in ((5, 8), (2, 2.4), (8.2, 13.8)):
        r = np.hypot(U - x, V - y)
        ripple += np.exp(-((r % 1.25 - 0.6) / 0.05) ** 2) * np.exp(-r / 3.0)
    img = glow(img, "#7fe0e8", ripple * 0.35)
    caust = abs(fbm(51, 6, 9, 3) - 0.5)
    img = glow(img, "#3fb6c4", np.exp(-caust / 0.03) * 0.16)
    def fish(img, turn, body, spot, seed):
        c, s = math.cos(turn), math.sin(turn)
        X, Y = (U - 5) * c + (V - 8) * s, -(U - 5) * s + (V - 8) * c
        r, a = np.hypot(X, Y), np.arctan2(Y, X)  # der Fisch liegt auf einem Bogen um die Mitte
        t, off = (a + 1.35) / 2.35, r - 3.0  # t: 0 Kopf … 1 Schwanz
        width = 0.92 * np.sqrt(np.clip(t, 0, 1)) * np.clip(1 - t, 0, 1) ** 0.7 * 1.75
        inside = soft(abs(off) - width, 0.06) * (t > 0) * (t < 0.99)
        tail = soft(abs(off - np.sin(t * 9) * 0.12) - (t - 0.88) * 3.4 * np.clip((1.26 - t) / 0.12, 0, 1), 0.08) * (t > 0.88) * (t < 1.26)
        fin = soft(np.hypot((t - 0.36) * 5.2, (abs(off) - 1.02) * 1.35) - 0.62, 0.08) * (abs(off) > 0.6)
        img = over(img, "#01060c", soft(abs(off - 0.35) - width - 0.1, 0.7) * (t > -0.02) * (t < 1.05) * 0.4)
        for part in (tail, fin):
            img = over(img, ramp(np.clip((np.sin(off * 26 + t * 8) + 1) / 2, 0, 1), [(0, spot), (1, "#fff4ea")]), part * 0.72)
        n = fbm(seed, 7, 9, 3)
        scale = np.maximum(np.sin(a * 30 + np.floor(off * 6) * math.pi) * 0.5 + 0.5, 0)
        skin = np.where((n > 0.52)[..., None], np.array(hexc(spot), float), np.array(hexc(body), float)) * (0.82 + 0.2 * scale)[..., None]
        skin = skin * (1.08 - np.clip(abs(off) / np.clip(width, 0.05, None), 0, 1) ** 2 * 0.5)[..., None]
        img = over(img, skin, inside)
        img = glow(img, "#ffffff", np.exp(-(off / 0.09) ** 2) * inside * 0.25)
        for side in (-1, 1):
            img = over(img, "#0a0a10", soft(np.hypot((t - 0.1) * 6.2, off - side * 0.36) - 0.12))
        return img
    img = fish(img, 0.4, "#fff6ee", "#f0471f", 71)
    img = fish(img, 0.4 + math.pi, "#f7f3f0", "#22242e", 72)
    for x, y, r, tone in ((1.5, 13.6, 1.3, "#1d6b4c"), (3.3, 15.1, 0.9, "#2a8a5e"), (8.7, 2.0, 1.25, "#1d6b4c"), (7.0, 0.8, 0.8, "#2a8a5e")):  # Seerosen
        a, d = np.arctan2(V - y, U - x), np.hypot(U - x, V - y)
        img = over(img, "#01060c", soft(np.hypot(U - x - 0.12, V - y - 0.18) - r, 0.3) * 0.4)
        img = over(img, tone, soft(d - r) * (abs(a - 0.8) > 0.2) * (0.86 + 0.14 * np.cos(a * 11)))
    for x, y in ((1.9, 13.2), (8.4, 2.2)):
        for k in range(3):
            a, d, s = np.arctan2(V - y, U - x) + k * 0.4, np.hypot(U - x, V - y), 0.68 - k * 0.17
            img = over(img, ("#ff9fc0", "#ffc9da", "#fff0c4")[k], soft(d - s * (0.62 + 0.38 * abs(np.cos(a * 4)))))
    return img, "#04141f"


def bolt(points, seed, steps=5, jag=0.5):
    rnd = random.Random(seed)
    for _ in range(steps):
        out = [points[0]]
        for a, b in zip(points, points[1:]):
            out += [((a[0] + b[0]) / 2 + rnd.uniform(-jag, jag), (a[1] + b[1]) / 2 + rnd.uniform(-jag, jag) * 0.4), b]
        points, jag = out, jag * 0.52
    return points


def cape_storm():
    """Gewitter: Blitze zwischen Wolkentürmen über schwarzer See"""
    img = ramp(V / 16, [(0, "#070818"), (0.4, "#1d1e4a"), (0.72, "#4a3f8f"), (0.75, "#0a0a20"), (1, "#03030c")])
    sky = V < 11.9
    main, fork, far = bolt([(5.6, 2.6), (4.6, 6.0), (5.3, 8.6), (4.5, 11.9)], 5), bolt([(4.7, 6.0), (3.2, 8.0), (2.4, 9.8)], 8), bolt([(8.4, 3.4), (7.9, 6.4), (8.5, 8.4)], 13)
    for seed, y0, wide in ((81, 2.0, 2.6), (82, 4.0, 1.9)):
        n = fbm(seed, 3, 5)
        cover = np.clip((n - 0.36 - abs(V - y0) / wide * 0.3) * 4, 0, 1)
        lit = np.clip(n - np.roll(n, round(-9 * Q), axis=0), -0.2, 0.3)
        near = np.exp(-np.hypot(U - 5.4, V - 3.4) / 2.2)
        img = over(img, ramp(np.clip(0.35 + lit * 2.2 + near * 0.6, 0, 1), [(0, "#0b0b22"), (0.5, "#39387a"), (1, "#cfd0ff")]), cover * 0.95)
    rain = np.exp(-(((U * 3.1 + V * 0.55 + np.floor(V * 1.3) * 0.37) % 1 - 0.5) / 0.05) ** 2) * (fbm(83, 20, 6, 2) > 0.5)
    img = glow(img, "#8f95e8", rain * 0.12)
    for pts, w, p in ((main, 0.05, 1), (fork, 0.025, 0.75), (far, 0.02, 0.6)):
        img = neon(img, path(pts), "#8c7bff", w, p, 0.4)
    sea = ~sky
    wave = np.sin(V * V * 0.6 + np.sin(U * 1.6 + V * 2.2) * 1.4 + fbm(84, 6, 30) * 5)
    img = glow(img, "#b7a8ff", sea * np.clip(wave, 0, 1) * np.exp(-((U - 4.6) / (0.5 + (V - 11.9) * 0.5)) ** 2) * 0.9)
    img = glow(img, "#5a57b8", sea * np.clip(wave - 0.6, 0, 1) * 0.5)
    return glow(img, "#e9e4ff", np.exp(-np.hypot((U - 4.5) / 1.6, (V - 11.9) / 0.16)) * 0.9), "#0a0a22"


def cape_galaxy():
    """Spiralgalaxie: schräge Scheibe aus Sternen mit warmem Kern"""
    img = ramp(V / 16, [(0, "#04030c"), (0.5, "#0d0826"), (1, "#03020a")])
    img = stars(img, 91, 150)
    c, s = math.cos(-0.6), math.sin(-0.6)
    X, Y = (U - 5) * c + (V - 7.6) * s, (-(U - 5) * s + (V - 7.6) * c) / 0.5
    r, a = np.hypot(X, Y), np.arctan2(Y, X)
    arms = (np.cos(2 * (a - np.log(np.clip(r, 0.05, None)) * 2.1)) * 0.5 + 0.5) ** 2.2
    n = fbm(92, 9, 14)
    disc_ = np.exp(-r / 2.1) * soft(r - 6.4, 2.5)
    img = img + ramp(np.clip(r / 5.4, 0, 1), [(0, "#ffe6c0"), (0.25, "#ff9ad0"), (0.55, "#7a6cff"), (1, "#2fb8ff")]) * (disc_ * (0.2 + 2.3 * arms * (0.35 + n)))[..., None]
    img = over(img, "#0a0416", np.clip(np.cos(2 * (a - np.log(np.clip(r, 0.05, None)) * 2.1) + 1.1), 0, 1) ** 4 * np.exp(-((r - 2.6) / 1.7) ** 2) * n * 0.75)  # Staubbänder
    rnd = np.random.default_rng(93)
    spots = np.asarray(Image.fromarray((rnd.random((H // round(3 * Q), W // round(3 * Q))) ** 26 * 255).astype("uint8")).resize((W, H), Image.BICUBIC), float) / 255
    img = glow(img, "#e8f0ff", spots * np.clip(disc_ * arms * 4, 0, 1.3))
    img = glow(img, "#fff1d6", np.exp(-(r / 0.75) ** 2) * 1.2 + np.exp(-r / 0.9) * 0.45)
    return sparkle(sparkle(img, 2, 2.6, 1.2, "#bcd8ff"), 8.2, 13.2, 1.5, "#ffc6ea"), "#08051a"


def cape_fuji():
    """Große Woge: Schaumkrone vor dem Berg im Morgenrot"""
    img = ramp(V / 16, [(0, "#f6c48e"), (0.3, "#fbe0b4"), (0.62, "#fdf0d6")])
    d = np.hypot(U - 6.9, V - 3.6)
    img = glow(img, "#ff9a60", np.exp(-np.clip(d - 1.5, 0, None) / 1.1) * 0.22)
    img = over(img, "#e2442f", soft(d - 1.55))
    for x0, x1, y in ((0.4, 4.2, 2.2), (1.4, 5.2, 2.7), (5.6, 9.8, 5.6)):
        img = over(img, "#fffaf0", soft(seg(x0, y, x1, y) - 0.13) * 0.9)
    peak = 5.9 + abs(U - 6.6) ** 0.86 * 1.55
    img = over(img, ramp((V - 5.9) / 5, [(0, "#5d7fa6"), (1, "#a8c0cf")]), soft(peak - V))
    img = over(img, "#fffdf8", soft(peak - V) * soft(V - 7.5 - 0.35 * np.sin(U * 6.5) - 0.2 * np.sin(U * 13), 0.06))
    def wave(img, crest, deep, light, seed, foam):
        body = soft(crest - V)
        depth = V - crest
        stripes = np.sin(depth * 4.2 + np.sin(U * 1.1) * 0.8)
        img = over(img, ramp(np.clip(depth / 5, 0, 1), [(0, light), (1, deep)]), body)
        img = over(img, "#d8ecf0", body * np.clip(stripes - 0.62, 0, 1) * 1.6 * np.exp(-depth / 3.5))
        rough = fbm(seed, 16, 24, 3)
        return over(img, "#fffdf6", soft(abs(depth - foam * 0.35) - foam * (0.25 + 0.9 * rough), 0.05))
    img = wave(img, 11.0 + np.sin(U * 0.9 + 0.4) * 0.5, "#1c4a74", "#4f8fb4", 95, 0.2)
    # Hauptwoge: steigt links auf, die Krone rollt nach rechts über
    img = wave(img, 13.6 - 8.2 * np.exp(-((U - 1.0) / 2.5) ** 2) + np.sin(U * 1.3) * 0.25, "#0b2a52", "#2f74a4", 96, 0.42)
    curl = [(1.0, 5.3), (2.6, 4.9), (4.0, 5.6), (4.9, 6.9), (4.8, 8.0)]
    e = path(curl)
    img = over(img, "#2f74a4", soft(e - 0.55 + np.clip(U - 1, 0, 9) * 0.05))
    img = over(img, "#fffdf6", soft(path([(x + 0.12, y - 0.34) for x, y in curl]) - 0.3 - (fbm(97, 18, 26, 2) - 0.5) * 0.5))
    rnd = random.Random(98)
    for i in range(46):  # Gischt und Finger der Krone
        (ax, ay), (bx, by) = rnd.choice(list(zip(curl, curl[1:])))
        t = rnd.random()
        img = over(img, "#fffdf6", soft(np.hypot(U - (ax + (bx - ax) * t + rnd.gauss(0.35, 0.4)), V - (ay + (by - ay) * t + rnd.gauss(0.2, 0.6))) - rnd.uniform(0.05, 0.2)))
    img = wave(img, 14.6 + np.sin(U * 1.2 + 2.4) * 0.5, "#071d3c", "#1f5c8c", 99, 0.22)
    return img * (0.96 + 0.06 * fbm(94, 30, 40, 2))[..., None], "#0b2a52"


SCENES = {f.__name__: f for f in (whitevisuals, orbit, raster, cape_mono, cape_blade, cape_night, cape_silver, cape_eclipse, cape_wave, cape_grid, cape_constellation,
                                   cape_split, cape_aurora, cape_sunset, cape_circuit, cape_sakura, cape_koi, cape_storm, cape_galaxy, cape_fuji)}


def scene(design):
    art, lining = SCENES[design]()
    fold = 1 + 0.05 * np.sin(U * 1.9 + 0.6) - 0.10 * np.clip((abs(U - 5) - 4.6) / 0.4, 0, 1)  # weiche Falten, Saum
    front = Image.fromarray(np.clip(art * fold[..., None], 0, 255).astype("uint8")).resize((160, 256), Image.LANCZOS)
    out = Image.new("RGB", (1024, 512), hexc(lining))  # Futter und Elytra in der Grundfarbe
    out.paste(front, (16, 16))
    out.paste(front.crop((0, 0, 1, 256)).resize((16, 256)), (0, 16))  # Kanten in der Farbe des Randes
    out.paste(front.crop((159, 0, 160, 256)).resize((16, 256)), (176, 16))
    out.paste(front.crop((0, 0, 160, 1)).resize((160, 16)), (16, 0))
    out.paste(front.crop((0, 255, 160, 256)).resize((160, 16)), (176, 0))
    return out


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for design in SCENES:
        scene(design).save(OUT / f"{design}.png", optimize=True)
    # weiße Fläche für Voxel-Cosmetics (Farbe kommt aus den Ecken)
    Image.new("RGBA", (16, 16), (255, 255, 255, 255)).save(OUT.parent / "effect" / "white.png")
    print("ok", len(SCENES), "capes", OUT)
