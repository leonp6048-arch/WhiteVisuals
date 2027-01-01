/* Eigene Pixel-Designs der Shop-Cosmetics. Reine Daten, läuft auch in test/check.js.
   Ein Sprite ist eine Liste farbiger Pixel mit Tiefe; voxel.js macht daraus ein 3D-Modell. */
(function (root) {
  'use strict';

  const SIZE = 36;
  const mix = (a, b, t) => a.map((v, i) => Math.round(v + (b[i] - v) * t));
  const rgb = (hex) => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16));
  /* Farbverlauf über mehrere Stützfarben */
  const ramp = (colors, t) => {
    const k = Math.min(0.999, Math.max(0, t)) * (colors.length - 1);
    const i = Math.floor(k);
    return mix(rgb(colors[i]), rgb(colors[i + 1] ?? colors[i]), k - i);
  };
  const bezier = (a, b, c, t) => [0, 1].map((i) => (1 - t) ** 2 * a[i] + 2 * (1 - t) * t * b[i] + t * t * c[i]);

  function canvas() {
    const cells = new Map();
    // Entwürfe dürfen über das 36er-Raster hinausragen (Flügelspitzen, Sensenblatt), nichts wird abgeschnitten
    const LOW = -14, HIGH = SIZE + 16;
    const set = (x, y, color, depth) => { if (x >= LOW && y >= LOW && x < HIGH && y < HIGH) cells.set(`${x},${y}`, { x, y, color, depth }); };
    /* Strich von a nach b, Breite läuft von w0 nach w1 aus */
    const stroke = (a, b, w0, w1, color, depth = 1, t0 = 0, t1 = 1) => {
      const dx = b[0] - a[0], dy = b[1] - a[1], len = dx * dx + dy * dy || 1;
      for (let y = LOW; y < HIGH; y++) for (let x = LOW; x < HIGH; x++) {
        const t = Math.min(1, Math.max(0, ((x - a[0]) * dx + (y - a[1]) * dy) / len));
        const side = Math.sign((x - a[0]) * dy - (y - a[1]) * dx);
        if (Math.hypot(x - a[0] - dx * t, y - a[1] - dy * t) <= (w0 + (w1 - w0) * t) / 2) set(x, y, color(t0 + (t1 - t0) * t, side), depth);
      }
    };
    const curve = (a, b, c, w0, w1, color, depth = 1) => {
      for (let i = 0; i < 10; i++) stroke(bezier(a, b, c, i / 10), bezier(a, b, c, (i + 1) / 10), w0 + ((w1 - w0) * i) / 10, w0 + ((w1 - w0) * (i + 1)) / 10, color, depth, i / 10, (i + 1) / 10);
    };
    const polygon = (points, color, depth = 1) => {
      for (let y = LOW; y < HIGH; y++) for (let x = LOW; x < HIGH; x++) {
        let inside = false;
        points.forEach(([x1, y1], i) => {
          const [x2, y2] = points[(i + points.length - 1) % points.length];
          if ((y1 > y) !== (y2 > y) && x < ((x2 - x1) * (y - y1)) / (y2 - y1) + x1) inside = !inside;
        });
        if (inside) set(x, y, color(x, y), depth);
      }
    };
    const done = (origin) => ({
      origin,
      pixels: [...cells.values()].map((p) => {
        const noise = (((p.x * 7 + p.y * 13) % 5) - 2) * 7; // Pixel-Körnung
        return { ...p, color: p.color.map((v) => Math.min(255, Math.max(0, v + noise))) };
      }),
    });
    return { set, stroke, curve, polygon, done };
  }

  /* Gefiederter Flügel: Armknochen, lange Schwungfedern, kurze Deckfedern */
  function feathered(colors, reach) {
    const c = canvas();
    const arm = [[1, 13], [12, 1], [27, 6]];
    for (let i = 9; i >= 0; i--) {
      const [x, y] = bezier(...arm, i / 9);
      const long = 7 + reach * Math.sin((i / 9) * 2.3);
      c.stroke([x, y], [x + 2 + i * 0.75, y + long], 3.8, 0.8, (t, side) => ramp(colors, 0.25 + t * 0.6 + (side > 0 ? 0.18 : 0)), 1 + (i % 2) * 0.35);
    }
    for (let i = 6; i >= 0; i--) {
      const [x, y] = bezier(...arm, i / 7);
      c.stroke([x, y], [x + 2 + i * 0.3, y + 5], 3, 1, (t) => ramp(colors, t * 0.45), 1.8);
    }
    c.curve(...arm, 3.2, 1.6, () => rgb(colors[0]), 2.4);
    return c.done([1, 13]);
  }

  function cometWing(colors, sweep, count) {
    const c = canvas();
    for (let i = count - 1; i >= 0; i--) {
      const f = i / (count - 1);
      const root = [2 + 5 * f, 14 + f * 4];
      const tip = [33 - f * 16, 1 + f * 31];
      const mid = [16 + sweep * Math.sin(f * Math.PI), 2 + f * 22];
      c.curve(root, mid, tip, 4.8, 0.6, (t, side) => ramp(colors, 0.15 + f * 0.4 + t * 0.38 + side * 0.08), 1.4 - f);
      c.curve(root, mid, tip, 1.2, 0.2, t => ramp(colors, t * 0.5), 1.7 - f);
    }
    c.polygon([[3,14],[9,9],[13,13],[9,21]], (x,y) => ramp(colors, (y-9)/12), 2);
    return c.done([2,14]);
  }

  /* Großer Federflügel in drei Lagen: lange Hand-Schwingen, mittlere Arm-Schwingen, kurze Deckfedern; jede Feder mit
     dunklerem Kiel. sparks: einzelne helle Pixel (Sternfunken) auf den Federn. */
  function grandWing(colors, reach, sparks = null) {
    const c = canvas();
    const arm = [[1, 15], [16, 1], [34, 3]]; // Schulter, Bug, Flügelspitze
    for (let i = 11; i >= 0; i--) { // Schwingen: an der Spitze lang und nach außen gefächert, am Körper kurz und hängend
      const f = i / 11;
      const [x, y] = bezier(...arm, 0.12 + f * 0.86);
      const len = 7 + reach * (0.5 + 0.5 * Math.sin(f * 1.9));
      const angle = 1.5 - f * 0.8; // Richtung: am Körper fast senkrecht, außen schräg nach außen
      const tip = [x + Math.cos(angle) * len, y + Math.sin(angle) * len];
      c.stroke([x, y], tip, 4.6 - f * 0.8, 1.6, (t, side) => ramp(colors, 0.18 + t * 0.7 + (side > 0 ? 0.1 : -0.04)), 1 + (i % 2) * 0.4);
    }
    for (let i = 8; i >= 0; i--) { // Deckfedern entlang des Arms
      const [x, y] = bezier(...arm, 0.05 + i / 9 * 0.8);
      c.stroke([x, y], [x + 1.2 + i * 0.25, y + 5.5], 3.4, 1.6, (t) => ramp(colors, t * 0.35), 2);
    }
    c.curve(...arm, 3.2, 1.2, (t) => ramp(colors, t * 0.12), 2.6);
    if (sparks) for (const [x, y] of [[12, 9], [21, 8], [28, 12], [9, 17], [24, 18], [31, 21], [16, 15]]) c.set(x, y, rgb(sparks), 2.9);
    return c.done([1, 15]);
  }

  const DESIGNS = {
    angelwing: () => grandWing(['#ffffff', '#f2f7ff', '#bcd6ff', '#5f8fe8'], 25, '#e8f6ff'),
    aetherwing: () => grandWing(['#ffffff', '#e4dcff', '#a58de0', '#4c3c86'], 24, '#ffffff'),
    aurorawing: () => grandWing(['#f4fffb', '#7cf2d0', '#4fb6ff', '#8a5cff'], 23, '#eafffa'),
    voidwing: () => grandWing(['#c9a8ff', '#5b2fb0', '#241044', '#0b0614'], 24, '#d7b8ff'),
    sakurawing: () => grandWing(['#fff6fa', '#ffd2e4', '#ff8fbe', '#c4507e'], 22),
    stormwing: () => grandWing(['#eef3ff', '#9aa9c9', '#4d5a7a', '#1e2436'], 24, '#ffe14d'),
    goldwing: () => grandWing(['#fffbe0', '#ffe27a', '#e8a91c', '#8a5a0c'], 24, '#ffffff'),
    bloodwing: () => grandWing(['#ff9a9a', '#c4182c', '#5c0612', '#1a0206'], 23, '#ffd0d0'),
    frostwing: () => cometWing(['#ffffff', '#c9f4ff', '#5fb8ff', '#1c3f8a'], 9, 7),
    nebulawing: () => cometWing(['#ffe6ff', '#ff8fd8', '#9a5cff', '#2a1660'], -4, 8),
    polarwing: () => cometWing(['#ffffff','#8af1ff','#5876e0','#203268'], 6, 6),
    emberwing: () => cometWing(['#fff9b0','#ff9954','#da3156','#621943'], -6, 8),
    lilacwing: () => feathered(['#fff1ff','#d7adff','#553694'], 16),
    tidewing: () => cometWing(['#edfff8','#65ffbb','#168c9c','#152955'], 13, 4),
    verdant() {
      const c = canvas();
      for (let i = 0; i < 7; i++) {
        const from = [2 + i * 1.2, 20 - i * 0.4], to = [7 + i * 4.3, 1 + i * i * 0.55];
        const bend = [from[0] + i * 2, to[1] + 3];
        c.curve(from, bend, to, 4.6, 0.7, (t, side) => ramp(['#0f4a1c', '#2f9e36', '#8cef5e'], t * 0.8 + (side > 0 ? 0.2 : 0)), 1 + (i % 2) * 0.5);
        c.curve(from, bend, to, 0.6, 0.4, () => rgb('#0b3314'), 1.9);
      }
      return c.done([2, 18]);
    },
    sunstrike() {
      const c = canvas();
      for (let i = 0; i < 7; i++) {
        const base = bezier([1, 14], [10, 6], [24, 8], i / 6);
        c.stroke(base, [base[0] + 5 + i * 0.9, base[1] + 10 - i * 0.7], 4.4, 0.3, (t) => ramp(['#1c140c', '#7a4f0c', '#f5b313', '#fff0a0'], t), 1);
      }
      c.curve([1, 14], [10, 4], [27, 6], 3.6, 0.8, (t) => ramp(['#2a1d10', '#4a3312', '#ffd23f'], t), 2.4);
      return c.done([1, 14]);
    },
    nightshade() {
      const c = canvas();
      for (let i = 0; i < 8; i++) {
        const base = bezier([1, 20], [12, 18], [22, 22], i / 7);
        c.curve(base, [base[0] + 3, base[1] - 9], [base[0] + 7 + i * 0.8, 1 + i * 2.1], 3.8, 0.5, (t, side) => ramp(['#0e0a16', '#2a1650', '#8a35e8', '#e2b3ff'], t + (side > 0 ? 0.08 : -0.05)), 1 + (i % 2) * 0.5);
      }
      c.curve([1, 20], [12, 17], [22, 22], 3.4, 1.4, () => rgb('#171022'), 2.4);
      return c.done([1, 19]);
    },
    crimson() {
      const c = canvas();
      const color = (t, side) => ramp(['#3d030a', '#a30f1d', '#ff3b3b', '#ff8a6a'], t * 0.85 + (side > 0 ? 0.14 : 0));
      for (const [a, b, d, w] of [[[1, 14], [13, -4], [32, 8], 5], [[2, 15], [20, 3], [31, 21], 4.2], [[2, 16], [17, 10], [21, 28], 3.8], [[1, 17], [8, 15], [10, 29], 3.2]]) {
        c.curve(a, b, d, w, 0.8, color, 1.2 + w * 0.2);
        c.stroke(d, [d[0] - 3, d[1] + 2.5], 1.4, 0.5, () => rgb('#ff8a6a'), 1);
      }
      return c.done([1, 15]);
    },
    raven: () => feathered(['#9aa0b4', '#4a4f61', '#14161e'], 13),
    seraph: () => feathered(['#ffffff', '#e6edf8', '#9fb2d4'], 11),
    basalt() {
      const c = canvas();
      const slab = (points, k) => c.polygon(points, (x, y) => ramp(['#4c5058', '#7d828c', '#b9bdc6'], k + (((x * 5 + y * 3) % 7) / 7) * 0.3), 1 + k);
      slab([[1, 12], [12, 5], [15, 12], [12, 26], [7, 22], [2, 18]], 0.25);
      slab([[13, 5], [25, 6], [26, 14], [25, 25], [19, 20], [15, 24]], 0.4);
      slab([[26, 7], [38, 15], [35, 17], [36, 24], [30, 20], [27, 22]], 0.55);
      c.curve([1, 13], [12, 0], [26, 7], 3.4, 2.4, (t, side) => rgb(side > 0 ? '#d5d8de' : '#8d929c'), 2.8);
      c.stroke([26, 7], [38, 15], 2.4, 0.8, (t, side) => rgb(side > 0 ? '#d5d8de' : '#8d929c'), 2.6);
      for (const [a, b] of [[[13, 6], [14, 23]], [[26, 8], [26, 21]]]) c.stroke(a, b, 1, 0.6, () => rgb('#5fd6ff'), 2.2); // Adern leuchten kalt
      return c.done([1, 13]);
    },
    glacier() {
      const c = canvas();
      c.polygon([[1, 13], [9, 6], [22, 6], [32, 10], [25, 14], [29, 19], [20, 18], [21, 25], [13, 20], [9, 24], [5, 17], [1, 16]], (x, y) => ramp(['#0a4a9e', '#1e8ee8', '#5fd6ff', '#d8f8ff'], Math.hypot(x - 1, y - 14) / 30));
      for (const tip of [[32, 10], [29, 19], [21, 25], [9, 24]]) c.stroke([2, 13], tip, 1.8, 0.5, (t) => ramp(['#ffffff', '#bff0ff'], t), 1.9);
      c.curve([1, 13], [12, 1], [32, 10], 2.4, 0.8, () => rgb('#eafcff'), 2.4);
      return c.done([1, 14]);
    },
    blossom() {
      const c = canvas();
      const branches = [[[1, 15], [10, 3], [27, 4]], [[2, 16], [16, 9], [30, 15]], [[2, 17], [12, 17], [19, 27]], [[9, 9], [14, 2], [13, 0]]];
      for (const b of branches) c.curve(...b, 2.2, 0.8, (t) => ramp(['#7a3b52', '#d96f9d', '#ffc2da'], t), 1);
      const petals = ['#ffffff', '#ff9ec4', '#ff6fa8', '#ffd1e3'];
      [[27, 4], [20, 4], [30, 15], [23, 11], [19, 27], [13, 20], [13, 2], [8, 8], [15, 12], [7, 20], [26, 20]].forEach(([x, y], i) => {
        const color = rgb(petals[i % petals.length]);
        for (const [dx, dy] of [[0, -1], [-1, 0], [1, 0], [0, 1], [0, -2], [-2, 0], [2, 0], [0, 2]]) c.set(x + dx, y + dy, color, 1.8);
        c.set(x, y, rgb('#fff6fb'), 2.8);
      });
      for (const [x, y, hex] of [[24, 24, '#ffb3d1'], [9, 27, '#ffffff'], [31, 23, '#9fc4ff']]) c.stroke([x, y], [x, y + 1.6], 3, 2.4, () => rgb(hex), 2.6);
      return c.done([1, 15]);
    },
    obsidian() {
      const c = canvas();
      c.polygon([[1, 12], [14, 4], [35, 6], [27, 12], [30, 22], [21, 18], [19, 28], [13, 20], [7, 25], [5, 18], [1, 17]], (x, y) => ramp(['#16171d', '#2c2f3b', '#454a5c'], ((x + y * 2) % 17) / 17), 0.6);
      for (const [a, b, w] of [[[1, 13], [14, 5], 3.6], [[14, 5], [34, 6], 2.4], [[14, 5], [29, 21], 2], [[14, 5], [19, 27], 2], [[14, 5], [7, 24], 1.8]]) c.stroke(a, b, w, 0.8, (t) => ramp(['#565c70', '#8b92a8'], t), 2.2);
      c.stroke([14, 5], [13, 0], 2, 0.4, () => rgb('#d4d8e4'), 1.4);
      return c.done([1, 13]);
    },
    sapphire() {
      const c = canvas();
      const color = (t, side) => ramp(['#10286b', '#2767d4', '#52d8ff', '#e8fcff'], t * 0.85 + (side > 0 ? 0.15 : 0));
      c.curve([1, 18], [20, 30], [30, 2], 6, 0.6, color, 2.4);
      c.curve([5, 19], [17, 17], [19, 3], 4, 0.5, color, 1.6);
      c.curve([13, 22], [31, 22], [35, 9], 3.6, 0.4, color, 1.4);
      for (const [a, b] of [[[9, 22], [10, 29]], [[18, 21], [21, 28]], [[3, 17], [6, 9]]]) c.stroke(a, b, 3.2, 0.3, color, 1.2);
      return c.done([1, 17]);
    },
    tidebreaker() {
      const c = canvas();
      const teal = (t, side) => rgb(side > 0 ? '#7fe0cc' : side < 0 ? '#246b62' : '#45b09c');
      c.stroke([6, 9], [6, 34], 2.2, 2.2, teal, 1.6);
      c.stroke([1, 10], [11, 10], 2.4, 2.4, teal, 2);
      for (const [x, top] of [[1, 3], [6, 0], [11, 3]]) {
        c.stroke([x, 10], [x, top + 1], 2, 1.6, (t) => ramp(['#45b09c', '#d9fff5'], t), 1.6);
        c.set(x, top, rgb('#ffffff'), 1.6);
      }
      for (const y of [20, 23, 26, 33]) c.stroke([5, y], [7, y], 1.4, 1.4, () => rgb('#14403a'), 2.4);
      return c.done([6, 23]); // Griffpunkt
    },
    /* Kostenlose Flügel der Mod: Drache (rot, Hautsegel zwischen Knochen), Phönix (Federn mit Flammenspitzen),
       Schmetterling (zwei Flügelpaare mit Augenflecken), Mecha (Metallplatten mit Leuchtfugen) */
    wing_dragon() {
      const c = canvas();
      const bones = [[[1, 14], [12, 3], [33, 2]], [[12, 3], [24, 14], [30, 24]], [[12, 3], [16, 18], [17, 30]], [[12, 3], [9, 18], [6, 28]]];
      // Hautsegel: Flächen zwischen den Fingerknochen, zum Rand hin dunkler
      c.polygon([[1, 14], [12, 3], [33, 2], [30, 9], [30, 24], [24, 21], [17, 30], [12, 24], [6, 28], [4, 20], [1, 17]],
        (x, y) => ramp(['#ff5a3d', '#c8141f', '#6a0610'], Math.hypot(x - 12, y - 3) / 30), 0.7);
      for (const [x, y] of [[30, 9], [24, 21], [12, 24], [4, 20]]) c.stroke([x, y], [x - 1, y - 2], 1.6, 0.4, () => rgb('#3a0308'), 1.1); // Einbuchtungen
      for (const [a, b, d] of bones) c.curve(a, b, d, 2.2, 0.8, (t, side) => ramp(['#2a0a0e', '#5a1418', '#8a2a2a'], t + (side > 0 ? 0.2 : 0)), 1.8);
      c.stroke([12, 3], [13, -1], 2, 0.4, () => rgb('#e8d8c0'), 2); // Kralle
      return c.done([1, 14]);
    },
    wing_phoenix() {
      const c = canvas();
      for (let i = 0; i < 9; i++) {
        const base = bezier([1, 16], [12, 4], [26, 6], i / 8);
        const tip = [base[0] + 4 + i * 0.7, base[1] + 12 - i * 0.6];
        c.stroke(base, tip, 4, 0.6, (t) => ramp(['#5a0a08', '#d8261a', '#ff8a1f', '#ffe066'], t), 1 + (i % 2) * 0.4);
        c.stroke(tip, [tip[0] + 1, tip[1] + 3], 1.6, 0.3, (t) => ramp(['#ffe066', '#fff8d0'], t), 1.4); // Flammenspitze
      }
      c.curve([1, 16], [12, 2], [28, 5], 3.4, 1, (t) => ramp(['#3a0606', '#a8140e', '#ffb02e'], t), 2.4);
      return c.done([1, 16]);
    },
    wing_butterfly() {
      const c = canvas();
      const upper = (x, y) => ramp(['#1a1a3a', '#4a2ac8', '#4fd8ff'], Math.hypot(x - 2, y - 14) / 26);
      c.polygon([[1, 14], [6, 3], [18, 0], [30, 3], [31, 10], [22, 15], [1, 16]], upper, 1);
      c.polygon([[1, 16], [12, 17], [22, 22], [20, 30], [10, 31], [3, 24]], (x, y) => ramp(['#2a1a5a', '#8a3ad8', '#ff74d4'], Math.hypot(x - 2, y - 16) / 18), 0.9);
      for (const [x, y, r] of [[22, 7, 2.6], [13, 24, 2.2]]) { // Augenflecken
        c.stroke([x, y], [x, y], r * 2, r * 2, () => rgb('#dff6ff'), 1.4);
        c.stroke([x, y], [x, y], r, r, () => rgb('#14102a'), 1.6);
      }
      c.curve([1, 14], [14, 4], [30, 3], 1, 0.6, () => rgb('#0e0a20'), 1.6);
      return c.done([1, 15]);
    },
    wing_mecha() {
      const c = canvas();
      // sechs kantige Metallfedern fächern vom Gelenk aus, jede mit Leuchtfuge
      for (let i = 5; i >= 0; i--) {
        const a = -0.35 + i * 0.3, len = 31 - i * 2.6, w = 3.4 - i * 0.2;
        const from = [2 + i * 0.6, 13 + i * 0.4], dir = [Math.cos(a), Math.sin(a)], side = [-dir[1], dir[0]];
        const tip = [from[0] + dir[0] * len, from[1] + dir[1] * len];
        const p = (t, k) => [from[0] + dir[0] * len * t + side[0] * w * k, from[1] + dir[1] * len * t + side[1] * w * k];
        c.polygon([p(0, -0.6), p(0.85, -1), tip, p(0.85, 0.6), p(0, 0.6)], (x, y) => ramp(['#3a3e48', '#8a90a0', '#dfe3ec'], 0.3 + 0.5 * ((x + y) % 7) / 7 + (i % 2) * 0.15), 1.2 + (i % 2) * 0.3);
        c.stroke(p(0.1, 0), p(0.8, 0), 0.8, 0.6, () => rgb('#4fe3ff'), 1.9);
      }
      c.stroke([1, 13], [3, 15], 4, 4, () => rgb('#2a2d35'), 2.4); // Gelenk
      return c.done([1, 14]);
    },
    /* Kostenlose Stücke der Mod (Held Item): Griffpunkt jeweils dort, wo die Faust greift */
    item_lantern() {
      const c = canvas();
      const iron = (t, side) => rgb(side > 0 ? '#8a8f9c' : '#4a4e58');
      c.curve([5, 7], [8, -1], [11, 7], 1.3, 1.3, iron, 1.4);
      c.stroke([4, 8], [12, 8], 2, 2, iron, 2.2);
      c.polygon([[5, 9], [12, 9], [12, 18], [5, 18]], (x, y) => ramp(['#fff3c0', '#ffc04a', '#ff8a1f'], Math.hypot(x - 8.5, y - 13) / 6), 2);
      for (const x of [5, 11]) c.stroke([x, 9], [x, 18], 1.2, 1.2, iron, 2.6);
      c.stroke([4, 19], [12, 19], 2, 2, iron, 2.4);
      c.set(8, 13, rgb('#ffffff'), 2.2);
      return c.done([8, 2]);
    },
    item_staff() {
      const c = canvas();
      c.stroke([8, 11], [8, 35], 2.2, 2.2, (t, side) => rgb(side > 0 ? '#a7744a' : '#6b4526'), 1.6);
      for (const y of [16, 26]) c.stroke([7, y], [9, y], 1.4, 1.4, () => rgb('#d9b45a'), 2.2);
      c.stroke([8, 12], [4, 5], 1.4, 0.8, () => rgb('#d9b45a'), 1.8);
      c.stroke([8, 12], [12, 5], 1.4, 0.8, () => rgb('#d9b45a'), 1.8);
      c.stroke([8, 6], [8, 6], 7, 7, (t) => ramp(['#6a3cff', '#b98cff'], t), 2.2);
      c.stroke([7, 5], [7, 5], 3, 3, () => rgb('#efe4ff'), 2.6);
      return c.done([8, 26]);
    },
    item_katana() {
      const c = canvas();
      c.curve([6, 22], [6, 8], [12, 0], 2.4, 1, (t, side) => rgb(side > 0 ? '#f2f5fa' : '#9aa3b4'), 1);
      c.curve([7, 21], [7, 9], [12, 1], 0.8, 0.5, () => rgb('#ffffff'), 1.2);
      c.stroke([3, 23], [9, 23], 2, 2, () => rgb('#c9a24a'), 2.2);
      c.stroke([6, 24], [6, 34], 2.4, 2.4, (t) => rgb(Math.floor(t * 8) % 2 ? '#1c1c24' : '#7a1f2b'), 1.8);
      c.set(6, 35, rgb('#c9a24a'), 2);
      return c.done([6, 29]);
    },
    item_torch() {
      const c = canvas();
      c.stroke([6, 14], [6, 31], 2.2, 2, (t, side) => rgb(side > 0 ? '#a7744a' : '#6b4526'), 1.6);
      c.stroke([6, 13], [6, 3], 5, 1, (t) => ramp(['#ff5a1f', '#ffb020', '#fff2a0'], t), 1.8);
      c.stroke([6, 12], [6, 7], 2, 0.6, () => rgb('#fffbe6'), 2.2);
      return c.done([6, 25]);
    },
    item_rose() {
      const c = canvas();
      const green = (t, side) => rgb(side > 0 ? '#5fbf4a' : '#2f7a2a');
      c.curve([6, 34], [5, 22], [7, 13], 1.4, 1.2, green, 1.2);
      c.polygon([[5, 22], [1, 19], [2, 24]], () => rgb('#3f9a35'), 1.4);
      c.polygon([[6, 26], [10, 24], [9, 28]], () => rgb('#3f9a35'), 1.4);
      c.stroke([7, 9], [7, 9], 7.5, 7.5, (t) => ramp(['#ff4060', '#b0102c'], t), 2);
      c.curve([5, 8], [7, 6], [9, 9], 1, 1, () => rgb('#7a0a20'), 2.4);
      c.set(7, 9, rgb('#ff8aa0'), 2.4);
      return c.done([6, 27]);
    },
    item_wand() {
      const c = canvas();
      c.stroke([6, 14], [6, 31], 1.8, 1.6, (t, side) => rgb(side > 0 ? '#3c3460' : '#1e1a33'), 1.4);
      c.stroke([5, 26], [7, 26], 1.2, 1.2, () => rgb('#e8c25a'), 1.8);
      const star = [];
      for (let i = 0; i < 10; i++) {
        const a = -Math.PI / 2 + (Math.PI * i) / 5, r = i % 2 ? 2.2 : 5.5;
        star.push([6 + Math.cos(a) * r, 9 + Math.sin(a) * r]);
      }
      c.polygon(star, (x, y) => ramp(['#fff8d0', '#ffd23f', '#ff9a1f'], Math.hypot(x - 6, y - 9) / 5.5), 1.8);
      return c.done([6, 26]);
    },
    item_scythe() {
      const c = canvas();
      c.stroke([9, 3], [7, 38], 2.2, 2, (t, side) => rgb(side > 0 ? '#5a5f6e' : '#2c2f38'), 1.4);
      for (const y of [14, 24, 31]) c.stroke([7, y], [9, y], 1.6, 1.6, () => rgb('#9aa3b4'), 2);
      c.curve([9, 4], [-4, -4], [-12, 13], 5.4, 0.6, (t, side) => ramp(['#8a93a6', '#eef2f8'], side > 0 ? 0.95 : 0.25 + t * 0.4), 1);
      c.curve([8, 6], [-2, 0], [-10, 12], 1, 0.4, () => rgb('#7df5d0'), 1.5);
      c.stroke([9, 4], [13, 1], 2.4, 0.6, () => rgb('#9aa3b4'), 1.8);
      return c.done([7, 28]);
    },
    /* Neue Stücke: große Silhouetten mit Leuchtkanten */
    wing_celestial() { // drei Flügelpaare mit Goldkanten und Lichtbogen
      const c = canvas();
      for (const [x, y, a0, a1, long, n, deep] of [[2, 19, 0.6, 1.35, 25, 4, 0.8], [2, 9, -0.6, -1.4, 29, 4, 1.2], [2, 14, 0.42, -0.36, 41, 5, 1.7]]) for (let i = 0; i < n; i++) {
        const f = i / (n - 1), a = a0 + (a1 - a0) * f, len = long * (0.76 + 0.24 * Math.sin(f * Math.PI)), dir = [Math.cos(a), Math.sin(a)], at = (d, w) => [x + dir[0] * len * d - dir[1] * w, y + dir[1] * len * d + dir[0] * w];
        const petal = (k) => [at(0, -1.5 * k), at(0.35, -3.4 * k), at(0.7, -3.6 * k), at(0.92, -1.8 * k), at(1, 0), at(0.9, 2 * k), at(0.65, 3.4 * k), at(0.3, 3 * k), at(0, 1.5 * k)];
        const tone = (px, py) => ((px - x) * dir[0] + (py - y) * dir[1]) / len;
        c.polygon(petal(1.22), (px, py) => ramp(['#ffffff', '#fff0c4', '#dba23a', '#c98a22'], tone(px, py) * 1.3), deep + i * 0.06); // Kante erst nach außen dunkel, sonst flimmert die Wurzel
        c.polygon(petal(0.92), (px, py) => ramp(['#ffffff', '#ffffff', '#fff3cc', '#ffd569', '#f2a925'], tone(px, py) + ((px - x) * -dir[1] + (py - y) * dir[0] > 0 ? 0.1 : -0.04)), deep + 0.25 + i * 0.06);
        c.stroke(at(0.4, 0), at(0.86, 0), 0.9, 0.9, () => rgb('#ffe9ae'), deep + 0.4 + i * 0.06);
      }
      for (let i = 0; i < 46; i++) { const a = -1.5 + (i / 45) * 3; c.stroke([3 + Math.cos(a) * 14, 14 + Math.sin(a) * 14], [3 + Math.cos(a) * 14, 14 + Math.sin(a) * 14], 1.5, 1.5, () => rgb(i % 5 ? '#ffdf7a' : '#ffffff'), 2.5); }
      c.stroke([3, 14], [3, 14], 6, 6, () => rgb('#fff6d8'), 2.6); c.stroke([3, 14], [3, 14], 3, 3, () => rgb('#5fd0ff'), 3.2);
      return c.done([1, 15]);
    },
    wing_inferno() { // lodernde Flammenzungen, innen weißglühend
      const c = canvas(), tongues = [[-1.15, 27, 7], [-0.8, 37, 8], [-0.45, 42, 8.5], [-0.12, 39, 8], [0.22, 34, 7.5], [0.58, 28, 7], [0.98, 22, 6]];
      for (const [k, w, tones, depth] of [[1, 1, ['#ffb12e', '#ff5a1a', '#c41414', '#5c0a1c'], 1], [0.78, 0.6, ['#fff0a0', '#ffc23a', '#ff7a1f'], 1.7], [0.52, 0.28, ['#ffffff', '#fff6cc', '#ffe07a'], 2.3]]) for (const [a, long, wide] of tongues) {
        const at = (f, bend) => [2 + Math.cos(a + bend) * long * k * f, 14 + Math.sin(a + bend) * long * k * f];
        c.curve([2, 14], at(0.6, 0.24), at(0.8, 0.02), wide * w, wide * w * 0.75, (t) => ramp(tones, t * 0.7), depth);
        c.curve(at(0.8, 0.02), at(0.95, -0.1), at(1.08, -0.02), wide * w * 0.75, 0.3, (t) => ramp(tones, 0.7 + t * 0.3), depth);
      }
      for (const [x, y] of [[37, -8], [44, -1], [41, 11], [33, 27], [20, 34], [17, -13], [29, -12]]) c.stroke([x, y], [x + 1, y - 1], 1.2, 0.8, () => rgb('#ffb12e'), 1.2);
      return c.done([1, 15]);
    },
    wing_cyber() { // schwebende Klingen mit Neonkanten
      const c = canvas();
      const blades = [[[5, 11], [19, -5], [44, -13], [27, 2], [10, 13]], [[7, 15], [28, 4], [49, 0], [31, 11], [11, 17]], [[8, 19], [31, 13], [46, 14], [29, 20], [11, 21]], [[7, 23], [27, 22], [37, 27], [23, 27], [9, 25]], [[5, 27], [18, 29], [24, 37], [13, 34]]];
      blades.forEach((b, i) => {
        const neon = (x) => ramp(['#35e6ff', '#7a7cff', '#ff4fc4'], (x - 4) / 44);
        c.polygon(b, (x, y) => ramp(['#2b3042', '#171a26', '#0c0e16'], (x + y * 0.6) / 50 + ((x + y) % 7 === 0 ? 0.2 : 0)), 1.4);
        b.forEach((q, k) => { const r = b[(k + 1) % b.length]; for (let j = 0; j < 12; j++) { const m = [q[0] + (r[0] - q[0]) * j / 12, q[1] + (r[1] - q[1]) * j / 12], n = [q[0] + (r[0] - q[0]) * (j + 1) / 12, q[1] + (r[1] - q[1]) * (j + 1) / 12]; c.stroke(m, n, 1.1, 1.1, () => neon(m[0]), 2); } });
        const root = b[0]; c.stroke([2, 18 + (i - 2) * 1.6], root, 1.4, 1, () => rgb('#59637a'), 1.6); c.stroke(root, root, 2.4, 2.4, () => rgb('#c9f6ff'), 2.6);
      });
      c.polygon([[0, 12], [4, 9], [6, 18], [4, 27], [0, 24]], () => rgb('#202536'), 2.4); c.stroke([3, 14], [3, 22], 1.4, 1.4, () => rgb('#35e6ff'), 3);
      return c.done([1, 18]);
    },
    wing_fairy() { // Feenflügel: Verlauf von Türkis nach Rosa, feine Adern, Lichtpunkte
      const c = canvas();
      const lobe = (points, tones, from) => {
        c.polygon(points, (x, y) => ramp(tones, Math.hypot(x - from[0], y - from[1]) / 42), 0.8);
        points.forEach((q, k) => c.stroke(q, points[(k + 1) % points.length], 1.3, 1.3, () => rgb('#ffffff'), 1.4));
      };
      const smooth = (pts) => pts.flatMap((p, i) => { const q = pts[(i + 1) % pts.length], r = pts[(i + 2) % pts.length], m = [(p[0] + q[0]) / 2, (p[1] + q[1]) / 2], n = [(q[0] + r[0]) / 2, (q[1] + r[1]) / 2]; return [0, 0.25, 0.5, 0.75].map((t) => bezier(m, q, n, t)); });
      const lower = smooth([[1, 15], [16, 16], [31, 23], [33, 36], [22, 42], [12, 33], [3, 22]]), upper = smooth([[1, 15], [6, 2], [20, -11], [40, -14], [47, -3], [38, 11], [20, 17]]);
      lobe(lower, ['#ffffff', '#d9c2ff', '#ff9ed8', '#ff6fb8'], [1, 16]); lobe(upper, ['#ffffff', '#a8f4ff', '#7fb8ff', '#c78cff', '#ff8fd0'], [1, 15]);
      for (const [mid, tip] of [[[14, -2], [36, -10]], [[20, 2], [43, -3]], [[18, 8], [34, 8]], [[14, 20], [28, 25]], [[12, 24], [26, 37]], [[8, 26], [15, 34]]]) c.curve([1, 15], mid, tip, 1.3, 0.5, (t) => ramp(['#ffffff', '#f4eaff'], t), 1.5);
      for (const [x, y, r] of [[38, -7, 3.4], [30, -8, 2.2], [41, 0, 2.2], [27, 34, 3], [28, 27, 2]]) { c.stroke([x, y], [x, y], r + 1.4, r + 1.4, () => rgb('#ffffff'), 1.7); c.stroke([x, y], [x, y], r, r, () => rgb('#ff7ac8'), 2); }
      return c.done([1, 16]);
    },
    item_dragonblade() { // Großschwert mit glühenden Rissen und Drachenparier
      const c = canvas();
      c.polygon([[8, -14], [13, -6], [12, 4], [14, 7], [12, 20], [4, 20], [2, 7], [4, 4], [3, -6]], (x, y) => ramp(['#4a4456', '#26222e', '#15121a'], (y + 14) / 36 + (x > 8 ? 0.16 : 0)), 1.4);
      for (const s of [-1, 1]) c.curve([8 + s * 0.4, -13], [8 + s * 5.6, -4], [8 + s * 4, 19], 1.1, 1, () => rgb('#a9a2ba'), 1.8);
      for (const [a, b] of [[[8, -11], [7, -5]], [[7, -5], [9, 0]], [[9, 0], [6.6, 6]], [[6.6, 6], [9, 12]], [[9, 12], [8, 19]], [[9, 0], [11, -3]], [[6.6, 6], [4, 4]], [[9, 12], [12, 10]]]) { c.stroke(a, b, 2, 1.6, () => rgb('#ff5a1a'), 1.9); c.stroke(a, b, 0.9, 0.8, () => rgb('#ffe07a'), 2.2); }
      for (const s of [-1, 1]) { c.curve([8, 21], [8 + s * 8, 21], [8 + s * 11, 14], 3.4, 0.6, (t) => ramp(['#7a1420', '#c42a2a', '#ffc24a'], t), 2.2); c.curve([8 + s * 3, 22], [8 + s * 8, 25], [8 + s * 9, 21], 2, 0.5, (t) => ramp(['#7a1420', '#ffc24a'], t), 2); }
      c.stroke([8, 21], [8, 21], 5, 5, () => rgb('#7a1420'), 2.6); c.stroke([8, 21], [8, 21], 2.6, 2.6, () => rgb('#ffd24a'), 3.2);
      c.stroke([8, 25], [8, 35], 2.6, 2.4, (t) => rgb(Math.floor(t * 8) % 2 ? '#3a1218' : '#c9973a'), 1.8);
      c.polygon([[8, 41], [5, 37], [8, 34], [11, 37]], () => rgb('#ff5a1a'), 2.2);
      return c.done([8, 30]);
    },
    item_trident() { // Dreizack der Tiefe
      const c = canvas(), metal = (t, side) => ramp(['#eaffff', '#6fe6e0', '#1c8fa8'], t * 0.8 + (side > 0 ? 0.2 : 0));
      c.stroke([10, 6], [10, 44], 2.2, 2, (t, side) => (Math.floor(t * 22) % 5 === 0 ? rgb('#ffe08a') : rgb(side > 0 ? '#1f7f96' : '#0f4a60')), 1.6);
      c.stroke([10, 7], [10, -11], 3, 0.8, metal, 1.8); c.polygon([[10, -14], [13, -7], [10, -4], [7, -7]], (x, y) => ramp(['#ffffff', '#6fe6e0'], (y + 14) / 10), 1.6);
      for (const s of [-1, 1]) {
        c.curve([10, 8], [10 + s * 10, 8], [10 + s * 8, -8], 3, 1, metal, 1.7);
        c.polygon([[10 + s * 8, -12], [10 + s * 10.6, -5], [10 + s * 7.6, -3], [10 + s * 5.4, -5]], (x, y) => ramp(['#ffffff', '#6fe6e0'], (y + 12) / 10), 1.6);
        c.curve([10, 12], [10 + s * 5, 13], [10 + s * 6, 17], 1.8, 0.5, () => rgb('#ffe08a'), 2);
      }
      c.stroke([10, 8], [10, 8], 5.4, 5.4, () => rgb('#ffe08a'), 2.4); c.stroke([10, 8], [10, 8], 3.4, 3.4, () => rgb('#2ff0ff'), 3); c.set(9, 7, rgb('#ffffff'), 3.2);
      c.polygon([[10, 48], [8, 43], [12, 43]], () => rgb('#ffe08a'), 1.8);
      return c.done([10, 28]);
    },
    item_guitar() { // E-Gitarre
      const c = canvas();
      const body = [[6, 21], [2, 19], [0, 23], [2, 28], [0, 33], [2, 40], [9, 43], [16, 41], [19, 34], [16, 29], [18, 22], [15, 19], [11, 24]];
      c.polygon(body, (x, y) => ramp(['#ff5ac0', '#d81e8a', '#6a0f7a'], Math.hypot(x - 5, y - 26) / 20), 2.4);
      body.forEach((q, i) => c.stroke(q, body[(i + 1) % body.length], 1.2, 1.2, () => rgb('#ffffff'), 2.6));
      c.polygon([[7, 26], [12, 25], [14, 32], [14, 39], [8, 39], [5, 33]], () => rgb('#f6f2ff'), 2.9);
      c.stroke([9, 27], [9, -8], 2.8, 2.4, (t) => rgb(Math.floor(t * 17) % 2 ? '#4a2c1c' : '#6b4128'), 2.6);
      for (let i = 0; i < 9; i++) c.stroke([8, 22 - i * 3.2], [10, 22 - i * 3.2], 0.9, 0.9, () => rgb('#e8e2d0'), 3);
      c.polygon([[7, -8], [6, -14], [12, -13], [13, -9], [11, -7]], () => rgb('#d81e8a'), 2.8); for (const y of [-13, -11, -9]) c.stroke([13, y], [14.4, y], 1, 1, () => rgb('#dfe6ee'), 2.4);
      for (const y of [29, 33]) c.stroke([7, y], [11.6, y], 1.8, 1.8, () => rgb('#1a1420'), 3.4); c.stroke([7, 37], [11.6, 37], 1.6, 1.6, () => rgb('#dfe6ee'), 3.4);
      c.stroke([9, 24], [9, 36], 0.9, 0.9, () => rgb('#ffffff'), 3.5);
      for (const [x, y] of [[14.4, 34], [14, 37.4]]) c.stroke([x, y], [x, y], 1.8, 1.8, () => rgb('#ffd84a'), 3.4);
      return c.done([9, 22]);
    },
    item_neonblade() { // Lichtklinge: weißer Kern, farbiger Rand
      const c = canvas();
      c.stroke([8, -12], [8, 23], 5.4, 5.8, (t) => ramp(['#ff4fc4', '#8a5cff', '#35d8ff'], t), 1.8); c.stroke([8, -11], [8, 23], 3.6, 3.8, (t) => ramp(['#ffb8ea', '#cdbcff', '#b4f2ff'], t), 2.4); c.stroke([8, -10], [8, 23], 1.8, 1.8, () => rgb('#ffffff'), 3);
      c.polygon([[4, 23], [12, 23], [13, 26], [11, 28], [5, 28], [3, 26]], () => rgb('#c4ccd8'), 2.8); for (const s of [-1, 1]) c.stroke([8 + s * 4, 25], [8 + s * 7.6, 21], 1.8, 0.8, () => rgb('#8f9aac'), 2.2);
      c.stroke([8, 28], [8, 39], 4, 4, (t, side) => (Math.floor(t * 11) % 3 === 1 ? rgb('#0e1118') : rgb(side > 0 ? '#59637a' : '#363d4e')), 2.4);
      c.stroke([8, 31], [8, 33], 1.4, 1.4, () => rgb('#35d8ff'), 3.2); c.stroke([8, 41], [8, 41], 4.4, 4.4, () => rgb('#c4ccd8'), 2.6);
      return c.done([8, 34]);
    },
    /* Aetheris: Eisweiß, Schwarz und Polarlicht */
    wing_aetheris: () => grandWing(['#ffffff', '#e8f4fb', '#9fd9ee', '#3bd6a4'], 25, '#ffffff'),
    wing_noir: () => grandWing(['#5a6470', '#20262e', '#0c0f14', '#1d6e5c'], 25, '#6dffd0'),
    wing_glass() {
      const c = canvas();
      const shards = [[[1, 14], [14, 0], [40, -4], [22, 9]], [[2, 15], [22, 9], [41, 9], [20, 16]], [[2, 16], [20, 16], [34, 24], [15, 22]], [[2, 17], [14, 21], [22, 35], [8, 25]]];
      shards.forEach((s, i) => {
        c.polygon(s, (x, y) => ramp(['#ffffff', '#cfeefa', '#7fd0f0', '#4be0b0'], Math.hypot(x - 1, y - 14) / 42 + ((x + y) % 5) * 0.03), 1 + i * 0.1);
        s.forEach((q, k) => c.stroke(q, s[(k + 1) % s.length], 1, 0.8, () => rgb('#ffffff'), 1.7));
      });
      return c.done([1, 15]);
    },
    item_aetherblade() {
      const c = canvas();
      c.polygon([[8, -9], [11, -3], [10.6, 20], [5.4, 20], [5, -3]], (x, y) => ramp(['#ffffff', '#dff3fb', '#a9dcf0'], (y + 9) / 29), 1);
      c.stroke([8, -5], [8, 19], 1.1, 1.1, (t) => ramp(['#eafffa', '#4be0b0', '#2f9fd8'], t), 1.7);
      c.polygon([[0, 19], [5, 21], [11, 21], [16, 19], [13, 24], [3, 24]], () => rgb('#1a1e26'), 2);
      c.stroke([8, 22], [8, 22], 3, 3, () => rgb('#6dffd0'), 2.8);
      c.stroke([8, 25], [8, 34], 2.2, 2.2, (t) => rgb(Math.floor(t * 7) % 2 ? '#e8f4fb' : '#20262e'), 1.7);
      c.stroke([8, 36], [8, 36], 3, 3, () => rgb('#dff3fb'), 2.2);
      return c.done([8, 30]);
    },
    item_auroratwin() { // Doppelklinge
      const c = canvas();
      for (const s of [-1, 1]) {
        const y = (v) => 14 + s * v;
        c.curve([8, y(7)], [8 - s * 1, y(18)], [8 + s * 5, y(28)], 4.6, 0.5, (t, side) => ramp(['#2f9fd8', '#4be0b0', '#eafffa'], t + (side > 0 ? 0.2 : 0)), 1);
        c.stroke([5, y(7)], [11, y(7)], 1.8, 1.8, () => rgb('#dff3fb'), 2.2);
      }
      c.stroke([8, 8], [8, 20], 2.4, 2.4, (t) => rgb(Math.floor(t * 6) % 2 ? '#20262e' : '#3a4450'), 1.8);
      return c.done([8, 14]);
    },
    item_iceaxe() {
      const c = canvas();
      c.stroke([9, 1], [9, 36], 2.2, 2, (t, side) => rgb(side > 0 ? '#3a4450' : '#1a1e26'), 1.5);
      c.polygon([[9, 1], [3, -5], [-6, -4], [-9, 4], [-7, 12], [0, 9], [9, 10]], (x, y) => ramp(['#d8f8ff', '#7fd0f0', '#2f7fc0'], (x + 9) / 18), 1.4);
      c.curve([-6, -4], [-11, 4], [-7, 12], 1.6, 1.2, () => rgb('#ffffff'), 1.8);
      c.polygon([[10, 2], [17, 5], [10, 9]], () => rgb('#a9dcf0'), 1.4);
      for (const y of [14, 27, 35]) c.stroke([8, y], [10, y], 1.8, 1.8, () => rgb('#dff3fb'), 2.2);
      return c.done([9, 28]);
    },
    item_moonstaff() {
      const c = canvas();
      c.stroke([9, 10], [9, 38], 2, 2, (t, side) => rgb(side > 0 ? '#e8f4fb' : '#9fb2c0'), 1.5);
      c.curve([13, -7], [-3, -4], [6, 9], 2, 3.4, (t) => ramp(['#ffffff', '#cfe6f2'], t), 1.6);
      c.curve([6, 9], [14, 12], [17, 3], 3.4, 0.6, (t) => ramp(['#cfe6f2', '#ffffff'], t), 1.6);
      c.stroke([10, 1], [10, 1], 4.4, 4.4, (t) => ramp(['#6dffd0', '#eafffa'], t), 2.2);
      for (const y of [13, 24]) c.stroke([7.6, y], [10.4, y], 1.4, 1.4, () => rgb('#20262e'), 2.1);
      return c.done([9, 27]);
    },
    item_book() {
      const c = canvas();
      c.polygon([[0, 6], [16, 6], [16, 27], [0, 27]], () => rgb('#1a1e26'), 4);
      c.polygon([[2, 7], [17, 7], [17, 26], [2, 26]], (x, y) => rgb(y % 2 ? '#e8edf2' : '#cfd8e0'), 2.8);
      for (const [x, y] of [[1, 7], [14, 7], [1, 25], [14, 25]]) c.stroke([x, y], [x + 0.1, y], 2.4, 2.4, () => rgb('#dff3fb'), 4.6);
      for (let i = 0; i < 4; i++) { const a = (i * Math.PI) / 2; c.stroke([8, 16], [8 + Math.cos(a) * 5, 16 + Math.sin(a) * 5], 2.4, 0.5, (t) => ramp(['#eafffa', '#4be0b0'], t), 4.7); }
      return c.done([8, 26]);
    },
    item_fan() {
      const c = canvas();
      for (let i = 0; i < 9; i++) {
        const a = -Math.PI * (0.12 + (i / 8) * 0.76), d = [Math.cos(a), Math.sin(a)];
        c.stroke([9 + d[0] * 6, 24 + d[1] * 6], [9 + d[0] * 23, 24 + d[1] * 23], 2.4, 6.6, (t) => ramp(['#0c0f14', '#20262e', '#3bd6a4', '#eafffa'], t), 0.8 + (i % 2) * 0.3);
        c.stroke([9, 24], [9 + d[0] * 23, 24 + d[1] * 23], 0.9, 0.9, () => rgb('#dff3fb'), 1.6);
      }
      c.stroke([9, 24], [9, 24], 3, 3, () => rgb('#ffffff'), 2);
      return c.done([9, 25]);
    },
    item_umbrella() {
      const c = canvas();
      c.stroke([10, 0], [10, 34], 1.4, 1.4, () => rgb('#20262e'), 1.2);
      c.curve([10, 34], [10, 38], [5, 36], 1.6, 1.4, () => rgb('#7a4a2a'), 1.6);
      c.polygon([[10, -6], [17, -4], [24, 3], [26, 10], [21, 8], [15.5, 10], [10, 8], [4.5, 10], [-1, 8], [-6, 10], [-4, 3], [3, -4]], (x) => (Math.floor((x + 6) / 5.4) % 2 ? rgb('#e8f4fb') : rgb('#20262e')), 5);
      c.stroke([10, -9], [10, -6], 1, 1.4, () => rgb('#6dffd0'), 1.4);
      return c.done([10, 29]);
    },
    item_feather() {
      const c = canvas();
      c.curve([5, 34], [4, 14], [15, -5], 9, 1.2, (t, side) => ramp(['#9fb2c0', '#dff3fb', '#ffffff'], t + (side > 0 ? 0.15 : 0)), 0.9);
      c.curve([4, 38], [3, 14], [15, -5], 1.2, 0.6, () => rgb('#6a7a88'), 1.4);
      for (const [x, y] of [[1, 24], [9, 15], [3, 11]]) c.stroke([x, y], [x - 2, y + 3], 1, 0.6, () => rgb('#4be0b0'), 1.3);
      return c.done([4, 32]);
    },
    item_hammer() {
      const c = canvas();
      c.stroke([10, 8], [10, 38], 2.4, 2.2, (t, side) => rgb(side > 0 ? '#7a5038' : '#4a2e1e'), 1.8);
      c.polygon([[-2, -4], [22, -4], [22, 9], [-2, 9]], (x, y) => ramp(['#5a6470', '#9aa8b4', '#dfe8ee'], (y + 4) / 26 + ((x * 3 + y) % 5) * 0.07), 5);
      for (const x of [1, 18]) c.stroke([x, -4], [x, 9], 2, 2, () => rgb('#20262e'), 5.6);
      c.curve([7, 5], [12, 2], [9, 1], 1, 1, () => rgb('#6dffd0'), 5.8);
      c.stroke([13, 0], [8, 3], 1.2, 1, () => rgb('#6dffd0'), 5.8);
      return c.done([10, 30]);
    },
    item_dagger() {
      const c = canvas();
      c.curve([7, 16], [4, 6], [10, -6], 4.4, 0.5, (t, side) => rgb(side > 0 ? '#f2f8fb' : '#8fa4b2'), 1);
      c.curve([7, 15], [5, 6], [10, -4], 0.9, 0.4, () => rgb('#ff5a5a'), 1.5);
      c.stroke([2, 18], [12, 17], 2.2, 2.2, () => rgb('#20262e'), 2.2);
      c.stroke([7, 20], [7, 29], 2.2, 2, (t) => rgb(Math.floor(t * 6) % 2 ? '#8c2a2a' : '#3a1212'), 1.7);
      c.stroke([7, 31], [7, 31], 2.4, 2.4, () => rgb('#c9d3dc'), 2.2);
      return c.done([7, 25]);
    },
    item_crossbolt() { // gebündelter Blitz
      const c = canvas();
      c.polygon([[13, -8], [3, 12], [8, 12], [2, 34], [16, 7], [10, 7], [17, -8]], (x, y) => ramp(['#ffffff', '#bff0ff', '#4fb6ff'], (y + 8) / 42), 1.6);
      c.stroke([12, -5], [7, 9], 1, 0.8, () => rgb('#ffffff'), 2.4);
      return c.done([8, 20]);
    },
    item_snowglobe() {
      const c = canvas();
      c.stroke([9, 12], [9, 12], 19, 19, (t) => ramp(['#eefaff', '#bfe6f5', '#7fb8d8'], t), 6);
      c.polygon([[9, 4], [14, 13], [12, 13], [15, 18], [3, 18], [6, 13], [4, 13]], (x, y) => ramp(['#6dffd0', '#1f7a5c'], (y - 4) / 14), 6.8);
      for (const [x, y] of [[3, 8], [14, 6], [5, 14], [16, 13], [9, 3]]) c.set(x, y, rgb('#ffffff'), 7.2);
      c.polygon([[1, 20], [17, 20], [19, 27], [-1, 27]], (x, y) => rgb(y < 22 ? '#dff3fb' : '#20262e'), 6);
      return c.done([9, 27]);
    },
    item_spear() {
      const c = canvas();
      c.stroke([6, 9], [6, 36], 1.8, 1.8, (t, side) => rgb(side > 0 ? '#b07c4a' : '#6b4526'), 1.4);
      c.polygon([[6, -1], [9, 6], [6, 10], [3, 6]], (x, y) => ramp(['#ffffff', '#cfd6e2', '#7d8698'], (y + 1) / 11), 1.6);
      c.stroke([6, 0], [6, 8], 0.6, 0.6, () => rgb('#ffffff'), 2.2);
      for (const y of [11, 13]) c.stroke([4.6, y], [7.4, y], 1, 1, () => rgb('#d9b45a'), 2);
      c.stroke([6, 11], [3, 17], 0.8, 0.4, () => rgb('#ff4d5e'), 1.8); // Wimpel
      return c.done([6, 27]);
    },
    item_orb() {
      const c = canvas();
      c.stroke([7, 15], [7, 33], 2, 1.6, (t, side) => rgb(side > 0 ? '#3c3460' : '#1e1a33'), 1.4);
      c.curve([3, 13], [7, 10], [11, 13], 1.2, 1.2, () => rgb('#d9b45a'), 1.8);
      c.stroke([7, 8], [7, 8], 9, 9, (t) => ramp(['#e8fbff', '#7fdcff', '#3a5cff'], t), 1.8);
      c.stroke([5, 6], [5, 6], 2.6, 2.6, () => rgb('#ffffff'), 2.4);
      c.set(9, 10, rgb('#b8f0ff'), 2.4);
      return c.done([7, 26]);
    },
    item_blossom() {
      const c = canvas();
      const bark = (t, side) => rgb(side > 0 ? '#7a5038' : '#4a2e1e');
      c.curve([6, 35], [5, 22], [9, 8], 1.6, 0.9, bark, 1.2);
      c.curve([6, 22], [2, 17], [0, 12], 1, 0.6, bark, 1.4);
      const flower = (x, y, s) => {
        for (let i = 0; i < 5; i++) {
          const a = (Math.PI * 2 * i) / 5;
          c.stroke([x + Math.cos(a) * s, y + Math.sin(a) * s], [x + Math.cos(a) * s, y + Math.sin(a) * s], s * 1.4, s * 1.4, () => rgb('#ffc2dc'), 2);
        }
        c.set(x, y, rgb('#ff6fa8'), 2.4);
      };
      flower(9, 7, 1.6); flower(1, 11, 1.4); flower(7, 14, 1.2); flower(11, 12, 1);
      return c.done([6, 28]);
    },
  };

  const cache = new Map();
  function sprite(id) {
    if (!Object.hasOwn(DESIGNS, id)) return null;
    if (!cache.has(id)) cache.set(id, DESIGNS[id]());
    return cache.get(id);
  }

  const api = { SIZE, sprite };
  if (typeof module !== 'undefined') module.exports = api;
  else root.WSprites = api;
})(this);
