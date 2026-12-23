// Render the showreel.  node render.mjs            -> hinterlay-showreel.mp4 (1920x1080, 60 fps, 15 s)
//                       node render.mjs --stills 0,1.6,5  -> stills/t_<s>.png (no motion blur)
// Serves the repo root over http (canvas pixels can't be read from file:// pages), drives Edge headless on the GPU.
import { chromium } from 'playwright-core';
import { createServer } from 'http';
import { readFile, mkdir, writeFile } from 'fs/promises';
import { spawn } from 'child_process';
import path from 'path';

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

const exe = process.env.BROWSER_EXE || 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe';
const browser = await chromium.launch({ executablePath: exe, headless: true, args: ['--use-angle=d3d11', '--enable-gpu', '--ignore-gpu-blocklist'] });
const page = await browser.newPage({ viewport: { width: 1920, height: 1080 } });
page.on('pageerror', e => console.error('page error:', e.message));
await page.goto(`http://127.0.0.1:${port}/marketing/showreel/index.html`, { waitUntil: 'networkidle' });
await page.evaluate(() => window.ready);

const grab = async (t, sub) => {
  const url = await page.evaluate(([t, sub]) => { seek(t, sub); return document.getElementById('out').toDataURL('image/png'); }, [t, sub]);
  return Buffer.from(url.split(',')[1], 'base64');
};
const si = process.argv.indexOf('--stills');
if (si > 0) {
  await mkdir(path.join(here, 'stills'), { recursive: true });
  for (const t of process.argv[si + 1].split(',').map(Number)) await writeFile(path.join(here, 'stills', `t_${t.toFixed(2)}.png`), await grab(t, 1));
  console.log('stills written');
} else {
  const FPS = 60, N = 15 * FPS, out = path.join(here, 'hinterlay-showreel.mp4');
  const ff = spawn('ffmpeg', ['-y', '-v', 'error', '-f', 'image2pipe', '-framerate', String(FPS), '-c:v', 'png', '-i', '-',
    '-c:v', 'libx264', '-preset', 'slow', '-crf', '17', '-pix_fmt', 'yuv420p', '-movflags', '+faststart', out], { stdio: ['pipe', 'inherit', 'inherit'] });
  const t0 = Date.now();
  for (let f = 0; f < N; f++) {
    const buf = await grab(f / FPS, 5);
    if (!ff.stdin.write(buf)) await new Promise(r => ff.stdin.once('drain', r));
    if (f % 60 === 0) console.log(`frame ${f}/${N}  ${((Date.now() - t0) / 1000).toFixed(0)} s`);
  }
  ff.stdin.end(); await new Promise(r => ff.on('close', r));
  console.log('wrote', out);
}
await browser.close(); server.close();
