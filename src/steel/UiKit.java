package steel.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.HashMap;
import java.util.Map;

/** 战雷风 UI 工具箱：配色、面板、缓动、动画与矢量图标（16×16 位图按行合并绘制）。 */
public final class UiKit {
    /** 可靠退出：先请求正常关闭；若 1.2 秒内 JVM 没有退出（被非守护线程/光影/模组卡住），直接强制结束进程。 */
    public static void quitGame() {
        try { System.out.println("[steel] quit requested"); } catch (Throwable ignored) {}
        try { Minecraft mc = Minecraft.m_91087_(); if (mc != null) mc.m_91395_(); } catch (Throwable t) { try { System.out.println("[steel] quit request failed: " + t); } catch (Throwable ignored) {} }
        try {
            Thread t = new Thread(() -> {
                try { Thread.sleep(1200L); } catch (InterruptedException ignored) {}
                try { System.out.println("[steel] graceful quit timed out, force halting"); System.out.flush(); } catch (Throwable ignored) {}
                Runtime.getRuntime().halt(0);
            }, "steel-quit");
            t.setDaemon(true);
            t.start();
        } catch (Throwable ignored) {}
    }

    private UiKit() {}

    public static final int GOLD = 0xFFC9A227;
    public static final int GOLD_HI = 0xFFFFD37A;
    public static final int GOLD_DIM = 0x886E5A22;
    public static final int BG = 0xFF080B0F;
    public static final int PANEL = 0xFF0C131B;
    public static final int PANEL2 = 0xFF111B26;
    public static final int PANEL3 = 0xFF1A2633;
    public static final int LINE = 0xFF2E3B49;
    public static final int LINE_SOFT = 0x66AAB7C4;
    public static final int TEXT = 0xFFE6E9EC;
    public static final int MUTED = 0xFF9AA4AD;
    public static final int DIM = 0xFF6B7682;
    public static final int RED = 0xFFE24A3B;
    public static final int RED_HI = 0xFFFF6A5A;
    public static final int CYAN = 0xFF55D7FF;
    public static final int GREEN = 0xFF7FE0A8;
    public static final int AMBER = 0xFFF0B45A;

    public static long now() { return System.currentTimeMillis(); }

    public static float clamp01(float v) { return v < 0f ? 0f : (v > 1f ? 1f : v); }

    /** 0→1，约 260ms，先快后慢。 */
    public static float easeOut(long startMs, long durMs) {
        float t = clamp01((now() - startMs) / (float) Math.max(1L, durMs));
        return 1f - (1f - t) * (1f - t) * (1f - t);
    }

    public static float easeInOut(long startMs, long durMs) {
        float t = clamp01((now() - startMs) / (float) Math.max(1L, durMs));
        return t < 0.5f ? 2f * t * t : 1f - (float) Math.pow(-2f * t + 2f, 2) / 2f;
    }

    public static float easeOutBack(long startMs, long durMs) {
        float t = clamp01((now() - startMs) / (float) Math.max(1L, durMs));
        float c1 = 1.70158f, c3 = c1 + 1f;
        return 1f + c3 * (float) Math.pow(t - 1f, 3) + c1 * (float) Math.pow(t - 1f, 2);
    }

    public static int alpha(int rgb, float a) {
        int al = Math.max(0, Math.min(255, Math.round(255f * clamp01(a))));
        return (al << 24) | (rgb & 0x00FFFFFF);
    }

    // ---------------- 精细绘制基础：圆角 / 渐变 / 发光 / 背景动画 ----------------
    public static void roundFill(GuiGraphics gg, int x, int y, int w, int h, int color, int r) {
        if (w <= 0 || h <= 0) return;
        if (r <= 0) { gg.m_280509_(x, y, x + w, y + h, color); return; }
        r = Math.min(r, Math.min(w, h) / 2);
        for (int i = 0; i < r; i++) {
            int in = r - i;
            gg.m_280509_(x + in, y + i, x + w - in, y + i + 1, color);
            gg.m_280509_(x + in, y + h - 1 - i, x + w - in, y + h - i, color);
        }
        if (h > r * 2) gg.m_280509_(x, y + r, x + w, y + h - r, color);
    }

    /** 竖直渐变填充（逐行插值，无额外分配）。 */
    public static void gradient(GuiGraphics gg, int x, int y, int w, int h, int top, int bottom) {
        if (w <= 0 || h <= 0) return;
        int a0 = (top >>> 24) & 0xFF, r0 = (top >> 16) & 0xFF, g0 = (top >> 8) & 0xFF, b0 = top & 0xFF;
        int a1 = (bottom >>> 24) & 0xFF, r1 = (bottom >> 16) & 0xFF, g1 = (bottom >> 8) & 0xFF, b1 = bottom & 0xFF;
        for (int i = 0; i < h; i++) {
            float t = h <= 1 ? 0f : i / (float) (h - 1);
            int c = ((int) (a0 + (a1 - a0) * t) << 24) | ((int) (r0 + (r1 - r0) * t) << 16)
                    | ((int) (g0 + (g1 - g0) * t) << 8) | (int) (b0 + (b1 - b0) * t);
            gg.m_280509_(x, y + i, x + w, y + i + 1, c);
        }
    }

    /** 柔和外发光（多层半透明圆角矩形，向外扩散）。 */
    public static void glow(GuiGraphics gg, int x, int y, int w, int h, int color, float strength) {
        int base = color & 0x00FFFFFF;
        for (int i = 4; i >= 1; i--) {
            float a = strength * 0.11f * (1f - (i - 1) / 4f);
            roundFill(gg, x - i * 2, y - i * 2, w + i * 4, h + i * 4, alpha(base, a), 4 + i * 2);
        }
    }

    /** 科技感面板：柔和阴影 + 渐变底 + 圆角 + 金边/角标 + 顶部高光。 */
    public static void panel(GuiGraphics gg, int x, int y, int w, int h, boolean goldTop) {
        glow(gg, x, y, w, h, goldTop ? GOLD : 0x3A4A5A, 0.55f);
        roundFill(gg, x + 4, y + 6, w, h, 0x55000000, 4);
        gradient(gg, x, y, w, h, goldTop ? 0xF20D1620 : 0xF20B1219, 0xF2070C11);
        roundFill(gg, x, y, w, 3, goldTop ? GOLD : LINE, 2);
        roundFill(gg, x, y + h - 2, w, 2, goldTop ? 0x99C9A227 : 0xCC2E3B49, 1);
        gg.m_280509_(x, y + 3, x + 1, y + h - 3, goldTop ? 0x99C9A227 : 0xCC2E3B49);
        gg.m_280509_(x + w - 1, y + 3, x + w, y + h - 3, goldTop ? 0x99C9A227 : 0xCC2E3B49);
        gg.m_280509_(x + 4, y + 1, x + w - 4, y + 2, 0x33FFFFFF);
        if (goldTop) {
            // 四角金色角标
            for (int c = 0; c < 2; c++) {
                int ccx = x + 3 + c * (w - 9), ccy = y + 3;
                gg.m_280509_(ccx, ccy, ccx + 6, ccy + 1, GOLD_HI);
                gg.m_280509_(ccx, ccy, ccx + 1, ccy + 5, GOLD_HI);
            }
        }
    }

    public static void panelSoft(GuiGraphics gg, int x, int y, int w, int h) {
        roundFill(gg, x, y, w, h, 0xCC0B1219, 3);
        gradient(gg, x + 1, y + 1, w - 2, Math.max(1, h - 2), 0x33FFFFFF, 0x00000000);
        roundFill(gg, x, y, w, 1, LINE_SOFT, 0);
        gg.m_280509_(x, y + h - 1, x + w, y + h, 0x66AAB7C4);
        gg.m_280509_(x, y + 1, x + 1, y + h - 1, 0x33AAB7C4);
        gg.m_280509_(x + w - 1, y + 1, x + w, y + h - 1, 0x33AAB7C4);
    }

    /** 全屏淡入遮罩：在 render 末尾调用，openedAt 起约 240ms 淡出黑幕。 */
    public static void enterFade(GuiGraphics gg, long openedAt, int w, int h) {
        float a = 1f - easeOut(openedAt, 240L);
        if (a > 0.004f) gg.m_280509_(0, 0, w, h, alpha(0x000000, a));
    }

    /** 细微扫描线（压在背景上、内容下，增强科技质感）。 */
    public static void scanlines(GuiGraphics gg, int w, int h, int alpha) {
        int c = alpha(0xFFFFFF, alpha / 255f * 0.045f);
        for (int y = 1; y < h; y += 3) gg.m_280509_(0, y, w, y + 1, c);
    }

    /** 暗角：屏幕四边渐暗，聚焦中间内容。 */
    public static void vignette(GuiGraphics gg, int w, int h) {
        int steps = 26;
        for (int i = 0; i < steps; i++) {
            float a = 0.26f * (1f - i / (float) steps) * (1f - i / (float) steps);
            int c = alpha(0x000000, a);
            gg.m_280509_(0, i * 2, w, i * 2 + 2, c);
            gg.m_280509_(0, h - 2 - i * 2, w, h - i * 2, c);
            gg.m_280509_(i * 3, 0, i * 3 + 3, h, c);
            gg.m_280509_(w - 3 - i * 3, 0, w - i * 3, h, c);
        }
    }

    /** 机库/地图上的雷达扫描：旋转扫描线 + 拖尾 + 呼吸外圈。 */
    public static void radarSweep(GuiGraphics gg, int cx, int cy, int rx, int ry, int color) {
        long t = now();
        double ang = (t % 6000L) / 6000.0 * Math.PI * 2.0;
        int base = color & 0x00FFFFFF;
        for (int i = 0; i < 26; i++) {
            double a = ang - i * 0.022;
            int px = (int) (cx + Math.cos(a) * rx), py = (int) (cy + Math.sin(a) * ry);
            int al = (int) ((color >>> 24) * (1f - i / 26f) * 0.9f);
            if (al > 3) roundFill(gg, px, py, 3, 3, (al << 24) | base, 1);
        }
        int pulse = (int) (125 + 70 * Math.sin(t / 700.0));
        roundFill(gg, cx - rx, cy - ry, 2, 2, 0, 0);
        for (int a = 0; a < 150; a++) {
            double an = a * Math.PI * 2.0 / 150.0;
            int px = (int) (cx + Math.cos(an) * rx), py = (int) (cy + Math.sin(an) * ry);
            gg.m_280509_(px, py, px + 2, py + 1, (Math.max(0, Math.min(255, pulse)) << 24) | base);
        }
    }

    /** 以 (cx,cy) 为中心缩放绘制（用于面板/卡片弹入/悬停微放大）：记得配对 pop()。 */
    public static void pushScale(GuiGraphics gg, float cx, float cy, float s) {
        gg.m_280168_().m_85836_();
        gg.m_280168_().m_85837_(cx, cy, 0);
        gg.m_280168_().m_85841_(s, s, 1f);
        gg.m_280168_().m_85837_(-cx, -cy, 0);
    }

    public static void pop(GuiGraphics gg) { gg.m_280168_().m_85849_(); }

    /** 斜向流光扫过矩形（按钮/面板高亮）。t 为 0..1。 */
    public static void sweep(GuiGraphics gg, int x, int y, int w, int h, float t, int color) {
        if (w <= 0 || h <= 0) return;
        int band = Math.max(18, w / 6);
        int sx = x + (int) ((w + band) * clamp01(t)) - band;
        for (int i = 0; i < band; i++) {
            int dx = sx + i;
            if (dx < x || dx >= x + w) continue;
            float a = (1f - Math.abs(i - band / 2f) / (band / 2f));
            int al = (int) (((color >>> 24) & 0xFF) * a * 0.55f);
            gg.m_280509_(dx, y, dx + 1, y + h, (al << 24) | (color & 0x00FFFFFF));
        }
    }

    /** 扩散脉冲环（雷达/选中/警示）。 */
    public static void pulseRing(GuiGraphics gg, int cx, int cy, int rx, int ry, int color) {
        long t = now();
        int base = color & 0x00FFFFFF;
        for (int k = 0; k < 2; k++) {
            double ph = ((t % 2400L) / 2400.0 + k * 0.5) % 1.0;
            float a = (float) ((1.0 - ph) * ((color >>> 24) / 255f));
            if (a < 0.02f) continue;
            int rrx = (int) (rx * (0.55 + 0.55 * ph)), rry = (int) (ry * (0.55 + 0.55 * ph));
            int n = 90;
            for (int i = 0; i < n; i++) {
                double an = i * Math.PI * 2.0 / n;
                int px = (int) (cx + Math.cos(an) * rrx), py = (int) (cy + Math.sin(an) * rry);
                gg.m_280509_(px, py, px + 2, py + 2, alpha(base, a));
            }
        }
    }

    /** 菜单页动态背景：缓慢流动的网格 + 扫描线 + 暗角 + 金尘。 */
    public static void backdrop(GuiGraphics gg, int w, int h) {
        long t = now();
        int gx = (int) ((t / 90L) % 64L);
        for (int x = -64 + gx; x < w; x += 64) gg.m_280509_(x, 0, x + 1, h, 0x0B5AA8D8);
        for (int y = 0; y < h; y += 64) gg.m_280509_(0, y + 10, w, y + 11, 0x0B5AA8D8);
        for (int i = 0; i < 4; i++) {
            int y = (int) ((h * (i + 1) / 5.0 + Math.sin(t / 2800.0 + i) * 10) % h);
            gg.m_280509_(0, y, w, y + 1, 0x1055D7FF);
        }
        embers(gg, w, h, 22);
        scanlines(gg, w, h, 255);
        vignette(gg, w, h);
    }

    /** 缓慢漂浮的金色尘埃（确定性伪随机，无分配）。 */
    public static void embers(GuiGraphics gg, int w, int h, int count) {
        long t = now();
        for (int i = 0; i < count; i++) {
            double seed = i * 37.77;
            double sp = 0.00012 + (i % 5) * 0.00004;
            int x = (int) ((seed * 131.0 + Math.sin(seed * 3.1 + t * sp * 6.0) * 30.0) % Math.max(1, w));
            int y = (int) (((seed * 71.0 + t * sp * (i % 3 + 1)) % Math.max(1, h)));
            int size = 1 + (i % 3 == 0 ? 1 : 0);
            float tw = 0.35f + 0.35f * (float) Math.sin(t / 900.0 + i);
            int a = (int) (Math.max(0f, Math.min(1f, tw)) * 150);
            roundFill(gg, x, y, size, size, alpha(GOLD_HI, a / 255f), 1);
        }
    }

    public static void shine(GuiGraphics gg, int x, int y, int w, int h, float t) {
        int sw = Math.max(24, w / 5);
        int sx = x + (int) ((w + sw) * clamp01(t)) - sw;
        int x1 = Math.max(x, sx), x2 = Math.min(x + w, sx + sw);
        if (x2 > x1) {
            gg.m_280509_(x1, y, x2, y + 1, alpha(GOLD_HI, 0.9f * (1f - Math.abs(t - 0.5f) * 2f)));
        }
    }

    private static final Map<String, float[]> HOVER_ANIM = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String, Long> PRESS_AT = new java.util.concurrent.ConcurrentHashMap<>();

    /** 滚动缓动：pos 以指数方式趋近 target（约 22/s），用于网页式丝滑滚动。 */
    public static float approach(float pos, float target, long lastMs, long nowMs) {
        if (lastMs <= 0L) return target;
        float dt = Math.min(0.05f, Math.max(0.001f, (nowMs - lastMs) / 1000f));
        float v = pos + (target - pos) * (1f - (float) Math.exp(-dt * 22f));
        if (Math.abs(target - v) < 0.006f) v = target;
        return v;
    }

    /** 平滑悬停值（0..1，指数趋近），避免按钮高亮瞬间跳变。 */
    public static float hoverAnim(String id, boolean hover) {
        long t = now();
        float target = hover ? 1f : 0f;
        float[] a = HOVER_ANIM.get(id);
        if (a == null) {
            // 首次出现：直接落到目标值，避免鼠标一移上去先“慢半拍”
            a = new float[]{target, (float) t};
            HOVER_ANIM.put(id, a);
            return target;
        }
        float dt = Math.min(0.05f, Math.max(0.001f, (t - a[1]) / 1000f));
        a[1] = t;
        // 进入悬停用很快的响应（约 20ms 到位），移出时稍柔和，避免闪烁
        float rate = target > a[0] ? 55f : 26f;
        a[0] += (target - a[0]) * (1f - (float) Math.exp(-dt * rate));
        if (Math.abs(target - a[0]) < 0.015f) a[0] = target;
        return clamp01(a[0]);
    }

    /** 记录按钮点击（用于按下回弹与涟漪）。 */
    public static void press(String id) { PRESS_AT.put(id, now()); }

    public static float pressAge(String id) {
        Long t = PRESS_AT.get(id);
        return t == null ? 9f : Math.max(0f, (now() - t) / 1000f);
    }

    /** 通用按钮：圆角 + 双层渐变 + 顶部高光 + 悬停发光/流光。 */
    public static void button(GuiGraphics gg, int x, int y, int w, int h, String label, boolean hover, boolean primary) {
        float ha = hoverAnim("btn:" + label + ":" + x + ":" + y + ":" + w, hover);
        boolean down = pressAge("btn:" + label) < 0.10f;
        int yy = y + (down ? 1 : 0);
        if (ha > 0.03f) {
            glow(gg, x, yy, w, h, primary ? RED_HI : GOLD, 0.35f + 0.55f * ha);
            roundFill(gg, x + 2, y + h + 1, w - 4, 3, alpha(0x000000, 0.35f * ha), 2);
        } else {
            roundFill(gg, x + 2, y + h, w - 4, 2, 0x44000000, 1);
        }
        int edge = primary ? (ha > 0.3f ? 0xFFFFE092 : 0xFFE0B24A) : (ha > 0.3f ? GOLD_HI : LINE);
        int top, bot;
        if (primary) { top = down ? 0xFFB42C22 : (ha > 0.2f ? 0xFFFF644E : 0xFFD94836); bot = down ? 0xFF7C1913 : 0xFF9A221A; }
        else { top = ha > 0.2f ? 0xFF31485E : 0xFF1B2A39; bot = ha > 0.2f ? 0xFF1C2E40 : 0xFF0E1823; }
        roundFill(gg, x, yy, w, h, bot, 4);
        gradient(gg, x + 1, yy + 1, w - 2, h - 2, top, bot);
        gradient(gg, x + 3, yy + 2, w - 6, Math.max(2, h / 2 - 2), primary ? 0x55FFFFFF : 0x33FFFFFF, 0x00FFFFFF);
        roundFill(gg, x, yy, w, 1, edge, 0);
        roundFill(gg, x, yy + h - 1, w, 1, alpha(edge, 0.7f), 0);
        gg.m_280509_(x, yy + 2, x + 1, yy + h - 2, alpha(edge, 0.4f));
        gg.m_280509_(x + w - 1, yy + 2, x + w, yy + h - 2, alpha(edge, 0.4f));
        // 悬停流光
        if (ha > 0.02f) {
            float sw = ((now() % 1800L) / 1800f);
            sweep(gg, x + 2, yy + 2, w - 4, h - 4, sw, alpha(0xFFFFFF, 0.55f * ha));
        }
        Font f = Minecraft.m_91087_().f_91062_;
        int tw = f.m_92895_(label);
        int tx = x + (w - tw) / 2, ty = yy + (h - 8) / 2;
        gg.m_280430_(f, net.minecraft.network.chat.Component.m_237113_(label), tx + 1, ty + 1, 0xCC000000);
        gg.m_280430_(f, net.minecraft.network.chat.Component.m_237113_(label), tx, ty, primary ? 0xFFFFF7E6 : TEXT);
    }

    /** 大号主力按钮（加入战役等）：双层金属框 + 渐变红/钢底 + 斜纹警示带 + 移动箭头 + 呼吸光 + 悬停流光 + 按下涟漪。 */
    public static void actionButton(GuiGraphics gg, int x, int y, int w, int h, String label, boolean hover, boolean primary, String id, int accent) {
        float ha = hoverAnim(id, hover);
        float pa = pressAge(id);
        boolean down = pa < 0.12f;
        long t = now();
        float pulse = 0.5f + 0.5f * (float) Math.sin(t / 620.0);
        int lift = (int) Math.round(ha * 2f) + (down ? 1 : 0);
        int yy = y - lift;
        int base = primary ? accent : 0xFFC9A227;
        // 外发光 + 底部投影
        glow(gg, x - 2, yy - 2, w + 4, h + 4, base, (primary ? 0.55f : 0.35f) + 0.35f * ha + (primary ? 0.18f * pulse : 0f));
        roundFill(gg, x + 4, y + h + 3 - lift, w - 8, 6, 0x77000000, 4);
        // 金属外框
        roundFill(gg, x - 3, yy - 3, w + 6, h + 6, 0xFF080B0F, 8);
        int fTop = primary ? 0xFFFFE6A0 : 0xFFE4C272, fBot = primary ? 0xFF8A6A22 : 0xFF7A6228;
        roundFill(gg, x - 3, yy - 3, w + 6, h + 6, fBot, 8);
        roundFill(gg, x - 3, yy - 3, w + 6, 3, fTop, 4);
        roundFill(gg, x - 3, yy + h + 1, w + 6, 2, alpha(fBot, 0.9f), 2);
        // 主体
        int top, bot;
        if (primary) { top = down ? 0xFFB22A20 : (ha > 0.2f ? 0xFFFF6E50 : 0xFFDD4632); bot = down ? 0xFF74150F : 0xFF8E1D16; }
        else { top = ha > 0.2f ? 0xFF3A5268 : 0xFF203346; bot = ha > 0.2f ? 0xFF1C2D3E : 0xFF0D1722; }
        roundFill(gg, x, yy, w, h, bot, 6);
        gradient(gg, x + 1, yy + 1, w - 2, h - 2, top, bot);
        gradient(gg, x + 3, yy + 2, w - 6, Math.max(4, h / 2 - 2), primary ? 0x66FFFFFF : 0x44FFFFFF, 0x00FFFFFF);
        // 内高光/内边框
        roundFill(gg, x + 1, yy + 1, w - 2, 1, primary ? 0xCCFFE9B8 : 0x99C9A227, 0);
        gg.m_280509_(x + 1, yy + 2, x + 2, yy + h - 2, alpha(primary ? 0xFFFFD37A : 0xFFC9A227, 0.55f));
        gg.m_280509_(x + w - 2, yy + 2, x + w - 1, yy + h - 2, alpha(primary ? 0xFFFFD37A : 0xFFC9A227, 0.55f));
        // 两端斜纹警示带
        for (int side = 0; side < 2; side++) {
            int sx0 = side == 0 ? x + 5 : x + w - 22;
            for (int k = 0; k < 5; k++) {
                for (int d = 0; d < 8; d++) {
                    int px = sx0 + k * 4 + d / 2, py = yy + 5 + d;
                    if (px >= x + 4 && px < x + w - 4 && py < yy + h - 5)
                        gg.m_280509_(px, py, px + 2, py + 1, alpha(0xFFE9B85A, primary ? 0.42f : 0.28f));
                }
            }
        }
        // 右侧移动箭头（›››）
        Font f = Minecraft.m_91087_().f_91062_;
        String chev = "›";
        int cw = f.m_92895_(chev);
        int shift = (int) ((t % 900L) / 900f * 6f);
        for (int k = 0; k < 3; k++) {
            int ca = (int) (255 * (0.25f + 0.55f * (1f - Math.abs(k - ((t % 1200L) / 400f)))));
            int cx = x + w - 26 - (2 - k) * (cw - 2) + shift;
            gg.m_280430_(f, net.minecraft.network.chat.Component.m_237113_(chev), cx, yy + (h - 8) / 2, alpha(0xFFFFF0C8, Math.max(0.15f, ca / 255f)));
        }
        // 流光
        float sw = ((t % 2600L) / 2600f);
        if (ha > 0.02f || primary) sweep(gg, x + 3, yy + 2, w - 6, h - 4, sw, alpha(0xFFFFFF, (primary ? 0.35f : 0.2f) + 0.35f * ha));
        // 按下涟漪
        if (pa < 0.42f) {
            float ra = 1f - pa / 0.42f;
            int rw = (int) (w * (0.30f + pa * 1.4f)), rh = (int) (h * (0.35f + pa * 1.4f));
            int rcx = x + w / 2, rcy = yy + h / 2;
            for (int i = 0; i < 40; i++) {
                double an = i * Math.PI * 2 / 40;
                int px = (int) (rcx + Math.cos(an) * rw), py = (int) (rcy + Math.sin(an) * rh);
                gg.m_280509_(px, py, px + 2, py + 2, alpha(0xFFFFE6B0, ra * 0.65f));
            }
        }
        // 文字（描边阴影 + 细间距）
        StringBuilder spaced = new StringBuilder();
        for (int i = 0; i < label.length(); i++) { spaced.append(label.charAt(i)); if (i < label.length() - 1) spaced.append(' '); }
        String txt = spaced.toString();
        int tw = f.m_92895_(txt);
        int tx = x + (w - tw) / 2 - 5, ty = yy + (h - 8) / 2;
        gg.m_280430_(f, net.minecraft.network.chat.Component.m_237113_(txt), tx + 1, ty + 1, 0xCC000000);
        gg.m_280430_(f, net.minecraft.network.chat.Component.m_237113_(txt), tx, ty, primary ? 0xFFFFFAF0 : 0xFFF2E9D0);
    }

    // ---------------- 图标（16×16 点阵；按行合并填充） ----------------
    private static final Map<String, String[]> ICONS = new HashMap<>();
    private static void icon(String name, String... rows) { ICONS.put(name, rows); }

    static {
        icon("gear",
            "....####....",
            "..##....##..",
            ".#..#..#..#.",
            ".#...#.#...#",
            "#....#.#....#",
            "#..#.....#..#",
            "#.....#.....#",
            ".#...#.#...#.",
            ".#..#...#..#.",
            "..##.....##..",
            "....####....");
        icon("keyboard",
            "############",
            "#..........#",
            "#.#.#.#.#..#",
            "#..........#",
            "#.#.#.#.#..#",
            "#....##....#",
            "############");
        icon("globe",
            "...######...",
            ".##..##..##.",
            "#.#..##..#.#",
            "#..######..#",
            "#.#..##..#.#",
            ".##..##..##.",
            "...######...");
        icon("exit",
            "#######.....",
            "#.....#.....",
            "#.....#.....",
            "#.....##....",
            "#....#..#...",
            "#....##..#..",
            "#....##..#..",
            "#....#..#...",
            "#.....##....",
            "#.....#.....",
            "#######.....");
        icon("monitor",
            "############",
            "#..........#",
            "#..........#",
            "#..........#",
            "#..........#",
            "#..........#",
            "############",
            "....#..#....",
            "...######...");
        icon("volume",
            "....#.......",
            "...##...#...",
            "..###.#..#..",
            "#####.#.#.#.",
            "#####.#.#.#.",
            "..###.#..#..",
            "...##...#...",
            "....#.......");
        icon("mouse",
            "...######...",
            "..#......#..",
            "..#..#...#..",
            "..#..#...#..",
            "..#......#..",
            "..#......#..",
            "...######...",
            "....#..#....");
        icon("flag",
            "..#.........",
            "..#####.....",
            "..#...#.....",
            "..#...#.....",
            "..#####.....",
            "..#.........",
            "..#.........",
            "..#.........",
            "..#.........");
        icon("chevron-down",
            "#..........#",
            ".#........#.",
            "..#......#..",
            "...#....#...",
            "....#..#....",
            ".....##.....",
            "......#.....");
        icon("chevron-right",
            "#.......",
            ".#......",
            "..#.....",
            "...#....",
            "....#...",
            "...#....",
            "..#.....",
            ".#......",
            "#.......");
        icon("chevron-left",
            ".......#",
            "......#.",
            ".....#..",
            "....#...",
            "...#....",
            "....#...",
            ".....#..",
            "......#.",
            ".......#");
        icon("check",
            "..........##",
            ".........##.",
            "........##..",
            ".......##...",
            "##....##....",
            ".##..##.....",
            "..####......",
            "...##.......");
        icon("lock",
            "...####.....",
            "..#....#....",
            "..#....#....",
            "..#....#....",
            ".########...",
            ".#......#...",
            ".#..##..#...",
            ".#..##..#...",
            ".#......#...",
            ".########...");
        icon("star",
            ".....#......",
            ".....#......",
            "....###.....",
            "###########.",
            ".#########..",
            "..#######...",
            "..#######...",
            ".###...###..",
            ".#.......#..");
        icon("search",
            "..#####.....",
            ".#.....#....",
            "#.......#...",
            "#.......#...",
            "#.......#...",
            ".#.....#....",
            "..#####.....",
            "......##....",
            ".......##...",
            "........##..");
        icon("download",
            ".....##.....",
            ".....##.....",
            ".....##.....",
            ".....##.....",
            ".....##.....",
            "..########..",
            "...######...",
            "....####....",
            ".....##.....",
            "...........");
        icon("tank",
            "....########....",
            "....#......#....",
            "....#..##..#....",
            "....#..##..#....",
            "..############..",
            "..#..........#..",
            "..#..#....#..#..",
            "..#..#....#..#..",
            "..############..",
            ".#.##..##..##.#.",
            ".#.##..##..##.#.");
        icon("plane",
            ".......##.......",
            "......####......",
            "......####......",
            "..#...####...#..",
            "..############..",
            "...##########...",
            "......####......",
            "......####......",
            ".....##..##.....",
            "....##....##....");
        icon("heli",
            "..############..",
            ".......##.......",
            ".......##.......",
            ".....######.....",
            "....##....##....",
            "....##....##....",
            "....##....##....",
            ".....######.....",
            "......#..#......",
            ".....##..##.....",
            "...###....###...");
        icon("spaa",
            "....##..##....",
            "....##..##....",
            "....##..##....",
            "..############.",
            "..#..........#.",
            "..#..##..##..#.",
            "..#..........#.",
            "..############.",
            ".#.##..##..##.#",
            ".#.##..##..##.#");
        icon("support",
            "..##......##..",
            "..##......##..",
            "..##......##..",
            "..##########..",
            "..##########..",
            "..#...##...#..",
            "..#...##...#..",
            "..#...##...#..",
            "..##..##..##..",
            "..##..##..##..");
        icon("info",
            "....######....",
            "...#......#...",
            "..#...##...#..",
            "..#...##...#..",
            "..#........#..",
            "..#...##...#..",
            "..#...##...#..",
            "..#...##...#..",
            "...#......#...",
            "....######....");
        icon("warning",
            "......##......",
            ".....####.....",
            "....##..##....",
            "....##..##....",
            "...##.##.##...",
            "...##.##.##...",
            "..##...##..##.",
            "..##...##..##.",
            ".##....##...##",
            "##############");
        icon("wrench",
            ".........####",
            "........##..#",
            ".......##..#.",
            "......##..#..",
            ".....##..#...",
            "...####.#....",
            "..##..###....",
            ".##....#.....",
            "##...........",
            "#............");
        icon("refresh",
            "..########....",
            ".##......##...",
            "##........##..",
            "##.........##.",
            "#...........#.",
            "............#.",
            "##..........#.",
            ".##........##.",
            "..##......##..",
            "...########...");
        icon("play",
            "##..........",
            "###.........",
            "####........",
            "#####.......",
            "######......",
            "#####.......",
            "####........",
            "###.........",
            "##..........");
        icon("back",
            "......#.....",
            ".....##.....",
            "....###.....",
            "...####.....",
            "..#####.....",
            ".######.....",
            "..#####.....",
            "...####.....",
            "....###.....",
            ".....##.....",
            "......#.....");
    }

    public static void icon(GuiGraphics gg, String name, int x, int y, int size, int color) {
        String[] rows = ICONS.get(name);
        if (rows == null) return;
        int n = rows.length, cols = 0;
        for (String line : rows) cols = Math.max(cols, line.length());
        int box = Math.max(1, Math.max(n, cols));
        float sc = size / (float) box; // 使用正方形统一缩放，保证图标不超过 size，不会压到旁边文字
        int ox = x + Math.round((size - cols * sc) / 2f);
        int oy = y + Math.round((size - n * sc) / 2f);
        for (int r = 0; r < n; r++) {
            String line = rows[r];
            int c = 0;
            while (c < line.length()) {
                if (line.charAt(c) != '#') { c++; continue; }
                int start = c;
                while (c < line.length() && line.charAt(c) == '#') c++;
                int x1 = ox + Math.round(start * sc), x2 = ox + Math.round(c * sc);
                int y1 = oy + Math.round(r * sc), y2 = oy + Math.round((r + 1) * sc);
                if (x2 > x1 && y2 > y1) gg.m_280509_(x1, y1, x2, y2, color);
            }
        }
    }

    public static void iconCentered(GuiGraphics gg, String name, int cx, int y, int size, int color) {
        icon(gg, name, cx - size / 2, y, size, color);
    }

    public static String fmtInt(int n) {
        return String.format("%,d", n).replace(',', ' ');
    }
}
