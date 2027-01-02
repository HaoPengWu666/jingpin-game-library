# 04 · 发版 SOP 与故障排查

## 1. 每次发版必做（按顺序）

```bash
# 0) 前端产出单文件（确认无 type="module"，含 __game / <html> 与版本号字面量）
pnpm build

# 1) 安卓 Manifest 的 versionCode 手动 +1（versionName 与前端版本对齐）
#    同签名 keystore 不变，老用户才能覆盖安装

# 2) 生成带 sha256 的线上清单（必须！漏了这步壳会拒收新包）
VER=1.2.0 BASE_URL=https://<user>.github.io/<repo>/games/app.html \
  LOCAL_HTML=dist/index.html OUT=<repo>/game-version.json \
  node tools/write_manifest.mjs

# 3) 同步单文件与清单到公开仓库并推送
cp dist/index.html <repo>/games/app.html
cd <repo> && git add game-version.json games/app.html && git commit -m "release 1.2.0" && git push

# 4) 等 GitHub Pages 生效（约 1 分钟），再清 jsDelivr 缓存
for p in game-version.json games/app.html; do
  curl -s "https://purge.jsdelivr.net/gh/<user>/<repo>@main/$p"
done

# 5) 全源自检，必须 ALL PASS
OWNER=<user> REPO=<repo> REL_GAME=games/app.html VER=1.2.0 \
  node tools/verify_hotupdate.mjs

# 6) 打两枚 APK（versionCode 相同、签名相同）
OFFLINE_BUILD=0 bash build.sh /path/app-online.apk
OFFLINE_BUILD=1 bash build.sh /path/app-offline.apk
```

## 2. 版本号与缓存规则

- `v` 用四段整数比较（`1.3.10 > 1.3.9`），**每次发内容必须涨 `v`**，否则壳判定「已是最新」不会下载。
- 文件名固定时，CDN 会缓存旧内容；**`sha256` + purge + `?t=时间戳`** 三件套缺一不可。
- `assets/web/version.txt` 是 APK 内置版本基线，由打包脚本写入；线上版本低于或等于它时不下载。
- 历史缓存保留最新 2 份，便于回退与节省空间；失败时**始终回退内置版启动**，绝不白屏。

## 3. 故障排查表

| 现象 | 排查顺序 |
|---|---|
| 玩家「检查更新」一直转圈、开代理才能更 | 国内直连 GitHub 超时；确认壳的 `MANIFEST_URLS` 国内源排在最前，且装的是新版壳 |
| 提示「已是最新版本」但明明发了新版 | ① 清单 `v` 没涨；② 命中 `@main` 陈旧清单（检查 `purge` 是否执行、是否等够 1 分钟）；③ 玩家装的是零权限离线包 |
| 提示「镜像下载全部失败或校验不通过」 | ① `game-version.json` 的 `sha256` 是否对应最新 `dist`；② 部分 CDN 边缘节点仍缓存旧包（正常的会换源，全失败才需再 purge）；③ 用 `window.Android.updateDiag()` 取具体原因 |
| 更新完存档没了 | 存档在网页 `localStorage`，与更新包无关；检查是否切换了包名/签名导致被当成新 App |
| 更新后白屏 | 壳已有体积+入口+版本号+sha256 四重校验，正常不会启用坏包；若出现，检查 `dist` 是否含 `type="module"`（file:// 下 CORS 失败） |
| 老用户死活不更新 | 旧壳代码里若只有国外源或「第一个成功即用」，**改不了**；让用户覆盖安装一次新版壳（同签名、存档保留），之后即长期自动更新 |

## 4. 玩家侧诊断桥

网页设置页可直接读 `window.Android.updateDiag()`，返回示例：

```
playing=1.2.0; pending=null; 清单源 #1 最高版本 v1.3.0（本地 v1.2.0）；下载并校验通过
```

或失败时：

```
playing=1.2.0; pending=null; 全部 9 个清单源均超时/失败
```

让玩家把这一行发给你，比「更不了」三个字好定位得多。
