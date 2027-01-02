package com.example.hotupdatekit;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 通用 Android WebView 单文件热更新壳（改常量即可复用）
 *
 * 设计要点（针对「偶发不更新 / 更新后又回退」的老问题）：
 * 1) 热更包存应用私有 filesDir/hotweb/（持久目录，不会被系统清缓存清掉；旧壳的 cacheDir 缓存会一次性迁移过来）
 * 2) 每层都查：冷启动 onCreate、每次回到前台 onResume（节流 15s）、游戏回到主菜单 notifyAtMenu、设置页手动「检查更新」
 * 3) 自动生效不靠重启：下载完成时若正停在主菜单直接切换；对局/选关/选职业中只提示，玩家一回到主菜单立即切换（页面内通知）
 * 4) 下载全程校验：大小区间 + 含游戏入口标记 + 含目标版本号；.part 临时文件原子改名；坏文件/半截包绝不启用，失败回退内置版
 * 5) 清单与游戏包均多源且「国内直连镜像优先」（jsd.onmicrosoft.cn / fastly / testingcf / gcore /
 *    gh-proxy → GitHub Pages / jsDelivr / raw），全部请求带时间戳参数破 CDN 缓存；
 *    清单取「所有源中的最高版本」而非「第一个成功」，避免 jsDelivr @main 陈旧缓存（曾卡 v3.7.0）误判已是最新
 * 6) 清单带 sha256 时严格校验下载包哈希（防第三方镜像篡改/注入/截断），无 sha256 时退化为体积+入口+版本号校验
 * 7) 任何异常都静默回退内置版，热更失败绝不影响游戏启动
 */
public class MainActivity extends Activity {
    private static final String GAME_URL = "file:///android_asset/web/index.html";
    /** 离线渠道包：无 INTERNET 权限、不发起任何热更请求（assets/web/offline.txt 标记） */
    private boolean offlineBuild = false;
    /** 热更包持久目录（相对 getFilesDir()） */
    private static final String HOT_DIR = "hotweb";
    /** 游戏单文件大小上限（防御异常响应） */
    private static final long MAX_GAME_BYTES = 12L * 1024 * 1024;
    /** 游戏单文件最小合理大小（低于此值视为错误页/半截包，不启用） */
    private static final long MIN_GAME_BYTES = 512L * 1024;
    /** 持久目录里最多保留几份历史版本 */
    private static final int KEEP_CACHED_VERSIONS = 2;
    /** 游戏包相对路径（与 MANIFEST_URLS / GAME_URL_TEMPLATES 一一对应） */
    private static final String REL_MANIFEST = "game-version.json";
    private static final String REL_GAME = "games/YOUR_GAME.html";
    /**
     * 版本清单多源：国内可直连的实时 raw 加速排最前（无需代理，1~2s 返回且无 @main 陈旧缓存），
     * jsDelivr 家族官方国内 CDN 与 GitHub Pages / raw 兜底；最终取「最高版本且带 sha256」的一份。
     */
    private static final String[] MANIFEST_URLS = {
            "https://gh-proxy.com/https://raw.githubusercontent.com/YOUR_GITHUB_USER/YOUR_PUBLIC_REPO/main/" + REL_MANIFEST,
            "https://ghproxy.net/https://raw.githubusercontent.com/YOUR_GITHUB_USER/YOUR_PUBLIC_REPO/main/" + REL_MANIFEST,
            "https://fastly.jsdelivr.net/gh/YOUR_GITHUB_USER/YOUR_PUBLIC_REPO@main/" + REL_MANIFEST,
            "https://testingcf.jsdelivr.net/gh/YOUR_GITHUB_USER/YOUR_PUBLIC_REPO@main/" + REL_MANIFEST,
            "https://gcore.jsdelivr.net/gh/YOUR_GITHUB_USER/YOUR_PUBLIC_REPO@main/" + REL_MANIFEST,
            "https://jsd.onmicrosoft.cn/gh/YOUR_GITHUB_USER/YOUR_PUBLIC_REPO@main/" + REL_MANIFEST,
            "https://YOUR_GITHUB_USER.github.io/YOUR_PUBLIC_REPO/" + REL_MANIFEST,
            "https://cdn.jsdelivr.net/gh/YOUR_GITHUB_USER/YOUR_PUBLIC_REPO@main/" + REL_MANIFEST,
            "https://raw.githubusercontent.com/YOUR_GITHUB_USER/YOUR_PUBLIC_REPO/main/" + REL_MANIFEST
    };
    /** 游戏包下载源：按国内实测速度优先（CDN 缓存旧包会被 sha256 拒绝并自动换下一源） */
    private static final String[] GAME_URL_TEMPLATES = {
            "https://fastly.jsdelivr.net/gh/YOUR_GITHUB_USER/YOUR_PUBLIC_REPO@main/" + REL_GAME,
            "https://jsd.onmicrosoft.cn/gh/YOUR_GITHUB_USER/YOUR_PUBLIC_REPO@main/" + REL_GAME,
            "https://testingcf.jsdelivr.net/gh/YOUR_GITHUB_USER/YOUR_PUBLIC_REPO@main/" + REL_GAME,
            "https://gcore.jsdelivr.net/gh/YOUR_GITHUB_USER/YOUR_PUBLIC_REPO@main/" + REL_GAME,
            "https://gh-proxy.com/https://raw.githubusercontent.com/YOUR_GITHUB_USER/YOUR_PUBLIC_REPO/main/" + REL_GAME,
            "https://YOUR_GITHUB_USER.github.io/YOUR_PUBLIC_REPO/" + REL_GAME,
            "https://cdn.jsdelivr.net/gh/YOUR_GITHUB_USER/YOUR_PUBLIC_REPO@main/" + REL_GAME,
            "https://raw.githubusercontent.com/YOUR_GITHUB_USER/YOUR_PUBLIC_REPO/main/" + REL_GAME
    };
    private static final int CONNECT_TIMEOUT_MS = 4000;
    private static final int READ_TIMEOUT_MS = 5000;
    private static final int DOWNLOAD_CONNECT_TIMEOUT_MS = 6000;
    private static final int DOWNLOAD_READ_TIMEOUT_MS = 20000;
    /** 回到前台时的检查节流间隔（防止频繁切前后台反复请求） */
    private static final long RESUME_CHECK_MIN_INTERVAL_MS = 15000L;

    private static final int OUTCOME_UPTODATE = 0;
    private static final int OUTCOME_READY = 1;
    private static final int OUTCOME_ERROR = 2;

    private static final class Outcome {
        final int kind;
        final String version;
        Outcome(int kind, String version) { this.kind = kind; this.version = version; }
    }

    /** 版本清单解析结果（带来源序号与 sha256，便于诊断哪个镜像陈旧并校验下载包） */
    private static final class ManifestInfo {
        final String version;
        final String url;
        final String sha256;
        final int sourceIndex;
        ManifestInfo(String version, String url, String sha256, int sourceIndex) {
            this.version = version; this.url = url; this.sha256 = sha256; this.sourceIndex = sourceIndex;
        }
    }

    private WebView web;
    /** 当前正在玩的版本号（缓存版或内置版），用于热更比对 */
    private volatile String playingVersion = "";
    /** 同一时刻只允许一个检查/下载任务 */
    private final Object checkLock = new Object();
    private boolean checking = false;
    /** 已下载校验通过、等待生效的新版本号 */
    private volatile String pendingVersion = null;
    private volatile long lastCheckAt = 0L;
    /** 最近一次热更检查诊断（设置页/排查用） */
    private volatile String lastDiag = "尚未检查";

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);

        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        w.setStatusBarColor(Color.parseColor("#0B0D12"));
        w.setNavigationBarColor(Color.parseColor("#0B0D12"));

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0B0D12"));
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        web.setLongClickable(false);
        web.setHapticFeedbackEnabled(false);
        // 禁用长按菜单 / 文本选择
        web.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                return true;
            }
        });
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        // file:// 资源加载必须允许文件访问；远程内容仅限自家 HTTPS 单文件下载到私有目录
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(true);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setTextZoom(100);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            s.setSafeBrowsingEnabled(false);
        }
        WebView.setWebContentsDebuggingEnabled(true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                // 游戏内不打开任何外部链接
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient());

        // JS 桥：退出 / 回到主菜单 / 手动检查更新 / 当前版本
        web.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void exitApp() {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (web != null) web.loadUrl("about:blank");
                        finish();
                    }
                });
            }

            /** 游戏回到主菜单时通知壳：若有已就绪的新版，立即切换（无需重启） */
            @JavascriptInterface
            public void notifyAtMenu() {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (pendingVersion != null) applyPendingUpdate();
                    }
                });
            }

            /** 设置页「检查更新」按钮：立即检查，发现新版直接下载并生效 */
            @JavascriptInterface
            public void checkUpdateNow() {
                if (offlineBuild) { Toast.makeText(MainActivity.this, "当前为离线渠道包，请在应用商店获取更新", Toast.LENGTH_SHORT).show(); return; }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        startUpdateCheck(true);
                    }
                });
            }

            /** 当前实际运行的版本号（排查用） */
            @JavascriptInterface
            public String appVersion() {
                return playingVersion;
            }

            /** 热更诊断信息（当前版本 / 待生效版本 / 最近一次检查结果，排查用） */
            @JavascriptInterface
            public String updateDiag() {
                return "playing=" + playingVersion + "; pending=" + pendingVersion + "; " + lastDiag;
            }

            /** 通用文本复制到系统剪贴板（file:// 页面下最稳，避免假成功） */
            @JavascriptInterface
            public void copyText(final String text) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            if (text == null || text.length() == 0) return;
                            android.content.ClipboardManager cm =
                                    (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                            if (cm != null) {
                                cm.setPrimaryClip(android.content.ClipData.newPlainText("copy", text));
                            }
                        } catch (Exception ignored) { /* 剪贴板不可用时由网页侧提示手动复制 */ }
                    }
                });
            }
        }, "Android");

        try {
            String[] webFiles = getAssets().list("web");
            offlineBuild = webFiles != null && java.util.Arrays.asList(webFiles).contains("offline.txt");
        } catch (Exception ignored) { }
        if (offlineBuild) playingVersion = innerVersion();

        if (savedInstanceState == null) {
            // 秒开策略：私有目录已有更新版本 → 用缓存；否则用内置
            migrateLegacyCache();
            cleanupPartFiles();
            File cached = latestPlayableCache();
            String inner = innerVersion();
            if (cached != null) {
                playingVersion = versionOf(cached);
                web.loadUrl("file://" + cached.getAbsolutePath());
            } else {
                playingVersion = inner;
                web.loadUrl(GAME_URL);
            }
            startUpdateCheck(false);
        } else {
            if (playingVersion == null || playingVersion.isEmpty()) playingVersion = innerVersion();
            web.restoreState(savedInstanceState);
        }
        applyImmersive();
    }

    // ============================================================
    // 热更新
    // ============================================================

    /** 读内置版本号（打包时 build.sh 从源码提取写入 assets/web/version.txt） */
    private String innerVersion() {
        try {
            InputStream in = getAssets().open("web/version.txt");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[256];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
            return out.toString("UTF-8").trim();
        } catch (Exception e) {
            return "";
        }
    }

    private String versionOf(File f) {
        String name = f.getName();
        if (name.startsWith("game-") && name.endsWith(".html")) {
            String v = name.substring(5, name.length() - 5);
            if (v.matches("[0-9][0-9A-Za-z.]*")) return v;
        }
        return "";
    }

    /** 热更包私有持久目录（Files 目录不会被系统当缓存清理） */
    private File hotDir() {
        File d = new File(getFilesDir(), HOT_DIR);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private File hotFile(String ver) {
        return new File(hotDir(), "game-" + ver + ".html");
    }

    private List<String> cachedVersions() {
        List<String> vers = new ArrayList<>();
        File[] files = hotDir().listFiles();
        if (files != null) {
            for (File f : files) {
                String v = versionOf(f);
                if (!v.isEmpty()) vers.add(v);
            }
        }
        return vers;
    }

    /** 私有目录里可玩的最新版本文件（不存在或损坏则返回 null；损坏缓存顺手删除） */
    private File latestPlayableCache() {
        List<String> vers = cachedVersions();
        if (vers.isEmpty()) return null;
        Collections.sort(vers, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return compareVersions(a, b);
            }
        });
        String inner = innerVersion();
        for (int i = vers.size() - 1; i >= 0; i--) {
            String v = vers.get(i);
            if (compareVersions(v, inner) < 0) break;
            File f = hotFile(v);
            if (looksLikeGame(f, v)) return f;
            f.delete(); // 损坏缓存：清掉后回退更旧缓存或内置版
        }
        return null;
    }

    /** 旧壳把热更包放在 cacheDir（会被系统清缓存清掉），首次启动一次性迁移到私有目录 */
    private void migrateLegacyCache() {
        try {
            File[] legacy = getCacheDir().listFiles();
            if (legacy == null) return;
            for (int i = 0; i < legacy.length; i++) {
                File f = legacy[i];
                String v = versionOf(f);
                if (v.isEmpty()) continue;
                try {
                    File target = hotFile(v);
                    if (!target.exists() && looksLikeGame(f, v)) {
                        if (!f.renameTo(target)) copyFile(f, target);
                    }
                } catch (Exception ignored) {
                }
                try { f.delete(); } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void copyFile(File src, File dst) {
        FileInputStream in = null;
        FileOutputStream out = null;
        try {
            in = new FileInputStream(src);
            out = new FileOutputStream(dst);
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
        } catch (Exception ignored) {
        } finally {
            if (in != null) { try { in.close(); } catch (Exception ignored) { } }
            if (out != null) { try { out.close(); } catch (Exception ignored) { } }
        }
    }

    /** 清掉上次中断下载残留的 .part 文件 */
    private void cleanupPartFiles() {
        try {
            File[] files = hotDir().listFiles();
            if (files == null) return;
            for (int i = 0; i < files.length; i++) {
                if (files[i].getName().endsWith(".part")) files[i].delete();
            }
        } catch (Exception ignored) {
        }
    }

    /** 版本号分段数值比较：1.3.10 > 1.3.9；异常文本按 0 处理 */
    private int compareVersions(String a, String b) {
        int[] pa = parseVer(a), pb = parseVer(b);
        for (int i = 0; i < 4; i++) {
            if (pa[i] != pb[i]) return pa[i] < pb[i] ? -1 : 1;
        }
        return 0;
    }

    private int[] parseVer(String v) {
        int[] out = new int[4];
        if (v == null) return out;
        Matcher m = Pattern.compile("(\\d+)").matcher(v);
        int i = 0;
        while (m.find() && i < 4) out[i++] = Integer.parseInt(m.group(1));
        return out;
    }

    private void toast(final String msg) {
        try {
            Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show();
        } catch (Exception ignored) {
        }
    }

    /** 把状态文字回传给页面（设置页显示「已是最新 / 正在下载 / 已更新」） */
    private void notifyStatus(String msg) {
        if (web == null || msg == null) return;
        try {
            String js = msg.replace("\\", "\\\\").replace("'", "\\'").replace("\n", " ");
            web.evaluateJavascript(
                    "(function(){try{window.__game&&window.__game.onUpdateStatus&&window.__game.onUpdateStatus('"
                            + js + "')}catch(e){}})()", null);
        } catch (Exception ignored) {
        }
    }

    /** 后台检查更新：拉清单 → 比对版本 → 必要时下载校验 → 提示/切换；任何失败静默跳过 */
    private void startUpdateCheck(final boolean manual) {
        if (offlineBuild) { lastDiag = "离线试玩包（无热更）"; return; }
        synchronized (checkLock) {
            if (checking) {
                if (manual) toast("正在检查更新…");
                return;
            }
            checking = true;
        }
        lastCheckAt = System.currentTimeMillis();
        final String baseVer = playingVersion;
        if (manual) notifyStatus("正在检查更新…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                Outcome out;
                try {
                    out = checkOnce(baseVer);
                } catch (Throwable t) {
                    out = new Outcome(OUTCOME_ERROR, baseVer);
                }
                final Outcome fo = out;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        synchronized (checkLock) {
                            checking = false;
                        }
                        handleOutcome(fo, baseVer, manual);
                    }
                });
            }
        }, "app-hotupdate").start();
    }

    /** 阻塞式检查：拉全部清单取最高版本、比版本、必要时下载；返回结果（在后台线程执行） */
    private Outcome checkOnce(String baseVer) {
        ManifestInfo best = fetchBestManifest();
        if (best == null) {
            lastDiag = "全部 " + MANIFEST_URLS.length + " 个清单源均超时/失败";
            return new Outcome(OUTCOME_ERROR, baseVer);
        }
        String remote = best.version;
        lastDiag = "清单源 #" + (best.sourceIndex + 1) + " 最高版本 v" + remote + "（本地 v" + baseVer + "）";
        if (compareVersions(remote, baseVer) <= 0) return new Outcome(OUTCOME_UPTODATE, baseVer);
        File target = hotFile(remote);
        boolean ok = target.exists() && looksLikeGame(target, remote, best.sha256);
        if (!ok) {
            if (target.exists()) target.delete();
            ok = downloadGame(best.sourceIndex, best.url, target, remote, best.sha256);
        }
        if (!ok) {
            lastDiag += "；镜像下载全部失败或校验不通过";
            return new Outcome(OUTCOME_ERROR, baseVer);
        }
        pruneOldCaches(remote);
        lastDiag += "；下载并校验通过";
        return new Outcome(OUTCOME_READY, remote);
    }

    /** 在 UI 线程处理检查结果 */
    private void handleOutcome(Outcome out, String baseVer, boolean manual) {
        if (out.kind == OUTCOME_UPTODATE) {
            if (manual) {
                toast("已是最新版本 v" + baseVer);
                notifyStatus("已是最新版本 v" + baseVer);
            }
            return;
        }
        if (out.kind == OUTCOME_ERROR) {
            if (manual) {
                toast("检查更新失败：" + lastDiag);
                notifyStatus("检查更新失败（" + lastDiag + "）");
            }
            return;
        }
        // READY：新版已下载并校验通过
        pendingVersion = out.version;
        if (manual) {
            // 玩家主动点的「检查更新」：直接切换生效
            applyPendingUpdate();
            return;
        }
        // 自动检查：正停在主菜单就立即切换，否则等玩家回到主菜单（notifyAtMenu）
        if (web == null) return;
        try {
            web.evaluateJavascript(
                    "(function(){try{var s=window.__game&&window.__game.state&&window.__game.state();return s&&s.scene==='Menu'?'1':'0'}catch(e){return '0'}})()",
                    new ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String value) {
                            boolean atMenu = value != null && value.contains("1");
                            if (atMenu) {
                                applyPendingUpdate();
                            } else {
                                String v = pendingVersion;
                                if (v == null) return;
                                toast("新版本 v" + v + " 已就绪，回到主菜单自动生效（存档保留）");
                                notifyStatus("新版本 v" + v + " 已就绪，回主菜单自动生效");
                            }
                        }
                    });
        } catch (Exception ignored) {
        }
    }

    /** 立即切到待生效的新版本（保持同一 file:// origin，localStorage 存档保留） */
    private void applyPendingUpdate() {
        if (web == null) return;
        final String v = pendingVersion;
        if (v == null) return;
        File f = hotFile(v);
        if (!f.exists() || !looksLikeGame(f, v)) {
            pendingVersion = null;
            return;
        }
        pendingVersion = null;
        playingVersion = v;
        try {
            web.loadUrl("file://" + f.getAbsolutePath());
        } catch (Exception ignored) {
            return;
        }
        toast("已热更新到 v" + v + "（存档保留）");
        notifyStatus("已更新到 v" + v);
    }

    /**
     * 拉版本清单：国内镜像优先 + 时间戳破 CDN 缓存，取版本号最高的一份。
     * 关键修复：不再「第一个成功即用」——jsDelivr @main 的清单可能缓存数日（曾卡在 v3.7.0），
     * 一旦主源超时就误判「已是最新」而静默停更；多源取最高版本可让陈旧镜像永远无法拖累更新。
     */
    private ManifestInfo fetchBestManifest() {
        ManifestInfo best = null;
        long stamp = System.currentTimeMillis();
        for (int i = 0; i < MANIFEST_URLS.length; i++) {
            String body = httpGet(addStamp(MANIFEST_URLS[i], stamp), 4096);
            if (body == null) continue;
            Matcher vm = Pattern.compile("\"v\"\\s*:\\s*\"([0-9][0-9a-zA-Z.]*)\"").matcher(body);
            Matcher um = Pattern.compile("\"url\"\\s*:\\s*\"(https://[^\"]+)\"").matcher(body);
            if (!vm.find() || !um.find()) continue;
            Matcher sm = Pattern.compile("\"sha256\"\\s*:\\s*\"([0-9a-fA-F]{64})\"").matcher(body);
            String sha = sm.find() ? sm.group(1) : null;
            ManifestInfo cur = new ManifestInfo(vm.group(1), um.group(1), sha, i);
            if (best == null || compareVersions(cur.version, best.version) > 0
                    || (compareVersions(cur.version, best.version) == 0 && best.sha256 == null && sha != null)) best = cur;
        }
        return best;
    }

    private String addStamp(String url, long stamp) {
        return url + (url.indexOf('?') >= 0 ? "&" : "?") + "t=" + stamp;
    }

    /** 下载源候选：命中清单的同 host 镜像优先，再按「国内直连 → 国外官方」顺序铺开全部镜像 */
    private String[] candidateGameUrls(int sourceIndex, String manifestUrl) {
        List<String> urls = new ArrayList<>();
        if (sourceIndex >= 0 && sourceIndex < MANIFEST_URLS.length) {
            String host = null;
            try { host = new URL(MANIFEST_URLS[sourceIndex]).getHost(); } catch (Exception ignored) { }
            if (host != null) {
                for (int i = 0; i < GAME_URL_TEMPLATES.length; i++) {
                    if (GAME_URL_TEMPLATES[i].contains("://" + host + "/") && !urls.contains(GAME_URL_TEMPLATES[i])) {
                        urls.add(GAME_URL_TEMPLATES[i]);
                    }
                }
            }
        }
        for (int i = 0; i < GAME_URL_TEMPLATES.length; i++) {
            if (!urls.contains(GAME_URL_TEMPLATES[i])) urls.add(GAME_URL_TEMPLATES[i]);
        }
        if (manifestUrl != null && manifestUrl.endsWith(".html") && !urls.contains(manifestUrl)) urls.add(manifestUrl);
        return urls.toArray(new String[0]);
    }

    /** 依次尝试各下载源：下载到 .part → 校验内容（大小 + 入口标记 + 版本号 + sha256）→ 原子改名 */
    private boolean downloadGame(int sourceIndex, String manifestUrl, File target, String version, String sha256) {
        String[] urls = candidateGameUrls(sourceIndex, manifestUrl);
        long stamp = System.currentTimeMillis();
        for (int i = 0; i < urls.length; i++) {
            File tmp = downloadToTemp(addStamp(urls[i], stamp), target);
            if (tmp == null) continue;
            if (looksLikeGame(tmp, version, sha256)) {
                if (target.exists()) target.delete();
                if (tmp.renameTo(target)) return true;
            }
            tmp.delete();
        }
        return false;
    }

    /** 下载到 target.part（不覆盖正式文件），成功返回临时文件，失败返回 null */
    private File downloadToTemp(String url, File target) {
        HttpURLConnection conn = null;
        FileOutputStream fos = null;
        InputStream in = null;
        File tmp = new File(target.getAbsolutePath() + ".part");
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(DOWNLOAD_CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(DOWNLOAD_READ_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("Cache-Control", "no-cache");
            if (conn.getResponseCode() != 200) return null;
            long len = conn.getContentLengthLong();
            if (len > MAX_GAME_BYTES || (len > 0 && len < MIN_GAME_BYTES)) return null;
            in = conn.getInputStream();
            fos = new FileOutputStream(tmp);
            byte[] buf = new byte[8192];
            int n;
            long total = 0;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > MAX_GAME_BYTES) return null;
                fos.write(buf, 0, n);
            }
            fos.flush();
            fos.close();
            fos = null;
            in.close();
            in = null;
            if (total < MIN_GAME_BYTES) return null;
            return tmp;
        } catch (Exception e) {
            return null;
        } finally {
            if (fos != null) { try { fos.close(); } catch (Exception ignored) { } }
            if (in != null) { try { in.close(); } catch (Exception ignored) { } }
            if (conn != null) conn.disconnect();
        }
    }

    /** 下载内容校验：大小区间 + 含入口标记 + 含目标版本号，杜绝把 404/错误页/旧缓存页当新版启用 */
    private boolean looksLikeGame(File f, String expectVersion) {
        return looksLikeGame(f, expectVersion, null);
    }

    /** 下载内容校验（带 sha256）：清单声明哈希时严格比对，防第三方镜像注入/篡改/截断 */
    private boolean looksLikeGame(File f, String expectVersion, String expectSha256) {
        if (f == null || !f.exists()) return false;
        long len = f.length();
        if (len < MIN_GAME_BYTES || len > MAX_GAME_BYTES) return false;
        FileInputStream in = null;
        try {
            in = new FileInputStream(f);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            int n;
            long total = 0;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > MAX_GAME_BYTES) return false;
                out.write(buf, 0, n);
            }
            byte[] all = out.toByteArray();
            String s = new String(all, "UTF-8");
            if (!(s.contains("__game") && s.contains("<html"))) return false;
            if (expectVersion != null && !expectVersion.isEmpty() && !s.contains(expectVersion)) return false;
            if (expectSha256 != null && expectSha256.length() == 64
                    && !sha256Hex(all).equalsIgnoreCase(expectSha256)) return false;
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            if (in != null) { try { in.close(); } catch (Exception ignored) { } }
        }
    }

    private String sha256Hex(byte[] data) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
        char[] hex = "0123456789abcdef".toCharArray();
        StringBuilder sb = new StringBuilder(digest.length * 2);
        for (int i = 0; i < digest.length; i++) {
            sb.append(hex[(digest[i] >> 4) & 0xf]).append(hex[digest[i] & 0xf]);
        }
        return sb.toString();
    }

    private String httpGet(String url, int limit) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("Cache-Control", "no-cache");
            if (conn.getResponseCode() != 200) return null;
            InputStream in = conn.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[512];
            int n, total = 0;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > limit) return null;
                out.write(buf, 0, n);
            }
            in.close();
            return out.toString("UTF-8");
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** 只保留最新 KEEP_CACHED_VERSIONS 份缓存 */
    private void pruneOldCaches(String keepVer) {
        List<String> vers = cachedVersions();
        Collections.sort(vers, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return compareVersions(a, b);
            }
        });
        while (vers.size() > KEEP_CACHED_VERSIONS) {
            String old = vers.remove(0);
            if (!old.equals(keepVer)) hotFile(old).delete();
        }
    }

    // ============================================================
    // 生命周期 / 壳行为
    // ============================================================

    private void applyImmersive() {
        Window w = getWindow();
        View decor = w.getDecorView();
        decor.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyImmersive();
    }

    private void callGame(String js) {
        if (web == null) return;
        try {
            web.evaluateJavascript("(function(){try{(" + js + ")}catch(e){}})()", null);
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onPause() {
        // 切后台：交给页面自动暂停 + 挂起音频
        callGame("window.__game&&window.__game.onPause&&window.__game.onPause()");
        if (web != null) web.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyImmersive();
        if (web != null) web.onResume();
        callGame("window.__game&&window.__game.onResume&&window.__game.onResume()");
        // 每次回到前台都补查一次（节流 15s）：解决「退后台多次仍收不到更新」的问题
        long now = System.currentTimeMillis();
        if (now - lastCheckAt >= RESUME_CHECK_MIN_INTERVAL_MS) startUpdateCheck(false);
    }

    @Override
    public void onBackPressed() {
        // 返回键只交给游戏处理（战斗内 = 暂停/继续），不直接退出，避免误触丢失进度
        callGame("window.__game&&window.__game.onBack&&window.__game.onBack()");
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (web != null) web.saveState(outState);
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.loadUrl("about:blank");
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
