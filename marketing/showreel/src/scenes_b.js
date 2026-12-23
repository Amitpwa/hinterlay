'use strict';
// Bars 9-15 (16-30 s): the video editor. Timeline, keyframes, transitions, 23 effects, voice, music, speech, subtitles.
// The preview is a canvas redrawn from t on every seek (photo clips with motion, text behind the subject,
// the app's own transition and effect maths).

const VE = {
  pv: { x: 76, y: 116, w: 280, h: 350 },        // 4:5 preview (dp)
  trY: 472,                                      // transport row
  tl: { x0: 44, y0: 514, y1: 732 },              // timeline window
  lane: { music: [536, 26], text: [566, 26], stick: [596, 26], video: [626, 44], voice: [674, 26], fx: [704, 26] },
  pnY: 738, pnH: 120,                            // tool panel
  tbY: 860,                                      // toolbar
  phX: 216, PPS: 56,                             // playhead x, dp per project second
  CW: 896, CH: 1120,                             // preview canvas pixels
};
const vsx = pt => VE.phX + pt * VE.PPS;
const pvX = u => VE.pv.x + u * VE.pv.w, pvY = v => VE.pv.y + v * VE.pv.h;
const VCLIPS = [
  { n: 'soft', t0: 0, d: 3, motion: 'in' },
  { n: 'u3', t0: 3, d: 3, motion: 'panL' },
  { n: 'ride', t0: 6, d: 3, motion: 'out' },
  { n: 'u4', t0: 9, d: 3, motion: 'in' },
];
const VLEN = 12;
const VKEYS = [[1.65, [0.35, 0.2]], [2.15, [0.5, 0.11]], [2.65, [0.65, 0.2]]];
const VTS = 0.125; // text size, share of the frame width
const KEY_T = [18.25, 18.5, 18.75];
const EASE_T = 19.5;
const VTEXT_T = 16.75;
const CAPS = [[3.2, 5.8, 'Living the soft life'], [6.2, 8.8, 'one frame at a time']];
const CAP_T = 29.0;
const VTAKE = [0, 2.0], VTTS = [2.3, 4.3], VFXBAR = [0.5, 2.5];
const easeIO = u => (u < 0.5 ? 4 * u * u * u : 1 - Math.pow(-2 * u + 2, 3) / 2);
const smooth = p => p * p * (3 - 2 * p);
function hash1(k) { let x = Math.imul(k ^ 0x9e3779b9, 0x85ebca6b); x ^= x >>> 13; x = Math.imul(x, 0xc2b2ae35); x ^= x >>> 16; return (x >>> 0) / 4294967296; }

// ---------- playhead (project seconds) over film time ----------
// 'set' springs to a value, 'play' runs from wherever it is to b in d seconds
const PTL = [
  [0, 'set', 0.4, 0.1],
  [17.0, 'play', 1.15, 0.75],
  [18.25, 'set', 1.65, 0.2], [18.5, 'set', 2.15, 0.2], [18.75, 'set', 2.65, 0.2],
  [19.0, 'set', 1.65, 0.06], [19.06, 'play', 2.65, 0.42],
  [19.5, 'set', 1.65, 0.05], [19.54, 'play', 2.65, 0.42],
  [20.0, 'set', 2.98, 0.05], [20.05, 'play', 3.5, 0.42],
  [20.5, 'set', 2.98, 0.04], [20.53, 'play', 3.5, 0.42],
  [21.0, 'set', 2.98, 0.04], [21.03, 'play', 3.5, 0.42],
  [21.5, 'set', 2.98, 0.04], [21.53, 'play', 3.5, 0.42],
  [22.0, 'set', 1.5, 0.3],
  [26.0, 'set', 0.0, 0.25], [26.3, 'play', 2.0, 0.7],
  [29.0, 'set', 4.0, 0.22], [29.25, 'play', 7.2, 0.7],
];
// snap: a near-instant jump (a set of 0.06 s or less) lands at once, on the edge between two film frames. The preview
// picture and the lines drawn on it use this, so replaying a transition never shows the pictures in between.
function ptAt(t, snap) {
  let v = PTL[0][2];
  for (let i = 0; i < PTL.length; i++) {
    const [t0, kind, b, d] = PTL[i], jump = snap && kind === 'set' && d <= 0.06;
    if (t < (jump ? t0 - 1 / 120 : t0)) break;
    if (jump) { v = b; continue; }
    const tau = (i + 1 < PTL.length ? Math.min(t, PTL[i + 1][0]) : t) - t0;
    v = kind === 'set' ? lerp(v, b, clamp(spr(tau, wOf(d)), 0, 1.02)) : lerp(v, b, clamp(tau / d));
  }
  return v;
}
const vPlaying = t => PTL.some(([t0, k, , d]) => k === 'play' && t >= t0 && t < t0 + d);
const vRecording = t => t >= 26.3 && t < 27.0;
const vShift = t => -ptAt(t) * VE.PPS;
const VSX = (pt, t) => vsx(pt) + vShift(t);

// ---------- what the preview shows ----------
const vClipAt = pt => { for (let i = VCLIPS.length - 1; i >= 0; i--) if (pt >= VCLIPS[i].t0) return i; return 0; };
function vXf(i, lt, W) {
  const m = VCLIPS[i].motion, u = clamp(lt / VCLIPS[i].d);
  if (m === 'in') return { s: 1 + 0.1 * u, dx: 0 };
  if (m === 'out') return { s: 1.1 - 0.1 * u, dx: 0 };
  if (m === 'panL') return { s: 1.12, dx: (0.045 - 0.09 * u) * W };
  return { s: 1, dx: 0 };
}
function catmull(p0, p1, p2, p3, u) {
  const u2 = u * u, u3 = u2 * u;
  const f = (a, b, c, d) => 0.5 * (2 * b + (-a + c) * u + (2 * a - 5 * b + 4 * c - d) * u2 + (-a + 3 * b - 3 * c + d) * u3);
  return [f(p0[0], p1[0], p2[0], p3[0]), f(p0[1], p1[1], p2[1], p3[1])];
}
function vTextPos(t, pt) {
  const n = KEY_T.filter(k => t >= k).length;
  const home = [0.5, 0.16];
  if (!n) return home;
  const ks = VKEYS.slice(0, n);
  let p;
  if (n === 1 || pt <= ks[0][0]) p = ks[0][1];
  else if (pt >= ks[n - 1][0]) p = ks[n - 1][1];
  else {
    let i = 0; while (pt > ks[i + 1][0]) i++;
    let u = (pt - ks[i][0]) / (ks[i + 1][0] - ks[i][0]);
    if (t >= EASE_T) u = easeIO(u);
    p = catmull(ks[Math.max(0, i - 1)][1], ks[i][1], ks[i + 1][1], ks[Math.min(n - 1, i + 2)][1], u);
  }
  if (t < KEY_T[0] + 0.3) p = P2(home, p, clamp(spr(t - KEY_T[0], wOf(0.22)), 0, 1.02)); // glides to the first key
  return p;
}
function motionPathPts() {
  const out = [], ks = VKEYS;
  for (let i = 0; i < ks.length - 1; i++) for (let k = i ? 1 : 0; k <= 24; k++) out.push(catmull(ks[Math.max(0, i - 1)][1], ks[i][1], ks[i + 1][1], ks[Math.min(ks.length - 1, i + 2)][1], k / 24));
  return out;
}
const VIMG = {};
function vPhoto(c, img, xf, W, H) {
  const ia = img.naturalWidth / img.naturalHeight, fa = W / H;
  let dw, dh; if (ia > fa) { dh = H; dw = H * ia; } else { dw = W; dh = W / ia; }
  c.save(); c.translate(W / 2 + xf.dx, H / 2); c.scale(xf.s, xf.s); c.drawImage(img, -dw / 2, -dh / 2, dw, dh); c.restore();
}
function vText(c, t, pt, W, H) {
  if (t < VTEXT_T || pt >= 3) return;
  const [x, y] = vTextPos(t, pt), size = VTS * W, ls = 0.06 * size;
  const e = clamp(spr(t - VTEXT_T, wOf(0.42)), 0, 1.02);
  c.save();
  c.beginPath(); c.rect(0, y * H - size * 0.62, W, size * 1.24); c.clip();
  c.font = `${size.toFixed(1)}px 'abril_fatface'`; c.letterSpacing = `${ls.toFixed(1)}px`;
  c.textAlign = 'center'; c.textBaseline = 'middle'; c.fillStyle = '#fff';
  c.fillText('SOFT LIFE', x * W + ls / 2, y * H + 0.04 * size + (1 - e) * size * 1.1);
  c.restore();
}
// buffers keyed by size (no state carried between frames: they are fully redrawn before use)
const VBUF = {};
function vbuf(key, w, h) { const k = key + w + 'x' + h; let b = VBUF[k]; if (!b) { b = document.createElement('canvas'); b.width = w; b.height = h; VBUF[k] = b; } const c = b.getContext('2d'); c.setTransform(1, 0, 0, 1, 0, 0); c.globalAlpha = 1; c.globalCompositeOperation = 'source-over'; c.filter = 'none'; c.clearRect(0, 0, w, h); return [b, c]; }
// the clip frame at pt: photo with motion, words, cut-out on top
function vFrame(c, t, pt, W, H, o = {}) {
  const i = vClipAt(pt), cl = VCLIPS[i], xf = vXf(i, pt - cl.t0, W), im = VIMG[cl.n];
  c.save(); if (o.bgFilter) c.filter = o.bgFilter; vPhoto(c, im.bg, xf, W, H); c.restore();
  vText(c, t, pt, W, H);
  if (o.dim) { c.fillStyle = `rgba(0,0,0,${o.dim})`; c.fillRect(0, 0, W, H); vVignette(c, W, H, 0.45); }
  if (o.ring) vRing(c, im.fg, xf, W, H, o.ring, o.ringBlur);
  vPhoto(c, im.fg, xf, W, H);
  return { i, xf };
}
function vVignette(c, W, H, a) {
  const g = c.createRadialGradient(W / 2, H / 2, Math.min(W, H) * 0.35, W / 2, H / 2, Math.hypot(W, H) * 0.55);
  g.addColorStop(0, 'rgba(0,0,0,0)'); g.addColorStop(1, `rgba(0,0,0,${a})`);
  c.fillStyle = g; c.fillRect(0, 0, W, H);
}
// white sticker line: the cut-out drawn 12 times around a circle, then filled white (like the app)
function vRing(c, fg, xf, W, H, r, blur) {
  const [b, bc] = vbuf('ring', W, H);
  for (let k = 0; k < 12; k++) { const a = (k / 12) * Math.PI * 2; vPhoto(bc, fg, { s: xf.s, dx: xf.dx + r * Math.cos(a) }, W, H); bc.save(); bc.translate(0, r * Math.sin(a)); bc.restore(); }
  // vertical offsets: draw again shifted up and down
  for (const dy of [-r, r]) { bc.save(); bc.translate(0, dy); vPhoto(bc, fg, xf, W, H); bc.restore(); }
  bc.globalCompositeOperation = 'source-in'; bc.fillStyle = '#fff'; bc.fillRect(0, 0, W, H);
  c.save(); if (blur) c.filter = `blur(${blur}px)`; c.drawImage(b, 0, 0); c.restore();
}
let VGRAIN = [];
function vGrain(c, W, H, t, a) {
  const g = VGRAIN[Math.floor(t * 24) % VGRAIN.length];
  c.save(); c.globalAlpha = a; c.globalCompositeOperation = 'overlay'; c.imageSmoothingEnabled = false; c.drawImage(g, 0, 0, W, H); c.restore();
}
// effects (the app's VideoFx look, drawn on the finished frame or with the cut-out)
function vFx(c, kind, t, pt, W, H) {
  if (!kind) { vFrame(c, t, pt, W, H); return; }
  if (kind === 'pop') { vFrame(c, t, pt, W, H, { bgFilter: 'grayscale(1)' }); return; }
  if (kind === 'blur') { vFrame(c, t, pt, W, H, { bgFilter: `blur(${(W * 0.014).toFixed(1)}px)` }); return; }
  if (kind === 'glow') { vFrame(c, t, pt, W, H, { ring: W * 0.012, ringBlur: W * 0.02 }); return; }
  if (kind === 'spot') { vFrame(c, t, pt, W, H, { dim: 0.55 }); return; }
  if (kind === 'outline') { const r = W * 0.011 * (t > 1000 ? 1 : clamp(spr(t - 23.72, wOf(0.25)), 0, 1)); vFrame(c, t, pt, W, H, r > 0.3 ? { ring: r } : {}); return; }
  const [F, fc] = vbuf('frame', W, H);
  vFrame(fc, t, pt, W, H);
  if (kind === 'film') {
    c.save(); c.filter = 'grayscale(1) sepia(0.62) contrast(1.08) brightness(1.02)'; c.drawImage(F, 0, 0); c.restore();
    vGrain(c, W, H, t, 0.55);
    const rnd = mulberry(Math.floor(t * 12) + 11);
    c.save(); c.globalAlpha = 0.32; c.fillStyle = '#f4ead8';
    for (let k = 0; k < 3; k++) { const x = rnd() * W, w = W * 0.0016 * (1 + rnd()); c.fillRect(x, 0, w, H); }
    c.fillStyle = '#2a2016'; for (let k = 0; k < 9; k++) { c.beginPath(); c.arc(rnd() * W, rnd() * H, W * 0.002 * (1 + 2 * rnd()), 0, 7); c.fill(); }
    c.restore();
    vVignette(c, W, H, 0.5);
    return;
  }
  if (kind === 'pixel') {
    const cell = (4 + 0.6 * 28) * (W / 720), sw = Math.max(2, Math.round(W / cell)), sh = Math.max(2, Math.round(H / cell));
    const [Sb, scx] = vbuf('small', sw, sh); scx.drawImage(F, 0, 0, sw, sh);
    c.save(); c.imageSmoothingEnabled = false; c.drawImage(Sb, 0, 0, W, H); c.restore();
    return;
  }
  if (kind === 'mirror') {
    const h = Math.ceil(W / 2) + 1;
    c.drawImage(F, 0, 0, h, H, 0, 0, h, H);
    c.save(); c.translate(W, 0); c.scale(-1, 1); c.drawImage(F, 0, 0, h, H, 0, 0, h, H); c.restore();
    return;
  }
  if (kind === 'kaleido') {
    const qw = Math.ceil(W / 2) + 1, qh = Math.ceil(H / 2) + 1;
    const [Q, qc] = vbuf('quad', qw, qh);
    qc.translate(W / 4, H / 4); qc.rotate((12 * Math.PI / 180) * pt); const k = (0.5 / 0.7) * 1.08; qc.scale(k, k);
    qc.drawImage(F, 0.15 * W, 0.15 * H, 0.7 * W, 0.7 * H, -0.35 * W, -0.35 * H, 0.7 * W, 0.7 * H);
    for (const [fx_, fy] of [[1, 1], [-1, 1], [1, -1], [-1, -1]]) { c.save(); c.translate(W / 2, H / 2); c.scale(fx_, fy); c.drawImage(Q, -W / 2, -H / 2, qw, qh); c.restore(); }
    return;
  }
  if (kind === 'vhs') {
    c.save(); c.filter = 'saturate(0.75) contrast(1.1)'; c.drawImage(F, 0, 0); c.restore();
    c.save(); c.globalAlpha = 0.22; c.fillStyle = '#000'; for (let y = 0; y < H; y += Math.max(2, H / 140)) c.fillRect(0, y, W, Math.max(1, H / 420)); c.restore();
    c.save(); c.globalAlpha = 0.35; c.fillStyle = '#fff'; c.fillRect(0, H * 0.7, W, H * 0.012); c.restore();
    return;
  }
  if (kind === 'glitch') {
    c.drawImage(F, 0, 0);
    const rnd = mulberry(5);
    for (let k = 0; k < 6; k++) { const y = rnd() * H, h = H * (0.02 + 0.05 * rnd()), dx = (rnd() - 0.5) * W * 0.12; c.drawImage(F, 0, y, W, h, dx, y, W, h); }
    return;
  }
  if (kind === 'grain') { c.drawImage(F, 0, 0); vGrain(c, W, H, t, 0.7); return; }
  c.drawImage(F, 0, 0);
}
// transitions (the app's TransitionPainter: Wipe, Reveal, Blinds, Spin; others for the tiles)
function vTrans(c, kind, p, t, W, H, ptA, ptB) {
  const A = cc => vFrame(cc, t, ptA, W, H), B = cc => vFrame(cc, t, ptB, W, H), e = smooth(clamp(p));
  if (kind === 'wipe') { A(c); c.save(); c.beginPath(); c.rect(0, 0, W * e, H); c.clip(); B(c); c.restore(); return; }
  if (kind === 'reveal') { A(c); c.save(); c.beginPath(); c.arc(W / 2, H / 2, (Math.hypot(W, H) / 2) * e, 0, Math.PI * 2); c.clip(); B(c); c.restore(); return; }
  if (kind === 'blinds') { A(c); c.save(); c.beginPath(); const n = 8, bw = W / n; for (let i = 0; i < n; i++) c.rect(i * bw, 0, bw * e, H); c.clip(); B(c); c.restore(); return; }
  if (kind === 'spin') {
    c.fillStyle = '#000'; c.fillRect(0, 0, W, H);
    c.save(); c.translate(W / 2, H / 2);
    if (p < 0.5) { const q = p * 2; c.rotate(q * Math.PI / 2); c.scale(1 - q * 0.5, 1 - q * 0.5); c.translate(-W / 2, -H / 2); A(c); }
    else { const q = (1 - p) * 2; c.rotate(-q * Math.PI / 2); c.scale(1 - q * 0.5, 1 - q * 0.5); c.translate(-W / 2, -H / 2); B(c); }
    c.restore(); return;
  }
  if (kind === 'zoomin' || kind === 'zoomout') {
    const [b1, c1] = vbuf('ta', W, H); A(c1); const [b2, c2] = vbuf('tb', W, H); B(c2);
    const zo = kind === 'zoomout';
    c.save(); c.translate(W / 2, H / 2); const s1 = zo ? 1 - e * 0.3 : 1 + e * 0.4; c.scale(s1, s1); c.globalAlpha = 1 - e; c.drawImage(b1, -W / 2, -H / 2); c.restore();
    c.save(); c.translate(W / 2, H / 2); const s2 = zo ? 1.4 - 0.4 * e : 0.7 + 0.3 * e; c.scale(s2, s2); c.globalAlpha = e; c.drawImage(b2, -W / 2, -H / 2); c.restore();
    return;
  }
  if (kind === 'glitch') { (p < 0.5 ? A : B)(c); const rnd = mulberry(9); for (let k = 0; k < 7; k++) { const y = rnd() * H, h = H * 0.05, dx = (rnd() - 0.5) * W * 0.2; c.drawImage(c.canvas, 0, y, W, h, dx, y, W, h); } return; }
  A(c);
}
const TR_NAMES = ['None', 'Dissolve', 'Fade black', 'Flash', 'Slide left', 'Slide right', 'Slide up', 'Push', 'Zoom in', 'Zoom out', 'Spin', 'Wipe', 'Reveal', 'Blinds', 'Glitch'];
const TR_KIND = { 8: 'zoomin', 9: 'zoomout', 10: 'spin', 11: 'wipe', 12: 'reveal', 13: 'blinds', 14: 'glitch' };
const TR_SEL = [[0, 11], [20.5, 12], [21.0, 13], [21.5, 10]];
const TR_SCROLL = 9 * 82;
const trTileX = i => 12 + i * 82 - TR_SCROLL;
// effects picker
const FX_GROUPS = ['Subject', 'Camera', 'Light', 'Retro', 'Overlays', 'Frame'];
const FX_TILES = { 0: [['pop', 'Colour pop'], ['blur', 'Blur behind'], ['glow', 'Subject glow'], ['spot', 'Spotlight'], ['outline', 'Outline']], 3: [['vhs', 'VHS'], ['glitch', 'Glitch'], ['grain', 'Film grain'], ['film', 'Old film'], ['pixel', 'Pixelate']], 5: [['mirror', 'Mirror'], ['kaleido', 'Kaleidoscope']] };
const FX_GROUP_T = [[0, 0], [24.0, 3], [25.0, 5]];
const FX_PICK = [[0, null], [22.5, 'pop'], [23.0, 'spot'], [23.5, 'outline'], [24.5, 'film'], [24.75, 'pixel'], [25.25, 'mirror'], [25.5, 'kaleido']];
const FX_SELTILE = [[0, -1], [22.5, 0], [23.0, 3], [23.5, 4], [24.0, -1], [24.5, 3], [24.75, 4], [25.0, -1], [25.25, 0], [25.5, 1]];
const fxTileX = i => 12 + i * 82;
const chipBoxes = (labels, x0, base, per, gap) => { let x = x0; return labels.map(l => { const w = Math.round(base + l.length * per); const b = { x, w }; x += w + gap; return b; }); };
const FX_CHIPS = chipBoxes(FX_GROUPS, 12, 24, 6.9, 5);
const NR_CHIPS = chipBoxes(['Off', 'Light', 'Smart', 'Strong', 'Studio'], 16, 28, 7.2, 8);
function vFxKind(t, pt) {
  if (t < 25.75) return step(FX_PICK, t, null);
  return pt >= VFXBAR[0] && pt < VFXBAR[1] ? 'kaleido' : null;
}
function drawPreview(t) {
  // the preview is the app's own screen: one picture per film frame, as a screen recording shows it, so a jump of the
  // playhead or a cut between clips never blends two pictures (the film averages several renders within each frame)
  t = Math.round(t * 60) / 60;
  const c = VX.ctx, W = VE.CW, H = VE.CH, pt = ptAt(t, true);
  c.setTransform(1, 0, 0, 1, 0, 0); c.globalAlpha = 1; c.filter = 'none'; c.globalCompositeOperation = 'source-over';
  c.fillStyle = '#000'; c.fillRect(0, 0, W, H);
  if (pt >= 3 && pt < 3.5 && t >= 19.9 && t < 22.0) {
    vTrans(c, TR_KIND[step(TR_SEL, t, 11)], (pt - 3) / 0.5, t, W, H, 2.999, pt);
  } else {
    const k = vFxKind(t, pt);
    // a newly picked effect is revealed by a quick wipe from the top
    let ts = -1, prev = null;
    for (const [a, v] of FX_PICK) if (t >= a && a > 0) { ts = a; }
    for (let i = 0; i < FX_PICK.length; i++) if (FX_PICK[i][0] === ts) prev = i ? FX_PICK[i - 1][1] : null;
    const u = ts > 0 && t < 25.75 ? expoInOut((t - ts) / 0.2, 5) : 1;
    if (u < 1) {
      vFx(c, prev, t, pt, W, H);
      c.save(); c.beginPath(); c.rect(0, 0, W, H * u); c.clip(); vFx(c, k, t, pt, W, H); c.restore();
    } else vFx(c, k, t, pt, W, H);
  }
  // captions in front, near the bottom
  if (t >= CAP_T) for (const [a, b, txt] of CAPS) {
    if (pt < a || pt >= b) continue;
    const t0 = a === CAPS[0][0] ? CAP_T + 0.05 : 29.25 + (a - 4.0) / (3.2 / 0.7);
    const e = clamp(spr(t - t0, wOf(0.3)), 0, 1.02), size = 0.064 * W, y = 0.885 * H;
    c.save(); c.beginPath(); c.rect(0, y - size, W, size * 2); c.clip();
    c.font = `600 ${size.toFixed(1)}px 'Geist'`; c.textAlign = 'center'; c.textBaseline = 'middle';
    c.lineJoin = 'round'; c.lineWidth = size * 0.16; c.strokeStyle = 'rgba(0,0,0,0.6)';
    const yy = y + (1 - e) * size * 1.3;
    c.strokeText(txt, W / 2, yy); c.fillStyle = '#fff'; c.fillText(txt, W / 2, yy);
    c.restore();
  }
}

// ---------- the screen ----------
const VX = {};
const VTB = {
  none: [['text_fields', 'Text'], ['closed_caption', 'Captions'], ['add_photo_alternate', 'Picture'], ['auto_awesome', 'Effects'], ['mic', 'Voice'], ['video_library', 'Clips'], ['music_note', 'Music'], ['aspect_ratio', 'Frame']],
  text: [['edit', 'Edit'], ['palette', 'Style'], ['timeline', 'Keyframes'], ['gesture', 'Shape'], ['layers', 'Blend'], ['auto_awesome', 'In / out'], ['content_copy', 'Copy'], ['delete', 'Delete']],
  clip: [['content_cut', 'Split'], ['tune', 'Filter'], ['zoom_in', 'Motion'], ['compare_arrows', 'Transition'], ['undo', 'Earlier'], ['redo', 'Later'], ['content_copy', 'Copy'], ['delete', 'Delete']],
  voice: [['graphic_eq', 'Sound'], ['content_cut', 'Split'], ['mic', 'Record'], ['delete', 'Delete']],
};
const VTB_T = [[0, 'none'], [17.78, 'text'], [19.78, 'clip'], [21.98, 'none'], [26.98, 'voice'], [27.98, 'none']];
const VTB_HL = [[0, -1], [18.0, 2], [19.78, -1], [20.0, 3], [21.98, -1], [22.0, 3], [25.75, -1], [26.25, 4], [26.98, -1], [27.05, 0], [27.98, -1], [28.5, 4], [28.95, 1], [29.5, -1]];
const VPANELS = [['keys', 18.0, 19.78], ['trans', 20.04, 21.98], ['fx', 22.04, 25.75], ['voice', 27.02, 27.98]];
const EASES = [['Linear', u => u], ['Ease in', u => u * u * u], ['Ease out', u => 1 - Math.pow(1 - u, 3)], ['Ease in-out', easeIO], ['Overshoot', u => { const s = 1.9; return 1 + (s + 1) * Math.pow(u - 1, 3) + s * Math.pow(u - 1, 2); }]];
const NR = ['Off', 'Light', 'Smart', 'Strong', 'Studio'];
function vSpeech(p) { // loudness of the recorded take at take time p (four words)
  for (const [a, b] of [[0.08, 0.42], [0.55, 0.95], [1.12, 1.38], [1.52, 1.92]]) if (p >= a && p <= b) { const u = (p - a) / (b - a); return Math.sin(Math.PI * u) * (0.72 + 0.28 * Math.sin(u * 23 + a * 9)); }
  return 0;
}
function vNoise(t) {
  if (t < 27.05) return 0.34;
  const a = clamp(spr(t - 27.05, wOf(0.3))), b = clamp(spr(t - 27.5, wOf(0.3)));
  return lerp(lerp(0.34, 0.09, a), 0.0, b);
}
function vWaveLocal(t, head, A, seed = 0, nz = vNoise(t)) { // [p, y] samples, y in -A..A
  const out = [], boost = 1 + 0.12 * clamp(spr(t - 27.5, wOf(0.3)));
  const n = Math.floor(head / 0.025);
  for (let k = 0; k <= n; k++) {
    const p = k * 0.025, sg = k % 2 ? 1 : -1;
    const a = Math.min(1, vSpeech(p) * boost + nz * (0.45 + 0.55 * hash1(k + seed)));
    out.push([p, sg * a * A]);
  }
  out.push([head, 0]);
  return out;
}

function veBuild(scr) {
  const L = el('div', 'layer', scr); VX.layer = L; L.style.zIndex = '2';
  statusBar(L);
  VX.top = topBar(L, 'Video');
  VX.cv = el('canvas', 'abs', L); VX.cv.width = VE.CW; VX.cv.height = VE.CH;
  Object.assign(VX.cv.style, { left: VE.pv.x + 'px', top: VE.pv.y + 'px', width: VE.pv.w + 'px', height: VE.pv.h + 'px' });
  VX.ctx = VX.cv.getContext('2d');
  // recording badge on the preview
  VX.rec = bx(L, VE.pv.x + 10, VE.pv.y + 10, 132, 26, 'vrec', `${icon('fiber_manual_record', 13, '#fff')}<span>Recording</span>`);
  VX.recSvg = sv('svg', { width: 36, height: 14, viewBox: '0 0 36 14' }, VX.rec);
  VX.recPath = sv('polyline', { fill: 'none', stroke: '#fff', 'stroke-width': 1.5, 'stroke-linejoin': 'round' }, VX.recSvg);
  // transport
  const tr = bx(L, 0, VE.trY, 432, 34, ''); VX.tr = tr;
  VX.time = bx(tr, 16, 9, 140, 18, 'vtime', '');
  VX.trItems = [bx(tr, 150, 5, 24, 24, 'ink', icon('skip_previous', 24)), bx(tr, 196, -3, 40, 40, 'vplay', ''), bx(tr, 258, 5, 24, 24, 'ink', icon('skip_next', 24)), bx(tr, 296, 6, 22, 22, 'ink', icon('diamond', 22)), bx(tr, 392, 5, 24, 24, 'ink', icon('fullscreen', 24))];
  VX.play = VX.trItems[1]; VX.playSt = '';
  const hd = bx(L, 198, 509, 36, 4, ''); Object.assign(hd.style, { background: '#c6c6ca', borderRadius: '2px' });
  // timeline
  const tl = bx(L, VE.tl.x0, VE.tl.y0, 432 - VE.tl.x0, VE.tl.y1 - VE.tl.y0, ''); tl.style.overflow = 'hidden';
  const st = bx(tl, -VE.tl.x0, -VE.tl.y0, 1600, 960, ''); VX.strip = st;
  for (let s = 0; s <= VLEN; s++) {
    bx(st, vsx(s) - 16, 516, 32, 12, 'vrul', `0:${String(s).padStart(2, '0')}`);
    bx(st, vsx(s), 529, 1, 5, 'vtick'); if (s < VLEN) bx(st, vsx(s + 0.5), 531, 1, 3, 'vtick');
  }
  VX.ph = {};
  for (const [k, lab] of [['music', 'Tap to add music'], ['text', 'Tap to add text'], ['stick', 'Tap to add sticker or picture'], ['voice', 'Tap to add a voice'], ['fx', 'Tap to add an effect']]) {
    const [y, h] = VE.lane[k]; VX.ph[k] = bx(st, vsx(0), y, VLEN * VE.PPS, h, 'vph', lab);
  }
  // clips
  const [vy, vh] = VE.lane.video;
  VX.clips = VCLIPS.map(cl => {
    const w = cl.d * VE.PPS - 2, d = bx(st, vsx(cl.t0) + 1, vy, w, vh, 'vclip');
    for (let k = 0; k < 3; k++) { const im = el('img', '', d); im.src = IMG.bg(cl.n); Object.assign(im.style, { left: (k * w / 3).toFixed(1) + 'px', width: (w / 3 + 0.6).toFixed(1) + 'px' }); }
    el('div', 'vbadge', d, 'Photo');
    return d;
  });
  VX.join = bx(st, vsx(3) - 9, vy + 13, 18, 18, 'vjoin', icon('compare_arrows', 13));
  VX.plus = bx(st, vsx(VLEN) + 8, vy + 4, 36, 36, 'vplus', icon('add', 22));
  VX.clipRing = bx(st, vsx(3) - 1, vy - 2, 3 * VE.PPS + 2, vh + 4, 'vring');
  // text bar, keyframe diamonds, captions
  const [ty, th] = VE.lane.text;
  VX.tbar = bx(st, vsx(0) + 1, ty, 3 * VE.PPS - 2, th, 'vbar light', `${icon('text_fields', 14)}<span>SOFT LIFE</span>`);
  VX.thnd = [bx(VX.tbar, 2, 6, 3, 14, 'vhnd'), bx(VX.tbar, 3 * VE.PPS - 9, 6, 3, 14, 'vhnd')];
  VX.dias = VKEYS.map(([kt]) => bx(st, vsx(kt) - 4.5, ty + 8.5, 9, 9, 'vdia'));
  VX.caps = CAPS.map(([a, b, txt]) => bx(st, vsx(a) + 1, ty, (b - a) * VE.PPS - 2, th, 'vbar light', `${icon('closed_caption', 14)}<span>${txt}</span>`));
  // music, voice, effects
  const [my, mh] = VE.lane.music;
  VX.mbar = bx(st, vsx(0) + 1, my, VLEN * VE.PPS - 2, mh, 'vbar dark', `${icon('music_note', 14, '#fff')}<span>Glow</span>`);
  const [oy, oh] = VE.lane.voice;
  VX.take = bx(st, vsx(VTAKE[0]) + 1, oy, (VTAKE[1] - VTAKE[0]) * VE.PPS - 2, oh, 'vbar light', '');
  VX.takeSvg = sv('svg', { width: 200, height: oh, style: 'position:absolute;left:0;top:0;overflow:visible' }, VX.take);
  VX.takeWave = sv('polyline', { fill: 'none', stroke: '#3a3a3e', 'stroke-width': 1.1, 'stroke-linejoin': 'round' }, VX.takeSvg);
  VX.tts = bx(st, vsx(VTTS[0]) + 1, oy, (VTTS[1] - VTTS[0]) * VE.PPS - 2, oh, 'vbar light', '');
  const ttsSvg = sv('svg', { width: 200, height: oh, style: 'position:absolute;left:0;top:0' }, VX.tts);
  const tw = vWaveLocal(99, VTTS[1] - VTTS[0], oh * 0.3, 40, 0.02).map(([p, y]) => `${(p * VE.PPS).toFixed(1)},${(oh / 2 + y).toFixed(1)}`).join(' ');
  sv('polyline', { points: tw, fill: 'none', stroke: '#9a9aa0', 'stroke-width': 1, 'stroke-linejoin': 'round' }, ttsSvg);
  const tl2 = el('div', '', VX.tts, `${icon('record_voice_over', 13)}<span>Text to speech</span>`); Object.assign(tl2.style, { position: 'relative', display: 'flex', alignItems: 'center', gap: '5px', background: 'rgba(226,226,230,0.92)', paddingRight: '6px', borderRadius: '6px' });
  const [fy, fh] = VE.lane.fx;
  VX.fxbar = bx(st, vsx(VFXBAR[0]) + 1, fy, (VFXBAR[1] - VFXBAR[0]) * VE.PPS - 2, fh, 'vbar dark', `${icon('auto_awesome', 13, '#fff')}<span>Kaleidoscope</span>`);
  // icon column
  const col = bx(L, 0, VE.tl.y0, VE.tl.x0, VE.tl.y1 - VE.tl.y0, 'vicol');
  VX.licons = [['music', 'music_note'], ['text', 'text_fields'], ['stick', 'add_photo_alternate'], ['video', 'video_library'], ['voice', 'mic'], ['fx', 'auto_awesome']].map(([k, n]) => { const [y, h] = VE.lane[k]; return bx(col, 12, y - VE.tl.y0 + h / 2 - 10, 20, 20, 'ink', icon(n, 20)); });
  // playhead
  VX.phLine = bx(L, 215, VE.tl.y0, 2, VE.tl.y1 - VE.tl.y0, ''); VX.phLine.style.background = '#111';
  VX.phKnob = bx(L, 211, VE.tl.y0 - 1, 10, 8, ''); Object.assign(VX.phKnob.style, { background: '#111', borderRadius: '3px' });
  // panels
  const pn = bx(L, 0, VE.pnY, 432, VE.pnH, 'vpanel'); VX.pn = pn;
  VX.panels = {};
  // keyframes
  const pk = bx(pn, 0, 0, 432, VE.pnH, ''); VX.panels.keys = pk;
  VX.easeTiles = EASES.map(([lab, f], i) => {
    const x = fxTileX(i), tile = bx(pk, x, 8, 72, 46, 'vtile');
    const s = sv('svg', { viewBox: '0 0 72 46' }, tile), pts = [];
    for (let k = 0; k <= 30; k++) { const u = k / 30; pts.push(`${(12 + u * 48).toFixed(1)},${(37 - f(u) * 27).toFixed(1)}`); }
    sv('polyline', { points: pts.join(' '), fill: 'none', stroke: '#111', 'stroke-width': 1.8, 'stroke-linecap': 'round', 'stroke-linejoin': 'round' }, s);
    bx(pk, x, 58, 72, 13, 'vtlab', lab);
    return tile;
  });
  bx(pk, 14, 78, 200, 14, 'vlbl', 'Path between positions');
  VX.pathChips = [bx(pk, 14, 96, 86, 22, 'vchip on', `${icon('gesture', 14, '#fff')}<span style="margin-left:4px">Curved</span>`), bx(pk, 106, 96, 90, 22, 'vchip', `${icon('linear_scale', 14)}<span style="margin-left:4px">Straight</span>`)];
  // transitions
  const ptr = bx(pn, 0, 0, 432, VE.pnH, ''); VX.panels.trans = ptr;
  VX.trRow = bx(ptr, 0, 0, 1400, 74, '');
  VX.trTiles = TR_NAMES.map((lab, i) => {
    const x = 12 + i * 82, tile = bx(VX.trRow, x, 8, 72, 48, 'vtile');
    if (TR_KIND[i]) { const cv = el('canvas', '', tile); cv.width = 216; cv.height = 144; tile.__cv = cv; tile.__k = TR_KIND[i]; }
    bx(VX.trRow, x, 60, 72, 13, 'vtlab', lab);
    return tile;
  });
  VX.trLen = slider(ptr, 16, 76, 400, 'Length', 'timer', 0.167, () => '0.5 s');
  // effects
  const pf = bx(pn, 0, 0, 432, VE.pnH, ''); VX.panels.fx = pf;
  VX.fxChips = FX_GROUPS.map((g, i) => { const { x, w } = FX_CHIPS[i]; return { e: bx(pf, x, 6, w, 28, 'vchip', g), x, w }; });
  VX.fxSets = {};
  for (const gi in FX_TILES) {
    const set = bx(pf, 0, 0, 432, VE.pnH, ''); VX.fxSets[gi] = set;
    set.__tiles = FX_TILES[gi].map(([k, lab], i) => { const x = fxTileX(i), tile = bx(set, x, 42, 72, 56, 'vtile'); const cv = el('canvas', '', tile); cv.width = 216; cv.height = 168; tile.__cv = cv; tile.__k = k; bx(set, x, 102, 72, 13, 'vtlab', lab); return tile; });
  }
  // voice clean-up
  const pv = bx(pn, 0, 0, 432, VE.pnH, ''); VX.panels.voice = pv;
  bx(pv, 16, 10, 200, 16, 'vlbl', 'Voice clean-up');
  VX.nrChips = NR.map((n, i) => bx(pv, NR_CHIPS[i].x, 32, NR_CHIPS[i].w, 30, 'vchip', n));
  bx(pv, 16, 76, 200, 16, 'vlbl', 'Boost speech');
  bx(pv, 16, 95, 300, 14, 'vsub', 'Clearer, fuller voice at a steady, strong level');
  VX.boost = switchEl(pv, 364, 78);
  // toolbars
  const tb = bx(L, 0, VE.tbY, 432, 76, ''); tb.style.overflow = 'hidden'; VX.tb = tb;
  VX.tbs = {};
  for (const k in VTB) {
    const g = bx(tb, 0, 0, 600, 76, ''); VX.tbs[k] = g;
    g.__hl = bx(g, 0, 0, 62, 64, 'vthl');
    g.__items = VTB[k].map(([ic, lab], i) => { const m = bx(g, i * 72, 0, 72, 76, ''); m.style.overflow = 'hidden'; const it = bx(m, 0, 0, 72, 72, 'vtool', `${icon(ic, 24)}<span>${lab}</span>`); return it; });
  }
  const gb = bx(L, 150, 948, 132, 4, ''); Object.assign(gb.style, { background: '#111', borderRadius: '2px', opacity: '0.85' });
}
onBuild(() => {
  veBuild(G.ph.scr);
  const box = el('div', null, document.body); box.style.cssText = 'position:absolute;width:1px;height:1px;overflow:hidden;opacity:0;left:-10px;top:-10px';
  for (const cl of VCLIPS) { const a = el('img', '', box); a.src = IMG.bg(cl.n); const b = el('img', '', box); b.src = IMG.fg(cl.n); VIMG[cl.n] = { bg: a, fg: b }; }
});
onLoaded(() => {
  // film grain: four seeded noise frames
  VGRAIN = [0, 1, 2, 3].map(s => {
    const cv = document.createElement('canvas'); cv.width = 224; cv.height = 280; const c = cv.getContext('2d'), id = c.createImageData(224, 280), r = mulberry(100 + s);
    for (let i = 0; i < id.data.length; i += 4) { const v = 128 + (r() - 0.5) * 150; id.data[i] = id.data[i + 1] = id.data[i + 2] = v; id.data[i + 3] = 255; }
    c.putImageData(id, 0, 0); return cv;
  });
  // effect tiles: each effect on the current frame, centre-cropped (like the app)
  for (const gi in VX.fxSets) for (const tile of VX.fxSets[gi].__tiles) {
    const c = tile.__cv.getContext('2d'); c.save(); c.translate(0, -(270 - 168) / 2); vFx(c, tile.__k, 1e4, 1.5, 216, 270); c.restore();
  }
  for (const tile of VX.trTiles) if (tile.__cv) {
    const c = tile.__cv.getContext('2d'); c.save(); c.translate(0, -(270 - 144) / 2); vTrans(c, tile.__k, 0.55, 1e4, 216, 270, 2.999, 3.25); c.restore();
  }
  // caption widths (dp) for the underline
  const c = VX.ctx; c.font = `600 ${(0.064 * VE.CW).toFixed(1)}px 'Geist'`;
  VX.capW = CAPS.map(([, , txt]) => (c.measureText(txt).width * VE.pv.w) / VE.CW);
});

// ---------- update ----------
function vUnfold(e, t0, d = 0.3, from = 'left') {
  const u = expoOut((e - t0) / d, 5);
  return from === 'left' ? unfoldClip(u, '7px') : `inset(0 0 ${((1 - u) * 100).toFixed(2)}% 0)`;
}
function veUpdate(tf) {
  // the editor comes back as it was left, under the export sheet (36-38.4 s), rising from the bottom
  const frozen = tf >= 35.98 && tf < 38.45, t = frozen ? 29.97 : tf;
  const on = (t >= 15.98 && t < 30.6) || frozen;
  vis(VX.layer, on);
  if (!on) return;
  S(VX.layer, 'zIndex', frozen ? '7' : '2');
  const pt = ptAt(t);
  // the screen opens from the line in the middle
  const re = expoOut((t - 15.98) / 0.36, 5), fe = expoOut((tf - 36.0) / 0.4, 5);
  S(VX.layer, 'clipPath', frozen ? (fe < 1 ? `inset(${((1 - fe) * 100).toFixed(2)}% 0 0 0)` : 'none') : re < 1 ? `inset(0 ${((1 - re) * 50).toFixed(2)}% 0 ${((1 - re) * 50).toFixed(2)}%)` : 'none');
  drawPreview(t);
  // recording badge
  const recOn = t >= 26.3 && t < 27.08;
  vis(VX.rec, recOn);
  if (recOn) {
    const u = expoOut((t - 26.3) / 0.25, 5), x = expoIn((t - 27.0) / 0.08, 4);
    S(VX.rec, 'clipPath', `inset(0 ${((1 - u + x) * 100).toFixed(1)}% 0 0 round 13px)`);
    const pts = []; for (let k = 0; k <= 18; k++) { const p = pt - (18 - k) * 0.03; const a = p < 0 ? 0 : Math.min(1, vSpeech(p) + 0.3 * hash1(k + Math.floor(t * 30))); pts.push(`${(k * 2).toFixed(1)},${(7 + (k % 2 ? 1 : -1) * a * 6).toFixed(1)}`); }
    VX.recPath.setAttribute('points', pts.join(' '));
  }
  // transport
  const fmt = s => `0:${String(Math.floor(s)).padStart(2, '0')}.${Math.floor((s % 1) * 10)}`;
  const tt = `${fmt(Math.max(0, pt))} / 0:12.0`; if (VX.time.textContent !== tt) VX.time.textContent = tt;
  const ps = vRecording(t) ? 'stop' : vPlaying(t) ? 'pause' : 'play';
  if (ps !== VX.playSt) { VX.playSt = ps; VX.play.innerHTML = icon(ps === 'stop' ? 'stop' : ps === 'pause' ? 'pause' : 'play_arrow', 26, '#fff'); }
  VX.trItems.forEach((e, i) => { const u = clamp(spr(t - 16.08 - 0.03 * i, wOf(0.35)), 0, 1.02); S(e, 'transform', `translateY(${((1 - u) * 14).toFixed(2)}px) scale(${(0.7 + 0.3 * u).toFixed(4)})`); op(e, clamp(u * 3)); });
  S(VX.time, 'clipPath', vUnfold(t, 16.1, 0.3));
  // strip scroll
  S(VX.strip, 'transform', `translateX(${vShift(t).toFixed(2)}px)`);
  // lanes unfold one after another
  const order = ['music', 'text', 'stick', 'voice', 'fx'];
  order.forEach((k, i) => S(VX.ph[k], 'clipPath', vUnfold(t, 16.04 + 0.05 * i, 0.32)));
  vis(VX.ph.text, t < VTEXT_T + 0.2); if (t >= VTEXT_T) S(VX.ph.text, 'clipPath', `inset(0 0 0 ${(expoOut((t - VTEXT_T) / 0.2, 5) * 100).toFixed(1)}% round 7px)`);
  vis(VX.ph.music, t < 28.3);
  vis(VX.ph.voice, t < 26.32);
  vis(VX.ph.fx, t < 25.95);
  VX.licons.forEach((e, i) => { const u = clamp(spr(t - 16.02 - 0.04 * i, wOf(0.3)), 0, 1.02); S(e, 'transform', `scale(${(0.5 + 0.5 * u).toFixed(4)})`); op(e, clamp(u * 2)); });
  // clips slide in from the right (the first one is already there)
  VX.clips.forEach((d, i) => { const u = i ? clamp(spr(t - 16.45 - 0.07 * i, wOf(0.42)), 0, 1.02) : 1; S(d, 'transform', `translateX(${((1 - u) * (240 + 40 * i)).toFixed(2)}px)`); vis(d, i === 0 || t >= 16.45); });
  { const u = clamp(spr(t - 16.66, wOf(0.42)), 0, 1.02); S(VX.plus, 'transform', `translateX(${((1 - u) * 400).toFixed(2)}px)`); S(VX.join, 'transform', `scale(${clamp(spr(t - 16.62, wOf(0.3)), 0, 1.02).toFixed(4)})`); }
  vis(VX.clipRing, t >= 19.75 && t < 21.98);
  // text bar: grows in, dark while selected, diamonds pop on
  vis(VX.tbar, t >= VTEXT_T);
  S(VX.tbar, 'clipPath', vUnfold(t, VTEXT_T, 0.3));
  const tsel = t >= 17.75 && t < 19.78;
  VX.tbar.className = 'abs vbar ' + (tsel ? 'dark' : 'light');
  if (VX.tbar.__sel !== tsel) { VX.tbar.__sel = tsel; VX.tbar.firstChild.outerHTML = icon('text_fields', 14, tsel ? '#fff' : '#111'); }
  VX.thnd.forEach(h => vis(h, tsel));
  VX.dias.forEach((d, i) => { const u = clamp(spr(t - KEY_T[i], wOf(0.25)), 0, 1.03); vis(d, t >= KEY_T[i]); S(d, 'transform', `rotate(45deg) scale(${u.toFixed(4)})`); S(d, 'background', tsel ? '#fff' : '#111'); S(d, 'borderColor', tsel ? '#111' : '#fff'); });
  VX.caps.forEach((d, i) => { const t0 = CAP_T + 0.06 * i; vis(d, t >= t0); S(d, 'clipPath', vUnfold(t, t0, 0.3)); });
  // music, voice take, speech, effect bar
  vis(VX.mbar, t >= 28.04); S(VX.mbar, 'clipPath', vUnfold(t, 28.04, 0.36));
  const takeOn = t >= 26.3; vis(VX.take, takeOn);
  if (takeOn) {
    const head = Math.min(VTAKE[1], Math.max(0.05, pt - VTAKE[0]));
    S(VX.take, 'width', (t < 27.0 ? head * VE.PPS : (VTAKE[1] - VTAKE[0]) * VE.PPS - 2).toFixed(1) + 'px');
    const showWave = t >= 27.98;
    vis(VX.takeSvg, showWave);
    if (showWave && !VX.takeWave.__done) { VX.takeWave.__done = 1; const oh = VE.lane.voice[1]; VX.takeWave.setAttribute('points', vWaveLocal(40, VTAKE[1], oh * 0.4).map(([p, y]) => `${(p * VE.PPS).toFixed(1)},${(oh / 2 + y).toFixed(1)}`).join(' ')); }
    VX.take.className = 'abs vbar ' + (t >= 27.0 && t < 27.98 ? 'light sel' : 'light');
    S(VX.take, 'boxShadow', t >= 27.0 && t < 27.98 ? 'inset 0 0 0 2px #111' : 'none');
  }
  vis(VX.tts, t >= 28.52); S(VX.tts, 'clipPath', vUnfold(t, 28.52, 0.34));
  vis(VX.fxbar, t >= 25.78); S(VX.fxbar, 'clipPath', vUnfold(t, 25.78, 0.3));
  // panels: one at a time, each unfolds from the top and folds away
  let any = false;
  for (const [k, a, b] of VPANELS) {
    const p = VX.panels[k], onp = t >= a && t < b + 0.16;
    vis(p, onp); if (!onp) continue; any = true;
    const u = expoOut((t - a) / 0.26, 5), x = expoIn((t - b) / 0.16, 4);
    S(p, 'clipPath', `inset(0 0 ${((1 - u + x) * 100).toFixed(2)}% 0)`);
    S(p, 'transform', `translateY(${((1 - u) * 12 - x * 8).toFixed(2)}px)`);
  }
  vis(VX.pn, any);
  // keyframes panel
  VX.easeTiles.forEach((e, i) => e.classList.toggle('sel', i === (t < EASE_T ? 0 : 3)));
  // transitions panel
  S(VX.trRow, 'transform', `translateX(${(-TR_SCROLL).toFixed(1)}px)`);
  const ts = step(TR_SEL, t, 11);
  VX.trTiles.forEach((e, i) => e.classList.toggle('sel', i === ts));
  // effects panel
  const gsel = step(FX_GROUP_T, t, 0), tsel2 = step(FX_SELTILE, t, -1);
  VX.fxChips.forEach((c, i) => c.e.classList.toggle('on', i === gsel));
  let gT0 = 22.04; for (const [a, g] of FX_GROUP_T) if (t >= a && a > 0) gT0 = a;
  for (const gi in VX.fxSets) {
    const set = VX.fxSets[gi], son = +gi === gsel; vis(set, son); if (!son) continue;
    set.__tiles.forEach((tile, i) => { const u = clamp(spr(t - gT0 - 0.04 * i, wOf(0.3)), 0, 1.02); S(tile, 'transform', `translateY(${((1 - u) * 16).toFixed(2)}px)`); S(tile, 'clipPath', `inset(0 0 ${((1 - clamp(u)) * 100).toFixed(1)}% 0 round 10px)`); tile.classList.toggle('sel', i === tsel2); });
  }
  // voice panel
  const nr = t < 27.5 ? 2 : 4;
  VX.nrChips.forEach((e, i) => e.classList.toggle('on', i === nr));
  VX.boost.set(1);
  // toolbars: the old one drops out, then the new one rises in
  for (let i = 0; i < VTB_T.length; i++) {
    const [a, k] = VTB_T[i], b = i + 1 < VTB_T.length ? VTB_T[i + 1][0] : 99;
    const g = VX.tbs[k], ton = t >= a && t < b + 0.12;
    if (!ton) { if (!VTB_T.some(([a2, k2], j) => k2 === k && t >= a2 && t < (j + 1 < VTB_T.length ? VTB_T[j + 1][0] : 99) + 0.12)) vis(g, false); continue; }
    vis(g, true);
    const x = expoIn((t - b) / 0.12, 4);
    g.__items.forEach((it, j) => { const u = clamp(spr(t - (a === 0 ? 16.1 : a + 0.1) - 0.025 * j, wOf(0.3)), 0, 1.02); S(it, 'transform', `translateY(${((1 - u) * 72 + x * 72).toFixed(2)}px)`); });
    const hl = step(VTB_HL, t, -1);
    vis(g.__hl, hl >= 0 && x <= 0); if (hl >= 0) S(g.__hl, 'left', (hl * 72 + 5) + 'px');
  }
}
onSeek(t => veUpdate(t));

// ---------- camera, line, cursor and titles for bars 9-15 ----------
(function choreographyB() {
  camKey(16.0, frameRect(0, 40, 432, 952, 0.95), 0.5);
  camKey(16.45, frameRect(0, 500, 432, 736, 0.97), 0.45);
  camKey(16.95, frameRect(0, 108, 432, 736, 0.95), 0.5);
  camKey(17.95, frameRect(16, 108, 416, 600, 0.95), 0.5);
  camKey(19.4, frameRect(0, 108, 432, 862, 0.95), 0.45);
  camKey(22.0, frameRect(6, 104, 426, 862, 0.95), 0.6);
  camKey(24.0, frameRect(0, 112, 432, 860, 0.96), 0.6);
  camKey(25.65, frameRect(0, 466, 432, 862, 0.96), 0.45);
  camKey(28.9, frameRect(0, 108, 432, 736, 0.95), 0.45);

  const P = (u, v) => ph2scr(u, v, G.C || cam(0));
  const ring = (x, y, w, h, r = 12) => mapPts(rectPts(x - 4, y - 4, w + 8, h + 8, r), P);
  const clipOf = (x0, y0, x1, y1) => (t, C) => { const a = ph2scr(x0, y0, C), b = ph2scr(x1, y1, C); return [a[0], a[1], b[0] - a[0], b[1] - a[1]]; };
  const tlClip = clipOf(VE.tl.x0, VE.tl.y0, 432, VE.tl.y1), pvClip = clipOf(VE.pv.x, VE.pv.y, VE.pv.x + VE.pv.w, VE.pv.y + VE.pv.h);
  const playhead = () => ({ pts: [P(216, VE.tl.y0 + 3), P(216, VE.tl.y1 - 3)], closed: false });
  // the motion path grows with each key, as in the app; it rides just under the word
  const mpart = f => () => ({ pts: sub(motionPathPts().map(([u, v]) => P(pvX(u), pvY(v + 0.068))), 0, f, false), closed: false });
  const f2 = (() => { const a = motionPathPts(); return plen(a.slice(0, 25), false) / plen(a, false); })();
  const underline = () => { const y = pvY(0.16 + 0.068); return { pts: [P(pvX(0.19), y), P(pvX(0.81), y)], closed: false }; };
  const wipeEdge = t => { const p = clamp((ptAt(t, true) - 3) / 0.5), x = pvX(smooth(p)); return { pts: [P(x, VE.pv.y), P(x, VE.pv.y + VE.pv.h)], closed: false }; };
  const trRing = i => () => ({ pts: ring(trTileX(i), VE.pnY + 8, 72, 48), closed: true });
  const fxRing = i => () => ({ pts: ring(fxTileX(i), VE.pnY + 42, 72, 56), closed: true });
  const chipRing = i => () => { const c = FX_CHIPS[i]; return { pts: ring(c.x, VE.pnY + 6, c.w, 28, 16), closed: true }; };
  const herLine = t => {
    const pt = ptAt(t, true), i = vClipAt(pt), xf = vXf(i, pt - VCLIPS[i].t0, 1);
    return { pts: CONTOURS[VCLIPS[i].n].map(([u, v]) => P(pvX(0.5 + xf.dx + (u - 0.5) * xf.s), pvY(0.5 + (v - 0.5) * xf.s))), closed: true };
  };
  const fxBarRing = t => ({ pts: ring(VSX(VFXBAR[0], t) + 1, VE.lane.fx[0], (VFXBAR[1] - VFXBAR[0]) * VE.PPS - 2, VE.lane.fx[1], 10), closed: true });
  const voiceWave = t => {
    const [y, h] = VE.lane.voice, cy = y + h / 2, head = t < 26.3 ? 0.05 : Math.min(VTAKE[1], Math.max(0.05, ptAt(t)));
    return { pts: vWaveLocal(t, head, h * 0.42).map(([p, a]) => P(VSX(p, t), cy + a)), closed: false };
  };
  const musicLine = t => { const y = VE.lane.music[0] + VE.lane.music[1] / 2; return { pts: [P(VSX(0, t) + 4, y), P(VSX(VLEN, t) - 4, y)], closed: false }; };
  const capLine = t => {
    const pt = ptAt(t, true); let w = VX.capW ? VX.capW[0] : 160;
    if (VX.capW && pt >= CAPS[1][0] - 0.2) w = VX.capW[1];
    const y = pvY(0.885) + 0.034 * VE.pv.w + 3;
    return { pts: [P(216 - w / 2, y), P(216 + w / 2, y)], closed: false };
  };
  edgeKey(16.0, 'morph', playhead, 0.32);
  edgeKey(17.95, 'morph', underline, 0.35);
  edgeKey(18.25, 'morph', mpart(0.03), 0.2);
  edgeKey(18.5, 'morph', mpart(f2), 0.2);
  edgeKey(18.75, 'morph', mpart(1), 0.2);
  edgeKey(19.96, 'morph', wipeEdge, 0.12, { ease: 'expo', clip: pvClip });
  edgeKey(20.32, 'morph', trRing(11), 0.25);
  edgeKey(20.5, 'morph', trRing(12), 0.2);
  edgeKey(21.0, 'morph', trRing(13), 0.2);
  edgeKey(21.5, 'morph', trRing(10), 0.22);
  edgeKey(22.02, 'morph', chipRing(0), 0.25);
  edgeKey(22.5, 'morph', fxRing(0), 0.22);
  edgeKey(23.0, 'morph', fxRing(3), 0.22);
  edgeKey(23.5, 'travel', herLine, 0.3, { clip: pvClip });
  edgeKey(24.0, 'travel', chipRing(3), 0.3);
  edgeKey(24.5, 'morph', fxRing(3), 0.22);
  edgeKey(24.75, 'morph', fxRing(4), 0.18);
  edgeKey(25.0, 'morph', chipRing(5), 0.2);
  edgeKey(25.25, 'morph', fxRing(0), 0.2);
  edgeKey(25.5, 'morph', fxRing(1), 0.18);
  edgeKey(25.75, 'morph', fxBarRing, 0.25);
  edgeKey(26.0, 'travel', voiceWave, 0.3, { clip: tlClip });
  edgeKey(27.98, 'morph', musicLine, 0.3, { clip: tlClip });
  edgeKey(29.0, 'travel', capLine, 0.32);

  curOn(16.3, 30.0);
  curTo(16.3, 300, 600, 0.3);
  tap(16.9, 216, 489, 0.3);                       // Play
  tap(17.75, 262, 579, 0.25);                     // select the text bar
  tap(18.0, 180, 892, 0.18);                      // Keyframes
  tap(18.25, 307, 489, 0.18);                     // add a key (x3)
  tap(18.5, 307, 489, 0.12);
  tap(18.75, 307, 489, 0.12);
  tap(19.0, 216, 489, 0.18);                      // Play the motion
  tap(19.5, fxTileX(3) + 36, VE.pnY + 31, 0.25);  // Ease in-out
  tap(19.75, 340, 648, 0.2);                      // select clip 2
  tap(20.0, 252, 892, 0.2);                       // Transition
  tap(20.5, trTileX(12) + 36, VE.pnY + 32, 0.25); // Reveal
  tap(21.0, trTileX(13) + 36, VE.pnY + 32, 0.25); // Blinds
  tap(21.5, trTileX(10) + 36, VE.pnY + 32, 0.3);  // Spin
  tap(22.0, 22, 717, 0.3);                        // Effects lane
  tap(22.5, fxTileX(0) + 36, VE.pnY + 70, 0.3);   // Colour pop
  tap(23.0, fxTileX(3) + 36, VE.pnY + 70, 0.3);   // Spotlight
  tap(23.5, fxTileX(4) + 36, VE.pnY + 70, 0.2);   // Outline
  tap(24.0, FX_CHIPS[3].x + FX_CHIPS[3].w / 2, VE.pnY + 20, 0.25); // Retro
  tap(24.5, fxTileX(3) + 36, VE.pnY + 70, 0.3);   // Old film
  tap(24.75, fxTileX(4) + 36, VE.pnY + 70, 0.15); // Pixelate
  tap(25.0, FX_CHIPS[5].x + FX_CHIPS[5].w / 2, VE.pnY + 20, 0.2); // Frame
  tap(25.25, fxTileX(0) + 36, VE.pnY + 70, 0.2);  // Mirror
  tap(25.5, fxTileX(1) + 36, VE.pnY + 70, 0.15);  // Kaleidoscope
  curTo(25.75, 250, 790, 0.25);
  tap(26.25, 22, 687, 0.3);                       // Voice lane: record
  tap(27.0, 216, 489, 0.3);                       // stop
  tap(27.5, NR_CHIPS[4].x + NR_CHIPS[4].w / 2, VE.pnY + 47, 0.25); // Studio
  tap(28.0, 22, 549, 0.3);                        // Music lane
  tap(28.5, 22, 687, 0.25);                       // Voice lane: text to speech
  tap(29.0, 108, 892, 0.25);                      // Captions (.srt)
  tap(29.25, 216, 489, 0.15);                     // Play

  title(16.1, 17.85, [[['Now', 16.1], ['it', 16.1], ['moves.', 16.25]]], [{ t: 16.55, icon: 'content_cut', label: 'Trim & split' }, { t: 16.95, icon: 'speed', label: 'Speed' }, { t: 17.35, icon: 'settings_backup_restore', label: 'Reverse' }]);
  title(18.1, 19.85, [[['Animate', 18.1]], [['any', 18.25], ['word.', 18.38]]], [{ t: 18.6, icon: 'timeline', label: 'Keyframes' }, { t: 19.1, icon: 'show_chart', label: 'Easing curves' }, { t: 19.35, icon: 'gesture', label: 'Motion paths' }]);
  title(20.1, 21.85, [[['15', 20.1], ['transitions.', 20.25]]], [{ t: 20.6, icon: 'video_library', label: 'Join clips and photos' }, { t: 21.1, icon: 'tune', label: 'Filters per clip' }]);
  title(22.1, 25.85, [[['23', 22.1], ['video', 22.25], ['effects.', 22.38]]], [{ t: 22.6, icon: 'person', label: 'Subject effects' }, { t: 24.1, icon: 'movie_filter', label: 'Retro looks' }, { t: 24.6, icon: 'ac_unit', label: 'Snow, hearts, confetti' }, { t: 25.1, icon: 'flip', label: 'Mirror and kaleidoscope' }]);
  title(26.1, 27.85, [[['Record', 26.1], ['a', 26.25]], [['voice-over.', 26.38]]], [{ t: 27.1, icon: 'graphic_eq', label: 'Noise reduction' }, { t: 27.6, icon: 'record_voice_over', label: 'Boost speech' }]);
  title(28.1, 29.85, [[['Music,', 28.1], ['speech,', 28.35]], [['subtitles.', 28.6]]], [{ t: 28.35, icon: 'music_note', label: 'Built-in music' }, { t: 28.6, icon: 'record_voice_over', label: 'Text to speech' }, { t: 29.1, icon: 'subtitles', label: '.srt subtitles' }]);
})();
