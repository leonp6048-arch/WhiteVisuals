"""Modul-Daten und Icons für die Website, direkt aus dem Mod (Catalog.java, Sprachdateien, icons.py).

Schreibt js/modules-data.js (Kategorien, Namen und Beschreibungen in vier Sprachen, Zahl der Einstellungen) und
assets/modules/icons.png (alle Modul-Icons weiß, 64 px, 16 je Reihe). Aufruf aus WhiteVisuals/: python mod/tools/webmodules.py
"""
import importlib.util
import json
import re
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
spec = importlib.util.spec_from_file_location("icons", HERE / "icons.py")
icons = importlib.util.module_from_spec(spec)
spec.loader.exec_module(icons)
from PIL import Image

catalog = (ROOT / "mod/src/main/java/de/whitevisuals/Catalog.java").read_text(encoding="utf-8")
lang = {code: json.loads((ROOT / f"mod/src/main/resources/assets/whitevisuals/lang/{code}.json").read_text(encoding="utf-8"))
        for code in ("de_de", "en_us", "uk_ua", "ru_ru")}
LANGS = ("de_de", "en_us", "uk_ua", "ru_ru")

modules = []
for m in re.finditer(r'module\("(\w+)", "(\w+)"(.*?)\);\n', catalog, re.S):
    mid, cat, body = m.group(1), m.group(2), m.group(3)
    options = len(re.findall(r'\b(?:toggle|slider|choice|color|key|sound)\("', body)) + body.count("Stream.of(")
    modules.append({"id": mid, "cat": cat, "options": options,
                    "name": [lang[c].get(f"whitevisuals.module.{mid}", mid) for c in LANGS],
                    "desc": [lang[c].get(f"whitevisuals.desc.{mid}", "") for c in LANGS]})
cats = ["hud", "effects", "world", "hand", "cosmetics", "extra"]
catnames = {c: [lang[l].get(f"whitevisuals.category.{c}", c) for l in LANGS] for c in cats}

order = icons.module_order()
assert [m["id"] for m in modules] == order, "Reihenfolge weicht von icons.py ab"
S, COLS = 64, 16
rows = (len(order) + COLS - 1) // COLS
sheet = Image.new("L", (S * COLS, S * rows), 0)
for i, name in enumerate(order):
    sheet.paste(icons.draw_module(name).resize((S, S), Image.LANCZOS), ((i % COLS) * S, (i // COLS) * S))
out = ROOT / "assets/modules"
out.mkdir(parents=True, exist_ok=True)
icons.white(sheet).save(out / "icons.png", optimize=True)
for i, m in enumerate(modules):
    m["icon"] = i
data = {"cats": cats, "catNames": catnames, "cols": COLS, "size": S, "rows": rows, "modules": modules}
(ROOT / "js/modules-data.js").write_text(
    "/* Aus dem Mod erzeugt (mod/tools/webmodules.py), nicht von Hand ändern */\nwindow.WV_MODULES = "
    + json.dumps(data, ensure_ascii=False, separators=(",", ":")) + ";\n", encoding="utf-8")
print("ok", len(modules), "modules,", {c: sum(m["cat"] == c for m in modules) for c in cats})
