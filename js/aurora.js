/* Nordlicht für Website und Launcher, je Abschnitt eine eigene Komposition (<canvas data-aurora="…">):
   ribbon  – große, rauchige Diagonal-Bänder wie im Vorbild (Hero)
   launcher – dieselben Bänder, breiter und kräftiger
   horizon – ein ruhiges, flaches Band tief im Bild
   curtain – Vorhang aus senkrechten Strahlen über einer Wellenlinie
   arc     – ein einzelner weiter Bogen
   glow    – nur ein Schein am unteren Rand mit einer feinen Linie
   Gezeichnet in halber Auflösung, höchstens 30 Bilder pro Sekunde, nur solange sichtbar; steht still bei „Bewegung reduzieren“. */
(function () {
  const GREEN = '60,255,170', MINT = '160,255,215', TEAL = '40,210,190', ICE = '232,244,251';
  // y: Mitte, a: Ausschlag, k: Wellen über die Breite, s: Tempo, w: Dicke (alles Anteile der Höhe), c: Farbe, o: Deckkraft, n: Fäden
  const PRESETS = {
    ribbon: { tilt: -0.3, bands: [
      { y: 0.66, a: 0.1, k: 1.1, s: 0.18, w: 0.26, c: TEAL, o: 0.3, n: 0 },
      { y: 0.54, a: 0.12, k: 1.5, s: -0.15, w: 0.2, c: GREEN, o: 0.5, n: 22 },
      { y: 0.5, a: 0.1, k: 1.9, s: 0.22, w: 0.07, c: MINT, o: 0.55, n: 10 },
      { y: 0.38, a: 0.08, k: 2.4, s: -0.26, w: 0.05, c: ICE, o: 0.28, n: 8 },
    ] },
    launcher: { tilt: -0.34, bands: [
      { y: 0.78, a: 0.1, k: 1.1, s: 0.16, w: 0.36, c: TEAL, o: 0.34, n: 0 },
      { y: 0.6, a: 0.13, k: 1.5, s: -0.14, w: 0.34, c: GREEN, o: 0.72, n: 26 },
      { y: 0.52, a: 0.11, k: 1.9, s: 0.2, w: 0.1, c: MINT, o: 0.7, n: 12 },
      { y: 0.36, a: 0.09, k: 2.3, s: -0.22, w: 0.07, c: GREEN, o: 0.4, n: 10 },
    ] },
    horizon: { tilt: 0, bands: [
      { y: 0.78, a: 0.04, k: 1.2, s: 0.12, w: 0.18, c: GREEN, o: 0.36, n: 14 },
      { y: 0.8, a: 0.03, k: 2, s: -0.1, w: 0.05, c: ICE, o: 0.3, n: 6 },
    ] },
    curtain: { tilt: 0.08, curtain: true, bands: [
      { y: 0.42, a: 0.08, k: 1.4, s: 0.16, w: 0.36, c: GREEN, o: 0.32 },
      { y: 0.36, a: 0.06, k: 2.1, s: -0.12, w: 0.22, c: TEAL, o: 0.24 },
    ] },
    arc: { tilt: 0, arc: true, bands: [
      { y: 0.9, a: 0.62, k: 1, s: 0.1, w: 0.14, c: GREEN, o: 0.42, n: 16 },
      { y: 0.92, a: 0.6, k: 1, s: -0.08, w: 0.04, c: ICE, o: 0.3, n: 6 },
    ] },
    glow: { tilt: 0, bands: [
      { y: 1.02, a: 0.05, k: 1.3, s: 0.1, w: 0.4, c: GREEN, o: 0.34, n: 0 },
      { y: 0.86, a: 0.03, k: 1.7, s: -0.14, w: 0.02, c: MINT, o: 0.4, n: 4 },
    ] },
  };

  window.AuroraWaves = function (canvas, name) {
    const preset = PRESETS[name] || PRESETS.ribbon;
    const ctx = canvas.getContext('2d');
    const still = matchMedia('(prefers-reduced-motion: reduce)').matches;
    let w = 1, h = 1, cw = 0, ch = 0, visible = true, time = 0, last = -1;

    const mid = (b, x, t) => {
      const u = x / w;
      // Bogen: Parabel statt Neigung, die Wellen nur leicht darüber
      const base = preset.arc ? b.y - b.a * 4 * u * (1 - u) : b.y + preset.tilt * (u - 0.5) + b.a * Math.sin(Math.PI * b.k * u + t * b.s);
      return h * (base + (preset.arc ? 0.02 : b.a * 0.45) * Math.sin(Math.PI * b.k * 1.9 * u + 1.3 - t * b.s * 0.7));
    };
    const thick = (b, x, t) => h * b.w * (0.55 + 0.45 * Math.sin(4.2 * x / w + t * 0.3 + b.k * 2));

    function fade(b, alpha) {
      const g = ctx.createLinearGradient(0, 0, w, 0);
      g.addColorStop(0, `rgba(${b.c},0)`);
      g.addColorStop(0.18, `rgba(${b.c},${alpha})`);
      g.addColorStop(0.78, `rgba(${b.c},${alpha * 0.85})`);
      g.addColorStop(1, `rgba(${b.c},0)`);
      return g;
    }

    function band(b, xs, ys, th, alpha, blur) {
      ctx.filter = `blur(${blur}px)`;
      ctx.beginPath();
      xs.forEach((x, i) => ctx[i ? 'lineTo' : 'moveTo'](x, ys[i] - th[i] / 2));
      for (let i = xs.length - 1; i >= 0; i--) ctx.lineTo(xs[i], ys[i] + th[i] / 2);
      ctx.closePath();
      ctx.fillStyle = fade(b, alpha);
      ctx.fill();
      ctx.filter = 'none';
    }

    function draw(t) {
      ctx.clearRect(0, 0, w, h);
      ctx.globalCompositeOperation = 'lighter';
      const step = Math.max(3, w / 120);
      const xs = [];
      for (let x = -step; x <= w + step; x += step) xs.push(x);
      for (const b of preset.bands) {
        const ys = xs.map((x) => mid(b, x, t)), th = xs.map((x) => thick(b, x, t));
        if (preset.curtain) {
          // Vorhang: senkrechte Strahlen, unten hell an der Wellenlinie, nach oben ausblassend; Höhe schwankt langsam
          ctx.filter = `blur(${Math.max(1, Math.round(h * 0.006))}px)`;
          xs.forEach((x, i) => {
            const len = th[i] * (0.6 + 0.4 * Math.sin(x * 0.07 + t * 0.8 + b.k));
            const g = ctx.createLinearGradient(0, ys[i], 0, ys[i] - len);
            const edge = Math.min(1, x / (w * 0.2), (w - x) / (w * 0.2));
            g.addColorStop(0, `rgba(${b.c},${b.o * edge})`);
            g.addColorStop(1, `rgba(${b.c},0)`);
            ctx.fillStyle = g;
            ctx.fillRect(x, ys[i] - len, step * 0.55, len);
          });
          ctx.filter = 'none';
          band(b, xs, ys, th.map((v) => v * 0.12), b.o * 0.8, Math.round(h * 0.02));
          continue;
        }
        // Rauch: zwei weiche Lagen, darüber feine Fäden wie Seide
        band(b, xs, ys, th.map((v) => v * 1.5), b.o * 0.35, Math.round(h * 0.08));
        band(b, xs, ys, th, b.o * 0.7, Math.round(h * 0.035));
        ctx.lineWidth = 0.6;
        for (let f = 0; f < b.n; f++) {
          const u = f / Math.max(1, b.n - 1) - 0.5, edge = 1 - Math.abs(u) * 2;
          ctx.strokeStyle = fade(b, b.o * 0.5 * (0.15 + 0.85 * edge * edge));
          ctx.beginPath();
          xs.forEach((x, i) => {
            const wob = Math.sin(x / w * 9 + f * 0.7 + t * 0.5) * th[i] * 0.05;
            ctx[i ? 'lineTo' : 'moveTo'](x, ys[i] + u * th[i] * 0.8 + wob);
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
  // jedes <canvas data-aurora="…"> der Seite bekommt seine Komposition (Skripte stehen am Ende von <body>)
  document.querySelectorAll('canvas[data-aurora]').forEach((c) => window.AuroraWaves(c, c.dataset.aurora));
})();
