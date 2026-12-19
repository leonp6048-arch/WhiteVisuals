/* Nordlicht-Wellen: weiche grüne Lichtbänder, die langsam wogen (Hero der Website und Hintergrund des Launchers).
   Gezeichnet in halber Auflösung; die Weichheit kommt per CSS (filter: blur) auf dem Canvas. */
(function () {
  // y: Mitte (Anteil der Höhe), a: Ausschlag, k: Wellen über die Breite, s: Tempo, w: Dicke, c: Farbe, o: Deckkraft
  const BANDS = [
    { y: 0.6, a: 0.1, k: 1.3, s: 0.22, w: 0.16, c: '56,232,220', o: 0.3 },
    { y: 0.5, a: 0.11, k: 1.7, s: -0.18, w: 0.11, c: '77,255,181', o: 0.55 },
    { y: 0.47, a: 0.09, k: 2.2, s: 0.26, w: 0.045, c: '150,255,210', o: 0.75 },
    { y: 0.36, a: 0.07, k: 2.8, s: -0.3, w: 0.03, c: '210,255,235', o: 0.5 },
  ];

  window.AuroraWaves = function (canvas, { tilt = -0.22 } = {}) {
    const ctx = canvas.getContext('2d');
    const still = matchMedia('(prefers-reduced-motion: reduce)').matches;
    let w = 1, h = 1, cw = 0, ch = 0, visible = true, time = 0;

    const y = (b, x, t) => h * (b.y + tilt * (x / w - 0.5)
      + b.a * Math.sin(Math.PI * b.k * x / w + t * b.s)
      + b.a * 0.45 * Math.sin(Math.PI * b.k * 1.9 * x / w + 1.3 - t * b.s * 0.7));
    const thick = (b, x, t) => h * b.w * (0.55 + 0.45 * Math.sin(5 * x / w + t * 0.35 + b.k));

    function draw(t) {
      ctx.clearRect(0, 0, w, h);
      ctx.globalCompositeOperation = 'lighter';
      const step = Math.max(4, w / 90);
      for (const b of BANDS) {
        const xs = [];
        for (let x = -step; x <= w + step; x += step) xs.push(x);
        ctx.beginPath();
        xs.forEach((x, i) => ctx[i ? 'lineTo' : 'moveTo'](x, y(b, x, t) - thick(b, x, t) / 2));
        for (let i = xs.length - 1; i >= 0; i--) ctx.lineTo(xs[i], y(b, xs[i], t) + thick(b, xs[i], t) / 2);
        ctx.closePath();
        const g = ctx.createLinearGradient(0, 0, w, 0);
        g.addColorStop(0, `rgba(${b.c},0)`);
        g.addColorStop(0.22, `rgba(${b.c},${b.o})`);
        g.addColorStop(0.72, `rgba(${b.c},${b.o * 0.8})`);
        g.addColorStop(1, `rgba(${b.c},0)`);
        ctx.fillStyle = g;
        ctx.fill();
      }
      ctx.globalCompositeOperation = 'source-over';
    }

    function size() {
      cw = canvas.clientWidth; ch = canvas.clientHeight;
      w = Math.max(1, Math.round(cw / 2));
      h = Math.max(1, Math.round(ch / 2));
      canvas.width = w;
      canvas.height = h;
      draw(time);
    }
    size();
    addEventListener('resize', size, { passive: true });
    if (still) return;
    if ('IntersectionObserver' in window) new IntersectionObserver(([e]) => (visible = e.isIntersecting)).observe(canvas);
    const frame = (ms) => {
      requestAnimationFrame(frame);
      if (!visible || document.hidden || !canvas.clientWidth) return;
      if (canvas.clientWidth !== cw || canvas.clientHeight !== ch) size();
      time = ms / 1000;
      draw(time);
    };
    requestAnimationFrame(frame);
  };
  // jedes <canvas data-aurora> der Seite bekommt Wellen (Skripte stehen am Ende von <body>)
  document.querySelectorAll('canvas[data-aurora]').forEach((c) => window.AuroraWaves(c));
})();
