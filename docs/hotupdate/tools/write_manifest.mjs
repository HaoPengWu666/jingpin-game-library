// 发版自动生成线上热更清单 game-version.json（含 sha256，供安卓壳严格校验）
// 用法：
//   VER=1.2.0 BASE_URL=https://<user>.github.io/<repo>/games/app.html \
//     LOCAL_HTML=dist/index.html OUT=game-version.json node tools/write_manifest.mjs
import fs from 'node:fs';
import crypto from 'node:crypto';

const ver = process.env.VER || process.env.APP_VER || (() => {
  try { return JSON.parse(fs.readFileSync('package.json', 'utf8')).version; } catch { return ''; }
})();
if (!ver || !/^\d+(\.\d+)*$/.test(ver)) {
  throw new Error('请通过环境变量 VER=1.2.0 指定合法版本号');
}
const localHtml = process.env.LOCAL_HTML || 'dist/index.html';
const buf = fs.readFileSync(localHtml);
const html = buf.toString('utf8');
if (!html.includes('__game') || !html.includes('<html')) {
  console.warn('⚠ 未检测到 __game / <html> 入口标记，请确认这是要分发的单文件网页');
}
if (/type="module"/.test(html)) {
  throw new Error('dist 含 type="module"，file:// 下会被 CORS 拦截，请先打成内联 IIFE 单文件');
}
const hash = crypto.createHash('sha256').update(buf).digest('hex');
const url = process.env.BASE_URL || 'https://YOUR_GITHUB_USER.github.io/YOUR_PUBLIC_REPO/games/YOUR_GAME.html';
const out = process.env.OUT || 'game-version.json';
const manifest = { v: ver, url, sha256: hash };
fs.writeFileSync(out, JSON.stringify(manifest) + '\n');
console.log(`wrote ${out}: v=${ver} size=${buf.length} sha256=${hash}`);
