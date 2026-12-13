"""Eigene Schwert-Designs (nur Aussehen): 32x32-Texturen, Modelle und die Item-Modelle aller Schwerter.

Je Design eine Item-Definition whitevisuals:sword_<design>; SwordLook.java lenkt jedes eigene Schwert (auch Netherite)
dorthin um, wenn das Modul an ist. Aufruf aus WhiteVisuals/: python mod/tools/swords.py
"""
import json
import math
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources/assets"
MATERIALS = ["wooden", "stone", "copper", "iron", "golden", "diamond", "netherite"]
SIZE = 32
HILT, TIP = (10.0, 22.0), (30.0, 2.0)  # Griff unten links, Spitze oben rechts wie im Spiel


def hexrgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))


def ramp(colors, t):
    t = min(0.999, max(0.0, t)) * (len(colors) - 1)
    i = int(t)
    a, b = hexrgb(colors[i]), hexrgb(colors[min(i + 1, len(colors) - 1)])
    return tuple(round(a[k] + (b[k] - a[k]) * (t - i)) for k in range(3))


# Klinge (Verlauf vom Griff zur Spitze, Mitte zu Kante), Kante, Parierstange, Griff, Knauf, Breite, Kantenform
DESIGNS = {
    "inferno": dict(blade=["#ff3b1f", "#ff9a1f", "#fff2a0"], core="#fffbe6", edge="#7a1408", guard=["#3a2418", "#d9a441"],
                  grip=["#5a1010", "#2a0808"], pommel="#d9a441", width=2.6, wave=1.0),
    "frostbite": dict(blade=["#2a6fd6", "#7fd8ff", "#e8fcff"], core="#ffffff", edge="#163a7a", guard=["#c9d6e8", "#7f8fa8"],
                  grip=["#2a3a5a", "#16203a"], pommel="#bfefff", width=2.5, facets=True),
    "voidblade": dict(blade=["#1a0b2e", "#5a2aa8", "#b98cff"], core="#e6ccff", edge="#0a0414", guard=["#141018", "#3a2a4a"],
                 grip=["#241830", "#100818"], pommel="#b98cff", width=2.4),
    "royal": dict(blade=["#b8c2d4", "#eef2f8", "#ffffff"], core="#ffffff", edge="#c9a24a", guard=["#f2cf5c", "#a87c22"],
                  grip=["#1f3a8a", "#10204a"], pommel="#4fa3ff", width=2.4),
    "laser": dict(blade=["#4fe3ff", "#9ff0ff", "#ffffff"], core="#ffffff", edge=None, guard=["#8a8f9c", "#4a4e58"],
                  grip=["#2a2c33", "#5a5e68"], pommel="#ff3b50", width=2.0, glow=True),
    "jade": dict(blade=["#0f5a34", "#2fbf6a", "#bfffd8"], core="#eafff2", edge="#073a20", guard=["#d9b45a", "#7a5a1a"],
                 grip=["#3a2a1a", "#1a120a"], pommel="#4dff88", width=2.6, facets=True),
    "sakura": dict(blade=["#ff8fc4", "#ffc2de", "#fff4fa"], core="#ffffff", edge="#a83a6a", guard=["#2a1a20", "#5a3a48"],
                   grip=["#f2f2f2", "#c8c8d0"], pommel="#ff8fc4", width=2.2),
    "storm": dict(blade=["#3a1a8a", "#8a5aff", "#fff36a"], core="#fffbd0", edge="#1a0a4a", guard=["#5a5e68", "#2a2c33"],
                  grip=["#1a1a24", "#3a3a4a"], pommel="#fff36a", width=2.5, wave=0.6),
    "solar": dict(blade=["#ff7a00", "#ffc23a", "#fffbe0"], core="#ffffff", edge="#8a3a00", guard=["#ffe08a", "#c98a1a"],
                  grip=["#7a3a10", "#3a1a08"], pommel="#ffffff", width=2.8, facets=True),
    "phantom": dict(blade=["#9aa6b8", "#dfe8f4", "#ffffff"], core="#ffffff", edge=None, guard=["#c8d0dc", "#6a7280"],
                    grip=["#3a4048", "#1a1e24"], pommel="#bfefff", width=2.2, glow=True),
    "crimson": dict(blade=["#4a0008", "#b0101e", "#ff5a5a"], core="#ffd0d0", edge="#1a0004", guard=["#1a1a1a", "#4a4a4a"],
                    grip=["#2a0a0a", "#120404"], pommel="#ff3b50", width=2.4, wave=0.8),
    "abyss": dict(blade=["#022a2e", "#0a8a8f", "#8ffff4"], core="#e0fffc", edge="#011416", guard=["#1a2a2c", "#3a5a5c"],
                  grip=["#0a1a1c", "#1a3a3c"], pommel="#4fe3ff", width=2.5, facets=True),
    "bubblegum": dict(blade=["#ff4fb0", "#ff9ad6", "#fff0fa"], core="#ffffff", edge="#8a1a5a", guard=["#ffd0ec", "#c84a9a"],
                      grip=["#ffffff", "#ffc8e8"], pommel="#ff4fb0", width=2.4, glow=True),
    "amethyst": dict(blade=["#4a1a8a", "#9a5aff", "#e8d8ff"], core="#ffffff", edge="#24083a", guard=["#2a1a3a", "#6a4a8a"],
                     grip=["#1a1024", "#3a2450"], pommel="#c8a8ff", width=2.5, facets=True),
    "aqua": dict(blade=["#0a7a8a", "#4fe3e3", "#e0fffc"], core="#ffffff", edge="#04363e", guard=["#b8f0ff", "#4a9ab0"],
                 grip=["#5a3a8a", "#2a1a4a"], pommel="#9a6aff", width=2.4),
    "onyx": dict(blade=["#08080c", "#1e2230", "#8fc4ff"], core="#dcecff", edge="#000000", guard=["#1a1a22", "#8fc4ff"],
                     grip=["#101016", "#24242e"], pommel="#8fc4ff", width=2.6, glow=True, glowcolor="#8fc4ff"),
    "venom": dict(blade=["#1f5a00", "#7aff1f", "#eaffb0"], core="#ffffff", edge="#0c2400", guard=["#2a2a2a", "#5a5a5a"],
                  grip=["#1a1a1a", "#7aff1f"], pommel="#c8ff3a", width=2.4, glow=True),
    "cosmos": dict(blade=["#0a0830", "#3a1a8a", "#ff6ad5"], core="#ffe6ff", edge="#040214", guard=["#1a1040", "#6a4aff"],
                   grip=["#100828", "#2a1a5a"], pommel="#ff6ad5", width=2.5),
    "dusk": dict(blade=["#5a1a8a", "#ff4f7a", "#ffc24a"], core="#fff6e0", edge="#2a0a40", guard=["#ffd08a", "#c8502a"],
                   grip=["#3a1a2a", "#1a0a14"], pommel="#ffc24a", width=2.6, wave=0.7),
    "synth": dict(blade=["#ff2ad5", "#a04fff", "#2ae6ff"], core="#ffffff", edge=None, guard=["#24242e", "#4a4a5a"],
                  grip=["#14141c", "#ff2ad5"], pommel="#2ae6ff", width=2.1, glow=True),
    "rainbow": dict(blade=["#ff4f6a", "#ffb84f", "#fff36a", "#4fff9a", "#4fc8ff", "#b06aff"], core="#ffffff", edge="#2a2a3a",
                  guard=["#f0f0ff", "#a8a8c0"], grip=["#ffffff", "#c8c8e0"], pommel="#ffffff", width=2.5),
    "ruby": dict(blade=["#5a0010", "#e0103a", "#ffb0c0"], core="#ffffff", edge="#2a0008", guard=["#ffe08a", "#a87c22"],
                 grip=["#3a0a10", "#1a0408"], pommel="#ff2a50", width=2.6, facets=True),
    "azure": dict(blade=["#0a1a6a", "#2a5aff", "#c0d8ff"], core="#ffffff", edge="#040a30", guard=["#e0e8f4", "#8a96b0"],
                     grip=["#0a143a", "#1a2a6a"], pommel="#4f8aff", width=2.6, facets=True),
    "midas": dict(blade=["#8a5a00", "#ffc81f", "#fff6c0"], core="#ffffff", edge="#4a2a00", guard=["#fff0a0", "#c89a1a"],
                  grip=["#5a0a14", "#2a0408"], pommel="#ff2a3a", width=2.8),
    "ivory": dict(blade=["#c8c0b0", "#f4efe4", "#ffffff"], core="#ffffff", edge="#6a6458", guard=["#2a2a2a", "#d8c890"],
                  grip=["#3a2a1a", "#6a5030"], pommel="#d8c890", width=2.3),
}


def shade(c, k):
    """k > 0 heller zum Weiß hin, k < 0 dunkler."""
    if k >= 0:
        return tuple(round(v + (255 - v) * k) for v in c)
    return tuple(round(v * (1 + k)) for v in c)


def mix(a, b, k):
    return tuple(round(x + (y - x) * k) for x, y in zip(a, b))


def noise(x, y, seed):
    """Fester Pseudo-Zufall je Pixel, damit jede Erzeugung gleich aussieht."""
    return ((x * 73856093) ^ (y * 19349663) ^ (seed * 83492791)) % 1000 / 1000


# Zusatz-Effekt je Design auf Klinge und Werkzeugkopf
FX = {"inferno": "flames", "solar": "flames", "crimson": "flames", "frostbite": "crystals", "jade": "crystals",
      "amethyst": "crystals", "voidblade": "stars", "phantom": "stars", "abyss": "runes", "royal": "runes",
      "storm": "bolt", "laser": "bolt", "sakura": "petals", "bubblegum": "petals", "aqua": "petals",
      "onyx": "runes", "venom": "bolt", "cosmos": "stars", "dusk": "flames", "synth": "bolt", "rainbow": "stars",
      "ruby": "crystals", "azure": "crystals", "midas": "runes", "ivory": "petals"}


class Canvas:
    def __init__(self):
        self.img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
        self.px = self.img.load()
        self.solid = set()

    def put(self, x, y, color, alpha=255):
        if 0 <= x < SIZE and 0 <= y < SIZE:
            self.px[x, y] = tuple(color[:3]) + (alpha,)
            if alpha == 255:
                self.solid.add((x, y))

    def empty(self, x, y):
        return 0 <= x < SIZE and 0 <= y < SIZE and (x, y) not in self.solid

    def curve(self, points, width, color):
        """Dicke Linie durch Stützpunkte; color(t, quer, x, y), t entlang der Linie, quer < 0 = Lichtseite oben links."""
        r = width / 2
        for y in range(SIZE):
            for x in range(SIZE):
                best = None
                for i, (qx, qy) in enumerate(points):
                    dd = math.hypot(qx - x - 0.5, qy - y - 0.5)
                    if best is None or dd < best[0]:
                        best = (dd, i, (x + 0.5 - qx) + (y + 0.5 - qy))
                if best[0] <= r:
                    across = max(-1.0, min(1.0, best[2] / (r * 1.42)))
                    self.put(x, y, color(best[1] / max(1, len(points) - 1), across, x, y))

    def outline(self, color, glow=None):
        rim = {(x + ox, y + oy) for x, y in self.solid for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1))
               if self.empty(x + ox, y + oy)}
        if glow:  # weicher Schein außen um den Umriss
            for x, y in rim:
                for ox in range(-2, 3):
                    for oy in range(-2, 3):
                        qx, qy = x + ox, y + oy
                        if (ox or oy) and abs(ox) + abs(oy) <= 3 and self.empty(qx, qy) and (qx, qy) not in rim:
                            self.px[qx, qy] = glow + (max(self.px[qx, qy][3], 120 - 35 * (abs(ox) + abs(oy))),)
        for x, y in rim:
            self.px[x, y] = color + (255,)

    def sparkle(self, x, y, color):
        """Kleiner Glanzstern, nur auf schon gefüllten Pixeln."""
        for ox, oy, k in ((0, 0, 1.0), (1, 0, 0.6), (-1, 0, 0.6), (0, 1, 0.6), (0, -1, 0.6)):
            if (x + ox, y + oy) in self.solid:
                c = self.px[x + ox, y + oy]
                self.px[x + ox, y + oy] = mix(c[:3], color, k) + (255,)


def line_points(a, b, step=0.25):
    n = max(1, int(math.hypot(b[0] - a[0], b[1] - a[1]) / step))
    return [(a[0] + (b[0] - a[0]) * i / n, a[1] + (b[1] - a[1]) * i / n) for i in range(n + 1)]


def effect(d, design, x, y, t, across, color):
    """Design-Effekt für einen Klingen- oder Kopfpixel; liefert die neue Farbe."""
    fx = FX.get(design)
    core, accent = hexrgb(d["core"]), hexrgb(d["pommel"])
    r = noise(x, y, len(design))
    if fx == "stars" and r < 0.12 and abs(across) > 0.3:
        return core
    if fx == "petals" and r < 0.14 and across > 0.1:
        return mix(color, accent, 0.8) if r < 0.08 else shade(color, 0.55)
    if fx == "runes" and abs(across) < 0.3 and int(t * 40) % 5 == 2:
        return accent
    if fx == "bolt":  # Zickzack-Blitz durch die Mitte
        z = abs((t * 10) % 2 - 1) * 2 - 1
        if abs(across - 0.55 * z) < 0.22:
            return core
    if fx == "flames" and across < -0.2 and r < 0.35:
        return shade(color, 0.4)
    if fx == "crystals" and r < 0.14:
        return shade(color, 0.55)
    return color


def gem(cv, cx, cy, width, accent):
    """Edelstein: hell oben links, dunkel unten rechts, weißer Glanzpunkt."""
    cv.curve([(cx, cy)], width, lambda t, a, x, y: shade(accent, 0.3) if a < -0.2 else shade(accent, -0.3) if a > 0.3 else accent)
    cv.put(math.floor(cx - 0.6), math.floor(cy - 0.6), shade(accent, 0.8))


def wrap(d):
    """Umwickelter Griff: schräge Bänder in zwei Farben, Licht oben links."""
    lo, hi = hexrgb(d["grip"][0]), hexrgb(d["grip"][1])
    return lambda t, a, x, y: shade(lo if ((x - y) // 2) % 2 else hi, 0.25 if a < -0.3 else -0.25 if a > 0.3 else 0)


def edge_color(d):
    return hexrgb(d["edge"]) if d["edge"] else shade(hexrgb(d["blade"][0]), -0.55)


def finish(cv, d):
    cv.outline(edge_color(d), glow=hexrgb(d.get("glowcolor", d["blade"][1])) if d.get("glow") else None)


def draw(design):
    d = DESIGNS[design]
    fx = FX.get(design)
    cv = Canvas()
    ax, ay = HILT
    bx, by = TIP
    length = math.hypot(bx - ax, by - ay)
    ux, uy = (bx - ax) / length, (by - ay) / length
    nx, ny = -uy, ux  # zeigt nach unten rechts, die Schattenseite
    lit = set()
    for y in range(SIZE):
        for x in range(SIZE):
            cx, cy = x + 0.5 - ax, y + 0.5 - ay
            t = (cx * ux + cy * uy) / length
            side = cx * nx + cy * ny
            if t < 0.02 or t > 1:
                continue
            w = d["width"] * min(1.0, (1 - t) * 4.5)  # spitz zulaufend
            if d.get("wave"):
                w += d["wave"] * 0.6 * math.sin(t * 18) * (1 - t)  # geschwungene Kante
            if fx == "crystals" and side > 0 and 0.12 < t < 0.8 and int(t * length) % 4 == 0:
                w += 1.0  # Kristallzacken an der Schattenseite
            if fx == "flames" and side < 0 and 0.1 < t < 0.75:
                w += 0.8 * max(0.0, math.sin(t * 26))  # Flammenzungen an der Lichtseite
            if abs(side) > w:
                continue
            across = side / max(w, 0.01)
            base = ramp(d["blade"], 0.15 + t * 0.75)
            if abs(across) < 0.24 and t > 0.05:
                color = mix(base, hexrgb(d["core"]), 0.7)  # heller Mittelgrat
            elif across < 0:
                color = shade(base, 0.2)
                lit.add((x, y))
            else:
                color = shade(base, -0.28)
            cv.put(x, y, effect(d, design, x, y, t, across, color))
    blade = set(cv.solid)
    for x, y in lit:  # geschliffene Schneide an der Lichtseite
        if (x - 1, y) not in blade or (x, y - 1) not in blade:
            cv.put(x, y, shade(cv.px[x, y][:3], 0.45))

    # Parierstange: Enden zur Spitze gebogen, Edelstein in der Mitte
    gx, gy = ax - ux * 0.6, ay - uy * 0.6
    guard = [(gx + nx * s + ux * 0.07 * s * s, gy + ny * s + uy * 0.07 * s * s) for s in [i * 0.25 - 5 for i in range(41)]]
    g0, g1 = hexrgb(d["guard"][0]), hexrgb(d["guard"][1])
    cv.curve(guard, 2.2, lambda t, a, x, y: shade(mix(g0, g1, abs(t * 2 - 1)), 0.3 if a < -0.3 else -0.25 if a > 0.3 else 0))
    cv.curve(line_points((ax - ux * 1.6, ay - uy * 1.6), (ax - ux * 6.4, ay - uy * 6.4)), 2.2, wrap(d))
    accent = hexrgb(d["pommel"])
    gem(cv, gx, gy, 2.0, accent)
    gem(cv, ax - ux * 7.8, ay - uy * 7.8, 3.2, accent)  # Knauf
    finish(cv, d)
    px, py = ax + ux * length * 0.6 - nx * 0.8, ay + uy * length * 0.6 - ny * 0.8
    cv.sparkle(math.floor(px), math.floor(py), (255, 255, 255))
    return cv.img


# Werkzeuge im selben Design: Stiel unten links nach oben rechts wie im Spiel, Kopf oben rechts
TOOLS = ["axe", "pickaxe", "shovel", "hoe"]
HEADS = {
    "axe": [(17, 9), (22, 3), (29, 4), (30, 12), (26, 17), (21, 14)],
    "pickaxe": [(9, 6), (15, 3), (22, 3), (28, 6), (30, 12), (29, 17), (26, 11), (21, 8), (15, 8), (11, 10)],
    "shovel": [(19, 9), (22, 4), (27, 3), (30, 6), (29, 11), (24, 14)],
    "hoe": [(16, 6), (20, 3), (28, 3), (29, 6), (22, 8), (20, 11)],
}


def draw_tool(design, kind):
    from PIL import ImageDraw
    d = DESIGNS[design]
    S = 4  # Überabtastung für die Form, dann pixelgenau gefärbt
    mask = Image.new("L", (SIZE * S, SIZE * S), 0)
    ImageDraw.Draw(mask).polygon([(x * S, y * S) for x, y in HEADS[kind]], fill=255)
    mask = mask.resize((SIZE, SIZE), Image.LANCZOS)
    cv = Canvas()
    accent = hexrgb(d["pommel"])
    cv.curve(line_points((5.5, 26.5), (21.5, 10.5)), 2.2, wrap(d))  # Stiel
    g0, g1 = hexrgb(d["guard"][0]), hexrgb(d["guard"][1])
    cv.curve(line_points((16.5, 15.5), (18.5, 13.5)), 3.0, lambda t, a, x, y: shade(g0 if (x - y) % 3 else g1, 0.3 if a < 0 else -0.2))  # Bindung
    gem(cv, 4.2, 27.8, 3.0, accent)  # Knauf
    pts = [(x, y) for y in range(SIZE) for x in range(SIZE) if mask.getpixel((x, y)) >= 110]
    if pts:
        xs = [x for x, _ in pts]
        ys = [y for _, y in pts]
        mx, my = sum(xs) / len(xs), sum(ys) / len(ys)
        spread = max(1, max(xs) - min(xs) + max(ys) - min(ys)) / 2
        head = set(pts)
        for x, y in pts:
            # Licht von oben links über den Kopf, heller zur Schneide hin
            t = (x - min(xs)) / max(1, max(xs) - min(xs)) * 0.6 + (1 - (y - min(ys)) / max(1, max(ys) - min(ys))) * 0.4
            across = max(-1.0, min(1.0, ((x - mx) + (y - my)) / spread))
            color = ramp(d["blade"], 0.1 + t * 0.85)
            if (x + 1, y) not in head or (x, y - 1) not in head:
                color = mix(color, hexrgb(d["core"]), 0.6)  # geschärfte Schneide oben rechts
            elif (x - 1, y) not in head or (x, y + 1) not in head:
                color = shade(color, -0.3)  # Schatten zur Gegenseite
            cv.put(x, y, effect(d, design, x, y, t, across, color))
        gem(cv, mx, my, 2.2, accent)
    finish(cv, d)
    if pts:
        hx, hy = max(pts, key=lambda q: q[0] - q[1])  # Glanz an der äußersten Ecke
        cv.sparkle(hx - 1, hy + 1, (255, 255, 255))
    return cv.img


def main():
    textures = ROOT / "whitevisuals/textures/item"
    models = ROOT / "whitevisuals/models/item"
    items = ROOT / "minecraft/items"
    for folder in (textures, models, items):
        folder.mkdir(parents=True, exist_ok=True)
    for design in DESIGNS:
        draw(design).save(textures / f"sword_{design}.png")
        (models / f"sword_{design}.json").write_text(json.dumps(
            {"parent": "minecraft:item/handheld", "textures": {"layer0": f"whitevisuals:item/sword_{design}"}}, indent=2) + "\n", encoding="utf-8")
    # Item-Definition je Design im eigenen Namensraum: SwordLook lenkt jedes Schwert dorthin um
    defs = ROOT / "whitevisuals/items"
    defs.mkdir(parents=True, exist_ok=True)
    for design in DESIGNS:
        (defs / f"sword_{design}.json").write_text(json.dumps(
            {"model": {"type": "minecraft:model", "model": f"whitevisuals:item/sword_{design}"}}, indent=2) + "\n", encoding="utf-8")
    for design in DESIGNS:
        for kind in TOOLS:
            draw_tool(design, kind).save(textures / f"{kind}_{design}.png")
            (models / f"{kind}_{design}.json").write_text(json.dumps(
                {"parent": "minecraft:item/handheld", "textures": {"layer0": f"whitevisuals:item/{kind}_{design}"}}, indent=2) + "\n", encoding="utf-8")
            (defs / f"{kind}_{design}.json").write_text(json.dumps(
                {"model": {"type": "minecraft:model", "model": f"whitevisuals:item/{kind}_{design}"}}, indent=2) + "\n", encoding="utf-8")
    if "--preview" in __import__("sys").argv:  # Übersicht: Schwert und vier Werkzeuge je Design
        sheet = Image.new("RGBA", (5 * 72, len(DESIGNS) * 72), (24, 24, 28, 255))
        for row, design in enumerate(DESIGNS):
            for col, kind in enumerate(["sword"] + TOOLS):
                im = draw(design) if kind == "sword" else draw_tool(design, kind)
                sheet.alpha_composite(im.resize((64, 64), Image.NEAREST), (col * 72 + 4, row * 72 + 4))
        sheet.save(ROOT.parents[3] / "build/tools-preview.png")
    for material in MATERIALS:  # alte Definitionen über den Schwertern des Spiels entfernen
        (items / f"{material}_sword.json").unlink(missing_ok=True)
    print("ok", len(DESIGNS), "Designs,", len(MATERIALS), "Schwerter")


if __name__ == "__main__":
    main()
