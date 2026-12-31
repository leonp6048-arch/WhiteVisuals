"""Winterbild des Launchers: Holzhaus, Weihnachtsbaum und Berge aus Blöcken, alles hier gebaut und gemalt (keine fremden Texturen).
Aufruf:  blender -b -P launcher/tools/winter.py -- dark|light <ziel.jpg> [Breite] [Strahlen]
Schreibt daneben winter-lights.js: wo Lichter und Schornstein im Bild liegen (Anteile), für das Funkeln in ui/winter.js."""
import bpy, json, math, os, random, sys
import numpy as np
from mathutils import Vector
from bpy_extras.object_utils import world_to_camera_view

args = sys.argv[sys.argv.index('--') + 1:]
MODE, OUT = args[0], args[1]
WIDTH, SAMPLES = int(args[2]) if len(args) > 2 else 960, int(args[3]) if len(args) > 3 else 64
DARK = MODE == 'dark'
R = random.Random(7)
N = np.random.default_rng(7)

bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene


# ---------- Stoffe: gemalte 64×64-Bilder, 16 Pixel je Block ----------

def rgb(h):
    return np.array([int(h[i:i + 2], 16) / 255 for i in (1, 3, 5)])


def picture(name, pixels):
    h, w, _ = pixels.shape
    image = bpy.data.images.new(name, w, h)
    image.pixels = np.dstack([np.clip(pixels, 0, 1), np.ones((h, w))])[::-1].astype(np.float32).ravel()
    image.pack()
    return image


def noisy(color, amount, size=64):
    return rgb(color) * (1 + amount * (N.random((size, size, 1)) - 0.5))


def boards(color, row=4, amount=0.16, length=(18, 40)):
    out = noisy(color, amount)
    for y in range(0, 64, row):
        x = -R.randrange(20)
        while x < 64:
            step = R.randrange(*length)
            out[y:y + row, max(0, x):x + step] *= R.uniform(0.82, 1.14)
            if 0 <= x < 64:
                out[y:y + row, x] *= 0.62
            x += step
        out[y + row - 1] *= 0.6
    return out


def bark(color):
    out = noisy(color, 0.2)
    for x in range(64):
        out[:, x] *= R.uniform(0.7, 1.2)
        for _ in range(3):
            y = R.randrange(64)
            out[y:y + R.randrange(3, 9), x] *= 0.7
    return out


def bricks(color, seam, h=4, w=8):
    out = noisy(color, 0.18)
    for j, y in enumerate(range(0, 64, h)):
        for x in range(0, 64, w):
            at = (x + (j % 2) * w // 2) % 64
            out[y:y + h, at:at + w] *= R.uniform(0.78, 1.18)
            out[y:y + h, at] = rgb(seam) * R.uniform(0.9, 1.1)
        out[y + h - 1] = rgb(seam) * N.uniform(0.85, 1.1, (64, 1))
    return out


def leaves(a, b):
    k = N.random((64, 64, 1)) ** 1.4
    return rgb(a) * (1 - k) + rgb(b) * k


def surface(name, pixels, rough=0.85, bump=0.0):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nodes, links = m.node_tree.nodes, m.node_tree.links
    shader = nodes['Principled BSDF']
    shader.inputs['Roughness'].default_value = rough
    where, scale, image = nodes.new('ShaderNodeTexCoord'), nodes.new('ShaderNodeMapping'), nodes.new('ShaderNodeTexImage')
    scale.inputs['Scale'].default_value = (0.25, 0.25, 0.25)
    image.image, image.interpolation, image.projection = picture(name, pixels), 'Closest', 'BOX'
    links.new(where.outputs['Object'], scale.inputs['Vector'])
    links.new(scale.outputs['Vector'], image.inputs['Vector'])
    links.new(image.outputs['Color'], shader.inputs['Base Color'])
    if bump:
        relief = nodes.new('ShaderNodeBump')
        relief.inputs['Strength'].default_value, relief.inputs['Distance'].default_value = bump, 0.05
        links.new(image.outputs['Color'], relief.inputs['Height'])
        links.new(relief.outputs['Normal'], shader.inputs['Normal'])
    return m


def glow(name, color, strength):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    shader = m.node_tree.nodes['Principled BSDF']
    shader.inputs['Base Color'].default_value = (0, 0, 0, 1)
    shader.inputs['Emission Color'].default_value = (*(rgb(color) ** 2.2), 1)
    shader.inputs['Emission Strength'].default_value = strength
    return m


LAMP = 1 if DARK else 0.55
pane = np.ones((64, 64, 3)) * rgb('#ffb650')
for y in range(64):  # Fenster: unten heller, mit Vorhangschatten
    pane[y] *= 0.7 + 0.5 * (y % 16) / 16
M = {
    'planks': surface('planks', boards('#a06a3c'), bump=0.5), 'log': surface('log', bark('#6d4628'), bump=0.6), 'trim': surface('trim', boards('#5a371f', 8), bump=0.3),
    'roof': surface('roof', boards('#4d3226', 4, 0.2, (5, 9)), bump=0.5), 'stone': surface('stone', bricks('#75797f', '#474b52'), bump=0.6), 'brick': surface('brick', bricks('#8d5345', '#5d4a45', 4, 8), bump=0.5),
    'snow': surface('snow', noisy('#e9f1f8', 0.06), 0.6), 'needle': surface('needle', leaves('#0f2a1c', '#2f6440')), 'fir': surface('fir', leaves('#123d22', '#3d8a4a')),
    'rock': surface('rock', noisy('#4a5a66', 0.3)), 'path': surface('path', noisy('#8b7f78', 0.4), bump=0.5), 'iron': surface('iron', noisy('#23262b', 0.2), 0.5),
    'red': surface('red', noisy('#c3202c', 0.12), 0.45), 'green': surface('green', noisy('#1f7a45', 0.12), 0.45), 'gold': surface('gold', noisy('#e0b040', 0.15), 0.35), 'blue': surface('blue', noisy('#2d5fb0', 0.12), 0.45), 'white': surface('white', noisy('#f0ece4', 0.06), 0.5),
    'window': glow('window', '#ff9a2e', 3.2 * LAMP), 'lamp': glow('lamp', '#ff9c2c', 9 * LAMP), 'bulb': glow('bulb', '#ffae3c', 11 * LAMP), 'star': glow('star', '#ffc23c', 6 * LAMP),
    'bulbR': glow('bulbR', '#ff2a1c', 10 * LAMP), 'bulbG': glow('bulbG', '#2dff6a', 7 * LAMP), 'bulbB': glow('bulbB', '#2f86ff', 10 * LAMP),
}

# ---------- Quader sammeln, je Stoff ein Netz ----------

parts = {}
lights = []  # Punkte, die im Launcher funkeln: (Ort, Farbe, Größe)


def box(mat, x0, y0, z0, x1, y1, z1, to=None):
    (to if to is not None else parts).setdefault(mat, []).append((x0, y0, z0, x1, y1, z1))


def objects(source, name):
    made = []
    for mat, boxes in source.items():
        b = np.array(boxes, dtype=float)
        pick = np.array([[0, 1, 2], [3, 1, 2], [3, 4, 2], [0, 4, 2], [0, 1, 5], [3, 1, 5], [3, 4, 5], [0, 4, 5]])
        verts = b[:, pick].reshape(-1, 3)
        face = np.array([[0, 3, 2, 1], [4, 5, 6, 7], [0, 1, 5, 4], [1, 2, 6, 5], [2, 3, 7, 6], [3, 0, 4, 7]])
        faces = (face[None] + np.arange(len(b))[:, None, None] * 8).reshape(-1, 4)
        mesh = bpy.data.meshes.new(f'{name}-{mat}')
        mesh.from_pydata(verts.tolist(), [], faces.tolist())
        mesh.materials.append(M[mat])
        obj = bpy.data.objects.new(mesh.name, mesh)
        scene.collection.objects.link(obj)
        made.append(obj)
    return made


def bulb(x, y, z, mat='bulb', size=0.09):
    box(mat, x - size, y - size, z - size, x + size, y + size, z + size)
    lights.append(((x, y, z), {'bulb': '#ffc873', 'bulbR': '#ff6a58', 'bulbG': '#8affac', 'bulbB': '#8cc4ff'}[mat], 1))


def point(x, y, z, color, power, radius=0.3):
    data = bpy.data.lights.new('p', 'POINT')
    data.color, data.energy, data.shadow_soft_size = rgb(color) ** 2.2, power * 0.62 * LAMP, radius
    obj = bpy.data.objects.new('p', data)
    obj.location = (x, y, z)
    scene.collection.objects.link(obj)


def drift(x0, x1, y0, y1, z, step=1.0, thick=(0.14, 0.3), chance=1.0):
    """Schnee auf einer Kante, je Stück verschieden dick"""
    x = x0
    while x < x1 - 1e-6:
        w = min(R.choice((0.5, 1.0, 1.5)) * step, x1 - x)
        if R.random() < chance:
            box('snow', x, y0 - R.choice((0, 0.06, 0.12)), z, x + w, y1, z + R.uniform(*thick))
        x += w


# ---------- Haus: Front bei y = 0, Blick aus −y ----------

W, D, H = 14, 8, 5
box('stone', -0.2, -0.2, -1, W + 0.2, D, 0.75)
box('planks', 0, 0, 0.75, W, D, H)
for x in (0, 7.4, W):
    box('log', x - 0.4, -0.35, 0, x + 0.4, 0.5, H)
box('trim', 0, -0.18, H - 0.55, W, 0, H)
for i in range(11):  # Hauptdach, First längs
    y, z = -1.4 + i * 0.5, H - 0.6 + i * 0.5
    for front in (True, False):
        a, b = (y, y + 1.1) if front else (D - y - 1.1, D - y)
        box('roof', -1, a, z, W + 1, b, z + 0.5)
        if front:
            drift(-1, W + 1, a - 0.02, a + 0.62, z + 0.32, thick=(0.34, 0.5), chance=0.97)
        else:
            box('snow', -1, b - 0.62, z + 0.5, W + 1, b, z + 0.7)
for side in (-1.12, W + 0.92):  # Ortgang
    for i in range(11):
        box('trim', side, -1.5 + i * 0.5, H - 0.7 + i * 0.5, side + 0.2, -0.9 + i * 0.5, H + 0.0 + i * 0.5)
for i in range(10):  # Giebelwand rechts und links
    box('planks', 0, -0.4 + i * 0.5, H + i * 0.5 - 0.5, W, D + 0.4 - i * 0.5, H + i * 0.5)
for i in range(29):
    bulb(-0.8 + i * 0.555, -1.52, H - 0.68 - 0.12 * abs(math.sin(i * math.pi / 4)))

# Vorbau mit eigenem Giebel
GX, GW, GY = 3.6, 3.4, -3
box('stone', GX - GW - 0.2, GY - 0.2, -1, GX + GW + 0.2, 0, 0.75)
box('planks', GX - GW, GY, 0.75, GX + GW, 0, H)
for x in (GX - GW, GX + GW):
    box('log', x - 0.38, GY - 0.32, 0, x + 0.38, GY + 0.5, H)
box('log', GX - GW, GY - 0.24, H - 0.6, GX + GW, GY, H - 0.05)
for i in range(9):
    w = GW + 0.4 - i * 0.45
    box('planks', GX - w, GY, H - 0.3 + i * 0.5, GX + w, 3, H + 0.2 + i * 0.5)
for i in range(10):
    x, z = GW + 1.1 - i * 0.47, H - 0.75 + i * 0.5
    for s in (-1, 1):
        a, b = sorted((GX + s * x, GX + s * (x - 0.95)))
        box('roof', a, GY - 0.9, z, b, 4, z + 0.5)
        a, b = sorted((GX + s * x, GX + s * (x - 0.6)))
        y = GY - 0.9
        while y < 3.4:
            step = R.choice((0.5, 1, 1.5))
            if R.random() < 0.95:
                box('snow', a, y, z + 0.3, b, y + step, z + 0.5 + R.uniform(0.16, 0.32))
            y += step
        a, b = sorted((GX + s * (x + 0.05), GX + s * (x - 0.6)))
        box('trim', a, GY - 1.05, z - 0.1, b, GY - 0.88, z + 0.5)
        bulb(GX + s * (x - 0.28), GY - 1.16, z - 0.02)
        bulb(GX + s * (x - 0.5), GY - 1.16, z + 0.24)
box('snow', GX - 0.4, GY - 1, H + 4.5, GX + 0.4, 4, H + 4.75)


def window(x, z, w, h, y, box_=True):
    box('trim', x - w / 2 - 0.22, y - 0.2, z - 0.22, x + w / 2 + 0.22, y - 0.02, z + h + 0.22)
    box('window', x - w / 2, y - 0.24, z, x + w / 2, y - 0.2, z + h)
    for k in range(1, 2 if w < 1.6 else 3):
        at = x - w / 2 + w * k / (2 if w < 1.6 else 3)
        box('trim', at - 0.06, y - 0.32, z, at + 0.06, y - 0.2, z + h)
    box('trim', x - w / 2, y - 0.32, z + h * 0.52, x + w / 2, y - 0.2, z + h * 0.52 + 0.12)
    box('trim', x - w / 2 - 0.35, y - 0.5, z - 0.36, x + w / 2 + 0.35, y, z - 0.2)
    drift(x - w / 2 - 0.35, x + w / 2 + 0.35, y - 0.52, y - 0.24, z - 0.2, 0.5, (0.08, 0.16))
    drift(x - w / 2 - 0.22, x + w / 2 + 0.22, y - 0.24, y, z + h + 0.22, 0.5, (0.08, 0.16))
    if box_:  # Tannengrün mit Beeren
        for i in range(int(w * 5)):
            a = x - w / 2 + i * 0.2
            box('fir', a, y - 0.62, z - 0.62 - R.random() * 0.12, a + 0.22, y - 0.3, z - 0.2 + R.random() * 0.16)
            if i % 3 == 1:
                box('red', a, y - 0.7, z - 0.42, a + 0.14, y - 0.6, z - 0.28)
    data = bpy.data.lights.new('w', 'AREA')
    data.color, data.energy, data.shape, data.size, data.size_y = rgb('#ffab52') ** 2.2, 60 * w * h / 3 * LAMP, 'RECTANGLE', w, h
    obj = bpy.data.objects.new('w', data)
    obj.location, obj.rotation_euler = (x, y - 0.6, z + h / 2), (math.radians(-90), 0, 0)
    obj.visible_camera = False
    scene.collection.objects.link(obj)


window(GX - 1.55, 1.7, 1.5, 1.9, GY)
window(GX + 1.55, 1.7, 1.5, 1.9, GY)
window(GX, 5.7, 1.5, 1.6, GY)
window(12.2, 1.8, 1.7, 1.8, 0)


def wreath(x, y, z, r):
    for i in range(20):
        a = i / 20 * math.tau
        cx, cz = x + math.cos(a) * r, z + math.sin(a) * r
        box('fir', cx - 0.13, y - 0.16, cz - 0.13, cx + 0.13, y, cz + 0.13)
        if i % 4 == 0:
            box('red', cx - 0.07, y - 0.24, cz - 0.07, cx + 0.07, y - 0.14, cz + 0.07)
    box('red', x - 0.2, y - 0.26, z - r - 0.14, x + 0.2, y - 0.12, z - r + 0.1)


# Tür und Vordach
DX = 9.5
box('trim', DX - 0.95, -0.22, 0.6, DX + 0.95, 0, 3.8)
box('log', DX - 0.7, -0.3, 0.6, DX + 0.7, -0.2, 3.55)
box('window', DX - 0.4, -0.34, 2.75, DX + 0.4, -0.29, 3.25)
box('gold', DX + 0.42, -0.4, 1.9, DX + 0.54, -0.28, 2.1)
wreath(DX, -0.32, 2.05, 0.42)
box('stone', DX - 1.8, -2.6, -1, DX + 1.8, 0, 0.35)
box('stone', DX - 1.2, -3.2, -1, DX + 1.2, -2.6, 0.12)
for x in (DX - 1.65, DX + 1.65):
    box('log', x - 0.2, -2.5, 0.3, x + 0.2, -2.1, 3.9)
    box('iron', x - 0.03, -2.35, 3.3, x + 0.03, -2.25, 3.75)
for i in range(6):
    y = -3 + i * 0.5
    box('roof', DX - 2.2, y, 3.8 + i * 0.25, DX + 2.2, y + 0.7, 4.1 + i * 0.25)
    drift(DX - 2.2, DX + 2.2, y, y + 0.55, 4.1 + i * 0.25, 0.7, (0.12, 0.26))
for i in range(23):
    a = DX - 2.2 + i * 0.2
    dip = 0.22 * abs(math.sin(i * math.pi / 7))
    box('fir', a, -3.16, 3.5 - dip, a + 0.24, -2.95, 3.82 - dip)
    if i % 2 == 0:
        bulb(a + 0.1, -3.22, 3.6 - dip, size=0.075)


def lantern(x, y, z, s=1.0, power=60):
    box('iron', x - 0.3 * s, y - 0.3 * s, z, x + 0.3 * s, y + 0.3 * s, z + 0.1 * s)
    box('lamp', x - 0.17 * s, y - 0.17 * s, z + 0.14 * s, x + 0.17 * s, y + 0.17 * s, z + 0.62 * s)
    for a in (-1, 1):
        for b in (-1, 1):
            box('iron', x + a * 0.24 * s - 0.04, y + b * 0.24 * s - 0.04, z, x + a * 0.24 * s + 0.04, y + b * 0.24 * s + 0.04, z + 0.72 * s)
    box('iron', x - 0.32 * s, y - 0.32 * s, z + 0.7 * s, x + 0.32 * s, y + 0.32 * s, z + 0.82 * s)
    box('iron', x - 0.18 * s, y - 0.18 * s, z + 0.82 * s, x + 0.18 * s, y + 0.18 * s, z + 0.94 * s)
    box('snow', x - 0.3 * s, y - 0.3 * s, z + 0.82 * s, x + 0.3 * s, y + 0.3 * s, z + 0.9 * s)
    point(x, y - 0.5 * s, z + 0.4 * s, '#ff9c3c', power)
    lights.append(((x, y, z + 0.4 * s), '#ffb35c', 3 * s))


for x in (DX - 1.65, DX + 1.65):
    lantern(x, -2.75, 2.35, 0.8, 45)

# Schornstein
CX = 10.8
box('brick', CX - 0.8, 2.2, 6, CX + 0.8, 3.8, 11.4)
box('stone', CX - 1, 2, 11.4, CX + 1, 4, 11.8)
box('snow', CX - 1, 2, 11.8, CX + 1, 2.7, 12.05)
box('snow', CX - 1, 3.3, 11.8, CX + 1, 4, 12.02)

# ---------- Gelände ----------


def hills(x, y):
    z = 0.35 * math.sin(x * 0.21 + 1) + 0.3 * math.sin(y * 0.3 + x * 0.12) + 0.2 * math.sin(x * 0.53 - y * 0.4)
    away = max(0, y - 9) * 0.12 + max(0, -6 - x) * 0.09 + max(0, x - 22) * 0.12
    return z + away


def way(x, y):  # Weg von der Tür nach vorne links
    return abs(x - (DX - 0.35 * (-3 - y) - 0.03 * (y + 3) ** 2)) < 1.15 and y < -2.6


for i in range(-52, 60):
    for j in range(-27, 46):
        x, y = i * 1.0, j * 1.0
        near = max(0, 1 - max(0, max(-1.5 - x, x - W - 1.5, -4 - y, y - D - 1)) / 4)
        z = round(hills(x, y) * (1 - near) * 4) / 4
        if way(x + 0.5, y + 0.5):
            box('path', x, y, -3, x + 1, y + 1, z - 0.12)
        elif not (0 < x < W - 1 and 0 < y < D - 1):
            box('snow', x, y, -3, x + 1, y + 1, z)
            if y < 6 and R.random() < 0.16:
                w = R.choice((0.5, 0.75))
                box('snow', x, y, z, x + w, y + w, z + 0.12)


def ground(x, y):
    near = max(0, 1 - max(0, max(-1.5 - x, x - W - 1.5, -4 - y, y - D - 1)) / 4)
    return round(hills(math.floor(x), math.floor(y)) * (1 - near) * 4) / 4


# ---------- Bäume ----------


def conifer(height, wide, mat, cell, rough, snow, deco=None):
    """Tanne aus Würfeln: Stockwerke, die nach oben schmaler werden; nur die Hülle"""
    out, shell = {}, []
    layers = int(height / cell)
    tiers = max(4, round(height / 1.7))

    def radius(k):
        t = k / layers
        saw = 1 - (t * tiers) % 1
        return wide * (1 - t) ** 0.85 * (0.5 + 0.5 * saw) + cell * 0.2

    cells, thin = set(), 0
    for k in range(layers):
        thin += radius(k) < cell and k > layers / 2
        if thin > 2:  # kurze Spitze statt langem Stab
            break
        r, n = radius(k), int(wide / cell) + 2
        for a in range(-n, n + 1):
            for b in range(-n, n + 1):
                d = math.hypot(a, b) * cell
                if d < r - R.random() * rough:
                    cells.add((a, b, k))
    for a, b, k in cells:
        if all((a + da, b + db, k + dk) in cells for da, db, dk in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1))):
            continue
        x, y, z = a * cell, b * cell, 1 + k * cell
        h = cell / 2
        box(mat, x - h, y - h, z, x + h, y + h, z + cell, out)
        if (a, b, k + 1) not in cells:
            if R.random() < snow:
                box('snow', x - h, y - h, z + cell, x + h, y + h, z + cell + cell * R.uniform(0.3, 0.55), out)
        if deco is not None and (a, b - 1, k) not in cells:
            shell.append((x, y - h, z + h))
    box('log', -0.35, -0.35, -1, 0.35, 0.35, 1.4, out)
    if deco is not None:
        deco.extend(shell)
    return out


variants = [objects(conifer(h, w, 'needle', 0.5, 0.75, 0.8), f'pine{i}') for i, (h, w) in enumerate(((9, 2.7), (12, 3.2), (15, 3.8), (7, 2.3)))]
for group in variants:
    for obj in group:
        obj.location.z = -200


def pine(x, y, kind=None, size=None):
    s, turn = size or R.uniform(0.85, 1.25), R.randrange(4) * math.pi / 2
    for obj in variants[R.randrange(4) if kind is None else kind]:
        copy = bpy.data.objects.new(obj.name, obj.data)
        copy.location, copy.scale, copy.rotation_euler = (x, y, ground(x, y) - 0.3), (s, s, s), (0, 0, turn)
        scene.collection.objects.link(copy)


for y in range(12, 44, 4):  # Wald dahinter, in der Mitte licht, damit man die Berge sieht
    for x in range(-50, 58, 4):
        gap = -46 < x < -4
        if R.random() < (0.2 if gap else 0.74) and not (gap and y < 26):
            pine(x + R.uniform(-1.4, 1.4), y + R.uniform(-1.4, 1.4), 3 if gap else None)
for x, y, k in ((-24, 2, 2), (-20.5, 6, 1), (-28, -2, 1), (-15.5, 12, 3), (-31, 5, 2), (-4.5, 11, 0), (-3, 16, 1), (24.5, 5, 2), (28, 1, 1), (21.5, 9, 1), (31, 7, 2), (-22, -5.5, 3)):
    pine(x, y, k)

# Weihnachtsbaum
TX, TY = 18.2, -3.4
shell = []
tree = objects(conifer(9.5, 2.9, 'fir', 0.34, 0.3, 0.3, shell), 'xmas')
base = ground(TX, TY)
for obj in tree:
    obj.location = (TX, TY, base)
R.shuffle(shell)
taken = []
for x, y, z in shell:
    if y > 0.6 or any(math.dist((x, y, z), t) < 0.62 for t in taken):
        continue
    taken.append((x, y, z))
    k = len(taken)
    px, py, pz = TX + x, TY + y - 0.1, base + z
    if k % 5 == 0:
        box(('red', 'gold', 'blue')[k // 5 % 3], px - 0.17, py - 0.2, pz - 0.17, px + 0.17, py + 0.14, pz + 0.17)
    else:
        bulb(px, py - 0.05, pz, ('bulb', 'bulb', 'bulbR', 'bulb', 'bulbG', 'bulb', 'bulbB')[k % 7], 0.085)
for z in (3, 6, 8.5):
    point(TX - 1.5, TY - 3.6 + z * 0.2, base + z, '#ffb45a', 40)
STAR = ['...#...', '...#...', '..###..', '#######', '.#####.', '..###..', '.##.##.', '.#...#.']
for j, row in enumerate(STAR):
    for i, c in enumerate(row):
        if c == '#':
            box('star', TX + (i - 3.5) * 0.2, TY - 0.2, base + 11.9 - j * 0.2, TX + (i - 2.5) * 0.2, TY + 0.05, base + 12.1 - j * 0.2)
point(TX, TY - 1, base + 11.3, '#ffcf6a', 70)
lights.append(((TX, TY, base + 11.3), '#ffdf90', 5))


def gift(x, y, s, h, paper, ribbon):
    z = ground(x, y) - 0.02
    box(paper, x - s, y - s, z, x + s, y + s, z + h)
    box(paper, x - s - 0.05, y - s - 0.05, z + h * 0.74, x + s + 0.05, y + s + 0.05, z + h + 0.03)
    box(ribbon, x - 0.09, y - s - 0.07, z, x + 0.09, y + s + 0.07, z + h + 0.05)
    box(ribbon, x - s - 0.07, y - 0.09, z, x + s + 0.07, y + 0.09, z + h + 0.05)
    for a in (-1, 1):
        box(ribbon, x + a * 0.2 - 0.15, y - 0.12, z + h + 0.05, x + a * 0.2 + 0.15, y + 0.12, z + h + 0.27)


gift(15.7, -5.8, 0.62, 1.0, 'red', 'gold')
gift(17.2, -6.6, 0.5, 0.75, 'white', 'red')
gift(18.7, -6.3, 0.72, 1.15, 'green', 'gold')
gift(16.6, -5.1, 0.45, 1.5, 'blue', 'white')
gift(20.1, -5.7, 0.5, 0.8, 'red', 'white')

# Zaun und Laternen am Weg


def fence(x0, x1, y):
    x = x0
    while x <= x1 + 1e-6:
        z = ground(x, y)
        box('log', x - 0.17, y - 0.17, z - 1, x + 0.17, y + 0.17, z + 1.45)
        box('snow', x - 0.21, y - 0.21, z + 1.45, x + 0.21, y + 0.21, z + 1.62)
        if x < x1:
            for h in (0.55, 1.05):
                box('trim', x, y - 0.08, z + h, x + 2, y + 0.08, z + h + 0.2)
            box('snow', x, y - 0.1, z + 1.25, x + 2, y + 0.1, z + 1.36)
        x += 2


fence(11.4, 23.4, -8.2)
fence(-8, 2, -6.2)
for x, y, s in ((9.9, -7.6, 1.5), (4.6, -6.4, 1.5), (3.1, -8.4, 1.15)):
    z = ground(x, y)
    if s == 1.5:
        box('stone', x - 0.5, y - 0.5, z - 1, x + 0.5, y + 0.5, z + 0.6)
        box('snow', x - 0.52, y - 0.52, z + 0.6, x + 0.52, y + 0.52, z + 0.68)
        z += 0.68
    lantern(x, y, z, s, 150)

objects(parts, 'scene')

# ---------- Berge ----------

parts = {}


def ridge(x, y):
    z = 0
    for f, a in ((0.03, 17), (0.07, 10), (0.15, 5), (0.31, 2)):
        z += a * (1 - abs(math.sin(x * f + a * 2.1 + math.sin(y * f * 1.3) * 1.4)))
    return z * min(1, max(0, (y - 62) / 34))


for i in range(-75, 75):
    for j in range(31, 62):
        x, y = i * 2.0, j * 2.0
        z = round(ridge(x, y) / 1.0)
        steep = z - round(min(ridge(x, y - 2), ridge(x - 2, y)))
        white = steep < 3 and z > 4 or R.random() < 0.3
        box('rock', x, y, -6, x + 2, y + 2, z)
        if white:
            box('snow', x, y, z, x + 2, y + 2, z + 0.7)
objects(parts, 'far')

# ---------- Himmel, Licht, Kamera ----------


def sky(w=2048, h=1024):
    v, u = np.mgrid[0:h, 0:w]
    u, v = u / w, 1 - v / h  # v = 0 unten
    mix = lambda a, b, k: rgb(a) * (1 - k[..., None]) + rgb(b) * k[..., None]
    if not DARK:
        k = np.clip(v / 0.75, 0, 1)
        out = np.where((k < 0.45)[..., None], mix('#ffd9bd', '#f7a3bd', np.clip(k / 0.45, 0, 1)), mix('#f7a3bd', '#a98bd0', np.clip((k - 0.45) / 0.55, 0, 1)))
        for y, s in ((0.3, 1), (0.42, 2.3), (0.55, 3.1)):  # Wolkenbänder
            band = np.exp(-((v - y - 0.02 * np.sin(u * 13 * s + s)) / 0.022) ** 2) * (0.5 + 0.5 * np.sin(u * 21 + s * 5)) * 0.5
            out = out * (1 - band[..., None]) + rgb('#fff0ea') * band[..., None]
        return out
    out = mix('#0d3b40', '#03101a', np.clip(v / 0.6, 0, 1) ** 0.7)
    for base, amp, freq, phase, color, power, tall in ((0.33, 0.07, 6.2, 0.4, '#2dffa0', 0.95, 0.3), (0.42, 0.05, 8.7, 2.2, '#35e8b8', 0.6, 0.26), (0.5, 0.06, 5.1, 4.0, '#4f7dff', 0.32, 0.3)):
        line = base + amp * np.sin(u * freq + phase) + amp * 0.4 * np.sin(u * freq * 2.7 + phase * 2)
        ray = 0.62 + 0.38 * np.sin(u * 190 + 7 * np.sin(u * 23)) * np.sin(u * 67 + phase)
        up = v - line
        veil = np.where(up > 0, np.exp(-up / (tall * 0.42)), np.exp(up / 0.012)) * ray * (0.45 + 0.55 * np.sin(u * 4.4 + phase) ** 2)
        out = out + rgb(color) * (veil * power)[..., None]
    for _ in range(1500):
        x, y, s = R.randrange(w - 3), R.randrange(h - 3), R.choice((1, 1, 1, 2))
        out[y:y + s, x:x + s] += R.uniform(0.15, 0.8)
    return out


m = bpy.data.materials.new('sky')
m.use_nodes = True
nodes, links = m.node_tree.nodes, m.node_tree.links
nodes.clear()
image, light, end = nodes.new('ShaderNodeTexImage'), nodes.new('ShaderNodeEmission'), nodes.new('ShaderNodeOutputMaterial')
image.image = picture('sky', sky())
light.inputs['Strength'].default_value = 0.9 if DARK else 2.1
links.new(image.outputs['Color'], light.inputs['Color'])
links.new(light.outputs['Emission'], end.inputs['Surface'])
mesh = bpy.data.meshes.new('sky')
mesh.from_pydata([(-190, 150, -12), (240, 150, -12), (240, 150, 118), (-190, 150, 118)], [], [(0, 1, 2, 3)])
uv = mesh.uv_layers.new()
for i, at in enumerate(((0, 0), (1, 0), (1, 1), (0, 1))):
    uv.data[i].uv = at
mesh.materials.append(m)
scene.collection.objects.link(bpy.data.objects.new('sky', mesh))

world = bpy.data.worlds.new('world')
scene.world = world
world.use_nodes = True
world.node_tree.nodes['Background'].inputs['Color'].default_value = (*((rgb('#2b6f8c') if DARK else rgb('#f0b4cc')) ** 2.2), 1)
world.node_tree.nodes['Background'].inputs['Strength'].default_value = 0.24 if DARK else 0.8
sun = bpy.data.objects.new('sun', bpy.data.lights.new('sun', 'SUN'))
sun.data.color, sun.data.energy, sun.data.angle = rgb('#9fdcf0' if DARK else '#ffc09a') ** 2.2, 0.34 if DARK else 4.2, math.radians(4 if DARK else 1.5)
sun.rotation_euler = (math.radians(52), 0, math.radians(-38)) if DARK else (math.radians(64), 0, math.radians(-52))
scene.collection.objects.link(sun)

camera = bpy.data.objects.new('camera', bpy.data.cameras.new('camera'))
scene.collection.objects.link(camera)
scene.camera = camera
camera.location = (-4.5, -30.5, 6.6)
target = Vector((3.6, 0, 2.8))
camera.rotation_euler = (target - camera.location).to_track_quat('-Z', 'Y').to_euler()
camera.data.lens, camera.data.clip_end = 28, 500

# ---------- Rendern ----------

render = scene.render
render.engine = 'CYCLES'
render.resolution_x, render.resolution_y, render.resolution_percentage = WIDTH, round(WIDTH * 10 / 16), 100
render.image_settings.file_format, render.image_settings.quality, render.filepath = 'JPEG', 90, OUT
scene.cycles.samples, scene.cycles.use_denoising, scene.cycles.max_bounces = SAMPLES, True, 6
scene.cycles.sample_clamp_indirect = 6
scene.view_settings.view_transform, scene.view_settings.look = 'AgX', 'AgX - Medium High Contrast'
scene.view_settings.exposure = 0.75 if DARK else 0.15
prefs = bpy.context.preferences.addons['cycles'].preferences
for kind in ('OPTIX', 'CUDA'):
    try:
        prefs.compute_device_type = kind
        prefs.get_devices()
        for device in prefs.devices:
            device.use = device.type == kind
        scene.cycles.device = 'GPU'
        break
    except TypeError:
        continue

scene.use_nodes = True  # Lichthof um die Lampen
nodes, links = scene.node_tree.nodes, scene.node_tree.links
layers, end = nodes['Render Layers'], nodes['Composite']
halo = nodes.new('CompositorNodeGlare')
halo.glare_type, halo.quality = 'BLOOM', 'HIGH'
for name, value in (('Threshold', 1.2), ('Strength', 0.5 if DARK else 0.3), ('Size', 0.55)):
    if name in halo.inputs:
        halo.inputs[name].default_value = value
links.new(layers.outputs['Image'], halo.inputs['Image'])
links.new(halo.outputs['Image'], end.inputs['Image'])

bpy.context.view_layer.update()


def seen(p):
    v = world_to_camera_view(scene, camera, Vector(p))
    return [round(v.x, 4), round(1 - v.y, 4)]


with open(os.path.join(os.path.dirname(OUT), 'winter-lights.js'), 'w', newline='\n') as f:
    f.write('/* Erzeugt von tools/winter.py: [x, y, Farbe, Größe] der Lichter im Winterbild */\nwindow.WINTER = ' + json.dumps({'size': [16, 10], 'smoke': seen((CX, 3, 12.2)), 'lights': [[*seen(p), c, s] for p, c, s in lights]}, separators=(',', ':')) + ';\n')
bpy.ops.render.render(write_still=True)
