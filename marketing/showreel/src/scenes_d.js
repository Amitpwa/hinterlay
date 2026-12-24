'use strict';
// Bars 21-30 (40-60 s): private, no account, reach, riser, payoff, montage, logo and end card.
// Big type on the stage (black from 40.42 s, white from 54 s). Claims come from store/listing.md
// ("Your photos and videos are never uploaded", "No account, no sign-up", the cut-out "runs on your phone");
// 178 = the countries the app is offered in on Google Play. The montage looks are the app's own
// Inspire templates (cloud/Content.kt presets: text, font, colour, size, position, stroke, perspective, look).

const MD = {};
const MD_L = !PORT;
const mdPush = (t, t0) => Math.pow(1.04, Math.max(0, t - t0) / 2);
const mdAbout = (p, s) => [(p[0] - W / 2) * s + W / 2, (p[1] - H / 2) * s + H / 2];
// a stage: full-screen container that pushes in about the centre from its own start
function mdStage(t0, t1) {
  const d = el('div', null, LY.macro);
  Object.assign(d.style, { position: 'absolute', left: '0px', top: '0px', width: W + 'px', height: H + 'px', transformOrigin: `${W / 2}px ${H / 2}px` });
  const s = { d, t0, t1, z: t => mdPush(t, t0) };
  s.upd = t => { const on = t >= t0 - 0.02 && t < t1; vis(d, on); if (on) S(d, 'transform', `scale(${s.z(t).toFixed(5)})`); return on; };
  return s;
}
const mdPt = (st, p, t) => mdAbout(p, st.z(t));
// chip on the stage: unfolds from its left edge like the band chips
function mdChip(parent, ic, label, t0, ink = '#fff', line = '#3a3a3e') {
  const e = el('div', 'tchip', parent, `${icon(ic, 30, ink)}<span>${label}</span>`);
  Object.assign(e.style, { position: 'absolute', left: '0px', top: '0px', color: ink, borderColor: line });
  const c = { e, t0, w: 0, h: 0 };
  c.place = (x, y) => { c.w = e.offsetWidth; c.h = e.offsetHeight; S(e, 'left', x.toFixed(1) + 'px'); S(e, 'top', y.toFixed(1) + 'px'); };
  c.run = (t, tOut) => {
    const en = clamp(spr(t - t0, wOf(0.38)), 0, 1.02), x = expoIn(clamp((t - tOut) / 0.2), 4), rv = clamp(en) * (1 - x);
    vis(e, t >= t0 - 0.01 && x < 1);
    S(e, 'clipPath', unfoldClip(rv, '999px'));
    S(e, 'transform', `translateX(${((1 - en) * -18).toFixed(2)}px)`);
    S(e.firstChild, 'transform', `scale(${(0.55 + 0.45 * clamp(en)).toFixed(3)})`);
  };
  return c;
}
const placeRow = (cs, cx, y, gap) => { const w = cs.reduce((a, c) => a + c.e.offsetWidth, 0) + gap * (cs.length - 1); let x = cx - w / 2; for (const c of cs) { c.place(x, y); x += c.w + gap; } };

// ---------------- bar 21: private ----------------
const P1 = MD_L ? { size: 104, x: 120, y: 420, chipY: 650 } : { size: 92, y: 270, chipY: 485 };
const P1_OUT = 41.82;
// ---------------- bar 22: no account ----------------
const NA = MD_L ? { s: 210, y1: 425, y2: 655, s2: 180, yo: 540 } : { s: 170, y1: 830, y2: 1030, s2: 150, yo: 935 };
const STRIKE = [42.5, 0.22], STRIKE2 = [42.75, 0.22], P2_OUT = 43.0, OPEN_OUT = 43.8;
// ---------------- bar 23: reach ----------------
const P3 = MD_L ? { s: 180, y: 415, hz: 560, s2: 76, y2: 668 } : { s: 290, y: 690, sb: 128, yb: 900, hz: 1032, s2: 62, y2: 1142 };
const COUNT = [44.0, 0.75], P3_OUT = 45.8;
// ---------------- bars 24-25: riser and payoff ----------------
const F1 = MD_L ? { x: 528, y: 0, w: 864, h: 1080 } : { x: 0, y: 285, w: 1080, h: 1350 };
const F0 = { x: F1.x + F1.w * 0.1, y: F1.y + F1.h * 0.1, w: F1.w * 0.8, h: F1.h * 0.8 };
const PAY_T = 48.0, GROW = [47.75, 0.25];
const frameAt = t => { const e = expoInOut((t - GROW[0]) / GROW[1], 4); return { x: lerp(F0.x, F1.x, e), y: lerp(F0.y, F1.y, e), w: lerp(F0.w, F1.w, e), h: lerp(F0.h, F1.h, e) }; };
const drift = t => easeIO(clamp((t - 48.45) / 1.05));
const BEH = MD_L ? { size: 390, base: 0.38 } : { size: 256, base: 0.35 };
// ---------------- bars 26-27: montage (8 of the app's Inspire templates) ----------------
const LOOKS8 = [
  { n: 'boss', text: 'BOSS MODE', font: 'Archivo Black', color: '#111111', y: 0.19, size: 0.26 },
  { n: 'campus', text: 'CAMPUS LIFE', font: 'Luckiest Guy', color: '#14213D', y: 0.46, size: 0.21 },
  { n: 'lol', text: 'PLOT TWIST', font: 'Bangers', color: '#FF4081', stroke: 0.04, strokeColor: '#FFFFFF', y: 0.16, size: 0.24 },
  { n: 'soft', text: 'SOFT LIFE', font: 'Abril Fatface', color: '#FFFFFF', ls: 0.06, y: 0.16, size: 0.2 },
  { n: 'slow', text: 'SLOW MORNINGS', font: 'Yeseva One', color: '#2B2B2B', persp: 'WALL_R', y: 0.2, size: 0.14 },
  { n: 'chill', text: 'OUT OF OFFICE', font: 'Alfa Slab One', color: '#F5F0E6', stroke: 0.04, strokeColor: '#1E4D2B', y: 0.11, size: 0.13 },
  { n: 'dnd', text: 'DO NOT DISTURB', font: 'Bebas Neue', color: '#FFFFFF', ls: 0.06, y: 0.2, size: 0.145, look: 'Cinema' },
  { n: 'wfh', text: 'WORK FROM HAPPY', font: 'Bowlby One', color: '#FFB703', stroke: 0.035, strokeColor: '#1D1D1D', persp: 'FLOOR', y: 0.885, size: 0.12 },
];
const MT0 = 50.0, MDT = 0.5, MWD = 0.3, WHITE_T = [53.75, 0.25];
const mDir = i => (i % 2 === 0 ? 1 : -1);
const wipeU = (i, t) => expoInOut((t - (MT0 + i * MDT)) / MWD, 3);
// the wipes run across the frame in landscape and down/up it in portrait (where the frame fills the width),
// so the line always stays on screen and the last wipe leaves it on a frame edge inside the picture
const MA0 = MD_L ? F1.x : F1.y, MAL = MD_L ? F1.w : F1.h;
function montageX(t) { // stage position of the wipe line: x in landscape, y in portrait
  let x = MA0;
  for (let i = 0; i < LOOKS8.length; i++) { if (t < MT0 + i * MDT) break; const u = wipeU(i, t); x = mDir(i) > 0 ? MA0 + u * MAL : MA0 + MAL - u * MAL; }
  return x;
}
// ---------------- bars 28-30: logo and end card ----------------
const LG0 = MD_L ? { T: 400, tx: 760, ty: 150, hy: 690, hs: 150, gy: 815, gs: 62 } : { T: 440, tx: 320, ty: 520, hy: 1110, hs: 160, gy: 1240, gs: 64 };
const LG1 = MD_L ? { s: 0.64, dx: -400, dy: -140.4 } : { s: 0.6, dx: 0, dy: -506 };
const QRB = MD_L ? { x: 1190, y: 150, s: 500, capY: 714 } : { x: 260, y: 860, s: 560, capY: 1492 };
const ENDP = MD_L ? { pillX: 560, pillY: 645, pillH: 92, pillF: 38, byY: 868, byS: 32 } : { pillX: 540, pillY: 690, pillH: 96, pillF: 40, byY: 1640, byS: 34 };
const LOGO_T = 54.0, MOVE_T = 56.0, QR_SWEEP = [56.1, 0.38];
const moveE = t => clamp(spr(t - MOVE_T, wOf(0.5)), 0, 1.02);
// group transform: logo + wordmark + tagline move together to the end-card column
function grpMap(p, t) {
  const e = moveE(t), s = lerp(1, LG1.s, e);
  return [W / 2 + LG1.dx * e + (p[0] - W / 2) * s, H / 2 + LG1.dy * e + (p[1] - H / 2) * s];
}
const logoPt = (u, v, t) => mdPt(MD.s6, grpMap([LG0.tx + (u / 108) * LG0.T, LG0.ty + (v / 108) * LG0.T], t), t);
// the logo builds by svg attributes, which the motion pass cannot blur (icon units): the H rises from behind the ridge,
// the peak fills below it, the tile grows out of the ridge. The film takes subframes for them (SUBS).
const lgRise = t => 40 * (1 - clamp(spr(t - 54.25, wOf(0.4)), 0, 1.02));
const lgPeakH = t => 44 * clamp(spr(t - 54.5, wOf(0.35)));
const lgTileR = t => 92 * clamp(spr(t - 54.75, wOf(0.4)));
subSpeed(t => t < 54.2 || t > 55.6 ? 0 : ptsSpeed(tt => [logoPt(54, 20 + lgRise(tt), tt), logoPt(54, 44 + lgPeakH(tt), tt), logoPt(51 + lgTileR(tt), 60, tt)], t));
const H_PATH = 'M31,27h11v17h24v-17h11v46h-11v-19h-24v19h-11z', PEAK = 'M16,86L39,57L49,67L63,45L92,86Z', FACET = 'M63,45L92,86L70,86L58,62Z';

onBuild(() => {
  // bar 21
  MD.s1 = mdStage(40.0, 42.0);
  MD.p1a = bigLine(MD.s1.d, [['Your', 40.5], ['photos', 40.62], ['are', 40.75]], { size: P1.size, color: '#fff' });
  MD.p1b = bigLine(MD.s1.d, [['never', 41.0], ['uploaded.', 41.12]], { size: P1.size, color: '#fff' });
  MD.p1c = [mdChip(MD.s1.d, 'cloud_off', 'No uploads', 41.25), mdChip(MD.s1.d, 'smartphone', 'Runs on your phone', 41.5)];
  // photo, video and voice icons inside the phone's outline (in the world, so they ride the camera)
  MD.ic = el('div', null, LY.world);
  Object.assign(MD.ic.style, { position: 'absolute', left: '0px', top: '0px', width: PH.bw + 'px', height: PH.bh + 'px', transformOrigin: '0 0' });
  tf(MD.ic, PH.cx - (PH.bw * PH.s) / 2, PH.cy - (PH.bh * PH.s) / 2, PH.s);
  MD.icons = [['image', 'Photos', 40.75], ['movie', 'Videos', 40.87], ['mic', 'Voice', 41.0]].map(([ic, lab, t0], i) => {
    const m = bx(MD.ic, PH.bez + 86, PH.bez + 175 + i * 210, 260, 190, ''); m.style.overflow = 'hidden';
    const inner = el('div', null, m, `${icon(ic, 112, '#fff')}<div style="font-size:32px;font-weight:550;color:#fff;margin-top:6px">${lab}</div>`);
    inner.style.textAlign = 'center';
    return { inner, t0 };
  });
  // bar 22
  MD.s2 = mdStage(42.0, 44.0);
  const mk = (w, t0, col) => bigLine(MD.s2.d, [[w, t0]], { size: NA.s, color: col });
  MD.acc = mk('Account', 42.0, '#fff'); MD.accG = mk('Account', 42.0, '#55555b');
  MD.sgn = mk('Sign-up', 42.25, '#fff'); MD.sgnG = mk('Sign-up', 42.25, '#55555b');
  for (const L of [MD.accG, MD.sgnG]) { // the grey copy carries its own scar, so it leaves with the word
    const i = L.ws[0].i; i.style.position = 'relative';
    const sc = el('span', null, i); Object.assign(sc.style, { position: 'absolute', left: '-0.05em', right: '-0.05em', top: '0.56em', height: '6.5px', marginTop: '-3.25px', borderRadius: '4px', background: '#55555b' });
  }
  MD.open = bigLine(MD.s2.d, [['Just', 43.17], ['open', 43.29], ['it.', 43.41]], { size: NA.s2, color: '#fff' });
  // bar 23
  MD.s3 = mdStage(44.0, 46.0);
  if (MD_L) MD.n178 = bigLine(MD.s3.d, [['178', COUNT[0]], ['countries', 44.25]], { size: P3.s, color: '#fff' });
  else { MD.n178 = bigLine(MD.s3.d, [['178', COUNT[0]]], { size: P3.s, color: '#fff' }); MD.n178b = bigLine(MD.s3.d, [['countries', 44.25]], { size: P3.sb, color: '#fff' }); }
  Object.assign(MD.n178.ws[0].i.style, { fontVariantNumeric: 'tabular-nums', textAlign: 'right' });
  MD.dev = bigLine(MD.s3.d, [['Free', 45.0], ['on', 45.12], ['Google', 45.25], ['Play.', 45.37]], { size: P3.s2, color: '#fff', weight: 600, ls: -0.03 });
  // bars 24-25: the photo frame, the words behind her, her cut-out in front
  MD.s4 = mdStage(46.0, 50.3);
  MD.yw = MD_L
    ? [bigLine(MD.s4.d, [['Your', 46.0]], { size: 140, color: '#fff' }), bigLine(MD.s4.d, [['words,', 46.12]], { size: 140, color: '#fff' })]
    : [bigLine(MD.s4.d, [['Your', 46.0], ['words,', 46.12]], { size: 120, color: '#fff' })];
  MD.fr = el('div', null, MD.s4.d);
  Object.assign(MD.fr.style, { position: 'absolute', left: F1.x + 'px', top: F1.y + 'px', width: F1.w + 'px', height: F1.h + 'px', transformOrigin: '0 0' });
  MD.plW = bx(MD.fr, 0, 0, F1.w, F1.h, ''); MD.plW.style.overflow = 'hidden';
  MD.plate = el('canvas', 'abs', MD.plW); MD.plate.width = 1080; MD.plate.height = 1350;
  Object.assign(MD.plate.style, { left: '0px', top: '0px', width: F1.w + 'px', height: F1.h + 'px', transformOrigin: '50% 50%' });
  MD.beh = bigLine(MD.fr, [['BEHIND', PAY_T - 0.04, true]], { size: BEH.size, weight: 800, ls: -0.05, dIn: 0.3 });
  MD.fgW = bx(MD.fr, 0, 0, F1.w, F1.h, '');
  MD.fg = el('img', 'abs', MD.fgW); MD.fg.src = IMG.fg('flip');
  Object.assign(MD.fg.style, { left: '0px', top: '0px', width: F1.w + 'px', height: F1.h + 'px' });
  MD.any = bigLine(MD.s4.d, [['anything.', 48.25]], { size: MD_L ? 88 : 120, color: '#fff' });
  MD.flipBg = el('img', null, document.body); MD.flipBg.src = IMG.bg('flip'); Object.assign(MD.flipBg.style, { position: 'absolute', left: '-10px', top: '-10px', width: '1px', height: '1px', opacity: '0' });
  // bars 26-27
  MD.s5 = mdStage(MT0, 54.02);
  MD.looks = LOOKS8.map(L => {
    const d = bx(MD.s5.d, F1.x, F1.y, F1.w, F1.h, ''); d.style.overflow = 'hidden';
    d.comp = composite(d, { fit: 0.94, photo: L.n, w: F1.w, h: F1.h, text: L.text, font: L.font, color: L.color, size: L.size, y: L.y, ls: L.ls || 0, stroke: L.stroke, strokeColor: L.strokeColor, persp: L.persp, look: L.look });
    return d;
  });
  MD.white = bx(MD.s5.d, -60, -60, W + 120, H + 120, ''); MD.white.style.background = '#fff';
  // bars 28-30
  MD.s6 = mdStage(LOGO_T, 61);
  MD.grp = el('div', null, MD.s6.d);
  Object.assign(MD.grp.style, { position: 'absolute', left: '0px', top: '0px', width: W + 'px', height: H + 'px', transformOrigin: `${W / 2}px ${H / 2}px` });
  const lg = sv('svg', { viewBox: '0 0 108 108', width: LG0.T, height: LG0.T, style: `position:absolute;left:${LG0.tx}px;top:${LG0.ty}px;overflow:visible` }, MD.grp);
  const d = sv('defs', null, lg);
  sv('rect', { width: 108, height: 108, rx: 24 }, sv('clipPath', { id: 'lgTile' }, d));
  sv('path', { d: 'M0,0L108,0L108,86L92,86L63,45L49,67L39,57L16,86L0,86Z' }, sv('clipPath', { id: 'lgAbove' }, d));
  MD.lgGrow = sv('circle', { cx: 51, cy: 60, r: 0 }, sv('clipPath', { id: 'lgGrow' }, d));
  MD.lgPeak = sv('rect', { x: 0, y: 44, width: 108, height: 0 }, sv('clipPath', { id: 'lgPeak' }, d));
  const gt = sv('g', { 'clip-path': 'url(#lgTile)' }, lg);
  const tile = sv('g', { 'clip-path': 'url(#lgGrow)' }, gt);
  sv('rect', { width: 108, height: 108, fill: '#0B0B0B' }, tile);
  const dots = sv('g', { fill: '#fff', 'fill-opacity': 0.08 }, tile);
  [[12, 16, 1.6], [28, 16, 1.2], [44, 16, 0.9], [20, 28, 1.4], [36, 28, 1], [12, 40, 1.1], [92, 18, 1.6], [78, 12, 1.1], [86, 30, 1.3]].forEach(([cx, cy, r]) => sv('circle', { cx, cy, r }, dots));
  const above = sv('g', { 'clip-path': 'url(#lgAbove)' }, gt);
  MD.hInk = sv('path', { d: H_PATH, fill: '#111' }, above);
  MD.hWhite = sv('path', { d: H_PATH, fill: '#fff' }, sv('g', { 'clip-path': 'url(#lgGrow)' }, above));
  const peak = sv('g', { 'clip-path': 'url(#lgPeak)' }, gt);
  sv('path', { d: PEAK, fill: '#232323' }, peak);
  sv('path', { d: FACET, fill: '#fff', 'fill-opacity': 0.15 }, peak);
  MD.ridgeW = sv('path', { d: 'M39,57L49,67L63,45', fill: 'none', stroke: '#fff', 'stroke-width': 1.2, 'stroke-linecap': 'round', 'stroke-linejoin': 'round' }, gt);
  MD.hint = bigLine(MD.grp, [['Hinterlay', 55.0]], { size: LG0.hs, color: INK, weight: 650 });
  MD.tag = bigLine(MD.grp, [['Put', 55.5], ['your', 55.56], ['words', 55.62], ['behind', 55.68, true], ['anything.', 55.75]], { size: LG0.gs, color: INK, weight: 550, ls: -0.02 });
  // QR to the Play listing, swept in by the line
  const n = QR.size;
  MD.qr = sv('svg', { viewBox: `0 0 ${n} ${n}`, width: QRB.s, height: QRB.s, 'shape-rendering': 'crispEdges', style: `position:absolute;left:${QRB.x}px;top:${QRB.y}px` }, MD.s6.d);
  let dq = '';
  QR.rows.forEach((row, y) => { for (let x = 0; x < n; x++) if (row[x] === '1') { let k = x; while (k < n && row[k] === '1') k++; dq += `M${x},${y}h${k - x}v1h${x - k}z`; x = k - 1; } });
  sv('path', { d: dq, fill: '#000' }, MD.qr);
  MD.scan = bigLine(MD.s6.d, [['Scan', 57.0], ['to', 57.06], ['download', 57.12]], { size: MD_L ? 36 : 40, color: '#55555b', weight: 550, ls: -0.01 });
  MD.pill = bx(MD.s6.d, 0, 0, null, ENDP.pillH, '');
  Object.assign(MD.pill.style, { background: '#111', borderRadius: '999px', padding: `0 ${MD_L ? 40 : 46}px`, display: 'flex', alignItems: 'center', overflow: 'hidden', whiteSpace: 'nowrap' });
  MD.pillT = el('span', null, MD.pill, 'Free on Google Play');
  Object.assign(MD.pillT.style, { display: 'inline-block', color: '#fff', fontSize: ENDP.pillF + 'px', fontWeight: '600', letterSpacing: '-0.01em' });
  MD.by = bigLine(MD.s6.d, [['Made', 58.0], ['in', 58.05], ['love', 58.1], ['with', 58.15], ['Hinterlay.', 58.2], ['By', 58.3], ['Ashutosh', 58.36], ['Pandey.', 58.42]], { size: ENDP.byS, color: '#5f6068', weight: 500, ls: -0.01 });
});

onLoaded(() => {
  if (MD_L) {
    MD.p1a.place(P1.x, P1.y, 'l'); MD.p1b.place(P1.x, P1.y + P1.size * 1.08, 'l');
    MD.p1c[0].place(P1.x, P1.chipY); MD.p1c[1].place(P1.x + MD.p1c[0].w + 14, P1.chipY);
  } else {
    MD.p1a.place(540, P1.y); MD.p1b.place(540, P1.y + P1.size * 1.08); placeRow(MD.p1c, 540, P1.chipY, 12);
  }
  const cx = W / 2;
  for (const [L, y] of [[MD.acc, NA.y1], [MD.accG, NA.y1], [MD.sgn, NA.y2], [MD.sgnG, NA.y2], [MD.open, NA.yo]]) L.place(cx, y);
  if (MD_L) MD.n178.place(cx, P3.y); else { MD.n178.place(cx, P3.y); MD.n178b.place(cx, P3.yb); }
  MD.n178.ws[0].i.style.minWidth = MD.n178.ws[0].i.offsetWidth + 'px';
  MD.dev.place(cx, P3.y2);
  if (MD_L) { MD.yw[0].place(90, 430, 'l'); MD.yw[1].place(90, 430 + 140 * 1.02, 'l'); } else MD.yw[0].place(cx, 300);
  MD.beh.place(F1.w / 2, BEH.base * F1.h - 0.345 * BEH.size);
  if (MD_L) MD.any.place(1410, 930, 'l'); else MD.any.place(cx, 1760);
  MD.plate.getContext('2d').drawImage(plateOf(MD.flipBg, MD.fg), 0, 0);
  MD.looks.forEach(d => d.comp.set());
  MD.hint.place(cx, LG0.hy); MD.tag.place(cx, LG0.gy);
  MD.scan.place(QRB.x + QRB.s / 2, QRB.capY);
  const pw = MD.pill.offsetWidth; S(MD.pill, 'left', (ENDP.pillX - pw / 2).toFixed(1) + 'px'); S(MD.pill, 'top', ENDP.pillY + 'px'); MD.pillW = pw;
  MD.by.place(MD_L ? ENDP.pillX : cx, ENDP.byY);
  // "behind" in the tagline, in group coordinates (for the closing underline)
  const w = MD.tag.ws[3].m; MD.behBox = { x: MD.tag.x + w.offsetLeft, y: MD.tag.y + w.offsetTop, w: w.offsetWidth, h: w.offsetHeight };
});

onSeek(t => {
  // bar 21
  if (MD.s1.upd(t)) {
    MD.p1a.run(t, P1_OUT - 0.07, -1); MD.p1b.run(t, P1_OUT - 0.03, -1);
    MD.p1c.forEach(c => c.run(t, P1_OUT + 0.04));
  }
  vis(MD.ic, t >= 40.7 && t < 42.05);
  if (t >= 40.7 && t < 42.05) for (const k of MD.icons) {
    const e = clamp(spr(t - k.t0, wOf(0.4)), 0, 1.02), x = expoIn(clamp((t - 41.8) / 0.2), 4);
    S(k.inner, 'transform', `translateY(${((1 - e) * 130 - x * 130).toFixed(2)}%)`); // rise in, rise away: never a sliver in the mask
  }
  // the screen closes towards its middle once the stage is black (the line keeps the phone's outline)
  if (t >= 40.42 && t < 40.7) { const a = 50 * expoIn(clamp((t - 40.42) / 0.26), 3); S(G.ph.body, 'clipPath', `inset(${a.toFixed(2)}% 0 ${a.toFixed(2)}% 0 round 60px)`); }
  // bar 22
  if (MD.s2.upd(t)) {
    for (const L of [MD.acc, MD.accG, MD.sgn, MD.sgnG]) L.run(t, P2_OUT, 1, 0.17);
    MD.open.run(t, OPEN_OUT, -1);
    const a = strikeLocal(MD.acc), b = strikeLocal(MD.sgn);
    const h1 = t < STRIKE[0] ? 0 : lerp(0.04, 1, clamp(spr(t - STRIKE[0], wOf(STRIKE[1]))));
    greyTo(MD.accG, lerp(a[0][0], a[1][0], h1));
    greyTo(MD.sgnG, lerp(b[0][0], b[1][0], travelHead(a, b, (t - STRIKE2[0]) / STRIKE2[1])));
  }
  // bar 23
  if (MD.s3.upd(t)) {
    MD.n178.run(t, P3_OUT, -1); if (MD.n178b) MD.n178b.run(t, P3_OUT + 0.03, -1);
    MD.dev.run(t, P3_OUT + 0.05, -1);
    const n = Math.round(178 * expoOut(clamp((t - COUNT[0]) / COUNT[1]), 4));
    const s = String(n).padStart(3, '\u2007');
    if (MD.n178.ws[0].i.textContent !== s) MD.n178.ws[0].i.textContent = s;
  }
  // bars 24-25
  if (MD.s4.upd(t)) {
    for (const L of MD.yw) L.run(t, 47.68, -1);
    const f = frameAt(t), k = f.w / F1.w;
    S(MD.fr, 'transform', `translate(${(f.x - F1.x).toFixed(2)}px,${(f.y - F1.y).toFixed(2)}px) scale(${k.toFixed(5)})`);
    const e = expoOut(clamp((t - 46.5) / 0.36), 5), a = ((1 - e) * 50).toFixed(2);
    const cl = e < 1 ? `inset(${a}% ${a}% ${a}% ${a}%)` : 'none';
    vis(MD.plW, t >= 46.5); vis(MD.fgW, t >= 46.5); S(MD.plW, 'clipPath', cl); S(MD.fgW, 'clipPath', cl);
    const dr = drift(t);
    S(MD.plate, 'transform', `translateX(${(-7 * dr).toFixed(2)}px) scale(1.03)`);
    S(MD.fg, 'transform', `translateX(${(9 * dr).toFixed(2)}px)`);
    MD.beh.run(t, 49.7, -1);
    S(MD.beh.root, 'transform', `translateX(${(1 * dr).toFixed(2)}px)`);
    MD.any.run(t, 49.72, 1);
    vis(MD.fr, t < MT0 + MWD + 0.02);
  }
  // bars 26-27
  if (MD.s5.upd(t)) {
    MD.looks.forEach((d, i) => {
      const ti = MT0 + i * MDT, on = t >= ti && (i === LOOKS8.length - 1 || t < ti + MDT + MWD + 0.02);
      vis(d, on); if (!on) return;
      const u = wipeU(i, t), r = ((1 - u) * MAL).toFixed(1);
      S(d, 'clipPath', u >= 1 ? 'none' : MD_L ? (mDir(i) > 0 ? `inset(0 ${r}px 0 0)` : `inset(0 0 0 ${r}px)`) : (mDir(i) > 0 ? `inset(0 0 ${r}px 0)` : `inset(${r}px 0 0 0)`));
    });
    // the white stage opens out of the line, both ways
    const on = t >= WHITE_T[0];
    vis(MD.white, on);
    if (on) {
      const e = expoInOut((t - WHITE_T[0]) / WHITE_T[1], 4), p = montageX(t) + 60, n = (MD_L ? W : H) + 120;
      const g = e * (Math.max(p, n - p) + 20), a = Math.max(0, p - g).toFixed(1), b = Math.max(0, n - (p + g)).toFixed(1);
      S(MD.white, 'clipPath', MD_L ? `inset(0 ${b}px 0 ${a}px)` : `inset(${a}px 0 ${b}px 0)`);
    }
  }
  // bars 28-30
  if (MD.s6.upd(t)) {
    const e = moveE(t), s = lerp(1, LG1.s, e);
    S(MD.grp, 'transform', `translate(${(LG1.dx * e).toFixed(2)}px,${(LG1.dy * e).toFixed(2)}px) scale(${s.toFixed(5)})`);
    // the H rises from behind the ridge, the peak fills below it, the tile grows out of the ridge
    const hy = lgRise(t);
    MD.hInk.setAttribute('transform', `translate(0,${hy.toFixed(3)})`); MD.hWhite.setAttribute('transform', `translate(0,${hy.toFixed(3)})`);
    MD.lgPeak.setAttribute('height', lgPeakH(t).toFixed(3));
    MD.lgGrow.setAttribute('r', lgTileR(t).toFixed(3));
    MD.hint.run(t); MD.tag.run(t);
    const qx = qrLineX(t);
    vis(MD.qr, t >= QR_SWEEP[0]);
    S(MD.qr, 'clipPath', `inset(0 ${Math.max(0, QRB.x + QRB.s - qx).toFixed(1)}px 0 0)`);
    MD.scan.run(t); MD.by.run(t);
    const pe = clamp(spr(t - 56.5, wOf(0.38)), 0, 1.02), pa = ((1 - clamp(pe)) * 50).toFixed(2);
    vis(MD.pill, t >= 56.5);
    S(MD.pill, 'clipPath', `inset(0 ${pa}% 0 ${pa}% round 999px)`);
    S(MD.pillT, 'transform', `translateY(${((1 - clamp(spr(t - 56.62, wOf(0.4)), 0, 1.02)) * 120).toFixed(2)}%)`);
  }
});
// strike-through of a placed line, in stage coordinates
function strikeLocal(L) { const pad = 0.05 * L.o.size, y = L.y + L.h * 0.56; return [[L.x - pad, y], [L.x + L.w + pad, y]]; }
// head of a 'travel' from segment a into segment b (same maths as the Edge engine), as a fraction along b
function travelHead(a, b, u) {
  if (u <= 0) return 0;
  const La = Math.hypot(a[1][0] - a[0][0], a[1][1] - a[0][1]), Lb = Math.hypot(b[1][0] - b[0][0], b[1][1] - b[0][1]), Lc = Math.hypot(b[0][0] - a[1][0], b[0][1] - a[1][1]);
  const tot = La + Lb + Lc, fa = La / tot, fb = (La + Lc) / tot, head = lerp(fa, 1, expoOut(clamp(u), 5));
  return clamp((head - fb) / (1 - fb));
}
// grey copy of a struck word shows only where the line has passed
function greyTo(L, x) {
  const r = L.x + L.w + 0.06 * L.o.size - x;
  if (r <= 0) S(L.root, 'clipPath', 'none'); else S(L.root, 'clipPath', `inset(-30% ${r.toFixed(1)}px -30% -10%)`);
}
const qrLineX = t => QRB.x + QRB.s * expoInOut((t - QR_SWEEP[0]) / QR_SWEEP[1], 4);

// ---------------- the line, the camera ----------------
(function choreographyD() {
  camKey(40.0, frameRect(-70, -50, 502, 1010, 0.92), 0.6);
  const seg = (st, a, b) => t => ({ pts: [mdPt(st, a, t), mdPt(st, b, t)], closed: false });
  const phOutline = (t, C) => ({ pts: mapPts(rectPts(-PH.bez - 6, -PH.bez - 6, PH.sw + 2 * PH.bez + 12, PH.sh + 2 * PH.bez + 12, 66), (u, v) => ph2scr(u, v, C)), closed: true });
  edgeKey(40.0, 'travel', phOutline, 0.38);
  // bar 22: a dash waits at the start of "Account", strikes it, runs on to strike "Sign-up", then lays the underline
  edgeKey(42.0, 'travel', t => { const s = strikeLocal(MD.acc); return seg(MD.s2, s[0], [lerp(s[0][0], s[1][0], 0.04), s[0][1]])(t); }, 0.36);
  edgeKey(STRIKE[0], 'morph', t => { const s = strikeLocal(MD.acc); return seg(MD.s2, s[0], s[1])(t); }, STRIKE[1]);
  edgeKey(STRIKE2[0], 'travel', t => { const s = strikeLocal(MD.sgn); return seg(MD.s2, s[0], s[1])(t); }, STRIKE2[1]);
  const openLine = t => { const L = MD.open, y = L.y + L.h * 0.99; return seg(MD.s2, [L.x, y], [L.x + L.w, y])(t); };
  edgeKey(42.98, 'travel', openLine, 0.3);
  // bar 23: the underline stretches into a horizon past both edges
  edgeKey(44.0, 'morph', t => seg(MD.s3, [-80, P3.hz], [W + 80, P3.hz])(t), 0.45);
  // bars 24-25: horizon -> photo frame -> her outline
  const frameOpen = t => {
    const a = expoInOut((t - 45.9) / 0.3, 4), b = expoInOut((t - 46.04) / 0.32, 4), f = frameAt(t);
    const x0 = lerp(-80, f.x, a), x1 = lerp(W + 80, f.x + f.w, a), yc = lerp(P3.hz, f.y + f.h / 2, b), hh = (f.h / 2) * b;
    return { pts: mapPts(rectPts(x0, yc - hh, x1 - x0, 2 * hh, 0), (x, y) => mdPt(MD.s4, [x, y], t)), closed: true };
  };
  edgeKey(45.9, 'morph', frameOpen, 0.03);
  const her = t => { const f = frameAt(t), dx = 9 * drift(t) * (f.w / F1.w); return { pts: CONTOURS.flip.map(([u, v]) => mdPt(MD.s4, [f.x + dx + u * f.w, f.y + v * f.h], t)), closed: true }; };
  edgeKey(47.0, 'travel', her, 0.4);
  // bars 26-27: she lets go of the line; it becomes the wipe edge for every look, then opens the white stage
  const mLine = t => { const p = montageX(t); return MD_L ? seg(MD.s5, [p, -60], [p, H + 60])(t) : seg(MD.s5, [-60, p], [W + 60, p])(t); };
  edgeKey(49.5, 'travel', mLine, 0.32);
  // bar 28: it folds into the ridge of the logo
  edgeKey(LOGO_T, 'morph', t => ({ pts: [logoPt(39, 57, t), logoPt(49, 67, t), logoPt(63, 45, t)], closed: false }), 0.45, { w: 7 });
  // bars 29-30: it lifts off (the white ridge stays), sweeps the QR in, and ends under "behind"
  // the sweep runs top to bottom in landscape, bottom to top in portrait, so the next move never crosses the code
  edgeKey(MOVE_T, 'travel', t => { const a = [qrLineX(t), QRB.y - 26], b = [qrLineX(t), QRB.y + QRB.s + 26]; return MD_L ? seg(MD.s6, a, b)(t) : seg(MD.s6, b, a)(t); }, 0.24, { w: 6.5 });
  const pillRing = t => { const x = ENDP.pillX - MD.pillW / 2 - 10, y = ENDP.pillY - 10, w = MD.pillW + 20, h = ENDP.pillH + 20; return { pts: mapPts(rectPts(x, y, w, h, h / 2), (a, b) => mdPt(MD.s6, [a, b], t)), closed: true }; };
  edgeKey(56.5, 'travel', pillRing, 0.34, { w: 5 });
  edgeKey(57.5, 'travel', t => { const b = MD.behBox, y = b.y + b.h * 0.86; return { pts: [mdPt(MD.s6, grpMap([b.x + 0.06 * LG0.gs, y], t), t), mdPt(MD.s6, grpMap([b.x + b.w - 0.06 * LG0.gs, y], t), t)], closed: false }; }, 0.36, { w: 5 });
})();
