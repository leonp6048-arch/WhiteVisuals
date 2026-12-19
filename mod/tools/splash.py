"""Schreibschrift-Wortmarke „Aetheris“ als Textur: Startbildschirm (statt Mojang Studios) und Kopf im Menü, Pause und Laden.

Der Startbildschirm erscheint, bevor die Ressourcen des Spiels geladen sind: Splash.java liest diese Bilder direkt aus dem Jar
und zeichnet sie 1:1 in Bildschirmpixeln, deshalb eine Datei je Höhe. Ui.wordmark nutzt dieselben Dateien.
Schreibt außerdem assets/wordmark-letters.svg: nur die Buchstaben, für Leisten neben dem Stern (Website, Launcher).
Quelle: assets/wordmark-script.svg (mod/tools/wordmark_script.py). Aufruf aus WhiteVisuals/: python mod/tools/splash.py
"""
from pathlib import Path

import re

import svgfill

ASSETS = Path(__file__).resolve().parents[2] / "mod/src/main/resources/assets/whitevisuals/textures/gui"
HEIGHTS = [16, 20, 24, 28, 32, 36, 40, 48, 56, 64, 80, 96, 128]  # dieselbe Liste steht in Splash.java und Ui.java


def main():
    out = ASSETS / "splash"
    out.mkdir(parents=True, exist_ok=True)
    for h in HEIGHTS:
        svgfill.wordmark(h).save(out / f"{h}.png", optimize=True)
    svg = svgfill.WORDMARK.read_text(encoding="utf-8")
    letters = re.search(r'<path id="wm-letters" d="([^"]+)"', svg).group(1)
    x0, y0, x1, y1 = svgfill.bounds([letters])
    (svgfill.ROOT / "assets/wordmark-letters.svg").write_text(
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{x0 - 2:.1f} {y0 - 2:.1f} {x1 - x0 + 4:.1f} {y1 - y0 + 4:.1f}" role="img" aria-label="Aetheris">'
        f'<path d="{letters}" fill="#ffffff"/></svg>\n', encoding="utf-8", newline="\n")
    print("ok", len(HEIGHTS), "Wortmarken, aspect", round(svgfill.aspect(), 4))


if __name__ == "__main__":
    main()
