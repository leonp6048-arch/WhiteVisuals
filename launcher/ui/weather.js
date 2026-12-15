/* Leises Wetter über der Landschaft: Blüten, Pollen, Blätter oder Schnee auf einer Zeichenfläche. Ruht, wenn der Start-Reiter zu ist. */
(function () {
  'use strict';
  const KINDS = {
    spring: { count: 46, fall: 26, wind: 22, colors: ['#ffc2d8', '#ffe1ec', '#ffa9c9'], shape: 'petal' },
    summer: { count: 60, fall: -7, wind: 8, colors: ['#ffeeb0', '#fff7d6'], shape: 'glow' },
    autumn: { count: 42, fall: 40, wind: 34, colors: ['#e2702a', '#f0a13a', '#b9431f'], shape: 'petal' },
    winter: { count: 130, fall: 46, wind: 16, colors: ['#ffffff', '#e4efff'], shape: 'glow' },
    aurora: { count: 70, fall: 24, wind: 10, colors: ['#ffffff', '#cfe4ff'], shape: 'glow' },
  };
  function start(canvas, kind) {
    const spec = KINDS[kind];
    cancelAnimationFrame(canvas.frame);
    const g = canvas.getContext('2d');
    g.clearRect(0, 0, canvas.width, canvas.height);
    if (!spec || matchMedia('(prefers-reduced-motion: reduce)').matches) return;
    const bits = Array.from({ length: spec.count }, () => ({ x: Math.random(), y: Math.random(), depth: .35 + Math.random() * .65, turn: Math.random() * 7, phase: Math.random() * 7, color: spec.colors[Math.floor(Math.random() * spec.colors.length)] }));
    let last = performance.now();
    (function draw(now) {
      canvas.frame = requestAnimationFrame(draw);
      const step = Math.min(.05, (now - last) / 1000);
      last = now;
      if (document.hidden || document.body.dataset.page !== 'home') return;
      const w = canvas.clientWidth, h = canvas.clientHeight, ratio = Math.min(2, devicePixelRatio);
      if (canvas.width !== Math.round(w * ratio) || canvas.height !== Math.round(h * ratio)) { canvas.width = Math.round(w * ratio); canvas.height = Math.round(h * ratio); }
      g.setTransform(ratio, 0, 0, ratio, 0, 0);
      g.clearRect(0, 0, w, h);
      for (const b of bits) {
        b.y += spec.fall * b.depth * step / h;
        b.x += (spec.wind * b.depth + Math.sin(now / 1100 + b.phase) * 14) * step / w;
        b.turn += step * (.6 + b.depth);
        if (b.y > 1.04) { b.y = -.04; b.x = Math.random(); }
        if (b.y < -.06) { b.y = 1.03; b.x = Math.random(); }
        if (b.x > 1.04) b.x = -.04;
        g.save();
        g.translate(b.x * w, b.y * h);
        g.fillStyle = b.color;
        if (spec.shape === 'petal') {
          g.rotate(b.turn);
          g.scale(1, .35 + .6 * Math.abs(Math.sin(b.turn * 1.3)));
          g.globalAlpha = .4 + b.depth * .5;
          g.beginPath(); g.ellipse(0, 0, 7 * b.depth, 4.2 * b.depth, 0, 0, 7); g.fill();
        } else {
          const r = (kind === 'summer' ? 2 : 2.6) * b.depth * 1.8, shine = g.createRadialGradient(0, 0, 0, 0, 0, r);
          shine.addColorStop(0, b.color); shine.addColorStop(1, 'transparent');
          g.globalAlpha = (.35 + b.depth * .6) * (kind === 'summer' ? .5 + .5 * Math.sin(now / 700 + b.phase) : 1);
          g.fillStyle = shine; g.beginPath(); g.arc(0, 0, r, 0, 7); g.fill();
        }
        g.restore();
      }
    })(last);
  }
  window.WWeather = { start };
})();
