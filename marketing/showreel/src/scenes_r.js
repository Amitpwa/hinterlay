'use strict';
// Story 100-112 (film 48-66): photo to sticker and the WhatsApp pack, 3D photo, the depth clock styled in the editor,
// then framed as a live wallpaper. Written in story time like every scene; the film comes here from story 32 (the
// camera's shutter) and leaves for story 36 (the export sheet), so the first and last moments match the old bars
// 17-18 there: the sticker sheet starts exactly as bar 17 did, and the frame step ends exactly as bar 18 did.
// Labels follow the app: StickersScreen, StylizeSheet, WobbleScreen, ClockPanel and its effects (DepthClock.kt),
// DepthClockFrame. The pack is made with the sheet's own "Make a pack of 3 (Cartoon, Comic, Pop art)".

const RS = { off: 68, make: 100.5, show: 100.82, taps: [[101.0, 1], [101.35, 2], [101.7, 3]], pack: 102.05, down: 102.2, adds: [102.5, 102.72, 102.94], ready: 103.1, wa: 103.62 };
const D3R = { t0: 104.0, t1: 106.45, off: 70 };          // 3D photo: old bar 18a, 70 s on
const CKR = { t0: 106.0, t1: 109.45, behindOff: 106.5, behindOn: 106.85, scroll: [107.15, 0.35], col: 107.68, swipe: [107.9, 0.25], eff: 108.35 };
const DKR = { t0: 109.0, off: 76, lean1: 111.4, home: 111.5 }; // frame step: old bar 18b, 76 s on (local 33 -> 36)
const stkLoc = t => t - RS.off;
const d3Loc = t => (t >= 99 ? t - D3R.off : t);
const dkLoc = t => (t >= 99 ? t - DKR.off : t);
const CK_SCROLL = 250, CK_SWIPE = 130;                    // panel scroll and effect-row swipe, dp
const ckScroll = t => CK_SCROLL * expoInOut((t - CKR.scroll[0]) / CKR.scroll[1], 3);
const ckSwipe = t => CK_SWIPE * expoInOut((t - CKR.swipe[0]) / CKR.swipe[1], 3);
const CKP = { top: 558, body: 610 };                      // clock panel top, its scrolling content's top (dp)
// editor canvas (2x the 322 x 402 photo window). The clock as framed later: font size and baseline as fractions of
// the photo's height. box = the phone screen's window on the photo (DepthFrame.window: screen aspect 0.45, zoom 1.06,
// centred), which the editor outlines and shades around (drawScreenGuide).
const CKC = { w: 644, h: 804, size: 0.1868, base: 0.2309, box: { x0: 0.2346, y0: 0.0283, x1: 0.7654, y1: 0.9717 } };
// the photo panned down a little on the canvas (two fingers), so the floating canvas pills sit above the clock
const CKPH = { x: PE.ph.x, y: PE.ph.y + 28, w: PE.ph.w, h: PE.ph.h };

// ---------- the pack screen (WhatsApp stickers, under the sheet) ----------
const PACK = { x: i => 16 + i * 136, y: 292, s: 128 };
function packBuild() {
  const L = SC.stk;
  // a sticker is the cut-out trimmed to its edges (StickerStore), so each cell shows the subject large, not the frame
  let u0 = 1, v0 = 1, u1 = 0, v1 = 0;
  for (const [u, v] of CONTOURS.u5c) { u0 = Math.min(u0, u); v0 = Math.min(v0, v); u1 = Math.max(u1, u); v1 = Math.max(v1, v); }
  const room = PACK.s - 22, wd = Math.min(room / (u1 - u0), (room * STB.w) / STB.h / (v1 - v0)), hd = (wd * STB.h) / STB.w;
  SC.packCells = ['CARTOON', 'COMIC', 'POP'].map((k, i) => {
    const c = bx(L, PACK.x(i), PACK.y, PACK.s, PACK.s, ''); Object.assign(c.style, { borderRadius: '16px', background: '#f3f3f5', overflow: 'hidden' });
    const im = el('img', 'abs', c); im.src = `assets/toon/${k}.png`;
    const m = `url(${IMG.fg('u5c')})`;
    Object.assign(im.style, { left: (PACK.s / 2 - ((u0 + u1) / 2) * wd).toFixed(1) + 'px', top: (PACK.s / 2 - ((v0 + v1) / 2) * hd).toFixed(1) + 'px', width: wd.toFixed(1) + 'px', height: hd.toFixed(1) + 'px', maskImage: m, WebkitMaskImage: m, maskSize: '100% 100%', WebkitMaskSize: '100% 100%' });
    bx(c, PACK.s - 30, 6, 24, 24, '', icon('close', 18, '#8a8a90'));
    return c;
  });
  SC.packBtn = pill(L, 16, 852, 400, 52, 'black', 'add_photo_alternate', 'Pick a creation to start');
  SC.packHelp = txt(L, 16, 912, 400, 'font-size:12px;line-height:1.4;color:#5f6068', 'WhatsApp needs 3 stickers. Choose a creation and tap \u201cMake WhatsApp sticker\u201d, then pick Starter pack.');
  // all of it belongs to the pack screen, under the sheet and its scrim
  [...SC.packCells, SC.packBtn, SC.packHelp].forEach(e => L.insertBefore(e, SC.scrim));
}
const packN = t => RS.adds.filter(a => t >= a).length;
const packFill = t => RS.adds.reduce((v, a) => v + sprU(t, a, 0.3) / 3, 0);

// ---------- the clock in the editor ----------
const CK_COLS = ['#FFFFFF', '#000000', '#EDEDED', '#FFD54F', '#EF5350', '#42A5F5', '#66BB6A', '#FF7043'];
const CK_FX = [['None', 'radio_button_unchecked'], ['Shadow', 'contrast'], ['Outline', 'format_shapes'], ['Glow', 'flare'], ['Gradient', 'gradient'], ['Photo fill', 'photo']];
const CK_ROWS = [['layers', 'Behind the subject', 1], ['schedule', '24-hour time', 0], ['splitscreen', 'Stack hour over minute', 0], ['more_vert', 'Show separator', 1], ['calendar_today', 'Show date', 0]];
const CKY = { font: 306, colour: 380, effect: 452 }; // rows inside the scrolling content (dp)
function ckBuild(scr) {
  const L = el('div', 'layer', scr); SC.ck = L; L.style.zIndex = '6';
  statusBar(L);
  // the editor's top bar (its last action is left out of frame: its label is not the same in every version)
  const g = bx(L, 0, 52, 432, 64, 'topbar');
  bx(g, 14, 18, 28, 28, 'ink', icon('arrow_back', 26));
  bx(g, 56, 14, 150, 36, 'tbt', 'Edit');
  bx(g, 180, 20, 24, 24, 'ink', icon('undo', 24));
  bx(g, 228, 20, 24, 24, 'dim', icon('redo', 24));
  el('div', 'canvas', L);
  SC.ckcv = el('canvas', 'abs', L); SC.ckcv.width = CKC.w; SC.ckcv.height = CKC.h;
  Object.assign(SC.ckcv.style, { left: CKPH.x + 'px', top: CKPH.y + 'px', width: CKPH.w + 'px', height: CKPH.h + 'px' });
  // canvas pills, the row scrolled to its end: the Clock pill is open
  const row = bx(L, 0, PE.pillY, null, PE.pillH, ''); Object.assign(row.style, { display: 'flex', gap: '7px', left: '-35px', whiteSpace: 'nowrap' });
  [['crop', 'Crop'], ['auto_fix_high', 'Smooth'], ['photo_filter', 'Tools'], ['view_in_ar', '3D'], ['schedule', 'Clock']].forEach(([ic, l], i) => {
    const p = el('div', 'pill ' + (i === 4 ? 'black' : 'glass'), row, pillHTML(ic, l, 17));
    Object.assign(p.style, { height: PE.pillH + 'px', padding: '0 14px 0 11px', flex: '0 0 auto', position: 'relative' });
  });
  // the clock panel
  const pn = bx(L, 0, CKP.top, 432, 960 - CKP.top, ''); Object.assign(pn.style, { background: '#fff', borderTop: '1px solid #e6e6ea', overflow: 'hidden' });
  txt(pn, 20, 17, 200, 'font-size:15px;font-weight:600;color:#111', 'Depth clock');
  SC.ckDone = txt(pn, 330, 15, 82, 'font-size:14.5px;font-weight:600;color:#111;text-align:right', 'Done');
  const win = bx(pn, 0, CKP.body - CKP.top, 432, 960 - CKP.body, ''); win.style.overflow = 'hidden';
  const sc = bx(win, 0, 0, 432, 700, ''); SC.ckScroll = sc;
  SC.ckSw = CK_ROWS.map(([ic, l, on], i) => {
    const y = i * 54;
    bx(sc, 20, y + 13, 22, 22, 'ink', icon(ic, 20));
    txt(sc, 52, y + 13, 290, 'font-size:14.5px;color:#111', l);
    const s = switchEl(sc, 360, y + 8); s.set(on); return s;
  });
  const sect = (y, l) => txt(sc, 20, y, 200, 'font-size:13px;font-weight:600;color:#5f6068', l);
  sect(CKY.font - 24, 'Font');
  flexRow(sc, 20, CKY.font, 36, 8, ['Anton', 'Bebas Neue', 'Bangers', 'Monoton', 'Pacifico'].map((l, i) => ({ label: l, on: i === 0 })), (r, s) => { const e = chipEl(r, s); e.style.fontFamily = ff(s.label); return e; });
  sect(CKY.colour - 24, 'Colour');
  SC.ckCols = CK_COLS.map((c, i) => { const d = bx(sc, 20 + i * 44, CKY.colour, 34, 34, ''); Object.assign(d.style, { borderRadius: '50%', background: c, boxSizing: 'border-box', border: i === 0 ? '2px solid #111' : '1px solid #d0d0d4' }); return d; });
  sect(CKY.effect - 24, 'Effect');
  SC.ckFxStrip = bx(sc, 0, CKY.effect, 800, 36, '');
  SC.ckFx = flexRow(SC.ckFxStrip, 20, 0, 36, 8, CK_FX.map(([l, ic], i) => ({ label: l, ic, on: i === 0 })), (r, s) => chipEl(r, s));
  sect(CKY.effect + 50, 'Position');
  slider(sc, 20, CKY.effect + 74, 392, 'Horizontal', 'swap_horiz', 0.5, () => '50%');
  slider(sc, 20, CKY.effect + 136, 392, 'Vertical', 'swap_calls', 0.16, () => '16%');
  slider(sc, 20, CKY.effect + 198, 392, 'Size', 'zoom_in', (0.42 - 0.15) / 0.55, () => '42');
}
// the clock's look at t: colour (white -> yellow) and the gradient
function ckStyle(t) {
  const c = expoInOut((t - CKR.col) / 0.28, 3), g = expoInOut((t - CKR.eff) / 0.32, 3);
  return { col: ckMix(CK_WHITE, CK_YEL, c), grad: g };
}
const ckBehind = t => !(t >= CKR.behindOff && t < CKR.behindOn);
function ckDraw(t) {
  const c = SC.ckcv.getContext('2d'), W2 = CKC.w, H2 = CKC.h;
  c.setTransform(1, 0, 0, 1, 0, 0);
  c.drawImage(SC.dkimg.bg, 0, 0, W2, H2);
  const st = ckStyle(t), size = CKC.size * H2, base = CKC.base * H2, behind = ckBehind(t);
  if (!behind) c.drawImage(SC.dkimg.fg, 0, 0, W2, H2);
  clockText(c, W2 / 2, base, size, st.col, st.grad);
  if (behind) c.drawImage(SC.dkimg.fg, 0, 0, W2, H2);
  // the screen guide: what the phone won't show is shaded, the screen outlined
  const B = CKC.box, bx0 = B.x0 * W2, by0 = B.y0 * H2, bx1 = B.x1 * W2, by1 = B.y1 * H2;
  c.fillStyle = 'rgba(0,0,0,0.6)';
  c.fillRect(0, 0, W2, by0); c.fillRect(0, by1, W2, H2 - by1); c.fillRect(0, by0, bx0, by1 - by0); c.fillRect(bx1, by0, W2 - bx1, by1 - by0);
  c.strokeStyle = 'rgba(255,255,255,0.8)'; c.lineWidth = 3;
  c.beginPath(); c.roundRect(bx0, by0, bx1 - bx0, by1 - by0, 0.08 * (bx1 - bx0)); c.stroke();
}

onBuild(() => { packBuild(); ckBuild(G.ph.scr); });

// ---------- updates ----------
function stkLookAtR(t) { let cur = 0, prev = 0, t0 = -1; for (const [a, i] of RS.taps) if (t >= a) { prev = cur; cur = i; t0 = a; } return { cur, prev, t0 }; }
const sheetDown = t => expoIn(clamp((t - RS.down) / 0.34), 4);
const sheetDyR = t => sheetDy(stkLoc(t)) + 800 * sheetDown(t);
function stkUpdateR(t) {
  // the camera's viewfinder stays under the rising sheet, as in bar 17
  if (t >= 100.0 && t < 100.45) camUpdate(stkLoc(t));
  const on = t >= 100.0 && t < D3R.t0 + 0.45;
  if (!on) return; // the old update has hidden the layer
  vis(SC.stk, true);
  const lt = stkLoc(t), e = expoOut((lt - 32.0) / 0.4, 5);
  S(SC.stk, 'clipPath', e < 1 ? `inset(${((1 - e) * 100).toFixed(2)}% 0 0 0)` : 'none');
  const dn = sheetDown(t);
  vis(SC.sheet, dn < 1); vis(SC.scrim, dn < 1);
  S(SC.sheet, 'transform', `translateY(${sheetDyR(t).toFixed(2)}px)`);
  op(SC.scrim, 1 - dn);
  SC.stkHint.textContent = t >= RS.make ? 'Drawing\u2026' : 'Your sticker';
  vis(SC.stkHint, t < RS.show + 0.2);
  const { cur, prev, t0 } = stkLookAtR(t), u = t0 > 0 ? clamp((t - t0) / 0.24) : 1;
  SC.stkImgs.forEach((w, i) => {
    const show = t >= RS.show && (i === cur || (u < 1 && i === prev));
    vis(w, show); if (!show) return;
    if (i === cur && u < 1) { S(w, 'zIndex', '2'); S(w, 'clipPath', `inset(0 0 ${((1 - expoInOut(u, 4)) * 100).toFixed(2)}% 0)`); }
    else if (i === cur && t < RS.show + 0.32) { S(w, 'zIndex', '2'); S(w, 'clipPath', `circle(${(130 * expoOut((t - RS.show) / 0.32, 4)).toFixed(1)}px at 50% 46%)`); }
    else { S(w, 'zIndex', '1'); S(w, 'clipPath', 'none'); }
  });
  setOn(SC.stkChips.items, cur);
  if (SC.stkDetail.textContent !== STK_DETAIL[cur]) SC.stkDetail.textContent = STK_DETAIL[cur];
  const press = (el2, t1) => { const pr = t >= t1 && t < t1 + 0.16 ? 1 - 0.04 * Math.sin((Math.PI * (t - t1)) / 0.16) : 1; S(el2, 'transform', `scale(${pr.toFixed(4)})`); };
  press(SC.stkMake, RS.make);
  // the pack
  const n = packN(t), ready = t >= RS.ready;
  SC.packCells.forEach((c, i) => {
    const a = RS.adds[i], sh = t >= a;
    vis(c, sh); if (!sh) return;
    S(c, 'clipPath', t < a + 0.34 ? `circle(${(96 * expoOut((t - a) / 0.34, 4)).toFixed(1)}px at 50% 50%)` : 'none');
  });
  S(SC.stkFill, 'width', (368 * clamp(packFill(t), 0, 1)).toFixed(1) + 'px');
  const cnt = ready ? 'Your pack is ready' : `${n} of 3 stickers made`;
  if (SC.stkCount.textContent !== cnt) SC.stkCount.textContent = cnt;
  S(SC.stkCount, 'left', ready ? '48px' : '16px');
  vis(SC.stkCheck, ready);
  if (SC.stkFrac.textContent !== `${n}/30`) SC.stkFrac.textContent = `${n}/30`;
  const note = ready ? 'Tap Add to WhatsApp. WhatsApp will ask you to confirm.' : 'WhatsApp only accepts packs with at least 3 stickers.';
  if (SC.stkNote.textContent !== note) SC.stkNote.textContent = note;
  S(SC.stkCard, 'background', ready ? '#e9e9eb' : '#fff');
  const lbl = ready ? 'Add to WhatsApp' : n ? `Make ${3 - n} more` : 'Pick a creation to start';
  const html = pillHTML(ready ? 'emoji_emotions' : 'add_photo_alternate', lbl, 18);
  if (SC.packBtn.__l !== lbl) { SC.packBtn.innerHTML = html; SC.packBtn.__l = lbl; }
  vis(SC.packHelp, !ready);
  const by = ready ? lerp(852, 892, clamp(sprU(t, RS.ready, 0.3), 0, 1.02)) : 852;
  const pr = t >= RS.wa && t < RS.wa + 0.16 ? 1 - 0.04 * Math.sin((Math.PI * (t - RS.wa)) / 0.16) : 1;
  S(SC.packBtn, 'top', by.toFixed(2) + 'px');
  S(SC.packBtn, 'transform', `scale(${pr.toFixed(4)})`);
}
function d3UpdateR(t) {
  const on = t >= D3R.t0 && t < D3R.t1;
  if (!on) return;
  vis(SC.d3, true);
  const lt = d3Loc(t), e = expoOut((lt - 34.0) / 0.4, 5), yA = slY * (1 - e), yB = slY + (960 - slY) * e;
  S(SC.d3, 'clipPath', e < 1 ? `inset(${yA.toFixed(1)}px 0 ${(960 - yB).toFixed(1)}px 0)` : 'none');
  d3Draw(lt);
  SC.d3Sl.set(d3Frac(d3Strength(lt)));
  setOn(SC.d3Chips.items, lt >= D3_ORBIT_T ? 1 : 0);
}
function ckUpdate(t) {
  const on = inR(t) && t >= CKR.t0 && t < CKR.t1;
  vis(SC.ck, on); if (!on) return;
  // opens out of the Orbit chip the finger just left
  const it = SC.d3Chips.items[1], r = 22 + 1150 * expoInOut((t - CKR.t0) / 0.45, 4);
  S(SC.ck, 'clipPath', t < CKR.t0 + 0.45 ? `circle(${r.toFixed(1)}px at ${it.cx.toFixed(1)}px ${(SC.d3Chips.y + 18).toFixed(1)}px)` : 'none');
  ckDraw(t);
  // Behind the subject: off, then on again
  const sw = t < CKR.behindOff ? 1 : t < CKR.behindOn ? 1 - clamp(sprU(t, CKR.behindOff, 0.22)) : clamp(sprU(t, CKR.behindOn, 0.22));
  SC.ckSw[0].set(sw);
  S(SC.ckScroll, 'transform', `translateY(${(-ckScroll(t)).toFixed(2)}px)`);
  const ci = t >= CKR.col ? 3 : 0;
  SC.ckCols.forEach((d, i) => S(d, 'border', i === ci ? '2px solid #111' : '1px solid #d0d0d4'));
  S(SC.ckFxStrip, 'transform', `translateX(${(-ckSwipe(t)).toFixed(2)}px)`);
  setOn(SC.ckFx.items, t >= CKR.eff ? 4 : 0);
}
function dkUpdateR(t) {
  const on = t >= DKR.t0;
  if (!on) return;
  vis(SC.dk, true);
  const lt = dkLoc(t), a = DKR.t0 - DKR.off, r = 1150 * expoInOut((lt - a) / 0.45, 4);
  S(SC.dk, 'clipPath', lt < a + 0.45 ? `circle(${r.toFixed(1)}px at 216px 260px)` : 'none');
  dkDraw(lt, a + 0.14);
  const home = lt >= DK_HOME_T ? 1 : 0;
  setOn(SC.dkChips.items, home);
  const note = home ? 'In the next screen choose the option with the lock screen. The clock shows on both screens.' : 'In the next screen choose the option with the lock screen. Home then shows the photo, without the clock.';
  if (SC.dkNote.textContent !== note) SC.dkNote.textContent = note;
}
onSeek(t => {
  if (!inR(t)) { vis(SC.ck, false); return; }
  stkUpdateR(t); d3UpdateR(t); ckUpdate(t); dkUpdateR(t);
});

// ---------- camera, line, cursor and titles for the chapter ----------
(function choreographyR() {
  camKey(100.0, frameRect(0, 196, 432, 800, 0.95), 0.45);
  camKey(100.9, PORT ? frameRect(0, 176, 432, 740, 1.0) : frameRect(0, 216, 432, 700, 1.0), 0.45);
  camKey(102.15, frameRect(0, 52, 432, 560, 0.95), 0.45);
  camKey(103.2, frameRect(0, 110, 432, 950, 0.95), 0.4);
  camKey(104.0, frameRect(0, 92, 432, 832, 1.0), 0.45);
  camKey(106.0, frameRect(0, 110, 432, 720, 0.95), 0.45);
  camKey(107.1, frameRect(0, 110, 432, 960, 0.95), 0.45);
  camKey(109.0, frameRect(0, 40, 432, 745, 1.0), 0.45);

  const P = (u, v) => ph2scr(u, v, G.C || cam(0));
  const ring = (x, y, w, h, r = 12, pad = 4) => mapPts(rectPts(x - pad, y - pad, w + 2 * pad, h + 2 * pad, r + pad), P);
  const photoBox = t => ({ pts: ring(20, SH.top + 134 + sheetDyR(t), 190, 200, 16), closed: true });
  const dieCut = t => {
    const dy = sheetDyR(t), cx = STB.x + STB.w / 2, cy = STB.y + STB.h / 2 + dy;
    return { pts: CONTOURS.u5c.map(([u, v]) => { const x = STB.x + u * STB.w, y = STB.y + v * STB.h + dy; return P(cx + (x - cx) * 1.035, cy + (y - cy) * 1.025); }), closed: true };
  };
  const packRing = t => ({ pts: ring(20, SH.top + 492 + sheetDyR(t), 392, 48, 24), closed: true });
  const progLine = t => ({ pts: [P(32, 170), P(32 + Math.max(1, 368 * clamp(packFill(t))), 170)], closed: false });
  const waRing = t => ({ pts: ring(16, SC.packBtn ? parseFloat(SC.packBtn.style.top) || 892 : 892, 400, 52, 26), closed: true });
  const depthLine = t => ({ pts: [P(slX(0), slY), P(Math.max(slX(0) + 1, slX(d3Frac(d3Strength(d3Loc(t))))), slY)], closed: false });
  const behindRing = t => ({ pts: ring(360, CKP.body + 8 - ckScroll(t), 52, 32, 16), closed: true });
  // the edge of her hair where the clock goes behind it, on the editor canvas, then on the frame step
  const arcAbove = (pts, lim) => {
    const n = pts.length, inn = pts.map(p => p[1] < lim);
    let best = [0, 0];
    for (let s = 0; s < n; s++) { if (!inn[s] || inn[(s - 1 + n) % n]) continue; let l = 0; while (l < n && inn[(s + l) % n]) l++; if (l > best[1]) best = [s, l]; }
    const run = []; for (let i = 0; i < best[1]; i++) run.push(pts[(best[0] + i) % n]);
    return run.length > 1 ? run : pts.slice(0, 2);
  };
  const hairCk = t => {
    const R = CKPH, pts = CONTOURS[DK.n].map(([u, v]) => [R.x + u * R.w, R.y + v * R.h]);
    return { pts: arcAbove(pts, R.y + CKC.base * R.h).map(([x, y]) => P(x, y)), closed: false };
  };
  const yellowRing = t => ({ pts: mapPts(circlePts(20 + 3 * 44 + 17, CKP.body + CKY.colour + 17 - ckScroll(t), 23, 64), P), closed: true });
  const gradRing = t => { const it = SC.ckFx.items[4]; return { pts: ring(it.x - ckSwipe(t), CKP.body + CKY.effect - ckScroll(t), it.w, 36, 18, 4), closed: true }; };
  const headArc = t => {
    const lt = dkLoc(t), k = dkK(), x0 = dkX0(), tl = dkTilt(lt), sx = DK.fr.w / DK.CW, sy = DK.fr.h / DK.CH;
    const pts = CONTOURS[DK.n].map(([u, v]) => [DK.fr.x + (x0 + DK.par.front * tl - 8 + u * (DK.iw * k + 16)) * sx, DK.fr.y + (-6 + v * (DK.ih * k + 12)) * sy]);
    return { pts: arcAbove(pts, DK.fr.y + DK.base * DK.fr.h).map(([x, y]) => P(x, y)), closed: false };
  };

  edgeKey(100.0, 'morph', photoBox, 0.38);
  edgeKey(100.55, 'travel', dieCut, 0.3);
  edgeKey(RS.pack - 0.22, 'morph', packRing, 0.22);
  edgeKey(RS.down + 0.1, 'travel', progLine, 0.3);
  edgeKey(RS.ready + 0.1, 'morph', waRing, 0.3);
  edgeKey(104.0, 'morph', depthLine, 0.32);
  edgeKey(106.0, 'morph', behindRing, 0.36);
  edgeKey(107.0, 'morph', hairCk, 0.3);
  edgeKey(107.36, 'erase', hairCk, 0.16);
  edgeKey(107.48, 'draw', yellowRing, 0.28);
  edgeKey(108.12, 'morph', gradRing, 0.24);
  edgeKey(109.0, 'morph', headArc, 0.36);
  // round 3: a line resting on her head read as part of the design: once it has shown where the clock goes behind,
  // it goes (the export sheet's ring then draws in from nothing)
  edgeKey(109.5, 'erase', headArc, 0.3);

  onLoaded(() => {
    [SC.stkChips, SC.d3Chips, SC.dkChips, SC.ckFx].forEach(R => R.measure());
    const cx = (R, i) => R.items[i].cx, yc = R => R.y + R.h / 2;
    tap(RS.make, 216, SH.top + 454, 0.4);                                                   // Make it
    RS.taps.forEach(([tt, i]) => tap(tt, cx(SC.stkChips, i), SH.top + yc(SC.stkChips), 0.2)); // Comic, Pop art, Pencil
    tap(RS.pack, 216, SH.top + 516, 0.22);                                                  // Make a pack of 3
    tap(RS.wa, 216, 918, 0.3);                                                              // Add to WhatsApp
    curTo(104.12, slX(d3Frac(0.5)), slY, 0.2); CUR.press.push([104.3, 104.68]);
    curTo(104.32, slX(1), slY, 0.12);                                                       // Depth to 100
    curPath(104.3, 104.68, t => [slX(d3Frac(d3Strength(d3Loc(t)))), slY]);
    tap(104.85, cx(SC.d3Chips, 1), yc(SC.d3Chips), 0.15);                                   // Orbit
    tap(CKR.behindOff, 386, CKP.body + 24, 0.3); tap(CKR.behindOn, 386, CKP.body + 24, 0.15); // Behind the subject off, on
    const [s0, sd] = CKR.scroll;
    curTo(s0 - 0.14, 216, 900, 0.12); CUR.press.push([s0, s0 + sd]);
    curPath(s0, s0 + sd, t => [216, 900 - ckScroll(t)]);
    curTo(s0 + sd + 0.005, 216, 900 - CK_SCROLL, 0.04);                                     // scroll to the colours
    tap(CKR.col, 20 + 3 * 44 + 17, CKP.body + CKY.colour + 17 - CK_SCROLL, 0.15);           // yellow
    const ey = CKP.body + CKY.effect + 18 - CK_SCROLL, [w0, wd] = CKR.swipe;
    curTo(w0 - 0.12, 330, ey, 0.1); CUR.press.push([w0, w0 + wd]);
    curPath(w0, w0 + wd, t => [330 - ckSwipe(t), ey]);
    curTo(w0 + wd + 0.005, 330 - CK_SWIPE, ey, 0.04);                                       // the effects along
    tap(CKR.eff, SC.ckFx.items[4].cx - CK_SWIPE, ey, 0.15);                                 // Gradient
    tap(DKR.home, cx(SC.dkChips, 1), yc(SC.dkChips), 0.3);                                  // Lock & home
  });

  title(100.1, 101.85, [[['Photo', 100.1], ['to', 100.25]], [['sticker.', 100.38]]], [{ t: 100.6, icon: 'brush', label: 'Cartoon, comic, pop art, pencil' }, { t: 101.1, icon: 'face', label: 'People, pets and things' }]);
  title(102.15, 103.85, [[['Straight', 102.15], ['to', 102.3]], [['WhatsApp.', 102.43]]], [{ t: 102.6, icon: 'sticky_note_2', label: 'A pack of 3 in one tap' }, { t: 103.1, icon: 'emoji_emotions', label: 'Add to WhatsApp' }]);
  title(104.1, 105.85, [[['3D', 104.1], ['photos.', 104.25]]], [{ t: 104.6, icon: 'view_in_ar', label: 'Photos that move in 3D' }, { t: 105.1, icon: 'movie', label: 'Save as video' }]);
  // portrait: one line, so the chips stay above the phone; landscape: two lines (the title column is 740 px wide)
  const clockT = [['A', 106.1], ['clock', 106.22], ['behind', 106.35, true], ['you.', 106.47]];
  title(106.1, 108.75, PORT ? [clockT] : [clockT.slice(0, 2), clockT.slice(2)], [{ t: 106.75, icon: 'photo', label: 'From any photo' }, { t: 107.15, icon: 'palette', label: 'Fonts, colours, effects' }]);
  title(109.1, 111.75, [PORT ? [['Your', 109.1], ['lock', 109.22], ['screen,', 109.34]] : [['Lock', 109.1], ['screen,', 109.22]], [['in', 109.5], ['3D.', 109.62]]], [{ t: 109.85, icon: 'smartphone', label: 'Tilt to see the depth' }, { t: 110.25, icon: 'wallpaper', label: 'Or on your home screen' }]);
})();
