"""Launcher für macOS und Linux bauen, auch unter Windows:  python launcher/tools/platforms.py

Vorher:  npx electron-builder --linux dir -c.directories.output=dist-linux   (in launcher/)
Ergebnis in launcher/dist-extra/:
  AetherisClient-macOS-arm64.zip, AetherisClient-macOS-x64.zip  (.app aus dem offiziellen Electron-Archiv, Prüfsumme geprüft)
  AetherisClient-Linux-x64.tar.gz                                (mit Ausführrechten; unter Windows gehen die sonst verloren)
electron-builder baut macOS nur auf einem Mac, darum hier von Hand: Archiv-zu-Archiv, Verknüpfungen und Rechte bleiben erhalten.
Die .app ist nicht von Apple signiert: macOS fragt beim ersten Start (siehe Website).
Mit --place: in releases/launcher/ legen (in Teilen zu 45 MB wie das Windows-Setup). Der Ordner wechselt nicht je Version:
die Mod holt sich der Launcher selbst, neu gebaut wird nur, wenn sich der Launcher ändert (sonst wächst das Repository je Release).
"""
import hashlib
import io
import json
import os
import plistlib
import stat
import sys
import tarfile
import urllib.request
import zipfile

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..'))
NAME = 'Aetheris Client'
ELECTRON = json.load(open(os.path.join(ROOT, 'node_modules', 'electron', 'package.json'), encoding='utf-8'))['version']
VERSION = json.load(open(os.path.join(ROOT, 'package.json'), encoding='utf-8'))['version']
UNPACKED = os.path.join(ROOT, 'dist-linux', 'linux-unpacked')
OUT = os.path.join(ROOT, 'dist-extra')
CACHE = os.path.join(ROOT, 'dist-extra', 'cache')
BASE = f'https://github.com/electron/electron/releases/download/v{ELECTRON}/'


def fetch(name):
    os.makedirs(CACHE, exist_ok=True)
    target = os.path.join(CACHE, name)
    if not os.path.exists(target):
        with urllib.request.urlopen(BASE + name, timeout=120) as response, open(target + '.tmp', 'wb') as out:
            out.write(response.read())
        os.replace(target + '.tmp', target)
    return target


def electron_zip(arch):
    name = f'electron-v{ELECTRON}-darwin-{arch}.zip'
    sums = open(fetch('SHASUMS256.txt'), encoding='utf-8').read()
    wanted = next(line.split()[0] for line in sums.splitlines() if line.endswith('*' + name) or line.endswith(' ' + name))
    path = fetch(name)
    if hashlib.sha256(open(path, 'rb').read()).hexdigest() != wanted:
        os.remove(path)
        raise SystemExit(f'Prüfsumme falsch: {name}')
    return path


def icns():
    from PIL import Image
    data = io.BytesIO()
    Image.open(os.path.join(ROOT, 'build', 'icon-1024.png')).convert('RGBA').save(data, format='ICNS')
    return data.getvalue()


def resources():
    """Inhalt von resources/ (app, css, js, assets) aus dem Linux-Bau: reines JavaScript, auf jedem System gleich"""
    root = os.path.join(UNPACKED, 'resources')
    for folder, _, files in os.walk(root):
        for file in files:
            full = os.path.join(folder, file)
            yield os.path.relpath(full, root).replace(os.sep, '/'), full


def mac(arch):
    out = os.path.join(OUT, f'AetherisClient-macOS-{arch}.zip')
    icon = icns()
    with zipfile.ZipFile(electron_zip(arch)) as src, zipfile.ZipFile(out + '.tmp', 'w', zipfile.ZIP_DEFLATED) as dst:
        for info in src.infolist():
            if not info.filename.startswith('Electron.app/'):
                continue  # LICENSE, version: nicht in die .app
            rest = info.filename[len('Electron.app/'):]
            if rest == 'Contents/Resources/default_app.asar':
                continue
            data = src.read(info)
            if rest == 'Contents/Info.plist':
                plist = plistlib.loads(data)
                plist.update(CFBundleName=NAME, CFBundleDisplayName=NAME, CFBundleIdentifier='de.whitevisuals.aetheris',
                             CFBundleShortVersionString=VERSION, CFBundleVersion=VERSION)
                data = plistlib.dumps(plist)
            elif rest == 'Contents/Resources/electron.icns':
                data = icon
            copy = zipfile.ZipInfo(f'{NAME}.app/{rest}', info.date_time)
            copy.external_attr, copy.create_system = info.external_attr, info.create_system  # Rechte und Verknüpfungen
            copy.compress_type = zipfile.ZIP_STORED if stat.S_ISLNK(info.external_attr >> 16) else zipfile.ZIP_DEFLATED
            dst.writestr(copy, data)
        for rel, full in resources():
            info = zipfile.ZipInfo(f'{NAME}.app/Contents/Resources/{rel}', (2026, 1, 1, 0, 0, 0))
            info.external_attr, info.create_system, info.compress_type = (stat.S_IFREG | 0o644) << 16, 3, zipfile.ZIP_DEFLATED
            dst.writestr(info, open(full, 'rb').read())
    os.replace(out + '.tmp', out)
    return out


EXECUTABLE = {'AetherisClient', 'chrome_crashpad_handler', 'chrome-sandbox'}


def linux():
    out = os.path.join(OUT, 'AetherisClient-Linux-x64.tar.gz')
    top = 'AetherisClient'
    with tarfile.open(out + '.tmp', 'w:gz') as tar:
        for folder, dirs, files in os.walk(UNPACKED):
            dirs.sort()
            for file in sorted(files):
                full = os.path.join(folder, file)
                rel = os.path.relpath(full, UNPACKED).replace(os.sep, '/')
                info = tar.gettarinfo(full, f'{top}/{rel}')
                info.mode = 0o755 if rel in EXECUTABLE else 0o644
                info.uid = info.gid = 0
                info.uname = info.gname = ''
                with open(full, 'rb') as data:
                    tar.addfile(info, data)
    os.replace(out + '.tmp', out)
    return out


def check(path):
    """Selbstprüfung: Programm ausführbar, Verknüpfungen erhalten, App-Code an der richtigen Stelle"""
    if path.endswith('.zip'):
        with zipfile.ZipFile(path) as z:
            infos = {i.filename: i for i in z.infolist()}
            main = infos[f'{NAME}.app/Contents/MacOS/Electron']
            assert main.external_attr >> 16 & 0o111, 'Electron nicht ausführbar'
            assert any(stat.S_ISLNK(i.external_attr >> 16) for i in infos.values()), 'Verknüpfungen fehlen'
            assert f'{NAME}.app/Contents/Resources/app/main.js' in infos, 'main.js fehlt'
            assert plistlib.loads(z.read(f'{NAME}.app/Contents/Info.plist'))['CFBundleName'] == NAME
    else:
        with tarfile.open(path) as tar:
            members = {m.name: m for m in tar.getmembers()}
            assert members['AetherisClient/AetherisClient'].mode & 0o111, 'AetherisClient nicht ausführbar'
            assert 'AetherisClient/resources/app/main.js' in members, 'main.js fehlt'


PART = 45 * 1024 * 1024  # wie tools/release.js


def place(path):
    folder = os.path.join(ROOT, '..', 'releases', 'launcher')
    os.makedirs(folder, exist_ok=True)
    name = os.path.basename(path)
    for old in os.listdir(folder):
        if old == name or old.startswith(name + '.part'):
            os.remove(os.path.join(folder, old))
    data = open(path, 'rb').read()
    for i in range(0, len(data), PART):
        open(os.path.join(folder, f'{name}.part{i // PART + 1}'), 'wb').write(data[i:i + PART])


if __name__ == '__main__':
    if not os.path.isdir(UNPACKED):
        sys.exit('Erst: npx electron-builder --linux dir -c.directories.output=dist-linux')
    os.makedirs(OUT, exist_ok=True)
    for result in (mac('arm64'), mac('x64'), linux()):
        check(result)
        if '--place' in sys.argv:
            place(result)
        print(f'ok {os.path.basename(result)} {os.path.getsize(result) // 1048576} MB')
