package org.ywzj.vehicle.mixin.client;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import steel.client.HudGate;

@Mixin(Gui.class)
public class SteelHudMixin {
    @Inject(method = "m_280421_", at = @At("HEAD"), cancellable = true, remap = false)
    private void steel$hideHud(GuiGraphics gg, float partial, CallbackInfo ci) {
        try { steel.client.BattleHud.render(gg); } catch (Throwable ignored) {}
        try { steel.client.SteelFpsOverlay.render(gg); } catch (Throwable ignored) {}
        if (HudGate.hide()) {
            gg.m_280509_(0, 0, gg.m_280182_(), gg.m_280206_(), 0xFF000000);
            ci.cancel();
        }
    }

    @Inject(method = "m_280518_", at = @At("HEAD"), cancellable = true, remap = false)
    private void steel$hideHotbar(float partial, GuiGraphics gg, CallbackInfo ci) {
        ci.cancel();
    }
}
