"""Schulter-Haustiere als glatte, facettierte Mehrteil-Modelle (statt Würfeln): Ellipsoide, Kegel, Röhren und dünne Flächen,
je Teil eine Farbe (oder ein Farbverlauf), flach schattiert. Bewegliche Teile (Schwanz, Flügel, Augen zum Blinzeln) sind eigene
Modelle; Cosmetics.java setzt sie am Gelenk an und bewegt sie.

Einheit wie die bisherigen Voxel-Haustiere (halbe Skin-Pixel), y nach oben, +z nach vorn (Blickrichtung), Füße bei y = 0.
Ausgabe: assets/whitevisuals/pets.json  {"pet:fox": {"q": [12 Werte je Viereck …], "c": [Farbe je Viereck …]}, …}
Aufruf aus WhiteVisuals/: python mod/tools/pets.py   (mit --preview <png>: Übersicht aller Tiere zum Prüfen)
"""
import json
import math
import sys
from pathlib import Path

OUT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/whitevisuals/pets.json"


# ---------- Vektoren ----------

def add(a, b): return (a[0] + b[0], a[1] + b[1], a[2] + b[2])
def sub(a, b): return (a[0] - b[0], a[1] - b[1], a[2] - b[2])
def mul(a, k): return (a[0] * k, a[1] * k, a[2] * k)
def dot(a, b): return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
def cross(a, b): return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def norm(a):
    length = math.sqrt(dot(a, a)) or 1
    return mul(a, 1 / length)


def basis(axis):
    """Zwei Senkrechte zu axis"""
    axis = norm(axis)
    helper = (0, 1, 0) if abs(axis[1]) < 0.9 else (1, 0, 0)
    u = norm(cross(axis, helper))
    return u, cross(axis, u)


def mix(c1, c2, k):
    k = max(0.0, min(1.0, k))
    r = round((c1 >> 16 & 255) * (1 - k) + (c2 >> 16 & 255) * k)
    g = round((c1 >> 8 & 255) * (1 - k) + (c2 >> 8 & 255) * k)
    b = round((c1 & 255) * (1 - k) + (c2 & 255) * k)
    return r << 16 | g << 8 | b


class Model:
    def __init__(self):
        self.quads = []  # (4 Ecken, Farbe)

    def quad(self, corners, color, centre):
        """Viereck (oder Dreieck mit doppelter Ecke), Vorderseite nach außen (weg von centre)"""
        a, b, c, d = corners
        n = cross(sub(c, a), sub(d, b))
        if dot(n, n) < 1e-12:
            n = cross(sub(b, a), sub(c, a))
        face = mul(add(add(a, b), add(c, d)), 0.25)
        if centre is not None and dot(n, sub(face, centre)) < 0:
            corners = (d, c, b, a)
        self.quads.append((corners, color(face) if callable(color) else color))

    # ---------- Grundformen ----------

    def ellipsoid(self, centre, radii, color, seg=12, rings=8, power=2.0, tilt=0.0):
        """Ellipsoid (power 2) oder abgerundeter Würfel (power > 2); tilt dreht um x (Bogenmaß, Nase nach unten positiv)"""
        def point(i, j):
            theta = math.pi * j / rings - math.pi / 2  # Breite
            phi = 2 * math.pi * i / seg
            def sp(v, e):
                return math.copysign(abs(v) ** e, v)
            e = 2 / power
            x = sp(math.cos(theta), e) * sp(math.cos(phi), e) * radii[0]
            y = sp(math.sin(theta), e) * radii[1]
            z = sp(math.cos(theta), e) * sp(math.sin(phi), e) * radii[2]
            y, z = y * math.cos(tilt) - z * math.sin(tilt), y * math.sin(tilt) + z * math.cos(tilt)
            return (centre[0] + x, centre[1] + y, centre[2] + z)
        for j in range(rings):
            for i in range(seg):
                a, b, c, d = point(i, j), point(i + 1, j), point(i + 1, j + 1), point(i, j + 1)
                self.quad((a, b, c, d), color, centre)

    def tube(self, start, end, r0, r1, color, seg=10, caps=True):
        """Kegelstumpf von start (Radius r0) nach end (r1)"""
        axis = sub(end, start)
        u, v = basis(axis)
        centre = mul(add(start, end), 0.5)
        ring = lambda p, r, i: add(p, add(mul(u, math.cos(2 * math.pi * i / seg) * r), mul(v, math.sin(2 * math.pi * i / seg) * r)))
        for i in range(seg):
            self.quad((ring(start, r0, i), ring(start, r0, i + 1), ring(end, r1, i + 1), ring(end, r1, i)), color, centre)
        if caps:
            for p, r in ((start, r0), (end, r1)):
                if r < 0.05:
                    continue
                for i in range(seg):
                    a, b = ring(p, r, i), ring(p, r, i + 1)
                    self.quad((p, a, b, b), color, centre)

    def chain(self, points, radii, color, seg=10):
        """Gebogene Röhre durch mehrere Punkte (Schwanz, Hals)"""
        for k in range(len(points) - 1):
            self.tube(points[k], points[k + 1], radii[k], radii[k + 1], color, seg, caps=k in (0, len(points) - 2))

    def sheet(self, outline, color, thick=0.35, plane="xz", at=0.0):
        """Dünne Fläche (Flügel, Flosse) aus einem Umriss in der Ebene; Fächer von der Mitte aus"""
        def to3(p, off):
            if plane == "xz":
                return (p[0], at + off, p[1])
            return (at + off, p[0], p[1])  # Ebene yz
        cx = sum(p[0] for p in outline) / len(outline)
        cy = sum(p[1] for p in outline) / len(outline)
        n = len(outline)
        mid_top, mid_bot = to3((cx, cy), thick / 2), to3((cx, cy), -thick / 2)
        centre, below, above = to3((cx, cy), 0), to3((cx, cy), -100), to3((cx, cy), 100)
        for i in range(n):
            a, b = outline[i], outline[(i + 1) % n]
            # Oberseite zeigt nach +Achse (weg von „unten“), Unterseite umgekehrt, Rand nach außen
            self.quad((mid_top, to3(a, thick / 2), to3(b, thick / 2), to3(b, thick / 2)), color, below)
            self.quad((mid_bot, to3(b, -thick / 2), to3(a, -thick / 2), to3(a, -thick / 2)), color, above)
            self.quad((to3(a, -thick / 2), to3(b, -thick / 2), to3(b, thick / 2), to3(a, thick / 2)), color, centre)

    def mirror(self, build):
        """Teil links und rechts (x und −x)"""
        build(1)
        build(-1)


# ---------- Tiere ----------

PETS = {}


def pet(name):
    def register(fn):
        PETS[name] = fn
        return fn
    return register


def eyes(m, x, y, z, r=0.55, color=0x15110E, shine=True):
    m.mirror(lambda s: m.ellipsoid((s * x, y, z), (r, r * 1.15, r * 0.6), color, 8, 6))
    if shine:
        m.mirror(lambda s: m.ellipsoid((s * x + 0.18 * r, y + 0.3 * r, z + 0.4 * r), (r * 0.28, r * 0.28, r * 0.2), 0xFFFFFF, 6, 4))


@pet("fox")
def fox():
    body, tail, eye = Model(), Model(), Model()
    orange, cream, dark = 0xE0782A, 0xF6E9D8, 0x2B1A10
    fur = lambda p: mix(orange, 0xC85F1C, (4.0 - p[1]) / 4)
    body.ellipsoid((0, 4.6, -0.6), (2.9, 2.5, 4.4), fur)
    body.ellipsoid((0, 4.0, 2.4), (2.1, 2.1, 2.1), cream)                      # Brust
    body.ellipsoid((0, 8.6, 4.6), (2.9, 2.5, 2.6), orange)                     # Kopf
    body.ellipsoid((0, 7.8, 5.6), (2.3, 1.5, 2.0), cream)                      # Wangen
    body.tube((0, 8.0, 6.6), (0, 7.7, 9.8), 1.3, 0.45, cream)                  # Schnauze
    body.ellipsoid((0, 7.9, 9.9), (0.55, 0.45, 0.45), dark, 8, 6)              # Nase
    body.mirror(lambda s: body.tube((s * 1.6, 10.4, 4.3), (s * 2.3, 13.4, 3.9), 1.15, 0.08, orange, 8))
    body.mirror(lambda s: body.tube((s * 1.6, 10.6, 4.55), (s * 2.2, 12.8, 4.25), 0.6, 0.05, dark, 6, False))
    for x in (-1.5, 1.5):
        for z in (-3.0, 2.2):
            body.tube((x, 3.2, z), (x, 0.4, z + 0.2), 0.75, 0.6, dark, 8)
            body.ellipsoid((x, 0.35, z + 0.5), (0.7, 0.35, 0.95), dark, 8, 4)
    eyes(eye, 1.15, 9.2, 6.75)
    tail.ellipsoid((0, 0.6, -3.4), (1.6, 1.6, 3.6), orange, 12, 8, tilt=-0.35)
    tail.ellipsoid((0, 1.7, -6.6), (1.15, 1.15, 1.4), cream, 10, 6)
    return {"": body, "tail": tail, "eyes": eye}


@pet("cat")
def cat():
    body, tail, eye = Model(), Model(), Model()
    grey, light, dark = 0x8E8E98, 0xE9E9EE, 0x3C3C44
    stripes = lambda p: mix(grey, dark, 0.55 if math.sin(p[2] * 1.6) > 0.55 else 0)
    body.ellipsoid((0, 4.2, -0.4), (2.5, 2.3, 4.3), stripes)
    body.ellipsoid((0, 3.6, 2.4), (1.8, 1.9, 1.8), light)
    body.ellipsoid((0, 8.2, 4.2), (2.8, 2.5, 2.5), grey)
    body.ellipsoid((0, 7.4, 6.0), (1.5, 1.05, 1.0), light)                    # Schnauze
    body.ellipsoid((0, 7.9, 6.95), (0.42, 0.3, 0.25), 0xF09AAA, 6, 4)         # Nase
    body.mirror(lambda s: body.tube((s * 1.6, 9.8, 3.9), (s * 2.2, 12.2, 3.6), 1.2, 0.06, grey, 6))
    body.mirror(lambda s: body.tube((s * 1.6, 10.0, 4.15), (s * 2.1, 11.6, 3.95), 0.6, 0.04, 0xF0B0BC, 6, False))
    for x in (-1.4, 1.4):
        for z in (-2.9, 2.2):
            body.tube((x, 3.0, z), (x, 0.4, z), 0.7, 0.55, grey, 8)
            body.ellipsoid((x, 0.35, z + 0.3), (0.65, 0.35, 0.8), light, 8, 4)
    eyes(eye, 1.15, 8.6, 6.35, 0.6, 0x7BD94A)
    eye.mirror(lambda s: eye.ellipsoid((s * 1.15, 8.6, 6.62), (0.17, 0.5, 0.12), 0x101010, 6, 4))
    tail.chain([(0, 0, 0), (0, 0.4, -3.2), (0, 2.6, -5.6), (0, 5.8, -6.2), (0, 7.6, -5.2)], [0.85, 0.8, 0.75, 0.7, 0.55], stripes)
    return {"": body, "tail": tail, "eyes": eye}


@pet("slime")
def slime():
    body, eye = Model(), Model()
    green = lambda p: mix(0x7BE04A, 0x3E9C22, (6 - p[1]) / 7)
    body.ellipsoid((0, 4.2, 0), (4.2, 4.2, 4.2), green, 14, 10, power=3.2)
    body.ellipsoid((0, 4.0, 0), (2.4, 2.4, 2.4), 0x3E9C22, 10, 6)
    body.ellipsoid((0, 2.4, 4.15), (1.1, 0.35, 0.3), 0x1F3A18, 8, 4)           # Mund
    eyes(eye, 1.6, 5.2, 4.1, 0.75, 0x1F3A18)
    return {"": body, "eyes": eye}


@pet("spirit")
def spirit():
    body, tail, eye = Model(), Model(), Model()
    glow = lambda p: mix(0xFFFFFF, 0x7FD8FF, math.sqrt(p[0] ** 2 + (p[1] - 6.5) ** 2 + p[2] ** 2) / 4.2)
    body.ellipsoid((0, 6.5, 0), (3.8, 3.9, 3.6), glow, 16, 12)
    body.mirror(lambda s: body.ellipsoid((s * 3.4, 6.0, -0.4), (0.9, 1.4, 0.8), 0xB8ECFF, 8, 6))  # Ärmchen
    tail.chain([(0, 0, 0), (0, -1.2, -1.8), (0.6, -1.6, -4.2), (1.4, -1.0, -6.0)], [2.6, 2.0, 1.1, 0.15], 0x8FE3FF)
    eyes(eye, 1.3, 7.2, 3.35, 0.6, 0x1C2A44)
    return {"": body, "tail": tail, "eyes": eye}


@pet("bee")
def bee():
    body, wing, eye = Model(), Model(), Model()
    stripes = lambda p: 0x2B1A10 if math.sin(p[2] * 1.3 + 0.6) > 0.35 else 0xFFC93A
    body.ellipsoid((0, 4.8, -0.8), (3.0, 2.9, 4.1), stripes, 16, 10)
    body.ellipsoid((0, 5.6, 3.4), (2.4, 2.3, 1.9), 0x2B1A10)                   # Kopf
    body.tube((0, 4.6, -4.6), (0, 4.4, -6.4), 0.55, 0.02, 0x2B1A10, 8)        # Stachel
    body.mirror(lambda s: body.chain([(s * 0.8, 7.4, 4.0), (s * 1.3, 9.0, 4.8), (s * 1.8, 10.0, 5.6)], [0.18, 0.16, 0.14], 0x2B1A10, 6))
    body.mirror(lambda s: body.ellipsoid((s * 1.8, 10.1, 5.7), (0.4, 0.4, 0.4), 0x2B1A10, 6, 4))
    for z in (-1.6, 0.6, 2.4):
        body.mirror(lambda s: body.tube((s * 1.6, 2.6, z), (s * 2.0, 0.3, z + 0.3), 0.35, 0.25, 0x2B1A10, 6))
    eyes(eye, 1.3, 6.0, 4.9, 0.7, 0x0E0A08)
    wing.sheet([(0, 0), (2.5, 1.8), (6.2, 2.2), (7.4, 0.6), (6.4, -1.4), (3.0, -1.6)], 0xEAF6FF, 0.25)
    return {"": body, "wing": wing, "eyes": eye}


@pet("phantom")
def phantom():
    body, wing, eye = Model(), Model(), Model()
    skin = lambda p: mix(0x4A5CA8, 0x2C3870, (6 - p[1]) / 3)
    body.ellipsoid((0, 5.4, -0.6), (2.2, 1.6, 5.2), skin)
    body.ellipsoid((0, 6.0, 5.6), (2.8, 1.9, 2.4), 0x43559A)                   # Kopf
    body.ellipsoid((0, 4.9, 6.4), (2.5, 0.7, 1.9), 0x2E3A70)                   # Kiefer
    for z in (-3.0, -0.8, 1.4, 3.4):
        body.tube((0, 6.6, z), (0, 7.9, z - 0.6), 0.45, 0.02, 0x6A7CC8, 6)    # Rückenkamm
    body.mirror(lambda s: body.chain([(0, 5.4, -5.4), (s * 0.8, 5.5, -8.4), (s * 2.0, 5.6, -11.6)], [0.9, 0.55, 0.05], 0x34427E, 8))
    eye.mirror(lambda s: eye.ellipsoid((s * 1.6, 6.6, 7.6), (0.75, 0.38, 0.3), 0x9CFF6A, 8, 4))
    wing.sheet([(0, 2.8), (4.5, 3.4), (9.5, 2.0), (14.5, -0.6), (10.0, -1.4), (6.0, -3.2), (2.5, -4.2), (0, -3.6)], lambda p: mix(0x3A4A8C, 0x8A9AE0, p[0] / 15), 0.3)
    wing.tube((0, 0.25, 2.8), (14.5, 0.25, -0.6), 0.32, 0.12, 0xA8B6F0, 6)   # Vorderknochen
    return {"": body, "wing": wing, "eyes": eye}


@pet("owl")
def owl():
    body, wing, eye = Model(), Model(), Model()
    brown = lambda p: mix(0x9B7B55, 0x6E5234, (p[1] - 2) / 9 if math.sin(p[1] * 3) < 0.6 else 0.7)
    body.ellipsoid((0, 5.6, -0.3), (3.1, 3.9, 2.9), brown, 14, 10)
    body.ellipsoid((0, 5.0, 1.6), (2.3, 3.0, 1.6), lambda p: mix(0xEAD8B6, 0xC9AD82, 0.6 if math.sin(p[1] * 4) > 0.7 else 0))
    body.ellipsoid((0, 11.0, 0.2), (3.1, 2.8, 2.8), 0x9B7B55, 14, 10)          # Kopf
    body.mirror(lambda s: body.ellipsoid((s * 1.35, 11.0, 2.35), (1.35, 1.45, 0.6), 0xEAD8B6, 10, 6))  # Gesichtsschleier
    body.tube((0, 10.6, 2.8), (0, 9.6, 3.6), 0.45, 0.05, 0x4A3A22, 6)         # Schnabel
    body.mirror(lambda s: body.tube((s * 2.0, 13.2, 0.0), (s * 2.8, 15.4, -0.4), 0.75, 0.05, 0x6E5234, 6))  # Federohren
    body.mirror(lambda s: [body.tube((s * 1.2 + k * 0.45, 1.8, 1.0), (s * 1.2 + k * 0.55, 0.3, 2.0), 0.22, 0.12, 0xE0B040, 5) for k in (-1, 0, 1)])
    body.tube((0, 3.0, -2.6), (0, 1.6, -4.6), 1.4, 0.3, 0x6E5234, 8)          # Schwanz
    eyes(eye, 1.35, 11.2, 2.85, 0.68, 0xFFC83A, shine=False)
    eye.mirror(lambda s: eye.ellipsoid((s * 1.35, 11.2, 3.2), (0.34, 0.38, 0.12), 0x111111, 6, 4))
    wing.ellipsoid((0.2, -3.2, 0), (0.55, 3.6, 2.2), lambda p: mix(0x7A5A38, 0x5E4428, -p[1] / 6), 10, 8)
    return {"": body, "wing": wing, "eyes": eye}


@pet("bat")
def bat():
    body, wing, eye = Model(), Model(), Model()
    fur = 0x4A3A34
    body.ellipsoid((0, 5.0, 0), (2.0, 2.4, 1.8), fur)
    body.ellipsoid((0, 8.4, 0.3), (2.0, 1.8, 1.8), 0x5A4840)
    body.mirror(lambda s: body.tube((s * 1.2, 9.6, 0.2), (s * 2.2, 12.4, -0.2), 0.85, 0.05, fur, 6))
    body.mirror(lambda s: body.tube((s * 1.25, 9.8, 0.42), (s * 2.1, 11.9, 0.1), 0.45, 0.03, 0xC98A8A, 6, False))
    body.ellipsoid((0, 7.9, 2.0), (0.5, 0.35, 0.3), 0xE89A9A, 6, 4)
    body.mirror(lambda s: body.tube((s * 0.6, 2.8, 0), (s * 0.7, 0.6, 0.2), 0.3, 0.2, 0x2A201C, 5))
    eyes(eye, 0.75, 8.8, 1.9, 0.42, 0xFFFFFF, shine=False)
    eye.mirror(lambda s: eye.ellipsoid((s * 0.75, 8.8, 2.15), (0.22, 0.24, 0.12), 0x111111, 5, 4))
    # Flügel: Knochenfinger und gewellte Haut
    wing.sheet([(0, 1.6), (3.5, 2.2), (7.2, 1.6), (8.6, -0.8), (7.0, -0.2), (5.6, -2.6), (4.2, -0.9), (2.6, -2.4), (1.2, -0.6), (0, -1.6)],
               lambda p: mix(0x3A2E2A, 0x5A4642, p[0] / 9), 0.25)
    wing.tube((0, 0.2, 1.6), (7.2, 0.2, 1.6), 0.25, 0.12, 0x2A201C, 5)
    return {"": body, "wing": wing, "eyes": eye}


@pet("dragon")
def dragon():
    body, wing, tail, eye = Model(), Model(), Model(), Model()
    scale = lambda p: mix(0x8B5CF6, 0x4C2A9A, (6.5 - p[1]) / 4)
    belly = 0xE7C98A
    body.ellipsoid((0, 4.8, -0.8), (2.7, 2.4, 4.0), scale)
    body.ellipsoid((0, 4.0, 0.6), (1.9, 1.7, 3.0), belly)
    body.chain([(0, 5.6, 2.6), (0, 7.6, 4.0), (0, 9.0, 4.6)], [1.6, 1.3, 1.2], scale)   # Hals
    body.ellipsoid((0, 9.6, 5.4), (2.0, 1.7, 2.2), 0x7A4BE0)                   # Kopf
    body.tube((0, 9.2, 6.8), (0, 8.8, 9.4), 1.35, 0.7, 0x7A4BE0)              # Schnauze
    body.mirror(lambda s: body.ellipsoid((s * 0.5, 9.3, 9.45), (0.22, 0.18, 0.12), 0x2A1050, 5, 4))  # Nüstern
    body.mirror(lambda s: body.chain([(s * 1.1, 10.8, 4.6), (s * 1.6, 12.2, 3.4), (s * 1.9, 12.8, 1.8)], [0.5, 0.3, 0.04], 0xF2E6C8, 6))  # Hörner
    for z in (-3.4, -1.6, 0.2, 2.0):
        body.tube((0, 7.0, z), (0, 8.6, z - 0.7), 0.5, 0.02, 0xF2B84A, 6)     # Rückenzacken
    for x in (-1.5, 1.5):
        for z in (-3.0, 1.8):
            body.tube((x, 3.4, z), (x * 1.1, 0.5, z + 0.3), 0.75, 0.5, scale, 8)
            body.ellipsoid((x * 1.1, 0.35, z + 0.7), (0.6, 0.32, 0.8), 0x3A2070, 8, 4)
    eye.mirror(lambda s: eye.ellipsoid((s * 1.35, 10.1, 6.6), (0.42, 0.36, 0.3), 0xFFB52E, 8, 4))
    eye.mirror(lambda s: eye.ellipsoid((s * 1.42, 10.1, 6.82), (0.12, 0.3, 0.1), 0x1A0A00, 5, 4))
    tail.chain([(0, 0, 0), (0, -0.4, -2.8), (0.8, -0.6, -5.4), (2.2, -0.2, -7.4), (3.4, 0.6, -8.4)], [1.5, 1.2, 0.9, 0.55, 0.2], scale)
    tail.sheet([(2.6, -8.0), (4.6, -9.6), (3.2, -7.0), (5.2, -7.6)], 0xF2B84A, 0.25)
    wing.sheet([(0, 1.8), (3.6, 4.2), (8.4, 5.2), (10.4, 2.2), (8.0, 1.4), (7.2, -1.6), (5.0, 0.0), (3.4, -2.2), (1.8, -0.2), (0, -0.8)],
               lambda p: mix(0x6E44D0, 0xB79BFF, p[0] / 11), 0.28)
    wing.chain([(0, 0.2, 1.8), (3.6, 0.2, 4.2), (8.4, 0.2, 5.2)], [0.35, 0.28, 0.12], 0x3A2070, 6)
    return {"": body, "wing": wing, "tail": tail, "eyes": eye}


@pet("penguin")
def penguin():
    body, wing, eye = Model(), Model(), Model()
    body.ellipsoid((0, 5.6, 0), (3.0, 4.6, 2.8), 0x22252E, 14, 10)
    body.ellipsoid((0, 5.0, 1.0), (2.3, 3.8, 2.1), 0xF4F4F6, 14, 10)           # Bauch
    body.ellipsoid((0, 10.4, 0.2), (2.4, 2.2, 2.3), 0x22252E, 12, 8)          # Kopf
    body.mirror(lambda s: body.ellipsoid((s * 1.05, 10.3, 1.7), (0.85, 0.75, 0.55), 0xF4F4F6, 8, 6))
    body.tube((0, 9.9, 2.2), (0, 9.5, 4.0), 0.55, 0.08, 0xFF9A3D, 8)          # Schnabel
    body.mirror(lambda s: body.ellipsoid((s * 1.2, 0.4, 1.0), (0.9, 0.35, 1.4), 0xFF9A3D, 8, 4))  # Füße
    body.ellipsoid((0, 3.4, 0.7), (1.6, 0.9, 1.3), 0xFFD27A, 8, 6)            # Brustfleck (Kaiser)
    eyes(eye, 1.0, 10.7, 2.15, 0.36, 0x0D0D10)
    wing.ellipsoid((0.25, -2.8, 0), (0.5, 3.2, 1.3), 0x22252E, 10, 8)
    return {"": body, "wing": wing, "eyes": eye}


@pet("axolotl")
def axolotl():
    body, tail, eye = Model(), Model(), Model()
    pink = lambda p: mix(0xFFB8D4, 0xF08CB8, (4.5 - p[1]) / 3)
    body.ellipsoid((0, 3.4, -0.6), (2.2, 1.7, 4.0), pink)
    body.ellipsoid((0, 4.0, 3.8), (2.9, 1.9, 2.2), pink)                       # Kopf
    body.ellipsoid((0, 3.3, 5.8), (1.3, 0.22, 0.4), 0x9A3A62, 8, 4)           # Lächeln
    for k, (dy, dz) in enumerate(((1.6, 0.2), (0.4, 0.0), (-0.8, -0.2))):
        body.mirror(lambda s: body.chain([(s * 2.4, 4.0 + dy * 0.5, 3.2 + dz), (s * 3.6, 4.4 + dy, 2.8 + dz), (s * 4.6, 4.7 + dy * 1.3, 2.4 + dz)],
                                         [0.35, 0.3, 0.12], 0xE0457E, 6))
    for x in (-1.6, 1.6):
        for z in (-2.4, 1.8):
            body.chain([(x, 2.4, z), (x * 1.5, 0.8, z + 0.4), (x * 1.7, 0.3, z + 0.9)], [0.45, 0.35, 0.3], pink, 6)
    eyes(eye, 1.7, 4.6, 5.6, 0.38, 0x1A1018)
    tail.ellipsoid((0, 0, -3.0), (0.6, 1.5, 3.2), pink, 10, 8)
    tail.ellipsoid((0, 1.3, -3.2), (0.25, 0.6, 2.8), 0xF07BAA, 8, 6)          # Flossensaum
    return {"": body, "tail": tail, "eyes": eye}


@pet("frog")
def frog():
    body, eye = Model(), Model()
    green = lambda p: mix(0x6CC24A, 0x3F8A2A, (5 - p[1]) / 4) if math.sin(p[0] * 2.1 + p[2] * 1.7) < 0.85 else 0x3A7A24
    body.ellipsoid((0, 3.6, 0), (3.4, 2.4, 3.6), green, 14, 10)
    body.ellipsoid((0, 2.8, 1.4), (2.6, 1.7, 2.4), 0xE8F0C8)                   # Bauch
    body.ellipsoid((0, 4.9, 2.4), (3.0, 1.5, 2.0), green)                      # Kopf
    body.ellipsoid((0, 4.2, 4.3), (2.2, 0.16, 0.25), 0x2A4A1A, 10, 4)          # Maul
    body.mirror(lambda s: body.ellipsoid((s * 1.6, 6.2, 2.7), (1.1, 1.1, 1.1), green, 10, 8))  # Augenhügel
    body.mirror(lambda s: body.ellipsoid((s * 3.0, 1.4, -1.6), (1.4, 1.2, 2.2), green, 10, 6))  # Hinterbeine
    body.mirror(lambda s: body.ellipsoid((s * 3.4, 0.3, 0.6), (1.2, 0.3, 1.0), 0x3F8A2A, 8, 4))
    body.mirror(lambda s: body.tube((s * 1.9, 2.4, 2.8), (s * 2.3, 0.3, 3.6), 0.5, 0.4, green, 6))
    body.mirror(lambda s: body.ellipsoid((s * 2.4, 0.25, 3.9), (0.8, 0.22, 0.7), 0x3F8A2A, 8, 4))
    eye.mirror(lambda s: eye.ellipsoid((s * 1.75, 6.5, 3.6), (0.62, 0.62, 0.35), 0xF2D23A, 8, 6))
    eye.mirror(lambda s: eye.ellipsoid((s * 1.75, 6.5, 3.9), (0.45, 0.2, 0.12), 0x111111, 6, 4))
    return {"": body, "eyes": eye}


@pet("totemling")
def totemling():
    """kleine Totem-Figur: goldener Kopf, grüne Augen, abstehende Ärmchen"""
    body, eye = Model(), Model()
    gold = lambda p: mix(0xFFE27A, 0xC98A1A, (9 - p[1]) / 9)
    body.ellipsoid((0, 8.2, 0), (2.9, 2.8, 2.6), gold, 14, 10, power=3.0)        # Kopf, fast eckig
    body.ellipsoid((0, 3.6, 0), (2.2, 2.6, 1.8), gold, 12, 8, power=2.6)         # Körper
    body.mirror(lambda s: body.tube((s * 2.0, 4.6, 0), (s * 4.6, 5.4, 0.2), 0.9, 0.6, 0xC98A1A, 8))
    body.mirror(lambda s: body.ellipsoid((s * 4.9, 5.5, 0.2), (0.8, 0.8, 0.6), 0xFFE27A, 8, 6))
    body.ellipsoid((0, 7.0, 2.45), (1.2, 0.3, 0.25), 0x7A4A10, 8, 4)             # Mund
    eyes(eye, 1.1, 8.8, 2.4, 0.55, 0x2FBF6A)
    return {"": body, "eyes": eye}


@pet("mushroom")
def mushroom():
    """Pilz mit roter, weiß gepunkteter Kappe"""
    body, eye = Model(), Model()
    cap = lambda p: 0xFFFFFF if math.sin(p[0] * 2.1) * math.sin(p[2] * 2.1 + 0.8) > 0.55 and p[1] > 8.2 else 0xD8283A
    body.ellipsoid((0, 3.4, 0), (2.2, 3.4, 2.2), 0xF2ECDD, 12, 8)                 # Stiel
    body.ellipsoid((0, 8.4, 0), (4.6, 2.6, 4.6), cap, 16, 10)                     # Kappe
    body.ellipsoid((0, 7.0, 0), (3.8, 0.6, 3.8), 0xE8D8C0, 14, 4)                 # Lamellen
    body.ellipsoid((0, 2.6, 2.05), (0.7, 0.25, 0.2), 0x6A3A2A, 6, 4)              # Mund
    eyes(eye, 0.95, 4.2, 2.0, 0.45, 0x2A1A14)
    return {"": body, "eyes": eye}


@pet("star")
def star():
    """leuchtender Stern mit runden Zacken"""
    body, eye = Model(), Model()
    shine = lambda p: mix(0xFFFBE0, 0xFFC23A, math.hypot(p[0], p[1] - 6.5) / 5.5)
    body.ellipsoid((0, 6.5, 0), (2.6, 2.6, 1.6), shine, 12, 8)
    for k in range(5):
        a = math.radians(90 + k * 72)
        body.tube((0, 6.5, 0), (math.cos(a) * 5.2, 6.5 + math.sin(a) * 5.2, 0), 1.6, 0.35, shine, 8)
    eyes(eye, 0.9, 7.0, 1.45, 0.45, 0x3A2A10)
    return {"": body, "eyes": eye}


# Gelenke beweglicher Teile (rechte Seite; Flügel links gespiegelt): dort setzt Cosmetics.java sie an
PIVOTS = {
    "fox_tail": (0, 4.8, -4.4), "cat_tail": (0, 4.4, -4.2), "spirit_tail": (0, 4.2, -1.2), "dragon_tail": (0, 4.4, -4.4),
    "axolotl_tail": (0, 3.4, -4.2), "bee_wing": (1.2, 7.0, -0.4), "phantom_wing": (1.8, 5.8, -0.5), "owl_wing": (3.0, 8.0, -0.2),
    "bat_wing": (1.6, 6.6, -0.2), "dragon_wing": (1.8, 6.6, -1.0), "penguin_wing": (2.9, 8.0, 0.2),
}


# ---------- Ausgabe ----------

def export(models):
    out = {}
    for name, parts in models.items():
        for part, model in parts.items():
            key = f"pet:{name}" + (f"_{part}" if part else "")
            q, c = [], []
            for corners, color in model.quads:
                for p in corners:
                    q.extend(round(v, 2) for v in p)
                c.append(color)
            out[key] = {"q": q, "c": c}
            if f"{name}_{part}" in PIVOTS:
                out[key]["p"] = list(PIVOTS[f"{name}_{part}"])
    return out


def preview(models, path):
    """Übersicht: jedes Tier schräg von vorn, flach schattiert (Maler-Verfahren)"""
    from PIL import Image, ImageDraw
    cell, cols = 260, 4
    rows = (len(models) + cols - 1) // cols
    img = Image.new("RGB", (cell * cols, cell * rows), (24, 24, 30))
    draw = ImageDraw.Draw(img)
    yaw, pitch = math.radians(-35), math.radians(-18)
    light = norm((0.5, 0.8, 0.6))
    for idx, (name, parts) in enumerate(models.items()):
        ox, oy = (idx % cols) * cell + cell / 2, (idx // cols) * cell + cell * 0.78
        faces = []
        for part, model in parts.items():
            at = PIVOTS.get(f"{name}_{part}", (0, 0, 0))
            for corners, color in model.quads:
                pts = [add(p, at) for p in corners]
                faces.append((pts, color))
                if part == "wing":
                    faces.append(([(-p[0], p[1], p[2]) for p in pts], color))
        drawn = []
        for pts, color in faces:
            proj = []
            for p in pts:
                x = p[0] * math.cos(yaw) + p[2] * math.sin(yaw)
                z = -p[0] * math.sin(yaw) + p[2] * math.cos(yaw)
                y = p[1] * math.cos(pitch) - z * math.sin(pitch)
                z2 = p[1] * math.sin(pitch) + z * math.cos(pitch)
                proj.append((ox + x * 11, oy - y * 11, z2))
            a, b, c, d = pts
            n = norm(cross(sub(c, a), sub(d, b)) if dot(cross(sub(c, a), sub(d, b)), cross(sub(c, a), sub(d, b))) > 1e-12 else cross(sub(b, a), sub(c, a)))
            shade = 0.45 + 0.55 * abs(dot(n, light))
            col = tuple(round((color >> s & 255) * shade) for s in (16, 8, 0))
            drawn.append((sum(p[2] for p in proj) / 4, [(p[0], p[1]) for p in proj], col))
        for _, poly, col in sorted(drawn, key=lambda f: f[0]):
            draw.polygon(poly, fill=col)
        draw.text((ox - cell / 2 + 8, oy - cell * 0.75), name, fill=(220, 220, 230))
    img.save(path)


def main():
    models = {name: fn() for name, fn in PETS.items()}
    data = export(models)
    OUT.write_text(json.dumps(data, separators=(",", ":")), encoding="utf-8")
    quads = sum(len(v["c"]) for v in data.values())
    print(f"ok {len(models)} Haustiere, {quads} Flächen, {OUT.stat().st_size // 1024} KB")
    if "--preview" in sys.argv:
        preview(models, sys.argv[sys.argv.index("--preview") + 1])


if __name__ == "__main__":
    main()
