package org.ywzj.vehicle.mixin.client;

import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 在 GameRenderer 每帧最后（GuiGraphics.flush 之后）补画三条杠下拉窗，保证能盖住已绘制的载具介绍文字。 */
@Mixin(value = GameRenderer.class, remap = false)
public class SteelPostMenuMixin {
    @Inject(method = "m_109093_", at = @At("TAIL"), remap = false)
    private void steel$postMenu(float partialTicks, long nanoTime, boolean renderLevel, CallbackInfo ci) {
        try { net.minecraft.client.gui.screens.SteelMenuOverlayScreen.renderOnTop(); } catch (Throwable ignored) {}
    }
}
