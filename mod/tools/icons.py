"""Modul-Icons und animierter Planet für ClickGUI und Island (nur Weiß mit Alpha, Farbe kommt zur Laufzeit).

Jedes Modul bekommt ein eigenes Icon im Glas-Stil: feste Linien (volle Deckkraft) und halb durchsichtige Füllflächen,
dazu ein kleiner Glanzpunkt. Gezeichnet auf einem 256er-Raster, für jede Pixelgröße einzeln verkleinert, damit es bei jeder
GUI-Skalierung scharf bleibt. Reihenfolge der Module = Reihenfolge in Catalog.java (ModuleIcons liest die Strips danach).
Planet: Kugel mit Schattierung, schräger Ring, der sich in 24 Bildern einmal herumdreht (vorn über, hinten unter der Kugel).
Aufruf aus WhiteVisuals/: python mod/tools/icons.py
"""
import math
import re
from pathlib import Path
from PIL import Image, ImageDraw, ImageChops

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/whitevisuals/textures/gui"
SIZES = list(range(8, 41)) + [44, 48]
G, W, GLASS = 256, 20, 80  # Raster, Strichstärke, Deckkraft der Füllungen
FRAMES = 24


class Pen:
    """Zeichnet in eine 256er-Maske: Linien und Umrisse voll, Füllungen als Glas"""

    def __init__(self):
        self.img = Image.new("L", (G, G), 0)
        self.d = ImageDraw.Draw(self.img)

    def _round(self, pts, w):
        for x, y in (pts[0], pts[-1]):
            self.d.ellipse([x - w / 2, y - w / 2, x + w / 2, y + w / 2], fill=255)

    def line(self, *pts, w=W):
        self.d.line(list(pts), fill=255, width=w, joint="curve")
        self._round(pts, w)

    def circle(self, x, y, r, w=W, glass=False):
        if glass:
            self.d.ellipse([x - r, y - r, x + r, y + r], fill=GLASS)
        self.d.ellipse([x - r, y - r, x + r, y + r], outline=255, width=w)

    def dot(self, x, y, r, a=255):
        self.d.ellipse([x - r, y - r, x + r, y + r], fill=a)

    def rect(self, x, y, w, h, r=16, glass=False, width=W):
        if glass:
            self.d.rounded_rectangle([x, y, x + w, y + h], r, fill=GLASS)
        self.d.rounded_rectangle([x, y, x + w, y + h], r, outline=255, width=width)

    def poly(self, pts, glass=False, w=W):
        if glass:
            self.d.polygon(pts, fill=GLASS)
        self.line(*pts, pts[0], w=w)

    def fill(self, pts, a=255):
        self.d.polygon(pts, fill=a)

    def arc(self, x, y, r, a0, a1, w=W):
        self.d.arc([x - r, y - r, x + r, y + r], a0, a1, fill=255, width=w)

    def wave(self, x0, x1, y, amp, waves=1.5, w=W):
        pts = [(x0 + (x1 - x0) * i / 40, y + amp * math.sin(i / 40 * waves * 2 * math.pi)) for i in range(41)]
        self.line(*pts, w=w)

    def shine(self, x, y):
        """Glanzpunkt oben links: wirkt wie Licht auf Glas"""
        self.dot(x, y, 9, 220)


# Kleine Bausteine, die mehrere Icons teilen
def person(p, x, y, s=1.0, glass=True):
    p.circle(x, y - 46 * s, 26 * s, glass=glass)
    p.d.chord([x - 50 * s, y - 6 * s, x + 50 * s, y + 94 * s], 180, 360, fill=GLASS if glass else 0, outline=255, width=W)


def heart(p, x, y, s=1.0, glass=True):
    pts = []
    for i in range(61):
        t = math.pi * 2 * i / 60
        hx = 16 * math.sin(t) ** 3
        hy = 13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t)
        pts.append((x + hx * 5 * s, y - hy * 5 * s))
    p.poly(pts, glass=glass)


def flame(p, x, y, s=1.0):
    pts = [(x, y - 90 * s), (x + 38 * s, y - 30 * s), (x + 44 * s, y + 20 * s), (x + 20 * s, y + 60 * s), (x - 20 * s, y + 60 * s),
           (x - 44 * s, y + 20 * s), (x - 30 * s, y - 20 * s), (x - 12 * s, y)]
    p.poly(pts, glass=True)
    p.line((x, y + 50 * s), (x + 12 * s, y + 20 * s), (x, y - 5 * s))


def cube(p, x, y, r, glass=True, w=W):
    top = [(x, y - r), (x + r, y - r / 2), (x, y), (x - r, y - r / 2)]
    if glass:
        p.fill([(x - r, y - r / 2), (x, y - r), (x + r, y - r / 2), (x + r, y + r / 2), (x, y + r), (x - r, y + r / 2)], GLASS)
        p.fill(top, 150)
    p.poly([(x - r, y - r / 2), (x, y - r), (x + r, y - r / 2), (x + r, y + r / 2), (x, y + r), (x - r, y + r / 2)], w=w)
    p.line((x - r, y - r / 2), (x, y), (x + r, y - r / 2), w=w)
    p.line((x, y), (x, y + r), w=w)


def star(p, x, y, r, glass=True, points=4, inner=0.35):
    pts = []
    for i in range(points * 2):
        a = math.pi * i / points - math.pi / 2
        rr = r if i % 2 == 0 else r * inner
        pts.append((x + math.cos(a) * rr, y + math.sin(a) * rr))
    p.poly(pts, glass=glass)


def sword(p, x0, y0, x1, y1):
    p.line((x0, y0), (x1, y1), w=W + 6)
    mx, my = x0 + (x1 - x0) * 0.22, y0 + (y1 - y0) * 0.22
    nx, ny = -(y1 - y0), x1 - x0
    n = math.hypot(nx, ny)
    p.line((mx + nx / n * 40, my + ny / n * 40), (mx - nx / n * 40, my - ny / n * 40))


def bubble(p, x, y, w, h, glass=True):
    p.rect(x, y, w, h, 34, glass=glass)
    p.fill([(x + 40, y + h - 4), (x + 40, y + h + 34), (x + 76, y + h - 4)], 255)


def chest(p, x, y, w, h):
    p.rect(x, y, w, h, 14, glass=True)
    p.line((x, y + h * 0.38), (x + w, y + h * 0.38))
    p.rect(x + w / 2 - 14, y + h * 0.28, 28, 34, 6)


def wing(p, x, y, s=1.0, flip=1):
    pts = [(x, y)]
    for i in range(4):
        pts.append((x + flip * (40 + i * 22) * s, y - (70 - i * 10) * s))
        pts.append((x + flip * (30 + i * 22) * s, y - (30 - i * 12) * s))
    pts.append((x, y + 30 * s))
    p.poly(pts, glass=True, w=W - 4)


def arrows(p, x, y, r):
    """Zwei Pfeile im Kreis: Tausch"""
    p.arc(x, y, r, 200, 340)
    p.arc(x, y, r, 20, 160)
    p.fill([(x + r + 26, y - 16), (x + r - 26, y - 16), (x + r, y + 18)])
    p.fill([(x - r - 26, y + 16), (x - r + 26, y + 16), (x - r, y - 18)])


def eye(p, x, y, s=1.0):
    p.d.chord([x - 100 * s, y - 70 * s, x + 100 * s, y + 70 * s], 200, 340, outline=255, width=W)
    p.d.chord([x - 100 * s, y - 70 * s, x + 100 * s, y + 70 * s], 20, 160, outline=255, width=W)
    p.circle(x, y, 30 * s, glass=True)
    p.dot(x, y, 12 * s)


def clock(p, x, y, r):
    p.circle(x, y, r, glass=True)
    p.line((x, y - r * 0.6), (x, y), (x + r * 0.45, y + r * 0.2))


def bottle(p, x, y, s=1.0):
    p.d.ellipse([x - 62 * s, y - 40 * s, x + 62 * s, y + 84 * s], fill=GLASS, outline=255, width=W)
    p.rect(x - 22 * s, y - 92 * s, 44 * s, 56 * s, 8)
    p.wave(x - 50 * s, x + 50 * s, y + 18 * s, 8, w=W - 6)


def grid(p, x, y, n, cell, gap, glass_at=()):
    for r in range(n[1]):
        for c in range(n[0]):
            p.rect(x + c * (cell + gap), y + r * (cell + gap), cell, cell, 8, glass=(c, r) in glass_at, width=W - 6)


def tag(p, x, y, w, h):
    p.poly([(x, y), (x + w - 40, y), (x + w, y + h / 2), (x + w - 40, y + h), (x, y + h)], glass=True)
    p.dot(x + w - 44, y + h / 2, 10)


def lock(p, x, y, s=1.0):
    p.rect(x - 40 * s, y, 80 * s, 64 * s, 10, glass=True)
    p.arc(x, y, 28 * s, 180, 360)


ICONS = {
    # HUD
    "island": lambda p: (p.rect(20, 92, 216, 72, 36, glass=True), p.dot(64, 128, 16), p.line((104, 128), (196, 128))),
    "targethud": lambda p: (p.rect(24, 60, 208, 136, 22, glass=True), heart(p, 82, 118, 0.42), p.line((130, 110), (200, 110)), p.line((130, 150), (176, 150))),
    "mainmenu": lambda p: (p.rect(24, 40, 208, 150, 20, glass=True), p.circle(128, 112, 30), p.arc(128, 112, 54, 160, 380), p.line((90, 222), (166, 222))),
    "menuwaves": lambda p: [p.wave(30, 226, y, 16, 1.3) for y in (78, 128, 178)],
    "watermark": lambda p: (p.line((34, 70), (76, 190), (128, 100), (180, 190), (222, 70)), p.shine(60, 50)),
    "fps": lambda p: (p.arc(128, 150, 96, 180, 360), p.line((128, 150), (180, 92)), p.dot(128, 150, 18), p.line((52, 150), (60, 150))),
    "coords": lambda p: (p.line((80, 190), (80, 50)), p.line((80, 190), (222, 190)), p.line((80, 190), (32, 236)), p.dot(80, 50, 16), p.dot(222, 190, 16), p.dot(32, 236, 14)),
    "keystrokes": lambda p: grid(p, 34, 120, (3, 1), 54, 10, {(1, 0)}) or p.rect(98, 52, 54, 54, 8, glass=True, width=W - 6),
    "potions": lambda p: bottle(p, 128, 120),
    "armorwarn": lambda p: (p.poly([(128, 26), (226, 214), (30, 214)], glass=True), p.line((128, 96), (128, 150)), p.dot(128, 184, 14)),
    "nametags": lambda p: (tag(p, 30, 88, 196, 80), p.line((56, 128), (130, 128))),
    "armorhud": lambda p: (p.poly([(60, 60), (196, 60), (196, 150), (160, 150), (160, 200), (96, 200), (96, 150), (60, 150)], glass=True), p.line((96, 110), (160, 110))),
    "inventory": lambda p: grid(p, 34, 34, (3, 3), 54, 10, {(0, 0), (2, 1), (1, 2)}),
    "saturation": lambda p: (p.d.ellipse([60, 40, 200, 170], fill=GLASS, outline=255, width=W), p.line((100, 160), (54, 210)), p.dot(44, 200, 16), p.dot(64, 222, 16)),
    "cooldowns": lambda p: (p.poly([(64, 34), (192, 34), (128, 128), (192, 222), (64, 222), (128, 128)], glass=True), p.line((50, 34), (206, 34)), p.line((50, 222), (206, 222))),
    "flighttrails": lambda p: (p.line((200, 56), (110, 146)), p.fill([(214, 42), (168, 54), (202, 88)]), p.line((40, 150), (96, 150)), p.line((60, 190), (130, 190)), p.line((90, 226), (150, 226))),
    "enchants": lambda p: (p.rect(40, 70, 140, 150, 12, glass=True), p.line((110, 70), (110, 220)), star(p, 196, 64, 46)),
    "statusbars": lambda p: (p.rect(30, 52, 196, 34, 17, glass=True), p.rect(30, 112, 150, 34, 17, glass=True), p.rect(30, 172, 100, 34, 17, glass=True)),
    "hitcounter": lambda p: (p.circle(96, 128, 64, glass=True), p.dot(96, 128, 14), p.line((190, 80), (190, 176)), p.line((222, 80), (222, 176))),
    "effectnotify": lambda p: (p.d.chord([58, 46, 198, 230], 180, 360, fill=GLASS, outline=255, width=W), p.line((48, 140), (208, 140)), p.dot(128, 176, 18), p.line((128, 30), (128, 46))),
    "lowhp": lambda p: (heart(p, 128, 132, 1.25), p.line((128, 84), (112, 120), (142, 146), (124, 186), w=W - 4)),
    "hotbar": lambda p: [p.rect(18 + i * 46, 104, 40, 48, 8, glass=i == 2, width=W - 6) for i in range(5)] and p.line((110, 178), (146, 178)),
    "chestview": lambda p: chest(p, 34, 60, 188, 150),
    "invstyle": lambda p: (grid(p, 30, 30, (2, 2), 70, 14, {(0, 0)}), p.d.chord([150, 140, 230, 240], 0, 360, fill=GLASS, outline=255, width=W), p.line((190, 150), (190, 110))),
    "cps": lambda p: (p.rect(72, 60, 112, 170, 56, glass=True), p.line((128, 60), (128, 126)), p.line((40, 50), (60, 70)), p.line((216, 50), (196, 70)), p.line((128, 22), (128, 36))),
    "streak": lambda p: (p.rect(30, 90, 110, 76, 38), p.rect(116, 90, 110, 76, 38, glass=True)),
    "totems": lambda p: (p.rect(84, 40, 88, 176, 22, glass=True), p.dot(110, 92, 10), p.dot(146, 92, 10), p.line((108, 128), (148, 128)), p.line((84, 150), (40, 120)), p.line((172, 150), (216, 120))),
    "speed": lambda p: (p.line((90, 128), (210, 128)), p.fill([(226, 128), (184, 98), (184, 158)]), p.line((30, 90), (110, 90)), p.line((50, 166), (130, 166))),
    "compass": lambda p: (p.circle(128, 128, 100, glass=True), p.fill([(128, 50), (150, 128), (128, 206), (106, 128)]), p.dot(128, 128, 10, 0)),
    "scoreboard": lambda p: (p.rect(40, 30, 176, 196, 18, glass=True), [p.line((70, y), (150, y)) for y in (78, 128, 178)], [p.dot(184, y, 10) for y in (78, 128, 178)]),
    "bossbar": lambda p: (p.rect(24, 150, 208, 42, 21, glass=True), p.line((44, 171), (150, 171)), p.poly([(80, 120), (96, 60), (128, 96), (160, 60), (176, 120)], glass=True)),
    "paperdoll": lambda p: (p.rect(104, 24, 48, 48, 8, glass=True), p.rect(98, 78, 60, 80, 8, glass=True), p.line((80, 84), (64, 150)), p.line((176, 84), (192, 150)), p.line((114, 164), (110, 230)), p.line((142, 164), (146, 230))),
    "hitmarker": lambda p: [p.line((128 + dx * 34, 128 + dy * 34), (128 + dx * 92, 128 + dy * 92)) for dx, dy in ((1, 1), (-1, 1), (1, -1), (-1, -1))],
    "crosshair": lambda p: (p.circle(128, 128, 70), p.line((128, 24), (128, 92)), p.line((128, 164), (128, 232)), p.line((24, 128), (92, 128)), p.line((164, 128), (232, 128))),
    "targetfx": lambda p: (p.circle(128, 128, 100), p.circle(128, 128, 62, glass=True), p.dot(128, 128, 22)),
    "particles": lambda p: [p.dot(x, y, r) for x, y, r in ((60, 70, 22), (170, 56, 14), (120, 130, 28), (200, 150, 18), (70, 190, 16), (160, 210, 22), (40, 130, 10))],
    "jump": lambda p: (p.line((128, 180), (128, 50)), p.fill([(128, 20), (90, 70), (166, 70)]), p.d.ellipse([40, 196, 216, 236], outline=255, width=W - 4)),
    "trails": lambda p: [p.dot(40 + i * 40, 200 - i * 34 + (i % 2) * 18, 18 - i) for i in range(5)],
    "hat": lambda p: (p.rect(76, 40, 104, 130, 12, glass=True), p.line((30, 176), (226, 176)), p.line((76, 140), (180, 140))),
    "hitcolor": lambda p: (p.circle(128, 128, 96), p.d.pieslice([32, 32, 224, 224], 90, 270, fill=GLASS * 2)),
    "tnttimer": lambda p: (p.rect(30, 70, 150, 150, 10, glass=True), p.line((30, 120), (180, 120)), p.line((30, 170), (180, 170)), clock(p, 190, 60, 44)),
    "killfx": lambda p: (p.d.chord([46, 30, 210, 194], 150, 390, fill=GLASS, outline=255, width=W), p.rect(80, 160, 96, 60, 10), p.dot(96, 112, 22), p.dot(160, 112, 22)),
    "worldparticles": lambda p: [p.line((128 - math.cos(a) * 100, 128 - math.sin(a) * 100), (128 + math.cos(a) * 100, 128 + math.sin(a) * 100)) for a in (0, math.pi / 3, 2 * math.pi / 3)] and p.circle(128, 128, 30, glass=True),
    "playerglow": lambda p: (p.circle(128, 128, 110, w=8), person(p, 128, 120, 1.2)),
    "friendglow": lambda p: (person(p, 92, 130, 1.0), person(p, 168, 116, 0.9, glass=False), p.circle(128, 128, 116, w=8)),
    "fireaura": lambda p: (flame(p, 128, 140, 1.4), p.circle(128, 128, 116, w=8)),
    "crystalaura": lambda p: (p.poly([(128, 20), (196, 96), (128, 236), (60, 96)], glass=True), p.line((60, 96), (196, 96)), p.line((128, 20), (128, 236), w=8)),
    "potionfx": lambda p: (bottle(p, 110, 136, 0.85), star(p, 196, 60, 34), p.dot(200, 130, 10)),
    "itemswap": lambda p: (p.rect(84, 84, 88, 88, 14, glass=True), arrows(p, 128, 128, 96)),
    "cape": lambda p: (p.poly([(72, 36), (184, 36), (214, 220), (128, 200), (42, 220)], glass=True), p.line((72, 36), (184, 36), w=W + 8)),
    "wings": lambda p: (wing(p, 118, 150, 1.1, -1), wing(p, 138, 150, 1.1, 1)),
    "headwear": lambda p: (p.arc(128, 150, 90, 190, 350), p.poly([(52, 110), (60, 30), (110, 74)], glass=True), p.poly([(204, 110), (196, 30), (146, 74)], glass=True)),
    "backpack": lambda p: (p.rect(54, 52, 148, 180, 36, glass=True), p.arc(128, 60, 34, 180, 360), p.rect(84, 150, 88, 50, 12)),
    "mood": lambda p: (p.circle(128, 128, 104, glass=True), p.dot(92, 104, 16), p.dot(164, 104, 16), p.arc(128, 128, 60, 30, 150)),
    "helditem": lambda p: (p.line((60, 220), (170, 100)), star(p, 186, 74, 56)),
    "mobcosmetics": lambda p: (p.d.ellipse([56, 110, 200, 230], fill=GLASS, outline=255, width=W), p.dot(92, 96, 18), p.dot(164, 96, 18), p.poly([(80, 60), (96, 20), (128, 46), (160, 20), (176, 60)], w=W - 4)),
    "skin": lambda p: (p.poly([(84, 40), (172, 40), (226, 90), (196, 124), (180, 110), (180, 220), (76, 220), (76, 110), (60, 124), (30, 90)], glass=True), p.arc(128, 40, 26, 0, 180)),
    "pet": lambda p: (p.d.ellipse([74, 120, 182, 220], fill=GLASS, outline=255, width=W), [p.dot(x, y, 20) for x, y in ((56, 92), (100, 52), (156, 52), (200, 92))]),
    "pixelart": lambda p: [p.fill([(x, y), (x + s, y), (x + s, y + s), (x, y + s)], a) for x, y, s, a in ((40, 40, 60, 255), (110, 40, 48, 160), (40, 110, 48, 160), (110, 110, 60, 255), (178, 108, 34, 255), (110, 182, 34, 255), (186, 178, 24, 120), (196, 52, 20, 120))],
    "aura": lambda p: (person(p, 128, 140, 0.9), star(p, 50, 60, 26), star(p, 206, 80, 22), star(p, 210, 190, 18), star(p, 44, 180, 18)),
    "armorfx": lambda p: (p.poly([(128, 24), (214, 60), (200, 160), (128, 232), (56, 160), (42, 60)], glass=True), star(p, 128, 120, 52)),
    "emotes": lambda p: (p.circle(128, 54, 26, glass=True), p.line((128, 84), (128, 160)), p.line((128, 104), (64, 50)), p.line((128, 104), (192, 50)), p.line((128, 160), (84, 226)), p.line((128, 160), (172, 226))),
    "critfx": lambda p: star(p, 128, 128, 110, points=8, inner=0.45),
    "breadcrumbs": lambda p: ([p.dot(x, y, 12) for x, y in ((40, 220), (74, 190), (108, 168), (140, 140))], p.d.chord([150, 30, 230, 110], 180, 360, outline=255, width=W), p.line((150, 70), (190, 130), (230, 70))),
    "itemphysics": lambda p: (p.poly([(80, 60), (170, 86), (150, 176), (60, 150)], glass=True), p.line((30, 220), (226, 220)), p.line((190, 40), (206, 24))),
    "chunkborders": lambda p: (p.rect(56, 56, 144, 144, 8, glass=True), [p.line((x, 30), (x, 226)) for x in (56, 200)], p.line((56, 128), (200, 128), w=W - 6), p.line((128, 56), (128, 200), w=W - 6)),
    "itemcounter": lambda p: (p.rect(36, 70, 116, 116, 22, glass=True), p.line((168, 96), (168, 160)), p.line((196, 96), (196, 160)), p.line((152, 112), (212, 112)), p.line((152, 144), (212, 144))),
    "debuginfo": lambda p: (p.rect(36, 44, 184, 168, 24, glass=True), p.line((70, 96), (120, 96)), p.line((70, 128), (186, 128)), p.line((70, 160), (150, 160))),
    "killcards": lambda p: (p.rect(28, 64, 200, 56, 18, glass=True), p.rect(60, 140, 168, 48, 16), p.line((52, 92), (96, 92))),
    "cubefield": lambda p: (cube(p, 80, 150, 56), cube(p, 176, 150, 56), cube(p, 128, 76, 56)),
    "floatcubes": lambda p: (cube(p, 92, 92, 70), p.poly([(170, 140), (222, 220), (118, 220)], glass=True)),
    "lineglyphs": lambda p: (p.line((30, 90), (70, 60), (110, 90), (150, 60), (190, 90), (226, 60)), p.line((30, 190), (70, 160), (110, 190), (150, 160), (190, 190), (226, 160))),
    "fireflies": lambda p: (p.circle(90, 110, 30, glass=True), p.dot(90, 110, 12), p.circle(176, 170, 22, glass=True), p.dot(176, 170, 9), p.dot(180, 64, 8)),
    "butterflies": lambda p: (p.poly([(128, 128), (60, 50), (40, 130)], glass=True), p.poly([(128, 128), (196, 50), (216, 130)], glass=True), p.poly([(128, 128), (70, 200), (110, 210)], glass=True), p.poly([(128, 128), (186, 200), (146, 210)], glass=True)),
    "bowcharge": lambda p: (p.arc(150, 128, 96, 120, 240), p.line((102, 45), (102, 211), w=W - 6), p.line((102, 128), (230, 128)), star(p, 210, 128, 30)),
    "hitwave": lambda p: (p.circle(128, 128, 30, glass=True), p.circle(128, 128, 70), p.circle(128, 128, 108, w=W - 6)),
    "tntwave": lambda p: (p.rect(96, 96, 64, 64, 10, glass=True), p.circle(128, 128, 76, w=W - 4), p.circle(128, 128, 112, w=W - 8)),
    "nbttooltips": lambda p: (p.rect(40, 40, 176, 176, 22, glass=True), p.line((76, 90), (100, 128), (76, 166)), p.line((180, 90), (156, 128), (180, 166))),
    "lockslot": lambda p: (p.rect(64, 116, 128, 100, 18, glass=True), p.arc(128, 116, 42, 180, 360), p.line((86, 116), (86, 104)), p.line((170, 116), (170, 104)), p.dot(128, 164, 12)),
    "scoreboardhp": lambda p: (p.rect(40, 40, 176, 176, 22, glass=True), heart(p, 128, 120, 0.5), p.line((76, 190), (180, 190))),
    "notifications": lambda p: (p.rect(40, 70, 176, 70, 26, glass=True), p.dot(80, 105, 14), p.line((110, 105), (180, 105)), p.rect(64, 160, 152, 50, 22)),
    "hotkeys": lambda p: (p.rect(40, 60, 70, 70, 16, glass=True), p.rect(146, 60, 70, 70, 16), p.rect(40, 150, 176, 56, 16, glass=True)),
    "playtime": lambda p: (p.circle(128, 128, 96, glass=True), p.line((128, 128), (128, 70)), p.line((128, 128), (170, 150))),
    "kithelper": lambda p: (p.poly([(128, 28), (214, 64), (200, 160), (128, 228), (56, 160), (42, 64)], glass=True), p.line((128, 80), (128, 140)), p.dot(128, 172, 12)),
    "hiteffect": lambda p: (p.circle(128, 128, 70, glass=True), [p.line((128 + math.cos(a) * 88, 128 + math.sin(a) * 88), (128 + math.cos(a) * 118, 128 + math.sin(a) * 118)) for a in [i * math.pi / 3 for i in range(6)]]),
    "deathmark": lambda p: (p.line((128, 40), (128, 200)), p.line((88, 86), (168, 86)), p.d.ellipse([60, 196, 196, 236], outline=255, width=W - 6)),
    "killspray": lambda p: (p.rect(88, 40, 60, 150, 20, glass=True), p.line((100, 40), (100, 22), (140, 22)), [p.dot(x, y, r) for x, y, r in ((190, 90, 10), (214, 130, 7), (186, 160, 12), (222, 190, 6))]),
    "picture": lambda p: (person(p, 128, 170, 0.7), p.rect(70, 24, 116, 80, 16, glass=True), p.line((90, 84), (118, 56), (138, 76), (166, 46))),
    "colorgrade": lambda p: (p.circle(100, 108, 62, glass=True), p.circle(156, 108, 62), p.circle(128, 156, 62)),
    "fogglow": lambda p: (p.line((30, 90), (226, 90)), p.line((50, 130), (206, 130)), p.line((30, 170), (226, 170)), star(p, 128, 60, 26)),
    "atmosphere": lambda p: (p.circle(128, 96, 40, glass=True), [p.line((128 + math.cos(a) * 60, 96 + math.sin(a) * 60), (128 + math.cos(a) * 100, 96 + math.sin(a) * 100)) for a in [math.pi * (0.15 + 0.14 * i) for i in range(6)]], p.line((30, 200), (226, 200))),
    "wetworld": lambda p: (p.poly([(128, 30), (186, 120), (170, 170), (128, 190), (86, 170), (70, 120)], glass=True), p.d.ellipse([40, 206, 216, 238], outline=255, width=W - 6)),
    "camera": lambda p: (p.rect(30, 80, 150, 110, 22, glass=True), p.poly([(180, 110), (226, 84), (226, 186), (180, 160)]), p.circle(105, 135, 30)),
    "animations": lambda p: (p.rect(110, 60, 110, 136, 20, glass=True), p.rect(70, 80, 90, 112, 18), p.rect(36, 100, 70, 88, 16)),
    "deathcam": lambda p: (p.d.ellipse([40, 90, 216, 190], outline=255, width=W - 4), p.circle(128, 140, 26, glass=True), p.poly([(190, 60), (226, 90), (190, 100)])),
    "usetracker": lambda p: (p.rect(36, 50, 184, 130, 26, glass=True), p.poly([(80, 180), (80, 226), (130, 180)]), p.line((70, 100), (186, 100)), p.line((70, 136), (150, 136))),
    "customfont": lambda p: (p.line((60, 210), (128, 46), (196, 210)), p.line((86, 150), (170, 150))),
    "cursor": lambda p: p.poly([(70, 36), (70, 206), (114, 166), (146, 226), (172, 214), (140, 156), (200, 152)], glass=True),
    "keysounds": lambda p: (p.rect(30, 110, 196, 90, 20, glass=True), [p.rect(x, 128, 30, 26, 6) for x in (52, 94, 136, 178)], p.arc(128, 80, 40, 200, 340), p.arc(128, 80, 66, 205, 335)),
    "swapwheel": lambda p: (p.circle(128, 128, 100, glass=True), p.circle(128, 128, 34), [p.line((128 + math.cos(a) * 40, 128 + math.sin(a) * 40), (128 + math.cos(a) * 96, 128 + math.sin(a) * 96)) for a in [i * math.pi / 3 for i in range(6)]]),
    "arraylist": lambda p: (p.rect(70, 40, 150, 34, 8, glass=True), p.rect(110, 90, 110, 34, 8, glass=True), p.rect(140, 140, 80, 34, 8, glass=True), p.line((230, 40), (230, 174), w=W - 6)),
    "handtrail": lambda p: (p.arc(128, 200, 150, 200, 290), p.arc(128, 200, 120, 205, 285), p.rect(150, 110, 60, 80, 18, glass=True)),
    "nosky": lambda p: (p.circle(128, 128, 96), p.line((60, 196), (196, 60)), p.rect(70, 110, 116, 44, 22, glass=True)),
    "widgets": lambda p: (p.arc(128, 128, 92, 135, 405), p.arc(128, 128, 92, 135, 300, w=W + 10), p.rect(84, 112, 88, 32, 10, glass=True)),
    "totemskin": lambda p: (p.rect(76, 30, 104, 92, 22, glass=True), p.line((86, 70), (170, 70)), p.dot(108, 72, 12), p.dot(148, 72, 12),
                            p.rect(92, 126, 72, 90, 18), p.line((40, 150), (92, 140)), p.line((216, 150), (164, 140))),
    "handskin": lambda p: (p.rect(70, 116, 116, 112, 26, glass=True), p.line((90, 116), (90, 40)), p.line((120, 116), (120, 28)),
                           p.line((150, 116), (150, 34)), p.line((180, 130), (210, 88)), p.line((70, 176), (186, 176))),
    "killedit": lambda p: (p.rect(24, 60, 208, 136, 18, glass=True), p.line((24, 84), (232, 84), w=W - 6), p.line((24, 172), (232, 172), w=W - 6), p.line((92, 108), (164, 148)), p.line((164, 108), (92, 148))),
    "hitboxes": lambda p: [p.line((x0, y0), (x1, y1), w=W - 4) for x0, y0, x1, y1 in ((40, 40, 100, 40), (156, 40, 216, 40), (40, 216, 100, 216), (156, 216, 216, 216), (40, 40, 40, 100), (40, 156, 40, 216), (216, 40, 216, 100), (216, 156, 216, 216))] and p.dot(128, 128, 18),
    "totempop": lambda p: (p.rect(96, 72, 64, 120, 16, glass=True), [p.line((128 + math.cos(a) * 92, 128 + math.sin(a) * 100), (128 + math.cos(a) * 122, 128 + math.sin(a) * 124)) for a in [i * math.pi / 4 for i in range(8)]]),
    "playerstyle": lambda p: (person(p, 128, 120, 1.25), p.fill([(128, 50), (190, 230), (128, 230)], 0)),
    "damagenumbers": lambda p: (p.line((36, 128), (84, 128)), p.line((120, 70), (140, 56), (140, 196)), p.line((176, 70), (220, 70), (186, 130), (216, 160), (196, 196), (170, 190))),
    "healthbar": lambda p: (p.rect(24, 140, 208, 46, 23, glass=True), p.line((46, 163), (150, 163)), heart(p, 128, 82, 0.55)),
    "blockfx": lambda p: (cube(p, 128, 132, 96), p.line((92, 60), (112, 110), (96, 150), w=W - 6)),
    "blockoutline": lambda p: cube(p, 128, 132, 96, glass=False),
    "blockoverlay": lambda p: (cube(p, 128, 132, 96), p.shine(84, 90)),
    "sky": lambda p: (p.d.chord([40, 40, 200, 200], 0, 360, fill=GLASS, outline=255, width=W), p.d.ellipse([90, 20, 230, 160], fill=0), star(p, 196, 190, 30)),
    "birds": lambda p: (p.line((30, 110), (70, 80), (110, 110)), p.line((130, 70), (170, 40), (210, 70)), p.line((110, 190), (150, 160), (190, 190))),
    "bright": lambda p: (p.d.chord([58, 24, 198, 164], 150, 390, fill=GLASS, outline=255, width=W), p.rect(96, 170, 64, 50, 10), p.line((104, 236), (152, 236))),
    "aspect": lambda p: (p.rect(24, 60, 208, 136, 14, glass=True), p.line((60, 128), (196, 128)), p.fill([(44, 128), (74, 106), (74, 150)]), p.fill([(212, 128), (182, 106), (182, 150)])),
    "motionblur": lambda p: (p.circle(170, 128, 56, glass=True), p.line((24, 96), (96, 96)), p.line((40, 128), (100, 128)), p.line((24, 160), (96, 160))),
    "rendertweaks": lambda p: (eye(p, 128, 120), p.line((60, 214), (196, 214))),
    "weather": lambda p: (p.d.chord([30, 30, 226, 170], 180, 360, fill=GLASS, outline=255, width=W), p.line((30, 100), (226, 100)), [p.line((x, 140), (x - 18, 200)) for x in (80, 128, 176)]),
    "nooverlay": lambda p: (p.d.ellipse([34, 60, 222, 222], fill=GLASS, outline=255, width=W), p.line((128, 60), (138, 26)), p.line((44, 44), (212, 212))),
    "timechanger": lambda p: (p.d.pieslice([40, 40, 216, 216], 90, 270, fill=255), p.circle(128, 128, 88), [p.line((128 + math.cos(a) * 104, 128 + math.sin(a) * 104), (128 + math.cos(a) * 124, 128 + math.sin(a) * 124)) for a in (-1.2, -0.4, 0.4, 1.2)]),
    # Chunk-Animation: Block fällt an seinen Platz
    "chunkanim": lambda p: (cube(p, 128, 170, 56), p.line((128, 20), (128, 90)), p.line((96, 62), (128, 94), (160, 62))),
    # Nebel: drei weiche Schwaden übereinander
    "fog": lambda p: [p.line((x0, y), (x1, y)) for x0, x1, y in ((50, 206, 80), (30, 226, 128), (60, 196, 176))],
    "fogdistance": lambda p: [p.line((x0, y), (x1, y)) for x0, x1, y in ((30, 226, 64), (60, 196, 108), (30, 186, 152), (80, 226, 196))],
    "seasons": lambda p: (p.d.chord([40, 40, 216, 216], 225, 405, fill=GLASS, outline=255, width=W), p.d.chord([40, 40, 216, 216], 45, 225, outline=255, width=W), p.line((60, 196), (196, 60))),
    "heathaze": lambda p: [p.line(*[(x + 14 * math.sin(i / 10 * 3 * math.pi), 220 - i * 18) for i in range(11)]) for x in (70, 128, 186)],
    "blockanim": lambda p: (cube(p, 140, 146, 78), p.arc(140, 146, 112, 200, 260), p.arc(140, 146, 112, 290, 330)),
    "vanillaplus": lambda p: (cube(p, 116, 146, 82, glass=False), star(p, 200, 58, 40)),
    "shader": lambda p: (p.poly([(128, 36), (214, 196), (42, 196)], glass=True), p.line((20, 140), (100, 120)), p.line((160, 120), (236, 100)), p.line((160, 140), (236, 150))),
    "viewmodel": lambda p: (p.rect(96, 70, 64, 150, 18, glass=True), p.line((40, 60), (40, 110)), p.line((20, 84), (60, 84)), p.fill([(40, 36), (24, 60), (56, 60)])),
    "swing": lambda p: (p.arc(128, 160, 110, 200, 330), sword(p, 92, 200, 196, 60)),
    "miniitems": lambda p: (p.rect(30, 30, 196, 196, 20, width=8), p.rect(90, 90, 76, 76, 12, glass=True)),
    "lowfire": lambda p: (flame(p, 128, 160, 0.9), p.line((128, 40), (128, 70)), p.fill([(128, 84), (106, 60), (150, 60)])),
    "nohurtcam": lambda p: (p.rect(30, 70, 196, 140, 20, glass=True), p.circle(128, 140, 40), p.line((90, 70), (106, 44), (150, 44), (166, 70)), p.line((26, 230), (230, 26), w=W - 4)),
    "equipsmooth": lambda p: p.line(*[(30 + i * 196 / 30, 210 - 160 * (3 * (i / 30) ** 2 - 2 * (i / 30) ** 3)) for i in range(31)]),
    "selfnametag": lambda p: (tag(p, 30, 150, 196, 70), person(p, 128, 90, 0.75)),
    "holdmyitems": lambda p: (p.rect(70, 110, 116, 120, 36, glass=True), [p.line((x, 110), (x, h)) for x, h in ((86, 48), (118, 30), (150, 40))], p.line((186, 150), (222, 110))),
    "swords": lambda p: sword(p, 52, 204, 214, 42),
    "nea": lambda p: (p.circle(128, 46, 26, glass=True), p.line((128, 76), (128, 150)), p.line((128, 96), (70, 130), (52, 90)), p.line((128, 96), (186, 70)),
                      p.line((128, 150), (90, 230)), p.line((128, 150), (170, 226)), p.arc(128, 120, 104, 300, 350), p.arc(128, 120, 104, 190, 240)),
    "realhands": lambda p: (p.rect(80, 96, 96, 130, 30, glass=True), [p.line((x, 96), (x, 40)) for x in (100, 128, 156)], p.line((80, 150), (44, 110))),
    "outline": lambda p: (sword(p, 60, 196, 196, 60), p.rect(26, 26, 204, 204, 30, width=6)),
    "zoom": lambda p: (p.circle(108, 108, 72, glass=True), p.line((160, 160), (226, 226), w=W + 8), p.line((80, 108), (136, 108)), p.line((108, 80), (108, 136))),
    "freelook": lambda p: (eye(p, 128, 128, 0.85), p.arc(128, 128, 116, 300, 420), p.fill([(214, 196), (236, 160), (196, 162)])),
    "shulker": lambda p: (p.rect(40, 50, 176, 172, 16, glass=True), p.line((40, 120), (216, 120)), p.line((40, 140), (216, 140)), p.dot(128, 186, 14)),
    "itemscroller": lambda p: ([p.rect(30 + i * 58, 150, 50, 50, 8, glass=True, width=W - 6) for i in range(4)], p.arc(128, 150, 96, 200, 340), p.fill([(226, 118), (196, 102), (206, 140)])),
    "rwhelper": lambda p: (p.arc(128, 96, 76, 180, 360), p.line((52, 96), (204, 96)), p.line((52, 96), (100, 170)), p.line((204, 96), (156, 170)), p.rect(92, 166, 72, 60, 8, glass=True)),
    "stardust": lambda p: (star(p, 96, 92, 56), star(p, 186, 60, 26), star(p, 190, 156, 36), p.line((36, 216), (220, 216)), p.dot(72, 184, 10), p.dot(130, 190, 8)),
    "handaura": lambda p: (p.circle(128, 136, 44), p.line((40, 60), (40, 100)), p.line((26, 60), (54, 60)), star(p, 206, 64, 30), p.line((200, 190), (230, 190)), p.line((215, 176), (215, 218)), p.dot(52, 200, 12)),
    "betterminecraft": lambda p: (cube(p, 116, 146, 78), star(p, 202, 56, 42)),
    "fthelper": lambda p: (clock(p, 108, 140, 84), star(p, 200, 54, 40)),
    "trajectories": lambda p: ([p.dot(30 + i * 22, 200 - 160 * math.sin(i / 8 * math.pi * 0.9), 9) for i in range(9)], p.circle(210, 196, 26)),
    "waypoints": lambda p: (p.d.chord([58, 24, 198, 164], 150, 390, fill=GLASS, outline=255, width=W), p.line((70, 130), (128, 230), (186, 130)), p.dot(128, 94, 22)),
    "chathelper": lambda p: (bubble(p, 24, 40, 170, 120), clock(p, 190, 186, 46)),
    "eathelper": lambda p: (p.d.ellipse([44, 60, 212, 228], fill=GLASS, outline=255, width=W), p.line((128, 64), (140, 24)), p.d.chord([128, 20, 200, 70], 90, 270, fill=255)),
    "friends": lambda p: (person(p, 104, 130, 1.0), p.line((196, 80), (196, 150)), p.line((160, 115), (232, 115))),
    "chattweaks": lambda p: (bubble(p, 24, 34, 208, 150), p.line((60, 84), (196, 84)), p.line((60, 128), (150, 128))),
    "nameprotect": lambda p: (tag(p, 24, 70, 150, 70), lock(p, 186, 160, 0.85)),
    "autogg": lambda p: (p.arc(80, 128, 54, 30, 330), p.line((80, 132), (128, 132), (128, 160)), p.arc(186, 128, 54, 30, 330), p.line((186, 132), (234, 132), (234, 160))),
    "commandsafe": lambda p: (p.poly([(128, 20), (214, 56), (200, 160), (128, 232), (56, 160), (42, 56)], glass=True), p.line((150, 70), (106, 180))),
    "lootbox": lambda p: (p.rect(40, 104, 176, 122, 12, glass=True), p.rect(30, 72, 196, 40, 10), p.line((128, 72), (128, 226)), p.arc(100, 56, 28, 0, 360), p.arc(156, 56, 28, 0, 360)),
    "optimizations": lambda p: (p.poly([(128, 20), (172, 80), (172, 180), (84, 180), (84, 80)], glass=True), p.line((84, 150), (50, 200)), p.line((172, 150), (206, 200)), p.dot(128, 100, 18), p.line((128, 196), (128, 236))),
    "sounds": lambda p: (p.poly([(30, 96), (76, 96), (130, 50), (130, 206), (76, 160), (30, 160)], glass=True), p.arc(130, 128, 50, 300, 420), p.arc(130, 128, 90, 300, 420)),
    "customsounds": lambda p: (p.d.ellipse([40, 166, 110, 222], fill=255), p.line((104, 190), (104, 44), (210, 26), (210, 160)), p.d.ellipse([146, 140, 216, 196], fill=255), p.line((104, 76), (210, 58))),
    "autosprint": lambda p: (p.circle(164, 46, 24, glass=True), p.line((150, 78), (122, 140), (80, 156)), p.line((122, 140), (150, 180), (130, 230)), p.line((122, 140), (90, 200), (40, 210)), p.line((144, 96), (200, 110))),
    "fastswap": lambda p: (p.rect(26, 70, 80, 80, 14, glass=True), p.rect(150, 106, 80, 80, 14), p.line((80, 200), (176, 200)), p.fill([(196, 200), (168, 182), (168, 218)]), p.line((176, 50), (80, 50)), p.fill([(60, 50), (88, 32), (88, 68)])),
    "fastxp": lambda p: (p.circle(150, 128, 70, glass=True), star(p, 150, 128, 34), p.line((20, 90), (64, 90)), p.line((30, 128), (64, 128)), p.line((20, 166), (64, 166))),
    "elytraswap": lambda p: (wing(p, 118, 120, 0.8, -1), wing(p, 138, 120, 0.8, 1), p.arc(128, 150, 96, 30, 150), p.fill([(46, 200), (56, 166), (80, 196)])),
    "autorespawn": lambda p: (p.arc(128, 128, 96, 40, 340), p.fill([(236, 150), (200, 130), (214, 174)]), heart(p, 128, 132, 0.5)),
    "dummy": lambda p: (p.circle(128, 52, 30, glass=True), p.line((128, 82), (128, 236)), p.line((40, 112), (216, 112)), p.rect(92, 132, 72, 50, 10, glass=True)),
    "serverguard": lambda p: (p.poly([(128, 20), (214, 56), (200, 160), (128, 232), (56, 160), (42, 56)], glass=True), p.line((86, 124), (118, 156), (174, 96))),
    "group": lambda p: (person(p, 128, 120, 0.95), person(p, 56, 150, 0.7, glass=False), person(p, 200, 150, 0.7, glass=False)),
    "online": lambda p: (p.d.chord([30, 50, 226, 190], 180, 360, fill=GLASS, outline=255, width=W), p.line((30, 120), (226, 120)), p.line((96, 160), (96, 230)), p.fill([(96, 236), (76, 206), (116, 206)]), p.line((160, 230), (160, 160)), p.fill([(160, 150), (140, 180), (180, 180)])),
    "discord": lambda p: (p.rect(24, 70, 208, 120, 60, glass=True), p.line((70, 130), (110, 130)), p.line((90, 110), (90, 150)), p.dot(168, 116, 12), p.dot(188, 144, 12)),
}


# Island: sieben kleine Icons, je ISLAND_FRAMES Bilder einer ruhigen Schleife (Reihenfolge wie Ui.ISLAND)
ISLAND_FRAMES = 16


def island_icon(name, f):
    """f = 0…1 durch die Schleife; Bewegungen sind klein, damit es neben Text ruhig bleibt"""
    p = Pen()
    t = 2 * math.pi * f
    if name == "person":  # Kopf nickt kaum merklich, Körper als Glas
        bob = 5 * math.sin(t)
        p.circle(128, 78 + bob, 40, glass=True)
        p.d.chord([52, 130, 204, 290], 180, 360, fill=GLASS, outline=255, width=W)
    elif name == "fps":  # vier Balken wie ein Pegel, wippen versetzt
        for i in range(4):
            h = 60 + 90 * (0.5 + 0.5 * math.sin(t + i * 1.3))
            x = 44 + i * 48
            p.d.rounded_rectangle([x, 212 - h, x + 28, 212], 14, fill=GLASS * 2 if i % 2 else 255)
    elif name == "cloud":  # Wolke mit einem Punkt, der nach oben und unten pendelt (Ping)
        # eine Silhouette aus drei Formen, Umriss als Rand der Fläche (keine Linien innen)
        shape = Image.new("L", (G, G), 0)
        sd = ImageDraw.Draw(shape)
        sd.ellipse([40, 80, 140, 180], fill=255)
        sd.ellipse([96, 44, 212, 160], fill=255)
        sd.rounded_rectangle([30, 124, 226, 186], 31, fill=255)
        from PIL import ImageFilter
        inner = shape.filter(ImageFilter.MinFilter(W + 1))
        p.img.paste(GLASS, (0, 0), inner)
        p.img.paste(255, (0, 0), ImageChops.subtract(shape, inner))
        y = 214 + 14 * math.sin(t)
        p.dot(98, y, 12)
        p.dot(158, 228 - 14 * math.sin(t), 12, 160)
    elif name == "clock":  # Minutenzeiger läuft einmal herum, Stundenzeiger ein Stück
        a, b = t - math.pi / 2, t / 12 - math.pi / 3
        p.circle(128, 128, 100, glass=True)
        p.line((128, 128), (128 + math.cos(a) * 72, 128 + math.sin(a) * 72), w=W - 4)
        p.line((128, 128), (128 + math.cos(b) * 46, 128 + math.sin(b) * 46))
        p.dot(128, 128, 14)
    elif name == "pin":  # Nadel hüpft leicht, der Ring am Boden atmet
        hop = 10 * abs(math.sin(t))
        p.d.chord([64, 24 - hop, 192, 152 - hop], 150, 390, fill=GLASS, outline=255, width=W)
        p.line((74, 116 - hop), (128, 200 - hop), (182, 116 - hop))
        p.dot(128, 86 - hop, 20)
        r = 46 + 10 * (1 - abs(math.sin(t)))
        p.d.ellipse([128 - r, 222 - r * 0.25, 128 + r, 222 + r * 0.25], outline=255, width=12)
    elif name == "signal":  # vier Balken füllen sich nacheinander (TPS)
        lit = int(f * 5) % 5
        for i in range(4):
            h = 50 + i * 46
            x = 40 + i * 50
            p.d.rounded_rectangle([x, 220 - h, x + 32, 220], 10, fill=255 if i < lit or lit == 0 else GLASS, outline=255, width=8)
    elif name == "gauge":  # Nadel schwingt weich hin und her (BPS)
        p.arc(128, 160, 100, 180, 360)
        for k in range(5):
            a = math.pi + k * math.pi / 4
            p.line((128 + math.cos(a) * 80, 160 + math.sin(a) * 80), (128 + math.cos(a) * 96, 160 + math.sin(a) * 96), w=10)
        a = math.pi + math.pi * (0.5 + 0.35 * math.sin(t))
        p.d.pieslice([28, 60, 228, 260], 180, math.degrees(a), fill=GLASS)
        p.line((128, 160), (128 + math.cos(a) * 82, 160 + math.sin(a) * 82))
        p.dot(128, 160, 18)
    return p.img


ISLAND = ["person", "fps", "cloud", "clock", "pin", "signal", "gauge"]


def fin():
    """Pfeil am Fadenkreuz: Navigationspfeil (abgerundetes Dreieck, unten eingekerbt), Spitze oben, mit weichem Schein; gefiltert"""
    from PIL import ImageFilter
    S = 1024
    shape = Image.new("L", (S, S), 0)
    # Spitze, rechte Ecke, Kerbe, linke Ecke; Ecken danach durch Weichzeichnen und Schwelle gerundet
    ImageDraw.Draw(shape).polygon([(512, 210), (790, 800), (512, 650), (234, 800)], fill=255)
    shape = shape.filter(ImageFilter.GaussianBlur(26)).point(lambda v: 255 if v > 150 else 0)
    shape = shape.filter(ImageFilter.GaussianBlur(3))
    glow = shape.filter(ImageFilter.GaussianBlur(70)).point(lambda v: min(255, int(v * 1.25)))
    img = ImageChops.lighter(shape, glow.point(lambda v: int(v * 0.8)))
    return img.resize((128, 128), Image.LANCZOS)


def module_order():
    catalog = (ROOT / "src/main/java/de/whitevisuals/Catalog.java").read_text(encoding="utf-8")
    return re.findall(r'module\("([a-z]+)"', catalog)


def draw_module(name):
    pen = Pen()
    ICONS[name](pen)
    return pen.img


def planet(frame):
    """Kugel mit Schattierung und Glanz, Ring geneigt; frame dreht die Ringneigung einmal im Kreis (sanftes Taumeln)"""
    S = 4 * G
    img = Image.new("L", (S, S), 0)
    phase = frame / FRAMES * 2 * math.pi
    tilt = math.radians(-22 + 8 * math.sin(phase))
    cx = cy = S / 2
    rad = S * 0.27
    # Kugel: von oben links beleuchtet, unten rechts dunkler (Glas: nie ganz durchsichtig)
    sphere = Image.new("L", (S, S), 0)
    px = sphere.load()
    lx, ly, lz = -0.5, -0.6, 0.62
    for y in range(int(cy - rad) - 1, int(cy + rad) + 2):
        for x in range(int(cx - rad) - 1, int(cx + rad) + 2):
            nx, ny = (x + 0.5 - cx) / rad, (y + 0.5 - cy) / rad
            d = nx * nx + ny * ny
            if d > 1:
                continue
            nz = math.sqrt(1 - d)
            light = max(0.0, nx * lx + ny * ly + nz * lz)
            band = 0.06 * math.sin((ny * math.cos(tilt) - nx * math.sin(tilt)) * 9)  # feine Bänder wie bei Saturn
            px[x, y] = int(255 * min(1.0, 0.42 + 0.55 * light + band))
    edge = Image.new("L", (S, S), 0)
    ImageDraw.Draw(edge).ellipse([cx - rad, cy - rad, cx + rad, cy + rad], outline=255, width=int(S * 0.018))
    sphere = ImageChops.lighter(sphere, edge)

    def ring(back):
        layer = Image.new("L", (S, S), 0)
        r = ImageDraw.Draw(layer)
        rx, ry = S * 0.46, S * 0.46 * (0.26 + 0.05 * math.cos(phase))
        r.ellipse([cx - rx, cy - ry, cx + rx, cy + ry], outline=255, width=int(S * 0.04))
        r.ellipse([cx - rx * 0.86, cy - ry * 0.86, cx + rx * 0.86, cy + ry * 0.86], outline=150, width=int(S * 0.016))
        # hintere Hälfte (oben) liegt hinter der Kugel, vordere (unten) davor
        r.rectangle([0, cy, S, S] if back else [0, 0, S, cy], fill=0)
        return layer.rotate(math.degrees(tilt), resample=Image.BICUBIC, center=(cx, cy))

    img = ImageChops.lighter(img, ring(True))
    cut = Image.new("L", (S, S), 0)
    ImageDraw.Draw(cut).ellipse([cx - rad - S * 0.012, cy - rad - S * 0.012, cx + rad + S * 0.012, cy + rad + S * 0.012], fill=255)
    img.paste(0, (0, 0), cut)  # Ring hinten von der Kugel verdeckt
    img = ImageChops.lighter(img, sphere)
    front = ring(False)
    gap = Image.new("L", (S, S), 0)  # schmale dunkle Fuge, wo der Ring vor der Kugel liegt
    gap.paste(front.point(lambda v: 255 if v > 0 else 0).filter(__import__("PIL.ImageFilter").ImageFilter.MaxFilter(9)), (0, 0))
    img.paste(0, (0, 0), ImageChops.multiply(gap, sphere.point(lambda v: 255 if v > 0 else 0)))
    img = ImageChops.lighter(img, front)
    ImageDraw.Draw(img).ellipse([cx - rad * 0.55, cy - rad * 0.62, cx - rad * 0.3, cy - rad * 0.37], fill=255)  # Glanz
    return img.resize((G, G), Image.LANCZOS)


def white(mask):
    out = Image.new("RGBA", mask.size, (255, 255, 255, 0))
    out.putalpha(mask)
    return out


def main():
    order = module_order()
    missing = [m for m in order if m not in ICONS]
    assert not missing, f"Ohne Icon: {missing}"
    masters = [draw_module(name) for name in order]
    out = ASSETS / "modicons"
    out.mkdir(parents=True, exist_ok=True)
    for size in SIZES:
        strip = Image.new("L", (size * len(masters), size), 0)
        for i, master in enumerate(masters):
            strip.paste(master.resize((size, size), Image.LANCZOS), (i * size, 0))
        white(strip).save(out / f"{size}.png", optimize=True)
    frames = [planet(f) for f in range(FRAMES)]
    out = ASSETS / "planet"
    out.mkdir(parents=True, exist_ok=True)
    for size in SIZES:
        strip = Image.new("L", (size * FRAMES, size), 0)
        for i, frame in enumerate(frames):
            strip.paste(frame.resize((size, size), Image.LANCZOS), (i * size, 0))
        white(strip).save(out / f"{size}.png", optimize=True)
    island = [island_icon(name, f / ISLAND_FRAMES) for name in ISLAND for f in range(ISLAND_FRAMES)]
    out = ASSETS / "island"
    out.mkdir(parents=True, exist_ok=True)
    for size in SIZES:
        strip = Image.new("L", (size * len(island), size), 0)
        for i, frame in enumerate(island):
            strip.paste(frame.resize((size, size), Image.LANCZOS), (i * size, 0))
        white(strip).save(out / f"{size}.png", optimize=True)
    white(fin()).save(ASSETS / "fin.png")
    (ASSETS / "fin.png.mcmeta").write_text('{"texture": {"blur": true}}\n', encoding="utf-8")  # weich gefiltert, auch gedreht glatt
    print("ok", len(masters), "Modul-Icons,", FRAMES, "Planeten-Bilder,", len(SIZES), "Größen")
    if "--preview" in __import__("sys").argv:
        sheet = Image.new("L", (16 * 72, ((len(masters) + 15) // 16 + 3) * 72), 0)
        for i, master in enumerate(masters + frames[:8] + island[::4]):
            sheet.paste(master.resize((64, 64), Image.LANCZOS), ((i % 16) * 72 + 4, (i // 16) * 72 + 4))
        sheet.save(ROOT / "build/icons-preview.png")


if __name__ == "__main__":
    main()
