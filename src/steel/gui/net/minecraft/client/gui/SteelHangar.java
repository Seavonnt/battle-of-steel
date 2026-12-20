package net.minecraft.client.gui;

import net.minecraft.resources.ResourceLocation;

/** 同包访问 GuiGraphics 的包内 blit，把整张纹理缩放到屏幕。 */
public final class SteelHangar {
    private SteelHangar() {}
    public static void draw(GuiGraphics gg, ResourceLocation tex, int w, int h) {
        gg.m_280312_(tex, 0, w, 0, h, 0, 1920, 1080, 0f, 0f, 1920, 1080);
    }

    public static void icon(GuiGraphics gg, ResourceLocation tex, int x, int y, int w, int h) {
        gg.m_280312_(tex, x, x + w, y, y + h, 0, 64, 64, 0f, 0f, 64, 64);
    }

    /** 长名字自适应：放不下就按比例缩小字号（不再截断成 ..），最小缩到 45%。 */
    public static void fitText(net.minecraft.client.gui.GuiGraphics gg, net.minecraft.client.gui.Font font, String text, int x, int y, int maxW, int color) {
        if (text == null) return;
        int tw = font.m_92895_(text);
        // 注意：m_280137_ 是 drawCenteredString（会减去一半宽度），drawString 要用 m_280430_ + Component；
        // 之前把居中版当左对齐用，导致名字整体左移半个宽度、冲出卡片。
        if (tw <= maxW || maxW <= 8 || tw <= 0) { gg.m_280430_(font, net.minecraft.network.chat.Component.m_237113_(text), x, y, color); return; }
        float scale = Math.max(0.45f, Math.min(1f, maxW / (float) tw));
        var ps = gg.m_280168_();
        ps.m_85836_();
        ps.m_85837_(x, y, 0);           // translate
        ps.m_85841_(scale, scale, 1f);   // scale
        gg.m_280430_(font, net.minecraft.network.chat.Component.m_237113_(text), 0, 0, color);
        ps.m_85849_();
    }
}
