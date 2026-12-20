package org.ywzj.vehicle.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 第一人称下隐藏自己正在驾驶的载具模型，避免相机卡在车体里。 */
@Mixin(EntityRenderDispatcher.class)
public class SteelHideVehicleMixin {
    @Inject(method = "m_114384_", at = @At("HEAD"), cancellable = true, remap = false)
    private void steel$hideOwnVehicle(Entity entity, double x, double y, double z, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        Minecraft mc = Minecraft.m_91087_();
        if (mc.f_91074_ != null && entity == mc.f_91074_.m_20202_()) ci.cancel();
    }
}
