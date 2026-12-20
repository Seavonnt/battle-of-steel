package steel.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** 进入战场时的战雷风加载画面（替换原版 LevelLoadingScreen 渲染）。 */
public final class SteelWorldLoading {
    private SteelWorldLoading() {}
    private static long startAt = 0L;
    private static float shown = 0f;
    private static long lastFrame = 0L;
    private static boolean joining = false;
    private static String joinLabel = "正在进入战场";
    private static final String[] TIPS = {
        "载具、站位与资产由 GZL 服务端校验并发放",
        "机炮短点射比长按更稳：注意热量与装填",
        "击毁高权重目标与获胜都会提高收益",
        "战斗中逃离会撤销本局击杀收益，请坚持到结算",
        "记住只预填账号，不会自动登录",
        "发现新版本时，战斗结束后再更新即可"
    };

    public static void render(GuiGraphics gg, int percent) {
        long now = System.currentTimeMillis();
        if (startAt == 0L || now - lastFrame > 3000L) { startAt = now; shown = 0f; }
        lastFrame = now;
        int w = gg.m_280182_(), h = gg.m_280206_();
        gg.m_280509_(0, 0, w, h, 0xFF05080C);
        // 斜向暗纹与微光
        int t = (int) ((now / 28L) % 80);
        for (int i = -h; i < w + h; i += 80) {
            int x = i + t;
            for (int y = 0; y < h; y += 4) {
                int x1 = Math.max(0, x + (int) (y * 0.75));
                int x2 = Math.min(w, x1 + 1);
                int y1 = y, y2 = Math.min(h, y + 2);
                if (x2 > x1 && x1 < w && x1 >= 0) gg.m_280509_(x1, y1, x2, y2, 0x0C55D7FF);
            }
        }
        int cx = w / 2, cy = h / 2;
        // 中央徽标与标题
        float pulse = 0.6f + 0.4f * (float) Math.sin(now / 900.0);
        UiKit.icon(gg, "tank", cx - 26, cy - 112, 52, UiKit.alpha(UiKit.GOLD, 0.55f + 0.45f * pulse));
        String title = "钢铁战役";
        gg.m_280430_(Minecraft.m_91087_().f_91062_, net.minecraft.network.chat.Component.m_237113_(title), cx - Minecraft.m_91087_().f_91062_.m_92895_(title) / 2, cy - 48, UiKit.TEXT);
        String sub = "B A T T L E   O F   S T E E L";
        gg.m_280430_(Minecraft.m_91087_().f_91062_, net.minecraft.network.chat.Component.m_237113_(sub), cx - Minecraft.m_91087_().f_91062_.m_92895_(sub) / 2, cy - 28, UiKit.GOLD);
        gg.m_280509_(cx - 170, cy - 8, cx + 170, cy - 7, 0x55C9A227);

        // 进度条（平滑追赶）
        int pct = Math.max(0, Math.min(100, percent));
        float target = pct / 100f;
        shown += (target - shown) * 0.08f;
        if (target - shown < 0.002f) shown = target;
        int bw = Math.min(380, w - 120), bx = cx - bw / 2, by = cy + 34;
        gg.m_280509_(bx, by, bx + bw, by + 6, 0xFF16222E);
        gg.m_280509_(bx, by, bx + (int) (bw * shown), by + 6, UiKit.GOLD);
        String status = joining ? (joinLabel + "…") : ("正在进入战场  " + pct + "%");
        gg.m_280430_(Minecraft.m_91087_().f_91062_, net.minecraft.network.chat.Component.m_237113_(status), bx, by + 16, UiKit.MUTED);
        String tip = TIPS[(int) ((now / 4500L) % TIPS.length)];
        gg.m_280430_(Minecraft.m_91087_().f_91062_, net.minecraft.network.chat.Component.m_237113_(tip), cx - Minecraft.m_91087_().f_91062_.m_92895_(tip) / 2, by + 46, UiKit.DIM);
        String foot = "GZL · 在线单机 · 对局由服务端校验与结算";
        gg.m_280430_(Minecraft.m_91087_().f_91062_, net.minecraft.network.chat.Component.m_237113_(foot), cx - Minecraft.m_91087_().f_91062_.m_92895_(foot) / 2, h - 26, 0xFF4F5A65);
    }

    /** 加入世界 / 加载地形：没有真实百分比，用平滑的往返进度动画；ConnectScreen 可带取消按钮（复用其原按钮命中区）。 */
    private static String lastJoinLogLabel = "";
    private static long lastJoinLogAt = 0L;

    public static void renderJoining(GuiGraphics gg, String label, boolean showCancel, int mx, int my) {
        try {
            long now = System.currentTimeMillis();
            if (!label.equals(lastJoinLogLabel) || now - lastJoinLogAt > 2500L) {
                lastJoinLogLabel = label; lastJoinLogAt = now;
                System.out.println("[steel] themed loading screen: " + label + " cancel=" + showCancel);
            }
        } catch (Throwable ignored) {}
        joining = true;
        joinLabel = label;
        long now = System.currentTimeMillis();
        int pct = (int) Math.round(48 + 34 * Math.sin(now / 620.0));
        try { render(gg, pct); } finally { joining = false; }
        if (showCancel) {
            int w = gg.m_280182_(), h = gg.m_280206_();
            int bx = w / 2 - 100, by = h / 4 + 120 + 12;
            try { UiKit.button(gg, bx, by, 200, 20, "取消连接", mx >= bx && mx <= bx + 200 && my >= by && my <= by + 20, false); } catch (Throwable ignored) {}
        }
    }
}
