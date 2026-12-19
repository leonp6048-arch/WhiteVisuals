"""Schreibschrift-Wortmarke „Aetheris“ als SVG: Buchstaben aus Pinyon Script (SIL OFL 1.1, Copyright 2024 The Pinyon
Project Authors), dazu eigene Schwünge und der Aetheris-Stern. Ergebnis: assets/wordmark-script.svg (Website und Launcher).

    python mod/tools/wordmark_script.py <PinyonScript-Regular.ttf>

Die Buchstaben sind gefüllte Flächen (id="wm-letters"), die Schwünge Linien (class="wm-swash"), damit die Seite sie
nacheinander „schreiben“ kann. Grautöne nur (test/check.js prüft logo-Dateien auf Grau).
"""
import os
import sys

from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from fontTools.ttLib import TTFont

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
WORD = 'Aetheris'
SIZE = 150          # Schriftgröße in SVG-Einheiten
X0, BASE = 250, 205  # Anfang des Worts und Grundlinie


def letters(font_path):
    font = TTFont(font_path)
    glyphs, cmap = font.getGlyphSet(), font.getBestCmap()
    scale = SIZE / font['head'].unitsPerEm
    pen = SVGPathPen(glyphs)
    x = 0
    for ch in WORD:
        name = cmap[ord(ch)]
        glyphs[name].draw(TransformPen(pen, (scale, 0, 0, -scale, X0 + x * scale, BASE)))
        x += font['hmtx'][name][0]
    return pen.getCommands(), X0 + x * scale


# Eigene Schwünge (nicht aus der Schrift), als Bézier-Ketten [Start, (c1, c2, Ende), ...]. Gezeichnet wie mit einer
# Breitfeder: die Strichbreite hängt von der Richtung ab (dünn waagerecht, kräftig im Abstrich).
def swashes(end):
    e = end
    return [
        # unterer Hauptschwung: Schleife um den Stern, unter dem Wort entlang, rechts zur Spirale eingerollt
        [(96, 150), ((60, 200), (150, 246), (240, 220)), ((320, 198), (346, 128), (284, 116)),
         ((236, 108), (214, 172), (272, 198)), ((380, 246), (e - 140, 262), (e + 4, 220)),
         ((e + 64, 200), (e + 76, 156), (e + 34, 156)), ((e + 2, 156), (e + 2, 196), (e + 36, 194))],
        # oberer Gegenschwung: aus dem Stern flach über das Wort, am Ende kleine Locke
        [(150, 104), ((236, 56), (340, 70), (430, 86)), ((540, 104), (e - 150, 56), (e - 30, 74)),
         ((e + 6, 80), (e + 4, 104), (e - 18, 100))],
        # Einschwung zum A: feine Locke unter dem Stern
        [(120, 182), ((118, 214), (160, 226), (196, 206)), ((222, 192), (214, 168), (196, 172))],
    ]


NIB = 0.62  # Federwinkel (Bogenmaß)


def ribbon(chain, thin=0.7, thick=3.6, steps=40):
    """Füllfläche um eine Bézier-Kette: Breite thin + (thick-thin) * |sin(Richtung - Federwinkel)|, Enden spitz."""
    import math
    pts = []
    p0 = chain[0]
    for c1, c2, p3 in chain[1:]:
        for i in range(steps + (p3 is chain[-1][2])):
            t = i / steps
            mt = 1 - t
            x = mt**3 * p0[0] + 3 * mt * mt * t * c1[0] + 3 * mt * t * t * c2[0] + t**3 * p3[0]
            y = mt**3 * p0[1] + 3 * mt * mt * t * c1[1] + 3 * mt * t * t * c2[1] + t**3 * p3[1]
            dx = 3 * mt * mt * (c1[0] - p0[0]) + 6 * mt * t * (c2[0] - c1[0]) + 3 * t * t * (p3[0] - c2[0])
            dy = 3 * mt * mt * (c1[1] - p0[1]) + 6 * mt * t * (c2[1] - c1[1]) + 3 * t * t * (p3[1] - c2[1])
            pts.append((x, y, math.atan2(dy, dx)))
        p0 = p3
    n = len(pts)
    left, right = [], []
    for i, (x, y, a) in enumerate(pts):
        taper = min(1, i / (n * 0.08), (n - 1 - i) / (n * 0.08))
        w = (thin + (thick - thin) * abs(math.sin(a - NIB))) * taper / 2
        nx, ny = -math.sin(a), math.cos(a)
        left.append((x + nx * w, y + ny * w))
        right.append((x - nx * w, y - ny * w))
    ring = left + right[::-1]
    return 'M ' + ' L '.join(f'{x:.1f} {y:.1f}' for x, y in ring) + ' Z'


def centre(chain):
    d = f'M {chain[0][0]:.0f} {chain[0][1]:.0f}'
    for c1, c2, p3 in chain[1:]:
        d += f' C {c1[0]:.0f} {c1[1]:.0f}, {c2[0]:.0f} {c2[1]:.0f}, {p3[0]:.0f} {p3[1]:.0f}'
    return d


# Aetheris-Stern: vier spitze Strahlen mit langen Haarstrichen, Mitte bei (120, 140)
STAR = ('M 120 66 C 123 116, 132 132, 170 140 C 132 148, 123 164, 120 214 '
        'C 117 164, 108 148, 70 140 C 108 132, 117 116, 120 66 Z')
RAYS = 'M 120 40 L 120 240 M 36 140 L 204 140'


def main():
    if len(sys.argv) != 2:
        raise SystemExit(__doc__)
    path, end = letters(sys.argv[1])
    width = int(end + 130)
    out = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {width} 300" role="img" aria-label="Aetheris">',
           '<title>Aetheris</title>',
           f'<path class="wm-rays" d="{RAYS}" pathLength="1" fill="none" stroke="#ffffff" stroke-width="0.6" opacity="0.55"/>',
           f'<path class="wm-star" d="{STAR}" fill="#ffffff"/>']
    for i, chain in enumerate(swashes(end)):
        # Maske mit der Mittellinie: die Seite lässt sie per stroke-dashoffset „schreiben“
        out += [f'<mask id="wm-m{i}" maskUnits="userSpaceOnUse"><path class="wm-pen" d="{centre(chain)}" pathLength="1" fill="none" stroke="#ffffff" stroke-width="14" stroke-linecap="round"/></mask>',
                f'<path class="wm-swash" d="{ribbon(chain)}" fill="#ffffff" mask="url(#wm-m{i})"/>']
    out += [f'<path id="wm-letters" d="{path}" fill="#ffffff"/>', '</svg>']
    target = os.path.join(ROOT, 'assets', 'wordmark-script.svg')
    with open(target, 'w', encoding='utf-8', newline='\n') as f:
        f.write('\n'.join(out) + '\n')
    # dieselbe Grafik eingebettet in Intro der Website und Startbild des Launchers (dort wird sie per CSS „geschrieben“)
    inline = '\n'.join(out[:1] + out[2:])
    for page in ('index.html', os.path.join('launcher', 'ui', 'index.html')):
        file = os.path.join(ROOT, page)
        text = open(file, encoding='utf-8').read()
        a, b = text.index('<!-- wordmark -->') + len('<!-- wordmark -->'), text.index('<!-- /wordmark -->')
        with open(file, 'w', encoding='utf-8', newline='') as f:
            f.write(text[:a] + inline + text[b:])
    print('ok', target, width)


if __name__ == '__main__':
    main()
