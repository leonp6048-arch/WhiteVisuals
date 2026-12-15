"""Schrift und Logo für NightClient Lite aus den Bildern des großen Mods (mod/tools/assets.py erzeugt sie).
Aufruf im Projektordner: python lite/fonts.py"""
import json
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "mod/src/main/resources/assets/whitevisuals"
SIZES = [7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 26, 28, 30, 32, 36, 40]  # dieselbe Liste steht in Draw.java
common = ROOT / "lite/common/src/main/resources/assets/nightclient"
(common / "textures/font").mkdir(parents=True, exist_ok=True)
for version, spaces in (("mc1165", False), ("mc263", True)):  # 1.16.5 kennt den Anbieter „space“ noch nicht
    out = ROOT / f"lite/{version}/src/main/resources/assets/nightclient/font"
    out.mkdir(parents=True, exist_ok=True)
    for size in SIZES:
        for weight in "mb":
            font = json.loads((SOURCE / f"font/{weight}{size}.json").read_text(encoding="utf-8"))
            keep = []
            for provider in font["providers"]:
                if provider["type"] == "bitmap":
                    name = provider["file"].split("/")[1]
                    shutil.copyfile(SOURCE / f"textures/font/{name}", common / f"textures/font/{name}")
                    keep.append({**provider, "file": f"nightclient:font/{name}"})
                elif provider["type"] == "space" and spaces:
                    keep.append(provider)
            (out / f"{weight}{size}.json").write_text(json.dumps({"providers": keep}, ensure_ascii=False), encoding="utf-8")
sys.path.insert(0, str(ROOT / "mod/tools"))
from logo import coloured, tile

coloured(64).save(common / "textures/logo.png", optimize=True)
tile(128).save(common / "icon.png", optimize=True)
print("ok", len(SIZES) * 2)
