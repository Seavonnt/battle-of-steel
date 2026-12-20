package steel.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** 离开战局后的强制更新提示：只提供「下载更新」与「退出游戏」，不再允许稍后继续（旧版无法联机）。 */
public class UpdatePromptScreen extends Screen {
    private static final int GOLD = 0xFFC9A227;
    private final Screen parent;
    private final GzlGateway.UpdateInfo info;

    public UpdatePromptScreen(Screen parent, GzlGateway.UpdateInfo info) {
        super(Component.m_237113_("发现新版本"));
        this.parent = parent;
        this.info = info;
    }

    @Override
    protected void m_7856_() {}

    @Override
    public void m_88315_(GuiGraphics gg, int mx, int my, float partial) {
        int w = f_96543_, h = f_96544_;
        gg.m_280509_(0, 0, w, h, 0xE6080B0F);
        int pw = Math.min(520, w - 32), ph = 230;
        int px = (w - pw) / 2, py = (h - ph) / 2;
        gg.m_280509_(px, py, px + pw, py + ph, 0xFF0A1016);
        gg.m_280509_(px, py, px + pw, py + 2, GOLD);
        gg.m_280509_(px, py + ph - 1, px + pw, py + ph, GOLD);
        gg.m_280509_(px, py, px + 1, py + ph, GOLD);
        gg.m_280509_(px + pw - 1, py, px + pw, py + ph, GOLD);
        String t = "发现新版本 v" + (info.version == null || info.version.isEmpty() ? "?" : info.version);
        gg.m_280430_(f_96547_, Component.m_237113_(t), px + (pw - f_96547_.m_92895_(t)) / 2, py + 16, 0xFFFFD37A);
        String cur = "当前客户端 v" + (info.localVersion == null ? "?" : info.localVersion) + " 已过期，必须更新后才能继续联机";
        gg.m_280430_(f_96547_, Component.m_237113_(cur), px + (pw - f_96547_.m_92895_(cur)) / 2, py + 48, 0xFFF0E6C8);
        String note = info.notes == null || info.notes.isEmpty() ? "包含最新修复与内容更新。" : info.notes;
        // 简单按宽度截断，避免超出面板
        while (f_96547_.m_92895_(note) > pw - 40 && note.length() > 4) note = note.substring(0, note.length() - 1);
        if (!note.equals(info.notes)) note = note.substring(0, Math.max(0, note.length() - 1)) + "…";
        gg.m_280430_(f_96547_, Component.m_237113_(note), px + (pw - f_96547_.m_92895_(note)) / 2, py + 78, 0xFFB8C1CB);
        String tip = "本局已结束；旧版本已无法登录/继续对局。请下载更新并重启游戏。";
        gg.m_280430_(f_96547_, Component.m_237113_(tip), px + (pw - f_96547_.m_92895_(tip)) / 2, py + 104, 0xFF9AA4AD);

        int bw = 150, bh = 30;
        int bx1 = px + pw / 2 - bw - 12, bx2 = px + pw / 2 + 12, by = py + ph - 62;
        boolean h1 = mx >= bx1 && mx <= bx1 + bw && my >= by && my <= by + bh;
        boolean h2 = mx >= bx2 && mx <= bx2 + bw && my >= by && my <= by + bh;
        gg.m_280509_(bx1, by, bx1 + bw, by + bh, h1 ? 0xFFE24A3B : 0xFFB73328);
        gg.m_280509_(bx2, by, bx2 + bw, by + bh, h2 ? 0xFF2A3A48 : 0xFF1A2632);
        gg.m_280509_(bx1, by, bx1 + bw, by + 2, 0xFFFFD37A);
        gg.m_280509_(bx2, by, bx2 + bw, by + 2, 0xFF5F6B78);
        gg.m_280430_(f_96547_, Component.m_237113_("下载更新"), bx1 + (bw - f_96547_.m_92895_("下载更新")) / 2, by + (bh - 8) / 2, 0xFFFFFFFF);
        gg.m_280430_(f_96547_, Component.m_237113_("退出游戏"), bx2 + (bw - f_96547_.m_92895_("退出游戏")) / 2, by + (bh - 8) / 2, 0xFFE6E9EC);
        super.m_88315_(gg, mx, my, partial);
    }

    @Override
    public boolean m_6375_(double mx, double my, int button) {
        if (button != 0) return super.m_6375_(mx, my, button);
        int w = f_96543_, h = f_96544_;
        int pw = Math.min(520, w - 32), ph = 230;
        int px = (w - pw) / 2, py = (h - ph) / 2;
        int bw = 150, bh = 30;
        int bx1 = px + pw / 2 - bw - 12, bx2 = px + pw / 2 + 12, by = py + ph - 62;
        if (mx >= bx1 && mx <= bx1 + bw && my >= by && my <= by + bh) {
            openUrl(info.downloadUrl);
            return true;
        }
        if (mx >= bx2 && mx <= bx2 + bw && my >= by && my <= by + bh) {
            UiKit.quitGame(); // 退出游戏以便更新后重启
            return true;
        }
        return super.m_6375_(mx, my, button);
    }

    @Override
    public boolean m_7933_(int key, int scan, int mods) {
        if (key == 256) return true; // 强制更新：ESC 不关闭，避免误触继续旧版本
        return super.m_7933_(key, scan, mods);
    }

    private static void openUrl(String url) {
        if (url == null || url.isEmpty()) return;
        try {
            if (java.awt.Desktop.isDesktopSupported() && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.BROWSE)) {
                java.awt.Desktop.getDesktop().browse(new java.net.URI(url));
                return;
            }
        } catch (Throwable ignored) {}
        try { Runtime.getRuntime().exec(new String[]{"open", url}); } catch (Throwable ignored) {}
    }

    @Override public boolean m_7043_() { return false; }
}
