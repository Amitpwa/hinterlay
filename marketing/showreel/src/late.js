'use strict';
// Drawn after every scene: the Edge, the cursor and the band titles.

const LT = {};
onLoaded(L => {
  // cursor path: a chain of springs through every key
  const keys = CUR.keys.slice().sort((a, b) => a.t - b.t).map(k => ({ t: k.t, v: k.v.slice(), d: k.d }));
  if (keys.length) { keys.unshift({ t: -10, v: keys[0].v.slice(), d: 0.2 }); LT.cur = Track(keys); }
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
const EDGE_UNDER = t => t >= 4.0 && t < 40.12;
function centroid(pts) { let x = 0, y = 0; for (const p of pts) { x += p[0]; y += p[1]; } return [x / pts.length, y / pts.length]; }
onLate(t => {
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
  // blur along the motion of the line when it moves fast
  const dt = 1 / 240, a = edgeAt(t - dt, G.C), b = edgeAt(t + dt, G.C);
  let vx = 0, vy = 0;
  if (a && b && a.pts.length > 1 && b.pts.length > 1) { const ca = centroid(a.pts), cb = centroid(b.pts); vx = (cb[0] - ca[0]) / (2 * dt); vy = (cb[1] - ca[1]) / (2 * dt); }
  const sp = Math.hypot(vx, vy);
  if (sp > 500) {
    const c = centroid(e.pts), ang = Math.atan2(vy, vx) * 180 / Math.PI;
    LT.blur.g.setAttribute('stdDeviation', `${Math.min(e.blurMax != null ? e.blurMax : 14, sp / 360).toFixed(2)} 0`);
    on.__g.setAttribute('transform', `rotate(${ang.toFixed(2)} ${c[0].toFixed(1)} ${c[1].toFixed(1)})`);
    on.__gi.setAttribute('transform', `rotate(${(-ang).toFixed(2)} ${c[0].toFixed(1)} ${c[1].toFixed(1)})`);
    on.__g.setAttribute('filter', `url(#${LT.blur.id})`);
  } else { on.__g.removeAttribute('transform'); on.__gi.removeAttribute('transform'); on.__g.removeAttribute('filter'); }
});
onLate(t => {
  // cursor
  let a = 0;
  for (const [t0, t1] of CUR.on) if (t >= t0 && t < t1 + 0.2) a = Math.max(a, clamp(spr(t - t0, wOf(0.22))) * (1 - expoIn((t - t1) / 0.18, 4)));
  vis(LY.cur, a > 0.01 && LT.cur);
  if (!(a > 0.01 && LT.cur)) return;
  let p = LT.cur(t);
  for (const [a0, a1, fn] of CUR.over) if (t >= a0 && t <= a1) p = fn(t);
  const C = G.C || cam(t), s = ph2scr(p[0], p[1], C);
  let pr = 0;
  for (const [t0, t1] of CUR.press) if (t >= t0 - 0.02 && t < t1 + 0.25) pr = Math.max(pr, clamp(spr(t - t0, wOf(0.08))) * (1 - clamp(spr(t - t1, wOf(0.18)))));
  const D = PORT ? 64 : 54;
  Object.assign(LY.cur.style, { width: D + 'px', height: D + 'px' });
  tf(LY.cur, s[0] - D / 2, s[1] - D / 2, a * (1 - 0.2 * pr));
  S(LY.cur, 'background', `rgba(17,17,17,${(0.1 + 0.16 * pr).toFixed(3)})`);
});
onLate(t => updateTitles(t, darkAt(t)));
