import { createTimeline } from './anime-timeline.js?v=1';
import { createCup } from './cosmic-cup.js?v=3';

// In the native scroll area each chapter occupies one viewport and 1000 timeline units.
// Seeking drives the same transitions backwards without separate reverse animations.
function choreography() {
  const state = { cup: 0, first: 0, second: 0, third: 0, track: 0, orbit: 0, done: 0, seal: 0, sign: 0 };
  const timeline = createTimeline({ autoplay: false });
  function cue(key, at, duration, ease = 'inOutCubic') {
    timeline.add(state, { [key]: [0, 1], duration, ease }, at);
  }
  cue('cup', 4, 780, 'inOutQuad');
  cue('first', 303, 624, 'outQuart');
  cue('second', 376, 614, 'outQuart');
  cue('third', 444, 554, 'outQuart');
  cue('track', 1040, 785, 'inOutQuad');
  cue('orbit', 1090, 736);
  cue('done', 2040, 710);
  cue('seal', 2180, 705, 'inOutQuad');
  cue('sign', 2580, 400, 'outCubic');
  let position = -1;
  return (progress) => {
    if (position !== progress) {
      timeline.seek(progress * 1000);
      position = progress;
    }
    return state;
  };
}

// Keep the cards, orbit and seal in the original 360-unit design space.
// The foreground text and interactive controls are native HTML.
function paintJourney({ ctx: c, glow, glint, mix, smooth }, sec, st) {
  const tau = 2 * Math.PI,
    gold = '#ffda94',
    cream = '#fff1d4';
  function gradient(x, y, r, g, b) {
    const a = c.createRadialGradient(x, y, 0, x, y, r);
    a.addColorStop(0, g);
    a.addColorStop(1, b);
    return a;
  }
  function path(pts, ink, width = 1) {
    c.save();
    c.strokeStyle = ink;
    c.lineJoin = 'round';
    c.lineCap = 'round';
    c.lineWidth = width;
    c.beginPath();
    pts.forEach(([x, y], i) => (i ? c.lineTo(x, y) : c.moveTo(x, y)));
    c.stroke();
    c.restore();
  }
  function capsule(x, y, W, H, fill, stroke) {
    c.beginPath();
    c.roundRect(x, y, W, H, H / 2);
    if (fill) {
      c.fillStyle = fill;
      c.fill();
    }
    if (stroke) {
      c.strokeStyle = stroke;
      c.lineWidth = 0.85;
      c.stroke();
    }
  }
  function write(txt, x, y, sz, col, font = 'Sans', weight = 500, align = 'center', cap = 340) {
    c.fillStyle = col;
    c.font = weight + ' ' + sz + 'px ' + (font === 'Sans' ? 'OrbitSans' : 'OrbitSerif') + ',sans-serif';
    c.textAlign = align;
    c.fillText(txt, x, y, cap);
  }
  function star(x, y, r, ink) {
    c.save();
    c.translate(x, y);
    c.scale(r, r);
    c.fillStyle = ink;
    c.beginPath();
    c.moveTo(0, -1);
    for (let j = 0; j < 4; j++) {
      c.quadraticCurveTo(0.065, -0.075, 1, 0);
      c.rotate(Math.PI / 2);
    }
    c.fill();
    c.restore();
  }
  function group(alpha, x, y, scale, rot, draw) {
    if (alpha < 0.001 || scale <= 0) return;
    c.save();
    c.globalAlpha *= Math.min(1, alpha);
    c.translate(x, y);
    c.rotate(rot);
    c.scale(scale, scale);
    draw();
    c.restore();
  }
  function ring(x, y, r, stroke, lw = 1, start = 0, end = tau) {
    c.beginPath();
    c.arc(x, y, r, start, end);
    c.lineWidth = lw;
    c.strokeStyle = stroke;
    c.stroke();
  }
  function disc(x, y, r, fill) {
    c.beginPath();
    c.arc(x, y, r, 0, tau);
    c.fillStyle = fill;
    c.fill();
  }
  function grad(x1, y1, x2, y2, colors) {
    let g = c.createLinearGradient(x1, y1, x2, y2);
    colors.forEach((col, i) => g.addColorStop(i / (colors.length - 1), col));
    return g;
  }
  const t0 = sec,
    names = ['Aziza', 'Otabek', 'Madina'],
    tasks = ['Reja tuzish', 'Slaydlar', 'Taqdimot'];
  const colors = ['#83d7ff', '#ffd48d', '#c3b4ff'];
  const metal = (r) =>
    grad(-r, -r, r, r, ['#955219', '#ffdc92', '#fcf5d6', '#d6882e', '#fff3b6', '#a95515', '#f3b455']);
  function cotton(x, y, r, ink) {
    group(1, x, y, r, 0, () => {
      c.fillStyle = ink;
      c.beginPath();
      c.moveTo(0, 0.85);
      c.bezierCurveTo(-0.2, 0.34, -0.99, 0.61, -1, -0.35);
      c.quadraticCurveTo(-0.65, -0.05, -0.52, -0.22);
      c.quadraticCurveTo(-0.49, -0.48, 0, -0.92);
      c.quadraticCurveTo(0.49, -0.48, 0.52, -0.22);
      c.quadraticCurveTo(0.65, -0.05, 1, -0.35);
      c.bezierCurveTo(0.99, 0.61, 0.2, 0.34, 0, 0.85);
      c.moveTo(0, 0.52);
      c.bezierCurveTo(0.36, 0.07, 0.49, 0.24, 0.42, -0.09);
      c.quadraticCurveTo(0.13, -0.02, 0, -0.49);
      c.quadraticCurveTo(-0.13, -0.02, -0.42, -0.09);
      c.bezierCurveTo(-0.49, 0.24, -0.36, 0.07, 0, 0.52);
      c.fill('evenodd');
      star(0, 0.05, 0.18, ink);
    });
  }
  function check(x, y, sz, progress, col, thick) {
    const pts = [
        [-0.84, 0],
        [-0.22, 0.59],
        [0.86, -0.57],
      ],
      u = Math.min(progress / 0.335, 1),
      v = Math.max((progress - 0.335) / 0.665, 0);
    const point = ([a, b]) => [x + a * sz, y + b * sz];
    const line = (i, t) => point(pts[i].map((x, j) => mix(x, pts[i + 1][j], t)));
    const head = v > 0 ? line(1, v) : line(0, u);
    path([point(pts[0]), line(0, u), head], col, thick);
    if (progress < 1) glint(c, head[0], head[1], sz * 0.48, true);
  }
  const wheel = st.orbit * (1 - st.done);
  const centerY = 240 + 3 * Math.sin(t0 * 1.55);
  const seal = st.seal;
  // Connect the drifting stars with the three orbits, drawing a distinct arc for each.
  for (let i = 0; i < 3; i++) {
    const z = st.track,
      roll = Math.sin(Math.PI * z),
      u = (i - 1) * 0.9 + sec * 0.14;
    group(Math.max(0, roll) * 0.94, 180, centerY, 0.56 + 0.44 * z, u, () => {
      c.scale(1, 0.76 + i * 0.12);
      c.globalCompositeOperation = 'lighter';
      const a = -Math.PI * 0.85 + i * 2 + z * 3.2;
      for (let j = 0; j < 60; j++) {
        let r = 108 + i * 17;
        c.globalAlpha = roll * (1 - j / 60) * 0.85;
        ring(0, 0, r, colors[i], 1.42 - j / 60, a - j * 0.037 - 0.04, a - j * 0.037);
        if (j === 0) glint(c, r * Math.cos(a), r * Math.sin(a), 10, i === 1);
      }
    });
  }
  // Three enamel fragments travel out of the cup, and little stars follow the same arcs.
  for (let i = 0; i < 3; i++) {
    const v = st[['first', 'second', 'third'][i]],
      flow = st.track,
      leave = st.done;
    const k = 1 - Math.abs(i - 1),
      angle = -Math.PI / 2 + (tau * i) / 3 + 0.024 * Math.sin(t0 + i);
    const cx = 180 + Math.cos(angle) * 124,
      cy = centerY + Math.sin(angle) * 119;
    const sx = 180 + (i - 1) * 55,
      sy = centerY + 14 - 20 * k;
    const fx = 180 + (i - 1) * 16,
      fy = centerY + (i - 1) * 76;
    const tx = mix(mix(sx, fx, v), cx, flow),
      ty = mix(mix(sy, fy, v), cy, flow);
    const x = mix(tx, 180, leave) + Math.sin(v * Math.PI) * (65 - i * 65),
      y = mix(ty, centerY, leave);
    const dust = Math.max(Math.sin(Math.PI * v), Math.sin(Math.PI * flow), Math.sin(Math.PI * leave));
    if (dust > 0.01) {
      c.save();
      c.globalCompositeOperation = 'lighter';
      for (let j = 0; j < 125; j++) {
        const f = j / 125,
          a = j * 47.9 + sec * 1.5,
          spread = dust * (12 + 67 * f * f),
          u = x + spread * Math.cos(a),
          z = y + spread * Math.sin(a);
        c.globalAlpha = dust * (1 - f * 0.8);
        disc(u, z, 0.29 + f * 0.79, colors[i]);
        if (j % 17 === 0) glint(c, u, z, dust * (2 + 3 * f), i === 1);
      }
      c.restore();
    }
    group(
      v * (1 - leave),
      x,
      y,
      (0.36 + 0.64 * v) * (1 - 0.48 * flow),
      (0.074 * i - 0.078) * (1 - flow) * Math.cos(t0 * 0.35 + i) + Math.sin(Math.PI * v) * 0.6,
      () => {
        const hue = colors[i];
        glow(c, 0, 0, 114, '34,114,245', 0.18);
        group((1 - smooth(0.13, 0.77, flow)) * smooth(0.12, 0.78, v), 0, 0, 1, 0, () => {
          c.save();
          c.shadowColor = '#010917b3';
          c.shadowBlur = 30;
          c.shadowOffsetY = 12;
          c.beginPath();
          c.roundRect(-121, -30, 242, 60, 17);
          c.fillStyle = grad(-119, -23, 120, 60, ['#28476b', '#112b51', '#0b1a35', '#172f54']);
          c.fill();
          c.restore();
          c.strokeStyle = grad(-116, -32, 110, 28, [hue, '#89c7ff45', '#9edbff20', hue]);
          c.lineWidth = 0.9;
          c.stroke();
          path(
            [
              [-68, -12],
              [-68, 12],
            ],
            '#b8d1ea31',
            1,
          );
          write(tasks[i], -54, -1, 15.5, cream, 'Sans', 720, 'left');
          write(names[i], -54, 15, 11.5, '#bfcee3', 'Sans', 520, 'left');
          capsule(52, -12, 55, 24, hue + '12', hue + '52');
          write(['09:00', '11:00', '15:00'][i], 79.5, 4, 11, hue, 'Sans', 680);
          glint(c, -69 + 44 * Math.sin(t0 * 0.8 + i * 2), -30, 5, i === 1);
        });
        const marker = mix(-94 * smooth(0.16, 0.78, v), 0, flow);
        disc(marker, 0, 18, gradient(marker - 4, -7, 26, '#21466a', '#071429'));
        ring(marker, 0, 18, hue + '70', 0.85);
        cotton(marker, 0, 12.1, hue);
      },
    );
  }
  // Team constellation and live progress
  group(wheel, 180, centerY, 0.74 + 0.26 * st.orbit, 0, () => {
    glow(c, 0, 0, 150, '24,111,255', 0.27);
    c.save();
    c.rotate(t0 * 0.095);
    for (let i = 0; i < 90; i++) {
      const a = (i / 90) * tau,
        r = i % 5 ? 99 : 103;
      path(
        [
          [96 * Math.cos(a), 96 * Math.sin(a)],
          [r * Math.cos(a), r * Math.sin(a)],
        ],
        i % 5 ? '#97c9ec63' : gold,
        1,
      );
    }
    c.restore();
    disc(0, 0, 83, gradient(-24, -19, 103, '#172e56', '#030e23'));
    ring(0, 0, 80, '#3f609373', 6);
    ring(0, 0, 71, '#73b1ff61', 0.7);
    const end = -Math.PI / 2 + tau * ((2 / 3) * st.orbit + st.done / 3);
    c.lineCap = 'round';
    c.save();
    c.shadowColor = '#ffb34db5';
    c.shadowBlur = 15;
    ring(0, 0, 80, metal(84), 5, -Math.PI / 2, end);
    c.restore();
    glint(c, 80 * Math.cos(end), 80 * Math.sin(end), 13, true);
    write('2/3', 0, 11, 51, cream, 'Choy', 400);
    write('bajarildi', 0, 35, 13, gold, 'Sans', 650);
    for (let i = 0; i < 3; i++) {
      const a = -Math.PI / 2 + (tau * i) / 3 + 0.024 * Math.sin(t0 + i);
      const x = Math.cos(a) * 127,
        y = Math.sin(a) * 119;
      capsule(x - 43, y - 14, 86, 28, '#0a1e3a', colors[i] + 'ae');
      if (i < 2) check(x - 28, y, 5, 1, '#8af8d5', 1.7);
      else {
        ring(x - 27, y, 4, '#fecc78', 1.2);
        disc(x - 27, y, 2 + Math.sin(sec * 3), '#ffd596');
      }
      write(names[i], x + 6, y + 4, 11.2, '#f7f6ed', 'Sans', 680);
    }
  });
  // A turned, milled gold seal. A ring of individual laurel leaves grows out from its foot.
  group(seal, 180, centerY - 9, 0.52 + 0.48 * seal, 0, () => {
    const spin = (1 - seal) * Math.PI * 1.4 + 0.14 * Math.cos(sec * 0.8);
    glow(c, 0, 0, 177, '255,159,58', 0.25);
    for (let j = 0; j < 154; j++) {
      let a = j * 3.681 + 0.065 * t0,
        f = (Math.sin(j * 93) + 1) / 2,
        r = 102 + f * 56 + 6 * Math.cos(j + t0 * 1.3);
      c.save();
      c.globalAlpha = (0.26 + 0.72 * (1 - f)) * (0.64 + 0.36 * Math.cos(j * 26 + sec * 2));
      if (j % 13 === 0) glint(c, r * Math.cos(a), r * Math.sin(a), 5, true);
      else disc(r * Math.cos(a), r * Math.sin(a), f + 0.25, j % 3 ? gold : '#fff');
      c.restore();
    }
    for (const d of [-1, 1]) {
      c.save();
      c.scale(d, 1);
      const reach = seal * 2.5;
      for (let j = 0; j <= 16; j++) {
        const a = 0.035 + j * 0.151;
        if (a > reach) break;
        const x = 119 * Math.sin(a),
          y = 119 * Math.cos(a),
          f = smooth(a - 0.2, a + 0.13, reach);
        group(f, x, y, 0.86 + 0.15 * Math.cos(a * 2), -a, () => {
          path(
            [
              [0, 0],
              [18, -1.3],
            ],
            '#e6a44e',
            1,
          );
          for (let k of [-1, 1]) {
            c.save();
            c.rotate(k * 0.64);
            c.fillStyle = grad(0, -3, 17, 4, ['#89511d', '#ffe394', '#a5581d', '#ffedb2']);
            c.beginPath();
            c.moveTo(0, 0);
            c.quadraticCurveTo(7, -7, 19, 0);
            c.quadraticCurveTo(8, 6, 0, 0);
            c.fill();
            c.restore();
          }
        });
      }
      c.restore();
    }
    c.save();
    c.rotate(0.085 * Math.sin(t0));
    c.scale(0.16 + 0.84 * Math.abs(Math.cos(spin)), 1);
    const alloy = metal(91);
    for (let j = 6; j >= 0; j--) disc(j * Math.sin(spin) * 2, j, 90, j % 2 ? '#94531f' : '#643507');
    disc(0, 0, 91, alloy);
    ring(0, 0, 90, '#ffe7af', 1.2);
    ring(0, 0, 86, '#a06125', 1);
    disc(0, 0, 80, gradient(-24, -51, 137, '#224da2', '#030c24'));
    ring(0, 0, 78, '#e9b86a', 1.2);
    for (let j = 0; j < 48; j++) {
      let a = (tau * j) / 48;
      disc(70 * Math.sin(a), 70 * Math.cos(a), 0.95, '#fdd794');
    }
    cotton(0, -46, 10, gold);
    check(0, 4, 42, st.sign, alloy, 10);
    for (let j = -1; j <= 1; j++) star(16 * j, 49 - Math.abs(j) * 3, j ? 3 : 6, gold);
    c.restore();
    glint(c, -58, -69, 14 + 6 * Math.cos(t0 * 2), true);
    glint(c, 69, 57, 8, true);
    star(0, 120, 9, cream);
  });
}
// The loader and the scroll animation share a canvas and one animation clock.
export function createScene(host, poster, transferredDraw) {
  const draw = transferredDraw || createCup(host, poster);
  const seek = choreography();
  const tilt = { x: 0, y: 0 };
  return (time, phase, anchor, position, mix, pointer) => {
    const weight = Math.max(0, 1 - position);
    tilt.x += (weight * (pointer?.x ?? 0) * 0.18 - tilt.x) * mix;
    tilt.y += (weight * (pointer?.y ?? 0) * 0.065 - tilt.y) * mix;
    draw(time, phase, anchor, position, seek(position), paintJourney, tilt);
  };
}
