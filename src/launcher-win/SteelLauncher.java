import javax.imageio.ImageIO;
import javax.net.ssl.*;
import javax.swing.*;
import javax.swing.event.*;
import javax.swing.plaf.basic.BasicPasswordFieldUI;
import javax.swing.plaf.basic.BasicTextFieldUI;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.cert.X509Certificate;
import java.security.MessageDigest;
import java.util.zip.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.regex.*;

/**
 * 钢铁战役 Windows 启动器（Java Swing，无外部依赖；由 启动钢铁战役.bat 用内置 JRE 启动）。
 * 只负责：启动游戏（调用同目录 launch.ps1）、检查更新、在线人数、GZL 账号登录/多账号切换/游戏免登录、
 * 设置（内存/全屏/分辨率/自动更新）、更新日志。
 */
public class SteelLauncher {
    static final String API = "https://frp-net.com:13522";
    static final String SITE = "https://frp-net.com:13522/battle-of-steel.html";
    static final String ACCOUNT = "https://frp-net.com:13522/account.html";
    static final String LOGIN_PATH = "/api/auth/launcher/login";
    static final String ACCOUNT_FILE_NAME = "launcher-accounts.json";
    static final String SESSION_FILE_NAME = "steel_launcher_session.json";
    static final String SEP_GAME_URL = "https://www.modelscope.cn/datasets/Seavont/battleofsteel/resolve/master/BattleOfSteel-game-win-v1.3.23.zip";
    static final String SEP_GAME_SHA = "f0ffe68bba6618deaecdf93af69239f21dacb698b9627a9155be5c5ac716bc90";

    public static void main(String[] args) throws Exception {
        String snap = null, dialogSnap = null; int page = 0;
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--snapshot") && i + 1 < args.length) snap = args[++i];
            else if (args[i].equals("--account-dialog-snapshot") && i + 1 < args.length) dialogSnap = args[++i];
            else if (args[i].equals("--page") && i + 1 < args.length) {
                String p = args[++i];
                page = p.equals("settings") ? 1 : (p.equals("updates") ? 2 : 0);
            }
        }
        if (dialogSnap != null) {
            // 账号弹窗离线快照（不创建 JDialog / 不显示窗口 / 不读写账号或 session 文件）
            System.setProperty("java.awt.headless", "true");
            LauncherPanel panel = new LauncherPanel(null, true);
            LauncherPanel.AccountPanel ap = new LauncherPanel.AccountPanel(panel, null);
            ap.setSize(LauncherPanel.AccountPanel.W, LauncherPanel.AccountPanel.H);
            ap.doLayout();
            ap.snapshot(dialogSnap);
            return;
        }
        if (snap != null) {
            System.setProperty("java.awt.headless", "true");
            LauncherPanel panel = new LauncherPanel(null, true);
            panel.page = page;
            panel.setSize(1120, 700);
            panel.doLayout();
            panel.snapshot(snap);
            return;
        }
        UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        SwingUtilities.invokeLater(() -> {
            if ("1".equals(System.getenv("STEEL_LAUNCHER_HIDDEN"))) {
                LauncherPanel p = new LauncherPanel(null, false); p.setSize(1120, 700); p.doLayout();
            } else {
                LauncherFrame f = new LauncherFrame();
                f.setVisible(true);
            }
        });
    }

    static String readFile(Path p) { try { return Files.readString(p, StandardCharsets.UTF_8); } catch (Exception e) { return ""; } }
    static void writeFile(Path p, String s) { try { Files.createDirectories(p.getParent()); Files.writeString(p, s, StandardCharsets.UTF_8); } catch (Exception ignored) {} }
    static String trim(String s) { return s == null ? "" : s.trim(); }

    // ==================== 账号 / 登录 / 会话 基础设施 ====================
    // 说明：内置 JRE 无 gson；登录响应与账号存储都用轻量 JSON 文本处理（不存密码、不显示完整 token）。
    // 测试钩子（默认均不生效）：
    //   STEEL_TEST_API          替换 API 基地址（如 http://127.0.0.1:18922）
    //   STEEL_TEST_ACCOUNT_FILE 指向测试账号文件（默认 %LOCALAPPDATA%\GZL\launcher-accounts.json）
    //   STEEL_TEST_LOCALAPPDATA 替换 LOCALAPPDATA（隔离测试数据目录）
    //   STEEL_TEST_GAME_DIR     指定游戏目录（优先于默认目录）
    static String apiBase() {
        String v = trim(System.getenv("STEEL_TEST_API"));
        return v.isEmpty() ? API : (v.endsWith("/") ? v.substring(0, v.length() - 1) : v);
    }

    /** 账号唯一 id：email 小写优先，否则 username 小写。 */
    static String accountId(String username, String email) {
        String e = trim(email).toLowerCase(Locale.ROOT);
        if (!e.isEmpty()) return e;
        return trim(username).toLowerCase(Locale.ROOT);
    }

    /** 服务端 expiresAt 约定为 unix 秒；若误传毫秒则归一化为秒。 */
    static long normalizeExpiry(long v) {
        if (v > 100_000_000_000L) v = v / 1000L;
        return v < 0 ? 0 : v;
    }

    static class Account {
        String id = "", username = "", email = "", token = "";
        long expiresAt = 0;
        boolean expired() { return expiresAt > 0 && expiresAt * 1000L <= System.currentTimeMillis(); }
    }

    static class LoginResult {
        boolean ok = false;
        String token = "", username = "", email = "", error = "";
        long expiresAt = 0;
    }

    static class HttpResult {
        final int code; final String body;
        HttpResult(int code, String body) { this.code = code; this.body = body == null ? "" : body; }
    }

    static String jsonEscape(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                case '\b': b.append("\\b"); break;
                case '\f': b.append("\\f"); break;
                default:
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c)); else b.append(c);
            }
        }
        return b.toString();
    }

    /** 反转义 JSON 字符串内容（支持 \\" \\\\ \\/ \\n \\r \\t \\b \\f \\uXXXX；中文按 UTF-8 原样保留）。 */
    static String unescapeJson(String s) {
        if (s == null) return "";
        if (s.indexOf('\\') < 0) return s;
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\' || i + 1 >= s.length()) { b.append(c); continue; }
            char e = s.charAt(++i);
            switch (e) {
                case 'n': b.append('\n'); break;
                case 'r': b.append('\r'); break;
                case 't': b.append('\t'); break;
                case 'b': b.append('\b'); break;
                case 'f': b.append('\f'); break;
                case '"': b.append('"'); break;
                case '\\': b.append('\\'); break;
                case '/': b.append('/'); break;
                case 'u':
                    if (i + 4 < s.length()) {
                        try { b.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16)); i += 4; }
                        catch (Exception ex) { b.append("\\u"); }
                    } else b.append("\\u");
                    break;
                default: b.append(e);
            }
        }
        return b.toString();
    }

    /** 兼容原有正则取 JSON 字符串字段的方式，并做完整反转义（中文/引号/换行等）。 */
    static String jstr(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").matcher(json);
        if (m.find()) return unescapeJson(m.group(1));
        return "";
    }

    static long jlong(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(-?\\d+)").matcher(json);
        if (!m.find()) return 0L;
        try { return Long.parseLong(m.group(1)); } catch (Exception e) { return 0L; }
    }

    static boolean jbool(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(true|false)").matcher(json);
        return m.find() && Boolean.parseBoolean(m.group(1));
    }

    /** 从 {"key":[{...},{...}]} 中安全切出顶层对象文本（正确处理字符串内的括号/转义）。 */
    static List<String> jsonObjectArray(String json, String key) {
        List<String> out = new ArrayList<>();
        if (json == null) return out;
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\\[").matcher(json);
        if (!m.find()) return out;
        int depth = 0, start = -1;
        boolean inStr = false, esc = false;
        for (int i = m.end(); i < json.length(); i++) {
            char c = json.charAt(i);
            if (inStr) {
                if (esc) esc = false;
                else if (c == '\\') esc = true;
                else if (c == '"') inStr = false;
                continue;
            }
            if (c == '"') { inStr = true; continue; }
            if (c == '{') { if (depth == 0) start = i; depth++; }
            else if (c == '}') {
                if (depth > 0) {
                    depth--;
                    if (depth == 0 && start >= 0) { out.add(json.substring(start, i + 1)); start = -1; }
                }
            } else if (c == ']' && depth == 0) break;
        }
        return out;
    }

    static LoginResult parseLoginResponse(String body) {
        LoginResult r = new LoginResult();
        String s = body == null ? "" : body;
        r.ok = jbool(s, "ok");
        r.token = jstr(s, "token");
        r.username = jstr(s, "username");
        r.email = jstr(s, "email");
        r.error = jstr(s, "error");
        r.expiresAt = normalizeExpiry(jlong(s, "expiresAt"));
        return r;
    }

    static HttpURLConnection openConnection(String urlStr) throws Exception {
        URL url = new URL(urlStr);
        if ("https".equalsIgnoreCase(url.getProtocol())) {
            SSLContext sc = SSLContext.getInstance("TLS");
            sc.init(null, new TrustManager[]{new X509TrustManager() {
                public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                public void checkClientTrusted(X509Certificate[] ch, String a) {}
                public void checkServerTrusted(X509Certificate[] ch, String a) {}
            }}, new java.security.SecureRandom());
            HttpsURLConnection hc = (HttpsURLConnection) url.openConnection();
            hc.setSSLSocketFactory(sc.getSocketFactory());
            hc.setHostnameVerifier((h, s) -> true);
            return hc;
        }
        return (HttpURLConnection) url.openConnection();
    }

    static String readAll(InputStream in) throws IOException {
        if (in == null) return "";
        try (InputStream i = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] b = new byte[4096]; int n;
            while ((n = i.read(b)) > 0) out.write(b, 0, n);
            return out.toString(StandardCharsets.UTF_8);
        }
    }

    /** POST JSON；不跟随重定向（避免密码被转发到其它主机），4xx/5xx 也返回响应体供展示 error。 */
    static HttpResult httpPostJson(String urlStr, String body) throws Exception {
        HttpURLConnection conn = openConnection(urlStr);
        conn.setRequestMethod("POST");
        conn.setInstanceFollowRedirects(false);
        conn.setDoOutput(true);
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(12000);
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("User-Agent", "SteelLauncher-Win/1.0");
        byte[] data = body.getBytes(StandardCharsets.UTF_8);
        conn.setFixedLengthStreamingMode(data.length);
        try (OutputStream out = conn.getOutputStream()) { out.write(data); }
        int code = conn.getResponseCode();
        String resp = code >= 400 ? readAll(conn.getErrorStream()) : readAll(conn.getInputStream());
        conn.disconnect();
        return new HttpResult(code, resp);
    }

    /** 账号文件只允许当前用户读写（Windows 上忽略 chmod）。 */
    static boolean writePrivate(Path p, String s) {
        try {
            if (p.getParent() != null) Files.createDirectories(p.getParent());
            Files.writeString(p, s, StandardCharsets.UTF_8);
            try { Files.setPosixFilePermissions(p, PosixFilePermissions.fromString("rw-------")); } catch (Exception ignored) {}
            return true;
        } catch (Exception e) { return false; }
    }

    static String ellipsis(Graphics2D g, String s, int maxW) {
        if (s == null) s = "";
        FontMetrics fm = g.getFontMetrics();
        if (fm.stringWidth(s) <= maxW) return s;
        String e = "…"; int ew = fm.stringWidth(e);
        if (maxW <= ew) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (fm.stringWidth(b.toString() + s.charAt(i)) + ew > maxW) break;
            b.append(s.charAt(i));
        }
        return b + e;
    }

    static class LauncherFrame extends JFrame {
        final LauncherPanel panel;
        LauncherFrame() {
            super("钢铁战役启动器");
            setUndecorated(true);
            setBackground(new Color(6, 9, 13));
            panel = new LauncherPanel(this, false);
            setContentPane(panel);
            setSize(1120, 700);
            setLocationRelativeTo(null);
            setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
            addWindowListener(new WindowAdapter() { public void windowClosing(WindowEvent e) { System.exit(0); } });
            // 拖动窗口
            MouseAdapter drag = new MouseAdapter() {
                Point start; Point origin;
                public void mousePressed(MouseEvent e) { if (e.getY() <= 44) { start = e.getLocationOnScreen(); origin = getLocation(); } }
                public void mouseDragged(MouseEvent e) { if (start != null) setLocation(origin.x + e.getXOnScreen() - start.x, origin.y + e.getYOnScreen() - start.y); }
                public void mouseReleased(MouseEvent e) { start = null; }
            };
            panel.addMouseListener(drag); panel.addMouseMotionListener(drag);
        }
    }

    static class LauncherPanel extends JPanel {
        final LauncherFrame frame; final boolean snapshot;
        Path gameDir;
        int page = 0;
        long t0 = System.currentTimeMillis();
        int mouseX = -1, mouseY = -1;
        boolean hover;
        String localVersion = "1.3.23", localHash = "";
        // ---- 账号状态（当前账号 + 已保存账号；密码永不落盘） ----
        final List<Account> accounts = new ArrayList<>();
        String currentId = "";                 // email 小写或 username 小写
        volatile boolean accountBusy = false;  // 登录请求进行中（禁用按钮并显示“正在登录…”）
        String accountError = "", accountNotice = ""; // 账号弹窗内错误 / 提示
        AccountDialog accountDialog;           // 当前打开的账号弹窗（无则为 null）
        String remoteVersion = "", remoteHash = "", remoteNotes = "", remoteDownload = "";
        String updatePhase = "idle"; // idle/checking/latest/available/failed
        Integer onlineCount = null; List<String> onlineNames = new ArrayList<>();
        String status = "准备就绪"; boolean isRunning = false; String lastError = null;
        int memoryGB = 8; boolean fullscreen = true, autoCheck = true; String resolution = "";
        String renderMode = "dx12"; // opengl / dx11 / dx12 (APIRender)
        List<String> resolutions = new ArrayList<>();
        String[] logs = new String[0]; final List<String> logBuf = new ArrayList<>();
        Process proc; Thread reader; ProcessBuilder pb;
        String toast = ""; long toastAt = 0;
        boolean showLogs = false;
        boolean separated = false; Path launcherDir; volatile boolean dlRunning = false; volatile String dlStatus = ""; volatile double dlProgress = 0;
        Rectangle rGameDir = new Rectangle();
        final ExecutorService pool = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "steel-net"); t.setDaemon(true); return t; });
        javax.swing.Timer timer;
        // hit rects
        Rectangle rLaunch = new Rectangle(), rCheck = new Rectangle(), rStop = new Rectangle();
        Rectangle[] rNav = new Rectangle[3];
        Rectangle rLogClose = new Rectangle(), rLogOpen = new Rectangle();
        Rectangle rMemMinus = new Rectangle(), rMemPlus = new Rectangle();
        Rectangle rFs = new Rectangle(), rAuto = new Rectangle(), rResPrev = new Rectangle(), rResNext = new Rectangle();
        Rectangle rRenderGL = new Rectangle(), rRenderDX11 = new Rectangle(), rRenderDX12 = new Rectangle();
        Rectangle rCheck2 = new Rectangle(), rDownload = new Rectangle(), rSite = new Rectangle(), rAccount = new Rectangle();
        Rectangle rAccountCard = new Rectangle(14, 550, 186, 78); // 左下账号卡片（点击打开账号弹窗）
        Rectangle rClose = new Rectangle(14, 14, 12, 12), rMin = new Rectangle(34, 14, 12, 12);
        Rectangle[] rNotes = new Rectangle[4];

        LauncherPanel(LauncherFrame frame, boolean snapshot) {
            this.frame = frame; this.snapshot = snapshot;
            setPreferredSize(new Dimension(1120, 700));
            gameDir = locateGameDir();
            loadConfig();
            if (snapshot) mockSnapshotAccounts(); else loadAccounts();
            buildResolutions();
            refreshLocal();
            MouseAdapter ma = new MouseAdapter() {
                public void mouseMoved(MouseEvent e) { mouseX = e.getX(); mouseY = e.getY(); repaint(); }
                public void mouseExited(MouseEvent e) { mouseX = -1; mouseY = -1; repaint(); }
                public void mousePressed(MouseEvent e) {
                    if (e.getButton() == MouseEvent.BUTTON1) { mouseX = e.getX(); mouseY = e.getY(); click(e.getX(), e.getY()); }
                }
            };
            addMouseListener(ma); addMouseMotionListener(ma);
            if (!snapshot) {
                // 启动时同步：已登录则把当前账号写入游戏 session；未登录则删除游戏目录里的残留 session（避免自动登录旧号）
                syncSessionFile();
                if ("1".equals(System.getenv("STEEL_AUTO_DOWNLOAD"))) { new javax.swing.Timer(900, e -> { ((javax.swing.Timer) e.getSource()).stop(); downloadGame(); }).start(); }
                refreshOnline(); if (autoCheck) checkUpdate(); else updatePhase = "idle";
                timer = new javax.swing.Timer(33, e -> {
                    long now = System.currentTimeMillis();
                    refreshLocalIfChanged();
                    if (!toast.isEmpty() && now - toastAt > 2200) { toast = ""; }
                    repaint();
                });
                timer.start();
            } else {
                // 快照预览数据（账号为 Seavont mock；不读写任何账号/session 文件）
                localVersion = readVersion(); remoteVersion = localVersion; updatePhase = "latest";
                remoteNotes = "移除记分条全部光效与击杀边缘闪光；玩家载具受伤红色光效；热成像开镜降载；远距离射击/AI 区块票据；科技树仅拖拽入队；Windows 版（JAR 本体 + BAT 启动启动器）。";
                onlineCount = 0; memoryGB = 8; fullscreen = true; autoCheck = true;
            }
        }

        /** 快照预览用 mock 账号（不落盘）。 */
        void mockSnapshotAccounts() {
            accounts.clear();
            Account a = new Account();
            a.id = "seavont@qq.com"; a.username = "Seavont"; a.email = "seavont@qq.com"; a.token = "snapshot-mock"; a.expiresAt = 4102444800L;
            accounts.add(a);
            Account b = new Account();
            b.id = "tanker@example.com"; b.username = "Tanker"; b.email = "tanker@example.com"; b.token = "snapshot-mock-2"; b.expiresAt = 4102444800L;
            accounts.add(b);
            currentId = a.id;
        }

        Path localAppData() {
            String la = System.getenv("STEEL_TEST_LOCALAPPDATA");
            if (la == null || la.trim().isEmpty()) la = System.getenv("LOCALAPPDATA");
            Path base = (la != null && !la.isEmpty()) ? Paths.get(la) : Paths.get(System.getProperty("user.home", "."), "AppData", "Local");
            return base.resolve("GZL");
        }
        Path locateGameDir() {
            Path dir = null;
            try {
                Path jar = Paths.get(SteelLauncher.class.getProtectionDomain().getCodeSource().getLocation().toURI());
                dir = Files.isDirectory(jar) ? jar : jar.getParent();
            } catch (Exception ignored) {}
            launcherDir = dir;
            // 测试钩子：显式指定游戏目录（所有模式下均生效）
            String envDir = trim(System.getenv("STEEL_TEST_GAME_DIR"));
            if (!envDir.isEmpty()) return Paths.get(envDir);
            if (dir != null && Files.exists(dir.resolve("separated.txt"))) {
                separated = true;
                Path cfg = localAppData().resolve("launcher-separated.txt");
                if (Files.exists(cfg)) { String p = readFile(cfg).trim(); if (!p.isEmpty()) return Paths.get(p); }
                return localAppData().resolve("BattleOfSteel");
            }
            if (dir != null && Files.exists(dir.resolve("launch.ps1"))) return dir;
            Path cwd = Paths.get("").toAbsolutePath();
            if (Files.exists(cwd.resolve("launch.ps1"))) return cwd;
            Path exe = Paths.get(System.getProperty("user.dir", ".")).toAbsolutePath();
            if (Files.exists(exe.resolve("launch.ps1"))) return exe;
            return cwd;
        }

        String readVersion() {
            try {
                List<String> l = Files.readAllLines(gameDir.resolve("config/steel_client_version.txt"), StandardCharsets.UTF_8);
                if (!l.isEmpty()) return l.get(0).trim();
            } catch (Exception ignored) {}
            return localVersion;
        }
        String readHash() {
            try {
                List<String> l = Files.readAllLines(gameDir.resolve("config/steel_client_version.txt"), StandardCharsets.UTF_8);
                if (l.size() > 1) return l.get(1).trim();
            } catch (Exception ignored) {}
            return localHash;
        }
        void refreshLocal() {
            localVersion = readVersion(); localHash = readHash();
        }
        String lastVer = "", lastHash = "";
        void refreshLocalIfChanged() { if (!snapshot) { String v = readVersion(), h = readHash(); if (!v.equals(lastVer) || !h.equals(lastHash)) { lastVer = v; lastHash = h; refreshLocal(); } } }

        void loadConfig() {
            try {
                String s = readFile(gameDir.resolve("config/launcher.json"));
                if (s.isEmpty()) return;
                memoryGB = 8; fullscreen = true; autoCheck = true;
                Matcher m = Pattern.compile("\"memoryGB\"\\s*:\\s*(\\d+)").matcher(s); if (m.find()) memoryGB = Math.max(4, Math.min(16, Integer.parseInt(m.group(1))));
                m = Pattern.compile("\"fullscreen\"\\s*:\\s*(true|false)").matcher(s); if (m.find()) fullscreen = Boolean.parseBoolean(m.group(1));
                m = Pattern.compile("\"autoCheck\"\\s*:\\s*(true|false)").matcher(s); if (m.find()) autoCheck = Boolean.parseBoolean(m.group(1));
                m = Pattern.compile("\"fullscreenResolution\"\\s*:\\s*\"([^\"]*)\"").matcher(s); if (m.find()) resolution = m.group(1);
                m = Pattern.compile("\"renderMode\"\\s*:\\s*\"([^\"]*)\"").matcher(s); if (m.find()) { String r = m.group(1); if (r.equals("opengl") || r.equals("dx11") || r.equals("dx12")) renderMode = r; }
            } catch (Exception ignored) {}
        }
        void saveConfig() {
            String s = "{\n  \"memoryGB\" : " + memoryGB + ",\n  \"fullscreen\" : " + fullscreen + ",\n  \"autoCheck\" : " + autoCheck + ",\n  \"fullscreenResolution\" : \"" + resolution + "\",\n  \"renderMode\" : \"" + renderMode + "\"\n}";
            writeFile(gameDir.resolve("config/launcher.json"), s);
        }
        void buildResolutions() {
            LinkedHashMap<String, int[]> best = new LinkedHashMap<>();
            try {
                GraphicsDevice dev = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();
                for (DisplayMode dm : dev.getDisplayModes()) {
                    String key = dm.getWidth() + "x" + dm.getHeight();
                    int hz = Math.max(1, dm.getRefreshRate());
                    if (!best.containsKey(key) || best.get(key)[2] < hz) best.put(key, new int[]{dm.getWidth(), dm.getHeight(), hz});
                }
            } catch (Exception ignored) {}
            List<String> list = new ArrayList<>();
            for (int[] v : best.values()) list.add((v[0] + "x" + v[1] + "@" + v[2] + ":24"));
            list.sort((a, b) -> { int pa = Integer.parseInt(a.split("x")[0]) * 10000, pb = Integer.parseInt(b.split("x")[0]) * 10000; return Integer.compare(pb, pa); });
            if (list.isEmpty()) list.add("1920x1080@60:24");
            resolutions = list;
            if (resolution == null || resolution.isEmpty()) resolution = list.get(0);
            else {
                String size = resolution.split("@")[0];
                boolean ok = false; for (String r : list) if (r.equals(resolution)) { ok = true; break; }
                if (!ok) for (String r : list) if (r.startsWith(size + "@")) { resolution = r; break; }
            }
        }
        void applyRenderMode() {
            try {
                Path dir = gameDir.resolve("config/dx12gl"); Files.createDirectories(dir);
                Path p = dir.resolve("config.properties");
                List<String> lines = new ArrayList<>();
                if (Files.exists(p)) lines = new ArrayList<>(Arrays.asList(readFile(p).split("\n", -1)));
                boolean sawEnabled = false, sawApi = false;
                for (int i = 0; i < lines.size(); i++) {
                    if (lines.get(i).startsWith("enabled=")) { lines.set(i, "enabled=true"); sawEnabled = true; }
                    else if (lines.get(i).startsWith("api=")) { lines.set(i, "api=" + renderMode); sawApi = true; }
                }
                if (!sawEnabled) lines.add("enabled=true");
                if (!sawApi) lines.add("api=" + renderMode);
                writeFile(p, String.join("\n", lines));
            } catch (Exception ignored) {}
        }
        void applyOptions() {
            applyRenderMode();
            try {
                Path p = gameDir.resolve("options.txt");
                String txt = readFile(p);
                List<String> lines = new ArrayList<>(Arrays.asList(txt.split("\n", -1)));
                boolean fs = false, rs = false;
                for (int i = 0; i < lines.size(); i++) {
                    if (lines.get(i).startsWith("fullscreen:")) { lines.set(i, "fullscreen:" + (fullscreen ? "true" : "false")); fs = true; }
                    else if (lines.get(i).startsWith("fullscreenResolution:")) { lines.set(i, "fullscreenResolution:" + resolution); rs = true; }
                }
                if (!fs) lines.add("fullscreen:" + (fullscreen ? "true" : "false"));
                if (!rs) lines.add("fullscreenResolution:" + resolution);
                writeFile(p, String.join("\n", lines));
            } catch (Exception ignored) {}
        }

        // ---------- network ----------
        static String httpGet(String url) throws Exception {
            HttpURLConnection conn = openConnection(url); // 沿用 trust-all HTTPS；也兼容本地 HTTP mock
            conn.setConnectTimeout(8000); conn.setReadTimeout(10000);
            conn.setRequestProperty("User-Agent", "SteelLauncher-Win/1.0");
            return readAll(conn.getInputStream());
        }
        void refreshOnline() {
            pool.submit(() -> {
                try {
                    String s = httpGet(apiBase() + "/api/game/online");
                    Matcher m = Pattern.compile("\"count\"\\s*:\\s*(\\d+)").matcher(s);
                    Integer c = m.find() ? Integer.parseInt(m.group(1)) : null;
                    List<String> names = new ArrayList<>();
                    Matcher nm = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]+)\"").matcher(s);
                    while (nm.find()) names.add(nm.group(1));
                    SwingUtilities.invokeLater(() -> { onlineCount = c; onlineNames = names; repaint(); });
                } catch (Exception e) { SwingUtilities.invokeLater(() -> { onlineCount = null; repaint(); }); }
            });
        }
        void checkUpdate() {
            if ("checking".equals(updatePhase)) return;
            refreshLocal();
            updatePhase = "checking"; repaint();
            pool.submit(() -> {
                try {
                    String s = httpGet(apiBase() + "/api/game/client/version");
                    String v = jstr(s, "version"), h = jstr(s, "buildHash"), notes = jstr(s, "notes"), dl = jstr(s, "downloadUrl");
                    if (v.isEmpty()) throw new Exception("bad response");
                    final boolean newer = isNewer(v, localVersion) || (!h.isEmpty() && !h.equals(localHash));
                    SwingUtilities.invokeLater(() -> {
                        remoteVersion = v; remoteHash = h; remoteNotes = notes; remoteDownload = dl.isEmpty() ? SITE + "#download" : dl;
                        updatePhase = newer ? "available" : "latest"; repaint();
                    });
                } catch (Exception e) {
                    SwingUtilities.invokeLater(() -> { updatePhase = "failed"; repaint(); });
                }
            });
        }
        static boolean isNewer(String a, String b) {
            String[] pa = a.split("\\."), pb = b.split("\\.");
            for (int i = 0; i < Math.max(pa.length, pb.length); i++) {
                int x = i < pa.length ? parseInt(pa[i]) : 0, y = i < pb.length ? parseInt(pb[i]) : 0;
                if (x != y) return x > y;
            }
            return false;
        }
        static int parseInt(String s) { try { return Integer.parseInt(s.replaceAll("[^0-9]", "")); } catch (Exception e) { return 0; } }

        // ---------- account / session management ----------
        Path accountFile() {
            String env = trim(System.getenv("STEEL_TEST_ACCOUNT_FILE"));
            if (!env.isEmpty()) return Paths.get(env);
            return localAppData().resolve(ACCOUNT_FILE_NAME);
        }
        Path sessionFile() { return gameDir.resolve("config").resolve(SESSION_FILE_NAME); }
        Path sessionFileIn(Path dir) { return dir.resolve("config").resolve(SESSION_FILE_NAME); }

        Account findAccount(String key) {
            String k = trim(key).toLowerCase(Locale.ROOT);
            if (k.isEmpty()) return null;
            for (Account a : accounts) if (a.id.equals(k)) return a;
            for (Account a : accounts) if (!a.email.isEmpty() && a.email.toLowerCase(Locale.ROOT).equals(k)) return a;
            for (Account a : accounts) if (!a.username.isEmpty() && a.username.toLowerCase(Locale.ROOT).equals(k)) return a;
            return null;
        }
        Account currentAccount() { return findAccount(currentId); }
        boolean isLoggedIn() { return currentAccount() != null; }
        String displayUsername() { Account a = currentAccount(); return a == null ? "未登录" : a.username; }

        /** 读取本地保存的账号（只含 token/username/email/expiresAt；无密码），并恢复当前账号。 */
        void loadAccounts() {
            accounts.clear(); currentId = "";
            String raw = readFile(accountFile());
            if (raw.trim().isEmpty()) return;
            try {
                for (String obj : jsonObjectArray(raw, "accounts")) {
                    Account a = new Account();
                    a.username = trim(jstr(obj, "username"));
                    a.email = trim(jstr(obj, "email"));
                    a.token = jstr(obj, "token");
                    a.expiresAt = normalizeExpiry(jlong(obj, "expiresAt"));
                    if (a.token.isEmpty() || (a.username.isEmpty() && a.email.isEmpty())) continue;
                    a.id = accountId(a.username, a.email);
                    if (a.id.isEmpty()) continue;
                    Account old = findAccount(a.id);
                    if (old != null) accounts.remove(old);
                    accounts.add(a);
                }
                Account cur = findAccount(jstr(raw, "current"));
                // 重启恢复当前账号；token 已过期的当前账号不恢复（保留在已保存列表，需要重新输入密码登录）
                if (cur != null && !cur.expired()) currentId = cur.id;
                else if (cur != null) accountNotice = "上次登录已过期，请重新登录";
            } catch (Exception ignored) {}
        }

        void saveAccounts() {
            StringBuilder sb = new StringBuilder();
            sb.append("{\n  \"current\": \"").append(jsonEscape(currentId)).append("\",\n  \"accounts\": [");
            for (int i = 0; i < accounts.size(); i++) {
                Account a = accounts.get(i);
                sb.append(i == 0 ? "\n" : ",\n");
                sb.append("    {\"id\": \"").append(jsonEscape(a.id))
                        .append("\", \"username\": \"").append(jsonEscape(a.username))
                        .append("\", \"email\": \"").append(jsonEscape(a.email))
                        .append("\", \"token\": \"").append(jsonEscape(a.token))
                        .append("\", \"expiresAt\": ").append(a.expiresAt).append("}");
            }
            sb.append(accounts.isEmpty() ? "]\n}\n" : "\n  ]\n}\n");
            writePrivate(accountFile(), sb.toString());
        }

        /** 登录成功后写入/更新已保存账号：同一 email 或 username 视为同一账号，覆盖旧 token。 */
        void upsertAccount(Account a) {
            accounts.removeIf(b -> (!a.email.isEmpty() && !b.email.isEmpty() && a.email.equalsIgnoreCase(b.email))
                    || (!a.username.isEmpty() && !b.username.isEmpty() && a.username.equalsIgnoreCase(b.username)));
            accounts.add(a);
        }

        // ----- 游戏的免登录 session：<gameDir>/config/steel_launcher_session.json -----
        boolean writeSessionFile() {
            if (snapshot) return true;
            Account a = currentAccount();
            if (a == null) return deleteSessionFile();
            String s = "{\"token\":\"" + jsonEscape(a.token) + "\",\"username\":\"" + jsonEscape(a.username)
                    + "\",\"email\":\"" + jsonEscape(a.email) + "\",\"updatedAt\":" + (System.currentTimeMillis() / 1000L) + "}\n";
            return writePrivate(sessionFile(), s);
        }
        boolean deleteSessionFile() {
            if (snapshot) return true;
            try { Files.deleteIfExists(sessionFile()); return true; } catch (Exception e) { return false; }
        }
        /** 按当前登录状态同步 session：已登录写入当前账号；未登录删除残留文件。 */
        boolean syncSessionFile() {
            if (snapshot) return true;
            return currentAccount() == null ? deleteSessionFile() : writeSessionFile();
        }
        /** 切换游戏目录时清理旧目录的 session，避免旧目录残留自动登录。 */
        void deleteSessionIn(Path dir) {
            if (snapshot || dir == null || dir.equals(gameDir)) return;
            try { Files.deleteIfExists(sessionFileIn(dir)); } catch (Exception ignored) {}
        }

        // ----- 账号弹窗 -----
        void openAccountDialog() {
            if (snapshot || frame == null || GraphicsEnvironment.isHeadless()) return;
            if (accountDialog != null) return;
            accountError = ""; accountNotice = "";
            AccountDialog d = new AccountDialog(this);
            accountDialog = d;
            d.setVisible(true); // 模态；关闭/登录成功后返回
            if (accountDialog == d) accountDialog = null;
            repaint();
        }
        void closeAccountDialog() {
            AccountDialog d = accountDialog;
            accountDialog = null;
            if (d != null) { try { d.dispose(); } catch (Exception ignored) {} }
        }
        void refreshAccountDialog() {
            AccountDialog d = accountDialog;
            if (d != null) d.refresh();
            repaint();
        }
        void setAccountError(String msg) {
            accountError = msg == null ? "" : msg;
            accountNotice = "";
            refreshAccountDialog();
        }

        // ----- 登录 / 切换 / 退出 / 删除 -----
        /** 异步登录：请求期间 accountBusy=true（禁用按钮并显示“正在登录…”），完成后在 EDT 更新状态。 */
        void startLogin(String account, String password) {
            if (accountBusy) return;
            final String accName = trim(account);
            if (accName.isEmpty()) { setAccountError("请输入 GZL 邮箱或用户名"); return; }
            if (password == null || password.isEmpty()) { setAccountError("请输入密码"); return; }
            accountBusy = true; accountError = ""; accountNotice = "";
            refreshAccountDialog();
            final String endpoint = apiBase() + LOGIN_PATH;
            final String reqBody = "{\"account\":\"" + jsonEscape(accName) + "\",\"password\":\"" + jsonEscape(password) + "\"}";
            Thread t = new Thread(() -> {
                Account result = null; String err = null;
                try {
                    HttpResult res = httpPostJson(endpoint, reqBody);
                    LoginResult lr = parseLoginResponse(res.body);
                    boolean httpOk = res.code >= 200 && res.code < 300;
                    if (httpOk && lr.ok && !lr.token.isEmpty() && lr.error.isEmpty()) {
                        Account a = new Account();
                        a.username = lr.username.isEmpty() ? accName : lr.username;
                        a.email = lr.email;
                        if (a.email.isEmpty() && accName.contains("@")) a.email = accName;
                        a.token = lr.token;
                        a.expiresAt = lr.expiresAt;
                        a.id = accountId(a.username, a.email);
                        if (a.id.isEmpty()) a.id = accName.toLowerCase(Locale.ROOT);
                        result = a;
                    } else {
                        err = lr.error;
                        if (err.isEmpty()) {
                            if (res.code == 400 || res.code == 401) err = "邮箱/用户名或密码错误";
                            else if (res.code == 429) err = "登录尝试过于频繁，请稍后再试";
                            else if (res.code == 404) err = "登录服务不可用（HTTP 404）";
                            else if (!httpOk) err = "登录失败（HTTP " + res.code + "）";
                            else err = "登录服务返回异常";
                        }
                    }
                } catch (Exception e) {
                    String m = e.getMessage();
                    err = "无法连接登录服务器" + (m == null || trim(m).isEmpty() ? "" : "：" + m);
                }
                final Account fAcc = result; final String fErr = err;
                SwingUtilities.invokeLater(() -> finishLogin(fAcc, fErr));
            }, "steel-account-login");
            t.setDaemon(true);
            t.start();
        }

        void finishLogin(Account a, String err) {
            accountBusy = false;
            if (a != null) {
                upsertAccount(a);
                currentId = a.id;
                saveAccounts();
                boolean wrote = syncSessionFile();
                accountError = ""; accountNotice = "";
                refreshAccountDialog();
                closeAccountDialog();
                toast(wrote ? "已登录：" + a.username : "已登录：" + a.username + "（免登录文件写入失败）");
                repaint();
            } else {
                accountError = err == null || err.isEmpty() ? "登录失败" : err;
                accountNotice = "";
                refreshAccountDialog();
            }
        }

        /** 切换到已保存账号（无需再输密码）：立即写 session 并持久化当前账号。 */
        void switchAccount(String id) {
            if (accountBusy) return;
            Account a = findAccount(id);
            if (a == null) { setAccountError("该账号已不在保存列表中"); return; }
            boolean same = a.id.equalsIgnoreCase(currentId);
            if (a.token.isEmpty() || a.expired()) {
                // 运行中 token 过期也按过期处理；若点的是当前账号则顺便退出登录，避免继续用过期 session
                if (same) { currentId = ""; saveAccounts(); deleteSessionFile(); }
                setAccountError("该账号登录已过期，请重新输入密码登录");
                return;
            }
            if (same) {
                boolean wrote = syncSessionFile();
                accountError = ""; accountNotice = wrote ? "这已经是当前账号" : "已是当前账号，但免登录文件写入失败";
                refreshAccountDialog();
                return;
            }
            currentId = a.id;
            boolean wrote = syncSessionFile();
            saveAccounts();
            accountError = ""; accountNotice = "";
            refreshAccountDialog();
            closeAccountDialog();
            toast(wrote ? "已切换账号：" + a.username : "已切换账号：" + a.username + "（免登录文件写入失败）");
            repaint();
        }

        /** 退出当前账号：清除当前并删除 session；已保存账号列表保留。 */
        void logoutAccount() {
            if (accountBusy) return;
            currentId = "";
            saveAccounts();
            boolean deleted = deleteSessionFile();
            accountError = "";
            accountNotice = deleted ? "已退出当前账号，启动游戏将回到登录界面；已保存账号仍保留" : "已退出当前账号，但删除免登录文件失败，请检查游戏目录";
            refreshAccountDialog();
            toast("已退出当前账号");
            repaint();
        }

        /** 删除已保存账号；若删除的是当前账号则退出登录（不自动切到其它账号）。 */
        void removeAccount(String id) {
            if (accountBusy) return;
            Account a = findAccount(id);
            if (a == null) return;
            boolean wasCurrent = currentId.equalsIgnoreCase(a.id);
            accounts.remove(a);
            if (wasCurrent) {
                currentId = "";
                deleteSessionFile();
            }
            saveAccounts();
            accountError = "";
            accountNotice = wasCurrent ? "已删除当前账号并退出登录；其它已保存账号仍保留" : "已删除已保存账号：" + a.username;
            refreshAccountDialog();
            toast(wasCurrent ? "已删除当前账号" : "已删除已保存账号");
            repaint();
        }

        /** 切换/应用游戏目录：清理旧目录 session，并把当前账号 session 写到新目录（未登录则清残留）。 */
        void applyGameDir(Path newDir) {
            if (newDir == null) return;
            Path old = gameDir;
            gameDir = newDir;
            if (old != null && !old.equals(newDir)) deleteSessionIn(old);
            saveSeparatedDir();
            loadConfig(); refreshLocal();
            syncSessionFile();
        }

        // ---------- actions ----------
        boolean gameInstalled() { return Files.exists(gameDir.resolve("launch.ps1")) && Files.exists(gameDir.resolve("SteelLauncher.jar")) || Files.exists(gameDir.resolve("launch.ps1")); }
        void saveSeparatedDir() { if (separated) writeFile(localAppData().resolve("launcher-separated.txt"), gameDir.toString()); }
        void chooseGameDir() {
            if (isRunning || dlRunning) return;
            JFileChooser fc = new JFileChooser(gameDir.toFile());
            fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY); fc.setDialogTitle("选择游戏目录");
            if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                applyGameDir(fc.getSelectedFile().toPath());
                status = gameInstalled() ? "游戏目录已切换（已同步账号免登录文件）" : "该目录未找到游戏（需要 launch.ps1）"; lastError = null; repaint();
            }
        }
        void toast(String s) { toast = s; toastAt = System.currentTimeMillis(); repaint(); }
        void launchGame() {
            if (isRunning) return;
            if (proc != null) return;
            if (!gameInstalled()) { if (!dlRunning) downloadGame(); return; }
            applyOptions(); refreshLocal();
            if (!Files.exists(gameDir.resolve("launch.ps1"))) { lastError = "找不到 launch.ps1：" + gameDir; status = "启动失败"; repaint(); return; }
            // 启动前确保免登录文件与当前账号一致：已登录写入；未登录清除残留，避免自动登录旧号
            if (!syncSessionFile()) {
                lastError = currentAccount() != null ? "无法写入游戏免登录文件：" + sessionFile() : "无法清除旧的免登录文件：" + sessionFile();
                status = "启动失败"; repaint(); return;
            }
            lastError = null; status = "正在启动游戏…"; logBuf.clear(); logs = new String[0]; isRunning = true; repaint();
            pb = new ProcessBuilder("powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", gameDir.resolve("launch.ps1").toString());
            pb.directory(gameDir.toFile()); pb.redirectErrorStream(true);
            if (launcherDir != null) { Path rj = launcherDir.resolve("runtime/bin/java.exe"); if (Files.exists(rj)) pb.environment().put("STEEL_JAVA", rj.toString()); }
            try {
                proc = pb.start();
                reader = new Thread(() -> {
                    try (BufferedReader br = new BufferedReader(new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = br.readLine()) != null) {
                            final String l = line.replaceAll("\u001B\\[[0-9;?]*[ -/]*[@-~]", "");
                            SwingUtilities.invokeLater(() -> {
                                logBuf.add(l); if (logBuf.size() > 1200) logBuf.remove(0);
                                logs = logBuf.toArray(new String[0]);
                            });
                        }
                    } catch (Exception ignored) {}
                    int code = -1; try { code = proc.waitFor(); } catch (Exception ignored) {}
                    final int c = code;
                    SwingUtilities.invokeLater(() -> {
                        isRunning = false;
                        if (c == 0) { status = "游戏已退出"; }
                        else { status = "游戏异常退出（退出码 " + c + "）"; lastError = status; }
                        proc = null; repaint();
                    });
                }, "steel-game-log");
                reader.setDaemon(true); reader.start();
                status = "游戏运行中";
            } catch (Exception e) {
                isRunning = false; proc = null; lastError = "启动失败：" + e.getMessage(); status = "启动失败"; repaint();
            }
        }
        void downloadGame() {
            if (dlRunning) return;
            dlRunning = true; dlProgress = 0; dlStatus = "正在连接下载服务器…"; lastError = null; status = dlStatus; repaint();
            final String urlStr = System.getenv().getOrDefault("STEEL_TEST_GAME_URL", SEP_GAME_URL);
            final String wantSha = System.getenv().getOrDefault("STEEL_TEST_GAME_SHA", SEP_GAME_SHA);
            pool.submit(() -> {
                Path tmp = null;
                try {
                    Files.createDirectories(gameDir);
                    tmp = Files.createTempDirectory("steel-game-dl-");
                    Path zip = tmp.resolve("game.zip");
                    HttpURLConnection c;
                    if (urlStr.startsWith("https")) {
                        SSLContext sc = SSLContext.getInstance("TLS");
                        sc.init(null, new TrustManager[]{new X509TrustManager() {
                            public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                            public void checkClientTrusted(X509Certificate[] ch, String a) {}
                            public void checkServerTrusted(X509Certificate[] ch, String a) {}
                        }}, new java.security.SecureRandom());
                        HttpsURLConnection hc = (HttpsURLConnection) new URL(urlStr).openConnection();
                        hc.setSSLSocketFactory(sc.getSocketFactory()); hc.setHostnameVerifier((h, sess) -> true); c = hc;
                    } else c = (HttpURLConnection) new URL(urlStr).openConnection();
                    c.setInstanceFollowRedirects(true); c.setConnectTimeout(30000); c.setReadTimeout(60000);
                    c.setRequestProperty("User-Agent", "SteelLauncher/1.0");
                    int code = c.getResponseCode(); if (code >= 400) throw new IOException("HTTP " + code);
                    long total = c.getContentLengthLong(), got = 0; long t0 = System.currentTimeMillis(), last = 0;
                    MessageDigest md = MessageDigest.getInstance("SHA-256");
                    try (InputStream in = c.getInputStream(); OutputStream out = Files.newOutputStream(zip)) {
                        byte[] buf = new byte[1024 * 1024]; int n;
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n); md.update(buf, 0, n); got += n;
                            long now = System.currentTimeMillis();
                            if (now - last > 500) {
                                last = now; dlProgress = total > 0 ? (double) got / total : 0;
                                double sec = Math.max(0.001, (now - t0) / 1000.0);
                                dlStatus = String.format("正在下载游戏本体… %.0f MB%s · %.1f MB/s", got / 1048576.0, total > 0 ? String.format(" / %.0f MB", total / 1048576.0) : "", (got / 1048576.0) / sec);
                                status = dlStatus; SwingUtilities.invokeLater(this::repaint);
                            }
                        }
                    }
                    c.disconnect();
                    StringBuilder hex = new StringBuilder(); for (byte b : md.digest()) hex.append(String.format("%02x", b));
                    if (!wantSha.isEmpty() && !hex.toString().equalsIgnoreCase(wantSha)) throw new IOException("游戏本体校验失败（SHA256 不匹配）");
                    dlStatus = "正在解压游戏本体…"; status = dlStatus; SwingUtilities.invokeLater(this::repaint);
                    extractGameZip(zip, gameDir);
                    // 解压保留已有 config/（含 session）；解压后再按当前账号同步一次，避免新装/更新覆盖或残留旧 session
                    syncSessionFile();
                    dlRunning = false; dlStatus = ""; dlProgress = 0; status = "游戏已安装 / 已更新"; lastError = null; refreshLocal();
                    SwingUtilities.invokeLater(() -> { toast("游戏已安装"); repaint(); });
                } catch (Exception e) {
                    dlRunning = false; dlStatus = ""; dlProgress = 0;
                    lastError = "下载游戏失败：" + (e.getMessage() == null ? e.toString() : e.getMessage());
                    status = "游戏下载失败"; SwingUtilities.invokeLater(this::repaint);
                } finally { if (tmp != null) deleteTree(tmp.toFile()); }
            });
        }
        static void deleteTree(File f) { try { if (f.isDirectory()) for (File c : f.listFiles()) deleteTree(c); f.delete(); } catch (Exception ignored) {} }
        void extractGameZip(Path zip, Path target) throws Exception {
            int count = 0;
            try (ZipInputStream zin = new ZipInputStream(new BufferedInputStream(Files.newInputStream(zip)), StandardCharsets.UTF_8)) {
                ZipEntry e; byte[] buf = new byte[1024 * 1024];
                while ((e = zin.getNextEntry()) != null) {
                    String name = e.getName();
                    if (name.startsWith("钢铁战役/")) name = name.substring("钢铁战役/".length());
                    if (name.isEmpty() || name.endsWith("/")) { zin.closeEntry(); continue; }
                    if (name.contains("..")) { zin.closeEntry(); continue; }
                    Path f = target.resolve(name);
                    boolean preserve = name.startsWith("saves/") || name.startsWith("config/") || name.startsWith("logs/") || name.equals("options.txt");
                    if (preserve && Files.exists(f)) { zin.closeEntry(); continue; }
                    if (f.getParent() != null) Files.createDirectories(f.getParent());
                    try (OutputStream out = Files.newOutputStream(f)) { int n; while ((n = zin.read(buf)) > 0) out.write(buf, 0, n); }
                    count++; zin.closeEntry();
                }
            }
            if (!Files.exists(target.resolve("launch.ps1"))) throw new IOException("解压后没有找到 launch.ps1");
        }
        void stopGame() {
            if (proc == null) return;
            status = "正在结束游戏…"; repaint();
            try { new ProcessBuilder("taskkill", "/F", "/T", "/PID", String.valueOf(proc.pid())).start(); } catch (Exception ignored) {}
            try { proc.destroy(); } catch (Exception ignored) {}
        }
        void openUrl(String u) { try { Desktop.getDesktop().browse(new URI(u)); } catch (Exception e) { toast("无法打开浏览器"); } }

        boolean in(Rectangle r) { return mouseX >= r.x && mouseX <= r.x + r.width && mouseY >= r.y && mouseY <= r.y + r.height; }
        void click(int x, int y) {
            if (showLogs) { if (rLogClose.contains(x, y)) showLogs = false; repaint(); return; }
            if (rClose.contains(x, y)) { System.exit(0); return; }
            if (rMin.contains(x, y)) { if (frame != null) frame.setState(Frame.ICONIFIED); return; }
            for (int i = 0; i < rNav.length; i++) if (rNav[i] != null && rNav[i].contains(x, y)) { page = i; repaint(); return; }
            if (rAccountCard != null && rAccountCard.contains(x, y)) { openAccountDialog(); return; }
            if (rSite != null && rSite.contains(x, y)) { openUrl(SITE); return; }
            if (rAccount != null && rAccount.contains(x, y)) { openUrl(ACCOUNT); return; }
            if (page == 0) {
                if (rLaunch.contains(x, y)) { if (isRunning || dlRunning) return; launchGame(); return; }
                if (rStop.contains(x, y)) { stopGame(); return; }
                if (rCheck.contains(x, y)) { checkUpdate(); return; }
                if (rLogOpen.contains(x, y)) { showLogs = true; repaint(); return; }
            } else if (page == 1) {
                if (rMemMinus.contains(x, y)) { memoryGB = Math.max(4, memoryGB - 1); saveConfig(); return; }
                if (rMemPlus.contains(x, y)) { memoryGB = Math.min(16, memoryGB + 1); saveConfig(); return; }
                if (rFs.contains(x, y)) { fullscreen = !fullscreen; saveConfig(); return; }
                if (rAuto.contains(x, y)) { autoCheck = !autoCheck; saveConfig(); return; }
                if (rResPrev.contains(x, y)) { cycleRes(-1); return; }
                if (rResNext.contains(x, y)) { cycleRes(1); return; }
                if (rGameDir.contains(x, y)) { chooseGameDir(); return; }
                if (rRenderGL.contains(x, y)) { setRenderMode("opengl"); return; }
                if (rRenderDX11.contains(x, y)) { setRenderMode("dx11"); return; }
                if (rRenderDX12.contains(x, y)) { setRenderMode("dx12"); return; }
                if (rSite.contains(x, y)) { openUrl(SITE); return; }
                if (rAccount.contains(x, y)) { openUrl(ACCOUNT); return; }
            } else {
                if (rCheck2.contains(x, y)) { checkUpdate(); return; }
                if (rDownload.contains(x, y)) { openUrl(remoteDownload.isEmpty() ? SITE : remoteDownload); return; }
            }
        }
        void setRenderMode(String m) {
            if (!m.equals("opengl") && !m.equals("dx11") && !m.equals("dx12")) return;
            renderMode = m; saveConfig(); applyRenderMode();
            status = "渲染方式：" + (m.equals("dx12") ? "DirectX 12" : (m.equals("dx11") ? "DirectX 11" : "OpenGL")) + "（重启游戏生效）";
            toast("已切换渲染方式，重启游戏后生效");
            repaint();
        }
        void cycleRes(int d) {
            if (resolutions.isEmpty()) return;
            int i = resolutions.indexOf(resolution); if (i < 0) i = 0;
            i = (i + d + resolutions.size()) % resolutions.size(); resolution = resolutions.get(i); fullscreen = true; saveConfig(); repaint();
        }
        void snapshot(String path) {
            BufferedImage img = new BufferedImage(1120, 700, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics(); paintTo(g); g.dispose();
            try { ImageIO.write(img, "png", new File(path)); } catch (Exception ignored) {}
        }
        protected void paintComponent(Graphics g) { super.paintComponent(g); paintTo((Graphics2D) g); }
        @Override public void paint(Graphics g) { paintTo((Graphics2D) g); }

        // ---------- drawing ----------
        static Color C(int rgb) { return new Color(rgb, false); }
        static Color A(Color c, float a) { return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, Math.round(a * 255)))); }
        static final Color GOLD = C(0xC9A227), GOLDHI = C(0xFFD37A), TEXT = C(0xE9ECEF), MUTED = C(0x9AA4AD), DIM = C(0x6B7682),
                RED = C(0xE24A3B), REDHI = C(0xFF6A5A), CYAN = C(0x55D7FF), GREEN = C(0x7FE0A8), AMBER = C(0xF0B45A), LINE = C(0x2E3B49);
        static Font font(float size, int style) {
            String[] names = {"Microsoft YaHei UI", "Microsoft YaHei", "PingFang SC", "Heiti SC", "SansSerif"};
            String fam = "SansSerif";
            String[] avail = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
            for (String n : names) { for (String a : avail) if (a.equalsIgnoreCase(n)) { fam = n; break; } if (!fam.equals("SansSerif")) break; }
            return new Font(fam, style, Math.round(size));
        }
        static void txt(Graphics2D g, String s, float x, float y, float size, int style, Color c) { g.setFont(font(size, style)); g.setColor(c); g.drawString(s, x, y); }
        static void ctxt(Graphics2D g, String s, float cx, float y, float size, int style, Color c) { g.setFont(font(size, style)); g.setColor(c); int w = g.getFontMetrics().stringWidth(s); g.drawString(s, cx - w / 2f, y); }
        static void rtxt(Graphics2D g, String s, float rx, float y, float size, int style, Color c) { g.setFont(font(size, style)); g.setColor(c); int w = g.getFontMetrics().stringWidth(s); g.drawString(s, rx - w, y); }
        static void rr(Graphics2D g, float x, float y, float w, float h, float r, Color c) { g.setColor(c); g.fill(new RoundRectangle2D.Float(x, y, w, h, r, r)); }
        static void panel(Graphics2D g, float x, float y, float w, float h, boolean gold) {
            rr(g, x + 4, y + 6, w, h, 16, new Color(0, 0, 0, 80));
            rr(g, x, y, w, h, 16, C(0x0C141D));
            GradientPaint gp = new GradientPaint(x, y, C(0x101A24), x + w, y + h, C(0x080D13)); g.setPaint(gp); g.fill(new RoundRectangle2D.Float(x, y, w, h, 16, 16));
            g.setStroke(new BasicStroke(1f)); g.setColor(gold ? A(GOLD, .8f) : A(LINE, .9f)); g.draw(new RoundRectangle2D.Float(x, y, w, h, 16, 16));
        }
        static void button(Graphics2D g, Rectangle r, String label, boolean primary, boolean hover, boolean disabled) {
            float x = r.x, y = r.y, w = r.width, h = r.height;
            if (hover && !disabled) { rr(g, x - 2, y - 2, w + 4, h + 4, 11, A(primary ? REDHI : GOLD, .18f)); }
            Color top = disabled ? C(0x31465B) : (primary ? (hover ? C(0xFF6D4E) : C(0xDD4632)) : (hover ? C(0x2C4054) : C(0x1A2836)));
            Color bot = disabled ? C(0x1B2A39) : (primary ? C(0x8E1D16) : (hover ? C(0x1C2D40) : C(0x101A25)));
            GradientPaint gp = new GradientPaint(x, y, top, x, y + h, bot); g.setPaint(gp); g.fill(new RoundRectangle2D.Float(x, y, w, h, 9, 9));
            g.setColor(primary ? (hover ? GOLDHI : GOLD) : (hover ? GOLDHI : LINE)); g.setStroke(new BasicStroke(1.2f)); g.draw(new RoundRectangle2D.Float(x, y, w, h, 9, 9));
            ctxt(g, label, x + w / 2f - (primary ? 4 : 0), y + h / 2f + 5, primary ? 15f : 11.5f, primary ? Font.BOLD : Font.PLAIN, disabled ? MUTED : (primary ? C(0xFFF8EC) : (hover ? Color.WHITE : MUTED)));
        }
        static void pill(Graphics2D g, float x, float y, String text, Color c) {
            g.setFont(font(10, Font.PLAIN)); int w = g.getFontMetrics().stringWidth(text) + 26; rr(g, x, y, w, 22, 11, C(0x0B131C)); g.setColor(A(c, .45f)); g.draw(new RoundRectangle2D.Float(x, y, w, 22, 11, 11)); g.setColor(c); g.fillOval((int) x + 9, (int) y + 8, 5, 5); txt(g, text, x + 19, y + 15, 10, Font.PLAIN, c);
        }
        float ease(long start, long dur) { float t = Math.min(1f, Math.max(0f, (System.currentTimeMillis() - start) / (float) dur)); return 1 - (1 - t) * (1 - t) * (1 - t); }

        void paintTo(Graphics2D g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int W = 1120, H = 700; double tt = (System.currentTimeMillis() - t0) / 1000.0;
            // background
            g.setPaint(new GradientPaint(0, 0, C(0x0A1119), W, H, C(0x04070A))); g.fillRect(0, 0, W, H);
            RadialGradientPaint rg = new RadialGradientPaint(new Point2D.Float(0.57f * W, 0.3f * H), 520, new float[]{0f, 1f}, new Color[]{A(C(0x1D3A55), .42f), A(C(0x1D3A55), 0f)});
            g.setPaint(rg); g.fillRect(0, 0, W, H);
            // grid
            g.setStroke(new BasicStroke(1f)); g.setColor(A(C(0x5AA8D8), .055f)); int off = (int) ((tt * 14) % 64);
            for (int x = -64 + off; x < W; x += 64) g.drawLine(x, 0, x, H);
            for (int y = 10; y < H; y += 64) g.drawLine(0, y, W, y);
            // radar
            int cx = (int) (W * .77), cy = (int) (H * .36);
            for (int r = 60; r <= 300; r += 60) { g.setColor(A(GOLD, .10f)); g.drawOval(cx - r, cy - (int) (r * .72), r * 2, (int) (r * 1.44)); }
            double ang = tt * .55;
            for (int k = 0; k < 22; k++) { double a = ang - k * .03; int px = (int) (cx + Math.cos(a) * 285 * .9), py = (int) (cy + Math.sin(a) * 285 * .72); g.setColor(A(GOLDHI, .35f * (1 - k / 22f))); g.fillOval(px, py, 3, 3); }
            // embers
            Random rnd = new Random(7);
            for (int i = 0; i < 34; i++) { double sp = .012 + (i % 5) * .006; double ex = ((i * 37.77 * 131 + Math.sin(i * 3.1 + tt * sp * 6) * 40) % W + W) % W; double ey = ((i * 37.77 * 71 + tt * sp * 30 * (i % 3 + 1)) % H + H) % H; g.setColor(A(GOLDHI, (float) (Math.max(0, .35 + .35 * Math.sin(tt / 1.4 + i)) * .5))); g.fillOval((int) ex, (int) ey, 2, 2); }

            // ===== top bar =====
            g.setColor(C(0x070B10)); g.fillRect(0, 0, W, 44);
            g.setPaint(new GradientPaint(0, 43, A(GOLD, 0f), W / 2f, 43, A(GOLD, .65f))); g.fillRect(0, 43, W, 1);
            // traffic lights
            Color[] lc = {C(0xFF5F57), C(0xFEBC2E), C(0x28C840)};
            for (int i = 0; i < 3; i++) { g.setColor(lc[i]); g.fillOval(14 + i * 20, 14, 12, 12); g.setColor(A(Color.WHITE, .2f)); g.drawOval(14 + i * 20, 14, 12, 12); }
            ctxt(g, "◆  BATTLE OF STEEL  ·  LAUNCHER", W / 2f, 26, 10f, Font.BOLD, DIM);
            // pills right
            String otxt = onlineCount == null ? "连接中…" : (onlineCount > 0 ? onlineCount + " 人在线" : "暂无玩家在线");
            Color oc = onlineCount != null && onlineCount > 0 ? CYAN : DIM;
            pill(g, W - 310, 11, otxt, oc);
            String ub = "checking".equals(updatePhase) ? "检查中…" : ("available".equals(updatePhase) ? "有新版本" : ("failed".equals(updatePhase) ? "离线" : ("latest".equals(updatePhase) ? "已是最新" : ("idle".equals(updatePhase) ? "" : "检查中…"))));
            String vtxt = "v" + localVersion + (ub.isEmpty() ? "" : " · " + ub);
            pill(g, W - 190, 11, vtxt, "available".equals(updatePhase) ? AMBER : ("failed".equals(updatePhase) ? DIM : GREEN));

            // ===== sidebar =====
            g.setColor(C(0x080C11)); g.fillRect(0, 44, 214, H - 44);
            g.setPaint(new GradientPaint(213, 44, A(GOLD, 0f), 213, H, A(GOLD, .35f))); g.fillRect(213, 44, 1, H - 44);
            // logo
            rr(g, 22, 66, 42, 42, 10, C(0x2B2312)); g.setColor(GOLDHI); g.setStroke(new BasicStroke(1.4f)); g.draw(new RoundRectangle2D.Float(22, 66, 42, 42, 10, 10));
            ctxt(g, "盾", 43, 95, 20f, Font.BOLD, GOLDHI);
            txt(g, "钢铁战役", 76, 86, 20f, Font.BOLD, TEXT);
            txt(g, "BATTLE OF STEEL", 76, 99, 7.5f, Font.BOLD, GOLD);
            txt(g, "独立载具对抗客户端", 22, 129, 10f, Font.PLAIN, DIM);
            g.setPaint(new GradientPaint(18, 140, A(GOLD, 0f), 107, 140, A(GOLD, .45f))); g.fillRect(18, 140, 180, 1);
            // nav
            String[] navs = {"主页", "启动设置", "更新日志"};
            String[] nico = {"▣", "⚙", "▤"};
            for (int i = 0; i < 3; i++) {
                int y = 160 + i * 44; Rectangle r = new Rectangle(14, y, 186, 36); rNav[i] = r;
                boolean sel = page == i, hv = in(r);
                if (sel) { rr(g, r.x, r.y, r.width, r.height, 9, C(0x1B2836)); g.setPaint(new GradientPaint(r.x, 0, A(GOLD, .22f), r.x + r.width, 0, A(GOLD, .04f))); g.fill(new RoundRectangle2D.Float(r.x, r.y, r.width, r.height, 9, 9)); rr(g, r.x, r.y + 8, 3, 20, 2, GOLDHI); }
                else if (hv) rr(g, r.x, r.y, r.width, r.height, 9, C(0x16222E));
                txt(g, nico[i], r.x + 12, r.y + 23, 12f, Font.PLAIN, sel ? GOLDHI : MUTED);
                txt(g, navs[i], r.x + 36, r.y + 23, 12.5f, sel ? Font.BOLD : Font.PLAIN, sel ? Color.WHITE : (hv ? TEXT : MUTED));
                if (sel) { g.setColor(GOLDHI); g.fillOval(r.x + r.width - 18, r.y + 15, 5, 5); }
            }
            // account card（真实登录状态：未登录 / 当前用户名 + 邮箱；点击卡片或按钮打开账号弹窗）
            Account acc = currentAccount();
            boolean loggedIn = acc != null;
            rAccountCard = new Rectangle(14, H - 150, 186, 78);
            boolean cardHover = in(rAccountCard);
            rr(g, rAccountCard.x + 2, rAccountCard.y + 3, rAccountCard.width, rAccountCard.height, 12, new Color(0, 0, 0, 70));
            rr(g, rAccountCard.x, rAccountCard.y, rAccountCard.width, rAccountCard.height, 12, cardHover ? C(0x132230) : C(0x0E1822));
            g.setColor(loggedIn ? A(GOLD, cardHover ? .9f : .6f) : A(LINE, cardHover ? 1f : .85f)); g.setStroke(new BasicStroke(1f));
            g.draw(new RoundRectangle2D.Float(rAccountCard.x, rAccountCard.y, rAccountCard.width, rAccountCard.height, 12, 12));
            g.setColor(loggedIn ? C(0x2B3A2E) : C(0x3B4C5C)); g.fillOval(26, H - 140, 34, 34);
            g.setColor(loggedIn ? A(GOLD, .75f) : A(GOLD, .45f)); g.drawOval(26, H - 140, 34, 34);
            String initial = loggedIn ? (acc.username.isEmpty() ? "?" : acc.username.substring(0, 1).toUpperCase(Locale.ROOT)) : "?";
            ctxt(g, initial, 43, H - 117, 14f, Font.BOLD, loggedIn ? GOLDHI : MUTED);
            if (loggedIn) { g.setColor(C(0x0E1822)); g.fillOval(50, H - 114, 12, 12); g.setColor(GREEN); g.fillOval(52, H - 112, 8, 8); }
            g.setFont(font(13f, Font.BOLD));
            txt(g, ellipsis(g, loggedIn ? acc.username : "未登录", 120), 68, H - 124, 13f, Font.BOLD, loggedIn ? TEXT : MUTED);
            g.setFont(font(9f, Font.PLAIN));
            String sub = loggedIn ? (acc.email.isEmpty() ? "GZL 账号" : acc.email) : "GZL 账号 · 游戏免登录";
            txt(g, ellipsis(g, sub, 120), 68, H - 110, 9f, Font.PLAIN, loggedIn ? MUTED : DIM);
            rAccount = new Rectangle();
            Rectangle cardBtn = new Rectangle(24, H - 98, 166, 24);
            rr(g, cardBtn.x, cardBtn.y, cardBtn.width, cardBtn.height, 7, cardHover ? C(0x1E3042) : C(0x121C27));
            g.setColor(loggedIn ? A(GOLD, cardHover ? .85f : .5f) : A(LINE, cardHover ? 1f : .8f)); g.setStroke(new BasicStroke(1f));
            g.draw(new RoundRectangle2D.Float(cardBtn.x, cardBtn.y, cardBtn.width, cardBtn.height, 7, 7));
            ctxt(g, loggedIn ? "切换 / 退出账号" : "登录 GZL 账号", cardBtn.x + cardBtn.width / 2f, cardBtn.y + 16, 10f, loggedIn ? Font.BOLD : Font.PLAIN, cardHover ? GOLDHI : (loggedIn ? TEXT : GOLDHI));
            rSite = new Rectangle(16, H - 42, 90, 24);
            txt(g, "官方网站", 22, H - 26, 9f, Font.PLAIN, in(rSite) ? GOLDHI : DIM);
            rtxt(g, "v1.0.0-win", 196, H - 26, 9f, Font.PLAIN, DIM);

            // ===== content =====
            int cxp = 236; // content left
            if (page == 0) paintHome(g, cxp, W, H, tt);
            else if (page == 1) paintSettings(g, cxp, W, H);
            else paintUpdates(g, cxp, W, H);

            // toast
            if (!toast.isEmpty()) {
                g.setFont(font(11, Font.PLAIN)); int tw = g.getFontMetrics().stringWidth(toast) + 32; rr(g, W / 2f - tw / 2f, 656, tw, 28, 14, C(0x0C141D)); g.setColor(A(GOLD, .55f)); g.draw(new RoundRectangle2D.Float(W / 2f - tw / 2f, 656, tw, 28, 14, 14)); ctxt(g, toast, W / 2f, 674, 11f, Font.PLAIN, GOLDHI);
            }
            // vignette
            g.setPaint(new GradientPaint(0, 0, new Color(0, 0, 0, 90), 0, 110, new Color(0, 0, 0, 0))); g.fillRect(0, 0, W, 110);
            if (showLogs) paintLogs(g, W, H);
            g.dispose();
        }

        void paintHome(Graphics2D g, int x, int W, int H, double tt) {
            // hero
            panel(g, x, 58, W - x - 22, 278, true);
            // hero grid
            g.setColor(A(GOLD, .055f)); for (int gx = x; gx < W - 24; gx += 42) g.drawLine(gx, 58, gx, 336); for (int gy = 58; gy < 336; gy += 42) g.drawLine(x, gy, W - 24, gy);
            // accent
            rr(g, x + 10, 65, 22, 2, 1, GOLDHI); rr(g, x + 36, 65, 6, 2, 1, A(GOLDHI, .5f));
            txt(g, "●", x + 24, 92, 8f, Font.PLAIN, GOLD);
            txt(g, "独立载具对抗客户端", x + 40, 93, 10f, Font.BOLD, GOLDHI);
            txt(g, "·  陆空联合战斗", x + 162, 93, 10f, Font.PLAIN, DIM);
            txt(g, "钢铁战役", x + 24, 146, 46f, Font.BOLD, C(0xFFF4DC));
            txt(g, "BATTLE OF STEEL", x + 26, 166, 11f, Font.BOLD, A(GOLD, .9f));
            txt(g, "指挥主战坦克与武装直升机，在限时对抗中击毁敌方载具。", x + 26, 196, 12f, Font.PLAIN, MUTED);
            txt(g, "GZL 账号统一登录，资产与战绩由服务端校验发放。", x + 26, 215, 12f, Font.PLAIN, MUTED);
            // launch / stop / check buttons
            rLaunch = new Rectangle(x + 26, 236, 248, 52);
            boolean hasGame = snapshot || gameInstalled();
            boolean busy = isRunning || dlRunning;
            boolean lh = in(rLaunch) && !busy;
            if (isRunning) { rStop = new Rectangle(x + 286, 246, 112, 34); button(g, rStop, "结束游戏", false, in(rStop), false); }
            String launchLabel = isRunning ? "游戏运行中" : (dlRunning ? "正在下载游戏…" : (hasGame ? "启动游戏" : "下载并安装游戏"));
            button(g, rLaunch, launchLabel, true, lh, busy);
            if (!busy) {
                rCheck = new Rectangle(x + 286, 246, 112, 34); button(g, rCheck, "检查更新", false, in(rCheck), false);
                // play + chevrons in launch
                ctxt(g, "▶", x + 62, 268, 12f, Font.PLAIN, C(0xFFF8EC));
                for (int i = 0; i < 3; i++) { float a = .3f + .55f * Math.max(0, (float) Math.sin(tt * 3.2 - i * .7)); txt(g, "›", x + 228 + i * 8, 268, 14f, Font.BOLD, A(C(0xFFF1CF), a)); }
            }
            // status
            g.setColor((isRunning || dlRunning) ? GREEN : DIM); g.fillOval(x + 26, 304, 6, 6);
            String st = dlRunning ? (status.isEmpty() || status.equals("准备就绪") ? "正在下载游戏本体（约 3.7 GB，来自 GZL 服务器）…" : status) : (isRunning ? status : (lastError != null ? status : (!hasGame ? "游戏尚未安装：点击“下载并安装游戏”从 GZL 服务器下载" : (status.isEmpty() ? "准备就绪" : status))));
            txt(g, st, x + 38, 311, 10f, Font.PLAIN, isRunning ? GREEN : DIM);
            if (lastError != null) { rLogOpen = new Rectangle(x + 26, 320, 80, 18); txt(g, "查看日志", x + 30, 333, 10f, Font.BOLD, AMBER); }
            // tank art
            paintTank(g, W - 380, 98, 350, 190, tt);

            // stats
            int sy = 352, gap = 12, sw = (W - x - 22 - gap * 3) / 4;
            Account curAcc = currentAccount();
            String[][] stats = {
                    {"当前账号", curAcc == null ? "未登录" : curAcc.username, curAcc == null ? "点击左下角登录 GZL 账号" : "GZL 账号 · 游戏免登录", "0"},
                    {"客户端版本", "v" + localVersion, "available".equals(updatePhase) ? "发现新版本 v" + remoteVersion : ("failed".equals(updatePhase) ? "离线 · 无法检查" : ("checking".equals(updatePhase) ? "检查中…" : "已是最新版本")), "available".equals(updatePhase) ? "1" : "2"},
                    {"服务器", onlineCount == null ? "连接中…" : (onlineCount + " 人在线"), "GZL 网关 · 稳定运行", "3"},
                    {"运行配置", memoryGB + " GB", "DirectX 12 / 可切换", "4"}};
            Color[] tint = {GOLDHI, "available".equals(updatePhase) ? AMBER : GREEN, CYAN, GOLDHI};
            for (int i = 0; i < 4; i++) {
                int sx = x + i * (sw + gap); panel(g, sx, sy, sw, 66, false);
                rr(g, sx + 12, sy + 16, 34, 34, 9, A(tint[i], .10f)); g.setColor(A(tint[i], .35f)); g.draw(new RoundRectangle2D.Float(sx + 12, sy + 16, 34, 34, 9, 9));
                ctxt(g, "◆", sx + 29, sy + 38, 12f, Font.PLAIN, tint[i]);
                txt(g, stats[i][0], sx + 56, sy + 23, 9.5f, Font.PLAIN, DIM);
                txt(g, stats[i][1], sx + 56, sy + 42, 14f, Font.BOLD, TEXT);
                txt(g, stats[i][2], sx + 56, sy + 56, 9f, Font.PLAIN, MUTED);
            }
            // notes panel
            panel(g, x, 432, W - x - 22, 168, false);
            txt(g, "▤", x + 16, 458, 11f, Font.PLAIN, GOLD); txt(g, "更新日志", x + 34, 458, 12f, Font.BOLD, TEXT);
            txt(g, "v" + (remoteVersion.isEmpty() ? localVersion : remoteVersion), x + 104, 458, 10f, Font.PLAIN, GOLDHI);
            String notes = remoteNotes.isEmpty() ? "客户端已就绪。在左下角登录 GZL 账号后启动游戏即可免登录；所有资产与战绩由服务端校验发放。\n\n启动器与游戏本体已分离：首次点击“下载并安装游戏”从 GZL 服务器下载，之后直接启动。" : remoteNotes;
            g.setFont(font(11.5f, Font.PLAIN)); g.setColor(MUTED);
            int ny = 484, lineH = 22; int maxW = W - x - 60;
            for (String para : notes.split("\n")) {
                if (para.trim().isEmpty()) { ny += 8; continue; }
                List<String> lines = wrap(g, para, maxW);
                for (String line : lines) { if (ny > 578) break; g.drawString(line, x + 18, ny); ny += lineH; }
            }
            // update ribbon
            if ("available".equals(updatePhase)) {
                rr(g, x, 58, W - x - 22, 34, 9, A(AMBER, .12f)); g.setColor(A(AMBER, .45f)); g.draw(new RoundRectangle2D.Float(x, 58, W - x - 22, 34, 9, 9));
                txt(g, "◆ 发现新版本 v" + remoteVersion + "，建议更新后再进入战斗", x + 16, 80, 11f, Font.PLAIN, AMBER);
            }
        }

        void paintTank(Graphics2D g, int x, int y, int w, int h, double tt) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.translate(x, y);
            double bob = Math.sin(tt * 1.25) * 1.6;
            // rings
            for (int k = 0; k < 2; k++) {
                int rx = 132 + k * 18, ry = 22 + k * 5;
                g2.setColor(A(k == 0 ? GOLD : CYAN, k == 0 ? .4f : .22f)); g2.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[]{6, 8}, (float) (((tt * (k == 0 ? 14 : -10)) % 1000 + 1000) % 1000)));
                g2.drawOval(175 - rx, 190 - ry, rx * 2, ry * 2);
            }
            g2.setColor(new Color(0, 0, 0, 90)); g2.fillOval(70, 177, 220, 24);
            g2.translate(0, bob);
            // tracks
            GradientPaint tg = new GradientPaint(0, 150, C(0x3A424A), 0, 192, C(0x111519)); g2.setPaint(tg); g2.fill(new RoundRectangle2D.Float(48, 150, 324, 42, 18, 18));
            g2.setColor(A(C(0x5D6872), .7f)); g2.draw(new RoundRectangle2D.Float(48, 150, 324, 42, 18, 18));
            for (int i = 0; i < 7; i++) { int wx = 76 + i * 42; g2.setColor(C(0x2C3238)); g2.fillOval(wx - 13, 158, 26, 26); g2.setColor(A(C(0x5D6872), .9f)); g2.drawOval(wx - 13, 158, 26, 26); g2.setColor(A(GOLD, .7f)); g2.drawOval(wx - 6, 165, 12, 12); }
            // hull
            Polygon hull = new Polygon(new int[]{58, 352, 344, 68}, new int[]{150, 150, 126, 126}, 4);
            g2.setPaint(new GradientPaint(0, 126, C(0x8B977A), 0, 150, C(0x2C3326))); g2.fillPolygon(hull);
            Polygon up = new Polygon(new int[]{70, 342, 326, 86}, new int[]{126, 126, 102, 102}, 4);
            g2.setPaint(new GradientPaint(0, 102, C(0xB7C4A2), 0, 126, C(0x3D4636))); g2.fillPolygon(up);
            g2.setColor(A(C(0xD5DFC2), .35f)); g2.drawPolygon(up);
            for (int i = 0; i < 8; i++) { rr(g2, 92 + i * 30, 128, 24, 15, 3, C(0x4C563F)); g2.setColor(A(C(0x87936E), .65f)); g2.draw(new RoundRectangle2D.Float(92 + i * 30, 128, 24, 15, 3, 3)); }
            // lamp
            g2.setColor(C(0xFFE9A8)); g2.fillOval(70, 113, 16, 12);
            // turret
            rr(g2, 140, 68, 128, 36, 15, C(0x5B664D)); g2.setPaint(new GradientPaint(0, 68, C(0xB3C09C), 0, 104, C(0x343B2D))); g2.fill(new RoundRectangle2D.Float(140, 68, 128, 36, 15, 15));
            rr(g2, 160, 52, 40, 17, 7, C(0x69775A)); g2.setColor(A(GOLD, .55f)); g2.draw(new RoundRectangle2D.Float(160, 52, 40, 17, 7, 7));
            rr(g2, 166, 44, 26, 10, 4, C(0x3A4334));
            g2.setColor(C(0x9FB2D8)); g2.fillRect(172, 32, 5, 13); g2.setColor(GOLDHI); g2.fillOval(168, 25, 8, 8);
            // smoke launchers
            for (int i = 0; i < 3; i++) { rr(g2, 128 + i * 10, 72, 8, 13, 2.5f, C(0x343C2E)); g2.setColor(A(C(0x98A585), .6f)); g2.draw(new RoundRectangle2D.Float(128 + i * 10, 72, 8, 13, 2.5f, 2.5f)); }
            // barrel
            g2.setPaint(new GradientPaint(0, 82, C(0x98A585), 0, 91, C(0x2B3226))); g2.fill(new RoundRectangle2D.Float(252, 82, 126, 9, 4, 4));
            for (int i = 0; i < 3; i++) g2.fillRect(272 + i * 28, 80, 5, 13);
            rr(g2, 368, 78, 24, 17, 4, C(0x262C23)); g2.setColor(A(GOLD, .55f)); g2.draw(new RoundRectangle2D.Float(368, 78, 24, 17, 4, 4));
            // antenna
            g2.setColor(A(C(0xC9D3B8), .8f)); g2.setStroke(new BasicStroke(1.2f)); g2.drawLine(152, 68, 146, 22);
            g2.setColor(GOLDHI); g2.fillOval(142, 16, 8, 8);
            // scan line
            int sy = 60 + (int) ((tt * 26) % 130);
            g2.setPaint(new GradientPaint(40, sy, A(CYAN, 0f), 180, sy, A(C(0x8FE8FF), .7f))); g2.fillRect(40, sy, 340, 2);
            g2.dispose();
        }

        static List<String> wrap(Graphics2D g, String s, int maxW) {
            List<String> out = new ArrayList<>(); FontMetrics fm = g.getFontMetrics();
            for (String part : s.split("\n")) {
                if (fm.stringWidth(part) <= maxW) { out.add(part); continue; }
                StringBuilder cur = new StringBuilder();
                for (int i = 0; i < part.length(); i++) { char c = part.charAt(i); if (fm.stringWidth(cur.toString() + c) > maxW && cur.length() > 0) { out.add(cur.toString()); cur.setLength(0); } cur.append(c); }
                if (cur.length() > 0) out.add(cur.toString());
            }
            return out;
        }

        void paintSettings(Graphics2D g, int x, int W, int H) {
            txt(g, "⚙", x + 4, 90, 16f, Font.PLAIN, GOLDHI); txt(g, "启动设置", x + 28, 90, 20f, Font.BOLD, TEXT); txt(g, "SETTINGS", x + 122, 90, 9f, Font.BOLD, DIM);
            // runtime panel
            panel(g, x, 108, W - x - 22, 250, false);
            txt(g, "运行与渲染", x + 16, 134, 11f, Font.BOLD, GOLD);
            // memory row
            int y = 158; txt(g, "运行内存", x + 16, y + 14, 12f, Font.BOLD, TEXT); txt(g, "分配给游戏的最大内存；默认 8 GB，过高可能挤占系统", x + 16, y + 30, 10f, Font.PLAIN, DIM);
            rMemMinus = new Rectangle(W - 190, y + 4, 28, 28); rMemPlus = new Rectangle(W - 80, y + 4, 28, 28);
            button(g, rMemMinus, "−", false, in(rMemMinus), false); button(g, rMemPlus, "+", false, in(rMemPlus), false);
            ctxt(g, memoryGB + " GB", W - 122, y + 24, 12f, Font.BOLD, GOLDHI);
            g.setColor(A(LINE, .5f)); g.fillRect(x + 16, y + 48, W - x - 54, 1);
            // render row: OpenGL / DirectX 11 / DirectX 12 (APIRender)
            y = 222; txt(g, "渲染方式", x + 16, y + 14, 12f, Font.BOLD, TEXT);
            txt(g, "DirectX 12 支持光影与更高帧率（推荐）；DirectX 11 不支持光影；OpenGL 为兼容回退。修改后需重启游戏；首次使用 DX 请启动两次。", x + 16, y + 30, 9.2f, Font.PLAIN, DIM);
            int bw = 82, bh = 32, bx = W - 38 - (bw * 3 + 12), by = y + 3;
            rRenderGL = new Rectangle(bx, by, bw, bh);
            rRenderDX11 = new Rectangle(bx + bw + 6, by, bw, bh);
            rRenderDX12 = new Rectangle(bx + (bw + 6) * 2, by, bw, bh);
            drawRenderBtn(g, rRenderGL, "OpenGL", "opengl".equals(renderMode));
            drawRenderBtn(g, rRenderDX11, "DX11", "dx11".equals(renderMode));
            drawRenderBtn(g, rRenderDX12, "DX12", "dx12".equals(renderMode));
            g.setColor(A(LINE, .5f)); g.fillRect(x + 16, y + 48, W - x - 54, 1);
            // auto update
            y = 286; txt(g, "启动时自动检查更新", x + 16, y + 14, 12f, Font.BOLD, TEXT); txt(g, "连接 GZL 网关获取最新版本号与更新日志", x + 16, y + 30, 10f, Font.PLAIN, DIM);
            rAuto = new Rectangle(W - 66, y + 6, 44, 22); drawSwitch(g, rAuto, autoCheck);
            // display panel
            panel(g, x, 372, W - x - 22, 196, false);
            txt(g, "显示", x + 16, 398, 11f, Font.BOLD, GOLD);
            y = 418; txt(g, "全屏显示", x + 16, y + 14, 12f, Font.BOLD, TEXT); txt(g, "启动游戏时写入 options.txt；关闭后以窗口模式运行", x + 16, y + 30, 10f, Font.PLAIN, DIM);
            rFs = new Rectangle(W - 66, y + 6, 44, 22); drawSwitch(g, rFs, fullscreen);
            g.setColor(A(LINE, .5f)); g.fillRect(x + 16, y + 48, W - x - 54, 1);
            y = 482; txt(g, "全屏分辨率", x + 16, y + 14, 12f, Font.BOLD, TEXT); txt(g, "从当前显示器支持的模式中选择；启动前写入 options.txt", x + 16, y + 30, 10f, Font.PLAIN, DIM);
            rResPrev = new Rectangle(W - 252, y + 2, 28, 32); rResNext = new Rectangle(W - 56, y + 2, 28, 32);
            button(g, rResPrev, "‹", false, in(rResPrev), false); button(g, rResNext, "›", false, in(rResNext), false);
            rr(g, W - 220, y + 2, 160, 32, 8, C(0x0D1722)); g.setColor(A(GOLD, .5f)); g.draw(new RoundRectangle2D.Float(W - 220, y + 2, 160, 32, 8, 8));
            String rlabel = resolution.replace("@", " · ").replace(":24", " Hz"); ctxt(g, rlabel, W - 140, y + 23, 11f, Font.PLAIN, TEXT);
            // footer hint & buttons
            txt(g, "启动脚本：launch.ps1 · 游戏目录：" + gameDir, x + 4, 592, 10f, Font.PLAIN, DIM);
            rSite = new Rectangle(x, 608, 110, 32); button(g, rSite, "官方网站", false, in(rSite), false);
            rAccount = new Rectangle(x + 122, 608, 110, 32); button(g, rAccount, "账号中心", false, in(rAccount), false);
            rGameDir = new Rectangle(x + 244, 608, 138, 32); button(g, rGameDir, "更改游戏目录…", false, in(rGameDir), false);
        }
        void drawSwitch(Graphics2D g, Rectangle r, boolean on) {
            rr(g, r.x, r.y, r.width, r.height, 11, on ? C(0x1E7A54) : C(0x2C2227)); g.setColor(on ? A(GREEN, .8f) : C(0x5A3A3E)); g.draw(new RoundRectangle2D.Float(r.x, r.y, r.width, r.height, 11, 11));
            int kx = on ? r.x + r.width - 19 : r.x + 3; g.setColor(on ? C(0xE8FFF2) : C(0xC8CFD6)); g.fillOval(kx, r.y + 3, 16, 16);
        }

        void drawRenderBtn(Graphics2D g, Rectangle r, String label, boolean on) {
            boolean hv = in(r);
            rr(g, r.x, r.y, r.width, r.height, 8, on ? A(GOLD, .20f) : (hv ? C(0x233548) : C(0x101A25)));
            g.setColor(on ? GOLDHI : (hv ? A(GOLD, .6f) : A(LINE, .9f))); g.setStroke(new BasicStroke(on ? 1.4f : 1f));
            g.draw(new RoundRectangle2D.Float(r.x, r.y, r.width, r.height, 8, 8));
            ctxt(g, label, r.x + r.width / 2f, r.y + 21, 11f, on ? Font.BOLD : Font.PLAIN, on ? GOLDHI : (hv ? TEXT : MUTED));
        }

        void paintUpdates(Graphics2D g, int x, int W, int H) {
            txt(g, "▤", x + 4, 90, 16f, Font.PLAIN, GOLDHI); txt(g, "更新日志", x + 28, 90, 20f, Font.BOLD, TEXT); txt(g, "RELEASE NOTES", x + 140, 90, 9f, Font.BOLD, DIM);
            panel(g, x, 108, 170, 92, false); txt(g, "当前版本", x + 14, 132, 10f, Font.PLAIN, DIM); txt(g, "v" + localVersion, x + 14, 161, 20f, Font.BOLD, GREEN); txt(g, localHash.length() > 12 ? localHash.substring(0, 12) + "…" : "本地客户端", x + 14, 180, 9f, Font.PLAIN, MUTED);
            panel(g, x + 182, 108, 170, 92, "available".equals(updatePhase)); txt(g, "最新版本", x + 196, 132, 10f, Font.PLAIN, DIM); txt(g, remoteVersion.isEmpty() ? "—" : "v" + remoteVersion, x + 196, 161, 20f, Font.BOLD, "available".equals(updatePhase) ? AMBER : GOLDHI);
            String sub = "available".equals(updatePhase) ? "发现新版本" : ("checking".equals(updatePhase) ? "检查中…" : ("failed".equals(updatePhase) ? "无法连接更新服务器" : (remoteVersion.isEmpty() ? "未检查" : "已是最新"))); txt(g, sub, x + 196, 180, 9f, Font.PLAIN, MUTED);
            panel(g, x + 364, 108, W - x - 22 - 364, 92, false); txt(g, "更新操作", x + 378, 132, 10f, Font.PLAIN, DIM);
            rCheck2 = new Rectangle(x + 378, 146, 112, 34); button(g, rCheck2, "检查更新", false, in(rCheck2), false);
            if ("available".equals(updatePhase)) { rDownload = new Rectangle(x + 500, 146, 112, 34); button(g, rDownload, "前往下载", true, in(rDownload), false); }
            panel(g, x, 214, W - x - 22, 360, false); txt(g, "版本说明", x + 16, 240, 11f, Font.BOLD, GOLD); txt(g, "v" + (remoteVersion.isEmpty() ? localVersion : remoteVersion), x + 84, 240, 10f, Font.PLAIN, MUTED);
            g.setColor(A(LINE, .5f)); g.fillRect(x + 16, 252, W - x - 54, 1);
            String notes = remoteNotes.isEmpty() ? "暂无更新说明，请点击“检查更新”获取最新日志。" : remoteNotes;
            g.setFont(font(12f, Font.PLAIN)); g.setColor(MUTED); int ny = 278; int maxW = W - x - 60;
            for (String para : notes.split("\n")) { if (para.trim().isEmpty()) { ny += 8; continue; } for (String line : wrap(g, para, maxW)) { if (ny > 556) break; g.drawString(line, x + 18, ny); ny += 23; } }
            txt(g, "提示：Windows 版由 BAT 启动本启动器，再由启动器调用 launch.ps1 启动游戏；源码仓库见 GitHub。", x + 4, 604, 10f, Font.PLAIN, DIM);
        }

        void paintLogs(Graphics2D g, int W, int H) {
            g.setColor(new Color(2, 4, 6, 190)); g.fillRect(0, 0, W, H);
            int pw = 780, ph = 500, px = (W - pw) / 2, py = (H - ph) / 2;
            panel(g, px, py, pw, ph, true);
            txt(g, "运行日志", px + 18, py + 32, 14f, Font.BOLD, TEXT); txt(g, logs.length + " 行", px + 96, py + 32, 10f, Font.PLAIN, DIM);
            rLogClose = new Rectangle(px + pw - 78, py + 14, 62, 28); button(g, rLogClose, "关闭", false, in(rLogClose), false);
            g.setColor(A(LINE, .5f)); g.fillRect(px + 16, py + 50, pw - 32, 1);
            g.setFont(font(10.5f, Font.PLAIN)); int y = py + 70;
            int start = Math.max(0, logs.length - 36);
            for (int i = start; i < logs.length && y < py + ph - 16; i++) { String line = logs[i]; g.setColor(line.contains("ERROR") || line.contains("Exception") ? REDHI : (line.contains("[steel") ? GOLDHI : MUTED)); g.drawString(line.length() > 120 ? line.substring(0, 120) : line, px + 18, y); y += 12; }
        }

        // ==================== 账号弹窗（JDialog；列表/按钮自绘，输入框为真实 JTextField / JPasswordField） ====================
        static class AccountDialog extends JDialog {
            final LauncherPanel host;
            final AccountPanel content;
            AccountDialog(LauncherPanel host) {
                super(host.frame, "GZL 账号", true);
                this.host = host;
                setUndecorated(true);
                setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
                setResizable(false);
                setBackground(C(0x070B10));
                content = new AccountPanel(host, this);
                setContentPane(content);
                setSize(AccountPanel.W, AccountPanel.H);
                setLocationRelativeTo(host.frame);
                getRootPane().registerKeyboardAction(e -> requestClose(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
                addWindowListener(new WindowAdapter() {
                    public void windowClosing(WindowEvent e) { requestClose(); }
                    public void windowOpened(WindowEvent e) { content.focusInitial(); }
                });
            }
            void requestClose() {
                if (host.accountBusy) return; // 登录请求中不可关闭
                host.closeAccountDialog();
            }
            void refresh() {
                content.syncBusyState();
                content.repaint();
            }
        }

        static class AccountPanel extends JPanel {
            static final int W = 640, H = 600;
            static final Rectangle R_CLOSE = new Rectangle(W - 52, 14, 34, 34);
            static final Rectangle R_LOGOUT = new Rectangle(W - 24 - 16 - 122, 98, 122, 32);
            static final Rectangle R_LIST = new Rectangle(24, 194, 592, 168);
            static final int ROW_H = 48, ROW_GAP = 5, VISIBLE_ROWS = 3;
            static final Rectangle R_ACCOUNT = new Rectangle(24, 410, 592, 38);
            static final Rectangle R_PASSWORD = new Rectangle(24, 456, 592, 38);
            static final Rectangle R_LOGIN = new Rectangle(24, 504, 592, 42);
            final LauncherPanel host; final AccountDialog dialog;
            final JTextField accountField = new JTextField();
            final JPasswordField passwordField = new JPasswordField();
            final List<RowHit> hits = new ArrayList<>();
            int mouseX = -1, mouseY = -1, scroll = 0;
            boolean wasBusy = false;

            static class RowHit {
                final Rectangle row, del; final String id;
                RowHit(Rectangle row, Rectangle del, String id) { this.row = row; this.del = del; this.id = id; }
            }

            AccountPanel(LauncherPanel host, AccountDialog dialog) {
                this.host = host; this.dialog = dialog;
                setLayout(null);
                setOpaque(true);
                setBackground(C(0x070B10));
                setPreferredSize(new Dimension(W, H));
                setupField(accountField, "邮箱或用户名");
                setupField(passwordField, "密码");
                accountField.setBounds(R_ACCOUNT);
                passwordField.setBounds(R_PASSWORD);
                add(accountField); add(passwordField);
                accountField.addActionListener(e -> attemptLogin());
                passwordField.addActionListener(e -> attemptLogin());
                ensureCurrentVisible();
                computeHits();
                MouseAdapter ma = new MouseAdapter() {
                    public void mouseMoved(MouseEvent e) { mouseX = e.getX(); mouseY = e.getY(); updateCursor(); repaint(); }
                    public void mouseExited(MouseEvent e) { mouseX = -1; mouseY = -1; setCursor(Cursor.getDefaultCursor()); repaint(); }
                    public void mousePressed(MouseEvent e) { if (e.getButton() == MouseEvent.BUTTON1) { mouseX = e.getX(); mouseY = e.getY(); click(e.getX(), e.getY()); } }
                };
                addMouseListener(ma); addMouseMotionListener(ma);
                addMouseWheelListener(e -> {
                    if (!R_LIST.contains(e.getX(), e.getY())) return;
                    scrollBy(e.getWheelRotation() < 0 ? -1 : 1);
                    e.consume();
                });
            }

            void setupField(JTextField f, String placeholder) {
                if (f instanceof JPasswordField) {
                    ((JPasswordField) f).setUI(new BasicPasswordFieldUI());
                    ((JPasswordField) f).setEchoChar('\u2022');
                } else {
                    f.setUI(new BasicTextFieldUI());
                }
                f.setOpaque(false); // 背景/边框/占位符由父面板统一绘制，保证与启动器深色风格一致
                f.setBorder(BorderFactory.createEmptyBorder(9, 15, 9, 15));
                f.setFont(font(13f, Font.PLAIN));
                f.setForeground(TEXT);
                f.setDisabledTextColor(MUTED);
                f.setCaretColor(GOLDHI);
                f.setSelectionColor(C(0x2A4A66));
                f.setSelectedTextColor(Color.WHITE);
                f.putClientProperty("placeholder", placeholder);
                f.addFocusListener(new FocusAdapter() {
                    public void focusGained(FocusEvent e) { repaint(); }
                    public void focusLost(FocusEvent e) { repaint(); }
                });
                f.getDocument().addDocumentListener(new DocumentListener() {
                    public void insertUpdate(DocumentEvent e) { repaint(); }
                    public void removeUpdate(DocumentEvent e) { repaint(); }
                    public void changedUpdate(DocumentEvent e) { repaint(); }
                });
            }

            void ensureCurrentVisible() {
                if (host == null) return;
                int idx = -1;
                for (int i = 0; i < host.accounts.size(); i++) if (host.accounts.get(i).id.equalsIgnoreCase(host.currentId)) { idx = i; break; }
                int max = Math.max(0, host.accounts.size() - VISIBLE_ROWS);
                scroll = idx >= VISIBLE_ROWS ? Math.min(idx - VISIBLE_ROWS + 1, max) : Math.min(scroll, max);
                scroll = Math.max(0, Math.min(scroll, max));
            }
            void scrollBy(int d) {
                if (host == null) return;
                int max = Math.max(0, host.accounts.size() - VISIBLE_ROWS);
                scroll = Math.max(0, Math.min(max, scroll + d));
                computeHits();
                updateCursor();
                repaint();
            }
            void computeHits() {
                hits.clear();
                if (host == null) return;
                int max = Math.max(0, host.accounts.size() - VISIBLE_ROWS);
                if (scroll > max) scroll = max;
                if (scroll < 0) scroll = 0;
                int rowX = R_LIST.x + 6, rowW = R_LIST.width - 12, y0 = R_LIST.y + 7;
                for (int i = scroll; i < host.accounts.size() && i < scroll + VISIBLE_ROWS; i++) {
                    Account a = host.accounts.get(i);
                    int y = y0 + (i - scroll) * (ROW_H + ROW_GAP);
                    Rectangle row = new Rectangle(rowX, y, rowW, ROW_H);
                    Rectangle del = new Rectangle(rowX + rowW - 54, y + 10, 46, 28);
                    hits.add(new RowHit(row, del, a.id));
                }
            }
            boolean in(Rectangle r) { return mouseX >= r.x && mouseX <= r.x + r.width && mouseY >= r.y && mouseY <= r.y + r.height; }
            boolean clickableAt(int x, int y) {
                if (R_CLOSE.contains(x, y)) return true;
                if (host == null || host.accountBusy) return false;
                if (R_LOGIN.contains(x, y)) return true;
                if (host.currentAccount() != null && R_LOGOUT.contains(x, y)) return true;
                for (RowHit h : hits) if (h.row.contains(x, y) || h.del.contains(x, y)) return true;
                return false;
            }
            void updateCursor() { setCursor(clickableAt(mouseX, mouseY) ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor()); }
            void focusInitial() {
                if (accountField.getText() == null || accountField.getText().isEmpty()) accountField.requestFocusInWindow();
                else passwordField.requestFocusInWindow();
            }
            /** 同步登录中状态：禁用输入框；登录结束后把焦点放回合适位置。 */
            void syncBusyState() {
                boolean busy = host != null && host.accountBusy;
                boolean enabled = !busy;
                if (accountField.isEnabled() != enabled) {
                    accountField.setEnabled(enabled);
                    passwordField.setEnabled(enabled);
                    if (enabled && wasBusy && host != null && !host.accountError.isEmpty()) {
                        if (passwordField.getPassword().length > 0) { passwordField.requestFocusInWindow(); passwordField.selectAll(); }
                        else accountField.requestFocusInWindow();
                    }
                }
                wasBusy = busy;
                repaint();
            }
            void attemptLogin() {
                if (host == null || host.accountBusy) return;
                String name = accountField.getText() == null ? "" : accountField.getText().trim();
                char[] pw = passwordField.getPassword();
                try {
                    if (name.isEmpty()) { host.setAccountError("请输入 GZL 邮箱或用户名"); accountField.requestFocusInWindow(); return; }
                    if (pw.length == 0) { host.setAccountError("请输入密码"); passwordField.requestFocusInWindow(); return; }
                    host.startLogin(name, new String(pw));
                } finally { Arrays.fill(pw, '\0'); }
            }
            void click(int x, int y) {
                if (host == null) return;
                if (R_CLOSE.contains(x, y)) { if (dialog != null) dialog.requestClose(); return; }
                if (host.accountBusy) return; // 登录中禁用所有按钮
                if (R_LOGIN.contains(x, y)) { attemptLogin(); return; }
                if (host.currentAccount() != null && R_LOGOUT.contains(x, y)) { host.logoutAccount(); return; }
                computeHits();
                for (RowHit h : hits) {
                    if (h.del.contains(x, y)) { host.removeAccount(h.id); return; }
                    if (h.row.contains(x, y)) { host.switchAccount(h.id); return; }
                }
            }

            @Override protected void paintComponent(Graphics g0) {
                super.paintComponent(g0);
                Graphics2D g = (Graphics2D) g0.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                paintAll(g);
                g.dispose();
            }

            /** 离线快照：不创建窗口/peer，先画自绘内容再画真实输入框子组件。 */
            void snapshot(String path) {
                BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = img.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                paintAll(g);
                paintChildren(g);
                g.dispose();
                try { ImageIO.write(img, "png", new File(path)); } catch (Exception ignored) {}
            }

            void paintFieldBg(Graphics2D g, Rectangle r, JTextField f, String placeholder) {
                boolean focus = f.isFocusOwner();
                boolean enabled = f.isEnabled();
                rr(g, r.x, r.y, r.width, r.height, 9, focus ? C(0x0E1A26) : C(0x0A121B));
                g.setColor(focus ? GOLDHI : A(LINE, .9f)); g.setStroke(new BasicStroke(focus ? 1.4f : 1f));
                g.draw(new RoundRectangle2D.Float(r.x, r.y, r.width, r.height, 9, 9));
                boolean empty;
                if (f instanceof JPasswordField) empty = ((JPasswordField) f).getPassword().length == 0;
                else empty = f.getText() == null || f.getText().isEmpty();
                if (empty) {
                    if (f.getClientProperty("placeholder") != null) placeholder = String.valueOf(f.getClientProperty("placeholder"));
                    txt(g, placeholder, r.x + 16, r.y + 24, 11.5f, Font.PLAIN, enabled ? DIM : C(0x56616C));
                }
            }

            void paintAll(Graphics2D g) {
                computeHits();
                boolean busy = host != null && host.accountBusy;
                Account cur = host == null ? null : host.currentAccount();
                boolean loggedIn = cur != null;
                // 背景
                g.setPaint(new GradientPaint(0, 0, C(0x0C141D), W, H, C(0x05080C))); g.fillRect(0, 0, W, H);
                g.setPaint(new RadialGradientPaint(new Point2D.Float(W * .78f, 60), 360, new float[]{0f, 1f}, new Color[]{A(C(0x1D3A55), .35f), A(C(0x1D3A55), 0f)}));
                g.fillRect(0, 0, W, H);
                g.setColor(A(GOLD, .55f)); g.setStroke(new BasicStroke(1f)); g.draw(new RoundRectangle2D.Float(.5f, .5f, W - 1, H - 1, 14, 14));

                // 标题栏
                rr(g, 24, 16, 36, 36, 10, C(0x2B2312)); g.setColor(GOLDHI); g.setStroke(new BasicStroke(1.3f)); g.draw(new RoundRectangle2D.Float(24, 16, 36, 36, 10, 10));
                ctxt(g, "盾", 42, 40, 16f, Font.BOLD, GOLDHI);
                txt(g, "GZL 账号", 72, 34, 17f, Font.BOLD, TEXT);
                txt(g, "登录一次，启动游戏免登录 · 不保存密码", 72, 51, 9.5f, Font.PLAIN, DIM);
                boolean closeHover = in(R_CLOSE);
                if (closeHover) rr(g, R_CLOSE.x, R_CLOSE.y, R_CLOSE.width, R_CLOSE.height, 9, C(0x1B2836));
                ctxt(g, "×", R_CLOSE.x + R_CLOSE.width / 2f, R_CLOSE.y + 24, 18f, Font.PLAIN, busy ? DIM : (closeHover ? REDHI : MUTED));
                g.setColor(A(LINE, .55f)); g.fillRect(24, 66, W - 48, 1);

                // 当前账号卡片
                panel(g, 24, 76, W - 48, 82, loggedIn);
                if (loggedIn) {
                    g.setColor(C(0x2B3A2E)); g.fillOval(40, 95, 42, 42); g.setColor(A(GOLD, .75f)); g.setStroke(new BasicStroke(1.2f)); g.drawOval(40, 95, 42, 42);
                    ctxt(g, cur.username.isEmpty() ? "?" : cur.username.substring(0, 1).toUpperCase(Locale.ROOT), 61, 122, 17f, Font.BOLD, GOLDHI);
                    txt(g, "● 当前账号", 96, 100, 9f, Font.PLAIN, GREEN);
                    g.setFont(font(15f, Font.BOLD));
                    txt(g, ellipsis(g, cur.username, 360), 96, 121, 15f, Font.BOLD, TEXT);
                    g.setFont(font(10f, Font.PLAIN));
                    txt(g, ellipsis(g, cur.email.isEmpty() ? "GZL 账号（未返回邮箱）" : cur.email, 360), 96, 137, 10f, Font.PLAIN, MUTED);
                    boolean loh = in(R_LOGOUT) && !busy;
                    button(g, R_LOGOUT, "退出当前账号", false, loh, busy);
                } else {
                    g.setColor(C(0x3B4C5C)); g.fillOval(40, 95, 42, 42); g.setColor(A(GOLD, .45f)); g.setStroke(new BasicStroke(1.2f)); g.drawOval(40, 95, 42, 42);
                    ctxt(g, "?", 61, 122, 17f, Font.BOLD, MUTED);
                    txt(g, "未登录", 96, 112, 15f, Font.BOLD, TEXT);
                    txt(g, "在下方输入 GZL 账号和密码登录", 96, 131, 10f, Font.PLAIN, MUTED);
                    rtxt(g, "登录后启动游戏将自动登录", W - 40, 131, 9.5f, Font.PLAIN, DIM);
                }

                // 已保存账号
                int count = host == null ? 0 : host.accounts.size();
                txt(g, "已保存账号", 28, 186, 11f, Font.BOLD, GOLD);
                txt(g, "（" + count + "）", 94, 186, 9.5f, Font.PLAIN, DIM);
                rtxt(g, count > VISIBLE_ROWS ? "共 " + count + " 个 · 在列表上滚轮查看更多" : "点击账号即可切换，无需再输入密码", W - 28, 186, 9.5f, Font.PLAIN, DIM);
                rr(g, R_LIST.x, R_LIST.y, R_LIST.width, R_LIST.height, 12, C(0x0A121A));
                g.setColor(A(LINE, .7f)); g.setStroke(new BasicStroke(1f)); g.draw(new RoundRectangle2D.Float(R_LIST.x, R_LIST.y, R_LIST.width, R_LIST.height, 12, 12));
                if (host == null || host.accounts.isEmpty()) {
                    ctxt(g, "还没有已保存的账号", W / 2f, 270, 12f, Font.PLAIN, MUTED);
                    ctxt(g, "在下方输入 GZL 邮箱 / 用户名和密码登录，成功后会自动保存", W / 2f, 292, 9.5f, Font.PLAIN, DIM);
                } else {
                    for (RowHit h : hits) {
                        Account a = host.findAccount(h.id);
                        if (a == null) continue;
                        boolean isCur = a.id.equalsIgnoreCase(host.currentId);
                        boolean hov = in(h.row) && !busy;
                        boolean delHov = in(h.del) && !busy;
                        rr(g, h.row.x, h.row.y, h.row.width, h.row.height, 9, hov ? C(0x152434) : C(0x0E1823));
                        g.setColor(isCur ? A(GOLD, .6f) : (hov ? A(GOLD, .45f) : A(LINE, .6f))); g.setStroke(new BasicStroke(isCur ? 1.3f : 1f));
                        g.draw(new RoundRectangle2D.Float(h.row.x, h.row.y, h.row.width, h.row.height, 9, 9));
                        if (isCur) rr(g, h.row.x, h.row.y + 11, 3, 26, 2, GOLDHI);
                        // 头像
                        int av = 28;
                        rr(g, h.row.x + 12, h.row.y + 10, av, av, 8, isCur ? C(0x2B3A2E) : C(0x1A2836));
                        g.setColor(isCur ? A(GOLD, .7f) : A(LINE, .8f)); g.setStroke(new BasicStroke(1f));
                        g.draw(new RoundRectangle2D.Float(h.row.x + 12, h.row.y + 10, av, av, 8, 8));
                        ctxt(g, a.username.isEmpty() ? "?" : a.username.substring(0, 1).toUpperCase(Locale.ROOT), h.row.x + 12 + av / 2f, h.row.y + 29, 11f, Font.BOLD, isCur ? GOLDHI : MUTED);
                        // 右侧徽标（当前 / 已过期）
                        String badge = isCur ? "当前" : ((a.expired() || a.token.isEmpty()) ? "已过期" : "");
                        Color badgeColor = isCur ? GOLDHI : AMBER;
                        g.setFont(font(9f, Font.PLAIN));
                        int badgeW = badge.isEmpty() ? 0 : g.getFontMetrics().stringWidth(badge) + 16;
                        int badgeX = badgeW > 0 ? h.del.x - badgeW - 8 : h.del.x;
                        int textMax = Math.max(48, badgeX - (h.row.x + 50) - 8);
                        g.setFont(font(12.5f, Font.BOLD));
                        txt(g, ellipsis(g, a.username, textMax), h.row.x + 50, h.row.y + 21, 12.5f, Font.BOLD, isCur ? Color.WHITE : TEXT);
                        g.setFont(font(9.5f, Font.PLAIN));
                        txt(g, ellipsis(g, a.email.isEmpty() ? "GZL 账号" : a.email, textMax), h.row.x + 50, h.row.y + 37, 9.5f, Font.PLAIN, MUTED);
                        if (badgeW > 0) {
                            rr(g, badgeX, h.row.y + 14, badgeW, 20, 10, isCur ? A(GOLD, .14f) : A(AMBER, .12f));
                            g.setColor(A(badgeColor, .55f)); g.setStroke(new BasicStroke(1f));
                            g.draw(new RoundRectangle2D.Float(badgeX, h.row.y + 14, badgeW, 20, 10, 10));
                            ctxt(g, badge, badgeX + badgeW / 2f, h.row.y + 28, 9f, Font.PLAIN, badgeColor);
                        }
                        // 删除按钮
                        rr(g, h.del.x, h.del.y, h.del.width, h.del.height, 7, delHov ? C(0x3A1E1E) : C(0x111B25));
                        g.setColor(delHov ? A(REDHI, .8f) : A(LINE, .8f)); g.setStroke(new BasicStroke(1f));
                        g.draw(new RoundRectangle2D.Float(h.del.x, h.del.y, h.del.width, h.del.height, 7, 7));
                        ctxt(g, "删除", h.del.x + h.del.width / 2f, h.del.y + 19, 9.5f, Font.PLAIN, busy ? DIM : (delHov ? REDHI : MUTED));
                    }
                    if (count > 0 && count < VISIBLE_ROWS) {
                        int usedBottom = R_LIST.y + 7 + count * (ROW_H + ROW_GAP) - ROW_GAP;
                        int hy = (usedBottom + R_LIST.y + R_LIST.height) / 2 + 4;
                        ctxt(g, "可继续添加更多账号，登录后自动保存于此", W / 2f, hy, 9.5f, Font.PLAIN, DIM);
                    }
                }

                // 添加账号 / 登录
                txt(g, "添加账号 / 登录", 28, 398, 11f, Font.BOLD, GOLD);
                rtxt(g, "密码仅用于本次登录，不会保存到本机", W - 28, 398, 9.5f, Font.PLAIN, DIM);
                paintFieldBg(g, R_ACCOUNT, accountField, "邮箱或用户名");
                paintFieldBg(g, R_PASSWORD, passwordField, "密码");
                boolean hoverLogin = in(R_LOGIN) && !busy;
                button(g, R_LOGIN, busy ? "正在登录…" : "登录并保存账号", true, hoverLogin, busy);
                String msg = host == null ? "" : (host.accountError.isEmpty() ? host.accountNotice : host.accountError);
                Color mc = (host != null && !host.accountError.isEmpty()) ? REDHI : GREEN;
                if (msg.isEmpty()) {
                    txt(g, "登录成功后切换到该账号并写入游戏免登录文件；启动游戏时自动登录。", 28, 570, 9.5f, Font.PLAIN, DIM);
                } else {
                    g.setFont(font(10.5f, Font.PLAIN));
                    List<String> lines = wrap(g, msg, W - 56);
                    int my = 568;
                    for (int i = 0; i < lines.size() && i < 2; i++) { txt(g, lines.get(i), 28, my, 10.5f, Font.PLAIN, mc); my += 16; }
                }
            }
        }
    }
}
