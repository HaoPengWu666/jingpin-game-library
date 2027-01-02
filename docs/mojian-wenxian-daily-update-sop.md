# 墨剑问仙 · 日更新与自动更新（热更）SOP

> **给下一个接手的 AI / 助手（Codex、DeepSeek、Claude 等）**：每次改完代码、发版或提交前，先读本文件，再按清单逐项打勾。
> 项目总览与历史见 [`PROJECT_STATUS.md`](../PROJECT_STATUS.md)，逐版详情见 [`ITER_LOG.md`](../ITER_LOG.md)、[`UPLOAD_INFO.md`](UPLOAD_INFO.md)。

---

## 1. 两个仓库的分工（别搞混）

| 仓库 / 目录 | 作用 | 什么时候写 |
|---|---|---|
| `HaoPengWu666/mojian-wenxian`（私有，本地工作副本 `/workspace/game-studio`） | **源码主仓库 + 长期记忆** | 每次改完代码和文档都必须 `git commit`；发版后 push |
| `HaoPengWu666/jingpin-game-library`（公开，本地克隆 `/workspace/jgl-repo`） | 精品游戏库网站 + 游戏线上托管 + 手机热更源 | 日更新时写 `games/mojian-wenxian.html`、`game-version.json`；重打 APK 时写 `download/墨剑问仙-安卓版.apk` |

**两枚令牌别拿错**：推私有源码仓库用沙箱 `/workspace/墨剑问仙私有仓库令牌.txt`（只授权 `mojian-wenxian`，Contents 读写，2027-01-29 到期）；推公开站点用 `/workspace/管理台连接用令牌.txt`（只授权 `jingpin-game-library`，2027-12-30 到期）。拿错令牌会 403/404；令牌到期后去 https://github.com/settings/personal-access-tokens 重新生成并更新对应文件。

---

## 2. 日常日更新（只发线上，不打 APK）

老板定的规矩：**平时只更新线上，手机热更壳自动拉新版； APK 攒几版或点名要时才重打。**

按顺序执行：

```bash
# ① 改代码后跑完整验证链（全绿才可继续）
cd /workspace/game-studio
pnpm typecheck && pnpm test && pnpm sim && pnpm build && pnpm build:h5 && node tools/e2e.mjs
node tools/verify-v35.mjs            # 当前最新专项；历史 v18~v29、v32~v34 一并回归
node tools/verify-hotupdate.mjs --pre  # 本地构建物 + 热更壳自检

# ② 升版本号：src/data/balance.ts 中 GAME_VERSION（手机壳靠这个比对）
#    export const GAME_VERSION = '3.5.1';

# ③ 重新构建单文件
pnpm build

# ④ 同步到公开站点本地克隆，并更新热更开关（! 最关键，漏了手机就不更新）
cp /workspace/game-studio/dist/index.html /workspace/jgl-repo/games/mojian-wenxian.html
printf '{"v": "3.5.1", "url": "https://haopengwu666.github.io/jingpin-game-library/games/mojian-wenxian.html"}\n' \
  > /workspace/jgl-repo/game-version.json

# ⑤ 提交并推送公开站点仓库
cd /workspace/jgl-repo
git add games/mojian-wenxian.html game-version.json
git -c user.name=HaoPengWu666 -c user.email=haopengwu666@users.noreply.github.com commit -m 'release: 墨剑问仙 v3.5.1（简述改动）'
TOKEN=$(grep -oE 'github_pat_[A-Za-z0-9_]+' /workspace/管理台连接用令牌.txt | head -1)
git push "https://x-access-token:${TOKEN}@github.com/HaoPengWu666/jingpin-game-library.git" main

# ⑥ 等 GitHub Pages 部署（通常 1 分钟内），核对线上一致性与热更链路
cd /workspace/game-studio
for i in 1 2 3 4 5 6; do node tools/verify-hotupdate.mjs && break; sleep 15; done
md5sum dist/index.html /workspace/jgl-repo/games/mojian-wenxian.html

# ⑦ 同步文档 + 源码提交
#    更新 PROJECT_STATUS.md「当前版本」与「版本史」、ITER_LOG.md、PROGRESS.md、
#    RELEASE/UPLOAD_INFO.md、RELEASE/DAILY_UPDATE_SOP.md
cd /workspace/game-studio
git add -A
git -c user.name=HaoPengWu666 -c user.email=haopengwu666@users.noreply.github.com commit -m 'feat: v3.5.1 简述改动'
TOKEN=$(grep -oE 'github_pat_[A-Za-z0-9_]+' /workspace/墨剑问仙私有仓库令牌.txt | head -1)
git push "https://x-access-token:${TOKEN}@github.com/HaoPengWu666/mojian-wenxian.git" main:main
```

### 🔥 自动更新绝不能漏的 5 件事

1. `GAME_VERSION` 升版本号（源码 `src/data/balance.ts`）。
2. 线上 `games/mojian-wenxian.html` = 本次 `dist/index.html`（字节一致）。
3. 线上 `game-version.json` 的 `v` **必须等于同一个版本号**——漏改 `v`，手机就完全不会更新。
4. 跑 `node tools/verify-hotupdate.mjs` 确认线上清单与游戏包 4 个镜像（Pages / jsDelivr×2 / raw）版本、MD5 全一致。
5. 源码 + 文档 commit 并 push 到私有仓库，让下一个 AI 知道这次改了什么、怎么自动更新。

---

## 3. 手机热更壳 v2 的工作方式（`android-shell/src/com/lurenwu/mojianwenxian/MainActivity.java`）

- **存哪里**：应用私有持久目录 `getFilesDir()/hotweb/game-<v>.html`；旧壳 v3.0.3 及以前的 `cacheDir` 缓存首次启动自动迁移并删除（`cacheDir` 会被系统清缓存，是「偶尔不更新/更新后回退」的根因）。
- **何时检查**：冷启动 `onCreate`、回前台 `onResume`（15s 节流）、游戏回主菜单 `Android.notifyAtMenu()`、设置页「检查更新」`Android.checkUpdateNow()`，共 4 个入口。
- **何时生效**：下载校验通过后，停在主菜单或手动检查 → 立即 `loadUrl` 切新版并 Toast「已热更新到 v…」；对局/选关/选职业中 → Toast「下次启动自动生效（存档保留）」，页面一回到主菜单由 `notifyAtMenu` 自动切换，**不用重启重装**；存档在 `file://` 同一 origin 下互通。
- **校验**：`.part` 临时下载 → 校验大小（512KB~12MB）+ `__game`/`<html>` 标记 + **含目标版本号字面量** → 原子改名；坏包/半截包绝不启用，启动也会校验已有缓存并回退内置版。
- **多源**：清单与游戏包均走 GitHub Pages + jsDelivr(cdn/fastly) + raw 备用镜像，请求带 `?t=<毫秒>` 破 CDN 缓存；同一时刻只跑一个检查任务。
- **JS 配合**：`MenuScene.create()` 调 `notifyAtMenu()`；`SettingsScene` 右上「检查更新」按钮 + 状态行；`__game.onUpdateStatus/checkUpdate/updateInfo` 在 `src/main.ts` 桥接。

---

## 4. 什么时候才重打 APK

只有升级内置版本或老板点名要时才打：

```bash
# ① android-shell/AndroidManifest.xml：versionCode +1，versionName = 当前 GAME_VERSION
# ② 打包（自签名证书复用，同签名可覆盖安装，存档保留）
cd /workspace/game-studio
bash android-shell/build.sh /workspace/墨剑问仙-安卓版-v<ver>.apk
cp /workspace/墨剑问仙-安卓版-v<ver>.apk /workspace/墨剑问仙-安卓版.apk

# ③ 如需要，同步下载包到公开站点并推送
cp /workspace/墨剑问仙-安卓版.apk /workspace/jgl-repo/download/墨剑问仙-安卓版.apk
# ④ 核对 dist、线上、APK 内置包三处 MD5 一致
```

当前 APK：**v3.13.0 / versionCode 41**（双渠道联机开关 + 国内直连热更）（`/workspace/墨剑问仙-安卓版-v3.13.0.apk`；TapTap 提审包为 `/workspace/墨剑问仙-TapTap试玩-v3.13.0.apk`）。

---

## 5. 常见坑（踩过，别再踩）

- **换房残留**：`GameScene` 会被 `scene.start('Game')` 复用，类字段不会重新初始化；`create()` 开头必须清空按房 push 的数组（如 `minimapLabels`），否则重开一局崩溃。
- **背景贴图像素机制**：静态背景里不要画成片绿色池/圆形法阵，会被玩家误当成毒沼/雷纹；局内动态地形（`TerrainEnt`）换房自动清空，带预警圈与动画。
- **背景贴图数值**：`tools/make_stage_bg.py` 生成 `assets/art/bg_f01..20.png`，改背景后要重跑脚本并 `pnpm build`（单文件内联资源）。
- **关卡难度**：`stageHpMult`/`stageDmgMult` 必须保持 1~100 层严格单调递增、`genStageMap` 按「小妖只数」递增（重怪只影响构成不挤掉怪量）；改完跑 `pnpm sim` 与 `verify-v35.mjs`。
- **背包容量**：`BAG_CAP`/`BAG_PAGE_SIZE` 在 `balance.ts`，`stowItem`/`applyCarry`/`save.ts` 必须同步；满包时装备留地不吞，主攻键变【收集】提醒分解。
- **更新管理台 APP 内置离线站点**：用 Python `zipfile` **逐条**替换 `assets/games/mojian-wenxian.html`、`assets/download/墨剑问仙-安卓版.apk` → `zipalign -f 4` → `apksigner sign`；shell `zip` 批量更新含中文文件名会静默失败。
- **验证脚本过时断言**：每次改动涉及数值/布局/文案，跑一遍 `for v in 18 19 20 21 22 23 24 25 26 27 28 29 32 33 34 35; do node tools/verify-v$v.mjs; done`，如旧断言与新设计冲突，同步更新断言而不是回退功能。

---

## 6. 近期版本速览（v3.2.0 → v3.5.0）

| 版本 | 关键改动 | 验收脚本 |
|---|---|---|
| v3.2.0 | 每 10 层一大关承继、24+1 妖王名册、特殊层雷劫/万毒、主菜单调整、**热更壳 v2 + 检查更新** | `verify-v32.mjs` |
| v3.3.0 | 前 20 层 20 套专属布局 + 20 张主题像素背景、21 层起标「拓展层」、雷劫 2 秒预警、万毒小块毒沼 | `verify-v33.mjs` |
| v3.4.0 | 顶部「第N层 · 地域 · 地名」、背景去伪毒池/假雷域、毒沼敌我同伤、雷泽雷纹间歇放电敌我同伤（雷修也受伤） | `verify-v34.mjs` |
| v3.5.0 | 行囊 10→40 件 8 页 + 一键拆解、满包【收集】反复提醒、逐层严格递增难度与小兵数量 | `verify-v35.mjs` |
| v3.6.0 | 双人联机共修（6 位房间号 + WebRTC 点对点 + 房主权威快照同步） | `verify-v36.mjs` |
| v3.7.0 | 最多 4 人联机大修（选关 / 全员同步进房打 Boss / 结算断线可退出 / 原生剪贴板桥）+ 蛊师万蛊蚀天 | `verify-v37.mjs` |
| v3.8.0 | TapTap 开放试玩版：联机暂关、20 层专属地图、技能优化、零权限离线 APK | `verify-taptap.mjs` |
| v3.9.0 | 现有灵石 HUD（右上角图标+余额 / 底部现有灵石）、傀儡师·刺客看视频解锁（`unlockByAd`）+ 广告原生桥接位 | `verify-v39.mjs` |
| v3.10.0 | 蛊师技能重做（2 大蛊虫爆开留毒域+小蛊虫 / 大招大毒域+5 只放射蛊虫）、职业重排（蛊修看视频解锁压轴、刺客前置 300）、难度上调（每大关 10 层升序 + 守关 Boss 更硬）、看视频复活每局 2 次 | `verify-v310.mjs` |
| v3.11.0 | 灵力经济收紧（回蓝 2.2/s、击杀 3、灵露小怪 0.8%/精英 12%、瓶回 40%）、新增回灵成长（天赋「吐纳」+ 装备词缀「回灵」） | `verify-v311.mjs` |
| v3.12.0 | 蛊师一技能基础只留 1 片毒域（1 只大蛊虫），额外毒域改由蛊修天赋「叠蛊」逐星叠加（1★ 2 片 → 3★ 4 片）；天赋树 35 节点、职业页单行居中 | `verify-v312.mjs` |
| v3.13.0 | 行囊装备「查看详情」：选中后底行即显示全部词缀名与机制名，点「查看详情」展开紧凑详情卡看全词缀说明/仙品机制/风味，卡内可直接装备·卸下·拆解·收起；热更壳加固（清单多源取最高版本 + 国内直连镜像优先 + sha256 校验 + 全镜像一致性自检），versionCode 41 | `verify-v313.mjs` + `verify-hotupdate.mjs` + `verify-coop-build.mjs` |

---

## 7. 双人联机共修（v3.6.0 起）怎么改、怎么验

- **架构**：对齐《元气骑士》的混合 P2P——公共服务器只做房间目录/信令，不承载游戏数据；游戏数据走浏览器 WebRTC DataChannel 直连。
- **文件**：`src/net/coop.ts`（PeerJS 公共云 `0.peerjs.com` + 6 位房间号 + STUN 池 + 心跳）；`src/scene/CoopScene.ts`（建房/加入/选职业大厅）；`src/scene/coopRuntime.ts`（房主权威：55ms 快照广播，客机 33ms 输入上报 + 快照插值渲染；队友移动/普攻/技能/受击分担）。`GameScene` 的 `netMode==='offline'` 路径完全不调用它们。
- **关键约束**：WebRTC 需要 HTTPS 或 localhost；实测 APK 的 `file://` 页面也能建 DataChannel（`connected/open`），公共信令国内可达。PeerJS 已于 2023-12 停免费 TURN，对称 NAT/严格 CGNAT 可能连不上；手机切后台会挂起 JS，需保持亮屏并做断线提示。
- **验收**：`node tools/verify-v36.mjs`（双人基础链路）与 **`node tools/verify-v37.mjs`**（4 人全场景：建房加入、剪贴板真实写入与失败兜底、选关、职业互相同步、同 seed 开局、换房与 Boss 全员同步、通关结算与断线按钮可点退出、蛊师新技能、0 console error）；改联机/复制/蛊师代码后必须跑它们 + 全链回归。
- **v3.7.0 关键修复**：① 安卓壳 `MainActivity.java` 必须保留 `Android.copyText` 原生桥，否则 APK `file://` 复制房间号会假成功；② 房主 `enterRoom` 末尾要调 `coopOnHostRoomEnter` 并立即强制推一帧快照，客机才会同步换房/刷怪；③ 联机绝不读写单机存档，否则房主恢复旧档导致地图与客机不一致；④ 结算/暂歇/断线三类面板都必须有可点退出按钮。

---

## 8. 安卓安装提示「未备案 / 未验证 / 有风险」（签名的铁律）

- **三套机制互相独立**：① 工信部 App 备案 → 安装器提示「未核准(备案)」；② 2026-11 四家厂商（OPPO/vivo/小米/荣耀）上线的 **ADV 侧载开发者身份验证** → 提示「未验证/身份未经核实/签名来源不明」；③ 厂商安全扫描/纯净模式 → 「未经安全审核」。做完 ADV 不会自动消掉备案提示，反之亦然。
- **签名永久固定**：发布签名在 `android-shell/mojian-release.keystore`（`key0`，口令见私有仓库文档；`/tmp/admin.keystore` 是同内容旧副本）。**keystore 丢失 = 再也无法覆盖安装**，改签名/改包名都要重新做 ADV 验证。
- **ADV 免费**：个人在小米/OPPO/vivo/荣耀任一开放平台实名认证（身份证+人脸）→ 应用验证 → 上传签名空包 `android-shell/adv-verify-empty.apk`（与正式包包名/签名一致）→ 绑定包名 → 机审即时生效，四家互认。不需要备案、软著、上架。
- **备案**：官方免费，但需境内接入资源（云服务器/域名）且游戏类通常要版号，个人基本办不下来；未备案只影响安装提示与上架，不影响侧载安装使用。
- 完整说明见 `RELEASE/ANDROID_INSTALL_COMPLIANCE.md`（含证书指纹、玩家安装说明文案、风险与注意点）。


---

## 9. TapTap 开放试玩版（v3.8.0 起）怎么改、怎么验

- **关键开关**：`src/net/coop.ts` 的 `COOP_ENABLED=false`（联机暂关）；`src/data/stages.ts` 的 `PUBLIC_STAGE_CAP=20`（暂开放 20 层，实际值 `PLAYABLE_STAGES`；历史 100 层回归脚本通过 `localStorage.mojian_stage_cap=100` 解锁）。以后开放联机/更多关卡只需改这两个常量并升版本，**不需要重装**。
- **双包打包**：`bash android-shell/build.sh` 打私发热更版；`TAP_CLEAN=1 bash android-shell/build.sh` 打 TapTap 零权限离线包（`AndroidManifest.taptap.xml` + `assets/web/taptap.txt` + `MainActivity.offlineBuild` 关闭热更请求）。两包同签名、同内置 HTML。
- **资质**：不联网 + 无内购走「开放试玩」，个人认证开发者免软著/版号/ICP 备案；**若以后把 `COOP_ENABLED` 改回 true，属于「单机改联网」大变动，需按联网游戏办 ICP 核准/备案后再发版**。
- **验收**：`node tools/verify-taptap.mjs`（20 关上限、零外部请求、1~20 层逐层实测、技能优化、0 console error）；改上限/联机开关/技能/打包后必须跑它 + 全链回归。
- **提审材料**：`RELEASE/TAPTAP_SUBMIT_GUIDE.md` 列出后台步骤与所有本地文件路径；截图可用 `node tools/record_taptap_shots.mjs` 重拍，实机录屏用 `node tools/record_taptap_video.mjs` 重录。

---

## 10. 现有灵石显示与广告解锁职业（v3.9.0 起）

- **灵石显示**：`src/core/ui.ts#soulChip(scene, rightX, centerY, value, {size,depth})` 是统一的右上角蓝色灵石图标 + 余额胶囊（只读 HUD，不拦点击）；`SchoolScene` 底部 `footInfo` 明确写「现有灵石 N」，招募/广告解锁后调 `refreshBalanceAndCards()` 同步刷新右上角、底部与职业卡。境界用的是 `save.totalSouls`（累计），提示里必须带「累计/已累计」字样，别和 `save.souls`（现有）混用。
- **广告解锁职业（v3.10 起为蛊修）**：`SCHOOLS.gu` 带 `unlockByAd: true`（`src/data/types.ts` + `schools.ts`）；点击卡片走 `SchoolScene.openUnlockPanel`：看视频解锁（主）/ 灵石招募（1500 灵石 + 8 成就备选，缺灵石或缺成就置灰并显示差额）/ 取消。仅 `tapRewardedVideo()` 返回 true 才把职业 id 写进 `unlockedClasses`；中途关闭/失败不发奖。刺客（300/4）前置、傀儡师（1000/7）压轴，均走灵石直接招募。
- **广告能力探测**（`src/core/tap.ts`）：`hasRewardedVideo()` 认 `window.tap`（TapTap 宿主）和 `window.Android.showRewardedVideo`（安卓原生桥）；原生桥契约：前端 `Android.showRewardedVideo(reqId)` → 原生播完/关闭后 `web.evaluateJavascript("window.__mojianAdResult&&window.__mojianAdResult('reqId', true/false)")`，`true` 才发奖，前端 120s 超时兜底。
- **当前 APK 未接广告 SDK**：无广告能力时面板显示「暂未接入视频广告」，看视频按钮置灰，灵石招募照常可用（别删这条备选，否则新玩家永远解锁不了蛊修）。
- **真要接 TapADN/Dirichlet**：按 `RELEASE/AD_MONETIZATION.md` 走（建媒体→激励视频推广位→SDK aar→`MainActivity` 实现 `showRewardedVideo`→补 `INTERNET` 与隐私/权限物料）；注意接广告=联网+商业化，TapTap 开放试玩「不联网免备案」口径会失效。
- **验收**：`node tools/verify-v39.mjs`（无广告环境 / `window.tap` mock / `window.Android` 桥三种环境，含中途关闭不发奖、灵石招募扣费与余额刷新）。

---

## 11. 蛊师技能 / 难度曲线 / 看视频复活（v3.10.0 起）

- **蛊师技能**（`GameScene.ts`）：一技能「万蛊蚀天」掷 `1 + d.guSkillExtra` 只 `p_gubug_big`（`onExplode` 回调 `guSkillBloom`），每只命中或 1.6s 到期炸开 → 原地 1 片小毒域（半径 `62 * poisonZoneMult`，同旧小毒沼）+ 1 只 `p_gubug` 小蛊虫；**v3.12 起基础 `guSkillExtra = 0`（只 1 只大蛊虫 / 1 片毒域）**，更多毒域靠蛊修天赋「叠蛊」（`gu_t4`）逐星叠出来（详见第 13 节）；大招「万蛊噬心」= 玩家脚下 1 片大毒域（半径 `156 * poisonZoneMult`，6s+）+ 5 只 `p_gubug_big` 呈 72° 放射并 `homing` 追敌，不额外铺小毒沼。`ProjEnt.onExplode` 在命中爆炸 / 寿命到期两处触发，`deactivateProj`/`spawnEnemyProj` 负责清空避免复用残留。
- **职业顺序与解锁**：`SCHOOLS` / `SCHOOL_LIST` / `SCHOOL_IDS` 顺序 = 剑/符/雷/刺客/体修/傀儡师/蛊。成本 0/0/120/300/600/1000/1500，成就 0/0/2/4/5/7/8；仅 `gu.unlockByAd = true`。改顺序会动选角页卡片 x 坐标（`48 + i*91`）与 `lore.ts#nextGoalText` 文案，旧验收脚本如按索引点卡要同步。
- **难度曲线**（`src/data/stages.ts`）：`stageHpMult = 0.9*1.032^(f-1)*(1+0.024*(step-1))*1.22^chap`，`stageDmgMult = 0.85*1.026^(f-1)*(1+0.022*(step-1))*1.22^chap`；必须保持跨关倍率足够大才能 10→11 层单调（改参数后用 `verify-v310` 的单调断言校验）。Boss 本体在第 4 层起额外 `bossTune=1.08`（`spawnBoss`）。20 层约 ×2.43 血 / ×2.02 伤（v3.9 为 ×2.11 / ×1.68）。
- **看视频复活**：`AD_REVIVE_MAX = 2`（`balance.ts`），`RunState.adReviveLeft` 随存档；`GameScene.onPlayerDown()` 先消耗功法/天赋的 `reviveLeft`（九转还魂），再判断 `netMode==='offline' && adReviveLeft>0 && hasRewardedVideo()` → `phase='dead'` + `overlayKind='revive'` + `openRevivePanel()`；`step()` 在 `phase==='dead' && overlayKind==='revive'` 时直接 return（暂停 `clearTimer`，否则会 1.25s 自动结算）。「看视频复活」看完才 `adReviveLeft--` 并 `doAdRevive()`（半血 + 1.6s 无敌 + 震退）；失败重开面板不扣次数；「接受陨落」→ `finishRun(false)`。**无广告能力或次数用尽时不弹面板**，保持原 1.25s 死亡结算（旧回归脚本依赖此行为）。
- **验收**：`node tools/verify-v310.mjs`（A 数据/B 选角顺序/C 蛊师技能实测/D 广告复活全流程/D2 无广告/D 接受陨落/E 0 报错）与 `verify-v39.mjs`（灵石 HUD + 蛊修看视频解锁）必跑。

---

## 12. 灵力（蓝条）经济与后期回灵成长（v3.11.0 起）

- **基础数值**（`src/data/balance.ts#MP`）：`regen 2.2/s`、`killGain 3`、`skillCost 20`、`potionPct 0.4`、`dropNormal 0.008`、`dropElite 0.12`、`dropBoss 1`。无击杀空蓝到能放技能约 9.1 秒（v3.10 是 5 秒），技能不再能无限连放，要靠平 A 过渡。
- **掉落位**（`GameScene.onEnemyDeath`）：普通怪与精英统一走 `MP.dropNormal / MP.dropElite` 一次判定；精英不再有旧版 `dr > 0.7` 的第二层 30% 掉蓝。灵箱（`onChest` 附近）概率改为 回血 44% / 灵露 18% / 灵石 38%；Boss 仍必掉灵露。
- **回灵成长**：`Mods.mpRegenPct` → `Derived.mpRegenMult = 1 + mpRegenPct`，同时作用于 自然回蓝、击杀回蓝、灵露单瓶回复量（灵露只吃一半加成：`potionPct * (1 + 0.5*(mult-1))`）。来源：通用天赋 `t_mp`「吐纳」（180 灵石，+30%，3★ +48%）；装备词缀 `mpRegenPct`「回灵」（灵戒/玉佩，`items.ts`，cost 1.2）。
- **天赋页布局**：通用页从 12 → 13 节点，改为 4 列 × 4 行（`w=144 h=64`，列距 154、行距 68、首卡中心 `(90,117)`，说明 9px）；改通用节点顺序/数量必须同步 `TalentScene` 坐标、`MenuScene` 的 `TALENTS.length` 与 `verify-v24.mjs` 的点击坐标 `(90,117)`。新增 4 字名 + 3 位数价格时注意卡片首行会挤，说明文案控制在两行内。
- **文案同步**：`HelpScene` 灵力条目、`lore.ts` 不变；`STORE/TAPTAP_SUBMIT_GUIDE/SUBMIT_CHECKLIST/AD_MONETIZATION` 已按 v3.11 口径更新。
- **验收**：`node tools/verify-v311.mjs`（A 数据 / B 实战自然回蓝·击杀回蓝·小怪与精英掉蓝阈值 / C 蓝不足放不出技能 / D 点亮「吐纳」后回蓝 ×1.3 / E 0 报错）；单测 `tests/mana.test.ts`。


---

## 13. 蛊师毒域成长「叠蛊」与职业天赋页布局（v3.12.0 起）

- **设计意图**：蛊师不能一开局就靠一技能铺 3~4 片毒域平推——基础只有 1 只大蛊虫（1 片毒域 + 1 只小蛊虫），更多毒域要靠局外长期积累。
- **词条与天赋**：`Mods.guSkillExtra` → `Derived.guSkillExtra`（整数下限 0，`src/systems/run.ts`）；天赋 `gu_t4`「叠蛊」（蛊修专属第 4 节点，360 灵石，前置 `gu_t1`「蛊巢」，`mods: { guSkillExtra: 1 }`，`COUNT_STEP.guSkillExtra = 2` 让升星线性叠加：1★ +1 / 2★ +2 / 3★ +3，一技能 1→2→3→4 只大蛊虫）。升星费用 432 / 648。
- **技能实现**（`GameScene.ts` 一技能分支）：`const n = 1 + d.guSkillExtra`，`i` 从 0..n-1 以 `baseAng + (i - (n-1)/2) * 0.24` 均匀扇形展开，每只参数与旧版一致（直伤 1.55、爆炸 0.5、毒域 1.25/s、半径 62×`poisonZoneMult`、小蛊虫 0.95）。普攻「蛊虫群」仍是一次 2 只追踪小蛊虫，不随叠蛊变化。
- **模拟器口径**（`src/core/simulate.ts`）：蛊师技能/毒域系数 `1 + 0.36 * (1 + d.guSkillExtra)`；1★（2 片）正好回到 v3.10 的 1.72，基础 ≈ 0.79×，3★ ≈ 1.42×。
- **天赋页布局**（`TalentScene`）：通用页保持 4 列 × 4 行（首卡 `(90,117)`）；**职业页改为单行居中**，`w=142 h=118`、间隙 14、`y=214`，第 i 张中心 `x = 320 - total/2 + 71 + i*156`（3 张：164/320/476；4 张：86/242/398/554）。以后再加职业节点（≥5）需要改成两行或缩小卡片。
- **易踩坑**：① 新增/改动天赋数量必须同步 `tests/data.test.ts`（35 节点、蛊修 4）、`tests/equip.test.ts`（`talentsForClass(s)` 蛊修 4 其余 3）、`tests/meta-progress.test.ts`（35）、`verify-v24.mjs`（35、天赋 1/35）、`verify-v311.mjs`（35、0/35）、`verify-v37.mjs`/`verify-v310.mjs`/`verify-taptap.mjs` 的蛊师一技能断言（基础 1 只大蛊虫）。② `verify-v312.mjs` 实机探针每轮要先回 `Menu` 再 `importSave`（`getSave` 有内存缓存，直接改 localStorage 无效）并重新 `start`，否则读到上一局残留；清场后大蛊虫会直飞撞墙提前消散，探针里先降速 `vx/vy *= 0.35` 再统计毒域峰值。
- **验收**：`node tools/verify-v312.mjs`（A 数据层 / B 天赋页 4 卡与点亮升星 / C 实机 0~3★ 毒域数 1→4 与普攻不变 / 0 报错）；单测 `tests/gu.test.ts`。

---

## 14. 行囊装备详情卡（v3.13.0 起）

- **痛点**：手机横屏 640×360 下行囊「包中收藏」卡片（w=106 h=62，中心 `cx = 90 + i*115, cy = 248`）只放得下名称/部位品质/主属性；装备槽位也只显示前 3 条词缀的简称，词缀具体效果说明与仙品机制描述看不到。全屏式「品质说明」浮层遮挡太多。
- **设计**：`GameScene.renderBag()` 新增 `bagDetail` 状态（openBag/closeBag/切选中/翻页/点品质说明时复位，与 `bagLegend` 互斥）：
  1. **不弹窗即可多看一眼**：选中装备后，底部 y=326 统计行改为「已选 名称 · 主属性 · 词缀1 · 词缀2 · 词缀3 · 【机制名】 · 点【查看详情】看全」（9px，一行 wrap 610，不遮挡任何按钮）。
  2. **显式入口**：操作行 x=474,y=302,w=104,h=28 新增「查看详情」按钮（未选中时禁用），点击展开详情卡。
  3. **紧凑详情卡**：`slicePanel` 面板 440×184，中心 `(320, 232)`（覆盖 y=140..324，**不铺全屏暗遮罩**，顶部栏、四槽位上半、底部「合上包」始终可见）；显示名称+品质部位、主属性、`affixText(a)` 全量词缀说明、仙品机制【名】+desc、风味文本；卡内自带「装备/卸下」「拆解」「收起」按钮（复用 `doEquip`/`doSalvage` 局部函数），无需先收起再操作。
- **易踩坑**：① 详情卡与「品质说明」互斥（`bagLegend=true` 时自动 `bagDetail=false`），否则两个浮层叠在一起；② `bagDetail` 打开时跳过原操作行按钮绘制，避免被详情卡盖住造成重复交互对象；③ 机制描述超过 24 字时给两行高度（dy += 30），避免与风味/按钮重叠；④ 测试断言包中卡片词缀名需与造的数据一致（`dashCritNext`=蓄势、`dmgVsAfflictedPct`=噬痛）。
- **验收**：`node tools/verify-v313.mjs`（默认不弹窗 → 选中底行摘要 → 详情卡全量词缀/机制/风味 → 卡内拆解 → 槽位「卸下」→ 与品质说明互斥 → 合上包复位 → 0 console error）。

---

## 15. 热更新静默停更故障与修复（v3.13.0 / versionCode 39，2027-01-02）

- **现象**：用户手机停在 v3.7.0，之前热更成功过一次，之后不再更新；线上 `game-version.json` 一直是 3.13.0，看似「已上传」。
- **根因（已实测确认）**：`cdn.jsdelivr.net/gh/...@main` 的 `@main` 分支缓存 TTL 7 天且忽略 `?t=` 参数，清单长期卡在 **`{"v": "3.7.0"}`**（游戏包卡在 3.9.0）。旧壳 `fetchManifest()` 是「多源中第一个成功即用」，当 GitHub Pages 主源偶发超时落到 jsDelivr 时，拿到 3.7.0 与本地内置 3.7.0 相同 → `compareVersions(remote, base) <= 0` → 静默判定「已是最新」，后续源根本不再尝试，于是彻底停更。
- **应急修复（对已安装旧壳立即生效，无需重装）**：用 jsDelivr 官方 purge 接口清掉陈旧缓存，旧壳不用改代码即可恢复更新：
  ```bash
  curl -s "https://purge.jsdelivr.net/gh/HaoPengWu666/jingpin-game-library@main/game-version.json"
  curl -s "https://purge.jsdelivr.net/gh/HaoPengWu666/jingpin-game-library@main/games/mojian-wenxian.html"
  ```
- **根本修复（MainActivity.java，versionCode 39）**：
  1. `fetchManifest()` → `fetchBestManifest()`：拉全部 4 个清单源，**取版本号最高的一份**（`compareVersions(cur.version, best.version) > 0`），任何陈旧镜像都不能再拖累更新；
  2. 下载仍按清单 `url` 展开 4 个镜像候选，经 `looksLikeGame`（大小 + `__game`/`<html` + 目标版本号）校验，坏包/旧包绝不启用；
  3. 新增 `lastDiag` 与 JS 桥 `updateDiag()`：手动「检查更新」失败时直接显示具体原因（哪个源/什么错），不再静默；
  4. `verify-hotupdate.mjs` 新增 A 段壳断言与 **D 段「全部 4 个清单源 + 4 个游戏包源与本地 dist 字节一致」**，发版前即发现陈旧镜像并打印 purge 命令。
- **发版必做**：每次更新 `game-version.json` / `games/mojian-wenxian.html` 后，先跑 `node tools/verify-hotupdate.mjs`；若 D 段报 jsDelivr 不一致，先执行上面两条 purge 再重跑，必须 ALL PASS 才算发版完成。GitHub Pages 部署本身有约 1 分钟延迟，刚 push 后需等清单生效再验。
- **上架口径（务必区分）**：TapTap 提审包是**零权限离线包**（无 INTERNET、无热更代码），上架后玩家**不会热更新**，每次更新都要重新打包提审 APK，玩家在 TapTap 商店点更新；私发热更版（带 INTERNET）才走上述热更链路。

---

## 16. 国内直连热更加速与 sha256 校验（v3.13.0 / versionCode 40，2027-01-02）

- **玩家实测反馈**：开代理后不到 1 分钟就更新成功，国内直连却一直更不了 → 根因是普通玩家国内直连 GitHub Pages / raw.githubusercontent.com 经常超时，旧壳 4 个清单源全在国外（且 jsDelivr @main 清单缓存极顽固）。
- **国内免费托管调研结论（2027-01）**：Gitee Pages 已下线、CODING Pages 退市（2028-09 全停）；腾讯云 EdgeOne Pages 免费版默认域名大陆访问 401（仅 3 小时预览链接）、CloudBase 默认域名限速 10KB/s 且免费体验环境缩水；国内节点绑自定义域名一律要 ICP 备案。因此「免费 + 免实名 + 免备案 + 长期稳定直链」的国内自建托管并不存在，**接国内可直连的免费 CDN / raw 加速镜像转发同一个 GitHub 仓库**是零成本且马上生效的方案。
- **实测国内源（清单 + 7,917,830 B 游戏包与本地 `dist/index.html` 字节完全一致）**：
  | 源 | 清单耗时 | 游戏包耗时 | 说明 |
  |---|---|---|---|
  | `gh-proxy.com`（转发 raw） | 1.8s | 28.8s | 实时 raw，无 @main 陈旧缓存，清单首选 |
  | `ghproxy.net`（转发 raw） | 2.6s | 大包超时 | 清单备份，不做下载源 |
  | `fastly.jsdelivr.net` | 1.5s | 0.6s | 官方 jsDelivr 节点，游戏包下载首选 |
  | `testingcf.jsdelivr.net` | 1.6s | 0.6s | 官方 CDN 节点 |
  | `jsd.onmicrosoft.cn` | 0.9s | 1.1s | 国内社区 .cn 镜像 |
  | `gcore.jsdelivr.net` | 1.3s | 9.3s | 官方 CDN 节点 |
- **壳实现（`MainActivity.java`，versionCode 40）**：
  1. `MANIFEST_URLS` 9 源：2 个实时 raw 加速 → 4 个 jsDelivr 家族国内 CDN → GitHub Pages / jsDelivr / raw；`GAME_URL_TEMPLATES` 8 源按下载速度排序；
  2. `fetchBestManifest()` 取「最高版本，同版本优先带 sha256」的清单 → 任何陈旧 CDN 清单（如缓存旧版无 sha256）都不会拖累更新；
  3. `candidateGameUrls()` 按命中清单的同 host 优先，再铺开全部国内+国外游戏包源；
  4. **清单新增 `sha256` 字段**（见 `tools/write_manifest.mjs`，发版自动生成），壳端 `looksLikeGame` 严格比对 SHA-256，第三方镜像注入/篡改/截断一律拒绝并自动换源；老清单无 sha256 时退化为体积+入口+版本号校验。
- **发版必做（每次更新线上文件后）**：
  ```bash
  node tools/write_manifest.mjs                       # 由 dist/index.html 生成含 sha256 的 game-version.json
  cp dist/index.html /workspace/jgl-repo/games/mojian-wenxian.html
  # 推送后等 GitHub Pages 生效（约 1 分钟），再执行：
  for p in game-version.json games/mojian-wenxian.html; do
    curl -s "https://purge.jsdelivr.net/gh/HaoPengWu666/jingpin-game-library@main/$p"
  done
  node tools/verify-hotupdate.mjs                     # 必须 ALL PASS
  ```
- **旧壳升级说明**：已装 v3.7.0 / versionCode 36~39 的旧壳代码里只有国外源，国内直连仍可能超时；**让用户重装一次 versionCode 40 热更版 APK（同签名，存档保留）**即可长期国内直连自动热更。TapTap 上架包仍是零权限离线包，不走热更，每次发版需重新提审 APK。

---

## 17. 双渠道联机开关：手机版 APK 开放联机 / TapTap 敬请期待（v3.13.0 / versionCode 41）

- **背景**：4 人 WebRTC 联机共修引擎（`src/net/coop.ts`、`src/scene/CoopScene.ts`、`src/scene/coopRuntime.ts`）早已完成并修过两轮；之前为 TapTap 零权限离线提审把总开关 `COOP_ENABLED` 硬关成 `false`，导致手机版 APK 也一起关了。
- **实现**：`src/net/coop.ts` 改 `COOP_ENABLED = isCoopBuild()`，读取打包时注入的 `window.__MOJIAN_COOP__`；`android-shell/build.sh` 默认（手机版）往 `assets/web/index.html` 的 `<head>` 注入 `<script>window.__MOJIAN_COOP__=1;</script>`，`TAP_CLEAN=1`（TapTap 包）不注入。同一份 `dist/index.html` 产出两枚 APK，无需两套游戏代码。
- **界面**：手机版主菜单显示「联机共修」（直接进入 4 人联机大厅）；TapTap 包显示「联机共修 · 敬请期待」，点击提示「TapTap 开放试玩版暂未开放联机；安装手机版 APK 可实现 4 人联机对战」，零外部请求。
- **发版必做**：`dist/index.html` 变化后必须重跑 `node tools/write_manifest.mjs` 重算 `sha256` 并推送，否则壳会拒收新包；再用 `tools/verify-coop-build.mjs` 验收两枚 APK 的标记/权限/菜单与点击行为。
- **可复用热更知识库**：已沉淀到 `HaoPengWu666/jingpin-game-library` 的 `docs/hotupdate/`（以及待推送独立仓库 `android-hotupdate-kit`），含借鉴来源、国内镜像实测表、通用安卓壳模板、发版 SOP 与 jsDelivr 静默停更复盘，供后续其他 APK 直接复用。
