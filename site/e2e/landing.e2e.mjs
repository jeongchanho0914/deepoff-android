// Landing page e2e: cd site/e2e && npm install && npm test
// Serves ../ (site/) with the headers from ../vercel.json, CSP included, so a CSP violation shows up as a
// console error just as it would on Vercel. version.json and DeepOff.apk are fixtures set per test
// (the real ones are built by the operator and never committed). Each test title = a scenario in
// docs/specs/landing-vercel.feature.
import { createServer } from 'node:http';
import { readFile, mkdir } from 'node:fs/promises';
import { readFileSync } from 'node:fs';
import { execFileSync } from 'node:child_process';
import { extname, join, normalize, resolve, sep } from 'node:path';
import { fileURLToPath } from 'node:url';
import { homedir } from 'node:os';
import { chromium } from 'playwright';
import { createRequire } from 'node:module';

// axe: the shared helper (~/.claude/scripts/a11y-axe.mjs) when it is there, otherwise the same check with the local axe-core.
const axeCheck = await import(join(homedir(), '.claude/scripts/a11y-axe.mjs')).then((m) => m.axeCheck, () => async (page) => {
  await page.addScriptTag({ content: readFileSync(createRequire(import.meta.url).resolve('axe-core/axe.min.js'), 'utf8') });
  const v = await page.evaluate(async () => (await window.axe.run(document, { runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'] }, resultTypes: ['violations'] })).violations
    .map((x) => ({ id: x.id, impact: x.impact || 'minor', targets: x.nodes.slice(0, 3).map((n) => n.target.join(' ')) })));
  return { serious: v.filter((x) => x.impact === 'serious' || x.impact === 'critical'), minor: v.filter((x) => x.impact !== 'serious' && x.impact !== 'critical') };
});

const root = resolve(fileURLToPath(new URL('..', import.meta.url)));
const repo = resolve(root, '..');
const shots = process.env.SHOT_DIR || join(root, 'e2e', 'shots');
const types = { '.html': 'text/html; charset=utf-8', '.css': 'text/css; charset=utf-8', '.js': 'text/javascript; charset=utf-8', '.woff2': 'font/woff2', '.json': 'application/json' };

// ── vercel.json headers, parsed once. The server knows the two source forms this site uses ("/(.*)" and a literal
// path) and refuses any other, so a config it cannot apply fails the run instead of passing untested. ──
const vercel = JSON.parse(readFileSync(join(root, 'vercel.json'), 'utf8'));
const rules = (vercel.headers || []).map((h) => {
  if (h.has || h.missing || (h.source !== '/(.*)' && !/^\/[\w.-]+$/.test(h.source))) throw new Error(`e2e server cannot apply vercel.json source ${h.source}`);
  return { match: (p) => h.source === '/(.*)' || h.source === p, headers: h.headers };
});

const fx = { version: null, apk: null };
const SHA = 'a3f1c2d4e5b6978877665544332211ffeeddccbbaa99887766554433221100ab';
const VERSION = { versionCode: 64005, versionName: '6.4.5-pro', sha256: SHA, size: 23456789, releasedAt: '2026-12-18T16:30:00Z', releaseNotes: '긴급 해제 기본 3분' };

const server = createServer(async (req, res) => {
  const path = new URL(req.url, 'http://x').pathname;
  let status = 200, body, type;
  if (path === '/version.json') {
    if (fx.version === null) status = 404; else { body = fx.version; type = types['.json']; }
  } else if (path === '/DeepOff.apk') {
    if (fx.apk === null) status = 404; else { body = fx.apk; type = 'application/octet-stream'; }
  } else {
    const rel = normalize(decodeURIComponent(path)).replace(/^[/\\]+/, '') || 'index.html';
    const file = resolve(root, rel);
    if (!file.startsWith(root + sep) || rel.startsWith('e2e')) status = 403;
    else { try { body = await readFile(file); type = types[extname(file)] || 'application/octet-stream'; } catch { status = 404; } }
  }
  const h = {};
  if (status === 200) h['content-type'] = type;
  for (const r of rules) if (r.match(path)) for (const { key, value } of r.headers) h[key.toLowerCase()] = value;
  res.writeHead(status, h).end(status === 200 ? body : 'not found');
});
await new Promise((r) => server.listen(0, '127.0.0.1', r));
const origin = `http://127.0.0.1:${server.address().port}`;
await mkdir(shots, { recursive: true });
const browser = await chromium.launch();

async function open(width, { reducedMotion = 'no-preference', bypassCSP = false, perms = [] } = {}) {
  const ctx = await browser.newContext({ viewport: { width, height: 844 }, reducedMotion, bypassCSP, acceptDownloads: true });
  if (perms.length) await ctx.grantPermissions(perms, { origin });
  const page = await ctx.newPage();
  const errors = [], requests = [];
  // Chrome logs its own console line for a missing /version.json; the page is built to live without it, so only that one is ignored.
  page.on('console', (m) => { if (m.type() === 'error' && new URL(m.location().url || origin).pathname !== '/version.json') errors.push(m.text()); });
  page.on('pageerror', (e) => errors.push(String(e)));
  page.on('requestfailed', (r) => errors.push(`requestfailed ${r.url()}`));
  page.on('request', (r) => requests.push(r.url()));
  // Any failed response is an error, except /version.json, which the page is built to live without.
  page.on('response', (r) => { if (r.status() >= 400 && new URL(r.url()).pathname !== '/version.json') errors.push(`http ${r.status()} ${r.url()}`); });
  await page.addInitScript(() => { window.__csp = []; document.addEventListener('securitypolicyviolation', (e) => window.__csp.push(e.violatedDirective + ' ' + e.blockedURI)); });
  await page.goto(origin + '/', { waitUntil: 'networkidle' });
  const csp = await page.evaluate(() => window.__csp);
  errors.push(...csp.map((c) => 'csp ' + c));
  return { ctx, page, errors, requests };
}
const text = (page) => page.evaluate(() => document.body.textContent.replace(/\s+/g, ' '));

const apkHrefs = (page) => page.locator('a[data-apk]').evaluateAll((as) => as.map((a) => a.getAttribute('href')));

const tests = [];
const test = (name, fn) => tests.push({ name, fn });
const eq = (a, b, msg) => { if (a !== b) throw new Error(`${msg}: expected ${JSON.stringify(b)}, got ${JSON.stringify(a)}`); };
const ok = (v, msg) => { if (!v) throw new Error(msg); };

test('360·390·1280px 화면에서 가로 스크롤이 생기지 않아요', async () => {
  fx.version = JSON.stringify(VERSION); fx.apk = Buffer.from('PK\x03\x04 fake apk');
  for (const width of [360, 390, 1280]) {
    const { ctx, page } = await open(width);
    const m = await page.evaluate(() => ({ sw: document.documentElement.scrollWidth, cw: document.documentElement.clientWidth, bw: document.body.scrollWidth }));
    ok(m.sw <= m.cw && m.bw <= m.cw, `${width}px overflow: scrollWidth ${m.sw}/${m.bw} > clientWidth ${m.cw}`);
    await page.screenshot({ path: join(shots, `landing-${width}.png`), fullPage: true });
    await ctx.close();
  }
});

test('다운로드 버튼은 같은 주소의 /DeepOff.apk를 download 속성으로 받아요', async () => {
  fx.version = JSON.stringify(VERSION); fx.apk = Buffer.from('PK\x03\x04 fake apk');
  const { ctx, page } = await open(390);
  const links = await page.evaluate(() => [...document.querySelectorAll('a[data-apk]')].map((a) => ({ raw: a.getAttribute('href'), abs: a.href, dl: a.hasAttribute('download') })));
  ok(links.length >= 2, `expected at least 2 download buttons, got ${links.length}`);
  for (const l of links) {
    eq(l.raw, '/DeepOff.apk', 'href');
    eq(new URL(l.abs).origin, origin, 'same origin');
    ok(l.dl, 'download attribute');
  }
  const apkLinks = await page.evaluate(() => [...document.querySelectorAll('a[href]')].map((a) => a.href).filter((h) => /\.apk(\?|$)/i.test(h)));
  ok(apkLinks.every((h) => h === origin + '/DeepOff.apk'), `every .apk link is same-origin /DeepOff.apk: ${apkLinks.join(', ')}`);
  const [dl] = await Promise.all([page.waitForEvent('download'), page.click('a[data-apk] >> nth=0')]);
  eq(dl.suggestedFilename(), 'DeepOff.apk', 'downloaded file name');
  await ctx.close();
});

test('version.json이 있으면 버전·크기·날짜·SHA-256을 보여 줘요', async () => {
  fx.version = JSON.stringify(VERSION);
  const { ctx, page, errors } = await open(1280);
  const t = await text(page);
  for (const s of ['6.4.5-pro', '22.4MB', '2026년 12월 19일', SHA, '긴급 해제 기본 3분']) ok(t.includes(s), `page shows "${s}"`);
  eq(errors.length, 0, `console errors ${errors.join(' | ')}`);
  await ctx.close();
});

test('SHA-256 복사 버튼을 누르면 해시가 복사돼요', async () => {
  fx.version = JSON.stringify(VERSION);
  const { ctx, page, errors } = await open(390, { perms: ['clipboard-read', 'clipboard-write'] });
  await page.click('#sha-copy');
  await page.waitForTimeout(150);
  eq(await page.evaluate(() => navigator.clipboard.readText()), SHA, 'clipboard');
  eq((await page.textContent('#sha-copy')).trim(), '복사했어요', 'button label');
  eq(errors.length, 0, `console errors ${errors.join(' | ')}`);
  await ctx.close();
});

test('version.json이 없어도 페이지와 다운로드 버튼은 그대로 써요', async () => {
  fx.version = null;
  const { ctx, page, errors } = await open(390);
  const hrefs = await apkHrefs(page);
  ok(hrefs.length >= 2 && hrefs.every((h) => h === '/DeepOff.apk'), `buttons still point to /DeepOff.apk: ${hrefs}`);
  const v = await page.textContent('#ver');
  ok(/최신 버전/.test(v), `version line says 최신 버전: "${v}"`);
  ok(await page.isHidden('#sha-box'), 'SHA box hidden without a hash');
  eq(errors.length, 0, `console errors ${errors.join(' | ')}`);
  await ctx.close();
});

test('version.json이 깨졌거나 이상한 값이어도 안전하게 보여 줘요', async () => {
  for (const [label, body] of [
    ['not json', '{oops'],
    ['bad sha + html notes', JSON.stringify({ ...VERSION, sha256: 'zz<script>', size: 'big', releasedAt: 'not a date', releaseNotes: '<img src=x onerror=alert(1)>새 기능' })],
    ['json array', '[1,2,3]'],
  ]) {
    fx.version = body;
    const { ctx, page, errors } = await open(390);
    const hrefs = await apkHrefs(page);
    ok(hrefs.every((h) => h === '/DeepOff.apk'), `${label}: buttons intact`);
    ok(await page.isHidden('#sha-box'), `${label}: invalid hash not shown`);
    ok(await page.evaluate(() => !document.querySelector('main img')), `${label}: no injected element`);
    if (label.startsWith('bad')) {
      const t = await text(page);
      ok(t.includes('<img src=x onerror=alert(1)>새 기능'), `${label}: notes shown as plain text`);
      ok(!t.includes('NaN') && !t.includes('Invalid'), `${label}: no NaN/Invalid Date`);
    }
    eq(errors.length, 0, `${label}: console errors ${errors.join(' | ')}`);
    await ctx.close();
  }
});

test('처음 온 사람이 알아야 할 내용이 모두 있어요', async () => {
  fx.version = null;
  const { ctx, page } = await open(1280);
  const t = await text(page);
  const must = [
    // what it does
    '끝날 때까지', '숏폼', '쇼츠', '릴스', '틱톡', '네이버 클립', '예약 잠금', '사용 목표', '까망이', '친구', '집중 시간', '긴급 해제', '3분', '긴급전화', '전화', '알람', '항상 열려요',
    // who / privacy / permissions / platform
    '이런 분께 맞아요', '기기 안에만', '친구가 있을 때만 닉네임·캐릭터·집중 시간·잠금 상태(연속 일수 포함)를 올려요', '쓴 앱의 이름', '광고',
    '접근성 서비스', '다른 앱 위에 표시', '사용 정보 접근', '정확한 알람', '배터리 최적화', '전화 상태', 'Shizuku',
    'Android 9 이상', 'iOS는 지원하지 않아요',
    // install + faq
    '출처를 알 수 없는 앱', 'Play 프로텍트', '예전 테스트', '자주 묻는 질문', '설치 경고', '업데이트', '지우', '잠금 중',
  ];
  const miss = must.filter((s) => !t.includes(s));
  eq(miss.length, 0, `missing copy: ${miss.join(', ')}`);
  const steps = await page.locator('#install ol > li').count();
  ok(steps >= 3 && steps <= 4, `install guide has 3–4 steps (${steps})`);
  ok((await page.locator('#faq details').count()) >= 3, 'FAQ has at least 3 questions');
  await ctx.close();
});

test('없는 기능은 적지 않아요', async () => {
  fx.version = null;
  const { ctx, page } = await open(1280);
  const t = await text(page);
  for (const s of ['친구 승인', '해제 요청', '풀어 달라고', 'releases/latest', 'GitHub 릴리스', '기본 30분']) ok(!t.includes(s), `no "${s}"`);
  const html = await page.content();
  ok(!/github\.com\/[^"']*releases/i.test(html), 'no GitHub Releases link');
  await ctx.close();
});

test('콘솔 오류와 CSP 위반이 하나도 없어요', async () => {
  fx.version = JSON.stringify(VERSION); fx.apk = Buffer.from('x');
  ok(rules.length > 0, 'vercel.json headers are applied by the test server');
  for (const width of [360, 390, 1280]) {
    const { ctx, page, errors } = await open(width);
    const resp = await page.request.get(origin + '/');
    ok(/default-src 'self'/.test(resp.headers()['content-security-policy'] || ''), `${width}px CSP sent`);
    eq(errors.length, 0, `${width}px console errors ${errors.join(' | ')}`);
    await ctx.close();
  }
});

test('외부 요청 없이 같은 주소의 파일만 불러요', async () => {
  fx.version = JSON.stringify(VERSION);
  const { ctx, page, requests } = await open(1280);
  await page.mouse.move(600, 300); await page.mouse.wheel(0, 4000); await page.waitForTimeout(300);
  const foreign = requests.filter((u) => new URL(u).origin !== origin);
  eq(foreign.length, 0, `foreign requests: ${foreign.join(', ')}`);
  await ctx.close();
});

test('접근성 검사(axe)에서 심각한 문제가 없어요', async () => {
  fx.version = JSON.stringify(VERSION);
  for (const width of [390, 1280]) {
    // axe is injected as a script, which our own CSP would block: this context alone bypasses CSP.
    const { ctx, page } = await open(width, { bypassCSP: true, reducedMotion: 'reduce' });
    const r = await axeCheck(page, { root: join(root, 'e2e') });
    eq(r.serious.length, 0, `${width}px axe serious: ${r.serious.map((v) => `${v.id} ${v.targets.join(',')}`).join(' | ')}`);
    if (r.minor.length) console.log(`  note ${width}px axe minor: ${r.minor.map((v) => v.id).join(', ')}`);
    await ctx.close();
  }
});

test('움직임 줄이기를 켜면 애니메이션이 멈춰요', async () => {
  fx.version = JSON.stringify(VERSION);
  // What the page does in each mode, read before the entrance finishes and while the pointer moves near 까망이.
  const probe = async (reducedMotion) => {
    const ctx = await browser.newContext({ viewport: { width: 390, height: 844 }, reducedMotion });
    const page = await ctx.newPage();
    await page.goto(origin + '/', { waitUntil: 'domcontentloaded' });
    await page.waitForSelector('#eyes rect');
    const r = await page.evaluate(() => ({
      anims: document.getAnimations().length,
      rise: [...document.querySelectorAll('.rise')].map((e) => getComputedStyle(e).animationName),
      eye: document.querySelector('#eyes g').getAttribute('transform'),
    }));
    const box = await page.locator('#eyes').boundingBox();
    await page.mouse.move(box.x - 150, box.y - 150); await page.mouse.move(box.x + box.width + 150, box.y + box.height + 150, { steps: 8 });
    await page.waitForTimeout(500);
    r.eyeAfter = await page.evaluate(() => document.querySelector('#eyes g').getAttribute('transform'));
    await ctx.close();
    return r;
  };
  const off = await probe('no-preference');
  ok(off.rise.every((n) => n === 'in') && off.anims > 0, `control: entrance runs without the setting (${off.rise.join(',')}, ${off.anims} animations)`);
  ok(off.eyeAfter !== off.eye, 'control: the eyes follow the pointer without the setting');
  const on = await probe('reduce');
  ok(on.rise.every((n) => n === 'none'), `reduce: no entrance animation (${on.rise.join(',')})`);
  eq(on.anims, 0, 'reduce: no CSS animations or transitions at all');
  eq(on.eyeAfter, on.eye, 'reduce: the eyes stay still');
});

test('vercel.json이 APK 내려받기와 보안 헤더를 정해요', async () => {
  ok(Array.isArray(vercel.headers), 'vercel.json has headers');
  fx.version = JSON.stringify(VERSION); fx.apk = Buffer.from('x');
  const get = async (p) => { const r = await fetch(origin + p); await r.arrayBuffer(); return r.headers; };
  const apk = await get('/DeepOff.apk');
  eq(apk.get('content-type'), 'application/vnd.android.package-archive', 'apk content-type');
  eq(apk.get('content-disposition'), 'attachment; filename=DeepOff.apk', 'apk content-disposition');
  const ver = await get('/version.json');
  ok(/no-cache/.test(ver.get('cache-control') || ''), `version.json cache-control: ${ver.get('cache-control')}`);
  for (const p of ['/', '/index.html', '/app.css', '/DeepOff.apk', '/version.json']) {
    const h = await get(p);
    eq(h.get('x-content-type-options'), 'nosniff', `${p} nosniff`);
    ok(h.get('referrer-policy'), `${p} referrer-policy`);
    const csp = h.get('content-security-policy') || '';
    ok(/default-src 'self'/.test(csp), `${p} CSP default-src self`);
    ok(!/https?:|unsafe-inline|unsafe-eval|\*/.test(csp), `${p} CSP allows only self: ${csp}`);
  }
});

test('DeepOff.apk와 version.json은 git에 올리지 않아요', async () => {
  for (const f of ['site/DeepOff.apk', 'site/version.json']) {
    let ignored = true;
    try { execFileSync('git', ['check-ignore', '-q', '--no-index', f], { cwd: repo }); } catch { ignored = false; }
    ok(ignored, `${f} is git-ignored`);
  }
});

test('앱 버전은 6.4.5-pro(64005)예요', async () => {
  const g = readFileSync(join(repo, 'app/build.gradle.kts'), 'utf8');
  ok(/versionCode\s*=\s*64005\b/.test(g), 'versionCode = 64005');
  ok(/versionName\s*=\s*"6\.4\.5-pro"/.test(g), 'versionName = "6.4.5-pro"');
  const readme = readFileSync(join(root, 'README.md'), 'utf8');
  ok(readme.includes('"versionCode": 64005') && readme.includes('"versionName": "6.4.5-pro"'), 'README version.json example matches');
});

let failed = 0;
for (const t of tests) {
  try { await t.fn(); console.log(`PASS ${t.name}`); }
  catch (e) { failed++; console.log(`FAIL ${t.name}\n     ${e.message}`); }
}
await browser.close();
server.close();
console.log(failed ? `${failed} of ${tests.length} failed` : `all ${tests.length} passed`);
process.exit(failed ? 1 : 0);
