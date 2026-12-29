# AI 收录说明（给下一个 AI / 新会话看）

> 这是精品游戏库的「自动收录」工作手册。用户以后只会发来两样东西：**一个游戏链接** + **一个作者的抖音主页分享链接**（或主页截图）。看完这份文档照着做，就能把这名作者的游戏收进站里并上线。

## 0. 一句话流程

收到 2 个链接 → 解析作者主页拿昵称/抖音号/头像 → 点开游戏链接核验 → 补全封面、简介、分类 → 写入 `data/games.js` 并上传头像/封面 → 推送到 GitHub → 等 1–2 分钟 → 打开线上页面验证 → 告诉用户上线结果。

**不需要**重新打包 APK，也**不需要**用户再操作。玩家版 App（`download/jingpin-game-library.apk`）是直接联网读线上站点的，线上加了游戏它打开/回到前台自动刷新就能看到，也不用更新。只有改 `index.html` / `admin.html` 这类站点代码，或改玩家版 App 行为时才要重打包。

## 1. 项目现状

- 线上站点：https://haopengwu666.github.io/jingpin-game-library/
- GitHub 仓库：`HaoPengWu666/jingpin-game-library`（公开仓库，分支 `main`，Pages 从根目录发布）
- 数据文件：仓库根目录 `data/games.js`（唯一要改的数据文件）
- 站长：路人戊，抖音号 `1284806040`
- 已收录：**以线上 `data/games.js` 为准**（不要凭旧记录判断有哪些游戏）
- 站内还有评论区（Supabase）、点赞/被玩/分享/排序、管理台等；收录游戏时不用动它们。
- 关键：`data/games.js` 顶部 `window.SITE` 里的 `ownerUrl`、`comments` 配置**必须原样保留**，不要整体覆盖丢字段。

## 2. 拿到写权限（GitHub 令牌）

公开仓库只有读权限，写入需要用户的细粒度令牌（只对这一个仓库有 Contents 读写）：

1. 若当前工作区有 `/workspace/管理台连接用令牌.txt`，直接读。
2. 否则让用户上传 `精品管理版.apk`，解压后读取 `assets/data/device-config.js`，里面就是 `repo` / `branch` / `token` / `fbKey`。
   - 命令示例：`unzip -p 精品管理版.apk assets/data/device-config.js`
   - 这个文件**不在**仓库里（线上访问会 404），不会公开。
3. 也可以让用户把令牌直接发来，但优先用上面两种方式。
4. **绝不**把令牌、`fbKey`、`sb_secret_…` 写进仓库文件、文档或对外回复里。API 请求头用 `Authorization: Bearer <token>`。

## 3. 解析作者抖音主页链接

用户会发类似这样的分享口令（整段粘进来都行）：

`1- 长按复制此条消息，打开抖音搜索，查看TA的更多作品。 https://v.douyin.com/XXXXXXXX/ 8@2.com :0pm`

处理：

1. 从文字里提取 `https://v.douyin.com/...`，用 `curl -I -L` 或跟随 302，会跳到
   `https://www.iesdouyin.com/share/user/MS4wLjABAAAA…`，取其中的 `MS4wLjABAAAA…`，拼出真实主页：
   `https://www.douyin.com/user/MS4wLjABAAAA…`
2. 直接 curl 分享页会返回 JS 挑战页；用无头浏览器（Playwright）打开
   `https://www.iesdouyin.com/share/user/<sec_uid>`，等 5–8 秒，可拿到：
   - 页面标题：`<昵称>的主页 - 抖音`
   - 正文里含「抖音号 xxxxx」与昵称
   - 头像：页面里的 `p3.douyinpic.com/aweme/100x100/aweme-avatar/...jpeg`，把路径里的 `100x100` 换成 `720x720` 可下高清图；下载后压成 256×256，存到 `assets/avatars/`，命名如 `owner-<拼音>.jpg` 或 `g<时间戳>-<随机>.jpg`。
3. 如果用户只发来**主页截图**：从截图里读出昵称和抖音号；头像只能从截图里裁（质量较差），如果拿不到主页链接就提醒用户「再发一下主页分享链接就能自动取头像」，其余照常收录。

## 4. 核验游戏链接

- 只收 **能点开直接玩** 的网页链接（如 `https://craft.qq.com/game?id=…`、抖音小站、B 站 Toy、`games/xxx.html`）或 **作者作品视频**（抖音/B 站）。
- **拒收**：`.apk` / `.exe` / `.zip` / `.rar` / `.7z`、网盘链接、短链、纯 IP、`javascript:`；遇到这些礼貌拒绝并告诉用户不收。
- 打开页面确认：是作者本人作品、没有强制下载/安装。若页面要登录（如 craft.qq.com 未登录跳首页），以用户提供的标题/截图为准，并提醒用户补一张游戏首页截图当封面。
- 判定收录类型：
  - 有可玩网页 → `play` 填游戏链接，`video` 留空，`platform` 填「网页版」。
  - 只有视频 → `video` 填视频链接，`play` 填 `""`，`platform` 填「抖音视频」。

## 5. 需要补全的信息（能不追问就不追问）

| 字段 | 怎么来 |
|---|---|
| `title` 作品名 | 页面标题 / 用户给的截图 / 用户文字 |
| `blurb` 一句话介绍 | 页面简介；没有就让用户一句话说明，或按游戏内容写一句中性的介绍 |
| `cat` 分类 | 五选一：`手速手稳` / `反应挑战` / `创意设计` / `解谜动脑` / `休闲其他` |
| `platform` | 「网页版」或「抖音视频」 |
| `cover` 封面 | 用户发来的截图 → 存 `assets/covers/`；没有可留 `""`（卡片显示首字占位，不报错） |
| `author.name` / `douyinId` | 从主页解析 |
| `author.url` | 解析出的 `https://www.douyin.com/user/MS4w…` |
| `author.avatar` | 下载好的头像路径，如 `assets/avatars/xxx.jpg` |
| `author.handle` | 留 `""` |
| `commentOn` | 默认 `true`（开启评论区）；用户明确说不要评论才写 `false` |
| `verified` / `added` | 当天日期 `YYYY-MM-DD` |
| `tags` | 默认 `[]`，可加 1–2 个短标签 |
| `id` | `"g" + 毫秒时间戳`（如 `g1798583099148`） |

新游戏对象示例（追加到 `window.GAMES` 数组末尾）：

```json
{
  "id": "g1798583099148",
  "title": "弹刃骰徒",
  "blurb": "在游戏中投下骰子",
  "author": {
    "name": "褪色纸鸢",
    "douyinId": "55258407672",
    "handle": "",
    "avatar": "assets/avatars/g1798583099148-xxxx.jpg",
    "url": "https://www.douyin.com/user/MS4wLjABAAAA…"
  },
  "play": "https://craft.qq.com/game?id=gxmc8heagg",
  "video": "",
  "platform": "网页版",
  "cat": "创意设计",
  "tags": [],
  "cover": "assets/covers/g1798583099148-xxxx.jpg",
  "verified": "2026-12-30",
  "added": "2026-12-30",
  "commentOn": true
}
```

## 6. 写入与上传

1. 拉取线上最新 `data/games.js`（以线上为准，避免覆盖用户在管理台新加的内容），在里面追加/修改对应游戏。
2. 用 GitHub Contents API（`PUT /repos/HaoPengWu666/jingpin-game-library/contents/<路径>`，body 带 `message`、`content`（base64）、`branch: "main"`，更新已有文件要带 `sha`）。新图片先 PUT 到 `assets/avatars/`、`assets/covers/`，再更新 `data/games.js`。
3. 网络偶发超时，自动重试 2–3 次。
4. 如果同时更新了文档或站点代码，一起提交即可；**不要**提交 `device-config.js`、令牌文件、`sb_secret_`。

## 7. 上线验证与回复

- GitHub Pages 构建约 1–2 分钟；轮询线上页面直到出现新卡片。
- 用 Playwright 打开线上首页验证：
  - 新卡片出现，标题/简介/分类正确；
  - 头像图片 `complete && naturalWidth > 0`；
  - 作者头像/姓名整行（`.author-link`）和「作者主页 ↗」按钮都指向作者真实主页；
  - 「去玩」按钮指向游戏链接；「分享」复制出来的是游戏链接；
  - 评论按钮正常（除非 `commentOn:false`）；
  - 页面无 JS 报错。
- 回复用户时简洁说明：收录了哪款、作者是谁、分类、线上已验证、现在首页可以看了。若缺信息（如封面），只提醒这一件事。

## 8. 交接给新会话时

用户在新会话里只需要发这一段话，再附上两个链接：

> 读一下 https://raw.githubusercontent.com/HaoPengWu666/jingpin-game-library/main/AI收录说明.md ，按里面的流程帮我收录。
> 游戏链接：<游戏地址>
> 作者主页：<抖音主页分享链接或口令>

## 9. 安全与底线

- 不公开令牌、管理口令、Supabase 的 `sb_secret_`；只用可公开的 `sb_publishable_`。
- **`精品管理版.apk` 是机密文件**：里面内置了 GitHub 写入令牌和评论管理口令，绝对不能上传到仓库、网盘、群聊或发给玩家；玩家版 APK（`download/jingpin-game-library.apk`）不含任何密钥，可以公开下载。
- 公开的 README / 文档里不要写评论管理口令，口令只保存在本地私有文档和数据库里。
- 只收链接/视频/网页版，不搬运安装包或源码；作者要求下架立刻删。
- 不把私信截图、手机号、微信号放上站；署名只用昵称、抖音号、主页链接、头像。
- 现存评论/点赞/计数功能不要重置或改坏；`data/games.js` 里 `SITE.comments` 不能删。
