package org.ywzj.vehicle.mixin.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 原版泥土墙背景的「保存世界中 / 退出保存」画面：换成钢铁战役加载/保存动画。 */
@Mixin(value = GenericDirtMessageScreen.class, remap = false)
public class SteelDirtMessageMixin {
    @Inject(method = "m_88315_", at = @At("HEAD"), cancellable = true, remap = false)
    private void steel$render(GuiGraphics gg, int mouseX, int mouseY, float partial, CallbackInfo ci) {
        try {
            steel.client.SteelWorldLoading.renderJoining(gg, "正在保存战场", false, mouseX, mouseY);
            ci.cancel();
        } catch (Throwable t) {
            System.out.println("[steel] dirt themed render failed: " + t);
        }
    }
}
