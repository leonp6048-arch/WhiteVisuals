"""Kacheln für Rüstungs-Effekte (ArmorFx): weiß, das Muster steckt in der Deckkraft, nahtlos; das Spiel färbt sie ein und lässt sie über die Rüstung wandern.

energy  = weiche Zellen wie Plasma, glint = schräge Glanzstreifen, shimmer = ein breiter heller Lichtstreif, wave = Wellenbänder.
Aufruf aus WhiteVisuals/: python mod/tools/armorfx.py
"""
import math
from pathlib import Path
from PIL import Image

OUT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/whitevisuals/textures/effect/armor"
N = 64
TAU = math.tau


def energy(x, y):  # Summe periodischer Wellen: Plasma, nahtlos
    u, v = x / N * TAU, y / N * TAU
    s = math.sin(u * 2 + math.sin(v * 3)) + math.sin(v * 2 + math.sin(u * 2)) + math.sin((u + v) * 3)
    return max(0, s / 3) ** 1.6


def glint(x, y):  # zwei Scharen schräger Streifen
    a = 0.5 + 0.5 * math.sin((x + y) / N * TAU * 3)
    b = 0.5 + 0.5 * math.sin((x - 2 * y) / N * TAU * 2)
    return (a ** 6) * 0.8 + (b ** 10) * 0.6


def shimmer(x, y):  # ein weicher Streif quer, der Rest dunkel
    d = ((x + y) % N) / N
    return math.exp(-((d - 0.5) ** 2) / 0.006)


def wave(x, y):  # waagrechte Bänder, sanft gewellt
    return (0.5 + 0.5 * math.sin(y / N * TAU * 3 + math.sin(x / N * TAU) * 1.2)) ** 4


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name, f in (("energy", energy), ("glint", glint), ("shimmer", shimmer), ("wave", wave)):
        img = Image.new("RGBA", (N, N))
        img.putdata([(255, 255, 255, g) for y in range(N) for x in range(N) for g in [min(255, round(255 * f(x, y)))]])
        img.save(OUT / f"{name}.png")
    print("ok 4 Kacheln")


if __name__ == "__main__":
    main()
