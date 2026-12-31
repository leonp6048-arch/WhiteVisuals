/* Leben im Winterbild (tools/winter.py): Schnee, funkelnde Lichter, Rauch und die Lichterkette unter der Kopfzeile */
(function () {
  'use strict';
  const canvas = document.getElementById('winter'), ctx = canvas.getContext('2d');
  const { size, smoke, lights } = window.WINTER;
  const calm = window.matchMedia('(prefers-reduced-motion: reduce)');
  const BULBS = ['#ff5a4a', '#ffc152', '#5dff9a', '#ffc152', '#62b0ff', '#ffc152'];
  const TOP = 58; // Unterkante der Kopfzeile
  const flakes = Array.from({ length: 230 }, () => ({ x: Math.random(), y: Math.random(), z: 0.25 + Math.random() ** 2 * 0.75, w: Math.random() * 6.28 }));

  /* Weicher Lichtpunkt je Farbe, einmal gemalt */
  const sprites = {};
  function sprite(color) {
    if (sprites[color]) return sprites[color];
    const c = document.createElement('canvas'), g = c.getContext('2d');
    c.width = c.height = 64;
    const fade = g.createRadialGradient(32, 32, 0, 32, 32, 32);
    fade.addColorStop(0, color); fade.addColorStop(0.18, `${color}99`); fade.addColorStop(0.5, `${color}22`); fade.addColorStop(1, `${color}00`);
    g.fillStyle = fade;
    g.fillRect(0, 0, 64, 64);
    return (sprites[color] = c);
  }

  function garland(w, t, light) {
    const spans = Math.round(w / 190), step = w / spans;
    ctx.strokeStyle = light ? '#5c3a35' : '#0a1f1a';
    ctx.lineWidth = 2;
    ctx.beginPath();
    for (let i = 0; i < spans; i++) { ctx.moveTo(i * step, TOP); ctx.quadraticCurveTo((i + 0.5) * step, TOP + 44, (i + 1) * step, TOP); }
    ctx.stroke();
    for (let i = 0; i < spans * 5; i++) {
      const k = ((i % 5) + 0.5) / 5, x = (Math.floor(i / 5) + k) * step, y = TOP + 88 * k * (1 - k), color = BULBS[i % BULBS.length];
      const on = 0.55 + 0.45 * Math.sin(t * 1.3 + i * 2.1);
      ctx.fillStyle = light ? '#5c3a35' : '#12322a';
      ctx.fillRect(x - 2.5, y - 1, 5, 5);
      ctx.globalAlpha = 0.6 + 0.4 * on;
      ctx.fillStyle = color;
      ctx.beginPath(); ctx.ellipse(x, y + 9, 4.2, 6, 0, 0, 7); ctx.fill();
      ctx.fillStyle = '#ffffffb0';
      ctx.beginPath(); ctx.ellipse(x - 1.3, y + 7.5, 1.1, 2, 0, 0, 7); ctx.fill();
      ctx.globalAlpha = on * (light ? 0.5 : 0.85);
      ctx.drawImage(sprite(color), x - 21, y - 12, 42, 42);
      ctx.globalAlpha = 1;
    }
  }

  function draw(time) {
    const dpr = Math.min(devicePixelRatio || 1, 1.5), w = canvas.clientWidth, h = canvas.clientHeight, t = time / 1000;
    if (canvas.width !== Math.round(w * dpr) || canvas.height !== Math.round(h * dpr)) { canvas.width = Math.round(w * dpr); canvas.height = Math.round(h * dpr); }
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    ctx.clearRect(0, 0, w, h);
    const light = document.documentElement.dataset.theme === 'light';
    // dieselbe Lage wie das Hintergrundbild: background-size cover, mittig
    const s = Math.max(w / size[0], h / size[1]), left = (w - size[0] * s) / 2, top = (h - size[1] * s) / 2;
    const at = (x, y) => [left + x * size[0] * s, top + y * size[1] * s];

    const home = document.body.dataset.page === 'home'; // unter „Aussehen“ ist das Bild vergrößert, dort schneit es nur
    for (let i = 0; home && i < 9; i++) { // Rauch aus dem Schornstein, eckig wie im Spiel
      const k = (i / 9 + t * 0.045) % 1, [x, y] = at(...smoke), r = s * (0.12 + k * 0.34);
      ctx.globalAlpha = 0.34 * Math.sin(Math.min(1, k * 5) * 1.57) * (1 - k);
      ctx.fillStyle = light ? '#fff6f6' : '#a9c6cc';
      ctx.fillRect(x + k * s * 1.1 + Math.sin(k * 7 + i) * s * 0.12 - r / 2, y - k * s * 2.1 - r / 2, r, r);
    }
    ctx.globalCompositeOperation = 'lighter';
    if (home) lights.forEach(([lx, ly, color, big], i) => {
      const [x, y] = at(lx, ly), r = s * (big > 1 ? 0.42 * big ** 0.6 : 0.2);
      ctx.globalAlpha = (light ? 0.3 : 0.55) * (big > 1 ? 0.5 + 0.12 * Math.sin(t * 2.3 + i) : Math.max(0, Math.sin(t * 1.5 + i * 2.4)) ** 2);
      ctx.drawImage(sprite(color), x - r, y - r, r * 2, r * 2);
    });
    ctx.globalCompositeOperation = 'source-over';
    ctx.fillStyle = '#fff';
    for (const f of flakes) {
      const y = ((f.y + t * 0.05 * (0.4 + f.z)) % 1) * (h + 20) - 10, x = (((f.x + t * 0.006 * f.z) % 1) + Math.sin(t * 0.6 + f.w) * 0.008) * w, r = 1.4 + f.z * 3.6;
      ctx.globalAlpha = 0.35 + f.z * 0.55;
      ctx.fillRect(x, y, r, r);
    }
    ctx.globalAlpha = 1;
    if (home) garland(w, t, light);
  }

  let last = 0;
  window.WINTER.paused = false;
  (function frame(time) {
    requestAnimationFrame(frame);
    // 40 Bilder je Sekunde reichen für Schnee; unter den Blättern der anderen Seiten steht das Bild
    if (window.WINTER.paused || time - last < (calm.matches ? 1000 : 24) || !['home', 'cosmetics'].includes(document.body.dataset.page)) return;
    last = time;
    draw(calm.matches ? 4000 : time);
  })(0);
})();
