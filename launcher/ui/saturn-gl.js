/* Saturn als Shader (Quelle: mod/tools/saturn.glsl). Ohne WebGL2 zeichnet der Canvas-Saturn der Website. */
(function () {
  'use strict';

  const VERTEX = `#version 300 es
void main() { vec2 p = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2); gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0); }`;

  function build(gl) {
    const program = gl.createProgram();
    for (const [type, source] of [[gl.VERTEX_SHADER, VERTEX], [gl.FRAGMENT_SHADER, window.WSaturnShader]]) {
      const shader = gl.createShader(type);
      gl.shaderSource(shader, source);
      gl.compileShader(shader);
      gl.attachShader(program, shader);
    }
    gl.linkProgram(program);
    return gl.getProgramParameter(program, gl.LINK_STATUS) ? program : null;
  }

  function start(canvas) {
    const gl = canvas.getContext('webgl2', { antialias: false });
    const program = gl && build(gl);
    if (!program) {
      // Ein Canvas mit WebGL-Kontext kann nicht mehr in 2D zeichnen, deshalb ein frischer
      const fresh = canvas.cloneNode();
      canvas.replaceWith(fresh);
      window.WSaturn.start(fresh);
      return;
    }
    canvas.dataset.renderer = 'webgl';
    gl.useProgram(program);
    const at = Object.fromEntries(['uRes', 'uTime', 'uPlanet', 'uPointer'].map((name) => [name, gl.getUniformLocation(program, name)]));
    const still = matchMedia('(prefers-reduced-motion: reduce)');
    const pointer = { x: 0, y: 0 };
    const drift = { x: 0, y: 0 };

    function draw(now) {
      const ratio = Math.min(devicePixelRatio || 1, 2);
      const width = Math.round(canvas.clientWidth * ratio);
      const height = Math.round(canvas.clientHeight * ratio);
      if (!width || !height) return;
      if (canvas.width !== width || canvas.height !== height) {
        canvas.width = width;
        canvas.height = height;
        gl.viewport(0, 0, width, height);
      }
      drift.x += (pointer.x - drift.x) * 0.04;
      drift.y += (pointer.y - drift.y) * 0.04;
      gl.uniform2f(at.uRes, width, height);
      gl.uniform1f(at.uTime, still.matches ? 4 : now / 1000);
      // Planet rechts, links bleibt Platz für Text und Knöpfe
      gl.uniform3f(at.uPlanet, width * 0.68, height * 0.5, Math.min(width * 0.12, height * 0.2));
      gl.uniform2f(at.uPointer, drift.x, drift.y);
      gl.drawArrays(gl.TRIANGLES, 0, 3);
    }

    function loop(now) {
      if (!still.matches) draw(now);
      requestAnimationFrame(loop);
    }

    new ResizeObserver(() => draw(performance.now())).observe(canvas);
    addEventListener('pointermove', (e) => {
      pointer.x = e.clientX / innerWidth - 0.5;
      pointer.y = e.clientY / innerHeight - 0.5;
    }, { passive: true });
    draw(performance.now());
    requestAnimationFrame(loop);
  }

  window.WSaturnGL = { start };
})();
