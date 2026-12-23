'use strict';
// Soundtrack, written in code (Web Audio, OfflineAudioContext). 120 BPM, 30 bars, A minor.
// Kick on every beat; a hit (sub drop + noise burst + metal tick) on every scene change; off-beat bass and
// claps from bar 3; 16th hats and a soft arp in the video part; a quieter stretch on the black stage;
// a riser in bar 24 into the biggest hit at 48.0; a bright A major chord when the logo forms; the groove
// thins over the end card. Soft ticks where the cursor taps. Every sound is synthesised here: no samples.
window.renderSoundtrack = async function renderSoundtrack() {
  const SR = 48000, DUR = 60, BEAT = 0.5;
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
  for (let t = 0; t < DUR; t += BEAT) { duck.gain.setValueAtTime(0.42, t); duck.gain.setTargetAtTime(1, t + 0.02, 0.07); }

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
  const chordAt = t => (t >= 54 ? 'A' : BARS[Math.floor(t / 2) % 4]);
  // pad: soft detuned saws through a low-pass, one chord per bar, quieter on the black stage
  const padBus = ctx.createGain(); padBus.connect(duck);
  const padLP = filt('lowpass', 900, 0.5); padLP.connect(padBus);
  padBus.gain.setValueAtTime(0.0, 0); padBus.gain.linearRampToValueAtTime(0.07, 1.0);
  padBus.gain.setValueAtTime(0.07, 40); padBus.gain.linearRampToValueAtTime(0.05, 40.5);
  padBus.gain.setValueAtTime(0.05, 46); padBus.gain.linearRampToValueAtTime(0.08, 48);
  padBus.gain.setValueAtTime(0.08, 58); padBus.gain.linearRampToValueAtTime(0.0, 59.95);
  padLP.frequency.setValueAtTime(900, 46); padLP.frequency.exponentialRampToValueAtTime(3200, 48); padLP.frequency.setTargetAtTime(1100, 48, 0.4);
  for (let b = 0; b < 30; b++) {
    const t = b * 2, ch = chordAt(t), last = b === 29;
    for (const fr of PAD[ch]) for (const [dt, p] of [[-0.06, -0.5], [0.06, 0.5]]) {
      const o = ctx.createOscillator(), g = ctx.createGain(); o.type = 'sawtooth'; o.frequency.value = fr; o.detune.value = dt * 100;
      g.gain.setValueAtTime(0, t); g.gain.linearRampToValueAtTime(0.33, t + 0.25); g.gain.setValueAtTime(0.33, t + 1.85); g.gain.linearRampToValueAtTime(last ? 0.2 : 0, t + 2.05);
      o.connect(g); pan(g, p, padLP); o.start(t); o.stop(t + 2.1);
    }
  }
  // bass: off-beat eighths from bar 3 (4.0 s), not over the end card
  const bassLP = filt('lowpass', 520, 0.9); bassLP.connect(duck);
  bassLP.frequency.setValueAtTime(520, 40); bassLP.frequency.linearRampToValueAtTime(300, 40.6);
  bassLP.frequency.setValueAtTime(300, 46); bassLP.frequency.exponentialRampToValueAtTime(1400, 48); bassLP.frequency.setTargetAtTime(560, 48, 0.3);
  for (let t = 4.25; t < 56; t += BEAT) {
    const ch = chordAt(t), o = ctx.createOscillator(), o2 = ctx.createOscillator(), g = ctx.createGain();
    o.type = 'sawtooth'; o.frequency.value = ROOT[ch]; o2.type = 'sine'; o2.frequency.value = ROOT[ch];
    env(g, t, 0.006, 0.34, 0.07); o.connect(g); o2.connect(g); g.connect(bassLP);
    o.start(t); o2.start(t); o.stop(t + 0.3); o2.stop(t + 0.3);
  }
  // arp: sixteenths on chord tones in the video part and the montage
  const arpLP = filt('lowpass', 3200, 0.7); arpLP.connect(bus);
  for (let t = 16; t < 54; t += BEAT / 2) {
    if (t >= 30 && t < 50) continue;
    const ch = chordAt(t), notes = PAD[ch], i = Math.round(t / (BEAT / 2)) % 4, fr = notes[[0, 1, 2, 1][i]] * 2;
    const o = ctx.createOscillator(), g = ctx.createGain(); o.type = 'triangle'; o.frequency.value = fr;
    env(g, t, 0.003, i === 0 ? 0.07 : 0.045, 0.045); o.connect(g); pan(g, i % 2 ? 0.3 : -0.3, arpLP); o.start(t); o.stop(t + 0.25);
  }
  // drums
  for (let t = 0; t < DUR - 0.01; t += BEAT) {
    const v = t >= 58 ? 0.55 - (t - 58) * 0.15 : t >= 56 ? 0.8 : 1;
    kick(t, v);
    const inBar = Math.round((t % 2) / BEAT); // 0..3
    if (t >= 4 && t < 56 && (inBar === 1 || inBar === 3) && !(t >= 46 && t < 48)) clap(t, t >= 40 && t < 46 ? 0.24 : 0.32);
  }
  for (let t = 2; t < 56; t += BEAT / 4) { // hats
    const q = Math.round(t / (BEAT / 4)) % 4; // 0 on the beat, 2 on the off-beat
    const video = (t >= 16 && t < 30) || (t >= 50 && t < 54), dark = t >= 40 && t < 46;
    if (q === 2) hat(t, dark ? 0.08 : 0.11, 0.15, false);
    else if (video && (q === 1 || q === 3)) hat(t, 0.055, q === 1 ? -0.2 : 0.2);
    else if (q === 0 && !dark && t >= 4) hat(t, 0.045, -0.15);
  }
  // riser, bar 24 (46-48 s): noise sweeping up, a rising tone and a clap build, cut at the drop
  {
    const n = nsrc(46, 2.0), f = filt('bandpass', 320, 1.6), g = ctx.createGain();
    f.frequency.setValueAtTime(320, 46); f.frequency.exponentialRampToValueAtTime(7000, 47.98);
    g.gain.setValueAtTime(0, 46); g.gain.linearRampToValueAtTime(0.2, 47.95); g.gain.linearRampToValueAtTime(0, 48.0);
    n.connect(f); f.connect(g); pan(g, 0, bus);
    const o = ctx.createOscillator(), og = ctx.createGain(); o.type = 'triangle';
    o.frequency.setValueAtTime(220, 46); o.frequency.exponentialRampToValueAtTime(880, 47.98);
    og.gain.setValueAtTime(0, 46); og.gain.linearRampToValueAtTime(0.035, 47.95); og.gain.linearRampToValueAtTime(0, 48.0);
    o.connect(og); og.connect(bus); o.start(46); o.stop(48.05);
    for (let t = 46; t < 47.99; t += t < 47 ? BEAT / 2 : BEAT / 4) clap(t, 0.1 + 0.2 * ((t - 46) / 2));
  }
  // scene-change hits (STORYBOARD.md), the biggest on 48.0
  for (const t of [1, 2, 4, 6, 8, 10, 12, 14, 16, 18, 20, 22, 26, 28, 30, 32, 34, 35, 36, 38, 40, 42, 44, 45, 54, 56]) hit(t);
  hit(48, true);
  // the line's own moves: strikes, the count, the montage wipes, the QR sweep
  swish(42.5, 0.2, 0.06); swish(42.75, 0.2, 0.06);
  for (let k = 0; k < 12; k++) tick(44.02 + k * 0.055 * (1 - k / 30), 1300 + k * 95, 0.045, 0);
  for (let i = 0; i < 8; i++) swish(50 + i * 0.5, 0.3, 0.06, 600, 3200);
  swish(53.75, 0.25, 0.05, 900, 4200); swish(56.1, 0.38, 0.06, 500, 2800);
  // the logo: a bright A major add9, rung like a bell
  for (const [fr, v] of [[220, 0.5], [277.18, 0.42], [329.63, 0.42], [493.88, 0.3], [659.25, 0.22]]) {
    for (const [mul, pv] of [[1, 1], [2, 0.28], [3, 0.08]]) {
      const o = ctx.createOscillator(), g = ctx.createGain(); o.frequency.value = fr * mul;
      env(g, 54, 0.004, 0.09 * v * pv, 1.3); o.connect(g); pan(g, (fr > 300 ? 0.25 : -0.25) * (mul === 1 ? 1 : -1), bus); o.start(54); o.stop(60);
    }
  }
  // soft ticks on cursor taps
  for (const [t0] of CUR.press) if (t0 < DUR) tick(t0, 1850, 0.07, 0.1);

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
