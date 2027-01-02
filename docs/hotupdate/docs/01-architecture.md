# 01 · 架构与实现细节

## 1. 总体结构

```
┌──────────────────────┐    1. 拉 9 个清单源（带 ?t= 时间戳、Cache-Control: no-cache）
│  Android WebView 壳   │ ─────────────────────────────────────────────────┐
│  (MainActivity.java) │                                                  ▼
│                      │ ◄── 2. 取「最高版本，同版本优先带 sha256」的清单   ┌─────────────┐
│  内置 assets/web/    │        例：{"v":"1.2.0","url":"...","sha256":"..."}│ GitHub 仓库 │
│   index.html         │                                                  │ + Pages     │
│   version.txt        │    3. 若 remote > playingVersion                  │ + 国内镜像  │
│   [offline.txt]      │ ─────────────────────────────────────────────────►│             │
└──────────────────────┘       按国内速度依次下载到 filesDir/hotweb/       └─────────────┘
         │                     4. 校验：体积 + __game/<html> + 版本号 + sha256
         │                     5. .part 原子改名 → 回主菜单/下次启动切换
         ▼
   WebView 加载：filesDir/hotweb/<version>.html（若存在）否则 file:///android_asset/web/index.html
```

## 2. 清单协议 `game-version.json`

```json
{
  "v": "1.2.0",
  "url": "https://<user>.github.io/<repo>/games/app.html",
  "sha256": "384029de75afdadb50063f0e28a77d04c2469f5e28426395178ee68d9ca37b12"
}
```

| 字段 | 作用 |
|---|---|
| `v` | 版本号，壳用四段整数比较（`1.3.10 > 1.3.9`），本地内置版本来自 `assets/web/version.txt` |
| `url` | 线上游戏包主地址；实际下载会展开为 8 个镜像候选，不依赖单一 URL |
| `sha256` | 游戏单文件的 SHA-256（**64 位小写 hex**），壳下载后严格比对；老清单缺此字段时退化为「体积 + 入口标记 + 版本号」校验 |

每次 `dist/index.html` 变化，**必须重新生成 `sha256`**，否则新版会被壳当成篡改包拒收。工具：`tools/write_manifest.mjs`。

## 3. 多源策略（本方案最核心的两处修复）

### 3.1 清单取最高版本，而不是「第一个成功」

早期事故（见 `05-incident-postmortem.md`）：`cdn.jsdelivr.net/gh/...@main/game-version.json` 缓存卡在 v3.7.0；壳只要第一个源成功就停止，在主源偶发超时落到 jsDelivr 时误判「已是最新」，彻底静默停更。

现在的 `fetchBestManifest()`：

```java
for (int i = 0; i < MANIFEST_URLS.length; i++) {
    String body = httpGet(addStamp(MANIFEST_URLS[i], stamp), 4096);
    // 解析 "v" / "url" / 可选 "sha256"
    if (best == null || compareVersions(cur.version, best.version) > 0
        || (同版本 && best.sha256 == null && sha != null)) best = cur;
}
```

- 任何陈旧镜像都不可能把版本「拉低」；
- 同版本时优先采用带 `sha256` 的清单，提升校验强度；
- 所有源都失败时保留内置版启动，并通过 `lastDiag` 记录原因，绝不白屏。

### 3.2 下载按国内速度排序 + sha256 拒收旧包

`candidateGameUrls()` 先放命中清单的同 host 镜像，再按「国内 CDN → 实时 raw 代理 → GitHub Pages / raw」顺序铺开全部 8 个源。`looksLikeGame()` 逐项校验：

1. `512KB ≤ size ≤ 12MB`
2. 含 `__game` 与 `<html`（排除 404 / 广告页 / JSON 错误页）
3. 含清单声明的版本号字面量（排除旧缓存页）
4. 若清单带 64 位 `sha256`：`MessageDigest.getInstance("SHA-256")` 严格比对（排除代理注入/篡改/截断）

下载先写 `<version>.html.part`，校验通过才 `renameTo` 正式文件，半截包绝不启用。

## 4. 持久化与切换时机

- 缓存目录：`getFilesDir()/hotweb/`（应用**私有持久目录**，无需存储权限，系统清缓存不会删；旧版 `cacheDir` 会自动迁移）。只保留最新 2 份，避免占空间。
- 检查时机：
  - `onCreate` 冷启动
  - `onResume` 回到前台（15 秒节流，防止反复切前后台刷请求）
  - 网页回主菜单调 `window.Android.notifyAtMenu()` → 已下载好的新版本**立即生效**
  - 设置页手动调 `window.Android.checkUpdateNow()` → 立即检查并提示结果
- 不在对局/表单中途强制刷新页面：下载完成后设为 `pendingVersion`，等回到菜单或下次启动再切，**不打断用户操作、不丢存档**（存档在网页 `localStorage`）。
- JS 诊断桥：`window.Android.updateDiag()` 返回 `playing / pending / lastDiag`，方便玩家反馈「为什么没更新」。

## 5. 双渠道：一份网页，两枚 APK

| 渠道 | Manifest | `assets/web/` 标记 | 行为 |
|---|---|---|---|
| 联网热更版 | `AndroidManifest.xml`（有 `INTERNET`） | 无 `offline.txt` | 完整热更链路 |
| 零权限离线提审版 | `AndroidManifest.offline.xml`（零权限） | 有 `offline.txt` | 壳检测到标记即 `offlineBuild=true`，**不发任何网络请求** |

网页侧若需区分渠道（例如应用商店版隐藏联网功能、提示「安装正式版可联机」），在 `build.sh` 打包时往 `assets/web/index.html` 的 `<head>` 注入渠道标记即可，例如：

```bash
python3 -c '
p="assets/web/index.html"; s=open(p,encoding="utf-8").read()
s=s.replace("<head>", "<head>\n<script>window.__APP_ONLINE__=1;</script>",1)
open(p,"w",encoding="utf-8").write(s)'
```

模板壳本身不依赖该标记；它只负责热更与离线开关，业务渠道开关由网页自行读取。

## 6. 打包链路

`template/build.sh` 使用 Android SDK Build Tools 直接打包，不依赖 Gradle：

`aapt2 compile → aapt2 link（带 assets）→ javac → d8 → zipalign → apksigner`

两个硬约束：
1. `zipalign` 必须在 `apksigner` **之前**，签名后再改 APK 会破坏签名；
2. keystore 必须**永久固定**（仓库内备份 + 离线保管），否则无法覆盖安装老用户；本模板固定 `key0 / android`，正式项目请换成自己的口令并妥善保管。
