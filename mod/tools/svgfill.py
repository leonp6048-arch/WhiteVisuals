"""Kleiner Rasterer für gefüllte SVG-Pfade (M L H V Q C Z, absolut) mit Nonzero-Regel, ohne Zusatzpakete.
Liest die Aetheris-Wortmarke (assets/wordmark-script.svg) für Startbild, Menü-Texturen und Icons.
Selbsttest: python mod/tools/svgfill.py
"""
import re
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
WORDMARK = ROOT / "assets/wordmark-script.svg"


def subpaths(d, steps=24):
    """Pfad in geschlossene Polygone zerlegen; Kurven werden in steps Stücke geteilt"""
    tokens = re.findall(r"[MLHVQCZmlhvqcz]|-?\d*\.?\d+(?:e-?\d+)?", d)
    out, poly, cmd, i, pos = [], [], None, 0, (0.0, 0.0)

    def num():
        nonlocal i
        i += 1
        return float(tokens[i - 1])

    while i < len(tokens):
        if tokens[i].isalpha():
            cmd = tokens[i]
            i += 1
            if cmd in "Zz":
                if poly:
                    out.append(poly)
                poly = []
                continue
        if cmd == "M":
            if poly:
                out.append(poly)
            pos = (num(), num())
            poly = [pos]
            cmd = "L"  # weitere Zahlenpaare nach M sind Linien
        elif cmd == "L":
            pos = (num(), num())
            poly.append(pos)
        elif cmd == "H":
            pos = (num(), pos[1])
            poly.append(pos)
        elif cmd == "V":
            pos = (pos[0], num())
            poly.append(pos)
        elif cmd == "Q":
            a, b, c = pos, (num(), num()), (num(), num())
            poly += [tuple((1 - t) ** 2 * a[k] + 2 * t * (1 - t) * b[k] + t * t * c[k] for k in (0, 1)) for t in (j / steps for j in range(1, steps + 1))]
            pos = c
        elif cmd == "C":
            a, b, c, e = pos, (num(), num()), (num(), num()), (num(), num())
            poly += [tuple((1 - t) ** 3 * a[k] + 3 * t * (1 - t) ** 2 * b[k] + 3 * t * t * (1 - t) * c[k] + t ** 3 * e[k] for k in (0, 1))
                     for t in (j / steps for j in range(1, steps + 1))]
            pos = e
        else:
            raise ValueError(f"Pfadbefehl {cmd} nicht unterstützt")
    if poly:
        out.append(poly)
    return [p for p in out if len(p) >= 3]


def fill(paths, box, width, height, over=4):
    """Maske (L, width×height) aller Pfade; box = (x0, y0, x1, y1) in SVG-Einheiten. Nonzero: Umlaufsinn je Teilpfad zählt"""
    W, H = width * over, height * over
    sx, sy = W / (box[2] - box[0]), H / (box[3] - box[1])
    winding = np.zeros((H, W), np.int16)
    for d in paths:
        for poly in subpaths(d):
            pts = [((x - box[0]) * sx, (y - box[1]) * sy) for x, y in poly]
            area = sum(x0 * y1 - x1 * y0 for (x0, y0), (x1, y1) in zip(pts, pts[1:] + pts[:1]))
            layer = Image.new("1", (W, H), 0)
            ImageDraw.Draw(layer).polygon(pts, fill=1)
            winding += np.asarray(layer, np.int16) * (1 if area >= 0 else -1)
    mask = Image.fromarray(np.where(winding != 0, 255, 0).astype(np.uint8), "L")
    return mask.resize((width, height), Image.BOX)


def wordmark_paths():
    """Gefüllte Teile der Wortmarke: Stern, Schwünge, Buchstaben (die feinen Strahlen bleiben weg)"""
    svg = WORDMARK.read_text(encoding="utf-8")
    parts = re.findall(r'<path (?:class="wm-(?:star|swash)"|id="wm-letters") d="([^"]+)"', svg)
    star = re.search(r'<path class="wm-star" d="([^"]+)"', svg).group(1)
    return parts, star


def bounds(paths):
    pts = [pt for d in paths for poly in subpaths(d, 8) for pt in poly]
    xs, ys = [p[0] for p in pts], [p[1] for p in pts]
    return min(xs), min(ys), max(xs), max(ys)


def wordmark(height, pad=0.04):
    """Weiße Wortmarke auf Transparenz, Höhe height; Breite = round(height * aspect())"""
    paths, _ = wordmark_paths()
    x0, y0, x1, y1 = bounds(paths)
    p = (y1 - y0) * pad
    box = (x0 - p, y0 - p, x1 + p, y1 + p)
    width = round(height * (box[2] - box[0]) / (box[3] - box[1]))
    img = Image.new("RGBA", (width, height), (255, 255, 255, 0))
    img.putalpha(fill(paths, box, width, height))
    return img


def aspect(pad=0.04):
    paths, _ = wordmark_paths()
    x0, y0, x1, y1 = bounds(paths)
    p = (y1 - y0) * pad
    return (x1 - x0 + 2 * p) / (y1 - y0 + 2 * p)


if __name__ == "__main__":
    # Quadrat gegen den Uhrzeigersinn mit Loch im Uhrzeigersinn: Mitte leer, Rand voll
    m = np.asarray(fill(["M 0 0 L 10 0 L 10 10 L 0 10 Z M 3 3 L 3 7 L 7 7 L 7 3 Z"], (0, 0, 10, 10), 10, 10, over=1))
    assert m[5, 5] == 0 and m[1, 1] == 255, "Nonzero-Füllung falsch"
    img = wordmark(64)
    assert img.height == 64 and img.getchannel("A").getbbox(), "Wortmarke leer"
    print("ok svgfill", img.size, round(aspect(), 4))
