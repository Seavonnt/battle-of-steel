package org.ywzj.vehicle.mixin.client;

import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.ywzj.vehicle.entity.vehicle.RotaryWingVehicle;

/**
 * 玩家驾驶直升机时：W/S（前进/后退）只作为节流阀（总距）提升/降低，不再控制机头俯仰。
 * 关键：tickInput() 在 RotaryWingVehicle.m_8119_() 的末尾调用，而 tickMove() 是在父类 tick 里先执行的，
 * 所以必须在 tickMove 开头（tickInput 之前）就把 forward/backward 清掉，否则 tickMove 已经用它们压/抬机头了。
 * AI 直升机的 operator 是炮手实体，不受影响。
 */
@Mixin(value = RotaryWingVehicle.class, remap = false)
public class SteelHeliCollectiveMixin {
    private static final java.util.Map<Integer, Long> steel$lastLog = new java.util.concurrent.ConcurrentHashMap<>();

    private void steel$override(RotaryWingVehicle self) {
        try {
            if (self == null || self.controlUnit == null) return;
            boolean playerDriven = self.controlUnit.getOperator() instanceof Player;
            if (!playerDriven) {
                for (var e : self.m_20197_()) if (e instanceof Player) { playerDriven = true; break; }
            }
            if (!playerDriven) return;
            boolean fwd = self.controlUnit.forward, bwd = self.controlUnit.backward;
            if (fwd && !bwd) self.controlUnit.up = true;
            if (bwd && !fwd) self.controlUnit.down = true;
            self.controlUnit.forward = false;
            self.controlUnit.backward = false;
            // 调试：按住 W/S 时每秒打印一次，确认注入确实在生效
            if (fwd || bwd) {
                long now = System.currentTimeMillis();
                Long last = steel$lastLog.get(self.m_19879_());
                if (last == null || now - last > 1000L) {
                    steel$lastLog.put(self.m_19879_(), now);
                    System.out.println("[steel] heliWS override veh=" + self.getVehicleId() + " fwd=" + fwd + " bwd=" + bwd
                            + " -> up=" + self.controlUnit.up + " down=" + self.controlUnit.down + " pitchInput=" + self.pitchInput);
                }
            }
        } catch (Throwable ignored) {}
    }

    @Inject(method = "tickMove", at = @At("HEAD"), remap = false)
    private void steel$collectiveBeforeMove(CallbackInfoReturnable<net.minecraft.world.phys.Vec3> cir) {
        steel$override((RotaryWingVehicle) (Object) this);
    }

    @Inject(method = "tickInput", at = @At("HEAD"), remap = false)
    private void steel$collectiveBeforeInput(CallbackInfo ci) {
        steel$override((RotaryWingVehicle) (Object) this);
    }
}
