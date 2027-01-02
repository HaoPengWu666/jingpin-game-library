# 实战记录：《墨剑问仙》

本 Kit 的诞生项目，可用于对照参数与口径。

## 基本信息

| 项 | 值 |
|---|---|
| 公开中转仓库 | `HaoPengWu666/jingpin-game-library`（公开站点 + 游戏单文件 + 清单 + SOP） |
| 私有源码仓库 | `HaoPengWu666/mojian-wenxian` |
| 线上域名 | `https://haopengwu666.github.io/jingpin-game-library/` |
| 单文件 | `games/mojian-wenxian.html`（约 7.9 MB，纯内联 IIFE，`file://` 可运行） |
| 清单 | `game-version.json`（`v` / `url` / `sha256`） |
| 包名与签名 | `com.lurenwu.mojianwenxian`，固定 keystore `android-shell/mojian-release.keystore`（SHA-256 `52aef44a…`） |
| 当前版本 | v3.13.0 / versionCode 41（双渠道联机开关版） |

## 双渠道打包与口径

| 渠道 | 产物 | 权限 | 热更 | 联机 |
|---|---|---|---|---|
| 私发手机版 | `/workspace/墨剑问仙-安卓版-v3.13.0.apk` | `INTERNET` | ✅ 国内直连自动热更 | ✅ `build.sh` 注入 `window.__MOJIAN_COOP__=1`，菜单显示「联机共修」，4 人 WebRTC 点对点（PeerJS 信令，房间号 6 位） |
| TapTap 开放试玩版 | `/workspace/墨剑问仙-TapTap试玩-v3.13.0.apk` | 零权限 | ❌ 不走热更 | ❌ 不注入标记，菜单显示「联机共修 · 敬请期待」，点击提示「安装手机版 APK 可实现 4 人联机对战」 |

两份 APK **共用同一份 `dist/index.html`**，仅靠 `assets/web/taptap.txt`（离线开关）与 `<head>` 注入标记（联机开关）区分，不需维护两套游戏代码。TapTap 版每次更新都要重新打包提审，玩家在商店点更新；私发版靠本 Kit 自动热更。

## 实测数据（2027-01-02）

- 清单源 9 个、`gh-proxy.com` / `ghproxy.net` 实时 raw 1.4~2.6s；游戏包 8 个，`fastly.jsdelivr.net` 0.6s、`jsd.onmicrosoft.cn` 1.1s，均与本地 dist 字节一致。
- 发版后个别 jsDelivr 边缘节点（`testingcf` / `gcore`）滞留旧包、公益代理偶发超时；壳凭借「取最高版本 + sha256 拒收旧包 + 自动换源」仍可正常更新，`verify-hotupdate.mjs` 汇总判定核心源 ≥3 一致即 ALL PASS。
- 用户实际反馈：开代理不到 1 分钟更新成功，国内直连此前不更新 → 接入国内源后无需代理即可热更。

## 项目内的对应文件（迁移到新项目时的参照）

| 本 Kit | 《墨剑问仙》源码 |
|---|---|
| `template/src/.../MainActivity.java` | `android-shell/src/com/lurenwu/mojianwenxian/MainActivity.java` |
| `template/AndroidManifest*.xml` / `build.sh` | `android-shell/AndroidManifest*.xml` / `build.sh` |
| `tools/write_manifest.mjs` | `tools/write_manifest.mjs` |
| `tools/verify_hotupdate.mjs` | `tools/verify-hotupdate.mjs` |
| `docs/04-release-sop.md` | `RELEASE/DAILY_UPDATE_SOP.md`（第 15、16 节为热更故障复盘与国内加速） |
