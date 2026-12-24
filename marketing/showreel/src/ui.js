'use strict';
// Vector rebuild of Hinterlay's UI pieces (sizes in dp = CSS px inside the phone screen).

const TPL = '../../app/src/main/assets/templates/';
const IMG = {
  // u...: the owner's photos (assets/photos); x...: pictures the owner supplied whose rights are unknown (assets/extra,
  // git-ignored, made by prep_extra.py); anything else: the app's own Inspire templates
  bg: n => (n[0] === 'u' ? `assets/photos/${n}.jpg` : n[0] === 'x' ? `assets/extra/${n}.jpg` : `${TPL}${n}.webp`),
  fg: n => (n[0] === 'u' ? `assets/photos/${n}_fg.png` : n[0] === 'x' ? `assets/extra/${n}_fg.png` : `${TPL}${n}_fg.webp`),
  aspect: { u1: 495 / 701, u2: 510 / 698, u3: 468 / 625, u4: 487 / 694, u5: 465 / 637 },
};
const asp = n => IMG.aspect[n] || 0.8;

// ---------- the app's looks (PhotoLook colour matrices) ----------
function cmSat(s) { const R = 0.213, G = 0.715, B = 0.072; return [R * (1 - s) + s, G * (1 - s), B * (1 - s), 0, 0, R * (1 - s), G * (1 - s) + s, B * (1 - s), 0, 0, R * (1 - s), G * (1 - s), B * (1 - s) + s, 0, 0, 0, 0, 0, 1, 0]; }
function cmCon(c, b = 0) { const t = (-0.5 * c + 0.5) * 255 + b; return [c, 0, 0, 0, t, 0, c, 0, 0, t, 0, 0, c, 0, t, 0, 0, 0, 1, 0]; }
function cmTint(r, g, b) { return [1, 0, 0, 0, r, 0, 1, 0, 0, g, 0, 0, 1, 0, b, 0, 0, 0, 1, 0]; }
function cmMul(B, A) { // B after A (Android: A.postConcat(B))
  const o = new Array(20).fill(0);
  for (let r = 0; r < 4; r++) {
    for (let c = 0; c < 5; c++) {
      let s = 0;
      for (let k = 0; k < 4; k++) s += B[r * 5 + k] * A[k * 5 + c];
      if (c === 4) s += B[r * 5 + 4];
      o[r * 5 + c] = s;
    }
  }
  return o;
}
const cmChain = (...ms) => ms.reduce((acc, m) => cmMul(m, acc));
const LOOKS = {
  Original: cmSat(1),
  Vivid: cmChain(cmSat(1.5), cmCon(1.12)),
  Warm: cmChain(cmSat(1.1), cmTint(22, 6, -22)),
  Cool: cmChain(cmSat(1.05), cmTint(-18, 2, 24)),
  Fade: cmChain(cmSat(0.8), cmCon(0.82, 26)),
  Mono: cmSat(0),
  Noir: cmChain(cmSat(0), cmCon(1.4, -14)),
  Sepia: cmChain(cmSat(0), cmTint(46, 18, -26)),
  Drama: cmChain(cmSat(1.25), cmCon(1.3, -20)),
  Matte: cmChain(cmSat(0.9), cmCon(0.86, 24)),
  Vintage: cmChain(cmSat(0.72), cmCon(0.92, 8), cmTint(20, 8, -16)),
  Cinema: cmChain(cmSat(1.1), cmCon(1.18, -12), cmTint(-6, 4, 10)),
  // video effect Old film (sepia part, from VideoFx)
  OldFilm: cmChain(cmSat(0), [1.08, 0, 0, 0, 12, 0, 0.98, 0, 0, 4, 0, 0, 0.82, 0, -8, 0, 0, 0, 1, 0]),
};
function svgMatrix(m) { return m.map((v, i) => (i % 5 === 4 ? v / 255 : v).toFixed(4)).join(' '); }
let DEFS = null;
function buildDefs() {
  const s = sv('svg', { width: 0, height: 0, style: 'position:absolute' }, document.body);
  DEFS = sv('defs', null, s);
  for (const k in LOOKS) {
    const f = sv('filter', { id: 'look-' + k, 'color-interpolation-filters': 'sRGB' }, DEFS);
    sv('feColorMatrix', { type: 'matrix', values: svgMatrix(LOOKS[k]) }, f);
  }
  // Outline effect: white sticker line from the cut-out (dilate the alpha)
  const o = sv('filter', { id: 'fx-outline', x: '-10%', y: '-10%', width: '120%', height: '120%' }, DEFS);
  sv('feMorphology', { in: 'SourceAlpha', operator: 'dilate', radius: 3.2, result: 'd' }, o);
  sv('feFlood', { 'flood-color': '#fff', result: 'w' }, o);
  sv('feComposite', { in: 'w', in2: 'd', operator: 'in', result: 'ring' }, o);
  const mg = sv('feMerge', null, o); sv('feMergeNode', { in: 'ring' }, mg); sv('feMergeNode', { in: 'SourceGraphic' }, mg);
  // film grain (static seed per use)
  const g = sv('filter', { id: 'fx-grain', x: 0, y: 0, width: '100%', height: '100%' }, DEFS);
  sv('feTurbulence', { type: 'fractalNoise', baseFrequency: '0.9', numOctaves: 1, seed: 3, result: 'n' }, g);
  sv('feColorMatrix', { in: 'n', type: 'matrix', values: '0 0 0 0 0.5  0 0 0 0 0.5  0 0 0 0 0.5  0 0 0 0.9 0', result: 'n2' }, g);
  sv('feComposite', { in: 'n2', in2: 'SourceGraphic', operator: 'in', result: 'n3' }, g);
  sv('feBlend', { in: 'SourceGraphic', in2: 'n3', mode: 'overlay' }, g);
  return DEFS;
}

// ---------- perspective (rect -> quad, like the app's corner offsets) ----------
function quadCss(w, h, off) { // off: 8 corner offsets in widths/heights: TL, TR, BR, BL
  const q = [[off[0] * w, off[1] * h], [w + off[2] * w, off[3] * h], [w + off[4] * w, h + off[5] * h], [off[6] * w, h + off[7] * h]];
  const [x0, y0] = q[0], [x1, y1] = q[1], [x2, y2] = q[2], [x3, y3] = q[3];
  const dx1 = x1 - x2, dx2 = x3 - x2, dy1 = y1 - y2, dy2 = y3 - y2, sx = x0 - x1 + x2 - x3, sy = y0 - y1 + y2 - y3;
  const den = dx1 * dy2 - dx2 * dy1;
  const g = den ? (sx * dy2 - dx2 * sy) / den : 0, hh = den ? (dx1 * sy - sx * dy1) / den : 0;
  const a = x1 - x0 + g * x1, b = x3 - x0 + hh * x3, c = x0, d = y1 - y0 + g * y1, e = y3 - y0 + hh * y3, f = y0;
  const m = [a / w, d / w, 0, g / w, b / h, e / h, 0, hh / h, 0, 0, 1, 0, c, f, 0, 1];
  return { css: `matrix3d(${m.map(v => v.toFixed(6)).join(',')})`, q };
}
const PERSP = {
  FLOOR: [0.24, 0, -0.24, 0, 0, 0, 0, 0],
  WALL_R: [0, 0.2, 0, -0.25, 0, 0.25, 0, -0.2],
  WALL_L: [0, -0.25, 0, 0.2, 0, -0.2, 0, 0.25],
  RISE: [0.2, 0, -0.2, 0, 0, 0, 0, 0],
  FLAT: [0, 0, 0, 0, 0, 0, 0, 0],
};

// ---------- fonts used on photos (the app's own font files) ----------
const FONTS = {
  Sans: 'Geist', Anton: 'anton', 'Bebas Neue': 'bebas_neue', Bangers: 'bangers', Pacifico: 'pacifico', Monoton: 'monoton',
  'Press Start 2P': 'press_start_2p', 'Archivo Black': 'archivo_black', 'Bowlby One': 'bowlby_one', 'Luckiest Guy': 'luckiest_guy',
  'Yeseva One': 'yeseva_one', 'Sigmar One': 'sigmar_one', 'Abril Fatface': 'abril_fatface', 'Alfa Slab One': 'alfa_slab_one',
  'Black Ops One': 'black_ops_one', 'Lilita One': 'lilita_one', 'Passion One': 'passion_one', Caveat: 'caveat',
  'Kaushan Script': 'kaushan_script', Shrikhand: 'shrikhand', Righteous: 'righteous', Lobster: 'lobster', Bungee: 'bungee',
  Chewy: 'chewy', 'Permanent Marker': 'permanent_marker', Rye: 'rye', 'Rubik Mono One': 'rubik_mono_one',
};
function fontFaces() {
  let css = `@font-face{font-family:'Geist';src:url(assets/fonts/Geist-Variable.woff2) format('woff2');font-weight:100 900;font-display:block}`;
  for (const k in FONTS) if (FONTS[k] !== 'Geist') css += `@font-face{font-family:'${FONTS[k]}';src:url(assets/fonts/${FONTS[k]}.ttf);font-display:block}`;
  el('style', null, document.head, css);
}
const ff = name => `'${FONTS[name] || name}'`;

// ---------- composite: photo + words + the cut-out on top (text behind the subject) ----------
// o: {photo, w, h?, text, font, color, size (rel. to width), y (centre, rel. to height), ls, stroke, strokeColor,
//     persp, rot, look, behind=true, img (whole picture instead of bg), fit}
// every composite measures its text, so all of them are laid out again once the fonts have loaded
const COMPS = [];
onLoaded(() => COMPS.forEach(c => c.set()));
function composite(parent, o) {
  const w = o.w, h = o.h || Math.round(w / asp(o.photo));
  const root = el('div', 'comp', parent);
  Object.assign(root.style, { width: w + 'px', height: h + 'px' });
  const bg = el('img', 'cbg', root); bg.src = o.img || IMG.bg(o.photo);
  const tx = el('div', 'ctx', root);
  const tl = el('div', 'ctl', tx);
  const fg = el('img', 'cfg', root); fg.src = IMG.fg(o.photo);
  const c = { root, bg, fg, tx, tl, w, h, o: Object.assign({}, o) };
  c.set = (p = {}) => {
    const q = Object.assign(c.o, p);
    if (q.img) { if (bg.getAttribute('src') !== q.img) bg.src = q.img; vis(tx, false); vis(fg, !!q.fgOn); }
    else { if (bg.getAttribute('src') !== IMG.bg(q.photo)) { bg.src = IMG.bg(q.photo); fg.src = IMG.fg(q.photo); } vis(tx, !!q.text); vis(fg, q.behind !== false); }
    S(bg, 'filter', q.look && q.look !== 'Original' ? `url(#look-${q.look})` : 'none');
    S(fg, 'filter', q.look && q.look !== 'Original' ? `url(#look-${q.look})` : 'none');
    if (q.text != null && tl.textContent !== q.text) tl.textContent = q.text;
    S(tl, 'fontFamily', ff(q.font || 'Anton'));
    if (q.weight) S(tl, 'fontWeight', String(q.weight));
    let fs = q.size * w;
    const stroke = s => S(tl, 'webkitTextStroke', q.stroke ? `${(q.stroke * s).toFixed(2)}px ${q.strokeColor}` : '0px transparent');
    S(tl, 'fontSize', fs.toFixed(2) + 'px');
    S(tl, 'color', q.color || '#fff');
    S(tl, 'letterSpacing', ((q.ls || 0)).toFixed(3) + 'em');
    stroke(fs);
    S(tx, 'top', (q.y * h).toFixed(2) + 'px');
    // one line, shrunk just enough to stay inside the photo (the app's fit rule)
    let ow = tl.offsetWidth;
    const lim = (q.fit || 0.98) * w;
    if (ow > lim) { fs *= lim / ow; S(tl, 'fontSize', fs.toFixed(2) + 'px'); stroke(fs); ow = tl.offsetWidth; }
    const oh = tl.offsetHeight;
    let t = `translate(${(-ow / 2).toFixed(2)}px,${(-oh / 2).toFixed(2)}px)`;
    if (q.persp && q.persp !== 'FLAT') { t += ' ' + quadCss(ow, oh, PERSP[q.persp]).css; S(tl, 'transformOrigin', '0 0'); }
    else if (q.rot) t += ` rotate(${q.rot}deg)`;
    if (q.pop) t += ` scale(${q.pop})`;
    S(tl, 'transform', t);
    S(root, 'zIndex', '0');
  };
  c.set();
  COMPS.push(c);
  return c;
}

// ---------- phone ----------
// A real phone: titanium frame, black glass with a thin bezel, punch-hole camera, side keys, a glass sheen over the
// screen and a soft shadow under it (no hard edge). The screen keeps its 432 x 960 dp box, so every scene's layout
// and every screen-to-stage mapping (ph2st) stays as it was.
function buildPhone(parent) {
  const body = el('div', 'phone', parent);
  Object.assign(body.style, { width: PH.bw + 'px', height: PH.bh + 'px' });
  // side keys first, so the frame's edge covers their inner end
  const keys = [[208, 104], [340, 66]].map(([y, h]) => { const k = el('div', 'ph-btn', body); Object.assign(k.style, { left: PH.bw - 2.5 + 'px', top: y + 'px', height: h + 'px', zIndex: '-1' }); return k; });
  el('div', 'ph-glass', body);
  const scr = el('div', 'scr', body);
  Object.assign(scr.style, { left: PH.bez + 'px', top: PH.bez + 'px', width: PH.sw + 'px', height: PH.sh + 'px' });
  const cam = el('div', 'ph-cam', body);
  Object.assign(cam.style, { left: PH.bw / 2 - 8.5 + 'px', top: PH.bez + 13 + 'px' });
  const sheen = el('div', 'ph-sheen', body);
  Object.assign(sheen.style, { left: PH.bez + 'px', top: PH.bez + 'px', width: PH.sw + 'px', height: PH.sh + 'px' });
  return { body, scr, cam, sheen, keys };
}
// the glass sheen: a soft diagonal band that slides across the screen as the phone moves (u: 0..1 across)
function phoneSheen(ph, u, a = 1) {
  const x = lerp(-60, 160, u);
  ph.sheen.style.background = `linear-gradient(115deg, rgba(255,255,255,0) ${(x - 18).toFixed(1)}%, rgba(255,255,255,${(0.07 * a).toFixed(3)}) ${x.toFixed(1)}%, rgba(255,255,255,${(0.02 * a).toFixed(3)}) ${(x + 9).toFixed(1)}%, rgba(255,255,255,0) ${(x + 20).toFixed(1)}%)`;
}
function statusBar(parent, dark) {
  const s = el('div', 'sbar' + (dark ? ' dark' : ''), parent,
    `<span class="sbt">9:41</span><span class="sbi">${icon('signal_cellular_alt', 16)}${icon('wifi', 16)}${icon('battery_full', 16)}</span>`);
  return s;
}
function bx(parent, x, y, w, h, cls, html) {
  const e = el('div', 'abs ' + (cls || ''), parent, html);
  Object.assign(e.style, { left: x + 'px', top: y + 'px', width: w == null ? 'auto' : w + 'px', height: h == null ? 'auto' : h + 'px' });
  return e;
}
const pillHTML = (ic, label, sz = 18) => (ic ? icon(ic, sz) : '') + (label ? `<span>${label}</span>` : '');
function pill(parent, x, y, w, h, kind, ic, label, sz) { return bx(parent, x, y, w, h, 'pill ' + kind, pillHTML(ic, label, sz)); }
function topBar(parent, titleText) {
  const g = bx(parent, 0, 52, 432, 64, 'topbar');
  bx(g, 14, 18, 28, 28, 'ink', icon('arrow_back', 26));
  bx(g, 56, 14, 150, 36, 'tbt', titleText);
  bx(g, 180, 20, 24, 24, 'ink', icon('undo', 24));
  bx(g, 228, 20, 24, 24, 'dim', icon('redo', 24));
  if (titleText === 'Edit') bx(g, 276, 20, 24, 24, 'ink', icon('compare', 24));
  const ex = pill(g, 320, 12, 96, 42, 'black', null, 'Export');
  return { g, ex };
}
function slider(parent, x, y, w, label, ic, value, fmt) {
  const g = bx(parent, x, y, w, 52, 'sld');
  bx(g, 0, 0, 22, 22, 'ink', icon(ic, 20));
  bx(g, 30, 1, 200, 20, 'sll', label);
  const val = bx(g, w - 80, 1, 80, 20, 'slv', '');
  const tr = bx(g, 8, 36, w - 16, 3, 'trk');
  const fill = bx(g, 8, 36, 0, 3, 'trkf');
  const th = bx(g, 0, 29, 17, 17, 'thumb');
  const s = { g, set(v) { const px = 8 + (w - 16) * clamp(v); S(fill.style ? fill : fill, 'width', (px - 8).toFixed(1) + 'px'); S(th, 'left', (px - 8.5).toFixed(1) + 'px'); val.textContent = fmt ? fmt(v) : ''; } };
  s.set(value);
  return s;
}
function switchEl(parent, x, y) {
  const g = bx(parent, x, y, 52, 32, 'sw');
  const k = bx(g, 6, 6, 20, 20, 'swk');
  return { g, set(on) { const u = clamp(on); S(k, 'left', (6 + 20 * u).toFixed(1) + 'px'); S(g, 'background', u > 0.5 ? INK : 'transparent'); S(k, 'background', u > 0.5 ? '#fff' : INK); S(k, 'width', (20 + 4 * u).toFixed(1) + 'px'); S(k, 'height', (20 + 4 * u).toFixed(1) + 'px'); S(k, 'top', (6 - 2 * u).toFixed(1) + 'px'); } };
}
// chip row helper: returns elements with their dp boxes
function chipRow(parent, x, y, items, h = 36, gap = 8, kind = 'chip') {
  let cx = x; const out = [];
  for (const it of items) {
    const w = it.w || Math.round(28 + (it.ic ? 24 : 0) + it.label.length * 7.6);
    const e = bx(parent, cx, y, w, h, kind, pillHTML(it.ic, it.label, 18));
    out.push({ e, x: cx, y, w, h, label: it.label });
    cx += w + gap;
  }
  return out;
}

// ---------- band title DOM ----------
// Titles run on film time: the replaced bars' titles go, every time moves to the film (spring and exit lengths stay
// in story seconds). Chips come up soon after the words (0.3 s and 0.55 s in), so each stays up long enough to read.
function buildTitles(band) {
  for (let i = TITLES.length - 1; i >= 0; i--) if (cutOut(TITLES[i].t0)) TITLES.splice(i, 1);
  for (const T of TITLES) {
    T.chips.forEach((c, i) => { c.t = Math.min(c.t, T.t0 + 0.3 + 0.25 * i); });
    T.F0 = filmOf(T.t0); T.F1 = filmOf(T.t1);
  }
  for (const T of TITLES) {
    const g = el('div', 'ttl' + (T.small ? ' small' : ''), band);
    T.el = g; T.words = [];
    const tb = el('div', 'ttb', g);
    for (const line of T.lines) {
      const ln = el('div', 'tln', tb);
      line.forEach(([w, tw, acc], wi) => {
        if (wi) ln.appendChild(document.createTextNode(' '));
        const m = el('span', 'twm', ln);
        const i = el('span', 'twi' + (acc ? ' acc' : ''), m, w);
        T.words.push({ m, i, t: tw, F: filmOf(tw) });
      });
    }
    if (T.sub) { T.subEl = el('div', 'tsub', g, `<span class="twi">${T.sub[0]}</span>`); T.subT = T.sub[1]; T.subF = filmOf(T.sub[1]); }
    const cr = el('div', 'tchips', g);
    T.chipEls = T.chips.map(c => { const e = el('div', 'tchip', cr, `${icon(c.icon, PORT ? 30 : 30)}<span>${c.label}</span>`); return { e, t: c.t, F: filmOf(c.t) }; });
  }
}
function updateTitles(t, dark) {
  LY.band.classList.toggle('dark', !!dark);
  const F = filmOf(t);
  for (const T of TITLES) {
    const on = F >= T.F0 - 0.01 / K && F < T.F1 + 0.3 / K;
    vis(T.el, on);
    if (!on) continue;
    S(T.el, 'color', dark ? '#fff' : INK);
    // gentle drift so type is never frozen
    const life = clamp((F - T.F0) / Math.max(0.5 / K, T.F1 - T.F0));
    S(T.el, 'transform', `scale(${(1 + 0.025 * life).toFixed(5)})`);
    const ex = clamp(((F - T.F1) * K) / 0.2); // exit: rise up and out of the mask
    for (const w of T.words) {
      const e = clamp(spr((F - w.F) * K, wOf(0.42)), 0, 1.02);
      const y = (1 - e) * 108 - expoIn(ex, 4) * 108;
      S(w.i, 'transform', `translateY(${y.toFixed(2)}%)`);
    }
    if (T.subEl) { const e = clamp(spr((F - T.subF) * K, wOf(0.42)), 0, 1.02); S(T.subEl.firstChild, 'transform', `translateY(${((1 - e) * 110 - expoIn(ex, 4) * 110).toFixed(2)}%)`); }
    for (const c of T.chipEls) {
      const e = clamp(spr((F - c.F) * K, wOf(0.38)), 0, 1.02), x = expoIn(ex, 4);
      const reveal = clamp(e) * (1 - x);
      S(c.e, 'clipPath', unfoldClip(reveal, '999px'));
      S(c.e, 'transform', `translateX(${((1 - e) * -18).toFixed(2)}px)`);
      S(c.e.firstChild, 'transform', `scale(${(0.55 + 0.45 * clamp(e)).toFixed(3)})`);
    }
  }
}
