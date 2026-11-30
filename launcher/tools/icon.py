"""Erzeugt build/icon.ico für den Installer: weißer Saturn auf schwarzem, rundem Quadrat (wie assets/logo.svg).
Aufruf aus launcher/:  python tools/icon.py"""
from pathlib import Path

from PIL import Image, ImageDraw

S = 1024  # groß zeichnen, dann verkleinern = glatte Kanten
img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
d = ImageDraw.Draw(img)
d.rounded_rectangle([0, 0, S - 1, S - 1], radius=230, fill=(0, 0, 0, 255))

c, r, w = S / 2, 250, 44
ring = Image.new("RGBA", (S, S), (0, 0, 0, 0))
ImageDraw.Draw(ring).ellipse([c - 450, c - 120, c + 450, c + 120], outline=(255, 255, 255, 255), width=w)
ring = ring.rotate(18, resample=Image.BICUBIC, center=(c, c))
# hintere Ringhälfte: vom Planeten verdeckt, vordere Hälfte liegt darüber
back = ring.copy()
front_mask = Image.new("L", (S, S), 0)
ImageDraw.Draw(front_mask).polygon([(0, c + 166), (S, c - 166), (S, S), (0, S)], fill=255)
img.alpha_composite(back)
d.ellipse([c - r, c - r, c + r, c + r], fill=(0, 0, 0, 255), outline=(255, 255, 255, 255), width=w)
front = Image.new("RGBA", (S, S), (0, 0, 0, 0))
front.paste(ring, (0, 0), front_mask)
img.alpha_composite(front)

out = Path(__file__).resolve().parent.parent / "build" / "icon.ico"
out.parent.mkdir(exist_ok=True)
img.resize((256, 256), Image.LANCZOS).save(out, sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)])
print("ok", out)
