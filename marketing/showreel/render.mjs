// Render the Hinterlay showreel.
//   node render.mjs stills l 0.5 1.0 ...   one PNG per time       -> out/stills/
//   node render.mjs beats p [from] [to]     one PNG per half beat  -> out/beats/<o>/
//   node render.mjs audio                   soundtrack WAV         -> out/showreel.wav
//   node render.mjs film l|p [from] [to]    60 fps MP4 (3 subframes blended, audio muxed) -> out/
import { chromium } from 'playwright-core';
import fs from 'node:fs';
import path from 'node:path';
import { spawn } from 'node:child_process';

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
    const from = Number(rest[0] || 0), to = Number(rest[1] || 60);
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
  const from = Number(rest[0] || 0), to = Number(rest[1] || 60);
  const name = rest[2] || `showreel-${W}x${H}`;
  const wav = path.join(out, 'showreel.wav');
  const silent = path.join(out, `${name}.video.mp4`);
  const { browser, page, cdp } = await open(o);
  // 180 captures a second, three per output frame, blended by tmix, then every 3rd kept
  const ff = spawn('ffmpeg', ['-y', '-loglevel', 'error', '-f', 'image2pipe', '-framerate', '180', '-c:v', 'png', '-i', '-',
    '-vf', "tmix=frames=3:weights='1 1 1',select='eq(mod(n\\,3)\\,2)',setpts=N/60/TB",
    '-r', '60', '-c:v', 'libx264', '-preset', 'slow', '-crf', '15', '-pix_fmt', 'yuv420p', '-profile:v', 'high', '-movflags', '+faststart', silent], { stdio: ['pipe', 'inherit', 'inherit'] });
  const f0 = Math.round(from * 60), f1 = Math.round(to * 60);
  const t0 = Date.now();
  for (let f = f0; f < f1; f++) {
    for (let k = 0; k < 3; k++) {
      const t = (3 * f + k - 1) / 180;
      const b = await shot(page, cdp, Math.max(0, t));
      if (!ff.stdin.write(b)) await new Promise(r => ff.stdin.once('drain', r));
    }
    if (f % 60 === 0) { const el = (Date.now() - t0) / 1000; console.log(`frame ${f}/${f1}  ${el.toFixed(0)} s  eta ${(((f1 - f) * el) / Math.max(1, f - f0 + 1)).toFixed(0)} s`); }
  }
  ff.stdin.end();
  await new Promise(r => ff.on('close', r));
  await browser.close();
  const final = path.join(out, `${name}.mp4`);
  if (fs.existsSync(wav)) {
    await new Promise(r => spawn('ffmpeg', ['-y', '-loglevel', 'error', '-i', silent, '-ss', String(from), '-t', String(to - from), '-i', wav, '-map', '0:v', '-map', '1:a', '-c:v', 'copy', '-c:a', 'aac', '-b:a', '320k', '-shortest', '-movflags', '+faststart', final], { stdio: 'inherit' }).on('close', r));
    fs.unlinkSync(silent);
  } else fs.renameSync(silent, final);
  console.log('wrote', final);
}
