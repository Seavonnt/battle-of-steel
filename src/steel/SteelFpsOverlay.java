package steel.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** 屏幕右上角 FPS 药丸：每 1 秒统计一次，颜色随帧率变化，带状态点与轻微发光。 */
public final class SteelFpsOverlay {
    private SteelFpsOverlay() {}
    private static long windowStartNs = 0L;
    private static int frames = 0;
    private static int fps = 0;

    public static void render(GuiGraphics gg) {
        try {
            if (!SteelHudOptions.fpsVisible()) { windowStartNs = 0L; frames = 0; fps = 0; return; }
            Minecraft mc = Minecraft.m_91087_();
            if (mc == null) return;
            long now = System.nanoTime();
            if (windowStartNs == 0L) { windowStartNs = now; frames = 0; fps = 0; }
            frames++;
            long elapsed = now - windowStartNs;
            if (elapsed >= 1_000_000_000L) {
                fps = (int) Math.round(frames * 1_000_000_000.0 / elapsed);
                if (fps < 1) fps = 1;
                frames = 0;
                windowStartNs = now;
            }
            if (fps <= 0) return;
            int w = gg.m_280182_();
            String text = fps + " FPS";
            Font font = mc.f_91062_;
            int tw = font.m_92895_(text);
            int color = fps >= 100 ? 0xFF9AF2C0 : (fps >= 55 ? 0xFF7FE0A8 : (fps >= 30 ? 0xFFF0D48A : 0xFFFF6A5A));
            int pw = tw + 30, ph = 18, x = w - pw - 8, y = 6;
            UiKit.glow(gg, x, y, pw, ph, color, 0.35f);
            UiKit.roundFill(gg, x, y, pw, ph, 0xD90B1118, 6);
            UiKit.roundFill(gg, x, y, pw, 1, UiKit.alpha(color, 0.65f), 0);
            int dotA = (int) (130 + 100 * Math.sin(UiKit.now() / 400.0));
            UiKit.roundFill(gg, x + 8, y + 7, 4, 4, UiKit.alpha(color, Math.max(0.45f, dotA / 255f)), 2);
            gg.m_280430_(font, Component.m_237113_(text), x + 17, y + 5, color);
        } catch (Throwable ignored) {}
    }
}
