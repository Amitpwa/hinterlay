'use strict';
// Hinterlay showreel engine. Everything visible is a pure function of t, set inside window.seek(t).

const QS = new URLSearchParams(location.search);
const PORT = QS.get('o') === 'p';
const W = PORT ? 1080 : 1920, H = PORT ? 1920 : 1080;
const ACC = '#1F5BFF', INK = '#111111', PAPER = '#FFFFFF'; // accent: cobalt (round 3)
const BEAT = 0.5; // story seconds

// ---------- film time ----------
// The scenes are written in story time (120 BPM, 2 s bars). The film plays them slower: K story seconds per film
// second, so a bar lasts 3 s and every word stays up half as long again. Story 32-36 (the first cut of stickers,
// 3D photo and depth clock) is replaced by a longer chapter written at story 100-112, and story 50-54 (the round-2
// montage) by the showcase chapter at story 120-132.5 (scenes_s.js: turned text, a wall, blend, light and dark, not just people);
// the film shows story 0-32, 100-112, 36-50, 120-132.5, then 54-61. The film clock then runs under the speed
// ramps (below): window.seek takes output seconds.
const K = 2 / 3;
const SEGS = [{ s0: 0, s1: 32 }, { s0: 100, s1: 112 }, { s0: 36, s1: 50 }, { s0: 120, s1: 132.5 }, { s0: 54, s1: 61 }];
{ let f = 0; for (const s of SEGS) { s.f0 = f; f += (s.s1 - s.s0) / K; s.f1 = f; } }
const DUR = SEGS[SEGS.length - 1].f1; // film seconds
window.DUR_FILM = DUR;
function storyAt(T) {
  for (const s of SEGS) if (T < s.f1) return s.s0 + (T - s.f0) * K;
  const s = SEGS[SEGS.length - 1]; return s.s0 + (T - s.f0) * K;
}
// film time of a story moment; a moment between segments is read on the nearest one, so a probe a hair outside its
// segment lands on the film's own neighbour (the camera, line and cursor run on film time, so they stay continuous)
function filmOf(t) {
  let best = SEGS[0], bd = Infinity;
  for (const s of SEGS) { const d = t < s.s0 ? s.s0 - t : t > s.s1 ? t - s.s1 : 0; if (d < bd) { bd = d; best = s; } }
  return best.f0 + (t - best.s0) / K;
}
// ---------- speed ramps (round 3) ----------
// On top of the film clock runs the output clock (what the viewer sees). Around a few lines the copy wants to land,
// the film rushes in a little faster, then all but holds on the frame, then picks its pace up again. A ramp is
// written at the story moment it lands on (warpAt) and adds whole beats (0.75 s at 80 BPM), so the soundtrack's grid
// still meets the pictures after it. SPD is the output clock's speed at the frame being drawn (film seconds per
// output second): every speed the film measures (blur, subframes) is taken over SPD times the film interval, so
// blur follows what the viewer sees, not the film underneath.
let SPD = 1;
const WARPS = [];
const warpAt = (t, beats = 2) => WARPS.push({ t, beats });
const WP = { rush: 0.7, peak: 1.55, hold: 0.1, regain: 0.75, dt: 0.001 };
const WT = { keys: [], tab: null, dur: 0 };
const smoothK = u => { u = clamp(u); return u * u * (3 - 2 * u); };
// speed keys of one ramp, in output seconds from its start, for a hold of length h
const rampKeys = h => [[0, 1], [WP.rush * 0.45, WP.peak], [WP.rush, WP.hold], [WP.rush + h, WP.hold], [WP.rush + h + WP.regain, 1]];
function keysInt(keys, a, b) { // film seconds a stretch of keys plays, output a..b (numerically)
  let s = 0; const n = Math.max(8, Math.ceil((b - a) / 0.002));
  for (let i = 0; i < n; i++) { const x = a + ((i + 0.5) * (b - a)) / n; s += spdKeys(keys, x); }
  return (s * (b - a)) / n;
}
function spdKeys(keys, x) {
  if (x <= keys[0][0]) return keys[0][1];
  for (let i = 1; i < keys.length; i++) if (x < keys[i][0]) { const [a, va] = keys[i - 1], [b, vb] = keys[i]; return lerp(va, vb, smoothK((x - a) / (b - a))); }
  return keys[keys.length - 1][1];
}
// once every scene has registered its ramps: place them on the output clock and tabulate film time per output time
function warpFinalize() {
  WT.keys = []; let off = 0;
  for (const w of WARPS.slice().sort((a, b) => a.t - b.t)) {
    const add = w.beats * (BEAT / K);
    // hold length that adds exactly `add` (the rest of the ramp is fixed): solve by bisection
    let lo = 0, hi = 6;
    for (let i = 0; i < 40; i++) { const h = (lo + hi) / 2, ks = rampKeys(h), L = ks[ks.length - 1][0]; if (L - keysInt(ks, 0, L) < add) lo = h; else hi = h; }
    const ks = rampKeys((lo + hi) / 2), L = ks[ks.length - 1][0];
    const B = filmOf(w.t), O0 = B - keysInt(ks, 0, WP.rush) + off; // the hold starts as the film reaches B
    WT.keys.push({ O0, O1: O0 + L, ks, B });
    off += add;
  }
  WT.dur = DUR + off;
  const n = Math.ceil(WT.dur / WP.dt) + 2, tab = new Float64Array(n);
  let b = 0;
  for (let i = 1; i < n; i++) { const x = (i - 0.5) * WP.dt; b += spdAt(x) * WP.dt; tab[i] = b; }
  WT.tab = tab;
  window.DUR_FILM = WT.dur;
}
function spdAt(O) { for (const w of WT.keys) if (O >= w.O0 && O < w.O1) return spdKeys(w.ks, O - w.O0); return 1; }
// film time at output time O, and back
function baseOf(O) {
  if (!WT.tab) return O;
  const x = O / WP.dt, i = Math.max(0, Math.min(WT.tab.length - 2, Math.floor(x)));
  return WT.tab[i] + (WT.tab[i + 1] - WT.tab[i]) * (x - i);
}
function outOf(T) {
  if (!WT.tab) return T;
  let lo = 0, hi = WT.tab.length - 1;
  while (hi - lo > 1) { const m = (lo + hi) >> 1; if (WT.tab[m] <= T) lo = m; else hi = m; }
  const a = WT.tab[lo], b = WT.tab[hi];
  return (lo + (b > a ? (T - a) / (b - a) : 0)) * WP.dt;
}
// the story moment h output seconds from story moment t (SPD times as much film)
const sAt = (t, h) => storyAt(filmOf(t) + h * SPD);
// keys written for the replaced bars (story 32-36 and 50-54) are left out of the film
const cutOut = t => (t >= 31.99 && t < 36.0) || (t >= 49.99 && t < 54.0);
const inS = t => t >= 119 && t < 133; // the showcase chapter
const inR = t => t >= 99 && t < 113; // the stickers / 3D photo / depth clock chapter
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
// Every style a scene sets goes through S(). The motion pass (MO, below) notes where parts move and how clips
// sweep; while it probes the moments just before and after a frame, S only notes and sets nothing.
const MO_PROPS = { transform: 1, left: 1, top: 1, width: 1, height: 1, clipPath: 1, filter: 1 };
const MO_POS = ['transform', 'left', 'top', 'width', 'height'];
const S = (e, prop, v) => {
  if (MO_PROPS[prop] === 1) MO.note(e, prop, v);
  if (MO.probe) return;
  if (e.style[prop] !== v) e.style[prop] = v;
};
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
// The phone plays in a rounded window inset into the free region (so a crop reads as a frame, never as a cut edge);
// the camera frames screen parts inside that window. Same centre as the region.
const WIN_M = PORT ? 48 : 56, WIN_R = 44;
const VIEW = { x0: REGION.x0 + WIN_M, y0: REGION.y0 + WIN_M, x1: REGION.x1 - WIN_M, y1: REGION.y1 - WIN_M };
// constant push: +4 % per story bar, never resets, so each scene starts at the zoom the last one ended on. It runs on
// film time (continuous across the chapter joins); within a segment it is the old law exactly.
const PUSHF = T => Math.pow(1.04, (K * T) / 2);
const PUSH = t => PUSHF(filmOf(t));
let CAM = null; // Track over [cx, cy, ln z], on film time
const camKeys = [];
// frame a phone-screen rect (dp) so it fills `fill` of the window
function frameRect(u0, v0, u1, v1, fill = 0.86) {
  const a = ph2st(u0, v0), b = ph2st(u1, v1);
  const rw = VIEW.x1 - VIEW.x0, rh = VIEW.y1 - VIEW.y0;
  const z = Math.min(rw / (b[0] - a[0]), rh / (b[1] - a[1])) * fill;
  return { c: [(a[0] + b[0]) / 2, (a[1] + b[1]) / 2], z };
}
function camKey(t, fr, d = 0.6) { camKeys.push({ t, fr, d }); }
// keys move to film time (springs stretched by 1/K, so they keep their shape); one chain of springs runs through the
// whole film in film order, so every chapter starts where the one before it left the camera
function buildCam() {
  const keys = camKeys.filter(k => !cutOut(k.t)).map(k => {
    const T = filmOf(k.t), d = k.d / K;
    return { t: T, d, v: [k.fr.c[0], k.fr.c[1], Math.log(k.fr.z) - Math.log(PUSHF(T + d))] };
  });
  CAM = Track(keys);
}
function camF(T) { const v = CAM(T); return { c: [v[0], v[1]], z: Math.exp(v[2]) * PUSHF(T) }; }
const cam = t => camF(filmOf(t));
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
  return { id, g, f };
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

// ---------- motion pass: blur follows speed for every part, not just the camera ----------
// The film blends 3 subframes per frame. A part that moves faster than ~2 px per subframe would show as 3 copies,
// and a fast wipe as 3 steps. So each frame is also run at t - MO_H and t + MO_H with S() only noting values, and:
//  - a part that slides (transform, left, top) gets a Gaussian blur along its own motion, sigma = speed / 360
//    (the camera's rule), which joins the 3 copies into one smear;
//  - a clip edge that sweeps gets a soft ramp as wide as it travels in one subframe (a mask, the clip opened by the
//    same amount), which joins the 3 steps into one even ramp.
// Only smooth motion counts: if the frame's own value is not halfway between the probes, it was a jump, not a move.
const MO_H = 1 / 360, MO_SUB = 1 / 180, MO_SMAX = 40, MO_RMAX = 420;
const MO_MASK = ['maskImage', 'maskComposite', 'maskRepeat', 'maskPosition', 'maskSize', 'maskClip', 'maskOrigin'];
const MO = {
  probe: null, A: new Map(), B: new Map(), R: new Map(), skip: new Set(),
  filters: new Map(), blurred: new Set(), masked: new Set(), origins: new Map(), clips: new Map(),
  note(e, p, v) { const m = this.probe || this.R; let r = m.get(e); if (!r) m.set(e, (r = {})); r[p] = v; },
  frame(t, run) {
    this.A.clear(); this.probe = this.A; run(t - MO_H * SPD);
    this.B.clear(); this.probe = this.B; run(t + MO_H * SPD);
    this.probe = null; this.R.clear(); run(t);
    this.apply();
  },
  apply() {
    const blurNow = new Set(), maskNow = new Set();
    for (const [e, r] of this.R) {
      if (this.skip.has(e) || e.style.display === 'none') continue;
      const a = this.A.get(e), b = this.B.get(e);
      if (!a || !b) continue;
      if (this.moveOf(e, a, b, r)) blurNow.add(e);
      if (r.clipPath != null && this.sweepOf(e, a.clipPath, b.clipPath, r.clipPath)) { maskNow.add(e); this.clips.set(e, r.clipPath); }
    }
    for (const e of this.blurred) if (!blurNow.has(e)) e.style.filter = '';
    for (const e of this.masked) if (!maskNow.has(e)) {
      for (const p of MO_MASK) e.style[p] = '';
      // the scene sets its clip again on every frame it shows the part; if it did not this frame, put its last one back
      const r = this.R.get(e);
      if (!(r && r.clipPath != null) && this.clips.has(e)) e.style.clipPath = this.clips.get(e);
    }
    this.blurred = blurNow; this.masked = maskNow;
  },
  // centre of the part in its parent's pixels, and its own 2x2 linear map (to turn the motion into its own pixels)
  place(e, r) {
    let x = 0, y = 0, L = [1, 0, 0, 1];
    const tr = r.transform;
    if (tr && tr !== 'none') {
      if (tr.indexOf('%') >= 0) { const m = /^translateY\((-?[\d.]+)%\)$/.exec(tr); if (!m) return null; y += (parseFloat(m[1]) / 100) * (e.offsetHeight || 0); }
      else {
        let M; try { M = new DOMMatrixReadOnly(tr); } catch (err) { return null; }
        if (!M.is2D) return null; // a perspective warp: its 2D part says nothing about how it moves
        const o = this.originOf(e), w = e.offsetWidth || 0, h = e.offsetHeight || 0, cx = w / 2 - o[0], cy = h / 2 - o[1];
        x += M.a * cx + M.c * cy + M.e - cx; y += M.b * cx + M.d * cy + M.f - cy; L = [M.a, M.b, M.c, M.d];
      }
    }
    if (r.left != null) x += (parseFloat(r.left) || 0) + (r.width != null ? (parseFloat(r.width) || 0) / 2 : 0);
    if (r.top != null) y += (parseFloat(r.top) || 0) + (r.height != null ? (parseFloat(r.height) || 0) / 2 : 0);
    return { x, y, L };
  },
  originOf(e) {
    const k = e.style.transformOrigin, c = this.origins.get(e);
    if (c && c.k === k) return c.o;
    const s = getComputedStyle(e).transformOrigin.split(' ').map(parseFloat), o = [s[0] || 0, s[1] || 0];
    this.origins.set(e, { k, o }); return o;
  },
  moveOf(e, a, b, r) {
    if (r.transform == null && r.left == null && r.top == null) return false;
    if (MO_POS.every(p => a[p] === r[p] && b[p] === r[p])) return false;
    if (MO_POS.some(p => (a[p] == null) !== (r[p] == null) || (b[p] == null) !== (r[p] == null))) return false;
    // a part whose filter the scene sets itself (a look, the camera's own blur) is left alone
    if (r.filter != null || (e.style.filter && !this.blurred.has(e))) return false;
    const pa = this.place(e, a), pb = this.place(e, b), pr = this.place(e, r);
    if (!pa || !pb || !pr) return false;
    const dx = pb.x - pa.x, dy = pb.y - pa.y;
    if (Math.hypot(pr.x - (pa.x + pb.x) / 2, pr.y - (pa.y + pb.y) / 2) > 0.25 * Math.hypot(dx, dy) + 0.3) return false;
    // speed in the part's own pixels (its own transform scales the blur back up)
    const [la, lb, lc, ld] = pr.L, det = la * ld - lb * lc;
    if (Math.abs(det) < 1e-6) return false;
    const vx = dx / (2 * MO_H), vy = dy / (2 * MO_H), ux = (ld * vx - lc * vy) / det, uy = (-lb * vx + la * vy) / det;
    let w = e.offsetWidth, h = e.offsetHeight, ow = 0, oh = 0;
    if (w == null && e.getBBox) { const bb = e.getBBox(); w = bb.width; h = bb.height; }
    else { ow = Math.max(0, e.scrollWidth - w); oh = Math.max(0, e.scrollHeight - h); }
    if (!(w >= 1 && h >= 1)) return false; // no box to hang the blur's region on: it stays sharp
    // a part that grows or shrinks: its points spread from the centre; blur by the speed of a point halfway out
    const sc = q => Math.sqrt(Math.abs(q.L[0] * q.L[3] - q.L[1] * q.L[2]));
    const sz = ((Math.abs(sc(pb) - sc(pa)) / (2 * MO_H)) / sc(pr)) * 0.25 * Math.hypot(w, h) / 360;
    const sx = Math.min(MO_SMAX, Math.hypot(Math.abs(ux) / 360, sz)), sy = Math.min(MO_SMAX, Math.hypot(Math.abs(uy) / 360, sz));
    if (sx < 0.45 && sy < 0.45) return false;
    let f = this.filters.get(e);
    if (!f) { f = makeBlur(DEFS); this.filters.set(e, f); }
    // room for the blur around the part and for anything that hangs out of its box (the region is a fraction of the box)
    const mx = 3 * sx + 12 + 0.06 * w, my = 3 * sy + 12 + 0.06 * h;
    f.f.setAttribute('x', (-mx / w).toFixed(4)); f.f.setAttribute('width', ((w + 2 * mx + ow) / w).toFixed(4));
    f.f.setAttribute('y', (-my / h).toFixed(4)); f.f.setAttribute('height', ((h + 2 * my + oh) / h).toFixed(4));
    f.g.setAttribute('stdDeviation', `${sx.toFixed(2)} ${sy.toFixed(2)}`);
    const v = `url(#${f.id})`;
    if (e.style.filter !== v) e.style.filter = v;
    return true;
  },
  sweepOf(e, ca, cb, cr) {
    if (ca == null || cb == null || cr === 'none' || (ca === cr && cb === cr)) return false;
    const W = e.offsetWidth, H = e.offsetHeight;
    if (!W || !H) return false;
    if (e.style.maskImage && !this.masked.has(e)) return false; // the scene's own mask stays
    const A = moClip(ca, W, H), B = moClip(cb, W, H), R = moClip(cr, W, H);
    if (!A || !B || !R || A.kind !== R.kind || B.kind !== R.kind) return false;
    const ramp = i => {
      const d = B.v[i] - A.v[i];
      if (Math.abs(R.v[i] - (A.v[i] + B.v[i]) / 2) > 0.25 * Math.abs(d) + 0.3) return 0;
      return Math.min(MO_RMAX, (Math.abs(d) / (2 * MO_H)) * MO_SUB * 1.3);
    };
    const st = e.style;
    if (R.kind === 'inset') {
      const r = [0, 1, 2, 3].map(ramp);
      if (Math.max(...r) < 1.2) return false;
      const [T, Rt, Bt, Lf] = R.v, x0 = Lf, x1 = W - Rt, y0 = T, y1 = H - Bt;
      // the mask reaches past the box only as far as the clip itself did (an outline or a glyph hanging out); stops may lie
      // outside the mask image, a gradient does not care
      const P = Math.ceil(4 + Math.min(Math.max(0, -T, -Rt, -Bt, -Lf) + Math.max(...r) / 2, 0.35 * Math.max(W, H)));
      const g = (p, rp, q, rq, dir) => `linear-gradient(${dir}, #0000 ${(p - rp / 2 + P).toFixed(1)}px, #000 ${(p + rp / 2 + P).toFixed(1)}px, #000 ${(q - rq / 2 + P).toFixed(1)}px, #0000 ${(q + rq / 2 + P).toFixed(1)}px)`;
      st.maskImage = g(x0, r[3], x1, r[1], '90deg') + ', ' + g(y0, r[0], y1, r[2], '180deg');
      st.maskComposite = 'intersect';
      this.maskBox(st, W, H, P);
      st.clipPath = `inset(${(T - r[0] / 2).toFixed(1)}px ${(Rt - r[1] / 2).toFixed(1)}px ${(Bt - r[2] / 2).toFixed(1)}px ${(Lf - r[3] / 2).toFixed(1)}px${R.round ? ' round ' + R.round : ''})`;
      return true;
    }
    // circle(r at x y): the radius sweeps
    const rr = ramp(0);
    if (rr < 1.2) return false;
    const [rad, cx, cy] = R.v, P = Math.ceil(rr + 4);
    st.maskImage = `radial-gradient(circle at ${(cx + P).toFixed(1)}px ${(cy + P).toFixed(1)}px, #000 ${Math.max(0, rad - rr / 2).toFixed(1)}px, #0000 ${(rad + rr / 2).toFixed(1)}px)`;
    st.maskComposite = 'add';
    this.maskBox(st, W, H, P);
    st.clipPath = `circle(${(rad + rr / 2).toFixed(1)}px at ${cx.toFixed(1)}px ${cy.toFixed(1)}px)`;
    return true;
  },
  // the mask image reaches P px past the box on every side, so outlines drawn just outside it still show
  maskBox(st, W, H, P) {
    st.maskRepeat = 'no-repeat'; st.maskOrigin = 'border-box'; st.maskClip = 'no-clip';
    st.maskPosition = `-${P}px -${P}px`; st.maskSize = `${W + 2 * P}px ${H + 2 * P}px`;
  },
};
// Motion that no style shows (an svg path, clip or mask a scene changes by attribute) gets no blur from the motion
// pass. A scene reports how fast such edges move on screen in px/s, with the camera held still (the camera has its own
// blur), and the film takes enough subframes that they step at most 1.5 px (window.subframes).
const SUBS = [];
const subSpeed = f => SUBS.push(f);
// fastest of a set of screen points, between the moments just before and after t (film seconds apart, so speeds are
// film px/s)
function ptsSpeed(f, t) {
  const a = f(sAt(t, -MO_H)), b = f(sAt(t, MO_H)); let m = 0;
  for (let i = 0; i < a.length; i++) m = Math.max(m, Math.hypot(b[i][0] - a[i][0], b[i][1] - a[i][1]));
  return m / (2 * MO_H);
}
// a mask stroke that widens (width(t)): its inner edge sweeps at half the rate the width grows, and gets the motion
// pass's blur for that speed (sigma = speed / 360, in the mask's own units)
function maskSweep(e, mb, width, t) {
  if (MO.probe) return;
  const sig = Math.min(MO_SMAX, Math.abs(width(sAt(t, MO_H)) - width(sAt(t, -MO_H))) / (2 * MO_H) / 2 / 360);
  if (sig < 0.35) { e.removeAttribute('filter'); return; }
  mb.g.setAttribute('stdDeviation', sig.toFixed(2));
  e.setAttribute('filter', `url(#${mb.id})`);
}
// clip-path values as the scenes write them: inset(a [b [c [d]]] [round r]) in px, %, or calc(% + px); circle(r at x y)
function moLen(v, ref) {
  if (v.startsWith('calc(')) { const m = /^calc\((-?[\d.]+)% ([+-]) (-?[\d.]+)px\)$/.exec(v); return m ? (parseFloat(m[1]) / 100) * ref + (m[2] === '-' ? -1 : 1) * parseFloat(m[3]) : NaN; }
  if (v.endsWith('%')) return (parseFloat(v) / 100) * ref;
  return parseFloat(v);
}
function moSplit(s) { const o = []; let d = 0, c = ''; for (const ch of s) { if (ch === '(') d++; else if (ch === ')') d--; if (ch === ' ' && d === 0) { if (c) o.push(c); c = ''; } else c += ch; } if (c) o.push(c); return o; }
function moClip(s, W, H) {
  let m = /^inset\((.*)\)$/.exec(s);
  if (m) {
    let body = m[1], round = null;
    const ri = body.indexOf(' round ');
    if (ri >= 0) { round = body.slice(ri + 7); body = body.slice(0, ri); }
    const p = moSplit(body);
    if (!p.length || p.length > 4) return null;
    const [a, b = a, c = a, d = b] = p, v = [moLen(a, H), moLen(b, W), moLen(c, H), moLen(d, W)];
    return v.some(isNaN) ? null : { kind: 'inset', v, round };
  }
  m = /^circle\((\S+) at (\S+) (\S+)\)$/.exec(s);
  if (m) { const v = [moLen(m[1], Math.hypot(W, H) / Math.SQRT2), moLen(m[2], W), moLen(m[3], H)]; return v.some(isNaN) ? null : { kind: 'circle', v }; }
  return null;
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
// clip for a pill that unfolds from its left edge. The -2px margins keep the outline's anti-aliasing; folded (u = 0)
// the right inset grows by the same 2px so nothing at all shows (a plain 100% inset leaves a 2px strip of border).
const unfoldClip = (u, round) => { const k = 1 - clamp(u); return `inset(-2px calc(${(k * 100).toFixed(2)}% + ${(k * 2).toFixed(2)}px) -2px -2px round ${round})`; };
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
// once every scene has registered: keys of the replaced bars go, the rest move to film time, in film order (a key's
// morph starts from the key before it in the film, so the line runs on across the chapter joins)
function edgeFinalize() {
  for (let i = EDGE.length - 1; i >= 0; i--) if (cutOut(EDGE[i].t)) EDGE.splice(i, 1);
  for (const k of EDGE) k.T = filmOf(k.t);
  EDGE.sort((a, b) => a.T - b.T);
}
function edgeIdx(T) { let i = -1; for (let k = 0; k < EDGE.length; k++) if (T >= EDGE[k].T) i = k; return i; }
function edgeAt(t, C) {
  const r = edgeAt0(t, C);
  if (!r) return r;
  const k = EDGE[edgeIdx(filmOf(t))];
  if (k.clip) r.clip = k.clip(t, C);
  if (k.blurMax != null) r.blurMax = k.blurMax;
  return r;
}
function edgeAt0(t, C) {
  const T = filmOf(t), i = edgeIdx(T);
  if (i < 0) return null;
  const k = EDGE[i], tau = (T - k.T) * K, u = clamp(tau / k.d); // tau: story seconds since the key
  const w = k.w || 6.5;
  if (k.mode === 'hide') return null;
  const B = k.shape(t, C);
  if (k.mode === 'draw') { const e = k.ease === 'spring' ? clamp(spr(tau, wOf(k.d))) : expoOut(u, 6); const from = k.from || 0; return { pts: sub(B.pts, from, from + (1 - from) * e, B.closed), closed: false, w }; }
  if (k.mode === 'erase') { const e = expoIn(u, 5); return e >= 1 ? null : { pts: sub(B.pts, e, 1, B.closed), closed: false, w }; }
  if (k.mode === 'erasefwd') { const e = expoInOut(u, 5); return e >= 1 ? null : { pts: sub(B.pts, 0, 1 - e, B.closed), closed: false, w }; }
  const prev = EDGE[i - 1];
  if (!prev || u >= 1) return { pts: B.pts, closed: B.closed, w };
  const A = prev.shape(t, C);
  const wa = prev.w || 6.5;
  if (k.mode === 'morph') {
    const e = k.ease === 'expo' ? expoInOut(u, 6) : clamp(spr(tau, wOf(k.d)));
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
  Object.assign(root.style, { position: 'absolute', left: '0px', top: '0px', whiteSpace: 'nowrap', fontSize: o.size + 'px', fontWeight: o.weight || 650, letterSpacing: (o.ls == null ? -0.045 : o.ls) + 'em', lineHeight: '1', color: o.color || INK });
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
