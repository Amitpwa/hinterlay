// Render the Hinterlay showreel.
//   node render.mjs stills l 0.5 1.0 ...   one PNG per time       -> out/stills/
//   node render.mjs beats p [from] [to]     one PNG per half beat  -> out/beats/<o>/
//   node render.mjs audio                   soundtrack WAV         -> out/showreel.wav
//   node render.mjs film l|p [from] [to]    60 fps MP4 (whole film: 0 to the page's DUR_FILM, 116.25 s) (3 or more subframes blended per frame, audio muxed) -> out/
import { chromium } from 'playwright-core';
import fs from 'node:fs';
import path from 'node:path';
import { spawn } from 'node:child_process';
import zlib from 'node:zlib';

const here = path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Z]:)/, '$1'));
const out = path.join(here, 'out');
fs.mkdirSync(out, { recursive: true });
const EDGE = 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe';
const [mode, o = 'l', ...rest] = process.argv.slice(2);
const P = o === 'p';
const W = P ? 1080 : 1920, H = P ? 1920 : 1080;

async function open(ori) {
  const browser = await chromium.launch({ executablePath: EDGE, headless: true, args: ['--use-angle=d3d11', '--enable-gpu', '--ignore-gpu-blocklist', '--allow-file-access-from-files', '--disable-web-security', '--force-color-profile=srgb', '--hide-scrollbars'] });
  const ctx = await browser.newContext({ viewport: { width: ori === 'p' ? 1080 : 1920, height: ori === 'p' ? 1920 : 1080 }, deviceScaleFactor: 1 });
  const page = await ctx.newPage();
  page.on('console', m => { if (m.type() === 'error' || m.type() === 'warning') console.log('[page]', m.text()); });
  page.on('pageerror', e => console.log('[pageerror]', e.message));
  const url = 'file:///' + path.join(here, 'showreel.html').replace(/\\/g, '/') + '?o=' + ori;
  await page.goto(url);
  await page.waitForFunction(() => window.READY === true, null, { timeout: 120000 });
  const cdp = await ctx.newCDPSession(page);
  return { browser, page, cdp };
}
// The browser's own screenshots: 8-bit RGB(A) PNG, not interlaced, rows filtered with "Up" (others handled, slower).
function readPNG(buf) {
  let p = 8, w = 0, h = 0, ct = 0;
  const idat = [];
  while (p < buf.length) {
    const len = buf.readUInt32BE(p), type = buf.toString('latin1', p + 4, p + 8);
    if (type === 'IHDR') { w = buf.readUInt32BE(p + 8); h = buf.readUInt32BE(p + 12); ct = buf[p + 17]; if (buf[p + 16] !== 8 || buf[p + 20] !== 0 || (ct !== 2 && ct !== 6)) throw new Error('unexpected PNG format'); }
    else if (type === 'IDAT') idat.push(buf.subarray(p + 8, p + 8 + len));
    else if (type === 'IEND') break;
    p += 12 + len;
  }
  const raw = zlib.inflateSync(Buffer.concat(idat)), bpp = ct === 6 ? 4 : 3, stride = w * bpp;
  const out = new Uint8Array(h * stride), o32 = stride % 4 === 0 ? new Uint32Array(out.buffer) : null, sw = stride / 4;
  for (let y = 0; y < h; y++) {
    const f = raw[y * (stride + 1)], s = y * (stride + 1) + 1, d = y * stride, u = d - stride;
    out.set(raw.subarray(s, s + stride), d);
    if (f === 0 || (f === 2 && y === 0)) continue;
    if (f === 2 && o32) { // add the row above, 4 bytes at a time, each byte wrapping on its own
      for (let i = d / 4, e = i + sw; i < e; i++) { const a = o32[i], b = o32[i - sw]; o32[i] = ((a & 0x7f7f7f7f) + (b & 0x7f7f7f7f)) ^ ((a ^ b) & 0x80808080); }
    } else if (f === 2) for (let i = 0; i < stride; i++) out[d + i] = (out[d + i] + out[u + i]) & 255;
    else if (f === 1) for (let i = bpp; i < stride; i++) out[d + i] = (out[d + i] + out[d + i - bpp]) & 255;
    else if (f === 3) for (let i = 0; i < stride; i++) out[d + i] = (out[d + i] + (((i >= bpp ? out[d + i - bpp] : 0) + (y ? out[u + i] : 0)) >> 1)) & 255;
    else for (let i = 0; i < stride; i++) {
      const a = i >= bpp ? out[d + i - bpp] : 0, b = y ? out[u + i] : 0, c = i >= bpp && y ? out[u + i - bpp] : 0, q = a + b - c;
      const pa = Math.abs(q - a), pb = Math.abs(q - b), pc = Math.abs(q - c);
      out[d + i] = (out[d + i] + (pa <= pb && pa <= pc ? a : pb <= pc ? b : c)) & 255;
    }
  }
  if (bpp === 3) return out;
  const rgb = new Uint8Array(w * h * 3); // drop alpha (the page is opaque)
  for (let i = 0, j = 0; i < out.length; i += 4, j += 3) { rgb[j] = out[i]; rgb[j + 1] = out[i + 1]; rgb[j + 2] = out[i + 2]; }
  return rgb;
}
async function shot(page, cdp, t) {
  await page.evaluate(tt => window.seek(tt), t);
  const r = await cdp.send('Page.captureScreenshot', { format: 'png', optimizeForSpeed: true, captureBeyondViewport: false });
  return Buffer.from(r.data, 'base64');
}

if (mode === 'stills' || mode === 'beats') {
  const { browser, page, cdp } = await open(o);
  let times = rest.map(Number);
  let dir = path.join(out, 'stills');
  if (mode === 'beats') {
    const from = Number(rest[0] || 0), to = Number(rest[1] || (await page.evaluate(() => window.DUR_FILM)));
    times = []; for (let t = from; t < to - 1e-6; t += 0.25) times.push(+t.toFixed(3));
    dir = path.join(out, 'beats', o);
  }
  fs.mkdirSync(dir, { recursive: true });
  for (const t of times) {
    const b = await shot(page, cdp, t);
    fs.writeFileSync(path.join(dir, `${o}_${t.toFixed(3).padStart(6, '0')}.png`), b);
  }
  console.log('wrote', times.length, 'stills to', dir);
  await browser.close();
} else if (mode === 'audio') {
  const { browser, page } = await open('l');
  const b64 = await page.evaluate(async () => await window.renderSoundtrack());
  fs.writeFileSync(path.join(out, 'showreel.wav'), Buffer.from(b64, 'base64'));
  console.log('wrote out/showreel.wav');
  await browser.close();
} else if (mode === 'film') {
  const from = Number(rest[0] || 0);
  const name = rest[2] || `showreel-${W}x${H}`;
  const wav = path.join(out, 'showreel.wav');
  const silent = path.join(out, `${name}.video.mp4`);
  const { browser, page, cdp } = await open(o);
  const to = Number(rest[1] || (await page.evaluate(() => window.DUR_FILM)));
  // Each frame is the average of N captures spread evenly over its 1/60 s (N = 3, so t = (3f + k - 1) / 180, or more
  // where the page says blur cannot stand in for them: window.subframes). Averaged here, sent to ffmpeg as raw RGB.
  const ff = spawn('ffmpeg', ['-y', '-loglevel', 'error', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-s', `${W}x${H}`, '-framerate', '60', '-i', '-',
    '-c:v', 'libx264', '-threads', '12', '-preset', 'slow', '-crf', '15', '-pix_fmt', 'yuv420p', '-profile:v', 'high', '-movflags', '+faststart', silent], { stdio: ['pipe', 'inherit', 'inherit'] });
  const f0 = Math.round(from * 60), f1 = Math.round(to * 60);
  const NS = await page.evaluate(([a, b]) => { const n = []; for (let f = a; f < b; f++) n.push(window.subframes(f)); return n; }, [f0, f1]);
  const jobs = [];
  NS.forEach((n, i) => { for (let k = 0; k < n; k++) jobs.push({ f: f0 + i, n, last: k === n - 1, t: Math.max(0, (f0 + i) / 60 - 1 / 120 + (k + 0.5) / (60 * n)) }); });
  const words = (W * H * 3) / 4, lo = new Uint32Array(words), hi = new Uint32Array(words); // two 16-bit sums per word
  const luts = {};
  const t0 = Date.now();
  // the next capture is under way in the browser while this one is decoded and added
  const grab = t => page.evaluate(tt => window.seek(tt), t).then(() => cdp.send('Page.captureScreenshot', { format: 'png', optimizeForSpeed: true, captureBeyondViewport: false }));
  let pending = grab(jobs[0].t);
  for (let j = 0; j < jobs.length; j++) {
    const r = await pending, J = jobs[j];
    if (j + 1 < jobs.length) pending = grab(jobs[j + 1].t);
    const px = new Uint32Array(readPNG(Buffer.from(r.data, 'base64')).buffer);
    for (let i = 0; i < words; i++) { const v = px[i]; lo[i] += v & 0x00ff00ff; hi[i] += (v >>> 8) & 0x00ff00ff; }
    if (!J.last) continue;
    const L = luts[J.n] || (luts[J.n] = Uint8Array.from({ length: 255 * J.n + 1 }, (_, s) => Math.round(s / J.n)));
    const frame = Buffer.allocUnsafe(words * 4), o32 = new Uint32Array(frame.buffer, frame.byteOffset, words);
    for (let i = 0; i < words; i++) { const a = lo[i], b = hi[i]; o32[i] = (L[a & 0xffff] | (L[b & 0xffff] << 8) | (L[a >>> 16] << 16) | (L[b >>> 16] << 24)) >>> 0; }
    lo.fill(0); hi.fill(0);
    if (!ff.stdin.write(frame)) await new Promise(res => ff.stdin.once('drain', res));
    if (J.f % 60 === 0) { const el = (Date.now() - t0) / 1000; console.log(`frame ${J.f}/${f1}  ${el.toFixed(0)} s  eta ${(((f1 - J.f) * el) / Math.max(1, J.f - f0 + 1)).toFixed(0)} s`); }
  }
  console.log(`subframes: ${jobs.length} for ${NS.length} frames (${(jobs.length / NS.length).toFixed(2)} a frame)`);
  ff.stdin.end();
  await new Promise(r => ff.on('close', r));
  await browser.close();
  const final = path.join(out, `${name}.mp4`);
  if (fs.existsSync(wav)) {
    const code = await new Promise(r => spawn('ffmpeg', ['-y', '-loglevel', 'error', '-i', silent, '-ss', String(from), '-t', String(to - from), '-i', wav, '-map', '0:v', '-map', '1:a', '-c:v', 'copy', '-c:a', 'aac', '-b:a', '320k', '-shortest', '-movflags', '+faststart', final], { stdio: 'inherit' }).on('close', r));
    // never lose the picture: if adding the sound failed, keep the silent video as the result (films.sh adds the sound again when it joins)
    if (code === 0) fs.unlinkSync(silent); else { console.log('adding the sound failed, keeping the silent video'); fs.renameSync(silent, final); }
  } else fs.renameSync(silent, final);
  console.log('wrote', final);
}
