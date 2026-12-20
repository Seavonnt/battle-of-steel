package net.minecraft.client.gui.screens;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import steel.client.UiKit;

/** 战役结算：逐行滑入动画 + 自绘按钮 + 战雷风面板。 */
public class ResultScreen extends Screen {
    private final String text;
    private final long openedAt = UiKit.now();
    private int hoverBtn = -1;
    private String win = "";

    public ResultScreen(String text) {
        super(Component.m_237113_("战役结算"));
        this.text = text == null ? "" : text;
        int nl = this.text.indexOf('\n');
        this.win = (nl > 0 ? this.text.substring(0, nl) : this.text).trim();
    }

    @Override protected void m_7856_() {}

    private boolean compact(int w, int h) { return h < 330 || w < 620; }

    private int[] btnRect(int i, int w, int h) {
        boolean cp = compact(w, h);
        int bw = cp ? 122 : 150, bh = cp ? 26 : 34, gap = cp ? 10 : 16;
        int total = bw * 2 + gap;
        int x = (w - total) / 2 + (i == 0 ? 0 : bw + gap);
        int y = h - (cp ? 34 : 62);
        return new int[]{x, y, bw, bh};
    }

    @Override
    public void m_88315_(GuiGraphics gg, int mx, int my, float pt) {
        int w = f_96543_, h = f_96544_;
        boolean cp = compact(w, h);
        gg.m_280509_(0, 0, w, h, 0xEB05080C);
        long t = UiKit.now();
        for (int i = 0; i < 5; i++) {
            int y = (int) ((h * (i + 1) / 6.0 + Math.sin(t / 3200.0 + i) * 10) % h);
            gg.m_280509_(0, y, w, y + 1, 0x0D55D7FF);
        }
        boolean winB = win.startsWith("胜利");
        boolean loseB = win.startsWith("战败");
        int accent = winB ? UiKit.GOLD_HI : (loseB ? UiKit.RED_HI : UiKit.CYAN);
        int barH = cp ? 34 : 48;
        gg.m_280509_(0, 0, w, barH, 0xEE080C11);
        gg.m_280509_(0, barH - 2, w, barH, accent);
        UiKit.icon(gg, "flag", cp ? 12 : 20, cp ? 9 : 15, cp ? 14 : 18, accent);
        gg.m_280430_(f_96547_, Component.m_237113_(cp ? "战役结算" : "战役结算 / BATTLE REPORT"), cp ? 34 : 48, cp ? 11 : 17, UiKit.TEXT);

        float a = UiKit.easeOut(openedAt, 260L);
        int pw = Math.min(760, w - (cp ? 20 : 48)), px = (w - pw) / 2;
        int ph = cp ? Math.max(64, h - 100) : Math.min(h - 150, 280);
        int py = (cp ? 42 : 76) + (int) ((cp ? 8 : 16) * (1f - a));
        UiKit.panel(gg, px, py, pw, ph, true);
        String badge = winB ? "VICTORY" : (loseB ? "DEFEAT" : "DRAW");
        if (!cp) gg.m_280430_(f_96547_, Component.m_237113_(badge), px + pw - f_96547_.m_92895_(badge) - 18, py + 16, accent);

        String[] lines = text.split("\n", -1);
        int maxW = pw - (cp ? 20 : 48);
        int lineY = py + (cp ? 10 : 44);
        int lineStep = cp ? 15 : 23;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.isEmpty()) continue;
            if (lineY + 12 > py + ph - 2) break;
            float la = UiKit.easeOut(openedAt + 60L + i * 80L, 300L);
            int slide = (int) ((cp ? 12 : 26) * (1f - la));
            int color = UiKit.TEXT;
            if (i == 0) color = winB ? UiKit.GOLD_HI : (loseB ? UiKit.RED_HI : UiKit.TEXT);
            else if (i == 1) color = UiKit.GREEN;
            else color = 0xFFB8C1CB;
            String fit = fit(line, maxW);
            gg.m_280430_(f_96547_, Component.m_237113_(fit), px + (cp ? 10 : 24) + slide, lineY, color);
            if (i == 0 && !cp) gg.m_280509_(px + 24, lineY + 14, px + pw - 24, lineY + 15, 0x44AAB7C4);
            lineY += lineStep;
        }

        hoverBtn = -1;
        String[] labels = {"查看科技树", "返回机库"};
        for (int i = 0; i < 2; i++) {
            int[] r = btnRect(i, w, h);
            boolean hov = mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
            if (hov) hoverBtn = i;
            UiKit.button(gg, r[0], r[1], r[2], r[3], labels[i], hov, i == 1);
            if (i == 0) UiKit.icon(gg, "refresh", r[0] + 16, r[1] + 10, 14, hov ? UiKit.GOLD_HI : UiKit.MUTED);
            else UiKit.icon(gg, "back", r[0] + 16, r[1] + 10, 14, UiKit.GOLD_HI);
        }
        if (!cp) {
            String foot = "收益已由服务端入账；左下角可查看科技树，返回机库后会自动检查更新";
            gg.m_280430_(f_96547_, Component.m_237113_(foot), px + (pw - f_96547_.m_92895_(foot)) / 2, py + ph + 10, UiKit.DIM);
        }
        if (steel.client.ClientUpdate.hasUpdate()) {
            String up = "客户端有更新：离开结算后需更新，旧版本无法继续联机";
            gg.m_280430_(f_96547_, Component.m_237113_(up), (w - f_96547_.m_92895_(up)) / 2, h - (cp ? 14 : 20) - 8, UiKit.AMBER);
        }
        // 保持 Screen 基类生命周期（无原生控件）
        super.m_88315_(gg, mx, my, pt);
        UiKit.enterFade(gg, openedAt, w, h);
    }

    private String fit(String s, int maxW) {
        if (s == null) return "";
        if (f_96547_.m_92895_(s) <= maxW) return s;
        String t = s;
        while (t.length() > 1 && f_96547_.m_92895_(t + "…") > maxW) t = t.substring(0, t.length() - 1);
        return t + "…";
    }

    @Override
    public boolean m_6375_(double mx, double my, int button) {
        if (button != 0) return super.m_6375_(mx, my, button);
        int w = f_96543_, h = f_96544_;
        for (int i = 0; i < 2; i++) {
            int[] r = btnRect(i, w, h);
            if (mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3]) {
                if (i == 0) this.f_96541_.m_91152_(new TechTreeScreen());
                else steel.client.BattleStarter.goTitle();
                return true;
            }
        }
        return super.m_6375_(mx, my, button);
    }

    @Override
    public boolean m_7933_(int key, int scan, int mods) {
        if (key == 256 || key == 257) { steel.client.BattleStarter.goTitle(); return true; }
        return super.m_7933_(key, scan, mods);
    }

    @Override public boolean m_7043_() { return false; }
}
