'use strict';
// Bars 16-20 (30-40 s): live camera, photo to sticker, 3D photo, depth clock, export, library.
// Every screen follows the app's own layout and labels (CameraScreen, StylizeSheet, WobbleScreen, DepthClockFrame,
// the video ExportSheet and its dialogs, CreationsScreen). No ad appears anywhere (the export dialog's ad card is left out).

const SC = {};
const sprU = (t, t0, d = 0.35) => clamp(spr(t - t0, wOf(d)), 0, 1.02);
// a row of auto-width pills laid out by the browser; boxes (dp) are read back once fonts are in
function flexRow(parent, x, y, h, gap, specs, mk) {
  const row = bx(parent, x, y, null, h, '');
  Object.assign(row.style, { display: 'flex', gap: gap + 'px', alignItems: 'center', whiteSpace: 'nowrap' });
  const items = specs.map(s => ({ e: mk(row, s), s, x: 0, w: 0, cx: 0 }));
  const R = { row, items, x, y, h, measure() { for (const it of items) { it.x = x + it.e.offsetLeft; it.w = it.e.offsetWidth; it.cx = it.x + it.w / 2; } } };
  onLoaded(() => R.measure());
  return R;
}
function chipEl(row, s, h = 36) {
  const e = el('div', 'chip' + (s.on ? ' on' : ''), row, pillHTML(s.ic, s.label, 17));
  Object.assign(e.style, { height: h + 'px', padding: s.ic ? '0 14px 0 10px' : '0 14px', flex: '0 0 auto', position: 'relative', boxSizing: 'border-box' });
  return e;
}
const setOn = (items, i) => items.forEach((it, k) => it.e.classList.toggle('on', k === i));
function txt(parent, x, y, w, css, html) { const e = bx(parent, x, y, w, null, '', html); e.style.cssText += css; return e; }
const GREY = '#5f6068';

// ---------------- bar 16: live camera ----------------
const CAM_LOOKS = ['Original', 'Vivid', 'Warm', 'Cool', 'Fade', 'Mono', 'Noir', 'Sepia', 'Drama', 'Matte', 'Vintage', 'Cinema'];
const CAM_TAPS = [[30.5, 1], [31.0, 6], [31.25, 8]];
const CAM_SWIPE = [30.62, 0.26, 320], CAM_SW_X = 340;
const SHUT_T = 31.75;
const camScroll = t => CAM_SWIPE[2] * expoInOut((t - CAM_SWIPE[0]) / CAM_SWIPE[1], 3);
function camLookAt(t) { let cur = 0, prev = 0, t0 = -1; for (const [a, i] of CAM_TAPS) if (t >= a) { prev = cur; cur = i; t0 = a; } return { cur, prev, t0 }; }
function camBuild(scr) {
  const L = el('div', 'layer', scr); SC.cam = L; Object.assign(L.style, { zIndex: '3', background: '#000' });
  const mk = () => {
    const w = (465 * 960) / 637, wrap = bx(L, 0, 0, 432, 960, ''); wrap.style.overflow = 'hidden';
    const im = el('img', 'abs', wrap); im.src = IMG.bg('u5');
    Object.assign(im.style, { left: ((432 - w) / 2).toFixed(1) + 'px', top: '0px', width: w.toFixed(1) + 'px', height: '960px', transformOrigin: `${(w / 2).toFixed(1)}px 400px` });
    return { wrap, im };
  };
  SC.camA = mk(); SC.camB = mk();
  statusBar(L, true);
  const rb = (x, ic) => { const b = bx(L, x, 34, 48, 48, ''); Object.assign(b.style, { borderRadius: '50%', background: 'rgba(0,0,0,0.35)', border: '1px solid rgba(255,255,255,0.25)', display: 'flex', alignItems: 'center', justifyContent: 'center', boxSizing: 'border-box' }); b.innerHTML = icon(ic, 24, '#fff'); };
  rb(8, 'close'); rb(376, 'flip_camera_android');
  const strip = bx(L, 0, 764, 432, 38, '');
  SC.camStrip = bx(strip, 0, 0, 1400, 38, '');
  SC.camRow = flexRow(SC.camStrip, 16, 0, 38, 10, CAM_LOOKS.map(l => ({ label: l })), (row, s) => {
    const e = el('div', '', row, `<span>${s.label}</span>`);
    Object.assign(e.style, { height: '38px', padding: '0 16px', borderRadius: '999px', display: 'flex', alignItems: 'center', fontSize: '14px', fontWeight: '550', flex: '0 0 auto', boxSizing: 'border-box', border: '1px solid rgba(255,255,255,0.25)', background: 'rgba(0,0,0,0.35)', color: '#fff' });
    return e;
  });
  const tabs = bx(L, 0, 816, 432, 28, ''); Object.assign(tabs.style, { display: 'flex', justifyContent: 'center', gap: '32px' });
  ['Filters', 'Masks'].forEach((n, i) => { const c = el('div', '', tabs, `<div style="font-size:14px;font-weight:600;color:#fff;opacity:${i ? 0.55 : 1}">${n}</div><div style="margin:4px auto 0;width:${i ? 0 : 18}px;height:2px;border-radius:1px;background:#fff"></div>`); c.style.textAlign = 'center'; });
  SC.shut = bx(L, 177, 856, 78, 78, ''); Object.assign(SC.shut.style, { borderRadius: '50%', border: '3px solid #fff', boxSizing: 'border-box' });
  const disc = bx(SC.shut, 4, 4, 64, 64, ''); Object.assign(disc.style, { borderRadius: '50%', background: '#fff' });
}
function camUpdate(t) {
  const on = t >= 29.98 && t < 32.45;
  vis(SC.cam, on); if (!on) return;
  // the camera opens out of the shutter ring
  const r = 39 + 1100 * expoInOut((t - 30.0) / 0.42, 4);
  S(SC.cam, 'clipPath', t < 30.42 ? `circle(${r.toFixed(1)}px at 216px 895px)` : 'none');
  const push = (1 + 0.045 * clamp((t - 30.0) / 2.4)).toFixed(5);
  const { cur, prev, t0 } = camLookAt(t);
  const u = t0 > 0 ? clamp((t - t0) / 0.34) : 1;
  const f = n => (n ? `url(#look-${CAM_LOOKS[n]})` : 'none');
  S(SC.camA.im, 'filter', f(u < 1 ? prev : cur)); S(SC.camA.im, 'transform', `scale(${push})`);
  vis(SC.camB.wrap, u < 1);
  if (u < 1) {
    // a new look is revealed by a circle that grows out of the tapped chip
    const it = SC.camRow.items[cur], cx = it.cx - camScroll(t0), rr = 1150 * expoOut(u, 4);
    S(SC.camB.im, 'filter', f(cur)); S(SC.camB.im, 'transform', `scale(${push})`);
    S(SC.camB.wrap, 'clipPath', `circle(${rr.toFixed(1)}px at ${cx.toFixed(1)}px 783px)`);
  }
  S(SC.camStrip, 'transform', `translateX(${(-camScroll(t)).toFixed(2)}px)`);
  SC.camRow.items.forEach((it, i) => { const sel = i === cur; S(it.e, 'background', sel ? '#fff' : 'rgba(0,0,0,0.35)'); S(it.e, 'color', sel ? '#111' : '#fff'); S(it.e, 'borderColor', sel ? '#fff' : 'rgba(255,255,255,0.25)'); });
  const pr = t >= SHUT_T && t < SHUT_T + 0.2 ? 1 - 0.08 * Math.sin(Math.PI * (t - SHUT_T) / 0.2) : 1;
  S(SC.shut, 'transform', `scale(${pr.toFixed(4)})`);
}

// ---------------- bar 17: photo to sticker ----------------
const STK_LOOKS = [['CARTOON', 'Cartoon', 'brush'], ['COMIC', 'Comic', 'auto_fix_normal'], ['POP', 'Pop art', 'palette'], ['PENCIL', 'Pencil', 'edit']];
const STK_DETAIL = ['Flat colour with clean ink outlines', 'Bold ink, with dotted shading', 'Loud colour and thick outlines', 'A soft pencil drawing'];
const STK_TAPS = [[33.0, 1], [33.25, 2], [33.5, 3]];
const STK_MAKE = 32.5, STK_SHOW = 32.82;
const SH = { top: 196 };
const sheetDy = t => (1 - expoOut((t - 32.0) / 0.4, 5)) * 790;
const STB = { x: 241.8, y: 336, w: 150.4, h: 188 }; // sticker inside its box (sheet at rest)
function stkBuild(scr) {
  const L = el('div', 'layer', scr); SC.stk = L; L.style.zIndex = '4';
  statusBar(L);
  bx(L, 14, 66, 28, 28, 'ink', icon('arrow_back', 26));
  txt(L, 56, 62, 300, 'font-size:22px;font-weight:600;color:#111', 'WhatsApp stickers');
  const card = bx(L, 16, 124, 400, 92, ''); Object.assign(card.style, { border: '1px solid #e2e2e6', borderRadius: '18px', boxSizing: 'border-box' });
  SC.stkCard = card;
  SC.stkCheck = bx(card, 15, 13, 24, 24, '', icon('check_circle', 22, '#555')); SC.stkCheck.style.display = 'none';
  SC.stkCount = txt(card, 16, 14, 260, 'font-size:16px;font-weight:600;color:#111', '0 of 3 stickers made');
  SC.stkFrac = txt(card, 300, 14, 84, 'font-size:14px;color:#5f6068;text-align:right', '0/30');
  const tr = bx(card, 16, 46, 368, 3, ''); Object.assign(tr.style, { background: '#dcdce0', borderRadius: '2px' });
  SC.stkFill = bx(card, 16, 46, 0, 3, ''); Object.assign(SC.stkFill.style, { background: '#111', borderRadius: '2px' });
  SC.stkNote = txt(card, 16, 60, 368, 'font-size:12px;color:#5f6068', 'WhatsApp only accepts packs with at least 3 stickers.');
  pill(L, 16, 232, 400, 44, 'outline', 'tag_faces', 'Cartoon sticker from a photo');
  SC.scrim = bx(L, 0, 0, 432, 960, ''); SC.scrim.style.background = 'rgba(0,0,0,0.32)';
  const sh = bx(L, 0, SH.top, 432, 960 - SH.top, ''); SC.sheet = sh;
  Object.assign(sh.style, { background: '#fff', borderRadius: '28px 28px 0 0' });
  const hd = bx(sh, 200, 12, 32, 4, ''); Object.assign(hd.style, { background: '#c8c8cc', borderRadius: '2px' });
  txt(sh, 20, 32, 392, 'font-size:22px;font-weight:600;color:#111', 'Cartoon sticker');
  txt(sh, 20, 66, 392, 'font-size:13.5px;line-height:1.45;color:#5f6068', 'Turn any photo into a cartoon, comic, pop-art or pencil sticker for WhatsApp. It works on people, pets and things, and runs on your phone.');
  const pb = bx(sh, 20, 134, 190, 200, ''); Object.assign(pb.style, { borderRadius: '16px', overflow: 'hidden', background: '#eee' });
  const pim = el('img', 'abs', pb); pim.src = IMG.bg('u5c'); Object.assign(pim.style, { left: '-30px', top: '-12px', width: '250px', height: '312px' });
  const sb = bx(sh, 222, 134, 190, 200, ''); Object.assign(sb.style, { borderRadius: '16px', overflow: 'hidden', background: '#f0f0f2' });
  SC.stkHint = txt(sb, 0, 92, 190, 'font-size:13px;color:#8a8a90;text-align:center', 'Your sticker');
  SC.stkImgs = STK_LOOKS.map(([k]) => {
    const w = bx(sb, STB.x - 222, STB.y - (SH.top + 134), STB.w, STB.h, '');
    const im = el('img', 'abs', w); im.src = `assets/toon/${k}.png`;
    const m = `url(${IMG.fg('u5c')})`;
    Object.assign(im.style, { left: '0px', top: '0px', width: STB.w + 'px', height: STB.h + 'px', maskImage: m, WebkitMaskImage: m, maskSize: '100% 100%', WebkitMaskSize: '100% 100%' });
    return w;
  });
  SC.stkChips = flexRow(sh, 20, 350, 36, 8, STK_LOOKS.map(([, l, ic], i) => ({ label: l, ic, on: i === 0 })), (row, s) => chipEl(row, s));
  SC.stkDetail = txt(sh, 20, 398, 392, 'font-size:13px;color:#5f6068', STK_DETAIL[0]);
  SC.stkMake = pill(sh, 20, 428, 392, 52, 'black', 'auto_awesome', 'Make it');
  pill(sh, 20, 492, 392, 48, 'outline', null, 'Make a pack of 3 (Cartoon, Comic, Pop art)');
  pill(sh, 20, 548, 392, 48, 'outline', null, 'Choose another photo');
}
function stkLookAt(t) { let cur = 0, prev = 0, t0 = -1; for (const [a, i] of STK_TAPS) if (t >= a) { prev = cur; cur = i; t0 = a; } return { cur, prev, t0 }; }
function stkUpdate(t) {
  const on = t >= 31.98 && t < 34.42;
  vis(SC.stk, on); if (!on) return;
  // the screen rises with its sheet
  const e = expoOut((t - 32.0) / 0.4, 5);
  S(SC.stk, 'clipPath', e < 1 ? `inset(${((1 - e) * 100).toFixed(2)}% 0 0 0)` : 'none');
  S(SC.sheet, 'transform', `translateY(${sheetDy(t).toFixed(2)}px)`);
  SC.stkHint.textContent = t >= STK_MAKE ? 'Drawing…' : 'Your sticker';
  vis(SC.stkHint, t < STK_SHOW + 0.2);
  const { cur, prev, t0 } = stkLookAt(t), u = t0 > 0 ? clamp((t - t0) / 0.2) : 1;
  SC.stkImgs.forEach((w, i) => {
    const show = t >= STK_SHOW && (i === cur || (u < 1 && i === prev));
    vis(w, show); if (!show) return;
    if (i === cur && u < 1) { S(w, 'zIndex', '2'); S(w, 'clipPath', `inset(0 0 ${((1 - expoInOut(u, 4)) * 100).toFixed(2)}% 0)`); }
    else if (i === cur && t < STK_SHOW + 0.32) { S(w, 'zIndex', '2'); S(w, 'clipPath', `circle(${(130 * expoOut((t - STK_SHOW) / 0.32, 4)).toFixed(1)}px at 50% 46%)`); }
    else { S(w, 'zIndex', '1'); S(w, 'clipPath', 'none'); }
  });
  setOn(SC.stkChips.items, cur);
  if (SC.stkDetail.textContent !== STK_DETAIL[cur]) SC.stkDetail.textContent = STK_DETAIL[cur];
  const pr = t >= STK_MAKE && t < STK_MAKE + 0.16 ? 1 - 0.04 * Math.sin(Math.PI * (t - STK_MAKE) / 0.16) : 1;
  S(SC.stkMake, 'transform', `scale(${pr.toFixed(4)})`);
}

// ---------------- bar 18a: 3D photo ----------------
const D3 = { pv: { x: 16, y: 124, w: 400, h: 500 }, CW: 800, CH: 1000, n: 'campus' };
const D3_DRAG = [34.3, 34.68], D3_ORBIT_T = 34.85;
const d3Strength = t => lerp(0.5, 1.0, expoInOut((t - D3_DRAG[0]) / (D3_DRAG[1] - D3_DRAG[0]), 3));
const d3Frac = s => (s - 0.1) / 0.9;
const SL = { x: 16, y: 690, w: 400 }; // Depth slider
const slX = f => SL.x + 8 + (SL.w - 16) * f, slY = SL.y + 37.5;
function swing(x) { const u = ((x % 1) + 1) % 1, p = u < 0.5 ? u * 2 : (1 - u) * 2; return easeIO(p) * 2 - 1; }
function d3Motion(t) {
  const x = (t - 34.0) / 1.5;
  const w = [swing(x + 0.25), 0.35 * swing(2 * x + 0.25)], o = [swing(x + 0.25), 0.6 * swing(x)];
  const e = expoInOut((t - D3_ORBIT_T) / 0.35, 3);
  return [lerp(w[0], o[0], e), lerp(w[1], o[1], e)];
}
function d3Build(scr) {
  const L = el('div', 'layer', scr); SC.d3 = L; L.style.zIndex = '5';
  statusBar(L);
  bx(L, 14, 68, 28, 28, 'ink', icon('close', 26));
  txt(L, 56, 62, 300, 'font-size:22px;font-weight:600;color:#111', '3D photo');
  SC.d3cv = el('canvas', 'abs', L); SC.d3cv.width = D3.CW; SC.d3cv.height = D3.CH;
  Object.assign(SC.d3cv.style, { left: D3.pv.x + 'px', top: D3.pv.y + 'px', width: D3.pv.w + 'px', height: D3.pv.h + 'px', borderRadius: '20px' });
  SC.d3Chips = flexRow(L, 16, 638, 36, 8, [['Wobble', 'waves'], ['Orbit', '3d_rotation'], ['Push', 'zoom_in'], ['Tilt', 'smartphone']].map(([l, ic], i) => ({ label: l, ic, on: i === 0 })), (row, s) => chipEl(row, s));
  SC.d3Sl = slider(L, SL.x, SL.y, SL.w, 'Depth', 'layers', d3Frac(0.5), f => `${Math.round((0.1 + 0.9 * f) * 100)}`);
  txt(L, 16, 754, 200, 'font-size:14px;font-weight:600;color:#111', 'Music');
  flexRow(L, 16, 780, 36, 8, [['None', 'volume_off', 1], ['Glow', 'music_note'], ['Pulse', 'music_note'], ['My song…', 'audiotrack']].map(([l, ic, on]) => ({ label: l, ic, on })), (row, s) => chipEl(row, s));
  pill(L, 16, 840, 400, 52, 'black', null, 'Save as video');
}
function plateOf(bg, fg, W = 1080, H = 1350) {
  const mkc = () => { const c = document.createElement('canvas'); c.width = W; c.height = H; return [c, c.getContext('2d')]; };
  // the photo with the subject filled from around it (a stand-in for the app's SubjectPlate)
  const [M, mc] = mkc();
  for (let k = 0; k < 16; k++) { const a = (k / 16) * Math.PI * 2; mc.drawImage(fg, 26 * Math.cos(a), 26 * Math.sin(a), W, H); }
  const [Pl, pc] = mkc();
  pc.drawImage(bg, 0, 0, W, H); pc.globalCompositeOperation = 'destination-out'; pc.drawImage(M, 0, 0); pc.globalCompositeOperation = 'source-over';
  for (const b of [14, 30, 60, 110]) { const [T, tc] = mkc(); tc.filter = `blur(${b}px)`; tc.drawImage(Pl, 0, 0); pc.globalCompositeOperation = 'destination-over'; pc.drawImage(T, 0, 0); }
  pc.globalCompositeOperation = 'destination-over'; pc.drawImage(bg, 0, 0, W, H); pc.globalCompositeOperation = 'source-over';
  return Pl;
}
function d3Prep() {
  const fg = SC.d3img.fg, W = 1080, H = 1350, Pl = plateOf(SC.d3img.bg, fg);
  const mkc = () => { const c = document.createElement('canvas'); c.width = W; c.height = H; return [c, c.getContext('2d')]; };
  // middle plane: the words
  const [Tx, xc] = mkc();
  xc.font = `${Math.round(0.2 * W)}px ${ff('Anton')}`; xc.textAlign = 'center'; xc.textBaseline = 'middle'; xc.fillStyle = '#fff'; xc.letterSpacing = '6px';
  xc.fillText('WEEKEND', W / 2, H * 0.27);
  SC.d3planes = { back: Pl, mid: Tx, front: fg };
}
function d3Draw(t) {
  const c = SC.d3cv.getContext('2d'), W = D3.CW, H = D3.CH, P = SC.d3planes, s = d3Strength(t);
  const [mx, my] = d3Motion(t), travel = s * W * 0.035;
  c.setTransform(1, 0, 0, 1, 0, 0); c.fillStyle = '#000'; c.fillRect(0, 0, W, H);
  const layer = (b, depth, zoom, covers) => {
    const bw = b.naturalWidth || b.width, extra = covers ? (2 * Math.abs(depth) * travel) / W + 0.02 + Math.abs(zoom) : 0, k = (W / bw) * (1 + extra);
    c.setTransform(k, 0, 0, k, W / 2 + mx * travel * depth, H / 2 + my * travel * depth * 0.7);
    c.drawImage(b, -bw / 2, -(b.naturalHeight || b.height) / 2);
  };
  layer(P.back, -1.0, 0.03, true); layer(P.mid, -0.45, 0.05); layer(P.front, 0.35, 0.07);
  c.setTransform(1, 0, 0, 1, 0, 0);
}
function d3Update(t) {
  const on = t >= 33.98 && t < 35.45;
  vis(SC.d3, on); if (!on) return;
  // unfolds from the Depth slider line
  const e = expoOut((t - 34.0) / 0.4, 5), yA = slY * (1 - e), yB = slY + (960 - slY) * e;
  S(SC.d3, 'clipPath', e < 1 ? `inset(${yA.toFixed(1)}px 0 ${(960 - yB).toFixed(1)}px 0)` : 'none');
  d3Draw(t);
  SC.d3Sl.set(d3Frac(d3Strength(t)));
  setOn(SC.d3Chips.items, t >= D3_ORBIT_T ? 1 : 0);
}

// ---------------- bar 18b: depth clock ----------------
const DK = { fr: { x: 91, y: 130, w: 250, h: 556 }, CW: 500, CH: 1112, n: 'soft', iw: 1080, ih: 1350, size: 0.42, base: 0.228, par: { back: -6, clock: -2, front: 5 } };
const DK_T = 35.0, DK_HOME_T = 35.5;
const dkTilt = t => Math.sin((2 * Math.PI * (t - DK_T)) / 1.5);
function dkBuild(scr) {
  const L = el('div', 'layer', scr); SC.dk = L; L.style.zIndex = '7';
  statusBar(L);
  bx(L, 14, 68, 28, 28, 'ink', icon('close', 26));
  txt(L, 56, 56, 360, 'font-size:22px;font-weight:600;color:#111', 'Frame your clock');
  txt(L, 56, 88, 360, 'font-size:12px;color:#5f6068', 'Drag to move, pinch to zoom. Tilt the phone to see the depth.');
  SC.dkcv = el('canvas', 'abs', L); SC.dkcv.width = DK.CW; SC.dkcv.height = DK.CH;
  Object.assign(SC.dkcv.style, { left: DK.fr.x + 'px', top: DK.fr.y + 'px', width: DK.fr.w + 'px', height: DK.fr.h + 'px', borderRadius: '28px', boxShadow: '0 0 0 1px #d8d8dc' });
  SC.dkChips = flexRow(L, 16, 700, 36, 8, [{ label: 'Lock screen', on: 1 }, { label: 'Lock & home' }], (row, s) => chipEl(row, s));
  SC.dkNote = txt(L, 16, 746, 400, 'font-size:12px;line-height:1.4;color:#5f6068', '');
  txt(L, 16, 784, 400, 'font-size:12px;line-height:1.4;color:#5f6068', "Your phone still draws its own clock on the lock screen; Android doesn't let apps hide it. Pick the small clock style in your phone's lock-screen settings and keep yours clear of it.");
  pill(L, 16, 846, 400, 52, 'black', null, 'Set depth clock');
}
// photo window in the frame: cover by height, centred
const dkK = () => DK.CH / DK.ih, dkX0 = () => (DK.CW - DK.iw * dkK()) / 2;
// The clock as it was styled in the editor chapter (ClockPanel: Colour yellow, Effect Gradient): Anton, letter
// spacing 0.08 em, its digits falling from a light tint of the colour to a deeper shade (DepthClock.applyEffect:
// toward white 40 % at the top of the line box, toward black 30 % at its bottom). grad 0..1 blends from the plain
// colour to the gradient; col is the plain colour.
const CK_WHITE = [255, 255, 255], CK_YEL = [255, 213, 79];
const ckMix = (a, b, u) => a.map((v, i) => Math.round(lerp(v, b[i], u)));
const ckRGB = a => `rgb(${a[0]},${a[1]},${a[2]})`;
function clockText(c, x, base, size, col, grad) {
  c.textAlign = 'center'; c.textBaseline = 'alphabetic';
  c.font = `${size.toFixed(1)}px ${ff('Anton')}`; c.letterSpacing = (0.08 * size).toFixed(2) + 'px';
  if (grad > 0.001) {
    const g = c.createLinearGradient(0, base - 1.0 * size, 0, base + 0.22 * size);
    g.addColorStop(0, ckRGB(ckMix(col, ckMix(col, CK_WHITE, 0.4), grad)));
    g.addColorStop(1, ckRGB(ckMix(col, ckMix(col, [0, 0, 0], 0.3), grad)));
    c.fillStyle = g;
  } else c.fillStyle = ckRGB(col);
  c.fillText('9:41', x, base);
  c.letterSpacing = '0px';
}
function dkDraw(t, riseT = DK_T + 0.14) {
  const c = SC.dkcv.getContext('2d'), W = DK.CW, H = DK.CH, k = dkK(), x0 = dkX0(), tl = dkTilt(t);
  c.setTransform(1, 0, 0, 1, 0, 0); c.fillStyle = '#000'; c.fillRect(0, 0, W, H);
  const ph = (img, dx) => c.drawImage(img, x0 + dx - 8, -6, DK.iw * k + 16, DK.ih * k + 12);
  ph(SC.dkPlate, DK.par.back * tl);
  // the clock (centred; "Show date" off) rises in behind her
  const e = sprU(t, riseT, 0.4), size = DK.size * W, base = DK.base * H;
  c.save(); c.beginPath(); c.rect(0, base - 0.85 * size, W, 0.85 * size + 0.01 * H); c.clip();
  clockText(c, W / 2 + DK.par.clock * tl, base + (1 - e) * 0.9 * size, size, CK_YEL, 1);
  c.restore();
  ph(SC.dkimg.fg, DK.par.front * tl);
}
function dkUpdate(t) {
  const on = t >= 34.98 && t < 36.45;
  vis(SC.dk, on); if (!on) return;
  const r = 1150 * expoInOut((t - DK_T) / 0.45, 4);
  S(SC.dk, 'clipPath', t < DK_T + 0.45 ? `circle(${r.toFixed(1)}px at 216px 260px)` : 'none');
  dkDraw(t);
  const home = t >= DK_HOME_T ? 1 : 0;
  setOn(SC.dkChips.items, home);
  const note = home ? 'In the next screen choose the option with the lock screen. The clock shows on both screens.' : 'In the next screen choose the option with the lock screen. Home then shows the photo, without the clock.';
  if (SC.dkNote.textContent !== note) SC.dkNote.textContent = note;
}

// ---------------- bar 19: export ----------------
const EXP_T = 36.0, EXP_4K = 36.25, EXP_60 = 36.5, EXP_GO = 36.75, RUN_T = 37.0, RUN_D = 0.62, DONE_T = 37.7, DONE_TAP = 37.95;
// the app's own numbers: autoBitrate = w * h * fps * 0.14 (4:5 project), size = (video + 128 kbps sound) * 12 s
const mbps = (side, fps) => (side * side * 1.25 * fps * 0.14) / 1e6;
const estMB = (side, fps) => ((mbps(side, fps) + 0.128) * 12) / 8;
const fmtMB = v => (v < 10 ? v.toFixed(1) : Math.round(v)) + ' MB';
const expDy = t => (1 - expoOut((t - EXP_T) / 0.4, 5)) * 640 + 680 * expoIn((t - RUN_T + 0.04) / 0.3, 4);
const runP = t => easeIO(clamp((t - RUN_T - 0.05) / RUN_D));
const DLG = { x: 40, y: 360, w: 352 };
function expBuild(scr) {
  const L = el('div', 'layer', scr); SC.exp = L; Object.assign(L.style, { zIndex: '8', background: 'transparent' });
  SC.expScrim = bx(L, 0, 0, 432, 960, ''); SC.expScrim.style.background = 'rgba(0,0,0,0.32)';
  const sh = bx(L, 0, 340, 432, 620, ''); SC.expSheet = sh; Object.assign(sh.style, { background: '#fff', borderRadius: '28px 28px 0 0' });
  const Y = y => y - 340;
  const hd = bx(sh, 200, 12, 32, 4, ''); Object.assign(hd.style, { background: '#c8c8cc', borderRadius: '2px' });
  txt(sh, 20, Y(366), 392, 'font-size:22px;font-weight:600;color:#111', 'Export video');
  txt(sh, 20, Y(408), 320, 'font-size:15px;font-weight:550;color:#111', 'Export sound only');
  txt(sh, 20, Y(430), 320, 'font-size:12.5px;color:#5f6068', "Saves the video's sound as an .m4a in Music");
  switchEl(sh, 360, Y(410)).set(0);
  flexRow(sh, 20, Y(464), 34, 8, [{ label: 'Auto', ic: 'auto_awesome' }, { label: 'Manual', ic: 'tune', on: 1 }], (row, s) => chipEl(row, s, 34));
  txt(sh, 20, Y(510), 200, 'font-size:14px;font-weight:600;color:#111', 'Resolution');
  SC.expRes = flexRow(sh, 20, Y(532), 34, 8, [['720p', 'hd'], ['1080p', 'high_quality', 1], ['2K', 'high_quality'], ['4K', 'high_quality']].map(([l, ic, on]) => ({ label: l, ic, on })), (row, s) => chipEl(row, s, 34));
  txt(sh, 20, Y(578), 200, 'font-size:14px;font-weight:600;color:#111', 'Frame rate');
  SC.expFps = flexRow(sh, 20, Y(600), 34, 8, [24, 25, 30, 50].map(r => ({ label: `${r} fps`, ic: 'speed', on: r === 30 })), (row, s) => chipEl(row, s, 34));
  SC.expFps2 = flexRow(sh, 20, Y(642), 34, 8, [{ label: '60 fps', ic: 'speed' }], (row, s) => chipEl(row, s, 34));
  SC.expQ = slider(sh, 20, Y(686), 392, 'Quality', 'high_quality', 0, () => '');
  SC.expQv = SC.expQ.g.querySelector('.slv'); SC.expQv.style.width = '170px'; SC.expQv.style.left = '222px';
  SC.expNote = txt(sh, 20, Y(744), 392, 'font-size:12px;color:#5f6068', 'Bigger sizes and higher frame rates take longer to make.');
  SC.expEst = txt(sh, 20, Y(768), 392, 'font-size:14px;font-weight:600;color:#111', '');
  txt(sh, 20, Y(800), 320, 'font-size:15px;font-weight:550;color:#111', 'Made with Hinterlay mark');
  txt(sh, 20, Y(822), 320, 'font-size:12.5px;color:#5f6068', 'A small corner mark that helps friends find the app');
  switchEl(sh, 360, Y(802)).set(1);
  SC.expGo = pill(sh, 20, Y(860), 392, 52, 'black', 'share', 'Export');
  // "Making your video" (the app shows an ad card under the progress: left out here)
  const run = bx(L, DLG.x, DLG.y, DLG.w, 196, ''); SC.run = run;
  Object.assign(run.style, { background: '#f3f3f5', borderRadius: '28px' });
  txt(run, 24, 24, 304, 'font-size:22px;font-weight:500;color:#111', 'Making your video');
  const tk = bx(run, 24, 78, 304, 6, ''); Object.assign(tk.style, { background: '#dcdce0', borderRadius: '3px' });
  SC.runFill = bx(run, 24, 78, 0, 6, ''); Object.assign(SC.runFill.style, { background: '#111', borderRadius: '3px' });
  SC.monkey = sv('svg', { width: 60, height: 80, viewBox: '-30 -6 60 80', style: 'position:absolute;left:0;top:0;overflow:visible' }, run);
  SC.monkeyG = sv('g', null, SC.monkey);
  SC.monkeyG.innerHTML = '<path d="M-5,0 L-6,13 M5,0 L6,13" stroke="#111" stroke-width="3.2" stroke-linecap="round" fill="none"/>' +
    '<circle cx="-11" cy="21" r="4.6" fill="#111"/><circle cx="11" cy="21" r="4.6" fill="#111"/><circle cx="-11" cy="21" r="2" fill="#fff"/><circle cx="11" cy="21" r="2" fill="#fff"/>' +
    '<circle cx="0" cy="22" r="11" fill="#111"/><ellipse cx="0" cy="25.5" rx="7.6" ry="6.6" fill="#fff"/>' +
    '<circle cx="-3.1" cy="23.4" r="1.5" fill="#111"/><circle cx="3.1" cy="23.4" r="1.5" fill="#111"/>' +
    '<path d="M-3.2,27.6 Q0,30.4 3.2,27.6" stroke="#111" stroke-width="1.3" fill="none" stroke-linecap="round"/>' +
    '<ellipse cx="0" cy="42" rx="8" ry="10" fill="#111"/><path d="M-4,50 L-6,57 M4,50 L6,57" stroke="#111" stroke-width="3" stroke-linecap="round"/>' +
    '<path d="M6,47 C16,52 19,40 12,37" stroke="#111" stroke-width="2.4" fill="none" stroke-linecap="round"/>';
  const ban = sv('svg', { width: 22, height: 26, viewBox: '0 0 22 26', style: 'position:absolute;left:318px;top:80px;overflow:visible' }, run);
  ban.innerHTML = '<path d="M10,0 L10,5" stroke="#111" stroke-width="1.5"/><path d="M10,5 C2,7 1,18 8,24 C5,17 7,9 13,6 Z" fill="#fff" stroke="#111" stroke-width="1.6" stroke-linejoin="round"/>';
  SC.runPct = txt(run, 24, 158, 304, 'font-size:12.5px;color:#5f6068', '');
  // "Ready to share"
  const dn = bx(L, DLG.x, DLG.y - 30, DLG.w, 286, ''); SC.done = dn;
  Object.assign(dn.style, { background: '#f3f3f5', borderRadius: '28px' });
  txt(dn, 24, 24, 304, 'font-size:22px;font-weight:500;color:#111', 'Ready to share');
  txt(dn, 24, 62, 304, 'font-size:14px;color:#5f6068', 'Saved to Movies/Hinterlay');
  SC.share1 = pill(dn, 24, 102, 304, 44, 'black', null, 'Share to Story');
  pill(dn, 24, 154, 304, 44, 'outline', 'share', 'Share');
  SC.doneBtn = pill(dn, 24, 206, 304, 40, '', null, 'Done'); SC.doneBtn.style.color = '#111';
}
function expUpdate(t) {
  const on = t >= 35.98 && t < 38.45;
  vis(SC.exp, on); if (!on) return;
  const e0 = expoOut((t - EXP_T) / 0.4, 5);
  S(SC.exp, 'clipPath', e0 < 1 ? `inset(${((1 - e0) * 100).toFixed(2)}% 0 0 0)` : 'none');
  S(SC.expSheet, 'transform', `translateY(${expDy(t).toFixed(2)}px)`);
  vis(SC.expSheet, t < RUN_T + 0.4);
  const res = t >= EXP_4K ? 3 : 1, fps = t >= EXP_60 ? 60 : 30, side = res === 3 ? 2160 : 1080;
  setOn(SC.expRes.items, res); setOn(SC.expFps.items, fps === 30 ? 2 : -1); setOn(SC.expFps2.items, fps === 60 ? 0 : -1);
  const q = mbps(side, fps);
  SC.expQ.set((q - 1) / 99); const qs = `Auto · ${q.toFixed(1)} Mbps`; if (SC.expQv.textContent !== qs) SC.expQv.textContent = qs;
  const es = `Estimated file size: ${fmtMB(estMB(side, fps))}`; if (SC.expEst.textContent !== es) SC.expEst.textContent = es;
  S(SC.expNote, 'clipPath', `inset(0 ${((1 - expoOut((t - EXP_4K) / 0.3, 5)) * 100).toFixed(1)}% 0 0)`);
  const pr = t >= EXP_GO && t < EXP_GO + 0.16 ? 1 - 0.04 * Math.sin((Math.PI * (t - EXP_GO)) / 0.16) : 1;
  S(SC.expGo, 'transform', `scale(${pr.toFixed(4)})`);
  // the dialog unfolds from its middle, then becomes "Ready to share"
  const ru = expoOut((t - RUN_T) / 0.3, 5), runOn = t >= RUN_T && t < DONE_T + 0.02;
  vis(SC.run, runOn);
  if (runOn) {
    S(SC.run, 'clipPath', `inset(${((1 - ru) * 50).toFixed(2)}% 0 ${((1 - ru) * 50).toFixed(2)}% 0 round 28px)`);
    const p = runP(t), hx = 24 + 304 * p;
    S(SC.runFill, 'width', (304 * p).toFixed(1) + 'px');
    const sw = Math.sin((t - RUN_T) * 2 * Math.PI * 1.7) * (6 + 8 * p), bob = p >= 1 ? -3 * Math.abs(Math.sin((t - RUN_T) * 14)) : 0;
    SC.monkeyG.setAttribute('transform', `translate(${hx.toFixed(1)},${(81 + bob).toFixed(1)}) rotate(${sw.toFixed(2)})`);
    const ps = `${Math.round(p * 100)}% · keep the app open`; if (SC.runPct.textContent !== ps) SC.runPct.textContent = ps;
  }
  const doneOn = t >= DONE_T;
  vis(SC.done, doneOn);
  if (doneOn) { const du = expoOut((t - DONE_T) / 0.28, 5); S(SC.done, 'clipPath', `inset(${((1 - du) * 50).toFixed(2)}% 0 ${((1 - du) * 50).toFixed(2)}% 0 round 28px)`); }
  const dp = t >= DONE_TAP && t < DONE_TAP + 0.14 ? 1 - 0.05 * Math.sin((Math.PI * (t - DONE_TAP)) / 0.14) : 1;
  S(SC.doneBtn, 'transform', `scale(${dp.toFixed(4)})`);
}

// ---------------- bar 20: library, folders and search ----------------
const LIB_T = 38.0, SRCH_T = 38.5, LT_T = 38.72, LT_DT = 0.065, FILT_T = 39.0;
const LCARDS = [ // newest first; 'trip' = in the Trips folder
  { n: 'soft', video: '0:12', text: 'SOFT LIFE', font: 'Abril Fatface', y: 0.16 },
  { n: 'u3', text: 'SALT AIR', font: 'Bebas Neue', y: 0.2, trip: 1 },
  { n: 'chill', text: 'OUT OF OFFICE', font: 'Anton', y: 0.2 },
  { n: 'ride', text: 'RIDE OR DIE', font: 'Bebas Neue', y: 0.22, trip: 1 },
  { n: 'campus', video: '0:06', text: 'WEEKEND', font: 'Anton', y: 0.27 },
  { n: 'u4', text: 'CEO', font: 'Anton', y: 0.18 },
];
const LG = { x: [16, 222], w: 194, h: 242, row: 274 };
const libY0 = s => (s ? 200 : 376);
function cardPos(i, t) {
  // before the search: grid order; after: matches move up, the rest fold away
  const pre = [LG.x[i % 2], libY0(0) + Math.floor(i / 2) * LG.row];
  if (t < FILT_T) return { x: pre[0], y: pre[1], k: 1 };
  const m = LCARDS.filter(c => c.trip), j = m.indexOf(LCARDS[i]);
  const e = sprU(t, FILT_T + 0.1, 0.4);
  if (j < 0) return { x: pre[0], y: pre[1], k: 1 - clamp(expoInOut((t - FILT_T) / 0.2, 3)) };
  return { x: lerp(pre[0], LG.x[j % 2], e), y: lerp(pre[1], libY0(1) + Math.floor(j / 2) * LG.row, e), k: 1 };
}
function libBuild(scr) {
  const L = el('div', 'layer', scr); SC.lib = L; L.style.zIndex = '9';
  statusBar(L);
  SC.libTitle = txt(L, 16, 62, 300, 'font-size:24px;font-weight:600;color:#111', 'Library');
  SC.libSearchIc = bx(L, 380, 66, 28, 28, 'ink', icon('search', 26));
  // search field
  const sf = bx(L, 16, 58, 400, 56, ''); SC.sf = sf;
  Object.assign(sf.style, { borderRadius: '28px', border: '1.5px solid #111', boxSizing: 'border-box', background: '#fff' });
  bx(sf, 16, 15, 24, 24, 'ink', icon('search', 24));
  SC.sfPh = txt(sf, 52, 17, 300, 'font-size:15px;color:#8a8a90', 'Search words, dates, photo or video');
  SC.sfTx = txt(sf, 52, 15, 300, 'font-size:17px;color:#111;font-weight:500', '');
  SC.sfCaret = bx(sf, 52, 16, 2, 24, ''); SC.sfCaret.style.background = '#111';
  bx(sf, 360, 15, 24, 24, 'ink', icon('close', 24));
  SC.libChips = flexRow(L, 16, 128, 36, 8, [{ label: 'All · 30', ic: 'photo_library', on: 1 }, { label: 'Trips · 2', ic: 'folder' }, { label: 'New folder', ic: 'create_new_folder' }], (row, s) => chipEl(row, s));
  SC.drafts = bx(L, 0, 176, 432, 190, '');
  txt(SC.drafts, 16, 0, 200, 'font-size:16px;font-weight:600;color:#111', 'Drafts');
  [['u2', 'Today'], ['lol', '2 days ago'], ['chill', '3 days ago']].forEach(([n, lab], i) => {
    const c = bx(SC.drafts, 16 + i * 112, 30, 100, 124, 'card'); const im = el('img', 'abs', c); im.src = IMG.bg(n); Object.assign(im.style, { left: '0', top: '0', width: '100%', height: '100%', objectFit: 'cover' });
    txt(SC.drafts, 16 + i * 112, 160, 100, 'font-size:12px;color:#5f6068', lab);
  });
  SC.creH = txt(L, 16, 348, 200, 'font-size:16px;font-weight:600;color:#111', 'Creations');
  SC.cardComps = [];
  SC.cards = LCARDS.map(cd => {
    const g = bx(L, 0, 0, LG.w, LG.h + 26, '');
    const c = bx(g, 0, 0, LG.w, LG.h, 'card');
    SC.cardComps.push(composite(c, { photo: cd.n, w: LG.w, h: LG.h, text: cd.text, font: cd.font, color: '#fff', size: cd.text.length > 8 ? 0.16 : 0.2, y: cd.y }));
    if (cd.video) {
      const b = bx(c, LG.w / 2 - 22, LG.h / 2 - 22, 44, 44, ''); Object.assign(b.style, { borderRadius: '50%', background: 'rgba(0,0,0,0.42)', display: 'flex', alignItems: 'center', justifyContent: 'center' }); b.innerHTML = icon('play_arrow', 28, '#fff');
      txt(c, 10, LG.h - 26, 60, 'font-size:12px;font-weight:600;color:#fff', cd.video);
    }
    txt(g, 2, LG.h + 6, 190, 'font-size:12.5px;color:#5f6068', 'Dec 23, 2026');
    return g;
  });
  // keyboard (typing the search)
  const kb = bx(L, 0, 640, 432, 320, ''); SC.kb = kb; kb.style.background = '#eceef1';
  const rows = ['qwertyuiop', 'asdfghjkl', 'zxcvbnm']; SC.keys = {};
  rows.forEach((r, ri) => { const kw = 38, gap = 5.2, x0 = (432 - (r.length * kw + (r.length - 1) * gap)) / 2; [...r].forEach((ch, i) => { const k = bx(kb, x0 + i * (kw + gap), 14 + ri * 58, kw, 48, ''); Object.assign(k.style, { background: '#fff', borderRadius: '8px', display: 'flex', alignItems: 'center', justifyContent: 'center', fontSize: '20px', color: '#111' }); k.textContent = ch; SC.keys[ch] = k; }); });
  const sp = bx(kb, 108, 190, 216, 48, ''); Object.assign(sp.style, { background: '#fff', borderRadius: '8px' });
  const go = bx(kb, 340, 190, 76, 48, ''); Object.assign(go.style, { background: '#111', borderRadius: '24px', display: 'flex', alignItems: 'center', justifyContent: 'center' }); go.innerHTML = icon('search', 22, '#fff');
}
function libUpdate(t) {
  const on = t >= 37.98 && t < 40.7;
  vis(SC.lib, on); if (!on) return;
  // slides in under the line sweeping right to left
  const e = expoInOut((t - LIB_T) / 0.34, 4);
  S(SC.lib, 'clipPath', e < 1 ? `inset(0 0 0 ${((1 - e) * 100).toFixed(2)}%)` : 'none');
  const so = t >= SRCH_T, su = expoOut((t - SRCH_T) / 0.26, 5);
  vis(SC.libTitle, !so || su < 0.5); vis(SC.libSearchIc, !so || su < 0.5);
  vis(SC.sf, so);
  if (so) S(SC.sf, 'clipPath', `inset(0 ${((1 - su) * 50).toFixed(2)}% 0 ${((1 - su) * 50).toFixed(2)}% round 28px)`);
  const n = clamp(Math.floor((t - LT_T) / LT_DT) + 1, 0, 4), typed = 'trip'.slice(0, t >= LT_T ? n : 0);
  if (SC.sfTx.textContent !== typed) SC.sfTx.textContent = typed;
  vis(SC.sfPh, !typed);
  S(SC.sfCaret, 'left', (52 + (SC.sfTx.offsetWidth || 0) + (typed ? 1 : 0)) + 'px');
  vis(SC.sfCaret, so && Math.floor((t - SRCH_T) * 3) % 2 === 0 || (t >= LT_T && t < LT_T + 0.3));
  // keyboard rises with the search; each letter lights its key
  vis(SC.kb, so);
  if (so) S(SC.kb, 'transform', `translateY(${((1 - expoOut((t - SRCH_T - 0.04) / 0.3, 5)) * 330).toFixed(2)}px)`);
  [...'trip'].forEach((ch, i) => { const tk = LT_T + i * LT_DT; S(SC.keys[ch], 'background', t >= tk && t < tk + 0.09 ? '#c9ccd2' : '#fff'); });
  // a search hides the drafts and filters the grid
  const fe = clamp(expoOut((t - FILT_T) / 0.3, 5));
  vis(SC.drafts, fe < 1); S(SC.drafts, 'clipPath', `inset(0 0 ${(fe * 100).toFixed(1)}% 0)`);
  S(SC.creH, 'transform', `translateY(${(-176 * sprU(t, FILT_T + 0.06, 0.4)).toFixed(2)}px)`);
  SC.cards.forEach((g, i) => {
    const p = cardPos(i, t);
    S(g, 'left', p.x.toFixed(1) + 'px'); S(g, 'top', p.y.toFixed(1) + 'px');
    vis(g, p.k > 0.01); S(g, 'clipPath', p.k < 1 ? `inset(0 0 ${((1 - p.k) * 100).toFixed(1)}% 0)` : 'none');
    S(g, 'transform', `scale(${(0.94 + 0.06 * p.k).toFixed(4)})`); S(g, 'zIndex', LCARDS[i].trip ? '2' : '1');
  });
  setOn(SC.libChips.items, 0);
}

onBuild(() => {
  const scr = G.ph.scr;
  camBuild(scr); stkBuild(scr); d3Build(scr); dkBuild(scr); expBuild(scr); libBuild(scr);
  const box = el('div', null, document.body); box.style.cssText = 'position:absolute;width:1px;height:1px;overflow:hidden;opacity:0;left:-10px;top:-10px';
  const pair = n => { const a = el('img', '', box); a.src = IMG.bg(n); const b = el('img', '', box); b.src = IMG.fg(n); return { bg: a, fg: b }; };
  SC.d3img = pair(D3.n); SC.dkimg = pair(DK.n);
});
onLoaded(() => { d3Prep(); SC.dkPlate = plateOf(SC.dkimg.bg, SC.dkimg.fg, DK.iw, DK.ih); });
onSeek(t => { camUpdate(t); stkUpdate(t); d3Update(t); dkUpdate(t); expUpdate(t); libUpdate(t); });

// ---------------- camera, line, cursor and titles for bars 16-20 ----------------
(function choreographyC() {
  camKey(30.0, frameRect(0, 0, 432, 960, 0.94), 0.45);
  camKey(30.95, frameRect(0, 90, 432, 960, 0.95), 0.6);
  camKey(32.0, frameRect(0, 196, 432, 800, 0.95), 0.45);
  camKey(32.9, PORT ? frameRect(0, 176, 432, 740, 1.0) : frameRect(0, 216, 432, 700, 1.0), 0.45);
  camKey(34.0, frameRect(0, 92, 432, 832, 1.0), 0.45);
  camKey(35.0, frameRect(0, 40, 432, 745, 1.0), 0.45);
  camKey(36.0, frameRect(0, 350, 432, 920, 0.95), 0.45);
  camKey(36.95, frameRect(24, 290, 408, 680, 0.95), 0.4);
  camKey(38.0, frameRect(0, 40, 432, 960, 0.94), 0.45);
  camKey(38.45, frameRect(0, 44, 432, 720, 0.95), 0.4);
  camKey(39.6, frameRect(-14, -14, 446, 974, 0.9), 0.4);

  const P = (u, v) => ph2scr(u, v, G.C || cam(0));
  const ring = (x, y, w, h, r = 12, pad = 4) => mapPts(rectPts(x - pad, y - pad, w + 2 * pad, h + 2 * pad, r + pad), P);
  const clipOf = (x0, y0, x1, y1) => () => { const a = P(x0, y0), b = P(x1, y1); return [a[0], a[1], b[0] - a[0], b[1] - a[1]]; };
  const scrClip = clipOf(0, 0, 432, 960);
  const shutRing = t => { const pr = t >= SHUT_T && t < SHUT_T + 0.2 ? 1 - 0.08 * Math.sin((Math.PI * (t - SHUT_T)) / 0.2) : 1; return { pts: mapPts(circlePts(216, 895, 37.5 * pr, 72), P), closed: true }; };
  const photoBox = t => ({ pts: ring(20, SH.top + 134 + sheetDy(t), 190, 200, 16), closed: true });
  const dieCut = t => {
    const dy = sheetDy(t), cx = STB.x + STB.w / 2, cy = STB.y + STB.h / 2 + dy;
    return { pts: CONTOURS.u5c.map(([u, v]) => { const x = STB.x + u * STB.w, y = STB.y + v * STB.h + dy; return P(cx + (x - cx) * 1.035, cy + (y - cy) * 1.025); }), closed: true };
  };
  const depthLine = t => ({ pts: [P(slX(0), slY), P(Math.max(slX(0) + 1, slX(d3Frac(d3Strength(t)))), slY)], closed: false });
  const headArc = t => {
    // the edge of her hair where the clock goes behind it
    const k = dkK(), x0 = dkX0(), tl = dkTilt(t), sx = DK.fr.w / DK.CW, sy = DK.fr.h / DK.CH;
    const pts = CONTOURS[DK.n].map(([u, v]) => [DK.fr.x + (x0 + DK.par.front * tl - 8 + u * (DK.iw * k + 16)) * sx, DK.fr.y + (-6 + v * (DK.ih * k + 12)) * sy]);
    const lim = DK.fr.y + DK.base * DK.fr.h, n = pts.length, inn = pts.map(p => p[1] < lim);
    let best = [0, 0];
    for (let s = 0; s < n; s++) { if (!inn[s] || inn[(s - 1 + n) % n]) continue; let l = 0; while (l < n && inn[(s + l) % n]) l++; if (l > best[1]) best = [s, l]; }
    const run = []; for (let i = 0; i < best[1]; i++) run.push(pts[(best[0] + i) % n]);
    return { pts: (run.length > 1 ? run : pts.slice(0, 2)).map(([x, y]) => P(x, y)), closed: false };
  };
  const chipRingOf = (R, i, dyFn) => t => { const it = R.items[i]; const dy = dyFn ? dyFn(t) : 0; return { pts: ring(it.x, R.y + 340 + dy, it.w, R.h, R.h / 2, 3), closed: true }; };
  const goRing = t => ({ pts: ring(20, 860 + expDy(t), 392, 52, 26, 4), closed: true });
  const progLine = t => { const p = runP(t), y = DLG.y + 81; return { pts: [P(DLG.x + 24, y), P(DLG.x + 24 + Math.max(1, 304 * p), y)], closed: false }; };
  const shareRing = () => ({ pts: ring(DLG.x + 24, DLG.y - 30 + 102, 304, 44, 22, 4), closed: true });
  const wipeLine = t => { const x = 432 * (1 - expoInOut((t - LIB_T) / 0.34, 4)); return { pts: [P(x, 0), P(x, 960)], closed: false }; };
  const fieldRing = () => ({ pts: ring(16, 58, 400, 56, 28, 3), closed: true });
  const cardRing = i => t => { const q = cardPos(i, t); return { pts: ring(q.x, q.y, LG.w, LG.h, 18, 4), closed: true }; };

  edgeKey(30.0, 'morph', shutRing, 0.3);
  edgeKey(32.0, 'morph', photoBox, 0.38);
  edgeKey(32.55, 'travel', dieCut, 0.3);
  edgeKey(34.0, 'morph', depthLine, 0.32);
  edgeKey(35.0, 'morph', headArc, 0.36);
  edgeKey(36.0, 'draw', chipRingOf(SC_REF('expRes'), 1, expDy), 0.36);
  edgeKey(36.25, 'morph', chipRingOf(SC_REF('expRes'), 3, expDy), 0.2);
  edgeKey(36.5, 'morph', chipRingOf(SC_REF('expFps2'), 0, expDy), 0.2);
  edgeKey(36.72, 'morph', goRing, 0.2);
  edgeKey(37.02, 'morph', progLine, 0.22);
  edgeKey(DONE_T, 'morph', shareRing, 0.25);
  edgeKey(37.86, 'morph', () => ({ pts: [P(432, 0), P(432, 960)], closed: false }), 0.14, { clip: scrClip });
  edgeKey(LIB_T, 'morph', wipeLine, 0.02, { clip: scrClip });
  edgeKey(38.46, 'morph', fieldRing, 0.26);
  edgeKey(39.1, 'morph', cardRing(1), 0.32);
  edgeKey(39.5, 'morph', cardRing(3), 0.25);

  onLoaded(() => {
    [SC.camRow, SC.stkChips, SC.d3Chips, SC.dkChips, SC.expRes, SC.expFps2, SC.libChips].forEach(R => R.measure());
    SC.cardComps.forEach(c => c.set());
    const cx = (R, i, scroll = 0) => R.items[i].cx - scroll;
    const yc = R => R.y + R.h / 2;
    curOn(29.6, SRCH_T + 0.06);
    tap(30.5, cx(SC.camRow, 1), 783, 0.3);                       // Vivid
    curTo(30.5 + 0.02, CAM_SW_X, 783, 0.06); CUR.press.push([CAM_SWIPE[0], CAM_SWIPE[0] + CAM_SWIPE[1]]);
    curTo(CAM_SWIPE[0] + 0.02, CAM_SW_X - CAM_SWIPE[2], 783, 0.08); // swipe the looks along
    curPath(CAM_SWIPE[0], CAM_SWIPE[0] + CAM_SWIPE[1], t => [CAM_SW_X - camScroll(t), 783]);
    tap(31.0, cx(SC.camRow, 6, CAM_SWIPE[2]), 783, 0.12);        // Noir
    tap(31.25, cx(SC.camRow, 8, CAM_SWIPE[2]), 783, 0.16);       // Drama
    tap(SHUT_T, 216, 895, 0.3);                                  // shutter
    tap(STK_MAKE, 216, SH.top + 454, 0.4);                       // Make it
    STK_TAPS.forEach(([tt, i]) => tap(tt, cx(SC.stkChips, i), SH.top + yc(SC.stkChips), 0.18)); // Comic, Pop art, Pencil
    curTo(34.12, slX(d3Frac(0.5)), slY, 0.2); CUR.press.push([D3_DRAG[0], D3_DRAG[1]]);
    curTo(D3_DRAG[0] + 0.02, slX(1), slY, 0.12);                 // Depth to 100
    curPath(D3_DRAG[0], D3_DRAG[1], t => [slX(d3Frac(d3Strength(t))), slY]);
    tap(D3_ORBIT_T, cx(SC.d3Chips, 1), yc(SC.d3Chips), 0.15);    // Orbit
    tap(DK_HOME_T, cx(SC.dkChips, 1), yc(SC.dkChips), 0.3);      // Lock & home
    tap(EXP_4K, cx(SC.expRes, 3), 340 + yc(SC.expRes), 0.3);     // 4K
    tap(EXP_60, cx(SC.expFps2, 0), 340 + yc(SC.expFps2), 0.2);   // 60 fps
    tap(EXP_GO, 216, 886, 0.2);                                  // Export
    tap(DONE_TAP, 216, DLG.y - 30 + 226, 0.25);                  // Done
    tap(SRCH_T, 394, 80, 0.32);                                  // search
  });

  title(30.1, 31.85, [[['Live', 30.1], ['camera', 30.25]], [['filters.', 30.38]]], [{ t: 30.6, icon: 'tune', label: 'Same looks as the editor' }, { t: 31.1, icon: 'masks', label: 'Face masks' }]);
  title(32.1, 33.85, [[['Photo', 32.1], ['to', 32.25]], [['sticker.', 32.38]]], [{ t: 32.6, icon: 'brush', label: 'Cartoon, comic, pop art, pencil' }, { t: 33.1, icon: 'sticky_note_2', label: 'WhatsApp sticker packs' }]);
  title(34.1, 35.85, [[['3D', 34.1], ['photos.', 34.25]], [['Depth', 35.0], ['clock.', 35.13]]], [{ t: 34.6, icon: 'view_in_ar', label: 'Photos that move in 3D' }, { t: 35.35, icon: 'wallpaper', label: 'Live wallpaper' }]);
  title(36.1, 37.85, [[['Up', 36.1], ['to', 36.1], ['4K,', 36.25]], [['60', 36.38], ['fps.', 36.5]]], [{ t: 36.6, icon: 'smartphone', label: 'On phones that support it' }, { t: 37.1, icon: 'audiotrack', label: 'Or export sound only' }]);
  title(38.1, 39.85, [[['Folders', 38.1], ['and', 38.25]], [['search.', 38.38]]], [{ t: 38.6, icon: 'folder_open', label: 'Your own folders' }, { t: 39.1, icon: 'image_search', label: 'Find any creation' }]);
})();
function SC_REF(name) { return new Proxy({}, { get: (_, k) => SC[name][k] }); }
