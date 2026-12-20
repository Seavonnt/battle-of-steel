package net.minecraft.client.gui.screens;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import steel.client.BattleStarter;
import steel.client.UiKit;

/** 战雷式暂停菜单：居中面板 + 图标 + 依次滑入动画 + 悬停金色标记；小窗口自动紧凑。 */
public class PauseScreen extends Screen {
    private static final String[] ITEMS = {"继续", "游戏选项", "按键设置", "帮助", "弃机（跳伞）", "逃离战场"};
    private static final String[] ICONS = {"play", "monitor", "keyboard", "info", "heli", "exit"};
    private static final String[] DESC = {
        "回到战场", "画面 / 音频 / 操作 / 语言", "改键与恢复默认", "操作提示", "放弃当前载具并回出生选择页", "结算前离开将撤销本局击杀收益"
    };
    private final long openedAt = UiKit.now();
    private int hover = -1;
    private int itemY, gap, rowH, panelX, panelY, panelW, panelH;
    private boolean compact;

    public PauseScreen(boolean flag) { super(Component.m_237113_("游戏菜单")); }

    @Override protected void m_7856_() {}

    private void layout(int w, int h) {
        compact = h < 360 || w < 620;
        panelW = Math.min(compact ? 360 : 440, w - (compact ? 16 : 36));
        rowH = compact ? 26 : 36;
        gap = compact ? 2 : 4;
        int head = compact ? 8 : 58;
        panelH = head + ITEMS.length * (rowH + gap) + (compact ? 4 : 12);
        panelX = (w - panelW) / 2;
        panelY = Math.max(compact ? 28 : 40, (h - panelH) / 2);
        itemY = panelY + head;
    }

    @Override
    public void m_88315_(GuiGraphics gg, int mx, int my, float partial) {
        int w = f_96543_, h = f_96544_;
        layout(w, h);
        gg.m_280509_(0, 0, w, h, 0x99000000);
        int barH = compact ? 28 : 44;
        gg.m_280509_(0, 0, w, barH, 0xCC080B0F);
        gg.m_280509_(0, barH - 2, w, barH, UiKit.GOLD);
        gg.m_280430_(f_96547_, Component.m_237113_("游戏菜单"), 18, compact ? 9 : 16, UiKit.TEXT);
        if (!compact) {
            String sub = "PAUSED / 战斗暂停";
            gg.m_280430_(f_96547_, Component.m_237113_(sub), 18 + f_96547_.m_92895_("游戏菜单") + 14, 20, UiKit.DIM);
        }

        float a = UiKit.easeOut(openedAt, 260L);
        int off = (int) ((compact ? 10 : 22) * (1f - a));
        UiKit.panel(gg, panelX, panelY + off, panelW, panelH, true);
        if (!compact) {
            UiKit.icon(gg, "gear", panelX + 16, panelY + off + 14, 16, UiKit.GOLD);
            gg.m_280430_(f_96547_, Component.m_237113_("战斗菜单"), panelX + 40, panelY + off + 18, UiKit.MUTED);
            gg.m_280509_(panelX + 14, panelY + off + 42, panelX + panelW - 14, panelY + off + 43, 0x44AAB7C4);
        }

        hover = -1;
        for (int i = 0; i < ITEMS.length; i++) {
            int y = itemY + off + i * (rowH + gap);
            boolean hov = mx >= panelX + 12 && mx <= panelX + panelW - 12 && my >= y && my <= y + rowH;
            if (hov) hover = i;
            float ia = UiKit.easeOut(openedAt + i * 28L, 260L);
            int slide = (int) ((compact ? 10 : 18) * (1f - ia));
            int x = panelX + (compact ? 8 : 12) + slide;
            if (hov) {
                gg.m_280509_(x, y, panelX + panelW - (compact ? 8 : 12), y + rowH, 0xEE243341);
                gg.m_280509_(x, y, x + 3, y + rowH, UiKit.GOLD);
            } else {
                gg.m_280509_(x, y, panelX + panelW - (compact ? 8 : 12), y + rowH, 0x66101820);
            }
            int iconColor = i == ITEMS.length - 1 ? (hov ? UiKit.RED_HI : 0xFFE6A09A) : (hov ? UiKit.GOLD_HI : UiKit.MUTED);
            int isz = compact ? 14 : 16;
            if (i < ICONS.length) UiKit.icon(gg, ICONS[i], x + (compact ? 10 : 14), y + (rowH - isz) / 2, isz, iconColor);
            int tx = x + (compact ? 32 : 42);
            gg.m_280430_(f_96547_, Component.m_237113_(ITEMS[i]), tx, y + (rowH - 8) / 2, hov ? 0xFFFFFFFF : UiKit.TEXT);
            if (!compact) {
                String ds = DESC[i];
                int dw = f_96547_.m_92895_(ds);
                // 说明改为右侧单行对齐，避免和左侧标题上下叠在一起
                if (dw < panelW - 190) {
                    int dx = panelX + panelW - 40 - dw;
                    if (dx > tx + f_96547_.m_92895_(ITEMS[i]) + 16) {
                        gg.m_280430_(f_96547_, Component.m_237113_(ds), dx, y + (rowH - 8) / 2, UiKit.DIM);
                    }
                }
            }
            if (hov) UiKit.icon(gg, "chevron-right", panelX + panelW - 28, y + (rowH - 10) / 2, 10, UiKit.GOLD);
        }
        if (!compact) {
            String foot = "ESC 返回战场 · 服务端已保存本局击毁与资产";
            gg.m_280430_(f_96547_, Component.m_237113_(foot), panelX + (panelW - f_96547_.m_92895_(foot)) / 2, panelY + off + panelH + 10, UiKit.DIM);
        }
    
        UiKit.enterFade(gg, openedAt, w, h);
}

    private int hitItem(double mx, double my) {
        int w = f_96543_, h = f_96544_;
        layout(w, h);
        for (int i = 0; i < ITEMS.length; i++) {
            int y = itemY + i * (rowH + gap);
            if (mx >= panelX + 12 && mx <= panelX + panelW - 12 && my >= y && my <= y + rowH) return i;
        }
        return -1;
    }

    @Override
    public boolean m_6375_(double mx, double my, int button) {
        if (button == 0) {
            int i = hitItem(mx, my);
            if (i >= 0) {
                switch (i) {
                    case 0 -> resume();
                    case 1 -> f_96541_.m_91152_(new SteelSettingsScreen(this, 0));
                    case 2 -> f_96541_.m_91152_(new SteelKeyBindsScreen(this));
                    case 3 -> f_96541_.m_91152_(new SteelPopupScreen(this, "操作提示",
                            "WASD 移动 · 鼠标瞄准 · 左键开火 · R 装填", "武器切换 / 载具按键可在「按键设置」中查看；ESC 打开本菜单"));
                    case 4 -> { BattleStarter.abandonCurrent(); f_96541_.m_91152_(new BattleSelectScreen()); }
                    case 5 -> returnToTitle();
                }
                return true;
            }
        }
        return super.m_6375_(mx, my, button);
    }

    private void returnToTitle() {
        steel.client.Lineup.save();
        if (f_96541_.f_91073_ != null) f_96541_.f_91073_.m_7462_();
        steel.client.BattleStarter.requestTitle();
    }

    private void resume() {
        if (BattleStarter.isSelectPhase()) f_96541_.m_91152_(new BattleSelectScreen());
        else f_96541_.m_91152_(null);
    }

    @Override
    public boolean m_7933_(int key, int scan, int mods) {
        if (key == 256) { resume(); return true; }
        return super.m_7933_(key, scan, mods);
    }

    @Override public boolean m_7043_() { return false; }
}
