package steel.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import steel.client.UiKit;
import steel.client.WtButton;

/**
 * 强制登录/连接界面（在线单机）：
 *  - 游戏启动先到这里；未登录+未连接成功不能进机库、科技树、单人世界；
 *  - 没有跳过/离线按钮；只有「登录并连接」与「退出游戏」；
 *  - 所有资产与收益均由 GZL 网关/服务端校验，客户端不持有 game_api_key。
 */
public class GzlLoginScreen extends Screen {
    private static final int GOLD = 0xFFC9A227;
    private static final int TEXT = 0xFFE6E9EC;
    private static final int MUTED = 0xFF9AA4AD;
    private final String initialMsg;
    private EditBox accountBox;
    private EditBox passwordBox;
    private Button loginBtn;
    private Button updateBtn;
    private Button rememberBtn;
    private Button quitBtn;
    private boolean rememberOn = true;
    private static final String REMEMBER_FILE = "config/gzl_remember.txt";
    private boolean updateStarted = false;
    private boolean updateOutdated = false;
    private boolean updateChecked = false;
    private String updateMsg = "";
    private String updateVersion = "";
    private String updateUrl = "";
    private String error = "";
    private boolean busy = false;
    private final long openedAt = UiKit.now();
    private int px, py, pw, ph;
    private boolean compact;
    private int acctLabelY, acctBoxY, pwLabelY, pwBoxY, loginBtnY, updateBtnY, quitBtnY, statusY, titleY, tipY;

    public GzlLoginScreen() { this(""); }
    public GzlLoginScreen(String msg) {
        super(Component.m_237113_("GZL 账号登录"));
        this.initialMsg = msg == null ? "" : msg;
    }

    @Override
    protected void m_7856_() {
        int w = f_96543_, h = f_96544_;
        compact = h < 360;
        pw = Math.min(420, Math.max(280, w - 24));
        ph = compact ? Math.max(196, Math.min(330, h - 12)) : 336;
        px = (w - pw) / 2;
        py = Math.max(6, (h - ph) / 2);
        if (compact) {
            titleY = py + 6; tipY = -1;
            acctLabelY = py + 22; acctBoxY = py + 32;
            pwLabelY = py + 56; pwBoxY = py + 66;
            loginBtnY = py + 90; updateBtnY = py + 114; quitBtnY = py + 138; statusY = py + 162;
            int boxH = 18;
            accountBox = new EditBox(f_96547_, px + 22, acctBoxY, pw - 44, boxH, Component.m_237113_("邮箱 / 用户名"));
            passwordBox = new EditBox(f_96547_, px + 22, pwBoxY, pw - 44, boxH, Component.m_237113_("密码"));
            loginBtn = new WtButton(px + 22, loginBtnY, pw - 44, 18, Component.m_237113_("登录并连接"), b -> submit());
            updateBtn = new WtButton(px + 22, updateBtnY, pw - 44, 16, Component.m_237113_("检查更新"), b -> onUpdateButton());
            rememberBtn = new WtButton(px + pw - 22 - 100, pwLabelY - 4, 100, 16, Component.m_237113_(rememberLabel()), b -> toggleRemember());
            quitBtn = new WtButton(px + 22, quitBtnY, pw - 44, 16, Component.m_237113_("退出游戏"), b -> UiKit.quitGame());
        } else {
            titleY = py + 18; tipY = py + 46;
            acctLabelY = py + 78; acctBoxY = py + 92;
            pwLabelY = py + 128; pwBoxY = py + 142;
            loginBtnY = py + 180; updateBtnY = py + 216; quitBtnY = py + 244; statusY = py + 276;
            accountBox = new EditBox(f_96547_, px + 28, acctBoxY, pw - 56, 20, Component.m_237113_("邮箱 / 用户名"));
            passwordBox = new EditBox(f_96547_, px + 28, pwBoxY, pw - 56, 20, Component.m_237113_("密码"));
            loginBtn = new WtButton(px + 28, loginBtnY, pw - 56, 24, Component.m_237113_("登录并连接"), b -> submit());
            updateBtn = new WtButton(px + 28, updateBtnY, pw - 56, 18, Component.m_237113_("检查更新"), b -> onUpdateButton());
            rememberBtn = new WtButton(px + pw - 28 - 112, pwLabelY - 5, 112, 18, Component.m_237113_(rememberLabel()), b -> toggleRemember());
            quitBtn = new WtButton(px + 28, quitBtnY, pw - 56, 20, Component.m_237113_("退出游戏"), b -> UiKit.quitGame());
        }
        accountBox.m_94199_(80);
        String[] saved = loadRemembered();
        accountBox.m_94144_(saved[0]);
        m_142416_(accountBox);
        passwordBox.m_94199_(80);
        passwordBox.m_94149_((s, idx) -> FormattedCharSequence.m_13714_("●".repeat(s.length()), Style.f_131099_));
        m_142416_(passwordBox);
        passwordBox.m_94144_(saved[1]);
        rememberOn = true;
        if (rememberBtn != null) rememberBtn.m_93666_(Component.m_237113_(rememberLabel()));
        m_142416_(loginBtn);
        m_142416_(updateBtn);
        m_142416_(rememberBtn);
        m_142416_(quitBtn);
        if (!updateStarted) {
            updateStarted = true;
            checkForUpdate();
        }
    }

    private String rememberLabel() {
        return rememberOn ? "记住我：开" : "记住我：关";
    }

    private void toggleRemember() {
        rememberOn = !rememberOn;
        if (rememberBtn != null) rememberBtn.m_93666_(Component.m_237113_(rememberLabel()));
        if (!rememberOn) clearRemembered();
    }

    /** 记住我：保存账号与密码到 config/gzl_remember.txt（Base64 编码，仅本机使用，用于下次自动登录）。 */
    private static String[] loadRemembered() {
        try {
            java.io.File f = new java.io.File(REMEMBER_FILE);
            if (!f.isFile()) return new String[]{"", ""};
            String raw = new String(java.nio.file.Files.readAllBytes(f.toPath()), java.nio.charset.StandardCharsets.UTF_8).trim();
            if (raw.isEmpty()) return new String[]{"", ""};
            String dec = new String(java.util.Base64.getDecoder().decode(raw), java.nio.charset.StandardCharsets.UTF_8);
            int nl = dec.indexOf('\n');
            if (nl < 0) return new String[]{"", ""};
            return new String[]{dec.substring(0, nl), dec.substring(nl + 1)};
        } catch (Throwable t) {
            return new String[]{"", ""};
        }
    }

    private static void saveRemembered(String account, String password) {
        try {
            java.io.File f = new java.io.File(REMEMBER_FILE);
            if (f.getParentFile() != null) f.getParentFile().mkdirs();
            String raw = java.util.Base64.getEncoder().encodeToString((account + "\n" + password).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            java.nio.file.Files.write(f.toPath(), raw.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (Throwable ignored) {}
    }

    private static void clearRemembered() {
        try {
            java.io.File f = new java.io.File(REMEMBER_FILE);
            if (f.isFile()) f.delete();
        } catch (Throwable ignored) {}
    }

    private String updateButtonLabel() {
        if (updateOutdated) return "下载更新" + (updateVersion.isEmpty() ? "" : " v" + updateVersion);
        return "检查更新";
    }

    private void checkForUpdate() {
        updateMsg = "正在检查更新…";
        GzlGateway.checkUpdate(info -> {
            updateChecked = true;
            if (!info.ok) {
                updateOutdated = false;
                updateMsg = "检查更新失败：" + (info.error == null || info.error.isEmpty() ? "无法连接服务器" : info.error);
            } else if (info.upToDate) {
                updateOutdated = false;
                updateMsg = "客户端已是最新版本 v" + (info.version.isEmpty() ? GzlGateway.CLIENT_VERSION : info.version);
                if (error.startsWith("客户端版本") || error.contains("构建哈希")) error = "";
            } else {
                updateOutdated = true;
                updateVersion = info.version == null ? "" : info.version;
                updateUrl = info.downloadUrl == null ? "" : info.downloadUrl;
                updateMsg = "发现新版本 v" + (updateVersion.isEmpty() ? "?" : updateVersion) + "，当前客户端已过期，请点击「下载更新」后重启游戏";
                error = "";
            }
            if (updateBtn != null) updateBtn.m_93666_(Component.m_237113_(updateButtonLabel()));
        });
    }

    private void onUpdateButton() {
        if (updateOutdated && updateUrl != null && !updateUrl.isEmpty()) {
            openUrl(updateUrl);
            return;
        }
        checkForUpdate();
    }

    private static void openUrl(String url) {
        try {
            if (java.awt.Desktop.isDesktopSupported() && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.BROWSE)) {
                java.awt.Desktop.getDesktop().browse(new java.net.URI(url));
                return;
            }
        } catch (Throwable ignored) {}
        try { Runtime.getRuntime().exec(new String[]{"open", url}); } catch (Throwable ignored) {}
    }

    private void submit() {
        if (busy || accountBox == null || passwordBox == null) return;
        if (updateOutdated) {
            error = "发现新版本 v" + (updateVersion.isEmpty() ? "" : updateVersion) + "，请先点击「下载更新」并重启游戏";
            return;
        }
        String account = accountBox.m_94155_().trim();
        String password = passwordBox.m_94155_();
        if (account.isEmpty() || password.isEmpty()) {
            error = "请输入 GZL 账号和密码";
            return;
        }
        busy = true;
        error = "";
        GzlGateway.loginAsync(account, password, err -> {
            busy = false;
            if (err != null) {
                error = err;
                if (err.contains("客户端版本") || err.contains("构建哈希") || err.contains("更新客户端")) checkForUpdate();
                return;
            }
            if (rememberOn) saveRemembered(account, password);
            else clearRemembered();
            GzlGateway.openTitle();
        });
    }

    @Override
    public void m_88315_(GuiGraphics gg, int mx, int my, float partial) {
        int w = f_96543_, h = f_96544_;
        gg.m_280509_(0, 0, w, h, 0xFA06090D);
        UiKit.backdrop(gg, w, h);
        UiKit.pulseRing(gg, w / 2, h / 2, pw / 2 + 36, ph / 2 + 26, 0x55C9A227);
        long t = UiKit.now();
        for (int i = 0; i < 5; i++) {
            int gy = (int) ((h * (i + 1) / 6.0 + Math.sin(t / 3000.0 + i) * 9) % h);
            gg.m_280509_(0, gy, w, gy + 1, 0x0D55D7FF);
        }
        gg.m_280509_(0, 0, w, 3, UiKit.GOLD);
        float open = UiKit.easeOut(openedAt, 240L);
        int py2 = py;
        UiKit.panel(gg, px, py2, pw, ph, true);
        UiKit.shine(gg, px, py2, pw, ph, (t % 2600) / 2600f);

        int lx = px + (compact ? 22 : 28);
        int maxText = pw - (compact ? 44 : 56);
        String title = "GZL 账号登录";
        UiKit.icon(gg, "lock", px + (pw - f_96547_.m_92895_(title)) / 2 - 22, titleY - 1, 14, UiKit.GOLD_HI);
        gg.m_280430_(f_96547_, Component.m_237113_(title), px + (pw - f_96547_.m_92895_(title)) / 2, titleY, UiKit.GOLD_HI);
        if (tipY >= 0) {
            String tip = trim("不能跳过登录/连接；资产与收益由服务端校验并发放", maxText);
            gg.m_280430_(f_96547_, Component.m_237113_(tip), lx, tipY, 0xFF77838F);
        }
        gg.m_280430_(f_96547_, Component.m_237113_("邮箱 / 用户名"), lx, acctLabelY, TEXT);
        gg.m_280430_(f_96547_, Component.m_237113_("密码"), lx, pwLabelY, TEXT);

        super.m_88315_(gg, mx, my, partial);

        if (busy) {
            gg.m_280430_(f_96547_, Component.m_237113_(trim("正在连接服务器并校验客户端…", maxText)), lx, statusY, 0xFFF0D48A);
        } else if (updateOutdated) {
            gg.m_280430_(f_96547_, Component.m_237113_(trim(updateMsg, maxText)), lx, statusY, 0xFFFFB454);
        } else if (!error.isEmpty()) {
            gg.m_280430_(f_96547_, Component.m_237113_(trim(error, maxText)), lx, statusY, 0xFFFF5C4D);
        } else if (!initialMsg.isEmpty() && (initialMsg.contains("失效") || initialMsg.contains("重新登录") || initialMsg.contains("断开") || initialMsg.contains("校验失败") || initialMsg.contains("未登录"))) {
            gg.m_280430_(f_96547_, Component.m_237113_(trim(initialMsg, maxText)), lx, statusY, 0xFFFFB454);
        } else if (updateChecked && !updateMsg.isEmpty()) {
            gg.m_280430_(f_96547_, Component.m_237113_(trim(updateMsg, maxText)), lx, statusY, updateMsg.startsWith("检查更新失败") ? 0xFFE0A060 : 0xFF7FE0A8);
        } else {
            String info = trim(initialMsg.isEmpty() ? "登录成功后拉取服务端资产" : initialMsg, maxText);
            gg.m_280430_(f_96547_, Component.m_237113_(info), lx, statusY, MUTED);
        }
        if (!compact) {
            String foot = trim("客户端 v" + GzlGateway.CLIENT_VERSION + " · 首次登录：2000 研发点 / 6000 银币 + 主战/防空/支援/战机开线载具（直升机线需研发）", pw - 40);
            gg.m_280430_(f_96547_, Component.m_237113_(foot), px + (pw - f_96547_.m_92895_(foot)) / 2, py + 310, 0xFF6F7A85);
        }
    }

    private String trim(String s, int maxWidth) {
        if (s == null) return "";
        if (f_96547_.m_92895_(s) <= maxWidth) return s;
        String t = s;
        while (t.length() > 1 && f_96547_.m_92895_(t + "…") > maxWidth) t = t.substring(0, t.length() - 1);
        return t + "…";
    }

    @Override
    public boolean m_7933_(int key, int scan, int mods) {
        if (key == 256) return true; // ESC 不可跳过
        if (key == 257 || key == 335) { submit(); return true; }
        return super.m_7933_(key, scan, mods);
    }

    @Override
    public boolean m_7043_() { return false; }
}
