package steel.client;

import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** 战斗世界中隐藏原版生存 HUD / 玩家列表 / 计分板 / Boss 条，避免露出原版 UI；聊天栏保留。 */
public final class SteelOverlayEvents {
    private SteelOverlayEvents() {}

    @SubscribeEvent
    public static void onPre(RenderGuiOverlayEvent.Pre e) {
        try {
            Minecraft mc = Minecraft.m_91087_();
            if (mc == null || mc.f_91073_ == null) return;
            var id = e.getOverlay().id();
            if (id.equals(VanillaGuiOverlay.PLAYER_HEALTH.id())
                    || id.equals(VanillaGuiOverlay.ARMOR_LEVEL.id())
                    || id.equals(VanillaGuiOverlay.FOOD_LEVEL.id())
                    || id.equals(VanillaGuiOverlay.AIR_LEVEL.id())
                    || id.equals(VanillaGuiOverlay.MOUNT_HEALTH.id())
                    || id.equals(VanillaGuiOverlay.JUMP_BAR.id())
                    || id.equals(VanillaGuiOverlay.EXPERIENCE_BAR.id())
                    || id.equals(VanillaGuiOverlay.ITEM_NAME.id())
                    || id.equals(VanillaGuiOverlay.PLAYER_LIST.id())
                    || id.equals(VanillaGuiOverlay.BOSS_EVENT_PROGRESS.id())
                    || id.equals(VanillaGuiOverlay.SCOREBOARD.id())) {
                e.setCanceled(true);
            }
        } catch (Throwable ignored) {}
    }
}
