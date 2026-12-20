package org.ywzj.vehicle.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.server.packs.resources.ReloadInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;
import java.util.function.Consumer;

/** 用 加载动画.mp4 拆帧替换第一次启动的加载画面（LoadingOverlay）。 */
@Mixin(value = LoadingOverlay.class, remap = false)
public class SteelLoadingMixin {
    @Shadow @Final private Minecraft f_96163_;
    @Shadow @Final private ReloadInstance f_96164_;
    @Shadow @Final private Consumer<Optional<Throwable>> f_96165_;

    @Inject(method = "m_88315_", at = @At("HEAD"), cancellable = true, remap = false)
    private void steel$loadingVideo(GuiGraphics gg, int mouseX, int mouseY, float partial, CallbackInfo ci) {
        try {
            if (steel.client.SteelLoading.render(gg, mouseX, mouseY, partial, f_96163_, f_96164_, f_96165_)) ci.cancel();
        } catch (Throwable t) {
            System.out.println("[steel] loading video error: " + t);
            steel.client.SteelLoading.fail();
        }
    }
}
