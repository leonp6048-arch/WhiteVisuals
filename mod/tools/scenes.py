"""Hintergründe für Hauptmenü und Launcher aus eigenen Aufnahmen (gradle prodClientGameTest -Pscenes -PshaderTest=…).
Wählt je Szene einen Blick, färbt ihn passend ein und schreibt assets/whitevisuals/scenes/mb<name>.jpg sowie launcher/ui/scenes/<name>.jpg.
Aufruf im Projektordner: python mod/tools/scenes.py <Ordner mit den Aufnahmen>"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
PICKS = {"spring": "spring-45", "summer": "summer2-90", "autumn": "winter2-90", "winter": "winter-270", "aurora": "aurora-315"}


def hue(a):
    """Farbton 0…6, Sättigung, größter Kanal"""
    top, low = a.max(-1), a.min(-1)
    c = np.maximum(top - low, 1e-6)
    r, g, b = a[..., 0], a[..., 1], a[..., 2]
    h = np.where(top == r, ((g - b) / c) % 6, np.where(top == g, (b - r) / c + 2, (r - g) / c + 4))
    return h, c / np.maximum(top, 1e-6), top


def rgb(h, s, v):
    k = (np.array([5, 3, 1]) + h[..., None]) % 6
    return v[..., None] * (1 - s[..., None] * np.clip(np.minimum(k, 4 - k), 0, 1))


def grade(name, a):
    light = a @ np.array([0.299, 0.587, 0.114])
    if name == "autumn":  # Grün wird zu Orange und Rot, je nach Helligkeit und Stelle
        h, s, v = hue(a)
        y, x = np.mgrid[0:a.shape[0], 0:a.shape[1]]
        patch = 0.5 + 0.5 * np.sin(x / 130 + np.sin(y / 70) * 2) * np.cos(y / 90 + x / 260)
        leaf = np.clip((h - 0.72) / 0.2, 0, 1) * (h < 3) * np.clip((s - 0.18) * 6, 0, 1)
        warm = rgb(0.2 + 0.5 * patch, np.clip(s * 1.05 + 0.08, 0, 0.9), np.clip(v * 2.1, 0, 1) ** 0.85)
        a = a * (1 - leaf[..., None]) + warm * leaf[..., None]
    if name == "winter":  # kühl, klar, etwas heller; Grün zurückgenommen
        h, s, v = hue(a)
        green = np.clip(1 - np.abs(h - 1.9) / 1.1, 0, 1)
        a = a + (light[..., None] * np.array([0.86, 0.98, 1.1]) - a) * (0.35 + 0.35 * green)[..., None]
        a = a * np.array([0.93, 1.0, 1.1]) * 1.04
        bright = np.clip((light - 0.82) / 0.14, 0, 1)[..., None]  # Sonne bleibt weiß
        a = a * (1 - bright) + np.array([1.0, 0.99, 0.97]) * bright
    if name == "aurora":  # Nacht aufhellen, Nordlicht kräftiger
        a = np.clip(a * 1.15, 0, 1) ** 0.72
        mean = a @ np.array([0.299, 0.587, 0.114])
        a = mean[..., None] + (a - mean[..., None]) * 1.12
        a = a * np.array([0.9, 1.0, 1.08])
    if name in ("spring", "summer"):
        a = light[..., None] + (a - light[..., None]) * 1.1
    a = np.clip(a, 0, 1)
    return a + 0.12 * (a * a * (3 - 2 * a) - a)  # leichter Kontrast


def main(folder):
    game, launcher = ROOT / "mod/src/main/resources/assets/whitevisuals/scenes", ROOT / "launcher/ui/scenes"
    for target in (game, launcher):
        target.mkdir(parents=True, exist_ok=True)
    for name, pick in PICKS.items():
        source = next(Path(folder).glob(f"*scene-{pick}.png"))
        a = np.asarray(Image.open(source).convert("RGB")).astype(np.float64) / 255
        image = Image.fromarray(np.round(np.clip(grade(name, a), 0, 1) * 255).astype(np.uint8))
        image.save(game / f"mb{name}.jpg", quality=84, optimize=True)
        image.save(launcher / f"{name}.jpg", quality=80, optimize=True, progressive=True)
        print(name, (game / f"mb{name}.jpg").stat().st_size // 1024, "KB")


main(sys.argv[1])
