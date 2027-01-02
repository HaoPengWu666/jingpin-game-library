# 03 · 国内免费加速源实测与选型

> 实测时间：2027-01-02，测试对象为《墨剑问仙》单文件 `dist/index.html`（7,918,680 B）与 `game-version.json`。
> 判定标准：**清单版本号正确 + 游戏包与本地 dist 字节完全一致**。

## 1. 为什么不用「国内自建免费托管」

| 方案 | 结论 | 说明 |
|---|---|---|
| **Gitee Pages** | ❌ 已停服 | 官方明确「暂无具体计划再次上线」，网上的旧教程已失效 |
| **CODING Pages** | ❌ 退市 | 免费版已下线，2028-09-30 全部停止服务（官方迁移去向为 CNB） |
| **腾讯云 EdgeOne Pages** | ⚠ 不适合默认域名 | 免费版不限流量，但自带域名大陆访问 401，仅提供约 3 小时预览链接；正式稳定使用需**已备案自定义域名** |
| **腾讯云 CloudBase 静态托管** | ⚠ 限速 | 默认域名限速约 10KB/s，仅供测试；免费体验环境已缩水 |
| **国内节点 + 自定义域名** | ⚠ 需 ICP 备案 | 个人备案要时间，且免费 CDN 通常要求备案域名才能绑定大陆节点 |
| **花生壳 Drop（贝锐）** | ⚠ 可手动传但非直链热更 | 免费、国内节点、微信可直开、免备案，但需实名认领账号、每次更新手动重传且链接会变，不适合自动发版 |
| **公共 GitHub 加速 CDN / 代理** | ✅ 推荐 | 免费、免账号、免备案、免实名，转发同一个公开 GitHub 仓库，发版只需 `git push` |

**结论**：对「免费 + 免备案 + 长期稳定直链 + 自动同步」的个人开发者场景，**没有靠谱的国内自建托管**，把国内可直连的免费 CDN / raw 加速镜像接进壳里是最优解。

## 2. 实测国内加速源

| 源 | 清单耗时 | 游戏包耗时 | 一致性 | 角色 |
|---|---|---|---|---|
| `gh-proxy.com`（raw 转发） | 1.8s | 28.8s | ✅ 字节一致 | **清单首选**（实时 raw，无 `@main` 缓存） |
| `ghproxy.net`（raw 转发） | 2.6s | 大包超时 | 清单 ✅ | 清单备份，不做下载源 |
| `fastly.jsdelivr.net` | 1.5s | **0.6s** | ✅ | **下载首选**（官方 jsDelivr 节点，最快） |
| `jsd.onmicrosoft.cn` | 0.9s | 1.1s | ✅ | 国内 `.cn` 社区镜像兜底 |
| `testingcf.jsdelivr.net` | 1.6s | 0.6s | ✅（新包偶发滞后） | CDN 备用 |
| `gcore.jsdelivr.net` | 1.3s | 9.3s | ✅（新包偶发滞后） | CDN 备用 |
| `haopengwu666.github.io` | 1.1s | 1.3s | ✅（国内偶发超时/502） | 官方主源兜底 |
| `cdn.jsdelivr.net` | 1.5s | 0.6s | ✅ | 官方 CDN 备用 |
| `raw.githubusercontent.com` | 1.4s | 1.2s | ✅ | 官方 raw 兜底 |

> 实测中曾出现 `testingcf` / `gcore` 边缘节点在发版后数分钟仍返回旧包，以及 `gh-proxy.com` 偶发大包超时、`github.io` 偶发 502。
> 这正是**多源 + 最高版本 + sha256 拒收旧包**存在的意义：单个公益节点不可靠是常态，不能把更新链路押在任何单一源上。

## 3. 缓存机制的两个坑

1. **jsDelivr 的 `@main` / `@latest` 分支引用会被长缓存**：官方 Purge 工具明确写着「不清除的话用户可能要等最长 **7 天**」。实测 `cdn.jsdelivr.net/gh/...@main/game-version.json` 曾连续数日卡在 v3.7.0；`?t=时间戳` 对 jsDelivr 无效。
2. **`purge.jsdelivr.net` 只清 CDN 缓存，且存在边缘节点传播延迟**：发版后对 `game-version.json` 和游戏包各 purge 一次，等约 1 分钟再跑自检；个别节点仍滞后时会打印 `⚠` 告警，只要核心源（≥3 清单、≥3 包、含国内与官方各 1）一致且至少 1 份清单带正确 sha256 即可发版。

## 4. 推荐组合（已写进模板常量）

```
清单 9 源 = gh-proxy.com(raw) → ghproxy.net(raw) → fastly → testingcf → gcore → jsd.onmicrosoft.cn
          → GitHub Pages → cdn.jsdelivr.net → raw.githubusercontent.com
下载 8 源 = fastly → jsd.onmicrosoft.cn → testingcf → gcore → gh-proxy.com
          → GitHub Pages → cdn.jsdelivr.net → raw.githubusercontent.com
```

- **清单要「实时」**：把两个 raw 转发放最前，避免任何分支缓存导致误判已是最新。
- **下载要「最快」**：把 0.6~1.1s 的国内 CDN 放最前，7.9MB 游戏包 1 秒内开始下载。
- **校验要「最严」**：不管从哪个源拿到的包，一律用最高版本清单中的 `sha256` 验身。
