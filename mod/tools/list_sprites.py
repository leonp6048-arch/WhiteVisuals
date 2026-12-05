"""Spielen-Knopf auf Welt- und Serverliste im WhiteVisuals-Stil: dunkles Glas, feiner Ring, weißes Dreieck.

Ersetzt die Pixel-Pfeile des Spiels (world_list/join, server_list/join, je normal und hervorgehoben). 128 px statt 32,
damit sie bei jeder GUI-Größe scharf bleiben. Aufruf aus WhiteVisuals/: python mod/tools/list_sprites.py
"""
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/minecraft/textures/gui/sprites"
SIZE, SS = 128, 4  # Endgröße, Überabtastung für glatte Kanten


def play(highlighted):
    n = SIZE * SS
    img = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c, r = n / 2, n * 0.34
    # Glasfläche und Ring
    d.ellipse((c - r, c - r, c + r, c + r), fill=(255, 255, 255, 70) if highlighted else (12, 12, 16, 150))
    ring = 255 if highlighted else 150
    d.ellipse((c - r, c - r, c + r, c + r), outline=(255, 255, 255, ring), width=int(n * 0.018))
    # Dreieck, leicht nach rechts (optische Mitte)
    t = r * 0.52
    d.polygon([(c - t * 0.7, c - t), (c - t * 0.7, c + t), (c + t * 0.95, c)], fill=(255, 255, 255, 255 if highlighted else 225))
    return img.resize((SIZE, SIZE), Image.LANCZOS)


def main():
    for folder in ("world_list", "server_list"):
        out = ROOT / folder
        out.mkdir(parents=True, exist_ok=True)
        play(False).save(out / "join.png")
        play(True).save(out / "join_highlighted.png")
    print("ok 4 Knöpfe")


if __name__ == "__main__":
    main()
