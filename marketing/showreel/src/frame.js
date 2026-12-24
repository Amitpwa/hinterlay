'use strict';
// The stage around the phone.
//  - A faint tunnel grid behind everything: the app's own GridBackdrop (ui/components/GridBackdrop.kt: 56 spokes,
//    log-polar rings so the cells stay square, the tunnel's axis leaning so it opens upwards). It travels with the
//    camera's zoom, so every push and pull is felt across the whole frame, and its far rings, near the vanishing
//    point, are softer and fainter: a blur that deepens with depth.
//  - The rounded window the phone plays in, with a hairline edge: a crop of the screen reads as a frame, never as a
//    cut edge. It grows out of the stage with the white wipe and goes back with the black one.
//  - Where the app itself is about tilting (3D photo, depth clock) the window leans in perspective, and a blur that
//    deepens toward its far side follows the lean.

const FR = {};
const GRID = { N: 56 };
GRID.grow = 1 + (2 * Math.PI) / GRID.N;
const smooth01 = u => { u = clamp(u); return u * u * (3 - 2 * u); };

// 0 = no window (hook, big-type stages), 1 = the window inset into the free region
function winAmt(t) {
  if (inR(t)) return 1;
  if (t < 3.86) return 0;
  if (t < 4.1) return expoInOut((t - 3.86) / 0.24, 4);
  if (t < 40.12) return 1;
  if (t < 40.42) return 1 - expoInOut((t - 40.12) / 0.3, 4);
  return 0;
}
// window rect on screen for amount w (full screen at 0)
function winRect(w) {
  return { x0: lerp(0, VIEW.x0, w), y0: lerp(0, VIEW.y0, w), x1: lerp(W, VIEW.x1, w), y1: lerp(H, VIEW.y1, w), r: WIN_R * w };
}

// ---------- lean ----------
// Tilt of the window in degrees, [around y, around x]. The depth clock asks to "Tilt the phone to see the depth":
// the window leans with the same swing the clock's planes answer to (dkTilt), easing in and out of the step.
// The 3D photo leans a little with its own motion.
const LEAN = { ry: 6.5, rx: 2.2 };
function winLean(t) {
  if (!inR(t)) return [0, 0];
  let ry = 0, rx = 0;
  const env = (a, b, e) => smooth01((t - a) / e) * (1 - smooth01((t - (b - e)) / e));
  const d3e = env(D3R.t0 + 0.5, D3R.t1 - 0.05, 0.45);
  if (d3e > 0) { const m = d3Motion(d3Loc(t)); ry += 2.6 * d3e * m[0]; rx += -1.2 * d3e * m[1]; }
  // tl > 0 moves the subject right and the photo behind left: the view from the left, so the window's right side
  // turns away (CSS rotateY > 0 sends the right edge back)
  const dke = env(DKR.t0 + 0.4, DKR.lean1, 0.45);
  if (dke > 0) ry += LEAN.ry * dke * dkTilt(dkLoc(t));
  return [ry, rx];
}

onBuild(L => {
  // grid canvases: on the stage, inside the stage wipe (drawn in the wipe's own ink) and on the montage's white stage
  const cv = (parent, x = 0, y = 0) => { const c = el('canvas', 'abs', parent); c.width = W; c.height = H; Object.assign(c.style, { left: x + 'px', top: y + 'px', width: W + 'px', height: H + 'px', pointerEvents: 'none' }); return c; };
  FR.g0 = cv(L.bg);
  L.bg.insertBefore(FR.g0, L.bg.firstChild);
  FR.gW = cv(G.wipe);
  // the window is a pane: opaque, with the same grid drawn on it, so where it leans its grid leans with it (and the
  // depth blur has a solid picture to soften)
  FR.gF = cv(L.frame);
  L.frame.insertBefore(FR.gF, L.frame.firstChild);
  // the window's hairline edge and its depth blur (inside the frame layer, so they lean with it)
  FR.blur = [0, 1, 2].map(() => { const d = el('div', 'abs', L.frame); Object.assign(d.style, { pointerEvents: 'none', display: 'none' }); return d; });
  FR.line = el('div', 'abs', L.frame);
  Object.assign(FR.line.style, { boxSizing: 'border-box', pointerEvents: 'none' });
});
onLoaded(() => {
  // the montage's white stage scales with its stage: its grid is placed at the stage origin and scaled back
  FR.gM = el('canvas', 'abs', MD.white); FR.gM.width = W; FR.gM.height = H;
  Object.assign(FR.gM.style, { left: '60px', top: '60px', width: W + 'px', height: H + 'px', transformOrigin: `${W / 2}px ${H / 2}px`, pointerEvents: 'none' });
});

// vanishing point, travel and how fast the rings move (for their own blur)
function gridState(t) {
  const T = filmOf(t), w = winAmt(t), w2 = winAmt(sAt(t, 1 / 240)), w1 = winAmt(sAt(t, -1 / 240));
  const vx = lerp(W / 2, ANCHOR[0], w), vy = lerp(H / 2, ANCHOR[1], w);
  const vs = Math.hypot(ANCHOR[0] - W / 2, ANCHOR[1] - H / 2) * Math.abs(w2 - w1) * 120;
  const lz = T2 => Math.log(camF(T2).z);
  const travel = (0.55 * lz(T)) / Math.log(GRID.grow);
  const zr = Math.abs(lz(T + 1 / 240) - lz(T - 1 / 240)) * 120;
  return { vx, vy, travel, mb: Math.min(5, (700 * 0.55 * zr + vs) / 360) };
}
function gridPaint(cv, dark, a0, st) {
  const c = cv.getContext('2d');
  c.setTransform(1, 0, 0, 1, 0, 0); c.filter = 'none'; c.clearRect(0, 0, W, H);
  if (a0 <= 0.002) return;
  const N = GRID.N, g = GRID.grow;
  const far = Math.hypot(Math.max(st.vx, W - st.vx), Math.max(st.vy, H - st.vy) + H * 0.14);
  const big = far * 1.2, small = big * 0.008, n = Math.ceil(Math.log(big / small) / Math.log(g)) + 3;
  const frac = st.travel - Math.floor(st.travel);
  const rings = [];
  for (let k = 0; k <= n; k++) {
    const r = small * Math.pow(g, k - 1 + frac), s = r / big;
    if (r < 5) continue;
    const cy = st.vy - H * 0.14 * Math.pow(s, 0.8);
    const pts = [];
    for (let j = 0; j < N; j++) { const a = (j / N) * 2 * Math.PI; pts.push([st.vx + r * Math.cos(a), cy + r * 0.86 * Math.sin(a)]); }
    rings.push({ s, pts });
  }
  const ink = dark ? '255,255,255' : '17,17,17';
  // depth bands: [from s, to s, blur px, alpha share]
  const bands = [[0, 0.09, 2.8, 0.35], [0.09, 0.24, 1.4, 0.7], [0.24, 99, 0, 1]];
  c.lineWidth = 1.3; c.lineJoin = 'round'; c.lineCap = 'round';
  for (const [s0, s1, bl, al] of bands) {
    c.beginPath();
    let any = false;
    for (let i = 0; i < rings.length; i++) {
      const R = rings[i];
      if (R.s < s0 || R.s >= s1) continue;
      any = true;
      c.moveTo(R.pts[0][0], R.pts[0][1]);
      for (let j = 1; j < N; j++) c.lineTo(R.pts[j][0], R.pts[j][1]);
      c.closePath();
      const O = rings[i + 1];
      if (O) for (let j = 0; j < N; j++) { c.moveTo(R.pts[j][0], R.pts[j][1]); c.lineTo(O.pts[j][0], O.pts[j][1]); }
    }
    if (!any) continue;
    const b = Math.hypot(bl, st.mb);
    c.filter = b > 0.3 ? `blur(${b.toFixed(2)}px)` : 'none';
    c.strokeStyle = `rgba(${ink},${(a0 * al).toFixed(4)})`;
    c.stroke();
  }
  c.filter = 'none';
}
const GRID_A = dark => (dark ? 0.1 : 0.085);

onSeek(t => {
  // ---- window ----
  const w = winAmt(t), r = winRect(w), dark = darkAt(t);
  const [ry, rx] = winLean(t);
  const lean = Math.abs(ry) > 0.01 || Math.abs(rx) > 0.01;
  S(LY.frame, 'clipPath', w > 0.0005 ? `inset(${r.y0.toFixed(2)}px ${(W - r.x1).toFixed(2)}px ${(H - r.y1).toFixed(2)}px ${r.x0.toFixed(2)}px round ${r.r.toFixed(2)}px)` : 'none');
  S(LY.frame, 'transform', lean ? `perspective(2400px) rotateY(${ry.toFixed(3)}deg) rotateX(${rx.toFixed(3)}deg)` : 'none');
  // while it grows or shrinks (only during the stage wipes) the window is a faint tint, so the wipe shows through;
  // in place it is opaque (the same colour: the stage plus that tint), and its own grid takes over from the stage's
  const pane = w >= 0.9999;
  S(LY.frame, 'background', pane ? (dark ? 'rgb(7,7,7)' : 'rgb(248,248,248)') : w > 0.0005 ? `rgba(${dark ? '255,255,255' : '17,17,17'},${(0.028 * w).toFixed(4)})` : 'transparent');
  vis(FR.line, w > 0.0005);
  if (w > 0.0005) {
    S(FR.line, 'left', r.x0.toFixed(2) + 'px'); S(FR.line, 'top', r.y0.toFixed(2) + 'px');
    S(FR.line, 'width', (r.x1 - r.x0).toFixed(2) + 'px'); S(FR.line, 'height', (r.y1 - r.y0).toFixed(2) + 'px');
    S(FR.line, 'borderRadius', r.r.toFixed(2) + 'px');
    S(FR.line, 'border', `1.5px solid rgba(${dark ? '255,255,255,0.16' : '17,17,17,0.14'})`);
    S(FR.line, 'opacity', String(Math.min(1, w * 1.4).toFixed(3)));
  }
  if (MO.probe) return;
  // ---- depth blur on the far side of a leaning window ----
  const k = Math.min(1, Math.abs(ry) / LEAN.ry);
  FR.blur.forEach((d, i) => {
    const on = lean && k > 0.04;
    d.style.display = on ? '' : 'none';
    if (!on) return;
    const side = ry > 0 ? 'right' : 'left'; // the side that turns away
    const from = [38, 62, 80][i], amt = [1.2, 2.6, 4.6][i] * k;
    Object.assign(d.style, { left: r.x0 + 'px', top: r.y0 + 'px', width: r.x1 - r.x0 + 'px', height: r.y1 - r.y0 + 'px', borderRadius: r.r + 'px' });
    d.style.backdropFilter = `blur(${amt.toFixed(2)}px)`;
    const m = `linear-gradient(to ${side}, #0000 ${from}%, #000 100%)`;
    d.style.maskImage = m; d.style.webkitMaskImage = m;
  });
  // ---- grid ----
  const st = gridState(t);
  gridPaint(FR.g0, dark, GRID_A(dark), st);
  gridPaint(FR.gF, dark, pane ? GRID_A(dark) : 0, st);
  const wipeOn = (t >= 3.86 && t < 4.1) || (t >= 40.12 && t < 40.42);
  if (wipeOn) { const wd = t >= 40.12; gridPaint(FR.gW, wd, GRID_A(wd), st); }
  if (FR.gM && MD.white.style.display !== 'none' && t >= WHITE_T[0] && t < 54.02) {
    S(FR.gM, 'transform', `scale(${(1 / MD.s5.z(t)).toFixed(5)})`);
    gridPaint(FR.gM, false, GRID_A(false), st);
  }
});
