package org.ywzj.vehicle.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import steel.client.SteelTerrain;

@Mixin(LevelRenderer.class)
public class SteelTerrainMixin {
    @Inject(method = "m_172993_", at = @At("HEAD"), cancellable = true, remap = false)
    private void steel$terrain(RenderType type, PoseStack pose, double cx, double cy, double cz, Matrix4f proj, CallbackInfo ci) {
        if (type == RenderType.m_110451_()) {
            SteelTerrain.render(pose, cx, cy, cz, proj);
            ci.cancel();
        }
    }
}
