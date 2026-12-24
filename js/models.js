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


  /* Hüte und Rucksäcke: Blockmodelle mit Textur in js/rigs.js */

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
    salute: (t) => ({ armR: [-2.55, 0.6 + sin(t * 2) * 0.03], armL: [0, 0.05], head: [-0.06, 0, 0], lean: -0.03 }),
    shuffle: (t) => { const s = sin(t * 9); return { y: abs(s) * 0.5, x: s * 0.6, lean: s * 0.04, armR: [-0.6, -0.3 + s * 0.2], armL: [-0.6, 0.3 + s * 0.2], legR: [0, -Math.max(0, s) * 0.5], legL: [0, Math.max(0, -s) * 0.5] }; },
    headbang: (t) => { const b = sin(t * 12); return { head: [0.35 + b * 0.35, 0, 0], lean: 0.08 + b * 0.06, armR: [-0.4, -0.2], armL: [-0.4, 0.2] }; },
    zombie: (t) => { const s = sin(t * 1.5); return { x: s * 0.4, spin: s * 0.15, head: [0.15, s * 0.25, s * 0.1], armR: [-1.57, -0.05], armL: [-1.57, 0.05], legR: [sin(t * 3) * 0.3, 0], legL: [-sin(t * 3) * 0.3, 0] }; },
    airguitar: (t) => { const k = abs(sin(t * 7)); return { y: k * 0.4, lean: 0.12, head: [0.2 + k * 0.2, 0.2, 0], armR: [-0.8 + sin(t * 14) * 0.25, -0.3], armL: [-1.2, 0.9], legR: [0, -0.15], legL: [0, 0.15] }; },
    bow: (t) => { const k = Math.min(1, abs(sin(t * 1.6)) * 1.4); return { lean: 0.5 * k, head: [0.3 * k, 0, 0], armR: [0.3 * k, -0.05], armL: [0.3 * k, 0.05] }; },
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

  /* Ohren und Tuch wie in der Mod (Cosmetics.java) */
  const ears = (height, outer, inner, tip) => ({ box }) => {
    for (const cx of [-5, 5]) for (let k = 0; k < height; k++) {
      const half = Math.max(0, 3 - Math.floor((k * 3) / height));
      box(cx - half, 8 + k, -1, cx + half + 1, 9 + k, 1, k >= height - 2 && tip ? tip : outer);
      if (k < height - 2 && half) box(cx - half + 1, 8 + k, 1, cx + half, 9 + k, 2, inner);
    }
  };
  const HEAD = {
    catears: ears(5, '#34343a', '#ff9fb5'), foxears: ears(7, '#e0782a', '#f3e3d0', '#2b1a10'),
    bandana: ({ box }) => {
      box(-11, 3, -11, 11, 7, 11, (x, y, z) => (x !== -11 && x !== 10 && z !== -11 && z !== 10 ? null : (x + 2 * y + z + 66) % 6 === 0 ? '#f4f4f4' : '#d92c3a'));
      box(-2, 3, -14, 2, 7, -11, '#b5202c');
      box(-4, -1, -15, -1, 3, -13, '#d92c3a');
      box(1, -2, -15, 4, 2, -13, '#d92c3a');
    },
  };
  const MODELS = { ...MOODS, ...HEAD };
  const cache = new Map();
  const make = (key, draw) => { if (!cache.has(key)) cache.set(key, build(draw)); return cache.get(key); };
  const voxels = (id) => (Object.hasOwn(MODELS, id) ? make(id, MODELS[id]) : null);
  const icon = (id) => (Object.hasOwn(ICONS, id) ? make(`icon:${id}`, ICONS[id]) : null);

  const api = { voxels, icon, pose, MOODS: Object.keys(MOODS), DANCES: Object.keys(EMOTES).filter((id) => !id.startsWith('mood_')) };
  if (typeof module !== 'undefined') module.exports = api;
  else root.WModels = api;
})(this);
