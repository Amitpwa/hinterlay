'use strict';
// The stage around the phone (round 3: one light stage from the first frame to the last).
//  - A light, slightly cool paper with very soft colour at its edges: a cobalt haze from the top, a cooler sky tint
//    on the left, a cobalt breath on the right and a faint warm counterpoint at the bottom. The tints drift a little
//    against the camera, so the stage never looks like a flat card.
//  - A perspective grid floor that dips into a Gaussian well under the phone, like a weight on a stretched sheet.
//    The floor dollies with the camera's zoom and slides with its centre, so every push and pull is felt across the
//    frame; lines fade with depth, and the bottom of the well takes a little of the accent colour.
//  - Where the app itself is about tilting (3D photo, depth clock) the phone leans in perspective.

const FR = {};
const STAGE = '#F3F4F7';
const smooth01 = u => { u = clamp(u); return u * u * (3 - 2 * u); };

// ---------- lean ----------
// Tilt of the phone in degrees, [around y, around x]. The depth clock asks to "Tilt the phone to see the depth": the
// phone leans with the same swing the clock's planes answer to (dkTilt), easing in and out of the step. The 3D photo
// leans a little with its own motion.
const LEAN = { ry: 6.5, rx: 2.2 };
function winLean(t) {
  if (!inR(t)) return [0, 0];
  let ry = 0, rx = 0;
  const env = (a, b, e) => smooth01((t - a) / e) * (1 - smooth01((t - (b - e)) / e));
  const d3e = env(D3R.t0 + 0.5, D3R.t1 - 0.05, 0.45);
  if (d3e > 0) { const m = d3Motion(d3Loc(t)); ry += 2.6 * d3e * m[0]; rx += -1.2 * d3e * m[1]; }
  // tl > 0 moves the subject right and the photo behind left: the view from the left, so the phone's right side turns
  // away (CSS rotateY > 0 sends the right edge back)
  const dke = env(DKR.t0 + 0.4, DKR.lean1, 0.45);
  if (dke > 0) ry += LEAN.ry * dke * dkTilt(dkLoc(t));
  return [ry, rx];
}

// ---------- the floor ----------
// A pinhole camera over a floor one unit below it, pitched down so the horizon sits at hz of the frame. The well is
// a Gaussian dip of depth WELL.a and width WELL.s under the phone.
const GC = PORT
  ? { f: 1700, hz: 0.31, x0: -15, x1: 15, cell: 0.5, z1: 46 }
  : { f: 1100, hz: 0.21, x0: -16, x1: 16, cell: 0.5, z1: 46 };
GC.tanP = (H / 2 - GC.hz * H) / GC.f;
GC.cosP = 1 / Math.hypot(1, GC.tanP); GC.sinP = GC.tanP * GC.cosP;
// where the well sits: straight below the phone's anchor, a few units into the floor
const WELL = (() => {
  const z = PORT ? 2.4 : 2.9, Zc = GC.sinP + z * GC.cosP;
  return { x: ((ANCHOR[0] - W / 2) / GC.f) * Zc, z, a: 0.95, s: PORT ? 1.05 : 1.2 };
})();
const wellY = (x, z) => -WELL.a * Math.exp(-((x - WELL.x) ** 2 + (z - WELL.z) ** 2) / (2 * WELL.s * WELL.s));
// the floor's own camera, from the film's: a push in dollies forward (log of the zoom), the camera's centre slides it
function floorCam(T) {
  const C = camF(T);
  return { dz: 1.05 * Math.log(C.z), dx: (0.0042 * (C.c[0] - PH.cx)) / Math.max(1, Math.sqrt(C.z)) };
}
// a floor point (x, z) raised by yw (the well, <= 0) to the screen: [x, y, depth], or null behind the camera
function proj(x, yw, z, fc) {
  const X = x - fc.dx, Y = yw - 1, Z = z - fc.dz;
  const Yc = Y * GC.cosP + Z * GC.sinP, Zc = -Y * GC.sinP + Z * GC.cosP;
  if (Zc < 0.12) return null;
  return [W / 2 + (GC.f * X) / Zc, H / 2 - (GC.f * Yc) / Zc, Zc];
}

onBuild(L => {
  // the paper, the edge tints and the floor, in that order, under everything
  S(L.bg, 'background', STAGE);
  FR.paper = el('div', 'abs', L.bg);
  Object.assign(FR.paper.style, { left: '0px', top: '0px', width: W + 'px', height: H + 'px', pointerEvents: 'none', background: `linear-gradient(180deg, #F8F9FB 0%, ${STAGE} 46%, #EDEFF3 100%)` });
  FR.tint = el('div', 'abs', L.bg);
  Object.assign(FR.tint.style, { left: '-80px', top: '-80px', width: W + 160 + 'px', height: H + 160 + 'px', pointerEvents: 'none', background: tintCss() });
  FR.floor = el('canvas', 'abs', L.bg); FR.floor.width = W; FR.floor.height = H;
  Object.assign(FR.floor.style, { left: '0px', top: '0px', width: W + 'px', height: H + 'px', pointerEvents: 'none' });
});

// the edge tints (on a layer 80 px larger than the frame on every side, so it can drift)
function tintCss() {
  const w = W + 160, h = H + 160, at = (x, y) => `${x.toFixed(0)}px ${y.toFixed(0)}px`, sz = (x, y) => `${x.toFixed(0)}px ${y.toFixed(0)}px`;
  return [
    `radial-gradient(${sz(w * 0.62, h * 0.38)} at ${at(w * 0.5, -h * 0.02)}, rgba(31,91,255,0.12), rgba(31,91,255,0) 72%)`,
    `radial-gradient(${sz(w * 0.3, h * 0.62)} at ${at(-w * 0.02, h * 0.42)}, rgba(64,170,255,0.085), rgba(64,170,255,0) 72%)`,
    `radial-gradient(${sz(w * 0.3, h * 0.6)} at ${at(w * 1.02, h * 0.58)}, rgba(31,91,255,0.07), rgba(31,91,255,0) 72%)`,
    `radial-gradient(${sz(w * 0.6, h * 0.3)} at ${at(w * 0.42, h * 1.03)}, rgba(255,150,96,0.06), rgba(255,150,96,0) 72%)`,
  ].join(', ');
}

// ---------- floor paint ----------
// Every line is cut into short pieces; each piece goes into a bucket by how strong it is (depth fade, horizon fade)
// and how deep in the well it lies (tint), so a few strokes draw the whole floor.
const FL_A = 0.15, FL_BUCKETS = 9, FL_TINTS = 3;
function floorPaint(T, mb) {
  const c = FR.floor.getContext('2d');
  c.setTransform(1, 0, 0, 1, 0, 0); c.filter = 'none'; c.clearRect(0, 0, W, H);
  const fc = floorCam(T);
  const paths = [], used = new Uint8Array(FL_BUCKETS * FL_TINTS);
  for (let i = 0; i < FL_BUCKETS * FL_TINTS; i++) paths.push(new Path2D());
  const hzY = H / 2 - GC.f * GC.tanP;
  const strength = (m, depth) => {
    // fade far away (towards the horizon); a touch stronger inside the well
    const far = Math.exp(-Math.max(0, m[2] - 2.2) / 9.5);
    const nearHz = smooth01((m[1] - hzY) / (H * 0.09));
    return clamp(far * nearHz * (1 + 0.45 * depth));
  };
  const add = (p, q, depth) => {
    const m = [(p[0] + q[0]) / 2, (p[1] + q[1]) / 2, (p[2] + q[2]) / 2];
    if (m[0] < -40 || m[0] > W + 40 || m[1] < hzY - 4 || m[1] > H + 40) return;
    const s = strength(m, depth);
    if (s < 0.02) return;
    const b = Math.min(FL_BUCKETS - 1, Math.floor(s * FL_BUCKETS)), k = Math.min(FL_TINTS - 1, Math.floor(depth * FL_TINTS * 0.999));
    const i = k * FL_BUCKETS + b;
    paths[i].moveTo(p[0], p[1]); paths[i].lineTo(q[0], q[1]); used[i] = 1;
  };
  const z0 = Math.max(0.35, fc.dz + 0.3);
  // lines running into the distance (constant x); the floor is endless sideways
  const xs = Math.round(fc.dx / GC.cell) * GC.cell;
  for (let x = GC.x0; x <= GC.x1 + 1e-6; x += GC.cell) {
    const xx = x + xs;
    let prev = null, pd = 0;
    for (let z = z0; z <= fc.dz + GC.z1; z += 0.18 + 0.045 * Math.max(0, z - fc.dz)) {
      const y = wellY(xx, z), p = proj(xx, y, z, fc), d = -y / WELL.a;
      if (p && prev) add(prev, p, (d + pd) / 2);
      prev = p; pd = d;
    }
  }
  // lines across (constant z), fixed on the floor, so the dolly carries them past
  for (let z = Math.ceil(z0 / GC.cell) * GC.cell; z <= fc.dz + GC.z1; z += GC.cell) {
    let prev = null, pd = 0;
    for (let x = GC.x0 - 6 + fc.dx; x <= GC.x1 + 6 + fc.dx; x += 0.16) {
      const y = wellY(x, z), p = proj(x, y, z, fc), d = -y / WELL.a;
      if (p && prev) add(prev, p, (d + pd) / 2);
      prev = p; pd = d;
    }
  }
  c.lineCap = 'round';
  if (mb > 0.35) c.filter = `blur(${Math.min(6, mb).toFixed(2)}px)`;
  for (let k = 0; k < FL_TINTS; k++) for (let b = 0; b < FL_BUCKETS; b++) {
    const i = k * FL_BUCKETS + b;
    if (!used[i]) continue;
    const s = (b + 0.5) / FL_BUCKETS, tint = k / (FL_TINTS - 1);
    // ink to the accent with depth in the well
    const r = Math.round(lerp(20, 31, tint)), g = Math.round(lerp(26, 91, tint)), bl = Math.round(lerp(40, 255, tint));
    c.strokeStyle = `rgba(${r},${g},${bl},${(FL_A * s * (1 + 0.35 * tint)).toFixed(4)})`;
    c.lineWidth = 0.8 + 0.7 * s;
    c.stroke(paths[i]);
  }
  c.filter = 'none';
}

onSeek(t => {
  // ---- lean (the camera's world, the line under the band and the finger lean together) ----
  const [ry, rx] = winLean(t);
  const lean = Math.abs(ry) > 0.01 || Math.abs(rx) > 0.01;
  S(LY.frame, 'transform', lean ? `perspective(2400px) rotateY(${ry.toFixed(3)}deg) rotateX(${rx.toFixed(3)}deg)` : 'none');
  if (MO.probe) return;
  const T = filmOf(t), C = camF(T);
  // ---- the tints drift against the camera ----
  S(FR.tint, 'transform', `translate(${(-0.05 * (C.c[0] - PH.cx)).toFixed(1)}px,${(-0.04 * (C.c[1] - PH.cy) - 26 * Math.log(C.z)).toFixed(1)}px)`);
  // ---- floor, blurred by how fast it moves (the well's bottom on screen, film seconds apart) ----
  const a = proj(WELL.x, -WELL.a, WELL.z, floorCam(T - SPD / 240)), b = proj(WELL.x, -WELL.a, WELL.z, floorCam(T + SPD / 240));
  floorPaint(T, a && b ? (Math.hypot(b[0] - a[0], b[1] - a[1]) * 120) / 360 : 0);
});
