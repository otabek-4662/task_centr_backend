'use strict';
export function createCup(loader, porcelain = loader.querySelector('.launch-china')) {
  const canvas = document.createElement('canvas');
  canvas.setAttribute('aria-hidden', 'true');
  loader.prepend(canvas);
  const ctx = canvas.getContext('2d', { alpha: false });
  const layer = () => document.createElement('canvas'),
    sky = layer(),
    pot = layer(),
    tau = 2 * Math.PI;
  const mix = (a, b, t) => a + (b - a) * t,
    smooth = (a, b, x) => {
      let t = Math.min(1, Math.max(0, (x - a) / (b - a)));
      return t * t * (3 - 2 * t);
    };
  let seed = 762489;
  const rand = () => (seed = (Math.imul(seed, 1664525) + 1013904223) >>> 0) / 4294967296;
  const normal = () => rand() + rand() + rand() - 1.5;
  function enamel() {
    const tile = layer();
    tile.width = tile.height = 1024;
    const c = tile.getContext('2d');
    c.scale(2, 2);
    c.lineJoin = 'round';
    c.lineCap = 'round';
    const W = '#f00',
      B = '#000',
      G = '#0f0';
    function line(d, fill, ink, width) {
      let p = new Path2D(d);
      if (fill) {
        c.fillStyle = fill;
        c.fill(p);
      }
      if (width) {
        c.strokeStyle = ink;
        c.lineWidth = width;
        c.stroke(p);
      }
    }
    c.fillStyle = B;
    c.fillRect(0, 0, 512, 512);
    for (let [y, w, k] of [
      [8, 4, G],
      [27, 11, W],
      [43, 2.5, G],
      [462, 3, G],
      [474, 11, W],
      [494, 6, G],
    ]) {
      c.fillStyle = k;
      c.fillRect(0, y, 512, w);
    }
    c.translate(256, 0);
    for (let side of [1, -1]) {
      c.save();
      c.scale(side, 1);
      line(
        'M0 322 C58 240 119 292 157 183 C187 99 242 149 222 100 C289 127 246 219 214 206 Q238 188 220 178 C202 169 191 210 203 238 Q177 235 185 206 C143 350 69 264 0 370Z',
        W,
        G,
        3,
      );
      line(
        'M256 250 C215 249 209 303 167 274 Q169 303 187 307 C135 343 64 298 0 404 C45 381 81 370 120 372 Q182 374 214 331 Q211 367 179 382 Q226 377 256 332Z',
        W,
        G,
        3,
      );
      line('M256 276 Q230 324 212 311 Q232 319 256 297Z', B);
      line(
        'M5 77Q72 131 115 94 Q161 45 193 98 C144 81 161 143 115 160 Q126 124 108 135 Q58 163 5 77Z',
        W,
        G,
        2.5,
      );
      line('M154 409 C215 373 229 443 256 381L256 441Q225 418 211 426Q196 404 154 409Z', W, G, 3);
      c.restore();
    }
    line(
      'M0 309 C-33 240 -121 255 -115 166 Q-103 185 -80 187 C-81 133 -29 134 0 63 C29 134 81 133 80 187 Q103 185 115 166 C121 255 33 240 0 309Z',
      W,
      G,
      3,
    );
    line(
      'M0 274 C-21 235 -64 248 -69 204 Q-42 229 -35 213 C-51 186 -35 166 0 130 C35 166 51 186 35 213 Q42 229 69 204 C64 248 21 235 0 274Z',
      B,
    );
    line('M0 235Q-31 205 0 176Q31 205 0 235Z', W, G, 3);
    line('M0 388L19 417 0 446 -19 417Z', G);
    return tile;
  }
  const outer = Array.from({ length: 43 }, (_, i) => {
    let a = 0.41 + (1.125 * i) / 42;
    return [Math.sin(a), 0.535 - 1.065 * Math.cos(a)];
  });
  const shape = [
    [...outer, [1.004, 0.515], [1.012, 0.525], [1.013, 0.543], [1.006, 0.555], [0.994, 0.56], [0.978, 0.556]],
    [
      [0.978, 0.556],
      [0.964, 0.54],
      [0.961, 0.512],
      [0.954, 0.461],
      [0.947, 0.421],
      [0.932, 0.34],
      [0.84, 0.07],
      [0.58, -0.206],
      [0, -0.362],
    ],
    [
      [0.405, -0.433],
      [0.398, -0.458],
      [0.37, -0.48],
      [0.36, -0.51],
      [0.368, -0.58],
      [0.37, -0.604],
      [0.363, -0.623],
      [0.325, -0.63],
      [0, -0.621],
    ],
  ];
  function makeGl() {
    const g = pot.getContext('webgl', {
      alpha: true,
      antialias: true,
      powerPreference: 'low-power',
      preserveDrawingBuffer: true,
    });
    if (!g) return null;
    const program = g.createProgram();
    function shader(type, txt) {
      const s = g.createShader(type);
      g.shaderSource(s, txt);
      g.compileShader(s);
      if (!g.getShaderParameter(s, g.COMPILE_STATUS)) throw new Error(g.getShaderInfoLog(s));
      g.attachShader(program, s);
    }
    shader(
      g.VERTEX_SHADER,
      `attribute vec3 xyz,dir;attribute float u;
 varying vec3 pos,norm,local;varying vec2 coord;uniform vec3 angle;
 mat2 R(float a){float c=cos(a),s=sin(a);return mat2(c,s,-s,c);}
 vec3 rotate(vec3 p){p.zx=R(angle.x)*p.zx;p.yz=R(angle.y)*p.yz;p.xy=R(angle.z)*p.xy;return p;}
 void main(){pos=rotate(xyz);norm=rotate(dir);local=xyz;coord=vec2(u,0.);
 gl_Position=vec4(pos.x*.83,pos.y*1.073,-pos.z*.45,1.-pos.z/6.);}`,
    );
    shader(
      g.FRAGMENT_SHADER,
      `precision highp float;

varying vec3 pos,norm,local;
varying vec2 coord; uniform float edge;
uniform sampler2D design;
uniform float kind, time, peel;
float sq(float x){return x*x;}
float panel(vec3 r,vec3 d,vec2 size){
 vec3 a=normalize(cross(vec3(0,1,0),d));
 vec3 b=cross(d,a);
 vec2 uv=abs(vec2(dot(r,a),dot(r,b))/size);
 return smoothstep(.02,.5,dot(d,r))*(1.-smoothstep(.67,1.1,max(uv.x,uv.y)));
}
float beam(vec3 r,vec3 d,float spread){return pow(max(0.,dot(r,normalize(d))),spread);}
vec3 room(vec3 r){
 vec3 blue=vec3(.37,.62,1.),warm=vec3(1.,.78,.46);
 float elevation=r.y;
 vec3 l=vec3(.04,.07,.145)+blue*.27*smoothstep(-.43,.95,elevation);
 l+=warm*beam(r,vec3(.8,.45,-1.),13.)*2.3+blue*beam(r,vec3(-.8,.55,.07),7.)*1.35;
 l+=vec3(1.,.88,.72)*panel(r,normalize(vec3(-.73,.51,.73)),vec2(.155,.43))*1.9;
 l+=blue*panel(r,normalize(vec3(-1.,.25,.26)),vec2(.048,.56))*2.2;
 l+=warm*panel(r,normalize(vec3(.95,.25,-.23)),vec2(.125,.65))*2.;
 l+=blue*panel(r,normalize(vec3(.47,-.26,.92)),vec2(.06,.4))*.58;
 l+=vec3(1.,.9,.7)*beam(r,vec3(.24,.95,.14),54.)*1.5;
 l+=vec3(.66,.8,1.)*beam(r,vec3(-.45,.48,-.93),38.)*2.4;
 l+=vec3(1.,.74,.45)*exp(-sq((r.y+.44)*19.))*.26;
 return l;
}
void main(){
 float d = pos.x - .19*pos.y+.043*sin(17.*pos.y+time*2.)+.025*sin(32.*pos.x-18.*pos.y);
 float n0=fract(sin(dot(floor(pos.xy*190.),vec2(79.91,17.17)))*43758.54);
 float delta=edge-d;
 if(delta<.15*(n0-.53))discard;
 vec3 n=normalize(norm),v=normalize(vec3(0.,0.,6.)-pos);
 if(dot(n,v)<0.)n=-n;
 float y=local.y, rad=length(local.xz);
 float u=coord.x, white=0.,gold=0.,shade=1.;
 if(kind==0.){
  vec3 mask=texture2D(design,vec2(u*5.+.5,(y+.39)/.9)).rgb;
  white=max(mask.r,mask.b*(1.-peel)); gold=mask.g;
  if(y<-.39||y>.509){white=0.;gold=0.;}
  if(y>.507||abs(y+.42)<.009||abs(y-.495)<.004)gold=1.;
  shade=smoothstep(-.62,.29,y)*.39+.61;
 }else if(kind==1.){
  white=.075;shade=.61+.22*smoothstep(.38,.55,y);
  gold=float(y>.504||abs(y-.45)<.005);
  if(y<.436&&y>.428)white=0.;
 }else if(kind==2.){
  gold=float(y<-.60||abs(y+.52)<.009);
  white=float(abs(y+.575)<.014); shade=.61;
 }
 vec3 r=reflect(-v,n);
 vec3 k=normalize(vec3(-.72,.9,.86));
 float key=max(0.,dot(n,k));
 float back=max(0.,dot(n,normalize(vec3(.75,.55,-.57))));
 float rim=pow(1.-max(0.,dot(n,v)),3.5);
 vec3 env=room(r);
 vec3 light=vec3(.59,.6,.62)+vec3(.87,.8,.65)*key+vec3(.7,.48,.3)*back;
 vec3 pigment=mix(vec3(.008,.067,.212),vec3(1.,.964,.854),white);
 vec3 china=pigment*light*shade;
 china+=env*(.069+rim*.42)*shade;
 china+=vec3(.22,.36,.59)*beam(r,k,19.)*shade;
 china+=vec3(.6,.76,1.)*rim*.4;
 vec3 gild=vec3(1.,.684,.294)*(.38*light+env*1.05+.155)+max(env-1.03,0.)*.85;
 gild+=vec3(.32,.2,.08)*rim;
 vec3 col=mix(china,gild,smoothstep(.02,.92,gold));
 col+=vec3(.27,.45,.8)*exp(-abs(delta)*14.)*(.3+n0*.7);
 col+=vec3(1.,.79,.36)*exp(-abs(delta)*39.)*n0;
 col+=vec3(1.,.85,.55)*gold*pow(max(0.,cos(3.14159265*(pos.x+.86*cos(time*1.5707963)))),96.);
 gl_FragColor=vec4(col,1.);
}`,
    );
    g.linkProgram(program);
    if (!g.getProgramParameter(program, g.LINK_STATUS)) throw new Error(g.getProgramInfoLog(program));
    g.useProgram(program);
    let vertices = [],
      spans = [];
    for (let [kind, pts] of shape.entries()) {
      const start = vertices.length / 7;
      for (let j = 0; j < pts.length - 1; j++)
        for (let k = 0; k <= 144; k++)
          for (let i of [j, j + 1]) {
            const [r, y] = pts[i],
              a = (tau * k) / 144,
              l = pts[Math.max(0, i - 1)],
              h = pts[Math.min(pts.length - 1, i + 1)],
              dr = h[0] - l[0],
              dy = h[1] - l[1],
              n = Math.hypot(dr, dy);
            vertices.push(
              r * Math.sin(a),
              y,
              r * Math.cos(a),
              (dy * Math.sin(a)) / n,
              -dr / n,
              (dy * Math.cos(a)) / n,
              k / 144,
            );
          }
      spans.push([start, vertices.length / 7 - start]);
    }
    g.bindBuffer(g.ARRAY_BUFFER, g.createBuffer());
    g.bufferData(g.ARRAY_BUFFER, new Float32Array(vertices), g.STATIC_DRAW);
    for (let [name, n, off] of [
      ['xyz', 3, 0],
      ['dir', 3, 12],
      ['u', 1, 24],
    ]) {
      let i = g.getAttribLocation(program, name);
      g.enableVertexAttribArray(i);
      g.vertexAttribPointer(i, n, g.FLOAT, false, 28, off);
    }
    const tex = g.createTexture();
    g.bindTexture(g.TEXTURE_2D, tex);
    g.pixelStorei(g.UNPACK_FLIP_Y_WEBGL, true);
    g.texImage2D(g.TEXTURE_2D, 0, g.RGBA, g.RGBA, g.UNSIGNED_BYTE, enamel());
    g.generateMipmap(g.TEXTURE_2D);
    g.texParameteri(g.TEXTURE_2D, g.TEXTURE_MIN_FILTER, g.LINEAR_MIPMAP_LINEAR);
    g.texParameteri(g.TEXTURE_2D, g.TEXTURE_WRAP_T, g.CLAMP_TO_EDGE);
    let loc = {};
    for (let name of ['time', 'angle', 'edge', 'kind', 'peel'])
      loc[name] = g.getUniformLocation(program, name);
    g.enable(g.DEPTH_TEST);
    g.clearColor(0, 0, 0, 0);
    return (t, A, B, C, e) => {
      g.viewport(0, 0, pot.width, pot.height);
      g.clear(g.COLOR_BUFFER_BIT | g.DEPTH_BUFFER_BIT);
      g.uniform3f(loc.angle, A, B, C);
      g.uniform1f(loc.edge, e);
      g.uniform1f(loc.time, t);
      spans.forEach(([s, n], i) => {
        g.uniform1f(loc.kind, i);
        g.drawArrays(g.TRIANGLE_STRIP, s, n);
      });
    };
  }
  let render = null;
  try {
    render = makeGl();
  } catch {}
  pot.addEventListener('webglcontextlost', () => {
    render = null;
  });
  let w, h, D, R, X, Y, baseY;
  const starList = Array.from({ length: 88 }, () => [rand(), rand(), rand(), rand() * tau]);
  const rubies = ['#ffc064', '#ffedbe', '#f4f6ff', '#50a8ff', '#1980fc', '#81dcff'];
  const sparks = Array.from({ length: 4300 }, (_, i) => {
    const a = normal() * 1.35,
      phi = 0.43 + 1.12 * rand(),
      r = Math.sin(phi);
    return [
      r * Math.sin(a),
      0.535 - 1.065 * Math.cos(phi),
      r * Math.cos(a),
      rand(),
      rand(),
      normal(),
      normal(),
      rand(),
      i % 6,
    ];
  });
  const mesh = [];
  for (let j = 0; j < 8; j++)
    for (let i = 0; i <= 20; i++) {
      let phi = 0.43 + (1.125 * (j + (j > 0 && j < 7 ? normal() * 0.52 : 0))) / 7;
      let a = (i - 10 + normal() * 0.69) * 0.157;
      mesh.push([
        Math.sin(phi) * Math.sin(a),
        0.535 - 1.065 * Math.cos(phi),
        Math.sin(phi) * Math.cos(a),
        rand(),
      ]);
    }
  function glow(c, x, y, r, rgb, alpha) {
    if (alpha <= 0) return;
    const g = c.createRadialGradient(x, y, 0, x, y, r);
    g.addColorStop(0, 'rgba(' + rgb + ',' + alpha + ')');
    g.addColorStop(0.28, 'rgba(' + rgb + ',' + alpha * 0.4 + ')');
    g.addColorStop(1, 'rgba(' + rgb + ',0)');
    c.fillStyle = g;
    c.fillRect(x - r, y - r, 2 * r, 2 * r);
  }
  function glint(c, x, y, r, hot = true) {
    if (r < 0.25) return;
    glow(c, x, y, r * 2.4, hot ? '255,151,49' : '70,143,255', 0.315);
    c.save();
    c.translate(x, y);
    for (let i = 0; i < 4; i++) {
      c.rotate(Math.PI / 4);
      let a = i % 2 ? 1 : 0.45;
      c.fillStyle = hot ? '#ffe5a0' : '#9edaff';
      c.beginPath();
      c.moveTo(0, -a * r);
      c.quadraticCurveTo(0.018 * r, -0.05 * r, 0.114 * r, 0);
      c.quadraticCurveTo(0.018 * r, 0.05 * r, 0, a * r);
      c.quadraticCurveTo(-0.018 * r, 0.05 * r, -0.114 * r, 0);
      c.quadraticCurveTo(-0.018 * r, -0.05 * r, 0, -a * r);
      c.fill();
    }
    c.fillStyle = '#fff';
    c.beginPath();
    c.arc(0, 0, r * 0.114, 0, tau);
    c.fill();
    c.restore();
  }
  // A faint celestial dial frames the wider composition. Cache it with the
  // sky on resize so the tick marks cost nothing in the animation loop.
  function dial(c) {
    c.save();
    c.translate(X, baseY);
    c.lineWidth = Math.max(0.7, D * 0.0011);
    for (const [radius, color] of [
      [0.502, '#ffd79938'],
      [0.531, '#81baff22'],
    ]) {
      c.strokeStyle = color;
      c.beginPath();
      c.arc(0, 0, D * radius, 0, tau);
      c.stroke();
    }
    for (let i = 0; i < 144; i++) {
      c.rotate(tau / 144);
      const major = i % 12 === 0;
      c.strokeStyle = major ? '#f6cf8aab' : '#b6d5ff45';
      c.beginPath();
      c.moveTo(0, D * 0.509);
      c.lineTo(0, D * (major ? 0.531 : 0.515));
      c.stroke();
      if (i % 36 === 0) glint(c, 0, D * 0.531, D * 0.016);
    }
    c.restore();
  }
  function resize(anchor) {
    const rect = canvas.getBoundingClientRect(),
      ratio = Math.min(2, devicePixelRatio, Math.sqrt(1150000 / (rect.width * rect.height)));
    sky.width = canvas.width = w = Math.round(rect.width * ratio);
    sky.height = canvas.height = h = Math.round(rect.height * ratio);
    D = anchor ? anchor.size * ratio : Math.min(w, h * 0.54);
    R = D * 0.382;
    pot.width = Math.ceil((2 * R) / 0.83);
    pot.height = Math.ceil((2 * R) / 1.073);
    X = anchor ? anchor.x * ratio : w * 0.5;
    baseY = anchor ? anchor.y * ratio : h / 2 - 0.26 * D;
    let c = sky.getContext('2d');
    c.fillStyle = '#010815';
    c.fillRect(0, 0, w, h);
    glow(c, X, baseY, D * 0.97, '9,41,92', 0.57);
    glow(c, X + 0.22 * D, baseY - 0.235 * D, D * 0.45, '10,79,159', 0.41);
    glow(c, X - 0.2 * D, baseY + 0.2 * D, D * 0.33, '12,78,169', 0.32);
    seed = 47645;
    c.globalCompositeOperation = 'lighter';
    for (let i = 0; i < 6400; i++) {
      c.globalAlpha = 1;
      let u = rand() - 0.5,
        a = u * 12,
        inv = normal(),
        v = (0.16 + 0.1 * Math.cos(a * 2)) * (i % 3 ? 1 : 0.26) * inv;
      let x = X + D * (u * 1.2 + 0.074 * Math.sin(a) + v),
        y = baseY + D * (-1.29 * u + 0.078 * Math.cos(a * 1.17) + v * 0.65);
      let s = rand() ** 4;
      if (i < 28) {
        glow(c, x, y, D * 0.16, '5,42,104', 0.12);
        continue;
      }
      c.fillStyle = rubies[i % 5 ? 4 : 1];
      c.globalAlpha = (0.08 + 0.46 * rand()) * (0.18 + 0.72 * s);
      c.fillRect(x, y, D * (0.00065 + 0.0016 * s), D * (0.00045 + 0.0014 * s));
    }
    for (let i = 0; i < 1150; i++) {
      let x = rand() * w,
        y = rand() * h,
        s = rand() ** 4;
      c.fillStyle = rubies[i % 6];
      c.globalAlpha = (0.22 + 0.67 * rand()) * (1 - 0.78 * smooth(0.245, 0.49, (y - baseY) / D));
      c.fillRect(x, y, 0.3 + D * 0.00185 * s, 0.3 + D * 0.00185 * s);
    }
    c.globalAlpha = 1;
    if (X > w * 0.6 && rect.width >= 920) dial(c);
  }
  function traceOrbit(t, front, shine) {
    let theta = (t * tau) / 4 + 2.74;
    const pos = (a) => {
      let x = 0.463 * D * Math.cos(a),
        y = 0.273 * D * Math.sin(a),
        k = 0.255 + 0.07 * Math.sin((t * tau) / 8);
      return [X + x * Math.cos(k) - y * Math.sin(k), Y + x * Math.sin(k) + y * Math.cos(k) + D * 0.027];
    };
    ctx.save();
    ctx.globalCompositeOperation = 'lighter';
    for (let i = 0; i < 136; i++) {
      let a = theta - i * 0.035;
      if (Math.sin(a) > 0 !== front) continue;
      let [x, y] = pos(a),
        [u, v] = pos(a - 0.038);
      let l = (1 - i / 136) ** 1.7;
      ctx.globalAlpha = l * shine;
      ctx.lineWidth = D * 0.011;
      ctx.strokeStyle = '#ff87251f';
      ctx.beginPath();
      ctx.moveTo(x, y);
      ctx.lineTo(u, v);
      ctx.stroke();
      ctx.lineWidth = D * (0.00105 + 0.0023 * l);
      ctx.strokeStyle = '#ffd98c';
      ctx.stroke();
      if (i % 2 === 0) glow(ctx, x, y, D * 0.026, '255,136,32', 0.045);
    }
    ctx.globalAlpha = shine;
    if (Math.sin(theta) > 0 === front) {
      let [x, y] = pos(theta);
      glow(ctx, x, y, 0.082 * D, '255,146,51', 0.53);
      glint(ctx, x, y, 0.056 * D);
    }
    ctx.restore();
  }
  // The inline texture was rendered by this shader at the opening pose. Reuse
  // it with the same moving edge and projected particles when WebGL is unavailable.
  const openingPose = 1.55;

  // Keep the glint on the ceramic, including the upper and lower rims.
  const glaze = layer();
  function paintPorcelain(edge, t) {
    if (!porcelain.naturalWidth) throw new Error('Porcelain texture unavailable');
    if (glaze.width !== pot.width || glaze.height !== pot.height) {
      glaze.width = pot.width;
      glaze.height = pot.height;
    }
    const c = glaze.getContext('2d');
    c.clearRect(0, 0, glaze.width, glaze.height);
    c.save();
    c.translate(glaze.width / 2, glaze.height / 2);
    c.scale(R, R);
    c.beginPath();
    c.moveTo(-2, -1);
    // Sample the shader's irregular assembly edge in profile.
    for (let i = 0; i <= 224; i++) {
      const y = i / 112 - 1;
      const x = edge - 0.19 * y - 0.043 * Math.sin(-17 * y + t * 2);
      c.lineTo(x - 0.025 * Math.sin(32 * x + 18 * y) + 0.024 * Math.sin(i * 47), y);
    }
    c.lineTo(-2, 1);
    c.clip();
    c.drawImage(porcelain, -1 / 0.83, -1 / 1.073, 2 / 0.83, 2 / 1.073);
    c.globalCompositeOperation = 'source-atop';
    const shine = c.createLinearGradient(edge - 0.14, 0, edge + 0.06, 0.038);
    shine.addColorStop(0, 'rgba(131,195,255,0)');
    shine.addColorStop(0.67, 'rgba(170,222,255,.52)');
    shine.addColorStop(1, '#ffedb7');
    c.fillStyle = shine;
    c.fillRect(-2, -1, 4, 2);
    c.restore();
    ctx.drawImage(glaze, X - glaze.width / 2, Y - glaze.height / 2);
  }
  function paint(t, f, scroll, dissolve, tilt) {
    const p = (t * tau) / 8;

    const pose = render ? p : (openingPose * tau) / 8;
    const edge = mix(-1.36, 1.36, f),
      A = (render ? tilt?.x || 0 : 0) + dissolve * 1.44 - 0.23 * Math.sin(pose + 0.5) + 0.035,
      B = (render ? tilt?.y || 0 : 0) + dissolve * 0.37 + 0.261 + 0.063 * Math.cos(pose + 0.4),
      C = 0.163 + 0.068 * Math.cos(pose - 0.95);
    const ca = Math.cos(A),
      sa = Math.sin(A),
      cb = Math.cos(B),
      sb = Math.sin(B),
      cc = Math.cos(C),
      sc = Math.sin(C);
    Y = baseY + D * 0.021 * Math.sin(p + 0.48);
    function project(x, y, z) {
      const rx = x * ca + z * sa,
        rz = z * ca - x * sa,
        ry = y * cb - rz * sb;
      let a = rx * cc - ry * sc,
        b = rx * sc + ry * cc,
        d = rz * cb + y * sb,
        m = R / (1 - d / 6);
      return [X + a * m, Y - b * m, a - 0.19 * b, d];
    }
    ctx.globalCompositeOperation = 'source-over';
    ctx.globalAlpha = 1;
    const drift = X > w * 0.6 ? 0 : scroll * D * 0.05;
    ctx.drawImage(sky, 0, -drift, w, h + drift);
    ctx.globalCompositeOperation = 'lighter';
    for (let [x, y, s, phase] of starList) {
      let m = 0.5 + 0.5 * Math.cos(phase + 2 * p);
      let size = (0.002 + 0.012 * s * s) * (0.22 + 0.78 * m);
      if (X > w * 0.6 ? x < 0.48 && y > 0.18 && y < 0.8 : y > 0.59 && y < 0.78) size *= 0.18;
      glint(
        ctx,
        x * w + D * 0.006 * Math.sin(phase + p),
        y * h + D * 0.013 * Math.cos(phase + p),
        D * size,
        phase > 4,
      );
    }
    glint(ctx, X + D * 0.226, baseY - D * 0.51, D * (0.014 + 0.01 * Math.cos(p * 2)), true);
    glint(ctx, X - D * 0.313, baseY - D * 0.322, D * (0.012 + 0.008 * Math.sin(p * 2)), false);
    traceOrbit(t, false, 0.94 * (1 - 0.55 * dissolve));
    if (dissolve < 0.999) {
      if (scroll < 1 && f > 0.6) steam(t, smooth(0.6, 1, f));
      glow(ctx, X, Y, D * 0.48, '26,102,247', 0.16);
      ctx.globalCompositeOperation = 'source-over';
      if (render) {
        render(t, A, B, C, edge);
        ctx.drawImage(pot, X - pot.width * 0.5, Y - pot.height * 0.5);
      } else paintPorcelain(edge, t);
      ctx.globalCompositeOperation = 'lighter';
      // A complete bowl needs no further mesh or particle projections at rest.
      if (f < 0.999) {
        let points = mesh.map(([x, y, z, r]) => [...project(x, y, z), r]);
        for (let i = 0; i < points.length; i++) {
          let [x, y, k, d, a] = points[i];
          if (d < 0.04) continue;
          let visibility =
            smooth(edge - 0.12, edge + 0.09, k) * (0.27 + 0.73 * (1 - smooth(edge + 0.14, edge + 0.83, k)));
          if (visibility < 0.02) continue;
          ctx.globalAlpha = visibility;
          for (let j of [i % 21 ? i - 1 : -1, i - 21, i % 21 ? i - 22 : -1]) {
            if (j < 0) continue;
            let [u, v, n, q] = points[j];
            if (n < edge - 0.11 || q < 0.04) continue;
            ctx.beginPath();
            ctx.moveTo(x, y);
            ctx.lineTo(u, v);
            ctx.strokeStyle = a > 0.46 ? '#ffca77c7' : '#73b5ffa3';
            ctx.lineWidth = D * 0.00145;
            ctx.stroke();
          }
          glint(
            ctx,
            x,
            y,
            D * (0.0025 + 0.018 * a ** 5) * (0.86 + 0.25 * Math.sin(p * 4 + a * 113)),
            a > 0.38,
          );
        }
        ctx.globalAlpha = 1;
        for (let [x, y, z, s, r, dx, dy, n, i] of sparks) {
          let [u, v, k, q] = project(x, y, z);
          const dist = k - edge + 0.19 * dx,
            flight = smooth(-0.06, 0.87, dist);
          if (dist < -0.225 || q < -0.03) continue;
          let b = smooth(-0.225, -0.02, dist) * (1 - 0.61 * flight);
          if (flight > 0.01) {
            const angle = s * 18 + flight * 6 + p * 2;
            const spread = 0.18 + 0.25 * s;
            u +=
              D * flight * (0.19 + 0.11 * Math.cos(angle) + dx * spread + 0.11 * Math.sin(flight * tau + p));
            v -= D * flight * (0.12 + r * 0.37 + dy * spread + 0.042 * Math.sin(angle));
          }
          let sz = (0.00062 + 0.00245 * n * n) * D * (1 + 0.32 * Math.sin(2 * p + 13 * r));
          ctx.globalAlpha = b * (0.41 + 0.47 * n);
          ctx.fillStyle = rubies[i];
          ctx.fillRect(u, v, sz, sz);
          if (n > 0.972) glow(ctx, u, v, sz * 4, i <= 1 ? '255,154,38' : '66,136,255', 0.53);
          if (n > 0.995) glint(ctx, u, v, sz * 4, i <= 2);
        }
        ctx.globalAlpha = 1;
      }
      if (edge > -0.95) {
        let a = 0.8 * Math.sin(2 * p);
        const [x, y, k] = project(Math.sin(a), 0.55, Math.cos(a));
        if (k < edge - 0.07) glint(ctx, x, y, D * (0.016 + 0.012 * Math.cos(4 * p)));
      }
    }
    traceOrbit(t, true, 0.99 * (1 - 0.7 * dissolve));
    ctx.globalCompositeOperation = 'source-over';
  }

  function steam(time, opacity) {
    ctx.save();
    for (let n = 0; n < 4; n++)
      for (let i = 0; i < 54; i++) {
        const a = (i / 54 + time * 0.155 + n * 0.013) % 1;
        const x =
          X +
          D *
            (0.067 * (n - 1.5) +
              a *
                (0.035 * Math.cos(a * 7 + time + n * 0.91) +
                  0.045 * Math.sin(-time * 0.76 + a * 8 + n * 0.71)));
        const y = Y - D * (0.164 + a * 0.247) + D * 0.02 * Math.sin(n);
        const l = opacity * Math.sin(Math.PI * a);
        glow(ctx, x, y, D * (0.023 + 0.042 * a), n === 1 ? '248,204,131' : '135,184,255', 0.024 * l);
        if (i % 9 === 0) glint(ctx, x, y, D * 0.005 * l * (0.5 + 0.5 * Math.cos(i + time)), true);
      }
    ctx.restore();
  }
  const tools = { ctx, glow, glint, mix, smooth };
  let width,
    height,
    lastAnchor,
    previousTime = 0,
    slowFrames = 0;
  function draw(seconds, phase, anchor, scroll = 0, story, overlay, tilt) {
    const host = canvas.parentElement;
    if (!host || !host.clientWidth || !host.clientHeight) return;
    if (width !== host.clientWidth || height !== host.clientHeight || lastAnchor !== anchor) {
      width = host.clientWidth;
      height = host.clientHeight;
      lastAnchor = anchor;
      resize(anchor);
    }
    // On a slow GPU keep the particle motion but use the pre-rendered glaze.
    if (render && previousTime) {
      slowFrames = seconds - previousTime > 0.075 ? slowFrames + 1 : 0;
      if (slowFrames >= 3 && porcelain.naturalWidth) render = null;
    }
    previousTime = seconds;
    const dissolve = story?.cup || 0;
    paint(openingPose + seconds * 0.545 + scroll * 1.45, phase * (1 - dissolve), scroll, dissolve, tilt);
    if (scroll > 0 && overlay) {
      const unit = D / (360 * 0.91);
      ctx.save();
      ctx.translate(X, baseY);
      ctx.scale(unit, unit);
      ctx.translate(-180, -245.7);
      overlay(tools, seconds, story);
      ctx.restore();
    }
  }
  draw.canvas = canvas;
  return draw;
}
