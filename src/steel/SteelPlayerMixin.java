package org.ywzj.vehicle.mixin.client;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

public class SteelPlayerMixin {
    @Mixin(PlayerRenderer.class)
    public static class Player {
        @Inject(method = "m_7392_", at = @At("HEAD"), cancellable = true, remap = false)
        private void steel$noPlayer(AbstractClientPlayer player, float yaw, float partial, PoseStack pose, MultiBufferSource buffer, int light, CallbackInfo ci) {
            ci.cancel();
        }
    }

    @Mixin(ItemInHandRenderer.class)
    public static class Hand {
        @Inject(method = "m_109314_", at = @At("HEAD"), cancellable = true, remap = false)
        private void steel$noHand(float partial, PoseStack pose, MultiBufferSource.BufferSource buffer, LocalPlayer player, int light, CallbackInfo ci) {
            ci.cancel();
        }
    }
}
