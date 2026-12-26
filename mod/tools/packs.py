"""Modul „Resource Packs“ (packs): eigene Texturen in zehn Farbwelten, alles selbst gezeichnet, nichts aus fremden Paketen.

Je Farbwelt: Talismane (FunTime-Totems nach Namen: Krushitel, Karatel, Razdor, Tiran, Yarost, Vihr, Uragan, Demon und
ein normales Totem), Streitkolben, Rüstung (vier Item-Bilder und die getragene Rüstung), Goldapfel, verzauberter Goldapfel,
Enderperle und das Feuer auf dem Bildschirm (animiert). Packs.java lenkt die Modelle nur für den eigenen Spieler um.
Aufruf aus WhiteVisuals/: python mod/tools/packs.py   (mit --preview: mod/build/packs-preview.png)
"""
import json
import math
import sys
from pathlib import Path
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
from swords import Canvas, shade, mix, hexrgb, line_points, gem  # noqa: E402  gleiche Zeichenwerkzeuge wie die Schwerter

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/whitevisuals"

# Farbwelten: dunkel, mittel, hell, Glanz, Akzent, Kontur
PALETTES = {
    "aether": dict(dark="#3f7f78", mid="#a8e6d8", light="#f0fffa", hi="#ffffff", accent="#4dffb5", edge="#123430"),
    "inferno": dict(dark="#8a1a08", mid="#ff5a1f", light="#ffc23a", hi="#fff2a0", accent="#ffe27a", edge="#2e0804"),
    "void": dict(dark="#24103e", mid="#5a2aa8", light="#b98cff", hi="#efe2ff", accent="#ff4fd8", edge="#08030f"),
    "jade": dict(dark="#0f5a34", mid="#2fbf6a", light="#bfffd8", hi="#ffffff", accent="#f2cf5c", edge="#062414"),
    "sakura": dict(dark="#a83a6a", mid="#ff8fc4", light="#ffd6ea", hi="#ffffff", accent="#fff2a0", edge="#4a1430"),
    "royal": dict(dark="#14286a", mid="#2f56c8", light="#9fc0ff", hi="#ffffff", accent="#f2cf5c", edge="#070d22"),
    "frost": dict(dark="#1f5a8a", mid="#6fd0ff", light="#dff6ff", hi="#ffffff", accent="#b8f3ff", edge="#0b2236"),
    "toxic": dict(dark="#24460a", mid="#7cff2f", light="#e2ffb0", hi="#ffffff", accent="#d8ff3a", edge="#0a1604"),
    "obsidian": dict(dark="#18101f", mid="#34283f", light="#6a5a7a", hi="#ffb0a8", accent="#ff3b50", edge="#040206"),
    "storm": dict(dark="#1a1446", mid="#4a3fb0", light="#9a8cff", hi="#fff36a", accent="#fff36a", edge="#0a0820"),
}
TALISMANS = ["krushitel", "karatel", "razdor", "tiran", "yarost", "vihr", "uragan", "demon", "totem"]
ARMOR = ["helmet", "chestplate", "leggings", "boots"]


def c(p, key):
    return hexrgb(PALETTES[p][key])


# ---------- Talismane: Medaillon an einer Kette, in der Mitte das Zeichen der Talisman-Art ----------

# 9x9 Zeichen je Art: # = Zeichen, + = Glanz auf dem Zeichen
GLYPHS = {
    "krushitel": ["..#####..", "..#####..", "..##+##..", "....#....", "....#....", "....#....", "....#....", "...###...", "........."],  # Hammer
    "karatel": ["....+....", "....#....", "....#....", "....#....", "....#....", "..#####..", "....#....", "....#....", "...###..."],  # Schwert
    "razdor": ["....##...", "...##....", "..##.....", ".######..", "....##...", "...##....", "..##.....", ".##......", "........."],  # Riss
    "tiran": [".........", "#...#...#", "##.###.##", "#########", "#+#####+#", "#########", ".........", "#########", "........."],  # Krone
    "yarost": ["....#....", "...##....", "...###...", "..#####..", ".##+####.", ".###+###.", ".#######.", "..#####..", "...###..."],  # Flamme
    "vihr": ["..#####..", ".#.....#.", "#..###..#", "#.#...#.#", "#.#.#.#.#", "#.#..##.#", "#..#....#", ".#..###..", "..#......"],  # Spirale
    "uragan": ["#######..", ".......#.", "..#####.#", ".......#.", "#######..", "........#", ".######..", "........#", "..#####.."],  # Wind
    "demon": ["#.......#", "##.....##", ".##...##.", "..#####..", ".#######.", ".#+#.#+#.", ".#######.", "..#.#.#..", "........."],  # Hörner
    "totem": ["....#....", "....#....", "...###...", "#########", ".#######.", "..#####..", "..##.##..", ".##...##.", "#.......#"],  # Stern
}


def talisman(p, kind):
    cv = Canvas()
    dark, mid, light, hi, accent, edge = (c(p, k) for k in ("dark", "mid", "light", "hi", "accent", "edge"))
    # Kette: kleiner Bogen oben
    chain = [(16 + 5 * math.cos(a), 6.5 - 4 * math.sin(a)) for a in [math.pi * i / 16 for i in range(17)]]
    cv.curve(chain, 1.6, lambda t, a, x, y: shade(light, 0.2) if (x + y) % 2 else mid)
    # Rand (Ring) und Scheibe innen, Licht oben links
    cx, cy = 16, 18.5
    cv.curve([(cx, cy)], 23, lambda t, a, x, y: shade(mix(light, mid, 0.35), 0.35) if a < -0.35 else shade(mid, -0.25) if a > 0.35 else mix(light, mid, 0.5))
    cv.curve([(cx, cy)], 17, lambda t, a, x, y: mix(mid, dark, 0.55 + 0.35 * (a + 1) / 2))
    # Nieten auf dem Ring
    for ang in (45, 135, 225, 315):
        r = math.radians(ang)
        cv.put(round(cx + 10 * math.cos(r) - 0.5), round(cy - 10 * math.sin(r) - 0.5), accent)
    # Zeichen der Art, mit dunklem Rand
    glyph = GLYPHS[kind]
    gx, gy = 12, 14
    cells = {(gx + i, gy + j): ch for j, row in enumerate(glyph) for i, ch in enumerate(row) if ch != "."}
    for (x, y) in cells:
        for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            if (x + ox, y + oy) not in cells:
                cv.put(x + ox, y + oy, shade(dark, -0.45))
    for (x, y), ch in cells.items():
        cv.put(x, y, hi if ch == "+" else mix(accent, hi, 0.25 * (1 - (y - gy) / 9)))
    cv.outline(hexrgb(PALETTES[p]["edge"]), glow=accent if p in ("void", "toxic", "storm", "obsidian") else None)
    cv.sparkle(10, 11, (255, 255, 255))
    return cv.img


# ---------- Streitkolben: Stiel diagonal, Kopf mit Stacheln und Edelstein ----------

def mace(p):
    cv = Canvas()
    dark, mid, light, hi, accent = (c(p, k) for k in ("dark", "mid", "light", "hi", "accent"))
    grip = lambda t, a, x, y: shade(dark if ((x - y) // 2) % 2 else mix(dark, mid, 0.5), 0.25 if a < -0.3 else -0.25 if a > 0.3 else 0)
    cv.curve(line_points((5.0, 28.0), (17.5, 15.5)), 2.8, grip)
    hx, hy = 20.5, 11.5
    # Stacheln in acht Richtungen, dann der Kopf darüber
    for k in range(8):
        a = math.pi / 4 * k + math.pi / 8
        tip = (hx + 10.5 * math.cos(a), hy - 10.5 * math.sin(a))
        cv.curve(line_points((hx, hy), tip, 0.2), 2.0, lambda t, s, x, y: shade(light, 0.3 - 0.5 * t))
    cv.curve([(hx, hy)], 14, lambda t, a, x, y: shade(mid, 0.35) if a < -0.35 else shade(mid, -0.3) if a > 0.35 else mid)
    cv.curve(line_points((hx - 6, hy + 6), (hx + 6, hy - 6), 0.2), 1.6, lambda t, a, x, y: shade(dark, -0.1))  # Band über dem Kopf
    gem(cv, hx, hy, 4.4, accent)
    gem(cv, 4.6, 28.4, 3.0, accent)  # Knauf
    cv.outline(hexrgb(PALETTES[p]["edge"]), glow=accent if p in ("void", "toxic", "storm") else None)
    cv.sparkle(17, 8, (255, 255, 255))
    return cv.img


# ---------- 16x16-Bilder aus Vorlagen: O Kontur, H Licht, B Körper, S Schatten, A Akzent, G Glanz, L Blatt, T Stiel ----------

SHAPES = {
    "apple": [
        "................",
        ".......TL.......",
        "......TLLL......",
        ".....OTOLL......",
        "...OOOOOOOOO....",
        "..OHHGBBBBBSO...",
        ".OHGHBBBBBBBSO..",
        ".OHHBBBBBBBBSO..",
        ".OHBBBBBBBBBSO..",
        ".OHBBBBBBBBBSO..",
        ".OBBBBBBBBBSSO..",
        "..OBBBBBBBSSO...",
        "..OSBBBBBBSSO...",
        "...OSSOOOSSO....",
        "....OOO.OOO.....",
        "................",
    ],
    "pearl": [
        "................",
        "................",
        ".....OOOOOO.....",
        "....OHHBBBSO....",
        "...OHGHBBBBSO...",
        "..OHGHBAABBBSO..",
        "..OHHBAAAABBSO..",
        "..OHBAABBAABSO..",
        "..OBBABBBBABSO..",
        "..OBBBAABBBSSO..",
        "..OBBBBBBBSSSO..",
        "...OSBBBBSSSO...",
        "....OSSSSSSO....",
        ".....OOOOOO.....",
        "................",
        "................",
    ],
    "helmet": [
        "................",
        "................",
        "................",
        "....OOOOOOOO....",
        "...OHHHBBBBSO...",
        "..OHGHBBBBBBSO..",
        "..OHBBBAABBBSO..",
        "..OHBBBAABBBSO..",
        "..OBOOOOOOOOSO..",
        "..OBO......OSO..",
        "..OBO......OSO..",
        "..OOO......OOO..",
        "................",
        "................",
        "................",
        "................",
    ],
    "chestplate": [
        "................",
        ".OOOO......OOOO.",
        "OHHBBO....OBBSSO",
        "OHGBBBOOOOBBBBSO",
        "OHBBBBBAABBBBBSO",
        "OOOHBBBAABBBSOOO",
        "...OHBBBBBBBSO..",
        "...OHBBAABBBSO..",
        "...OHBBAABBBSO..",
        "...OHBBBBBBBSO..",
        "...OHBBBBBBBSO..",
        "...OBBBBBBBSSO..",
        "...OOOOOOOOOOO..",
        "................",
        "................",
        "................",
    ],
    "leggings": [
        "................",
        "................",
        "...OOOOOOOOOO...",
        "...OHHAAAABSO...",
        "...OHBBBBBBSO...",
        "...OHBBOOBBSO...",
        "...OHBSOOHBSO...",
        "...OHBSO.OHBSO..",
        "...OHBSO.OHBSO..",
        "...OHBSO.OHBSO..",
        "...OHBSO.OHBSO..",
        "...OHASO.OHASO..",
        "...OOOOO.OOOOO..",
        "................",
        "................",
        "................",
    ],
    "boots": [
        "................",
        "................",
        "................",
        "................",
        "................",
        "...OOOO..OOOO...",
        "...OHBO..OHBO...",
        "...OHBO..OHBO...",
        "...OHAO..OHAO...",
        "..OHBBO.OHBBO...",
        ".OHGBBSOHGBBSO..",
        ".OHBBBSOHBBBSO..",
        ".OOOOOOOOOOOOO..",
        "................",
        "................",
        "................",
    ],
}


def stamp(kind, p, enchanted=False):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    dark, mid, light, hi, accent, edge = (c(p, k) for k in ("dark", "mid", "light", "hi", "accent", "edge"))
    roles = {"O": edge, "H": light, "B": mid, "S": dark, "A": accent, "G": hi, "L": mix(accent, (60, 200, 90), 0.5), "T": shade(dark, -0.3)}
    if kind == "apple" and enchanted:
        roles.update(H=hi, B=light, S=mid, G=(255, 255, 255))
    rows = SHAPES[kind]
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                px[x, y] = roles[ch] + (255,)
    if enchanted:  # Funkeln rund um den Apfel
        for x, y in ((1, 3), (13, 2), (14, 9), (0, 12)):
            px[x, y] = accent + (255,)
    return img


# ---------- Getragene Rüstung: 64x32 wie das klassische Rüstungsbild, jede Box mit Platten, Rand und Akzent ----------

def box(px, u, v, w, h, d, p, rows=None, front=None):
    """Alle sechs Seiten einer Box füllen; rows = nur diese Zeilen der Seitenflächen (von oben), front(x, y) = Akzent vorne"""
    dark, mid, light, hi, accent, edge = (c(p, k) for k in ("dark", "mid", "light", "hi", "accent", "edge"))
    faces = [(u + d, v, w, d, "top"), (u + d + w, v, w, d, "bottom"), (u, v + d, d, h, "side"), (u + d, v + d, w, h, "front"),
             (u + d + w, v + d, d, h, "side"), (u + 2 * d + w, v + d, w, h, "back")]
    for fx, fy, fw, fh, kind in faces:
        for y in range(fh):
            if kind not in ("top", "bottom") and rows is not None and y not in rows:
                continue
            if kind == "top" and rows is not None and 0 not in rows:
                continue
            if kind == "bottom" and rows is not None and fh - 1 not in rows and h - 1 not in rows:
                continue
            for x in range(fw):
                t = y / max(1, fh - 1)
                col = mix(light, mid, min(1, t * 1.4)) if kind != "back" else mix(mid, dark, t)
                if kind == "side":
                    col = shade(col, -0.15)
                border = x == 0 or x == fw - 1 or (y == 0 and kind != "bottom") or y == fh - 1
                if border:
                    col = mix(col, edge, 0.55)
                elif (x + y) % 5 == 0 and kind in ("front", "back"):
                    col = shade(col, 0.12)  # feine Plattenstruktur
                if kind == "front" and front and front(x, y, fw, fh):
                    col = accent
                px[fx + x, fy + y] = col + (255,)


def worn(p):
    """humanoid (Helm, Brust, Arme, Stiefel) und humanoid_leggings (Hüfte, Beine)"""
    top = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    px = top.load()
    box(px, 0, 0, 8, 8, 8, p, front=lambda x, y, w, h: y == 4 and 1 <= x <= w - 2)  # Helm mit Visier-Schlitz
    box(px, 16, 16, 8, 12, 4, p, front=lambda x, y, w, h: (x in (3, 4) and 2 <= y <= 9) or (y == 3 and 2 <= x <= 5))  # Brust mit Kreuz
    box(px, 40, 16, 4, 12, 4, p, rows=range(0, 6), front=lambda x, y, w, h: y == 4)  # Schulterplatten
    box(px, 0, 16, 4, 12, 4, p, rows=range(7, 12), front=lambda x, y, w, h: y == 8)  # Stiefel
    legs = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    lp = legs.load()
    box(lp, 16, 16, 8, 12, 4, p, rows=range(7, 12), front=lambda x, y, w, h: y == 9 and 2 <= x <= 5)  # Gürtel
    box(lp, 0, 16, 4, 12, 4, p, rows=range(0, 10), front=lambda x, y, w, h: y == 2)
    return top, legs


# ---------- Feuer auf dem Bildschirm: 16x16, 32 Bilder, nahtlose Schleife ----------

def fire(p):
    frames = 32
    sheet = Image.new("RGBA", (16, 16 * frames), (0, 0, 0, 0))
    px = sheet.load()
    mid, light, hi = (c(p, k) for k in ("mid", "light", "hi"))
    for f in range(frames):
        ph = 2 * math.pi * f / frames
        for x in range(16):
            # Flammenzungen: Höhe aus wandernden Wellen, ganzzahlige Frequenzen in der Zeit, also nahtlose Schleife
            h = 10.5 + 2.6 * math.sin(x * 0.8 + ph * 2) + 1.8 * math.sin(x * 1.9 - ph * 3 + 1) + 1.1 * math.sin(x * 3.3 + ph * 5)
            for y in range(16):
                above = 16 - y
                if above > h:
                    continue
                t = above / max(h, 1)  # 0 unten (heiß), 1 an der Spitze
                flick = 0.07 * math.sin(x * 3.7 + y * 1.9 + ph * 4)
                k = max(0.0, min(1.0, t + flick))
                col = mix(hi, light, min(1, k * 1.6)) if k < 0.62 else mix(light, mid, (k - 0.62) / 0.38)
                alpha = round(240 * (1 - 0.6 * k * k))
                px[x, f * 16 + y] = col + (alpha,)
    return sheet


def model(path, texture, parent="minecraft:item/generated"):
    path.write_text(json.dumps({"parent": parent, "textures": {"layer0": texture}}, indent=2) + "\n", encoding="utf-8")


def item_def(path, model_id):
    path.write_text(json.dumps({"model": {"type": "minecraft:model", "model": model_id}}, indent=2) + "\n", encoding="utf-8")


def main():
    tex, models, items = ROOT / "textures/item/pack", ROOT / "models/item/pack", ROOT / "items/pack"
    worn_top, worn_legs, block, equipment = (ROOT / "textures/entity/equipment/humanoid", ROOT / "textures/entity/equipment/humanoid_leggings",
                                             ROOT / "textures/block", ROOT / "equipment")
    for folder in (tex, models, items, worn_top, worn_legs, block, equipment):
        folder.mkdir(parents=True, exist_ok=True)
    count = 0
    for p in PALETTES:
        pieces = {f"talisman_{p}_{k}": talisman(p, k) for k in TALISMANS}
        pieces[f"mace_{p}"] = mace(p)
        pieces.update({f"{a}_{p}": stamp(a, p) for a in ARMOR})
        pieces[f"apple_{p}"] = stamp("apple", p)
        pieces[f"eapple_{p}"] = stamp("apple", p, enchanted=True)
        pieces[f"pearl_{p}"] = stamp("pearl", p)
        for name, img in pieces.items():
            img.save(tex / f"{name}.png")
            handheld = name.startswith("mace_")
            model(models / f"{name}.json", f"whitevisuals:item/pack/{name}", "minecraft:item/handheld" if handheld else "minecraft:item/generated")
            item_def(items / f"{name}.json", f"whitevisuals:item/pack/{name}")
            count += 1
        top, legs = worn(p)
        top.save(worn_top / f"pack_{p}.png")
        legs.save(worn_legs / f"pack_{p}.png")
        (equipment / f"pack_{p}.json").write_text(json.dumps({"layers": {
            "humanoid": [{"texture": f"whitevisuals:pack_{p}"}], "humanoid_leggings": [{"texture": f"whitevisuals:pack_{p}"}]}}, indent=2) + "\n", encoding="utf-8")
        fire(p).save(block / f"fire_{p}.png")
        (block / f"fire_{p}.png.mcmeta").write_text(json.dumps({"animation": {"frametime": 1, "interpolate": True}}) + "\n", encoding="utf-8")
    if "--preview" in sys.argv:  # je Zeile eine Farbwelt: Talismane, Streitkolben, Rüstung, Äpfel, Perle, Feuer
        cols = len(TALISMANS) + 1 + len(ARMOR) + 3 + 1
        sheet = Image.new("RGBA", (cols * 52, len(PALETTES) * 52), (24, 24, 28, 255))
        for row, p in enumerate(PALETTES):
            imgs = [talisman(p, k) for k in TALISMANS] + [mace(p)] + [stamp(a, p) for a in ARMOR] + \
                [stamp("apple", p), stamp("apple", p, True), stamp("pearl", p), fire(p).crop((0, 0, 16, 16))]
            for col, im in enumerate(imgs):
                sheet.alpha_composite(im.resize((48, 48), Image.NEAREST), (col * 52 + 2, row * 52 + 2))
        out = ROOT.parents[4] / "build/packs-preview.png"
        out.parent.mkdir(parents=True, exist_ok=True)
        sheet.save(out)
        worn_sheet = Image.new("RGBA", (2 * 64 * 4, len(PALETTES) * 32 * 4), (24, 24, 28, 255))
        for row, p in enumerate(PALETTES):
            t, l = worn(p)
            worn_sheet.alpha_composite(t.resize((256, 128), Image.NEAREST), (0, row * 128))
            worn_sheet.alpha_composite(l.resize((256, 128), Image.NEAREST), (256, row * 128))
        worn_sheet.save(ROOT.parents[4] / "build/packs-worn.png")
    print("ok", len(PALETTES), "Farbwelten,", count, "Items, Rüstung und Feuer")


if __name__ == "__main__":
    main()
