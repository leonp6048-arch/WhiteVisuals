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
HILT, TIP = (9.0, 23.0), (29.0, 3.0)  # Griff unten links, Spitze oben rechts wie im Spiel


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
}


def draw(design):
    d = DESIGNS[design]
    img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    px = img.load()
    ax, ay = HILT
    bx, by = TIP
    dx, dy = bx - ax, by - ay
    length = math.hypot(dx, dy)
    ux, uy = dx / length, dy / length
    nx, ny = -uy, ux
    blade = set()
    for y in range(SIZE):
        for x in range(SIZE):
            cx, cy = x + 0.5 - ax, y + 0.5 - ay
            t = (cx * ux + cy * uy) / length
            side = cx * nx + cy * ny
            if t < 0.04 or t > 1:
                continue
            w = d["width"] * min(1.0, (1 - t) * 5)  # spitz zulaufend
            if d.get("wave"):
                w += 0.6 * math.sin(t * 18) * (1 - t)  # Flammenkante
            if abs(side) > w:
                continue
            across = abs(side) / max(w, 0.01)
            if d.get("facets"):  # Facetten: Licht auf einer Seite
                light = 0.25 if side > 0 else -0.1
            else:
                light = 0.15 * (1 - across)
            color = ramp(d["blade"], t * 0.75 + (1 - across) * 0.25 + light)
            if across < 0.28 and t > 0.08:
                color = tuple(round(c + (v - c) * 0.6) for c, v in zip(color, hexrgb(d["core"])))  # heller Kern
            px[x, y] = color + (255,)
            blade.add((x, y))
    # Kante: ein Pixel Umriss um die Klinge
    if d["edge"]:
        for x, y in list(blade):
            for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx_, ny_ = x + ox, y + oy
                if 0 <= nx_ < SIZE and 0 <= ny_ < SIZE and (nx_, ny_) not in blade and px[nx_, ny_][3] == 0:
                    px[nx_, ny_] = hexrgb(d["edge"]) + (255,)
    elif d.get("glow"):  # Laser: weicher Schein statt Kante
        for x, y in list(blade):
            for ox in range(-2, 3):
                for oy in range(-2, 3):
                    nx_, ny_ = x + ox, y + oy
                    if 0 <= nx_ < SIZE and 0 <= ny_ < SIZE and px[nx_, ny_][3] == 0:
                        dist = math.hypot(ox, oy)
                        px[nx_, ny_] = hexrgb(d["blade"][0]) + (max(40, 150 - int(dist * 45)),)

    def stroke(a, b, width, colors, stripes=False):
        sx, sy = a
        ex, ey = b
        ln = math.hypot(ex - sx, ey - sy) or 1
        for y in range(SIZE):
            for x in range(SIZE):
                cx, cy = x + 0.5 - sx, y + 0.5 - sy
                t = max(0.0, min(1.0, (cx * (ex - sx) + cy * (ey - sy)) / (ln * ln)))
                dist = math.hypot(sx + (ex - sx) * t - x - 0.5, sy + (ey - sy) * t - y - 0.5)
                if dist <= width / 2:
                    k = (int(t * ln) % 2) if stripes else (dist / (width / 2))
                    px[x, y] = ramp(colors, k) + (255,)

    # Griff, Parierstange, Knauf
    stroke((ax, ay), (ax - 5.2, ay + 5.2), 2.2, d["grip"], stripes=True)
    stroke((ax - nx * 4.4, ay - ny * 4.4), (ax + nx * 4.4, ay + ny * 4.4), 2.0, d["guard"])
    stroke((ax - 6.2, ay + 6.2), (ax - 6.2, ay + 6.2), 2.6, [d["pommel"], d["pommel"]])
    return img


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
    img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    px = img.load()

    def stroke(a, b, width, colors, stripes=False):
        sx, sy = a
        ex, ey = b
        ln = math.hypot(ex - sx, ey - sy) or 1
        for y in range(SIZE):
            for x in range(SIZE):
                cx, cy = x + 0.5 - sx, y + 0.5 - sy
                t = max(0.0, min(1.0, (cx * (ex - sx) + cy * (ey - sy)) / (ln * ln)))
                dist = math.hypot(sx + (ex - sx) * t - x - 0.5, sy + (ey - sy) * t - y - 0.5)
                if dist <= width / 2:
                    k = (int(t * ln) % 2) if stripes else (dist / (width / 2))
                    px[x, y] = ramp(colors, k) + (255,)

    stroke((5, 27), (22, 10), 2.4, d["grip"], stripes=True)  # Stiel
    stroke((4.5, 27.5), (4.5, 27.5), 2.8, [d["pommel"], d["pommel"]])
    head = set()
    xs = [x for x, _ in HEADS[kind]]
    ys = [y for _, y in HEADS[kind]]
    for y in range(SIZE):
        for x in range(SIZE):
            if mask.getpixel((x, y)) < 110:
                continue
            # Licht von oben links über den Kopf, heller Kern zur Schneide hin
            t = ((x - min(xs)) / max(1, max(xs) - min(xs)) * 0.6 + (1 - (y - min(ys)) / max(1, max(ys) - min(ys))) * 0.4)
            px[x, y] = ramp(d["blade"], t) + (255,)
            head.add((x, y))
    core = hexrgb(d["core"])
    for x, y in list(head):  # Schliff: Pixel an der oberen/rechten Außenkante hell wie eine geschärfte Schneide
        if (x + 1, y) not in head or (x, y - 1) not in head:
            c = px[x, y]
            px[x, y] = tuple(round(c[k] + (core[k] - c[k]) * 0.55) for k in range(3)) + (255,)
        elif (x - 1, y) not in head or (x, y + 1) not in head:  # Schatten zur Gegenseite
            c = px[x, y]
            px[x, y] = tuple(round(v * 0.72) for v in c[:3]) + (255,)
    for x, y in list(head):  # Schneide: dunkle Kante rund um den Kopf, bei Laser ein Schein
        for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nx_, ny_ = x + ox, y + oy
            if 0 <= nx_ < SIZE and 0 <= ny_ < SIZE and (nx_, ny_) not in head and px[nx_, ny_][3] == 0:
                px[nx_, ny_] = (hexrgb(d["edge"]) + (255,)) if d["edge"] else (hexrgb(d["blade"][0]) + (120,))
    hx, hy = max(head, key=lambda q: q[0] - q[1]) if head else (0, 0)  # Glanzpunkt an der Spitze
    if head:
        px[hx, hy] = hexrgb(d["core"]) + (255,)
    return img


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
