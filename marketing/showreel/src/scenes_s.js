'use strict';
// Story 120-132.5 (the film puts it between the payoff and the logo): what you can do with the words, on three phones
// that glide in on a carousel, zoomed in where the detail is. All of it is the app's own photo editor (EditorScreen.kt):
//  - Style > Rotation (-180 to 180 degrees): the words turn upright and run down behind the hair flip;
//  - Shape > Perspective warp ("Drag the 4 corner dots to match a wall, sign or floor"), Quick angles > Wall (left),
//    then the top-right dot dragged up, so the letters lie along the brick wall;
//  - Effects > Blend with the photo (12 modes): Multiply lets the bricks through the paint, so it looks painted on;
//  - the same screen in dark mode: the app follows the phone's light or dark theme. There is no switch for it in the
//    app, so none is shown: the screen turns dark from the camera hole, as when the phone changes theme;
//  - not just people: a photo a beat on a third phone, products, food and places (SS_M below).
// Photos: the app's Inspire templates flip ("Main character": letters behind the hair flip) and slow ("Slow mornings":
// a serif painted along the brick wall). The words on the wall are the film's own.

const SS = {};
const SSG = PORT
  ? { s: 1.06, cx: 540, cy: 1190, D: 900, z: 1.6, zT: [540, 1060], tx: 540, ty1: 260, ty2: [230, 336], size: 104 }
  : { s: 0.84, cx: 1250, cy: 552, D: 1000, z: 1.8, zT: [1230, 430], tx: 150, ty1: 470, ty2: [420, 542], size: 120 };
// carousel: which phone sits in the middle (0 = turn, 1 = wall, blend and dark, 2 = not just people), between stops
const SS_OUT = 132.1, SS_END = 132.5; // the last phone leaves and the line becomes the logo's ridge; the chapter ends (core.js SEGS)
const SS_K = [[120.0, -1, 0, 0.42, 'in'], [122.0, 0, 1, 0.45], [128.1, 1, 2, 0.45], [SS_OUT, 2, 3, 0.4, 'out']];
function ssK(t) {
  let k = -1;
  for (const [t0, a, b, d, kind] of SS_K) {
    if (t < t0) break;
    const u = (t - t0) / d;
    const e = kind === 'in' ? expoOut(clamp(u), 4) : kind === 'out' ? expoIn(clamp(u), 4) : clamp(spr(t - t0, wOf(d)), 0, 1.02);
    k = lerp(a, b, e);
  }
  return k;
}
// phone i on the stage before the zoom: top-left, scale; the one leaving or arriving is smaller and fades
function ssPh(i, t) {
  const off = (i - ssK(t)) * SSG.D, a = Math.min(1, Math.abs(off) / SSG.D), s = SSG.s * (1 - 0.1 * a);
  return { x: SSG.cx + off - (PH.bw * s) / 2, y: SSG.cy - (PH.bh * s) / 2, s, a };
}
const ssWin = (p, u, v) => [p.x + (PH.bez + u) * p.s, p.y + (PH.bez + 116 + v) * p.s]; // photo-window dp -> stage
// the zooms on phone 1, in from t0 and out from t1, about a point of its photo (dp in the photo window)
const SS_Z = [{ i: 1, t0: 123.0, t1: 124.1, f: [225, 150] }, { i: 1, t0: 125.35, t1: 126.65, f: [225, 150] }];
function ssZoom(t) {
  for (const Z of SS_Z) {
    if (t < Z.t0 || t > Z.t1 + 0.36) continue;
    const u = t < Z.t1 ? expoInOut((t - Z.t0) / 0.35, 4) : 1 - expoInOut((t - Z.t1) / 0.35, 4);
    const F = ssWin(ssPh(Z.i, t), Z.f[0], Z.f[1]);
    return { u, z: 1 + (SSG.z - 1) * u, F, P: [lerp(F[0], SSG.zT[0], u), lerp(F[1], SSG.zT[1], u)] };
  }
  return { u: 0, z: 1, F: [0, 0], P: [0, 0] };
}
const ssMap = (p, Zm) => [Zm.P[0] + (p[0] - Zm.F[0]) * Zm.z, Zm.P[1] + (p[1] - Zm.F[1]) * Zm.z];
// the line's ring round phone i (7 px outside the frame), zoom included
const ssRing = i => t => {
  const p = ssPh(i, t), Zm = ssZoom(t);
  const a = ssMap([p.x - 7, p.y - 7], Zm), b = ssMap([p.x + PH.bw * p.s + 7, p.y + PH.bh * p.s + 7], Zm);
  return { pts: rectPts(a[0], a[1], b[0] - a[0], b[1] - a[1], (62 * p.s + 7) * Zm.z), closed: true };
};

// ---------------- the two phones ----------------
const SS_PH = [
  { photo: 'flip', text: 'MAIN CHARACTER', font: 'Anton', color: ACC, ls: 0.03, fit: 0.88, size: 0.16, cx: 216, cy: 72, tab: 2, panels: ['style'] },
  { photo: 'slow', text: 'COFFEE\nFIRST', font: 'Alfa Slab One', color: ACC, ls: 0.01, fit: 0.56, size: 0.15, cx: 225, cy: 150, tab: 5, panels: ['shape', 'fx'], blend: true },
];
const SS_V = { cx: 352, cy: 282, len: 0.9 * 540 }; // where the turned words end up on phone 0: down the right, behind the hair
// perspective offsets (corners TL, TR, BR, BL; x, y in text widths / heights, the app's model)
const WALL_LEFT = [0, 0.18, 0, 0.02, 0, -0.02, 0, -0.18]; // the app's Quick angles > Wall (left)
const WALL_FIT = [0, 0.18, 0, -0.14, 0, -0.02, 0, -0.18]; // after the top-right dot is dragged up
// panel contents: what the app shows in that tab (EditorScreen.kt StylePanel / ShapePanel / EffectsPanel)
const SS_PANEL = {
  style: (P, c) => {
    c.size = slider(P, 16, 104, 400, 'Size', 'text_fields', 0.2, () => '16');
    c.ls = slider(P, 16, 156, 400, 'Letter spacing', 'straighten', 0.22, () => '0.03');
    c.rot = slider(P, 16, 208, 400, 'Rotation', 'rotate_90_degrees_ccw', 0.5, v => `${Math.round(v * 360 - 180)}\u00B0`);
  },
  shape: (P, c) => {
    bx(P, 16, 108, 300, 22, 'plbl', 'Perspective warp');
    c.sw = switchEl(P, 364, 100);
    bx(P, 16, 136, 340, 18, 'psm', 'Drag the 4 corner dots to match a wall, sign or floor');
    bx(P, 16, 176, 200, 20, 'plbl', 'Quick angles');
    c.chips = chipRow(P, 16, 204, [{ label: 'Wall (right)', w: 112 }, { label: 'Wall (left)', w: 104 }, { label: 'Floor', w: 70 }, { label: 'Ceiling', w: 86 }], 36, 8);
  },
  fx: (P, c) => {
    bx(P, 16, 108, 300, 22, 'plbl', 'Blend with the photo');
    c.blend = chipRow(P, 16, 138, [{ label: 'Normal', w: 84 }, { label: 'Multiply', w: 92 }, { label: 'Screen', w: 82 }, { label: 'Overlay', w: 86 }, { label: 'Soft light', w: 98 }], 36, 8);
    bx(P, 16, 190, 400, 40, 'psm', 'Mixes the letters\u2019 colour with the photo: Multiply darkens like ink, Screen lightens like light.');
    bx(P, 16, 252, 200, 20, 'plbl', '3D look');
  },
  layer: (P, c) => { // EditorScreen.kt LayerPanel: two switch rows and the order buttons
    bx(P, 16, 106, 320, 22, 'plbl', 'Behind subject');
    bx(P, 16, 132, 330, 18, 'psm', 'Text tucks behind the detected subject');
    switchEl(P, 364, 108).set(1);
    bx(P, 16, 186, 300, 22, 'plbl', 'Visible');
    switchEl(P, 364, 180).set(1);
    chipRow(P, 16, 236, [{ ic: 'content_copy', label: 'Duplicate', w: 122 }, { ic: 'arrow_upward', label: 'Forward', w: 110 }, { ic: 'arrow_downward', label: 'Backward', w: 122 }], 40, 8);
  },
};
// first: the left-most tab shown (the app's tab row scrolls; Layer is the eighth tab)
function ssPanel(parent, kinds, tab, first = 0) {
  const P = bx(parent, 0, 656, 432, 304, 'panel');
  el('div', 'handle', P);
  const tabs = bx(P, 0, 22, 432, 72, 'tabs');
  const c = { box: {} };
  c.tp = el('div', 'tabpill', tabs);
  c.tabs = TABS.slice(first, first + 6).map(([ic, lab], j) => bx(tabs, j * 72, 0, 72, 72, 'tab', icon(ic, 22) + `<span>${lab}</span>`));
  for (const k of kinds) { c.box[k] = bx(P, 0, 0, 432, 304, ''); SS_PANEL[k](c.box[k], c); }
  c.show = (kind, pillX, sel) => {
    for (const k of kinds) vis(c.box[k], k === kind);
    S(c.tp, 'left', pillX.toFixed(2) + 'px');
    c.tabs.forEach((e, j) => e.classList.toggle('sel', j === sel));
  };
  c.show(kinds[0], tab * 72 + 7, tab);
  return c;
}
function ssScreen(i) {
  const o = SS_PH[i], ph = buildPhone(SS.track), p = { ph, o };
  const L = el('div', 'layer', ph.scr);
  statusBar(L); topBar(L, 'Edit');
  const win = bx(ph.scr, 0, 116, 432, 540, ''); Object.assign(win.style, { overflow: 'hidden', isolation: 'isolate', background: '#d8d8d8' });
  const img = src => { const e = el('img', 'abs', win); e.src = src; Object.assign(e.style, { left: '0px', top: '0px', width: '432px', height: '540px', objectFit: 'cover' }); return e; };
  img(IMG.bg(o.photo));
  // the words (the blend phone has two copies, plain and multiplied, crossfaded when Multiply is tapped)
  p.words = (o.blend ? ['normal', 'multiply'] : ['normal']).map(mode => {
    const d = el('div', 'abs', win, o.text);
    Object.assign(d.style, { left: '0px', top: '0px', fontFamily: ff(o.font), color: o.color, letterSpacing: o.ls + 'em', whiteSpace: 'pre', lineHeight: '0.95', textAlign: 'center', mixBlendMode: mode });
    return d;
  });
  img(IMG.fg(o.photo));
  // the corner dots of the perspective warp
  if (o.blend) p.dots = [0, 1, 2, 3].map(() => { const d = bx(win, 0, 0, 13, 13, ''); Object.assign(d.style, { borderRadius: '50%', background: '#fff', border: '2.5px solid #111', boxShadow: '0 0 0 1px rgba(255,255,255,0.7)' }); return d; });
  p.c = ssPanel(ph.scr, o.panels, o.tab);
  const gb = bx(ph.scr, 150, 948, 132, 4, ''); Object.assign(gb.style, { background: '#111', borderRadius: '2px', opacity: '0.85' });
  // the finger: a soft ring where it touches
  p.tap = bx(ph.scr, 0, 0, 46, 46, ''); Object.assign(p.tap.style, { borderRadius: '50%', border: '3px solid rgba(17,17,17,0.6)', background: 'rgba(17,17,17,0.1)', zIndex: '20' });
  return p;
}
// phone 1 again in dark mode: the same chrome in dark colours over the light one (the photo shows through)
function ssDark(p) {
  const D = el('div', 'abs dk', p.ph.scr); Object.assign(D.style, { left: '0px', top: '0px', width: '432px', height: '960px', zIndex: '10' });
  const top = bx(D, 0, 0, 432, 116, ''); top.style.background = '#0c0c0d';
  statusBar(D, true); topBar(D, 'Edit');
  const under = bx(D, 0, 656, 432, 304, ''); under.style.background = '#0c0c0d';
  const c = ssPanel(D, ['fx'], 4);
  c.blend.forEach((ch, j) => ch.e.classList.toggle('on', j === 1));
  const gb = bx(D, 150, 948, 132, 4, ''); Object.assign(gb.style, { background: '#f2f2f2', borderRadius: '2px', opacity: '0.85' });
  return D;
}

// ---------------- phone 2: not just people ----------------
// A photo a beat, each finished the way the app does it. The photos are the owner's (assets/extra, git-ignored, made
// by prep_extra.py). Products and food: the app's own cut-outs (photo editor > Picture > Cut-out sticker, run on the
// emulator), so the words sit behind exactly what the app finds, and the panel shows Layer > Behind subject. In the
// two forest photos the app finds no subject ("No subject was detected in this photo"), so nothing is faked behind the
// trees: the words lie on the water and on the path with Shape > Perspective warp > Floor, and the panel shows that.
const FLOOR_APP = [0.28, 0.1, -0.28, 0.1, 0, 0, 0, 0]; // EditorScreen.kt, Quick angles > Floor
// cx: the middle of the words; gy: the middle of the letters, or bottom: where the letters end (photo-window dp)
const SS_M = [
  // the photo came with this word printed behind the phones; prep_extra.py paints it out and the app's word takes its
  // place: same colour, same left and right edges and top (Archivo Black is a little wider, so it ends 10 px higher)
  { photo: 'x2027', t: 128.1, text: '2027', font: 'Archivo Black', color: '#38B6FF', fit: 0.968, cx: 212.3, bottom: 377.1, cat: 0 },
  { photo: 'xburger', t: 129.5, text: 'TASTY', font: 'Shrikhand', color: '#FFF1D8', fit: 0.9, cx: 216, gy: 178, cat: 1 },
  // vertical and bent round the tray (Style > Rotation and Shape > Curved text in the app): the circle is the tray's rim
  // fitted to the app's cut-out (centre, radius in window dp); the letters' feet tuck under it; span: degrees of rim
  { photo: 'xbiryani', t: 130.0, text: 'BIRYANI', font: 'Anton', color: '#FFB23E', cat: 1, curve: { cx: 442.3, cy: 302.3, r: 256.4, mid: 190, span: 100, tuck: 0.24 } },
  { photo: 'xpalak', t: 130.5, text: 'Fresh', font: 'Pacifico', color: '#1C6B34', fit: 0.8, cx: 216, gy: 54, cat: 1 },
  { photo: 'xriver', t: 131.0, text: 'WILD', font: 'Bebas Neue', color: '#FFD84A', fit: 0.56, cx: 236, gy: 452, cat: 2, persp: FLOOR_APP },
  { photo: 'xpath', t: 131.5, text: 'WANDER', font: 'Archivo Black', color: '#FFFFFF', fit: 0.74, cx: 196, gy: 468, cat: 2, persp: FLOOR_APP },
];
const SS_MC = [['devices', 'Products'], ['lunch_dining', 'Food'], ['forest', 'Places']]; // the chip under the title, one per kind
const SS_FADE = 16; // px of soft edge under the rising 2027
const SS_RISE = 128.42; // the 2027 digits rise from behind the phones, one after another, as the phone arrives
function ssMontage() {
  const ph = buildPhone(SS.track), m = { ph, slides: [] };
  const L = el('div', 'layer', ph.scr);
  statusBar(L); topBar(L, 'Edit');
  const win = bx(ph.scr, 0, 116, 432, 540, ''); Object.assign(win.style, { overflow: 'hidden', isolation: 'isolate', background: '#d8d8d8' });
  for (const o of SS_M) {
    const g = bx(win, 0, 0, 432, 540, ''); Object.assign(g.style, { overflow: 'hidden', isolation: 'isolate', transformOrigin: '216px 270px' });
    const img = src => { const e = el('img', 'abs', g); e.src = src; Object.assign(e.style, { left: '0px', top: '0px', width: '432px', height: '540px', objectFit: 'cover' }); return e; };
    img(IMG.bg(o.photo));
    // rising words sit in a box that ends just under where they finish (behind the phones), so they come up out of it
    const box = o.bottom != null ? bx(g, 0, 0, 432, 540, '') : g;
    if (box !== g) { // left of the first phone nothing hides the line they rise out of, so it is soft (SS_FADE px)
      const fade = `linear-gradient(to bottom, #000 calc(100% - ${SS_FADE}px), transparent)`;
      Object.assign(box.style, { overflow: 'hidden', maskImage: fade, webkitMaskImage: fade });
    }
    let w;
    if (o.curve) { // the words on a path, like the app's drawTextOnPath
      const NS = 'http://www.w3.org/2000/svg', mk = (tag, par) => par.appendChild(document.createElementNS(NS, tag));
      w = mk('svg', g); w.setAttribute('width', '432'); w.setAttribute('height', '540');
      Object.assign(w.style, { position: 'absolute', left: '0px', top: '0px', overflow: 'visible' });
      const path = mk('path', w); path.setAttribute('id', 'ssArc'); path.setAttribute('fill', 'none');
      const tx = mk('text', w); tx.setAttribute('fill', o.color); tx.style.fontFamily = ff(o.font);
      const tp = mk('textPath', tx); tp.setAttribute('href', '#ssArc'); tp.setAttribute('startOffset', '50%'); tp.setAttribute('text-anchor', 'middle'); tp.textContent = o.text;
    } else {
      w = el('div', 'abs', box, o.bottom != null ? [...o.text].map(ch => `<span style="display:inline-block">${ch}</span>`).join('') : o.text);
      Object.assign(w.style, { left: '0px', top: '0px', fontFamily: ff(o.font), color: o.color, whiteSpace: 'pre', lineHeight: '0.95', textAlign: 'center', transformOrigin: '0 0' });
    }
    if (!o.persp) img(IMG.fg(o.photo));
    m.slides.push({ o, g, box, w });
  }
  m.c = ssPanel(ph.scr, ['layer', 'shape'], 5, 2);
  m.c.sw.set(1); m.c.chips.forEach((ch, j) => ch.e.classList.toggle('on', j === 2)); // Perspective warp on, Floor
  const gb = bx(ph.scr, 150, 948, 132, 4, ''); Object.assign(gb.style, { background: '#111', borderRadius: '2px', opacity: '0.85' });
  return m;
}
// where the letters really are inside a one-line box of height oh (the line box is taller than the digits)
function glyphBox(text, fs, family, oh) {
  const cx = document.createElement('canvas').getContext('2d');
  cx.font = `${fs}px ${family}`;
  const mt = cx.measureText(text), A = mt.fontBoundingBoxAscent, D = mt.fontBoundingBoxDescent;
  const base = (oh - (A + D)) / 2 + A;
  return { top: base - mt.actualBoundingBoxAscent, bottom: base + mt.actualBoundingBoxDescent };
}

// ---------------- titles ----------------
const SS_T = [
  { lines: [[['Turn', 120.15], ['it.', 120.27]]], chip: ['text_rotate_vertical', 'Rotate to any angle', 120.5], out: 121.85 },
  { lines: [[['Put', 122.1], ['it', 122.16], ['on', 122.22]], [['a', 122.3], ['wall.', 122.36]]], chip: ['view_in_ar', 'Match a wall, sign or floor', 122.55], out: 124.25 },
  { lines: [[['Blend', 124.6], ['it', 124.72], ['in.', 124.78]]], chip: ['layers', '12 blend modes', 124.9], out: 126.9 },
  { lines: [[['Light', 127.0], ['or', 127.1], ['dark.', 127.16]]], chip: ['dark_mode', 'Follows your phone', 127.35], out: 128.15 },
  { lines: PORT ? [[['Not', 128.3], ['just', 128.38], ['people.', 128.46]]] : [[['Not', 128.3], ['just', 128.38]], [['people.', 128.46]]], chip: null, out: SS_OUT - 0.05 },
];
// callouts: frosted pills on the zoomed photo, saying what made it
const SS_C = [
  { at: [96, 232], ic: 'open_with', label: 'Drag the corners', t0: 123.35, t1: 124.08 },
  { at: [96, 232], ic: 'layers', label: 'Multiply', t0: 125.7, t1: 126.63 },
];

onBuild(() => {
  SS.st = el('div', null, LY.macro);
  Object.assign(SS.st.style, { position: 'absolute', left: '0px', top: '0px', width: W + 'px', height: H + 'px' });
  SS.track = el('div', null, SS.st);
  Object.assign(SS.track.style, { position: 'absolute', left: '0px', top: '0px', width: W + 'px', height: H + 'px', transformOrigin: '0 0' });
  SS.ph = SS_PH.map((o, i) => ssScreen(i));
  SS.dark = ssDark(SS.ph[1]);
  SS.m = ssMontage();
  SS.ov = el('div', null, SS.st);
  Object.assign(SS.ov.style, { position: 'absolute', left: '0px', top: '0px', width: W + 'px', height: H + 'px' });
  // cs: the chips under a title: its one chip, or for the montage one per kind of photo, each in while its photos show
  const mChips = T => SS_MC.map(([ic, lab], k) => {
    const i0 = SS_M.findIndex(o => o.cat === k), i1 = SS_M.findIndex(o => o.cat === k + 1);
    return Object.assign(mdChip(SS.ov, ic, lab, k ? SS_M[i0].t + 0.02 : 128.62), { out: i1 < 0 ? T.out + 0.04 : SS_M[i1].t - 0.22 });
  });
  SS.t = SS_T.map(T => ({ T, L: T.lines.map(ws => bigLine(SS.ov, ws, { size: SSG.size })), cs: T.chip ? [Object.assign(mdChip(SS.ov, T.chip[0], T.chip[1], T.chip[2]), { out: T.out + 0.04 })] : mChips(T) }));
  SS.co = SS_C.map(C => ({ C, c: mdChip(SS.ov, C.ic, C.label, C.t0) }));
});
onLoaded(() => {
  // words: one line (or two), shrunk to fit like the app
  SS.ph.forEach(p => {
    const o = p.o;
    let fs = o.size * 432;
    for (const d of p.words) d.style.fontSize = fs + 'px';
    let ow = p.words[0].offsetWidth;
    if (ow > o.fit * 432) { fs *= (o.fit * 432) / ow; for (const d of p.words) d.style.fontSize = fs.toFixed(2) + 'px'; ow = p.words[0].offsetWidth; }
    p.ow = ow; p.oh = p.words[0].offsetHeight;
    for (const d of p.words) S(d, 'transformOrigin', o.blend ? '0 0' : '50% 50%');
  });
  SS.ph[0].kV = SS_V.len / SS.ph[0].ow;
  // the montage's words: as big as fits, placed by the letters themselves (canvas metrics), not by the line box
  for (const s of SS.m.slides) {
    if (!s.g.querySelector('img').naturalWidth) throw new Error(`assets/extra/${s.o.photo}.jpg missing: run python prep_extra.py <folder>`);
    const o = s.o, d = s.w;
    if (o.curve) { // a circle round the tray, from below-left up to above-left; the size makes the words cover `span` degrees
      const C = o.curve, tx = d.querySelector('text'), cv = document.createElement('canvas').getContext('2d');
      const pt = (rb, deg) => { const a = (deg * Math.PI) / 180; return `${(C.cx + rb * Math.cos(a)).toFixed(2)} ${(C.cy + rb * Math.sin(a)).toFixed(2)}`; };
      let fs = 110, rb = C.r;
      for (let k = 0; k < 5; k++) {
        cv.font = `${fs}px ${ff(o.font)}`;
        rb = C.r - C.tuck * cv.measureText(o.text).actualBoundingBoxAscent; // the baseline just inside the rim
        d.querySelector('path').setAttribute('d', `M ${pt(rb, C.mid - 70)} A ${rb.toFixed(2)} ${rb.toFixed(2)} 0 0 1 ${pt(rb, C.mid + 70)}`);
        tx.setAttribute('font-size', fs.toFixed(2));
        if (k < 4) fs *= (rb * C.span * Math.PI / 180) / tx.getComputedTextLength();
      }
      continue;
    }
    let fs = 216; d.style.fontSize = fs + 'px';
    let ow = d.offsetWidth;
    if (ow > o.fit * 432) { fs *= (o.fit * 432) / ow; d.style.fontSize = fs.toFixed(2) + 'px'; ow = d.offsetWidth; }
    const oh = d.offsetHeight, gb = glyphBox(o.text, fs, ff(o.font), oh);
    const x = o.cx - ow / 2, y = o.bottom != null ? o.bottom - gb.bottom : o.gy - (gb.top + gb.bottom) / 2;
    S(d, 'transform', `translate(${x.toFixed(2)}px,${y.toFixed(2)}px)${o.persp ? ' ' + quadCss(ow, oh, o.persp).css : ''}`);
    if (o.bottom != null) { S(s.box, 'height', (o.bottom + 4 + SS_FADE).toFixed(1) + 'px'); SS.riseH = gb.bottom - gb.top + 8 + SS_FADE; }
  }
  SS.t.forEach(({ L, cs }) => {
    if (PORT) {
      if (L.length === 1) { L[0].place(SSG.tx, SSG.ty1); cs.forEach(c => c.place(SSG.tx - c.e.offsetWidth / 2, SSG.ty1 + 100)); }
      else { L[0].place(SSG.tx, SSG.ty2[0]); L[1].place(SSG.tx, SSG.ty2[1]); cs.forEach(c => c.place(SSG.tx - c.e.offsetWidth / 2, SSG.ty2[1] + 84)); }
    } else if (L.length === 1) { L[0].place(SSG.tx, SSG.ty1, 'l'); cs.forEach(c => c.place(SSG.tx, SSG.ty1 + 112)); }
    else { L[0].place(SSG.tx, SSG.ty2[0], 'l'); L[1].place(SSG.tx, SSG.ty2[1], 'l'); cs.forEach(c => c.place(SSG.tx, SSG.ty2[1] + 104)); }
  });
});

// a value that springs from a to b at t0 (settles in d)
const ssTo = (t, t0, d, a, b) => lerp(a, b, clamp(spr(t - t0, wOf(d)), 0, 1.02));
// the finger: shows from t0 to t1 at (x, y) in screen dp, pressed (a little smaller) for a moment at `press`
function ssTap(p, t, x, y, t0, t1, press) {
  const on = t >= t0 && t < t1;
  vis(p.tap, on); if (!on) return;
  const a = Math.min(clamp((t - t0) / 0.12), clamp((t1 - t) / 0.15)), pr = press != null && t >= press && t < press + 0.14 ? 0.84 : 1;
  op(p.tap, a);
  S(p.tap, 'transform', `translate(${(x - 23).toFixed(2)}px,${(y - 23).toFixed(2)}px) scale(${pr})`);
}
const quadOff = (a, b, u) => a.map((v, k) => lerp(v, b[k], u));

onSeek(t => {
  const on = t >= 119.99 && t < SS_END;
  vis(SS.st, on);
  if (!on) return;
  const Zm = ssZoom(t);
  S(SS.track, 'transform', `translate(${(Zm.P[0] - Zm.F[0] * Zm.z).toFixed(2)}px,${(Zm.P[1] - Zm.F[1] * Zm.z).toFixed(2)}px) scale(${Zm.z.toFixed(5)})`);
  [...SS.ph, SS.m].forEach((p, i) => {
    const q = ssPh(i, t), a = clamp(1.7 - 1.7 * q.a);
    vis(p.ph.body, a > 0.001);
    if (a <= 0.001) return;
    tf(p.ph.body, q.x, q.y, q.s); op(p.ph.body, a);
    if (!MO.probe) phoneSheen(p.ph, 0.36 + 0.00045 * (q.x - SSG.cx + 200));
  });
  // --- phone 0: the finger drags Rotation from 0 to 90 degrees; the words turn upright, run down the right side
  // and the hair flip flies over them
  {
    const p = SS.ph[0], o = p.o, e = easeIO(clamp((t - 120.62) / 0.62)), ang = 90 * e;
    const cx = lerp(o.cx, SS_V.cx, e), cy = lerp(o.cy, SS_V.cy, e), k = lerp(1, p.kV, e);
    S(p.words[0], 'transform', `translate(${(cx - p.ow / 2).toFixed(2)}px,${(cy - p.oh / 2).toFixed(2)}px) rotate(${ang.toFixed(3)}deg) scale(${k.toFixed(4)})`);
    const v = (ang + 180) / 360; p.c.rot.set(v);
    ssTap(p, t, 24 + 384 * v, 656 + 208 + 37, 120.45, 121.4, 120.55);
  }
  // --- phone 1: Perspective warp on, Wall (left), the top-right dot dragged up; then Effects > Multiply; then dark
  {
    const p = SS.ph[1], o = p.o, fx = t >= 124.5;
    p.c.show(fx ? 'fx' : 'shape', lerp(5 * 72 + 7, 4 * 72 + 7, fx ? clamp(spr(t - 124.5, wOf(0.3)), 0, 1.02) : 0), fx ? 4 : 5);
    p.c.sw.set(ssTo(t, 122.42, 0.2, 0, 1));
    p.c.chips.forEach((ch, j) => ch.e.classList.toggle('on', j === 1 && t >= 122.62));
    p.c.blend.forEach((ch, j) => ch.e.classList.toggle('on', t >= 124.98 ? j === 1 : j === 0));
    const u1 = expoInOut((t - 122.64) / 0.32, 3), u2 = expoInOut((t - 123.45) / 0.45, 3);
    const off = quadOff(quadOff(PERSP.FLAT, WALL_LEFT, u1), WALL_FIT, u2);
    const x0 = o.cx - p.ow / 2, y0 = o.cy - p.oh / 2, Q = quadCss(p.ow, p.oh, off);
    for (const d of p.words) S(d, 'transform', `translate(${x0.toFixed(2)}px,${y0.toFixed(2)}px) ${Q.css}`);
    const m = clamp((t - 125.0) / 0.3); op(p.words[0], 1 - m); op(p.words[1], m);
    const dOn = t >= 122.45 && t < 124.2;
    p.dots.forEach((d, j) => { vis(d, dOn); if (dOn) tf(d, x0 + Q.q[j][0] - 6.5, y0 + Q.q[j][1] - 6.5, clamp(spr(t - 122.45 - 0.04 * j, wOf(0.25)), 0, 1.03)); });
    // the finger: the switch, the chip, the top-right dot, the Effects tab, Multiply (screen dp: photo window + 116)
    if (t < 122.52) ssTap(p, t, 390, 772, 122.25, 122.52, 122.42);
    else if (t < 123.05) ssTap(p, t, 16 + 112 + 8 + 52, 878, 122.52, 122.95, 122.62);
    else if (t < 124.2) ssTap(p, t, x0 + Q.q[1][0], 116 + y0 + Q.q[1][1], 123.3, 124.05, 123.4);
    else if (t < 124.75) ssTap(p, t, 4 * 72 + 36, 656 + 22 + 30, 124.3, 124.68, 124.5);
    else ssTap(p, t, 16 + 84 + 8 + 46, 656 + 138 + 18, 124.8, 125.25, 124.98);
    // dark mode: from the camera hole outwards
    vis(SS.dark, t >= 127.1);
    if (t >= 127.1) S(SS.dark, 'clipPath', `circle(${(1000 * expoInOut((t - 127.1) / 0.5, 3)).toFixed(1)}px at 216px 25px)`);
  }
  // --- phone 2: a photo a beat (a hard cut on the beat, then a small settle); the 2027 digits rise as it arrives
  {
    const m = SS.m, cur = SS_M.reduce((k, o, i) => (t >= o.t ? i : k), 0), s = m.slides[cur];
    m.slides.forEach((q, i) => vis(q.g, i === cur));
    S(s.g, 'transform', cur ? `scale(${(1.045 - 0.045 * expoOut(clamp((t - s.o.t) / 0.32), 4)).toFixed(4)})` : 'none');
    if (cur === 0) [...s.w.children].forEach((d, k) => S(d, 'transform', `translateY(${((1 - clamp(spr(t - SS_RISE - 0.07 * k, wOf(0.42)), 0, 1.04)) * SS.riseH).toFixed(2)}px)`));
    // the panel: Layer > Behind subject for products and food; Shape > Perspective warp > Floor for the forest
    const tf = SS_M.find(o => o.persp).t, fl = t >= tf;
    m.c.show(fl ? 'shape' : 'layer', lerp(5 * 72 + 7, 3 * 72 + 7, fl ? clamp(spr(t - tf, wOf(0.3)), 0, 1.02) : 0), fl ? 3 : 5);
  }
  // titles and callouts (not zoomed)
  SS.t.forEach(({ T, L, cs }) => { L.forEach((l, j) => l.run(t, T.out - 0.04 * (L.length - 1 - j), -1)); cs.forEach(c => c.run(t, c.out)); });
  SS.co.forEach(({ C, c }) => {
    const shown = t >= C.t0 - 0.01 && t < C.t1 + 0.25;
    vis(c.e, shown); if (!shown) return;
    const s = ssMap(ssWin(ssPh(1, t), C.at[0], C.at[1]), Zm);
    c.place(s[0], s[1]); c.run(t, C.t1);
  });
});

// ---------------- the line ----------------
// It draws round the first phone as it comes in, travels to the second and the third, then shrinks to a short stroke where the
// logo's ridge will be (the logo stage folds it into the ridge at story 54).
(function choreographyS() {
  edgeKey(120.2, 'draw', ssRing(0), 0.45);
  edgeKey(122.0, 'travel', ssRing(1), 0.45);
  edgeKey(128.1, 'travel', ssRing(2), 0.45);
  const ridge = [[LG0.tx + (39 / 108) * LG0.T, LG0.ty + (57 / 108) * LG0.T], [LG0.tx + (63 / 108) * LG0.T, LG0.ty + (57 / 108) * LG0.T]];
  edgeKey(SS_OUT, 'morph', () => ({ pts: ridge, closed: false }), 0.36);
})();
