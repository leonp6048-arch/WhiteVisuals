/* Shader-Szene: Himmels-Shader, Ego-Ansicht mit Übungsfigur, Effekten, Hand-Outline, Wetter, Bloom und Motion Blur. */
(function () {
  'use strict';
  const core = window.WVoxel.core;
  const { gl, views, draw, camera, mesh, upload, chain, move, rotX, rotY, rotZ, around, scale, random } = core;

  const SKY_IDS = ['nebula', 'aurora', 'galaxy', 'sunset', 'lava'];
  /* je Himmel: Nebelfarbe am Horizont, Lichtfarbe der Landschaft, Akzent für Effekte */
  const MOOD = {
    nebula: { fog: [0.14, 0.07, 0.27], light: [0.86, 0.76, 1.12], accent: [0.72, 0.42, 1] },
    aurora: { fog: [0.02, 0.13, 0.15], light: [0.7, 1.06, 1], accent: [0.25, 1, 0.65] },
    galaxy: { fog: [0.05, 0.05, 0.13], light: [0.8, 0.84, 1.08], accent: [0.45, 0.65, 1] },
    sunset: { fog: [0.86, 0.47, 0.38], light: [1.16, 0.92, 0.76], accent: [1, 0.72, 0.25] },
    lava: { fog: [0.38, 0.08, 0.03], light: [1.18, 0.7, 0.54], accent: [1, 0.38, 0.1] },
  };

  const SKY_VS = 'attribute vec2 p; varying vec2 v; void main() { v = p; gl_Position = vec4(p, 0.999, 1.0); }';
  const SKY_FS = `precision mediump float;
    varying vec2 v; uniform float time, aspect, yaw, pitch, mode, light;
    float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
    float noise(vec2 p) { vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f);
      return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y); }
    float fbm(vec2 p) { float s = 0.0, a = 0.5; for (int i = 0; i < 5; i++) { s += a * noise(p); p *= 2.03; a *= 0.5; } return s; }
    float stars(vec3 d, float amount) { vec3 c = floor(d * 170.0); float h = fract(sin(dot(c, vec3(12.99, 78.23, 37.72))) * 4375.85);
      return step(1.0 - amount, h) * (0.65 + 0.35 * sin(time * 2.0 + h * 900.0)); }
    void main() {
      float k = tan(0.6);
      vec3 d = normalize(vec3(v.x * k * aspect, v.y * k, -1.0));
      d = vec3(d.x, d.y * cos(pitch) - d.z * sin(pitch), d.y * sin(pitch) + d.z * cos(pitch));
      d = vec3(d.x * cos(yaw) - d.z * sin(yaw), d.y, d.x * sin(yaw) + d.z * cos(yaw));
      float az = atan(d.x, -d.z), h = max(d.y, 0.0);
      vec2 s = vec2(az * 1.6, h * 3.0);
      vec3 col;
      if (mode < 0.5) {
        col = mix(vec3(0.14, 0.07, 0.27), vec3(0.02, 0.01, 0.08), smoothstep(0.0, 0.8, h));
        col += vec3(0.7, 0.2, 0.9) * pow(fbm(s * 1.6 + fbm(s * 3.0 + time * 0.03)), 3.0) * 2.4;
        col += vec3(0.1, 0.5, 1.0) * pow(fbm(s * 2.3 + 7.0 - time * 0.02), 3.5) * 2.8 + stars(d, 0.004);
      } else if (mode < 1.5) {
        col = mix(vec3(0.02, 0.13, 0.15), vec3(0.0, 0.01, 0.06), smoothstep(0.0, 0.7, h));
        for (int i = 0; i < 3; i++) {
          float n = float(i);
          float y = 0.2 + n * 0.13 + (fbm(vec2(az * 2.0 + n * 3.1 + time * 0.07, time * 0.05)) - 0.5) * 0.45;
          float band = exp(-abs(h - y) * (h > y ? 7.0 : 30.0));
          float rays = 0.45 + 0.55 * noise(vec2(az * 42.0 + n * 9.0, time * 0.7));
          col += mix(vec3(0.1, 1.0, 0.55), vec3(0.5, 0.3, 1.0), n / 2.0) * band * rays * 0.7;
        }
        col += stars(d, 0.003);
      } else if (mode < 2.5) {
        col = mix(vec3(0.05, 0.05, 0.13), vec3(0.004, 0.004, 0.02), smoothstep(0.0, 0.6, h));
        float off = h - 0.36 - az * 0.28; float m = exp(-off * off * 16.0); float n = fbm(s * 3.2 + time * 0.01);
        col += m * (vec3(0.5, 0.36, 0.85) * n * 1.1 + vec3(1.0, 0.78, 0.52) * pow(n, 3.0) * 2.0 * exp(-az * az * 1.6));
        col *= 1.0 - m * 0.55 * smoothstep(0.46, 0.72, fbm(s * 6.0));
        col += stars(d, 0.006) + stars(d * 1.7, 0.05) * m;
      } else if (mode < 3.5) {
        col = mix(vec3(1.0, 0.58, 0.28), vec3(0.88, 0.3, 0.46), smoothstep(0.0, 0.24, h));
        col = mix(col, vec3(0.17, 0.14, 0.44), smoothstep(0.18, 0.75, h));
        float sun = dot(d, normalize(vec3(0.3, 0.17, -1.0)));
        col += vec3(1.0, 0.9, 0.62) * smoothstep(0.9972, 0.9984, sun) + vec3(1.0, 0.55, 0.2) * pow(max(sun, 0.0), 40.0) * 0.65;
        float cloud = smoothstep(0.48, 0.8, fbm(vec2(az * 2.4 + time * 0.02, h * 12.0)));
        col = mix(col, vec3(1.0, 0.66, 0.6), cloud * 0.65 * smoothstep(0.03, 0.2, h) * (1.0 - smoothstep(0.45, 0.7, h)));
      } else {
        col = mix(vec3(0.46, 0.08, 0.02), vec3(0.07, 0.01, 0.02), smoothstep(0.0, 0.7, h));
        float n = fbm(s * 2.2 + vec2(time * 0.06, -time * 0.03));
        float vein = pow(1.0 - abs(fbm(s * 3.0 + n * 2.0 + time * 0.04) - 0.5) * 2.0, 9.0);
        col += vec3(1.0, 0.42, 0.05) * vein * 0.9 + vec3(0.55, 0.06, 0.0) * n * n + vec3(1.0, 0.5, 0.1) * stars(d, 0.003);
      }
      gl_FragColor = vec4(col * light, 1.0);
    }`;

  let sky = null;
  function drawSky(id, t, aspect, yaw, pitch, light) {
    if (!sky) {
      const program = gl.createProgram();
      for (const [type, source] of [[gl.VERTEX_SHADER, SKY_VS], [gl.FRAGMENT_SHADER, SKY_FS]]) {
        const shader = gl.createShader(type);
        gl.shaderSource(shader, source);
        gl.compileShader(shader);
        if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS)) console.warn(gl.getShaderInfoLog(shader));
        gl.attachShader(program, shader);
      }
      gl.bindAttribLocation(program, 0, 'p');
      gl.linkProgram(program);
      const buffer = gl.createBuffer();
      gl.bindBuffer(gl.ARRAY_BUFFER, buffer);
      gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW);
      sky = { program, buffer, loc: Object.fromEntries(['time', 'aspect', 'yaw', 'pitch', 'mode', 'light'].map((n) => [n, gl.getUniformLocation(program, n)])) };
    }
    gl.useProgram(sky.program);
    gl.disable(gl.DEPTH_TEST);
    const own = ['p', 'n', 'uv', 'ao'].map((name) => core.loc[name]);
    own.forEach((i) => gl.disableVertexAttribArray(i));
    gl.bindBuffer(gl.ARRAY_BUFFER, sky.buffer);
    gl.enableVertexAttribArray(0);
    gl.vertexAttribPointer(0, 2, gl.FLOAT, false, 8, 0);
    for (const [name, value] of Object.entries({ time: t % 600, aspect, yaw, pitch, mode: SKY_IDS.indexOf(id), light })) gl.uniform1f(sky.loc[name], value);
    gl.drawArrays(gl.TRIANGLES, 0, 3);
    gl.disableVertexAttribArray(0);
    own.forEach((i) => gl.enableVertexAttribArray(i));
    gl.enable(gl.DEPTH_TEST);
    gl.useProgram(core.program());
  }

  views.sky = {
    draw(canvas, t, aspect) {
      const id = canvas.dataset.sky ?? SKY_IDS[Math.floor(t / 3.5) % SKY_IDS.length];
      drawSky(id, t, aspect, Math.sin(t * 0.1) * 0.4, 0.32, 1);
    },
  };

  /* ---------- Drahtgitter-Partikel ---------- */

  let wires = null;
  function wireMeshes() {
    if (wires) return wires;
    const line = (list) => mesh(list.flatMap((pair) => pair.flatMap((p) => [...p, 0, 1, 0, 8 / 64, 56 / 64, 2])), gl.LINES);
    const corners = [0, 1, 2, 3, 4, 5, 6, 7].map((i) => [i & 1 ? 0.5 : -0.5, i & 2 ? 0.5 : -0.5, i & 4 ? 0.5 : -0.5]);
    const cube = [];
    for (let i = 0; i < 8; i++) for (const bit of [1, 2, 4]) if (!(i & bit)) cube.push([corners[i], corners[i | bit]]);
    const ring = [[0.45, 0, 0], [0, 0, 0.45], [-0.45, 0, 0], [0, 0, -0.45]];
    const diamond = ring.flatMap((p, i) => [[p, ring[(i + 1) % 4]], [p, [0, 0.7, 0]], [p, [0, -0.7, 0]]]);
    wires = { cube: line(cube), diamond: line(diamond) };
    return wires;
  }

  /* ---------- Ego-Szene ---------- */

  const SIZE = 56;
  const C = (SIZE - 1) / 2;
  const GROUND = 4.5;
  const DUMMY = [C - 1.5, GROUND, C + 8.9];
  const DUMMY_LOOK = { cape: 'cape_blade', hat: 'none', trail: 'none', particles: 'none' };
  let world = null;

  const defaults = () => ({
    sky: 'nebula', weather: 'clear', day: 0.75, yaw: -0.04, pitch: -0.11, hitAt: -9, jumpAt: -9, killedAt: -9, health: 20, hits: 0, kills: 0, bursts: [], fps: 60,
    fx: { target: true, jump: true, particles: true, outline: true, texture: true, overlay: false, blur: false },
  });

  const glow = (position, size, color, alpha = 1, turn = 0) => draw(core.models().glow, 'atlas', chain(move(...position), rotY(turn), scale(...size)), alpha, color, 1);
  const wire = (kind, position, size, color, turn = 0, tilt = 0) => draw(wireMeshes()[kind], 'atlas', chain(move(...position), rotY(turn), rotX(tilt), scale(...size)), 1, color, 1);

  function effects(g, t, mood) {
    const alive = t - g.killedAt > 1.4;
    const recent = t - g.hitAt < 0.7;
    if (alive) {
      const shake = t - g.hitAt < 0.25 ? Math.sin(t * 70) * 0.05 : 0;
      core.figure(chain(move(DUMMY[0] + shake, DUMMY[1], DUMMY[2]), scale(0.057), rotY(0.18)), DUMMY_LOOK, t, [1, 1, 1]);
    }
    if (g.fx.target && alive) { // rotierende Ringe: schneller und rot bei Treffern
      const speed = recent ? 10 : 2.4;
      const color = recent ? [1, 0.16, 0.22] : mood.accent;
      for (const ring of [0, 1]) {
        const y = GROUND + 0.25 + (Math.sin(t * speed * 0.55 + ring * Math.PI) + 1) * 0.82;
        for (let i = 0; i < 40; i++) {
          if (i % 20 > 14) continue;
          const a = (i / 40) * Math.PI * 2 + t * speed * (ring ? -1 : 1);
          glow([DUMMY[0] + Math.cos(a) * 0.78, y, DUMMY[2] + Math.sin(a) * 0.78], [0.1, 0.045, 0.1], color, 0.99, -a);
        }
      }
    }
    if (g.fx.jump) { // Ring und Blockwelle am Boden
      const since = t - g.jumpAt;
      const phase = since < 1.2 ? since / 1.2 : (t % 3.8) / 1.2;
      if (phase < 1) {
        const centre = [C + 1.2, GROUND, C + 8.4], radius = 0.2 + phase * 3.2;
        for (let i = 0; i < 56; i++) {
          const a = (i / 56) * Math.PI * 2;
          glow([centre[0] + Math.cos(a) * radius, GROUND + 0.07, centre[2] + Math.sin(a) * radius], [0.13, 0.05, 0.13], mood.accent, 1 - phase * 0.6, -a);
        }
        for (let x = Math.floor(C) - 2; x <= C + 5; x++) for (let z = Math.floor(C) + 5; z <= C + 12; z++) {
          const off = Math.abs(Math.hypot(x - centre[0], z - centre[2]) - radius);
          if (off < 0.6) glow([x, GROUND + (0.6 - off) * 0.28, z], [0.94, 0.06, 0.94], mood.accent, 0.4 * (1 - phase));
        }
      }
    }
    if (g.fx.particles) {
      const rnd = random(91);
      for (let i = 0; i < 38; i++) {
        const x = C - 7 + rnd() * 14, z = C + 1 + rnd() * 11, y = GROUND + 0.3 + ((rnd() * 4 + t * (0.12 + rnd() * 0.2)) % 4);
        const size = 0.07 + rnd() * 0.09;
        wire('diamond', [x + Math.sin(t * 0.7 + i) * 0.5, y, z], [size, size, size], i % 3 ? mood.accent : [1, 1, 1], t + i, Math.sin(t + i));
      }
    }
    g.bursts = g.bursts.filter((b) => t - b.at < (b.kill ? 1.6 : 1));
    for (const burst of g.bursts) {
      const age = t - burst.at;
      const rnd = random(Math.floor(burst.at * 977) + 3);
      for (let i = 0; i < (burst.kill ? 90 : 16); i++) {
        const a = rnd() * 6.283, up = rnd() * 2 - 0.6, speed = (burst.kill ? 2.2 : 1.3) * (0.4 + rnd());
        const position = [DUMMY[0] + Math.cos(a) * speed * age, GROUND + 1.25 + up * speed * age - age * age * 1.4, DUMMY[2] + Math.sin(a) * speed * age];
        const fade = Math.max(0, 1 - age / (burst.kill ? 1.6 : 1));
        const color = burst.kill ? [mood.accent, [1, 1, 1], [1, 0.45, 0.2]][i % 3] : i % 2 ? mood.accent : [1, 1, 1];
        if (burst.kill) glow(position, [0.14 * fade, 0.14 * fade, 0.14 * fade], color, 0.99, t * 4 + i);
        else wire(i % 2 ? 'cube' : 'diamond', position, [0.18 * fade, 0.18 * fade, 0.18 * fade], color, t * 5 + i, t * 3);
      }
    }
    if (g.fx.overlay) { // Block-Overlay und Hitbox
      const pulse = 0.75 + 0.25 * Math.sin(t * 5);
      const color = mood.accent.map((v) => v * pulse);
      wire('cube', [C + 1, GROUND - 0.49, C + 10], [1.02, 1.02, 1.02], color);
      glow([C + 1, GROUND + 0.02, C + 10], [1, 0.02, 1], color, 0.25);
      if (alive) wire('cube', [DUMMY[0], GROUND + 0.98, DUMMY[2]], [0.95, 1.95, 0.62], [1, 1, 1], 0.18);
    }
  }

  /* Arm und Schwert; mit leuchtender Umrandung, optional ohne Textur */
  function hand(g, t, aspect, mood) {
    gl.depthMask(true);
    gl.clear(gl.DEPTH_BUFFER_BIT);
    camera([0, 0, 40], [0, 0, 0], 0.7, aspect, undefined, 0.2);
    const age = t - g.hitAt;
    const swing = age >= 0 && age < 0.35 ? Math.sin((age / 0.35) * Math.PI) : 0;
    const models = core.models();
    const place = (dx, dy) => chain(move(dx + Math.max(3, aspect * 14.6 - 9), dy - 6.5 + Math.sin(t * 1.8) * 0.22, 0), around(10, -13, 0, chain(rotZ(0.75 * swing), rotX(-0.9 * swing))), scale(0.72));
    const both = (root, alpha, tint, solid) => {
      draw(models.handArm, 'skin', chain(root, move(8, -8.5, 0), rotZ(Math.PI + 0.6), rotX(0.35), rotY(0.5), scale(1.35)), alpha, tint, solid);
      draw(models.sword, 'sword', chain(root, move(3.4, -1.8, 1.5), rotZ(0.62), rotY(-0.55), move(5.8, 5.4, 0)), alpha, tint, solid);
    };
    if (g.fx.outline) for (let i = 0; i < 8; i++) both(place(Math.cos((i * Math.PI) / 4) * 0.34, Math.sin((i * Math.PI) / 4) * 0.34), 0.99, mood.accent, 1);
    if (g.fx.texture) both(place(0, 0), 1);
    else both(place(0, 0), 0.5, mood.accent.map((v) => v * 0.35), 1);
  }

  const last = new WeakMap();
  views.game = {
    draw(canvas, t, aspect) {
      const g = (canvas.game ??= defaults());
      const before = last.get(canvas);
      if (before && t > before) g.fps += (Math.min(240, 1 / (t - before)) - g.fps) * 0.05;
      last.set(canvas, t);
      const mood = MOOD[g.sky];
      const light = 0.4 + g.day * 0.8;
      drawSky(g.sky, t, aspect, g.yaw, g.pitch, 0.55 + g.day * 0.6);
      world ??= core.buildWorld(14, SIZE);
      const jump = t - g.jumpAt;
      const eye = [C + 0.2, 7 + Math.sin(t * 1.6) * 0.025 + (jump >= 0 && jump < 0.6 ? Math.sin((jump / 0.6) * Math.PI) * 1.1 : 0), C + 13.6];
      const target = [eye[0] + Math.sin(g.yaw) * Math.cos(g.pitch), eye[1] + Math.sin(g.pitch), eye[2] - Math.cos(g.yaw) * Math.cos(g.pitch)];
      const fog = mood.fog.map((v) => v * (0.5 + g.day * 0.6));
      camera(eye, target, 1.2, aspect, [11, g.weather === 'clear' ? 0.03 : 0.05, fog], 0, 0.1);
      const tint = mood.light.map((v) => v * light);
      draw(world.land, 'atlas', undefined, 1, tint);
      draw(world.posts, 'atlas', undefined, 1, tint.map((v) => Math.max(1, v)));
      effects(g, t, mood);
      hand(g, t, aspect, mood);
    },
    /* Nachbearbeitung: Motion Blur, Bloom, Wetter */
    paint(ctx, source, w, h, canvas, t) {
      const g = canvas.game;
      ctx.globalCompositeOperation = 'source-over';
      ctx.globalAlpha = g.fx.blur ? 0.38 : 1;
      ctx.drawImage(source, 0, 0, w, h, 0, 0, w, h);
      const small = (canvas.bloom ??= document.createElement('canvas'));
      small.width = Math.max(1, w >> 3);
      small.height = Math.max(1, h >> 3);
      const soft = small.getContext('2d');
      soft.filter = 'brightness(.8) contrast(1.8)';
      soft.drawImage(ctx.canvas, 0, 0, small.width, small.height);
      ctx.globalCompositeOperation = 'screen';
      ctx.globalAlpha = 0.34;
      ctx.drawImage(small, 0, 0, w, h);
      ctx.globalCompositeOperation = 'source-over';
      ctx.globalAlpha = 1;
      if (g.weather === 'clear') return;
      const rnd = random(17);
      ctx.strokeStyle = ctx.fillStyle = 'rgba(215,232,255,.6)';
      ctx.lineWidth = Math.max(1, w / 900);
      for (let i = 0; i < 260; i++) {
        const speed = 0.5 + rnd() * 0.5, x = rnd() * w, phase = rnd();
        if (g.weather === 'rain') {
          const y = ((phase + t * speed * 1.5) % 1) * h;
          ctx.beginPath(); ctx.moveTo(x, y); ctx.lineTo(x - h * 0.012, y + h * 0.05); ctx.stroke();
        } else {
          const y = ((phase + t * speed * 0.14) % 1) * h;
          ctx.beginPath(); ctx.arc(x + Math.sin(t + i) * 8, y, (h / 420) * (0.6 + speed), 0, 7); ctx.fill();
        }
      }
    },
  };

  window.WScene = { SKY_IDS, defaults };
})();
