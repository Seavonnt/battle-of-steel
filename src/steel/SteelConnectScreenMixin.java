package org.ywzj.vehicle.mixin.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConnectScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 加入世界（connect.joining）画面：换成钢铁战役加载动画；保留 ConnectScreen 原取消按钮的点击。 */
@Mixin(value = ConnectScreen.class, remap = false)
public class SteelConnectScreenMixin {
    @Inject(method = "m_88315_", at = @At("HEAD"), cancellable = true, remap = false)
    private void steel$render(GuiGraphics gg, int mouseX, int mouseY, float partial, CallbackInfo ci) {
        try {
            steel.client.SteelWorldLoading.renderJoining(gg, "正在加入战场", true, mouseX, mouseY);
            ci.cancel();
        } catch (Throwable t) {
            // 渲染失败时回退原版
        }
    }
}
