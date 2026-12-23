// debug helper: node dbg.mjs l "<js expression using t>" t1 t2 ...
import { chromium } from 'playwright-core';
import path from 'node:path';
const here = path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Z]:)/, '$1'));
const [o, expr, ...ts] = process.argv.slice(2);
const browser = await chromium.launch({ executablePath: 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe', headless: true, args: ['--use-angle=d3d11', '--enable-gpu', '--allow-file-access-from-files', '--disable-web-security'] });
const ctx = await browser.newContext({ viewport: { width: o === 'p' ? 1080 : 1920, height: o === 'p' ? 1920 : 1080 } });
const page = await ctx.newPage();
page.on('pageerror', e => console.log('[pageerror]', e.message));
await page.goto('file:///' + path.join(here, 'showreel.html').replace(/\\/g, '/') + '?o=' + o);
await page.waitForFunction(() => window.READY === true, null, { timeout: 120000 });
for (const t of ts.map(Number)) {
  const r = await page.evaluate(([tt, ex]) => { window.seek(tt); const t = tt; return JSON.stringify(eval(ex)); }, [t, expr]);
  console.log(t, r);
}
await browser.close();
