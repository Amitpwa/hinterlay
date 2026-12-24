// Render a seek(t) film page to video with Edge headless on the GPU.
//   node render.mjs --page film.html?fmt=land --out out/film-1920x1080.mp4
//   node render.mjs --page film.html?fmt=port --stills 0,5,12      -> stills/<fmt>_t_<s>.png (no motion blur)
//   node render.mjs --page film.html?fmt=land --cues cues.json     -> sound cue list for make_score.py
// Defaults: --page index.html (the 15 s cut), --out hinterlay-showreel.mp4. Duration and size come from window.META.
// Serves the repo root over http (canvas pixels can't be read from file:// pages).
import { chromium } from 'playwright-core';
import { createServer } from 'http';
import { readFile, mkdir, writeFile } from 'fs/promises';
import { spawn } from 'child_process';
import path from 'path';

const arg = (k, d) => { const i = process.argv.indexOf(k); return i > 0 ? process.argv[i + 1] : d; };
const here = path.dirname(new URL(import.meta.url).pathname).replace(/^\/([A-Za-z]:)/, '$1');
const root = path.resolve(here, '..', '..');
const MIME = { '.html': 'text/html', '.js': 'text/javascript', '.webp': 'image/webp', '.png': 'image/png', '.jpg': 'image/jpeg', '.svg': 'image/svg+xml', '.ttf': 'font/ttf' };
const server = createServer(async (req, res) => {
  try {
    const p = path.join(root, decodeURIComponent(new URL(req.url, 'http://x').pathname));
    if (!p.startsWith(root)) throw 0;
    const body = await readFile(p);
    res.writeHead(200, { 'content-type': MIME[path.extname(p)] || 'application/octet-stream' }); res.end(body);
  } catch { res.writeHead(404); res.end(); }
}).listen(0, '127.0.0.1');
await new Promise(r => server.once('listening', r));
const port = server.address().port;

const pageName = arg('--page', 'index.html');
const exe = process.env.BROWSER_EXE || 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe';
const browser = await chromium.launch({ executablePath: exe, headless: true, args: ['--use-angle=d3d11', '--enable-gpu', '--ignore-gpu-blocklist'] });
const page = await browser.newPage({ viewport: { width: 1920, height: 1080 } });
page.on('pageerror', e => console.error('page error:', e.message));
await page.goto(`http://127.0.0.1:${port}/marketing/showreel/${pageName}`, { waitUntil: 'networkidle' });
await page.evaluate(() => window.ready);
const meta = await page.evaluate(() => window.META || { W: 1920, H: 1080, DUR: 15, fps: 60 });
const tag = (pageName.match(/fmt=(\w+)/) || [, 'reel'])[1];

const grab = async (t, sub) => {
  const url = await page.evaluate(([t, sub]) => { seek(t, sub); return document.getElementById('out').toDataURL('image/png'); }, [t, sub]);
  return Buffer.from(url.split(',')[1], 'base64');
};
if (arg('--cues')) {
  await writeFile(path.resolve(here, arg('--cues')), JSON.stringify({ dur: meta.DUR, cues: await page.evaluate(() => window.CUES) }, null, 1));
  console.log('cues written');
} else if (arg('--stills')) {
  await mkdir(path.join(here, 'stills'), { recursive: true });
  for (const t of arg('--stills').split(',').map(Number)) await writeFile(path.join(here, 'stills', `${tag}_t_${t.toFixed(2)}.png`), await grab(t, 1));
  console.log('stills written');
} else {
  const FPS = meta.fps || 60, N = Math.round(meta.DUR * FPS), out = path.resolve(here, arg('--out', 'hinterlay-showreel.mp4'));
  await mkdir(path.dirname(out), { recursive: true });
  const ff = spawn('ffmpeg', ['-y', '-v', 'error', '-f', 'image2pipe', '-framerate', String(FPS), '-c:v', 'png', '-i', '-',
    '-c:v', 'libx264', '-preset', 'slow', '-crf', '17', '-pix_fmt', 'yuv420p', '-movflags', '+faststart', out], { stdio: ['pipe', 'inherit', 'inherit'] });
  const t0 = Date.now();
  for (let f = 0; f < N; f++) {
    const buf = await grab(f / FPS, 5);
    if (!ff.stdin.write(buf)) await new Promise(r => ff.stdin.once('drain', r));
    if (f % 120 === 0) console.log(`frame ${f}/${N}  ${((Date.now() - t0) / 1000).toFixed(0)} s`);
  }
  ff.stdin.end(); await new Promise(r => ff.on('close', r));
  console.log('wrote', out);
}
await browser.close(); server.close();
