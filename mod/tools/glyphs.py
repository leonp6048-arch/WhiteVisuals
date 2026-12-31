"""Alle Zeichen des Mods: Oberfläche (Ui.Icon, assets.py), Module und animierte Island (icons.py).

Eine Handschrift für alle: volle Flächen mit runden Ecken, Einzelheiten als ausgesparte Fugen, Linien 2,2 breit, Raster 24 × 24
mit 2 Einheiten Rand. Nur Weiß mit Alpha, die Farbe kommt zur Laufzeit. Vorschau: python mod/tools/glyphs.py <bild.png>
"""
import math
import sys
from PIL import Image, ImageChops, ImageDraw, ImageFilter
from fontTools.pens.recordingPen import RecordingPen
from fontTools.svgLib.path import parse_path

UNIT, SIZE = 40, 384  # Pixel je Rastereinheit beim Zeichnen, Kantenlänge des fertigen Bildes
W, CUT = 2.2, 1.5  # Linie, Fuge


def flatten(d):
    """SVG-Pfad → Liste von Punktzügen"""
    pen, out = RecordingPen(), []
    parse_path(d, pen)
    for op, args in pen.value:
        if op == "moveTo":
            out.append([args[0]])
        elif op == "lineTo":
            out[-1].append(args[0])
        elif op in ("curveTo", "qCurveTo"):
            pts = [out[-1][-1], *args]
            if op == "qCurveTo":
                a, b, c = pts
                pts = [a, tuple(p + 2 / 3 * (q - p) for p, q in zip(a, b)), tuple(p + 2 / 3 * (q - p) for p, q in zip(c, b)), c]
            for i in range(1, 25):
                t = i / 24
                k = ((1 - t) ** 3, 3 * t * (1 - t) ** 2, 3 * t * t * (1 - t), t ** 3)
                out[-1].append(tuple(sum(k[n] * pts[n][axis] for n in range(4)) for axis in (0, 1)))
    return out


class Pen:
    """v = 1 zeichnet, v = 0 schneidet aus; at() liefert denselben Stift verschoben und verkleinert"""

    def __init__(self, img=None, x=0, y=0, s=1):
        self.img = img or Image.new("L", (24 * UNIT, 24 * UNIT), 0)
        self.d = ImageDraw.Draw(self.img)
        self.x, self.y, self.s = x, y, s

    def at(self, x, y, s):
        return Pen(self.img, self.x + x * self.s, self.y + y * self.s, self.s * s)

    def px(self, p):
        return (self.x + p[0] * self.s) * UNIT, (self.y + p[1] * self.s) * UNIT

    def o(self, x, y, r, v=1):
        (cx, cy), r = self.px((x, y)), r * self.s * UNIT
        self.d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=255 * v)

    def l(self, *pts, w=W, v=1):
        q, h = [self.px(p) for p in pts], w * self.s * UNIT / 2
        for (ax, ay), (bx, by) in zip(q, q[1:]):
            n = math.hypot(bx - ax, by - ay) or 1
            nx, ny = -(by - ay) / n * h, (bx - ax) / n * h
            self.d.polygon([(ax + nx, ay + ny), (bx + nx, by + ny), (bx - nx, by - ny), (ax - nx, ay - ny)], fill=255 * v)
        for cx, cy in q:
            self.d.ellipse([cx - h, cy - h, cx + h, cy + h], fill=255 * v)

    def ring(self, x, y, r, w=W, v=1):
        self.arc(x, y, r, 0, 360, w, v)

    def arc(self, x, y, r, a0, a1, w=W, v=1):
        """Winkel in Grad, 0 = rechts, im Uhrzeigersinn"""
        n = max(6, int(abs(a1 - a0) / 3))
        self.l(*[(x + r * math.cos(math.radians(a0 + (a1 - a0) * i / n)), y + r * math.sin(math.radians(a0 + (a1 - a0) * i / n))) for i in range(n + 1)], w=w, v=v)

    def b(self, x, y, w, h, r=1.6, v=1):
        x0, y0 = self.px((x, y))
        x1, y1 = self.px((x + w, y + h))
        self.d.rounded_rectangle([x0, y0, x1, y1], r * self.s * UNIT, fill=255 * v)

    def g(self, *pts, r=1.0, v=1):
        """Vieleck; r rundet die Ecken, indem es die Form um r wachsen lässt"""
        self.d.polygon([self.px(p) for p in pts], fill=255 * v)
        if r:
            self.l(*pts, pts[0], w=2 * r, v=v)

    def p(self, d, r=0.0, v=1):
        for pts in flatten(d):
            self.g(*pts, r=r, v=v)

    def pl(self, d, w=W, v=1):
        for pts in flatten(d):
            self.l(*pts, w=w, v=v)

    def done(self):
        return self.img.resize((SIZE, SIZE), Image.LANCZOS)


def polar(x, y, r, a):
    return x + r * math.cos(math.radians(a)), y + r * math.sin(math.radians(a))


def rays(p, x, y, r0, r1, n, start=0, w=W):
    for i in range(n):
        p.l(polar(x, y, r0, start + 360 * i / n), polar(x, y, r1, start + 360 * i / n), w=w)


def badge(p, draw, s=0.46):
    """Kleines Zeichen unten rechts, mit Fuge zum großen"""
    p.o(17.4, 17.4, 7.2, 0)
    draw(p.at(17.4 - 12 * s, 17.4 - 12 * s, s))


# ---------- Bausteine ----------

def person(p):
    p.o(12, 7, 4.7)
    p.p("M4 20.2 C4 16 7.4 13.9 12 13.9 C16.6 13.9 20 16 20 20.2 Z", r=1)


def spark(p):
    p.p("M12 1.5 C12.9 8.2 15.8 11.1 22.5 12 C15.8 12.9 12.9 15.8 12 22.5 C11.1 15.8 8.2 12.9 1.5 12 C8.2 11.1 11.1 8.2 12 1.5 Z", r=0.35)


def sparks(p):
    spark(p.at(-0.6, 3.2, 0.82))
    spark(p.at(13.6, 0.6, 0.38))


def heart(p):
    p.p("M12 20.2 C4 14.6 2.8 11 2.8 8.5 C2.8 5.6 5 3.8 7.3 3.8 C9.4 3.8 11.1 5 12 6.7 C12.9 5 14.6 3.8 16.7 3.8 C19 3.8 21.2 5.6 21.2 8.5 C21.2 11 20 14.6 12 20.2 Z", r=0.8)


def star(p):
    p.g(*[polar(12, 12.8, 9.6 if i % 2 == 0 else 4.7, -90 + 36 * i) for i in range(10)], r=0.9)


def clock(p):
    p.o(12, 12, 10)
    p.l((12, 6.4), (12, 12.3), (15.8, 14.4), w=1.9, v=0)


def pin(p):
    p.p("M12 21.6 C7 16.2 4.6 13 4.6 9.4 C4.6 5.2 7.9 2 12 2 C16.1 2 19.4 5.2 19.4 9.4 C19.4 13 17 16.2 12 21.6 Z", r=0.4)
    p.o(12, 9.4, 2.9, 0)


def eye(p):
    p.p("M2.2 12 C4.8 7.4 8.2 5.2 12 5.2 C15.8 5.2 19.2 7.4 21.8 12 C19.2 16.6 15.8 18.8 12 18.8 C8.2 18.8 4.8 16.6 2.2 12 Z", r=0.6)
    p.o(12, 12, 4.3, 0)
    p.o(12, 12, 2.4)


def hexagon(r, y=12):
    return [polar(12, y, r, -90 + 60 * i) for i in range(6)]


def cube(p):
    p.g(*hexagon(9.4), r=1.1)
    p.l((3.4, 7.2), (12, 12.1), (20.6, 7.2), v=0, w=CUT)
    p.l((12, 12.1), (12, 23), v=0, w=CUT)


def sword(p):
    p.p("M21.2 2.8 L20.4 7.6 L10 18 L6 14 L16.4 3.6 Z", r=0.6)
    p.l((8.6, 15.4), (17.6, 6.4), w=1.1, v=0)
    p.l((3.8, 12.8), (11.2, 20.2), w=2.6)
    p.l((6.4, 17.6), (3.2, 20.8), w=2.8)


def drop(p):
    p.p("M12 2.4 C16 7.4 19 10.8 19 14.6 C19 18.6 15.9 21.4 12 21.4 C8.1 21.4 5 18.6 5 14.6 C5 10.8 8 7.4 12 2.4 Z", r=0.5)
    p.arc(12, 14.4, 4.1, 95, 175, w=1.5, v=0)


def flame(p):
    p.p("M12.6 2 C13.2 6 19.4 8.6 19.4 14.6 C19.4 19 16.1 21.9 12 21.9 C7.9 21.9 4.6 19 4.6 14.8 C4.6 11.8 6.2 9.6 7.6 8.2 C7.8 9.8 8.5 10.8 9.6 11.2 C9.2 7.6 10.4 4.2 12.6 2 Z", r=0.4)
    p.p("M12.2 13.4 C12.6 15 14.8 15.8 14.8 18 C14.8 19.6 13.6 20.6 12 20.6 C10.4 20.6 9.2 19.6 9.2 18 C9.2 16.2 11.4 15.4 12.2 13.4 Z", v=0)


def flask(p):
    p.b(8.4, 1.8, 7.2, 2.8, 1.2)
    p.p("M9.8 5 L14.2 5 L14.2 9 C17.8 10 20 12.6 20 15.6 C20 19.4 16.6 21.6 12 21.6 C7.4 21.6 4 19.4 4 15.6 C4 12.6 6.2 10 9.8 9 Z", r=0.4)
    p.pl("M6.4 14.4 C8.4 12.8 10.2 13.2 12 14.4 C13.8 15.6 15.6 16 17.6 14.4", w=1.5, v=0)


def chest(p):
    p.p("M2.6 10 L2.6 8.6 C2.6 5.8 4.4 4 7.2 4 L16.8 4 C19.6 4 21.4 5.8 21.4 8.6 L21.4 10 Z", r=0.6)
    p.b(2, 12, 20, 8.6, 1.8)
    p.b(9.2, 8.6, 5.6, 6.8, 1.6, 0)
    p.b(10.6, 9.8, 2.8, 4.2, 0.9)


def chat(p):
    p.b(2, 3, 20, 14.4, 4.2)
    p.g((7, 16), (7, 20.8), (12, 16), r=0.8)


def bell(p):
    p.p("M12 3 C15.8 3 18.2 5.8 18.2 9.4 C18.2 13.2 19 14.6 20.6 16.2 L3.4 16.2 C5 14.6 5.8 13.2 5.8 9.4 C5.8 5.8 8.2 3 12 3 Z", r=0.9)
    p.o(12, 19.6, 2.5)
    p.b(3, 17.4, 18, 1.4, 0, 0)


def cloud(p):
    p.o(7.2, 14, 5.2)
    p.o(13, 10.4, 6.4)
    p.o(17.8, 14.6, 4.6)
    p.b(6, 12, 13, 7.2, 1)


def skull(p):
    p.p("M12 2.4 C17.4 2.4 21 6 21 10.8 C21 14 19.4 16 17.4 17.2 L17.4 20.2 C17.4 21 16.8 21.6 16 21.6 L8 21.6 C7.2 21.6 6.6 21 6.6 20.2 L6.6 17.2 C4.6 16 3 14 3 10.8 C3 6 6.6 2.4 12 2.4 Z", r=0.3)
    p.o(8.4, 11.4, 2.3, 0)
    p.o(15.6, 11.4, 2.3, 0)
    p.l((10.2, 18.6), (10.2, 23), w=1.2, v=0)
    p.l((13.8, 18.6), (13.8, 23), w=1.2, v=0)


def totem(p):
    p.b(7, 2.2, 10, 8.4, 2.4)
    p.b(8, 12, 8, 9.8, 2)
    p.l((3.2, 12.6), (6, 13.6), w=2.6)
    p.l((20.8, 12.6), (18, 13.6), w=2.6)
    p.o(9.9, 6.2, 1.1, 0)
    p.o(14.1, 6.2, 1.1, 0)
    p.l((10.8, 16.6), (13.2, 16.6), w=1.4, v=0)


def wing(p):
    p.p("M2.4 5 C9 4.6 15.4 4.2 21.6 3.2 C21.4 6.2 20.2 7.8 18.4 8.8 C18.6 11.4 17 13 15 13.6 C14.8 16 13 17.4 10.8 17.6 C9.8 19.4 7.8 20.4 5.4 20.4 C3.2 15.6 2.4 10.4 2.4 5 Z", r=0.5)
    p.l((8.6, 8.8), (17.6, 8.6), w=1.2, v=0)
    p.l((8.4, 13), (14.4, 13.4), w=1.2, v=0)


def elytra(p):
    for m in (1, -1):
        x = lambda v: 12 + m * v
        p.g((x(1.8), 3.6), (x(4.4), 4.2), (x(8.6), 11.4), (x(8), 17.6), (x(4.4), 20.4), (x(1.8), 18.6), r=1)
        p.l((x(2.4), 9), (x(7.2), 14.6), w=1.2, v=0)


def leaf(p):
    p.p("M20.8 3.2 C21.6 13 17.6 19.4 10.8 19.4 C6.6 19.4 4 16.6 4 13 C4 6.8 10.4 3.6 20.8 3.2 Z", r=0.5)
    p.l((3, 21), (14.4, 9.6), w=1.5, v=0)
    p.l((3, 21), (6.4, 17.6), w=2)


def snow(p):
    for a in (30, 90, 150):
        p.l(polar(12, 12, 9.6, a), polar(12, 12, -9.6, a), w=2)
        for k in (-1, 1):
            for turn in (-48, 48):
                b = polar(12, 12, 5.4 * k, a)
                p.l(b, polar(*b, 3.4 * k, a + turn), w=1.7)


def shield(p):
    p.p("M12 2.4 L20 5.2 L20 11.4 C20 16.4 16.8 19.8 12 21.6 C7.2 19.8 4 16.4 4 11.4 L4 5.2 Z", r=0.9)


def crown(p):
    p.g((3.2, 7.4), (7.8, 11), (12, 4.6), (16.2, 11), (20.8, 7.4), (19.4, 15.6), (4.6, 15.6), r=0.9)
    p.b(4, 18, 16, 2.8, 1.2)


def gear(p):
    for i in range(8):
        p.l((12, 12), polar(12, 12, 8.7, 45 * i), w=4.2)
    p.o(12, 12, 7.9)
    p.o(12, 12, 3.4, 0)


def saturn(p):
    p.o(12, 12, 6.2)
    ring = [(12 + 10.8 * math.cos(t) * .94 + 3.3 * math.sin(t) * .34, 12 - 10.8 * math.cos(t) * .34 + 3.3 * math.sin(t) * .94) for t in [math.tau * i / 90 for i in range(91)]]
    p.l(*ring[3:43], w=4, v=0)
    p.l(*ring[:46], w=1.9)
    p.l(*ring[45:52], w=1.9)
    p.l(*ring[84:], w=1.9)


def hand(p):
    for x, top in ((6.9, 6.2), (10.5, 3.4), (14.1, 4), (17.7, 6.8)):
        p.l((x, top), (x, 14), w=2.7)
    p.p("M5.6 11 L19 11 L19 15.4 C19 19.4 16.4 21.8 12.6 21.8 C9.4 21.8 7.6 20.4 6.2 18 L5.6 16 Z", r=0.1)
    p.l((3.4, 13.4), (7.4, 18.4), w=2.8)


def camera(p):
    p.p("M8 3.8 L16 3.8 L17.6 6.8 L20 6.8 C21.2 6.8 22 7.6 22 8.8 L22 18 C22 19.2 21.2 20 20 20 L4 20 C2.8 20 2 19.2 2 18 L2 8.8 C2 7.6 2.8 6.8 4 6.8 L6.4 6.8 Z", r=0.2)
    p.o(12, 13.2, 4.6, 0)
    p.o(12, 13.2, 2.8)


def film(p):
    p.b(2, 5, 13.4, 14, 3)
    p.g((18, 11), (21, 8.4), (21, 15.6), (18, 13), r=1)


def lock(p):
    p.pl("M7.4 11 L7.4 7.6 C7.4 4.8 9.4 3 12 3 C14.6 3 16.6 4.8 16.6 7.6 L16.6 11", w=2.4)
    p.b(4, 10.2, 16, 11.4, 2.8)
    p.l((12, 14.4), (12, 17.2), w=2, v=0)


def keyboard(p):
    p.b(1.6, 5, 20.8, 14, 3)
    for x in (6, 10, 14, 18):
        p.o(x, 9.6, 1, 0)
    p.l((7.6, 14.6), (16.4, 14.6), w=1.7, v=0)


def note(p):
    p.pl("M8.4 17.4 L8.4 5.8 L19.4 3.4 L19.4 15.2", w=2.3)
    p.l((8.4, 7), (19.4, 4.6), w=3.6)
    p.o(5.9, 17.9, 3.4)
    p.o(16.9, 15.7, 3.4)


def arrow_v(p, x, up, w=W):
    """Senkrechter Pfeil über die ganze Höhe"""
    a, b, k = (3.4, 20.6, 1) if up else (20.6, 3.4, -1)
    p.l((x, a), (x, b), w=w)
    p.l((x - 3.6, a + 3.8 * k), (x, a), (x + 3.6, a + 3.8 * k), w=w)


def swap(p):
    p.l((3, 7.6), (20, 7.6), w=2.4)
    p.l((15.8, 3.2), (20.4, 7.6), (15.8, 12), w=2.4)
    p.g((1, 10.8), (23, 10.8), (23, 13.2), (1, 13.2), r=0, v=0)
    p.l((21, 16.4), (4, 16.4), w=2.4)
    p.l((8.2, 14.2), (3.6, 16.4), (8.2, 20.8), w=2.4)


def turn(p):
    """Offener Kreis mit Pfeilspitze"""
    p.arc(12, 12, 8.6, -30, 270, w=2.4)
    p.g((12, 0.9), (12, 6.3), (16.4, 3.6), r=0.7)


def slash(p):
    p.l((4.6, 1.8), (22.2, 19.4), w=1.9, v=0)
    p.l((2.8, 3), (21, 21.2), w=2.2)


def globe(p):
    p.o(12, 12, 10)
    p.l((1, 12), (23, 12), w=1.4, v=0)
    p.pl("M12 1.6 C8 5 6.8 8.4 6.8 12 C6.8 15.6 8 19 12 22.4", w=1.4, v=0)
    p.pl("M12 1.6 C16 5 17.2 8.4 17.2 12 C17.2 15.6 16 19 12 22.4", w=1.4, v=0)


def bolt(p):
    p.g((13.4, 2.6), (4.8, 13), (11, 13.4), (10.2, 21.4), (19.2, 10.4), (12.8, 10.2), r=0.8)


def wave(p, ys=(6.4, 12, 17.6), w=2.3, x0=2.6, x1=21.4, amp=1.7, waves=1.5):
    for y in ys:
        p.l(*[(x0 + (x1 - x0) * i / 48, y - amp * math.sin(i / 48 * waves * math.tau)) for i in range(49)], w=w)


def mouse(p):
    p.b(5.2, 2, 13.6, 20, 6.8)
    p.l((12, 1), (12, 10), w=1.4, v=0)
    p.l((4, 10), (20, 10), w=1.4, v=0)


def tnt(p):
    p.b(3, 3, 18, 18, 2.6)
    p.b(2, 8.4, 20, 1.4, 0, 0)
    p.b(2, 14.2, 20, 1.4, 0, 0)


def monitor(p):
    p.b(2, 3, 20, 14, 3)
    p.l((8, 20.4), (16, 20.4))


def calendar(p):
    p.b(3, 4, 18, 17.4, 3.4)
    p.b(2, 8.8, 20, 1.5, 0, 0)
    for x in (8, 16):
        p.l((x, 3), (x, 6), w=4.2, v=0)
        p.l((x, 2.6), (x, 5.4), w=2)


def hourglass(p):
    p.l((5.6, 3), (18.4, 3), w=2.4)
    p.l((5.6, 21), (18.4, 21), w=2.4)
    p.p("M7.4 5.6 L16.6 5.6 C16.6 9 14.6 10.4 12.9 12 C14.6 13.6 16.6 15 16.6 18.4 L7.4 18.4 C7.4 15 9.4 13.6 11.1 12 C9.4 10.4 7.4 9 7.4 5.6 Z", r=0.4)


def nametag(p):
    p.b(2, 5, 20, 10.4, 3)
    p.g((10, 16), (14, 16), (12, 18.6), r=0.8)


def moon(p):
    p.o(11, 13, 9)
    p.o(15.4, 9, 7.6, 0)


def steps(p):
    for x, y in ((7.4, 14.6), (16.6, 6.6)):
        p.p(f"M{x} {y - 5} C{x + 3.2} {y - 5} {x + 3.6} {y - 1} {x + 2.4} {y + 2} L{x - 2.4} {y + 2} C{x - 3.6} {y - 1} {x - 3.2} {y - 5} {x} {y - 5} Z", r=0.3)
        p.b(x - 2.5, y + 3.8, 5, 3.2, 1.5)


def rocket(p):
    p.p("M12 1.8 C16 4.6 17.4 8.4 17.4 12 L17.4 16.4 L6.6 16.4 L6.6 12 C6.6 8.4 8 4.6 12 1.8 Z", r=0.4)
    p.o(12, 9.4, 2.2, 0)
    p.g((4.6, 13), (4.6, 18.4), (2.6, 18.4), (2.6, 15.6), r=0.6)
    p.g((19.4, 13), (19.4, 18.4), (21.4, 18.4), (21.4, 15.6), r=0.6)
    p.l((9.6, 19), (9.6, 20.4), w=1.9)
    p.l((14.4, 19), (14.4, 20.4), w=1.9)
    p.l((12, 19), (12, 21.8), w=1.9)


def bracket(p, x0=3, y0=3, x1=21, y1=21, n=4.4, w=W):
    for x, k in ((x0, 1), (x1, -1)):
        for y, m in ((y0, 1), (y1, -1)):
            p.pl(f"M{x + k * n} {y} L{x + k * 1.6} {y} Q{x} {y} {x} {y + m * 1.6} L{x} {y + m * n}", w=w)


def burst(p, r0=5.4, r1=9.6, n=8):
    p.g(*[polar(12, 12, r1 if i % 2 == 0 else r0, 180 / n * i - 90) for i in range(2 * n)], r=0.8)


def crystal(p):
    p.g((12, 2.8), (18.6, 9), (12, 21.2), (5.4, 9), r=0.9)
    p.l((3, 9.4), (21, 9.4), w=1.4, v=0)
    p.l((12, 9.4), (12, 23), w=1.2, v=0)


def chevrons(p, *ys, w=2.6):
    for y in ys:
        p.l((5.6, y + 5.6), (12, y), (18.4, y + 5.6), w=w)


def gauge(p, a=-45):
    p.arc(12, 13.4, 8.8, 150, 390, w=2.6)
    p.l((12, 13.4), polar(12, 13.4, 5.6, a), w=2.4)
    p.o(12, 13.4, 2.1)


def figure(p):
    p.o(12, 4.6, 3)
    p.p("M8.6 9 L15.4 9 C16.6 9 17.4 9.8 17.4 11 L17.4 15 C17.4 16.4 15.4 16.4 15.4 15 L15.4 20.6 C15.4 22.4 12.7 22.4 12.7 20.6 L12.7 16.6 L11.3 16.6 L11.3 20.6 C11.3 22.4 8.6 22.4 8.6 20.6 L8.6 15 C8.6 16.4 6.6 16.4 6.6 15 L6.6 11 C6.6 9.8 7.4 9 8.6 9 Z")


def fade(p, *rows, w=W):
    for x0, x1, y in rows:
        p.l((x0, y), (x1, y), w=w)


def grid(p, x, y, cols, rows, cell, gap, v=1, r=1.1):
    for i in range(cols * rows):
        p.b(x + i % cols * (cell + gap), y + i // cols * (cell + gap), cell, cell, r, v)


def plus(p, x, y, n, w=W, v=1):
    p.l((x - n, y), (x + n, y), w=w, v=v)
    p.l((x, y - n), (x, y + n), w=w, v=v)


def small(draw, x, y, s, cut=1.0):
    """Zeichen verkleinert an eine Stelle setzen, vorher mit Fuge freischneiden (cut = Radius) – für zusammengesetzte Zeichen"""
    def on(p):
        if cut:
            p.o(x, y, cut, 0)
        draw(p.at(x - 12 * s, y - 12 * s, s))
    return on


def many(*draws):
    """Mehrere Bausteine übereinander"""
    return lambda p: [draw(p) for draw in draws] and None


def cutout(draw, x, y, s):
    """Baustein als Loch: erst einzeln zeichnen, dann abziehen"""
    def on(p):
        hole = Pen()
        draw(hole.at(p.x + (x - 12 * s) * p.s, p.y + (y - 12 * s) * p.s, p.s * s))
        p.img.paste(0, (0, 0), hole.img)
    return on


# ---------- Linien-Icons der Seitenleiste ----------

L = 1.8  # Strich


def frame(p, x, y, w, h, r=2.6):
    """Rahmen: volle Fläche, innen ausgeschnitten (immer zuerst zeichnen)"""
    p.b(x, y, w, h, r)
    p.b(x + L, y + L, w - 2 * L, h - 2 * L, max(0.2, r - L), 0)


def loop(p, *pts, w=L):
    p.l(*pts, pts[0], w=w)


def moon(p):
    p.pl("M20.6 14.4 A8.9 8.9 0 1 1 9.6 3.4 A7 7 0 0 0 20.6 14.4", w=2)


def calendar_line(p):
    frame(p, 3, 4.6, 18, 16.6, 3)
    p.l((4, 10), (20, 10), w=L)
    for x in (8, 16):
        p.l((x, 2.8), (x, 6.4), w=L)
    p.b(13, 13.4, 4, 4, 0.8)


def line_all(p):
    frame(p, 3, 3, 7.6, 9.6, 1.6), frame(p, 13.4, 3, 7.6, 5.8, 1.6), frame(p, 3, 15.2, 7.6, 5.8, 1.6), frame(p, 13.4, 11.4, 7.6, 9.6, 1.6)


def line_effects(p):
    p.l((3.6, 20.4), (15.6, 8.4), w=3.6)
    p.l((4.6, 19.4), (10.8, 13.2), w=0.9, v=0)
    for x, y, r in ((18.6, 5.4, 2.4), (8, 5.6, 2.1), (19.4, 15.6, 2.1)):
        p.l((x - r, y), (x + r, y), w=L), p.l((x, y - r), (x, y + r), w=L)


def line_world(p):
    p.ring(12, 12, 8.8, w=L)
    p.l((3.4, 12), (20.6, 12), w=L)
    p.pl("M12 3.2 C7.2 8 7.2 16 12 20.8 C16.8 16 16.8 8 12 3.2", w=L)


def line_player(p):
    p.ring(12, 7.6, 4, w=L)
    p.pl("M4.4 20.6 C4.4 16.4 7.6 14.6 12 14.6 C16.4 14.6 19.6 16.4 19.6 20.6", w=L)


def line_utility(p):
    loop(p, (12, 3.4), (16, 10), (8, 10))
    frame(p, 3, 13.6, 7.6, 7.6, 1.4)
    p.ring(17.2, 17.4, 3.1, w=L)


def line_configs(p):
    for y, x in ((6, 15.4), (12, 8.4), (18, 14)):
        p.l((3.4, y), (20.6, y), w=L)
        p.o(x, y, 3.2), p.o(x, y, 1.5, 0)


def line_group(p):
    p.ring(9, 8, 3.6, w=L)
    p.pl("M2.6 20 C2.6 16 5.2 14.4 9 14.4 C12.8 14.4 15.4 16 15.4 20", w=L)
    p.pl("M15.6 4.6 C17.6 5 18.8 6.3 18.8 8 C18.8 9.7 17.6 11 15.6 11.4", w=L)
    p.pl("M18 14.8 C20.2 15.4 21.4 17.2 21.4 20", w=L)


def line_keyboard(p):
    frame(p, 2, 5.4, 20, 13.2, 3)
    for x in (6.6, 10.2, 13.8, 17.4):
        p.o(x, 9.9, 1.05)
    p.l((8.4, 14.4), (15.6, 14.4), w=1.7)


def line_picture(p):
    frame(p, 2.8, 4, 18.4, 16, 3)
    p.o(8.4, 9.2, 1.7)
    p.l((4.4, 17.6), (9.4, 13.4), (12, 15.4), (16, 11.2), (19.8, 14.8), w=L)


def line_screen(p):
    frame(p, 2.8, 3.8, 18.4, 13, 2.8)
    p.l((8, 20.6), (16, 20.6), w=L), p.l((12, 17), (12, 20.4), w=L)
    p.l((6.8, 8), (11, 8), w=L), p.l((6.8, 12), (14.6, 12), w=L)


# ---------- Oberfläche (Reihenfolge steht in assets.py, „logo“ kommt von dort) ----------

UI = {
    "person": person,
    "fps": lambda p: p.l((2.2, 12.6), (6.6, 12.6), (9.8, 4.6), (14.2, 19.6), (17.2, 12.6), (21.8, 12.6), w=2.5),
    "cloud": cloud,
    "clock": clock,
    "pin": pin,
    "signal": lambda p: [p.b(2.6 + 5 * i, 21 - 5 - 4.4 * i, 3.8, 5 + 4.4 * i, 1.4) for i in range(4)],
    "gauge": gauge,
    "globe": globe,
    "sliders": lambda p: [(p.l((3, y), (21, y)), p.o(x, y, 4.4, 0), p.o(x, y, 2.9)) for y, x in ((5.4, 15.6), (12, 8), (18.6, 14))],
    "gear": gear,
    "power": lambda p: (p.arc(12, 13, 8.2, -52, 232, w=2.5), p.l((12, 2.8), (12, 11.4), w=2.5)),
    "search": lambda p: (p.ring(10.4, 10.4, 7, w=2.5), p.l((15.8, 15.8), (20.8, 20.8), w=2.9)),
    "dots": lambda p: [p.o(x, 12, 2.3) for x in (4.6, 12, 19.4)],
    "heart": heart,
    "layout": lambda p: (p.b(2.8, 2.8, 8.2, 11, 2), p.b(13, 2.8, 8.2, 6, 2), p.b(2.8, 15.8, 8.2, 5.4, 2), p.b(13, 10.8, 8.2, 10.4, 2)),
    "spark": sparks,
    "sun": lambda p: (p.o(12, 12, 4.9), rays(p, 12, 12, 8.1, 9.8, 8)),
    "hand": hand,
    "shield": shield,
    "pencil": lambda p: (p.p("M4.2 15.4 L14 5.6 L18.4 10 L8.6 19.8 L3.4 20.6 Z", r=0.8), p.g((16.8, 3.6), (17.8, 2.8), (21.2, 6.2), (20.4, 7.2), r=0.7)),
    "export": lambda p: (p.l((12, 3), (12, 14.4), w=2.4), p.l((7, 7.6), (12, 3), (17, 7.6), w=2.4), p.pl("M3.6 14 L3.6 18 Q3.6 20.6 6.2 20.6 L17.8 20.6 Q20.4 20.6 20.4 18 L20.4 14", w=2.4)),
    "close": lambda p: (p.l((5.6, 5.6), (18.4, 18.4), w=2.6), p.l((18.4, 5.6), (5.6, 18.4), w=2.6)),
    "question": lambda p: (p.o(12, 12, 10), p.pl("M8.9 9.4 C9 7.4 10.3 6.4 12.1 6.4 C14 6.4 15.2 7.6 15.2 9.1 C15.2 11.4 12.1 11.4 12.1 13.8", w=2, v=0), p.o(12.1, 17.2, 1.35, 0)),
    "eye": eye,
    "star": star,
    "cube": cube,
    "wing": wing,
    "crown": crown,
    "sword": sword,
    "drop": drop,
    "wave": wave,
    "bolt": bolt,
    "target": lambda p: (p.ring(12, 12, 8.8, w=2.4), p.o(12, 12, 4.2)),
    "chest": chest,
    "mic": lambda p: (p.b(8, 1.8, 8, 12.8, 4), p.arc(12, 10.8, 7.2, 10, 170, w=2.2), p.l((12, 18), (12, 21.4), w=2.4)),
    "chat": lambda p: (chat(p), [p.o(x, 10.2, 1.35, 0) for x in (7.4, 12, 16.6)]),
    "paw": lambda p: (p.p("M12 11.4 C15 11.4 18.2 15.2 18.2 18 C18.2 20 16.8 21 15 21 C13.8 21 13 20.6 12 20.6 C11 20.6 10.2 21 9 21 C7.2 21 5.8 20 5.8 18 C5.8 15.2 9 11.4 12 11.4 Z", r=0.2), [p.o(x, y, 2.4) for x, y in ((4.4, 10.8), (9, 5.6), (15, 5.6), (19.6, 10.8))]),
    "palette": lambda p: (p.p("M12 2.4 C17.6 2.4 21.8 6.2 21.8 11 C21.8 14.4 19.4 16 17 16 L14.8 16 C13.4 16 12.8 17.4 13.6 18.6 C14.4 20 13.6 21.6 12 21.6 C6.4 21.6 2.2 17.4 2.2 12 C2.2 6.6 6.6 2.4 12 2.4 Z", r=0.2), [p.o(x, y, 1.6, 0) for x, y in ((6.8, 12.6), (8.6, 7.6), (13.8, 6.2), (17.8, 10))]),
    "steps": steps,
    "fire": flame,
    "note": note,
    "camera": camera,
    "key": lambda p: (p.o(7.4, 12, 5.4), p.l((11, 12), (21, 12), w=2.8), p.l((20.6, 12), (20.6, 16), w=2.6), p.l((16, 12), (16, 15.2), w=2.6), p.o(6.8, 12, 1.9, 0)),
    "play": lambda p: p.g((7.4, 4.6), (19.4, 12), (7.4, 19.4), r=1.7),
    "chevron": lambda p: p.l((5.8, 9), (12, 15.2), (18.2, 9), w=2.7),
    "keyboard": keyboard,
    "saturn": saturn,
    "blossom": lambda p: ([p.o(*polar(12, 12, 5.8, -90 + 72 * i), 4) for i in range(5)], p.o(12, 12, 4, 1), p.o(12, 12, 3.4, 0), p.o(12, 12, 1.9)),
    "leaf": leaf,
    "snow": snow,
    "aurora": lambda p: [p.l((x, a), (x, b), w=2.7) for x, a, b in ((3.6, 9.4, 17.4), (7.8, 4.8, 14.6), (12, 7.2, 19.4), (16.2, 3.4, 13.8), (20.4, 8, 17))],
    "lock": lock,
    "moon": moon,
    "calendar": calendar_line,
    "lineall": line_all,
    "linestar": lambda p: loop(p, *[polar(12, 12.8, 9.6 if i % 2 == 0 else 4.4, -90 + 36 * i) for i in range(10)]),
    "linebolt": lambda p: loop(p, (13.2, 2.8), (4.8, 13.6), (11.2, 13.6), (10.4, 21.2), (19.2, 10.2), (12.6, 10.2)),
    "linescreen": line_screen,
    "lineeffects": line_effects,
    "lineworld": line_world,
    "lineplayer": line_player,
    "lineshirt": lambda p: p.pl("M8.4 3.8 C9.4 6.6 14.6 6.6 15.6 3.8 L21.2 7 L18.9 11.8 L16.9 10.9 L16.9 20.4 L7.1 20.4 L7.1 10.9 L5.1 11.8 L2.8 7 L8.4 3.8", w=L),
    "lineutility": line_utility,
    "lineconfigs": line_configs,
    "linedrop": lambda p: p.pl("M12 3 C15.6 7.4 18.8 10.8 18.8 14.6 C18.8 18.4 15.8 21 12 21 C8.2 21 5.2 18.4 5.2 14.6 C5.2 10.8 8.4 7.4 12 3", w=L),
    "linegroup": line_group,
    "linekeyboard": line_keyboard,
    "linepicture": line_picture,
    "check": lambda p: p.l((4.2, 12.8), (9.6, 18.2), (20, 6.4), w=2.9),
    "group": lambda p: (small(person, 5.6, 13.4, 0.58, 0)(p), small(person, 18.4, 13.4, 0.58, 0)(p), p.at(12, 10.6, 1.05).o(0, -4.2, 4.4, 0),
                        p.p("M5.6 21.4 C5.6 15.6 8.4 13.4 12 13.4 C15.6 13.4 18.4 15.6 18.4 21.4 Z", r=0.9, v=0), small(person, 12, 12, 0.82, 0)(p)),
}


# ---------- Module ----------

def crossed(p):
    """Zwei gekreuzte Schwerter, das vordere mit Fuge"""
    from PIL import ImageChops, ImageOps
    back = Pen()
    sword(back)
    back = ImageOps.mirror(back.img)
    gap = Pen()
    gap.l((3, 21), (21, 3), w=7)
    back.paste(0, (0, 0), gap.img)
    sword(p)
    p.img.paste(ImageChops.lighter(p.img, back), (0, 0))


def with_badge(base, sub, s=0.46):
    return lambda p: (base(p), badge(p, sub, s)) and None


plus_sign = lambda p: plus(p, 12, 12, 8, w=5)

MODULES = {
    "island": lambda p: (p.b(1.6, 6.8, 20.8, 10.4, 5.2), p.o(7, 12, 2, 0), p.l((11.6, 12), (17.6, 12), w=1.8, v=0)),
    "targethud": lambda p: (p.b(2, 4.6, 20, 14.8, 3.4), p.b(4.8, 7.8, 5.6, 8.4, 1.4, 0), p.l((13.6, 9.6), (18.4, 9.6), w=1.7, v=0), p.l((13.6, 14.2), (17, 14.2), w=1.7, v=0)),
    "mainmenu": many(monitor, cutout(UI["play"], 12, 10, 0.4)),
    "menuwaves": wave,
    "watermark": lambda p: (p.b(2.6, 2.6, 18.8, 18.8, 5), p.pl("M7.8 16.8 L12 7 L16.2 16.8", w=2, v=0), p.l((9.6, 13.6), (14.4, 13.6), w=1.7, v=0)),
    "keystrokes": lambda p: (p.b(8.9, 4.4, 6.2, 6.8), [p.b(1.7 + 7.2 * i, 12.8, 6.2, 6.8) for i in range(3)]),
    "potions": flask,
    "armorwarn": lambda p: (p.g((12, 4), (20.8, 19.4), (3.2, 19.4), r=1.6), p.l((12, 9.4), (12, 13.8), w=2, v=0), p.o(12, 17.4, 1.25, 0)),
    "nametags": lambda p: (nametag(p), p.l((6.4, 10.2), (17.6, 10.2), w=1.9, v=0)),
    "armorhud": lambda p: (p.p("M3 5.4 L8 3.4 C8.6 6 10 7 12 7 C14 7 15.4 6 16 3.4 L21 5.4 L20.4 11 L17.6 11.6 L17.6 19 C15.8 20.4 14 21 12 21 C10 21 8.2 20.4 6.4 19 L6.4 11.6 L3.6 11 Z", r=0.8), p.l((6, 12.6), (18, 12.6), w=1.3, v=0), p.l((12, 13), (12, 23), w=1.3, v=0)),
    "widgets": lambda p: (p.arc(12, 12, 9, 135, 405, w=2.4), p.b(6.6, 9.4, 10.8, 5.2, 2)),
    "hotbar": lambda p: (p.b(8, 6, 8, 12, 2.2), p.b(1.4, 8, 5.2, 8, 1.6), p.b(17.4, 8, 5.2, 8, 1.6), p.b(10, 8.6, 4, 6.8, 1, 0)),
    "invstyle": lambda p: (p.b(2.6, 2.6, 18.8, 18.8, 3.6), p.l((6.6, 7), (13, 7), w=1.7, v=0), grid(p, 5.4, 11, 3, 2, 3.6, 1.2, 0, 0.8)),
    "inventory": lambda p: grid(p, 2.7, 2.7, 3, 3, 5.4, 1.2),
    "cooldowns": hourglass,
    "flighttrails": lambda p: (p.g((21, 3), (11.6, 6.4), (17.6, 12.4), r=1), p.pl("M12.4 11.6 C9 15 7 16.4 3 17", w=2.2), p.pl("M15 14.4 C12.4 17.6 10.6 19.6 8 21", w=2.2), p.pl("M9.4 8.6 C7.4 10.4 5.6 11.2 3 11.6", w=2.2)),
    "enchants": lambda p: (p.p("M5.4 2.6 L19 2.6 L19 21.4 L6.6 21.4 C5 21.4 4.4 20.4 4.4 19.2 L4.4 4 Z", r=0.8), p.pl("M5.4 18 L21 18", w=1.4, v=0), cutout(spark, 12, 9.8, 0.42)(p)),
    "debuginfo": lambda p: (p.o(12, 12, 10), p.o(12, 7.4, 1.4, 0), p.l((12, 11.4), (12, 16.8), w=2.1, v=0)),
    "coords": lambda p: (p.at(12, 9.4, 0.8).at(-12, -11.8, 1).p("M12 21.6 C7 16.2 4.6 13 4.6 9.4 C4.6 5.2 7.9 2 12 2 C16.1 2 19.4 5.2 19.4 9.4 C19.4 13 17 16.2 12 21.6 Z", r=0.4), p.o(12, 7.5, 2.4, 0),
                         p.pl("M7 15.8 C4.2 16.4 2.6 17.4 2.6 18.4 C2.6 20.2 6.6 21.4 12 21.4 C17.4 21.4 21.4 20.2 21.4 18.4 C21.4 17.4 19.8 16.4 17 15.8", w=1.9)),
    "notifications": bell,
    "hotkeys": keyboard,
    "playtime": lambda p: (p.o(12, 13.6, 8.6), p.l((9.6, 2.4), (14.4, 2.4), w=2.2), p.l((19, 5.4), (20.2, 6.6), w=2.2), p.l((12, 9), (12, 13.6), w=1.9, v=0)),
    "itemcounter": lambda p: (p.g((12, 2.8), (21, 7.6), (12, 12.4), (3, 7.6), r=0.8), p.l((3, 12.4), (12, 17.2), (21, 12.4), w=2), p.l((3, 16.4), (12, 21.2), (21, 16.4), w=2)),
    "statusbars": lambda p: [p.b(2.4, y, w, 4.6, 2.3) for y, w in ((3.4, 19.2), (9.7, 14), (16, 9))],
    "hitcounter": crossed,
    "effectnotify": lambda p: (bell(p), p.o(17.8, 6, 5, 0), p.o(17.8, 6, 3.4)),
    "lowhp": lambda p: (heart(p), p.l((12.6, 4), (9.8, 9.4), (13.8, 12), (11.2, 21.6), w=1.6, v=0)),
    "chestview": chest,
    "cps": mouse,
    "streak": flame,
    "totems": totem,
    "speed": lambda p: [p.g((x, 6), (x + 7, 12), (x, 18), r=1.3) for x in (4, 13)],
    "compass": lambda p: (p.o(12, 12, 10), p.g((16.6, 7.4), (13.4, 13.4), (7.4, 16.6), (10.6, 10.6), r=0.3, v=0), p.o(12, 12, 1.2)),
    "scoreboard": lambda p: (p.b(3.4, 2.4, 17.2, 19.2, 3.4), [(p.l((7.2, y), (12.8, y), w=1.7, v=0), p.o(16.6, y, 1.1, 0)) for y in (7.4, 12, 16.6)]),
    "bossbar": lambda p: (crown(p.at(4.2, 0.4, 0.65)), p.b(1.8, 16.4, 20.4, 5, 2.5)),
    "paperdoll": figure,
    "hitmarker": lambda p: rays(p, 12, 12, 5, 11.4, 4, 45, w=2.5),
    "crosshair": lambda p: (p.ring(12, 12, 6.6, w=2.2), rays(p, 12, 12, 5.6, 9.8, 4, w=2.2), p.o(12, 12, 1.5)),
    "targetfx": lambda p: (bracket(p), p.o(12, 12, 4.6)),
    "particles": lambda p: [p.o(x, y, r) for x, y, r in ((7, 8, 4.2), (17.4, 5.6, 2.6), (15.6, 14.4, 5), (5.6, 18, 2.6), (12, 20.8, 1.4), (21, 10.6, 1.3))],
    "jump": lambda p: (p.l((12, 14.2), (12, 3), w=2.5), p.l((7.4, 7.4), (12, 2.8), (16.6, 7.4), w=2.5), p.pl("M7.4 15 C4.2 15.6 2.6 16.6 2.6 17.8 C2.6 19.8 6.6 21.2 12 21.2 C17.4 21.2 21.4 19.8 21.4 17.8 C21.4 16.6 19.8 15.6 16.6 15", w=2)),
    "stardust": lambda p: (spark(p.at(0, 0.4, 0.66)), spark(p.at(13, 9.4, 0.42)), spark(p.at(4.4, 15.4, 0.32)), p.o(18.6, 4.6, 1.4)),
    "trails": steps,
    "hat": lambda p: (p.p("M12 4 C15.4 9 18.4 12 21.4 15.4 C18.8 17.2 15.4 18 12 18 C8.6 18 5.2 17.2 2.6 15.4 C5.6 12 8.6 9 12 4 Z", r=0.8), p.pl("M4.6 14.4 C9.4 16.4 14.6 16.4 19.4 14.4", w=1.2, v=0)),
    "wardenflash": lambda p: (p.o(12, 12, 3.2), [p.arc(12, 12, r, a - 38, a + 38, w=2.2) for r in (6.4, 10) for a in (0, 180)]),
    "hitcolor": lambda p: (p.ring(12, 12, 8.8, w=2.4), p.p("M12 3 C6.6 3 3 7 3 12 C3 17 6.6 21 12 21 Z")),
    "tnttimer": with_badge(tnt, clock, 0.5),
    "killfx": skull,
    "worldparticles": snow,
    "cubefield": lambda p: [cube(p.at(x, y, 0.5)) for x, y in ((6, 0.4), (0, 11), (12, 11))],
    "fireflies": lambda p: [(p.o(x, y, r), p.ring(x, y, r + 2.8, w=1.2)) for x, y, r in ((8, 9, 2.8), (17.6, 17, 1.8))] + [p.o(18, 5, 1.6), p.o(5.6, 19.6, 1.3)],
    "bowcharge": lambda p: (p.arc(5.6, 12, 9.2, -72, 72, w=2.6), p.l((8.4, 3.4), (3.4, 12), (8.4, 20.6), w=1.3), p.l((3.4, 12), (21, 12), w=2), p.l((17.8, 8.8), (21.2, 12), (17.8, 15.2), w=2)),
    "hitwave": lambda p: (p.o(12, 12, 3.4), p.ring(12, 12, 6.8, w=1.9), p.ring(12, 12, 10.2, w=1.5)),
    "tntwave": lambda p: (tnt(p.at(6, 6, 0.5)), [p.arc(12, 12, 9.6, a - 30, a + 30, w=2.1) for a in (0, 90, 180, 270)]),
    "hiteffect": lambda p: (burst(p), p.o(12, 12, 2.6, 0)),
    "deathmark": lambda p: (p.p("M5.6 19 L5.6 10 C5.6 5.6 8.4 3 12 3 C15.6 3 18.4 5.6 18.4 10 L18.4 19 Z", r=0.6), p.l((12, 7), (12, 14.6), w=1.8, v=0), p.l((9.4, 9.6), (14.6, 9.6), w=1.8, v=0), p.l((3, 20.6), (21, 20.6), w=2.2)),
    "playerglow": with_badge(person, spark, 0.5),
    "friendglow": with_badge(person, heart, 0.5),
    "fireaura": lambda p: (flame(p.at(3.6, 2.4, 0.7)), p.arc(12, 12, 10.2, 120, 240, w=1.8), p.arc(12, 12, 10.2, -60, 60, w=1.8)),
    "crystalaura": crystal,
    "potionfx": with_badge(flask, spark, 0.5),
    "itemswap": swap,
    "cape": lambda p: (p.p("M7 6.6 L17 6.6 L19.4 19.8 C17 21.4 14.6 21.6 12 21.6 C9.4 21.6 7 21.4 4.6 19.8 Z", r=0.8), p.l((7, 3.2), (17, 3.2), w=2.4), p.l((12, 10.6), (12, 17.6), w=1.4, v=0)),
    "elytraskin": elytra,
    "picture": lambda p: (p.b(2, 3.4, 20, 17.2, 3.6), p.o(7.6, 8.8, 2, 0), p.g((4.6, 17.6), (9.4, 12.8), (12, 15.2), (16, 10.6), (19.4, 14.6), (19.4, 17.6), r=0.3, v=0)),
    "wings": lambda p: (wing(p.at(12.1, 5, 0.53)), wing_left(p)),
    "headwear": lambda p: (p.p("M6.6 3.4 L17.4 3.4 L16.8 16 L7.2 16 Z", r=0.9), p.l((3, 18.6), (21, 18.6), w=3), p.l((5, 12.8), (19, 12.8), w=1.5, v=0)),
    "backpack": lambda p: (p.pl("M8.6 6 C8.6 3.6 9.8 2.8 12 2.8 C14.2 2.8 15.4 3.6 15.4 6", w=2), p.p("M12 4.8 C16.8 4.8 19 7.8 19 11.6 L19 19 C19 20.4 18.2 21.2 16.8 21.2 L7.2 21.2 C5.8 21.2 5 20.4 5 19 L5 11.6 C5 7.8 7.2 4.8 12 4.8 Z", r=0.3), p.b(7.8, 13.4, 8.4, 5.4, 1.2, 0), p.b(9, 14.8, 6, 2.8, 0.6), p.l((9.4, 9.6), (14.6, 9.6), w=1.5, v=0)),
    "mood": lambda p: (p.o(12, 12, 10), p.o(8.6, 9.6, 1.5, 0), p.o(15.4, 9.6, 1.5, 0), p.arc(12, 12, 5, 25, 155, w=1.8, v=0)),
    "helditem": lambda p: (p.l((3.8, 20.2), (13, 11), w=3), spark(p.at(9.4, 0.4, 0.6)), p.o(6.4, 6.4, 1.4), p.o(18.4, 18.4, 1.4)),
    "mobcosmetics": UI["paw"],
    "aura": lambda p: (small(person, 12, 12.4, 0.62, 0)(p), [spark(p.at(x, y, 0.26)) for x, y in ((0.6, 2), (17, 2), (0.2, 12.6), (17.6, 12.6))]),
    "armorfx": many(shield, cutout(spark, 12, 11.6, 0.5)),
    "critfx": spark,
    "breadcrumbs": lambda p: (small(pin, 16.6, 8.4, 0.62, 0)(p), [p.o(x, y, r) for x, y, r in ((13, 18.4, 1.7), (8.4, 20, 1.5), (4.4, 17.4, 1.4), (4, 12.6, 1.2))]),
    "itemphysics": lambda p: (p.g((9.4, 3.6), (18.2, 6.8), (15, 15.6), (6.2, 12.4), r=1.4), p.l((2.8, 20.4), (21.2, 20.4), w=2.3)),
    "chunkanim": lambda p: (cube(p.at(4.4, 8, 0.64)), p.l((12, 1.6), (12, 6), w=2.2), p.l((9.2, 3.8), (12, 6.4), (14.8, 3.8), w=2.2)),
    "chunkborders": lambda p: (bracket(p), grid(p, 7.2, 7.2, 2, 2, 4.2, 1.2)),
    "hitboxes": lambda p: (bracket(p), small(person, 12, 12, 0.5, 0)(p)),
    "hitrange": lambda p: (small(person, 12, 9, 0.62, 0)(p), p.pl("M7 14.6 C4.2 15.2 2.6 16.3 2.6 17.6 C2.6 19.7 6.6 21.2 12 21.2 C17.4 21.2 21.4 19.7 21.4 17.6 C21.4 16.3 19.8 15.2 17 14.6", w=2)),
    "totempop": lambda p: (totem(p.at(5.4, 5.4, 0.55)), rays(p, 12, 12, 9.2, 10.6, 8, 22.5, w=2)),
    "playerstyle": lambda p: p.p("M8.2 3.6 C9 5.6 10.2 6.4 12 6.4 C13.8 6.4 15 5.6 15.8 3.6 L21.4 6.8 L19.4 11.4 L17 10.6 L17 20 L7 20 L7 10.6 L4.6 11.4 L2.6 6.8 Z", r=0.9),
    "damagenumbers": lambda p: (heart(p), p.l((8.4, 10.8), (15.6, 10.8), w=2.2, v=0)),
    "healthhearts": lambda p: [heart(p.at(x, y, 0.5)) for x, y in ((0, 9.4), (12, 9.4), (6, 1.4))],
    "healthbar": lambda p: (heart(p.at(5.4, 0.6, 0.55)), p.b(1.8, 15.4, 20.4, 5.6, 2.8), p.b(12.6, 16.9, 8.1, 2.6, 1.3, 0)),
    "blockfx": with_badge(cube, spark, 0.5),
    "blockoutline": lambda p: (p.l(*hexagon(9.4), hexagon(9.4)[0], w=2), p.l((4, 7.4), (12, 12), (20, 7.4), w=1.8), p.l((12, 12), (12, 21), w=1.8)),
    "blockoverlay": cube,
    "sky": lambda p: (moon(p), spark(p.at(13, 2.2, 0.4))),
    "fog": lambda p: fade(p, (7, 19, 5), (3, 16, 9.7), (6, 21, 14.3), (4, 14, 19), w=2.5),
    "colorgrade": lambda p: [(p.o(x, y, 6.9, 0), p.o(x, y, 5.6)) for x, y in ((12, 7.6), (7.4, 15.4), (16.6, 15.4))],
    "fogglow": lambda p: (p.p("M5.4 11.6 C5.4 7.6 8.2 4.8 12 4.8 C15.8 4.8 18.6 7.6 18.6 11.6 Z", r=0.4), fade(p, (3, 21, 15.4), (6, 18, 19.8), w=2.3)),
    "fogblur": lambda p: (p.o(8.4, 12, 6.2), fade(p, (17.4, 21.4, 7.4), (18, 19.6, 12), (17.4, 21.4, 16.6), w=2.2)),
    "atmosphere": lambda p: (p.p("M6.2 16.2 C6.2 12.8 8.8 10.4 12 10.4 C15.2 10.4 17.8 12.8 17.8 16.2 Z", r=0.3), p.l((2.6, 19.8), (21.4, 19.8), w=2.3), [p.l(polar(12, 16, 8.8, a), polar(12, 16, 10.6, a), w=2.1) for a in (-160, -125, -90, -55, -20)]),
    "wetworld": lambda p: (drop(p.at(4.4, 0.4, 0.64)), p.pl("M5 16.6 C3.4 17 2.6 17.7 2.6 18.4 C2.6 20 6.6 21.4 12 21.4 C17.4 21.4 21.4 20 21.4 18.4 C21.4 17.7 20.6 17 19 16.6", w=1.9)),
    "butterflies": lambda p: (p.l((12, 7), (12, 17.6), w=2), [p.p(f"M{12 + m * 1.9} 11 C{12 + m * 3} 5.6 {12 + m * 7} 3.6 {12 + m * 9.4} 4.6 C{12 + m * 10.4} 8.6 {12 + m * 8} 12 {12 + m * 1.9} 12.4 Z", r=0.4) for m in (1, -1)], [p.p(f"M{12 + m * 1.9} 14.4 C{12 + m * 5} 14 {12 + m * 7.4} 15.4 {12 + m * 7.2} 18.4 C{12 + m * 4.6} 20.6 {12 + m * 2.4} 18.4 {12 + m * 1.9} 14.4 Z", r=0.4) for m in (1, -1)]),
    "birds": lambda p: [p.at(x, y, s).p("M1 9 C5 5.6 9 6.4 12 11 C15 6.4 19 5.6 23 9 C18 9.4 15 12 12 17 C9 12 6 9.4 1 9 Z", r=0.5) for x, y, s in ((0.6, 6.2, 0.66), (12.6, 0, 0.44))],
    "nosky": many(cloud, slash),
    "bright": lambda p: (p.p("M12 2.2 C16.2 2.2 19 5 19 8.8 C19 11.4 17.6 13 16.4 14.2 C15.6 15 15.4 15.6 15.4 16.4 L8.6 16.4 C8.6 15.6 8.4 15 7.6 14.2 C6.4 13 5 11.4 5 8.8 C5 5 7.8 2.2 12 2.2 Z", r=0.3), p.l((9.4, 18.9), (14.6, 18.9), w=1.8), p.l((10.8, 21.8), (13.2, 21.8), w=1.6)),
    "aspect": lambda p: (p.b(1.8, 4.6, 20.4, 14.8, 3.2), p.l((6, 12), (18, 12), w=1.8, v=0), p.l((8.4, 9.4), (5.8, 12), (8.4, 14.6), w=1.8, v=0), p.l((15.6, 9.4), (18.2, 12), (15.6, 14.6), w=1.8, v=0)),
    "motionblur": lambda p: (p.o(15.4, 12, 6.4), fade(p, (3.4, 8, 6.4), (2.4, 5.8, 12), (3.4, 8, 17.6), w=2.3)),
    "rendertweaks": with_badge(eye, gear, 0.52),
    "weather": lambda p: (cloud(p.at(1.6, -2, 0.87)), [p.l((x, 17.4), (x - 1.5, 21), w=2.1) for x in (8, 12.8, 17.6)]),
    "nooverlay": many(lambda p: p.b(3, 3, 18, 18, 4), slash),
    "timechanger": lambda p: (p.ring(12, 12, 5.6, w=2), p.p("M12 6 C8.4 6 6 8.6 6 12 C6 15.4 8.4 18 12 18 Z"), rays(p, 12, 12, 9.2, 10.6, 8, w=1.9)),
    "fogdistance": lambda p: (fade(p, (3, 14, 5.4), (3, 9.4, 12), (3, 14, 18.6), w=2.4), p.l((13.6, 12), (21, 12), w=2.3), p.l((17.6, 8.4), (21.2, 12), (17.6, 15.6), w=2.3)),
    "heathaze": lambda p: [p.l(*[(x + 1.6 * math.sin(i / 30 * 1.5 * math.tau), 3.4 + 17.2 * i / 30) for i in range(31)], w=2.4) for x in (5.4, 12, 18.6)],
    "blockanim": lambda p: (cube(p.at(4.6, 5.4, 0.66)), p.arc(12, 13.4, 10, 205, 250, w=2), p.arc(12, 13.4, 10, 290, 335, w=2)),
    "vanillaplus": with_badge(cube, plus_sign, 0.42),
    "betterminecraft": with_badge(cube, star, 0.52),
    "bloom": lambda p: (p.o(12, 12, 4.6), [p.o(*polar(12, 12, 8.6, 45 * i), 1.7 if i % 2 == 0 else 1.1) for i in range(8)]),
    "shader": lambda p: (p.g((12, 5), (18.4, 17.4), (5.6, 17.4), r=1.3), p.l((1.8, 12.6), (8, 9.8), w=1.8), p.l((17.4, 9.6), (22, 7.6), w=1.7), p.l((18.6, 12.4), (22.4, 12), w=1.7)),
    "handaura": with_badge(hand, spark, 0.5),
    "camera": film,
    "animations": lambda p: (p.b(8.4, 4, 13.6, 16, 3), p.l((5, 6.4), (5, 17.6), w=2), p.l((1.9, 8.8), (1.9, 15.2), w=1.7), cutout(UI["play"], 15.4, 12, 0.4)(p)),
    "deathcam": with_badge(film, skull, 0.52),
    "viewmodel": hand,
    "swing": lambda p: (sword(p.at(5.4, 4.2, 0.78)), p.arc(16, 18, 14, 185, 262, w=2)),
    "miniitems": lambda p: (p.b(12.6, 12.6, 8.8, 8.8, 2.2), p.l((3.4, 3.4), (9, 9), w=2.3), p.l((9.6, 4.2), (9.6, 9.6), (4.2, 9.6), w=2.3)),
    "lowfire": with_badge(flame, lambda p: p.l((4, 8.6), (12, 16.6), (20, 8.6), w=5), 0.42),
    "nohurtcam": many(camera, slash),
    "equipsmooth": lambda p: (p.pl("M4.4 18.6 C13 18.6 11 5.4 19.6 5.4", w=2.4), p.o(4.4, 18.6, 2.5), p.o(19.6, 5.4, 2.5)),
    "selfnametag": lambda p: (p.b(3.4, 2, 17.2, 6, 2.4), small(person, 12, 16, 0.6, 0)(p), p.l((8, 5), (16, 5), w=1.4, v=0)),
    "holdmyitems": lambda p: (p.b(2.4, 3.2, 19.2, 5.4, 1.6), p.p("M3.8 10 L20.2 10 L20.2 18.6 C20.2 20 19.4 20.8 18 20.8 L6 20.8 C4.6 20.8 3.8 20 3.8 18.6 Z", r=0.2), p.l((9.8, 13.4), (14.2, 13.4), w=1.8, v=0)),
    "nea": lambda p: (p.o(14.8, 4.2, 2.6), p.pl("M7 9.4 L11.4 7.8 L14 12.2 L18.4 12.8", w=2.4), p.pl("M11.6 8.6 L9.8 14.6 L14.2 17 L13.4 21.4", w=2.8), p.pl("M9.6 15 L8 18.2 L3.6 18.8", w=2.4)),
    "swords": sword,
    "totemskin": with_badge(totem, UI["palette"], 0.52),
    "outline": lambda p: (cube(p.at(5.2, 5.2, 0.567)), [p.arc(12, 12, 10, a - 14, a + 14, w=2) for a in range(0, 360, 60)]),
    "zoom": lambda p: (p.o(10.2, 10.2, 8.2), p.l((16, 16), (20.8, 20.8), w=3), plus(p, 10.2, 10.2, 3.4, w=1.9, v=0)),
    "freelook": lambda p: (small(eye, 12, 12, 0.62, 0)(p), p.arc(12, 12, 9.8, 205, 325, w=2), p.arc(12, 12, 9.8, 25, 145, w=2)),
    "shulker": lambda p: (p.p("M4.4 3 L19.6 3 C20.8 3 21.4 3.8 21.4 5 L21.4 10.6 L17.4 10.6 L17.4 12.6 L6.6 12.6 L6.6 10.6 L2.6 10.6 L2.6 5 C2.6 3.8 3.2 3 4.4 3 Z", r=0.3), p.p("M2.6 12.6 L4.8 12.6 L4.8 14.6 L19.2 14.6 L19.2 12.6 L21.4 12.6 L21.4 19 C21.4 20.2 20.8 21 19.6 21 L4.4 21 C3.2 21 2.6 20.2 2.6 19 Z", r=0.3)),
    "itemscroller": lambda p: (mouse(p.at(-1, 2.2, 0.82)), p.l((17.8, 7.8), (20.2, 5.2), (22.6, 7.8), w=1.9), p.l((17.8, 16.2), (20.2, 18.8), (22.6, 16.2), w=1.9)),
    "fastxp": lambda p: (p.o(14, 12, 8), fade(p, (2, 4.4, 7.4), (1.6, 3.4, 12), (2, 4.4, 16.6), w=2), cutout(bolt, 14, 12, 0.5)(p)),
    "fthelper": with_badge(clock, star, 0.54),
    "events": with_badge(clock, star, 0.54),
    "funtime": lambda p: (p.b(8, 8, 8, 8, 1.6), p.arc(12, 12, 9.8, 20, 70, w=2), p.arc(12, 12, 9.8, 110, 160, w=2), p.arc(12, 12, 9.8, 200, 250, w=2), p.arc(12, 12, 9.8, 290, 340, w=2)),
    "holyworld": lambda p: (p.p("M12 6.4 L17.6 12 L12 17.6 L6.4 12 Z", r=0.8), p.arc(12, 12, 9.8, 20, 70, w=2), p.arc(12, 12, 9.8, 110, 160, w=2), p.arc(12, 12, 9.8, 200, 250, w=2), p.arc(12, 12, 9.8, 290, 340, w=2)),
    "rwhelper": lambda p: (p.p("M2.8 10.4 C3.4 5.6 7 2.8 12 2.8 C17 2.8 20.6 5.6 21.2 10.4 Z", r=0.6), p.b(8.2, 16, 7.6, 5.8, 1.5), p.l((4, 11.4), (9, 16.4), w=1.4), p.l((20, 11.4), (15, 16.4), w=1.4), p.pl("M8.8 11.4 C9 7 10.4 4 12 2", w=1.2, v=0), p.pl("M15.2 11.4 C15 7 13.6 4 12 2", w=1.2, v=0)),
    "trajectories": lambda p: ([p.o(x, y, 1.4) for x, y in ((3.4, 16.6), (5.6, 11.6), (9.4, 7.8), (14, 6.8), (17.8, 9.4))], p.ring(18.6, 17.4, 3.6, w=1.9), p.o(18.6, 17.4, 1.2)),
    "waypoints": pin,
    "chathelper": lambda p: (chat(p), p.pl("M9.6 8.4 C9.7 6.9 10.6 6.2 12 6.2 C13.4 6.2 14.3 7 14.3 8.1 C14.3 9.8 12 9.8 12 11.4", w=1.6, v=0), p.o(12, 14, 1.1, 0)),
    "eathelper": lambda p: (p.p("M12 7.6 C13.4 6.4 15 6 16.4 6.2 C19 6.6 20.4 9 20.4 12 C20.4 16.6 17.6 21.4 14.8 21.4 C13.6 21.4 13 20.8 12 20.8 C11 20.8 10.4 21.4 9.2 21.4 C6.4 21.4 3.6 16.6 3.6 12 C3.6 9 5 6.6 7.6 6.2 C9 6 10.6 6.4 12 7.6 Z", r=0.2), p.p("M12.6 5.4 C12.6 3 14.4 1.6 16.8 1.6 C16.8 4 15 5.4 12.6 5.4 Z", r=0.2), p.arc(9, 12.6, 3, 160, 260, w=1.4, v=0)),
    "itemcolor": with_badge(cube, UI["palette"], 0.52),
    "auctionhelper": with_badge(chest, star, 0.54),
    "friends": with_badge(person, plus_sign, 0.42),
    "chattweaks": lambda p: (chat(p), p.l((6.8, 8), (17.2, 8), w=1.7, v=0), p.l((6.8, 12.4), (13, 12.4), w=1.7, v=0)),
    "cmdbinds": with_badge(chat, keyboard, 0.56),
    "nameprotect": with_badge(person, lock, 0.52),
    "usetracker": lambda p: (p.arc(12.6, 12, 8.6, -150, 140, w=2.3), p.g((1.4, 8.6), (7.4, 8.6), (4.6, 13), r=0.6), p.l((12.6, 7.6), (12.6, 12.4), (15.8, 14), w=2)),
    "lockslot": lock,
    "scoreboardhp": lambda p: (p.b(3, 3, 18, 18, 4), cutout(heart, 12, 12, 0.54)(p)),
    "optimizations": rocket,
    "sounds": lambda p: (p.p("M3 9 L6.6 9 L11.8 4.4 L11.8 19.6 L6.6 15 L3 15 Z", r=0.9), p.arc(11.6, 12, 5.2, -42, 42, w=2.1), p.arc(11.6, 12, 9.2, -44, 44, w=2.1)),
    "customfont": lambda p: (p.pl("M2.8 19 L8.4 5 L14 19", w=2.6), p.l((4.8, 14.4), (12, 14.4), w=2.3), p.ring(18.4, 15.8, 2.9, w=2.2), p.l((21.4, 12.4), (21.4, 19.2), w=2.2)),
    "cursor": lambda p: p.p("M5 3 L19.6 10.6 L13.4 12.8 L10.6 19.4 Z", r=1.3),
    "fastswap": lambda p: (bolt(p.at(4.4, 4.4, 0.64)), p.arc(12, 12, 10, 120, 240, w=2), p.arc(12, 12, 10, -60, 60, w=2)),
    "elytraswap": lambda p: (turn(p), elytra(p.at(7, 7.3, 0.42))),
    "swapwheel": lambda p: ([p.arc(12, 12, 8, a + 9, a + 51, w=4.4) for a in range(0, 360, 60)], [p.l(polar(12, 12, 4.6, a), polar(12, 12, 13, a), w=1.5, v=0) for a in range(0, 360, 60)], p.o(12, 12, 3)),
    "offhandswap": lambda p: (turn(p), totem(p.at(7.2, 7.2, 0.4))),
    "safemode": with_badge(shield, lock, 0.5),
    "tapemouse": lambda p: (mouse(p.at(2.4, 4.4, 0.8)), p.arc(12, 8, 7.4, 200, 340, w=2)),
    "autoduel": with_badge(sword, person, 0.5),
    "autorespawn": lambda p: (turn(p), heart(p.at(7.2, 7.6, 0.4))),
    "dummy": lambda p: (p.o(12, 5, 3.4), p.l((3.4, 11), (20.6, 11), w=2.6), p.b(8, 9.6, 8, 8, 2), p.l((12, 17), (12, 21), w=2.4), p.l((7.6, 21.2), (16.4, 21.2), w=2.2)),
    "group": UI["group"],
    "online": globe,
    "silkwater": lambda p: (drop(p.at(6.6, 0.2, 0.45)), wave(p, (15.2, 20), w=2.3, amp=1.4)),
    "auroraday": UI["aurora"],
    "screenfx": many(monitor, cutout(spark, 12, 10, 0.42)),
    "lookat": lambda p: (bracket(p), small(eye, 12, 12, 0.6, 0)(p)),
    "date": lambda p: (calendar(p), grid(p, 6.8, 12.6, 3, 1, 2.4, 1.6, 0, 0.6), p.b(6.8, 16.4, 2.4, 2.4, 0.6, 0)),
    "countdown": with_badge(calendar, hourglass, 0.52),
    "jumps": lambda p: (chevrons(p, 3.6, 9.8), p.l((5, 20.6), (19, 20.6), w=2.2)),
    "fpsgraph": lambda p: (p.pl("M3 3 L3 18.4 Q3 21 5.6 21 L21 21", w=2.1), [p.b(x, 17.6 - h, 3.4, h, 1.2) for x, h in ((6.4, 5.4), (11.2, 11), (16, 8))]),
    "speeddial": gauge,
    "macehelper": lambda p: (p.b(11, 2.4, 10.6, 9, 2.2), p.l((13, 11), (4, 20), w=2.8), p.l((14.4, 6.9), (18.2, 6.9), w=1.6, v=0), p.arc(16.6, 17.4, 4.4, -90, 180, w=2)),
    "discord": lambda p: (p.p("M7 5.6 L17 5.6 C20 5.6 21.6 8.4 22 13 C22.4 17 21.6 18.8 19.8 18.8 C17.8 18.8 17.2 15.4 14.8 15.4 L9.2 15.4 C6.8 15.4 6.2 18.8 4.2 18.8 C2.4 18.8 1.6 17 2 13 C2.4 8.4 4 5.6 7 5.6 Z", r=0.2), plus(p, 8, 10.4, 1.9, w=1.5, v=0), p.o(15, 11.4, 1.2, 0), p.o(17.6, 9.2, 1.2, 0)),
}


def wing_left(p):
    """Spiegelbild des rechten Flügels"""
    part = Pen()
    wing(part.at(12.1, 5, 0.53))
    from PIL import ImageChops, ImageOps
    p.img.paste(ImageChops.lighter(p.img, ImageOps.mirror(part.img)), (0, 0))


# ---------- Island: Schleife aus f = 0 … 1, eigene Handschrift mit Linien und halb durchsichtigen Flächen, Raster 256 ----------

GLAS = 80  # Deckkraft der Füllungen


class Glass:
    def __init__(self):
        self.img = Image.new("L", (256, 256), 0)
        self.d = ImageDraw.Draw(self.img)

    def line(self, *pts, w=20):
        self.d.line(list(pts), fill=255, width=w, joint="curve")
        for x, y in (pts[0], pts[-1]):
            self.dot(x, y, w / 2)

    def circle(self, x, y, r, glass=False):
        if glass:
            self.dot(x, y, r, GLAS)
        self.d.ellipse([x - r, y - r, x + r, y + r], outline=255, width=20)

    def dot(self, x, y, r, a=255):
        self.d.ellipse([x - r, y - r, x + r, y + r], fill=a)

    def arc(self, x, y, r, a0, a1):
        self.d.arc([x - r, y - r, x + r, y + r], a0, a1, fill=255, width=20)


def island(name, f):
    """f = 0…1 durch die Schleife; Bewegungen sind klein, damit es neben Text ruhig bleibt"""
    p = Glass()
    t = 2 * math.pi * f
    if name == "person":  # Kopf nickt kaum merklich, Körper als Glas
        bob = 5 * math.sin(t)
        p.circle(128, 78 + bob, 40, glass=True)
        p.d.chord([52, 130, 204, 290], 180, 360, fill=GLAS, outline=255, width=20)
    elif name == "fps":  # vier Balken wie ein Pegel, wippen versetzt
        for i in range(4):
            h = 60 + 90 * (0.5 + 0.5 * math.sin(t + i * 1.3))
            x = 44 + i * 48
            p.d.rounded_rectangle([x, 212 - h, x + 28, 212], 14, fill=GLAS * 2 if i % 2 else 255)
    elif name == "cloud":  # Wolke mit einem Punkt, der nach oben und unten pendelt (Ping)
        # eine Silhouette aus drei Formen, Umriss als Rand der Fläche (keine Linien innen)
        shape = Image.new("L", (256, 256), 0)
        sd = ImageDraw.Draw(shape)
        sd.ellipse([40, 80, 140, 180], fill=255)
        sd.ellipse([96, 44, 212, 160], fill=255)
        sd.rounded_rectangle([30, 124, 226, 186], 31, fill=255)
        inner = shape.filter(ImageFilter.MinFilter(21))
        p.img.paste(GLAS, (0, 0), inner)
        p.img.paste(255, (0, 0), ImageChops.subtract(shape, inner))
        y = 214 + 14 * math.sin(t)
        p.dot(98, y, 12)
        p.dot(158, 228 - 14 * math.sin(t), 12, 160)
    elif name == "clock":  # Minutenzeiger läuft einmal herum, Stundenzeiger ein Stück
        a, b = t - math.pi / 2, t / 12 - math.pi / 3
        p.circle(128, 128, 100, glass=True)
        p.line((128, 128), (128 + math.cos(a) * 72, 128 + math.sin(a) * 72), w=16)
        p.line((128, 128), (128 + math.cos(b) * 46, 128 + math.sin(b) * 46))
        p.dot(128, 128, 14)
    elif name == "pin":  # Nadel hüpft leicht, der Ring am Boden atmet
        hop = 10 * abs(math.sin(t))
        p.d.chord([64, 24 - hop, 192, 152 - hop], 150, 390, fill=GLAS, outline=255, width=20)
        p.line((74, 116 - hop), (128, 200 - hop), (182, 116 - hop))
        p.dot(128, 86 - hop, 20)
        r = 46 + 10 * (1 - abs(math.sin(t)))
        p.d.ellipse([128 - r, 222 - r * 0.25, 128 + r, 222 + r * 0.25], outline=255, width=12)
    elif name == "signal":  # vier Balken füllen sich nacheinander (TPS)
        lit = int(f * 5) % 5
        for i in range(4):
            h = 50 + i * 46
            x = 40 + i * 50
            p.d.rounded_rectangle([x, 220 - h, x + 32, 220], 10, fill=255 if i < lit or lit == 0 else GLAS, outline=255, width=8)
    elif name == "gauge":  # Nadel schwingt weich hin und her (BPS)
        p.arc(128, 160, 100, 180, 360)
        for k in range(5):
            a = math.pi + k * math.pi / 4
            p.line((128 + math.cos(a) * 80, 160 + math.sin(a) * 80), (128 + math.cos(a) * 96, 160 + math.sin(a) * 96), w=10)
        a = math.pi + math.pi * (0.5 + 0.35 * math.sin(t))
        p.d.pieslice([28, 60, 228, 260], 180, math.degrees(a), fill=GLAS)
        p.line((128, 160), (128 + math.cos(a) * 82, 160 + math.sin(a) * 82))
        p.dot(128, 160, 18)
    return p.img


def ui(name):
    p = Pen()
    UI[name](p)
    return p.done()


def module(name):
    p = Pen()
    MODULES[name](p)
    return p.done()


if __name__ == "__main__":
    cells = [ui(n) for n in UI] + [island(n, 0.3) for n in ("person", "fps", "cloud", "clock", "pin", "signal", "gauge")] + [module(n) for n in MODULES]
    sheet = Image.new("L", (16 * 88, (len(cells) + 15) // 16 * 88), 0)
    for i, cell in enumerate(cells):
        x, y = i % 16 * 88, i // 16 * 88
        sheet.paste(cell.resize((56, 56), Image.LANCZOS), (x + 4, y + 8))
        sheet.paste(cell.resize((18, 18), Image.LANCZOS), (x + 64, y + 46))
    sheet.save(sys.argv[1])
