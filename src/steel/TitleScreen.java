package net.minecraft.client.gui.screens;

import net.minecraft.client.Minecraft;
import steel.client.Lineup;
import steel.client.BattleConfig;
import steel.client.Profile;
import steel.client.GzlGateway;
import steel.client.GzlLoginScreen;
import steel.client.Weights;
import net.minecraft.client.gui.SteelHangar;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import steel.client.UiKit;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.texture.TextureManager;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/** 战雷式机库主界面：纯代码绘制，不使用截图背景。 */
public class TitleScreen extends Screen {
    private static final int GOLD = 0xFFC9A227;
    private static final int PANEL = 0xCC121A22;
    private static final int PANEL2 = 0xCC1B2732;
    private static final int LINE = 0x665F6B78;
    private static final int TEXT = 0xFFE6E9EC;
    private static final int MUTED = 0xFF9AA4AD;

    private static boolean openingWorld;
    public TitleScreen() { this(false); }
    public TitleScreen(boolean demo) { this(demo, null); }
    public TitleScreen(boolean demo, Object logo) { super(Component.m_237115_("narrator.screen.title")); }

    public static CompletableFuture<Void> m_96754_(TextureManager tm, Executor ex) {
        return CompletableFuture.completedFuture(null);
    }

    @Override protected void m_7856_() {
        openingWorld = false;
        try { steel.client.SteelKeyPolicy.apply(); } catch (Throwable ignored) {}
        // 强制登录门禁：先尝试启动器账号免登录；没有启动器 session 或失败才到登录界面
        if (!GzlGateway.isAuthenticated()) {
            if (!steel.client.SteelLauncherAutoLogin.tryAutoLogin()) {
                GzlGateway.showLogin("请先登录 GZL 账号并连接服务器");
            }
        }
    }

    // ------------------------------------------------------------------ 自适应布局

    /** 小窗口（如默认 848x521 物理窗口 + GUI 4x）用紧凑布局，避免文字/面板互相压住。 */
    private static boolean compact(int w, int h) {
        return w < 620 || h < 380;
    }

    private static int topH(int w, int h) {
        return compact(w, h) ? 34 : 54;
    }

    private static int bottomH(int w, int h) {
        return compact(w, h) ? 78 : 105;
    }

    private static int barTop(int w, int h) {
        return h - bottomH(w, h);
    }

    private static int borderY(int w, int h) {
        return barTop(w, h) - (compact(w, h) ? 6 : 10);
    }

    private int[] battleBtn() {
        int w = f_96543_, h = f_96544_;
        if (compact(w, h)) {
            int bw = 108, bh = 22;
            return new int[]{(w - bw) / 2, 6, bw, bh};
        }
        int bw = (int) (w * 0.20), bh = (int) (h * 0.048);
        return new int[]{(w - bw) / 2, (int) (h * 0.014), bw, bh};
    }

    private int[] techBtn() {
        int w = f_96543_, h = f_96544_;
        if (compact(w, h)) {
            return new int[]{w - 74, 2, 68, 30};
        }
        return new int[]{150, 0, 84, 54};
    }

    /** 左上角三条杠按钮（菜单）的可点击矩形。 */
    private int[] menuBtn() {
        int w = f_96543_, h = f_96544_;
        if (compact(w, h)) {
            return new int[]{4, 1, 40, 31};
        }
        return new int[]{8, 4, 46, 42};
    }

    // 三条杠下拉窗打开时：落在下拉窗范围内的介绍文字不画（否则会在帧末浮到菜单上面）
    private boolean menuOn;
    private int menuX, menuY, menuW, menuH;

    private boolean underMenu(int x, int y, int w, int h) {
        return menuOn && x < menuX + menuW + 3 && x + w > menuX - 2 && y < menuY + menuH + 3 && y + h > menuY - 2;
    }

    private static boolean inRect(double mx, double my, int[] r) {
        return mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
    }

    private boolean inBattle(double mx, double my) {
        return inRect(mx, my, battleBtn());
    }

    @Override
    public void m_88315_(GuiGraphics gg, int mouseX, int mouseY, float partial) {
        int w = f_96543_, h = f_96544_;
        boolean cp = compact(w, h);
        int th = topH(w, h);
        int by = borderY(w, h);

        // 加载动画结束后的渐显：先铺黑底，再让机库按 alpha 淡入。
        // 注意：文字是本帧末尾才统一 flush 的，所以本帧结束时把 shader alpha 保留下来（下一帧开头再重置），这样文字也会一起淡入。
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        float steelFade = steel.client.SteelLoading.fadeAlpha();
        if (steelFade < 1f) {
            gg.m_280509_(0, 0, w, h, 0xFF000000);
            com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1f, 1f, 1f, steelFade);
        }

        // 机库底色
        for (int y = 0; y < h; y++) {
            float t = y / (float) h;
            int r = (int) (10 + 14 * t), g = (int) (14 + 20 * t), b = (int) (18 + 24 * t);
            gg.m_280509_(0, y, w, y + 1, 0xFF000000 | (r << 16) | (g << 8) | b);
        }
        // 机库顶灯/立柱
        for (int i = 0; i < 7; i++) {
            int x = (int) (w * (0.06 + i * 0.145));
            gg.m_280509_(x, 0, x + 2, (int) (h * 0.72), 0x22AFC4D8);
        }
        // 停机坪椭圆
        int ecx = w / 2, ecy = (int) ((th + by) * 0.52), erx = (int) (w * 0.20), ery = (int) (h * 0.11);
        for (int i = 0; i < 4; i++) {
            int rr = erx + i * 4, ry2 = ery + i * 2;
            for (int a = 0; a < 120; a++) {
                double ang = a * Math.PI / 60.0;
                int px = (int) (ecx + Math.cos(ang) * rr), py = (int) (ecy + Math.sin(ang) * ry2);
                gg.m_280509_(px, py, px + 2, py + 2, i == 0 ? 0x66C9A227 : 0x22C9A227);
            }
        }

        // 动态：机库雷达扫描 + 金色尘埃 + 呼吸灯带
        UiKit.radarSweep(gg, ecx, ecy, erx + 10, ery + 6, 0x88C9A227);
        UiKit.embers(gg, w, h, 30);
        {
            long tt = UiKit.now();
            int sweepX = (int) ((tt % 7000L) / 7000.0 * (w + 240)) - 120;
            for (int i = 0; i < 3; i++) {
                int sx = Math.max(0, Math.min(w - 1, sweepX + i * 18));
                gg.m_280509_(sx, 0, sx + 6, th, UiKit.alpha(UiKit.GOLD_HI, 0.08f * (1f - i / 3f)));
            }
        }
        // 顶部栏
        gg.m_280509_(0, 0, w, th, 0xE6080B0F);
        gg.m_280509_(0, th - 2, w, th, GOLD);
        drawTop(gg, mouseX, mouseY, w, h);

        String chosen = Lineup.NAMES[BattleConfig.lineupIndex] != null ? Lineup.NAMES[BattleConfig.lineupIndex] : "M1A2 SEPv2";
        String chosenType = Lineup.TYPES[BattleConfig.lineupIndex] != null ? Lineup.TYPES[BattleConfig.lineupIndex] : "主战坦克";

        // 左侧载具介绍：始终在原位；三条杠下拉窗打开时，只把落在下拉窗范围内的文字这一帧跳过（菜单面板是不透明的，会盖住底下的 fill）
        menuOn = this.f_96541_.f_91080_ instanceof SteelMenuOverlayScreen;
        if (menuOn) {
            int[] mg = SteelMenuOverlayScreen.geo(w, h);
            menuX = mg[0]; menuY = mg[1]; menuW = mg[2]; menuH = mg[5];
        }
        drawIntro(gg, chosen, chosenType, w, h, cp, th, by);

        // 中间载具展示：坦克剪影
        int tankW, tankH, tankX, tankY, titleY;
        if (cp) {
            tankW = Math.min(220, Math.max(150, w - 215));
            tankH = 80;
            int areaTop = th + 28, areaBot = by - 6;
            tankY = Math.max(areaTop, (areaTop + areaBot) / 2 - tankH / 2);
            tankX = Math.max(178, (int) (w * 0.64) - tankW / 2);
            if (tankX + tankW > w - 8) tankX = w - 8 - tankW;
            titleY = th + 4;
        } else {
            tankW = 300; tankH = 150;
            tankX = (int) (w * 0.60) - 150;
            tankY = (int) (h * 0.42);
            titleY = (int) (h * 0.31);
        }
        // 光环：脉动圈 + 旋转虚线椭圆 + 顶部旋转探照灯 + 横向扫描线（在载具下方/上方叠加）
        {
            long tt = UiKit.now();
            int tcx = tankX + tankW / 2, tcy = tankY + tankH - 18;
            UiKit.pulseRing(gg, tcx, tcy, tankW / 2 + 14, 22, 0x77C9A227);
            for (int ring = 0; ring < 2; ring++) {
                int n = 54;
                for (int i = 0; i < n; i++) {
                    double an = i * Math.PI * 2.0 / n + tt * (ring == 0 ? 0.00035 : -0.00022);
                    if ((i + (int) (tt / 45)) % 3 == 0) continue;
                    int rr = tankW / 2 + 34 + ring * 16, rry = 30 + ring * 10;
                    int px = (int) (tcx + Math.cos(an) * rr), py = (int) (tcy + Math.sin(an) * rry);
                    gg.m_280509_(px, py, px + 3, py + 1, ring == 0 ? 0x66FFD37A : 0x3355D7FF);
                }
            }
            // 探照灯：从机库上方斜扫下来
            for (int b = 0; b < 3; b++) {
                double ang = Math.sin(tt / 3600.0 + b * 1.7) * 0.35 + (b - 1) * 0.25;
                int bx0 = w / 2 + (b - 1) * w / 9, by0 = -10;
                int bx1 = bx0 + (int) (Math.sin(ang) * (h * 0.9));
                for (int k = 0; k < 26; k++) {
                    float a = 0.055f * (1f - k / 26f);
                    int yy = by0 + (int) ((h * 0.72) * k / 26f);
                    int xx = bx0 + (int) ((bx1 - bx0) * k / 26f);
                    gg.m_280509_(xx - 14 - k / 3, yy, xx + 14 + k / 3, yy + (int) (h * 0.72 / 26f) + 1, UiKit.alpha(0xFFE9D9A8, a));
                }
            }
            // 载具扫描线
            int sy = tankY + (int) ((tt % 2600L) / 2600.0 * tankH);
            for (int k = -6; k <= 6; k++) {
                int yy = sy + k;
                if (yy < tankY || yy > tankY + tankH) continue;
                float a = 0.22f * (1f - Math.abs(k) / 7f);
                gg.m_280509_(tankX - 6, yy, tankX + tankW + 6, yy + 1, UiKit.alpha(0xFF9FE8FF, a));
            }
        }
        drawTank(gg, tankX, tankY, tankW, tankH);
        String vn = chosen;
        int vcx = tankX + tankW / 2;
        String vnFit = fit(f_96547_, vn, tankW - 10);
        int vnX = vcx - f_96547_.m_92895_(vnFit) / 2;
        if (!underMenu(vnX, titleY, f_96547_.m_92895_(vnFit), 9)) gg.m_280430_(f_96547_, Component.m_237113_(vnFit), vnX, titleY, 0xFFF0E6C8);
        String sub = "钢铁战役 · 机库";
        int subX = vcx - f_96547_.m_92895_(sub) / 2;
        if (!underMenu(subX, titleY + (cp ? 12 : 16), f_96547_.m_92895_(sub), 9)) gg.m_280430_(f_96547_, Component.m_237113_(sub), subX, titleY + (cp ? 12 : 16), MUTED);

        // 底部出战队列
        drawTech(gg, w, h, cp);
        gg.m_280430_(f_96547_, Component.m_237113_("Battle of Steel (Beta version)"), 12, h - 13, 0xFF6F7A85);
    }

    // ------------------------------------------------------------------ 左侧载具介绍

    private void drawIntro(GuiGraphics gg, String chosen, String chosenType, int w, int h, boolean cp, int th, int by) {
        Font font = f_96547_;
        int px = cp ? 10 : 16;
        int py = th + (cp ? 2 : 14);
        int pw = cp ? (int) (w * 0.36) : (int) (w * 0.28);
        int pad = cp ? 8 : 12;
        int textW = pw - pad * 2;
        int lineH = cp ? 10 : 15;
        int headerH = cp ? 14 : 30;

        List<String> lines = new ArrayList<>();
        for (String raw : steel.client.VehicleStats.lines(chosen)) {
            lines.addAll(wrap(font, raw, textW));
        }

        int subY = py + headerH + (cp ? 1 : 6);
        int linesY = subY + (cp ? 11 : 22);
        int footerH = cp ? 0 : 17;
        int contentBottom = linesY + lines.size() * lineH + footerH;
        int maxBottom = by - 4;
        int panelBottom = Math.min(maxBottom, contentBottom + (cp ? 5 : 9));
        panelBottom = Math.max(panelBottom, py + (cp ? 62 : 120));
        panelBottom = Math.min(panelBottom, maxBottom);

        panel(gg, px, py, pw, panelBottom - py);
        // 标题栏（棕色条 + 顶部金线）始终画；下拉窗只盖住左边一部分，右边仍可见。
        // 只有落在下拉窗范围内的文字才跳过，避免透字。
        gg.m_280509_(px, py, px + pw, py + headerH, 0xDD2A2416);
        gg.m_280509_(px, py, px + pw, py + 1, 0x66C9A227);
        String titleFit = fit(font, chosen, pw - pad * 2);
        int titleY = py + (cp ? 3 : 9);
        if (!underMenu(px + pad, titleY, font.m_92895_(titleFit), 9)) gg.m_280430_(font, Component.m_237113_(titleFit), px + pad, titleY, 0xFFF0E6C8);

        // 副标题：类型 / 权重
        String sub = "RVP · " + chosenType + " · 权重 " + Weights.of(chosen);
        String subFit = fit(font, sub, pw - pad * 2);
        if (!underMenu(px + pad, subY, font.m_92895_(subFit), 9)) gg.m_280430_(font, Component.m_237113_(subFit), px + pad, subY, MUTED);

        // 数据行
        int y = linesY;
        int maxLines = Math.max(0, (maxBottom - (cp ? 2 : 4) - footerH - linesY) / lineH);
        int shown = Math.min(lines.size(), maxLines);
        for (int i = 0; i < shown; i++) {
            if (!underMenu(px + pad, y, font.m_92895_(lines.get(i)), 9)) gg.m_280430_(font, Component.m_237113_(lines.get(i)), px + pad, y, 0xFFB8C1CB);
            y += lineH;
        }
        if (shown < lines.size() && shown > 0) {
            // 空间实在不够时，最后一行末尾加省略号提示
            String last = fit(font, lines.get(shown - 1) + "...", textW);
            gg.m_280509_(px + pad - 1, y - lineH, px + pw - pad + 1, y, 0xCC121A22);
            if (!underMenu(px + pad, y - lineH, font.m_92895_(last), 9)) gg.m_280430_(font, Component.m_237113_(last), px + pad, y - lineH, 0xFFB8C1CB);
        }
        if (!cp) {
            if (!underMenu(px + pad, panelBottom - 14, font.m_92895_("T 科技树"), 9)) gg.m_280430_(font, Component.m_237113_("T 科技树"), px + pad, panelBottom - 14, 0xFF6F7A85);
        }
    }

    /** 按像素宽度折行；保留 "标签    " 前缀，续行缩进两格。 */
    private static List<String> wrap(Font font, String text, int maxWidth) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isEmpty()) { out.add(""); return out; }
        if (font.m_92895_(text) <= maxWidth) { out.add(text); return out; }
        String head = "";
        String rest = text;
        int idx = -1;
        for (int i = 0; i + 1 < text.length(); i++) {
            if (text.charAt(i) == ' ' && text.charAt(i + 1) == ' ') { idx = i; break; }
        }
        if (idx > 0) {
            head = text.substring(0, idx) + "  ";
            rest = text.substring(idx + 2).trim();
        }
        String indent = "  ";
        String cur = head;
        for (String tok : rest.split("\\s+")) {
            if (tok.isEmpty()) continue;
            String cand = cur.isEmpty() ? tok : (cur.endsWith(" ") ? cur + tok : cur + " " + tok);
            if (font.m_92895_(cand) <= maxWidth) {
                cur = cand;
            } else {
                if (!cur.trim().isEmpty()) out.add(cur);
                String t = tok;
                while (font.m_92895_(indent + t) > maxWidth && t.length() > 1) {
                    int cut = t.length();
                    while (cut > 1 && font.m_92895_(indent + t.substring(0, cut)) > maxWidth) cut--;
                    out.add(indent + t.substring(0, cut));
                    t = t.substring(cut);
                }
                cur = indent + t;
            }
        }
        if (!cur.trim().isEmpty()) out.add(cur);
        if (out.isEmpty()) out.add("");
        return out;
    }

    private static String fit(Font font, String s, int maxWidth) {
        if (s == null || font.m_92895_(s) <= maxWidth) return s == null ? "" : s;
        String ell = "...";
        int ew = font.m_92895_(ell);
        int n = s.length();
        while (n > 1 && font.m_92895_(s.substring(0, n)) + ew > maxWidth) n--;
        return s.substring(0, n) + ell;
    }

    // ------------------------------------------------------------------ 顶栏

    private void drawTop(GuiGraphics gg, int mx, int my, int w, int h) {
        boolean cp = compact(w, h);
        Font font = f_96547_;
        // 三条杠菜单按钮
        int[] mb = menuBtn();
        boolean mhover = inRect(mx, my, mb);
        if (mhover) {
            gg.m_280509_(mb[0], mb[1], mb[0] + mb[2], mb[1] + mb[3], 0x332B3A4A);
            gg.m_280509_(mb[0], mb[1] + mb[3] - 2, mb[0] + mb[2], mb[1] + mb[3], GOLD);
        }
        int bx = mb[0] + mb[2] / 2 - (cp ? 9 : 11);
        int bw3 = cp ? 18 : 22;
        int y0 = mb[1] + mb[3] / 2 - (cp ? 7 : 8);
        for (int i = 0; i < 3; i++) {
            gg.m_280509_(bx, y0 + i * (cp ? 5 : 7), bx + bw3, y0 + i * (cp ? 5 : 7) + (cp ? 2 : 3), mhover ? 0xFFFFD37A : 0xFFE6E9EC);
        }

        // 右上角：真实 GZL 档案（服务端同步的研发点 / 银币 + 账号名）
        if (!GzlGateway.isAuthenticated()) return;
        Profile.ensureLoaded();
        String eco = Profile.ecoText() + "   ·   " + GzlGateway.accountLabel();
        int ecoW = font.m_92895_(eco);
        if (cp) {
            gg.m_280430_(font, Component.m_237113_("钢铁战役"), 50, 12, 0xFFF0E6C8);
            gg.m_280430_(font, Component.m_237113_(eco), w - ecoW - 12, 12, 0xFFF0D48A);
        } else {
            gg.m_280430_(font, Component.m_237113_("钢铁战役"), 62, 19, 0xFFF0E6C8);
            gg.m_280430_(font, Component.m_237113_(eco), w - ecoW - 30, 18, 0xFFF0D48A);
        }

        // 科技树
        int[] tb = techBtn();
        boolean thover = inRect(mx, my, tb);
        int ty = cp ? 12 : 18;
        gg.m_280430_(font, Component.m_237113_("科技树"), cp ? (tb[0] + 8) : 160, ty, thover ? 0xFFFFFFFF : MUTED);

        // 加入战役：金属框 + 渐变 + 斜纹 + 移动箭头 + 呼吸光 + 悬停流光 + 按下涟漪
        int[] b = battleBtn();
        boolean hover = inBattle(mx, my);
        UiKit.actionButton(gg, b[0], b[1], b[2], b[3], "加入战役", hover, true, "join", 0xFFE24A3B);
    }

    private void panel(GuiGraphics gg, int x, int y, int w, int h) {
        gg.m_280509_(x, y, x + w, y + h, PANEL);
        gg.m_280509_(x, y, x + w, y + 1, LINE);
        gg.m_280509_(x, y + h - 1, x + w, y + h, LINE);
        gg.m_280509_(x, y, x + 1, y + h, LINE);
        gg.m_280509_(x + w - 1, y, x + w, y + h, LINE);
    }

    // ------------------------------------------------------------------ 坦克剪影

    private void drawTank(GuiGraphics gg, int x, int y, int w, int h) {
        long t = UiKit.now();
        int bob = (int) Math.round(Math.sin(t / 1300.0) * 1.6);
        y += bob;
        // 地面接触阴影 + 环境光
        for (int i = 0; i < 6; i++) {
            float a = 0.20f - i * 0.03f;
            UiKit.roundFill(gg, x + 26 - i * 5, y + h - 18 - i, w - 52 + i * 10, 12 + i * 2, UiKit.alpha(0x000000, Math.max(0.02f, a)), 8);
        }
        UiKit.glow(gg, x + w / 2 - 110, y + h - 96, 220, 80, 0xFFC9A227, 0.45f);
        // 履带
        int ty = y + h - 62, th = 40;
        UiKit.roundFill(gg, x + 16, ty, w - 32, th, 0xFF121519, 10);
        UiKit.roundFill(gg, x + 16, ty, w - 32, 7, 0xFF2C3238, 4);
        UiKit.roundFill(gg, x + 16, ty + th - 7, w - 32, 7, 0xFF20252A, 4);
        // 负重轮
        int wheels = 7;
        for (int i = 0; i < wheels; i++) {
            int cx = x + 34 + i * (w - 68) / (wheels - 1);
            UiKit.roundFill(gg, cx - 9, ty + 7, 18, 26, 0xFF2B3137, 7);
            UiKit.roundFill(gg, cx - 6, ty + 10, 12, 20, 0xFF3D444B, 5);
            UiKit.roundFill(gg, cx - 3, ty + 15, 6, 10, 0xFF8D7A47, 3);
            // 履带齿
            gg.m_280509_(cx - 10, ty + 1, cx - 5, ty + 4, 0xFF3B4249);
            gg.m_280509_(cx + 5, ty + 1, cx + 10, ty + 4, 0xFF3B4249);
        }
        // 车体（下/上装甲、侧裙、首上斜甲）
        UiKit.roundFill(gg, x + 34, y + h - 82, w - 68, 24, 0xFF3C4433, 4);
        UiKit.gradient(gg, x + 34, y + h - 82, w - 68, 24, 0xFF596349, 0xFF333B2C);
        UiKit.roundFill(gg, x + 40, y + h - 90, w - 80, 14, 0xFF4C563F, 4);
        UiKit.gradient(gg, x + 40, y + h - 90, w - 80, 14, 0xFF778266, 0xFF4A533C);
        // 首上斜甲高光
        for (int i = 0; i < 10; i++) gg.m_280509_(x + 44 + i * 3, y + h - 76 + i, x + 92 + i * 3, y + h - 75 + i, 0x33FFF2C8);
        // 侧裙 / 爆反块
        for (int i = 0; i < 6; i++) {
            int bx = x + 42 + i * ((w - 104) / 6);
            UiKit.roundFill(gg, bx, y + h - 78, (w - 104) / 6 - 5, 15, 0xFF454E3A, 3);
            UiKit.roundFill(gg, bx + 1, y + h - 78, (w - 104) / 6 - 7, 4, 0xFF6C7659, 2);
        }
        // 炮塔底座
        UiKit.roundFill(gg, x + 64, y + h - 110, w - 140, 24, 0xFF2F3629, 9);
        UiKit.gradient(gg, x + 64, y + h - 110, w - 140, 24, 0xFF5A634A, 0xFF353C2D);
        // 炮塔主体（层叠圆角，做出装甲倾角）
        UiKit.roundFill(gg, x + 74, y + h - 124, w - 164, 28, 0xFF2A3125, 12);
        UiKit.gradient(gg, x + 78, y + h - 122, w - 172, 23, 0xFF7B8669, 0xFF4C553E);
        UiKit.roundFill(gg, x + 86, y + h - 128, w - 190, 10, 0xFF656F56, 5);
        // 车长周视镜 / 舱盖
        UiKit.roundFill(gg, x + w / 2 - 26, y + h - 136, 30, 13, 0xFF394132, 5);
        UiKit.roundFill(gg, x + w / 2 - 22, y + h - 134, 22, 5, 0xFF8C977A, 2);
        UiKit.roundFill(gg, x + w / 2 + 22, y + h - 133, 16, 9, 0xFF2E3528, 4);
        gg.m_280509_(x + w / 2 + 25, y + h - 136, x + w / 2 + 28, y + h - 132, 0xFFCBD3B8);
        // 炮盾 + 炮管（热护套环 + 炮口制退器）
        UiKit.roundFill(gg, x + w - 120, y + h - 117, 26, 20, 0xFF343B2D, 6);
        UiKit.gradient(gg, x + w - 118, y + h - 114, 64, 10, 0xFF4C553E, 0xFF2B3125);
        int bx0 = x + w - 94, by0 = y + h - 113, bl = 82;
        UiKit.roundFill(gg, bx0, by0, bl, 8, 0xFF232820, 3);
        UiKit.gradient(gg, bx0, by0, bl - 6, 5, 0xFF4B5342, 0xFF242921);
        for (int i = 0; i < 4; i++) gg.m_280509_(bx0 + 14 + i * 16, by0 - 1, bx0 + 17 + i * 16, by0 + 9, 0xFF6A735B);
        UiKit.roundFill(gg, bx0 + bl - 10, by0 - 3, 16, 14, 0xFF2A2F26, 4);
        UiKit.roundFill(gg, bx0 + bl - 4, by0 - 1, 6, 10, 0xFF171B15, 2);
        // 炮塔附件：烟雾发射器、储物箱、天线
        for (int i = 0; i < 4; i++) {
            UiKit.roundFill(gg, x + 80 + i * 9, y + h - 130, 6, 9, 0xFF2D3428, 2);
            gg.m_280509_(x + 82 + i * 9, y + h - 132, x + 84 + i * 9, y + h - 129, 0xFF7A846A);
        }
        UiKit.roundFill(gg, x + 96, y + h - 138, 42, 11, 0xFF3C4433, 4);
        UiKit.gradient(gg, x + 97, y + h - 138, 40, 4, 0xFF6D775D, 0xFF3C4433);
        // 车灯（呼吸微光）
        int la = (int) (140 + 70 * Math.sin(t / 800.0));
        UiKit.glow(gg, x + 44, y + h - 94, 18, 10, 0xFFFFE7A8, 0.35f);
        UiKit.roundFill(gg, x + 46, y + h - 94, 13, 8, (Math.max(0, Math.min(255, la)) << 24) | 0xFFF2D58A, 3);
        // 天线
        gg.m_280509_(x + w - 96, y + h - 160, x + w - 94, y + h - 122, 0xFF6A735B);
        gg.m_280509_(x + w - 96, y + h - 162, x + w - 92, y + h - 160, 0xFFC9A227);
        // 细尘
        for (int i = 0; i < 8; i++) {
            int px = x + 30 + (int) ((t / 14 + i * 53) % Math.max(1, w - 60));
            int py = y + h - 12 - (int) ((t / 70 + i * 11) % 14);
            gg.m_280509_(px, py, px + 2, py + 2, 0x33E8D9A8);
        }
    }

    // ------------------------------------------------------------------ 底部出战队列

    private int[] cardRect(int i, int w, int h) {
        boolean cp = compact(w, h);
        int margin = cp ? 10 : 24;
        int gap = cp ? 5 : 10;
        int cardY = barTop(w, h) + (cp ? 18 : 24);
        int cardH = cp ? 46 : 58;
        int cardW = (w - margin * 2 - gap * 4) / 5;
        return new int[]{margin + i * (cardW + gap), cardY, cardW, cardH};
    }

    private void drawTech(GuiGraphics gg, int w, int h, boolean cp) {
        Font font = f_96547_;
        int by = borderY(w, h);
        int bt = barTop(w, h);
        gg.m_280509_(0, by, w, h, 0xE60A0D11);
        gg.m_280509_(0, by, w, by + 1, GOLD);
        gg.m_280430_(font, Component.m_237113_("出战队列"), cp ? 10 : 24, bt + (cp ? 4 : 8), TEXT);

        for (int i = 0; i < 5; i++) {
            int[] r = cardRect(i, w, h);
            int x = r[0], y = r[1], cwid = r[2], ch = r[3];
            boolean active = i == BattleConfig.lineupIndex;
            gg.m_280509_(x, y, x + cwid, y + ch, active ? 0xEE2B3A4A : PANEL2);
            gg.m_280509_(x, y, x + cwid, y + 1, active ? GOLD : LINE);
            gg.m_280430_(font, Component.m_237113_("" + (i + 1)), x + 4, y + 3, GOLD);
            if (Lineup.NAMES[i] != null) {
                if (cp) {
                    String nm = fit(font, Lineup.NAMES[i], cwid - 8);
                    gg.m_280430_(font, Component.m_237113_(nm), x + 4, y + 15, active ? 0xFFFFFFFF : TEXT);
                    gg.m_280430_(font, Component.m_237113_("权重 " + Weights.of(Lineup.NAMES[i])), x + 4, y + 29, 0xFFC9A227);
                } else {
                    SteelHangar.icon(gg, Lineup.ICONS[i], x + 14, y + 10, 30, 30);
                    String nm = fit(font, Lineup.NAMES[i], cwid - 52 - 6);
                    gg.m_280430_(font, Component.m_237113_(nm), x + 52, y + 12, active ? 0xFFFFFFFF : TEXT);
                    gg.m_280430_(font, Component.m_237113_("权重 " + Weights.of(Lineup.NAMES[i])), x + 52, y + 30, 0xFFC9A227);
                }
            } else {
                gg.m_280430_(font, Component.m_237113_("空"), x + (cp ? 4 : 18), y + (cp ? 16 : 26), 0xFF6F7A85);
            }
        }
    }

    // ------------------------------------------------------------------ 交互

    @Override
    public boolean m_7933_(int key, int scan, int mods) {
        if (!GzlGateway.isAuthenticated()) { GzlGateway.requireLogin(); return true; }
        if (key == 84) { // T
            this.f_96541_.m_91152_(new TechTreeScreen());
            return true;
        }
        return super.m_7933_(key, scan, mods);
    }

    @Override
    public boolean m_6375_(double mx, double my, int button) {
        int lw = f_96543_, lh = f_96544_;
        if (!GzlGateway.isAuthenticated()) { GzlGateway.requireLogin(); return true; }
        if (button == 0) {
            for (int i = 0; i < 5; i++) {
                if (inRect(mx, my, cardRect(i, lw, lh))) {
                    BattleConfig.lineupIndex = i;
                    BattleConfig.vehicleId = Lineup.IDS[i] != null ? Lineup.IDS[i] : BattleConfig.vehicleId;
                    return true;
                }
            }
            if (inBattle(mx, my)) {
                UiKit.press("join");
                boolean any = false;
                for (int i = 0; i < 5; i++) if (Lineup.IDS[i] != null) any = true;
                if (!any) {
                    this.f_96541_.m_91152_(new SteelPopupScreen(this, "无法加入战役", "当前出战队列无可用载具", "请先在科技树里装配出战载具"));
                    return true;
                }
                if (Lineup.IDS[BattleConfig.lineupIndex] == null) {
                    for (int i = 0; i < 5; i++) if (Lineup.IDS[i] != null) {
                        BattleConfig.lineupIndex = i;
                        BattleConfig.vehicleId = Lineup.IDS[i];
                        break;
                    }
                }
                // 防连点 + 旧世界残留保护：世界仍开着时先彻底回机库，避免重复 openWorld 触发文件锁崩溃
                if (openingWorld) return true;
                if (this.f_96541_.f_91073_ != null || this.f_96541_.m_91092_() != null) {
                    steel.client.BattleStarter.goTitle();
                    return true;
                }
                openingWorld = true;
                try {
                    this.f_96541_.m_231466_().m_233133_(this, "钢铁战役");
                } catch (Throwable t) {
                    openingWorld = false;
                    this.f_96541_.m_91152_(new SteelPopupScreen(this, "无法加入战役", "打开战场失败：" + t.getMessage(), "请返回机库后重试"));
                }
                return true;
            }
            if (inRect(mx, my, menuBtn())) {
                this.f_96541_.m_91152_(new SteelMenuOverlayScreen(this));
                return true;
            }
            if (inRect(mx, my, techBtn())) {
                this.f_96541_.m_91152_(new TechTreeScreen());
                return true;
            }
        }
        return super.m_6375_(mx, my, button);
    }

    @Override public boolean m_7043_() { return false; }
}
