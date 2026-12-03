/* Eigene Voxel-Modelle (Hüte, Rucksäcke, Gesichter) und Emote-Posen. Reine Daten, läuft auch in test/check.js.
   Maßeinheit der Modelle: halbe Skin-Pixel. Der Kopf reicht von -8 bis 8, vorne ist +z. */
(function (root) {
  'use strict';

  const rgb = (hex) => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16));

  function build(draw) {
    const cells = new Map();
    /* Quader von (x0,y0,z0) bis vor (x1,y1,z1); color: '#rrggbb' oder Funktion(x,y,z) */
    const box = (x0, y0, z0, x1, y1, z1, color) => {
      for (let x = x0; x < x1; x++) for (let y = y0; y < y1; y++) for (let z = z0; z < z1; z++) {
        const hex = typeof color === 'function' ? color(x, y, z) : color;
        if (hex) cells.set(`${x},${y},${z}`, rgb(hex));
      }
    };
    /* Hohle Kappe, die über den Kopf passt */
    const cap = (bottom, top, color, r = 9) => box(-r, bottom, -r, r, top, r, (x, y, z) => (y >= 8 || x === -r || x === r - 1 || z === -r || z === r - 1 ? (typeof color === 'function' ? color(x, y, z) : color) : null));
    const mirror = (x0, y0, z0, x1, y1, z1, color) => { box(x0, y0, z0, x1, y1, z1, color); box(-x1, y0, z0, -x0, y1, z1, color); };
    draw({ box, cap, mirror });
    return cells;
  }

  const speckle = (a, b, n = 5) => (x, y, z) => ((((x * 7 + y * 13 + z * 5) % n) + n) % n === 0 ? b : a);

  /* ---------- Hüte ---------- */
  const HATS = {
    pumpkinwitch: ({ box, cap }) => {
      cap(2, 10, (x) => (((x % 5) + 5) % 5 === 0 ? '#d9650f' : '#ff9a1f'));
      box(-13, 10, -13, 13, 12, 13, speckle('#3c4a78', '#566796'));
      for (let i = 0; i < 6; i++) box(-8 + i, 12 + i * 2, -8 + i * 2, 8 - i, 14 + i * 2, 8 - i, i === 0 ? '#c9a23a' : speckle('#475788', '#33406a'));
    },
    voidcap: ({ box, cap }) => {
      cap(4, 12, speckle('#1b1424', '#3b2158'));
      box(-8, 5, 9, 8, 7, 17, speckle('#6d28b8', '#8b3fe0'));
      box(-3, 12, -3, 3, 13, 3, '#9a4dff');
    },
    limeslime: ({ box, cap }) => {
      cap(3, 11, speckle('#18c98a', '#3ff0b0'));
      box(-4, 11, -4, 4, 18, 4, speckle('#14b87e', '#35e6a8'));
      box(-4, 15, 4, 4, 18, 11, '#2fe3a2');
      mirror4(box);
    },
    springfruit: ({ box, cap }) => {
      cap(5, 8, '#e8a81c');
      box(-9, 8, -9, 9, 15, 9, speckle('#59c92c', '#7fe044'));
      box(-1, 15, -1, 1, 20, 1, '#3f8a1c');
      box(-7, 19, -2, 7, 20, 2, speckle('#6fd13a', '#4aa824'));
      box(-14, 6, -4, -9, 10, 5, '#ffd531');
    },
    halo: ({ box }) => box(-9, 14, -9, 9, 16, 9, (x, y, z) => { const r = Math.hypot(x + 0.5, z + 0.5); return r > 6 && r < 8.8 ? (y === 15 ? '#fff6a8' : '#ffd21f') : null; }),
    stoneguard: ({ box, cap }) => {
      cap(3, 8, speckle('#2c2629', '#463c40'));
      box(-10, 8, -10, 10, 10, 10, '#e58aa6');
      box(-9, 10, -9, 9, 16, 9, speckle('#3a3438', '#201c1f', 4));
      for (let x = -7; x < 8; x += 5) box(x, 16, -6, x + 2, 17, 6, '#595055');
    },
    desertmask: ({ box }) => {
      box(-11, -3, 8, 11, 3, 10, speckle('#6a4326', '#845836'));
      box(-13, -9, 7, -10, 11, 10, speckle('#35d9d0', '#8ffff2'));
      box(-7, -1, 10, -3, 2, 11, '#f2e9d8');
      box(3, -1, 10, 7, 2, 11, '#f2e9d8');
    },
    deepsea: ({ box, cap }) => {
      cap(-4, 12, (x, y, z) => (z === 8 && Math.abs(x + 0.5) < 6 && y < 6 ? null : speckle('#2c2760', '#443b8a')(x, y, z)));
      box(-14, -6, 2, -10, 0, 6, '#ffd23f');
      box(-12, 0, 3, -10, 4, 5, '#ffe680');
    },
    bearcap: ({ box, cap, mirror }) => {
      cap(3, 11, speckle('#9a6a4a', '#b07d5a'));
      mirror(4, 11, -2, 9, 16, 2, '#8a5a3c');
      mirror(5, 12, 2, 8, 15, 3, '#d9a98a');
      box(-4, 3, 9, 4, 7, 12, '#d9b090');
      box(-1, 5, 12, 1, 7, 13, '#2b1a10');
    },
    rustplate: ({ box, cap, mirror }) => {
      cap(0, 11, (x, y) => (y % 4 === 0 ? '#6e4a3c' : speckle('#b5826c', '#9c6c58')(x, y, 0)));
      box(-2, 11, -9, 2, 14, 9, '#c9977f');
      mirror(9, 0, -4, 12, 8, 4, '#8a5c4a');
    },
    capybara: ({ box }) => {
      box(-7, 8, -9, 7, 16, 5, speckle('#d9a94f', '#c49440'));
      box(-5, 12, 3, 5, 20, 12, speckle('#e6b95c', '#cf9f48'));
      box(-4, 12, 12, 4, 16, 14, '#a8844c');
      box(-6, 20, 4, -3, 22, 7, '#8a6830');
      box(3, 20, 4, 6, 22, 7, '#8a6830');
      box(-5, 17, 12, -3, 18, 13, '#1c1208');
      box(3, 17, 12, 5, 18, 13, '#1c1208');
    },
    chicken: ({ box, mirror }) => {
      box(-7, 8, -8, 7, 17, 6, speckle('#ffffff', '#e8ecf2'));
      box(-4, 13, 4, 4, 23, 11, '#fdfdfd');
      box(-3, 15, 11, 3, 18, 15, '#ff9d1f');
      box(-1, 23, 5, 1, 27, 9, '#ff3b30');
      box(-2, 12, 11, 2, 15, 12, '#e0261c');
      mirror(2, 19, 11, 4, 21, 12, '#14100e');
      mirror(7, 10, -5, 9, 15, 3, '#e4e8ee');
    },
    frogking: ({ box, cap, mirror }) => {
      cap(2, 9, speckle('#c8d86a', '#b5c658'));
      box(-9, 9, -9, 9, 14, 9, speckle('#4ea32e', '#3d8a22'));
      mirror(3, 14, 3, 9, 20, 9, '#58b534');
      mirror(4, 15, 9, 8, 19, 10, '#1c1c1c');
      box(-6, 10, 9, 6, 11, 10, '#1f5212');
    },
    sheep: ({ box, cap, mirror }) => {
      cap(3, 12, speckle('#f4f4f1', '#dcdcd6', 4));
      box(-6, -1, 9, 6, 8, 11, (x, y) => (y > 5 ? '#e9e9e5' : '#b9977e'));
      box(-2, 0, 11, 2, 2, 12, '#e8a4a4');
      mirror(2, 3, 11, 5, 5, 12, '#ffffff');
      mirror(2, 3, 12, 3, 5, 13, '#15100c');
      mirror(9, 4, 4, 15, 7, 7, '#efefea');
    },
    crown: ({ box }) => {
      // Goldreif mit Zacken, vorne ein roter, seitlich blaue Steine
      const shell = (x, z) => x === -9 || x === 8 || z === -9 || z === 8;
      box(-9, 8, -9, 9, 11, 9, (x, y, z) => (shell(x, z) ? (y === 8 ? '#b8860b' : speckle('#ffd21f', '#ffe680', 4)(x, y, z)) : null));
      box(-9, 11, -9, 9, 15, 9, (x, y, z) => (shell(x, z) && ((((x + z) % 4) + 4) % 4 === 0) && y < 15 - Math.abs(((x + z) % 2)) ? '#ffd21f' : null));
      box(-1, 9, 8, 1, 11, 9, '#e0261c');
      box(-9, 9, -1, -8, 11, 1, '#3f7dff');
      box(8, 9, -1, 9, 11, 1, '#3f7dff');
    },
    wizard: ({ box }) => {
      box(-13, 8, -13, 13, 9, 13, (x, y, z) => (Math.hypot(x + 0.5, z + 0.5) < 13 ? '#3b2a7a' : null));
      for (let i = 0; i < 9; i++) {
        const r = 8.5 - i * 0.9, lean = i * 0.6;
        box(-9, 9 + i * 2, -9, 9, 11 + i * 2, 9, (x, y, z) => (Math.hypot(x + 0.5, z + 0.5 + lean) < r
          ? ((((x * 3 + y * 5 + z * 7) % 23) + 23) % 23 === 0 ? '#ffe14d' : speckle('#4b36a0', '#5a44b8')(x, y, z)) : null));
      }
      box(-1, 27, -6, 1, 29, -4, '#ffe14d');
    },
    mushroom: ({ box }) => {
      // Rote Kappe mit weißen Punkten, darunter ein heller Rand
      box(-12, 8, -12, 12, 15, 12, (x, y, z) => {
        const d = ((x + 0.5) ** 2 + (z + 0.5) ** 2) / 144 + ((y - 8) ** 2) / 49;
        if (d >= 1) return null;
        if (y === 8) return '#f2e6d0';
        return (Math.floor((x + 20) / 4) + Math.floor((z + 20) / 4) * 3 + y) % 5 === 0 ? '#ffffff' : '#e0261c';
      });
    },
    headphones: ({ box, mirror }) => {
      // Bügel über den Kopf, große Muscheln an den Ohren
      box(-11, 8, -2, 11, 19, 2, (x, y) => { const r = Math.hypot(x + 0.5, y - 7.5); return r > 9.4 && r < 11 && y >= 6 ? '#1b1b1f' : null; });
      mirror(8, -2, -4, 12, 6, 4, (x, y) => (Math.abs(x) >= 11 ? '#ff3b6b' : '#26262c'));
    },
    cowboy: ({ box }) => {
      box(-15, 8, -15, 15, 10, 15, (x, y, z) => { const r = Math.hypot(x + 0.5, z + 0.5); return r < 15 && (y === 8 || r > 12.5) ? speckle('#7a4a24', '#8c5830')(x, y, z) : null; });
      box(-8, 10, -8, 8, 16, 8, (x, y, z) => (y === 10 ? '#2b1a10' : y === 15 && Math.abs(x + 0.5) < 2 ? '#6a3e1c' : speckle('#8c5830', '#9c6538')(x, y, z)));
    },
    astronaut: ({ box }) => {
      // Weißer Helm um den ganzen Kopf, dunkles Visier vorne mit Lichtreflex
      box(-10, -9, -10, 10, 11, 10, (x, y, z) => {
        const shell = x === -10 || x === 9 || y === 10 || z === -10 || z === 9;
        if (!shell) return null;
        if (z === 9 && Math.abs(x + 0.5) < 8 && y > -5 && y < 7) return x > 2 && y > 3 ? '#9fc4ff' : '#16213f';
        return y === -9 || y === -8 ? '#c9ced8' : speckle('#f4f6fa', '#dfe3ea')(x, y, z);
      });
    },
  };
  function mirror4(box) { box(-6, 8, 9, -3, 11, 10, '#0d3b2a'); box(3, 8, 9, 6, 11, 10, '#0d3b2a'); }

  /* ---------- Rucksäcke: x -8..8, y -10..10, nach hinten (-z) ---------- */
  const pack = (body, trim, motif) => ({ box }) => {
    const face = (x, y) => motif(x + 0.5, y + 0.5) ?? (typeof body === 'function' ? body(x, y, 0) : body);
    box(-8, -10, -8, 8, 10, 0, (x, y, z) => (z === -8 ? face(-x - 1, y) : typeof body === 'function' ? body(x, y, z) : body));
    box(-7, -9, -11, 7, 0, -8, (x, y, z) => (y === -1 ? trim : z === -11 ? face(-x - 1, y) : typeof body === 'function' ? body(x, y, z) : body));
    box(-6, 10, -6, 6, 12, -2, trim);
    box(-9, -6, -6, -8, 4, -2, trim);
    box(8, -6, -6, 9, 4, -2, trim);
    for (const x of [-6, 5]) box(x, -4, -12, x + 1, -1, -11, '#c9ced8');
  };
  const gem = (x, y, cx, cy, r) => Math.abs(x - cx) + Math.abs(y - cy) < r;
  const camo = (x, y, z) => ['#2f5a24', '#4f8a34', '#8aa04a', '#1f3a18'][Math.abs(Math.floor(Math.sin(Math.floor((x + z) / 3) * 12.9 + Math.floor(y / 3) * 78.2) * 43758)) % 4];
  const PACKS = {
    pack_silver: pack('#101014', '#e6e8ee', (x, y) => (gem(x, y, 0, 4, 4.5) && !gem(x, y, 0, 4, 2) ? '#eef0f6' : gem(x, y, -4, -5, 2.5) || gem(x, y, 4, -5, 2.5) || gem(x, y, 0, 4, 1) ? '#8fb8ff' : null)),
    pack_moon: pack('#15152e', '#8f96c9', (x, y) => (Math.hypot(x, y - 3) < 5 && Math.hypot(x - 2.4, y - 4.4) > 4.2 ? '#fff4c2' : gem(x, y, -4, -5, 1.5) || gem(x, y, 4, -4, 1.5) ? '#ffffff' : null)),
    pack_bolt: pack('#1b2f7a', '#0f1a45', (x, y) => { const edge = y > 3 ? x - (y - 3) * 0.5 : x + (3 - y) * 0.55 - 2; return Math.abs(edge) < 2 && y < 8 && y > -6 ? '#ffd23f' : null; }),
    pack_signal: pack('#d9262c', '#8f1318', (x, y) => { const d = x + y; return (d > -1 && d < 3) || (d > 5 && d < 7) ? '#ffffff' : null; }),
    pack_flame: pack('#151110', '#ff7a1f', (x, y) => { const wide = y < 0 ? Math.sqrt(Math.max(0, 28 - y * y)) : (9 - y) * 0.6; const lean = y > 2 ? (y - 2) * 0.35 : 0; return y > -6 && y < 9 && Math.abs(x - lean) < wide ? (Math.abs(x) < wide * 0.45 && y < 1 ? '#ffe14d' : '#ff7a1f') : null; }),
    pack_jungle: pack(camo, '#1f3a18', (x, y) => (y > -1 && y < 8 && Math.abs(x) < (8 - y) * 0.85 ? (y > 4 ? '#ffffff' : '#c9b27a') : null)),
    pack_star: pack('#101a3a', '#ffd23f', (x, y) => { const a = Math.atan2(y - 1, x), r = Math.hypot(x, y - 1); return r < 2.6 + 3.2 * Math.pow(Math.abs(Math.cos(a * 2.5)), 6) ? '#ffd23f' : null; }),
    pack_saturn: pack('#0b0b0f', '#e8e8e8', (x, y) => { const ring = Math.abs(x * x / 49 + ((y - 2) * 2.6) ** 2 / 49 - 1) < 0.22; return Math.hypot(x, y - 2) < 3.3 || (ring && !(Math.hypot(x, y - 2) < 3.3)) ? '#f2f2f2' : null; }),
    pack_heart: pack('#f2f2f2', '#ff3b6b', (x, y) => { const u = x / 5.5, v = (y - 1) / 5.5; return u * u + (v - Math.sqrt(Math.abs(u)) * 0.8) ** 2 < 1 ? '#ff3b6b' : null; }),
    pack_zigzag: pack((x, y) => ((((y + Math.abs(((x % 8) + 8) % 8 - 4)) % 6) + 6) % 6 < 3 ? '#f2f2f2' : '#101010'), '#bfc3cc', () => null),
  };

  /* ---------- Emotionen: Gesicht und Symbol über dem Kopf ---------- */
  const FACE = (eyes, mouth, brows) => ({ box, mirror }) => {
    box(-8, -7, 8, 8, 3, 9, '#deac86'); // Gesicht überdecken
    eyes({ box, mirror });
    mouth({ box, mirror });
    brows?.({ box, mirror });
  };
  const openEyes = ({ mirror }) => { mirror(2, -2, 9, 6, 1, 10, '#ffffff'); mirror(2, -2, 10, 4, 0, 11, '#2b4a8a'); };
  const MOODS = {
    mood_happy: FACE(({ mirror }) => { mirror(2, 0, 9, 6, 1, 10, '#2b1a10'); mirror(2, -1, 9, 3, 0, 10, '#2b1a10'); mirror(5, -1, 9, 6, 0, 10, '#2b1a10'); }, ({ box, mirror }) => { box(-3, -6, 9, 3, -4, 10, '#7a2a24'); mirror(3, -5, 9, 5, -3, 10, '#7a2a24'); }),
    mood_angry: FACE(openEyes, ({ box, mirror }) => { box(-3, -5, 9, 3, -4, 10, '#4a1a14'); mirror(3, -6, 9, 4, -5, 10, '#4a1a14'); }, ({ mirror }) => { mirror(1, 1, 10, 3, 2, 11, '#2b1a10'); mirror(3, 2, 10, 5, 3, 11, '#2b1a10'); mirror(5, 3, 10, 7, 4, 11, '#2b1a10'); }),
    mood_sad: FACE(openEyes, ({ box, mirror }) => { box(-3, -5, 9, 3, -4, 10, '#6a3028'); mirror(3, -7, 9, 4, -5, 10, '#6a3028'); }, ({ box }) => box(-5, -7, 10, -3, -2, 11, '#4db8ff')),
    mood_love: FACE(({ mirror }) => { mirror(2, -1, 9, 6, 1, 10, '#ff3b6b'); mirror(3, -2, 9, 5, -1, 10, '#ff3b6b'); mirror(2, 1, 9, 3, 2, 10, '#ff3b6b'); mirror(5, 1, 9, 6, 2, 10, '#ff3b6b'); }, ({ box }) => box(-2, -5, 9, 2, -4, 10, '#a83a44')),
    mood_wow: FACE(({ mirror }) => { mirror(2, -2, 9, 6, 2, 10, '#ffffff'); mirror(3, -1, 10, 5, 1, 11, '#14100e'); }, ({ box }) => box(-2, -7, 9, 2, -3, 10, '#3a0f0c')),
    mood_cool: FACE(({ box, mirror }) => { mirror(1, -2, 9, 7, 2, 11, '#08080c'); box(-1, 0, 9, 1, 1, 11, '#08080c'); mirror(4, 0, 11, 6, 1, 12, '#8fd8ff'); }, ({ box }) => box(0, -5, 9, 4, -4, 10, '#6a3028')),
  };
  const heart = (hex) => ({ box }) => { box(-5, 2, 0, -1, 5, 2, hex); box(1, 2, 0, 5, 5, 2, hex); box(-5, 0, 0, 5, 2, 2, hex); box(-3, -2, 0, 3, 0, 2, hex); box(-1, -4, 0, 1, -2, 2, hex); };
  const ICONS = {
    mood_happy: ({ box }) => box(-5, -5, 0, 5, 5, 2, (x, y) => { const r = Math.hypot(x + 0.5, y + 0.5); return r < 5 ? ((y === 1 && Math.abs(x + 0.5) > 1) || (y < -1 && r < 3.6) ? '#5a3a00' : '#ffd23f') : null; }),
    mood_angry: ({ box }) => { box(-5, -1, 0, -1, 1, 2, '#ff2d20'); box(1, -1, 0, 5, 1, 2, '#ff2d20'); box(-1, 1, 0, 1, 5, 2, '#ff2d20'); box(-1, -5, 0, 1, -1, 2, '#ff2d20'); },
    mood_sad: ({ box }) => { box(-2, -4, 0, 2, 0, 2, '#4db8ff'); box(-1, 0, 0, 1, 4, 2, '#8fd2ff'); },
    mood_love: heart('#ff3b6b'),
    mood_wow: ({ box }) => { box(-1, -1, 0, 1, 6, 2, '#ffe14d'); box(-1, -5, 0, 1, -3, 2, '#ffe14d'); },
    mood_cool: ({ box }) => { box(-1, -5, 0, 1, 5, 2, '#4dd2ff'); box(-5, -1, 0, 5, 1, 2, '#4dd2ff'); box(-2, -2, 0, 2, 2, 2, '#ffffff'); },
  };

  /* ---------- Posen ---------- */
  const rest = (t, walking) => {
    const step = walking ? Math.sin(t * 6) * 0.65 : 0;
    const breathe = Math.sin(t * 1.7) * 0.05;
    return { x: 0, y: 0, spin: 0, lean: 0, head: [Math.sin(t * 0.9) * 0.035, Math.sin(t * 0.6) * 0.14, 0], armR: [step, -0.04 - breathe], armL: [-step, 0.04 + breathe], legR: [-step, 0], legL: [step, 0] };
  };
  const { sin, cos, abs, sign, floor, PI } = Math;
  const EMOTES = {
    floss: (t) => { const s = sin(t * 8), f = sign(cos(t * 8)); return { x: -s * 1.8, lean: s * 0.12, armR: [f * 0.55, s * 0.9 - 0.15], armL: [f * 0.55, s * 0.9 + 0.15], legR: [0, s * 0.12], legL: [0, s * 0.12] }; },
    dab: (t) => { const k = Math.min(1, abs(sin(t * 2)) * 1.6); return { lean: -0.14 * k, head: [0.55 * k, -0.5 * k, 0], armR: [-1.9 * k, 1.1 * k], armL: [-0.2 * k, 2.1 * k] }; },
    wave: (t) => ({ armR: [0, -2.6 + sin(t * 9) * 0.45], head: [0, 0.2, sin(t * 4.5) * 0.12], lean: -0.05 }),
    robot: (t) => { const q = floor(t * 4) / 4; const s = sin(q * 5), c = cos(q * 5); return { spin: s * 0.35, head: [0, c * 0.6, 0], armR: [s > 0 ? -1.57 : 0, -0.1], armL: [c > 0 ? -1.57 : 0, 0.1], legR: [c * 0.2, 0], legL: [-c * 0.2, 0] }; },
    spin: (t) => ({ spin: t * 7, y: abs(sin(t * 7)) * 0.8, armR: [0, -1.55], armL: [0, 1.55] }),
    flex: (t) => { const p = sin(t * 5) * 0.28; return { armR: [-0.1, -2.15 - p], armL: [-0.1, 2.15 + p], lean: sin(t * 2.5) * 0.08, legR: [0, -0.14], legL: [0, 0.14] }; },
    clap: (t) => { const c = abs(sin(t * 7)); return { armR: [-1.5, 0.45 - c * 0.55], armL: [-1.5, -0.45 + c * 0.55], y: abs(sin(t * 3.5)) * 0.5, head: [-0.1, 0, 0] }; },
    disco: (t) => { const up = floor(t * 2) % 2 === 0; return { x: up ? 1 : -1, spin: up ? -0.3 : 0.3, lean: up ? 0.1 : -0.1, armR: [0, up ? -2.5 : -0.5], armL: [0, up ? 0.5 : 2.5], legR: [0, up ? -0.18 : 0], legL: [0, up ? 0 : 0.18] }; },
    jacks: (t) => { const k = abs(sin(t * 5)); return { y: k * 2.6, armR: [0, -0.2 - k * 2.5], armL: [0, 0.2 + k * 2.5], legR: [0, -k * 0.42], legL: [0, k * 0.42] }; },
    kicks: (t) => { const s = sin(t * 7); return { y: abs(s) * 0.9, armR: [-1.35, 0.55], armL: [-1.35, -0.55], legR: [-Math.max(0, s) * 1.35, 0], legL: [-Math.max(0, -s) * 1.35, 0], lean: s * 0.05 }; },
    mood_happy: (t) => ({ y: abs(sin(t * 6)) * 2.2, armR: [0, -2.4 - sin(t * 12) * 0.2], armL: [0, 2.4 + sin(t * 12) * 0.2] }),
    mood_angry: (t) => ({ x: sin(t * 34) * 0.35, head: [0.18, sin(t * 17) * 0.12, 0], armR: [-0.25, -0.38], armL: [-0.25, 0.38], legR: [sin(t * 9) * 0.25, 0] }),
    mood_sad: (t) => ({ lean: sin(t * 1.2) * 0.04, head: [0.45 + sin(t * 2.4) * 0.05, 0, 0], armR: [-0.12, 0.02], armL: [-0.12, -0.02] }),
    mood_love: (t) => ({ x: sin(t * 2.2) * 1.4, lean: sin(t * 2.2) * 0.14, head: [0, 0, sin(t * 2.2) * 0.22], armR: [-1.25, 0.5], armL: [-1.25, -0.5] }),
    mood_wow: (t) => ({ y: Math.max(0, sin(t * 3 % PI * 2)) * 1.6, head: [-0.25, 0, 0], armR: [-0.5, -1.7], armL: [-0.5, 1.7] }),
    mood_cool: (t) => ({ head: [-0.08, sin(t * 1.4) * 0.35, 0.06], armR: [-1.1, 0.85], armL: [-0.95, -0.85], lean: 0.05, legL: [0, 0.14] }),
  };

  /* Emote hat Vorrang vor Emotion; sonst Ruhehaltung (mit Trail: Laufen) */
  function pose(emote, mood, t, walking) {
    const active = EMOTES[emote] ?? EMOTES[mood];
    return active ? { ...rest(t, false), ...active(t) } : rest(t, walking);
  }

  const MODELS = { ...HATS, ...PACKS, ...MOODS };
  const cache = new Map();
  const make = (key, draw) => { if (!cache.has(key)) cache.set(key, build(draw)); return cache.get(key); };
  const voxels = (id) => (Object.hasOwn(MODELS, id) ? make(id, MODELS[id]) : null);
  const icon = (id) => (Object.hasOwn(ICONS, id) ? make(`icon:${id}`, ICONS[id]) : null);

  const api = { voxels, icon, pose, HATS: Object.keys(HATS), PACKS: Object.keys(PACKS), MOODS: Object.keys(MOODS), DANCES: Object.keys(EMOTES).filter((id) => !id.startsWith('mood_')) };
  if (typeof module !== 'undefined') module.exports = api;
  else root.WModels = api;
})(this);
