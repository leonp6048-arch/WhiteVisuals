/* Bild unter dem Fuß: Eiswüste in der Polarnacht. Aurora-Himmel (aurora.js) dahinter, hier Horizont, Aetheris-Stern mit Lichtsäule,
   Schneedünen in Eisweiß und eine Schneewehe, die über die vordere Düne treibt. Ganz gezeichnet, keine Fotos. 30 fps, pausiert außer Sicht. */
(function () {
  'use strict';

  const canvas = document.querySelector('canvas[data-scene]');
  if (!canvas) return;
  const ctx = canvas.getContext('2d');
  const still = matchMedia('(prefers-reduced-motion: reduce)');
  const AURORA = [77, 255, 181], ICE = [232, 244, 251];
  const rgba = (c, a) => `rgba(${c[0]},${c[1]},${c[2]},${a})`;
  let w = 0, h = 0, dpr = 1, flakes = [], visible = false, last = 0, raf = 0;

  // Höhe einer Düne an der Stelle x (0..1): sanfte Wellen aus wenigen Sinus
  const ridge = (x, base, amp, seed) => base - amp * (0.55 * Math.sin(x * 5.1 + seed) + 0.3 * Math.sin(x * 11.3 + seed * 2.1) + 0.15 * Math.sin(x * 23 + seed * 3.7));
  const LAYERS = [ // Grundhöhe, Wellenhöhe (Anteil der Höhe), Saat, Farbe oben, Farbe unten
    [0.62, 0.035, 1.2, [38, 58, 64], [10, 18, 20]],
    [0.7, 0.05, 4.1, [78, 104, 112], [22, 34, 38]],
    [0.8, 0.06, 2.7, [150, 176, 186], [52, 70, 76]],
    [0.9, 0.08, 6.3, ICE, [150, 172, 182]],
  ];
  const horizon = () => h * 0.6, starX = () => w * 0.68;
  const front = (x) => ridge(x / w, LAYERS[3][0], LAYERS[3][1], LAYERS[3][2]) * h;

  // weicher runder Fleck als Vorlage für Schneeflocken und Wehen
  const sprite = document.createElement('canvas');
  sprite.width = sprite.height = 32;
  {
    const s = sprite.getContext('2d'), g = s.createRadialGradient(16, 16, 0, 16, 16, 16);
    g.addColorStop(0, 'rgba(255,255,255,1)');
    g.addColorStop(0.4, 'rgba(255,255,255,.55)');
    g.addColorStop(1, 'rgba(255,255,255,0)');
    s.fillStyle = g;
    s.fillRect(0, 0, 32, 32);
  }

  // Wehe: Teilchen steigen an der Dünenkante auf und treiben nach links, wie Staub hinter einem Reiter
  function spawn(f, fresh) {
    const x = w * (0.22 + Math.random() * 0.5);
    f.x = x;
    f.y = front(x) - Math.random() * 6;
    f.vx = -(30 + Math.random() * 70);
    f.vy = -(3 + Math.random() * 10);
    f.r = 2 + Math.random() * Math.random() * 16;
    f.life = 0;
    f.max = 2.5 + Math.random() * 4;
    if (fresh) f.life = Math.random() * f.max;
    return f;
  }

  function resize() {
    dpr = Math.min(window.devicePixelRatio || 1, 1.5);
    w = canvas.clientWidth;
    h = canvas.clientHeight;
    canvas.width = Math.round(w * dpr);
    canvas.height = Math.round(h * dpr);
    const n = Math.round(Math.min(900, w * 0.5));
    flakes = Array.from({ length: n }, () => spawn({}, true));
  }

  function star(x, y, size, t) {
    // Lichtsäule bis zum Horizont, Schein, dann der geschwungene Vierzack (dieselbe Form wie im Logo)
    const beam = ctx.createLinearGradient(0, y, 0, horizon());
    beam.addColorStop(0, rgba(ICE, 0.5));
    beam.addColorStop(1, rgba(AURORA, 0));
    ctx.fillStyle = beam;
    ctx.fillRect(x - 1, y, 2, horizon() - y);
    const pulse = 1 + 0.06 * Math.sin(t * 1.3);
    const glow = ctx.createRadialGradient(x, y, 0, x, y, size * 3.2 * pulse);
    glow.addColorStop(0, rgba(ICE, 0.55));
    glow.addColorStop(0.25, rgba(AURORA, 0.18));
    glow.addColorStop(1, rgba(AURORA, 0));
    ctx.fillStyle = glow;
    ctx.fillRect(x - size * 4, y - size * 4, size * 8, size * 8);
    const k = size / 74 * pulse, P = (px, py) => [x + (px - 120) * k, y + (py - 140) * k];
    ctx.beginPath();
    ctx.moveTo(...P(120, 66));
    ctx.bezierCurveTo(...P(123, 116), ...P(132, 132), ...P(170, 140));
    ctx.bezierCurveTo(...P(132, 148), ...P(123, 164), ...P(120, 214));
    ctx.bezierCurveTo(...P(117, 164), ...P(108, 148), ...P(70, 140));
    ctx.bezierCurveTo(...P(108, 132), ...P(117, 116), ...P(120, 66));
    ctx.fillStyle = '#ffffff';
    ctx.fill();
  }

  function draw(t, dt) {
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    ctx.clearRect(0, 0, w, h);
    // Leuchten am Horizont: Aurora spiegelt sich im Dunst
    const hz = horizon(), mist = ctx.createRadialGradient(starX(), hz, 0, starX(), hz, w * 0.6);
    mist.addColorStop(0, rgba(AURORA, 0.32));
    mist.addColorStop(0.5, rgba(AURORA, 0.08));
    mist.addColorStop(1, rgba(AURORA, 0));
    ctx.fillStyle = mist;
    ctx.fillRect(0, 0, w, h);
    star(starX(), h * 0.3, Math.max(18, Math.min(42, w * 0.024)), t);

    LAYERS.forEach(([base, amp, seed, top, bottom], i) => {
      const g = ctx.createLinearGradient(0, (base - amp) * h, 0, h);
      g.addColorStop(0, `rgb(${top})`);
      g.addColorStop(1, `rgb(${bottom})`);
      ctx.beginPath();
      ctx.moveTo(0, h);
      for (let x = 0; x <= w + 8; x += 8) ctx.lineTo(x, ridge(x / w, base, amp, seed) * h);
      ctx.lineTo(w, h);
      ctx.closePath();
      ctx.fillStyle = g;
      ctx.fill();
      // grüner Lichtsaum auf dem Kamm, nach vorn schwächer
      ctx.strokeStyle = rgba(AURORA, 0.35 - i * 0.07);
      ctx.lineWidth = 1.2;
      ctx.beginPath();
      for (let x = 0; x <= w + 8; x += 8) ctx[x ? 'lineTo' : 'moveTo'](x, ridge(x / w, base, amp, seed) * h);
      ctx.stroke();
    });

    // Schneewehe
    for (const f of flakes) {
      if (dt) {
        f.life += dt;
        f.x += f.vx * dt;
        f.y += f.vy * dt;
        f.vy -= 2 * dt;
        f.r += 3 * dt;
        if (f.life > f.max || f.x < -60) spawn(f, false);
      }
      // in Flugrichtung gestreckt: feine Schneefahnen statt Wattebäusche
      const p = f.life / f.max, a = Math.sin(Math.PI * p) * (f.r < 6 ? 0.5 : 0.12);
      ctx.globalAlpha = a;
      ctx.drawImage(sprite, f.x - f.r * 2.6, f.y - f.r * 0.7, f.r * 5.2, f.r * 1.4);
    }
    ctx.globalAlpha = 1;
  }

  function frame(now) {
    raf = 0;
    if (!visible) return;
    if (now - last >= 33) {
      const dt = last ? Math.min(0.1, (now - last) / 1000) : 0;
      last = now;
      draw(now / 1000, dt);
    }
    raf = requestAnimationFrame(frame);
  }

  resize();
  draw(0, 0);
  new ResizeObserver(() => { resize(); draw(last / 1000, 0); }).observe(canvas);
  new IntersectionObserver(([e]) => {
    visible = e.isIntersecting && !still.matches;
    if (visible && !raf) { last = 0; raf = requestAnimationFrame(frame); }
  }).observe(canvas);
})();
