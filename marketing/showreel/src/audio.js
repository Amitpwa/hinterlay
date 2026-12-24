'use strict';
// Soundtrack, written in code (Web Audio, OfflineAudioContext). 80 BPM on the film's clock (the story's 120 BPM,
// slowed with the pictures), 35 bars, A minor. Kick on every beat; a hit (sub drop + noise burst + metal tick) on
// every scene change; off-beat bass and claps once the phone is in; 16th hats and a soft arp in the video part; a
// quieter stretch on the black stage; a riser into the biggest hit (the payoff); a bright A major chord when the
// logo forms; the groove thins over the end card. Soft ticks where the cursor taps. Every sound is synthesised
// here: no samples. Times are output seconds: F(story) places a story moment on the film, then through the speed
// ramps (outOf). The grid runs on the output clock; every ramp adds whole beats, so the bars meet the pictures
// again after it. While a ramp holds, the groove drops to the kick alone: the hold breathes.
window.renderSoundtrack = async function renderSoundtrack() {
  const SR = 48000, DUR = window.DUR_FILM, BEAT = 0.5 / K, BAR = 4 * BEAT, F = t => outOf(filmOf(t));
  const held = O => spdAt(O) < 0.5;
  const PHONE = F(4), VID0 = F(16), VID1 = F(30), DARK0 = F(40), DARK1 = F(46), DROP = F(48), MONT0 = F(50), LOGO = F(54), CARD = F(56), FADE = F(58);
  const ctx = new OfflineAudioContext(2, SR * DUR, SR);
  // seeded noise, so every render is identical
  let seed = 20261223;
  const rnd = () => { seed = (seed * 1664525 + 1013904223) >>> 0; return seed / 4294967296; };
  const noise = ctx.createBuffer(2, SR * 4, SR);
  for (let c = 0; c < 2; c++) { const d = noise.getChannelData(c); for (let i = 0; i < d.length; i++) d[i] = rnd() * 2 - 1; }

  // master: bus -> gentle compressor -> out (normalised after rendering)
  const comp = ctx.createDynamicsCompressor();
  comp.threshold.value = -12; comp.knee.value = 8; comp.ratio.value = 3.5; comp.attack.value = 0.004; comp.release.value = 0.14;
  comp.connect(ctx.destination);
  const bus = ctx.createGain(); bus.gain.value = 0.8; bus.connect(comp);
  // pad and bass duck under every kick (sidechain feel)
  const duck = ctx.createGain(); duck.connect(bus);
  for (let t = 0; t < DUR; t += BEAT) { duck.gain.setValueAtTime(0.42, t); duck.gain.setTargetAtTime(1, t + 0.02, 0.09); }

  const env = (g, t, a, peak, dec) => { g.gain.setValueAtTime(0, t); g.gain.linearRampToValueAtTime(peak, t + a); g.gain.setTargetAtTime(0, t + a, dec); };
  const pan = (node, p, dest) => { const s = ctx.createStereoPanner(); s.pan.value = p; node.connect(s); s.connect(dest); return s; };
  const nsrc = (t, dur) => { const s = ctx.createBufferSource(); s.buffer = noise; s.start(t, rnd() * 3, dur); return s; };
  const filt = (type, f, q = 0.7) => { const b = ctx.createBiquadFilter(); b.type = type; b.frequency.value = f; b.Q.value = q; return b; };

  function kick(t, v = 1) {
    const o = ctx.createOscillator(), g = ctx.createGain();
    o.frequency.setValueAtTime(165, t); o.frequency.exponentialRampToValueAtTime(46, t + 0.09);
    env(g, t, 0.003, 0.95 * v, 0.11); o.connect(g); g.connect(bus); o.start(t); o.stop(t + 0.7);
    const n = nsrc(t, 0.02), f = filt('bandpass', 3800, 1.2), ng = ctx.createGain(); env(ng, t, 0.001, 0.22 * v, 0.004);
    n.connect(f); f.connect(ng); ng.connect(bus);
  }
  function hat(t, v = 0.12, p = 0, open = false) {
    const n = nsrc(t, open ? 0.3 : 0.08), f = filt('highpass', 7600, 0.8), g = ctx.createGain();
    env(g, t, 0.001, v, open ? 0.07 : 0.018); n.connect(f); f.connect(g); pan(g, p, bus);
  }
  function clap(t, v = 0.32) {
    const f = filt('bandpass', 1500, 1.1), g = ctx.createGain(); f.connect(g); pan(g, 0.05, bus);
    g.gain.setValueAtTime(0, t);
    for (const k of [0, 0.009, 0.018]) { g.gain.setValueAtTime(v, t + k); g.gain.setTargetAtTime(0.0001, t + k + 0.001, 0.004); }
    g.gain.setValueAtTime(v * 0.8, t + 0.027); g.gain.setTargetAtTime(0, t + 0.028, 0.05);
    nsrc(t, 0.3).connect(f);
  }
  function hit(t, big = false) {
    const s = big ? 1.5 : 1;
    const o = ctx.createOscillator(), g = ctx.createGain();
    o.frequency.setValueAtTime(big ? 92 : 74, t); o.frequency.exponentialRampToValueAtTime(big ? 27 : 33, t + (big ? 1.1 : 0.5));
    env(g, t, 0.004, 0.8 * s, big ? 0.55 : 0.22); o.connect(g); g.connect(bus); o.start(t); o.stop(t + (big ? 3 : 1.4));
    const n = nsrc(t, big ? 1.2 : 0.5), f = filt(big ? 'lowpass' : 'bandpass', big ? 2600 : 1250, 0.8), ng = ctx.createGain();
    env(ng, t, 0.002, 0.34 * s, big ? 0.16 : 0.06); n.connect(f); f.connect(ng); pan(ng, -0.1, bus);
    for (const [fr, p] of [[3170, 0.25], [4730, -0.25]]) { // metal tick
      const m = ctx.createOscillator(), mg = ctx.createGain(), hp = filt('highpass', 2600, 0.7); m.type = 'square'; m.frequency.value = fr;
      env(mg, t, 0.001, 0.05 * s, 0.012); m.connect(hp); hp.connect(mg); pan(mg, p, bus); m.start(t); m.stop(t + 0.2);
    }
    if (big) { // a low A power chord under the biggest hit
      for (const fr of [55, 82.41, 110]) {
        const so = ctx.createOscillator(), lp = filt('lowpass', 1100, 0.6), sg = ctx.createGain(); so.type = 'sawtooth'; so.frequency.value = fr;
        env(sg, t, 0.005, 0.11, 0.6); so.connect(lp); lp.connect(sg); sg.connect(bus); so.start(t); so.stop(t + 4);
      }
    }
  }
  function swish(t, d = 0.24, v = 0.07, f0 = 700, f1 = 3600) { // the line wiping across
    const n = nsrc(t, d + 0.1), f = filt('bandpass', f0, 1.4), g = ctx.createGain();
    f.frequency.setValueAtTime(f0, t); f.frequency.exponentialRampToValueAtTime(f1, t + d);
    g.gain.setValueAtTime(0, t); g.gain.linearRampToValueAtTime(v, t + d * 0.6); g.gain.linearRampToValueAtTime(0, t + d);
    n.connect(f); f.connect(g); pan(g, 0, bus);
  }
  function tick(t, fr = 1900, v = 0.075, p = 0) { // cursor tap / counter tick
    const o = ctx.createOscillator(), g = ctx.createGain(); o.frequency.value = fr;
    env(g, t, 0.001, v, 0.008); o.connect(g); pan(g, p, bus); o.start(t); o.stop(t + 0.08);
  }

  // harmony: Am F C G, one chord per bar; the end card resolves to A major
  const A = 'Am', BARS = ['Am', 'F', 'C', 'G'];
  const ROOT = { Am: 55, F: 43.65, C: 65.41, G: 49, A: 55 };
  const PAD = { Am: [220, 261.63, 329.63], F: [174.61, 220, 261.63], C: [196, 261.63, 329.63], G: [196, 246.94, 293.66], A: [220, 277.18, 329.63] };
  const chordAt = t => (t >= LOGO ? 'A' : BARS[Math.floor(t / BAR + 1e-6) % 4]);
  // pad: soft detuned saws through a low-pass, one chord per bar, quieter on the black stage
  const padBus = ctx.createGain(); padBus.connect(duck);
  const padLP = filt('lowpass', 900, 0.5); padLP.connect(padBus);
  padBus.gain.setValueAtTime(0.0, 0); padBus.gain.linearRampToValueAtTime(0.07, 1.5);
  padBus.gain.setValueAtTime(0.07, DARK0); padBus.gain.linearRampToValueAtTime(0.05, DARK0 + 0.75);
  padBus.gain.setValueAtTime(0.05, DARK1); padBus.gain.linearRampToValueAtTime(0.08, DROP);
  padBus.gain.setValueAtTime(0.08, FADE); padBus.gain.linearRampToValueAtTime(0.0, DUR - 0.05);
  padLP.frequency.setValueAtTime(900, DARK1); padLP.frequency.exponentialRampToValueAtTime(3200, DROP); padLP.frequency.setTargetAtTime(1100, DROP, 0.5);
  // one chord per bar, except that the bar the logo lands in turns to A major at the logo itself, so the pad never
  // holds a bar's chord under the logo's A major bell
  const nBars = Math.ceil(DUR / BAR - 1e-6), cuts = [];
  for (let b = 0; b < nBars; b++) { cuts.push(b * BAR); if (LOGO > b * BAR + 0.05 && LOGO < (b + 1) * BAR - 0.05) cuts.push(LOGO); }
  cuts.push(nBars * BAR);
  for (let k = 0; k < cuts.length - 1; k++) {
    const t = cuts[k], len = cuts[k + 1] - t, ch = chordAt(t), last = k === cuts.length - 2;
    for (const fr of PAD[ch]) for (const [dt, p] of [[-0.06, -0.5], [0.06, 0.5]]) {
      const o = ctx.createOscillator(), g = ctx.createGain(); o.type = 'sawtooth'; o.frequency.value = fr; o.detune.value = dt * 100;
      g.gain.setValueAtTime(0, t); g.gain.linearRampToValueAtTime(0.33, t + 0.3); g.gain.setValueAtTime(0.33, t + len - 0.15); g.gain.linearRampToValueAtTime(last ? 0.2 : 0, t + len + 0.05);
      o.connect(g); pan(g, p, padLP); o.start(t); o.stop(t + len + 0.1);
    }
  }
  // bass: off-beat eighths from bar 3 (4.0 s), not over the end card
  const bassLP = filt('lowpass', 520, 0.9); bassLP.connect(duck);
  bassLP.frequency.setValueAtTime(520, DARK0); bassLP.frequency.linearRampToValueAtTime(300, DARK0 + 0.9);
  bassLP.frequency.setValueAtTime(300, DARK1); bassLP.frequency.exponentialRampToValueAtTime(1400, DROP); bassLP.frequency.setTargetAtTime(560, DROP, 0.4);
  for (let t = PHONE + BEAT / 2; t < CARD; t += BEAT) {
    const ch = chordAt(t), o = ctx.createOscillator(), o2 = ctx.createOscillator(), g = ctx.createGain();
    o.type = 'sawtooth'; o.frequency.value = ROOT[ch]; o2.type = 'sine'; o2.frequency.value = ROOT[ch];
    env(g, t, 0.006, 0.34, 0.09); o.connect(g); o2.connect(g); g.connect(bassLP);
    o.start(t); o2.start(t); o.stop(t + 0.4); o2.stop(t + 0.4);
  }
  // arp: sixteenths on chord tones in the video part and the montage
  const arpLP = filt('lowpass', 3200, 0.7); arpLP.connect(bus);
  for (let t = VID0; t < LOGO - 1e-6; t += BEAT / 2) {
    if (t >= VID1 - 1e-6 && t < MONT0 - 1e-6) continue;
    const ch = chordAt(t), notes = PAD[ch], i = Math.round(t / (BEAT / 2)) % 4, fr = notes[[0, 1, 2, 1][i]] * 2;
    const o = ctx.createOscillator(), g = ctx.createGain(); o.type = 'triangle'; o.frequency.value = fr;
    env(g, t, 0.003, i === 0 ? 0.07 : 0.045, 0.045); o.connect(g); pan(g, i % 2 ? 0.3 : -0.3, arpLP); o.start(t); o.stop(t + 0.25);
  }
  // drums
  for (let t = 0; t < DUR - 0.01; t += BEAT) {
    const v = t >= FADE - 1e-6 ? Math.max(0.12, 0.55 - ((t - FADE) / (DUR - FADE)) * 0.45) : t >= CARD - 1e-6 ? 0.8 : 1;
    kick(t, v);
    const inBar = Math.round((t % BAR) / BEAT) % 4; // 0..3
    if (t >= PHONE - 1e-6 && t < CARD - 1e-6 && (inBar === 1 || inBar === 3) && !held(t) && !(t >= DARK1 - 1e-6 && t < DROP - 1e-6)) clap(t, t >= DARK0 - 1e-6 && t < DARK1 - 1e-6 ? 0.24 : 0.32);
  }
  for (let t = BAR; t < CARD - 1e-6; t += BEAT / 4) { // hats
    const q = Math.round(t / (BEAT / 4)) % 4; // 0 on the beat, 2 on the off-beat
    if (held(t)) continue;
    const video = (t >= VID0 - 1e-6 && t < VID1 - 1e-6) || (t >= MONT0 - 1e-6 && t < LOGO - 1e-6), dark = t >= DARK0 - 1e-6 && t < DARK1 - 1e-6;
    if (q === 2) hat(t, dark ? 0.08 : 0.11, 0.15, false);
    else if (video && (q === 1 || q === 3)) hat(t, 0.055, q === 1 ? -0.2 : 0.2);
    else if (q === 0 && !dark && t >= PHONE - 1e-6) hat(t, 0.045, -0.15);
  }
  // riser, the bar before the payoff: noise sweeping up, a rising tone and a clap build, cut at the drop
  {
    const R0 = DARK1, RL = DROP - DARK1;
    const n = nsrc(R0, RL), f = filt('bandpass', 320, 1.6), g = ctx.createGain();
    f.frequency.setValueAtTime(320, R0); f.frequency.exponentialRampToValueAtTime(7000, DROP - 0.02);
    g.gain.setValueAtTime(0, R0); g.gain.linearRampToValueAtTime(0.2, DROP - 0.05); g.gain.linearRampToValueAtTime(0, DROP);
    n.connect(f); f.connect(g); pan(g, 0, bus);
    const o = ctx.createOscillator(), og = ctx.createGain(); o.type = 'triangle';
    o.frequency.setValueAtTime(220, R0); o.frequency.exponentialRampToValueAtTime(880, DROP - 0.02);
    og.gain.setValueAtTime(0, R0); og.gain.linearRampToValueAtTime(0.035, DROP - 0.05); og.gain.linearRampToValueAtTime(0, DROP);
    o.connect(og); og.connect(bus); o.start(R0); o.stop(DROP + 0.05);
    for (let t = R0; t < DROP - 0.01; t += t < R0 + RL / 2 ? BEAT / 2 : BEAT / 4) clap(t, 0.1 + 0.2 * ((t - R0) / RL));
  }
  // scene-change hits (STORYBOARD.md), the biggest on the payoff; the replaced bars' hits are gone, the new
  // chapter's are added (sticker sheet, pack, 3D photo, clock editor, live wallpaper)
  const HITS = [1, 2, 4, 6, 8, 10, 12, 14, 16, 18, 20, 22, 26, 28, 30, 36, 38, 40, 42, 44, 45, 54, 56, 100, 102.3, 104, 106, 109];
  for (const t of HITS) if (!cutOut(t)) hit(F(t));
  hit(DROP, true);
  // the line's own moves: strikes, the count, the montage wipes, the QR sweep
  swish(F(42.5), 0.2, 0.06); swish(F(42.75), 0.2, 0.06);
  for (let k = 0; k < 12; k++) tick(F(44.02 + k * 0.055 * (1 - k / 30)), 1300 + k * 95, 0.045, 0);
  // the showcase chapter (story 120-132.5): the phones glide in, the camera pushes in on the detail, taps on the controls
  swish(F(49.8), 0.3, 0.06, 500, 3600); // the payoff phone whips out, the first showcase phone whips in
  for (const t of [120.0, 122.0, 124.6, 128.1]) hit(F(t));
  for (const t of [122.0, 128.1, 132.1]) swish(F(t), 0.32, 0.05, 600, 3000);
  for (const t of [123.0, 125.35]) swish(F(t), 0.36, 0.045, 380, 1900); // zoom in
  for (const t of [124.1, 126.65]) swish(F(t), 0.3, 0.035, 1900, 420); // zoom out
  for (let k = 0; k < 4; k++) tick(F(128.42 + 0.07 * k), 1500 + 260 * k, 0.06, 0.05); // the 2027 digits rising
  for (const t of [129.5, 130.0, 130.5, 131.0, 131.5]) tick(F(t), 2600, 0.05, 0.12); // not just people: a photo a beat
  for (const t of [120.55, 122.42, 122.62, 123.4, 124.5, 124.98]) tick(F(t), 1850, 0.07, 0.1);
  hit(F(127.1)); swish(F(127.1), 0.5, 0.05, 2600, 500); // dark mode
  swish(F(56.1), 0.38, 0.06, 500, 2800);
  // stickers landing in the pack
  for (const a of RS.adds) tick(F(a), 2400, 0.05, 0.15);
  // the logo: a bright A major add9, rung like a bell
  for (const [fr, v] of [[220, 0.5], [277.18, 0.42], [329.63, 0.42], [493.88, 0.3], [659.25, 0.22]]) {
    for (const [mul, pv] of [[1, 1], [2, 0.28], [3, 0.08]]) {
      const o = ctx.createOscillator(), g = ctx.createGain(); o.frequency.value = fr * mul;
      env(g, LOGO, 0.004, 0.09 * v * pv, 1.6); o.connect(g); pan(g, (fr > 300 ? 0.25 : -0.25) * (mul === 1 ? 1 : -1), bus); o.start(LOGO); o.stop(LOGO + 8);
    }
  }
  // soft ticks on cursor taps
  for (const [t0] of CUR.pressF) { const o = outOf(t0); if (o < DUR) tick(o, 1850, 0.07, 0.1); }

  const buf = await ctx.startRendering();
  // normalise to -1 dBFS, short fade at the very end
  const L = buf.getChannelData(0), R = buf.getChannelData(1);
  let peak = 0; for (let i = 0; i < L.length; i++) peak = Math.max(peak, Math.abs(L[i]), Math.abs(R[i]));
  const gain = peak > 0 ? 0.891 / peak : 1, fade = Math.round(SR * 0.25);
  const n = L.length, out = new DataView(new ArrayBuffer(44 + n * 4));
  const wr = (o, s) => { for (let i = 0; i < s.length; i++) out.setUint8(o + i, s.charCodeAt(i)); };
  wr(0, 'RIFF'); out.setUint32(4, 36 + n * 4, true); wr(8, 'WAVE'); wr(12, 'fmt '); out.setUint32(16, 16, true);
  out.setUint16(20, 1, true); out.setUint16(22, 2, true); out.setUint32(24, SR, true); out.setUint32(28, SR * 4, true);
  out.setUint16(32, 4, true); out.setUint16(34, 16, true); wr(36, 'data'); out.setUint32(40, n * 4, true);
  for (let i = 0; i < n; i++) {
    const f = i > n - fade ? (n - i) / fade : 1;
    out.setInt16(44 + i * 4, Math.max(-32767, Math.min(32767, Math.round(L[i] * gain * f * 32767))), true);
    out.setInt16(46 + i * 4, Math.max(-32767, Math.min(32767, Math.round(R[i] * gain * f * 32767))), true);
  }
  const bytes = new Uint8Array(out.buffer); let s = '';
  for (let i = 0; i < bytes.length; i += 0x8000) s += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
  return btoa(s);
};
