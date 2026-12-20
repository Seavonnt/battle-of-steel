package org.ywzj.vehicle.mixin.client;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.ywzj.vehicle.all.AllKeys;
import org.ywzj.vehicle.entity.vehicle.FixedWingVehicle;

/**
 * 固定翼：当 W/S（前进/后退=节流阀）与 上/下（俯仰）被绑定到同一个物理按键时，
 * 按住 W/S 只改变节流阀，不再同时产生俯仰输入（否则会出现“按 W 抬头”）。
 * 若玩家把“上/下”改绑到其他键（如 R/F 或方向键），则键盘俯仰仍正常生效。
 * 鼠标瞄准俯仰不受影响；AI 固定翼不受影响。
 */
@Mixin(value = FixedWingVehicle.class, remap = false)
public class SteelFixedWingThrottleMixin {
    private static boolean steel$sameKey(net.minecraft.client.KeyMapping a, net.minecraft.client.KeyMapping b) {
        try {
            return a != null && b != null && a.m_90861_() != null && a.m_90861_().equals(b.m_90861_());
        } catch (Throwable t) { return false; }
    }

    @Inject(method = "tickMove", at = @At("HEAD"), remap = false)
    private void steel$throttleOnly(CallbackInfoReturnable<Vec3> cir) {
        try {
            FixedWingVehicle self = (FixedWingVehicle) (Object) this;
            if (self.controlUnit == null) return;
            boolean playerDriven = self.controlUnit.getOperator() instanceof Player;
            if (!playerDriven) for (var e : self.m_20197_()) if (e instanceof Player) { playerDriven = true; break; }
            if (!playerDriven) return;
            // W/S 与 上/下 同键：按住 W/S 时清掉俯仰键，只保留节流阀
            if (self.controlUnit.forward && steel$sameKey(AllKeys.UP, AllKeys.FORWARD)) self.controlUnit.up = false;
            if (self.controlUnit.backward && steel$sameKey(AllKeys.DOWN, AllKeys.BACKWARD)) self.controlUnit.down = false;
        } catch (Throwable ignored) {}
    }
}
