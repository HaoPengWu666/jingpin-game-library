# Android WebView 单文件热更新 Kit

> 把「一份单文件 HTML 网页 + 一个 Android WebView 壳」做成**国内可直连、发版自动更新、防镜像篡改**的方案。
> 这是从《墨剑问仙》多版实战中沉淀出来的可复用实现，做任何 Android WebView / H5 小游戏、工具 App 都能直接套用。

## 适用场景

- 前端能打成**单个自包含 HTML 文件**（内联 JS/CSS，无 `type="module"`，`file://` 可直接打开）
- 希望**不重装 APK** 就更新内容，且没有自建服务器/备案域名预算
- 玩家主要在国内，直连 GitHub / GitHub Pages 经常超时
- 需要同时出「联网热更包」与「零权限离线提审包」两个渠道

## 一句话原理

```
你的公开 GitHub 仓库（免费中转站，存 game-version.json + 单文件网页）
        │
        ├── gh-proxy.com / ghproxy.net  ── 实时 raw 加速（清单首选，无分支缓存）
        ├── fastly / testingcf / gcore / jsd.onmicrosoft.cn ── 国内 CDN（下载最快）
        └── GitHub Pages / cdn.jsdelivr.net / raw.githubusercontent.com ── 官方兜底
        │
        ▼
Android 壳：9 清单源取「最高版本且带 sha256」→ 8 下载源按国内速度依次尝试
        → SHA-256 校验（拒收旧包/篡改包）→ .part 原子改名 → filesDir/hotweb/<版本>.html
```

**关键设计**：清单不信任「第一个返回成功的源」，而是遍历全部源取**最高版本号**；任何陈旧 CDN 缓存都无法让更新静默停摆。下载包再用清单里的 `sha256` 严格校验，第三方公益代理即使被劫持或返回旧缓存，也会被当场拒收并换源。

## 目录

| 路径 | 内容 |
|---|---|
| [docs/01-architecture.md](docs/01-architecture.md) | 完整架构、清单协议、壳生命周期、双渠道开关 |
| [docs/02-sources-and-credits.md](docs/02-sources-and-credits.md) | 借鉴了哪些官方文档 / 开源项目 / 公共服务（含许可证与链接） |
| [docs/03-domestic-mirrors.md](docs/03-domestic-mirrors.md) | 国内免费镜像实测数据与选型结论（为什么不用 Gitee Pages / EdgeOne 默认域名） |
| [docs/04-release-sop.md](docs/04-release-sop.md) | 发版命令清单、自检、常见故障排查 |
| [docs/05-incident-postmortem.md](docs/05-incident-postmortem.md) | 真实事故复盘：jsDelivr `@main` 缓存卡 v3.7.0 导致静默停更 |
| [examples/mojian-wenxian.md](examples/mojian-wenxian.md) | 《墨剑问仙》实战落地记录（版本、实测耗时、双渠道口径） |
| `template/` | 可直接复制改常量的通用安卓壳 + 两份 Manifest + `res/` 图标资源 + `build.sh` + 清单示例 |
| `scripts/init-kit.sh` | 一键实例化模板（替换仓库名 / 包名 / 应用名 / HTML 路径） |
| `scripts/push-new-repo.sh` | 建好空仓库后一条命令把本 Kit 全部推上去 |
| `tools/write_manifest.mjs` | 从单文件 HTML 自动生成带 `sha256` 的 `game-version.json` |
| `tools/verify_hotupdate.mjs` | 参数化全源一致性自检（发版前必跑） |
| `LICENSE` | MIT（仅覆盖本仓库自身代码与文档） |

## 一键建仓（点链接 Create）

GitHub 的「新建仓库」链接只能预填仓库名与描述，**不支持预置文件**（平台限制），所以建仓后把内容灌进去有两种零脑力方式：

**第 1 步：点这个链接 → 点 Create repository**

https://github.com/new?name=android-hotupdate-kit&description=Android+WebView+%E5%8D%95%E6%96%87%E4%BB%B6%E7%83%AD%E6%9B%B4%E6%96%B0+Kit%EF%BC%9A%E5%9B%BD%E5%86%85%E5%85%8D%E8%B4%B9%E9%95%9C%E5%83%8F%E7%9B%B4%E8%BF%9E%E3%80%81%E5%A4%9A%E6%BA%90%E5%8F%96%E6%9C%80%E9%AB%98%E7%89%88%E6%9C%AC%E3%80%81sha256+%E6%A0%A1%E9%AA%8C%E3%80%81%E8%81%94%E7%BD%91%E7%83%AD%E6%9B%B4%2F%E9%9B%B6%E6%9D%83%E9%99%90%E7%A6%BB%E7%BA%BF%E5%8F%8C%E6%B8%A0%E9%81%93%E6%89%93%E5%8C%85&visibility=public&auto_init=false

**第 2 步（二选一）：**

- **方式 A · 让我直接推（最省事）**：建仓后把新仓库加入 GitHub 令牌授权（或给一个含 `Contents: read/write` 的新令牌），我执行 `GITHUB_TOKEN=... bash scripts/push-new-repo.sh`，全部文件一步到位。
- **方式 B · 不授权，自己拖**：下载本 Kit 的打包 ZIP（https://github.com/HaoPengWu666/jingpin-game-library/archive/refs/heads/hotupdate-kit.zip ），解压后进入顶层目录 `jingpin-game-library-hotupdate-kit/`，把里面的 `README.md`、`docs/`、`template/`、`scripts/`、`tools/`、`examples/`、`LICENSE` 拖进空仓库的 `Add file → Upload files` 并提交。

> 建仓完成后，本 Kit 的完整内容同时可在公开仓库 `HaoPengWu666/jingpin-game-library` 的 `docs/hotupdate/` 目录直接查看与复制。

## 5 分钟接入

1. **建公开仓库**：例如 `HaoPengWu666/my-app-update`，打开 GitHub Pages（Settings → Pages → Deploy from a branch → `main` / root 或 `/docs`）。
2. **上传游戏单文件**：放到 `games/app.html`，同时确保工作区有 `dist/index.html`。
3. **实例化通用壳**：
   ```bash
   bash scripts/init-kit.sh /path/my-app <user> <repo> games/my-app.html com.demo.myapp "我的小游戏"
   ```
   脚本会把 `template/` 复制到 `/path/my-app` 并自动替换 `YOUR_GITHUB_USER`、`YOUR_PUBLIC_REPO`、`YOUR_GAME.html`、包名与应用名；随后只需把 `build.sh` 的 `KS` 指向你的**固定**签名 keystore（永久保管，丢失即无法覆盖安装），以及按需要调整 `AndroidManifest*.xml` 的 `versionCode`。
   （也可以手工复制 `template/`，重点改 `MainActivity.java` 顶部的 `REL_GAME`、`MANIFEST_URLS`、`GAME_URL_TEMPLATES` 和两份 Manifest 的 `package`。）
4. **生成清单并推上去**：
   ```bash
   VER=1.0.0 BASE_URL=https://<user>.github.io/<repo>/games/app.html \
     node tools/write_manifest.mjs          # 产出 game-version.json（含 sha256）
   cp dist/index.html <repo>/games/app.html
   cp game-version.json <repo>/game-version.json
   git commit -am "release 1.0.0" && git push
   ```
5. **刷新 CDN 并自检**（推送后等 GitHub Pages 约 1 分钟生效）：
   ```bash
   for p in game-version.json games/app.html; do
     curl -s "https://purge.jsdelivr.net/gh/<user>/<repo>@main/$p"
   done
   OWNER=<user> REPO=<repo> REL_GAME=games/app.html VER=1.0.0 \
     node tools/verify_hotupdate.mjs        # 必须 ALL PASS
   ```
6. **打两枚 APK**：
   ```bash
   OFFLINE_BUILD=0 bash build.sh /path/app-online.apk    # 联网热更版
   OFFLINE_BUILD=1 bash build.sh /path/app-offline.apk   # 零权限离线提审版
   ```

## 重要边界

- **应用商店离线包不走热更**：离线包无 INTERNET 权限，以后每次发版要重新提审 APK；自动热更只适用于自发的联网包。
- **GitHub Pages 不适合商业在线业务**（官方限制：1 GB 站点、100 GB/月软带宽、禁止用作电商/SaaS 托管）；轻量热更分发没问题，流量大了应迁移到自建 CDN 或对象存储 + 备案域名。
- **公共代理是第三方服务**：随时可能失效或缓存滞后，所以必须多源 + 校验和；不要通过代理传输私有仓库 Token 或敏感数据，大流量生产建议按 `docs/02-sources-and-credits.md` 自行部署 `hunshcn/gh-proxy`。
