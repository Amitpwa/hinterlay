'use strict';
// Drawn after every scene: the Edge, the cursor and the band titles.

const LT = {};
onLoaded(L => {
  // cursor path: a chain of springs through every key, on film time (the replaced bars' keys left out), so the finger
  // carries on across the chapter joins
  const keys = CUR.keys.filter(k => !cutOut(k.t)).map(k => ({ t: filmOf(k.t), v: k.v.slice(), d: k.d / K })).sort((a, b) => a.t - b.t);
  if (keys.length) { keys.unshift({ t: -10, v: keys[0].v.slice(), d: 0.2 }); LT.cur = Track(keys); }
  CUR.onF = CUR.on.map(([a, b]) => [filmOf(a), filmOf(b)]);
  CUR.pressF = CUR.press.filter(([a]) => !cutOut(a)).map(([a, b]) => [filmOf(a), filmOf(b)]);
  CUR.overF = CUR.over.filter(([a]) => !cutOut(a)).map(([a, b, fn]) => [filmOf(a), filmOf(b), fn]);
  let ci = 0;
  for (const s of [L.edge, L.edgeTop]) {
    const dd = sv('defs', null, s), cp = sv('clipPath', { id: 'edgeClip' + ci, clipPathUnits: 'userSpaceOnUse' }, dd);
    s.__cr = sv('rect', { x: 0, y: 0, width: W, height: H }, cp); s.__cid = 'edgeClip' + (ci++);
    const gc = sv('g', null, s); s.__gc = gc;
    const g = sv('g', null, gc), gi = sv('g', null, g);
    const p = sv('path', { fill: 'none', stroke: ACC, 'stroke-linecap': 'round', 'stroke-linejoin': 'round' }, gi);
    s.__g = g; s.__gi = gi; s.__p = p;
  }
  const d = sv('defs', null, L.edge);
  LT.blur = makeBlur(d, true);
});
// the line sits under the band while the phone is in frame, above everything otherwise
// the line runs under the band and the stage while it outlines a phone whose content may pass over it (the payoff's
// head coming out of the phone, the showcase phones); on top while it strikes and underlines words
const EDGE_UNDER = t => (t >= 4.0 && t < 40.12) || inR(t) || (t >= 46.45 && t < 50.0) || inS(t);
function centroid(pts) { let x = 0, y = 0; for (const p of pts) { x += p[0]; y += p[1]; } return [x / pts.length, y / pts.length]; }
// How far p is from the line B, or null when its nearest spot lies past an open end of B: a part that is only drawn
// in or wiped away there overlaps the line itself, so it never shows as a copy.
function distToLine(p, B, closed) {
  const n = B.length, segs = closed && n > 2 ? n : n - 1;
  let m = Infinity, past = false;
  for (let i = 0; i < segs; i++) {
    const a = B[i], b = B[(i + 1) % n], dx = b[0] - a[0], dy = b[1] - a[1], L = dx * dx + dy * dy;
    const u0 = L ? ((p[0] - a[0]) * dx + (p[1] - a[1]) * dy) / L : 0, u = clamp(u0);
    const d = Math.hypot(p[0] - a[0] - u * dx, p[1] - a[1] - u * dy);
    if (d < m) { m = d; past = segs === n - 1 && ((i === 0 && u0 < 0) || (i === segs - 1 && u0 > 1)); }
  }
  return past ? null : m;
}
// How the line moves on screen around t, the camera included (the line is drawn over the camera, so the camera's own
// blur never reaches it): the shift that best carries it from t - h to t + h, which its blur follows, and how far its
// points still are from the later line after that shift (all but the farthest 5%): parts that move unlike the rest,
// which blur cannot cover (window.subframes turns that into extra subframes).
const LM_H = 1 / 360;
function lineMove(t) {
  const ta = sAt(t, -LM_H), tb = sAt(t, LM_H);
  const A = edgeAt(ta, cam(ta)), B = edgeAt(tb, cam(tb));
  if (!(A && B && A.pts.length > 1 && B.pts.length > 1)) return null;
  const step = Math.max(1, Math.floor(A.pts.length / 48)), P = [];
  for (let i = 0; i < A.pts.length; i += step) P.push(A.pts[i]);
  const resOf = (dx, dy) => {
    const d = P.map(p => distToLine([p[0] + dx, p[1] + dy], B.pts, B.closed)).filter(v => v != null).sort((x, y) => x - y);
    return d.length ? d[Math.floor(0.95 * (d.length - 1))] : 0;
  };
  // a line drawn or erased in place moves nowhere; a line carried along moves with its centre
  let best = { dx: 0, dy: 0, res: resOf(0, 0) };
  const ca = centroid(A.pts), cb = centroid(B.pts), dx = cb[0] - ca[0], dy = cb[1] - ca[1];
  if (best.res > 0.25 && Math.hypot(dx, dy) > 0.25) { const r = resOf(dx, dy); if (r < best.res) best = { dx, dy, res: r }; }
  return { vx: best.dx / (2 * LM_H), vy: best.dy / (2 * LM_H), res: best.res / (2 * LM_H) };
}
// Subframes the film blends for frame f: 3, or more where blur cannot stand in for them: a fast camera zoom (points far
// from its centre race outwards, each its own way) or a line whose parts move unlike each other (for these, enough that
// nothing moves more than 3 px between two subframes), or an svg edge a scene moves by attribute (SUBS in core.js),
// which has no blur at all (at most 1.5 px).
window.subframes = f => {
  SPD = spdAt(f / 60);
  const T = baseOf(f / 60), t = storyAt(T), zr = Math.abs(Math.log(camF(T + LM_H * SPD).z) - Math.log(camF(T - LM_H * SPD).z)) / (2 * LM_H);
  const m = lineMove(t), bare = SUBS.reduce((v, g) => Math.max(v, g(t) || 0), 0);
  const need = Math.max(Math.max((PORT ? 800 : 700) * zr, m ? m.res : 0) / 180, bare / 90);
  return Math.max(3, Math.min(24, Math.ceil(need)));
};
onLate(t => {
  if (MO.probe) return; // the line sets no styles; it is drawn once, for the frame itself
  const C = G.C || cam(t);
  const e = edgeAt(t, C);
  const top = !EDGE_UNDER(t);
  const on = top ? LY.edgeTop : LY.edge, off = top ? LY.edge : LY.edgeTop;
  off.__p.setAttribute('d', '');
  if (!e || e.pts.length < 2) { on.__p.setAttribute('d', ''); return; }
  on.__p.setAttribute('d', pathD(e.pts, e.closed));
  if (e.clip) { const [x, y, w, h] = e.clip; on.__cr.setAttribute('x', x.toFixed(1)); on.__cr.setAttribute('y', y.toFixed(1)); on.__cr.setAttribute('width', w.toFixed(1)); on.__cr.setAttribute('height', h.toFixed(1)); on.__gc.setAttribute('clip-path', `url(#${on.__cid})`); }
  else on.__gc.removeAttribute('clip-path');
  on.__p.setAttribute('stroke-width', (e.w * (PORT ? 1.0 : 1.0)).toFixed(2));
  // blur along the motion of the line when it moves fast (the same rule as the camera: sigma = speed / 360)
  const m = lineMove(t), vx = m ? m.vx : 0, vy = m ? m.vy : 0, sp = Math.hypot(vx, vy);
  if (sp > 500) {
    const c = centroid(e.pts), ang = Math.atan2(vy, vx) * 180 / Math.PI;
    LT.blur.g.setAttribute('stdDeviation', `${Math.min(e.blurMax != null ? e.blurMax : 26, sp / 360).toFixed(2)} 0`);
    on.__g.setAttribute('transform', `rotate(${ang.toFixed(2)} ${c[0].toFixed(1)} ${c[1].toFixed(1)})`);
    on.__gi.setAttribute('transform', `rotate(${(-ang).toFixed(2)} ${c[0].toFixed(1)} ${c[1].toFixed(1)})`);
    on.__g.setAttribute('filter', `url(#${LT.blur.id})`);
  } else { on.__g.removeAttribute('transform'); on.__gi.removeAttribute('transform'); on.__g.removeAttribute('filter'); }
});
onLate(t => {
  // cursor (film time; spring and fade lengths stay in story seconds, so (T - T0) * K)
  const T = filmOf(t);
  let a = 0;
  for (const [t0, t1] of CUR.onF) if (T >= t0 && T < t1 + 0.2 / K) a = Math.max(a, clamp(spr((T - t0) * K, wOf(0.22))) * (1 - expoIn(((T - t1) * K) / 0.18, 4)));
  vis(LY.cur, a > 0.01 && LT.cur);
  if (!(a > 0.01 && LT.cur)) return;
  let p = LT.cur(T);
  for (const [a0, a1, fn] of CUR.overF) if (T >= a0 && T <= a1) p = fn(t);
  const C = G.C || cam(t), s = ph2scr(p[0], p[1], C);
  let pr = 0;
  for (const [t0, t1] of CUR.pressF) if (T >= t0 - 0.02 / K && T < t1 + 0.25 / K) pr = Math.max(pr, clamp(spr((T - t0) * K, wOf(0.08))) * (1 - clamp(spr((T - t1) * K, wOf(0.18)))));
  const D = PORT ? 64 : 54;
  Object.assign(LY.cur.style, { width: D + 'px', height: D + 'px' });
  tf(LY.cur, s[0] - D / 2, s[1] - D / 2, a * (1 - 0.2 * pr));
  S(LY.cur, 'background', `rgba(17,17,17,${(0.1 + 0.16 * pr).toFixed(3)})`);
});
onLate(t => updateTitles(t, darkAt(t)));

// Speed ramps on the four full-page lines (rush in, hold on the line, regain the pace). Each adds 2 beats (1.5 s);
// the time is the story moment the line has landed. See warpAt in core.js.
warpAt(2.9);    // Put it behind.
warpAt(41.72);  // Your photos are never uploaded. (holds before the lines leave at 41.82)
warpAt(43.7);   // Just open it. (leaves at 43.8)
warpAt(48.65);  // Your words, BEHIND anything.
