"""Aetheris-Emblem: verschlungene Klingen als A mit Tropfen. Einzige Quelle für alle Fassungen.
Schreibt die kleinen Stufen für den Mod (textures/gui/logo/<px>.png) und mit --icons auch App-Icons und Favicons.
Aufruf im Projektordner: python mod/tools/logo.py [--icons]"""
import math
import re
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "mod/src/main/resources/assets/whitevisuals"
SIZES = [12, 14, 16, 18, 20, 22, 24, 26, 28, 30, 32, 36, 40, 44, 48, 56, 64, 72, 80, 96, 112, 128]  # dieselbe Liste steht in Ui.java
ICE, WHITE = (77, 255, 181), (255, 255, 255)  # ICE heißt noch so, ist aber das Aurora-Grün


import svgfill

# Aetheris-Emblem: verschlungene Klingen, die ein A bilden, in der Mitte der Tropfen. Einfarbige Fassung für kleine Größen;
# das Glas-Emblem (emblem.png, neben diesem Skript) steht auf den App-Icons.
# Dieselbe Form steht als SVG-Symbol „mark“ in index.html und im Launcher (launcher/ui/index.html)
MARK = [
    "M792 48 L838 44 C870 98 902 152 930 205 C958 258 976 298 1005 362 C1034 426 1078 512 1105 590 C1132 668 1160 758 1168 830 C1176 902 1166 962 1152 1020 C1138 1078 1106 1134 1085 1175 C1064 1216 1044 1242 1024 1268 C982 1254 941 1239 905 1222 C869 1205 838 1184 808 1164 C843 1124 877 1084 905 1040 C933 996 958 950 975 900 C992 850 1003 785 1008 740 C1013 695 1008 661 1004 628 C981 587 958 546 925 510 C892 474 848 442 805 410 C795 350 785 290 783 230 C781 170 786 109 792 48 Z",  # rechte Klinge
    "M662 262 L706 268 C707 319 709 369 704 420 C699 471 688 521 677 572 C648 593 618 614 590 640 C562 666 535 697 508 728 C508 760 507 793 516 830 C525 867 538 910 560 950 C582 990 614 1035 650 1072 C686 1109 719 1137 775 1172 C831 1207 912 1255 985 1284 C1058 1313 1134 1328 1210 1346 C1286 1364 1363 1378 1440 1392 L1478 1436 C1427 1463 1376 1490 1330 1506 C1284 1522 1248 1530 1200 1530 C1152 1530 1093 1523 1040 1508 C987 1493 937 1467 880 1440 C823 1413 753 1375 700 1345 C647 1315 606 1292 560 1262 C514 1232 469 1198 424 1165 C405 1114 386 1062 378 1010 C370 958 368 901 376 850 C384 799 404 758 425 705 C446 652 476 588 505 530 C534 472 574 400 600 355 C626 310 644 286 662 262 Z",  # linke Klinge, läuft unten nach rechts durch
    "M470 1244 C520 1278 570 1312 640 1352 C710 1392 800 1438 890 1484 C851 1532 812 1580 790 1604 C768 1628 762 1628 757 1628 C755 1634 753 1640 720 1600 C687 1560 602 1444 560 1385 C518 1326 494 1285 470 1244 Z",  # Spitze
    "M352 900 C324 924 297 948 265 990 C233 1032 191 1097 160 1150 C129 1203 101 1262 80 1310 C59 1358 34 1409 32 1440 C30 1471 48 1482 66 1494 L286 1448 C290 1396 295 1343 312 1290 C329 1237 358 1184 388 1130 C372 1089 356 1048 350 1010 C344 972 348 936 352 900 Z",  # linkes Bein
    "M1190 926 C1218 957 1245 988 1275 1030 C1305 1072 1343 1128 1370 1180 C1397 1232 1416 1286 1436 1340 C1401 1338 1366 1335 1330 1330 C1294 1325 1258 1316 1222 1308 C1216 1278 1209 1248 1196 1215 C1183 1182 1162 1147 1142 1112 C1157 1082 1172 1051 1180 1020 C1188 989 1189 958 1190 926 Z",  # rechtes Bein
    "M756 792 C772 836 806 862 806 898 C806 926 784 946 756 946 C728 946 706 926 706 898 C706 862 740 836 756 792 Z",  # Tropfen
]
_x0, _y0, _x1, _y1 = svgfill.bounds(MARK)
CX, CY, K = (_x0 + _x1) / 2, (_y0 + _y1) / 2, 46 / (_y1 - _y0)  # 1 Einheit Rand oben und unten


def mark(size, over=8):
    """Einfarbige Maske des ganzen Zeichens"""
    half = 24 / K
    return svgfill.fill(MARK, (CX - half, CY - half, CX + half, CY + half), size, size, over)


def svg_d():
    return " ".join(re.sub(r"(-?\d*\.?\d+)[ ,]+(-?\d*\.?\d+)", lambda m: f"{(float(m.group(1)) - CX) * K + 24:.2f} {(float(m.group(2)) - CY) * K + 24:.2f}", d) for d in MARK)


def svg_paths():
    return f'<path fill="currentColor" d="{svg_d()}"/>'


def emblem(size):
    """Glas-Emblem, size = Höhe"""
    img = Image.open(Path(__file__).resolve().parent / "emblem.png")
    return img.resize((round(size * img.width / img.height), size), Image.LANCZOS)


def ramp(size, top, bottom):
    column = Image.new("RGB", (1, size))
    column.putdata([tuple(round(a + (b - a) * y / max(1, size - 1)) for a, b in zip(top, bottom)) for y in range(size)])
    return column.resize((size, size))


def coloured(size, rgb=WHITE):
    """Einfarbig, ohne Verlauf"""
    img = Image.new("RGBA", (size, size), rgb + (0,))
    img.putalpha(mark(size))
    return img


def tile(size):
    """App-Icon: schwarze Kachel, unten ein weicher Aurora-Schein ohne Kante, darüber das Zeichen"""
    import numpy as np
    n = 1024
    y, x = np.mgrid[0:n, 0:n].astype(np.float64)
    sky = np.array([6, 10, 9]) + (np.array([0, 0, 0]) - np.array([6, 10, 9])) * (y / n)[..., None]
    side = np.cos(np.clip((x - 512) / 560, -1, 1) * np.pi / 2) ** 1.6
    glow = 0.42 * np.exp(-(n - y) / 150) * side
    sky = sky * (1 - glow[..., None]) + np.array(ICE) * glow[..., None]
    sky += np.random.default_rng(1).uniform(-0.6, 0.6, sky.shape)  # gegen Stufen im Verlauf
    img = Image.fromarray(np.clip(np.round(sky), 0, 255).astype(np.uint8), "RGB")
    if size <= 48:  # das Glas wird so klein zu Matsch: weißes Zeichen
        logo = coloured(760)
    else:
        logo = emblem(800)
        for blur, power in ((60, 0.5), (16, 0.35)):  # weiches Leuchten hinter dem Glas
            halo = Image.new("L", (n, n), 0)
            halo.paste(logo.getchannel("A"), ((n - logo.width) // 2, 92))
            img.paste((150, 205, 240), (0, 0), halo.filter(ImageFilter.GaussianBlur(blur)).point(lambda v: round(v * power)))
    img.paste(logo, ((n - logo.width) // 2, 92 if size > 48 else 120), logo)
    shape = Image.new("L", (n * 2, n * 2), 0)
    ImageDraw.Draw(shape).rounded_rectangle([0, 0, n * 2 - 1, n * 2 - 1], radius=470, fill=255)
    shape = shape.resize((n, n), Image.LANCZOS)
    line = Image.new("L", (n, n), 0)  # haarfeiner heller Rand
    ImageDraw.Draw(line).rounded_rectangle([3, 3, n - 4, n - 4], radius=232, outline=255, width=5)
    img.paste((180, 255, 225), (0, 0), line.point(lambda v: round(v * 0.22)))
    img.putalpha(shape)
    return img.resize((size, size), Image.LANCZOS)


def main():
    out = ASSETS / "textures/gui/logo"
    out.mkdir(parents=True, exist_ok=True)
    for size in SIZES:
        coloured(size, WHITE).save(out / f"{size}.png", optimize=True)  # weiß, Ui.logo färbt ein
    if "--icons" in sys.argv:
        tile(256).save(ASSETS / "icon.png", optimize=True)
        tile(256).save(ROOT / "launcher/ui/icon.png", optimize=True)
        tile(64).save(ROOT / "assets/icon-64.png", optimize=True)
        tile(180).save(ROOT / "assets/apple-touch-icon.png", optimize=True)
        tile(1024).save(ROOT / "launcher/build/icon-1024.png", optimize=True)
        tile(256).save(ROOT / "launcher/build/icon-256.png", optimize=True)
        steps = [tile(s) for s in (16, 24, 32, 48, 64, 128, 256)]
        steps[-1].save(ROOT / "launcher/build/icon.ico", sizes=[i.size for i in steps], append_images=steps[:-1])
        big = Image.new("RGBA", (2048, 2048), (0, 0, 0, 255))
        logo = emblem(1300)
        big.alpha_composite(logo, ((2048 - logo.width) // 2, 374))
        big.save(ROOT / "launcher/build/logo-2048.png", optimize=True)
        coloured(184).save(ROOT / "launcher/ui/mark.png", optimize=True)
        lite = ROOT / "lite/common/src/main/resources/assets/nightclient"  # Lite 1.16.5 und 26.3: Zeichen in der Leiste, Mod-Icon
        coloured(64).save(lite / "textures/logo.png", optimize=True)
        tile(128).save(lite / "icon.png", optimize=True)
        for page in ("index.html", "launcher/ui/index.html"):  # SVG-Symbol der Website und des Launchers
            path = ROOT / page
            html = path.read_text(encoding="utf-8")
            html = re.sub(r'(<symbol id="mark" viewBox="0 0 48 48">)\s*.*?\s*(</symbol>)', lambda m: m.group(1) + svg_paths() + m.group(2), html, count=1, flags=re.S)
            path.write_text(html, encoding="utf-8", newline="\n")
    print("ok", len(SIZES), "Logos")


if __name__ == "__main__":
    main()
