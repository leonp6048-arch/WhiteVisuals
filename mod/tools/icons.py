"""Modul-Icons und animierte Island-Icons (nur Weiß mit Alpha, Farbe kommt zur Laufzeit); gezeichnet in glyphs.py.

Für jede Pixelgröße einzeln verkleinert, damit es bei jeder GUI-Skalierung scharf bleibt.
Reihenfolge der Module = Reihenfolge in Catalog.java (Ui liest die Strips danach).
Aufruf aus WhiteVisuals/: python mod/tools/icons.py
"""
import re
import sys
from pathlib import Path
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
import glyphs

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/whitevisuals/textures/gui"
SIZES = list(range(8, 41)) + [44, 48]
# Island: sieben kleine Icons, je ISLAND_FRAMES Bilder einer ruhigen Schleife (Reihenfolge wie Ui.ISLAND)
ISLAND_FRAMES = 16


ISLAND = ["person", "fps", "cloud", "clock", "pin", "signal", "gauge"]


def fin():
    """Pfeil am Fadenkreuz: kurzer, breiter Pfeil mit runden Ecken und Kerbe hinten, Spitze oben; gefiltert"""
    from PIL import ImageFilter
    S = 1024
    shape = Image.new("L", (S, S), 0)
    # Spitze, rechte Ecke, Kerbe, linke Ecke; Ecken danach durch Weichzeichnen und Schwelle gerundet
    ImageDraw.Draw(shape).polygon([(512, 130), (880, 830), (512, 640), (144, 830)], fill=255)
    shape = shape.filter(ImageFilter.GaussianBlur(72)).point(lambda v: 255 if v > 118 else 0)
    return shape.filter(ImageFilter.GaussianBlur(5)).resize((128, 128), Image.LANCZOS)


def heading():
    """Richtungspfeil im Ereignis-Kästchen: glatte, breite Navigationsspitze mit klaren Kanten; klein gespeichert, damit er scharf bleibt"""
    from PIL import ImageFilter
    S = 1024
    shape = Image.new("L", (S, S), 0)
    ImageDraw.Draw(shape).polygon([(512, 90), (905, 905), (512, 735), (119, 905)], fill=255)
    shape = shape.filter(ImageFilter.GaussianBlur(26)).point(lambda v: 255 if v > 124 else 0)
    return shape.resize((48, 48), Image.LANCZOS)


def module_order():
    catalog = (ROOT / "src/main/java/de/whitevisuals/Catalog.java").read_text(encoding="utf-8")
    return re.findall(r'module\("([a-z]+)"', catalog)


def draw_module(name):
    return glyphs.module(name)


def white(mask):
    out = Image.new("RGBA", mask.size, (255, 255, 255, 0))
    out.putalpha(mask)
    return out


def main():
    order = module_order()
    missing = [m for m in order if m not in glyphs.MODULES]
    assert not missing, f"Ohne Icon: {missing}"
    masters = [draw_module(name) for name in order]
    out = ASSETS / "modicons"
    out.mkdir(parents=True, exist_ok=True)
    for size in SIZES:
        strip = Image.new("L", (size * len(masters), size), 0)
        for i, master in enumerate(masters):
            strip.paste(master.resize((size, size), Image.LANCZOS), (i * size, 0))
        white(strip).save(out / f"{size}.png", optimize=True)
    island = [glyphs.island(name, f / ISLAND_FRAMES) for name in ISLAND for f in range(ISLAND_FRAMES)]
    out = ASSETS / "island"
    out.mkdir(parents=True, exist_ok=True)
    for size in SIZES:
        strip = Image.new("L", (size * len(island), size), 0)
        for i, frame in enumerate(island):
            strip.paste(frame.resize((size, size), Image.LANCZOS), (i * size, 0))
        white(strip).save(out / f"{size}.png", optimize=True)
    white(fin()).save(ASSETS / "fin.png")
    (ASSETS / "fin.png.mcmeta").write_text('{"texture": {"blur": true}}\n', encoding="utf-8")  # weich gefiltert, auch gedreht glatt
    white(heading()).save(ASSETS / "heading.png")
    (ASSETS / "heading.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n', encoding="utf-8")
    print("ok", len(masters), "Modul-Icons,", len(SIZES), "Größen")


if __name__ == "__main__":
    main()
