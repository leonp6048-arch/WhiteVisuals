"""Elytra-Designs (Modul „elytraskin“): 256x128, vierfaches Raster der Vanilla-Textur. Eigene Zeichnungen, nichts übernommen.

Wie in Vanilla ist nur die Rückfläche des Flügels gemalt: u = 0 Vorderkante am Körper, u = 1 hintere Kante, v = 1 Spitze.
Aufruf aus WhiteVisuals/: python mod/tools/elytra.py
"""
import math
from pathlib import Path
from PIL import Image

OUT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/whitevisuals/textures/elytra"
K = 4
W, H = 10 * K, 20 * K


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


def ramp(stops, t):
    t = max(0.0, min(0.9999, t)) * (len(stops) - 1)
    i = int(t)
    return mix(rgb(stops[i]), rgb(stops[i + 1]), t - i)


def rnd(x, y, seed=0):
    return (math.sin(x * 12.9898 + y * 78.233 + seed * 37.7) * 43758.5453) % 1


def noise(x, y, seed=0):
    ix, iy = math.floor(x), math.floor(y)
    fx, fy = x - ix, y - iy
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    a = rnd(ix, iy, seed) * (1 - fx) + rnd(ix + 1, iy, seed) * fx
    b = rnd(ix, iy + 1, seed) * (1 - fx) + rnd(ix + 1, iy + 1, seed) * fx
    return a * (1 - fy) + b * fy


def width(v):
    """Umriss: am Körper schmal, in der Mitte voll, Spitze rund auslaufend"""
    return min(0.55 + v * 1.3, 1.0) * (1 if v < 0.72 else math.sqrt(max(0, 1 - ((v - 0.72) / 0.29) ** 2)) * 0.45 + 0.55)


def feather(stops, edge, n=11):
    def at(u, v):
        slant = v * n - u * 2.2  # Schwungfedern liegen schräg nach außen
        f = slant % 1
        limit = width(v) - 0.13 * abs(f * 2 - 1) ** 2
        if u > limit:
            return None
        c = ramp(stops, u * 0.75 + v * 0.3)
        c = mix(c, (0, 0, 0), 0.32 * max(0, 1 - f * 7))          # Schatten der Feder darüber
        c = mix(c, (255, 255, 255), 0.22 if abs(f - 0.5) < 0.07 else 0)  # Kiel
        if u < 0.42:  # Deckfedern: kleinere Schuppen
            g = (v * n * 1.7 + (0.5 if int(u * 9) % 2 else 0)) % 1
            c = mix(ramp(stops, u * 0.5), (0, 0, 0), 0.2 * max(0, 1 - g * 4))
        if u < 0.1:
            c = mix(rgb(edge), c, u / 0.14)
        return c
    return at


def membrane(skin, bone, vein=None):
    ends = [0.24, 0.48, 0.72, 0.98]

    def at(u, v):
        gap = min(abs(v - e + (1 - u) * e * 0.55) for e in ends)     # Knochen fächern vom Ansatz aus
        between = min(1, gap / 0.12)
        if u > width(v) - 0.15 * between:
            return None
        if u < 0.09 or gap < 0.012 + 0.012 * (1 - u):
            return mix(rgb(bone), (255, 255, 255), 0.18 if int(v * 80) % 5 == 0 else 0)
        c = mix(ramp(skin, u * 0.8 + v * 0.2), (0, 0, 0), 0.28 * (1 - between))
        if vein and abs(noise(u * 7, v * 14, 3) - 0.5) < 0.03:
            c = mix(c, rgb(vein), 0.75)
        return c
    return at


def crystal(stops, line, seed):
    cells = [(rnd(i, 1, seed), rnd(i, 2, seed) * 1.05, rnd(i, 3, seed)) for i in range(26)]

    def at(u, v):
        d = sorted((math.hypot(u - x, (v - y) * 2), s) for x, y, s in cells)
        if u > width(v) - 0.14 * d[0][1]:
            return None
        if d[1][0] - d[0][0] < 0.035 or u < 0.05:
            return rgb(line)
        return mix(ramp(stops, d[0][1] * 0.6 + v * 0.4), (255, 255, 255), 0.35 * max(0, 0.5 - d[0][0] * 3))
    return at


def silk(stops, stars=0, flow=1.0):
    def at(u, v):
        if u > width(v) - 0.05 * (0.5 + 0.5 * math.sin(v * 40)):
            return None
        c = ramp(stops, v * 0.7 + noise(u * 3, v * 5, 5) * 0.45 * flow)
        fold = 0.5 + 0.5 * math.sin(u * 22 + noise(v * 4, 0, 2) * 5)
        c = mix(c, (0, 0, 0), 0.16 * fold)
        if stars and rnd(int(u * W), int(v * H), 9) > 1 - stars:
            c = (255, 255, 255)
        return mix((255, 255, 255), c, min(1, 0.55 + u * 6))
    return at


def panel(u, v):
    if u > width(v) - (0.1 if int(v * 8) % 2 else 0):
        return None
    c = ramp(["#aab4c0", "#6a7480", "#3a424c"], u + 0.1 * (int(v * 8) % 2))
    if (v * 8) % 1 < 0.09 or abs(u - 0.42) < 0.02:
        c = rgb("#1a1f26")
    if abs(u - 0.2) < 0.03 or (0.45 < (v * 8) % 1 < 0.6 and u > 0.55):
        c = rgb("#6dffd0")
    return c


def butterfly(u, v):
    if u > width(v) - 0.09 * (0.5 + 0.5 * math.cos(v * 38)):
        return None
    rim = u > width(v) - 0.2 or u < 0.06 or v > 0.93
    vein = min(abs(v - e + (1 - u) * e * 0.6) for e in (0.2, 0.4, 0.6, 0.8, 1.0)) < 0.012
    if rim:
        return (255, 255, 255) if rnd(int(u * 14), int(v * 28), 4) > 0.86 else rgb("#0e1118")
    if vein:
        return rgb("#0e1118")
    d = math.hypot(u - 0.5, (v - 0.7) * 2)
    if d < 0.16:
        return rgb("#ffffff") if d < 0.05 else rgb("#0e1118") if d < 0.1 else rgb("#dff6ff")
    return ramp(["#1b3f9c", "#2f8fe8", "#5fe0ff"], u * 0.5 + v * 0.6)


DESIGNS = {
    "ely_aetheris": feather(["#ffffff", "#e4f3fb", "#9fd9ee", "#3bd6a4"], "#ffffff"),
    "ely_noir": feather(["#4a535e", "#1c2128", "#0c0f14", "#1d6e5c"], "#6dffd0"),
    "ely_angel": feather(["#ffffff", "#fbf7ec", "#e6dcc4"], "#e9c46a"),
    "ely_phoenix": feather(["#fff2b0", "#ffb02e", "#f0521e", "#8a1420"], "#fff6d0"),
    "ely_sakura": feather(["#ffffff", "#ffe3ee", "#ffb3cf", "#e06a9a"], "#ffffff"),
    "ely_raven": feather(["#3a3f52", "#1b1d2a", "#2b2350", "#5a3fa8"], "#8f7bff"),
    "ely_dragon": membrane(["#7a1420", "#c42a30", "#ff6a3a"], "#2a0c10", "#ff9a4a"),
    "ely_void": membrane(["#0e0818", "#2a1450", "#6a2fd0"], "#0a0610", "#c07aff"),
    "ely_frost": crystal(["#ffffff", "#bfe9fb", "#6fc3f0", "#2f7fc0"], "#eefaff", 1),
    "ely_emerald": crystal(["#c8ffe0", "#4be08a", "#1a9a58", "#0c5a38"], "#eafff2", 2),
    "ely_aurora": silk(["#0c1c2c", "#1f8a7a", "#4be0b0", "#5fb8ff", "#8a6aff"]),
    "ely_galaxy": silk(["#0a0a1e", "#241a5a", "#5a2f9c", "#c05ad0", "#1a2a6a"], stars=0.02, flow=1.6),
    "ely_mecha": panel,
    "ely_butterfly": butterfly,
}

if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for name, at in DESIGNS.items():
        img = Image.new("RGBA", (64 * K, 32 * K))
        px = img.load()
        filled = 0
        for y in range(H):
            for x in range(W):
                c = at((x + 0.5) / W, (y + 0.5) / H)
                if c is None:
                    continue
                filled += 1
                px[36 * K + x, 2 * K + y] = tuple(round(max(0, min(255, i))) for i in c) + (255,)
                if x == 0:  # schmale Vorderkante
                    for s in range(2 * K):
                        px[34 * K + s, 2 * K + y] = px[36 * K, 2 * K + y]
        assert filled > W * H * 0.55, name
        img.save(OUT / f"{name}.png", optimize=True)
    print("ok", len(DESIGNS), "elytra")
