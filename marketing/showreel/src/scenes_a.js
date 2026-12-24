'use strict';
// Bars 1-8: hook, "Put it behind", and the photo editor chapter (type, fonts, 3D, shape, Inspire, tools).

const G = {}; // shared handles
const DARK = [[0, true], [4.1, false], [40.42, true], [54.0, false]];
const darkAt = t => step(DARK, t, true);

// ---------- photo editor geometry (dp on the 432 x 960 screen) ----------
const PE = {
  ph: { x: 55, y: 136, w: 322, h: 402 },
  pills: [['crop', 'Crop', 17, 82], ['auto_fix_high', 'Smooth', 106, 100], ['photo_filter', 'Tools', 213, 88], ['view_in_ar', '3D', 308, 66]],
  pillY: 148, pillH: 35,
  magic: [151, 492, 130, 42],
  tabX: i => 6 + 84 * i, tabY: 642,
};
const TABS = [['text_fields', 'Text'], ['font_download', 'Font'], ['tune', 'Style'], ['palette', 'Color'], ['auto_awesome', 'Effects'], ['gesture', 'Shape'], ['brush', 'Erase'], ['layers', 'Layer']];
const FONT_SEQ = ['Sans', 'Anton', 'Bebas Neue', 'Bangers', 'Pacifico', 'Monoton', 'Press Start 2P', 'Archivo Black', 'Bowlby One', 'Lilita One', 'Sigmar One'];
const FONT_T = [6.25, 6.5, 6.75, 7.0, 7.25, 7.5, 7.75];
const MATS = [['Flat', null], ['Silver balloon', 'silver'], ['Gold balloon', 'gold'], ['Rose balloon', 'rose'], ['Chrome', 'chrome'], ['Ice', 'ice'], ['Holo', 'holo']];
const TYPED = 'BOSS MODE', TYPE_T0 = 4.5, TYPE_DT = 0.125;
const typedAt = t => TYPED.slice(0, clamp(Math.floor((t - TYPE_T0) / TYPE_DT) + 1, 0, TYPED.length));
// wipes on the canvas photo: [t, dir (+1 = left to right), d]
const SWEEPS = [[8.5, 1, 0.2], [9.0, -1, 0.2], [9.25, 1, 0.18], [9.5, -1, 0.2], [10.0, 1, 0.2], [14.5, -1, 0.2], [14.75, 1, 0.2], [15.0, -1, 0.2], [15.25, 1, 0.2]];
function sweepX(t) { // canvas-relative x (0..1) of the wipe edge
  let x = 0;
  for (const [t0, dir, d] of SWEEPS) { if (t < t0) break; const e = expoInOut((t - t0) / d, 5); x = dir > 0 ? e : 1 - e; }
  return x;
}
const sweepE = (t, i) => { const [t0, , d] = SWEEPS[i]; return expoInOut((t - t0) / d, 5); };

// ---------- the macro hook ----------
const HK = {};
const HOOK_SIZE = PORT ? 150 : 196, BEH_SIZE = PORT ? 178 : 196;
const mScale = t => PUSH(t); // macro push in the first sequence (same law as the camera)
const mapM = (p, t) => { const m = mScale(t); return [(p[0] - W / 2) * m + W / 2, (p[1] - H / 2) * m + H / 2]; };
// photo rect of the hook (screen) before it flies into the phone
const HR0 = PORT ? { x: 0, y: 285, w: 1080, h: 1350 } : { x: 528, y: 0, w: 864, h: 1080 };
let HOOK_TARGET = null; // canvas photo rect on screen at time t (measured)
function hookRect(t) {
  const a = mapM([HR0.x, HR0.y], t), b = mapM([HR0.x + HR0.w, HR0.y + HR0.h], t);
  const r0 = { x: a[0], y: a[1], w: b[0] - a[0], h: b[1] - a[1] };
  if (t < 3.0) return r0;
  const C = cam(t), p = ph2scr(PE.ph.x, PE.ph.y, C), q = ph2scr(PE.ph.x + PE.ph.w, PE.ph.y + PE.ph.h, C);
  const r1 = { x: p[0], y: p[1], w: q[0] - p[0], h: q[1] - p[1] };
  const e = expoInOut((t - 3.0) / 0.65, 5);
  return { x: lerp(r0.x, r1.x, e), y: lerp(r0.y, r1.y, e), w: lerp(r0.w, r1.w, e), h: lerp(r0.h, r1.h, e) };
}
const hkFig = t => t < 1.72 ? 0 : expoOut((t - 1.72) / 0.42, 4); // the figure's mask grows from its outline inward
const hkStudio = t => t < 3.42 ? 0 : expoOut((t - 3.42) / 0.24, 4); // the studio's mask grows in from the frame
const contourIn = (name, r) => CONTOURS[name].map(([u, v]) => [r.x + u * r.w, r.y + v * r.h]);

onBuild(L => {
  // phone in the stage
  G.ph = buildPhone(L.world);
  tf(G.ph.body, PH.cx - (PH.bw * PH.s) / 2, PH.cy - (PH.bh * PH.s) / 2, PH.s);
  G.camBlur = makeBlur(DEFS);
  // stage wipe that grows out of the phone outline
  G.wipe = el('div', 'abs', L.bg);
  Object.assign(G.wipe.style, { left: '0px', top: '0px', width: W + 'px', height: H + 'px' });
  // hook words
  HK.l1 = bigLine(L.macro, [['Text', 0.0], ['on', 0.25], ['top', 0.25]], { size: HOOK_SIZE });
  HK.l2 = bigLine(L.macro, [['looks', 0.5], ['flat.', 0.75]], { size: HOOK_SIZE });
  // behind words (behind the figure)
  if (PORT) {
    HK.b1 = bigLine(L.macro, [['Put', 2.25], ['it', 2.25]], { size: BEH_SIZE });
    HK.b2 = bigLine(L.macro, [['behind.', 2.5, true]], { size: BEH_SIZE });
  } else {
    HK.b1 = bigLine(L.macro, [['Put', 2.25], ['it', 2.25]], { size: 214 });
    HK.b2 = bigLine(L.macro, [['behind.', 2.5, true]], { size: 214 });
  }
  // the photo that becomes the canvas: svg with masks (figure grows from its outline, studio from the frame). Each svg
  // sits in a 1080 x 1350 box placed by S(), so the motion pass blurs its flight into the phone like any other part.
  const box = () => { const b = el('div', 'abs', L.macro); Object.assign(b.style, { left: '0px', top: '0px', width: '1080px', height: '1350px', transformOrigin: '0px 0px' }); return b; };
  HK.w1 = box();
  HK.svg = sv('svg', { width: 1080, height: 1350, style: 'position:absolute;left:0;top:0;overflow:visible' }, HK.w1);
  const d = sv('defs', null, HK.svg);
  const m1 = sv('mask', { id: 'hkFig', maskUnits: 'userSpaceOnUse', x: -2000, y: -2000, width: 6000, height: 6000 }, d);
  HK.figPath = sv('path', { fill: 'none', stroke: '#fff', 'stroke-linejoin': 'round' }, m1);
  const m2 = sv('mask', { id: 'hkBg', maskUnits: 'userSpaceOnUse', x: -2000, y: -2000, width: 6000, height: 6000 }, d);
  HK.bgPath = sv('rect', { x: 0, y: 0, width: 1080, height: 1350, fill: 'none', stroke: '#fff' }, m2);
  HK.figBlur = makeBlur(d, true); HK.bgBlur = makeBlur(d, true); // for the masks' sweeping edges (maskSweep)
  HK.g = sv('g', null, HK.svg);
  HK.bgImg = sv('image', { href: IMG.bg('boss'), x: 0, y: 0, width: 1080, height: 1350, mask: 'url(#hkBg)', preserveAspectRatio: 'none' }, HK.g);
  HK.fgImg = sv('image', { href: IMG.fg('boss'), x: 0, y: 0, width: 1080, height: 1350, mask: 'url(#hkFig)', preserveAspectRatio: 'none' }, HK.g);
  // z-order: words in front of the studio, the figure in front of the words
  L.macro.appendChild(HK.l1.root); L.macro.appendChild(HK.l2.root);
  L.macro.appendChild(HK.b1.root); if (HK.b2) L.macro.appendChild(HK.b2.root);
  HK.w2 = box();
  HK.svg2 = sv('svg', { width: 1080, height: 1350, style: 'position:absolute;left:0;top:0;overflow:visible' }, HK.w2);
  HK.g2 = sv('g', null, HK.svg2);
  HK.g2.appendChild(HK.fgImg);
  const cpts = CONTOURS.boss.map(([u, v]) => `${(u * 1080).toFixed(1)},${(v * 1350).toFixed(1)}`).join(' ');
  HK.figPath.setAttribute('d', 'M' + cpts.split(' ').join('L') + 'Z');
});
onLoaded(() => {
  const cy = H / 2 + (PORT ? -140 : -40);
  HK.l1.place(W / 2, cy - HOOK_SIZE * 0.56); HK.l2.place(W / 2, cy + HOOK_SIZE * 0.56);
  // "behind." sits where her hair overlaps it, "Put it" stays clear of her
  if (PORT) { HK.b2.place(W / 2, 470); HK.b1.place(W / 2, 470 - BEH_SIZE * 1.0); }
  else { HK.b1.place(0, 318, 'l'); HK.b1.place(748 - HK.b1.w, 318, 'l'); HK.b2.place(1012, 318, 'l'); }
});
onSeek(t => {
  const on = t < 3.66;
  vis(LY.macro, true);
  const m = mScale(t);
  for (const l of [HK.l1, HK.l2, HK.b1, HK.b2]) if (l) S(l.root, 'transform', `translate(${((l.x + l.w / 2 - W / 2) * (m - 1)).toFixed(2)}px,${((l.y + l.h / 2 - H / 2) * (m - 1)).toFixed(2)}px) scale(${m.toFixed(5)})`);
  if (!on) { vis(HK.w1, false); vis(HK.w2, false); for (const l of [HK.l1, HK.l2, HK.b1, HK.b2]) if (l) vis(l.root, false); return; }
  HK.l1.run(t, 2.0, 1); HK.l2.run(t, 2.0, 1);
  HK.b1.run(t, 3.0, -1); if (HK.b2) HK.b2.run(t, 3.05, -1);
  const r = hookRect(t);
  const tr = `translate(${r.x.toFixed(2)}px,${r.y.toFixed(2)}px) scale(${(r.w / 1080).toFixed(5)})`;
  S(HK.w1, 'transform', tr); S(HK.w2, 'transform', tr);
  // figure grows from its outline inward
  const fe = hkFig(t);
  vis(HK.w2, fe > 0);
  HK.figPath.setAttribute('stroke-width', (fe * 1400).toFixed(1));
  HK.figPath.setAttribute('fill', fe >= 1 ? '#fff' : 'none');
  maskSweep(HK.figPath, HK.figBlur, tt => 1400 * hkFig(tt), t);
  // studio grows in from the frame
  const be = hkStudio(t);
  vis(HK.w1, be > 0);
  HK.bgPath.setAttribute('stroke-width', (be * 1400).toFixed(1));
  maskSweep(HK.bgPath, HK.bgBlur, tt => 1400 * hkStudio(tt), t);
});

// ---------- the photo editor screen ----------
const PEX = {}; // elements
function peBuild(scr) {
  const L = el('div', 'layer', scr); PEX.layer = L;
  statusBar(L);
  PEX.top = topBar(L, 'Edit');
  const cv = el('div', 'canvas', L); PEX.canvas = cv;
  // canvas photo window, holding every state
  const win = bx(L, PE.ph.x, PE.ph.y, PE.ph.w, PE.ph.h, ''); win.style.overflow = 'hidden'; PEX.win = win;
  PEX.boss = composite(win, { photo: 'boss', w: 322, h: 402, text: '', font: 'Sans', color: '#111', size: 0.26, y: 0.19 });
  S(PEX.boss.tl, 'fontWeight', '800');
  PEX.mats = ['gold', 'chrome', 'ice', 'holo'].map(k => { const c = composite(win, { photo: 'flip', w: 322, h: 402, img: `assets/mat/${k}.jpg` }); return c; });
  PEX.ride = composite(win, { photo: 'ride', w: 322, h: 402, text: '' });
  // curved text drawn on a path, between the photo and the cut-out
  PEX.curveSvg = sv('svg', { width: 322, height: 402, style: 'position:absolute;left:0;top:0;overflow:visible' });
  PEX.ride.root.insertBefore(PEX.curveSvg, PEX.ride.fg);
  const cd = sv('defs', null, PEX.curveSvg);
  PEX.curvePath = sv('path', { id: 'curveP', d: 'M0,0L1,0' }, cd);
  PEX.curveText = sv('text', { 'font-family': ff('Sigmar One'), 'font-size': 28, fill: '#fff', 'text-anchor': 'middle', dy: -4 }, PEX.curveSvg);
  const tp = sv('textPath', { href: '#curveP', startOffset: '50%' }, PEX.curveText); tp.textContent = 'RIDE OR DIE';
  PEX.wfh = composite(win, { photo: 'wfh', w: 322, h: 402, text: 'WORK FROM HAPPY', font: 'Bowlby One', color: '#FFB703', stroke: 0.035, strokeColor: '#1D1D1D', size: 0.12, y: 0.885, persp: 'FLOOR' });
  PEX.soft = ['Original', 'Vivid', 'Noir', 'Cinema', 'Vintage'].map(look => composite(win, { photo: 'soft', w: 322, h: 402, text: 'SOFT LIFE', font: 'Abril Fatface', color: '#fff', size: 0.2, y: 0.16, ls: 0.06, look }));
  PEX.selbox = bx(L, 0, 0, 10, 10, 'selbox');
  // curve handles
  PEX.dots = [0, 1, 2, 3].map(i => { const d2 = bx(L, 0, 0, 14, 14, ''); Object.assign(d2.style, { borderRadius: '50%', border: '2.5px solid #fff', background: i % 3 === 0 ? '#fff' : 'transparent', boxShadow: '0 0 0 1px rgba(0,0,0,0.25)' }); return d2; });
  // on-canvas pills
  PEX.pills = PE.pills.map(([ic, lab, x, w]) => pill(L, x, PE.pillY, w, PE.pillH, 'glass', ic, lab, 18));
  PEX.magic = pill(L, ...PE.magic, 'black', 'auto_awesome', 'Do magic', 18);
  // bottom panel
  const P = el('div', 'panel', L); PEX.panel = P;
  el('div', 'handle', P);
  PEX.prow = bx(P, 0, 0, 432, 80, '');
  pill(PEX.prow, 13, 30, 134, 40, 'tonal', 'add', 'Add text', 20);
  pill(PEX.prow, 155, 30, 126, 40, 'tonal', 'image', 'Picture', 20);
  pill(PEX.prow, 289, 30, 130, 40, 'outline', 'calendar_today', 'Wednesday', 18);
  const tabs = el('div', 'tabs', P); PEX.tabs = tabs;
  PEX.tabPill = el('div', 'tabpill', tabs);
  PEX.tabEls = TABS.map(([ic, lab], i) => { const e = bx(tabs, PE.tabX(i), 0, 84, 72, 'tab', icon(ic, 22) + `<span>${lab}</span>`); return e; });
  // --- Text tab
  const tt = bx(P, 0, 160, 432, 240, ''); PEX.tText = tt;
  const fld = bx(tt, 16, 18, 400, 52, 'field', `<span class="fl">Text</span><span class="fv"></span>`); PEX.field = fld; PEX.fv = fld.querySelector('.fv');
  bx(tt, 16, 86, 300, 22, 'plbl', `<span style="display:flex;gap:6px;align-items:center">${icon('lightbulb', 18)}Ideas for your photo</span>`);
  PEX.ideas = chipRow(tt, 16, 114, [{ ic: 'lightbulb', label: 'MODEL MODE', w: 136 }, { ic: 'lightbulb', label: 'HAPPY PLACE', w: 142 }, { ic: 'lightbulb', label: 'SKIN MODE', w: 126 }], 36, 8);
  const seg = bx(tt, 16, 166, 400, 40, ''); Object.assign(seg.style, { border: '1px solid #c9c9ce', borderRadius: '999px', display: 'flex', overflow: 'hidden' });
  ['format_align_left', 'format_align_center', 'format_align_right'].forEach((ic, i) => { const c = el('div', '', seg, icon(ic, 20)); Object.assign(c.style, { flex: '1', display: 'flex', alignItems: 'center', justifyContent: 'center', background: i === 1 ? '#e7e7ea' : 'transparent', borderLeft: i ? '1px solid #c9c9ce' : 'none' }); });
  // --- Font tab
  const tf_ = bx(P, 0, 160, 432, 240, ''); PEX.tFont = tf_;
  bx(tf_, 16, 12, 200, 20, 'plbl', 'Typeface');
  const row = bx(tf_, 0, 36, 2000, 80, ''); PEX.fontRow = row;
  PEX.fontTiles = FONT_SEQ.map((f, i) => { const e = bx(row, 16 + 122 * i, 0, 112, 78, 'ftile', `<span class="fs" style="font-family:${ff(f)};${f === 'Sans' ? 'font-weight:800;' : ''}${f === 'Press Start 2P' ? 'font-size:12px;' : f === 'Monoton' ? 'font-size:17px;' : ''}">${f === 'Bebas Neue' || f === 'Anton' ? 'HINTERLAY' : 'Hinterlay'}</span><span class="fn">${f}</span>`); return e; });
  bx(tf_, 16, 138, 200, 20, 'plbl', 'Letter case');
  chipRow(tf_, 16, 162, [{ ic: 'title', label: 'As typed', w: 112 }, { ic: 'text_fields', label: 'UPPERCASE', w: 134 }, { ic: 'text_fields', label: 'lowercase', w: 124 }], 36, 8).forEach((c, i) => { if (!i) c.e.classList.add('on'); });
  // --- Effects tab
  const te = bx(P, 0, 160, 432, 240, ''); PEX.tFx = te;
  bx(te, 16, 12, 200, 20, 'plbl', '3D look');
  const mrow = bx(te, 0, 36, 2000, 96, ''); PEX.matRow = mrow;
  PEX.matTiles = MATS.map(([lab, k], i) => bx(mrow, 16 + 106 * i, 0, 96, 92, 'mtile', (k ? `<img src="assets/tiles/${k}.png">` : '<div class="ab">Ab</div>') + `<div class="mn">${lab}</div>`));
  PEX.light = slider(te, 16, 148, 400, 'Light', 'light_mode', 0.5, v => Math.round(v * 100));
  bx(te, 16, 206, 400, 20, 'psm', 'Tilt your phone and the reflections move.');
  // --- Shape tab
  const ts = bx(P, 0, 160, 432, 240, ''); PEX.tShape = ts;
  bx(ts, 16, 14, 200, 22, 'plbl', 'Curved text');
  PEX.sw = switchEl(ts, 364, 8);
  PEX.curveChips = chipRow(ts, 16, 54, [{ ic: 'straighten', label: 'Straight', w: 100 }, { ic: 'gesture', label: 'Arch', w: 80 }, { ic: 'gesture', label: 'Smile', w: 86 }, { ic: 'waves', label: 'Wave', w: 84 }], 36, 8);
  bx(ts, 16, 112, 200, 22, 'plbl', 'Perspective');
  PEX.perChips = chipRow(ts, 16, 140, [{ ic: 'crop_square', label: 'Flat', w: 74 }, { ic: 'view_in_ar', label: 'Floor', w: 86 }, { ic: 'view_in_ar', label: 'Left wall', w: 106 }, { ic: 'view_in_ar', label: 'Right wall', w: 114 }], 36, 8);
  // --- Tools grid
  const tg = bx(P, 0, 26, 432, 370, ''); PEX.tTools = tg;
  const TOOLS = [['tune', 'Tune'], ['wb_sunny', 'White balance'], ['deblur', 'Details'], ['show_chart', 'Curves'], ['my_location', 'Selective'], ['brush', 'Brush'], ['healing', 'Heal'], ['face', 'Faces'], ['filter_frames', 'Frames'], ['auto_awesome', 'Looks'], ['layers', 'Blend'], ['blur_on', 'Blur'], ['light_mode', 'Glow'], ['hdr_on', 'HDR'], ['grain', 'Grain'], ['vignette', 'Vignette'], ['bolt', 'Glitch']];
  PEX.toolCells = TOOLS.map(([ic, lab], i) => { const e = bx(tg, 8 + (i % 5) * 83.2, 6 + Math.floor(i / 5) * 76, 83, 72, '', `${icon(ic, 26)}<span>${lab}</span>`); Object.assign(e.style, { display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '9px', fontSize: '12px', color: '#111', paddingTop: '10px' }); return e; });
  // --- Looks strip
  const tl = bx(P, 0, 26, 432, 370, ''); PEX.tLooks = tl;
  bx(tl, 16, 12, 30, 30, 'ink', icon('close', 26)); bx(tl, 386, 12, 30, 30, 'ink', icon('check', 26));
  bx(tl, 0, 15, 432, 26, 'plbl', '<div style="text-align:center;width:432px">Looks</div>');
  const lrow = bx(tl, 0, 64, 2000, 140, ''); PEX.lookRow = lrow;
  PEX.lookNames = ['Original', 'Vivid', 'Noir', 'Cinema', 'Vintage', 'Warm', 'Cool', 'Matte', 'Drama'];
  PEX.lookTiles = PEX.lookNames.map((lk, i) => {
    const g = bx(lrow, 16 + 92 * i, 0, 84, 136, '');
    const c = composite(g, { photo: 'soft', w: 84, h: 105, text: '', look: lk }); c.root.style.borderRadius = '12px';
    bx(g, 0, 114, 84, 18, '', `<div style="text-align:center;font-size:12px;color:#111">${lk}</div>`);
    return { g, c };
  });
  PEX.lookAmt = slider(tl, 16, 236, 400, 'Strength', 'tune', 0.8, v => Math.round(v * 100));
  // gesture bar
  const gb = bx(L, 150, 948, 132, 4, ''); Object.assign(gb.style, { background: '#111', borderRadius: '2px', opacity: '0.85' });
}
// which tab / panel content shows
const TAB_SEL = [[0, 0], [6.0, 1], [8.0, 4], [10.0, 5], [12.0, 0]];
const TAB_SCROLL = [[0, 0], [8.0, -168], [10.0, -252], [12.0, 0]];
function peUpdate(t) {
  const on = t >= 3.64 && t < 16.4;
  vis(PEX.layer, on);
  if (!on) return;
  // reveal of the whole phone happens on the body (see globals); here: the content
  const insp = t >= 12.0 && t < 12.98; // Inspire covers it
  // ---- canvas states
  const canvasSet = (c, show, clip) => { vis(c.root, show); if (show) S(c.root, 'clipPath', clip || 'none'); };
  const clipFor = (i, t2) => { const [t0, dir] = SWEEPS[i]; const e = sweepE(t2, i); if (t2 < t0) return 'inset(0 100% 0 0)'; return dir > 0 ? `inset(0 ${((1 - e) * 100).toFixed(2)}% 0 0)` : `inset(0 0 0 ${((1 - e) * 100).toFixed(2)}%)`; };
  // boss with live text
  const fontI = lastIdx(FONT_T, t) + 1; // 0 = Sans
  const bossOn = t < SWEEPS[0][0] + SWEEPS[0][2];
  canvasSet(PEX.boss, bossOn);
  if (bossOn) {
    const txt = t < 5.6 ? typedAt(t) : TYPED;
    const f = FONT_SEQ[fontI];
    PEX.boss.set({ text: txt, font: f, size: f === 'Press Start 2P' ? 0.11 : f === 'Monoton' ? 0.16 : 0.26, weight: f === 'Sans' ? 800 : 400 });
  }
  // 3D materials
  PEX.mats.forEach((c, k) => { const i = k; const show = t >= SWEEPS[i][0] && t < (SWEEPS[i + 1] ? SWEEPS[i + 1][0] + SWEEPS[i + 1][2] : 99); canvasSet(c, show, clipFor(i, t)); });
  // ride, curved text
  const rideOn = t >= SWEEPS[4][0] && t < 11.72;
  canvasSet(PEX.ride, rideOn, rideOn && t >= 11.5 ? 'none' : clipFor(4, t));
  if (rideOn) rideCurve(t);
  // wfh floor (hard wipe without the line)
  const wfhOn = t >= 11.5 && t < 12.98;
  canvasSet(PEX.wfh, wfhOn, `inset(0 ${((1 - expoInOut((t - 11.5) / 0.22, 5)) * 100).toFixed(2)}% 0 0)`);
  if (wfhOn) PEX.wfh.set({});
  // soft life and its looks
  PEX.soft.forEach((c, k) => {
    if (k === 0) { canvasSet(c, t >= 12.98 && t < SWEEPS[5][0] + SWEEPS[5][2]); return; }
    const i = 4 + k; const show = t >= SWEEPS[i][0] && t < (SWEEPS[i + 1] ? SWEEPS[i + 1][0] + SWEEPS[i + 1][2] : 99);
    canvasSet(c, show, clipFor(i, t));
  });
  // dashed selection box around the live text
  let sb = null;
  if (bossOn && t >= 4.5) sb = boxOf(PEX.boss);
  if (t >= 12.98 && t < 14.0) sb = boxOf(PEX.soft[0]);
  vis(PEX.selbox, !!sb);
  if (sb) Object.assign(PEX.selbox.style, { left: sb[0] + 'px', top: sb[1] + 'px', width: sb[2] + 'px', height: sb[3] + 'px' });
  // ---- panel: tabs vs tools
  const toolsMode = t >= 14.0;
  const toolE = expoOut((t - 14.0) / 0.25, 5);
  vis(PEX.tabs, !toolsMode || toolE < 1);
  const sel = step(TAB_SEL, t, 0), scr = scrollAt(t);
  S(PEX.tabs, 'transform', `translateX(${scr.toFixed(2)}px)`);
  PEX.tabEls.forEach((e, i) => e.classList.toggle('sel', i === sel));
  const tp = tabPillX(t);
  S(PEX.tabPill, 'left', tp.toFixed(2) + 'px');
  // content: each tab unfolds from the top when chosen
  const showTab = (e, on2, t0) => { vis(e, on2); if (on2) { const u = expoOut((t - t0) / 0.28, 5); S(e, 'clipPath', `inset(0 0 ${((1 - u) * 100).toFixed(2)}% 0)`); S(e, 'transform', `translateY(${((1 - u) * 10).toFixed(2)}px)`); } };
  const tsel = (k) => { let t0 = 0; for (const [a, v] of TAB_SEL) if (t >= a && v === k) t0 = a; return t0; };
  showTab(PEX.tText, sel === 0 && !toolsMode, tsel(0) || 3.6);
  showTab(PEX.tFont, sel === 1 && !toolsMode, 6.0);
  showTab(PEX.tFx, sel === 4 && !toolsMode, 8.0);
  showTab(PEX.tShape, sel === 5 && !toolsMode, 10.0);
  // tools mode: the pills row and tabs fold away upward, the tool grid unfolds in their place
  const fold = toolsMode ? toolE : 0;
  for (const e of [PEX.prow, PEX.tabs]) { vis(e, fold < 1); S(e, 'clipPath', `inset(0 0 ${(fold * 100).toFixed(1)}% 0)`); }
  const looksMode = t >= 14.25;
  showTab(PEX.tTools, toolsMode && !looksMode, 14.0);
  showTab(PEX.tLooks, looksMode, 14.25);
  // text field
  const txt = t < 12.9 ? (t < 5.6 ? typedAt(t) : TYPED) : 'SOFT LIFE';
  PEX.fv.textContent = t < TYPE_T0 && t < 12.9 ? '' : txt;
  // ideas chips unfold one by one when Soft life opens
  PEX.ideas.forEach((c, i) => { const u = t < 12.9 ? 1 : clamp(spr(t - (13.25 + 0.25 * i), wOf(0.35)), 0, 1.02); S(c.e, 'clipPath', unfoldClip(u, '999px')); });
  // the canvas pills and Do magic sat under the card from Inspire; they unfold one by one once it has landed
  [...PEX.pills, PEX.magic].forEach((e, i) => {
    const u = t < 12.75 ? 1 : t < 13.0 ? 0 : clamp(spr(t - (13.0 + 0.05 * i), wOf(0.3)), 0, 1.02);
    S(e, 'clipPath', u >= 1 ? 'none' : unfoldClip(u, '999px'));
  });
  // font tiles
  S(PEX.fontRow, 'transform', `translateX(${fontScroll(t).toFixed(2)}px)`);
  PEX.fontTiles.forEach((e, i) => e.classList.toggle('sel2', i === fontI));
  // material tiles
  const mi = matSel(t);
  S(PEX.matRow, 'transform', `translateX(${(-matScroll(t)).toFixed(2)}px)`);
  PEX.matTiles.forEach((e, i) => e.classList.toggle('sel2', i === mi));
  PEX.light.set(0.5 + 0.06 * Math.sin((t - 8) * 2.4));
  // shape tab
  PEX.sw.set(t < 10.25 ? 0 : clamp(spr(t - 10.25, wOf(0.25))));
  const ci = t < 10.5 ? 0 : t < 10.75 ? 1 : t < 11.0 ? 2 : 3;
  PEX.curveChips.forEach((c, i) => c.e.classList.toggle('on', t >= 10.25 && i === ci && t < 11.5));
  PEX.perChips.forEach((c, i) => c.e.classList.toggle('on', i === (t >= 11.5 ? 1 : 0)));
  // looks strip
  const li = t < 14.5 ? 0 : t < 14.75 ? 1 : t < 15.0 ? 2 : t < 15.25 ? 3 : 4;
  PEX.lookTiles.forEach((o, i) => o.c.root.classList.toggle('sel2', i === li));
  S(PEX.lookRow, 'transform', `translateX(${(-lookScroll(t)).toFixed(2)}px)`);
  PEX.lookAmt.set(0.8);
  // Tools pill pressed look
  PEX.pills[2].classList.toggle('on', toolsMode);
  S(PEX.pills[2], 'background', toolsMode ? '#111' : ''); S(PEX.pills[2], 'color', toolsMode ? '#fff' : '');
}
function boxOf(c) {
  const ow = c.tl.offsetWidth, oh = c.tl.offsetHeight;
  const cx = PE.ph.x + c.w / 2, cy = PE.ph.y + c.o.y * c.h;
  return [cx - ow / 2 - 7, cy - oh / 2 - 5, ow + 14, oh + 10];
}
function scrollAt(t) { // tab row scroll, spring between stops
  let x = 0, prev = 0, t0 = 0;
  for (const [a, v] of TAB_SCROLL) { if (t >= a) { prev = x; x = v; t0 = a; } }
  return lerp(prev, x, clamp(spr(t - t0, wOf(0.4)), 0, 1.02));
}
function tabPillX(t) {
  let x = PE.tabX(0) + 13, px = x, t0 = 0;
  for (const [a, v] of TAB_SEL) { if (t >= a) { px = x; x = PE.tabX(v) + 13; t0 = a; } }
  return lerp(px, x, clamp(spr(t - t0, wOf(0.3)), 0, 1.02));
}
function fontScroll(t) { const i = lastIdx(FONT_T, t) + 1; const pi = Math.max(0, i - 1); const t0 = i > 0 ? FONT_T[i - 1] : 0; return -122 * lerp(pi, i, clamp(spr(t - t0, wOf(0.22)), 0, 1.03)); }
const MAT_T = [[8.5, 2], [9.0, 4], [9.25, 5], [9.5, 6]];
const matSel = t => step(MAT_T, t, 0);
function matOff(i) { return clamp(16 + 106 * i + 48 - 216, 0, 16 + 106 * 7 - 10 + 16 - 432); }
function matScroll(t) { let x = 0, px = 0, t0 = 0; for (const [a, i] of MAT_T) if (t >= a) { px = x; x = matOff(i); t0 = a; } return lerp(px, x, clamp(spr(t - t0 - 0.05, wOf(0.3)), 0, 1.02)); }
function lookScroll(t) { return t < 15.0 ? 0 : 92 * clamp(spr(t - 15.05, wOf(0.3)), 0, 1.02); }
// curve control points (comp px), presets in widths of the straight text
const CURVES = { straight: [[0, 0], [1 / 3, 0], [2 / 3, 0], [1, 0]], arch: [[0, 0.06], [0.28, -0.3], [0.72, -0.3], [1, 0.06]], smile: [[0, -0.06], [0.28, 0.3], [0.72, 0.3], [1, -0.06]], wave: [[0, 0], [0.3, -0.3], [0.7, 0.3], [1, 0]] };
const CURVE_T = [[10.25, 'straight'], [10.5, 'arch'], [10.75, 'smile'], [11.0, 'wave']];
let CURVE_W = 260;
function curvePts(t) { // control points in comp px
  let cur = CURVES.straight, prev = cur, t0 = 0;
  for (const [a, k] of CURVE_T) if (t >= a) { prev = cur; cur = CURVES[k]; t0 = a; }
  const e = clamp(spr(t - t0, wOf(0.3)), 0, 1.02);
  const pts = cur.map((p, i) => P2(prev[i], p, e));
  // dragged bend dot (11.2 - 11.45)
  const drag = expoInOut((t - 11.22) / 0.24, 4);
  pts[2] = [pts[2][0] + 0.05 * drag, pts[2][1] + 0.18 * drag];
  const cx = 161, cy = 402 * 0.345, w = CURVE_W * 1.12;
  return pts.map(([u, v]) => [cx - w / 2 + u * w, cy + v * w]);
}
// the curved text rides its path (an svg attribute the motion pass cannot see): subframes for it (SUBS)
subSpeed(t => {
  if (t < 10.2 || t > 11.6) return 0;
  const C = cam(t);
  // points on the path, and the tops of the letters above them (they turn with the path)
  return ptsSpeed(tt => {
    const b = bezPts(...curvePts(tt), 16), o = [];
    for (let i = 0; i < b.length; i++) {
      const p = b[Math.max(0, i - 1)], q = b[Math.min(b.length - 1, i + 1)], dx = q[0] - p[0], dy = q[1] - p[1], l = Math.hypot(dx, dy) || 1;
      o.push(ph2scr(PE.ph.x + b[i][0], PE.ph.y + b[i][1], C), ph2scr(PE.ph.x + b[i][0] + (26 * dy) / l, PE.ph.y + b[i][1] - (26 * dx) / l, C));
    }
    return o;
  }, t);
});
function rideCurve(t) {
  const c = curvePts(t);
  PEX.curvePath.setAttribute('d', `M${c[0]}C${c[1]} ${c[2]} ${c[3]}`);
  const showDots = t >= 10.3 && t < 11.5;
  PEX.dots.forEach((d, i) => { vis(d, showDots); if (showDots) { S(d, 'left', (PE.ph.x + c[i][0] - 7).toFixed(1) + 'px'); S(d, 'top', (PE.ph.y + c[i][1] - 7).toFixed(1) + 'px'); } });
}
onLoaded(() => { CURVE_W = PEX.curveText.getComputedTextLength(); });

// ---------- Inspire ----------
const INS = {};
const INS_CARDS = [ // column, photo, title, sub, aspect, opts
  [0, { img: 'assets/mat/main_character_gold.jpg', photo: 'flip' }, 'Main character', 'Photo · 3D', 0.8],
  [1, { photo: 'soft', text: 'SOFT LIFE', font: 'Abril Fatface', color: '#fff', size: 0.2, y: 0.16, ls: 0.06 }, 'Soft life', 'Photo · Elegant', 0.68],
  [0, { photo: 'lol', text: 'PLOT TWIST', font: 'Bangers', color: '#FF4081', stroke: 0.04, strokeColor: '#fff', size: 0.24, y: 0.16 }, 'Plot twist', 'Photo · Fun', 0.68],
  [1, { photo: 'boss', text: 'BOSS MODE', font: 'Archivo Black', color: '#111', size: 0.26, y: 0.19 }, 'Boss mode', 'Photo · Bold', 0.8],
  [0, { photo: 'slow', text: 'SLOW MORNINGS', font: 'Yeseva One', color: '#2B2B2B', size: 0.14, y: 0.2, persp: 'WALL_R' }, 'Slow mornings', 'Photo · 3D', 0.8],
  [1, { photo: 'campus', text: 'CAMPUS LIFE', font: 'Luckiest Guy', color: '#14213D', size: 0.21, y: 0.46 }, 'Campus life', 'Photo · Bold', 0.68],
];
const INS_CHIPS = ['All', 'Photo', '3D', 'Bold', 'Fun', 'Elegant', 'Cinematic'];
function insBuild(scr) {
  const L = el('div', 'layer', scr); INS.layer = L;
  statusBar(L);
  bx(L, 22, 58, 300, 40, '', '<div style="font-size:30px;font-weight:600;letter-spacing:-0.02em">Inspire</div>');
  INS.chips = chipRow(L, 16, 110, INS_CHIPS.map(c => ({ label: c, w: Math.round(30 + c.length * 8.2) })), 34, 8);
  INS.chips[0].e.classList.add('on');
  const grid = bx(L, 0, 160, 432, 1400, ''); INS.grid = grid;
  const colY = [0, 0];
  INS.cards = INS_CARDS.map(([col, o, ttl, sub, a]) => {
    const x = col ? 224 : 16, y = colY[col], w = 192, h = Math.round(w / a);
    const card = bx(grid, x, y, w, h, 'card');
    // cover-fit the 0.8 composite into the card
    const cw = Math.max(w, h * 0.8), ch = cw / 0.8;
    const c = composite(card, Object.assign({ w: cw, h: ch, fit: 0.94 * w / cw }, o));
    c.root.style.left = ((w - cw) / 2).toFixed(1) + 'px'; c.root.style.top = ((h - ch) / 2).toFixed(1) + 'px';
    bx(grid, x + 4, y + h + 8, w, 18, 'ctitle', ttl);
    bx(grid, x + 4, y + h + 27, w, 16, 'csub', sub);
    colY[col] += h + 56;
    return { card, c, x, y, w, h };
  });
  // floating nav bar
  const nav = bx(L, 16, 872, 400, 64, ''); Object.assign(nav.style, { background: 'rgba(255,255,255,0.94)', border: '1px solid #e3e3e6', borderRadius: '32px' });
  [['home', 'Create', 40], ['auto_awesome', 'Inspire', 112], ['photo_library', 'Library', 288], ['more_horiz', 'More', 360]].forEach(([ic, lab, x], i) => {
    const it = bx(nav, x - 32, 8, 64, 48, '', `${icon(ic, 22)}<span>${lab}</span>`);
    Object.assign(it.style, { display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '3px', fontSize: '11px', color: '#111', borderRadius: '16px', paddingTop: '4px', background: i === 1 ? '#111' : 'transparent' });
    if (i === 1) it.style.color = '#fff';
  });
  const cam_ = bx(nav, 172, -14, 56, 56, '', icon('photo_camera', 26, '#fff')); Object.assign(cam_.style, { background: '#111', borderRadius: '50%', display: 'flex', alignItems: 'center', justifyContent: 'center', border: '4px solid #fff' });
}
const insScroll = t => -96 * expoInOut((t - 12.22) / 0.3, 4);
function insUpdate(t) {
  const on = t >= 11.98 && t < 13.0; // gone once the card has opened into the editor
  vis(INS.layer, on);
  if (!on) return;
  // revealed from the bottom by the line sweeping up
  const u = expoInOut((t - 12.0) / 0.24, 5);
  S(INS.layer, 'clipPath', t < 12.75 ? `inset(${((1 - u) * 100).toFixed(2)}% 0 0 0)` : 'none');
  S(INS.grid, 'transform', `translateY(${insScroll(t).toFixed(2)}px)`);
  INS.chips.forEach((c, i) => c.e.classList.toggle('on', i === 0));
}
const insCardRect = t => { const c = INS.cards[1]; return [c.x, 160 + c.y + insScroll(t), c.w, c.h]; };

// ---------- phone reveal + Inspire -> editor card opening ----------
onBuild(L => {
  peBuild(G.ph.scr);
  insBuild(G.ph.scr);
  // the opening card (soft life) flies from the grid into the canvas
  G.fly = bx(G.ph.scr, 0, 0, 10, 10, ''); G.fly.style.overflow = 'hidden'; G.fly.style.zIndex = '9';
  G.flyC = composite(G.fly, { photo: 'soft', w: 322, h: 402, text: 'SOFT LIFE', font: 'Abril Fatface', color: '#fff', size: 0.2, y: 0.16, ls: 0.06 });
});
onSeek(t => {
  // stage background + phone reveal
  const dark = darkAt(t);
  S(LY.bg, 'background', dark ? '#000' : '#fff');
  const C = cam(t); G.C = C;
  S(LY.world, 'transform', `translate(${ANCHOR[0]}px,${ANCHOR[1]}px) scale(${C.z.toFixed(5)}) translate(${(-C.c[0]).toFixed(2)}px,${(-C.c[1]).toFixed(2)}px)`);
  const dt = 1 / 240, a = cam(sAt(t, -dt)), b = cam(sAt(t, dt)), sa = st2scr(C.c, a), sb = st2scr(C.c, b); // film seconds apart
  applyBlur(G.camBlur, LY.camwrap, LY.camin, (sb[0] - sa[0]) / (2 * dt), (sb[1] - sa[1]) / (2 * dt), W / 2, H / 2);
  // phone: hidden in the hook, revealed out of the canvas photo, then the white stage grows out of its outline
  const phoneOn = (t >= 3.645 && t < 40.7) || inR(t);
  vis(G.ph.body, phoneOn);
  if (phoneOn && t < 4.2) {
    const e = expoOut((t - 3.645) / 0.42, 5);
    const x0 = PH.bez + PE.ph.x, y0 = PH.bez + PE.ph.y, x1 = x0 + PE.ph.w, y1 = y0 + PE.ph.h;
    S(G.ph.body, 'clipPath', `inset(${(y0 * (1 - e)).toFixed(2)}px ${((PH.bw - x1) * (1 - e)).toFixed(2)}px ${((PH.bh - y1) * (1 - e)).toFixed(2)}px ${(x0 * (1 - e)).toFixed(2)}px round ${(60 * e).toFixed(1)}px)`);
  } else S(G.ph.body, 'clipPath', 'none');
  // stage wipe (white grows from the phone at ~3.9 s, black at 40 s)
  const wipeAt = (t0, d, col) => {
    const u = expoInOut((t - t0) / d, 4);
    const p = ph2scr(-PH.bez, -PH.bez, C), q = ph2scr(PH.sw + PH.bez, PH.sh + PH.bez, C);
    const grow = u * Math.hypot(W, H);
    // a full-screen layer cut to the phone outline grown by `grow`: a clip, so its edge goes soft while it sweeps
    S(G.wipe, 'background', col);
    S(G.wipe, 'clipPath', `inset(${(p[1] - grow).toFixed(1)}px ${(W - q[0] - grow).toFixed(1)}px ${(H - q[1] - grow).toFixed(1)}px ${(p[0] - grow).toFixed(1)}px round ${(60 * PH.s * C.z + grow).toFixed(1)}px)`);
  };
  if (t >= 3.86 && t < 4.1) { vis(G.wipe, true); wipeAt(3.86, 0.24, '#fff'); }
  else if (t >= 40.12 && t < 40.42) { vis(G.wipe, true); wipeAt(40.12, 0.3, '#000'); }
  else vis(G.wipe, false);
  // band: only while the phone is in the frame. See-through: the stage's grid runs on behind the titles (the window
  // keeps the phone and the line out of it)
  const bandOn = (t >= 4.1 && t < 40.12) || inR(t);
  vis(LY.band, true);
  if (PORT) Object.assign(LY.band.style, { width: W + 'px', height: (bandOn ? REGION.y0 : 0) + 'px', background: 'transparent' });
  else Object.assign(LY.band.style, { width: (bandOn ? REGION.x0 : 0) + 'px', height: H + 'px', background: 'transparent' });
  peUpdate(t);
  insUpdate(t);
  // card flies from Inspire into the canvas
  const flyOn = t >= 12.75 && t < 13.0;
  vis(G.fly, flyOn);
  if (flyOn) {
    const e = expoInOut((t - 12.75) / 0.25, 5);
    const r0 = insCardRect(t), r1 = [PE.ph.x, PE.ph.y, PE.ph.w, PE.ph.h];
    const r = r0.map((v, i) => lerp(v, r1[i], e));
    S(G.fly, 'left', r[0].toFixed(2) + 'px'); S(G.fly, 'top', r[1].toFixed(2) + 'px'); S(G.fly, 'width', r[2].toFixed(2) + 'px'); S(G.fly, 'height', r[3].toFixed(2) + 'px');
    S(G.fly, 'borderRadius', lerp(18, 0, e).toFixed(2) + 'px');
    const cw = Math.max(r[2], r[3] * 0.8), ch = cw / 0.8, k = cw / 322;
    G.flyC.set({ fit: lerp(0.94, 0.98, e) * r[2] / cw }); // the text fits the card it is in, as in the app
    S(G.flyC.root, 'transform', `translate(${((r[2] - cw) / 2).toFixed(2)}px,${((r[3] - ch) / 2).toFixed(2)}px) scale(${k.toFixed(5)})`);
    S(G.flyC.root, 'transformOrigin', '0 0');
    // the editor opens around the card
    S(PEX.layer, 'clipPath', `inset(${(r[1] * (1 - e)).toFixed(1)}px ${((432 - r[0] - r[2]) * (1 - e)).toFixed(1)}px ${((960 - r[1] - r[3]) * (1 - e)).toFixed(1)}px ${(r[0] * (1 - e)).toFixed(1)}px)`);
  } else S(PEX.layer, 'clipPath', 'none');
  S(PEX.layer, 'zIndex', flyOn ? '8' : '1'); S(INS.layer, 'zIndex', '5');
});

// ---------- camera, line, cursor and titles for bars 1-8 ----------
(function choreography() {
  const F = {
    type: () => frameRect(0, 118, 432, 806, 0.96),
    typeIn: () => frameRect(30, 120, 402, 800, 0.98),
    font: () => frameRect(0, 120, 432, 840, 0.96),
    fx: () => frameRect(0, 120, 432, 860, 0.96),
    shape: () => frameRect(0, 118, 432, 860, 0.96),
    whole: () => frameRect(0, 0, 432, 960, 0.95),
    tools: () => frameRect(0, 118, 432, 900, 0.96),
  };
  camKey(0, F.type(), 0.5);
  camKey(4.75, F.typeIn(), 0.9);
  camKey(6.0, F.font(), 0.5);
  camKey(8.0, F.fx(), 0.5);
  camKey(10.0, F.shape(), 0.5);
  camKey(11.9, F.whole(), 0.45);
  camKey(12.9, F.tools(), 0.5);

  // --- the Edge
  const hookL = () => HK;
  const mm = (p, t) => mapM(p, t);
  const line2 = (t) => { const l = HK.l2; return { pts: [mm([l.x + 8, l.y + l.h * 0.98], t), mm([l.x + l.w - 8, l.y + l.h * 0.98], t)], closed: false }; };
  const slash = (t) => { const a = HK.l1, b = HK.l2; return { pts: [mm([b.x + b.w * 0.08, b.y + b.h * 1.12], t), mm([a.x + a.w * 0.92, a.y - a.h * 0.1], t)], closed: false }; };
  const fig = (t) => ({ pts: contourIn('boss', hookRect(t)), closed: true });
  const frame = (t) => { const r = t < 3.66 ? hookRect(t) : (() => { const C = G.C || cam(t), p = ph2scr(PE.ph.x, PE.ph.y, C), q = ph2scr(PE.ph.x + PE.ph.w, PE.ph.y + PE.ph.h, C); return { x: p[0], y: p[1], w: q[0] - p[0], h: q[1] - p[1] }; })(); return { pts: rectPts(r.x, r.y, r.w, r.h, 0), closed: true }; };
  const P = (u, v) => ph2scr(u, v, G.C || cam(0));
  const caret = (t) => { const w = PEX.fv.offsetWidth; const x = 16 + 16 + w + 3; return { pts: [P(x, 556 + 160 + 18 + 13), P(x, 556 + 160 + 18 + 39)], closed: false }; };
  const fontRing = (t) => ({ pts: mapPts(rectPts(16 - 5, 556 + 160 + 36 - 5, 112 + 10, 78 + 10, 18), P), closed: true });
  const vEdge = (t) => { const x = PE.ph.x + sweepX(t) * PE.ph.w; return { pts: [P(x, PE.ph.y - 6), P(x, PE.ph.y + PE.ph.h + 6)], closed: false }; };
  const curveLine = (t) => { const c = curvePts(t); return { pts: mapPts(bezPts(...c, 60), (u, v) => P(PE.ph.x + u, PE.ph.y + v + 6)), closed: false }; };
  const floorQuad = (t) => {
    const c = PEX.wfh, ow = c.tl.offsetWidth, oh = c.tl.offsetHeight, q = quadCss(ow, oh, PERSP.FLOOR).q;
    const ox = PE.ph.x + c.w / 2 - ow / 2, oy = PE.ph.y + c.o.y * c.h - oh / 2;
    return { pts: mapPts(q.map(([x, y]) => [ox + x, oy + y]), P), closed: true };
  };
  const bottomLine = (t) => { const y = 960 * (1 - expoInOut((t - 12.0) / 0.24, 5)); return { pts: [P(0, y), P(432, y)], closed: false }; };
  const cardRing = (t) => { const e = t < 12.75 ? 0 : expoInOut((t - 12.75) / 0.25, 5), r0 = insCardRect(t), r1 = [PE.ph.x, PE.ph.y, PE.ph.w, PE.ph.h]; const r = r0.map((v, i) => lerp(v, r1[i], e)); return { pts: mapPts(rectPts(r[0] - 5, r[1] - 5, r[2] + 10, r[3] + 10, lerp(20, 4, e)), P), closed: true }; };
  const canvasFrame = (t) => ({ pts: mapPts(rectPts(PE.ph.x - 5, PE.ph.y - 5, PE.ph.w + 10, PE.ph.h + 10, 4), P), closed: true });
  const toolsRing = (t) => ({ pts: mapPts(rectPts(213 - 4, PE.pillY - 4, 88 + 8, PE.pillH + 8, 22), P), closed: true });
  const centreLine = (t) => ({ pts: [P(216, PE.ph.y - 6), P(216, PE.ph.y + PE.ph.h + 6)], closed: false });

  edgeKey(0.75, 'draw', line2, 0.25);
  edgeKey(1.0, 'morph', slash, 0.22, { ease: 'expo' });
  edgeKey(1.25, 'morph', fig, 0.45);
  edgeKey(3.0, 'morph', frame, 0.42);
  edgeKey(4.05, 'travel', caret, 0.4);
  edgeKey(6.0, 'travel', fontRing, 0.3);
  edgeKey(8.05, 'travel', vEdge, 0.35);
  edgeKey(10.25, 'morph', curveLine, 0.25);
  edgeKey(11.5, 'morph', floorQuad, 0.28);
  edgeKey(11.82, 'morph', bottomLine, 0.18, { ease: 'expo' });
  edgeKey(12.3, 'morph', cardRing, 0.28);
  edgeKey(13.0, 'hold', canvasFrame, 0.1);
  edgeKey(13.5, 'travel', toolsRing, 0.35);
  edgeKey(14.25, 'travel', vEdge, 0.25);
  edgeKey(15.55, 'morph', centreLine, 0.3);

  // --- the cursor (taps on beats and half beats)
  curOn(4.1, 16.0);
  curTo(4.1, 330, 690, 0.2);
  tap(4.25, 220, 760, 0.15);                // text field
  curTo(5.3, 300, 640, 0.4);
  tap(6.0, PE.tabX(1) + 42, 668, 0.3);      // Font tab
  for (const tt of FONT_T) tap(tt, 194, 791, 0.12); // next typeface
  tap(8.0, PE.tabX(4) + 42, 668, 0.18);     // Effects
  tap(8.5, 228 + 48, 798, 0.2);             // Gold
  tap(9.0, 404, 798, 0.2);                  // Chrome
  tap(9.25, 546 - 272 + 48, 798, 0.12);     // Ice
  tap(9.5, 652 - 332 + 48, 798, 0.12);      // Holo
  tap(10.0, PE.tabX(5) - 168 + 42, 668, 0.2); // Shape
  tap(10.25, 380, 740, 0.12);               // Curved text switch
  tap(10.5, 16 + 108 + 40, 790, 0.12);      // Arch
  tap(10.75, 16 + 196 + 43, 790, 0.12);     // Smile
  tap(11.0, 16 + 290 + 42, 790, 0.12);      // Wave
  // drag the hollow bend dot up
  curTo(11.1, PE.ph.x + 161 - 140 + 0.7 * 280, PE.ph.y + 139 + 0.3 * 280, 0.1);
  CUR.press.push([11.2, 11.46]);
  curTo(11.22, PE.ph.x + 161 - 140 + 0.75 * 280, PE.ph.y + 139 + 0.48 * 280, 0.25);
  tap(11.5, 16 + 74 + 8 + 43, 876, 0.04);    // Floor
  curTo(11.75, 360, 400, 0.25);
  curTo(12.2, 330, 640, 0.15);
  CUR.press.push([12.22, 12.52]);           // drag the grid up
  curTo(12.24, 320, 544, 0.3);
  tap(12.75, 320, 220, 0.2);                // Soft life card
  curTo(13.0, 300, 860, 0.3);
  tap(14.0, 213 + 44, PE.pillY + 17, 0.35); // Tools
  tap(14.25, 8 + 4 * 83.2 + 41, 556 + 26 + 6 + 76 + 36, 0.15); // Looks cell
  tap(14.5, 16 + 92 + 42, 556 + 26 + 64 + 50, 0.15);    // Vivid
  tap(14.75, 16 + 92 * 2 + 42, 556 + 26 + 64 + 50, 0.15); // Noir
  tap(15.0, 16 + 92 * 3 + 42, 556 + 26 + 64 + 50, 0.12); // Cinema
  tap(15.25, 16 + 92 * 4 + 42 - 92, 556 + 26 + 64 + 50, 0.12); // Vintage
  tap(15.6, 400, 556 + 26 + 27, 0.2);       // apply

  // --- titles in the band
  title(4.25, 5.85, [[['Type', 4.25], ['anything.', 4.5]]], [{ t: 4.75, icon: 'lightbulb', label: 'Caption ideas' }, { t: 5.0, icon: 'calendar_today', label: 'Day & date stamps' }, { t: 5.25, icon: 'layers', label: 'Behind or in front' }]);
  title(6.1, 7.85, [[['30', 6.1], ['fonts.', 6.25]]], [{ t: 6.75, icon: 'format_shapes', label: 'Outline' }, { t: 7.0, icon: 'texture', label: 'Shadow' }, { t: 7.25, icon: 'flare', label: 'Neon glow' }]);
  title(8.1, 9.85, [[['3D', 8.1], ['letters.', 8.25]]], [{ t: 8.75, icon: 'view_in_ar', label: 'Gold, chrome, ice, holo' }, { t: 9.25, icon: 'light_mode', label: 'Light moves as you tilt' }]);
  title(10.1, 11.25, [[['Bend', 10.1], ['it.', 10.25]]], [{ t: 10.6, icon: 'gesture', label: 'Arch, smile, wave' }, { t: 10.85, icon: 'open_with', label: 'Drag to shape' }]);
  title(11.5, 11.85, [[['Lay', 11.5], ['it', 11.5], ['down.', 11.62]]], [{ t: 11.62, icon: 'view_in_ar', label: 'Floor and wall' }]);
  title(12.1, 13.85, [[['Ready-made', 12.1]], [['looks.', 12.3]]], [{ t: 12.6, icon: 'auto_awesome', label: '17 looks in Inspire' }, { t: 13.25, icon: 'lightbulb', label: 'Ideas for your photo' }]);
  title(14.1, 15.85, [[['A', 14.1], ['full', 14.1], ['photo', 14.25]], [['editor.', 14.38]]], [{ t: 14.6, icon: 'crop', label: 'Crop' }, { t: 14.85, icon: 'auto_fix_high', label: 'Auto enhance' }, { t: 15.1, icon: 'face_retouching_natural', label: 'Skin smoothing' }, { t: 15.35, icon: 'healing', label: 'Healing brush' }]);
})();
