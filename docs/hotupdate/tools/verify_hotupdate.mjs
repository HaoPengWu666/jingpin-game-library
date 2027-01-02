// 多源热更链路自检（与 template/src/.../MainActivity.java 同策略）
// 用法：
//   OWNER=<github用户> REPO=<公开仓库> REL_GAME=games/app.html VER=1.2.0 \
//     LOCAL_HTML=dist/index.html node tools/verify_hotupdate.mjs
//   CHECK_ONLINE=0 node tools/verify_hotupdate.mjs   # 只查本地构建物
import fs from 'node:fs';
import crypto from 'node:crypto';

const OWNER = process.env.OWNER || 'YOUR_GITHUB_USER';
const REPO = process.env.REPO || 'YOUR_PUBLIC_REPO';
const REL_GAME = process.env.REL_GAME || 'games/YOUR_GAME.html';
const REL_MANIFEST = 'game-version.json';
const LOCAL_HTML = process.env.LOCAL_HTML || 'dist/index.html';
const CHECK_ONLINE = process.env.CHECK_ONLINE !== '0';
const REPO_SLUG = `${OWNER}/${REPO}`;
const MIN_BYTES = 512 * 1024, MAX_BYTES = 12 * 1024 * 1024;
// 与模板壳 MANIFEST_URLS / GAME_URL_TEMPLATES 一一对应（国内直连优先）
const MANIFESTS = [
  `https://gh-proxy.com/https://raw.githubusercontent.com/${REPO_SLUG}/main/${REL_MANIFEST}`,
  `https://ghproxy.net/https://raw.githubusercontent.com/${REPO_SLUG}/main/${REL_MANIFEST}`,
  `https://fastly.jsdelivr.net/gh/${REPO_SLUG}@main/${REL_MANIFEST}`,
  `https://testingcf.jsdelivr.net/gh/${REPO_SLUG}@main/${REL_MANIFEST}`,
  `https://gcore.jsdelivr.net/gh/${REPO_SLUG}@main/${REL_MANIFEST}`,
  `https://jsd.onmicrosoft.cn/gh/${REPO_SLUG}@main/${REL_MANIFEST}`,
  `https://${OWNER.toLowerCase()}.github.io/${REPO}/${REL_MANIFEST}`,
  `https://cdn.jsdelivr.net/gh/${REPO_SLUG}@main/${REL_MANIFEST}`,
  `https://raw.githubusercontent.com/${REPO_SLUG}/main/${REL_MANIFEST}`,
];
const GAME_URLS = [
  `https://fastly.jsdelivr.net/gh/${REPO_SLUG}@main/${REL_GAME}`,
  `https://jsd.onmicrosoft.cn/gh/${REPO_SLUG}@main/${REL_GAME}`,
  `https://testingcf.jsdelivr.net/gh/${REPO_SLUG}@main/${REL_GAME}`,
  `https://gcore.jsdelivr.net/gh/${REPO_SLUG}@main/${REL_GAME}`,
  `https://gh-proxy.com/https://raw.githubusercontent.com/${REPO_SLUG}/main/${REL_GAME}`,
  `https://${OWNER.toLowerCase()}.github.io/${REPO}/${REL_GAME}`,
  `https://cdn.jsdelivr.net/gh/${REPO_SLUG}@main/${REL_GAME}`,
  `https://raw.githubusercontent.com/${REPO_SLUG}/main/${REL_GAME}`,
];
const fails = [];
const check = (ok, name, detail) => {
  console.log(`  ${ok ? '✓' : '✗'} ${name}${detail === undefined ? '' : ' — ' + (typeof detail === 'string' ? detail : JSON.stringify(detail))}`);
  if (!ok) fails.push(name);
};
const stamp = (u) => u + (u.includes('?') ? '&' : '?') + 't=' + Date.now();

console.log('【A. 本地构建物】');
const ver = process.env.VER || '';
const localBuf = fs.existsSync(LOCAL_HTML) ? fs.readFileSync(LOCAL_HTML) : null;
const localHash = localBuf ? crypto.createHash('sha256').update(localBuf).digest('hex') : null;
check(!!ver, '版本号 VER 已提供', ver);
check(!!localBuf && localBuf.length >= MIN_BYTES && localBuf.length <= MAX_BYTES,
  `单文件网页在壳可接受区间（${MIN_BYTES}~${MAX_BYTES}）`, localBuf?.length);
check(!!localBuf && localBuf.toString('utf8').includes('__game') && localBuf.toString('utf8').includes('<html'),
  '含 __game / <html> 壳校验标记');
check(!!localBuf && localBuf.toString('utf8').includes(ver), '含版本号字面量（壳按此拒收旧缓存页）', ver);
check(!!localBuf && !/type="module"/.test(localBuf.toString('utf8')), '无 type="module"（file:// 可加载）');

if (CHECK_ONLINE) {
  console.log('\n【B. 线上清单与游戏包自洽】');
  let manifest = null, manifestUrl = null;
  const t = Date.now();
  for (const u of MANIFESTS) {
    try {
      const r = await fetch(u + (u.includes('?') ? '&' : '?') + 't=' + t, { signal: AbortSignal.timeout(8000) });
      if (!r.ok) continue;
      const j = JSON.parse(await r.text());
      if (!j || typeof j.v !== 'string' || typeof j.url !== 'string') continue;
      if (!manifest || j.v > manifest.v || (j.v === manifest.v && !manifest.sha256 && j.sha256)) {
        manifest = j; manifestUrl = u;
      }
    } catch { /* 换下一个源 */ }
  }
  check(!!manifest, '线上清单可拉取（多源取最高版本且优先带 sha256）', manifestUrl);
  if (manifest) {
    check(manifest.v === ver, `线上版本与本地一致（${ver}）`, manifest.v);
    check(manifest.sha256 === localHash, '线上清单 sha256 与本地单文件一致', { online: manifest.sha256, local: localHash });
  }

  console.log(`\n【C. 全部 ${MANIFESTS.length} 清单源 + ${GAME_URLS.length} 游戏包源一致性】`);
  let goodM = 0, shaM = 0, goodG = 0, goodCn = 0, goodOfficial = 0;
  for (let i = 0; i < MANIFESTS.length; i++) {
    const u = MANIFESTS[i];
    let mj = null, err = '';
    try {
      const r = await fetch(stamp(u), { signal: AbortSignal.timeout(10000) });
      if (r.ok) mj = JSON.parse(await r.text()); else err = 'HTTP ' + r.status;
    } catch (e) { err = String(e.message); }
    const ok = !!mj && mj.v === ver;
    if (ok) goodM++;
    if (ok && mj.sha256 === localHash) shaM++;
    console.log(`  ${ok ? '✓' : '⚠'} 清单 #${i + 1} ${new URL(u).host}${ok ? '' : ' — ' + err}`);
  }
  for (let i = 0; i < GAME_URLS.length; i++) {
    const u = GAME_URLS[i], host = new URL(u).host;
    let ok = false, detail = '';
    try {
      const r = await fetch(stamp(u), { signal: AbortSignal.timeout(35000) });
      const buf = Buffer.from(await r.arrayBuffer());
      ok = r.ok && !!localBuf && buf.equals(localBuf);
      detail = { http: r.status, size: buf.length, match: ok };
    } catch (e) { detail = String(e.message); }
    if (ok) {
      goodG++;
      if (/jsdelivr|onmicrosoft|gh-proxy|ghproxy/.test(host)) goodCn++; else goodOfficial++;
    }
    console.log(`  ${ok ? '✓' : '⚠'} 游戏包 #${i + 1} ${host}${ok ? '' : ' — ' + JSON.stringify(detail)}`);
  }
  check(goodM >= 3, '可用清单源 ≥3 个（个别公益镜像超时不影响）', goodM);
  check(shaM >= 1, '至少 1 个清单源带正确 sha256', shaM);
  check(goodG >= 3 && goodCn >= 1 && goodOfficial >= 1,
    '游戏包一致源 ≥3 个且含国内加速 + 官方源', { total: goodG, cn: goodCn, official: goodOfficial });
  console.log('  若 jsDelivr @main 缓存陈旧，执行：');
  for (const p of [REL_MANIFEST, REL_GAME]) {
    console.log(`    curl -s "https://purge.jsdelivr.net/gh/${REPO_SLUG}@main/${p}"`);
  }
}
console.log('');
if (fails.length) { console.log(`FAIL: ${fails.length} 项未通过 → ${fails.join(' | ')}`); process.exit(1); }
console.log('ALL PASS ✓');
