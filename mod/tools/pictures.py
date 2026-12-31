"""Eingebaute Bilder für „Bild über dem Kopf“: gewölbte, glänzende Motive mit farbigem Schein (512×512)."""
import math
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageChops

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/whitevisuals/textures/picture"
S = 1024


def heart():
    pts = []
    for i in range(200):
        t = math.pi * 2 * i / 200
        x = 16 * math.sin(t) ** 3
        y = -(13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t))
        pts.append((512 + x * 26, 470 + y * 26))
    return pts


def star(points=5, outer=420, inner=180):
    return [(512 + math.cos(math.pi * i / points - math.pi / 2) * (outer if i % 2 == 0 else inner),
             540 + math.sin(math.pi * i / points - math.pi / 2) * (outer if i % 2 == 0 else inner)) for i in range(points * 2)]


def crown():
    return [(170, 760), (170, 360), (340, 560), (512, 250), (684, 560), (854, 360), (854, 760)]


def ghost():
    pts = [(512 + math.cos(a) * 300, 470 + math.sin(a) * 300) for a in [math.pi + math.pi * i / 40 for i in range(41)]]
    for i in range(7):
        x = 812 - i * 100
        pts.append((x, 820 if i % 2 == 0 else 740))
    return pts


def flame():
    """Tropfen mit Spitze oben, die leicht zur Seite züngelt"""
    pts = []
    for i in range(160):
        t = math.pi * 2 * i / 160
        y = -math.cos(t)
        x = math.sin(t) * math.sin(t / 2) ** 1.6
        bend = (1 - (y + 1) / 2) ** 2 * 0.35  # oben zur Seite geneigt
        pts.append((512 + (x + bend) * 330, 560 + y * 360))
    return pts


def mask(draw, soft=3):
    """Form zeichnen (Fläche S×S), Ecken leicht gerundet"""
    img = Image.new("L", (S, S), 0)
    draw(ImageDraw.Draw(img))
    if soft:
        img = img.filter(ImageFilter.GaussianBlur(soft * 3)).point(lambda v: 255 if v > 128 else 0).filter(ImageFilter.GaussianBlur(1.6))
    return img


def cut(a, b):
    return ImageChops.subtract(a, b)


def poly(points, soft=3):
    return mask(lambda d: d.polygon(points, fill=255), soft)


def oval(*boxes):
    return mask(lambda d: [d.ellipse(b, fill=255) for b in boxes], 0).filter(ImageFilter.GaussianBlur(1.6))


def line(points, width):
    return mask(lambda d: (d.line(points, fill=255, width=width, joint="curve"), [d.ellipse([x - width / 2, y - width / 2, x + width / 2, y + width / 2], fill=255) for x, y in (points[0], points[-1])]), 0).filter(ImageFilter.GaussianBlur(1.6))


def spin(count, make, cx=512, cy=512):
    """make() je Drehung um die Mitte, zusammengelegt"""
    base, out = make(), Image.new("L", (S, S), 0)
    for i in range(count):
        out = ImageChops.lighter(out, base.rotate(360 / count * i, Image.BICUBIC, center=(cx, cy)))
    return out


def ring(cx, cy, rx, ry, tilt, a0, a1, width):
    c, s = math.cos(tilt), math.sin(tilt)
    pts = [(cx + rx * math.cos(t) * c - ry * math.sin(t) * s, cy + rx * math.cos(t) * s + ry * math.sin(t) * c) for t in (a0 + (a1 - a0) * i / 90 for i in range(91))]
    return line(pts, width)


def saturn():
    ball = oval([282, 282, 742, 742])
    back, front = (ring(512, 512, 440, 118, -0.38, a, a + math.pi, 58) for a in (math.pi, 0))
    return [(cut(back, ball), (120, 90, 220), (225, 205, 255), 26), (ball, (214, 84, 60), (255, 214, 140), 150), (front, (120, 90, 220), (240, 226, 255), 26)]


def bolt():
    return [(poly([(600, 90), (250, 570), (470, 570), (400, 934), (780, 420), (545, 420), (690, 90)], 4), (255, 150, 20), (255, 244, 130), 60)]


def diamond():
    top, girdle, tip = 250, 420, 860
    faces = [([(300, top), (150, girdle), (370, girdle)], 0.55), ([(300, top), (512, top), (370, girdle)], 0.95), ([(512, top), (654, girdle), (370, girdle)], 0.75), ([(512, top), (724, top), (654, girdle)], 1.0),
             ([(724, top), (874, girdle), (654, girdle)], 0.45), ([(150, girdle), (370, girdle), (512, tip)], 0.7), ([(370, girdle), (654, girdle), (512, tip)], 0.95), ([(654, girdle), (874, girdle), (512, tip)], 0.35)]
    return [(poly(points, 0), tuple(int(c * (0.35 + 0.65 * k)) for c in (60, 190, 255)), tuple(int(110 + (c - 110) * k) for c in (225, 252, 255)), 22) for points, k in faces]


def butterfly():
    def side(x):
        flip = lambda pts: [(512 + (px - 512) * x, py) for px, py in pts]
        return (poly(flip([(520, 480), (600, 270), (760, 170), (910, 190), (930, 330), (850, 480), (680, 550), (524, 540)]), 14), poly(flip([(522, 540), (680, 560), (800, 640), (790, 770), (690, 850), (590, 760), (530, 620)]), 14))
    a, b = side(1), side(-1)
    fore, hind = ImageChops.lighter(a[0], b[0]), ImageChops.lighter(a[1], b[1])
    spots = oval([790, 250, 860, 320], [164, 250, 234, 320], [668, 700, 728, 760], [296, 700, 356, 760])
    return [(hind, (110, 60, 230), (220, 170, 255), 60), (fore, (40, 120, 255), (150, 235, 255), 70), (spots, (255, 190, 220), (255, 255, 255), 20),
            (line([(512, 400), (512, 720)], 40), (20, 22, 50), (110, 120, 180), 18), (ImageChops.lighter(line([(512, 410), (470, 320), (410, 270)], 14), line([(512, 410), (554, 320), (614, 270)], 14)), (20, 22, 50), (110, 120, 180), 8)]


def sakura():
    petal = lambda: cut(mask(lambda d: d.ellipse([388, 96, 636, 500], fill=255), 0), poly([(512, 190), (450, 60), (574, 60)], 0)).filter(ImageFilter.GaussianBlur(2))
    layers = [(petal().rotate(72 * i, Image.BICUBIC, center=(512, 520)), (240, 110, 160), (255, 226, 236), 60) for i in range(5)]
    dots = Image.new("L", (S, S), 0)
    for i in range(10):
        a, r = math.pi * i / 5 + 0.3, 112 if i % 2 else 84
        x, y = 512 + math.cos(a) * r, 520 + math.sin(a) * r
        dots = ImageChops.lighter(dots, ImageChops.lighter(line([(512, 520), (x, y)], 8), oval([x - 15, y - 15, x + 15, y + 15])))
    return layers + [(dots, (214, 40, 100), (255, 200, 90), 12)]


def skull():
    head = ImageChops.lighter(oval([222, 150, 802, 690]), poly([(340, 560), (684, 560), (664, 840), (360, 840)], 12))
    holes = ImageChops.lighter(oval([310, 400, 474, 580], [550, 400, 714, 580]), poly([(512, 580), (470, 670), (554, 670)], 5))
    teeth = ImageChops.lighter(line([(450, 750), (450, 850)], 16), line([(574, 750), (574, 850)], 16))
    glow = oval([362, 460, 422, 520], [602, 460, 662, 520])
    return [(head, (176, 186, 214), (255, 255, 255), 130), (ImageChops.lighter(holes, teeth), (12, 14, 26), (40, 44, 70), 30), (glow, (60, 220, 255), (220, 255, 255), 20)]


def snowflake():
    arm = lambda: ImageChops.lighter(line([(512, 512), (512, 110)], 44), ImageChops.lighter(line([(400, 170), (512, 290), (624, 170)], 38), line([(424, 320), (512, 410), (600, 320)], 34)))
    return [(spin(6, arm), (70, 160, 255), (235, 252, 255), 26)]


def cat():
    head = ImageChops.lighter(oval([196, 300, 828, 840]), poly([(214, 560), (226, 150), (450, 330), (574, 330), (798, 150), (810, 560)], 10))
    ears = ImageChops.lighter(poly([(280, 390), (276, 244), (384, 332)], 5), poly([(744, 390), (748, 244), (640, 332)], 5))
    eyes, pupils, shine = oval([318, 484, 450, 640], [574, 484, 706, 640]), oval([360, 494, 408, 630], [616, 494, 664, 630]), oval([392, 512, 424, 544], [648, 512, 680, 544])
    nose = poly([(478, 660), (546, 660), (512, 700)], 5)
    whisk = Image.new("L", (S, S), 0)
    for pts in ([(270, 680), (110, 650)], [(270, 716), (116, 744)], [(754, 680), (914, 650)], [(754, 716), (908, 744)], [(512, 696), (512, 724), (470, 754), (436, 742)], [(512, 724), (554, 754), (588, 742)]):
        whisk = ImageChops.lighter(whisk, line(pts, 11))
    return [(head, (24, 24, 38), (104, 106, 140), 120), (ears, (220, 90, 140), (255, 180, 205), 16), (eyes, (30, 190, 120), (190, 255, 170), 40), (pupils, (4, 6, 12), (20, 24, 40), 14), (shine, (240, 250, 255), (255, 255, 255), 8), (nose, (230, 90, 130), (255, 180, 200), 12), (whisk, (190, 195, 220), (255, 255, 255), 6)]


def sword():
    turn = lambda img: img.rotate(-45, Image.BICUBIC, center=(512, 512))
    left, right = poly([(512, 40), (450, 130), (450, 690), (512, 690)], 0), poly([(512, 40), (574, 130), (574, 690), (512, 690)], 0)
    return [(turn(left), (110, 200, 240), (255, 255, 255), 18), (turn(right), (40, 120, 190), (170, 230, 255), 18), (turn(line([(330, 706), (420, 690), (604, 690), (694, 706)], 54)), (200, 130, 30), (255, 236, 150), 24),
            (turn(line([(512, 730), (512, 890)], 50)), (50, 34, 90), (150, 120, 220), 22), (turn(oval([462, 880, 562, 980])), (200, 130, 30), (255, 236, 150), 34), (turn(oval([482, 662, 542, 722])), (220, 40, 90), (255, 190, 210), 20)]


def infinity():
    pts = [(512 + 380 * math.cos(t) / (1 + math.sin(t) ** 2), 512 + 500 * math.sin(t) * math.cos(t) / (1 + math.sin(t) ** 2)) for t in (math.pi * 2 * i / 200 - 0.6 for i in range(201))]
    return [(line(pts[:101], 96), (30, 180, 200), (190, 255, 236), 44), (line(pts[95:], 96), (130, 70, 240), (230, 200, 255), 44)]


def moon():
    shape = cut(oval([172, 162, 852, 842]), oval([346, 90, 926, 690]))
    craters = ImageChops.multiply(oval([250, 540, 330, 620], [330, 690, 384, 744], [480, 740, 556, 816], [236, 430, 276, 470]), shape)
    dot = ImageChops.lighter(poly(star(4, 96, 26), 0).transform((S, S), Image.AFFINE, (1, 0, -170, 0, 1, 180)), poly(star(4, 60, 17), 0).transform((S, S), Image.AFFINE, (1, 0, -60, 0, 1, 20)))
    return [(shape, (120, 120, 230), (250, 246, 255), 90), (craters, (130, 128, 214), (190, 186, 246), 14), (dot, (255, 200, 90), (255, 255, 220), 10)]


def gems(*spots):
    return oval(*[[x - r, y - r, x + r, y + r] for x, y, r in spots])


SHAPES = {
    "heart": lambda: [(poly(heart(), 4), (226, 20, 74), (255, 140, 166), 150)],
    "star": lambda: [(poly(star(), 8), (255, 156, 14), (255, 244, 140), 110)],
    "crown": lambda: [(poly(crown(), 6), (226, 132, 16), (255, 236, 130), 70), (line([(190, 730), (834, 730)], 76), (190, 100, 10), (255, 220, 110), 30),
                      (gems((512, 730, 34), (330, 730, 24), (694, 730, 24)), (214, 20, 80), (255, 170, 200), 24), (gems((170, 344, 40), (512, 232, 46), (854, 344, 40)), (40, 150, 255), (210, 244, 255), 34)],
    "ghost": lambda: [(poly(ghost(), 8), (150, 164, 236), (255, 255, 255), 130), (oval([388, 400, 470, 530], [554, 400, 636, 530]), (24, 24, 60), (70, 70, 120), 24), (oval([412, 420, 442, 456], [578, 420, 608, 456]), (255, 255, 255), (255, 255, 255), 4),
                      (oval([468, 570, 556, 640]), (24, 24, 60), (70, 70, 120), 16), (oval([312, 540, 376, 584], [648, 540, 712, 584]), (255, 150, 190), (255, 190, 215), 14)],
    "flame": lambda: [(poly(flame(), 6), (226, 40, 10), (255, 160, 40), 110), (poly([(512 + (x - 540) * 0.6, 690 + (y - 560) * 0.6) for x, y in flame()], 6), (255, 140, 10), (255, 236, 120), 70), (poly([(512 + (x - 545) * 0.3, 780 + (y - 560) * 0.32) for x, y in flame()], 4), (255, 226, 120), (255, 255, 236), 40)],
    "moon": moon, "ringplanet": saturn, "bolt": bolt, "gemstone": diamond, "butterfly": butterfly, "sakura": sakura, "skull": skull, "snowflake": snowflake, "cat": cat, "sword": sword, "infinity": infinity,
}


def render(layers):
    """Jede Lage gewölbt und von links oben beleuchtet, das Ganze mit farbigem Schein und dunkler Kante"""
    half = S // 2
    out, whole, tint = np.zeros((half, half, 3)), np.zeros((half, half)), np.zeros(3)
    yy = np.linspace(0, 1, half)[:, None]
    light = np.array([-0.5, -0.66, 0.56])
    for shape, deep, bright, bulge in layers:
        m = np.asarray(shape.resize((half, half), Image.LANCZOS), float) / 255
        rounds = [bulge / 2 * k for k in (1, 0.5, 0.25, 0.12)]
        high = sum(np.asarray(Image.fromarray((m * 255).astype("uint8")).filter(ImageFilter.GaussianBlur(max(1, r))), float) / 255 * r for r in rounds) * m
        gy, gx = np.gradient(high)
        n = np.stack([-gx, -gy, np.full_like(gx, 0.62)], -1)
        n /= np.linalg.norm(n, axis=-1, keepdims=True)
        lit = np.clip((n * light).sum(-1), 0, 1)
        gloss = np.clip((n * np.array([-0.32, -0.42, 0.85])).sum(-1), 0, 1) ** 38
        bounce = np.clip((n * np.array([0.6, 0.7, 0.35])).sum(-1), 0, 1) ** 3
        k = np.clip(0.18 + lit * 0.95 - yy * 0.18, 0, 1)[..., None]
        color = np.array(deep, float) * (0.72 + 0.28 * k) * (1 - k) + np.array(bright, float) * k
        color = color + (np.array(bright, float) * 0.42) * bounce[..., None] + 255 * (gloss * 0.75)[..., None]
        shade = np.asarray(Image.fromarray((m * 255).astype("uint8")).filter(ImageFilter.GaussianBlur(9)), float)[..., None] / 255
        out = out * (1 - 0.4 * np.roll(shade, 6, axis=0) * (whole > 0)[..., None])  # Schatten auf der Lage darunter
        out = out * (1 - m[..., None]) + np.clip(color, 0, 255) * m[..., None]
        whole = np.maximum(whole, m)
        tint += np.array(deep, float) * 0.5 * m.mean() + np.array(bright, float) * 0.5 * m.mean()
    tint = tint / max(1, tint.max()) * 255
    body = Image.fromarray((whole * 255).astype("uint8"))
    halo = np.maximum(np.asarray(body.filter(ImageFilter.GaussianBlur(26)), float) * 0.62, np.asarray(body.filter(ImageFilter.GaussianBlur(9)), float) * 0.5) / 255
    alpha = whole + halo * (1 - whole)
    rgb = (out * whole[..., None] + tint * (halo * (1 - whole))[..., None]) / np.clip(alpha, 1e-3, None)[..., None]
    return Image.fromarray(np.dstack([np.clip(rgb, 0, 255), alpha * 255]).astype("uint8"), "RGBA")


CURSORS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/whitevisuals/textures/cursor"


def cursors():
    """Mauszeiger (64×64, Spitze oben links bei 0,0): Pfeil, Punkt, Ring, Kreuz; weiß mit dunklem Rand, wird getönt"""
    CURSORS.mkdir(parents=True, exist_ok=True)
    def finish(shape, name):
        shape = shape.filter(ImageFilter.GaussianBlur(3)).point(lambda v: 255 if v > 128 else 0).filter(ImageFilter.GaussianBlur(1.5))
        border = shape.filter(ImageFilter.MaxFilter(25)).filter(ImageFilter.GaussianBlur(3))
        out = Image.new("RGBA", (S // 2, S // 2), (0, 0, 0, 0))
        dark = Image.new("RGBA", out.size, (0, 0, 0, 0)); dark.putalpha(border.point(lambda v: int(v * 0.8)))
        light = Image.new("RGBA", out.size, (255, 255, 255, 0)); light.putalpha(shape)
        out.alpha_composite(dark); out.alpha_composite(light)
        out.resize((64, 64), Image.LANCZOS).save(CURSORS / f"{name}.png")
    size = S // 2
    m = Image.new("L", (size, size), 0)
    ImageDraw.Draw(m).polygon([(24, 24), (24, 380), (120, 290), (190, 440), (250, 410), (182, 266), (310, 262)], fill=255)
    finish(m, "arrow")
    m = Image.new("L", (size, size), 0); ImageDraw.Draw(m).ellipse([180, 180, 332, 332], fill=255); finish(m, "dot")
    m = Image.new("L", (size, size), 0); d = ImageDraw.Draw(m); d.ellipse([120, 120, 392, 392], fill=255); d.ellipse([170, 170, 342, 342], fill=0); d.ellipse([236, 236, 276, 276], fill=255); finish(m, "ring")
    m = Image.new("L", (size, size), 0); d = ImageDraw.Draw(m); d.rectangle([236, 90, 276, 422], fill=255); d.rectangle([90, 236, 422, 276], fill=255); finish(m, "cross")


WINGS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/whitevisuals/textures/effect"


def wing():
    """Schmetterlingsflügel (rechts, Ansatz links mittig): großer Vorderflügel, runder Hinterflügel, Adern, Augenflecken,
    leuchtender Rand; weiß/grau, die Farbe kommt beim Zeichnen dazu (getönt)"""
    W = 512
    shape = Image.new("L", (W, W), 0)
    d = ImageDraw.Draw(shape)
    fore = [(20, 250), (120, 120), (260, 40), (420, 30), (470, 90), (430, 190), (300, 250), (160, 262)]
    hind = [(20, 262), (150, 270), (280, 300), (360, 380), (330, 470), (220, 480), (110, 400), (30, 300)]
    d.polygon(fore, fill=255)
    d.polygon(hind, fill=255)
    shape = shape.filter(ImageFilter.GaussianBlur(9)).point(lambda v: 255 if v > 120 else 0).filter(ImageFilter.GaussianBlur(1.5))
    # Fläche: innen dunkler (Grundton), zum Rand heller
    inner = shape.filter(ImageFilter.MinFilter(41)).filter(ImageFilter.GaussianBlur(25))
    body = ImageChops.subtract(shape, inner.point(lambda v: int(v * 0.45)))
    veins = Image.new("L", (W, W), 0)
    vd = ImageDraw.Draw(veins)
    for end in [(420, 40), (450, 110), (380, 200), (250, 240), (330, 420), (220, 470), (120, 380)]:
        vd.line([(24, 256), end], fill=255, width=5)
    veins = ImageChops.multiply(veins.filter(ImageFilter.GaussianBlur(1.2)), shape)
    body = ImageChops.subtract(body, veins.point(lambda v: int(v * 0.55)))
    spots = Image.new("L", (W, W), 0)
    sd = ImageDraw.Draw(spots)
    sd.ellipse([330, 70, 400, 140], fill=255)
    sd.ellipse([230, 360, 290, 420], fill=255)
    spots = spots.filter(ImageFilter.GaussianBlur(6))
    body = ImageChops.lighter(body, ImageChops.multiply(spots, shape))
    rim = ImageChops.subtract(shape, shape.filter(ImageFilter.MinFilter(13))).filter(ImageFilter.GaussianBlur(2))
    glow = shape.filter(ImageFilter.GaussianBlur(18)).point(lambda v: int(v * 0.35))
    alpha = ImageChops.lighter(ImageChops.lighter(shape.point(lambda v: int(v * 0.92)), glow), rim)
    light = ImageChops.lighter(body, rim)
    out = Image.merge("RGBA", (light, light, light, alpha))
    out.resize((128, 128), Image.LANCZOS).save(WINGS / "wing.png")


if __name__ == "__main__":
    cursors()
    wing()
    OUT.mkdir(parents=True, exist_ok=True)
    for name, make in SHAPES.items():
        render(make()).save(OUT / f"{name}.png", optimize=True)
    print("ok", len(SHAPES), "Bilder")
