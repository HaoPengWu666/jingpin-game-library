# 02 · 借鉴来源与致谢

这套热更方案**没有直接抄任何一位大佬的现成热更库代码**：`MainActivity.java` 里的多源清单、哈希校验、原子替换、诊断桥都是针对「单文件 HTML + GitHub 中转 + 国内加速」自己写的。但工程思路和托管能力站在以下公开资料与开源项目肩膀上，逐一列清，方便你溯源与合规使用。

## 1. 直接使用的公共服务（非代码依赖）

| 服务 / 项目 | 作用 | 许可证 / 条款 | 官方链接 |
|---|---|---|---|
| **GitHub Pages** | 免费静态托管 `game-version.json` 与游戏单文件，充当版本中转站 | 托管服务（受 GitHub 服务条款约束；1 GB 站点、100 GB/月软带宽、禁止用作商业 SaaS/在线业务） | [GitHub Pages 限制](https://docs.github.com/zh/pages/getting-started-with-github-pages/github-pages-limits) |
| **raw.githubusercontent.com** | 仓库文件原始直链，配合国内代理做「实时清单」 | GitHub 服务端点 | [查看文件原文](https://docs.github.com/repositories/working-with-files/using-files/viewing-and-understanding-files) |
| **jsDelivr**（含 `cdn` / `fastly` / `testingcf` / `gcore` 节点） | 免费开源文件 CDN，国内有多节点；`@main` 缓存陈旧时用官方 purge 接口刷新 | 站点/仓库代码 MIT；服务本身免费 | [jsDelivr 官网](https://jsdelivr.com/) · [Purge 工具](https://www.jsdelivr.com/tools/purge) |
| **gh-proxy.com** | 前缀式 GitHub 加速网关，转发 raw 清单实时返回，避免 `@main` 分支缓存 | 官网未明示单一开源许可证，按服务条款使用 | [gh-proxy.com](https://gh-proxy.com/) · [关于](https://gh-proxy.com/about) |
| **ghproxy.net** | 另一个 GitHub 加速实例，作为清单备份源 | 对应开源项目 **hunshcn/gh-proxy**，MIT | [ghproxy.net](https://ghproxy.net/) · [hunshcn/gh-proxy](https://github.com/hunshcn/gh-proxy) |
| **jsd.onmicrosoft.cn** | 国内社区 `.cn` jsDelivr 镜像，作为国内兜底 | 社区镜像，非官方 | 实测可用，见 `03-domestic-mirrors.md` |

> 注意：`gh-proxy.com` 与 `ghproxy.net` **不是同一个项目**，前者是服务站点、后者对应开源项目 `hunshcn/gh-proxy`（服务器由 WAP.AC 赞助），文档里不要混为一谈。公共代理随时可能失效或缓存滞后，因此**必须多源 + sha256 校验**；大流量商用请按 `hunshcn/gh-proxy` 自行部署（支持 Cloudflare Workers / Python / Docker）。

## 2. 直接使用的 Android 官方 API 与工具

| 名称 | 用途 | 文档 |
|---|---|---|
| `Context.getFilesDir()` | 应用私有持久目录，存 `hotweb/<version>.html`，无需存储权限，不会被系统清缓存清掉 | [访问应用专属文件](https://developer.android.google.cn/training/data-storage/files/internal) |
| `HttpURLConnection` / `MessageDigest("SHA-256")` | 纯 JDK API，零第三方依赖，完成多源下载与哈希校验 | [MessageDigest](https://developer.android.com/reference/java/security/MessageDigest) |
| `aapt2` / `d8` / `zipalign` / `apksigner` | Android SDK Build Tools 打包签名链路；`zipalign` 须在签名前 | [apksigner 文档](https://developer.android.com/studio/command-line/apksigner?hl=zh-CN) |

## 3. 借鉴的架构范式（**未引入其 SDK、未复制其代码**）

| 项目 | 许可证 | 借鉴了什么 | 链接 |
|---|---|---|---|
| **Tinker**（腾讯） | BSD 3-Clause | 「服务端放补丁/版本包 → 客户端比对版本 → 校验 → 加载 → 失败回滚到基线」的整体思路；并注意到它**不能改 AndroidManifest** 的限制，因此本方案把权限变化留给 APK 更新、热更只换网页内容 | [Tencent/tinker](https://github.com/tencent/Tinker) |
| **Capacitor Live Update**（`@capawesome/capacitor-live-update`，Capawesome） | MIT | 最接近本场景的 Web 资产包 OTA 范式：**bundle 真实性与完整性校验、失败回滚、自托管下载源、频道管理**。本方案用「内置 assets/web/index.html 回滚 + sha256 校验」实现了其中最小可用子集 | [Capawesome Live Update](https://capawesome.io/plugins/live-update/) |
| **PeerJS / PeerServer**（peers） | MIT | 非热更部分：游戏「联机共修」用其做 WebRTC DataChannel 封装，信令只交换房间信息、战斗数据点对点直传（详见《墨剑问仙》实战记录） | [peers/peerjs](https://github.com/peers/peerjs) · [peerjs.com](https://peerjs.com) |

## 4. 我们自己新增、且值得复用的部分

1. **「多源取最高版本」而非「第一个成功即用」**：专治 jsDelivr `@main` 分支缓存最长 7 天导致的静默停更（jsDelivr 官方 Purge 页明确提示 `@latest`/版本别名可能要等最长 7 天）。
2. **清单 + 包双多源，国内加速优先**：清单 9 源（2 个实时 raw 加速 + 4 个国内 CDN + 3 个官方源），下载 8 源按国内实测速度排序；清单来源与下载源解耦。
3. **`sha256` 写进清单、壳端严格校验**：因为引入了第三方公益代理，必须有端到端完整性校验，否则代理缓存旧页或被注入脚本都无法察觉。
4. **生命周期无感切换**：`onCreate` / `onResume` / `notifyAtMenu` / `checkUpdateNow` 四处触发；对局中不刷新，回主菜单再生效；`updateDiag()` 让玩家反馈具体失败原因。
5. **一份 HTML 出两枚 APK**：`offline.txt` 标记让壳自动关闭联网逻辑，满足应用商店零权限离线审核，同时保留私发版自动热更。

## 5. 合规提醒

- GitHub Pages 明确禁止作为免费 Web 托管运行在线业务/电商/SaaS；单文件热更分发属于轻量静态资源场景，但**用户量上来后应迁到自建 CDN + 备案域名**。
- 应用商店（如 TapTap）若提审包含联网/热更/广告变现，需按平台规则重新核算资质、隐私政策与权限说明；本方案用「零权限离线包」规避审核变动，但**离线包不走热更**，商店版更新仍需重新提审 APK。
- 公共代理不保证可用性，也不要经代理传输私有仓库 Token；更稳妥的长期方案是自建 `hunshcn/gh-proxy` 或对象存储。
