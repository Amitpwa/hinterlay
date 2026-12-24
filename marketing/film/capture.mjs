// Capture the landing page for the fly-over film.
// node capture.mjs [url]  -> capture/page.png (pieces hidden), capture/piece_N.png, capture/layers.json
import { chromium } from 'playwright-core';
import { mkdirSync, writeFileSync } from 'fs';
import { pathToFileURL } from 'url';
import path from 'path';

const here = path.dirname(new URL(import.meta.url).pathname).replace(/^\/([A-Za-z]:)/, '$1');
const url = process.argv[2] || pathToFileURL(path.join(here, '..', 'landing', 'index.html')).href;
const out = path.join(here, 'capture');
const PAD = 28;
mkdirSync(out, { recursive: true });

const exe = process.env.BROWSER_EXE || 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe';
const browser = await chromium.launch({ executablePath: exe, headless: true });
const page = await browser.newPage({ viewport: { width: 1440, height: 1000 }, deviceScaleFactor: 2 });
await page.goto(url, { waitUntil: 'networkidle' });
// Scroll to the bottom once so lazy images / scroll effects settle, then back to the top.
await page.evaluate(async () => {
  for (let y = 0; y < document.body.scrollHeight; y += 600) { window.scrollTo(0, y); await new Promise(r => setTimeout(r, 60)); }
  window.scrollTo(0, 0);
  await document.fonts.ready;
});
await page.waitForTimeout(500);

const layers = await page.evaluate(() => [...document.querySelectorAll('[data-layer]')].map((el, i) => {
  const r = el.getBoundingClientRect();
  return { i, kind: el.dataset.layer, x: r.left + scrollX, y: r.top + scrollY, w: r.width, h: r.height,
           radius: parseFloat(getComputedStyle(el).borderTopLeftRadius) || 0 };
}));
const pageH = await page.evaluate(() => document.documentElement.scrollHeight);
// Anchors the camera timing locks to (page px): section titles, hero bottom, button.
const anchors = await page.evaluate(() => {
  const y = el => { const r = el.getBoundingClientRect(); return { top: r.top + scrollY, mid: r.top + scrollY + r.height / 2, bottom: r.bottom + scrollY }; };
  return { hero: y(document.querySelector('.hero')), titles: [...document.querySelectorAll('h1,h2')].map(y),
           footerTitle: y(document.querySelector('footer h2')) };
});

// 1) the page with every piece hidden
await page.addStyleTag({ content: '[data-layer]{visibility:hidden !important}' });
await page.screenshot({ path: path.join(out, 'page.png'), fullPage: true });

// 2) each piece alone on a transparent background
await page.addStyleTag({ content: 'html,body{background:transparent !important} *{visibility:hidden !important} .solo,.solo *{visibility:visible !important} [data-layer]{visibility:hidden}' });
for (const L of layers) {
  await page.evaluate(i => {
    document.querySelectorAll('.solo').forEach(e => e.classList.remove('solo'));
    document.querySelectorAll('[data-layer]')[i].classList.add('solo');
  }, L.i);
  L.file = `piece_${L.i}.png`;
  L.pad = PAD;
  await page.screenshot({ path: path.join(out, L.file), omitBackground: true, fullPage: true,
    clip: { x: L.x - PAD, y: L.y - PAD, width: L.w + 2 * PAD, height: L.h + 2 * PAD } });
}
writeFileSync(path.join(out, 'layers.json'), JSON.stringify({ width: 1440, height: pageH, scale: 2, anchors, layers }, null, 1));
console.log(`page 1440x${pageH}, ${layers.length} pieces`);
await browser.close();
