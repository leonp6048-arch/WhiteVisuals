/* Vorschau unter „Aussehen“: die eigene Figur mit ihren Cosmetics, durchsichtig vor dem Winterbild.
   Gezeichnet mit js/voxel.js als weitere Ansicht data-view="stage". */
(function () {
  'use strict';
  const { gl, views, draw, camera, chain, move, rotY, scale, figure, models, hexColor } = window.WVoxel.core;
  if (!gl) return;

  views.stage = { draw(canvas, t, aspect) {
    const fov = 0.5, high = 56, dist = high / 2 / Math.tan(fov / 2), up = 20.5, pitch = 0.13; // 56 Einheiten hoch, die Figur misst 32
    camera([0, up + dist * Math.sin(pitch), dist * Math.cos(pitch)], [0, up, 0], fov, aspect, undefined, 0.16);
    for (let i = 0; i < 5; i++) draw(models().glow, 'atlas', chain(move(-1, 0.05 + i * 0.02, -1), rotY(canvas.angle), scale(18 - i * 2.4, 0.04, 11 - i * 2)), 0.1, [0.02, 0.04, 0.16], 1); // weicher Schatten
    figure(rotY(canvas.angle), { ...canvas.look }, t, hexColor(document.documentElement.dataset.theme === 'light' ? '#e0508f' : '#4dffb5'));
  }, paint(ctx, source, w, h) {
    ctx.clearRect(0, 0, w, h);
    ctx.drawImage(source, 0, 0, w, h, 0, 0, w, h);
  } };
})();
