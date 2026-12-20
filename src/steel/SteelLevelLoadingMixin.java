package org.ywzj.vehicle.mixin.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.server.level.progress.StoringChunkProgressListener;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 进入战场时的世界加载画面：接管 LevelLoadingScreen 渲染，换成战雷风加载动画。 */
@Mixin(value = LevelLoadingScreen.class, remap = false)
public class SteelLevelLoadingMixin {
    @Shadow @Final private StoringChunkProgressListener f_96138_;

    @Inject(method = "m_88315_", at = @At("HEAD"), cancellable = true, remap = false)
    private void steel$render(GuiGraphics gg, int mouseX, int mouseY, float partial, CallbackInfo ci) {
        try {
            int pct = 0;
            try { pct = f_96138_ == null ? 0 : f_96138_.m_9674_(); } catch (Throwable ignored) {}
            steel.client.SteelWorldLoading.render(gg, pct);
            ci.cancel();
        } catch (Throwable t) {
            // 渲染失败时回退原版
        }
    }
}
