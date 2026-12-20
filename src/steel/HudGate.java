package steel.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;

/** 玩家不在任何载具上时隐藏全部原版 HUD。 */
public final class HudGate {
    public static boolean hide() {
        Minecraft mc = Minecraft.m_91087_();
        if (mc == null || mc.f_91074_ == null) return true;
        Entity e = mc.f_91074_.m_20202_();
        return false; // 不再用黑屏遮罩，交给载具自己的 HUD
    }
    private HudGate() {}
}
