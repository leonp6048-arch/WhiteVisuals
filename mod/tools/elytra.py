"""Elytra-Designs (Modul „elytraskin“): 1024×512, sechzehnfaches Raster der Vanilla-Textur. Eigene Zeichnungen, nichts übernommen.

Wie in Vanilla ist nur die Rückfläche des Flügels gemalt: U = 0 Vorderkante am Körper, U = 10 hintere Kante, V = 20 Spitze.
Aufruf aus WhiteVisuals/: python mod/tools/elytra.py [ely_… nur diese]
"""
import math
import random
import sys
from pathlib import Path
import numpy as np
from PIL import Image
import capes
from capes import fbm, glow, hexc, over, ramp, seg, soft

capes.grid(20)
U, V, W, H = capes.U, capes.V, capes.W, capes.H
OUT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/whitevisuals/textures/elytra"
K = 16


def stops(*colors):
    return [(i / (len(colors) - 1), c) for i, c in enumerate(colors)]


def blank():
    return np.zeros((H, W, 3)), np.zeros((H, W))


def plume(state, x, y, angle, long, wide, colors, shine, seed, eye=None):
    """Eine Feder: Kiel, schräge Äste, Glanz, Schatten auf dem, was darunter liegt"""
    img, alpha = state
    c, s = math.cos(angle), math.sin(angle)
    p, q = ((U - x) * c + (V - y) * s) / long, -(U - x) * s + (V - y) * c
    q = q - 0.35 * wide * np.sin(np.clip(p, 0, 1) * 2.2)  # leicht gebogen
    half = wide * np.clip(np.clip(p + 0.12, 0, None) ** 0.35, 0, 1) * np.sqrt(np.clip(1 - np.clip((p - 0.62) / 0.38, 0, 1) ** 2.2, 0, 1))
    split = 0.05 * wide * (np.sin(p * 41 + seed) > 0.93)  # kleine Lücken in der Fahne
    inside = soft(abs(q) - half + split, 0.05) * (p > -0.1) * (p < 1)
    img = over(img, "#000008", soft(np.hypot(np.clip(-p, 0, None) * 9, np.clip(abs(q - 0.12) - half, 0, None)) - 0.02, 0.5) * (p < 1) * 0.42 * (alpha > 0.5))
    skin = ramp(np.clip(p, 0, 1), colors)
    barbs = np.sin((p * long * 1.0 - abs(q) * 0.9) * 26 + seed) * 0.05 + np.sin((p * long - abs(q) * 0.9) * 61) * 0.03
    body = np.clip(q / np.clip(half, 0.05, None), -1, 1)
    skin = skin * (1 + barbs - 0.24 * np.clip(body, 0, 1) ** 2 + 0.10 * np.clip(-body, 0, 1))[..., None]
    if eye:
        e = np.hypot((p - 0.76) * long / 1.0, q * 1.15) / wide
        for r, tone in zip((1.0, 0.76, 0.52, 0.3), eye):
            skin = over(skin, tone, soft(e - r, 0.08))
    skin = over(skin, shine, np.exp(-(q / 0.035) ** 2) * np.clip(1.05 - p, 0, 1) * 0.8)
    skin = over(skin, shine, np.exp(-((abs(q) - half) / 0.04) ** 2) * 0.28)
    return over(img, skin, inside), np.maximum(alpha, inside)


def feathered(outer, middle, inner, shine, edge, eye=None):
    """Drei Lagen: Schwungfedern, Armdecken, kleine Decken, dazu die feste Vorderkante"""
    state = blank()
    for i in range(14, -1, -1):  # unten zuerst, oben liegt auf
        t = i / 14
        state = plume(state, 0.6 + t * 0.5, 1.4 + t * 10.8, 0.34 + t * 0.98, 9.3 + 1.7 * math.sin(t * 2.6) - t * 1.9, 0.92, outer, shine, i, eye)
    for i in range(13, -1, -1):
        t = i / 13
        state = plume(state, 0.4 + t * 0.3, 1.0 + t * 10.6, 0.42 + t * 0.9, 6.0 + math.sin(t * 2.8) - t * 0.6, 0.76, middle, shine, i + 30)
    for row in (2, 1, 0):
        for i in range(16, -1, -1):
            t = i / 16
            state = plume(state, 0.1 + row * 0.75, 0.5 + t * (12.4 - row * 0.6) + (row % 2) * 0.35, 0.62 + t * 0.7, 2.1, 0.52, inner, shine, i + 60 + row * 20)
    img, alpha = state
    bone = soft(U - 0.55 + 0.2 * np.clip(V / 14, 0, 1), 0.06) * (V < 14.2)
    img = over(img, ramp(np.clip(U / 0.55, 0, 1), stops("#ffffff", edge, edge)), bone)
    return img, np.maximum(alpha, bone)


def membrane(skin, bone, vein, tip):
    """Flughaut zwischen Knochenfingern, von hinten beleuchtet, mit Adern und Krallen"""
    root = (0.5, 1.2)
    ends = [(9.4, 2.6), (9.7, 7.2), (8.9, 12.0), (6.6, 16.4), (2.4, 19.3)]
    a = np.arctan2(V - root[1], U - root[0])
    r = np.hypot(U - root[0], V - root[1])
    angles = [math.atan2(y - root[1], x - root[0]) for x, y in ends]
    longs = [math.hypot(x - root[0], y - root[1]) for x, y in ends]
    along = np.interp(a, angles, longs)
    pos = np.interp(a, angles, range(len(ends)))
    between = 1 - abs((pos % 1) * 2 - 1)  # 0 am Knochen, 1 in der Mitte
    limit = along - np.sin(between * math.pi / 2) ** 1.3 * 1.55
    alpha = soft(r - limit, 0.05) * (a > angles[0] - 0.01) * (a < angles[-1] + 0.35)
    alpha = np.maximum(alpha, (V < 13) * soft(U - 0.7))  # Ansatz am Körper
    n = fbm(5, 5, 9)
    img = ramp(np.clip(r / 15 + (n - 0.5) * 0.35, 0, 1), skin)
    img = img * (0.62 + 0.55 * between ** 0.8)[..., None]
    folds = np.sin(between * 9 + r * 0.7 + n * 3) * 0.5 + 0.5
    img = glow(img, vein, folds * between * 0.10)
    net = np.minimum(abs(fbm(6, 6, 10, 4) - 0.5), abs(fbm(7, 9, 14, 3) - 0.5) * 1.6)
    img = glow(img, vein, np.exp(-net / 0.012) * 0.5 * np.clip(between * 2, 0, 1) + np.exp(-net / 0.05) * 0.14)
    img = glow(img, vein, np.exp(-np.clip(limit - r, 0, None) / 0.12) * 0.55 * (r > 3))
    for (x, y), long in zip(ends, longs):
        d = seg(*root, x, y)
        wide = 0.34 - 0.024 * r + 0.10 * np.exp(-((r - long * 0.52) / 0.35) ** 2)
        cover = soft(d - np.clip(wide, 0.07, None))
        img = over(img, "#000000", soft(d - wide - 0.1, 0.3) * 0.4)
        img = over(img, ramp(np.clip(1 - d / np.clip(wide, 0.07, None), 0, 1), bone), cover * (r < long + 0.1))
        claw = soft(np.hypot(U - x, (V - y)) - 0.3)
        img, alpha = over(img, tip, claw), np.maximum(alpha, np.maximum(claw, cover * (r < long + 0.1)))
    lead = soft(U - 0.5) * (V < 14)
    return over(img, ramp(np.clip(U / 0.5, 0, 1), bone), lead), np.maximum(alpha, lead)


def leaf(top=1.0, wave=0.0, seed=1):
    """Glatter Umriss: oben schmal, in der Mitte voll, unten spitz auslaufend"""
    limit = np.interp(V, [0, 1.5, 4, 8, 12, 15, 17.5, 19.2, 19.9], [4.8, 6.6, 8.6, 9.7, 9.5, 8.2, 6.0, 3.2, 0.6]) * top
    if wave:
        limit = limit - wave * (0.5 + 0.5 * np.sin(V * 3.1 + np.sin(V * 0.9) * 2))
    return soft(U - limit, 0.05), limit


def crystal(colors, line, seed, cells=34, veins=None):
    """Kristallplatten: jede Fläche mit eigener Neigung, Kanten im Licht"""
    alpha, limit = leaf()
    rnd = random.Random(seed)
    pts = [(rnd.uniform(-0.5, 10.5), rnd.uniform(-0.5, 20.5), rnd.random(), rnd.uniform(0, 6.28)) for _ in range(cells)]
    d = np.stack([np.hypot(U - x, (V - y) * 0.72 + (U - x) * 0.3) for x, y, _, _ in pts])
    order = np.argsort(d, axis=0)[:2]
    near, second = np.take_along_axis(d, order[:1], 0)[0], np.take_along_axis(d, order[1:], 0)[0]
    tone = np.array([p[2] for p in pts])[order[0]]
    lean = np.array([p[3] for p in pts])[order[0]]
    px, py = np.array([p[0] for p in pts])[order[0]], np.array([p[1] for p in pts])[order[0]]
    slope = ((U - px) * np.cos(lean) + (V - py) * np.sin(lean)) * 0.13
    cut = np.sign((U - px) * np.sin(lean) - (V - py) * np.cos(lean)) * 0.07  # zweite Schlifffläche
    img = ramp(np.clip(tone * 0.55 + V / 20 * 0.4 + slope + cut, 0, 1), colors)
    gap = second - near
    img = glow(img, line, np.exp(-gap / 0.05) * 0.8 + np.exp(-gap / 0.3) * 0.18)
    if veins:
        img = over(img, veins, np.exp(-(gap / 0.07) ** 2))
        img = glow(img, veins, np.exp(-gap / 0.35) * 0.55)
    img = glow(img, "#ffffff", np.exp(-((U + V * 0.4 - 7.4) / 0.35) ** 2) * 0.16 + np.exp(-((U + V * 0.4 - 11.6) / 0.6) ** 2) * 0.10)
    return glow(img, line, np.exp(-np.clip(limit - U, 0, None) / 0.14) * 0.7 + np.exp(-U / 0.14) * 0.5), alpha


def silk(colors, seed, stars=0, rim="#ffffff"):
    """Fließendes Licht mit gewelltem Saum"""
    alpha, limit = leaf(1.02, 0.55)
    n = fbm(seed, 2, 3)
    flow = np.sin(V * 0.34 + n * 4 + np.sin(U * 0.5) * 0.7) * 0.5 + 0.5
    img = ramp(np.clip(flow * 0.75 + n * 0.3, 0, 1), colors)
    rays = fbm(seed + 1, 16, 2.4, 4)
    img = img * (0.55 + 0.75 * rays)[..., None]
    folds = np.sin(U * 1.5 + np.sin(V * 0.45 + n * 3) * 1.7)
    img = glow(img, "#ffffff", np.clip(folds - 0.72, 0, 1) * 0.75)
    img = img * (1 - np.clip(-folds - 0.4, 0, 1) * 0.35)[..., None]
    if stars:
        rnd = random.Random(seed)
        for _ in range(stars):
            x, y, s = rnd.uniform(0.2, 9.8), rnd.uniform(0.3, 19.6), rnd.choice([0.05, 0.06, 0.09])
            img = glow(img, "#ffffff", np.exp(-((U - x) ** 2 + (V - y) ** 2) / s ** 2))
        for x, y, s in ((3, 4, 1.4), (6.8, 8.6, 1.9), (3.9, 13.4, 1.3), (7.2, 13.9, 0.9)):
            img = capes.sparkle(img, x, y, s)
    return glow(img, rim, np.exp(-np.clip(limit - U, 0, None) / 0.12) * 0.85 + np.exp(-U / 0.1) * 0.4), alpha


def mecha(plate, light, hexes=False):
    """Panzerplatten mit Leuchtfugen; hexes = Wabennetz statt Lamellen"""
    alpha, limit = leaf()
    brushed = np.repeat(np.random.default_rng(3).random((1, W)), H, 0) * 0.08
    row = np.floor((V + U * 0.35) / 1.75)
    inside = ((V + U * 0.35) / 1.75) % 1
    img = ramp(np.clip(0.75 - inside * 0.55 + (row % 3) * 0.08 + brushed, 0, 1), plate)
    if hexes:
        gx, gy = U / 0.95, V / 0.95 / 0.8660254
        q = np.minimum.reduce([np.hypot((gx - 0.5 * o) % 1 - 0.5, ((gy - o) / 2 % 1 - 0.5) * 2 * 0.8660254) for o in (0, 1)])
        img = ramp(np.clip(0.2 + fbm(8, 4, 7) * 0.7 - q * 0.4, 0, 1), plate)
        pulse = np.clip(np.sin(V * 0.55 - U * 0.4) * 0.5 + 0.65, 0.12, 1)
        tone = ramp(np.clip(U / 10 * 0.6 + V / 20 * 0.5, 0, 1), light)
        edge = np.exp(-(np.clip(0.52 - q, 0, None) / 0.05) ** 2)
        img = img + tone * ((edge * 0.95 + np.exp(-np.clip(0.52 - q, 0, None) / 0.14) * 0.3) * pulse)[..., None]
        rim = np.exp(-np.clip(limit - U, 0, None) / 0.13) + np.exp(-abs(U - 0.3) / 0.1)
        return img + tone * rim[..., None], alpha
    img = over(img, "#05070a", np.exp(-(np.minimum(inside, 1 - inside) / 0.035) ** 2))
    img = glow(img, "#ffffff", np.exp(-((inside - 0.08) / 0.03) ** 2) * 0.35)
    slot = (inside > 0.42) * (inside < 0.6) * (U > 3.6 + (row % 2) * 0.7) * (U < limit - 1.0)
    img = over(img, "#03110d", soft(0.5 - slot.astype(float)))
    tone = ramp(np.clip(V / 20, 0, 1), light)
    img = np.where((slot > 0)[..., None], tone, img)
    haze = np.asarray(Image.fromarray((slot * 255).astype("uint8")).resize((W // 24, H // 24), Image.BOX).resize((W, H), Image.BICUBIC), float) / 255
    img = img + tone * (haze * 0.55)[..., None]
    for x in (1.0, 2.2):
        img = over(img, "#05070a", soft(abs(U - x) - 0.06))
    img = img + tone * (np.exp(-(abs(U - 1.6) / 0.09) ** 2) + np.exp(-abs(U - 1.6) / 0.35) * 0.4)[..., None]
    bolts = np.hypot((V % 1.75) - 0.9, U - 0.5)
    img = over(over(img, "#0a0d12", soft(bolts - 0.2)), plate[-1][1], soft(bolts - 0.13))
    return img + tone * np.exp(-np.clip(limit - U, 0, None) / 0.1)[..., None] * 0.6, alpha


def butterfly(colors, dark, dots, eye=None):
    """Schmetterling: Vorder- und Hinterflügel, dunkle Adern, Rand mit Perlen"""
    fore = np.hypot((U - 3.6) / 6.0, (V - 5.4 + U * 0.12) / 6.2) - 1 + 0.10 * np.cos(np.arctan2(V - 5.4, U - 3.6) * 3)
    hind = np.hypot((U - 3.4) / 5.4, (V - 14.0) / 5.6) - 1 + 0.045 * np.cos(np.arctan2(V - 14, U - 3.4) * 9)
    shape = np.minimum(fore * 5.8, hind * 5.2)
    alpha = np.maximum(soft(shape, 0.06), soft(U - 0.6) * (V > 1) * (V < 18))
    top = fore * 5.8 < hind * 5.2
    root = np.where(top, np.hypot(U, V - 8.6), np.hypot(U, V - 10.4))
    img = ramp(np.clip(root / 9.5 + (fbm(3, 7, 12) - 0.5) * 0.18, 0, 1), colors)
    ang = np.arctan2(V - np.where(top, 8.8, 10.2), U + 0.6)
    veins = abs(((ang * np.where(top, 3.4, 3.6)) + 0.5) % 1 - 0.5) * root / 3.4
    img = over(img, dark, np.exp(-(veins / (0.075 + 0.012 * root)) ** 2) * np.clip(root / 1.5, 0, 1))
    img = img * (0.88 + 0.12 * np.sin(root * 9 + ang * 30) ** 2)[..., None]
    border = np.clip(-shape, 0, None)
    img = over(img, dark, soft(border - 1.25 - 0.18 * np.sin(ang * 22), 0.35))
    img = over(img, dark, soft(np.minimum(abs(fore * 5.8 - hind * 5.2), 9) - 0.12, 0.08) * (border < 9))
    for depth, size in ((0.42, 0.15), (0.92, 0.22)):  # Perlen im Rand
        cell = abs((ang * 6.2 + depth) % 1 - 0.5) * root / 6.2
        img = over(img, dots, soft(np.hypot(cell, border - depth) - size))
    if eye:
        for x, y, s in ((5.4, 4.6, 1.0), (4.8, 14.6, 1.15)):
            d = np.hypot(U - x, V - y) / s
            for r, tone in zip((1, 0.78, 0.5, 0.24), eye):
                img = over(img, tone, soft(d - r, 0.07))
            img = over(img, "#ffffff", soft(np.hypot(U - x + 0.22 * s, V - y + 0.25 * s) - 0.12 * s))
    return over(img, dark, soft(U - 0.5)), alpha


def scales(a, b, line, shine):
    """Koi: überlappende Schuppen mit roten Flecken"""
    alpha, limit = leaf(1, 0.3)
    size = 1.05
    img = np.zeros((H, W, 3))
    spot = fbm(26, 3, 6)
    for row in range(int(20 / 0.62) + 2, -2, -1):  # untere Reihe zuerst
        y = row * 0.62
        cx = (np.floor(U / size + (row % 2) * 0.5) + 0.5 - (row % 2) * 0.5) * size
        d = np.hypot(U - cx, (V - y) * 0.9) / (size * 0.62)
        own = soft(d - 1, 0.08) * (V > y - 0.35)
        patch = capes.soft(0.52 - spot, 0.05)[..., None]
        tone = (np.array(hexc(a), float) * (1 - patch) + np.array(hexc(b), float) * patch) * (1.08 - 0.42 * np.clip((y + 0.75 - V) / 0.9, 0, 1))[..., None]
        img = over(img, tone, own)
        img = over(img, line, own * np.exp(-((d - 0.93) / 0.07) ** 2) * 0.65)
        img = glow(img, shine, own * np.exp(-((d - 0.7) / 0.1) ** 2) * 0.16)
    fin = np.clip((U - limit + 1.6) / 1.6, 0, 1)
    img = over(img, ramp(np.sin(V * 11 + U * 2) * 0.5 + 0.5, stops(b, "#fff4ea")), fin * 0.85)
    return over(img, line, soft(U - 0.45)), alpha


DESIGNS = {
    "ely_aetheris": lambda: feathered(stops("#eaf8ff", "#bfe9f7", "#49dcb0", "#12806a"), stops("#ffffff", "#d3f0fa", "#79dfd0"), stops("#ffffff", "#e6f6fc"), "#ffffff", "#c9ecf7"),
    "ely_noir": lambda: feathered(stops("#2a3038", "#171b21", "#0b0d11", "#14705a"), stops("#3a424d", "#1e232b", "#0f1216"), stops("#4d5764", "#262c35"), "#5dffd0", "#2b323b"),
    "ely_angel": lambda: feathered(stops("#ffffff", "#fffaf0", "#f0e2c4", "#e0b75c"), stops("#ffffff", "#fff8ea", "#f0ddb4"), stops("#ffffff", "#fff6e6"), "#fff2c4", "#eec968"),
    "ely_phoenix": lambda: feathered(stops("#fff3a8", "#ffb22e", "#f04a18", "#7a0d1c"), stops("#fff6c8", "#ffc342", "#f26a1c"), stops("#fffbe0", "#ffd860"), "#fff7c0", "#ffcf52"),
    "ely_sakura": lambda: feathered(stops("#fff4f8", "#ffd0e0", "#ff9dbf", "#d6568c"), stops("#ffffff", "#ffe2ec", "#ffb6cf"), stops("#ffffff", "#ffeef4"), "#ffffff", "#ffc6d9"),
    "ely_raven": lambda: feathered(stops("#2b2d44", "#1a1a2c", "#2f2468", "#7a5cf0"), stops("#34364e", "#1e1e32", "#35296e"), stops("#474a66", "#25263a"), "#a896ff", "#2c2d42"),
    "ely_peacock": lambda: feathered(stops("#0f6a5a", "#17a07a", "#58c456", "#2a7f3c"), stops("#0c3f7a", "#1470b8", "#19a8b4"), stops("#1a3c9c", "#2f7fe0"), "#d8ffb0", "#1a3c9c", ("#c9a23a", "#27b8a8", "#1b4fd0", "#0a1238")),
    "ely_dragon": lambda: membrane(stops("#4a0812", "#b01c22", "#ff5a2c"), stops("#16060a", "#5a2026", "#c9857a"), "#ff8a3c", "#f3e0c8"),
    "ely_void": lambda: membrane(stops("#12062a", "#3b1580", "#8a3cf0"), stops("#08040f", "#2c1a4a", "#8a6ac0"), "#c98aff", "#e6d0ff"),
    "ely_storm": lambda: membrane(stops("#071226", "#15407c", "#3f9cf0"), stops("#05080f", "#22344e", "#9cc4e8"), "#8fe4ff", "#eaf8ff"),
    "ely_frost": lambda: crystal(stops("#ffffff", "#c4ecfc", "#6cc0ef", "#2470b4"), "#dff6ff", 1),
    "ely_emerald": lambda: crystal(stops("#d8ffe8", "#46e08c", "#12935a", "#063c28"), "#b8ffd8", 2),
    "ely_obsidian": lambda: crystal(stops("#3a3444", "#1a1620", "#0a080d"), "#5a4a70", 7, 30, "#ff6a24"),
    "ely_aurora": lambda: silk(stops("#07202c", "#12806e", "#4bf0b4", "#4aa8ff", "#8a5cff"), 11, 0, "#c8ffe8"),
    "ely_galaxy": lambda: silk(stops("#0b0a24", "#2c1a6c", "#8a34b8", "#f062c8", "#2a3aa0"), 17, 90, "#e8c8ff"),
    "ely_mecha": lambda: mecha(stops("#151a21", "#3c4653", "#aab6c4"), stops("#7dffe0", "#2fe0c0")),
    "ely_cyber": lambda: mecha(stops("#06060e", "#10101e", "#1c1c34"), stops("#2ff0ff", "#7a6cff", "#ff3fc8"), True),
    "ely_butterfly": lambda: butterfly(stops("#d8fbff", "#48c6ff", "#1c6cf0", "#12308c"), "#070a14", "#eaf8ff", ("#070a14", "#ffd36a", "#1a2a7a", "#070a14")),
    "ely_monarch": lambda: butterfly(stops("#ffe07a", "#ffa52a", "#f2661a", "#b8340f"), "#120806", "#fff6e6"),
    "ely_koi": lambda: scales("#fbf4ec", "#ee3f1c", "#8c2a18", "#ffffff"),
}

if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    w, h = 10 * K, 20 * K
    for name, make in DESIGNS.items():
        if len(sys.argv) > 1 and name not in sys.argv[1:]:
            continue
        art, alpha = make()
        wing = Image.fromarray(np.dstack([np.clip(art, 0, 255), alpha * 255]).astype("uint8"), "RGBA")
        small = np.asarray(wing.convert("RGBa").resize((w, h), Image.LANCZOS).convert("RGBA")).copy()
        small[..., 3] = np.where(small[..., 3] > 127, 255, 0)  # das Spiel kennt hier nur an oder aus
        small[small[..., 3] == 0] = 0
        assert (small[..., 3] > 0).mean() > 0.5, name
        img = Image.new("RGBA", (64 * K, 32 * K))
        img.paste(Image.fromarray(small, "RGBA"), (36 * K, 2 * K))
        img.paste(Image.fromarray(np.repeat(small[:, :1], 2 * K, 1), "RGBA"), (34 * K, 2 * K))  # schmale Vorderkante
        img.save(OUT / f"{name}.png", optimize=True)
    print("ok", len(DESIGNS), "elytra")
