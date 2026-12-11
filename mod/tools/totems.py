"""Eigene Totem-Designs (Modul „totemskin“, nur Aussehen): 16x16-Figuren, Modelle und Item-Definitionen.

SwordLook.java lenkt das Totem der Unsterblichkeit auf whitevisuals:totem_<design> um. Eigene Figur, eigene Farben.
Aufruf aus WhiteVisuals/: python mod/tools/totems.py
"""
import json
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/whitevisuals"
# # Körper, E Augen, M Mund, A Arme; Rand entsteht außen herum
SHAPE = [
    "................",
    ".....######.....",
    "....########....",
    "....#EE##EE#....",
    "....########....",
    "....##MMMM##....",
    ".....######.....",
    "..AA.######.AA..",
    ".AAAA######AAAA.",
    "..AAA######AAA..",
    "....########....",
    ".....######.....",
    ".....##..##.....",
    ".....##..##.....",
    "................",
    "................",
]


def rgb(h, a=255):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5)) + (a,)


# body (oben, unten), arms, eyes, mouth, edge, alpha
DESIGNS = {
    "shades": dict(body=("#ffe27a", "#d89a22"), arms="#c98a1a", eyes="#101014", mouth="#8a4a10", edge="#5a3208", shades=("#4fe3ff", "#ff7ac8")),
    "mono": dict(body=("#ffffff", "#b8b8c0"), arms="#d8d8de", eyes="#101014", mouth="#6a6a72", edge="#2a2a30"),
    "neon": dict(body=("#16161c", "#0a0a0e"), arms="#101016", eyes="#4fe3ff", mouth="#ff3bd0", edge="#4fe3ff"),
    "crystal": dict(body=("#e6faff", "#7fcfff"), arms="#9fdcff", eyes="#1a4a7a", mouth="#3a7ab0", edge="#2a6a9a", alpha=215),
    "royal": dict(body=("#fff0a0", "#e0a020"), arms="#7a1428", eyes="#101014", mouth="#a8102a", edge="#5a3208", crown="#ffd23f"),
    "ghost": dict(body=("#ffffff", "#d8e0ff"), arms="#e8ecff", eyes="#2a2a40", mouth="#2a2a40", edge="#8a90b0", alpha=190),
    "pixel": dict(body=("#ff7ac8", "#7a5cff"), arms="#4fe3ff", eyes="#101014", mouth="#ffffff", edge="#2a1040"),
}


def mix(a, b, t):
    return tuple(round(a[k] + (b[k] - a[k]) * t) for k in range(4))


def draw(name):
    d = DESIGNS[name]
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    a = d.get("alpha", 255)
    top, bottom = rgb(d["body"][0], a), rgb(d["body"][1], a)
    for y, row in enumerate(SHAPE):
        for x, ch in enumerate(row):
            if ch == "#":
                c = mix(top, bottom, y / 13)
                if name == "pixel" and (x + y) % 2:
                    c = mix(c, rgb("#ffffff", a), 0.25)
                px[x, y] = c
            elif ch == "A":
                px[x, y] = rgb(d["arms"], a)
            elif ch == "E":
                px[x, y] = rgb(d["eyes"])
            elif ch == "M":
                px[x, y] = rgb(d["mouth"])
    if "shades" in d:  # Sonnenbrille: schwarzer Rahmen über die Augenreihe, zwei farbige Gläser
        for x in range(4, 12):
            px[x, 3] = rgb("#101014")
        px[5, 3], px[6, 3] = rgb(d["shades"][0]), rgb("#ffffff")
        px[9, 3], px[10, 3] = rgb(d["shades"][1]), rgb("#ffffff")
    if "crown" in d:
        for x in (5, 7, 8, 10):
            px[x, 0] = rgb(d["crown"])
    edge = rgb(d["edge"])
    filled = {(x, y) for y in range(16) for x in range(16) if px[x, y][3]}
    for x, y in filled:
        for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            n = (x + ox, y + oy)
            if 0 <= n[0] < 16 and 0 <= n[1] < 16 and n not in filled and px[n][3] == 0:
                px[n] = edge if name != "neon" else rgb(d["edge"], 150)
    return img


def main():
    for folder in ("textures/item", "models/item", "items"):
        (ROOT / folder).mkdir(parents=True, exist_ok=True)
    for name in DESIGNS:
        draw(name).save(ROOT / f"textures/item/totem_{name}.png")
        (ROOT / f"models/item/totem_{name}.json").write_text(json.dumps(
            {"parent": "minecraft:item/generated", "textures": {"layer0": f"whitevisuals:item/totem_{name}"}}, indent=2) + "\n", encoding="utf-8")
        (ROOT / f"items/totem_{name}.json").write_text(json.dumps(
            {"model": {"type": "minecraft:model", "model": f"whitevisuals:item/totem_{name}"}}, indent=2) + "\n", encoding="utf-8")
    print("ok", len(DESIGNS), "totems")


if __name__ == "__main__":
    main()
