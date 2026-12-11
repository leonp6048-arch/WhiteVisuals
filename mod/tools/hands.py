"""Überzüge für den Arm in der Ich-Ansicht (Modul „handskin“): 64x64 im Skin-Raster, nur die Arm-Bereiche gefüllt.

Je Arm Grundteil und Ärmel-Schicht; Hand = untere 4 Reihen der Seiten plus die Endfläche. Klassisch und schmal
passen beide, weil ganze Spaltenbereiche gefüllt werden. Aufruf aus WhiteVisuals/: python mod/tools/hands.py
"""
from pathlib import Path
from PIL import Image

OUT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/whitevisuals/textures/entity"
# (u, v) linke obere Ecke der 16x16-Fläche je Teil: rechter Arm, linker Arm, rechter Ärmel, linker Ärmel
PARTS = [(40, 16), (32, 48), (40, 32), (48, 48)]


def hexrgb(h, a=255):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5)) + (a,)


def paint(img, rows, color_at):
    """rows: welche Reihen der Seiten (0 = Schulter, 11 = Fingerspitzen); color_at(col, row) -> Farbe oder None"""
    px = img.load()
    for u, v in PARTS:
        for row in rows:
            for col in range(16):
                c = color_at(col, row)
                if c:
                    px[u + col, v + 4 + row] = c
        if 11 in rows:  # Endfläche der Hand (unten) und oben, je 8 Spalten ab u+4
            for col in range(4, 12):
                for r in range(4):
                    c = color_at(col, 11)
                    if c:
                        px[u + col, v + r] = c


def style(name):
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    if name in ("gloves", "fingerless", "shadow"):
        dark, light = ("#1c1c22", "#3a3a46") if name != "shadow" else ("#050507", "#141418")
        def glove(col, row):
            if name == "fingerless" and row == 11:
                return None
            if row == 7:  # Bund mit Naht
                return hexrgb(light)
            return hexrgb(light) if (col + row) % 7 == 0 else hexrgb(dark)
        paint(img, range(7, 12) if name != "shadow" else range(0, 12), glove)
    elif name in ("armored", "golden"):
        base, hi, lo = (("#b8bcc6", "#eef0f4", "#6e7380") if name == "armored" else ("#e8b830", "#fff0a0", "#9a6a10"))
        def plate(col, row):
            if row in (3, 7):
                return hexrgb(lo)  # Fugen zwischen den Platten
            if row in (4, 8) or col % 4 == 0:
                return hexrgb(hi)
            return hexrgb(base)
        paint(img, range(3, 12), plate)
    elif name in ("sleeve", "ice"):
        cloth, edge = ("#f2f2f4", "#c8c8d0") if name == "sleeve" else ("#bfe6ff", "#7fbfe6")
        paint(img, range(0, 8), lambda col, row: hexrgb(edge) if row == 7 else hexrgb(cloth) if (col * 3 + row) % 9 else hexrgb(edge))
    elif name == "candy":
        paint(img, range(0, 8), lambda col, row: hexrgb("#e8283a") if (col + row) % 6 < 3 else hexrgb("#ffffff"))
    return img


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    names = ["gloves", "fingerless", "armored", "golden", "sleeve", "ice", "candy", "shadow"]
    for name in names:
        style(name).save(OUT / f"hand_{name}.png")
    print("ok", len(names), "hand overlays")


if __name__ == "__main__":
    main()
