"""Hintergrund „Weltall“ des Hauptmenüs: Planet aus der Umlaufbahn bei Sonnenaufgang vor der Milchstraße, vollständig gerechnet.
Aufruf aus dem Hauptordner: python mod/tools/space.py [Ausgabe.jpg]. Mitte und Radius des Planeten stehen auch in post/scenery.fsh."""
import sys
from pathlib import Path

import numpy as np
from PIL import Image

W, H = 1920, 1080
CX, CY, R = 1340.0, 1790.0, 1180.0
rng = np.random.default_rng(11)
TABLE = rng.random(1 << 16).astype(np.float32)


def noise(x, y, z):
    """Weiches Wertrauschen in 3D"""
    i = [np.floor(v).astype(np.int64) for v in (x, y, z)]
    f = [v - w for v, w in zip((x, y, z), i)]
    f = [v * v * v * (v * (v * 6 - 15) + 10) for v in f]
    out = 0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                key = ((i[0] + dx) * 73856093 ^ (i[1] + dy) * 19349663 ^ (i[2] + dz) * 83492791)
                key = (key ^ key >> 13) * 1274126177
                out = out + TABLE[(key ^ key >> 16) & 0xFFFF] * (f[0] if dx else 1 - f[0]) * (f[1] if dy else 1 - f[1]) * (f[2] if dz else 1 - f[2])
    return out


def fbm(x, y, z, octaves, gain=0.5):
    total, amount, weight = 0, 1.0, 0
    for o in range(octaves):
        a = 0.6 + o * 1.1  # jede Lage gedreht, sonst sieht man das Gitter
        x, y = x * np.cos(a) - y * np.sin(a), x * np.sin(a) + y * np.cos(a)
        y, z = y * np.cos(a) - z * np.sin(a), y * np.sin(a) + z * np.cos(a)
        total = total + amount * noise(x + o * 17.3, y + o * 5.1, z + o * 9.7)
        weight += amount
        amount *= gain
        x, y, z = x * 2.03, y * 2.03, z * 2.03
    return total / weight


def step(a, b, v):
    t = np.clip((v - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def col(*rgb):
    return np.array(rgb, np.float32)


def blur(image, radius):
    """Lichthof: dreimal Kastenmittel, sieht aus wie Gauß"""
    n = 2 * radius + 1
    for axis in (0, 1, 0, 1, 0, 1):
        pad = [(0, 0)] * 3
        pad[axis] = (radius + 1, radius)
        total = np.cumsum(np.pad(image, pad, "edge"), axis, dtype=np.float64)
        image = (np.take(total, range(n, total.shape[axis]), axis) - np.take(total, range(total.shape[axis] - n), axis)) / n
    return image


yy, xx = np.mgrid[0:H, 0:W].astype(np.float64)
flat = np.zeros_like(xx)

# --- Himmel: Milchstraße schräg von links unten nach rechts oben, in der Mitte Staubbahnen ---
u, v = xx / H, yy / H
wx, wy = fbm(u * 1.6, v * 1.6, flat + 3, 5) - 0.5, fbm(u * 1.6, v * 1.6, flat + 8, 5) - 0.5
along = (u - 1.05) * 0.86 - (v - 0.32) * 0.5
across = (u - 1.05) * 0.5 + (v - 0.32) * 0.86 + wx * 0.22
band = np.exp(-(across / 0.24) ** 2)
core = np.exp(-(across / 0.11) ** 2) * np.exp(-((along - 0.12) / 0.6) ** 2)
clouds = fbm(u * 3 + wx * 1.5, v * 3 + wy * 1.5, flat + 1.5, 9, 0.56)
dust = step(0.47, 0.66, fbm(u * 3.4 + wy * 2.4, v * 3.4 + wx * 2.4, flat + 21, 9, 0.58)) * np.exp(-((across + 0.015) / 0.13) ** 2)
tint = step(0.35, 0.65, fbm(u * 1.3, v * 1.3, flat + 40, 4))[..., None]
sky = col(0.0025, 0.004, 0.011) + (band * step(0.3, 0.75, clouds))[..., None] * (col(0.022, 0.05, 0.13) * (1 - tint) + col(0.07, 0.036, 0.125) * tint) * 1.15
sky += (core * step(0.3, 0.8, clouds))[..., None] * col(0.20, 0.15, 0.145)
sky *= 1 - 0.82 * dust[..., None]
grain = rng.random((H, W)) ** 110 * (0.1 + 1.3 * band * step(0.3, 0.7, clouds)) * (1 - 0.8 * dust)  # Sternenstaub
sky += grain[..., None] * col(0.5, 0.52, 0.6)

# --- Sterne: viele schwache, wenige helle; Farbe von kühl nach warm ---
stars = np.zeros((H + 40, W + 40, 3), np.float32)
for _ in range(2600):
    sx, sy = rng.uniform(20, W + 20), rng.uniform(20, H + 20)
    power = 0.12 * (1 - rng.random()) ** -0.62
    size = 0.55 + 0.16 * min(power, 5)
    x0, y0 = int(sx), int(sy)
    if not (8 <= x0 < W + 32 and 8 <= y0 < H + 32):
        continue
    gy, gx = np.mgrid[y0 - 7:y0 + 8, x0 - 7:x0 + 8]
    warm = rng.random()
    tone = col(0.72, 0.84, 1) * (1 - warm) + col(1, 0.86, 0.7) * warm
    stars[y0 - 7:y0 + 8, x0 - 7:x0 + 8] += (min(power, 2.6) * np.exp(-((gx - sx) ** 2 + (gy - sy) ** 2) / (2 * size * size)))[..., None] * tone
stars = stars[20:20 + H, 20:20 + W]
sky += stars + blur(stars, 3) * 0.9 + blur(stars, 9) * 0.6

# --- Planet ---
nx, ny = (xx - CX) / R, (yy - CY) / R
rad = np.hypot(nx, ny)
inside = np.clip((1 - rad) * R + 0.5, 0, 1)
nz = np.sqrt(np.clip(1 - rad * rad, 0, 1))
sun = np.array([0.2, -0.72, -0.66])  # steht hinter dem Planeten: Tag nur oben, unten Nacht
sun /= np.linalg.norm(sun)
day = nx * sun[0] + ny * sun[1] + nz * sun[2]
# Oberfläche etwas gedreht, damit die Muster nicht zur Bildachse stehen
px, py, pz = nx * 0.8 + nz * 0.6, ny, nz * 0.8 - nx * 0.6
q = [fbm(px * 2.2 + k, py * 2.2 + k * 2, pz * 2.2 - k, 5) - 0.5 for k in (0, 5, 11)]
land_height = fbm(px * 2.7 + q[0] * 1.2, py * 2.7 + q[1] * 1.2, pz * 2.7 + q[2] * 1.2, 11, 0.54)
land = step(0.515, 0.53, land_height)
rough = fbm(px * 14, py * 14, pz * 14, 8, 0.6)
ground = col(0.055, 0.085, 0.04) + (col(0.27, 0.2, 0.12) - col(0.055, 0.085, 0.04)) * step(0.35, 0.65, rough)[..., None]
ground *= (0.6 + 0.8 * rough)[..., None]
sea = col(0.006, 0.03, 0.075) + col(0.0, 0.05, 0.07) * step(0.47, 0.52, land_height)[..., None]
surface = sea * (1 - land[..., None]) + ground * land[..., None]
swirl = [c * 2.6 for c in q]
veil = fbm(px * 4 + swirl[0], py * 7 + swirl[1], pz * 4 + swirl[2], 11, 0.57)
puffs = fbm(px * 17 + swirl[1] * 3, py * 21 + swirl[2] * 3, pz * 17 + swirl[0] * 3, 8, 0.6)
cover = np.clip(step(0.47, 0.68, veil) * (0.35 + 0.9 * step(0.3, 0.62, puffs)), 0, 1)
shade = np.roll(np.roll(cover, 5, 0), -4, 1)  # Wolkenschatten von der Sonne weg
light = step(-0.05, 0.55, day)
dusk = np.exp(-((day - 0.04) / 0.09) ** 2)
tone = light[..., None] * col(1, 0.97, 0.92) * 1.5 + dusk[..., None] * col(0.5, 0.2, 0.08) * 0.5
half = np.array([sun[0], sun[1], sun[2] + 1])
half /= np.linalg.norm(half)
glint = np.clip(nx * half[0] + ny * half[1] + nz * half[2], 0, 1) ** 60 * (1 - land) * (1 - cover)
planet = surface * (1 - 0.45 * shade[..., None]) * tone + glint[..., None] * col(1, 0.8, 0.55) * 0.35 * light[..., None]
planet = planet * (1 - cover[..., None] * 0.92) + cover[..., None] * (0.55 + 0.45 * puffs)[..., None] * col(0.92, 0.95, 1) * tone * 0.78
planet += col(0.004, 0.007, 0.016)
# Lufthülle: innen zum Rand hin blau, außen dünner Saum, zur Sonne hin am hellsten
facing = np.clip((nx * sun[0] + ny * sun[1]) / np.maximum(rad, 1e-3), -1, 1)
rimlight = step(0.05, 1.0, facing)
haze = (1 - nz) ** 3.2 * (0.12 + 0.95 * rimlight) * (0.25 + 0.75 * step(-0.35, 0.3, day))
planet = planet * (1 - 0.55 * haze[..., None]) + haze[..., None] * col(0.2, 0.48, 1.0) * 1.05
above = np.maximum((rad - 1) * R, 0)
air = (np.exp(-above / 7)[..., None] * col(0.62, 0.85, 1.1) * 1.0 + np.exp(-above / 26)[..., None] * col(0.12, 0.36, 0.95) * 0.8 + np.exp(-above / 95)[..., None] * col(0.03, 0.1, 0.32) * 0.75) * (0.05 + 0.95 * rimlight)[..., None]
image = (sky * (1 - np.exp(-above / 30)[..., None] * 0.8 * rimlight[..., None]) + air) * (1 - inside[..., None]) + planet * inside[..., None]

# --- Sonne steigt gerade über den Rand ---
angle = np.arctan2(sun[1], sun[0])
sx, sy = CX + np.cos(angle) * (R + 3), CY + np.sin(angle) * (R + 3)
far = np.hypot(xx - sx, yy - sy)
image += np.exp(-(far / 9) ** 2)[..., None] * col(3, 2.9, 2.7) + (1 / (1 + (far / 15) ** 2))[..., None] * col(1.0, 0.9, 0.78) * 1.1
image += (1 / (1 + (far / 95) ** 2.3))[..., None] * col(0.36, 0.42, 0.56) * 0.6
image += (np.exp(-np.abs(rad - 1) * R / 4) * np.exp(-far / 230))[..., None] * col(0.8, 0.85, 1.0) * 0.8  # Licht läuft am Rand entlang

image = 1 - np.exp(-np.maximum(image, 0) * 1.35)  # Filmkurve: Lichter laufen weich aus
image = image ** (1 / 1.75)
image = image * (0.72 + 0.28 * step(0, 0.55, image))  # satte Schatten
image += (rng.random((H, W, 1)) - 0.5) / 110  # feines Korn gegen Farbstufen
out = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).resolve().parents[1] / "src/main/resources/assets/whitevisuals/scenes/mbspace.jpg"
Image.fromarray((np.clip(image, 0, 1) * 255 + 0.5).astype(np.uint8)).save(out, quality=91, subsampling=0, optimize=True)
