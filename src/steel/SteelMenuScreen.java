package net.minecraft.client.gui.screens;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import steel.client.UiKit;

/** 三条杠下的完整菜单：语言 / 画面设置 / 按键设置 / 返回 / 退出；战雷风卡片 + 动画。 */
public class SteelMenuScreen extends Screen {
    private static final String[] ITEMS = {"语言", "画面 / 音频 / 操作设置", "按键设置", "返回机库", "退出游戏"};
    private static final String[] ICONS = {"globe", "monitor", "keyboard", "back", "exit"};
    private final long openedAt = UiKit.now();
    private int hover = -1;
    private int px, py, pw, ph, rowH;

    public SteelMenuScreen() { super(Component.m_237113_("菜单")); }

    @Override
    protected void m_7856_() {
        pw = Math.min(520, f_96543_ - 40);
        rowH = 42;
        ph = 74 + ITEMS.length * (rowH + 6) + 14;
        px = (f_96543_ - pw) / 2;
        py = Math.max(30, (f_96544_ - ph) / 2);
    }

    @Override
    public void m_88315_(GuiGraphics gg, int mx, int my, float partial) {
        int w = f_96543_, h = f_96544_;
        if (ph == 0) m_7856_();
        long t = UiKit.now();
        for (int y = 0; y < h; y += 1) {
            float k = y / (float) h;
            int r = (int) (7 + 10 * k), g = (int) (10 + 13 * k), b = (int) (14 + 17 * k);
            gg.m_280509_(0, y, w, y + 1, 0xFF000000 | (r << 16) | (g << 8) | b);
        }
        gg.m_280509_(0, 0, w, 48, 0xEE080B0F);
        gg.m_280509_(0, 46, w, 48, UiKit.GOLD);
        UiKit.icon(gg, "gear", 18, 15, 18, UiKit.GOLD);
        gg.m_280430_(f_96547_, Component.m_237113_("菜单"), 44, 14, UiKit.TEXT);
        gg.m_280430_(f_96547_, Component.m_237113_("MENU"), 44 + f_96547_.m_92895_("菜单") + 12, 18, UiKit.DIM);

        float a = UiKit.easeOut(openedAt, 260L);
        int off = (int) (20 * (1f - a));
        UiKit.panel(gg, px, py + off, pw, ph, true);
        hover = -1;
        for (int i = 0; i < ITEMS.length; i++) {
            int y = py + off + 62 + i * (rowH + 6);
            boolean hov = mx >= px + 14 && mx <= px + pw - 14 && my >= y && my <= y + rowH;
            if (hov) hover = i;
            float ia = UiKit.easeOut(openedAt + i * 30L, 240L);
            int slide = (int) (14 * (1f - ia));
            int x = px + 14 + slide;
            if (hov) {
                gg.m_280509_(x, y, px + pw - 14, y + rowH, 0xEE243341);
                gg.m_280509_(x, y, x + 3, y + rowH, UiKit.GOLD);
            } else {
                gg.m_280509_(x, y, px + pw - 14, y + rowH, 0x55101820);
            }
            int ic = i == 4 ? (hov ? UiKit.RED_HI : 0xFFE6A09A) : (hov ? UiKit.GOLD_HI : UiKit.MUTED);
            UiKit.icon(gg, ICONS[i], x + 14, y + (rowH - 18) / 2, 18, ic);
            gg.m_280430_(f_96547_, Component.m_237113_(ITEMS[i]), x + 46, y + (rowH - 8) / 2, hov ? 0xFFFFFFFF : UiKit.TEXT);
            if (hov) UiKit.icon(gg, "chevron-right", px + pw - 30, y + 15, 12, UiKit.GOLD);
        }
        String foot = "所有设置即时生效并自动保存";
        gg.m_280430_(f_96547_, Component.m_237113_(foot), px + (pw - f_96547_.m_92895_(foot)) / 2, py + off + ph + 8, UiKit.DIM);
    }

    @Override
    public boolean m_6375_(double mx, double my, int button) {
        if (button != 0) return super.m_6375_(mx, my, button);
        if (ph == 0) m_7856_();
        for (int i = 0; i < ITEMS.length; i++) {
            int y = py + 62 + i * (rowH + 6);
            if (mx >= px + 14 && mx <= px + pw - 14 && my >= y && my <= y + rowH) {
                switch (i) {
                    case 0 -> f_96541_.m_91152_(new SteelLanguageScreen(this));
                    case 1 -> f_96541_.m_91152_(new SteelSettingsScreen(this, 0));
                    case 2 -> f_96541_.m_91152_(new SteelKeyBindsScreen(this));
                    case 3 -> f_96541_.m_91152_(new TitleScreen());
                    case 4 -> UiKit.quitGame();
                }
                return true;
            }
        }
        return super.m_6375_(mx, my, button);
    }

    @Override
    public boolean m_7933_(int key, int scan, int mods) {
        if (key == 256) { f_96541_.m_91152_(new TitleScreen()); return true; }
        return super.m_7933_(key, scan, mods);
    }

    @Override public boolean m_7043_() { return false; }
}
