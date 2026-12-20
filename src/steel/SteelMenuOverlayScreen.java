package net.minecraft.client.gui.screens;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import steel.client.UiKit;

/** 三条杠折叠菜单（挂在按钮正下方的小下拉窗），带展开动画、图标与悬停高亮。 */
public class SteelMenuOverlayScreen extends Screen {
    private final Screen parent;
    private static final String[] ITEMS = {"语言", "画面 / 设置", "按键设置", "退出游戏"};
    private static final String[] ICONS = {"globe", "monitor", "keyboard", "exit"};
    private static final int GOLD = 0xFFC9A227;
    private static final int PANEL = 0xFF0A1016;
    private static final int ITEM = 0xFFD8DEE5;
    private final long openedAt = UiKit.now();

    public SteelMenuOverlayScreen(Screen parent) {
        super(Component.m_237113_("菜单"));
        this.parent = parent;
    }

    public static boolean compact(int w, int h) { return w < 620 || h < 380; }
    public static int[] menuBtn(int w, int h) { return compact(w, h) ? new int[]{4, 1, 40, 31} : new int[]{8, 4, 46, 42}; }

    /** 下拉窗几何：{X, Y, W, IH, pad, panelH}。 */
    public static int[] geo(int w, int h) {
        boolean cp = compact(w, h);
        int[] mb = menuBtn(w, h);
        int W = cp ? 156 : 188;
        int IH = cp ? 24 : 30;
        int pad = cp ? 6 : 8;
        int X = mb[0];
        int Y = cp ? 35 : 56;
        int panelH = pad * 2 + ITEMS.length * IH;
        return new int[]{X, Y, W, IH, pad, panelH};
    }

    private int animPanelH(int panelH) {
        float a = UiKit.easeOut(openedAt, 200L);
        return Math.max(2, (int) (panelH * a));
    }

    @Override
    public void m_88315_(GuiGraphics gg, int mouseX, int mouseY, float partial) {
        parent.m_88315_(gg, mouseX, mouseY, partial);
        int w = f_96543_, h = f_96544_;
        boolean cp = compact(w, h);
        Font font = f_96547_;
        int[] g = geo(w, h);
        int X = g[0], Y = g[1], W = g[2], IH = g[3], pad = g[4], panelH = g[5];
        int aH = animPanelH(panelH);
        float a = UiKit.easeOut(openedAt, 200L);

        // 三条杠按钮激活态
        int[] mb = menuBtn(w, h);
        gg.m_280509_(mb[0], mb[1], mb[0] + mb[2], mb[1] + mb[3], 0x332B3A4A);
        gg.m_280509_(mb[0], mb[1] + mb[3] - 2, mb[0] + mb[2], mb[1] + mb[3], GOLD);
        int bxx = mb[0] + mb[2] / 2 - (cp ? 9 : 11);
        int bw3 = cp ? 18 : 22;
        int y0 = mb[1] + mb[3] / 2 - (cp ? 7 : 8);
        for (int i = 0; i < 3; i++) gg.m_280509_(bxx, y0 + i * (cp ? 5 : 7), bxx + bw3, y0 + i * (cp ? 5 : 7) + (cp ? 2 : 3), 0xFFFFD37A);

        // 阴影 + 面板（展开动画）
        gg.m_280509_(X + 5, Y + 5, X + W + 5, Y + aH + 5, 0x77000000);
        gg.m_280509_(X, Y, X + W, Y + aH, PANEL);
        gg.m_280509_(X, Y, X + W, Y + 2, GOLD);
        gg.m_280509_(X, Y + aH - 1, X + W, Y + aH, GOLD);
        gg.m_280509_(X, Y, X + 1, Y + aH, GOLD);
        gg.m_280509_(X + W - 1, Y, X + W, Y + aH, GOLD);

        for (int i = 0; i < ITEMS.length; i++) {
            int iy = Y + pad + i * IH;
            if (iy + IH > Y + aH + 2) break;
            boolean hover = mouseX >= X && mouseX <= X + W && mouseY >= iy && mouseY <= iy + IH;
            if (hover) {
                gg.m_280509_(X + 2, iy + 1, X + W - 2, iy + IH - 1, 0xFF1B2C38);
                gg.m_280509_(X + 2, iy + 1, X + 5, iy + IH - 1, GOLD);
            }
            int ic = i == 3 ? (hover ? 0xFFFF8A7A : 0xFFD8A8A2) : (hover ? UiKit.GOLD_HI : UiKit.MUTED);
            int isz = cp ? 14 : 16;
            int ix = X + (cp ? 12 : 14);
            UiKit.icon(gg, ICONS[i], ix, iy + (IH - isz) / 2, isz, ic);
            if (hover) gg.m_280509_(ix + isz + 8, iy + IH / 2 - 1, ix + isz + 14, iy + IH / 2 + 1, GOLD);
            gg.m_280430_(font, Component.m_237113_(ITEMS[i]), X + (cp ? 38 : 44), iy + (IH - 8) / 2, hover ? 0xFFFFFFFF : ITEM);
            if (hover) UiKit.icon(gg, "chevron-right", X + W - 18, iy + (IH - 10) / 2, 10, GOLD);
        }
    }

    @Override
    public boolean m_6375_(double mx, double my, int button) {
        if (button != 0) return super.m_6375_(mx, my, button);
        int w = f_96543_, h = f_96544_;
        int[] g = geo(w, h);
        int X = g[0], Y = g[1], W = g[2], IH = g[3], pad = g[4], panelH = g[5];
        if (mx < X || mx > X + W || my < Y || my > Y + panelH) {
            this.f_96541_.m_91152_(parent);
            return true;
        }
        for (int i = 0; i < ITEMS.length; i++) {
            int iy = Y + pad + i * IH;
            if (my >= iy && my <= iy + IH) {
                if (i == 0) this.f_96541_.m_91152_(new SteelLanguageScreen(parent));
                else if (i == 1) this.f_96541_.m_91152_(new SteelSettingsScreen(parent, 0));
                else if (i == 2) this.f_96541_.m_91152_(new SteelKeyBindsScreen(parent));
                else if (i == 3) UiKit.quitGame();
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean m_7933_(int key, int scan, int mods) {
        if (key == 256) { this.f_96541_.m_91152_(parent); return true; }
        return super.m_7933_(key, scan, mods);
    }

    @Override public boolean m_7043_() { return false; }
}
