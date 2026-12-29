// 站点信息 —— 改这里就能换名字、联系方式，不用动页面
window.SITE = {
  name: "精品游戏库",
  tagline: "玩家自制，精选收录。",
  desc: "只收玩家自己做的小游戏：标注作者和抖音号，能玩的直接给链接，暂时玩不了的给作者视频。每款都经作者同意，每个链接都核验过。",
  ownerName: "路人戊",
  ownerDouyinId: "1284806040",
  // 抖音内搜索这个号就能找到站长；也可以在 App 里直接搜数字
  ownerUrl: "https://www.douyin.com/search/1284806040?type=user",
  contactText: "抖音私信",
  takedownNote: "作者申请下架，24 小时内处理。",
  featured: { title: "测测你的手有多稳", tag: "手速手稳" },
  // 评论区（Supabase）。url 不要带 /rest/v1/ 后缀
  comments: { url: "https://ozcsmxzyrrpnjtqhvcuz.supabase.co", anonKey: "sb_publishable_-P2GiXuYWtNZQfffA9JRnw_XJ_JgbL_" }
};

// 收录列表 —— 字段说明见 README.md
window.GAMES = [
  {
    id: "gangganghao",
    title: "刚刚好",
    blurb: "点一下，把针停在红缺口里。五针定手稳指数。",
    author: { name: "路人戊", douyinId: "1284806040", handle: "", avatar: "", url: "https://www.douyin.com/search/1284806040?type=user" },
    play: "games/gangganghao.html",
    video: "assets/gangganghao-demo.mp4",
    platform: "网页版",
    cat: "手速手稳",
    tags: ["手稳", "反应"],
    cover: "assets/gangganghao-cover.png",
    coverPos: "50% 50%",
    verified: "2026-12-30",
    added: "2026-12-30"
  },
  {
    id: "shoubu-tijian",
    title: "手部体检",
    blurb: "三个五秒小测试，测出你是哪种 UP 主。",
    author: { name: "路人戊", douyinId: "1284806040", handle: "", avatar: "", url: "https://www.douyin.com/search/1284806040?type=user" },
    play: "games/shoubu-tijian.html",
    video: "",
    platform: "B 站 Toy",
    cat: "手速手稳",
    tags: ["手速", "手稳", "反应"],
    cover: "assets/shoubu-tijian-cover.png",
    coverPos: "50% 24%",
    verified: "2026-12-30",
    added: "2026-12-30"
  }
];
