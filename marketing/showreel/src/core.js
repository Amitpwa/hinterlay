'use strict';
// Hinterlay showreel engine. Everything visible is a pure function of t, set inside window.seek(t).

const QS = new URLSearchParams(location.search);
const PORT = QS.get('o') === 'p';
const W = PORT ? 1080 : 1920, H = PORT ? 1920 : 1080;
const ACC = '#FF4D1C', INK = '#111111', PAPER = '#FFFFFF';
const DUR = 60, BEAT = 0.5;
const SVGNS = 'http://www.w3.org/2000/svg';
const DBG = QS.has('dbg');

// ---------- maths ----------
const clamp = (x, a = 0, b = 1) => (x < a ? a : x > b ? b : x);
const lerp = (a, b, u) => a + (b - a) * u;
const inv = (a, b, x) => clamp((x - a) / (b - a));
const P2 = (p, q, u) => [lerp(p[0], q[0], u), lerp(p[1], q[1], u)];
function expoIn(u, k = 7) { u = clamp(u); return (Math.pow(2, k * u) - 1) / (Math.pow(2, k) - 1); }
function expoOut(u, k = 7) { return 1 - expoIn(1 - u, k); }
function expoInOut(u, k = 7) { u = clamp(u); return u < 0.5 ? expoIn(2 * u, k) / 2 : 1 - expoIn(2 - 2 * u, k) / 2; }
const ZETA = 0.8; // about 1.5 % overshoot, never more
const wOf = d => 4.6 / (ZETA * d); // spring that settles (to ~1 %) in d seconds
function spr(tau, w = 16) {
  if (tau <= 0) return 0;
  const wd = w * Math.sqrt(1 - ZETA * ZETA);
  return 1 - Math.exp(-ZETA * w * tau) * (Math.cos(wd * tau) + (ZETA * w / wd) * Math.sin(wd * tau));
}
// spring that starts at t0 and settles in d seconds, 0 -> 1
const sp = (t, t0, d = 0.35) => spr(t - t0, wOf(d));
// spring with start position + velocity, toward target T
function springPV(tau, x0, v0, T, w) {
  if (tau <= 0) return [x0, v0];
  const z = ZETA, wd = w * Math.sqrt(1 - z * z), A = x0 - T, B = (v0 + z * w * A) / wd;
  const e = Math.exp(-z * w * tau), c = Math.cos(wd * tau), s = Math.sin(wd * tau);
  return [T + e * (A * c + B * s), e * (-z * w * (A * c + B * s) + (-A * wd * s + B * wd * c))];
}
// A chain of springs: each key springs from wherever the previous ones left the value (position AND velocity).
function Track(keys) {
  keys = keys.slice().sort((a, b) => a.t - b.t);
  const n = keys[0].v.length;
  keys[0].x0 = keys[0].v.slice(); keys[0].v0 = new Array(n).fill(0);
  for (let i = 1; i < keys.length; i++) {
    const k = keys[i - 1], tau = keys[i].t - k.t, w = wOf(k.d || 0.5);
    keys[i].x0 = []; keys[i].v0 = [];
    for (let j = 0; j < n; j++) {
      const [x, v] = springPV(tau, k.x0[j], k.v0[j], k.v[j], w);
      keys[i].x0.push(x); keys[i].v0.push(v);
    }
  }
  const f = t => {
    let i = keys.length - 1;
    while (i > 0 && keys[i].t > t) i--;
    const k = keys[i];
    if (t <= k.t) return k.x0.slice();
    const w = wOf(k.d || 0.5);
    return k.v.map((T, j) => springPV(t - k.t, k.x0[j], k.v0[j], T, w)[0]);
  };
  f.keys = keys;
  return f;
}
// stepped value from [[t, v], ...]
function step(list, t, dflt) { let v = dflt; for (const [k, x] of list) if (t >= k) v = x; return v; }
// index of the last key time <= t
function lastIdx(times, t) { let i = -1; for (let k = 0; k < times.length; k++) if (t >= times[k]) i = k; return i; }

// seeded noise (for sound and film grain)
function mulberry(seed) { return () => { seed |= 0; seed = (seed + 0x6D2B79F5) | 0; let r = Math.imul(seed ^ (seed >>> 15), 1 | seed); r = (r + Math.imul(r ^ (r >>> 7), 61 | r)) ^ r; return ((r ^ (r >>> 14)) >>> 0) / 4294967296; }; }

// ---------- DOM ----------
function el(tag, cls, parent, html) {
  const e = document.createElement(tag);
  if (cls) e.className = cls;
  if (html != null) e.innerHTML = html;
  if (parent) parent.appendChild(e);
  return e;
}
function sv(tag, attrs, parent) {
  const e = document.createElementNS(SVGNS, tag);
  if (attrs) for (const k in attrs) e.setAttribute(k, attrs[k]);
  if (parent) parent.appendChild(e);
  return e;
}
function icon(name, size = 24, color = 'currentColor') {
  const body = (window.ICONS && ICONS[name]) || '';
  return `<svg class="ic" viewBox="0 0 24 24" width="${size}" height="${size}" fill="${color}">${body}</svg>`;
}
const S = (e, prop, v) => { if (e.style[prop] !== v) e.style[prop] = v; };
const vis = (e, on) => S(e, 'display', on ? '' : 'none');
const op = (e, a) => S(e, 'opacity', String(Math.round(clamp(a) * 1000) / 1000));
function tf(e, x = 0, y = 0, s = 1, r = 0) {
  S(e, 'transform', `translate(${x.toFixed(2)}px,${y.toFixed(2)}px)` + (r ? ` rotate(${r.toFixed(3)}deg)` : '') + (s !== 1 ? ` scale(${s.toFixed(5)})` : ''));
}
const fx = n => n.toFixed(2);

// ---------- camera ----------
// stage space = screen space at zoom 1. The phone sits in the stage; the camera maps stage -> screen.
const ANCHOR = PORT ? [540, 1230] : [1400, 540];
const REGION = PORT ? { x0: 0, y0: 540, x1: 1080, y1: 1920 } : { x0: 880, y0: 0, x1: 1920, y1: 1080 };
const PH = { cx: ANCHOR[0], cy: ANCHOR[1], s: PORT ? 1.3 : 1.0, bw: 456, bh: 984, bez: 12, sw: 432, sh: 960 };
// constant push: +4 % per bar, never resets, so each scene starts at the zoom the last one ended on
const PUSH = t => Math.pow(1.04, t / 2);
let CAM = null; // Track over [cx, cy, ln z]
const camKeys = [];
// frame a phone-screen rect (dp) so it fills `fill` of the free region
function frameRect(u0, v0, u1, v1, fill = 0.86) {
  const a = ph2st(u0, v0), b = ph2st(u1, v1);
  const rw = REGION.x1 - REGION.x0, rh = REGION.y1 - REGION.y0;
  const z = Math.min(rw / (b[0] - a[0]), rh / (b[1] - a[1])) * fill;
  return { c: [(a[0] + b[0]) / 2, (a[1] + b[1]) / 2], z };
}
function camKey(t, fr, d = 0.6) { camKeys.push({ t, fr, d }); }
function buildCam() {
  const keys = camKeys.map(k => ({ t: k.t, d: k.d, v: [k.fr.c[0], k.fr.c[1], Math.log(k.fr.z) - Math.log(PUSH(k.t + k.d))] }));
  CAM = Track(keys);
}
function cam(t) { const v = CAM(t); return { c: [v[0], v[1]], z: Math.exp(v[2]) * PUSH(t) }; }
const st2scr = (p, C) => [(p[0] - C.c[0]) * C.z + ANCHOR[0], (p[1] - C.c[1]) * C.z + ANCHOR[1]];
function ph2st(u, v) { return [PH.cx + (u + PH.bez - PH.bw / 2) * PH.s, PH.cy + (v + PH.bez - PH.bh / 2) * PH.s]; }
const ph2scr = (u, v, C) => st2scr(ph2st(u, v), C);

// ---------- motion blur (directional, follows speed) ----------
let MBN = 0;
function makeBlur(defs, userSpace = false) {
  const id = 'mb' + (MBN++);
  // SVG lines need a fixed user-space region: a perfectly straight line has a zero-width box, and a box-relative region would hide it
  const reg = userSpace ? { filterUnits: 'userSpaceOnUse', x: -4000, y: -4000, width: 12000, height: 12000 } : { x: '-20%', y: '-20%', width: '140%', height: '140%' };
  const f = sv('filter', Object.assign({ id, 'color-interpolation-filters': 'sRGB' }, reg), defs);
  const g = sv('feGaussianBlur', { stdDeviation: '0 0', in: 'SourceGraphic' }, f);
  return { id, g };
}
// wrapper rotated to the motion direction, child counter-rotated, blur along the wrapper's x axis
function applyBlur(mb, wrap, inner, vx, vy, cx, cy, k = 1 / 360) {
  const sp = Math.hypot(vx, vy), sig = Math.min(26, sp * k);
  if (sig < 0.35) { S(wrap, 'filter', 'none'); S(wrap, 'transform', 'none'); S(inner, 'transform', 'none'); return; }
  const a = Math.atan2(vy, vx) * 180 / Math.PI;
  mb.g.setAttribute('stdDeviation', `${sig.toFixed(2)} 0`);
  S(wrap, 'transformOrigin', `${cx}px ${cy}px`); S(inner, 'transformOrigin', `${cx}px ${cy}px`);
  S(wrap, 'transform', `rotate(${a.toFixed(2)}deg)`); S(inner, 'transform', `rotate(${(-a).toFixed(2)}deg)`);
  S(wrap, 'filter', `url(#${mb.id})`);
}

// ---------- polylines for the Edge ----------
function plen(pts, closed) { let L = 0; for (let i = 1; i < pts.length; i++) L += Math.hypot(pts[i][0] - pts[i - 1][0], pts[i][1] - pts[i - 1][1]); if (closed) L += Math.hypot(pts[0][0] - pts[pts.length - 1][0], pts[0][1] - pts[pts.length - 1][1]); return L; }
function resample(pts, n, closed) {
  const P = closed ? pts.concat([pts[0]]) : pts;
  const cum = [0];
  for (let i = 1; i < P.length; i++) cum.push(cum[i - 1] + Math.hypot(P[i][0] - P[i - 1][0], P[i][1] - P[i - 1][1]));
  const tot = cum[cum.length - 1] || 1, out = [];
  let j = 1;
  for (let k = 0; k < n; k++) {
    const s = closed ? (tot * k) / n : (tot * k) / (n - 1);
    while (j < cum.length - 1 && cum[j] < s) j++;
    const a = cum[j - 1], b = cum[j], u = b > a ? (s - a) / (b - a) : 0;
    out.push(P2(P[j - 1], P[j], clamp(u)));
  }
  return out;
}
// part of a polyline between arc-length fractions a..b
function sub(pts, a, b, closed) {
  if (b <= a) return [];
  const P = closed ? pts.concat([pts[0]]) : pts;
  const cum = [0];
  for (let i = 1; i < P.length; i++) cum.push(cum[i - 1] + Math.hypot(P[i][0] - P[i - 1][0], P[i][1] - P[i - 1][1]));
  const tot = cum[cum.length - 1], sa = a * tot, sb = b * tot, out = [];
  const at = s => { let j = 1; while (j < cum.length - 1 && cum[j] < s) j++; const u = cum[j] > cum[j - 1] ? (s - cum[j - 1]) / (cum[j] - cum[j - 1]) : 0; return P2(P[j - 1], P[j], clamp(u)); };
  out.push(at(sa));
  for (let i = 0; i < P.length; i++) if (cum[i] > sa && cum[i] < sb) out.push(P[i]);
  out.push(at(sb));
  return out;
}
const NM = 260; // points per shape for morphs
function alignTo(B, ref) { // rotate a closed loop so it starts nearest ref
  let bi = 0, bd = 1e18;
  for (let i = 0; i < B.length; i++) { const d = (B[i][0] - ref[0]) ** 2 + (B[i][1] - ref[1]) ** 2; if (d < bd) { bd = d; bi = i; } }
  return B.slice(bi).concat(B.slice(0, bi));
}
function morph(A, B, u) { // A, B: {pts, closed}
  const a = resample(A.pts, NM, A.closed);
  let b = resample(B.pts, NM, B.closed);
  if (B.closed) {
    b = alignTo(b, a[0]);
    // keep the winding that travels least
    const r = [b[0]].concat(b.slice(1).reverse());
    const d1 = a.reduce((s, p, i) => s + Math.hypot(p[0] - b[i][0], p[1] - b[i][1]), 0);
    const d2 = a.reduce((s, p, i) => s + Math.hypot(p[0] - r[i][0], p[1] - r[i][1]), 0);
    if (d2 < d1) b = r;
    b = b.concat([b[0]]); a.push(A.closed ? a[0] : a[a.length - 1]);
  }
  return { pts: a.map((p, i) => P2(p, b[i], u)), closed: false, done: u >= 1 && B.closed };
}
// shapes
const segPts = (p, q) => [p, q];
function rectPts(x, y, w, h, r = 0) {
  if (r <= 0) return [[x, y], [x + w, y], [x + w, y + h], [x, y + h]];
  const out = [], seg = 8;
  const corner = (cx, cy, a0) => { for (let i = 0; i <= seg; i++) { const a = a0 + (Math.PI / 2) * (i / seg); out.push([cx + r * Math.cos(a), cy + r * Math.sin(a)]); } };
  corner(x + w - r, y + r, -Math.PI / 2); corner(x + w - r, y + h - r, 0); corner(x + r, y + h - r, Math.PI / 2); corner(x + r, y + r, Math.PI);
  // start at the top-left end of the top edge
  return out.slice(out.length - 1).concat(out.slice(0, out.length - 1));
}
function circlePts(cx, cy, r, n = 64, a0 = -Math.PI / 2) { const o = []; for (let i = 0; i < n; i++) { const a = a0 + (2 * Math.PI * i) / n; o.push([cx + r * Math.cos(a), cy + r * Math.sin(a)]); } return o; }
function bezPts(p0, p1, p2, p3, n = 48) { const o = []; for (let i = 0; i <= n; i++) { const u = i / n, v = 1 - u; o.push([v * v * v * p0[0] + 3 * v * v * u * p1[0] + 3 * v * u * u * p2[0] + u * u * u * p3[0], v * v * v * p0[1] + 3 * v * v * u * p1[1] + 3 * v * u * u * p2[1] + u * u * u * p3[1]]); } return o; }
const mapPts = (pts, f) => pts.map(p => f(p[0], p[1]));
function pathD(pts, closed) {
  if (!pts.length) return '';
  let d = 'M' + fx(pts[0][0]) + ',' + fx(pts[0][1]);
  for (let i = 1; i < pts.length; i++) d += 'L' + fx(pts[i][0]) + ',' + fx(pts[i][1]);
  return closed ? d + 'Z' : d;
}

// ---------- the Edge ----------
// keys: {t, d, mode: 'draw'|'morph'|'travel'|'erase'|'hold', shape: (t, C) => {pts, closed}, w}
const EDGE = [];
function edgeKey(t, mode, shape, d = 0.25, extra = {}) { EDGE.push(Object.assign({ t, mode, shape, d }, extra)); }
function edgeAt(t, C) {
  const r = edgeAt0(t, C);
  if (!r) return r;
  let i = -1;
  for (let k = 0; k < EDGE.length; k++) if (t >= EDGE[k].t) i = k;
  const k = EDGE[i];
  if (k.clip) r.clip = k.clip(t, C);
  if (k.blurMax != null) r.blurMax = k.blurMax;
  return r;
}
function edgeAt0(t, C) {
  let i = -1;
  for (let k = 0; k < EDGE.length; k++) if (t >= EDGE[k].t) i = k;
  if (i < 0) return null;
  const k = EDGE[i], u = clamp((t - k.t) / k.d);
  const w = k.w || 6.5;
  if (k.mode === 'hide') return null;
  const B = k.shape(t, C);
  if (k.mode === 'draw') { const e = k.ease === 'spring' ? clamp(spr(t - k.t, wOf(k.d))) : expoOut(u, 6); const from = k.from || 0; return { pts: sub(B.pts, from, from + (1 - from) * e, B.closed), closed: false, w }; }
  if (k.mode === 'erase') { const e = expoIn(u, 5); return e >= 1 ? null : { pts: sub(B.pts, e, 1, B.closed), closed: false, w }; }
  if (k.mode === 'erasefwd') { const e = expoInOut(u, 5); return e >= 1 ? null : { pts: sub(B.pts, 0, 1 - e, B.closed), closed: false, w }; }
  const prev = EDGE[i - 1];
  if (!prev || u >= 1) return { pts: B.pts, closed: B.closed, w };
  const A = prev.shape(t, C);
  const wa = prev.w || 6.5;
  if (k.mode === 'morph') {
    const e = k.ease === 'expo' ? expoInOut(u, 6) : clamp(spr(t - k.t, wOf(k.d)));
    const m = morph(A, B, e);
    return { pts: m.pts, closed: m.done, w: lerp(wa, w, e) };
  }
  if (k.mode === 'travel') { // the line runs from shape A into shape B like a snake
    const a = A.closed ? resample(A.pts, NM, true).concat([A.pts[0]]) : A.pts;
    const b = B.closed ? resample(B.pts, NM, true).concat([B.pts[0]]) : B.pts;
    const all = a.concat(b), La = plen(a, false), Lb = plen(b, false), Lc = Math.hypot(b[0][0] - a[a.length - 1][0], b[0][1] - a[a.length - 1][1]);
    const tot = La + Lb + Lc, fa = La / tot, fb = (La + Lc) / tot;
    const head = lerp(fa, 1, expoOut(u, 5)), tail = lerp(0, fb, expoInOut(u, 5));
    return { pts: sub(all, tail, head, false), closed: false, w: lerp(wa, w, u) };
  }
  return { pts: B.pts, closed: B.closed, w };
}

// ---------- cursor (touch) ----------
// keys {t, p:[u,v] dp on the phone screen, d}; presses [t0, t1]
const CUR = { keys: [], press: [], on: [], over: [] };
// during a drag the finger follows the same function as the thing it drags (knob, list scroll)
function curPath(t0, t1, fn) { CUR.over.push([t0, t1, fn]); }
function curTo(t, u, v, d = 0.22) { CUR.keys.push({ t, v: [u, v], d }); }
function tap(t, u, v, lead = 0.2) { curTo(t - lead, u, v, lead * 0.9); CUR.press.push([t, t + 0.1]); }
function curOn(t0, t1) { CUR.on.push([t0, t1]); }

// ---------- band titles ----------
const TITLES = []; // {t0, t1, lines: [[word, time, accent?], ...], chips:[{t, icon, label}], small?}
function title(t0, t1, lines, chips = [], opts = {}) { TITLES.push(Object.assign({ t0, t1, lines, chips }, opts)); }

// ---------- scene registry ----------
const UPD = []; // functions (t) => void, called in order
const LATE = []; // run after every scene (edge, cursor, titles)
const BUILD = [], AFTERLOAD = [];
const onSeek = f => UPD.push(f);
const onLate = f => LATE.push(f);
const onBuild = f => BUILD.push(f);
const onLoaded = f => AFTERLOAD.push(f);

// big words that rise out of a baseline mask (macro type)
function bigLine(parent, words, o = {}) {
  const root = el('div', 'mline', parent);
  Object.assign(root.style, { position: 'absolute', left: '0px', top: '0px', whiteSpace: 'nowrap', fontSize: o.size + 'px', fontWeight: o.weight || 650, letterSpacing: (o.ls == null ? -0.045 : o.ls) + 'em', lineHeight: '1', color: o.color || '#fff' });
  const ws = [];
  words.forEach(([w, t, acc], i) => {
    const m = el('span', 'twm', root);
    const inner = el('span', 'twi' + (acc ? ' acc' : ''), m, w);
    if (i < words.length - 1) el('span', '', root, ' ');
    ws.push({ m, i: inner, t, acc });
  });
  const L = { root, ws, o, w: 0, h: 0, x: 0, y: 0 };
  L.place = (cx, cy, align = 'c') => { // centre (or left) of the line at (cx, cy)
    L.w = root.offsetWidth; L.h = root.offsetHeight;
    L.x = align === 'l' ? cx : cx - L.w / 2; L.y = cy - L.h / 2;
    root.style.left = L.x + 'px'; root.style.top = L.y + 'px';
  };
  // each word: in at its time (spring), out at tOut (expo in), dir +1 = drops, -1 = rises away
  L.run = (t, tOut = 1e9, dir = 1, dOut = 0.2) => {
    let any = false;
    for (const w of ws) {
      const e = clamp(spr(t - w.t, wOf(o.dIn || 0.42)), 0, 1.02);
      const x = expoIn(clamp((t - (w.tOut != null ? w.tOut : tOut)) / dOut), 4);
      const y = (1 - e) * 108 + dir * x * 110;
      S(w.i, 'transform', `translateY(${y.toFixed(2)}%)`);
      if (t >= w.t - 0.01 && x < 1) any = true;
    }
    vis(root, any);
  };
  return L;
}
