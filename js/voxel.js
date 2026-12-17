/* Eigener kleiner WebGL-Renderer für texturierte Blockmodelle. Alle Texturen werden hier selbst gemalt.
   Ein gemeinsamer GL-Kontext zeichnet jede <canvas data-view="…"> und kopiert das Bild hinein. */
(function () {
  'use strict';

  /* ---------- Mathematik (Matrizen spaltenweise) ---------- */

  const mul = (a, b) => {
    const o = new Float32Array(16);
    for (let c = 0; c < 4; c++) for (let r = 0; r < 4; r++) o[c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1] + a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3];
    return o;
  };
  const chain = (...m) => m.reduce(mul);
  const move = (x, y, z) => new Float32Array([1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, x, y, z, 1]);
  const rotX = (a) => new Float32Array([1, 0, 0, 0, 0, Math.cos(a), Math.sin(a), 0, 0, -Math.sin(a), Math.cos(a), 0, 0, 0, 0, 1]);
  const rotY = (a) => new Float32Array([Math.cos(a), 0, -Math.sin(a), 0, 0, 1, 0, 0, Math.sin(a), 0, Math.cos(a), 0, 0, 0, 0, 1]);
  const rotZ = (a) => new Float32Array([Math.cos(a), Math.sin(a), 0, 0, -Math.sin(a), Math.cos(a), 0, 0, 0, 0, 1, 0, 0, 0, 0, 1]);
  const around = (x, y, z, m) => chain(move(x, y, z), m, move(-x, -y, -z));
  const IDENTITY = move(0, 0, 0);
  const perspective = (fov, aspect, near, far) => {
    const f = 1 / Math.tan(fov / 2);
    return new Float32Array([f / aspect, 0, 0, 0, 0, f, 0, 0, 0, 0, (far + near) / (near - far), -1, 0, 0, (2 * far * near) / (near - far), 0]);
  };
  const lookAt = (eye, target) => {
    const norm = (v) => { const l = Math.hypot(...v) || 1; return v.map((n) => n / l); };
    const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
    const dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    const z = norm([eye[0] - target[0], eye[1] - target[1], eye[2] - target[2]]);
    const x = norm(cross([0, 1, 0], z));
    const y = cross(z, x);
    return new Float32Array([x[0], y[0], z[0], 0, x[1], y[1], z[1], 0, x[2], y[2], z[2], 0, -dot(x, eye), -dot(y, eye), -dot(z, eye), 1]);
  };

  /* ---------- Pixel-Texturen ---------- */

  function random(seed) {
    let s = seed % 2147483647 || 1;
    return () => (s = (s * 16807) % 2147483647) / 2147483647;
  }

  function paint(width, height, draw) {
    const canvas = document.createElement('canvas');
    canvas.width = width;
    canvas.height = height;
    const ctx = canvas.getContext('2d');
    /* px(x, y, Helligkeit 0..255, Farbfaktoren) */
    draw((x, y, v, [r, g, b] = [1, 1, 1]) => { ctx.fillStyle = `rgb(${(v * r) | 0},${(v * g) | 0},${(v * b) | 0})`; ctx.fillRect(x, y, 1, 1); }, ctx);
    return canvas;
  }

  const TILE = { grassTop: 0, grassSide: 1, dirt: 2, stone: 3, planks: 4, logSide: 5, logTop: 6, leaves: 7, water: 8, lantern: 9, sand: 10, cobble: 11, white: 12, roof: 13 };

  function paintAtlas() {
    const rnd = random(11);
    const jitter = (base, range) => base + (rnd() - 0.5) * range;
    return paint(64, 64, (px) => {
      const TINT = {
        grass: [0.55, 1.05, 0.36], dirt: [1.45, 1, 0.66], stone: [0.98, 1, 1.06], planks: [1.4, 1.04, 0.62], log: [1.4, 1.02, 0.7],
        leaves: [0.5, 1.1, 0.4], water: [0.5, 1.5, 3], sand: [1.14, 1.04, 0.74], roof: [2.5, 0.85, 0.7],
      };
      const tile = (index, fn, tint) => {
        const ox = (index % 4) * 16, oy = Math.floor(index / 4) * 16;
        for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
          const v = fn(x, y);
          if (v !== null) px(ox + x, oy + y, v, typeof tint === 'function' ? tint(x, y, v) : tint);
        }
      };
      const ragged = Array.from({ length: 16 }, () => 2 + Math.floor(rnd() * 4));
      const dirt = () => (rnd() > 0.9 ? jitter(98, 20) : jitter(64, 28));
      tile(TILE.grassTop, () => (rnd() > 0.85 ? jitter(208, 30) : jitter(168, 38)), TINT.grass);
      tile(TILE.grassSide, (x, y) => (y < ragged[x] ? jitter(y === ragged[x] - 1 ? 128 : 166, 30) : dirt()), (x, y) => (y < ragged[x] ? TINT.grass : TINT.dirt));
      tile(TILE.dirt, dirt, TINT.dirt);
      const streak = Array.from({ length: 64 }, () => rnd());
      tile(TILE.stone, (x, y) => (streak[(y * 3 + (x >> 2)) % 64] > 0.72 ? jitter(88, 10) : jitter(116, 14)), TINT.stone);
      tile(TILE.planks, (x, y) => (y % 4 === 3 || x === ((y >> 2) * 7 + 3) % 16 ? jitter(62, 8) : jitter(124 + (y >> 2) % 2 * 14, 16)), TINT.planks);
      tile(TILE.logSide, (x) => (x % 4 === 0 || x % 7 === 3 ? jitter(34, 14) : jitter(64, 22)), TINT.log);
      tile(TILE.logTop, (x, y) => { const r = Math.max(Math.abs(x - 7.5), Math.abs(y - 7.5)); return r > 6.5 ? jitter(48, 14) : jitter(Math.floor(r) % 2 ? 112 : 148, 14); }, TINT.log);
      tile(TILE.leaves, (x, y) => (rnd() > 0.93 ? null : ((x >> 1) * 5 + (y >> 1) * 3) % 7 === 0 ? jitter(132, 14) : jitter(88, 22)), TINT.leaves);
      tile(TILE.water, (x, y) => (Math.sin(x * 0.8 + Math.floor(y / 3) * 2.1) > 0.82 ? jitter(112, 12) : jitter(56, 8)), TINT.water);
      tile(TILE.lantern, (x, y) => (x < 2 || y < 2 || x > 13 || y > 13 || x === 7 || x === 8 ? 26 : jitter(240, 28)), (x, y, v) => (v > 100 ? [1.06, 0.82, 0.4] : [1, 1, 1]));
      tile(TILE.sand, () => jitter(194, 22), TINT.sand);
      const stones = Array.from({ length: 9 }, () => [rnd() * 16, rnd() * 16, 70 + rnd() * 75]);
      tile(TILE.cobble, (x, y) => {
        const near = stones.map(([sx, sy, v]) => [Math.hypot(x - sx, y - sy), v]).sort((a, b) => a[0] - b[0]);
        return near[1][0] - near[0][0] < 0.9 ? 38 : jitter(near[0][1], 14);
      });
      tile(TILE.white, () => 255);
      tile(TILE.roof, (x, y) => (y % 4 === 3 || (x + (y >> 2) * 4) % 8 === 0 ? jitter(24, 8) : jitter(52, 14)), TINT.roof);
    });
  }

  /* Rechtecke eines Quaders im Skin-Layout (wie beim Minecraft-Format) */
  const boxUV = (u, v, w, h, d) => ({
    right: [u, v + d, d, h], front: [u + d, v + d, w, h], left: [u + d + w, v + d, d, h], back: [u + 2 * d + w, v + d, w, h],
    top: [u + d, v, w, d], bottom: [u + d + w, v, w, d],
  });

  /* Eigener Standard-Skin im 64×64-Format: violetter Hoodie, blaue Hose */
  function paintSkin() {
    const rnd = random(23);
    return paint(64, 64, (px, ctx) => {
      const part = (u, v, w, h, d, fn) => {
        for (const [face, [x0, y0, fw, fh]] of Object.entries(boxUV(u, v, w, h, d))) {
          for (let y = 0; y < fh; y++) for (let x = 0; x < fw; x++) {
            const hex = fn(face, x, y);
            if (!hex) continue;
            const noise = (rnd() - 0.5) * 14;
            const [r, g, b] = [1, 3, 5].map((i) => Math.max(0, Math.min(255, parseInt(hex.slice(i, i + 2), 16) + noise)));
            ctx.fillStyle = `rgb(${r | 0},${g | 0},${b | 0})`;
            ctx.fillRect(x0 + x, y0 + y, 1, 1);
          }
        }
      };
      const HAIR = '#4a2c17', LIGHT = '#6b4224', SKIN = '#e0ae88', HOOD = '#5b3fc4', WHITE = '#f4f2ff';
      const hairRows = [3, 2, 2, 3, 2, 2, 3, 3];
      part(0, 0, 8, 8, 8, (f, x, y) => { // Kopf
        if (f === 'top') return HAIR;
        if (f === 'back') return y < 7 ? HAIR : SKIN;
        if (f === 'right' || f === 'left') return y < 3 || (y < 6 && (f === 'right' ? x < 4 : x > 3)) ? HAIR : SKIN;
        if (f === 'bottom') return '#c99470';
        if (y < hairRows[x] - 1) return HAIR;
        if (y === 4 && (x === 1 || x === 6)) return '#ffffff';
        if (y === 4 && (x === 2 || x === 5)) return '#2f6fd6';
        if (y === 3 && (x === 1 || x === 2 || x === 5 || x === 6)) return '#8a5a3a';
        if (y === 6 && (x === 3 || x === 4)) return '#a8604c';
        if (y === 5 && (x === 3 || x === 4)) return '#cf9572';
        return SKIN;
      });
      part(32, 0, 8, 8, 8, (f, x, y) => { // Haar-Überlage
        if (f === 'top') return (x + y * 3) % 7 === 0 ? LIGHT : HAIR;
        if (f === 'front') return y === 0 || (y === 1 && x % 3 !== 1) || (y === 2 && (x === 0 || x === 7)) ? (x === 2 ? LIGHT : HAIR) : null;
        if (f === 'back') return y < 5 ? HAIR : null;
        if (f === 'bottom') return null;
        return y < 2 || (y < 4 && (f === 'right' ? x < 3 : x > 4)) ? HAIR : null;
      });
      part(16, 16, 8, 12, 4, (f, x, y) => { // Hoodie
        if (f === 'front') {
          if (y < 4 && (x === 2 || x === 5)) return WHITE;
          if (x === 4 && y > 0) return '#c4b8f4';
          if (y === 8 && x > 0 && x < 7) return '#40298f';
        }
        if (f === 'back') { const r = Math.hypot(x - 3.5, y - 5); if (r > 2 && r < 3) return '#ffd23f'; }
        return y === 11 ? WHITE : HOOD;
      });
      part(16, 32, 8, 12, 4, (f, x, y) => { // Kragen und Kapuze
        if (f === 'back') return y < 4 && x > 0 && x < 7 ? (y === 3 ? '#7458e0' : '#4a31a8') : null;
        if (f === 'front') return y === 0 && (x < 3 || x > 4) ? '#7458e0' : null;
        return null;
      });
      const arm = (f, x, y) => (f === 'bottom' ? '#c99470' : y > 8 && f !== 'top' ? SKIN : y === 8 || y === 2 ? WHITE : HOOD);
      part(40, 16, 4, 12, 4, arm);
      part(32, 48, 4, 12, 4, arm);
      const leg = (f, x, y) => (f === 'bottom' ? '#222222' : f === 'top' ? '#34508f' : y === 11 ? '#f2f2f2' : y > 8 ? '#d93545' : y === 8 ? '#243a6e' : f === 'front' && x === 1 && y > 1 ? '#4a6cb4' : '#34508f');
      part(0, 16, 4, 12, 4, leg);
      part(16, 48, 4, 12, 4, leg);
    });
  }

  /* Capes in vierfacher Auflösung (256×128), damit Embleme scharf bleiben */
  const CAPES = ['orbit', 'raster', 'mono', 'cape_blade', 'cape_night', 'cape_silver'];
  function paintCape(design) {
    return paint(256, 128, (px, ctx) => {
      const rect = (x, y, w, h, color) => { ctx.fillStyle = color; ctx.fillRect(x, y, w, h); };
      const gradient = (top, bottom) => { const g = ctx.createLinearGradient(0, 0, 0, 64); g.addColorStop(0, top); g.addColorStop(1, bottom); return g; };
      rect(0, 0, 256, 128, { orbit: '#101a4a', raster: '#2a0f66', cape_night: '#cfc9bd' }[design] ?? '#101012');
      ctx.translate(4, 4); // Außenseite: 40×64 Pixel
      const frame = (color, inset = 2) => { ctx.strokeStyle = color; ctx.lineWidth = 2; ctx.strokeRect(inset, inset, 40 - inset * 2, 64 - inset * 2); };
      if (design === 'orbit') {
        rect(0, 0, 40, 64, gradient('#14246b', '#3b1660'));
        frame('#ffffff');
        const arc = (rx, ry, from, to, width, color) => { ctx.lineWidth = width; ctx.strokeStyle = color; ctx.beginPath(); ctx.ellipse(20, 28, rx, ry, -0.35, from, to); ctx.stroke(); };
        arc(17, 6, Math.PI, Math.PI * 2, 1.8, '#4dd8ff');
        ctx.fillStyle = gradient('#ffd45a', '#e2452c'); ctx.beginPath(); ctx.arc(20, 27, 9, 0, 7); ctx.fill();
        arc(17, 6, 0, Math.PI, 2.2, '#4dd8ff');
        arc(13.5, 4.2, 0, Math.PI, 1, '#ffffff');
        for (const [x, y] of [[8, 10], [31, 14], [12, 48], [28, 53], [20, 57]]) rect(x, y, 1.5, 1.5, '#ffffff');
      } else if (design === 'raster') {
        for (let y = 0; y < 16; y++) for (let x = 0; x < 10; x++) rect(x * 4, y * 4, 4, 4, (x + y) % 2 ? `hsl(${185 + y * 8} 95% 60%)` : '#2a0f66');
      } else if (design === 'mono') {
        rect(15, 0, 10, 64, '#ff2f45'); rect(9, 0, 2, 64, '#ffffff'); rect(29, 0, 2, 64, '#ffffff');
      } else if (design === 'cape_blade') {
        const rnd = random(61);
        for (let y = 0; y < 64; y += 8) for (let x = 0; x < 40; x += 8) rect(x, y, 8, 8, ['#17171a', '#222226', '#303036', '#1c1c20'][Math.floor(rnd() * 4)]);
        SWORD.forEach((row, y) => [...row].forEach((c, x) => { if (c !== '.') rect(4 + x * 2, 16 + y * 2, 2, 2, SWORD_TONE[c]); }));
      } else if (design === 'cape_night') {
        rect(2, 2, 36, 60, '#fbf8f1');
        ctx.fillStyle = '#23232e';
        ctx.font = 'bold 21px "Yu Gothic", "MS Gothic", serif';
        ctx.textAlign = 'center';
        ctx.fillText('白', 20, 26); ctx.fillText('夜', 20, 49);
        rect(27, 52, 7, 7, '#d92c3a');
      } else {
        frame('#e9edf6', 1.5);
        const star = (x, y, r, color) => { ctx.fillStyle = color; ctx.beginPath(); ctx.moveTo(x, y - r); for (const [cx, cy, tx, ty] of [[0, 0, r, 0], [0, 0, 0, r], [0, 0, -r, 0], [0, 0, 0, -r]]) ctx.quadraticCurveTo(x + cx, y + cy, x + tx, y + ty); ctx.fill(); };
        for (const y of [16, 33, 50]) { star(20, y, 9, '#e9edf6'); star(20, y, 3.5, '#8fb8ff'); }
        for (const [x, y] of [[7, 8], [33, 8], [7, 56], [33, 56], [9, 25], [31, 42]]) star(x, y, 3.5, '#cdd5e6');
      }
    });
  }

  const SWORD = [
    '.............kkk', '............kwwk', '...........kwgwk', '..........kwgwk.', '.........kwgwk..', '........kwgwk...', '.......kwgwk....', '..kk..kwgwk.....',
    '..kdkkwgwk......', '...kdkgwk.......', '...kddkk........', '....kddk........', '...kgkkddk......', '..kgk..kkk......', 'kkgk............', 'kdk.............'];
  const SWORD_TONE = { k: '#0b3a44', w: '#d6fffb', g: '#3fe0d8', d: '#8a5a2e' };

  /* ---------- Geometrie ---------- */

  const FACES = {
    front: { n: [0, 0, 1], c: [[-1, 1, 1], [1, 1, 1], [1, -1, 1], [-1, -1, 1]] },
    back: { n: [0, 0, -1], c: [[1, 1, -1], [-1, 1, -1], [-1, -1, -1], [1, -1, -1]] },
    right: { n: [-1, 0, 0], c: [[-1, 1, -1], [-1, 1, 1], [-1, -1, 1], [-1, -1, -1]] },
    left: { n: [1, 0, 0], c: [[1, 1, 1], [1, 1, -1], [1, -1, -1], [1, -1, 1]] },
    top: { n: [0, 1, 0], c: [[-1, 1, -1], [1, 1, -1], [1, 1, 1], [-1, 1, 1]] },
    bottom: { n: [0, -1, 0], c: [[-1, -1, 1], [1, -1, 1], [1, -1, -1], [-1, -1, -1]] },
  };

  /* Ecken in der Reihenfolge oben-links, oben-rechts, unten-rechts, unten-links */
  function quad(out, points, normal, [x, y, w, h], [tw, th], light = [1, 1, 1, 1]) {
    const e = 0.02; // Abstand zum Texturrand, verhindert Farbsäume
    const uv = [[x + e, y + e], [x + w - e, y + e], [x + w - e, y + h - e], [x + e, y + h - e]];
    const order = light[0] + light[2] < light[1] + light[3] ? [0, 3, 1, 1, 3, 2] : [0, 3, 2, 0, 2, 1];
    for (const i of order) out.push(...points[i], ...normal, uv[i][0] / tw, uv[i][1] / th, light[i]);
  }

  function box(out, [cx, cy, cz], [w, h, d], uvs, size, skip = []) {
    for (const [name, face] of Object.entries(FACES)) {
      if (skip.includes(name)) continue;
      const points = face.c.map(([x, y, z]) => [cx + (x * w) / 2, cy + (y * h) / 2, cz + (z * d) / 2]);
      quad(out, points, face.n, uvs[name], size);
    }
  }

  const tileRect = (index) => [(index % 4) * 16, Math.floor(index / 4) * 16, 16, 16];
  const tiles = (all, top = all, bottom = all) => ({ front: tileRect(all), back: tileRect(all), left: tileRect(all), right: tileRect(all), top: tileRect(top), bottom: tileRect(bottom) });
  const solidUV = tiles(TILE.white);

  /* ---------- GL ---------- */

  const glCanvas = document.createElement('canvas');
  const gl = glCanvas.getContext('webgl', { antialias: true, premultipliedAlpha: true });
  let program, loc = {}, textures = {};

  const VERT = `attribute vec3 p; attribute vec3 n; attribute vec2 uv; attribute float ao;
    uniform mat4 vp, model; uniform vec3 eye;
    varying vec2 vUv; varying float vLight, vRim, vDist, vGlow;
    void main() {
      vec4 w = model * vec4(p, 1.0);
      vec3 nn = normalize(mat3(model[0].xyz, model[1].xyz, model[2].xyz) * n);
      float sun = max(dot(nn, normalize(vec3(0.45, 0.8, 0.55))), 0.0);
      vGlow = step(1.5, ao);
      vLight = (0.5 + 0.2 * nn.y + 0.45 * sun) * min(ao, 1.0);
      vRim = pow(1.0 - abs(dot(nn, normalize(eye - w.xyz))), 3.0);
      vDist = length(eye - w.xyz);
      vUv = uv;
      gl_Position = vp * w;
    }`;
  const FRAG = `precision mediump float;
    uniform sampler2D tex; uniform float alpha, rim, fogStart, fogDensity; uniform vec3 fogColor, tint; uniform float solid;
    varying vec2 vUv; varying float vLight, vRim, vDist, vGlow;
    void main() {
      vec4 c = texture2D(tex, vUv);
      if (c.a < 0.5) discard;
      vec3 rgb = c.rgb * tint * mix(vLight, 1.0, vGlow) + vRim * rim;
      rgb = mix(rgb, fogColor, clamp((vDist - fogStart) * fogDensity, 0.0, 1.0) * (1.0 - vGlow * 0.6));
      gl_FragColor = vec4(mix(rgb, tint, solid) * alpha, alpha);
    }`;

  function upload(source) {
    const texture = gl.createTexture();
    gl.bindTexture(gl.TEXTURE_2D, texture);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, source);
    for (const [key, value] of [[gl.TEXTURE_MIN_FILTER, gl.NEAREST], [gl.TEXTURE_MAG_FILTER, gl.NEAREST], [gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE], [gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE]]) gl.texParameteri(gl.TEXTURE_2D, key, value);
    return texture;
  }

  function mesh(data, mode) {
    const buffer = gl.createBuffer();
    gl.bindBuffer(gl.ARRAY_BUFFER, buffer);
    gl.bufferData(gl.ARRAY_BUFFER, new Float32Array(data), gl.STATIC_DRAW);
    return { buffer, count: data.length / 9, mode };
  }

  let skin = paintSkin();
  const defaultSkin = skin;

  function init() {
    const compile = (type, source) => {
      const shader = gl.createShader(type);
      gl.shaderSource(shader, source);
      gl.compileShader(shader);
      if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(shader));
      return shader;
    };
    program = gl.createProgram();
    gl.attachShader(program, compile(gl.VERTEX_SHADER, VERT));
    gl.attachShader(program, compile(gl.FRAGMENT_SHADER, FRAG));
    gl.linkProgram(program);
    gl.useProgram(program);
    for (const name of ['p', 'n', 'uv', 'ao']) { loc[name] = gl.getAttribLocation(program, name); gl.enableVertexAttribArray(loc[name]); }
    for (const name of ['vp', 'model', 'eye', 'alpha', 'rim', 'fogStart', 'fogDensity', 'fogColor', 'tint', 'solid']) loc[name] = gl.getUniformLocation(program, name);
    Object.assign(textures, { atlas: upload(paintAtlas()), skin: upload(skin), sword: upload(swordTexture()) });
    for (const design of CAPES) textures[design] = upload(paintCape(design));
    gl.enable(gl.DEPTH_TEST);
    gl.enable(gl.BLEND);
    gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
  }

  function draw(m, texture, model = IDENTITY, alpha = 1, tint = [1, 1, 1], solid = 0) {
    gl.uniform1f(loc.solid, solid);
    gl.bindBuffer(gl.ARRAY_BUFFER, m.buffer);
    gl.vertexAttribPointer(loc.p, 3, gl.FLOAT, false, 36, 0);
    gl.vertexAttribPointer(loc.n, 3, gl.FLOAT, false, 36, 12);
    gl.vertexAttribPointer(loc.uv, 2, gl.FLOAT, false, 36, 24);
    gl.vertexAttribPointer(loc.ao, 1, gl.FLOAT, false, 36, 32);
    gl.bindTexture(gl.TEXTURE_2D, textures[texture]);
    gl.uniformMatrix4fv(loc.model, false, model);
    gl.uniform1f(loc.alpha, alpha);
    gl.uniform3fv(loc.tint, tint);
    gl.depthMask(alpha === 1);
    gl.drawArrays(m.mode ?? gl.TRIANGLES, 0, m.count);
  }

  function camera(eye, target, fov, aspect, fog = [0, 0, [0, 0, 0]], rim = 0, near = 1) {
    gl.uniformMatrix4fv(loc.vp, false, mul(perspective(fov, aspect, near, 400), lookAt(eye, target)));
    gl.uniform3fv(loc.eye, eye);
    gl.uniform1f(loc.fogStart, fog[0]);
    gl.uniform1f(loc.fogDensity, fog[1]);
    gl.uniform3fv(loc.fogColor, fog[2]);
    gl.uniform1f(loc.rim, rim);
  }

  /* ---------- Shop-Cosmetics ---------- */

  const items = new Map();
  /* Pixel-Sprite zu einem Relief aus Würfeln aufziehen */
  function item(id) {
    if (items.has(id)) return items.get(id);
    const sprite = window.WSprites.sprite(id);
    if (!sprite) return null;
    const { SIZE } = window.WSprites;
    const [ox, oy] = sprite.origin;
    const at = new Map(sprite.pixels.map((p) => [`${p.x},${p.y}`, p]));
    const bend = (x) => (id === 'tidebreaker' ? 0 : -(((x - ox) / SIZE) ** 2) * 4); // leichte Wölbung nach hinten
    const data = [];
    const texture = paint(64, 64, (px, ctx) => {
      for (const p of sprite.pixels) {
        ctx.fillStyle = `rgb(${p.color.join()})`;
        ctx.fillRect(p.x, p.y, 1, 1);
        const covered = (dx, dy) => (at.get(`${p.x + dx},${p.y + dy}`)?.depth ?? 0) >= p.depth && bend(p.x + dx) === bend(p.x);
        const skip = [covered(-1, 0) && 'right', covered(1, 0) && 'left', covered(0, -1) && 'top', covered(0, 1) && 'bottom'].filter(Boolean);
        const rect = [p.x + 0.3, p.y + 0.3, 0.4, 0.4];
        box(data, [p.x - ox, oy - p.y, bend(p.x)], [1, 1, p.depth], { front: rect, back: rect, left: rect, right: rect, top: rect, bottom: rect }, [64, 64], skip);
      }
    });
    const xs = sprite.pixels.map((p) => p.x - ox), ys = sprite.pixels.map((p) => oy - p.y);
    const model = { mesh: mesh(data), key: `item:${id}`, minX: Math.min(...xs), maxX: Math.max(...xs), minY: Math.min(...ys), maxY: Math.max(...ys) };
    textures[model.key] = upload(texture);
    items.set(id, model);
    return model;
  }

  const scale = (x, y = x, z = y) => new Float32Array([x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0, 0, 0, 0, 1]);

  function drawWings(model, root, t, fast, [x, y, z], size) {
    const phase = t * (fast ? 5 : 2.2);
    const flap = 0.46 + Math.sin(phase) * 0.25 + 0.055 * Math.sin(phase * 2 - 0.75);
    for (const side of [1, -1]) draw(model.mesh, model.key, chain(root, move(side * x, y, z), scale(side * size, size, size), rotY(flap)));
  }

  /* Einzelnes Stück im Shop, passend zur Kartengröße */
  function drawItem(canvas, t, aspect) {
    const id = canvas.dataset.item;
    const half = Math.tan(0.3);
    const view = (distance) => camera([0, distance * 0.14, distance], [0, 0, 0], 0.6, aspect, undefined, 0.2);
    if (window.WRigs.PACKS.includes(id)) { // Rucksäcke
      const model = worn(id);
      const [x, y, z] = model.bounds.map(([a, b]) => (a + b) / 2);
      view(16 / half / Math.min(1, aspect));
      draw(model.mesh, model.key, chain(rotY(Math.PI + Math.sin(t * 0.7) * 0.8), move(-x, -y, -z)));
    } else if (CAPES.includes(id)) {
      view(11.5 / half / Math.min(1, aspect));
      draw(models.cape, id, chain(rotY(Math.sin(t * 0.9) * 0.75), rotX(Math.sin(t * 1.7) * 0.07), move(0, 8, 0.5)));
    } else {
      const model = item(id);
      if (!model) return;
      const wings = id !== 'tidebreaker';
      const width = wings ? model.maxX * 0.96 + 3 : 15;
      const height = (model.maxY - model.minY) / 2 + 3;
      const middle = (model.maxY + model.minY) / 2;
      view(Math.max(width / (half * aspect), height / half));
      if (wings) drawWings(model, chain(rotY(Math.sin(t * 0.7) * 0.45), move(0, -middle, 3)), t, false, [1, 0, 0], 1);
      else draw(model.mesh, model.key, chain(rotY(Math.sin(t * 0.9) * 0.9), rotZ(-0.55), move(0, -middle, 0)));
    }
  }

  /* Weiches Licht in Ecken, wie in Minecraft */
  function smoothLight(face, corner, x, y, z, occupied) {
    const axes = [0, 1, 2].filter((i) => face.n[i] === 0);
    const probe = (a, b) => {
      const p = [x + face.n[0], y + face.n[1], z + face.n[2]];
      if (a) p[axes[0]] += corner[axes[0]];
      if (b) p[axes[1]] += corner[axes[1]];
      return occupied(...p) ? 1 : 0;
    };
    const s1 = probe(true, false), s2 = probe(false, true);
    return [0.42, 0.62, 0.82, 1][s1 && s2 ? 0 : 3 - s1 - s2 - probe(true, true)];
  }

  /* Voxelliste (models.js) zu einem Netz mit eigener Farbpalette */
  const voxelCache = new Map();
  function voxelModel(key, cells) {
    if (voxelCache.has(key)) return voxelCache.get(key);
    const palette = new Map(), data = [], bounds = [[99, -99], [99, -99], [99, -99]];
    const occupied = (x, y, z) => cells.has(`${x},${y},${z}`);
    for (const [id, color] of cells) {
      const at = id.split(',').map(Number);
      const [x, y, z] = at;
      at.forEach((v, i) => { bounds[i] = [Math.min(bounds[i][0], v), Math.max(bounds[i][1], v + 1)]; });
      const grain = ((((x * 3 + y * 5 + z * 7) % 3) + 3) % 3 - 1) * 6;
      const shade = color.map((v) => Math.max(0, Math.min(255, v + grain))).join();
      if (!palette.has(shade)) palette.set(shade, palette.size);
      const slot = palette.get(shade);
      const rect = [(slot % 64) + 0.3, Math.floor(slot / 64) + 0.3, 0.4, 0.4];
      for (const face of Object.values(FACES)) {
        if (occupied(x + face.n[0], y + face.n[1], z + face.n[2])) continue;
        const points = face.c.map(([a, b, c]) => [x + 0.5 + a / 2, y + 0.5 + b / 2, z + 0.5 + c / 2]);
        quad(data, points, face.n, rect, [64, 64], face.c.map((corner) => smoothLight(face, corner, x, y, z, occupied)));
      }
    }
    const texture = paint(64, 64, (px, ctx) => palette.forEach((slot, shade) => { ctx.fillStyle = `rgb(${shade})`; ctx.fillRect(slot % 64, Math.floor(slot / 64), 1, 1); }));
    textures[`vox:${key}`] = upload(texture);
    const model = { mesh: mesh(data), key: `vox:${key}`, bounds };
    voxelCache.set(key, model);
    return model;
  }
  /* Blockmodell mit gemalter Textur (rigs.js); sonst Voxel */
  function rigModel(id) {
    const key = `rig:${id}`;
    if (voxelCache.has(key)) return voxelCache.get(key);
    const r = window.WRigs?.rig(id);
    if (!r) return null;
    const data = [], bounds = [[99, -99], [99, -99], [99, -99]];
    for (const q of r.quads) {
      q.corners.forEach((p) => p.forEach((v, i) => { bounds[i] = [Math.min(bounds[i][0], v), Math.max(bounds[i][1], v)]; }));
      quad(data, q.corners, q.normal, q.uv, [r.width, r.height]);
    }
    const canvas = document.createElement('canvas');
    canvas.width = r.width;
    canvas.height = r.height;
    canvas.getContext('2d').putImageData(new ImageData(new Uint8ClampedArray(r.pixels), r.width, r.height), 0, 0);
    textures[key] = upload(canvas);
    const model = { mesh: mesh(data), key, bounds };
    voxelCache.set(key, model);
    return model;
  }
  const worn = (id) => rigModel(id) ?? voxelModel(id, window.WModels.voxels(id));

  /* ---------- Figur ---------- */

  function swordTexture() {
    return paint(16, 16, (px, ctx) => SWORD.forEach((row, y) => [...row].forEach((c, x) => {
      if (c !== '.') { ctx.fillStyle = SWORD_TONE[c]; ctx.fillRect(x, y, 1, 1); }
    })));
  }

  let models = null;
  function buildModels() {
    const limb = (center, size, base, over, grow = 0.45) => {
      const data = [];
      box(data, center, size, boxUV(...base, ...size), [64, 64]);
      if (over) box(data, center, size.map((v) => v + grow), boxUV(...over, ...size), [64, 64]);
      return mesh(data);
    };
    const sword = [];
    SWORD.forEach((row, y) => [...row].forEach((c, x) => {
      if (c === '.') return;
      const open = (dx, dy) => (SWORD[y + dy]?.[x + dx] ?? '.') === '.';
      const skip = [!open(-1, 0) && 'right', !open(1, 0) && 'left', !open(0, -1) && 'top', !open(0, 1) && 'bottom'].filter(Boolean);
      const rect = [x + 0.3, y + 0.3, 0.4, 0.4];
      box(sword, [x - 7.5, 7.5 - y, 0], [1, 1, 1.1], { front: rect, back: rect, left: rect, right: rect, top: rect, bottom: rect }, [16, 16], skip);
    }));

    const cape = [];
    box(cape, [0, -8, -0.5], [10, 16, 1], boxUV(0, 0, 10, 16, 1), [64, 32]);

    const cone = [], rim = [];
    const N = 48, R = 8.6, apex = [0, 37.2, 0], base = 32.6, w = [8 / 64, 56 / 64]; // Mitte der weißen Kachel
    for (let i = 0; i < N; i++) {
      const a = (i / N) * Math.PI * 2, b = ((i + 1) / N) * Math.PI * 2, m = (a + b) / 2;
      const normal = [Math.sin(m) * 0.47, 0.88, Math.cos(m) * 0.47];
      for (const point of [apex, [Math.sin(a) * R, base, Math.cos(a) * R], [Math.sin(b) * R, base, Math.cos(b) * R]]) cone.push(...point, ...normal, ...w, 1);
      box(rim, [Math.sin(m) * R, base, Math.cos(m) * R], [1.1, 0.3, 1.1], solidUV, [64, 64]);
    }

    const cube = [], glowCube = [], podium = [];
    box(cube, [0, 0, 0], [1, 1, 1], solidUV, [64, 64]);
    box(glowCube, [0, 0, 0], [1, 1, 1], solidUV, [64, 64]);
    for (let i = 8; i < glowCube.length; i += 9) glowCube[i] = 2;
    box(podium, [0, -4, 0], [18, 8, 18], tiles(TILE.grassSide, TILE.grassTop, TILE.dirt), [64, 64]);

    models = {
      head: limb([0, 28, 0], [8, 8, 8], [0, 0], [32, 0], 0.9),
      body: limb([0, 18, 0], [8, 12, 4], [16, 16], [16, 32]),
      armR: limb([-6, 18, 0], [4, 12, 4], [40, 16]),
      armL: limb([6, 18, 0], [4, 12, 4], [32, 48]),
      legR: limb([-2, 6, 0], [4, 12, 4], [0, 16]),
      legL: limb([2, 6, 0], [4, 12, 4], [16, 48]),
      handArm: limb([0, 0, 0], [4, 12, 4], [40, 16]),
      sword: mesh(sword), cape: mesh(cape), cone: mesh(cone), rim: mesh(rim),
      cube: mesh(cube), glow: mesh(glowCube), podium: mesh(podium),
    };
  }

  const wears = (value) => Boolean(value) && value !== 'none';

  /* Figur mit allem, was sie trägt; root bestimmt Standort und Drehung */
  function figure(root, look, t, tint) {
    const walking = wears(look.trail);
    const pose = window.WModels.pose(look.emote, look.mood, t, walking);
    const body = chain(root, move(pose.x, pose.y, 0), rotY(pose.spin));
    const upper = chain(body, around(0, 12, 0, rotZ(pose.lean)));
    const part = (m, parent, px, py, rotation) => { const matrix = chain(parent, around(px, py, 0, rotation)); draw(m, 'skin', matrix); return matrix; };
    const limb = ([rx, rz]) => chain(rotZ(rz), rotX(rx));
    const [hx, hy, hz] = pose.head;
    part(models.body, upper, 0, 18, IDENTITY);
    const head = part(models.head, upper, 0, 24, chain(rotY(hy), rotX(hx), rotZ(hz)));
    const armR = part(models.armR, upper, -5, 22, limb(pose.armR));
    part(models.armL, upper, 5, 22, limb(pose.armL));
    part(models.legR, body, -2, 12, limb(pose.legR));
    part(models.legL, body, 2, 12, limb(pose.legL));

    const packed = wears(look.back);
    const onHead = chain(head, move(0, 28, 0), scale(0.5));
    if (wears(look.cape)) {
      const swing = 0.16 + (walking ? 0.38 : 0) + Math.sin(t * (walking ? 6 : 1.8)) * 0.05;
      draw(models.cape, look.cape, chain(upper, move(0, 23.8, packed ? -8.4 : -2.35), rotX(swing), rotY(Math.PI), move(0, 0, -1)));
    }
    if (packed) { const m = worn(look.back); draw(m.mesh, m.key, chain(upper, move(0, 17.5, -2.1), scale(0.5))); }
    if (wears(look.wings)) drawWings(item(look.wings), upper, t, walking, [1.4, 20.5, packed ? -8 : -3.6], 0.66);
    if (wears(look.item)) { const held = item(look.item); draw(held.mesh, held.key, chain(armR, move(-8.9, 13.5, 1.6), rotX(0.12), rotY(0.6), scale(0.85))); }
    if (wears(look.mood)) {
      const face = worn(look.mood);
      draw(face.mesh, face.key, onHead);
      const sign = voxelModel(`icon:${look.mood}`, window.WModels.icon(look.mood));
      draw(sign.mesh, sign.key, chain(body, move(9.5, 35 + Math.sin(t * 3.2), 0), rotY(Math.sin(t * 2) * 0.6), scale(0.62)));
    }
    if (look.hat === 'cone') {
      draw(models.rim, 'atlas', head, 1, tint);
      draw(models.cone, 'atlas', head, 0.6, tint);
    } else if (wears(look.hat)) {
      const hat = worn(look.hat);
      draw(hat.mesh, hat.key, onHead);
    }

    const speck = (x, y, z, size, alpha, color, spin = 0) => draw(models.glow, 'atlas', chain(root, move(x, y, z), rotY(spin), scale(...size)), alpha, color, 1);
    if (wears(look.particles)) {
      const rnd = random(5);
      for (let i = 0; i < 28; i++) {
        const a = rnd() * 6.283 + t * 0.12, r = 10 + rnd() * 9, y = rnd() * 36;
        if (look.particles === 'snow') {
          speck(Math.sin(a) * r, 36 - ((36 - y + t * (2 + rnd() * 3)) % 36), Math.cos(a) * r, [0.55, 0.55, 0.55], 1, [0.75, 0.9, 1]);
        } else {
          const size = Math.max(0, Math.sin(t * 1.6 + i)) * 1.9;
          const at = [Math.sin(a) * r, y, Math.cos(a) * r];
          const color = i % 2 ? [1, 0.82, 0.25] : [1, 0.5, 0.8];
          speck(...at, [size, 0.28, 0.28], 1, color); speck(...at, [0.28, size, 0.28], 1, color); speck(...at, [0.28, 0.28, size], 1, color);
        }
      }
    }
    if (look.trail === 'cubes') {
      for (let i = 0; i < 7; i++) {
        const k = (i + t * 2.2) % 7, size = 2.6 * (1 - k / 7.5);
        speck(Math.sin(i * 2.4) * 2.5, 3 + Math.sin(i * 1.7 + t * 3) * 2.5, -5 - k * 3, [size, size, size], 0.9, [0.25 + k / 10, 0.9 - k / 14, 1], t * 2 + i);
      }
    } else if (look.trail === 'line') {
      for (const [n, x] of [-3, 0, 3].entries()) for (let i = 0; i < 12; i++) {
        speck(x + Math.sin(t * 5 + i * 0.7 + x) * 0.7, 3 + x * 0.35 + i * 0.12, -4 - i * 2.1, [0.5, 0.5, 2.1], 0.85 * (1 - i / 12), [[0.3, 0.85, 1], [0.7, 0.5, 1], [1, 0.4, 0.75]][n]);
      }
    }
  }

  function drawPlayer(canvas, t, aspect) {
    const head = canvas.dataset.focus === 'head';
    const look = canvas.look ?? (head ? { hat: 'cone' } : {});
    const angle = canvas.angle ?? (head ? (canvas.dataset.card ? Math.sin(t * 0.7) * 0.8 : t * 0.6) : canvas.dataset.card ? Math.sin(t * 0.5) * 0.45 : -0.5 + Math.sin(t * 0.35) * 0.25);
    const fov = 0.58;
    const half = Math.tan(fov / 2);
    const width = wears(look.wings) ? 28 : wears(look.emote) || wears(look.mood) ? 21 : 18;
    const distance = head ? 13.5 / half / Math.min(1, aspect) : Math.max(28 / half, width / (half * aspect));
    const target = head ? [0, 31, 0] : [0, 16, 0];
    camera([0, target[1] + distance * (head ? 0.2 : 0.16), distance], target, fov, aspect, undefined, 0.3);
    const root = rotY(angle);
    if (canvas.look && !canvas.dataset.card) draw(models.podium, 'atlas', root); // Sockel nur in der Garderobe
    figure(root, { ...look }, t, hexColor(canvas.dataset.tint ?? '#e0508f'));
  }

  /* Ego-Ansicht: Arm mit extrudiertem Pixel-Schwert */
  function drawHand(canvas, t, aspect, intensity) {
    camera([0, 0, 40], [0, 0, 0], 0.7, aspect, undefined, 0.25);
    const cycle = (t * 0.85) % 1;
    const s = Math.sin(Math.min(1, cycle * 1.7) * Math.PI) * (0.35 + intensity);
    const zoom = Math.min(0.92, aspect * 0.62 + 0.05);
    const all = chain(new Float32Array([zoom, 0, 0, 0, 0, zoom, 0, 0, 0, 0, zoom, 0, 0, 0, 0, 1]), move(1, Math.sin(t * 2) * 0.25 - 0.5, 0), around(10, -13, 0, chain(rotZ(0.6 * s), rotX(-0.75 * s))));
    draw(models.handArm, 'skin', chain(all, move(8, -8.5, 0), rotZ(Math.PI + 0.6), rotX(0.35), rotY(0.5), new Float32Array([1.35, 0, 0, 0, 0, 1.35, 0, 0, 0, 0, 1.35, 0, 0, 0, 0, 1])));
    draw(models.sword, 'sword', chain(all, move(3.4, -1.8, 1.5), rotZ(0.62), rotY(-0.55), move(5.8, 5.4, 0)));
  }

  /* ---------- Landschaft ---------- */

  const SIZE = 30;
  const worlds = new Map();

  function buildWorld(seed, SIZE = 30) {
    const wide = SIZE > 30; // große Welt der Shader-Szene mit Weg zum Haus
    const onPath = (x, z, w) => wide && Math.abs(x - SIZE / 2 + 0.5) < w && z > SIZE / 2;
    const rnd = random(seed * 131 + 7);
    const grid = Array.from({ length: 64 }, () => rnd());
    const smooth = (x, z) => {
      const xi = Math.floor(x), zi = Math.floor(z), fx = x - xi, fz = z - zi;
      const at = (a, b) => grid[(((a + b * 8) % 64) + 64) % 64];
      const ease = (v) => v * v * (3 - 2 * v);
      const a = at(xi, zi) + (at(xi + 1, zi) - at(xi, zi)) * ease(fx);
      const b = at(xi, zi + 1) + (at(xi + 1, zi + 1) - at(xi, zi + 1)) * ease(fx);
      return a + (b - a) * ease(fz);
    };
    const blocks = new Map();
    const key = (x, y, z) => `${x},${y},${z}`;
    const set = (x, y, z, type) => blocks.set(key(x, y, z), type);
    const WATER = 3;
    const heights = [];
    for (let x = 0; x < SIZE; x++) {
      heights[x] = [];
      for (let z = 0; z < SIZE; z++) {
        let h = Math.round(1 + smooth(x / 7, z / 7) * 6 + smooth(x / 3 + 9, z / 3) * 1.6);
        if (Math.hypot(x - SIZE / 2, z - SIZE / 2) < 5) h = 4; // ebener Bauplatz in der Mitte
        if (onPath(x, z, 3.5)) h = 4;
        heights[x][z] = h;
        for (let y = 0; y <= Math.max(h, WATER); y++) {
          if (y > h) set(x, y, z, 'water');
          else if (y === h) set(x, y, z, onPath(x, z, 1.6) ? 'cobble' : h <= WATER ? 'sand' : h >= 7 ? 'stone' : 'grass');
          else set(x, y, z, y > h - 3 ? 'dirt' : 'stone');
        }
      }
    }
    /* Haus mit leuchtenden Fenstern */
    const hx = SIZE / 2 - 3, hz = SIZE / 2 - 3;
    const lamps = [];
    for (let x = 0; x < 6; x++) for (let z = 0; z < 5; z++) for (let y = 5; y <= 7; y++) {
      const edge = x === 0 || x === 5 || z === 0 || z === 4;
      if (!edge) continue;
      const corner = (x === 0 || x === 5) && (z === 0 || z === 4);
      const window = y === 6 && !corner && (x === 1 || x === 4 || z === 2);
      const door = z === 4 && (x === 2 || x === 3) && y < 7;
      if (!door) set(hx + x, y, hz + z, corner ? 'log' : window ? 'lamp' : y === 5 ? 'cobble' : 'planks');
    }
    for (let k = 0; k < 4; k++) for (let x = -1 + k; x < 7 - k; x++) for (let z = -1 + k; z < 6 - k; z++) {
      if (x === -1 + k || x === 6 - k || z === -1 + k || z === 5 - k) set(hx + x, 8 + k, hz + z, 'roof');
    }
    /* Bäume */
    const trees = [];
    for (let tries = 0; tries < SIZE * 8 && trees.length < Math.round((SIZE * SIZE) / 64); tries++) {
      const x = 2 + Math.floor(rnd() * (SIZE - 4)), z = 2 + Math.floor(rnd() * (SIZE - 4));
      const h = heights[x][z];
      if (h <= WATER || h >= 7 || Math.hypot(x - SIZE / 2, z - SIZE / 2) < 8 || onPath(x, z, 5) || trees.some(([a, b]) => Math.hypot(a - x, b - z) < 4)) continue;
      trees.push([x, z]);
      const trunk = 3 + Math.floor(rnd() * 3);
      for (let dy = -1; dy <= 2; dy++) {
        const r = dy < 1 ? 2 : 1;
        for (let dx = -r; dx <= r; dx++) for (let dz = -r; dz <= r; dz++) {
          if (Math.abs(dx) === r && Math.abs(dz) === r && (dy === 2 || rnd() > 0.45)) continue;
          set(x + dx, h + trunk + dy, z + dz, 'leaves');
        }
      }
      for (let y = 1; y <= trunk; y++) set(x, h + y, z, 'log');
    }
    const posts = [[hx - 2, hz + 6], [hx + 7, hz + 6], [hx + 7, hz - 2], [hx - 3, hz - 1]];
    for (const [x, z] of posts) lamps.push([x, heights[x][z], z]);

    const LOOK = {
      grass: tiles(TILE.grassSide, TILE.grassTop, TILE.dirt), dirt: tiles(TILE.dirt), stone: tiles(TILE.stone), sand: tiles(TILE.sand),
      planks: tiles(TILE.planks), log: tiles(TILE.logSide, TILE.logTop, TILE.logTop), leaves: tiles(TILE.leaves), water: tiles(TILE.water),
      cobble: tiles(TILE.cobble), roof: tiles(TILE.roof), lamp: tiles(TILE.lantern),
    };
    const type = (x, y, z) => blocks.get(key(x, y, z));
    const occludes = (x, y, z) => { const b = type(x, y, z); return b !== undefined && b !== 'water'; };
    const hides = (x, y, z) => { const b = type(x, y, z); return b !== undefined && b !== 'water' && b !== 'leaves'; };
    const data = [];
    for (const [id, block] of blocks) {
      const [x, y, z] = id.split(',').map(Number);
      for (const [name, face] of Object.entries(FACES)) {
        if (name === 'bottom') continue;
        const [nx, ny, nz] = face.n;
        const beside = type(x + nx, y + ny, z + nz);
        if (hides(x + nx, y + ny, z + nz) || (block === 'water' && (beside === 'water' || name !== 'top'))) continue;
        const top = block === 'water' ? 0.32 : 0.5;
        const points = face.c.map(([a, b, c]) => [x + a / 2, y + (b > 0 ? top : -0.5), z + c / 2]);
        const light = face.c.map((corner) => {
          if (block === 'lamp') return 2;
          return smoothLight(face, corner, x, y, z, occludes);
        });
        quad(data, points, face.n, LOOK[block][name], [64, 64], light);
      }
    }
    /* Laternen auf Pfosten */
    const post = [];
    for (const [x, y, z] of lamps) {
      box(post, [x, y + 1.4, z], [0.28, 1.8, 0.28], tiles(TILE.logSide), [64, 64]);
      const from = post.length;
      box(post, [x, y + 2.62, z], [0.62, 0.66, 0.62], tiles(TILE.lantern), [64, 64]);
      for (let i = from + 8; i < post.length; i += 9) post[i] = 2;
    }
    return { land: mesh(data), posts: mesh(post) };
  }

  function drawTerrain(canvas, t, aspect, fog) {
    const seed = Number(canvas.dataset.seed || 1);
    if (!worlds.has(seed)) worlds.set(seed, buildWorld(seed));
    const world = worlds.get(seed);
    const angle = seed * 1.3 + 0.7 + Math.sin(t * 0.07 + seed) * 0.5 + t * 0.012;
    const c = (SIZE - 1) / 2;
    const radius = 27 * Math.max(1, 1.25 / Math.max(aspect, 0.7));
    const eye = [c + Math.sin(angle) * radius, 17.5, c + Math.cos(angle) * radius];
    camera(eye, [c, 5.4, c], 0.72, aspect, [radius * (1.15 - fog * 0.55), 0.016 + fog * 0.05, horizon(seed, fog).map((v) => v / 255)]);
    draw(world.land, 'atlas');
    draw(world.posts, 'atlas');
  }

  /* ---------- Ansichten ---------- */

  const still = typeof matchMedia === 'function' ? matchMedia('(prefers-reduced-motion: reduce)') : { matches: false };

  /* Himmel je Szene: [Zenit, Horizont] */
  const SKIES = {
    2: [[6, 14, 36], [80, 150, 220]], 3: [[8, 16, 44], [90, 130, 215]], 4: [[10, 40, 60], [90, 210, 190]],
    5: [[22, 8, 48], [150, 80, 200]], 6: [[20, 40, 80], [190, 215, 255]], 8: [[48, 20, 70], [255, 138, 72]], 11: [[4, 28, 40], [50, 150, 160]],
  };
  const sky = (seed) => SKIES[seed] ?? SKIES[3];
  const horizon = (seed, fog) => sky(seed)[1].map((v, i) => Math.round(sky(seed)[0][i] + (v - sky(seed)[0][i]) * (0.35 + fog * 0.65)));
  const hexColor = (hex) => (hex ? [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255) : [1, 1, 1]);

  function backdrop(ctx, w, h, kind, fog, seed) {
    if (kind !== 'terrain') return;
    const fill = ctx.createLinearGradient(0, 0, 0, h);
    fill.addColorStop(0, `rgb(${sky(seed)[0].join()})`);
    fill.addColorStop(0.62, `rgb(${horizon(seed, fog).join()})`);
    ctx.fillStyle = fill;
    ctx.fillRect(0, 0, w, h);
    const rnd = random(3);
    ctx.fillStyle = '#fff';
    for (let i = 0; i < 90; i++) { ctx.globalAlpha = rnd() * (1 - fog); ctx.fillRect(rnd() * w, rnd() * h * 0.5, 1.5, 1.5); }
    ctx.globalAlpha = 1;
  }

  /* Kopf aus der Skin-Textur (für das Target HUD) */
  function drawFace(canvas) {
    if (canvas.drawn === skin) return;
    canvas.width = canvas.height = 64;
    const ctx = canvas.getContext('2d');
    ctx.imageSmoothingEnabled = false;
    ctx.drawImage(skin, 8, 8, 8, 8, 4, 4, 56, 56);
    ctx.drawImage(skin, 40, 8, 8, 8, 0, 0, 64, 64);
    canvas.drawn = skin;
  }

  const views = {}; // weitere Ansichten (scene.js)

  function render(canvas, now) {
    const kind = canvas.dataset.view;
    if (kind === 'face') return drawFace(canvas);
    if (!program) return;
    const dpr = Math.min(devicePixelRatio || 1, 1.75);
    const w = Math.round(canvas.clientWidth * dpr), h = Math.round(canvas.clientHeight * dpr);
    if (!w || !h) return;
    if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; }
    if (glCanvas.width < w) glCanvas.width = w;
    if (glCanvas.height < h) glCanvas.height = h;
    gl.viewport(0, glCanvas.height - h, w, h);
    gl.depthMask(true);
    gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
    const t = still.matches ? 1.2 : now / 1000;
    const value = Number(canvas.closest('.stage')?.style.getPropertyValue('--i') || 0.6);
    const fog = canvas.dataset.fog === 'live' ? value : Number(canvas.dataset.fog || 0.3);
    if (views[kind]) views[kind].draw(canvas, t, w / h);
    else if (kind === 'terrain') drawTerrain(canvas, t, w / h, fog);
    else if (kind === 'hand') drawHand(canvas, t, w / h, value);
    else if (kind === 'item') drawItem(canvas, t, w / h);
    else drawPlayer(canvas, t, w / h);
    const ctx = canvas.getContext('2d');
    if (views[kind]?.paint) return views[kind].paint(ctx, glCanvas, w, h, canvas, t);
    ctx.clearRect(0, 0, w, h);
    backdrop(ctx, w, h, kind, fog, Number(canvas.dataset.seed || 3));
    ctx.drawImage(glCanvas, 0, 0, w, h, 0, 0, w, h);
  }

  function frame(now) {
    for (const canvas of document.querySelectorAll('canvas[data-view]')) {
      const rect = canvas.getBoundingClientRect();
      if (!rect.width || rect.bottom < -50 || rect.top > innerHeight + 50) continue;
      if (canvas.checkVisibility && !canvas.checkVisibility({ visibilityProperty: true, opacityProperty: true })) continue;
      render(canvas, now);
    }
    requestAnimationFrame(frame);
  }

  function setSkin(image) {
    skin = image ? paint(64, 64, (px, ctx) => ctx.drawImage(image, 0, 0)) : defaultSkin;
    if (gl) { gl.deleteTexture(textures.skin); textures.skin = upload(skin); }
  }

  function start() {
    // Ohne WebGL bleiben die 3D-Flächen leer, der Rest der Seite funktioniert weiter.
    if (gl) {
      try { init(); buildModels(); } catch (error) { console.warn('3D-Vorschau nicht verfügbar:', error.message); program = null; }
    }
    requestAnimationFrame(frame);
  }

  const core = {
    gl, views, loc, textures, draw, camera, mesh, upload, chain, move, rotX, rotY, rotZ, around, scale, box, quad, solidUV, random,
    buildWorld, figure, hexColor, still, models: () => models, program: () => program,
  };
  window.WVoxel = { start, setSkin, core };
})();
