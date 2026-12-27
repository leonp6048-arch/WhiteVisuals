"""Modul-Daten und Icons für die Website, direkt aus dem Mod (Catalog.java, Sprachdateien, icons.py).

Schreibt js/modules-data.js (Kategorien, Namen und Beschreibungen in vier Sprachen, Einstellungen mit Vorgaben für das
Menü auf der Website, ihre Beschriftungen) und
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

# Einstellungen in Reihenfolge: t = Schalter, s = Regler, c = Auswahl, k = Farbe; Beschriftungen gemeinsam in labels
OPTION = re.compile(r'toggle\("[\w]+\.(\w+)",\s*(true|false)\)|slider\("[\w]+\.(\w+)",\s*(-?[\d.]+),\s*(-?[\d.]+),\s*(-?[\d.]+)\)'
                    r'|choice\("[\w]+\.(\w+)",\s*"(\w+)"((?:,\s*"\w+")*)\)|color\("[\w]+\.(\w+)",\s*"([#\w]+)"\)')
labels = {"option": {}, "choice": {}}


def label(kind, name):
    if name not in labels[kind]:
        labels[kind][name] = [lang[c].get(f"whitevisuals.{kind}.{name}", name) for c in LANGS]


def opts(body):
    out = []
    for o in OPTION.finditer(body):
        if o.group(1):
            out.append(["t", o.group(1), o.group(2) == "true"])
            label("option", o.group(1))
        elif o.group(3):
            out.append(["s", o.group(3), float(o.group(4)), float(o.group(5)), float(o.group(6))])
            label("option", o.group(3))
        elif o.group(7):
            choices = re.findall(r'"(\w+)"', o.group(9))
            out.append(["c", o.group(7), o.group(8), choices])
            label("option", o.group(7))
            for c in choices:
                label("choice", c)
        else:
            out.append(["k", o.group(10), o.group(11)])
            label("option", o.group(10))
    return out


modules = []
for m in re.finditer(r'module\("(\w+)", "(\w+)"(.*?)\);\n', catalog, re.S):
    mid, cat, body = m.group(1), m.group(2), m.group(3)
    options = len(re.findall(r'\b(?:toggle|slider|choice|color|key|sound)\("', body)) + body.count("Stream.of(")
    modules.append({"id": mid, "cat": cat, "options": options, "opts": opts(body),
                    "name": [lang[c].get(f"whitevisuals.module.{mid}", mid) for c in LANGS],
                    "desc": [lang[c].get(f"whitevisuals.desc.{mid}", "") for c in LANGS]})
# Sammel-Einträge des Menüs
bundles = [{"id": i, "cat": c, "name": [lang[l][f"whitevisuals.bundle.{i}"] for l in LANGS], "mods": re.findall(r'"(\w+)"', mods)}
           for i, c, mods in re.findall(r'new Bundle\("(\w+)", "(\w+)", List\.of\((.*?)\)\)', catalog)]
assert bundles and {i for b in bundles for i in b["mods"]} <= {m["id"] for m in modules}
cats = ["hud", "effects", "world", "hand", "cosmetics", "extra"]
COLUMN = {"hud": "interface", "hand": "player", "extra": "utility"}  # Spaltennamen wie im Spiel (MenuScreen.GROUPS)
catnames = {c: [lang[l][f"whitevisuals.category.{COLUMN.get(c, c)}"] for l in LANGS] for c in cats}
catnames["design"] = ["Design"] * 4  # steht im Menü auf der Seite „Design“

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
# Seiten „Configs“ und „Design“ des Menüs: mitgelieferte Configs, Themen mit Akzent und Glasfarbe, Optionen, Texte
builtin = (ROOT / "mod/src/main/java/de/whitevisuals/BuiltinConfigs.java").read_text(encoding="utf-8")
base = re.findall(r'"(\w+)"', re.search(r"BASE = List\.of\((.*?)\);", builtin, re.S).group(1))
configs = {}
for name, start, body in re.findall(r'CONFIGS\.put\("(\w+)", new Config\((join\(BASE|List\.of\()(.*?)\),\s*Map\.of', builtin, re.S):
    configs[name] = list(dict.fromkeys((base if start.startswith("join") else []) + re.findall(r'"(\w+)"', body)))
assert configs and all(set(c) <= {m["id"] for m in modules} for c in configs.values())
menu = (ROOT / "mod/src/main/java/de/whitevisuals/MenuScreen.java").read_text(encoding="utf-8")
themes = {k: [a, g] for k, a, g in re.findall(r'Map\.entry\("(\w+)", new String\[\] \{"(#\w+)", "(#\w+)"\}\)', menu)}
design = opts(re.search(r"THEME = List\.of\((.*?)\);", catalog, re.S).group(1))
design = [o for o in design if o[1] not in ("theme", "menulayout", "wallpaper", "menufps")]  # Themen als Knöpfe; Aufbau und Bildrate gibt es hier nicht
for name in themes:
    label("choice", name)
CONFIG = ("load", "copy", "lock", "lockcopy", "unlock", "open", "lockhint", "key", "locked", "keycopied", "unlocked", "opened", "wrongkey", "count")
labels["config"] = {k: [lang[c][f"whitevisuals.config.{k}"] for c in LANGS] for k in CONFIG}
labels["option"]["theme"] = [lang[c]["whitevisuals.option.theme"] for c in LANGS]
data = {"configs": configs, "themes": themes, "design": design, "cats": cats, "catNames": catnames, "cols": COLS, "size": S, "rows": rows, "modules": modules, "bundles": bundles, "labels": labels}
(ROOT / "js/modules-data.js").write_text(
    "/* Aus dem Mod erzeugt (mod/tools/webmodules.py), nicht von Hand ändern */\nwindow.WV_MODULES = "
    + json.dumps(data, ensure_ascii=False, separators=(",", ":")) + ";\n", encoding="utf-8")
for kind in ("cape", "elytra"):  # Texturen für die 3D-Ansicht der Website
    target = ROOT / "assets/cosmetics" / kind
    target.mkdir(parents=True, exist_ok=True)
    for png in (ROOT / "mod/src/main/resources/assets/whitevisuals/textures" / kind).glob("*.png"):
        (target / png.name).write_bytes(png.read_bytes())
print("ok", len(modules), "modules,", {c: sum(m["cat"] == c for m in modules) for c in cats})
