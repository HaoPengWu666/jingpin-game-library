# 墨剑问仙 · 项目状态与交接文档

> **本文档的作用**：任何新开的 AI 对话（或未来的自己）读完这一篇，就能知道项目做到哪了、怎么继续更新、怎么发版。**每次发版后必须更新本文档的「当前状态」与「版本史」。**
> 最后更新：2026-12-30 21:21 · 当前版本 **v1.6.0**（APK versionCode 10（v1.6.0，内置最新版 + 热更壳））

---

## 一、项目是什么

《墨剑问仙》——中国水墨修仙题材 2D 动作肉鸽（Roguelite），老板要求质量优先、模仿元气骑士的手感与内容节奏。

- **技术栈**：Phaser 3.90 + TypeScript + Vite，640×360 逻辑画布（横屏），单文件 HTML 构建（资源全部内联，运行时零网络请求）
- **在线试玩（点开即玩）**：https://haopengwu666.github.io/jingpin-game-library/
- **游戏直链**：https://haopengwu666.github.io/jingpin-game-library/games/mojian-wenxian.html
- **APK 直装**：https://haopengwu666.github.io/jingpin-game-library/download/墨剑问仙-安卓版.apk
- **七个职业**：剑修（万剑齐发）、符修（长符链三连爆）、雷修、蛊修、体修、傀儡师、刺客（影分身/瞬步）
- **核心玩法**：4 层秘境 × 每层 9 节点走 6 间（元气骑士式三处二选一岔路），战斗/奇遇/坊市/精英/灵藏/Boss；装备掉落（普通 8% 保底 24 / 精英 45% / Boss 必掉紫橙）+ 三选一功法 + 蓝条（灵力）系统

## 二、仓库与文件位置（重要）

| 位置 | 内容 |
|---|---|
| GitHub 仓库 `HaoPengWu666/jingpin-game-library`（分支 main） | 精品游戏库站点 = 线上可玩页面 + 本交接文档 |
| `/workspace/game-studio/` | **游戏源码工程**（Phaser/TS）。核心：`src/scene/GameScene.ts`（战斗主逻辑，3000+ 行）、`src/data/`（balance/schools/items/layers/enemies）、`src/core/simulate.ts`（1000 局平衡模拟器）、`tools/`（make_art.py 程序化美术、e2e.mjs 实机测试） |
| `/workspace/game-studio/ITER_LOG.md` | 详细迭代日志（每版做了什么、为什么、教训） |
| `/workspace/game-studio/PROGRESS.md` | 进度流水账 |
| `/workspace/game-studio/RELEASE/UPLOAD_INFO.md` | 产物清单与版本号对照 |
| `/workspace/管理台连接用令牌.txt` | GitHub 细粒度 PAT（仅 jingpin-game-library 仓库 Contents 读写，2027-12-30 到期）。推送命令模板见下方「发版流程」 |
| `/workspace/墨剑问仙-安卓版.apk`、`/workspace/精品管理版.apk` | 最新 APK 产物 |
| `/tmp/admin.keystore`（pass:android） | 管理台 APK 签名证书（沙箱休眠可能丢失，丢了要从头重签） |

**沙箱里没有 game-studio 的远端**——游戏源码只在沙箱 `/workspace/game-studio/`（本地 git 有提交历史）。站点仓库克隆在 `/workspace/jgl-repo/`。

## 三、当前状态（v1.6.0，2026-12-30）

- 游戏 v1.6.0 已上线 GitHub Pages（单文件 5,207,414B），全部验证绿：94 单测、E2E 四段全绿、1000 局模拟通关率 28.4%（带内）、职业极差 13.8pp
- v1.6.0 1.3D 开源美术升级：接入 GitHub **0x72 DungeonTileset II（CC0，87 帧）**，亮度驱动调色板重映射出冰原/青苔绿地/紫晶雷泽/鎏金天殿四层地域；立体墙、拱形双开木门、木箱、宝箱、石柱全换专业造型，走廊铺主题地砖去黑块去白条
- v1.5.0 连续大地图：房间按 depth 铺到世界坐标，相邻房由真实 L 形走廊连通；战斗区右墙与走廊起点统一 `x=500`，右侧 500..640 走廊与三条门洞常驻视野，门楣挂「商/宝/王/精/战/奇」字牌；清场后封印栅栏变色光幕+箭头，玩家直接沿走廊走过去，相机与角色同曲线滚动（零黑屏、零一灭一亮）
- APK **versionCode 10 / v1.6.0**（内置最新版 + 热更壳）已发布，同签名可直接覆盖安装；以后游戏内容更新**不需要重装 APK**（若手机仍显示 1.3.4 且未自动更新，需先覆盖安装一次 `/workspace/墨剑问仙-安卓版.apk` 装入热更壳）
- 线上发版开关：`game-version.json`（内容 `{"v":"1.6.0","url":".../games/mojian-wenxian.html"}`）

## 四、更新工作流（最重要，照这个执行）

**老板明确要求（2026-12-30）：平时不要每次都重打 APK，攒几版或他喊要时再打。**

### 日常更新游戏（不打 APK）：

```
1. 改代码（/workspace/game-studio/src/...）
2. 验证链全绿：
   pnpm --dir /workspace/game-studio typecheck   # 类型检查
   pnpm --dir /workspace/game-studio test        # 94 单测
   pnpm --dir /workspace/game-studio sim         # 1000 局模拟（改了数值必跑）
   pnpm --dir /workspace/game-studio e2e         # 57 项实机 E2E（改了 UI/流程必跑）
3. pnpm --dir /workspace/game-studio build       # 产出 dist/index.html 单文件
4. 升版本号（三处）：
   - src/data/balance.ts 的 GAME_VERSION（如 1.3.4 → 1.3.5）
   - 把 dist/index.html 覆盖到 /workspace/jgl-repo/games/mojian-wenxian.html
   - 更新 /workspace/jgl-repo/game-version.json 的 "v" 字段
5. 推送到 GitHub Pages：
   TOKEN=$(grep -o "github_pat_[A-Za-z0-9_]*" /workspace/管理台连接用令牌.txt | head -1)
   git -C /workspace/jgl-repo add -A
   git -C /workspace/jgl-repo -c user.name=HaoPengWu666 -c user.email=haopengwu666@users.noreply.github.com commit -m "..."
   git -C /workspace/jgl-repo -c credential.helper="!f() { echo username=x; echo password=$TOKEN; }; f" push origin main
6. 验证线上生效：curl -s https://haopengwu666.github.io/jingpin-game-library/games/mojian-wenxian.html | wc -c（与 dist/index.html 字节数一致）
7. 更新本仓库的 PROJECT_STATUS.md、game-studio 的 ITER_LOG.md / PROGRESS.md / UPLOAD_INFO.md
8. git -C /workspace/game-studio add -A && git -C /workspace/game-studio commit -m "..."
```

到此为止就完成了——手机上的热更壳会自动拉新版。

### 打 APK（攒版 / 老板点名要时才做）：

```
1. sed -i 's/android:versionCode="9"/android:versionCode="10"/; s/versionName="1.3.4"/versionName="1.3.5"/' /workspace/game-studio/android-shell/AndroidManifest.xml
2. bash /workspace/game-studio/android-shell/build.sh    # 产出 /workspace/墨剑问仙-安卓版.apk（自签名 v2+v3）
3. 同步到 /workspace/jgl-repo/download/墨剑问仙-安卓版.apk 并推送
4. 管理台 APK（内置离线站点）若也要更：用 python zipfile 逐条替换 apk 内 assets/games/mojian-wenxian.html 与 assets/download/墨剑问仙-安卓版.apk，
   然后 /opt/android-sdk/build-tools/34.0.0/zipalign + apksigner（/tmp/admin.keystore，pass:android）重签 /workspace/精品管理版.apk
   ⚠️ zip 批量更新含中文文件名的条目会静默失败，必须逐文件处理并 unzip -l 校验
```

### 热更新原理（已实现，勿重做）：

APK 壳（`android-shell/src/.../MainActivity.java`）启动时先加载本地缓存最新版秒开，后台线程拉 `game-version.json`（约 80B，2.5s 超时静默失败），发现新版本号就下载游戏单文件到 `cacheDir/game-<v>.html`（上限 12MB，.part 原子改名，保留最近 2 版），Toast「下次启动自动生效」——不打断正在玩的对局。存档 localStorage 在热更前后互通。所以**只要线上 game-version.json 的 v 号比 APK 内置 version.txt 新，用户手机就会自动更新**。

## 五、版本史一览

| 版本 | 内容 | APK versionCode |
|---|---|---|
| v1.0.0 | 完整可玩：4 职业专精、装备掉落+保底+仙品 10 机制、TapTap 适配层、APK | 1 |
| v1.1.0 | 四层战场背景重画、补体修/傀儡师功法至 42 门、音效体检、发布文档 | 2 |
| v1.2.0 | 手机黑屏修复（BGM 压 MP3 单文件 10.7→5.0MB、脚本后置、竖屏提示）、图标重做 | 3 |
| v1.3.0 | BGM 换装（D 主页/E Boss，清怪静音学元气骑士）、第七职业刺客、剑修万剑齐发、游戏库网站推荐位+分享按钮 | 4 |
| v1.3.1 | 手机版元气骑士式操作（固定摇杆+大攻键+冷却数字）、奥义珠/掌心雷掉落、网页版加载器（jsdelivr 备用线路） | 5 |
| v1.3.2 | GamRef 模式 UI 打磨：结算横幅+星级先行+朱红主 CTA+角落控制 | 6 |
| v1.3.2b | 行囊打开冻结战斗（原漏 bag 分支）、灵力蓝条系统（技能耗 20/回复 4+s+7/击杀/灵露掉落回 45%） | 6 |
| v1.3.3 | 元气骑士式岔路地图（每层 9 节点走 6 间、三处二选一、选门面板+小地图）、符修长符链重做（自动锁敌+进阶追链+符纸重画）、装备掉落稀有度光柱、受击音效增强、设置页退出键（APK JS 桥） | 7 |
| v1.3.4 | 三选一两段式确认防误触（点卡=选中可换，底部「确认选择」生效）、怪物尸体瘫倒 0.55s+淡出 0.45s、清场/刷怪上限按存活数计 | 8 |
| v1.3.4h | **APK 热更新壳**（后台拉新缓存下次生效）+ 工作流改为「APK 攒版打包」 | 9 |
| v1.4.0 | **元气骑士式房间大改造**：手动攻击/功法特效/掉落磁吸/连廊传送门/小地图/实体商店/剑修平衡；未重打 APK，热更自动生效 | 9（沿用） |
| v1.5.0 | **连续大地图**：世界坐标房间 + L 形走廊常驻视野 + 门楣房型字牌 + 相机角色同曲线沿走廊走过去（零一灭一亮）+ 小地图对齐；未重打 APK，热更自动生效 | 9（沿用） |
| v1.6.0 | **1.3D 开源美术升级**：接入 0x72 DungeonTileset II（CC0，87 帧）+ 四层地域重着色（冰原/青苔绿地/紫晶雷泽/鎏金天殿）、立体墙/拱门/木箱/宝箱/石柱、走廊去黑块去白条；未重打 APK，热更自动生效 | 9（沿用） |

## 六、验证体系（改完必跑）

- **typecheck / test**：94 项单测（内容量硬指标、装备权重 16000 件抽样、保底、存档迁移、模拟器确定性）
- **sim**：1000 局无渲染模拟，硬指标 = 通关率 15–35%、均时 12–20 分钟、七职业极差 <15pp。**改任何数值必须重跑**；新增机制必须在 `src/core/simulate.ts` 同步建模（否则模拟虚高/虚低把平衡拉歪）
- **e2e**：57 项 Playwright 实机测试（桌面/HTTP/触摸/离线/子路径）。选卡是两段式：点卡(140,176)→确认(320,322)；岔路用 `window.__game.pickDoor(k)`
- **专项回归脚本**：`tools/verify-bag-pause.mjs`（开行囊冻结战斗）、`tools/verify-mp.mjs`（耗蓝 20/次回复 4/s）、`tools/verify-corpse-confirm.mjs`（尸体时序+确认按钮）
- Playwright 用固定路径：`/root/.cache/ms-playwright/chromium-1248/chrome-linux64/chrome`；无 GPU 走 Canvas 渲染器（**不要用 NineSlice/setTint 依赖 WebGL 的特性**，Canvas 下不可见）

## 七、下一步待办（老板提过还没做的）

1. 真机试玩验证：摇杆手感、掉落节奏、BGM 外放音量
2. 符修手动攻击仍偏弱（老板感觉符修没有攻击键，实际有【攻】键，但自动攻击太强存在感低——可考虑弱化自动攻击、强化手动收益）
3. 商城/抽卡类界面（GamRef 模式可继续套用：真实商业游戏 UI 共识——主 CTA 唯一金色、星级先行、角落控制）
4. GitHub 仓库 About 简介需要老板手动贴（细粒度 PAT 无 Administration 权限）：文案「精品游戏库 · 玩家自制的小游戏，精选收录 🎮 点开即玩：https://haopengwu666.github.io/jingpin-game-library/」
5. 每层专属精英词缀（老板早前提过）
6. 仓库可见性：如需把本仓库转私有，注意 **GitHub 免费账号私有仓库无法使用 Pages，转私有会导致线上试玩/APK 热更新清单全部失效**——需先把站点迁到其他托管，或建一个单独的私有仓库存文档

## 八、关键教训（血泪史，别再踩）

1. **模拟器必须与实际游戏同步建模**：岔路结构上线时模拟器还走直线，通关率直接掉 15pp；选路策略太优会虚高（纯策略 49.9%、纯随机 14.1%、65% 策略混合最贴真人）
2. **zip 批量更新 APK 条目遇中文文件名静默失败**：逐文件处理 + unzip -l 校验
3. **细粒度 GitHub PAT 权限有限**：推 Contents 可以，改 About/repo 设置/创建仓库不行
4. **产物 minify 会抹掉常量名**：从源码提取版本号（build.sh 读 balance.ts），不要从 dist 读
5. **android.jar 编译不支持 lambda/方法引用**：热更壳代码用匿名内部类
6. **Canvas 渲染器约束**：NineSlice 不可见（用自写 slicePanel）、setTint 被忽略
7. **单文件别超 6MB**：BGM 必须 MP3、按需解码；脚本必须后置否则手机浏览器白屏
8. **三选一/奖励面板必须防误触**（两段式确认），战斗中弹出的面板尤其如此
9. **清理掉落物/尸体等实体时**，所有引用点（拾取、换房、回收）都要同步销毁，否则内存泄漏或视觉残留
10. 用户反馈的"没有攻击键/装备不掉"很多时候是**存在感问题**而非功能缺失——先实机确认再决定加功能还是加强视觉/音效反馈
