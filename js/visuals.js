/* Modul-Vorschauen (auch in den Slides verwendet). 3D-Flächen zeichnet voxel.js. */
(function () {
  'use strict';
  const { t } = window.I18N;

  const dots = (n, cls) => Array.from({ length: n }, (_, i) => `<i class="${cls}" style="--n:${i}"></i>`).join('');
  const rows = (list) => `<ul class="hud pv-list">${list.map(([a, b]) => `<li><span>${a}</span><b>${b}</b></li>`).join('')}</ul>`;
  const world = (seed, fog = 0.3, cls = '') => `<canvas class="view fill ${cls}" data-view="terrain" data-seed="${seed}" data-fog="${fog}"></canvas>`;
  const mark = '<svg viewBox="0 0 48 48" aria-hidden="true"><use href="#mark"/></svg>';

  /* Jedes Modul hat seine eigene Farbe */
  const COLORS = {
    island: '#8fc4ff', particles: '#ff5d8f', crit: '#ffd23f', damage: '#ff4d4d', jump: '#3ee6c4', hat: '#b36bff', trails: '#4db8ff', viewmodel: '#3fe0d8',
    aspect: '#7cff6b', sky: '#ff9a3c', bright: '#ffe66d', norender: '#ff6a2a', targethud: '#ff4d6d', watermark: '#9d8bff', fps: '#4dff88',
    keys: '#4dd2ff', potions: '#d072ff', menus: '#ffb13d', boost: '#62ff5c', limit: '#ff74d4', updates: '#5c8dff',
    targetfx: '#b36bff', killfx: '#ff8a3d', ambient: '#8fb8ff', skyshader: '#7a7bff', weather: '#6fd0ff', outline: '#3fffc0',
    blockoverlay: '#ffd23f', motionblur: '#ff5dc8', crosshair: '#5cff8a', draghud: '#4dd2ff', totem: '#ffcf4a', tnt: '#ff4436',
    saturation: '#ffa63d', armorwarn: '#ffd23f', shulker: '#c58bff', keystrokes: '#7ee8ff', coords: '#9dff6a', deathpoint: '#ff6a8a',
    cooldowns: '#5fb0ff', minezone: '#ffb347', regions: '#4dffd0', mace: '#ff7b54', cmdguard: '#ff5a5a', streamer: '#b48cff',
    hitsound: '#ff74d4', dummy: '#e0a96d', waypoints: '#58e0ff',
  };

  const previews = {
    island: () => `<div class="pv-island"><div class="hud">${mark}<b>Skyline_</b><span>144 FPS</span><span>23 ms</span><span>18:00</span></div><div class="hud"><b>XYZ</b><span>13 86 50</span><span>20 TPS</span><span>5.6 BPS</span></div></div>`,
    particles: () => `<div class="pv-burst">${dots(16, 'spark')}</div>`,
    crit: () => `<div class="pv-crit">${dots(8, 'ray')}<b>${t('pv.crit')}</b></div>`,
    damage: () => '<div class="pv-damage"><b style="--n:0">6.5</b><b style="--n:1">4.0</b><b style="--n:2">9.5</b></div>',
    jump: () => `<div class="pv-jump">${dots(3, 'ripple')}<canvas class="view jumper" data-view="player"></canvas></div>`,
    hat: () => `<canvas class="view fill" data-view="player" data-focus="head" data-tint="${COLORS.hat}"></canvas>`,
    trails: () => `<div class="pv-trail">${dots(9, 'step')}</div>`,
    viewmodel: () => '<canvas class="view fill" data-view="hand"></canvas>',
    aspect: () => `<div class="pv-aspect">${world(4)}<span>16 : 9</span></div>`,
    sky: () => `${world(8, 'live')}<span class="pv-label">${t('pv.time')} 18:00</span>`,
    bright: () => world(6, 0.15, 'pv-bright'),
    norender: () => `${world(2)}<i class="pv-veil"></i><span class="pv-label">${t('pv.reduced')}</span>`,
    targethud: () => `<div class="hud pv-target"><canvas class="avatar" data-view="face"></canvas><div><b>Skyline_</b><div class="bar"><i style="width:72%"></i></div><small>14,5 ${t('pv.health')} · ${t('pv.armor')} 16 · 3,2 m</small></div></div>`,
    watermark: () => `<div class="hud pv-mark">${mark}<b>WhiteVisuals</b><span>${t('pv.default')}</span></div>`,
    fps: () => '<div class="hud pv-fps"><span><b>144</b> FPS</span><span><b>23</b> ms</span></div>',
    keys: () => rows([['Zoom', 'C'], ['Fullbright', 'B'], [t('pv.editor'), 'H']]),
    potions: () => rows([[t('pv.speed'), '1:24'], [t('pv.night'), '4:02'], [t('pv.strength'), '0:37']]),
    menus: () => rows([[`${t('pv.profile')}: ${t('pv.default')}`, t('pv.active')], [`${t('pv.profile')}: ${t('pv.build')}`, '–'], [`${t('pv.profile')}: Cinematic`, '–']]),
    boost: () => `<div class="pv-perf">${dots(18, 'col')}<span>${t('pv.frametime')}</span></div>`,
    limit: () => `<div class="pv-burst pv-limit">${dots(6, 'spark')}</div>`,
    updates: () => `<div class="hud pv-update"><b>Launcher</b><div class="bar"><i></i></div><small>${t('pv.sample')}</small></div>`,
    targetfx: () => `<canvas class="view figure" data-view="player"></canvas><div class="pv-orbit">${dots(3, 'orbit')}</div>`,
    killfx: () => `<div class="pv-kill">${dots(24, 'shard')}<i class="flash"></i></div>`,
    ambient: () => `<div class="pv-ambient">${dots(22, 'mote')}</div>`,
    skyshader: () => '<canvas class="view fill" data-view="sky"></canvas>',
    weather: () => `${world(3, 0.6)}<i class="pv-rain"></i>`,
    outline: () => '<canvas class="view fill pv-glow" data-view="hand"></canvas>',
    blockoverlay: () => `${world(6, 0.2)}<i class="pv-cube"></i>`,
    motionblur: () => `<div class="pv-blur">${dots(6, 'ghost')}</div>`,
    crosshair: () => `${world(11, 0.25)}<i class="pv-cross"></i>`,
    draghud: () => `<div class="pv-drag"><div class="hud a"><b>FPS</b> 192</div><div class="hud b"><b>XYZ</b> 13 86 50</div><div class="hud c"><b>HUD</b> ✥</div></div>`,
    totem: () => '<div class="hud pv-big"><i class="gem"></i><b>× 3</b></div>',
    tnt: () => '<div class="pv-tnt"><span class="count"></span><i>TNT</i></div>',
    saturation: () => `<div class="hud pv-food"><div>${dots(10, 'pip')}</div><b>18.4</b></div>`,
    armorwarn: () => `<div class="hud pv-warn"><b>⚠</b> ${t('sh.lowArmor')}<div class="bar"><i style="width:9%"></i></div></div>`,
    shulker: () => `<div class="hud pv-grid">${dots(27, 'slot')}</div>`,
    keystrokes: () => '<div class="pv-keys"><kbd style="grid-area:w">W</kbd><kbd style="grid-area:a">A</kbd><kbd style="grid-area:s">S</kbd><kbd style="grid-area:d">D</kbd><kbd style="grid-area:l">LMB</kbd><kbd style="grid-area:r">RMB</kbd></div>',
    coords: () => rows([['X', '13'], ['Y', '86'], ['Z', '50']]),
    deathpoint: () => `${world(5, 0.3)}<div class="pv-pin"><i></i><span>${t('sh.deathpoint')} · 142 m</span></div>`,
    cooldowns: () => `<div class="pv-cool">${dots(3, 'cd')}</div>`,
    minezone: () => `${world(2, 0.1)}<div class="pv-zone">${dots(9, 'cell')}</div>`,
    regions: () => `${world(4, 0.15)}<i class="pv-region"></i>`,
    mace: () => '<div class="pv-ring"><b></b></div>',
    cmdguard: () => `<div class="hud pv-guard"><b>/clear</b><span>${t('pv.confirm')}</span><em>${t('pv.cancel')}</em></div>`,
    streamer: () => `<div class="hud pv-stream"><b>Skyline_</b><small>x 13 y 86 z 50</small><span>${t('pv.hidden')}</span></div>`,
    hitsound: () => `<div class="pv-sound">${dots(21, 'wavebar')}<span>hit.mp3</span></div>`,
    dummy: () => `<canvas class="view figure" data-view="player"></canvas>${previews.damage.raw()}`,
    waypoints: () => rows([[t('pv.home'), '240 m'], [t('pv.farm'), '512 m'], [t('sh.deathpoint'), '142 m']]),
  };

  for (const [id, draw] of Object.entries(previews)) {
    previews[id] = () => `<div class="pv" style="--c:${COLORS[id]}">${draw()}</div>`;
    previews[id].raw = draw;
  }

  window.WVisuals = { previews, world, rows, COLORS };
})();
