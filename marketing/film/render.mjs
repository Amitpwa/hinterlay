// node render.mjs stills [t1 t2 ...]   -> frames/still_<t>.png (1 subframe)
// node render.mjs check                -> camera speed/zoom check at 30 fps (prints problems)
// node render.mjs film [out.mp4]       -> 60 fps, 16 motion-blur subframes, H.264 (silent)
import { chromium } from 'playwright-core';
import { spawn } from 'child_process';
import { mkdirSync } from 'fs';
import path from 'path';
import { pathToFileURL } from 'url';

const here = path.dirname(new URL(import.meta.url).pathname).replace(/^\/([A-Za-z]:)/, '$1');
const exe = process.env.BROWSER_EXE || 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe';
const [mode = 'stills', ...rest] = process.argv.slice(2);
const DUR = 14.5, FPS = 60, SUB = 16;

const browser = await chromium.launch({ executablePath: exe, headless: true,
  args: ['--use-angle=d3d11', '--enable-gpu', '--ignore-gpu-blocklist', '--allow-file-access-from-files'] });
const page = await browser.newPage({ viewport: { width: 1440, height: 1152 }, deviceScaleFactor: 1 });
page.on('console', m => { if (m.type() === 'error') console.log('page:', m.text()); });
await page.goto(pathToFileURL(path.join(here, 'film.html')).href);
await page.waitForFunction(() => window.READY || window.ERR, null, { timeout: 120000 });
const err = await page.evaluate(() => window.ERR);
if (err) { console.error(err); process.exit(1); }
mkdirSync(path.join(here, 'frames'), { recursive: true });

if (mode === 'stills') {
  const times = rest.length ? rest.map(Number) : [0, 1.6, 2.5, 5, 6.5, 9.3, 11];
  for (const t of times) {
    await page.evaluate(t => window.seek(t, 4), t);
    await page.screenshot({ path: path.join(here, 'frames', `still_${t.toFixed(2)}.png`) });
    console.log('still', t, JSON.stringify(await page.evaluate(t => window.camInfo(t), t)));
  }
} else if (mode === 'check') {
  // Speed down the page must never dip below ~0 during the flight; distance must not shrink (no zoom-in) before 9.25 s.
  const rows = await page.evaluate(() => { const r = []; for (let f = 0; f <= 14.5 * 30; f++) r.push(window.camInfo(f / 30)); return r; });
  let bad = 0;
  for (let k = 1; k < rows.length; k++) {
    const t = k / 30, v = (rows[k].ty - rows[k - 1].ty) * 30, dd = rows[k].d - rows[k - 1].d;
    if (t > 0.05 && t < 8.2 && v < 1) { bad++; console.log(`speed dip at ${t.toFixed(2)}s: ${v.toFixed(1)} px/s`); }
    if (t < 9.25 && dd < -1e-6) { bad++; console.log(`zoom-in at ${t.toFixed(2)}s: d ${rows[k - 1].d.toFixed(1)} -> ${rows[k].d.toFixed(1)}`); }
    if (k % 30 === 0) console.log(`${t.toFixed(1)}s  ty ${rows[k].ty.toFixed(0)}  speed ${v.toFixed(0)} px/s  d ${rows[k].d.toFixed(0)}  tilt ${rows[k].th.toFixed(1)}`);
  }
  console.log(bad ? `${bad} problems` : 'speed never dips, no zoom-in before the overhead');
} else if (mode === 'film') {
  const out = rest[0] || path.join(here, 'hinterlay-flyover.mp4');
  const ff = spawn('ffmpeg', ['-y', '-v', 'error', '-f', 'image2pipe', '-framerate', String(FPS), '-c:v', 'png', '-i', '-',
    '-c:v', 'libx264', '-preset', 'slow', '-crf', '16', '-pix_fmt', 'yuv420p', '-movflags', '+faststart', out], { stdio: ['pipe', 'inherit', 'inherit'] });
  const N = Math.round(DUR * FPS);
  const t0 = Date.now();
  for (let f = 0; f < N; f++) {
    await page.evaluate(([t, s]) => window.seek(t, s), [f / FPS, SUB]);
    const png = await page.screenshot({ type: 'png' });
    if (!ff.stdin.write(png)) await new Promise(r => ff.stdin.once('drain', r));
    if (f % 60 === 0) console.log(`frame ${f}/${N}  ${((Date.now() - t0) / 1000).toFixed(0)} s`);
  }
  ff.stdin.end(); await new Promise(r => ff.on('close', r));
  console.log('wrote', out);
}
await browser.close();
