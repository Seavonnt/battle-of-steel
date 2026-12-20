package org.ywzj.vehicle.mixin.client;

import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.ywzj.vehicle.client.shader.ThermalHandler;

/**
 * 热成像性能优化：热成像开启时，ThermalHandler 会在每帧 AFTER_ENTITIES/AFTER_PARTICLES 阶段
 * 把所有可见实体和烟雾再渲染一遍到 thermal_buffer（第二次完整场景绘制），多车/多烟时开销极大。
 * 这里改为每 2 帧刷新一次热成像实体/烟雾缓冲（保留上一帧缓冲给后处理），相当于把这两次额外绘制成本减半，
 * 对画面几乎无感（仅热源轮廓有 1 帧延迟），大幅缓解开镜热成像卡顿。
 */
@Mixin(value = ThermalHandler.class, remap = false)
public class SteelThermalPerfMixin {
    private static long steel$frame = 0L;
    private static boolean steel$wasActive = false;

    @Inject(method = "onRenderLevel", at = @At("HEAD"), cancellable = true, remap = false)
    private static void steel$thinThermal(RenderLevelStageEvent event, CallbackInfo ci) {
        try {
            boolean active = ThermalHandler.isActive();
            if (!active) { steel$wasActive = false; return; }
            if (!steel$wasActive) { steel$wasActive = true; steel$frame = 0L; }
            RenderLevelStageEvent.Stage st = event.getStage();
            if (st == RenderLevelStageEvent.Stage.AFTER_ENTITIES) steel$frame++;
            if (st == RenderLevelStageEvent.Stage.AFTER_ENTITIES || st == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
                if ((steel$frame & 1L) == 0L) ci.cancel();
            }
        } catch (Throwable ignored) {}
    }
}
