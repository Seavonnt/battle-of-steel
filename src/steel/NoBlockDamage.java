package steel.client;

import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** 炮弹/炸弹爆炸不破坏方块。 */
public final class NoBlockDamage {
    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        event.getAffectedBlocks().clear();
    }

    @SubscribeEvent
    public static void onLogout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        try {
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp) {
                if (sp.m_9236_() instanceof net.minecraft.server.level.ServerLevel sl) {
                    steel.client.BattleStarter.clearBattleEntities(sl);
                }
            }
        } catch (Throwable ignored) {}
    }

    @SubscribeEvent
    public static void onJoin(net.minecraftforge.event.entity.EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof net.minecraft.world.entity.Mob mob) {
            var key = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(mob.m_6095_());
            if (key != null && key.m_135827_().equals("minecraft")) {
                event.setCanceled(true);
            }
        }
    }

    private static int blockLogs;

    /** 战斗地图里任何人都不能挖方块（包括玩家自己）。 */
    @SubscribeEvent
    public static void onBreak(net.minecraftforge.event.level.BlockEvent.BreakEvent event) {
        if (blockLogs++ < 3) System.out.println("[steel] block break blocked at " + event.getPos());
        event.setCanceled(true);
    }

    /** 也不能放方块。 */
    @SubscribeEvent
    public static void onPlace(net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent event) {
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onMultiPlace(net.minecraftforge.event.level.BlockEvent.EntityMultiPlaceEvent event) {
        event.setCanceled(true);
    }

    /** 客户端/服务端都拦住左键挖方块，避免挖掘进度条、粒子与挥手动画。 */
    @SubscribeEvent
    public static void onLeftClick(net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock event) {
        if (blockLogs++ < 3) System.out.println("[steel] block left-click blocked");
        event.setCanceled(true);
    }
    private NoBlockDamage() {}
}
