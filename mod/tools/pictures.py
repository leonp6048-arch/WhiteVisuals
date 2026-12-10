"""Eingebaute Bilder für „Bild über dem Kopf“: weiche, glänzende Motive mit hellem Rand und Schein (256×256)."""
import math
from pathlib import Path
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


def moon():
    img = Image.new("L", (S, S), 0)
    d = ImageDraw.Draw(img)
    d.ellipse([212, 212, 812, 812], fill=255)
    d.ellipse([372, 132, 932, 692], fill=0)
    return img


SHAPES = {
    "heart": (heart, (255, 90, 120), (255, 180, 200)),
    "star": (star, (255, 210, 60), (255, 245, 190)),
    "crown": (crown, (255, 190, 40), (255, 240, 170)),
    "ghost": (ghost, (210, 220, 255), (255, 255, 255)),
    "flame": (flame, (255, 110, 30), (255, 220, 120)),
    "moon": (moon, (170, 180, 255), (240, 240, 255)),
}


def render(make, deep, light):
    shape = make()
    if not isinstance(shape, Image.Image):
        mask = Image.new("L", (S, S), 0)
        ImageDraw.Draw(mask).polygon(shape, fill=255)
        shape = mask
    shape = shape.filter(ImageFilter.GaussianBlur(10)).point(lambda v: 255 if v > 128 else 0).filter(ImageFilter.GaussianBlur(2))
    # Verlauf von oben hell nach unten kräftig
    grad = Image.new("RGB", (S, S))
    gd = ImageDraw.Draw(grad)
    for y in range(S):
        k = y / S
        gd.line([(0, y), (S, y)], fill=tuple(int(light[i] + (deep[i] - light[i]) * k) for i in range(3)))
    edge = ImageChops.subtract(shape, shape.filter(ImageFilter.MinFilter(25)))
    glow = shape.filter(ImageFilter.GaussianBlur(40)).point(lambda v: int(v * 0.6))
    out = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    halo = Image.new("RGBA", (S, S), deep + (0,))
    halo.putalpha(glow)
    out.alpha_composite(halo)
    body = grad.convert("RGBA")
    body.putalpha(shape)
    out.alpha_composite(body)
    rim = Image.new("RGBA", (S, S), (255, 255, 255, 0))
    rim.putalpha(edge.point(lambda v: int(v * 0.75)))
    out.alpha_composite(rim)
    # Glanzfleck oben links
    shine = Image.new("L", (S, S), 0)
    ImageDraw.Draw(shine).ellipse([300, 280, 470, 380], fill=150)
    shine = ImageChops.multiply(shine.filter(ImageFilter.GaussianBlur(30)), shape)
    spot = Image.new("RGBA", (S, S), (255, 255, 255, 0))
    spot.putalpha(shine)
    out.alpha_composite(spot)
    return out.resize((256, 256), Image.LANCZOS)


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
    for name, (make, deep, light) in SHAPES.items():
        render(make, deep, light).save(OUT / f"{name}.png")
    print("ok", len(SHAPES), "Bilder")
