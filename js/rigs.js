/* Shop-Hüte und -Rucksäcke als echte Blockmodelle: Quader mit eigener, Pixel für Pixel gemalter Textur (wie in Blockbench).
   Läuft im Browser (Website, Launcher) und in Node (tools/cosmetics.js exportiert es für die Mod).
   Einheit: halbe Skin-Pixel, wie models.js. Kopf: x/z −8…8, y −8…8 (oben = 8), vorne = +z. Rucksack: x −8…8, y −10…10, hinten = −z.
   Ergebnis je Modell: Textur (RGBA) und Flächen (4 Ecken, Normale, Texturrechteck in Texeln). */
(function (root) {
  'use strict';

  /* ---------- Farben ---------- */
  const rgb = (hex) => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16));
  const shade = (c, k) => c.map((v) => Math.max(0, Math.min(255, Math.round(v * k))));
  const mix = (a, b, t) => a.map((v, i) => Math.round(v + (b[i] - v) * t));
  // Fester Zufall je Texel, damit Website und Mod dasselbe Bild bekommen
  const noise = (x, y, seed) => {
    let h = (x * 374761393 + y * 668265263 + seed * 2147483647) | 0;
    h = Math.imul(h ^ (h >>> 13), 1274126177);
    return ((h ^ (h >>> 16)) >>> 0) / 4294967295;
  };

  /* Material: Grundfarbe mit Körnung, dunklem Rand (Umgebungsverdeckung), heller Oberseite und Verlauf auf den Seiten.
     over(face, x, y, w, h) darf eine Farbe ('#rrggbb' oder [r,g,b,a]) liefern, sonst gilt das Material */
  function mat(base, { grain = 7, edge = 0.8, top = 1.12, bottom = 0.68, fade = 0.12, seed = 1, over = null } = {}) {
    const c0 = typeof base === 'string' ? rgb(base) : base;
    return (face, x, y, w, h) => {
      const own = over && over(face, x, y, w, h);
      if (own === 'clear') return [0, 0, 0, 0];
      let c = own ? (typeof own === 'string' ? rgb(own) : own) : c0;
      if (c.length === 4) return c; // fertige Farbe mit Deckkraft
      let k = 1 + (noise(x, y, seed + face.length) - 0.5) * grain / 50;
      if (face === 'up') k *= top;
      else if (face === 'down') k *= bottom;
      else k *= 1 + fade / 2 - fade * (y + 0.5) / h; // oben heller, unten dunkler
      if (x === 0 || y === 0 || x === w - 1 || y === h - 1) k *= edge;
      return [...shade(c, k), 255];
    };
  }

  /* ---------- Bauen ---------- */
  const FACE = {
    front: { n: [0, 0, 1], c: (a, b) => [[a[0], b[1], b[2]], [b[0], b[1], b[2]], [b[0], a[1], b[2]], [a[0], a[1], b[2]]], s: (d) => [d[0], d[1]] },
    back: { n: [0, 0, -1], c: (a, b) => [[b[0], b[1], a[2]], [a[0], b[1], a[2]], [a[0], a[1], a[2]], [b[0], a[1], a[2]]], s: (d) => [d[0], d[1]] },
    east: { n: [1, 0, 0], c: (a, b) => [[b[0], b[1], b[2]], [b[0], b[1], a[2]], [b[0], a[1], a[2]], [b[0], a[1], b[2]]], s: (d) => [d[2], d[1]] },
    west: { n: [-1, 0, 0], c: (a, b) => [[a[0], b[1], a[2]], [a[0], b[1], b[2]], [a[0], a[1], b[2]], [a[0], a[1], a[2]]], s: (d) => [d[2], d[1]] },
    up: { n: [0, 1, 0], c: (a, b) => [[a[0], b[1], a[2]], [b[0], b[1], a[2]], [b[0], b[1], b[2]], [a[0], b[1], b[2]]], s: (d) => [d[0], d[2]] },
    down: { n: [0, -1, 0], c: (a, b) => [[a[0], a[1], b[2]], [b[0], a[1], b[2]], [b[0], a[1], a[2]], [a[0], a[1], a[2]]], s: (d) => [d[0], d[2]] },
  };

  const turn = (p, axis, deg, o) => {
    const r = (deg * Math.PI) / 180, cs = Math.cos(r), sn = Math.sin(r);
    const v = [p[0] - o[0], p[1] - o[1], p[2] - o[2]];
    const [i, j] = axis === 'x' ? [1, 2] : axis === 'y' ? [2, 0] : [0, 1];
    const a = v[i] * cs - v[j] * sn, b = v[i] * sn + v[j] * cs;
    v[i] = a; v[j] = b;
    return [v[0] + o[0], v[1] + o[1], v[2] + o[2]];
  };

  const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
  const unit = (v) => v.map((n) => n / (Math.hypot(...v) || 1));

  /* Teile zu Textur und Flächen; Texturbreite fest, Höhe nach Bedarf */
  function build(parts) {
    const W = 128, rects = [];
    let x = 0, y = 0, row = 0;
    for (const part of parts) {
      const d = [0, 1, 2].map((i) => part.to[i] - part.from[i]);
      for (const name of part.faces || Object.keys(FACE)) {
        const [fw, fh] = FACE[name].s(d).map((v) => Math.max(1, Math.round(v * (part.res || 1)))); // res: Texel je Einheit
        if (x + fw > W) { x = 0; y += row; row = 0; }
        rects.push({ part, name, x, y, w: fw, h: fh });
        x += fw;
        row = Math.max(row, fh);
      }
    }
    const H = Math.max(16, Math.ceil((y + row) / 16) * 16);
    const pixels = new Uint8ClampedArray(W * H * 4);
    const quads = [];
    for (const r of rects) {
      for (let v = 0; v < r.h; v++) for (let u = 0; u < r.w; u++) {
        const c = r.part.paint(r.name, u, v, r.w, r.h);
        pixels.set(c.length === 4 ? c : [...c, 255], ((r.y + v) * W + r.x + u) * 4);
      }
      let corners = FACE[r.name].c(r.part.from, r.part.to), normal = FACE[r.name].n;
      if (r.part.warp) { // verformter Quader: Normale aus den Diagonalen der neuen Fläche
        corners = corners.map(r.part.warp);
        const [a, b] = [[2, 0], [3, 1]].map(([i, j]) => corners[i].map((v, k) => v - corners[j][k]));
        const n = cross(b, a);
        if (Math.hypot(...n) > 1e-6) normal = unit(n);
      }
      for (const rot of r.part.rot || []) {
        corners = corners.map((p) => turn(p, rot[0], rot[1], rot[2]));
        normal = turn(normal, rot[0], rot[1], [0, 0, 0]);
      }
      quads.push({ corners, normal, uv: [r.x, r.y, r.w, r.h] });
    }
    return { width: W, height: H, pixels, quads };
  }

  /* Kleine Werkzeuge für die Entwürfe */
  const box = (from, to, paint, opts = {}) => ({ from, to, paint, ...opts });
  // Ring aus vier Wänden um den Kopf (r = halbe Innenweite, t = Wanddicke)
  const ring = (y0, y1, r, t, paint) => [
    box([-r - t, y0, r], [r + t, y1, r + t], paint), box([-r - t, y0, -r - t], [r + t, y1, -r], paint),
    box([r, y0, -r], [r + t, y1, r], paint), box([-r - t, y0, -r], [-r, y1, r], paint),
  ];
  const mirrorX = (part) => [part, { ...part, from: [-part.to[0], part.from[1], part.from[2]], to: [-part.from[0], part.to[1], part.to[2]] }];
  /* Geschwungenes Rundstück ohne Knicke (Horn, Ast, Ohr, Band) durch die Punkte [x, y, z, halbe Dicke].
     steps: Abschnitte je Punktpaar, flat: Tiefe als Anteil der Breite, ref: grobe Richtung der Vorderseite.
     paint(t, face, x, y, w, h): Farbe; t läuft über die ganze Länge von 0 bis 1 */
  function curve(points, paint, { steps = 3, flat = 1, ref = [0, 0, 1], res = 2, grain = 8, seed = 1 } = {}) {
    const at = (i) => points[Math.max(0, Math.min(points.length - 1, i))], line = [];
    for (let i = 0; i < points.length - 1; i++) for (let s = 0; s < steps + (i === points.length - 2 ? 1 : 0); s++) {
      const t = s / steps, [a, b, c, d] = [at(i - 1), at(i), at(i + 1), at(i + 2)]; // Catmull-Rom
      line.push(b.map((v, k) => v + 0.5 * t * (c[k] - a[k] + t * (2 * a[k] - 5 * v + 4 * c[k] - d[k] + t * (3 * (v - c[k]) + d[k] - a[k])))));
    }
    const frame = line.map((_, i) => {
      const p = line[Math.max(0, i - 1)], q = line[Math.min(line.length - 1, i + 1)];
      const up = unit([q[0] - p[0], q[1] - p[1], q[2] - p[2]]), side = unit(cross(up, ref));
      return [side, cross(side, up)];
    });
    const n = line.length - 1, corner = (i, x, z) => [0, 1, 2].map((k) => line[i][k] + (frame[i][0][k] * x + frame[i][1][k] * z * flat) * Math.max(0.05, line[i][3]));
    return line.slice(1).map((q, i) => {
      const p = line[i], r = Math.max(p[3], q[3], 0.05), len = Math.hypot(q[0] - p[0], q[1] - p[1], q[2] - p[2]);
      const own = (f, x, y, w, h) => paint(f === 'up' ? 1 : f === 'down' ? 0 : (i + 1 - (y + 0.5) / h) / n, f, x, y, w, h);
      return box([-r, 0, -r * flat], [r, len, r * flat], mat('#ffffff', { grain, edge: 1, fade: 0, seed: seed + i, over: own }), {
        res, faces: ['front', 'back', 'east', 'west', ...(i === 0 ? ['down'] : []), ...(i === n - 1 ? ['up'] : [])],
        warp: ([x, y, z]) => corner(y > len / 2 ? i + 1 : i, Math.sign(x), Math.sign(z)) });
    });
  }
  // Verlauf durch mehrere Farben: blend(t, '#…', '#…', …)
  const blend = (t, ...hex) => { const f = Math.max(0, Math.min(0.9999, t)) * (hex.length - 1), i = Math.floor(f); return mix(rgb(hex[i]), rgb(hex[i + 1]), f - i); };
  const both = (make) => [-1, 1].flatMap(make);

  // Lage auf einer Fläche, mittig: (cx, cy) mit y nach oben
  const centred = (x, y, w, h) => [x - w / 2 + 0.5, h / 2 - y - 0.5];
  const disc = (x, y, cx, cy, r) => Math.hypot(x - cx, y - cy) < r;

  /* ---------- Hüte ---------- */
  const gold = (seed) => mat('#ffc928', { grain: 10, seed, over: (f, x, y, w, h) => (f !== 'up' && f !== 'down' && y === 0 ? '#fff1a0' : f !== 'up' && f !== 'down' && y === h - 1 ? '#b8860b' : null) });
  const gem = (color) => mat(color, { grain: 4, edge: 0.7, over: (f, x, y) => (x === 0 && y === 0 ? '#ffffff' : null) });

  const HATS = {
    catears: () => { // Samtkatze: weich zulaufende Ohren mit hellem Flaum auf einem schmalen Reif, Goldring und Glöckchen
      const gold2 = (seed) => mat('#f0bd4a', { grain: 8, seed, top: 1.3 });
      return [
        box([-9.4, 8.6, -0.9], [9.4, 9.9, 0.9], mat('#1c1d24', { grain: 6, top: 1.5 }), { res: 2 }),
        ...both((s) => [
          ...curve([[s * 5.4, 8.6, 0, 3.6], [s * 6.2, 11.4, 0, 3.05], [s * 7.1, 14.2, -0.2, 1.75], [s * 7.8, 16.8, -0.5, 0.15]], (t, f, x, y, w) => {
            const c = Math.abs((x + 0.5) / w - 0.5) * 2;
            if (f === 'front' && t < 0.84 && c < 0.7) return t < 0.3 && noise(x, 3, 9) > t * 2.6 ? '#fbf3f6' : blend(c * 0.7 + t * 0.5, '#ffd3df', '#f290ae', '#b9506f');
            return shade(blend(t, '#23242c', '#34363f', '#4b4e5a'), c > 0.86 && f === 'front' ? 1.5 : 1);
          }, { flat: 0.42, res: 3, steps: 3, seed: 2 }),
        ]),
        ...Array.from({ length: 8 }, (_, i) => box([8.3, 12.8, 1], [9.1, 13.1, 1.4], gold2(i), { res: 2, rot: [['z', i * 45, [8.7, 11.9, 0]]] })),
        box([-10.6, 5.6, -1.1], [-8.4, 7.8, 1.1], gold2(9), { res: 2 }), box([-10.8, 6.5, -1.3], [-8.2, 6.9, 1.3], mat('#9a6a1c'), { res: 2 }), box([-9.8, 7.8, -0.3], [-9.2, 8.8, 0.3], gold2(10)),
      ];
    },
    foxears: () => { // Kitsune: hohe Fuchsohren und eine bemalte Fuchsmaske seitlich am Kopf
      const mask = (seed) => mat('#fbf7ef', { grain: 3, edge: 0.92, fade: 0.06, seed, over: (f, x, y, w, h) => {
        if (f !== 'east') return null;
        const cx = (x + 0.5) / w - 0.5, cy = 0.5 - (y + 0.5) / h, a = Math.abs(cx);
        if (a > 0.1 && a < 0.4 && Math.abs(cy - 0.02 - (a - 0.1) * 0.5) < 0.055) return '#1a1014'; // Augenschlitze
        if (a > 0.14 && a < 0.46 && Math.abs(cy - 0.13 - (a - 0.1) * 0.55) < 0.03) return '#d3262e';
        if (a < 0.1 && cy > 0.2 && Math.abs(cy - 0.31) + a * 1.2 < 0.12) return '#d3262e'; // Stirnflamme
        if (a > 0.28 && a < 0.46 && (Math.abs(cy + 0.14 - a * 0.12) < 0.02 || Math.abs(cy + 0.24 - a * 0.12) < 0.02)) return '#d3262e';
        return null;
      } });
      const tilt = [['x', 14, [0, 4, 0]], ['z', -8, [10, 4, 0]]];
      return [
        ...both((s) => curve([[s * 5.2, 8, 0, 3.7], [s * 6, 12, 0.2, 3.1], [s * 7, 16.4, 0, 1.7], [s * 7.6, 20.4, -0.6, 0.12]], (t, f, x, y, w) => {
          const c = Math.abs((x + 0.5) / w - 0.5) * 2;
          if (f === 'front' && t < 0.7 && c < 0.72) return t < 0.4 && noise(x, 5, 4) > t * 2 ? '#fffaf0' : blend(c * 0.6 + t * 0.5, '#fff0d8', '#f0c9a0', '#b9652f');
          return blend(t, '#d9601c', '#f0842e', '#e2701f', '#3a1a12', '#1a0f0d');
        }, { flat: 0.42, res: 3, steps: 3, seed: 5 })),
        ...ring(4.4, 5.6, 9.2, 0.6, mat('#c3222b', { grain: 6, over: (f, x, y) => ((x + y) % 3 === 0 ? '#8c141c' : null) })).map((p) => ({ ...p, res: 2 })),
        box([10, -1.5, -5], [11.2, 8.5, 5], mask(1), { res: 3, rot: tilt }),
        box([10.2, -3.4, -3], [11.4, -1.5, 3], mat('#fbf7ef', { grain: 3, edge: 0.94 }), { res: 2, rot: tilt }),
        box([11.2, -2.2, -1.5], [13.4, 1.4, 1.5], mat('#fffdf8', { grain: 3, edge: 0.95 }), { res: 2, rot: tilt }),
        box([13.2, 0.2, -0.8], [13.9, 1.5, 0.8], mat('#1a1014', { edge: 1 }), { res: 2, rot: tilt }),
        ...[-1, 1].flatMap((s) => curve([[10.6, 7.8, s * 3.4, 1.7], [10.6, 10.4, s * 4.1, 1.1], [10.4, 12.8, s * 4.5, 0.1]], (t, f, x, y, w) => (f === 'front' && Math.abs((x + 0.5) / w - 0.5) < 0.26 && t < 0.7 ? '#d3262e' : '#fbf7ef'), { flat: 0.35, ref: [1, 0, 0], steps: 2 }).map((p) => ({ ...p, rot: tilt }))),
        ...[-1, 1].flatMap((s) => curve([[10.6, 2.5, s * 5.2, 0.35], [11, -3, s * 5.6, 0.35], [11.2, -8, s * 5, 0.35]], () => '#c3222b', { steps: 2 })),
        ...[-1, 1].map((s) => box([10.6, -10.6, s * 5 - 0.6], [11.8, -8, s * 5 + 0.6], mat('#e8b84a', { grain: 12 }), { res: 2 })),
      ];
    },
    bandana: () => { // Schattenläufer: schwarzes Stirnband mit graviertem Stahl und langen, wehenden Enden
      const cloth = (seed) => mat('#17191f', { grain: 7, edge: 0.95, seed, over: (f, x, y, w, h) => (f === 'up' || f === 'down' ? null : y === 0 || y === h - 1 ? '#3fdca6' : shade(rgb('#1b1e26'), 1 + Math.sin(y * 1.7 + Math.sin(x * 0.3) * 1.2) * 0.22)) });
      const plate = mat('#aebac6', { grain: 5, edge: 0.7, over: (f, x, y, w, h) => {
        if (f !== 'front') return f === 'up' ? '#eef5fa' : null;
        const [cx, cy] = centred(x, y, w, h), a = Math.abs(cx), b = Math.abs(cy);
        if (Math.sqrt(a) + Math.sqrt(b) < 2.75) return a + b < 2.6 ? '#3fdca6' : '#14181f'; // vierzackiger Stern
        if (a > w / 2 - 3.2 && a < w / 2 - 1.4 && b < 1.2) return b < 0.6 ? '#f4fafd' : '#5c6874'; // Nieten
        return Math.abs(cx + cy * 1.2 - 8) < 1.4 || Math.abs(cx + cy * 1.2 + 9) < 0.8 ? '#ffffff' : blend(y / h, '#e3ecf3', '#a3b0bd', '#76838f');
      } });
      const tail = (pts, seed) => curve(pts, (t, f, x, y, w) => (x === 0 || x === w - 1 ? '#3fdca6' : t > 0.95 && x % 2 ? '#3fdca6' : shade(rgb('#1b1e26'), 1.1 + Math.sin(x * 1.3 + t * 9) * 0.3)), { flat: 0.14, seed, steps: 4 });
      return [
        ...ring(2.6, 6.8, 10, 0.9, cloth(1)).map((p) => ({ ...p, res: 2 })),
        box([-6.2, 2, 10.8], [6.2, 7.4, 11.7], plate, { res: 3 }),
        box([-2, 2.8, -13], [2, 6.6, -10.8], cloth(5), { res: 2 }),
        ...tail([[1, 4.6, -12, 1.4], [3.4, 2.6, -15, 1.9], [4.2, -3, -16.4, 2], [6.8, -9, -18.4, 2], [6.4, -15, -21, 1.9]], 11),
        ...tail([[-1, 4.4, -12, 1.4], [-3, 1.4, -14.4, 1.8], [-3.2, -4, -15, 1.9], [-5.4, -9.4, -17.4, 1.8]], 31),
      ];
    },
    crown: () => [
      box([-8.5, 8, -8.5], [8.5, 11, 8.5], mat('#9e1530', { grain: 14, top: 1.05, over: (f, x, y, w, h) => (f === 'up' && (x + y) % 4 === 0 ? '#c42a48' : null) })),
      ...ring(8, 12, 8.5, 1.5, gold(3)),
      ...[-6, -2, 2, 6].flatMap((s) => [box([s - 1, 12, 8.5], [s + 1, 15, 10], gold(5)), box([s - 1, 12, -10], [s + 1, 15, -8.5], gold(6)),
        box([8.5, 12, s - 1], [10, 15, s + 1], gold(7)), box([-10, 12, s - 1], [-8.5, 15, s + 1], gold(8))]),
      ...[-6, -2, 2, 6].map((s) => box([s - 0.5, 15, 8.75], [s + 0.5, 16, 9.75], gem('#ffffff'))),
      box([-1.5, 9, 10], [1.5, 11.5, 10.8], gem('#e0182c')),
      box([-6.5, 9.5, 10], [-4.5, 11, 10.6], gem('#2f6dff')), box([4.5, 9.5, 10], [6.5, 11, 10.6], gem('#2f6dff')),
      box([10, 9, -1.5], [10.8, 11.5, 1.5], gem('#1fb36b')), box([-10.8, 9, -1.5], [-10, 11.5, 1.5], gem('#1fb36b')),
      box([-1, 11, -1], [1, 17, 1], gold(9)), box([-2.5, 14.5, -0.75], [2.5, 16, 0.75], gold(10)),
    ],
    wizard: () => {
      const cloth = (seed) => mat('#3c2d8f', { grain: 9, seed, over: (f, x, y) => (noise(x, y, seed) > 0.965 ? '#ffe14d' : null) });
      const parts = [
        box([-14, 8, -14], [14, 9.5, 14], mat('#33267a', { grain: 8, over: (f, x, y, w, h) => (f === 'up' && (x === 1 || y === 1 || x === w - 2 || y === h - 2) ? '#ffd23f' : null) })),
        box([-9, 9.5, -9], [9, 12, 9], mat('#ffc928', { grain: 6, over: (f, x, y, w, h) => (f !== 'up' && f !== 'down' && Math.abs(x - w / 2 + 0.5) < 1.6 ? '#6a4a10' : null) })),
      ];
      const bend = [0, 0.5, 1.5, 3, 5, 7.5];
      [[16, 4], [13, 4], [10, 4], [7, 3.5], [4.5, 3], [2.5, 2.5]].reduce((y, [s, h], i) => {
        parts.push(box([-s / 2, y, -s / 2 - bend[i]], [s / 2, y + h, s / 2 - bend[i]], cloth(20 + i)));
        return y + h;
      }, 12);
      parts.push(box([-1.2, 33, -9.8], [1.2, 35.4, -7.4], gem('#ffe14d')));
      return parts;
    },
    mushroom: () => {
      const spots = (seed) => (f, x, y, w, h) => {
        if (f === 'down') return null;
        const n = f === 'up' ? 5 : 2;
        for (let i = 0; i < n; i++) if (disc(x, y, 2 + Math.floor(noise(i, 1, seed + f.length) * (w - 4)), 1 + Math.floor(noise(i, 2, seed + f.length) * (h - 2)), 1.1 + noise(i, 3, seed) * 0.8)) return '#f8f4ee';
        return null;
      };
      return [
        box([-12, 8, -12], [12, 9, 12], mat('#eadcc0', { over: (f, x) => (f === 'down' && x % 2 === 0 ? '#c9b48e' : null) })),
        box([-12.5, 9, -12.5], [12.5, 13, 12.5], mat('#d8232f', { grain: 9, over: spots(1) })),
        box([-9.5, 13, -9.5], [9.5, 16, 9.5], mat('#e2303a', { grain: 9, over: spots(2) })),
        box([-5.5, 16, -5.5], [5.5, 17.5, 5.5], mat('#e93b44', { grain: 8, over: spots(3) })),
      ];
    },
    headphones: () => {
      const plastic = mat('#202026', { grain: 5, edge: 0.75 });
      const cup = mat('#26262e', { grain: 5, over: (f, x, y, w, h) => {
        if (f !== 'east' && f !== 'west') return null;
        const [cx, cy] = centred(x, y, w, h);
        const r = Math.hypot(cx, cy);
        return r < 2.2 ? '#ff3b6b' : r < 3.2 ? '#3a3a44' : null;
      } });
      return [
        box([-8, 9, -1.5], [8, 10.5, 1.5], mat('#2a2a30', { over: (f, x, y, w) => (f === 'up' && x > 2 && x < w - 3 ? '#4a4a55' : null) })),
        ...mirrorX(box([8, 8, -1.5], [9.5, 10, 1.5], plastic)),
        ...mirrorX(box([9.5, 3, -1.5], [11, 9, 1.5], plastic)),
        ...mirrorX(box([9, -3.5, -4], [13, 5, 4], cup)),
        ...mirrorX(box([8.4, -2.5, -3], [9, 4, 3], mat('#4a4a52', { grain: 12 }))),
      ];
    },
    cowboy: () => {
      const leather = (seed) => mat('#8a5a2e', { grain: 12, seed, over: (f, x, y, w, h) => (f === 'up' && (x === 1 || y === 1 || x === w - 2 || y === h - 2) && (x + y) % 2 === 0 ? '#c79a62' : null) });
      return [
        box([-15, 8, -13], [15, 9, 13], leather(1)),
        box([-15, 9, -13], [-13, 11.5, 13], leather(2), { rot: [['z', 18, [-13, 9, 0]]] }),
        box([13, 9, -13], [15, 11.5, 13], leather(3), { rot: [['z', -18, [13, 9, 0]]] }),
        box([-8, 9, -8], [8, 15, 8], leather(4)),
        box([-8.4, 9, -8.4], [8.4, 10.8, 8.4], mat('#2b1a10', { grain: 4, over: (f, x, y, w) => (f === 'front' && Math.abs(x - w / 2 + 0.5) < 1.6 ? '#d9dce2' : null) })),
        box([-6, 15, -7], [-1, 16, 7], leather(5)), box([1, 15, -7], [6, 16, 7], leather(6)),
      ];
    },
    astronaut: () => [
      box([-10, -9, -10], [10, 11, 10], mat('#eef1f6', { grain: 5, over: (f, x, y, w, h) => {
        if (f !== 'front') return f === 'up' && y < 3 ? '#d5dae3' : null;
        const [cx, cy] = centred(x, y, w, h);
        if (Math.abs(cx) < 7.5 && cy > -4 && cy < 6) {
          if ((cx - cy > 2 && cx - cy < 4) || (cx - cy > 5 && cx - cy < 5.8)) return '#b7d4ff';
          return mix(rgb('#0e1838'), rgb('#2a4580'), (cy + 4) / 10);
        }
        if (Math.abs(cx) < 8.5 && cy > -5 && cy < 7) return '#9aa3b4';
        return null;
      } })),
      box([-10.5, -9, -10.5], [10.5, -6.5, 10.5], mat('#b9c0cc', { grain: 5 })),
      ...mirrorX(box([10, -1, -2], [11.2, 3, 2], mat('#d9dee8', { over: (f, x, y) => (f === 'east' && y === 1 ? '#ff3b30' : null) }))),
      box([5, 11, -3], [6, 15, -2], mat('#9aa3b4')), box([4.5, 15, -3.5], [6.5, 16, -1.5], mat('#ff3b30', { edge: 1 })),
    ],
    pumpkinwitch: () => {
      const cloth = (seed) => mat('#2a2f52', { grain: 10, seed });
      const pumpkin = mat('#ff8a1c', { grain: 10, over: (f, x) => (f !== 'up' && f !== 'down' && x % 3 === 0 ? '#d9650f' : null) });
      const parts = [box([-13, 8, -13], [13, 9.5, 13], cloth(1)), box([-8.5, 9.5, -8.5], [8.5, 11.5, 8.5], pumpkin),
        box([-2, 9.5, 8.5], [2, 12, 9.4], mat('#ffd23f', { edge: 0.6 }))];
      [[15, 4], [11.5, 4], [8, 4], [5, 3.5], [2.5, 3]].reduce((y, [s, h], i) => {
        parts.push(box([-s / 2, y, -s / 2 + i * 0.8], [s / 2, y + h, s / 2 + i * 0.8], cloth(i + 3), { rot: i > 2 ? [['x', 22 * (i - 2), [0, 23, 0]]] : [] }));
        return y + h;
      }, 11.5);
      parts.push(box([-12, 9.5, 4], [-7.5, 13, 8.5], pumpkin), box([-10, 13, 6], [-9.3, 14.5, 6.7], mat('#3f8a1c')));
      return parts;
    },
    voidcap: () => [
      box([-9, 7, -9], [9, 12, 9], mat('#1c1626', { grain: 9, over: (f, x, y, w, h) => {
        if (f !== 'front') return f === 'up' && Math.hypot(x - w / 2 + 0.5, y - h / 2 + 0.5) < 1.5 ? '#8b3fe0' : null;
        const [cx, cy] = centred(x, y, w, h);
        const r = Math.hypot(cx, cy);
        return r < 1 ? '#f4e8ff' : r < 2 ? '#1c1626' : r < 3.2 ? '#a865ff' : null;
      } })),
      box([-8.5, 7, 9], [8.5, 8, 17], mat('#7a2fd0', { grain: 8, over: (f, x, y, w, h) => (f === 'up' && (x === 1 || x === w - 2) ? '#5a1fa0' : null) }), { rot: [['x', 10, [0, 7, 9]]] }),
      box([-1, 12, -1], [1, 13, 1], mat('#8b3fe0')),
    ],
    limeslime: () => [
      box([-7, 8, -7], [7, 20, 7], mat('#36e09a', { grain: 6, edge: 1.25, over: (f, x, y, w, h) => {
        const [cx, cy] = centred(x, y, w, h);
        if (f === 'front') {
          if ((Math.abs(cx + 3) < 1.6 || Math.abs(cx - 3) < 1.6) && cy > 0.5 && cy < 3.5) return cy > 2.4 && Math.abs(Math.abs(cx) - 3) < 0.6 ? '#ffffff' : '#0d3b2a';
          if (Math.abs(cx) < 2.5 && cy > -3.5 && cy < -2.2) return '#0d3b2a';
        }
        return Math.abs(cx) < w / 2 - 2.5 && Math.abs(cy) < h / 2 - 2.5 ? '#21b679' : null; // innerer Kern scheint durch
      } })),
    ],
    springfruit: () => {
      const leaves = (seed) => mat('#4fb52a', { grain: 18, seed, over: (f, x, y) => (noise(x, y, seed) > 0.8 ? '#7fe044' : noise(x, y, seed + 7) > 0.85 ? '#2f7f1a' : null) });
      return [
        box([-9.5, 8, -9.5], [9.5, 12, 9.5], leaves(1)),
        box([-5, 12, -5], [5, 19, 5], mat('#ff9a1f', { grain: 10, over: (f, x, y, w) => (f !== 'up' && f !== 'down' && (x === Math.floor(w / 3) || x === Math.floor((2 * w) / 3)) ? '#e67a10' : null) })),
        box([-0.75, 19, -0.75], [0.75, 21.5, 0.75], mat('#5a3a1a')),
        box([0.75, 20, -0.5], [5, 21, 2.5], leaves(2), { rot: [['z', -15, [0.75, 20, 0]]] }),
        box([-13, 8, -4], [-9.5, 11.5, -0.5], mat('#ffd531', { grain: 8 })),
      ];
    },
    halo: () => Array.from({ length: 8 }, (_, i) => box([-3, 15, 6.2], [3, 16.4, 7.8], mat('#ffe066', { grain: 4, edge: 1.15, top: 1.25, over: (f, x, y, w, h) => (f === 'up' && x > 0 && x < w - 1 ? '#fff6c2' : null) }), { rot: [['y', i * 45, [0, 0, 0]]] })),
    stoneguard: () => {
      const stone = (seed) => mat('#7d7680', { grain: 14, seed, over: (f, x, y) => (f !== 'up' && f !== 'down' && (y % 3 === 2 || (x + (Math.floor(y / 3) % 2) * 2) % 5 === 0) ? '#5b5560' : null) });
      return [
        ...ring(8, 13, 9, 1.5, stone(1)),
        box([-9, 8, -9], [9, 9.5, 9], stone(2)),
        ...ring(9.5, 11, 9.05, 1.5, mat('#e58aa6', { grain: 6 })).map((p) => ({ ...p, from: [p.from[0] * 1.001, p.from[1], p.from[2] * 1.001], to: [p.to[0] * 1.001, p.to[1], p.to[2] * 1.001] })),
        ...[-7, -1, 5].flatMap((s) => [box([s, 13, 9], [s + 2.5, 15.5, 10.5], stone(3)), box([s, 13, -10.5], [s + 2.5, 15.5, -9], stone(4)),
          box([9, 13, s], [10.5, 15.5, s + 2.5], stone(5)), box([-10.5, 13, s], [-9, 15.5, s + 2.5], stone(6))]),
      ];
    },
    desertmask: () => { // Wüstenläufer: gewickelter Schal mit wehendem Ende, runde Messingbrille auf der Stirn
      const linen = (seed, a, b) => mat(a, { grain: 9, seed, edge: 0.9, over: (f, x, y, w, h) => {
        if (f === 'up' || f === 'down') return b;
        const fold = Math.sin(y * 1.5 + Math.sin(x * 0.22 + seed) * 1.6);
        return mix(rgb(b), rgb(a), 0.5 + fold * 0.5);
      } });
      const brass = (seed) => mat('#c9974a', { grain: 10, seed, top: 1.3, over: (f, x, y) => (f === 'front' && y === 0 ? '#ffe2a0' : null) });
      const leather = mat('#3b2417', { grain: 12, edge: 0.85, over: (f, x, y, w, h) => (f !== 'up' && f !== 'down' && (y === 1 || y === h - 2) && x % 3 ? '#8a5f3c' : null) });
      const [ey, r] = [6.2, 3.1];
      const lens = (cx) => [
        ...Array.from({ length: 8 }, (_, i) => box([cx - 1.35, ey + r - 0.9, 9.6], [cx + 1.35, ey + r, 12], brass(i), { res: 2, rot: [['z', i * 45, [cx, ey, 0]]] })),
        box([cx - 2.1, ey - 2.1, 9.7], [cx + 2.1, ey + 2.1, 11.1], mat('#1b5c6e', { grain: 2, edge: 1, fade: 0, over: (f, x, y, w, h) => {
          const d = x + y, k = d / (w + h);
          return Math.abs(d - w * 0.62) < 1.2 ? '#f2fffd' : Math.abs(d - w * 0.95) < 0.6 ? '#a8f5ea' : blend(k, '#6fe6d8', '#1f7f95', '#0b2438');
        } }), { res: 3 }),
      ];
      return [
        ...ring(4.6, 7.8, 9.1, 0.8, leather).map((p) => ({ ...p, res: 2 })),
        ...lens(-3.9), ...lens(3.9),
        box([-1.1, 5.7, 10], [1.1, 6.9, 11.2], brass(20), { res: 2 }),
        ...both((s) => [box([s * 10.2 - 0.5, 4.9, -1.5], [s * 10.2 + 0.5, 7.5, 1.5], brass(21 + s), { res: 2 })]),
        ...ring(-7, -2.4, 8.7, 1.5, linen(1, '#e3c99c', '#a37f52')).map((p) => ({ ...p, res: 2 })),
        ...ring(-9.6, -5.6, 9.7, 1.6, linen(4, '#d4b27e', '#8a6640')).map((p) => ({ ...p, res: 2, rot: [['x', 5, [0, -7, 0]]] })),
        box([-6.5, -8.4, 10.6], [5, -4.4, 12.2], linen(7, '#e9d2a8', '#a98658'), { res: 2, rot: [['z', -9, [0, -6, 0]]] }),
        ...curve([[5, -5, -10.5, 2.6], [6.5, -8, -13, 2.8], [6, -13, -14, 3], [8, -18, -16, 3.1]], (t, f, x, y) => {
          const band = t > 0.72 && t < 0.78 || t > 0.84 && t < 0.88;
          return t > 0.96 && x % 2 ? '#7a5836' : band ? '#8c3b22' : blend(0.5 + Math.sin(x * 0.9 + t * 5) * 0.4, '#9a774b', '#d9ba86');
        }, { flat: 0.16, seed: 9 }),
      ];
    },
    deepsea: () => [
      box([-10, -9, -10], [10, 11, 10], mat('#4b3f9c', { grain: 9, over: (f, x, y, w, h) => {
        const [cx, cy] = centred(x, y, w, h);
        if (f === 'front') {
          const r = Math.hypot(cx, cy - 1);
          if (r < 5.2) return Math.abs(cx) < 0.6 || Math.abs(cy - 1) < 0.6 ? '#c99a2e' : r < 1.6 ? '#bfe9ff' : '#1a3c66';
          if (r < 6.5) return '#e0b53c';
        }
        if ((f === 'east' || f === 'west') && Math.hypot(cx, cy - 1) < 3) return Math.hypot(cx, cy - 1) < 2 ? '#1a3c66' : '#e0b53c';
        return (x + y * 3) % 7 === 0 && (f === 'up' || y < 3) ? '#e0b53c' : null;
      } })),
      box([-10.6, -9, -10.6], [10.6, -6, 10.6], mat('#c99a2e', { grain: 8, over: (f, x) => (x % 4 === 1 ? '#7a5a16' : null) })),
      box([-2, 11, -2], [2, 13, 2], mat('#c99a2e')),
      box([-14, -1, -2], [-10, 4, 2], mat('#ffd23f', { over: (f, x, y, w, h) => (f === 'front' || f === 'west' ? (Math.hypot(...centred(x, y, w, h)) < 1.5 ? '#fffbe0' : null) : '#7a5a16') })),
    ],
    bearcap: () => {
      const fur = (seed) => mat('#8c5a36', { grain: 22, seed, over: (f, x, y) => (noise(x, y, seed) > 0.86 ? '#a8714a' : null) });
      return [
        box([-9, 4, -9], [9, 12, 9], fur(1)),
        ...mirrorX(box([4, 12, -2], [8.5, 16, 1.5], fur(2))),
        ...mirrorX(box([5, 12.5, 1.5], [7.5, 15, 2], mat('#e3a68a', { edge: 0.9 }))),
        box([-3.5, 6, 9], [3.5, 9.5, 12], mat('#d6aa84', { grain: 8, over: (f, x, y, w) => (f === 'front' && y < 2 && Math.abs(x - w / 2 + 0.5) < 1.6 ? '#21140c' : null) })),
        ...mirrorX(box([3.5, 9.5, 9], [5.5, 11, 9.4], mat('#21140c', { edge: 1, over: (f, x, y) => (x === 0 && y === 0 ? '#ffffff' : null) }))),
      ];
    },
    rustplate: () => {
      const metal = (seed) => mat('#9a7464', { grain: 8, seed, over: (f, x, y, w, h) => (f !== 'up' && f !== 'down' && (y === 6 || y === 13) ? '#6e4a3c' : noise(Math.floor(x / 3), Math.floor(y / 3), seed) > 0.82 ? '#a5623f' : f === 'up' && Math.abs(x - w / 2 + 0.5) < 1 ? '#c9a291' : null) });
      return [
        box([-9.5, -9, -9.5], [9.5, 10, 9.5], metal(1)),
        box([-9.8, 1, 9.5], [9.8, 6, 10.3], mat('#8a5c4a', { grain: 14, over: (f, x, y, w, h) => (f === 'front' && (y === 2 || y === 3) && x > 1 && x < w - 2 && x % 4 !== 0 ? '#120c0a' : null) })),
        ...[-6, 0, 6].map((s) => box([s - 0.5, -6, 9.5], [s + 0.5, -5, 10.1], mat('#d9b49c', { edge: 1 }))),
        box([-1, 10, -8], [1, 15, 8], mat('#c4242f', { grain: 18, over: (f, x, y) => (noise(x, y, 4) > 0.8 ? '#e8414b' : null) })),
      ];
    },
    capybara: () => {
      const fur = (seed) => mat('#b98a4e', { grain: 16, seed, over: (f, x, y) => (noise(x, y, seed) > 0.85 ? '#cf9f62' : null) });
      return [
        box([-6.5, 8, -9], [6.5, 15, 5], fur(1)),
        box([-4.5, 10, 4], [4.5, 18, 12], fur(2)),
        box([-3.5, 10.5, 12], [3.5, 14.5, 14], mat('#8a6a3a', { grain: 10, over: (f, x, y, w) => (f === 'front' && y < 2 && (x === 1 || x === w - 2) ? '#1c1208' : null) })),
        ...mirrorX(box([2.5, 18, 5.5], [4.5, 19.5, 7.5], mat('#7a5a2a'))),
        ...mirrorX(box([2.5, 15, 12], [3.5, 16, 12.3], mat('#1c1208', { edge: 1 }))),
        ...[[-5, -7], [3, -7], [-5, 1], [3, 1]].map(([x, z]) => box([x, 8, z], [x + 2, 9, z + 2], mat('#6a4a22'))),
      ];
    },
    chicken: () => {
      const feather = (seed) => mat('#f6f7f9', { grain: 8, seed, over: (f, x, y) => (y % 3 === 2 && noise(x, y, seed) > 0.5 ? '#dfe3ea' : null) });
      return [
        box([-6, 8, -7], [6, 16, 5], feather(1)),
        box([-3.5, 13, 3], [3.5, 22, 8.5], feather(2)),
        box([-2, 16, 8.5], [2, 18, 11.5], mat('#ff9d1f', { grain: 6 })),
        box([-1, 13.5, 8.5], [1, 16, 9.5], mat('#e0261c', { grain: 6 })),
        box([-1, 22, 2.5], [1, 25, 8], mat('#ff3b30', { grain: 8, over: (f, x) => (f === 'east' || f === 'west' ? (x % 3 === 2 ? 'clear' : null) : null) })),
        ...mirrorX(box([3.5, 18.5, 7], [3.9, 19.8, 8], mat('#14100e', { edge: 1 }))),
        ...mirrorX(box([6, 9.5, -5], [7.2, 14.5, 3], feather(3))),
        box([-3, 12, -9.5], [3, 17, -7], feather(4), { rot: [['x', -20, [0, 12, -7]]] }),
      ];
    },
    frogking: () => {
      const skin = (seed) => mat('#4ea32e', { grain: 14, seed, over: (f, x, y) => (noise(x, y, seed) > 0.9 ? '#3d8a22' : null) });
      const eye = mat('#58b534', { grain: 10, over: (f, x, y, w, h) => {
        if (f !== 'front') return null;
        const [cx, cy] = centred(x, y, w, h);
        return Math.hypot(cx, cy) < 1.3 ? '#111111' : Math.hypot(cx, cy) < 2.3 ? '#f4f0d8' : null;
      } });
      return [
        box([-9, 8, -9], [9, 13, 9], skin(1)),
        box([-9.2, 8, 8.8], [9.2, 10, 9.3], mat('#c8d86a', { over: (f, x, y, w) => (f === 'front' && y === 1 && x > 2 && x < w - 3 ? '#1f5212' : null) })),
        ...mirrorX(box([3, 13, 2], [8.5, 18, 8], eye)),
        ...ring(13, 15.5, 2.5, 0.7, gold(2)),
        ...[-2, 2].map((s) => box([s - 0.5, 15.5, 2.6], [s + 0.5, 17, 3.3], gold(4))),
      ];
    },
    sheep: () => {
      const wool = (seed) => mat('#f4f4f1', { grain: 10, seed, over: (f, x, y) => ((x * 2 + y * 3) % 5 === 0 ? '#dcdcd6' : (x + y * 2) % 7 === 0 ? '#ffffff' : null) });
      return [
        box([-10, 6, -10], [10, 14, 10], wool(1)),
        box([-11, 2, -11], [11, 6, 7], wool(2)),
        box([-5, -2, 8.5], [5, 7, 11], mat('#c8a68a', { grain: 8, over: (f, x, y, w, h) => {
          if (f !== 'front') return null;
          const [cx, cy] = centred(x, y, w, h);
          if (Math.abs(Math.abs(cx) - 2.5) < 1 && cy > 0.5 && cy < 2.2) return cx < 0 ? '#15100c' : '#15100c';
          if (Math.abs(cx) < 1.2 && cy < -1.5 && cy > -3) return '#e8a4a4';
          return null;
        } })),
        ...mirrorX(box([10, 3, 1], [14.5, 5, 4], mat('#c8a68a'))),
      ];
    },
    /* Kostenlose Hüte der Mod; die ersten in den Farben von Aetheris: Eisweiß, Schwarz, Polarlicht */
    hat_aetheris: () => { // schwebende Krone aus Eiszacken über einem schwarzen Reif
      const ice = (seed) => mat('#dff3fb', { grain: 5, edge: 1.15, top: 1.2, seed, over: (f, x, y, w, h) => (f !== 'up' && f !== 'down' && y > h * 0.6 ? mix(rgb('#4be0b0'), rgb('#dff3fb'), (h - y) / (h * 0.45)) : null) });
      const parts = [...ring(9, 11, 8.6, 1.3, mat('#14181f', { grain: 5, over: (f, x, y) => (f !== 'up' && f !== 'down' && y === 0 ? '#6dffd0' : null) }))];
      for (let i = 0; i < 12; i++) {
        const tall = i % 3 === 0 ? 8 : i % 3 === 1 ? 4.5 : 5.5;
        parts.push(box([-1.3, 12, 8.6], [1.3, 12 + tall, 10], ice(i), { rot: [['x', 8, [0, 12, 9]], ['y', i * 30, [0, 0, 0]]] }));
        parts.push(box([-0.6, 12 + tall, 8.9], [0.6, 14 + tall, 9.8], ice(i + 20), { rot: [['x', 8, [0, 12, 9]], ['y', i * 30, [0, 0, 0]]] }));
      }
      parts.push(box([-1.6, 8.2, 9.8], [1.6, 11.6, 11], gem('#6dffd0'), { rot: [['z', 45, [0, 10, 0]]] }));
      return parts;
    },
    hat_aurorahalo: () => Array.from({ length: 16 }, (_, i) => {
      const t = i / 16, tone = t < 0.5 ? mix(rgb('#4be0b0'), rgb('#5fb8ff'), t * 2) : mix(rgb('#5fb8ff'), rgb('#4be0b0'), t * 2 - 1);
      return box([-2.2, 14.5, 9.6], [2.2, 15.7, 11], mat(tone, { grain: 3, edge: 1.2, top: 1.25 }), { rot: [['y', i * 22.5, [0, 0, 0]], ['x', -14, [0, 15, 0]]] });
    }),
    hat_beanie: () => {
      const knit = (seed) => mat('#1c2128', { grain: 8, seed, over: (f, x, y) => (f !== 'up' && x % 3 === 0 ? '#12161b' : null) });
      return [
        box([-9, 5, -9], [9, 9, 9], mat('#e8f4fb', { grain: 6, over: (f, x) => (f !== 'up' && f !== 'down' && x % 2 === 0 ? '#c4d8e4' : null) })),
        box([-8.7, 9, -8.7], [8.7, 13, 8.7], knit(1)), box([-7, 13, -7], [7, 15, 7], knit(2)), box([-4.5, 15, -4.5], [4.5, 16, 4.5], knit(3)),
        box([-2.5, 16, -2.5], [2.5, 20.5, 2.5], mat('#6dffd0', { grain: 26 })), box([-1.8, 17, -3], [1.8, 19.5, 3], mat('#8fffdd', { grain: 26 })), box([-3, 17, -1.8], [3, 19.5, 1.8], mat('#8fffdd', { grain: 26 })),
      ];
    },
    hat_visor: () => [ // Datenbrille: gewölbtes Glas mit Lichtlinie
      ...ring(0.5, 4.5, 8.6, 0.9, mat('#14181f', { grain: 5 })),
      box([-8.6, -0.5, 9.4], [8.6, 5.5, 11], mat('#0e1a22', { grain: 3, over: (f, x, y, w, h) => (f !== 'front' ? '#1c2630' : y === 0 || y === h - 1 ? '#dff3fb' : y === 2 ? mix(rgb('#6dffd0'), rgb('#5fb8ff'), x / w) : (x + y * 2) % 9 === 0 ? '#2b5a66' : null) })),
      ...mirrorX(box([9.4, -1, -3], [11.2, 5, 4], mat('#e8f4fb', { grain: 4, over: (f, x, y, w, h) => (f === 'east' && y === Math.floor(h / 2) ? '#6dffd0' : null) }))),
    ],
    hat_frostcrown: () => {
      const ice = (seed) => mat('#a9dcf5', { grain: 10, edge: 1.2, top: 1.2, seed, over: (f, x, y) => (noise(x, y, seed) > 0.85 ? '#ffffff' : null) });
      const parts = [...ring(8, 10.5, 8.6, 1.6, ice(1))];
      for (let i = 0; i < 8; i++) {
        const tall = i % 2 ? 5 : 9, turnY = ['y', i * 45, [0, 0, 0]], lean = ['x', -10, [0, 10, 9]];
        parts.push(box([-1.8, 10.5, 8.4], [1.8, 10.5 + tall * 0.6, 10.4], ice(i + 2), { rot: [lean, turnY] }), box([-1, 10.5 + tall * 0.6, 8.8], [1, 10.5 + tall, 10], ice(i + 12), { rot: [lean, turnY] }));
      }
      return parts;
    },
    hat_horns: () => both((s) => [ // Drachenhörner: Obsidian mit Rillen, Glut zur Spitze, Goldringe
      ...curve([[s * 5, 7, 3, 2.5], [s * 8.6, 11, 2.6, 2.3], [s * 11.8, 14.5, 0.4, 1.95], [s * 13.2, 19, -2.6, 1.5], [s * 11.6, 23.4, -4.2, 0.95], [s * 8.6, 26.6, -3.2, 0.12]], (t, f, x) => {
        const groove = Math.sin(t * 74) > 0.62 && t < 0.8, crack = noise(x, Math.floor(t * 60), 5 + f.length) > 0.93 && t > 0.3;
        return crack ? '#ff8a3c' : shade(blend(t, '#15121a', '#1d1822', '#3a1620', '#b3201f', '#ff9a3d'), (groove ? 0.55 : 1) * (f === 'front' ? 1.2 : 0.95));
      }, { steps: 4, seed: 3 }),
      ...[[7.1, 9.2, 2.9, 2.75], [12.2, 15.6, -0.2, 2.35]].map(([x, y, z, r], i) => curve([[s * x, y, z, r], [s * (x + 0.75), y + 1.1 + i * 0.2, z - 0.1 - i * 0.5, r - 0.05]], (t, f, u) => (t > 0.75 ? '#fff0a8' : t < 0.25 ? '#a8741a' : u % 3 === 1 ? '#ffe07a' : '#e2ae3c'), { steps: 1 })).flat(),
      ...curve([[s * 3.2, 7.4, 6, 1], [s * 3.9, 10, 6.6, 0.75], [s * 4.1, 12.4, 6, 0.1]], (t) => blend(t, '#15121a', '#3a1620', '#ff9a3d'), { seed: 8 }),
    ]),
    hat_antlers: () => { // Waldgeist: verzweigtes Geweih mit Blättern, Blüten und kleinen Lichtern
      const bark = (t, f, x, y) => shade(blend(t, '#6b4a30', '#a07d56', '#dcc7a0', '#fff6de'), noise(x, Math.floor(y / 3), 7 + f.length) > 0.78 ? 0.8 : 1);
      const tine = (s, pts, seed) => curve(pts.map(([x, y, z, r]) => [s * x, y, z, r]), (t, ...a) => bark(0.35 + t * 0.65, ...a), { seed });
      const leaf = (s, x, y, z, a, tone) => curve([[s * x, y, z, 0.25], [s * (x + 1.2 * Math.cos(a)), y + 1.2 * Math.sin(a), z + 0.4, 1], [s * (x + 3 * Math.cos(a)), y + 3 * Math.sin(a), z + 0.2, 0.08]], (t, f, u, v, w) => (Math.abs(u - w / 2 + 0.5) < 0.6 ? '#bff5c0' : tone), { flat: 0.22, steps: 2 });
      const bloom = (s, x, y, z) => [
        ...Array.from({ length: 5 }, (_, i) => box([s * x - 0.6, y + 0.35, z], [s * x + 0.6, y + 1.9, z + 0.5], mat(i % 2 ? '#ffffff' : '#ffe3ef', { grain: 4, edge: 0.95 }), { res: 2, rot: [['z', i * 72, [s * x, y, 0]]] })),
        box([s * x - 0.55, y - 0.55, z + 0.2], [s * x + 0.55, y + 0.55, z + 1], mat('#ffd45a', { edge: 1 }), { res: 2 }),
      ];
      const lantern = (s, x, y, z) => [box([s * x - 0.12, y, z - 0.12], [s * x + 0.12, y + 2.2, z + 0.12], mat('#cbb48a')), box([s * x - 0.7, y - 1.4, z - 0.7], [s * x + 0.7, y, z + 0.7], mat('#d8ffe9', { grain: 3, edge: 0.88, over: (f, u, v) => (f !== 'up' && u + v === 2 ? '#ffffff' : null) }), { res: 2 })];
      return both((s) => [
        ...curve([[s * 4.6, 7.2, 0, 1.7], [s * 7.6, 11, -1.4, 1.4], [s * 11.6, 15.5, -2.2, 1.15], [s * 13, 21, -0.8, 0.85], [s * 11.4, 26.5, 1.6, 0.12]], bark, { seed: 1 }),
        ...tine(s, [[6.2, 9.4, -0.7, 0.95], [6, 12.4, 2.6, 0.75], [6.8, 16, 4.6, 0.1]], 11),
        ...tine(s, [[10.6, 14.4, -2, 0.95], [14.6, 16.4, -1.6, 0.75], [18, 20.6, 0, 0.1]], 21),
        ...tine(s, [[12.8, 19.4, -1.4, 0.8], [15.4, 22.6, -2.6, 0.6], [16, 26.4, -2.2, 0.1]], 31),
        ...tine(s, [[11, 15, -2.2, 0.8], [8.6, 18.6, -3.4, 0.6], [8, 22.4, -3, 0.1]], 41),
        ...leaf(s, 5, 8.6, 1.8, 0.5, '#3f9e58'), ...leaf(s, 4.4, 8.4, 1.8, 2.5, '#2d7d4a'), ...leaf(s, 11.8, 16.4, -1, 2.6, '#57b868'), ...leaf(s, 13, 20.4, 0.2, 0.2, '#3f9e58'), ...leaf(s, 7.4, 10.6, 0.2, 3.4, '#57b868'),
        ...bloom(s, 6.4, 9.2, 2.2), ...(s > 0 ? bloom(s, 12.1, 17.6, -0.6) : bloom(s, 9.6, 13.6, -0.2)),
        ...lantern(s, 15.4, 14.2, -1.4), ...(s < 0 ? lantern(s, 9, 15.6, -3.2) : []),
      ]);
    },
    hat_samurai: () => {
      const lacquer = (seed) => mat('#1a1c22', { grain: 6, seed, over: (f, x, y) => (f !== 'up' && y % 3 === 2 ? '#a02a2a' : null) });
      return [
        box([-9, 7, -9], [9, 13, 9], lacquer(1)), box([-7, 13, -7], [7, 15.5, 7], lacquer(2)), box([-1.5, 15.5, -1.5], [1.5, 17, 1.5], mat('#c9d3dc')),
        ...mirrorX(box([9, -1, -9], [11, 8, 5], lacquer(3), { rot: [['z', 14, [9, 8, 0]]] })), box([-9, -2, -11], [9, 8, -9], lacquer(4), { rot: [['x', 14, [0, 8, -9]]] }),
        box([-10, 7, 8.5], [10, 8.6, 12], mat('#262a32', { grain: 6 })),
        ...mirrorX(box([1.5, 10, 9.2], [4, 17, 10.2], mat('#dfe8ee', { grain: 5, edge: 1.1 }), { rot: [['z', -30, [1.5, 10, 0]]] })),
        ...mirrorX(box([5, 15, 9.2], [6.6, 21, 10.2], mat('#ffffff', { grain: 4, edge: 1.1 }), { rot: [['z', -14, [5, 15, 0]]] })),
        box([-1.8, 9, 9.2], [1.8, 12.6, 10.8], gem('#c43a3a')),
      ];
    },
    hat_tophat: () => {
      const felt = (seed) => mat('#15171c', { grain: 6, seed });
      return [box([-12, 8, -12], [12, 9.3, 12], felt(1)), box([-8, 9.3, -8], [8, 22, 8], felt(2)), box([-8.3, 9.3, -8.3], [8.3, 12.3, 8.3], mat('#e8f4fb', { grain: 5 })),
        box([-8.3, 21.4, -8.3], [8.3, 22.4, 8.3], felt(3)), box([2.5, 9.6, 8.3], [5.5, 13.4, 9.3], gem('#4be0b0'))];
    },
    hat_flowers: () => {
      const parts = [...ring(8, 9.6, 8.8, 1.2, mat('#2f7a5c', { grain: 22 }))];
      for (let i = 0; i < 10; i++) {
        const petal = mat(i % 2 ? '#ffffff' : '#cfeefa', { grain: 6, edge: 0.94 }), r = [['y', i * 36, [0, 0, 0]]];
        parts.push(box([-2.6, 8.4, 9.6], [2.6, 10.2, 11], petal, { rot: r }), box([-0.9, 6.7, 9.6], [0.9, 11.9, 11], petal, { rot: r }), box([-0.8, 8.5, 11], [0.8, 10.1, 11.6], mat('#4be0b0', { edge: 1 }), { rot: r }));
      }
      return parts;
    },
    hat_wolf: () => {
      const fur = (seed) => mat('#8f98a4', { grain: 20, seed, over: (f, x, y) => (noise(x, y, seed) > 0.85 ? '#b4bdc8' : null) }), light = mat('#e6ebf0', { grain: 12 });
      return [box([-9, 6, -9], [9, 12, 9], fur(1)), ...mirrorX(box([3.5, 12, -1], [8, 15.5, 1.5], fur(2))), ...mirrorX(box([4.5, 15.5, -0.8], [7, 18, 1.2], fur(3))), ...mirrorX(box([4.7, 12.3, 1.5], [6.9, 15.4, 1.9], mat('#3a4048'))),
        box([-3, 6, 9], [3, 9.4, 14], light), box([-1.3, 8.4, 14], [1.3, 9.8, 14.8], mat('#14181f', { edge: 1 })), ...mirrorX(box([3, 9.6, 9], [5.4, 10.8, 9.4], mat('#6dffd0', { edge: 1 }))),
        ...mirrorX(box([8, -4, -7], [10, 6, 5], fur(5))), box([-9, -5, -10.5], [9, 6, -8.8], fur(6))];
    },
    hat_planet: () => { // kleine Monde kreisen um einen schmalen Lichtring
      const parts = Array.from({ length: 16 }, (_, i) => box([-2.4, 13, 11.4], [2.4, 13.6, 12.2], mat('#dff3fb', { grain: 3, edge: 1.1 }), { rot: [['y', i * 22.5, [0, 0, 0]], ['z', 16, [0, 13, 0]]] }));
      for (const [a, s, c] of [[20, 2.4, '#5fb8ff'], [140, 1.8, '#4be0b0'], [250, 3, '#20262e']]) parts.push(box([-s, 13.3 - s, 11.8 - s], [s, 13.3 + s, 11.8 + s], mat(c, { grain: 16, top: 1.25 }), { rot: [['y', a, [0, 0, 0]], ['z', 16, [0, 13, 0]]] }));
      return parts;
    },
    hat_kitsune: () => { // Fuchsmaske: gewölbtes Porzellan mit roter Bemalung, Ohren, Kordeln und Glöckchen
      const porcelain = (seed, paint) => mat('#fbf7f0', { grain: 3, edge: 0.93, seed, over: (f, x, y, w, h) => (f === 'front' && paint ? paint(...centred(x, y, w, h).map((v) => v / 2)) : null) });
      const red = '#d8283a';
      const face = (x, y) => { // Augen schräg, rote Striche, Stirnzeichen
        const ax = Math.abs(x), slant = y - 1.2 - (ax - 3.6) * 0.45;
        if (ax > 1.6 && ax < 6 && Math.abs(slant) < 0.55) return '#1a1418';
        if (ax > 1.4 && ax < 7 && slant >= 0.55 && slant < 1.15) return red;
        if (ax > 4.6 && ax < 7.4 && Math.abs(y + 2 + (ax - 6) * 0.4) < 0.4) return red;
        if (ax > 4.6 && ax < 7 && Math.abs(y + 3.6 + (ax - 6) * 0.4) < 0.35) return red;
        return Math.hypot(x * 1.3, y - 5.2) < 1.2 && Math.hypot(x * 1.3, y - 5.9) > 0.8 ? red : ax < 0.35 && y > 6.4 ? '#e8b84a' : null;
      };
      return [
        box([-8, -4, 8.4], [8, 8, 10], porcelain(1, face), { res: 2 }), box([-6.4, 8, 8.4], [6.4, 9.6, 9.8], porcelain(2), { res: 2 }), box([-6, -6.4, 8.4], [6, -4, 9.8], porcelain(3), { res: 2 }),
        box([-2.6, -4.6, 10], [2.6, -0.2, 12.4], porcelain(4), { res: 2 }), box([-1.8, -4.2, 12.4], [1.8, -1, 14.2], porcelain(5), { res: 2 }), box([-0.8, -1.8, 14.2], [0.8, -0.8, 14.8], mat('#1a1418', { edge: 1 }), { res: 2 }),
        box([-2, -4.5, 12.2], [2, -4.1, 14], mat(red), { res: 2 }),
        ...both((s) => [
          ...curve([[s * 5.2, 7.6, 9, 2.6], [s * 6.2, 11.4, 8.9, 2], [s * 7.4, 15.4, 8.4, 0.1]], (t, f, x, y, w) => (f === 'front' && Math.abs(x - w / 2 + 0.5) < w * 0.26 && t < 0.8 ? red : '#fbf7f0'), { flat: 0.42, grain: 3 }),
          box([s * 8.5 - 0.4, 1.4, -8.6], [s * 8.5 + 0.4, 2.6, 9], mat('#b81e30', { grain: 18 })),
          ...curve([[s * 9, 1.6, 7.6, 0.4], [s * 9.8, -2.4, 8, 0.36], [s * 9.4, -6.4, 7.6, 0.36]], (t) => (Math.floor(t * 14) % 2 ? '#e84a5a' : '#b81e30'), { steps: 2 }),
          box([s * 9.4 - 0.9, -8.2, 6.7], [s * 9.4 + 0.9, -6.4, 8.5], gold(6), { res: 2 }), box([s * 9.4 - 0.5, -10.4, 7.2], [s * 9.4 + 0.5, -8.2, 8], mat('#e84a5a', { grain: 26 }), { res: 2 }),
        ]),
        box([-8.6, 1.4, -9.3], [8.6, 2.6, -8.5], mat('#b81e30', { grain: 18 })),
      ];
    },
    hat_oni: () => { // Oni-Halbmaske: roter Lack, Goldzähne, Hörner aus der Stirn
      const lack = (seed) => mat('#a3121f', { grain: 5, edge: 0.7, top: 1.35, seed, over: (f, x, y, w, h) => (f === 'front' && noise(x, y, seed) > 0.96 ? '#d8404a' : null) });
      const tooth = (x, y, up, tall = 2.6) => curve([[x, y, 11.6, 0.7], [x * 1.04, y + up * tall * 0.6, 12, 0.5], [x * 1.08, y + up * tall, 11.8, 0.08]], (t) => blend(t, '#c98f24', '#ffe08a', '#fffbe6'), { steps: 2 });
      return [
        box([-8.6, -8.4, 8.3], [8.6, -1, 10], lack(1), { res: 2 }), box([-6.4, -7.6, 10], [6.4, -5.8, 11.4], lack(2), { res: 2 }), box([-6.4, -3, 10], [6.4, -1.2, 11.6], lack(3), { res: 2 }),
        box([-5.8, -5.8, 10], [5.8, -3, 10.4], mat('#12060a', { edge: 1 })), box([-1.8, -1.4, 10], [1.8, 1.2, 12.6], lack(4), { res: 2 }), ...mirrorX(box([0.5, -1.1, 12.6], [1.3, -0.4, 12.8], mat('#12060a', { edge: 1 }))),
        ...[-4.6, -2.6, -0.9, 0.9, 2.6, 4.6].flatMap((x) => [...tooth(x, -3, -1, Math.abs(x) > 4 ? 3.4 : 1.5), ...(Math.abs(x) > 2 && Math.abs(x) < 4 ? tooth(x, -5.8, 1, 3) : [])]),
        ...both((s) => [
          box([s * 9.2 - 0.7, -7.4, -4], [s * 9.2 + 0.7, -1.6, 9], lack(7), { res: 2 }), box([s * 9.6 - 0.7, -5.4, -1.4], [s * 9.6 + 0.7, -3.4, 0.6], gold(8), { res: 2 }),
          ...curve([[s * 2.6, -1.8, 10.6, 0.5], [s * 5.2, -0.6, 11, 0.45], [s * 7.8, -1.6, 10.4, 0.2]], (t) => blend(t, '#ffe08a', '#c98f24'), { steps: 2 }),
          ...curve([[s * 4.6, 6.4, 8, 2], [s * 5.8, 10.6, 10.6, 1.6], [s * 6.4, 15, 11.2, 1], [s * 5.4, 19.4, 9.4, 0.08]], (t, f) => shade(blend(t, '#2a0a0e', '#7a1420', '#e8b04a', '#fff3c0'), Math.sin(t * 60) > 0.6 && t < 0.7 ? 0.6 : f === 'front' ? 1.15 : 1), { steps: 4 }),
        ]),
        ...ring(6, 8, 8.5, 1, mat('#1c1418', { grain: 9, over: (f, x, y, w) => (f !== 'up' && f !== 'down' && y === 0 ? '#c98f24' : null) })),
        box([-1.6, 5.4, 9.3], [1.6, 8.6, 10.4], gem('#ff4a3c'), { res: 2, rot: [['z', 45, [0, 7, 0]]] }),
      ];
    },
    hat_nekohelm: () => { // Motorradhelm mit Katzenohren und leuchtendem Visier
      const shell = (seed, paint) => mat('#14161e', { grain: 3, edge: 0.75, top: 1.6, seed, over: paint || null });
      const neon = (x, w) => mix(rgb('#ff4fc4'), rgb('#35e6ff'), x / Math.max(1, w - 1));
      const glass = mat('#0b1020', { grain: 2, edge: 1, over: (f, x, y, w, h) => {
        if (f !== 'front') return '#0b1020';
        const [cx, cy] = centred(x, y, w, h).map((v) => v / 2), eye = Math.abs(Math.abs(cx) - 3.8);
        if (y === 0 || y === h - 1) return neon(x, w);
        if (eye < 1.9 && Math.abs(cy - 0.9 + eye * 0.62) < 0.55) return '#9ffcff'; // Augen ^ ^
        return (x + y) % 11 < 2 ? '#1c2748' : null;
      } });
      return [
        box([-9, 5.4, -9], [9, 9.4, 9.4], shell(1), { res: 1 }), box([-7.6, 9.4, -7.6], [7.6, 10.8, 7.8], shell(2)), box([-9.6, -7, -9.6], [9.6, 5.4, -8.4], shell(3)),
        ...mirrorX(box([8.4, -7, -8.4], [9.8, 5.4, 8.6], shell(4, (f, x, y, w, h) => (f === 'east' && Math.abs(y - h * 0.55) < 1 ? neon(x, w) : null)))),
        box([-9, -8.4, 6], [9, -4.4, 10.6], shell(5, (f, x, y, w) => (f === 'front' && y === 1 && x % 3 ? neon(x, w) : null))), box([-8.6, -4.4, 8.6], [8.6, 5.4, 10.4], glass, { res: 2 }),
        box([-0.7, 10.6, -7], [0.7, 11.4, 7.4], mat('#ff4fc4', { edge: 1, over: (f, x, y, w, h) => (f === 'up' ? mix(rgb('#ff4fc4'), rgb('#35e6ff'), y / h) : null) })),
        ...both((s) => [
          ...curve([[s * 5.4, 8.6, 0.6, 3.4], [s * 6.2, 12.4, 0.6, 2.5], [s * 7.4, 16.8, 0.2, 0.12]], (t, f, x, y, w) => {
            const rim = Math.abs(Math.abs(x - w / 2 + 0.5) - w * 0.32) < 0.8;
            return f === 'front' && t < 0.86 ? (rim ? blend(t, '#ff4fc4', '#35e6ff') : Math.abs(x - w / 2 + 0.5) < w * 0.3 ? '#2a1436' : '#14161e') : '#1a1d28';
          }, { flat: 0.4, grain: 3 }),
          box([s * 10.2 - 0.6, -2.6, -2.6], [s * 10.2 + 0.6, 2.6, 2.6], mat('#262a38', { over: (f, x, y, w, h) => { const d = Math.hypot(...centred(x, y, w, h)) / 2; return f === (s > 0 ? 'east' : 'west') ? (d > 1.5 && d < 2.2 ? '#35e6ff' : d < 0.7 ? '#ff4fc4' : null) : null; } }), { res: 2 }),
        ]),
      ];
    },
    hat_valkyrie: () => { // Walkürenreif: goldener Reif mit Edelstein und Schwingen an den Schläfen
      const feather = (s, i, row) => {
        const a = 0.35 + i * 0.27 + row * 0.12, long = (row ? 6.4 : 10.4) - i * (row ? 0.6 : 0.9), x = s * (9.4 + row * 0.5), y = 5.4 - i * 0.9, z = 2.6 - i * 0.7;
        return curve([[x, y, z, 0.5], [x + s * 1.8, y + Math.cos(a) * long * 0.5, z - Math.sin(a) * long * 0.5, 1.25], [x + s * 2.4, y + Math.cos(a) * long, z - Math.sin(a) * long, 0.12]],
          (t, f, u, v, w) => (Math.abs(u - w / 2 + 0.5) < 0.6 ? '#ffe9a8' : row ? blend(t, '#ffffff', '#fff6dc', '#ffd66a') : blend(t, '#ffffff', '#eaf4ff', '#a9cdf5')), { flat: 0.22, ref: [1, 0, 0], steps: 3, grain: 4 });
      };
      return [
        ...ring(5, 7.4, 8.5, 0.9, gold(1)), ...ring(7.4, 7.9, 8.6, 1.1, mat('#fff1a0', { edge: 1 })), ...ring(4.5, 5, 8.6, 1.1, mat('#b8860b', { edge: 1 })),
        ...curve([[-4.4, 6.6, 9.8, 0.6], [-2.4, 9, 10, 0.7], [0, 12.4, 9.8, 0.1]], (t) => blend(t, '#c98f24', '#ffe27a', '#fffbe6'), { flat: 0.6 }), ...curve([[4.4, 6.6, 9.8, 0.6], [2.4, 9, 10, 0.7], [0, 12.4, 9.8, 0.1]], (t) => blend(t, '#c98f24', '#ffe27a', '#fffbe6'), { flat: 0.6 }),
        box([-1.7, 5, 9.4], [1.7, 8.4, 10.9], gem('#4fc4ff'), { res: 2, rot: [['z', 45, [0, 6.7, 0]]] }),
        ...both((s) => [...Array.from({ length: 6 }, (_, i) => feather(s, i, 0)).flat(), ...Array.from({ length: 5 }, (_, i) => feather(s, i, 1)).flat(),
          box([s * 9.9 - 0.8, 3, 0.8], [s * 9.9 + 0.8, 7, 4.8], gold(3), { res: 2 }), box([s * 10.8 - 0.4, 4, 1.8], [s * 10.8 + 0.4, 6, 3.8], gem('#4fc4ff'), { res: 2 })]),
      ];
    },
  };

  /* ---------- Rucksäcke ---------- */
  // motif(cx, cy): Farbe auf der Außenseite (hinten); cx/cy in Texeln, Mitte = 0, y nach oben
  function pack(body, trim, motif, { pocket = null } = {}) { // pocket: Farbe der Seitentaschen
    const fabric = (seed) => mat(body, { grain: 9, seed, over: (f, x, y, w, h) => {
      if (f === 'back' && motif) {
        const c = motif(...centred(x, y, w, h));
        if (c) return c;
      }
      // Naht einen Texel innen, gestrichelt
      const stitch = (x === 1 || y === 1 || x === w - 2 || y === h - 2) && (x + y) % 2 === 0 && x > 0 && y > 0 && x < w - 1 && y < h - 1;
      return stitch ? mix(typeof body === 'string' ? rgb(body) : body, [255, 255, 255], 0.28) : null;
    } });
    const band = mat(trim, { grain: 6 });
    const side = pocket ? mat(pocket, { grain: 9 }) : fabric(2);
    return [
      box([-8, -10, -8], [8, 8.5, 0], fabric(1)),
      box([-8.3, 8.5, -8.3], [8.3, 10.3, 0.3], band), // Deckel
      box([-7, -9.5, -8.6], [7, -8.8, -8], band), // Reißverschluss unten
      ...[-5, 4].map((x) => box([x, -10.8, -8.9], [x + 1, -9.2, -8.4], mat('#d0d4dc', { edge: 1 }))),
      box([-3, 10.3, -5], [3, 11.8, -3], band), // Griff
      ...mirrorX(box([8, -9, -6.5], [10, -2, -1.5], side)), // Seitentaschen
      ...mirrorX(box([8, -2.5, -6.7], [10.2, -1.6, -1.3], band)),
    ];
  }
  const ramp = (x, y) => Math.abs(x) + Math.abs(y);
  const PACKS = {
    pack_silver: () => pack('#16161c', '#e6e8ee', (x, y) => (ramp(x, y - 4) < 4.5 && ramp(x, y - 4) > 2.5 ? '#eef0f6' : ramp(x, y - 4) < 1.2 ? '#8fb8ff' : ramp(x + 4, y + 5) < 2.4 || ramp(x - 4, y + 5) < 2.4 ? '#8fb8ff' : null)),
    pack_moon: () => pack('#17183a', '#8f96c9', (x, y) => (Math.hypot(x, y - 3) < 5 && Math.hypot(x - 2.4, y - 4.4) > 4.2 ? '#fff4c2' : ramp(x + 4, y + 5) < 1.5 || ramp(x - 4, y + 4) < 1.5 ? '#ffffff' : null)),
    pack_bolt: () => pack('#1d3383', '#0f1a45', (x, y) => { const e = y > 3 ? x - (y - 3) * 0.5 : x + (3 - y) * 0.55 - 2; return Math.abs(e) < 2 && y < 8 && y > -6 ? '#ffd23f' : null; }),
    pack_signal: () => pack('#d9262c', '#8f1318', (x, y) => { const d = x + y; return (d > -1 && d < 3) || (d > 5 && d < 7) ? '#ffffff' : null; }),
    pack_flame: () => pack('#17120f', '#ff7a1f', (x, y) => { const wd = y < 0 ? Math.sqrt(Math.max(0, 28 - y * y)) : (9 - y) * 0.6; const lean = y > 2 ? (y - 2) * 0.35 : 0; return y > -6 && y < 9 && Math.abs(x - lean) < wd ? (Math.abs(x) < wd * 0.45 && y < 1 ? '#ffe14d' : '#ff7a1f') : null; }),
    pack_jungle: () => pack('#3d6a2c', '#1f3a18', (x, y) => (y > -1 && y < 8 && Math.abs(x) < (8 - y) * 0.85 ? (y > 4 ? '#ffffff' : '#c9b27a') : (Math.sin(x * 0.9) + Math.cos(y * 1.1 + x * 0.4)) > 1.1 ? '#2a4d1f' : (Math.sin(x * 0.5 + 2) + Math.cos(y * 0.7)) > 1.2 ? '#8aa04a' : null), { pocket: '#2a4d1f' }),
    pack_zigzag: () => pack('#f0f0f0', '#bfc3cc', (x, y) => ((((Math.floor(y) + Math.abs(((Math.floor(x) % 8) + 8) % 8 - 4)) % 6) + 6) % 6 < 3 ? '#121212' : null)),
    pack_star: () => pack('#101a3a', '#ffd23f', (x, y) => { const a = Math.atan2(y - 1, x), r = Math.hypot(x, y - 1); return r < 2.4 + 3 * Math.pow(Math.abs(Math.cos(a * 2.5)), 6) ? '#ffd23f' : noise(Math.round(x * 3), Math.round(y * 3), 9) > 0.97 ? '#ffffff' : null; }),
    pack_heart: () => { // Herzstück: gerundetes Leder, Klappe mit gewölbtem Glasherz in Goldfassung, Schnallen, Anhänger
      const leather = (seed, tone = '#4a1230') => mat(tone, { grain: 10, edge: 0.82, top: 1.35, seed, over: (f, x, y, w, h) => {
        const inset = Math.min(x, y, w - 1 - x, h - 1 - y);
        return inset === 2 && (x + y) % 3 !== 0 && w > 10 && h > 8 ? '#e58aa8' : null; // Ziernaht
      } });
      const gold2 = (seed) => mat('#e9b64c', { grain: 9, seed, top: 1.3, over: (f, x, y) => (x + y === 1 ? '#fff3c0' : null) });
      const heart = (cx, cy, size, z0, z1, paint, rows) => { // Herz aus dünnen Reihen, damit der Rand rund wirkt
        const parts = [], step = (2.3 * size) / rows, inside = (u, v) => u * u + (v - Math.sqrt(Math.abs(u)) * 0.8) ** 2 < 1;
        for (let i = 0; i < rows; i++) {
          const v = -1 + ((i + 0.5) * 2.3) / rows;
          let from = null;
          for (let k = -60; k <= 60; k++) {
            const hit = k < 60 && inside(k / 55, v);
            if (hit && from === null) from = k;
            if (!hit && from !== null) { parts.push(box([cx + (from / 55) * size, cy + v * size - step / 2, z0], [cx + (k / 55) * size, cy + v * size + step / 2, z1], paint(v), { res: 2 })); from = null; }
          }
        }
        return parts;
      };
      const glass = (k) => (v) => mat(shade(blend((v + 1) / 2.3, '#b0104a', '#ff2f6e', '#ff86a8'), k), { grain: 3, edge: 1, fade: 0, top: 1.1 });
      return [
        box([-7, -10, -6.8], [7, 8.6, 0], leather(1), { res: 2 }), box([-8, -9, -6], [8, 7.6, -0.3], leather(2, '#3b0e27'), { res: 2 }), box([-6.4, 8.6, -6], [6.4, 9.6, -0.6], leather(3), { res: 2 }),
        box([-6, -9, -8.8], [6, -2.6, -6.8], leather(4, '#5a1739'), { res: 2 }), box([-5.2, -9.5, -8.2], [5.2, -9, -6.8], leather(5)), // Vordertasche
        box([-5.6, -3.2, -9.1], [5.6, -2.5, -8.6], gold2(6), { res: 2 }), box([4, -4.8, -9.3], [4.7, -3, -8.9], gold2(7), { res: 2 }),
        box([-7.4, -1.6, -8], [7.4, 9.2, -6.8], leather(8, '#64193f'), { res: 2 }), box([-7.4, 8.8, -7.6], [7.4, 9.9, 0.2], leather(9, '#64193f'), { res: 2 }), box([-6.4, -2.4, -7.8], [6.4, -1.6, -6.8], leather(10, '#64193f'), { res: 2 }), // Klappe
        ...heart(0, 3.2, 4.7, -8.7, -7.9, () => gold2(11), 16),
        ...heart(0, 3.2, 4.05, -9.5, -8.6, glass(0.86), 15), ...heart(0, 3.25, 3.3, -10.1, -9.4, glass(1), 13), ...heart(0, 3.3, 2.3, -10.5, -10, glass(1.12), 10),
        box([1, 5, -10.75], [2, 5.9, -10.4], mat('#ffffff', { edge: 1 })), box([0.4, 4.3, -10.7], [0.9, 4.8, -10.4], mat('#ffe6ee', { edge: 1 })),
        ...both((s) => [box([s * 9 - 1.3, -8.6, -5.6], [s * 9 + 1.3, -2, -1.2], leather(12 + s, '#5a1739'), { res: 2 }), box([s * 9 - 1.5, -2.4, -5.8], [s * 9 + 1.5, -1.6, -1], gold2(14), { res: 2 })]),
        ...curve([[-2.6, 9.4, -3, 0.6], [-1.9, 11.7, -3, 0.6], [1.9, 11.7, -3, 0.6], [2.6, 9.4, -3, 0.6]], (t) => (Math.abs(t - 0.5) > 0.42 ? '#e9b64c' : '#3b0e27'), { steps: 3 }), // Griff
        ...curve([[-6.6, -1.8, -8, 0.16], [-7, -3.4, -8.8, 0.16], [-6.9, -5, -9.1, 0.16]], () => '#f4d27a', { steps: 1 }), ...heart(-6.9, -6.1, 1.15, -9.6, -8.8, () => mat('#ffd9e4', { edge: 0.95, top: 1.2 }), 7), // Anhänger
      ];
    },
    // Stern im Stern (Aetheris-Logo) in mattem Lila
    pack_aetheris: () => pack('#1a1430', '#a58de0', (x, y) => {
      const a = Math.atan2(y - 1, x) + Math.PI / 2, r = Math.hypot(x, y - 1), k = Math.pow(Math.abs(Math.cos(a * 2.5)), 6);
      return r < 1.4 + 2.2 * k ? '#a58de0' : r < 2.6 + 3.4 * k ? '#1a1430' : r < 3.2 + 4.2 * k ? '#e8e0ff' : null;
    }),
    pack_galaxy: () => pack('#0a0d24', '#6a5cff', (x, y) => {
      const a = Math.atan2(y - 1, x), r = Math.hypot(x, y - 1), arm = Math.sin(2 * a - r * 0.9);
      return r < 1.3 ? '#ffffff' : r < 7 && arm > 0.75 ? '#c9bfff' : r < 7.5 && arm > 0.45 ? '#6a5cff' : noise(Math.round(x * 3), Math.round(y * 3), 4) > 0.95 ? '#ffffff' : null;
    }),
    pack_crystal: () => pack('#d8f4ff', '#38a6ff', (x, y) => (ramp(x, y - 1) < 2.2 ? '#ffffff' : ramp(x, y - 1) < 5 ? '#5fd6ff' : ramp(x - 5, y + 5) < 1.6 || ramp(x + 5, y + 5) < 1.6 ? '#9fe6ff' : null)),
    pack_ember: () => pack('#1a0d08', '#ff5a1f', (x, y) => { const c = Math.abs(Math.sin(x * 1.3 + y * 0.7) + Math.cos(y * 1.7 - x * 0.4)); return c < 0.12 ? '#ffe14d' : c < 0.32 ? '#ff7a1f' : null; }),
    pack_neon: () => pack('#0d1117', '#4fe3ff', (x, y) => ((Math.round(x) + 40) % 4 === 0 || (Math.round(y) + 40) % 4 === 0 ? '#4fe3ff' : null)),
    pack_sakura: () => pack('#fff1f6', '#ff8fbe', (x, y) => {
      for (const [cx, cy, s] of [[-3, -2, 1], [3, 4, 0.8]]) {
        const a = Math.atan2(y - cy, x - cx), r = Math.hypot(x - cx, y - cy) / s;
        if (r < 0.9) return '#ffffff';
        if (r < 1.8 + 1.6 * Math.abs(Math.cos(a * 2.5))) return '#ff8fbe';
      }
      return null;
    }),
    pack_crown: () => pack('#2a1d3f', '#ffd23f', (x, y) => {
      if (y > 1 && y < 5 && Math.abs(x) < 5) return y === 4 || y === 3.5 ? '#c99a1a' : '#ffd23f';
      if (y <= 1 && y > -4 && Math.abs(x) < 5) { const peak = [-4, 0, 4].some((c) => Math.abs(x - c) < 1.6 - (1 - y) * 0.3); return peak ? '#ffd23f' : null; }
      return Math.hypot(x, y + 5) < 0.9 ? '#7fd8ff' : null;
    }),
    pack_snow: () => pack('#173a5e', '#cfeaff', (x, y) => {
      const a = Math.atan2(y - 1, x), r = Math.hypot(x, y - 1), arm = Math.abs(Math.sin(a * 3));
      return r < 6 && arm < 0.16 ? '#ffffff' : r < 6 && r > 2.5 && Math.abs(Math.sin(a * 3 + 0.5)) < 0.1 ? '#cfeaff' : r < 1.2 ? '#ffffff' : null;
    }),
    pack_wave: () => pack('#0e2a4a', '#4fd8ff', (x, y) => {
      const w = Math.sin(x * 0.8) * 1.4;
      return Math.abs(y - 3 - w) < 0.8 ? '#4fd8ff' : Math.abs(y + 1 - w) < 0.7 ? '#9fe9ff' : Math.abs(y + 5 - w) < 0.6 ? '#ffffff' : null;
    }),
    pack_comet: () => pack('#0b0b18', '#ff9a4a', (x, y) => {
      const d = (x - y) / Math.SQRT2, e = (x + y) / Math.SQRT2;
      if (Math.hypot(x - 3, y + 3) < 2) return '#fff2c0';
      return d > -9 && d < 5 && Math.abs(e) < 1.4 * (1 - (5 - d) / 14) + 0.2 ? '#ff9a4a' : noise(Math.round(x * 3), Math.round(y * 3), 7) > 0.96 ? '#ffffff' : null;
    }),
    pack_babydragon: () => { // kleiner Drache klammert sich an den Rücken und schaut über die Schulter
      const skin = (seed) => mat('#2fae8f', { grain: 9, edge: 0.84, top: 1.2, seed, over: (f, x, y) => (f !== 'front' && (x + (y % 2) * 2) % 4 === 0 && y % 2 === 0 ? '#238a74' : null) });
      const belly = mat('#f4e6b8', { grain: 5, over: (f, x, y) => (y % 3 === 2 ? '#d8c288' : null) }), green = (t) => blend(t, '#2fae8f', '#238a74', '#1a6658');
      const eye = mat('#ffffff', { edge: 1, grain: 0, over: (f, x, y, w, h) => { const [a, b] = centred(x, y, w, h); return a > -1.6 && a < 0.8 && b > 0.4 && b < 1.8 ? '#ffffff' : Math.hypot(a, b) < 2.4 ? '#141a22' : '#ffd84a'; } });
      return [
        box([-5, -7, -7.6], [5, 5, -1], skin(1), { res: 2 }), box([-4, -8, -6.6], [4, -7, -1.6], skin(2)), box([-4, 5, -6.6], [4, 6, -1.6], skin(3)), box([-3.4, -6, -8.1], [3.4, 4, -7.6], belly, { res: 2 }),
        box([-5.4, 6, -9.4], [5.4, 14, -1], skin(4), { res: 2 }), box([-4.4, 14, -8.4], [4.4, 15, -2], skin(5)), box([-3.6, 6.4, -12], [3.6, 10, -9.4], skin(6), { res: 2 }), box([-3, 5.8, -11.4], [3, 6.4, -6], belly, { res: 2 }),
        ...both((s) => [
          box([s * 1.7 - 0.4, 9, -12.2], [s * 1.7 + 0.4, 9.6, -12], mat('#124a40', { edge: 1 })), box([s * 3.6 - 1.4, 9.8, -9.8], [s * 3.6 + 1.4, 12.8, -9.4], eye, { res: 2 }),
          ...curve([[s * 3.4, 14, -4.6, 1.2], [s * 4.8, 17, -3.8, 0.9], [s * 5, 20, -5, 0.08]], (t) => blend(t, '#b88a3a', '#ffe6a0', '#ffffff')), // Hörner
          ...curve([[s * 5, 10, -4.6, 1.3], [s * 8, 11.6, -4.2, 1.1], [s * 10.4, 11, -4.6, 0.1]], (t) => blend(t, '#2fae8f', '#ffb37a'), { flat: 0.4 }), // Ohren
          ...curve([[s * 4.6, 2.4, -3, 1.3], [s * 7.4, 1.4, -1.4, 1.2], [s * 7.6, 0.4, 1, 1.1]], green, {}), ...curve([[s * 4.2, -5.4, -3, 1.7], [s * 6.8, -6.4, -2, 1.5], [s * 7, -7.4, 0.6, 1.2]], green, {}), // Arme, Beine
          ...[0, 1, 2].flatMap((i) => curve([[s * 4.4, 3, -6.6, 0.45], [s * (9.4 + i * 1.2), 8.6 - i * 3.4, -9.6, 0.4], [s * (14.6 - i * 1.8), 8.4 - i * 5, -9.4, 0.1]], (t) => blend(t, '#238a74', '#1a6658'), { steps: 3 })), // Flügelknochen
          ...[0, 1].flatMap((i) => curve([[s * 5, 2.6 - i * 0.8, -7, 0.5], [s * 9, 6 - i * 3.6, -9.2, 2], [s * (12.6 - i * 1.6), 5 - i * 5, -9.2, 1.7], [s * (13.4 - i * 2), 3.4 - i * 4.6, -9.2, 0.2]], (t) => blend(t, '#ff9a5a', '#ffb37a', '#ffd6a0'), { flat: 0.1 })), // Flughaut
        ]),
        ...curve([[0, -6.6, -5, 2], [2.6, -10.4, -6.6, 1.5], [6.4, -11.4, -6.4, 1], [9.4, -8.6, -6, 0.6], [9.6, -5.8, -6, 0.3]], green, {}), ...curve([[9.6, -6.4, -6, 0.3], [9.8, -4.4, -6, 1.6], [10.4, -2, -6, 0.08]], (t) => blend(t, '#ff9a5a', '#ffd6a0'), { flat: 0.3 }), // Schwanz
      ];
    },
    pack_jet: () => { // Düsenrucksack: zwei Tanks, Leitungen, Anzeige und Flammen
      const shell = (seed) => mat('#e4e9f0', { grain: 4, edge: 0.82, top: 1.1, seed, over: (f, x, y, w, h) => (y > h * 0.62 && y < h * 0.74 ? '#ff5a2a' : y === Math.floor(h * 0.3) ? '#8f9aa8' : (x === 1 || x === w - 2) && y % 6 === 1 ? '#8f9aa8' : null) });
      const steel = (seed) => mat('#3a424e', { grain: 8, seed });
      const fire = (t) => blend(t, '#eaffff', '#7fe4ff', '#3a8cff', '#7a4aff');
      const screen = mat('#0a141c', { edge: 1, over: (f, x, y, w, h) => (f !== 'back' ? '#262d38' : y === h - 2 ? '#1c3a44' : y > h - 2 - (2 + ((x * 7) % 5)) && x % 2 ? '#4dffc8' : null) });
      return [
        box([-3, -6, -5.6], [3, 8, 0], steel(1), { res: 2 }), box([-2.4, 1.6, -6.2], [2.4, 6, -5.6], screen, { res: 2 }), box([-1.2, -2.4, -6.4], [1.2, 0, -5.6], gem('#ff5a2a'), { res: 2 }), box([-6, 4.4, -1.6], [6, 6.2, 0], steel(2)), box([-6, -4.6, -1.6], [6, -2.8, 0], steel(3)),
        ...both((s) => [
          box([s * 5.8 - 2.8, -6, -7], [s * 5.8 + 2.8, 7, -1.4], shell(4), { res: 2 }), box([s * 5.8 - 2, -5.6, -7.6], [s * 5.8 + 2, 6.6, -0.8], shell(5), { res: 2 }), box([s * 5.8 - 2, 7, -6.2], [s * 5.8 + 2, 8.6, -2.2], mat('#ff5a2a', { grain: 5 }), { res: 2 }), box([s * 5.8 - 1, 8.6, -5.2], [s * 5.8 + 1, 9.8, -3.2], steel(6), { res: 2 }),
          box([s * 5.8 - 1.7, -7.4, -5.9], [s * 5.8 + 1.7, -6, -2.5], steel(7), { res: 2 }), box([s * 5.8 - 2.4, -9.4, -6.6], [s * 5.8 + 2.4, -7.4, -1.8], mat('#59636f', { grain: 8, over: (f, x, y, w, h) => (y === h - 1 && f !== 'down' ? '#ffb27a' : f === 'down' ? '#7fe4ff' : null) }), { res: 2 }),
          ...curve([[s * 5.8, -9.2, -4.2, 1.7], [s * 5.8, -13, -4.4, 1.5], [s * 5.8, -18, -4.8, 0.08]], fire, { grain: 2 }), ...curve([[s * 5.8, -9.2, -4.2, 0.9], [s * 5.8, -11.4, -4.3, 0.8], [s * 5.8, -14.4, -4.6, 0.06]], () => '#ffffff', { grain: 0 }),
          ...curve([[s * 2.4, 6.6, -4.4, 0.5], [s * 3.4, 9.6, -5, 0.5], [s * 5.8, 9.4, -4.2, 0.5]], (t) => (Math.floor(t * 12) % 2 ? '#ff8a4a' : '#c43a14'), { steps: 4 }),
          box([s * 9.4 - 0.4, -4, -6.6], [s * 9.4 + 0.4, 3.4, -3], mat('#ff5a2a', { grain: 5, over: (f, x, y) => (y === 0 ? '#ffffff' : null) }), { res: 2, rot: [['z', s * -10, [s * 9, 0, 0]]] }),
        ]),
      ];
    },
    pack_katanas: () => { // zwei gekreuzte Katanas in Lackscheiden mit Seidenkordel
      const blade = (s, z, tone, cord) => {
        const at = (k, r) => [s * (-11 + 22 * k), -11 + 25 * k, z - Math.sin(k * Math.PI) * 0.9, r];
        return [
          ...curve([at(0, 0.9), at(0.2, 1.15), at(0.4, 1.2), at(0.66, 1.2)], (t, f, x) => (t < 0.05 || t > 0.96 ? '#e2ae3c' : Math.abs(t - 0.62) < 0.07 ? (x % 2 ? cord : '#ffffff') : x === 1 ? mix(rgb(tone), [255, 255, 255], 0.35) : tone), { grain: 3, flat: 0.7 }),
          ...curve([at(0.655, 2.3), at(0.685, 2.3)], (t, f, x, y, w) => (x === 0 || x === w - 1 ? '#fff0a8' : '#c98f24'), { steps: 1, flat: 0.9 }),
          ...curve([at(0.685, 0.85), at(0.82, 0.9), at(0.97, 0.8)], (t, f, x, y) => ((x + Math.floor(t * 26)) % 4 < 2 ? cord : '#15131a'), { grain: 5 }), ...curve([at(0.965, 1), at(1, 0.9)], () => '#e2ae3c', { steps: 1 }),
          ...curve([at(0.6, 0.4).map((v, i) => (i === 2 ? v - 1 : v)), [s * 4.6, -2, z - 2, 0.35], [s * 5.4, -6.4, z - 1.8, 0.35]], (t) => (Math.floor(t * 12) % 2 ? cord : '#ffffff'), { steps: 3 }), box([s * 5.4 - 0.7, -9.4, z - 2.4], [s * 5.4 + 0.7, -6.4, z - 1.2], mat(cord, { grain: 28 }), { res: 2 }),
        ];
      };
      return [...blade(1, -2.2, '#16161e', '#d8283a'), ...blade(-1, -4.8, '#5a0f1c', '#e8b84a'), box([-2.2, -1.4, -6.6], [2.2, 3, -0.4], mat('#1c1a22', { grain: 7, over: (f, x, y, w, h) => { const d = Math.hypot(...centred(x, y, w, h)) / 2; return f === 'back' && d > 1 && d < 1.6 ? '#e2ae3c' : null; } }), { res: 2, rot: [['z', 45, [0, 0.8, 0]]] })];
    },
    pack_panda: () => { // Plüschpanda mit Schal und Bambus
      const white = (seed) => mat('#f6f4f0', { grain: 11, edge: 0.9, seed }), black = (seed) => mat('#1e1f26', { grain: 16, edge: 0.85, top: 1.4, seed });
      const face = mat('#f6f4f0', { grain: 8, edge: 0.92, over: (f, x, y, w, h) => {
        if (f !== 'back') return null;
        const [cx, cy] = centred(x, y, w, h).map((v) => v / 2), ax = Math.abs(cx);
        if (Math.hypot(ax - 2.5, cy - 0.9) < 0.42) return '#ffffff';
        if (Math.hypot(ax - 2.7, cy - 0.5) < 0.95) return '#0c0d12';
        if (Math.hypot((ax - 3) * 0.95 + (cy - 0.3) * 0.35, cy - 0.3) < 1.9) return '#2a2b34';
        if (Math.hypot(ax - 4.7, (cy + 2) * 1.3) < 0.9) return '#ffb3c4';
        return null;
      } });
      return [
        box([-5.6, -9, -7.4], [5.6, 1.4, -0.4], white(1), { res: 2 }), box([-4.6, -10, -6.4], [4.6, -9, -1.2], white(2)), box([-5.9, -1.6, -7.7], [5.9, 1.6, -0.2], black(3), { res: 2 }),
        box([-6.4, 2.4, -8.4], [6.4, 11, -0.6], face, { res: 2 }), box([-5.4, 11, -7.4], [5.4, 12, -1.4], white(4), { res: 2 }), box([-1.9, 4, -9.4], [1.9, 6.4, -8.4], white(5), { res: 2 }), box([-0.8, 5.6, -9.9], [0.8, 6.5, -9.4], mat('#14151b', { edge: 1 }), { res: 2 }), box([-0.2, 4.5, -9.6], [0.2, 5.6, -9.4], mat('#14151b', { edge: 1 }), { res: 2 }),
        ...ring(1.2, 3, 5.2, 0.9, mat('#e83a4e', { grain: 14, over: (f, x) => (x % 5 === 0 ? '#ffffff' : null) })).map((p) => ({ ...p, from: [p.from[0], p.from[1], p.from[2] - 4], to: [p.to[0], p.to[1], p.to[2] - 4.6] })), box([2.4, -3.4, -9.4], [4.8, 1.6, -8.4], mat('#e83a4e', { grain: 14, over: (f, x, y, w, h) => (y > h - 3 ? '#ffffff' : null) }), { res: 2 }),
        ...both((s) => [
          box([s * 5.2 - 1.9, 10.2, -5], [s * 5.2 + 1.9, 13.6, -3], black(6), { res: 2 }), ...curve([[s * 5.4, 0, -4, 1.9], [s * 7.6, -3, -5.6, 1.9], [s * 5, -5, -8.2, 1.6]], () => '#1e1f26', { grain: 16 }),
          box([s * 4 - 2, -10.2, -10.4], [s * 4 + 2, -6.2, -5], mat('#1e1f26', { grain: 16, top: 1.4, over: (f, x, y, w, h) => { const [a, b] = centred(x, y, w, h).map((v) => v / 2); return f === 'back' && (Math.hypot(a, b + 0.5) < 0.9 || [-1, 0, 1].some((k) => Math.hypot(a - k, b - 1.1 + Math.abs(k) * 0.3) < 0.4)) ? '#ffb3c4' : null; } }), { res: 2 }),
        ]),
        ...curve([[-6.4, -7.4, -9.4, 0.7], [0, -4.6, -10, 0.7], [7.4, 0, -9.6, 0.7]], (t) => (Math.abs((t * 5) % 1 - 0.5) < 0.08 ? '#3f7a2a' : '#8fd05a'), { grain: 5 }), ...[[7, -0.2, 0.9], [7.2, 0, 0.1], [3, -2.8, 1.5]].flatMap(([x, y, a]) => curve([[x, y, -9.8, 0.2], [x + Math.cos(a) * 1.6, y + Math.sin(a) * 1.6, -10, 0.7], [x + Math.cos(a) * 3.6, y + Math.sin(a) * 3.6, -9.8, 0.06]], () => '#5fae3a', { flat: 0.3, steps: 2 })),
      ];
    },
  };

  const DESIGNS = { ...HATS, ...PACKS };
  const cache = new Map();
  /* Fertiges Modell oder null, wenn es kein Blockmodell dafür gibt */
  function rig(id) {
    if (!Object.hasOwn(DESIGNS, id)) return null;
    if (!cache.has(id)) cache.set(id, build(DESIGNS[id]()));
    return cache.get(id);
  }

  const api = { rig, ids: Object.keys(DESIGNS), HATS: Object.keys(HATS), PACKS: Object.keys(PACKS) };
  if (typeof module === 'object' && module.exports) module.exports = api;
  else root.WRigs = api;
})(typeof window === 'object' ? window : globalThis);
