package org.ywzj.vehicle.mixin.client;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 隐藏原版准心（含攻击指示器）：载具/武器已有自己的瞄具，原版十字准心会叠在中间。 */
@Mixin(Gui.class)
public class SteelCrosshairMixin {
    private static boolean logged;

    @Inject(method = "m_280130_", at = @At("HEAD"), cancellable = true, remap = false)
    private void steel$hideCrosshair(GuiGraphics gg, CallbackInfo ci) {
        if (!logged) { logged = true; System.out.println("[steel] vanilla crosshair hidden"); }
        ci.cancel();
    }
}
