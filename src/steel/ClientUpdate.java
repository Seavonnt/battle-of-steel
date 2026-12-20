package steel.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ResultScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;

/**
 * 后台检查客户端更新，并按「不在战局中 / 战局已结束」的时机提示：
 *  - 战斗进行中只记录待更新，不弹窗、不打断；
 *  - 回到机库、结算页、科技树（战局结束/退出）或本来就不在战局时，弹出 UpdatePromptScreen；
 *  - 玩家点“稍后”会短暂静默，避免反复打扰。
 */
public final class ClientUpdate {
    private ClientUpdate() {}

    private static volatile GzlGateway.UpdateInfo available;
    private static long lastPollAt = 0L;
    private static boolean inFlight = false;
    private static long snoozeUntil = 0L;
    private static boolean lastWasResult = false;

    public static boolean hasUpdate() {
        GzlGateway.UpdateInfo i = available;
        return i != null && i.ok && !i.upToDate;
    }

    public static GzlGateway.UpdateInfo available() { return available; }

    public static void snooze(long ms) {
        snoozeUntil = System.currentTimeMillis() + Math.max(0L, ms);
    }

    /** 由 BattleStarter.clientTick 每 tick 调用；内部做 15 秒节流。 */
    public static void tick() {
        try {
            Minecraft mc = Minecraft.m_91087_();
            if (mc == null) return;
            long now = System.currentTimeMillis();
            Screen s = mc.f_91080_;
            boolean isResult = s instanceof ResultScreen;
            if (isResult && !lastWasResult) snoozeUntil = 0L;
            lastWasResult = isResult;

            if (!inFlight && !(s instanceof GzlLoginScreen) && !(s instanceof UpdatePromptScreen) && now - lastPollAt >= 15000L) {
                lastPollAt = now;
                inFlight = true;
                GzlGateway.checkUpdate(info -> {
                    inFlight = false;
                    available = info;
                });
            }

            if (now < snoozeUntil) return;
            GzlGateway.UpdateInfo info = available;
            if (info == null || !info.ok || info.upToDate) return;
            if (s == null || s instanceof GzlLoginScreen || s instanceof UpdatePromptScreen || s instanceof ResultScreen) return;
            if (s.getClass().getSimpleName().contains("Loading")) return;

            boolean inWorld = mc.f_91073_ != null;
            boolean battleOver = BattleStarter.isBattleOver();
            // 先让玩家看完结算页；离开结算回机库/科技树后强制更新，不再提供“稍后”
            boolean allow = s instanceof TitleScreen || !inWorld || battleOver;
            if (!allow) return; // 战斗进行中 / 出战准备阶段：延后提示
            mc.m_91152_(new UpdatePromptScreen(s, info));
        } catch (Throwable ignored) {}
    }
}
