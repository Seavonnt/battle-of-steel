package net.minecraft.client.gui.screens;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import steel.client.UiKit;

/** 通用提示弹窗：全屏暗底 + 居中面板 + “确定”按钮；带滑入/淡入动画与图标。点任意处/回车/ESC 关闭并回到父界面。 */
public class SteelPopupScreen extends Screen {
    private static final int GOLD = 0xFFC9A227;
    private final Screen parent;
    private final String title;
    private final String message;
    private final String sub;
    private final long openedAt = UiKit.now();

    public SteelPopupScreen(Screen parent, String title, String message, String sub) {
        super(Component.m_237113_("提示"));
        this.parent = parent;
        this.title = title;
        this.message = message;
        this.sub = sub;
    }

    @Override
    public void m_88315_(GuiGraphics gg, int mouseX, int mouseY, float partial) {
        int w = f_96543_, h = f_96544_;
        float a = UiKit.easeOut(openedAt, 220L);
        int off = (int) (18 * (1f - a));
        // 全屏暗底（父界面不绘制，避免文字延后 flush 透到弹窗上）
        gg.m_280509_(0, 0, w, h, 0xE6080B0F);
        float popScale = 0.90f + 0.10f * UiKit.easeOutBack(openedAt, 300L);
        UiKit.pushScale(gg, w / 2f, h / 2f, popScale);
        int pw = Math.min(440, w - 32), ph = 168;
        int px = (w - pw) / 2, py = (h - ph) / 2 + off;
        Font font = f_96547_;
        UiKit.panel(gg, px, py, pw, ph, true);
        // 图标 + 标题
        String t = title == null ? "提示" : title;
        UiKit.icon(gg, "warning", px + 18, py + 14, 18, UiKit.GOLD_HI);
        gg.m_280430_(font, Component.m_237113_(t), px + (pw - font.m_92895_(t)) / 2 + 8, py + 18, 0xFFFFD37A);
        gg.m_280509_(px + 16, py + 40, px + pw - 16, py + 41, 0x44AAB7C4);
        // 正文
        int my = py + 56;
        gg.m_280430_(font, Component.m_237113_(message), px + (pw - font.m_92895_(message)) / 2, my, 0xFFF0E6C8);
        if (sub != null && !sub.isEmpty()) {
            gg.m_280430_(font, Component.m_237113_(sub), px + (pw - font.m_92895_(sub)) / 2, my + 20, 0xFF9AA4AD);
        }
        // 确定按钮
        int bw = 120, bh = 28;
        int bx = (w - bw) / 2, by = py + ph - 46;
        boolean hover = mouseX >= bx && mouseX <= bx + bw && mouseY >= by && mouseY <= by + bh;
        UiKit.button(gg, bx, by, bw, bh, "确定", hover, true);
        UiKit.pop(gg);
        UiKit.enterFade(gg, openedAt, w, h);
}

    @Override
    public boolean m_6375_(double mx, double my, int button) {
        if (button == 0) {
            this.f_96541_.m_91152_(parent);
            return true;
        }
        return super.m_6375_(mx, my, button);
    }

    @Override
    public boolean m_7933_(int key, int scan, int mods) {
        if (key == 256 || key == 257 || key == 28) {
            this.f_96541_.m_91152_(parent);
            return true;
        }
        return super.m_7933_(key, scan, mods);
    }

    @Override public boolean m_7043_() { return false; }
}
