"""Wortmarke für den Startbildschirm (statt Mojang Studios): Saturn-Logo + „WhiteVisuals“ in Manrope, weiß auf transparent.

Der Startbildschirm erscheint, bevor die Ressourcen des Spiels geladen sind: Splash.java liest diese Bilder direkt aus dem Jar
und zeichnet sie 1:1 in Bildschirmpixeln, deshalb eine Datei je Höhe. Aufruf aus WhiteVisuals/: python mod/tools/splash.py
"""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "mod/src/main/resources/assets/whitevisuals/textures/gui"
HEIGHTS = [24, 32, 40, 48, 64, 80, 96, 128]  # dieselbe Liste steht in Splash.java
SS = 4  # Überabtastung für glatte Kanten


def wordmark(height):
    n = height * SS
    font = ImageFont.truetype(str(ROOT / "assets/fonts/manrope-latin.woff2"), round(n * 0.58))
    font.set_variation_by_axes([780])
    text = "WhiteVisuals"
    gap = round(n * 0.3)
    text_w = round(font.getlength(text))
    img = Image.new("RGBA", (n + gap + text_w + SS * 2, n), (0, 0, 0, 0))
    logo = Image.open(ASSETS / "logo/128.png").convert("RGBA").resize((n, n), Image.LANCZOS)
    img.alpha_composite(logo)
    # Text auf der optischen Mitte des Logos
    ImageDraw.Draw(img).text((n + gap, n / 2), text, font=font, fill=(255, 255, 255, 255), anchor="lm")
    return img.resize((img.width // SS, height), Image.LANCZOS)


def main():
    out = ASSETS / "splash"
    out.mkdir(parents=True, exist_ok=True)
    for h in HEIGHTS:
        wordmark(h).save(out / f"{h}.png")
    print("ok", len(HEIGHTS), "Wortmarken")


if __name__ == "__main__":
    main()
