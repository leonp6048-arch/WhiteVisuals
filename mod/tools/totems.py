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
