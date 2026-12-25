/* Bewegung der Startseite, nur Schmuck (alles aria-hidden): fließende Nordlicht-Seide hinter der ganzen Seite (WebGL, folgt der Maus),
   schwebende Modulnamen, eine Linie mit dem Aetheris-Stern, die mit dem Scrollen gezeichnet wird, große Laufschriften zwischen den
   Abschnitten, Überschriften und Karten, die räumlich auftauchen. Bei „Bewegung reduzieren“ bleibt die Seite, wie sie ist. */
(function () {
  if (matchMedia('(prefers-reduced-motion: reduce)').matches) return;
  const root = document.documentElement, home = document.getElementById('home');
  if (!home || !('IntersectionObserver' in window)) return;
  const $$ = (s) => [...home.querySelectorAll(s)];
  const fine = matchMedia('(pointer: fine)').matches;
  const mouse = { x: innerWidth / 2, y: innerHeight / 2, sx: innerWidth / 2, sy: innerHeight / 2, seen: false };
  addEventListener('pointermove', (e) => { if (e.pointerType !== 'touch') { mouse.x = e.clientX; mouse.y = e.clientY; mouse.seen = true; } }, { passive: true });
  const make = (tag, cls, parent) => {
    const el = document.createElement(tag);
    el.className = cls;
    el.setAttribute('aria-hidden', 'true');
    parent.append(el);
    return el;
  };
  root.classList.add('mo');

  /* ---------- Seide: dieselbe Formel wie im Menü des Mods (panelglass.fsh) ---------- */
  const silk = (() => {
    const canvas = make('canvas', 'mo-silk', document.body);
    const gl = canvas.getContext('webgl', { alpha: false, antialias: false, powerPreference: 'low-power' });
    if (!gl) { canvas.remove(); return null; }
    const shader = (type, source) => {
      const s = gl.createShader(type);
      gl.shaderSource(s, source);
      gl.compileShader(s);
      return s;
    };
    const program = gl.createProgram();
    gl.attachShader(program, shader(gl.VERTEX_SHADER, 'attribute vec2 a;void main(){gl_Position=vec4(a,0.,1.);}'));
    gl.attachShader(program, shader(gl.FRAGMENT_SHADER, `precision highp float;
      uniform vec2 res, mouse; uniform float time, scroll, power;
      void main() {
        vec2 p = (gl_FragCoord.xy - res * .5) / res.y, m = (mouse - res * .5) / res.y, d = p - m;
        float near = exp(-dot(d, d) * 7.);
        p += d * near * .55 + vec2(-d.y, d.x) * near * .5;      // die Maus schiebt und verdreht den Stoff
        p.y -= scroll * .35;
        vec2 q = mat2(.82, .57, -.57, .82) * p * 1.55;
        for (int i = 1; i < 5; i++) {
          float f = float(i);
          q.x += .7 / f * sin(f * 1.35 * q.y + time * (.05 + .024 * f) + f * 1.7);
          q.y += .5 / f * cos(f * 1.15 * q.x - time * (.036 + .03 * f) + f * 2.3);
        }
        float wave = .5 + .5 * sin(q.x * 1.6 + q.y * 4.2), fold = smoothstep(.2, 1., wave), shine = .62 + .38 * sin(q.x * 1.7 - q.y * 1.3);
        float v = fold * fold * shine;
        vec3 deep = vec3(.0, .16, .12), aurora = vec3(.30, 1., .71), ice = vec3(.91, .96, .98);
        vec3 c = mix(deep, aurora, smoothstep(.05, .75, v)) * v;
        c = mix(c, ice, smoothstep(.62, 1., v) * .55);
        c += aurora * near * .05;
        float edge = smoothstep(1.25, .25, length((gl_FragCoord.xy / res - .5) * vec2(1.3, 1.1)));
        float grain = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - .5;
        gl_FragColor = vec4(c * power * edge + grain * .012, 1.);
      }`));
    gl.linkProgram(program);
    if (!gl.getProgramParameter(program, gl.LINK_STATUS)) { canvas.remove(); return null; }
    gl.useProgram(program);
    gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer());
    gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW);
    gl.enableVertexAttribArray(0);
    gl.bindAttribLocation(program, 0, 'a');
    gl.vertexAttribPointer(gl.getAttribLocation(program, 'a'), 2, gl.FLOAT, false, 0, 0);
    const u = Object.fromEntries(['res', 'mouse', 'time', 'scroll', 'power'].map((n) => [n, gl.getUniformLocation(program, n)]));
    let share = 0.5, slow = 0, lost = false;
    const size = () => {
      canvas.width = Math.max(1, Math.round(innerWidth * share));
      canvas.height = Math.max(1, Math.round(innerHeight * share));
      gl.viewport(0, 0, canvas.width, canvas.height);
    };
    size();
    addEventListener('resize', size, { passive: true });
    canvas.addEventListener('webglcontextlost', () => { lost = true; canvas.remove(); root.classList.remove('mo-gl'); });
    root.classList.add('mo-gl'); // ersetzt die Bänder im Kopf (js/aurora.js)
    return (now, dt) => {
      if (lost) return;
      // schwache Grafik: gröber zeichnen statt ruckeln
      slow = dt > 34 ? slow + 1 : Math.max(0, slow - 1);
      if (slow > 45 && share > 0.2) { share *= 0.7; slow = 0; size(); }
      const down = Math.min(1, scrollY / innerHeight);
      gl.uniform2f(u.res, canvas.width, canvas.height);
      gl.uniform2f(u.mouse, mouse.seen ? mouse.sx * share : -9999, (innerHeight - mouse.sy) * share);
      gl.uniform1f(u.time, now / 1000);
      gl.uniform1f(u.scroll, scrollY / innerHeight);
      gl.uniform1f(u.power, 0.72 - 0.4 * down); // im Kopf kräftig, hinter Text ruhiger
      gl.drawArrays(gl.TRIANGLES, 0, 3);
    };
  })();

  /* ---------- Schwebende Modulnamen: nah = groß und schnell, die Maus drückt sie weg ---------- */
  const layer = make('div', 'mo-names', document.body);
  const modules = (window.WV_MODULES?.modules || []).map((m) => m.name[1]).filter((n) => n.length < 18);
  let seed = 7;
  const random = () => ((seed = (seed * 16807) % 2147483647) - 1) / 2147483646;
  const total = Math.min(modules.length, innerWidth < 760 ? 9 : 20);
  const names = Array.from({ length: total }, (_, i) => {
    const el = make('span', `mo-name mo-name-${i % 3}`, layer), depth = 0.35 + random() * 0.65;
    el.textContent = modules[Math.floor((i + random()) * modules.length / total)]; // jedes höchstens einmal
    el.style.fontSize = `${0.8 + depth * 1.1}rem`;
    el.style.opacity = 0.07 + depth * 0.15;
    return { el, depth, x: (i * 0.618) % 1, y: (i + random() * 0.6) / total, turn: random() * 16 - 8, phase: random() * 6.3, px: 0, py: 0 };
  });

  /* ---------- Linie mit Stern: so weit gezeichnet, wie die Seite gescrollt ist ---------- */
  const trail = make('div', 'mo-trail', document.body);
  trail.innerHTML = '<svg><path/></svg><i><svg viewBox="0 0 48 48"><use href="#mark"/></svg></i>';
  const path = trail.querySelector('path'), comet = trail.querySelector('i');
  let length = 0;
  const lay = () => { // in Bildpunkten, damit Stern und Linienende zusammenbleiben
    const curve = [-0.02, 0.86, 0.18, 0.85, 0.33, 0.7, 0.47, 0.48, 0.61, 0.26, 0.76, 0.09, 1.02, 0.14].map((v, i) => Math.round(v * (i % 2 ? innerHeight : innerWidth)));
    path.setAttribute('d', `M${curve.slice(0, 2)}C${curve.slice(2, 8)} ${curve.slice(8)}`);
    length = path.getTotalLength();
    path.style.strokeDasharray = length;
  };
  lay();
  addEventListener('resize', lay, { passive: true });

  /* ---------- Laufschriften: schneller und schräger, je schneller gescrollt wird ---------- */
  const bands = [['film', 'nav.film', 1], ['more', 'more.title', -1], ['tarife', 'nav.pricing', 1], ['support', 'nav.support', -1]].map(([id, key, dir]) => {
    const section = document.getElementById(id);
    if (!section) return null;
    const link = document.querySelector(`.island-link[href="#${id}"] [data-i18n]`);
    const box = document.createElement('div');
    box.className = 'mo-band';
    box.setAttribute('aria-hidden', 'true');
    const row = make('div', 'mo-row', box);
    for (let i = 0; i < 12; i++) {
      const word = document.createElement('span');
      word.dataset.i18n = link?.dataset.i18n || key; // app.js übersetzt sie mit
      row.append(word);
      row.insertAdjacentHTML('beforeend', '<svg viewBox="0 0 48 48"><use href="#mark"/></svg>');
    }
    section.before(box);
    const band = { row, dir, x: 0, visible: false, half: 0 };
    new IntersectionObserver(([e]) => { band.visible = e.isIntersecting; band.half = row.scrollWidth / 6; }).observe(box);
    return band;
  }).filter(Boolean);

  /* ---------- Auftauchen: Überschriften aus der Maske, Karten räumlich gestaffelt, Zahlen zählen hoch ---------- */
  const count = (el) => {
    const end = Number(el.textContent);
    if (!end) return;
    const start = performance.now();
    const step = (now) => {
      const t = Math.min(1, (now - start) / 1400);
      el.textContent = Math.round(end * (1 - (1 - t) ** 4));
      if (t < 1) requestAnimationFrame(step);
    };
    requestAnimationFrame(step);
  };
  const enter = new IntersectionObserver((entries) => {
    for (const { target, isIntersecting } of entries) {
      if (!isIntersecting) continue;
      enter.unobserve(target);
      target.classList.add('mo-in');
      if (target.matches('dd')) count(target);
    }
  }, { rootMargin: '0px 0px -10% 0px' });
  $$('.x-head h2, .x-band-title, .x-final h2').forEach((el) => { el.classList.add('mo-head'); enter.observe(el); });
  $$('.x-stats dd').forEach((el) => enter.observe(el));
  for (const group of ['.x-board > *', '.x-bento > *', '.x-ways > *', '.x-stats > *']) {
    $$(group).forEach((el, i) => { el.classList.add('mo-card'); el.style.setProperty('--n', i % 4); enter.observe(el); });
  }

  /* ---------- Karten neigen sich zur Maus und tragen ihr Licht, große Knöpfe ziehen sie an ---------- */
  if (fine) {
    home.addEventListener('pointermove', (e) => {
      const card = e.target.closest('.x-view, .x-mock, .plan');
      if (card) {
        const r = card.getBoundingClientRect(), x = (e.clientX - r.left) / r.width, y = (e.clientY - r.top) / r.height;
        card.classList.add('mo-tilt');
        card.style.setProperty('--rx', `${(0.5 - y) * 9}deg`);
        card.style.setProperty('--ry', `${(x - 0.5) * 11}deg`);
        card.style.setProperty('--lx', `${x * 100}%`);
        card.style.setProperty('--ly', `${y * 100}%`);
      }
      const button = e.target.closest('.btn-lg');
      if (button) {
        const r = button.getBoundingClientRect();
        button.style.translate = `${(e.clientX - r.left - r.width / 2) * 0.18}px ${(e.clientY - r.top - r.height / 2) * 0.28}px`;
      }
    }, { passive: true });
    home.addEventListener('pointerout', (e) => {
      const card = e.target.closest('.mo-tilt'), button = e.target.closest('.btn-lg');
      if (card && !card.contains(e.relatedTarget)) for (const p of ['--rx', '--ry']) card.style.setProperty(p, '0deg');
      if (button && !button.contains(e.relatedTarget)) button.style.translate = '';
    }, { passive: true });
  }

  /* ---------- Kopf startet, sobald das Intro weg ist ---------- */
  const intro = document.getElementById('intro');
  const go = () => { if (!intro || intro.hidden || intro.classList.contains('gone')) { root.classList.add('mo-go'); return true; } return false; };
  // app.js entscheidet erst nach diesem Skript, ob das Intro läuft
  const watch = new MutationObserver(() => { if (go()) watch.disconnect(); });
  if (intro) watch.observe(intro, { attributes: true }); else go();

  /* ---------- Ein gemeinsamer Takt ---------- */
  const gui = home.querySelector('.x-gui > .am');
  let last = performance.now(), lastY = scrollY, speed = 0;
  const frame = (now) => {
    requestAnimationFrame(frame);
    const dt = Math.min(100, now - last), k = dt / 16.7;
    last = now;
    if (document.hidden) return;
    speed += ((scrollY - lastY) / k - speed) * 0.12;
    lastY = scrollY;
    mouse.sx += (mouse.x - mouse.sx) * 0.07 * k;
    mouse.sy += (mouse.y - mouse.sy) * 0.07 * k;
    silk?.(now, dt);
    if (home.hidden || root.classList.contains('cos-page')) return;
    const w = innerWidth, h = innerHeight, room = h + 160;
    for (const n of names) {
      const y = (((n.y * room - scrollY * n.depth * 0.35 - now * 0.006 * n.depth) % room) + room) % room - 80;
      const x = n.x * w - 60 + Math.sin(now / 5200 + n.phase) * 26 * n.depth;
      const dx = x + n.px + 50 - mouse.sx, dy = y + n.py + 12 - mouse.sy, far = Math.hypot(dx, dy) || 1;
      const push = mouse.seen ? Math.max(0, 1 - far / 230) * 90 * n.depth : 0;
      n.px += (dx / far * push - n.px) * 0.08 * k;
      n.py += (dy / far * push - n.py) * 0.08 * k;
      n.el.style.transform = `translate3d(${x + n.px}px,${y + n.py}px,0) rotate(${n.turn + n.px * 0.12}deg)`;
    }
    const at = Math.min(1, Math.max(0, scrollY / Math.max(1, root.scrollHeight - h))), drawn = 0.12 + 0.88 * at;
    path.style.strokeDashoffset = length * (1 - drawn);
    const point = path.getPointAtLength(length * drawn);
    comet.style.transform = `translate3d(${point.x}px,${point.y}px,0) rotate(${at * 720}deg) scale(${1 + Math.min(0.8, Math.abs(speed) / 40)})`;
    for (const band of bands) {
      if (!band.visible || !band.half) continue;
      band.x = (band.x + (1.1 + Math.abs(speed) * 0.55) * k) % band.half;
      band.row.style.transform = `translate3d(${band.dir > 0 ? -band.x : band.x - band.half}px,0,0) skewX(${Math.max(-14, Math.min(14, -speed * 0.35))}deg)`;
    }
    if (gui) { // das Menü liegt erst schräg im Raum und richtet sich beim Scrollen auf
      const lean = Math.max(0, Math.min(1, (gui.parentElement.getBoundingClientRect().top - h * 0.18) / (h * 0.6)));
      gui.style.transform = lean > 0.001 ? `rotateX(${lean * 24}deg) scale(${1 - lean * 0.06})` : '';
    }
  };
  requestAnimationFrame(frame);
})();
