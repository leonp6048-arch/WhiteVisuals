"""Spielkarten (4 x 2 Felder: sieben Bildseiten, eine Rückseite), Eis (links klar, rechts gerissen) und Sprungkreis (links Raureif, rechts Lotusblatt), selbst gemalt."""
import math
import random
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

OUT = Path(__file__).parent.parent / "src/main/resources/assets/whitevisuals/textures/effect"
W, H, K = 128, 192, 4  # Feld und Übermalung
INK, RED, GREEN, ICE = (18, 22, 30), (214, 38, 62), (77, 255, 181), (232, 244, 251)


def suit(d, kind, x, y, s, fill):
    if kind == "diamond":
        d.polygon([(x, y - s), (x + s * 0.72, y), (x, y + s), (x - s * 0.72, y)], fill=fill)
        return
    flip = 1 if kind == "heart" else -1
    if kind == "club":
        for dx, dy in ((0, -0.48), (-0.5, 0.18), (0.5, 0.18)):
            d.ellipse([x + (dx - 0.44) * s, y + (dy - 0.44) * s, x + (dx + 0.44) * s, y + (dy + 0.44) * s], fill=fill)
    else:  # Herz, Pik = umgedrehtes Herz mit Fuß
        pts = []
        for i in range(60):
            t = math.tau * i / 60
            pts.append((x + 16 * math.sin(t) ** 3 / 17 * s,
                        y - flip * (13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t) + 2) / 17 * s))
        d.polygon(pts, fill=fill)
    if kind != "heart":
        d.polygon([(x, y), (x + s * 0.42, y + s), (x - s * 0.42, y + s)], fill=fill)


def blank():
    im = Image.new("RGBA", (W * K, H * K))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle([2 * K, 2 * K, (W - 2) * K, (H - 2) * K], 12 * K, fill=(250, 251, 253), outline=(170, 180, 195), width=K)
    return im, d


def face(rank, kind):
    im, _ = blank()
    top = Image.new("RGBA", im.size)
    d = ImageDraw.Draw(top)
    fill = RED if kind in ("heart", "diamond") else INK
    d.text((19 * K, 23 * K), rank, font=ImageFont.truetype("georgiab.ttf", (24 if len(rank) > 1 else 30) * K), fill=fill, anchor="mm")
    suit(d, kind, 19 * K, 50 * K, 10 * K, fill)
    im.alpha_composite(top)
    im.alpha_composite(top.rotate(180))
    d = ImageDraw.Draw(im)
    cx, cy = W * K / 2, H * K / 2
    if rank == "A":
        suit(d, kind, cx, cy, 34 * K, fill)
    elif rank == "10":
        for x in (-20, 20):
            for y in (-54, -18, 18, 54):
                suit(d, kind, cx + x * K, cy + y * K, 11 * K, fill)
        for y in (-36, 36):
            suit(d, kind, cx, cy + y * K, 11 * K, fill)
    else:  # Bildkarte: eigenes Ornament statt Figur, punktsymmetrisch
        half = Image.new("RGBA", im.size)
        h = ImageDraw.Draw(half)
        gold = (226, 176, 74)
        h.rectangle([34 * K, 30 * K, 94 * K, 96 * K], fill=ICE)
        points = {"K": 5, "Q": 3, "J": 2}[rank]
        crown = [(44 * K, 62 * K)]
        for i in range(points):
            crown += [((44 + 40 * (i + 0.5) / points) * K, 38 * K), ((44 + 40 * (i + 1) / points) * K, (62 if i == points - 1 else 54) * K)]
        h.polygon(crown + [(84 * K, 68 * K), (44 * K, 68 * K)], fill=gold, outline=INK)
        for i in range(points):
            px = (44 + 40 * (i + 0.5) / points) * K
            h.ellipse([px - 3 * K, 35 * K, px + 3 * K, 41 * K], fill=fill)
        for i in range(4):
            h.line([(34 * K, (74 + i * 6) * K), (64 * K, (86 + i * 6) * K), (94 * K, (74 + i * 6) * K)], fill=fill if i % 2 else gold, width=3 * K)
        half.paste((0, 0, 0, 0), (0, H * K // 2, W * K, H * K))
        im.alpha_composite(half)
        im.alpha_composite(half.rotate(180))
        d = ImageDraw.Draw(im)
        d.rectangle([34 * K, 30 * K, 94 * K, 162 * K], outline=INK, width=K)
        suit(d, kind, cx, cy, 13 * K, fill)
    return im


def back():
    im, d = blank()
    d.rounded_rectangle([9 * K, 9 * K, (W - 9) * K, (H - 9) * K], 7 * K, fill=(8, 34, 28), outline=GREEN, width=2 * K)
    for i in range(-14, 24):  # Rautengitter
        for s in (1, -1):
            x = i * 13 * K if s == 1 else W * K - i * 13 * K
            d.line([(x, 14 * K), (x + s * 164 * K, 178 * K)], fill=(26, 112, 84), width=K)
    clean, frame = blank()[0], Image.new("L", im.size)
    ImageDraw.Draw(frame).rounded_rectangle([9 * K, 9 * K, (W - 9) * K, (H - 9) * K], 7 * K, fill=255)
    im = Image.composite(im, clean, frame)
    d = ImageDraw.Draw(im)
    d.rounded_rectangle([9 * K, 9 * K, (W - 9) * K, (H - 9) * K], 7 * K, outline=GREEN, width=2 * K)
    cx, cy = W * K / 2, H * K / 2
    d.ellipse([cx - 32 * K, cy - 32 * K, cx + 32 * K, cy + 32 * K], fill=(8, 34, 28), outline=GREEN, width=2 * K)
    d.text((cx, cy), "A", font=ImageFont.truetype(str(Path(__file__).parent / "pinyon.ttf"), 56 * K), fill=ICE, anchor="mm")
    return im


def cards():
    sheet = Image.new("RGBA", (W * 4, H * 2))
    faces = [face("A", "spade"), face("K", "heart"), face("Q", "club"), face("J", "diamond"), face("10", "heart"), face("A", "diamond"), face("10", "spade"), back()]
    for i, im in enumerate(faces):
        sheet.paste(im.resize((W, H), Image.LANCZOS), (i % 4 * W, i // 4 * H))
    sheet.save(OUT / "cards.png")


def ice():
    rnd, n = random.Random(7), 128
    base = Image.new("RGBA", (n * 2, n * 2), (176, 222, 250, 120))
    d = ImageDraw.Draw(base, "RGBA")
    for _ in range(26):  # Schlieren und Einschlüsse
        x, y, l = rnd.random() * 256, rnd.random() * 256, 30 + rnd.random() * 90
        d.line([(x, y), (x + l, y - l * 0.6)], fill=(255, 255, 255, 40 + rnd.randrange(70)), width=rnd.randrange(3, 16))
    base = base.filter(ImageFilter.GaussianBlur(4))
    d = ImageDraw.Draw(base, "RGBA")
    for _ in range(60):
        x, y, r = rnd.random() * 256, rnd.random() * 256, 1 + rnd.random() * 2.5
        d.ellipse([x - r, y - r, x + r, y + r], fill=(255, 255, 255, 170))
    cracked = base.copy()
    d = ImageDraw.Draw(cracked, "RGBA")

    def crack(x, y, a, l, w):
        for _ in range(int(l)):
            a += rnd.uniform(-0.55, 0.55)
            nx, ny = x + math.cos(a) * 11, y + math.sin(a) * 11
            d.line([(x + 1.5, y + 1.5), (nx + 1.5, ny + 1.5)], fill=(40, 92, 140, 200), width=w)
            d.line([(x, y), (nx, ny)], fill=(255, 255, 255, 255), width=w)
            x, y = nx, ny
            if w > 1 and rnd.random() < 0.3:
                crack(x, y, a + rnd.choice((-1, 1)) * 0.9, l * 0.5, w - 1)

    for i in range(7):
        crack(128 + rnd.uniform(-30, 30), 128 + rnd.uniform(-30, 30), math.tau * i / 7, 13, 4)
    sheet = Image.new("RGBA", (n * 2, n))
    for i, im in enumerate((base, cracked)):
        sheet.paste(im.resize((n, n), Image.LANCZOS), (i * n, 0))
    sheet.save(OUT / "ice.png")


def jump():
    n, k = 512, 2
    s = n * k
    core = Image.new("L", (s, s))
    d = ImageDraw.Draw(core)
    c = s / 2

    def ray(a, r0, r1, w, side=0.0, spread=0.0):
        """Strich entlang des Arms a von r0 bis r1; side, spread: Ansatz auf dem Arm, Winkel dazu"""
        x, y = c + math.cos(a) * side * s, c + math.sin(a) * side * s
        b = a + spread
        p, q = (x + math.cos(b) * r0 * s, y + math.sin(b) * r0 * s), (x + math.cos(b) * r1 * s, y + math.sin(b) * r1 * s)
        d.line([p, q], fill=255, width=int(w * k))
        for e in (p, q):
            d.ellipse([e[0] - w * k / 2, e[1] - w * k / 2, e[0] + w * k / 2, e[1] + w * k / 2], fill=255)

    for i in range(6):
        a = math.tau * i / 6
        ray(a, 0, 0.45, 9)
        for at, long, w in ((0.09, 0.085, 6), (0.16, 0.13, 7), (0.235, 0.15, 7), (0.305, 0.105, 6), (0.365, 0.06, 5)):
            for sign in (-1, 1):
                ray(a, 0, long, w, at, sign * math.pi / 3)
                if long > 0.1:  # Seitenäste an den langen Ästen
                    x = a + sign * math.pi / 3
                    bx, by = math.cos(a) * at + math.cos(x) * long * 0.6, math.sin(a) * at + math.sin(x) * long * 0.6
                    ray(math.atan2(by, bx), 0, 0.035, 4, math.hypot(bx, by), a - math.atan2(by, bx))
        ray(a + math.pi / 6, 0, 0.1, 5)
    frost = Image.new("RGBA", (s, s), (255, 255, 255, 0))
    glow = core.filter(ImageFilter.GaussianBlur(9 * k)).point(lambda v: int(v * 0.55))
    frost.putalpha(ImageChops.lighter(core.filter(ImageFilter.GaussianBlur(0.8 * k)), glow))

    # Blütenblatt: Ansatz unten, Spitze oben; halbdurchsichtig, am Rand dichter, mit hellen Adern
    def edge(t):
        return 0.46 * math.sin(math.pi * t ** 0.78) ** 0.8 * (1 - 0.25 * t)

    steps = [i / 160 for i in range(161)]
    left = [(c - edge(t) * s, (0.985 - 0.97 * t) * s) for t in steps]
    right = [(2 * c - x, y) for x, y in left]
    shape = Image.new("L", (s, s))
    ImageDraw.Draw(shape).polygon(left + right[::-1], fill=255)
    inner = shape.filter(ImageFilter.GaussianBlur(26 * k))
    body = ImageChops.multiply(shape, inner.point(lambda v: 235 - int(v * 0.3)))
    veins = Image.new("L", (s, s))
    d = ImageDraw.Draw(veins)
    for f in (-0.72, -0.46, -0.22, 0, 0.22, 0.46, 0.72):
        d.line([(c + f * edge(t) * s, (0.985 - 0.97 * t) * s) for t in steps[4:150]], fill=210 if f else 255, width=int((4 if f else 6) * k), joint="curve")
    d.line(left + right[::-1] + left[:2], fill=255, width=9 * k, joint="curve")
    alpha = ImageChops.lighter(body, veins.filter(ImageFilter.GaussianBlur(0.9 * k)))
    # Helligkeit statt Deckkraft trägt die Adern: der Blattkörper ist etwas dunkler
    ramp = Image.linear_gradient("L").resize((s, s)).point(lambda v: 205 - int(v * 0.42))  # zum Ansatz hin dunkler: trennt die Blattlagen
    tone = ImageChops.lighter(ImageChops.multiply(shape, ramp), veins.filter(ImageFilter.GaussianBlur(1.5 * k)))
    petal = Image.merge("RGBA", (tone, tone, tone, alpha))
    sheet = Image.new("RGBA", (n * 2, n))
    sheet.paste(frost.resize((n, n), Image.LANCZOS), (0, 0))
    sheet.paste(petal.resize((n, n), Image.LANCZOS), (n, 0))
    sheet.save(OUT / "jump.png")


cards()
ice()
jump()
