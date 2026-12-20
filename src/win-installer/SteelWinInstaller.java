import javax.imageio.ImageIO;
import javax.net.ssl.*;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.util.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.*;

/**
 * 钢铁战役 Windows 在线安装器（Java Swing，无外部依赖；由 安装钢铁战役.bat 用内置运行环境启动）。
 * 从 GitHub Release v1.3.23 下载 3 个分卷 → 校验 SHA256 → 合并 → 解压 → 安装到目标目录（默认 %LOCALAPPDATA%\GZL\BattleOfSteel）
 * → 保留 saves/、config/、options.txt、logs/ → 启动 启动钢铁战役.bat。
 */
public class SteelWinInstaller {
    static final String VERSION = "1.3.23";
    static final String BASE = "https://github.com/Seavonnt/battle-of-steel/releases/download/v1.3.23/";
    static final String RELEASE = "https://github.com/Seavonnt/battle-of-steel/releases/tag/v1.3.23";
    static final String[] PARTS = {"BattleOfSteel-windows-v1.3.23.zip.partaa", "BattleOfSteel-windows-v1.3.23.zip.partab", "BattleOfSteel-windows-v1.3.23.zip.partac"};
    static final long[] SIZES = {1887436800L, 1887436800L, 164189825L};
    static final String[] HASHES = {"443757ae5e287e50bc143b515ea1761587045896444d92c33be1c4c77ec1d351", "44318bf4ff7ed9bfc80ae4bcd386e41e351b02d3932b1a5bce1670916cfbfc54", "49eb0d928874d8d4ae247480d6542a8da436785bd1db85309a77a68a61c8466c"};
    static final String ZIP_HASH = "64b2038ceff332ca978735ac9f55573e96bcf4865c2f4fe0a26e7d004a79df01";
    static final long ZIP_SIZE = 3939063425L;

    public static void main(String[] args) {
        String snap = null; String phase = "idle";
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--snapshot") && i + 1 < args.length) snap = args[++i];
            else if (args[i].equals("--phase") && i + 1 < args.length) phase = args[++i];
        }
        if (snap != null) {
            System.setProperty("java.awt.headless", "true");
            InstallerPanel p = new InstallerPanel(null, true, phase);
            p.setSize(760, 520); p.doLayout(); p.snapshot(snap); return;
        }
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) {}
        if ("1".equals(System.getenv("STEEL_INSTALLER_HIDDEN"))) {
            // 测试用：不显示窗口，仅运行安装流程（由 STEEL_INSTALLER_AUTO_INSTALL=1 触发）
            SwingUtilities.invokeLater(() -> { InstallerPanel p = new InstallerPanel(null, false, "idle"); p.setSize(760, 520); p.doLayout(); });
        } else {
            SwingUtilities.invokeLater(() -> new InstallerFrame().setVisible(true));
        }
    }

    static class InstallerFrame extends JFrame {
        final InstallerPanel panel;
        InstallerFrame() {
            super("安装钢铁战役");
            setUndecorated(true);
            panel = new InstallerPanel(this, false, "idle");
            setContentPane(panel);
            setSize(760, 520);
            setLocationRelativeTo(null);
            setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
            MouseAdapter drag = new MouseAdapter() {
                Point start, origin;
                public void mousePressed(MouseEvent e) { if (e.getY() <= 42) { start = e.getLocationOnScreen(); origin = getLocation(); } }
                public void mouseDragged(MouseEvent e) { if (start != null) setLocation(origin.x + e.getXOnScreen() - start.x, origin.y + e.getYOnScreen() - start.y); }
                public void mouseReleased(MouseEvent e) { start = null; }
            };
            panel.addMouseListener(drag); panel.addMouseMotionListener(drag);
        }
    }

    static class InstallerPanel extends JPanel {
        final InstallerFrame frame; final boolean snapshot;
        volatile String phase = "idle";
        volatile double progress = 0;
        volatile String status = "准备安装", detail = "", error = null;
        volatile long downloaded = 0, totalBytes = 0;
        volatile double speed = 0;
        volatile boolean running = false;
        volatile boolean cancelled = false;
        String targetDir;
        String installedPath = "", existingPath = "";
        long freeBytes = 0;
        long startedAt = 0, lastSpeedAt = 0, lastSpeedBytes = 0;
        int mouseX = -1, mouseY = -1;
        Thread worker;
        HttpURLConnection currentConn;
        Rectangle rInstall = new Rectangle(), rCancel = new Rectangle(), rRetry = new Rectangle(), rOpen = new Rectangle(), rFolder = new Rectangle(), rRelease = new Rectangle(), rClose = new Rectangle();
        String testParts = "", testSizes = "", testSkip = "";
        boolean testMode = false;

        InstallerPanel(InstallerFrame frame, boolean snapshot, String mockPhase) {
            this.frame = frame; this.snapshot = snapshot;
            setPreferredSize(new Dimension(760, 520));
            Map<String, String> env = System.getenv();
            testParts = env.getOrDefault("STEEL_INSTALLER_TEST_PARTS", "");
            testSizes = env.getOrDefault("STEEL_INSTALLER_TEST_SIZES", "");
            testSkip = env.getOrDefault("STEEL_INSTALLER_TEST_SKIP_HASH", "");
            testMode = !testParts.isEmpty();
            String def = env.get("STEEL_INSTALLER_APPS_DIR");
            if (def == null || def.isEmpty()) {
                String la = env.get("LOCALAPPDATA");
                File base = (la != null && !la.isEmpty()) ? new File(la) : new File(System.getProperty("user.home"), "AppData/Local");
                def = new File(new File(base, "GZL"), "BattleOfSteel").getPath();
            }
            targetDir = def;
            freeBytes = new File(targetDir).getUsableSpace();
            existingPath = detectExisting();
            if (snapshot) {
                this.phase = mockPhase;
                if (mockPhase.equals("downloading")) { progress = 0.42; status = "正在下载游戏包（2/3）…"; detail = "已下载 2.31 / 3.66 GB · 22.4 MB/s"; downloaded = 2_481_000_000L; totalBytes = 3_936_063_425L; speed = 23_500_000; running = true; }
                else if (mockPhase.equals("done")) { progress = 1.0; status = "安装完成"; detail = "已安装到 " + targetDir + "；双击 启动钢铁战役.bat 打开启动器。"; installedPath = targetDir; }
                else if (mockPhase.equals("failed")) { status = "安装失败"; error = "下载失败：网络连接超时。可检查网络/代理后点击“重试”。"; }
                else if (mockPhase.equals("existing")) { status = "检测到已安装"; detail = "目标目录已有钢铁战役：" + targetDir + "。可重新安装/更新（保留存档与配置），或直接打开。"; existingPath = targetDir; }
            }
            MouseAdapter ma = new MouseAdapter() {
                public void mouseMoved(MouseEvent e) { mouseX = e.getX(); mouseY = e.getY(); repaint(); }
                public void mouseExited(MouseEvent e) { mouseX = -1; mouseY = -1; repaint(); }
                public void mousePressed(MouseEvent e) { if (e.getButton() == MouseEvent.BUTTON1) { mouseX = e.getX(); mouseY = e.getY(); click(e.getX(), e.getY()); } }
            };
            addMouseListener(ma); addMouseMotionListener(ma);
            if (!snapshot) {
                existingPath = detectExisting();
                if (env.getOrDefault("STEEL_INSTALLER_AUTO_INSTALL", "").equals("1")) {
                    new javax.swing.Timer(900, e -> { ((javax.swing.Timer) e.getSource()).stop(); startInstall(); }).start();
                }
                new javax.swing.Timer(33, e -> { if (running) repaint(); }).start();
            }
        }

        String detectExisting() {
            if (new File(targetDir, "启动钢铁战役.bat").exists() && new File(targetDir, "SteelLauncher.jar").exists()) return targetDir;
            return "";
        }
        boolean exists() { return !detectExisting().isEmpty(); }

        boolean in(Rectangle r) { return mouseX >= r.x && mouseX <= r.x + r.width && mouseY >= r.y && mouseY <= r.y + r.height; }
        void click(int x, int y) {
            if (rClose.contains(x, y)) { System.exit(0); return; }
            if (rInstall.contains(x, y)) { if (!running) startInstall(); return; }
            if (rRetry.contains(x, y)) { if (!running) startInstall(); return; }
            if (rCancel.contains(x, y)) { cancelInstall(); return; }
            if (rFolder.contains(x, y)) { chooseFolder(); return; }
            if (rOpen.contains(x, y)) { openInstalled(); return; }
            if (rRelease.contains(x, y)) { openUrl(RELEASE); return; }
        }
        void openUrl(String u) { try { Desktop.getDesktop().browse(new URI(u)); } catch (Exception ignored) {} }
        void openInstalled() {
            String p = installedPath.isEmpty() ? detectExisting() : installedPath;
            if (p.isEmpty()) return;
            try {
                File bat = new File(p, "启动钢铁战役.bat");
                if (bat.exists()) Desktop.getDesktop().open(new File(p));
            } catch (Exception ignored) {}
        }
        void chooseFolder() {
            if (running) return;
            JFileChooser fc = new JFileChooser(new File(targetDir).getParentFile() != null ? new File(targetDir).getParentFile() : new File("."));
            fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            fc.setDialogTitle("选择安装目录");
            fc.setApproveButtonText("选择此目录");
            if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                File f = fc.getSelectedFile();
                targetDir = f.getPath();
                freeBytes = new File(targetDir).getUsableSpace();
                existingPath = detectExisting();
                status = "准备安装"; detail = "将安装到：" + targetDir; error = null; phase = "idle"; progress = 0;
                repaint();
            }
        }

        // ---------- install workflow ----------
        void startInstall() {
            if (running) return;
            cancelled = false; running = true; error = null;
            phase = "downloading"; progress = 0; downloaded = 0; totalBytes = 0; speed = 0;
            status = "正在准备下载…"; detail = "准备连接 GitHub Releases…";
            freeBytes = new File(targetDir).getUsableSpace();
            if (freeBytes > 0 && freeBytes < 13_000_000_000L) {
                fail("磁盘空间不足：安装需要约 13 GB 空闲空间，当前可用 " + String.format("%.1f", freeBytes / 1073741824.0) + " GB。");
                return;
            }
            startedAt = System.currentTimeMillis(); lastSpeedAt = startedAt; lastSpeedBytes = 0;
            repaint();
            worker = new Thread(this::runInstall, "steel-installer"); worker.setDaemon(true); worker.start();
        }
        void fail(String msg) {
            System.err.println("[steel-installer] FAIL: " + msg);
            error = msg; phase = "failed"; running = false; status = "安装失败"; detail = msg;
            SwingUtilities.invokeLater(this::repaint);
        }
        void cancelInstall() {
            if (!running) return;
            cancelled = true;
            HttpURLConnection c = currentConn; if (c != null) { try { c.disconnect(); } catch (Exception ignored) {} }
            Thread w = worker; if (w != null) w.interrupt();
            running = false; phase = "cancelled"; status = "已取消"; detail = "下载已取消，可点击“重试”重新安装。";
            cleanupTemp(); repaint();
        }
        void cleanupTemp() { if (tempDir != null) { deleteTree(tempDir.toFile()); tempDir = null; } }
        static void deleteTree(File f) { try { if (f.isDirectory()) for (File c : f.listFiles()) deleteTree(c); f.delete(); } catch (Exception ignored) {} }

        Path tempDir;
        void runInstall() {
            try {
                tempDir = Files.createTempDirectory("steel-win-installer-");
                File zip = tempDir.resolve("BattleOfSteel.zip").toFile();
                boolean useTest = !testParts.isEmpty();
                String[] urls = useTest ? testParts.split(",") : null;
                long[] sizes = new long[useTest ? urls.length : SIZES.length];
                if (useTest) {
                    String[] ss = testSizes.split(",");
                    for (int i = 0; i < sizes.length; i++) sizes[i] = i < ss.length && !ss[i].isEmpty() ? Long.parseLong(ss[i]) : 0;
                } else System.arraycopy(SIZES, 0, sizes, 0, sizes.length);
                long total = 0; for (long s : sizes) total += s;
                totalBytes = total; downloaded = 0;
                boolean skipHash = testSkip.equals("1") || useTest;
                try (FileOutputStream out = new FileOutputStream(zip)) {
                    for (int i = 0; i < sizes.length; i++) {
                        if (cancelled) return;
                        final int idx = i; final int count = sizes.length;
                        SwingUtilities.invokeLater(() -> {
                            phase = "downloading"; status = "正在下载游戏包（" + (idx + 1) + "/" + count + "）…";
                            detail = "从 GitHub Releases 下载分卷；如长时间无速度，请检查网络或系统代理。";
                            repaint();
                        });
                        String u = useTest ? urls[i] : BASE + PARTS[i];
                        MessageDigest md = MessageDigest.getInstance("SHA-256");
                        long before = downloaded;
                        downloadPart(u, out, md, sizes[i], before, total);
                        if (cancelled) return;
                        if (!skipHash) {
                            String h = hex(md.digest());
                            if (!h.equalsIgnoreCase(HASHES[i])) { fail("分卷 " + (i + 1) + " 校验失败（SHA256 不匹配），请重试。"); return; }
                        }
                    }
                }
                // verify merged zip
                SwingUtilities.invokeLater(() -> { phase = "verifying"; progress = 0.74; status = "正在校验完整性…"; detail = "校验合并后的安装包（约 3.7 GB，可能需要几十秒）"; repaint(); });
                if (!skipHash) {
                    String h = sha256(zip);
                    if (!h.equalsIgnoreCase(ZIP_HASH)) { fail("合并后的安装包校验失败（SHA256 不匹配），请重新安装。"); return; }
                }
                // extract
                SwingUtilities.invokeLater(() -> { phase = "extracting"; progress = 0.80; status = "正在解压安装游戏…"; detail = "解压到 " + targetDir + "（保留已有存档/配置）"; repaint(); });
                File target = new File(targetDir);
                if (!target.exists() && !target.mkdirs()) { fail("无法创建安装目录：" + targetDir); return; }
                extractZip(zip, target, zip.length());
                if (cancelled) return;
                if (!new File(target, "启动钢铁战役.bat").exists() || !new File(target, "SteelLauncher.jar").exists()) { fail("解压后没有找到 启动钢铁战役.bat / SteelLauncher.jar，请重试。"); return; }
                installedPath = targetDir; existingPath = targetDir;
                SwingUtilities.invokeLater(() -> {
                    phase = "done"; progress = 1.0; running = false; status = "安装完成";
                    detail = "已安装到 " + targetDir + "；双击 启动钢铁战役.bat 打开启动器。首次运行请用 GZL 账号登录。";
                    cleanupTemp(); repaint();
                    if (!"1".equals(System.getenv("STEEL_INSTALLER_NO_LAUNCH"))) {
                        new javax.swing.Timer(900, e -> { ((javax.swing.Timer) e.getSource()).stop(); launchBat(); }).start();
                    }
                });
            } catch (Exception e) {
                if (cancelled) return;
                e.printStackTrace();
                fail("安装失败：" + (e.getMessage() == null ? e.toString() : e.getMessage()));
            }
        }
        void downloadPart(String urlStr, OutputStream out, MessageDigest md, long expected, long before, long total) throws Exception {
            HttpURLConnection c = null;
            try {
                if (urlStr.startsWith("https")) {
                    SSLContext sc = SSLContext.getInstance("TLS");
                    sc.init(null, new TrustManager[]{new X509TrustManager() {
                        public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                        public void checkClientTrusted(X509Certificate[] ch, String a) {}
                        public void checkServerTrusted(X509Certificate[] ch, String a) {}
                    }}, new java.security.SecureRandom());
                    HttpsURLConnection hc = (HttpsURLConnection) new URL(urlStr).openConnection();
                    hc.setSSLSocketFactory(sc.getSocketFactory()); hc.setHostnameVerifier((h, s) -> true);
                    c = hc;
                } else c = (HttpURLConnection) new URL(urlStr).openConnection();
                currentConn = c;
                c.setConnectTimeout(30000); c.setReadTimeout(60000); c.setInstanceFollowRedirects(true);
                c.setRequestProperty("User-Agent", "SteelWinInstaller/1.0");
                int code = c.getResponseCode();
                if (code >= 400) throw new IOException("HTTP " + code + "：" + urlStr);
                long partGot = 0;
                try (InputStream in = c.getInputStream()) {
                    byte[] buf = new byte[1024 * 1024]; int n;
                    while ((n = in.read(buf)) > 0) {
                        if (cancelled) throw new InterruptedException("cancelled");
                        out.write(buf, 0, n); md.update(buf, 0, n);
                        partGot += n; downloaded = before + partGot;
                        long now = System.currentTimeMillis();
                        if (now - lastSpeedAt >= 500) {
                            speed = (downloaded - lastSpeedBytes) * 1000.0 / (now - lastSpeedAt);
                            lastSpeedAt = now; lastSpeedBytes = downloaded;
                            progress = Math.min(0.72, 0.72 * downloaded / Math.max(1, total));
                            detail = String.format("已下载 %.2f / %.2f GB · %.1f MB/s", downloaded / 1073741824.0, total / 1073741824.0, speed / 1048576.0);
                            SwingUtilities.invokeLater(this::repaint);
                        }
                    }
                }
                if (expected > 0 && partGot != expected) throw new IOException("分卷大小不正确（期望 " + expected + "，实际 " + partGot + "）");
            } finally {
                currentConn = null;
                if (c != null) c.disconnect();
            }
        }
        void extractZip(File zip, File target, long zipSize) throws Exception {
            long readTotal = 0; int count = 0;
            try (ZipInputStream zin = new ZipInputStream(new BufferedInputStream(new FileInputStream(zip)), StandardCharsets.UTF_8)) {
                ZipEntry e;
                byte[] buf = new byte[1024 * 1024];
                while ((e = zin.getNextEntry()) != null) {
                    if (cancelled) throw new InterruptedException("cancelled");
                    String name = e.getName();
                    if (name.startsWith("钢铁战役/")) name = name.substring("钢铁战役/".length());
                    if (name.isEmpty() || name.endsWith("/")) { zin.closeEntry(); continue; }
                    if (name.contains("..")) { zin.closeEntry(); continue; }
                    File f = new File(target, name);
                    boolean preserve = name.startsWith("saves/") || name.startsWith("config/") || name.startsWith("logs/") || name.equals("options.txt");
                    if (preserve && f.exists()) { zin.closeEntry(); continue; }
                    File parent = f.getParentFile(); if (parent != null && !parent.exists()) parent.mkdirs();
                    try (FileOutputStream fos = new FileOutputStream(f)) {
                        int n; while ((n = zin.read(buf)) > 0) { if (cancelled) throw new InterruptedException("cancelled"); fos.write(buf, 0, n); readTotal += n; }
                    }
                    count++;
                    long now = System.currentTimeMillis();
                    if (now - lastSpeedAt >= 300) {
                        lastSpeedAt = now;
                        progress = 0.80 + 0.18 * Math.min(1.0, (double) readTotal / Math.max(1, zipSize * 3));
                        detail = "已解压 " + count + " 个文件…";
                        SwingUtilities.invokeLater(this::repaint);
                    }
                    zin.closeEntry();
                }
            }
        }
        void launchBat() {
            try {
                File dir = new File(installedPath.isEmpty() ? targetDir : installedPath);
                if (!new File(dir, "启动钢铁战役.bat").exists()) return;
                if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
                    new ProcessBuilder("cmd", "/c", "start", "", new File(dir, "启动钢铁战役.bat").getPath()).directory(dir).start();
                }
            } catch (Exception ignored) {}
        }
        static String sha256(File f) throws Exception {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            try (InputStream in = new FileInputStream(f)) { byte[] b = new byte[4 * 1024 * 1024]; int n; while ((n = in.read(b)) > 0) md.update(b, 0, n); }
            return hex(md.digest());
        }
        static String hex(byte[] d) { StringBuilder sb = new StringBuilder(); for (byte x : d) sb.append(String.format("%02x", x)); return sb.toString(); }

        // ---------- drawing ----------
        static Color C(int rgb) { return new Color(rgb, false); }
        static Color A(Color c, float a) { return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, Math.round(a * 255)))); }
        static final Color GOLD = C(0xC9A227), GOLDHI = C(0xFFD37A), TEXT = C(0xE9ECEF), MUTED = C(0x9AA4AD), DIM = C(0x6B7682), RED = C(0xE24A3B), REDHI = C(0xFF6A5A), GREEN = C(0x7FE0A8), CYAN = C(0x55D7FF), AMBER = C(0xF0B45A), LINE = C(0x2E3B49);
        Font font(float size, int style) {
            String[] names = {"Microsoft YaHei UI", "Microsoft YaHei", "PingFang SC", "Heiti SC", "SansSerif"};
            String fam = "SansSerif"; String[] avail = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
            for (String n : names) { for (String a : avail) if (a.equalsIgnoreCase(n)) { fam = n; break; } if (!fam.equals("SansSerif")) break; }
            return new Font(fam, style, Math.round(size));
        }
        void txt(Graphics2D g, String s, float x, float y, float size, int style, Color c) { g.setFont(font(size, style)); g.setColor(c); g.drawString(s, x, y); }
        void ctxt(Graphics2D g, String s, float cx, float y, float size, int style, Color c) { g.setFont(font(size, style)); g.setColor(c); int w = g.getFontMetrics().stringWidth(s); g.drawString(s, cx - w / 2f, y); }
        void rtxt(Graphics2D g, String s, float rx, float y, float size, int style, Color c) { g.setFont(font(size, style)); g.setColor(c); int w = g.getFontMetrics().stringWidth(s); g.drawString(s, rx - w, y); }
        void rr(Graphics2D g, float x, float y, float w, float h, float r, Color c) { g.setColor(c); g.fill(new RoundRectangle2D.Float(x, y, w, h, r, r)); }
        void button(Graphics2D g, Rectangle r, String label, boolean primary, boolean hover, boolean disabled) {
            float x = r.x, y = r.y, w = r.width, h = r.height;
            if (hover && !disabled) rr(g, x - 2, y - 2, w + 4, h + 4, 11, A(primary ? REDHI : GOLD, .18f));
            Color top = disabled ? C(0x31465B) : (primary ? (hover ? C(0xFF6D4E) : C(0xDD4632)) : (hover ? C(0x2C4054) : C(0x1A2836)));
            Color bot = disabled ? C(0x1B2A39) : (primary ? C(0x8E1D16) : (hover ? C(0x1C2D40) : C(0x101A25)));
            g.setPaint(new GradientPaint(x, y, top, x, y + h, bot)); g.fill(new RoundRectangle2D.Float(x, y, w, h, 9, 9));
            g.setColor(primary ? (hover ? GOLDHI : GOLD) : (hover ? GOLDHI : LINE)); g.setStroke(new BasicStroke(1.2f)); g.draw(new RoundRectangle2D.Float(x, y, w, h, 9, 9));
            ctxt(g, label, x + w / 2f, y + h / 2f + 5, primary ? 14f : 11.5f, primary ? Font.BOLD : Font.PLAIN, disabled ? MUTED : (primary ? C(0xFFF8EC) : (hover ? Color.WHITE : MUTED)));
        }
        void snapshot(String path) {
            BufferedImage img = new BufferedImage(760, 520, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics(); paintTo(g); g.dispose();
            try { ImageIO.write(img, "png", new File(path)); } catch (Exception ignored) {}
        }
        protected void paintComponent(Graphics g) { super.paintComponent(g); paintTo((Graphics2D) g); }
        @Override public void paint(Graphics g) { paintTo((Graphics2D) g); }

        void paintTo(Graphics2D g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int W = 760, H = 520; double tt = System.currentTimeMillis() / 1000.0;
            g.setPaint(new GradientPaint(0, 0, C(0x0A1119), W, H, C(0x04070A))); g.fillRect(0, 0, W, H);
            RadialGradientPaint rg = new RadialGradientPaint(new Point2D.Float(W * .78f, H * .22f), 430, new float[]{0f, 1f}, new Color[]{A(C(0x1D3A55), .45f), A(C(0x1D3A55), 0f)});
            g.setPaint(rg); g.fillRect(0, 0, W, H);
            g.setColor(A(C(0x5AA8D8), .055f)); for (int x = 0; x < W; x += 64) g.drawLine(x, 0, x, H); for (int y = 0; y < H; y += 64) g.drawLine(0, y, W, y);
            for (int r = 60; r <= 260; r += 50) { g.setColor(A(GOLD, .09f)); g.drawOval(590 - r, 150 - (int) (r * .66), r * 2, (int) (r * 1.32)); }
            // embers
            Random rnd = new Random(11);
            for (int i = 0; i < 26; i++) { double ex = ((i * 53.7 * 97 + Math.sin(i * 2.1 + tt * .4) * 30) % W + W) % W; double ey = ((i * 41.3 * 61 + tt * 9 * (i % 3 + 1)) % H + H) % H; g.setColor(A(GOLDHI, (float) ((.3 + .3 * Math.sin(tt / 1.5 + i)) * .45))); g.fillOval((int) ex, (int) ey, 2, 2); }
            // top bar
            g.setColor(C(0x070B10)); g.fillRect(0, 0, W, 42); g.setPaint(new GradientPaint(0, 41, A(GOLD, 0f), W / 2f, 41, A(GOLD, .6f))); g.fillRect(0, 41, W, 1);
            Color[] lc = {C(0xFF5F57), C(0xFEBC2E), C(0x28C840)};
            for (int i = 0; i < 3; i++) { g.setColor(lc[i]); g.fillOval(14 + i * 20, 13, 12, 12); }
            ctxt(g, "◆  BATTLE OF STEEL  ·  INSTALLER", W / 2f, 25, 9.5f, Font.BOLD, DIM);
            // logo/title
            g.setColor(C(0x2B2312)); rr(g, 34, 62, 38, 38, 9, C(0x2B2312)); g.setColor(GOLDHI); g.setStroke(new BasicStroke(1.4f)); g.draw(new RoundRectangle2D.Float(34, 62, 38, 38, 9, 9)); ctxt(g, "盾", 53, 88, 18f, Font.BOLD, GOLDHI);
            txt(g, "钢铁战役", 84, 82, 18f, Font.BOLD, TEXT); txt(g, "BATTLE OF STEEL · WINDOWS", 84, 95, 7f, Font.BOLD, GOLD);
            rtxt(g, "安装器 · v" + VERSION, W - 34, 82, 10f, Font.PLAIN, MUTED);
            // card
            int cx = 34, cy = 112, cw = W - 68, ch = H - 146;
            rr(g, cx + 4, cy + 6, cw, ch, 16, new Color(0, 0, 0, 80)); rr(g, cx, cy, cw, ch, 16, C(0x0C141D));
            g.setPaint(new GradientPaint(cx, cy, C(0x101A24), cx + cw, cy + ch, C(0x080D13))); g.fill(new RoundRectangle2D.Float(cx, cy, cw, ch, 16, 16));
            g.setColor(A(GOLD, .7f)); g.setStroke(new BasicStroke(1f)); g.draw(new RoundRectangle2D.Float(cx, cy, cw, ch, 16, 16));
            // kicker + title
            rr(g, cx + 24, cy + 23, 20, 2, 1, GOLDHI); txt(g, "WINDOWS 在线安装器 · x64", cx + 52, cy + 29, 9.5f, Font.BOLD, GOLDHI);
            txt(g, "安装钢铁战役", cx + 24, cy + 68, 28f, Font.BOLD, C(0xFFF4DC));
            txt(g, "下载并安装完整游戏 + 启动器（默认 DirectX 12，可切 DX11 / OpenGL）；保留已有存档与配置。", cx + 24, cy + 91, 11f, Font.PLAIN, MUTED);
            // steps
            String[][] steps = {{"1", "下载游戏包", "约 3.7 GB（GitHub Releases 3 个分卷自动合并）"}, {"2", "校验 SHA256 并解压", "解压后约 5.2 GB；建议预留约 13 GB 空闲空间"}, {"3", "安装到目录", targetDir}};
            int sy = cy + 112;
            for (int i = 0; i < 3; i++) {
                boolean on = (i == 0 && (phase.equals("downloading") || phase.equals("idle") || phase.equals("failed") || phase.equals("cancelled"))) || (i == 1 && (phase.equals("verifying") || phase.equals("extracting"))) || (i == 2 && (phase.equals("installing") || phase.equals("done")));
                boolean done = (i == 0 && (phase.equals("verifying") || phase.equals("extracting") || phase.equals("done"))) || (i == 1 && phase.equals("done")) || (i == 2 && phase.equals("done"));
                g.setColor(done ? A(GREEN, .5f) : (on ? GOLD : LINE)); g.setStroke(new BasicStroke(1f)); g.drawOval(cx + 24, sy - 12, 20, 20);
                ctxt(g, steps[i][0], cx + 34, sy + 3, 9f, Font.BOLD, done ? GREEN : (on ? GOLDHI : DIM));
                txt(g, steps[i][1], cx + 54, sy + 1, 11.5f, on || done ? Font.BOLD : Font.PLAIN, on || done ? TEXT : MUTED);
                String sd = steps[i][2];
                g.setFont(font(9.2f, Font.PLAIN));
                while (g.getFontMetrics().stringWidth(sd) > cw - 110 && sd.length() > 8) sd = sd.substring(0, sd.length() - 2) + "…";
                g.setColor(DIM); g.drawString(sd, cx + 54, sy + 15);
                sy += 38;
            }
            // status box
            int bx = cx + 24, by = cy + 232, bw = cw - 48, bh = 86;
            rr(g, bx, by, bw, bh, 11, C(0x07121B)); g.setColor(A(LINE, .8f)); g.draw(new RoundRectangle2D.Float(bx, by, bw, bh, 11, 11));
            txt(g, status, bx + 14, by + 24, 11.5f, Font.BOLD, error != null ? REDHI : TEXT);
            // detail wrap
            g.setFont(font(9.5f, Font.PLAIN)); g.setColor(DIM);
            String d = detail == null ? "" : detail;
            int maxW = bw - 28; List<String> lines = new ArrayList<>(); StringBuilder cur = new StringBuilder();
            for (int i = 0; i < d.length(); i++) { char chr = d.charAt(i); if (g.getFontMetrics().stringWidth(cur.toString() + chr) > maxW && cur.length() > 0) { lines.add(cur.toString()); cur.setLength(0); } cur.append(chr); }
            if (cur.length() > 0) lines.add(cur.toString());
            for (int i = 0; i < Math.min(2, lines.size()); i++) g.drawString(lines.get(i), bx + 14, by + 41 + i * 13);
            // progress bar
            int px = bx + 14, py = by + bh - 16, pw = bw - 28, ph = 6;
            rr(g, px, py, pw, ph, 4, C(0x12202C));
            if (error == null) {
                double pr = phase.equals("extracting") ? 0.8 + 0.18 * (Math.min(1, progress / 0.98) % 1) : progress;
                rr(g, px, py, (float) (pw * Math.max(0.02, Math.min(1, pr))), ph, 4, GOLDHI);
            }
            // error
            if (error != null) {
                g.setFont(font(9.5f, Font.PLAIN)); g.setColor(REDHI);
                String er = error; if (er.length() > 90) er = er.substring(0, 90) + "…";
                g.drawString(er, bx + 14, by + 68);
            }
            // buttons
            int fy = cy + ch - 46;
            rInstall = new Rectangle(cx + 24, fy, 150, 34);
            rFolder = new Rectangle(cx + 186, fy, 106, 34);
            rRetry = new Rectangle(cx + 24, fy, 150, 34);
            rCancel = new Rectangle(cx + 186, fy, 90, 34);
            rOpen = new Rectangle(cx + 24, fy, 150, 34);
            boolean idle = !running && (phase.equals("idle") || phase.equals("failed") || phase.equals("cancelled") || phase.equals("done"));
            if (phase.equals("done")) {
                button(g, rOpen, "打开安装文件夹", true, in(rOpen), false);
            } else if (running) {
                button(g, rInstall, phase.equals("downloading") ? "正在下载…" : (phase.equals("extracting") ? "正在解压…" : "正在安装…"), true, false, true);
                button(g, rCancel, "取消", false, in(rCancel), false);
            } else if (phase.equals("failed") || phase.equals("cancelled")) {
                button(g, rRetry, "重试安装", true, in(rRetry), false);
                button(g, rFolder, "更改目录…", false, in(rFolder), false);
            } else {
                button(g, rInstall, exists() ? "重新安装 / 更新" : "安装", true, in(rInstall) && idle, false);
                button(g, rFolder, "更改目录…", false, in(rFolder), false);
            }
            rRelease = new Rectangle(cx + cw - 150, fy, 126, 34);
            button(g, rRelease, "Release 页面", false, in(rRelease), false);
            // footnote
            String foot = "安装器很小（约 45 MB，含运行环境），首次安装需联网下载约 3.7 GB；GitHub 访问困难时请先开系统代理。";
            ctxt(g, foot, W / 2f, H - 16, 8.8f, Font.PLAIN, DIM);
            // close X
            rClose = new Rectangle(W - 38, 10, 24, 22);
            ctxt(g, "✕", W - 25, 25, 11f, Font.PLAIN, in(rClose) ? TEXT : DIM);
            g.dispose();
        }
    }
}
