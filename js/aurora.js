/* Nordlicht-Wellen wie Seide: jedes Band besteht aus vielen feinen Fäden über einem weichen Schein.
   Grün und Türkis, dazu eisweiße Lichtkanten, auf Schwarz. Für die Website (fester Hintergrund) und den Launcher.
   Halbe Auflösung, höchstens 30 Bilder pro Sekunde, steht still bei „Bewegung reduzieren“. */
(function () {
  // y: Mitte (Anteil der Höhe), a: Ausschlag, k: Wellen über die Breite, s: Tempo, w: Dicke, c: Farbe, o: Deckkraft, n: Fäden
  const BANDS = [
    { y: 0.62, a: 0.1, k: 1.2, s: 0.2, w: 0.2, c: '40,210,190', o: 0.22, n: 26 },
    { y: 0.5, a: 0.12, k: 1.6, s: -0.16, w: 0.15, c: '60,255,170', o: 0.42, n: 34 },
    { y: 0.46, a: 0.09, k: 2.1, s: 0.24, w: 0.06, c: '170,255,215', o: 0.5, n: 16 },
    { y: 0.34, a: 0.08, k: 2.6, s: -0.28, w: 0.05, c: '232,244,251', o: 0.32, n: 14 }, // Eisweiß
  ];

  window.AuroraWaves = function (canvas, { tilt = -0.24 } = {}) {
    const ctx = canvas.getContext('2d');
    const still = matchMedia('(prefers-reduced-motion: reduce)').matches;
    let w = 1, h = 1, cw = 0, ch = 0, visible = true, time = 0, last = -1;

    const mid = (b, x, t) => h * (b.y + tilt * (x / w - 0.5)
      + b.a * Math.sin(Math.PI * b.k * x / w + t * b.s)
      + b.a * 0.45 * Math.sin(Math.PI * b.k * 1.9 * x / w + 1.3 - t * b.s * 0.7));
    const thick = (b, x, t) => h * b.w * (0.5 + 0.5 * Math.sin(4.2 * x / w + t * 0.3 + b.k * 2));

    function fade(b, alpha) {
      const g = ctx.createLinearGradient(0, 0, w, 0);
      g.addColorStop(0, `rgba(${b.c},0)`);
      g.addColorStop(0.2, `rgba(${b.c},${alpha})`);
      g.addColorStop(0.75, `rgba(${b.c},${alpha * 0.85})`);
      g.addColorStop(1, `rgba(${b.c},0)`);
      return g;
    }

    function draw(t) {
      ctx.clearRect(0, 0, w, h);
      ctx.globalCompositeOperation = 'lighter';
      const step = Math.max(4, w / 110);
      const xs = [];
      for (let x = -step; x <= w + step; x += step) xs.push(x);
      for (const b of BANDS) {
        const ys = xs.map((x) => mid(b, x, t)), th = xs.map((x) => thick(b, x, t));
        // weicher Schein unter den Fäden
        ctx.filter = `blur(${Math.round(h * 0.05)}px)`;
        ctx.beginPath();
        xs.forEach((x, i) => ctx[i ? 'lineTo' : 'moveTo'](x, ys[i] - th[i] / 2));
        for (let i = xs.length - 1; i >= 0; i--) ctx.lineTo(xs[i], ys[i] + th[i] / 2);
        ctx.closePath();
        ctx.fillStyle = fade(b, b.o * 0.85);
        ctx.fill();
        ctx.filter = 'none';
        // Fäden: in der Mitte hell, zu den Rändern hin blasser; jeder schwingt ein wenig eigen
        ctx.lineWidth = 0.7;
        for (let f = 0; f < b.n; f++) {
          const u = f / (b.n - 1) - 0.5, edge = 1 - Math.abs(u) * 2;
          ctx.strokeStyle = fade(b, b.o * 0.6 * (0.2 + 0.8 * edge * edge));
          ctx.beginPath();
          xs.forEach((x, i) => {
            const wob = Math.sin(x / w * 9 + f * 0.7 + t * 0.5) * th[i] * 0.06;
            ctx[i ? 'lineTo' : 'moveTo'](x, ys[i] + u * th[i] + wob);
          });
          ctx.stroke();
        }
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
      if (!visible || document.hidden || !canvas.clientWidth || ms - last < 33) return;
      last = ms;
      if (canvas.clientWidth !== cw || canvas.clientHeight !== ch) size();
      time = ms / 1000;
      draw(time);
    };
    requestAnimationFrame(frame);
  };
  // jedes <canvas data-aurora> der Seite bekommt Wellen (Skripte stehen am Ende von <body>)
  document.querySelectorAll('canvas[data-aurora]').forEach((c) => window.AuroraWaves(c));
})();
