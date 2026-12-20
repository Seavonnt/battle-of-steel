package steel.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** 顶部记分条：蓝/红击毁进度、倒计时、提示，带平滑数值与入场/呼吸动画。 */
public final class BattleHud {
    private static long startedAt = 0L;
    private static long lastFrame = 0L;
    private static float dispBlue = 0f, dispRed = 0f;
    private static String lastNotice = null;
    private static long noticeAt = 0L;

    public static void render(GuiGraphics gg) {
        try {
            Minecraft mc = Minecraft.m_91087_();
            if (mc == null || mc.f_91074_ == null) return;
            var font = mc.f_91062_;
            long now = UiKit.now();
            if (startedAt == 0L) { startedAt = now; lastFrame = now; }
            float dt = Math.min(0.1f, Math.max(0.001f, (now - lastFrame) / 1000f));
            lastFrame = now;
            int blueK = BattleStarter.hudBlueKills(), redK = BattleStarter.hudRedKills();
            dispBlue += (blueK - dispBlue) * Math.min(1f, dt * 7f);
            dispRed += (redK - dispRed) * Math.min(1f, dt * 7f);
            float in = UiKit.easeOut(startedAt, 320L);
            int slide = (int) ((1f - in) * -14f);

            int w = 360, h = 26;
            int x = (gg.m_280182_() - w) / 2, y = 5 + slide;
            // 面板
            UiKit.roundFill(gg, x, y + h, w - 20, 3, 0x44000000, 2);
            UiKit.roundFill(gg, x, y, w, h, 0xE60B1016, 6);
            UiKit.gradient(gg, x + 1, y + 1, w - 2, h - 2, 0xF20F1822, 0xF2070B10);
            UiKit.roundFill(gg, x, y, w, 2, UiKit.GOLD, 1);
            gg.m_280509_(x + 12, y + h - 1, x + w - 12, y + h, 0x88C9A227);

            int t = BattleStarter.hudTimeLeftSec();
            String time = String.format("%d:%02d", t / 60, t % 60);
            String blue = "蓝 " + blueK;
            String red = "红 " + redK;

            // 中间倒计时药丸
            int tw = font.m_92895_(time);
            int cx = x + w / 2;
            int urgent = t <= 30 ? (int) (140 + 100 * Math.sin(now / 180.0)) : 0;
            UiKit.roundFill(gg, cx - tw / 2 - 10, y + 4, tw + 20, 16, urgent > 0 ? (UiKit.alpha(UiKit.RED, 0.28f + urgent / 255f * 0.25f)) : 0xCC16222E, 4);
            gg.m_280509_(cx - tw / 2 - 10, y + 4, cx - tw / 2 - 9, y + 20, UiKit.GOLD);
            gg.m_280509_(cx + tw / 2 + 9, y + 4, cx + tw / 2 + 10, y + 20, UiKit.GOLD);
            gg.m_280430_(font, Component.m_237113_(time), cx - tw / 2, y + 8, urgent > 0 ? 0xFFFFD9D4 : 0xFFFFFFFF);

            // 蓝/红文字与击毁进度条
            gg.m_280430_(font, Component.m_237113_(blue), x + 14, y + 8, 0xFF7FD8FF);
            int rw = font.m_92895_(red);
            gg.m_280430_(font, Component.m_237113_(red), x + w - 14 - rw, y + 8, 0xFFFF8A80);
            int half = w / 2 - 46;
            float total = Math.max(1f, dispBlue + dispRed);
            int bw = (int) (half * (dispBlue / total)), rrw = (int) (half * (dispRed / total));
            int barY = y + h - 6;
            // 底槽
            UiKit.roundFill(gg, x + 43, barY, half, 3, 0x331E2C38, 2);
            UiKit.roundFill(gg, x + w - 43 - half, barY, half, 3, 0x331E2C38, 2);
            if (bw > 0) {
                UiKit.gradient(gg, x + 43, barY, bw, 3, 0xFF8BE2FF, 0xFF2F8FC4);
            }
            if (rrw > 0) {
                UiKit.gradient(gg, x + w - 43 - rrw, barY, rrw, 3, 0xFFFF9A8E, 0xFFC43A2C);
            }

            // 提示（切换时上滑淡入）
            String notice = BattleStarter.hudNoticeText();
            if (notice != null) {
                if (!notice.equals(lastNotice)) { lastNotice = notice; noticeAt = now; }
                float na = UiKit.easeOut(noticeAt, 200L);
                int nw = font.m_92895_(notice);
                int nx = (gg.m_280182_() - nw) / 2;
                int ny = y + h + 7 + (int) ((1f - na) * 6f);
                UiKit.roundFill(gg, nx - 10, ny - 4, nw + 20, 16, UiKit.alpha(0x000000, 0.55f * na), 4);
                gg.m_280430_(font, Component.m_237113_(notice), nx, ny, UiKit.alpha(BattleStarter.hudNoticeColor() & 0x00FFFFFF, na));
            } else {
                lastNotice = null;
            }
            // 玩家载具受伤：半透明红色边缘光 + 轻微全屏红闪（0.9 秒衰减）
            long hAt = BattleStarter.hudDamageAt();
            float hPower = BattleStarter.hudDamagePower();
            long hd = now - hAt;
            if (hAt > 0L && hd >= 0L && hd < 900L && hPower > 0.02f) {
                float k = 1f - hd / 900f;
                k *= k;
                float st = Math.min(1f, hPower) * k;
                int sw = gg.m_280182_(), sh = gg.m_280206_();
                int redCol = 0xFFB01810;
                // 左右边缘渐变
                int maxW = (int) (sw * 0.28f), N = 30;
                for (int i = 0; i < N; i++) {
                    float tt = i / (float) (N - 1);
                    float a = st * 0.62f * (1f - tt) * (1f - tt);
                    int ww = (int) (maxW * tt) + 1;
                    gg.m_280509_(0, 0, ww, sh, UiKit.alpha(redCol, a));
                    gg.m_280509_(sw - ww, 0, sw, sh, UiKit.alpha(redCol, a));
                }
                // 上下边缘渐变
                int maxH = (int) (sh * 0.22f), M = 24;
                for (int i = 0; i < M; i++) {
                    float tt = i / (float) (M - 1);
                    float a = st * 0.50f * (1f - tt) * (1f - tt);
                    int hh = (int) (maxH * tt) + 1;
                    gg.m_280509_(0, 0, sw, hh, UiKit.alpha(redCol, a));
                    gg.m_280509_(0, sh - hh, sw, sh, UiKit.alpha(redCol, a));
                }
                // 全屏轻微红纱
                gg.m_280509_(0, 0, sw, sh, UiKit.alpha(redCol, st * 0.16f));
            }
            // 开局横幅：战斗开始（前 2.6 秒滑入/淡出）
            long bt = now - startedAt;
            if (bt >= 0 && bt < 2600L) {
                float ba = bt < 1800L ? UiKit.easeOut(startedAt + 80L, 280L) : (1f - UiKit.clamp01((bt - 1800L) / 800f));
                int bof = (int) ((1f - ba) * -18f);
                String bt1 = "战 斗 开 始";
                int tw1 = font.m_92895_(bt1);
                int bx1 = (gg.m_280182_() - tw1) / 2, by1 = 46 + bof;
                UiKit.glow(gg, bx1 - 18, by1 - 8, tw1 + 36, 26, UiKit.GOLD, 0.8f * ba);
                UiKit.roundFill(gg, bx1 - 24, by1 - 8, tw1 + 48, 26, UiKit.alpha(0x0B1016, 0.82f * ba), 6);
                gg.m_280509_(bx1 - 24, by1 - 8, bx1 + tw1 + 24, by1 - 7, UiKit.alpha(UiKit.GOLD, ba));
                gg.m_280430_(font, Component.m_237113_(bt1), bx1, by1, UiKit.alpha(0xFFFFE9B8, ba));
            }
        } catch (Throwable ignored) {}
    }
    private BattleHud() {}
}
