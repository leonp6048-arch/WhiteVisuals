/* Animierter Hero-Hintergrund: Sternenhimmel und Planet aus Lichtlinien mit Ringen. */
(function () {
  'use strict';

  const TAU = Math.PI * 2;
  const ROLL = -0.3;   // Neigung im Bild
  const FLAT = 0.3;    // Höhe/Breite der Ring-Ellipse

  function random(seed) {
    let s = seed % 2147483647 || 1;
    return () => (s = (s * 16807) % 2147483647) / 2147483647;
  }

  function start(canvas) {
    const ctx = canvas.getContext('2d');
    const still = matchMedia('(prefers-reduced-motion: reduce)');
    const rnd = random(31);

    /* Ringe: Radius als Vielfaches des Planetenradius, jeweils mit wandernden Lichtstreifen */
    const rings = [];
    for (let r = 1.46; r < 2.22; r += 0.011 + rnd() * 0.012) {
      if ((r > 1.8 && r < 1.86) || (r > 2.07 && r < 2.1)) continue; // Teilungen
      rings.push({
        r, base: 0.1 + rnd() * 0.35, width: 0.5 + rnd() * rnd() * 2.6,
        streaks: Array.from({ length: 1 + Math.floor(rnd() * 3) }, () => ({ at: rnd() * TAU, len: 0.5 + rnd() * 2.4, a: 0.45 + rnd() * 0.55 })),
        speed: 0.16 / Math.pow(r, 1.5) * (0.85 + rnd() * 0.3), // innen schneller
      });
    }
    /* Lichtbänder auf dem Planeten (Breitengrade) */
    const bands = Array.from({ length: 46 }, (_, i) => {
      const lat = -0.06 + (i / 46) * 0.62 + (rnd() - 0.5) * 0.02;
      return { lat, a: 0.18 + rnd() * 0.7, width: 0.5 + rnd() * 2.2, at: rnd() * TAU, len: 1.4 + rnd() * 3.4, speed: 0.05 + rnd() * 0.14 };
    });

    let stars = [], W = 0, H = 0, pointer = { x: 0, y: 0 }, drift = { x: 0, y: 0 };

    function resize() {
      const dpr = Math.min(devicePixelRatio || 1, 2);
      W = canvas.clientWidth;
      H = canvas.clientHeight;
      if (!W || !H) return;
      canvas.width = W * dpr;
      canvas.height = H * dpr;
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      const r = random(7);
      stars = Array.from({ length: Math.round((W * H) / 3800) }, () => ({
        x: r() * W, y: r() * H, s: r() > 0.96 ? 1.4 + r() * 1.4 : 0.35 + r() * 0.75, phase: r() * TAU, depth: 0.2 + r(),
      }));
      draw(performance.now());
    }

    const white = (a) => `rgba(255,255,255,${Math.min(1, Math.max(0, a))})`;

    /* Ellipsenbogen, auf die vordere (0..π) oder hintere Hälfte (π..2π) beschnitten */
    function arcHalf(cx, cy, rx, ry, from, length, front) {
      const lo = front ? 0 : Math.PI;
      const hi = lo + Math.PI;
      const a = ((from % TAU) + TAU) % TAU;
      for (const shift of [-TAU, 0, TAU]) {
        const s = Math.max(lo, a + shift);
        const e = Math.min(hi, a + shift + length);
        if (e > s) {
          ctx.beginPath();
          ctx.ellipse(cx, cy, rx, ry, 0, s, e);
          ctx.stroke();
        }
      }
    }

    function drawRings(R, t, front) {
      const dim = front ? 1 : 0.62;
      for (const ring of rings) {
        const rx = R * ring.r, ry = rx * FLAT;
        ctx.lineWidth = ring.width * (R / 150);
        ctx.strokeStyle = white(ring.base * dim);
        arcHalf(0, 0, rx, ry, 0, TAU - 0.0001, front);
        for (const streak of ring.streaks) {
          const from = streak.at + t * ring.speed * 3;
          // Streifen in drei Stufen, damit die Enden weich auslaufen
          for (let k = 0; k < 3; k++) {
            ctx.strokeStyle = white((streak.a * dim) / 2.2);
            arcHalf(0, 0, rx, ry, from + (streak.len * k) / 6, streak.len * (1 - k / 3), front);
          }
        }
      }
    }

    function drawPlanet(R, t) {
      ctx.save();
      ctx.beginPath();
      ctx.arc(0, 0, R, 0, TAU);
      ctx.fillStyle = '#000';
      ctx.fill();
      ctx.clip();
      for (const band of bands) {
        const rx = R * Math.cos(band.lat) * 1.003;
        const cy = -R * Math.sin(band.lat) * 0.96;
        const ry = rx * FLAT;
        ctx.lineWidth = band.width * (R / 150);
        ctx.strokeStyle = white(band.a * 0.28);
        arcHalf(0, cy, rx, ry, 0, Math.PI, true);
        ctx.strokeStyle = white(band.a);
        arcHalf(0, cy, rx, ry, band.at + t * band.speed * 3, band.len, true);
      }
      ctx.restore();
      /* heller Rand oben rechts */
      for (let i = 0; i < 5; i++) {
        ctx.beginPath();
        ctx.arc(0, 0, R - i * 1.1, Math.PI * (1.06 + i * 0.05), Math.PI * (1.97 - i * 0.04));
        ctx.lineWidth = 1.1;
        ctx.strokeStyle = white(0.7 - i * 0.12);
        ctx.stroke();
      }
    }

    function draw(now) {
      if (!W) return;
      const t = still.matches ? 4 : now / 1000;
      drift.x += (pointer.x - drift.x) * 0.04;
      drift.y += (pointer.y - drift.y) * 0.04;
      ctx.fillStyle = '#000';
      ctx.fillRect(0, 0, W, H);
      for (const s of stars) {
        const x = (((s.x + t * s.depth * 2.2 + drift.x * s.depth * 14) % W) + W) % W;
        const y = s.y + drift.y * s.depth * 9;
        ctx.fillStyle = white(0.55 + 0.45 * Math.sin(t * (0.6 + s.depth) + s.phase));
        ctx.beginPath();
        ctx.arc(x, y, s.s, 0, TAU);
        ctx.fill();
      }
      const narrow = W < 700;
      const R = narrow ? W * 0.27 : Math.min(W * 0.15, H * 0.27);
      const bob = still.matches ? 0 : Math.sin(t * 0.45) * R * 0.035;
      ctx.save();
      ctx.translate(W / 2 + drift.x * 16, H * (narrow ? 0.27 : 0.4) + bob + drift.y * 10);
      ctx.rotate(ROLL + Math.sin(t * 0.17) * 0.025);
      ctx.lineCap = 'round';
      drawRings(R, t, false);
      drawPlanet(R, t);
      drawRings(R, t, true);
      ctx.restore();
    }

    function loop(now) {
      const rect = canvas.getBoundingClientRect();
      if (rect.width && rect.bottom > 0 && !still.matches) draw(now);
      requestAnimationFrame(loop);
    }

    new ResizeObserver(resize).observe(canvas);
    addEventListener('pointermove', (e) => {
      if (e.pointerType !== 'mouse') return;
      pointer = { x: e.clientX / innerWidth - 0.5, y: e.clientY / innerHeight - 0.5 };
    }, { passive: true });
    resize();
    requestAnimationFrame(loop);
  }

  window.WSaturn = { start };
})();
