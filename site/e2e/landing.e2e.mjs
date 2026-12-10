// Landing page e2e: node site/e2e/landing.e2e.mjs  (needs: npx -y -p playwright ... or `npm i -g playwright`)
// Serves ../ statically, opens it at phone and desktop widths, checks overflow, download link, console errors.
import { createServer } from 'node:http';
import { readFile, mkdir } from 'node:fs/promises';
import { extname, join, normalize, resolve, sep } from 'node:path';
import { fileURLToPath } from 'node:url';
import { chromium } from 'playwright';

const root = resolve(fileURLToPath(new URL('..', import.meta.url)));
const shots = process.env.SHOT_DIR || join(root, 'e2e', 'shots');
const APK = 'https://github.com/jeongchanho0914/deepoff-android/releases/latest/download/DeepOff.apk';
const types = { '.html': 'text/html; charset=utf-8', '.css': 'text/css', '.js': 'text/javascript', '.woff2': 'font/woff2' };

const server = createServer(async (req, res) => {
  const rel = normalize(decodeURIComponent(new URL(req.url, 'http://x').pathname)).replace(/^[/\\]+/, '') || 'index.html';
  const file = resolve(root, rel);
  if (!file.startsWith(root + sep)) { res.writeHead(403).end(); return; }
  try {
    const body = await readFile(file);
    res.writeHead(200, { 'content-type': types[extname(file)] || 'application/octet-stream' }).end(body);
  } catch { res.writeHead(404).end('not found'); }
});
await new Promise((r) => server.listen(0, '127.0.0.1', r));
const base = `http://127.0.0.1:${server.address().port}/index.html`;
await mkdir(shots, { recursive: true });

const browser = await chromium.launch();
let failed = 0;
const check = (ok, msg) => { console.log(`${ok ? 'PASS' : 'FAIL'} ${msg}`); if (!ok) failed++; };

for (const width of [390, 1280]) {
  const page = await browser.newPage({ viewport: { width, height: 844 } });
  const errors = [];
  page.on('console', (m) => { if (m.type() === 'error') errors.push(m.text()); });
  page.on('pageerror', (e) => errors.push(String(e)));
  page.on('requestfailed', (r) => errors.push(`requestfailed ${r.url()}`));
  await page.goto(base, { waitUntil: 'networkidle' });
  await page.waitForTimeout(800);
  const m = await page.evaluate(() => ({
    sw: document.documentElement.scrollWidth, cw: document.documentElement.clientWidth,
    bw: document.body.scrollWidth,
    links: [...document.querySelectorAll('a[href]')].map((a) => a.getAttribute('href')),
    text: document.body.innerText,
  }));
  check(m.sw <= m.cw && m.bw <= m.cw, `${width}px no horizontal overflow (scrollWidth ${m.sw} / clientWidth ${m.cw})`);
  check(m.links.filter((h) => h === APK).length >= 1, `${width}px APK link points to releases/latest/download/DeepOff.apk`);
  for (const t of ['같이 하면', '숏폼 정밀 차단', '배터리·프라이버시', '가두지 않는 잠금', '알 수 없는 앱 설치', '접근성', 'Shizuku', 'SHA-256', 'Android 9 이상', 'iOS는 지원하지 않아요', '개인정보']) {
    check(m.text.includes(t), `${width}px text contains "${t}"`);
  }
  for (const t of ['친구 승인', '해제 요청', '풀어 달라고']) {
    check(!m.text.includes(t), `${width}px text has no friend-unlock copy "${t}"`);
  }
  check(errors.length === 0, `${width}px console errors = ${errors.length}${errors.length ? ' ' + errors.join(' | ') : ''}`);
  await page.screenshot({ path: join(shots, `landing-${width}.png`), fullPage: true });
  await page.close();
}
await browser.close();
server.close();
console.log(failed ? `${failed} check(s) failed` : 'all checks passed');
process.exit(failed ? 1 : 0);
