package org.ywzj.vehicle.mixin.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Forge 用 ForgeGui 覆盖了 Gui.render，原版 Gui 上的 HUD 注入不会执行；这里在 Forge 所有 overlay 之后画记分条。 */
@Mixin(value = ForgeGui.class, remap = false)
public class SteelForgeHudMixin {
    @Inject(method = "<init>", at = @At("TAIL"), remap = false)
    private void steel$registerOverlayEvents(net.minecraft.client.Minecraft mc, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        try { net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(steel.client.SteelOverlayEvents.class); } catch (Throwable ignored) {}
    }

    @Inject(method = "m_280421_", at = @At("TAIL"), remap = false)
    private void steel$scoreBar(GuiGraphics gg, float partial, CallbackInfo ci) {
        try { steel.client.BattleHud.render(gg); } catch (Throwable ignored) {}
        try { steel.client.SteelFpsOverlay.render(gg); } catch (Throwable ignored) {}
    }
}
