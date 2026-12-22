"""Eigene Totem-Designs (Modul „totemskin“, nur Aussehen): 16x16-Figuren, Modelle und Item-Definitionen.

SwordLook.java lenkt das Totem der Unsterblichkeit auf whitevisuals:totem_<design> um. Eigene Figur, eigene Farben.
Aufruf aus WhiteVisuals/: python mod/tools/totems.py
"""
import json
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/whitevisuals"
# Vorlage 16x16: O Kontur, H Licht (links oben), B Körper, S Schatten (rechts), E Auge, G Glanzpunkt im Auge, M Mund,
# a/A/s Arm hell/mittel/dunkel, J Brustschmuck, K Gürtel. Licht von links oben, Kontur je Design.
SHAPE = [
    "................",
    ".....OOOOOO.....",
    "....OHHBBBSO....",
    "....OEGBBGEO....",
    "....OHBMMBSO....",
    ".....OSSSSO.....",
    "..OOOOHBBSOOOO..",
    ".OaAAAHJJSAAAsO.",
    ".OaAsOHKKSOAAsO.",
    "..OO.OHBBSO.OO..",
    "....OHBBBBSO....",
    "....OHBBBBSO....",
    "....OHSOOHSO....",
    "....OOO..OOO....",
    "................",
    "................",
]


def rgb(h, a=255):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5)) + (a,)


def mix(a, b, t):
    return tuple(round(a[k] + (b[k] - a[k]) * t) for k in range(4))


# body: Körperfarbe, arms, eyes, mouth, edge (Kontur), gem (Brust), belt; alpha < 255 = durchscheinend
DESIGNS = {
    "shades": dict(body="#f2c14e", arms="#d9962b", eyes="#101014", mouth="#7a3e12", edge="#4a2608", gem="#4fe3ff", belt="#7a3e12", shades=("#4fe3ff", "#ff7ac8")),
    "mono": dict(body="#e9e9ee", arms="#c9c9d0", eyes="#141418", mouth="#55555d", edge="#1c1c22", gem="#ffffff", belt="#6a6a72"),
    "neon": dict(body="#15151c", arms="#1d1d26", eyes="#4fe3ff", mouth="#ff3bd0", edge="#4fe3ff", gem="#ff3bd0", belt="#4fe3ff", glow=True),
    "crystal": dict(body="#a6e4ff", arms="#7fcfff", eyes="#163e66", mouth="#2f6a9a", edge="#1f5a8a", gem="#ffffff", belt="#4fa8e0", alpha=220),
    "royal": dict(body="#f4c95d", arms="#8a1730", eyes="#141418", mouth="#9a1230", edge="#4a2608", gem="#d81f45", belt="#8a1730", crown="#ffd23f"),
    "ghost": dict(body="#eef1ff", arms="#dfe4fb", eyes="#2a2a40", mouth="#2a2a40", edge="#8088aa", gem="#b8c4ff", belt="#c3cbee", alpha=190, ghost=True),
    "pixel": dict(body="#c06cff", arms="#4fe3ff", eyes="#101014", mouth="#ffffff", edge="#24103e", gem="#ffd23f", belt="#ff7ac8", checker=True),
    # low: Farbe unten (Verlauf über den Körper), extra: Schmuck als "x,y": Farbe, dots: Punkte auf dem Körper
    "aetheris": dict(body="#f4f8fc", low="#8fb8cf", arms="#d5e4ee", eyes="#0d1418", mouth="#4a6a7a", edge="#24343e", gem="#4dffb5", belt="#4dffb5",
                     extra={"#ffffff": [(1, 4), (2, 5), (14, 4), (13, 5)], "#bfe6f5": [(0, 5), (1, 5), (15, 5), (14, 5)], "#4dffb5": [(7, 0), (8, 0)]}),
    "phoenix": dict(body="#ffb13d", low="#d8341a", arms="#f0641e", eyes="#2a0a04", mouth="#8a1e08", edge="#4a1206", gem="#fff2b0", belt="#ffe27a",
                    extra={"#ff7a1c": [(5, 0), (7, 0), (10, 0), (1, 5), (14, 5)], "#ffe27a": [(6, 0), (8, 0), (7, 1), (9, 1)], "#d8341a": [(0, 6), (15, 6), (5, 14), (10, 14)]}),
    "sakura": dict(body="#ffd9e6", low="#f39ab9", arms="#ffc2d6", eyes="#5a2338", mouth="#c04c78", edge="#7a3350", gem="#ffffff", belt="#e46a94",
                   extra={"#ff8fb4": [(10, 0), (12, 0), (11, 1), (10, 2), (12, 2)], "#ffe9a8": [(11, 0)]}, dots={"#ffffff": [(6, 9), (9, 11), (6, 12)]}),
    "galaxy": dict(body="#4a3aa8", low="#141032", arms="#2f2478", eyes="#ffffff", mouth="#b9a8ff", edge="#0b0820", gem="#7fe7ff", belt="#ff8fe0",
                   dots={"#ffffff": [(6, 2), (9, 5), (6, 10), (3, 7), (12, 8)], "#7fe7ff": [(8, 2), (9, 11), (13, 7)], "#ff8fe0": [(7, 11), (4, 8)]}),
    "frost": dict(body="#dff5ff", low="#7cc3ea", arms="#b4e2f7", eyes="#12405e", mouth="#3f86ad", edge="#2c6a8e", gem="#ffffff", belt="#ffffff",
                  extra={"#ffffff": [(5, 0), (8, 0), (10, 0)], "#a9dcf5": [(6, 0), (9, 0), (3, 9), (12, 9)]}),
    "emerald": dict(body="#4fe39a", low="#0f8a55", arms="#27b877", eyes="#04240f", mouth="#0b5a34", edge="#06341f", gem="#e6fff3", belt="#b8ffd9", dots={"#c9ffe4": [(5, 2), (6, 10), (3, 7)]}),
    "obsidian": dict(body="#3a2f52", low="#15101f", arms="#241c36", eyes="#c08bff", mouth="#6a4a9c", edge="#0a0712", gem="#b36bff", belt="#7a48c8", dots={"#8a5ce0": [(8, 2), (6, 11), (12, 7)]}),
    "angel": dict(body="#ffffff", low="#e3dcc6", arms="#f4eedc", eyes="#4a3a1c", mouth="#b09a62", edge="#8c7a4a", gem="#ffd977", belt="#ffd977",
                  extra={"#ffe08a": [(6, 0), (7, 0), (8, 0), (9, 0)], "#ffffff": [(0, 4), (1, 4), (1, 5), (2, 5), (15, 4), (14, 4), (14, 5), (13, 5)], "#e8e2d0": [(0, 5), (15, 5)]}),
    "copper": dict(body="#eb9a6c", low="#5aa88c", arms="#d07a50", eyes="#241008", mouth="#7a3a1e", edge="#4e2412", gem="#8fe0c2", belt="#6cbfa2", dots={"#6cbfa2": [(9, 4), (6, 10), (12, 8)]}),
    "candy": dict(body="#ffffff", low="#ff8fc0", arms="#9ff0ff", eyes="#40203a", mouth="#ff5a9e", edge="#8c3a68", gem="#ff5a9e", belt="#9ff0ff", stripes="#ff9fc8"),
    "knight": dict(body="#d6dde6", low="#808c9c", arms="#aeb8c6", eyes="#0c0e12", mouth="#5c6674", edge="#262c36", gem="#e24b4b", belt="#8c2a2a", visor=True,
                   extra={"#e24b4b": [(7, 0), (8, 0), (9, 0), (10, 0)], "#a82f2f": [(10, 1)]}),
}


def draw(name):
    d = DESIGNS[name]
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    a = d.get("alpha", 255)
    body, arm = rgb(d["body"], a), rgb(d["arms"], a)
    white, black = (255, 255, 255, a), (0, 0, 0, a)
    tone = {
        "H": mix(body, white, 0.38), "B": body, "S": mix(body, black, 0.32),
        "a": mix(arm, white, 0.35), "A": arm, "s": mix(arm, black, 0.3),
        "E": rgb(d["eyes"]), "G": mix(rgb(d["eyes"]), (255, 255, 255, 255), 0.75), "M": rgb(d["mouth"]),
        "J": rgb(d["gem"]), "K": rgb(d["belt"], a), "O": rgb(d["edge"]),
    }
    for y, row in enumerate(SHAPE):
        for x, ch in enumerate(row):
            if ch == ".":
                continue
            if d.get("ghost") and y >= 12:
                continue  # Geist: schwebt, keine Füße
            c = tone[ch]
            if "low" in d and ch in "HBSaAs":  # Verlauf von oben nach unten
                c = mix(c, mix(rgb(d["low"], a), black if ch in "Ss" else white, 0.3 if ch in "SsHa" else 0), max(0, (y - 2) / 11) ** 1.3)
            if d.get("stripes") and ch in "HBSaAs" and (x + y) % 4 < 2:
                c = mix(c, rgb(d["stripes"], a), 0.75)
            if d.get("checker") and ch in "HBS" and (x + y) % 2:
                c = mix(c, rgb(d["arms"], a), 0.35)
            px[x, y] = c
    if d.get("ghost"):  # wellige Unterkante statt Füße
        for x in range(4, 12):
            px[x, 12] = tone["O"] if x in (4, 6, 9, 11) else tone["S"]
            if x in (5, 7, 8, 10):
                px[x, 13] = tone["O"]
    if d.get("glow"):  # Neon: ein Pixel weicher Schein außen um die Kontur (aus einer Kopie, sonst wächst er weiter)
        edge = {(x, y) for y in range(16) for x in range(16) if px[x, y][3] and px[x, y][:3] == tone["O"][:3]}
        for x, y in [(x, y) for y in range(16) for x in range(16) if px[x, y][3] == 0]:
            if any((x + ox, y + oy) in edge for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                px[x, y] = rgb(d["edge"], 70)
    if "shades" in d:  # Sonnenbrille über die Augenreihe: Rahmen, zwei farbige Gläser mit Glanz
        for x in range(5, 11):
            px[x, 3] = rgb("#101014")
        px[5, 3], px[6, 3] = rgb(d["shades"][0]), mix(rgb(d["shades"][0]), (255, 255, 255, 255), 0.7)
        px[9, 3], px[10, 3] = rgb(d["shades"][1]), mix(rgb(d["shades"][1]), (255, 255, 255, 255), 0.7)
    if d.get("visor"):  # Helm mit Sehschlitz
        for x in range(5, 11):
            px[x, 3] = rgb("#14171c") if x not in (7, 8) else rgb("#8a94a2")
            px[x, 4] = rgb("#9aa5b4") if x % 2 else rgb("#6c7686")
    for color, spots in list(d.get("dots", {}).items()) + list(d.get("extra", {}).items()):
        for spot in spots:
            px[spot] = rgb(color)
    if "crown" in d:  # Krone mit drei Zacken auf dem Kopf
        gold = rgb(d["crown"])
        for x in (5, 7, 8, 10):
            px[x, 0] = gold
        for x in range(5, 11):
            px[x, 1] = mix(gold, (0, 0, 0, 255), 0.15) if x % 2 else gold
        px[7, 1] = rgb(d["gem"])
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
